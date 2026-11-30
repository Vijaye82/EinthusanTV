export interface Env {
  TMDB_READ_ACCESS_TOKEN: string;
}

type ArtworkRequest = {
  id: string;
  title: string;
  year?: string | number | null;
  language?: string | null;
};

type ArtworkResult = {
  id: string;
  posterUrl: string | null;
  backgroundUrl: string | null;
};

const TMDB_API = "https://api.themoviedb.org/3";
const IMAGE_BASE = "https://image.tmdb.org/t/p";
const MAX_BATCH = 40;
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

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "GET, POST, OPTIONS",
      "access-control-allow-headers": "content-type",
    },
  });
}

function normalise(value: string): string {
  return value.trim().toLocaleLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ");
}

function cacheKey(item: ArtworkRequest, origin: string): Request {
  const key = [normalise(item.title), String(item.year ?? ""), String(item.language ?? "").toLowerCase()].join("|");
  return new Request(new URL("/__artwork-cache/v1/" + encodeURIComponent(key), origin));
}

async function searchMovie(item: ArtworkRequest, token: string, origin: string): Promise<ArtworkResult> {
  const cache = caches.default;
  const key = cacheKey(item, origin);
  const cached = await cache.match(key);
  if (cached) {
    const cachedResult = await cached.json() as ArtworkResult;
    return { ...cachedResult, id: item.id };
  }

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

  const match = ranked[0]?.movie;
  const result: ArtworkResult = {
    id: item.id,
    posterUrl: match?.poster_path ? IMAGE_BASE + "/w500" + match.poster_path : null,
    backgroundUrl: match?.backdrop_path ? IMAGE_BASE + "/w1280" + match.backdrop_path : null,
  };

  // Cache both matches and misses to avoid repeatedly querying TMDB for the same title.
  await cache.put(key, new Response(JSON.stringify(result), {
    headers: { "content-type": "application/json", "cache-control": "public, max-age=86400" },
  }));
  return result;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return json({ ok: true });
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "einthusantv-live-artwork" });
    }

    if (request.method !== "POST" || url.pathname !== "/v1/artwork/batch") {
      return json({ error: "Not found" }, 404);
    }
    if (!env.TMDB_READ_ACCESS_TOKEN) return json({ error: "Artwork service is not configured." }, 503);

    let body: { items?: ArtworkRequest[] };
    try {
      body = await request.json() as { items?: ArtworkRequest[] };
    } catch {
      return json({ error: "Expected a JSON request body." }, 400);
    }
    const items = body.items;
    if (!Array.isArray(items) || items.length === 0 || items.length > MAX_BATCH) {
      return json({ error: "Send between 1 and " + MAX_BATCH + " artwork items per request." }, 400);
    }
    if (items.some((item) => !item || typeof item.id !== "string" || !item.id || typeof item.title !== "string" || !item.title.trim())) {
      return json({ error: "Every item needs a non-empty id and title." }, 400);
    }

    try {
      // Small parallel batches keep response time reasonable without flooding TMDB.
      const results: ArtworkResult[] = [];
      for (let i = 0; i < items.length; i += 4) {
        const batch = await Promise.all(items.slice(i, i + 4).map((item) =>
          searchMovie(item, env.TMDB_READ_ACCESS_TOKEN, request.url)
        ));
        results.push(...batch);
      }
      return json({ results });
    } catch (error) {
      return json({ error: error instanceof Error ? error.message : "Artwork lookup failed." }, 502);
    }
  },
};
