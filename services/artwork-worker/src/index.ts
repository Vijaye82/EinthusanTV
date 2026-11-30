export interface Env {
  TMDB_READ_ACCESS_TOKEN: string;
}

type ArtworkRequest = {
  id: string;
  title: string;
  year?: string | null;
  language?: string | null;
};

type ArtworkResult = {
  id: string;
  posterUrl: string | null;
  backgroundUrl: string | null;
};

const TMDB_API = "https://api.themoviedb.org/3";
const IMAGE_BASE = "https://image.tmdb.org/t/p";
const LANGUAGE_LOCALES: Record<string, string> = {
  tamil: "ta-IN",
  telugu: "te-IN",
  hindi: "hi-IN",
  malayalam: "ml-IN",
  kannada: "kn-IN",
  bengali: "bn-IN",
  punjabi: "pa-IN",
  marathi: "mr-IN",
};

function json(data: unknown, status = 200, cacheControl = "no-store"): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": cacheControl,
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "GET, OPTIONS",
      "access-control-allow-headers": "content-type",
    },
  });
}

function normalise(value: string): string {
  return value.trim().toLocaleLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ");
}

async function searchMovie(item: ArtworkRequest, token: string): Promise<ArtworkResult> {
  const title = item.title.trim().slice(0, 160);
  const year = String(item.year ?? "").match(/^(19|20)\d{2}$/)?.[0];
  const language = LANGUAGE_LOCALES[String(item.language ?? "").toLowerCase()] ?? "en-US";

  async function search(locale: string): Promise<any[]> {
    const url = new URL(TMDB_API + "/search/movie");
    url.searchParams.set("query", title);
    url.searchParams.set("include_adult", "false");
    url.searchParams.set("language", locale);
    if (year) url.searchParams.set("year", year);
    const response = await fetch(url, {
      headers: { authorization: "Bearer " + token, accept: "application/json" },
    });
    if (!response.ok) {
      if (response.status === 401 || response.status === 403) {
        throw new Error("TMDB rejected the API Read Access Token.");
      }
      if (response.status === 429) throw new Error("TMDB rate limit reached; retry later.");
      throw new Error("TMDB search failed with HTTP " + response.status);
    }
    const payload = await response.json() as { results?: any[] };
    return payload.results ?? [];
  }

  let results = await search(language);
  if (results.length === 0 && language !== "en-US") results = await search("en-US");

  const wantedYear = year ? Number(year) : null;
  const ranked = results
    .filter((movie) => movie && (movie.poster_path || movie.backdrop_path))
    .map((movie) => {
      const releaseYear = Number(String(movie.release_date ?? "").slice(0, 4)) || null;
      const titleMatch = normalise(String(movie.title ?? "")) === normalise(title);
      const yearMatch = !wantedYear || !releaseYear || releaseYear === wantedYear;
      return { movie, score: (titleMatch ? 4 : 0) + (yearMatch ? 2 : 0) + (movie.poster_path ? 1 : 0) };
    })
    .sort((a, b) => b.score - a.score);

  const topMatch = ranked[0];
  // Avoid attaching a different film's artwork when TMDB only returns a loose search result.
  const match = topMatch && topMatch.score >= 4 ? topMatch.movie : undefined;
  return {
    id: item.id,
    posterUrl: match?.poster_path ? IMAGE_BASE + "/w500" + match.poster_path : null,
    backgroundUrl: match?.backdrop_path ? IMAGE_BASE + "/w1280" + match.backdrop_path : null,
  };
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return json({ ok: true });
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "einthusantv-live-artwork" });
    }
    if (request.method !== "GET" || url.pathname !== "/v1/artwork") {
      return json({ error: "Not found" }, 404);
    }
    if (!env.TMDB_READ_ACCESS_TOKEN) return json({ error: "Artwork service is not configured." }, 503);

    const item: ArtworkRequest = {
      id: (url.searchParams.get("id") ?? "").slice(0, 200),
      title: (url.searchParams.get("title") ?? "").slice(0, 160),
      year: url.searchParams.get("year"),
      language: url.searchParams.get("language"),
    };
    if (!item.id || !item.title.trim()) {
      return json({ error: "Both id and title query parameters are required." }, 400);
    }

    try {
      const result = await searchMovie(item, env.TMDB_READ_ACCESS_TOKEN);
      // Workers Cache caches GET responses at the edge for 24 hours.
      return json(result, 200, "public, max-age=86400");
    } catch (error) {
      return json({ error: error instanceof Error ? error.message : "Artwork lookup failed." }, 502);
    }
  },
};
