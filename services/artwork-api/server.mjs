import { createServer } from "node:http";
import rahmanTamilAuditInput from "./rahman-tamil-audit-input.mjs";
import dailyAuditCreditsInput from "./daily-audit-credits-input.mjs";
import { isConfidentMovieMatch, compareMovieCandidates, normaliseMovieTitle, selectMusicCredits, findExactMovieIdentityMatch } from "./match-policy.mjs";
import { buildSubtitleSearchAttempts, buildCanonicalSubtitleSearchUrl, supportedSubtitleFiles } from "./subtitle-search.mjs";

const PORT = Number(process.env.PORT || 10000);
const TMDB_TOKEN = process.env.TMDB_READ_ACCESS_TOKEN || "";
const OPENSUBTITLES_API_KEY = process.env.OPENSUBTITLES_API_KEY || "";
const OPENSUBTITLES_API = "https://api.opensubtitles.com/api/v1";
const OPENSUBTITLES_USER_AGENT = "EinthusanTV v1.0";
const MAX_SUBTITLE_BYTES = 5 * 1024 * 1024;

async function openSubtitlesFetch(path, options = {}) {
  if (!OPENSUBTITLES_API_KEY) throw new Error("OpenSubtitles is not configured.");
  const response = await fetch(OPENSUBTITLES_API + path, {
    ...options,
    headers: {
      "Api-Key": OPENSUBTITLES_API_KEY,
      "User-Agent": OPENSUBTITLES_USER_AGENT,
      "Accept": "application/json",
      ...(options.headers || {}),
    },
    signal: AbortSignal.timeout(15_000),
  });
  if (!response.ok) {
    const error = new Error(response.status === 429
      ? "OpenSubtitles rate limit reached. Please try again shortly."
      : response.status === 401 || response.status === 403
        ? "OpenSubtitles rejected the application credentials."
        : "OpenSubtitles request failed with HTTP " + response.status);
    error.status = response.status;
    throw error;
  }
  return response;
}

const SUBTITLE_LANGUAGE_CODES = {
  tamil: "ta", telugu: "te", hindi: "hi", malayalam: "ml",
  kannada: "kn", bengali: "bn", punjabi: "pa", marathi: "mr",
  english: "en", french: "fr", spanish: "es", german: "de",
  arabic: "ar", japanese: "ja", korean: "ko", chinese: "zh",
};

const subtitleImdbCache = new Map();
const SUBTITLE_IMDB_CACHE_TTL_MS = 6 * 60 * 60 * 1000;

async function tmdbFetchJson(path) {
  if (!TMDB_TOKEN) return null;
  const response = await fetch(TMDB_API + path, {
    headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
    signal: AbortSignal.timeout(8_000),
  });
  if (!response.ok) return null;
  return response.json();
}

async function resolveOpenSubtitlesMovieIdentity(title, year) {
  if (!TMDB_TOKEN || !/^(19|20)\d{2}$/.test(String(year || ""))) {
    return { imdbId: "", tmdbId: "", titles: [] };
  }
  const cacheKey = normaliseMovieTitle(title) + "|" + year;
  const cached = subtitleImdbCache.get(cacheKey);
  if (cached && cached.expiresAt > Date.now()) return cached.identity;
  try {
    const searchParams = new URLSearchParams({ query: title, year: String(year), include_adult: "false" });
    const search = await tmdbFetchJson("/search/movie?" + searchParams.toString());
    const match = findExactMovieIdentityMatch(search?.results, title, year);
    if (!match) {
      const identity = { imdbId: "", tmdbId: "", titles: [] };
      subtitleImdbCache.set(cacheKey, { identity, expiresAt: Date.now() + SUBTITLE_IMDB_CACHE_TTL_MS });
      return identity;
    }
    const [externalIds, alternatives] = await Promise.all([
      tmdbFetchJson("/movie/" + encodeURIComponent(match.id) + "/external_ids"),
      tmdbFetchJson("/movie/" + encodeURIComponent(match.id) + "/alternative_titles"),
    ]);
    const imdbId = /^tt\d{5,12}$/.test(String(externalIds?.imdb_id || "")) ? externalIds.imdb_id : "";
    const titles = [
      match.title,
      match.original_title,
      ...(Array.isArray(alternatives?.titles) ? alternatives.titles.map((item) => item?.title) : []),
    ].map((value) => String(value || "").trim()).filter(Boolean);
    const identity = {
      imdbId,
      tmdbId: /^\d+$/.test(String(match.id || "")) ? String(match.id) : "",
      titles: [...new Set(titles)],
    };
    subtitleImdbCache.set(cacheKey, { identity, expiresAt: Date.now() + SUBTITLE_IMDB_CACHE_TTL_MS });
    return identity;
  } catch {
    return { imdbId: "", tmdbId: "", titles: [] };
  }
}

async function searchOpenSubtitles({ title, year, language, imdbId }) {
  const identity = await resolveOpenSubtitlesMovieIdentity(title, year);
  const normalisedLanguage = String(language || "").trim().toLowerCase().replace(/[_-].*$/, "");
  const languageCode = SUBTITLE_LANGUAGE_CODES[normalisedLanguage] || normalisedLanguage;
  if (!languageCode) throw new Error("Choose a subtitle language before searching.");

  const attempts = buildSubtitleSearchAttempts({
    title, year, imdbId: imdbId || identity.imdbId, tmdbId: identity.tmdbId, aliases: identity.titles,
  });
  if (!attempts.length) throw new Error("Enter a movie title before searching.");

  const results = new Map();
  let upstreamTotal = 0;
  let attemptsUsed = 0;
  let unsupportedFileCount = 0;
  let filesSeen = 0;
  let unsupportedExtensionCount = 0;
  let invalidFileIdCount = 0;
  let entriesWithoutFiles = 0;
  const rejectedFileSamples = [];
  const attemptDiagnostics = [];
  for (const attempt of attempts) {
    let payload;
    let httpStatus = 200;
    try {
      const searchUrl = buildCanonicalSubtitleSearchUrl(OPENSUBTITLES_API + "/subtitles", languageCode, attempt);
      const response = await openSubtitlesFetch(searchUrl.replace(OPENSUBTITLES_API, ""));
      payload = await response.json();
    } catch (error) {
      httpStatus = Number(error?.status) || 0;
      attemptDiagnostics.push({ mode: attempt.mode, httpStatus, upstreamCount: 0, supportedFiles: 0 });
      if (httpStatus === 400) continue;
      throw error;
    }
    const data = Array.isArray(payload.data) ? payload.data : [];
    upstreamTotal = Math.max(upstreamTotal, Number(payload.total_count) || data.length);
    attemptsUsed += 1;
    let supportedCount = 0;
    for (const entry of data) {
      const attributes = entry?.attributes || {};
      const files = Array.isArray(attributes.files) ? attributes.files : [];
      if (files.length === 0) entriesWithoutFiles += 1;
      filesSeen += files.length;
      for (const file of files) {
        const fileName = String(file?.file_name || "").trim();
        const fileId = Number(file?.file_id);
        const hasSupportedExtension = /\.(srt|vtt|ass|ssa)$/i.test(fileName);
        const hasValidFileId = Number.isSafeInteger(fileId) && fileId > 0;
        if (!hasSupportedExtension) unsupportedExtensionCount += 1;
        if (!hasValidFileId) invalidFileIdCount += 1;
        if ((!hasSupportedExtension || !hasValidFileId) && rejectedFileSamples.length < 8) {
          rejectedFileSamples.push({
            fileName: fileName.slice(0, 120),
            fileIdType: typeof file?.file_id,
            fileIdPresent: file?.file_id !== undefined && file?.file_id !== null,
            reason: !hasSupportedExtension && !hasValidFileId ? "extension-and-id"
              : !hasSupportedExtension ? "extension" : "file-id",
          });
        }
      }
      const supported = supportedSubtitleFiles(files);
      unsupportedFileCount += files.length - supported.length;
      supportedCount += supported.length;
      for (const file of supported) {
        const fileId = Number(file.file_id);
        if (results.has(fileId)) continue;
        results.set(fileId, {
          id: String(entry.id || ""),
          fileId,
          fileName: String(file.file_name).trim(),
          release: String(attributes.release || ""),
          language: String(attributes.language || language),
          hearingImpaired: Boolean(attributes.hearing_impaired),
          foreignPartsOnly: Boolean(attributes.foreign_parts_only),
          machineTranslated: Boolean(attributes.machine_translated),
          downloadCount: Number(attributes.download_count) || 0,
          rating: Number(attributes.ratings) || 0,
          fps: Number(attributes.fps) || 0,
          uploadDate: String(attributes.upload_date || ""),
        });
      }
    }
    attemptDiagnostics.push({ mode: attempt.mode, httpStatus, upstreamCount: data.length, supportedFiles: supportedCount });
    if (results.size > 0) break;
  }
  console.info("[subtitles] file diagnostics", JSON.stringify({
    filesSeen,
    unsupportedFileCount,
    unsupportedExtensionCount,
    invalidFileIdCount,
    entriesWithoutFiles,
    rejectedFileSamples,
    supportedResults: results.size,
  }));
  return {
    totalCount: upstreamTotal,
    searchAttempts: attempts.length,
    completedAttempts: attemptDiagnostics.length,
    unsupportedFileCount,
    filesSeen,
    unsupportedExtensionCount,
    invalidFileIdCount,
    entriesWithoutFiles,
    rejectedFileSamples,
    attemptDiagnostics,
    results: [...results.values()].slice(0, 30),
  };
}

async function downloadOpenSubtitle(fileId) {
  const apiResponse = await openSubtitlesFetch("/download", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ file_id: fileId }),
  });
  const payload = await apiResponse.json();
  const link = String(payload.link || "");
  let parsed;
  try { parsed = new URL(link); } catch { throw new Error("OpenSubtitles returned an invalid download link."); }
  if (parsed.protocol !== "https:" || !(parsed.hostname === "opensubtitles.com" || parsed.hostname.endsWith(".opensubtitles.com"))) {
    throw new Error("OpenSubtitles returned an untrusted download host.");
  }
  const fileResponse = await fetch(parsed, { redirect: "follow", signal: AbortSignal.timeout(20_000) });
  if (!fileResponse.ok) throw new Error("Subtitle file download failed.");
  const bytes = new Uint8Array(await fileResponse.arrayBuffer());
  if (!bytes.length || bytes.length > MAX_SUBTITLE_BYTES) throw new Error("Subtitle file is empty or exceeds the 5 MB limit.");
  const fileName = String(payload.file_name || "subtitle.srt").replace(/[^a-zA-Z0-9._ -]/g, "_").slice(0, 120);
  return { fileName, contentBase64: Buffer.from(bytes).toString("base64"), remaining: Number(payload.remaining) || null };
}
const TMDB_API = "https://api.themoviedb.org/3";
const IMAGE_BASE = "https://image.tmdb.org/t/p";
const CACHE_TTL_MS = 24 * 60 * 60 * 1000;
const cache = new Map();
const inFlight = new Map();
const rateBuckets = new Map();

const LANGUAGE_LOCALES = {
  tamil: "ta-IN", telugu: "te-IN", hindi: "hi-IN", malayalam: "ml-IN",
  kannada: "kn-IN", bengali: "bn-IN", punjabi: "pa-IN", marathi: "mr-IN",
};

function sendJson(response, status, data, cacheControl = "no-store") {
  response.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "cache-control": cacheControl,
    "access-control-allow-origin": "*",
    "access-control-allow-methods": "GET, POST, OPTIONS",
    "access-control-allow-headers": "content-type",
    "x-content-type-options": "nosniff",
  });
  response.end(JSON.stringify(data));
}

function titleSimilarity(left, right) {
  const a = normaliseMovieTitle(left);
  const b = normaliseMovieTitle(right);
  if (!a || !b) return 0;
  if (a === b) return 1;
  // Normalized Levenshtein similarity tolerates small transliteration and
  // spelling differences such as "Baahubali" vs TMDB's "Bāhubali".
  let previous = Array.from({ length: b.length + 1 }, (_, index) => index);
  for (let i = 1; i <= a.length; i += 1) {
    const current = [i];
    for (let j = 1; j <= b.length; j += 1) {
      current[j] = Math.min(
        current[j - 1] + 1,
        previous[j] + 1,
        previous[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1),
      );
    }
    previous = current;
  }
  return 1 - previous[b.length] / Math.max(a.length, b.length);
}

function isRateLimited(ip) {
  const now = Date.now();
  const bucket = rateBuckets.get(ip);
  if (!bucket || now - bucket.startedAt >= 60_000) {
    rateBuckets.set(ip, { startedAt: now, count: 1 });
    return false;
  }
  bucket.count += 1;
  return bucket.count > 60;
}

async function findPlayerLabArtwork(movieId, primaryBackdropPath, preferredLanguage) {
  try {
    const url = new URL(TMDB_API + "/movie/" + encodeURIComponent(movieId) + "/images");
    const upstream = await fetch(url, {
      headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
      signal: AbortSignal.timeout(8_000),
    });
    if (!upstream.ok) throw new Error("TMDB Player Lab image lookup failed with HTTP " + upstream.status);
    const payload = await upstream.json();
    const backdrops = (Array.isArray(payload.backdrops) ? payload.backdrops : [])
      .filter((image) => image?.file_path && Number(image.width) >= 1000 && Number(image.height) >= 500)
      .sort((a, b) =>
        (Number(b.vote_average) || 0) - (Number(a.vote_average) || 0) ||
        (Number(b.vote_count) || 0) - (Number(a.vote_count) || 0) ||
        (Number(b.width) || 0) - (Number(a.width) || 0)
      );
    const alternate = backdrops.find((image) => image.file_path !== primaryBackdropPath);
    const logos = (Array.isArray(payload.logos) ? payload.logos : [])
      .filter((image) => image?.file_path && Number(image.width) >= 300)
      .sort((a, b) => {
        const rank = (image) => image.iso_639_1 === preferredLanguage ? 0 : image.iso_639_1 == null ? 1 : image.iso_639_1 === "en" ? 2 : 3;
        return rank(a) - rank(b) || (Number(b.vote_average) || 0) - (Number(a.vote_average) || 0) || (Number(b.width) || 0) - (Number(a.width) || 0);
      })[0];
    return {
      backgroundUrl: alternate ? IMAGE_BASE + "/w1280" + alternate.file_path : null,
      logoUrl: logos ? IMAGE_BASE + "/w780" + logos.file_path : null,
    };
  } catch (error) {
    console.warn("TMDB Player Lab artwork lookup failed", error instanceof Error ? error.message : error);
    return { backgroundUrl: null, logoUrl: null };
  }
}

async function findMovieStill(movieId) {
  try {
    const url = new URL(TMDB_API + "/movie/" + encodeURIComponent(movieId) + "/images");
    // Do not restrict image languages here. Regional films often have only
    // Tamil/Telugu/Hindi-tagged backdrops; filtering to en,null can hide every
    // genuine landscape still and leave the app with no featured artwork.
    // The /images endpoint returns backdrops separately from portrait posters.
    const upstream = await fetch(url, {
      headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
      signal: AbortSignal.timeout(8_000),
    });
    if (!upstream.ok) throw new Error("TMDB image lookup failed with HTTP " + upstream.status);
    const payload = await upstream.json();
    const stills = Array.isArray(payload.backdrops) ? payload.backdrops : [];
    const best = stills
      .filter((image) => image && image.file_path && Number(image.width) >= 1000 && Number(image.height) >= 500)
      .sort((a, b) =>
        (Number(b.vote_average) || 0) - (Number(a.vote_average) || 0) ||
        (Number(b.vote_count) || 0) - (Number(a.vote_count) || 0) ||
        (Number(b.width) || 0) - (Number(a.width) || 0)
      )[0];
    // Only use a frame from the movie's dedicated backdrops collection.
    // Search-result backdrop_path can be generic promotional artwork, so leave
    // backgroundUrl empty and let Android fall back to the verified movie poster.
    return best?.file_path || null;
  } catch (error) {
    console.warn("TMDB still lookup failed; Android will fall back to the verified poster", error instanceof Error ? error.message : error);
    return null;
  }
}

const VIDEO_LANGUAGE_CODES = {
  tamil: "ta", telugu: "te", hindi: "hi", malayalam: "ml",
  kannada: "kn", bengali: "bn", punjabi: "pa", marathi: "mr",
};

async function findMovieTrailer(movieId, originalLanguage) {
  try {
    const url = new URL(TMDB_API + "/movie/" + encodeURIComponent(movieId) + "/videos");
    // Trailer language should follow the matched film's original language,
    // not the Einthusan board it appears under (which may be a dubbed edition).
    const videoLanguage = VIDEO_LANGUAGE_CODES[String(originalLanguage ?? "").toLowerCase()] ||
      (Object.values(VIDEO_LANGUAGE_CODES).includes(String(originalLanguage ?? "").toLowerCase())
        ? String(originalLanguage).toLowerCase() : null);
    // Request the film's original regional-language trailers as well as English
    // and language-neutral uploads. The previous en,null filter excluded most
    // Tamil/Telugu/Hindi trailers before the app could attempt playback.
    url.searchParams.set("language", videoLanguage ? videoLanguage + "-IN" : "en-US");
    url.searchParams.set("include_video_language", [videoLanguage, "en", "null"].filter(Boolean).join(","));
    const upstream = await fetch(url, {
      headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
      signal: AbortSignal.timeout(8_000),
    });
    if (!upstream.ok) throw new Error("TMDB video lookup failed with HTTP " + upstream.status);
    const payload = await upstream.json();
    const eligible = (Array.isArray(payload.results) ? payload.results : [])
      .filter((video) => video && video.site === "YouTube" &&
        (video.type === "Trailer" || video.type === "Teaser") &&
        /^[A-Za-z0-9_-]{11}$/.test(String(video.key || "")));
    // Never use featurettes, clips, fan edits, or unrelated video types.
    eligible.sort((a, b) =>
      (Number(Boolean(b.official)) - Number(Boolean(a.official))) ||
      ((a.type === "Trailer" ? 0 : 1) - (b.type === "Trailer" ? 0 : 1)) ||
      (Number(b.size || 0) - Number(a.size || 0))
    );
    return eligible[0]?.key || null;
  } catch (error) {
    console.warn("TMDB trailer lookup failed; retaining artwork", error instanceof Error ? error.message : error);
    return null;
  }
}

async function searchMovie(item) {
  const title = item.title.trim().slice(0, 160);
  const year = String(item.year ?? "").match(/^(19|20)\d{2}$/)?.[0];
  const language = LANGUAGE_LOCALES[String(item.language ?? "").toLowerCase()] ?? "en-US";

  const searchDiagnostics = [];
  async function search(locale) {
    const url = new URL(TMDB_API + "/search/movie");
    url.searchParams.set("query", title);
    url.searchParams.set("include_adult", "false");
    url.searchParams.set("language", locale);
    if (year) url.searchParams.set("year", year);
    const upstream = await fetch(url, {
      headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
      signal: AbortSignal.timeout(12_000),
    });
    if (!upstream.ok) {
      if (upstream.status === 401 || upstream.status === 403) throw new Error("TMDB rejected the API Read Access Token.");
      if (upstream.status === 429) throw new Error("TMDB rate limit reached; retry later.");
      throw new Error("TMDB search failed with HTTP " + upstream.status);
    }
    const payload = await upstream.json();
    const found = Array.isArray(payload.results) ? payload.results : [];
    searchDiagnostics.push({ locale, resultCount: found.length });
    return found;
  }

  // Search both the requested locale and English. A localized search can return
  // unrelated/partial results, so checking only for an empty result list can
  // incorrectly suppress a valid English-language artwork match.
  let results = await search(language);
  if (language !== "en-US") results = results.concat(await search("en-US"));

  const wantedYear = year ? Number(year) : null;
  const expectedOriginalLanguage = VIDEO_LANGUAGE_CODES[String(item.language ?? "").toLowerCase()] || null;
  const ranked = results
    .filter((movie) => movie && (movie.poster_path || movie.backdrop_path))
    .map((movie) => {
      const similarity = Math.max(
        titleSimilarity(String(movie.title ?? ""), title),
        titleSimilarity(String(movie.original_title ?? ""), title),
      );
      const accepted = isConfidentMovieMatch(movie, {
        similarity,
        year: wantedYear,
        language: item.language,
      });
      return { movie, similarity, accepted };
    })
    // Reject uncertain results before ranking. Among confident multilingual
    // matches, prefer the requested original language before image availability.
    .filter((candidate) => candidate.accepted)
    .sort((a, b) => compareMovieCandidates(a, b, expectedOriginalLanguage));

  const best = ranked[0];
  const match = best?.movie;
  console.info("TMDB artwork search", JSON.stringify({
    title, year: year ?? null, requestedLocale: language, searches: searchDiagnostics,
    imageCandidates: ranked.length,
    topCandidates: ranked.slice(0, 3).map(({ movie, similarity }) => ({
      title: movie.title, originalTitle: movie.original_title,
      releaseDate: movie.release_date, originalLanguage: movie.original_language, titleSimilarity: Number(similarity.toFixed(3)),
      hasPoster: Boolean(movie.poster_path), hasBackdrop: Boolean(movie.backdrop_path), originalLanguageMatch: movie.original_language === expectedOriginalLanguage,
    })),
    matched: Boolean(match),
  }));
  // Use only a high-quality frame/still from TMDB's dedicated movie images
  // collection. Do not substitute search-result backdrop artwork: Android applies
  // the explicit fallback order of verified still, verified poster, then dark.
  const [backdropPath, trailerId] = match
    ? await Promise.all([
      findMovieStill(match.id),
      item.includeTrailer ? findMovieTrailer(match.id, match.original_language || item.language) : Promise.resolve(null),
    ])
    : [null, null];
  const playerLabArtwork = match && item.includePlayerLabAssets
    ? await findPlayerLabArtwork(match.id, backdropPath, VIDEO_LANGUAGE_CODES[String(item.language ?? "").toLowerCase()] || null)
    : { backgroundUrl: null, logoUrl: null };
  return {
    id: item.id,
    posterUrl: match?.poster_path ? IMAGE_BASE + "/w500" + match.poster_path : null,
    backgroundUrl: backdropPath ? IMAGE_BASE + "/w1280" + backdropPath : null,
    playerLabBackgroundUrl: playerLabArtwork.backgroundUrl,
    logoUrl: playerLabArtwork.logoUrl,
    // TMDB original language is a stronger signal than the catalogue request path,
    // which can contain dubbed/re-listed films from another language.
    languageCode: match?.original_language || null,
    trailerId,
  };
}


// Separate credits lookup: deliberately does not alter the artwork route or
// require poster/backdrop availability for a confident movie match.
const creditsCache = new Map();
let rahmanAuditJob = null;
let rahmanAllAuditJob = null;
const RAHMAN_TMDB_PERSON_ID = "5288";

async function findMovieCredits(item) {
  const title = item.title.trim().slice(0, 160);
  const year = String(item.year ?? "").match(/^(19|20)\d{2}$/)?.[0];
  const language = LANGUAGE_LOCALES[String(item.language ?? "").toLowerCase()] ?? "en-US";

  async function search(locale) {
    const url = new URL(TMDB_API + "/search/movie");
    url.searchParams.set("query", title);
    url.searchParams.set("include_adult", "false");
    url.searchParams.set("language", locale);
    if (year) url.searchParams.set("year", year);
    const upstream = await fetch(url, {
      headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
      signal: AbortSignal.timeout(12_000),
    });
    if (!upstream.ok) {
      if (upstream.status === 401 || upstream.status === 403) throw new Error("TMDB rejected the API Read Access Token.");
      if (upstream.status === 429) throw new Error("TMDB rate limit reached; retry later.");
      throw new Error("TMDB search failed with HTTP " + upstream.status);
    }
    const payload = await upstream.json();
    return Array.isArray(payload.results) ? payload.results : [];
  }

  let results = await search(language);
  if (language !== "en-US") results = results.concat(await search("en-US"));
  const wantedYear = year ? Number(year) : null;
  const expectedOriginalLanguage = VIDEO_LANGUAGE_CODES[String(item.language ?? "").toLowerCase()] || null;
  const ranked = results
    .filter(Boolean)
    .map((movie) => {
      const similarity = Math.max(
        titleSimilarity(String(movie.title ?? ""), title),
        titleSimilarity(String(movie.original_title ?? ""), title),
      );
      return {
        movie,
        similarity,
        accepted: isConfidentMovieMatch(movie, { similarity, year: wantedYear, language: item.language }),
      };
    })
    .filter((candidate) => candidate.accepted)
    .sort((a, b) => compareMovieCandidates(a, b, expectedOriginalLanguage));

  const match = ranked[0]?.movie;
  if (!match) {
    return { matched: false, requested: { title, year: year ?? null, language: item.language || null }, movie: null, musicCredits: [] };
  }

  const creditsUrl = new URL(TMDB_API + "/movie/" + encodeURIComponent(match.id) + "/credits");
  const upstream = await fetch(creditsUrl, {
    headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
    signal: AbortSignal.timeout(12_000),
  });
  if (!upstream.ok) {
    if (upstream.status === 429) throw new Error("TMDB rate limit reached; retry later.");
    throw new Error("TMDB credits lookup failed with HTTP " + upstream.status);
  }
  const payload = await upstream.json();
  return {
    matched: true,
    requested: { title, year: year ?? null, language: item.language || null },
    movie: {
      id: String(match.id),
      title: String(match.title || ""),
      originalTitle: String(match.original_title || ""),
      releaseDate: String(match.release_date || ""),
      originalLanguage: String(match.original_language || ""),
    },
    musicCredits: selectMusicCredits(payload.crew),
  };
}

async function cachedCreditsLookup(item) {
  const key = [item.title, item.year ?? "", item.language ?? ""].join("|").toLocaleLowerCase();
  const hit = creditsCache.get(key);
  if (hit && hit.expiresAt > Date.now()) return hit.value;
  const value = await findMovieCredits(item);
  // Cache confident matches only. No-match responses can be retried if TMDB
  // indexing changes or a transient search omission occurs.
  if (value.matched) {
    creditsCache.set(key, { value, expiresAt: Date.now() + CACHE_TTL_MS });
    if (creditsCache.size > 1000) creditsCache.delete(creditsCache.keys().next().value);
  }
  return value;
}

async function cachedLookup(item) {
  const key = [item.title, item.year ?? "", item.language ?? "", item.includeTrailer ? "trailer" : "artwork", item.includePlayerLabAssets ? "player-lab" : "standard"].join("|").toLocaleLowerCase();
  const hit = cache.get(key);
  if (hit && hit.expiresAt > Date.now()) return { ...hit.value, id: item.id };
  if (inFlight.has(key)) return { ...(await inFlight.get(key)), id: item.id };

  const lookup = searchMovie(item).then((value) => {
    // Cache only successful artwork matches. A no-match may be transient or
    // caused by an incomplete search and should be eligible for a fresh retry.
    if (value.posterUrl || value.backgroundUrl || value.playerLabBackgroundUrl || value.logoUrl || value.trailerId) {
      cache.set(key, { value, expiresAt: Date.now() + CACHE_TTL_MS });
      if (cache.size > 1000) cache.delete(cache.keys().next().value);
    }
    return value;
  }).finally(() => inFlight.delete(key));
  inFlight.set(key, lookup);
  return { ...(await lookup), id: item.id };
}


const DISCOVERY_DIRECTORS = [
  "Alfred Hitchcock", "Brian De Palma", "Christopher Nolan", "David Fincher",
  "David Lynch", "Denis Villeneuve", "Martin Scorsese", "Steven Spielberg",
  "S. S. Rajamouli", "Mani Ratnam", "Shankar", "Lokesh Kanagaraj",
  "Sanjay Leela Bhansali", "Gautham Vasudev Menon",
];
const DISCOVERY_ACTORS = [
  "Rajinikanth", "Kamal Haasan", "Vijay", "Ajith Kumar", "Suriya",
  "Dhanush", "Vikram", "Mohanlal", "Mammootty", "Allu Arjun",
  "Mahesh Babu", "Prabhas", "Shah Rukh Khan", "Aamir Khan",
];

async function searchPerson(name, locale) {
  const url = new URL(TMDB_API + "/search/person");
  url.searchParams.set("query", name);
  url.searchParams.set("language", locale);
  const upstream = await fetch(url, {
    headers: { authorization: "Bearer " + TMDB_TOKEN, accept: "application/json" },
    signal: AbortSignal.timeout(9000),
  });
  if (!upstream.ok) throw new Error("TMDB people search HTTP " + upstream.status);
  const payload = await upstream.json();
  const person = (Array.isArray(payload.results) ? payload.results : [])
    .filter((item) => item && item.profile_path)
    .sort((a, b) => (Number(b.popularity) || 0) - (Number(a.popularity) || 0))[0];
  if (!person) return null;
  return {
    id: String(person.id),
    name: String(person.name || name),
    knownFor: String(person.known_for_department || ""),
    profileUrl: IMAGE_BASE + "/w500" + person.profile_path,
  };
}

async function discoveryPeople(kind, language) {
  const locale = LANGUAGE_LOCALES[String(language || "").toLowerCase()] || "en-US";
  const names = kind === "directors" ? DISCOVERY_DIRECTORS : DISCOVERY_ACTORS;
  const results = await Promise.all(names.map((name) => searchPerson(name, locale).catch(() => null)));
  return results.filter(Boolean).filter((person, index, all) =>
    all.findIndex((candidate) => candidate.id === person.id) === index
  );
}


async function runRahmanTamilAudit(job) {
  const results = [];
  let cursor = 0;
  const worker = async () => {
    while (cursor < rahmanTamilAuditInput.length) {
      const index = cursor++;
      const item = rahmanTamilAuditInput[index];
      try {
        const result = await findMovieCredits({ title: item.title, year: item.year, language: "Tamil" });
        const rahmanCredits = result.musicCredits.filter((credit) => credit.personId === RAHMAN_TMDB_PERSON_ID);
        results[index] = {
          movieId: item.movieId, title: item.title, year: item.year, sourceUrl: item.sourceUrl,
          matched: result.matched, tmdbMovie: result.movie,
          musicCredits: result.musicCredits, rahmanMatch: rahmanCredits.length > 0,
          rahmanCredits,
        };
      } catch (error) {
        results[index] = { movieId: item.movieId, title: item.title, year: item.year, sourceUrl: item.sourceUrl,
          matched: false, error: error instanceof Error ? error.message : String(error), rahmanMatch: false };
      }
      job.processed += 1;
      if (job.processed % 25 === 0 || job.processed === rahmanTamilAuditInput.length) {
        job.progressUpdatedAt = new Date().toISOString();
      }
      // Keep the upstream request rate deliberately conservative.
      await new Promise((resolve) => setTimeout(resolve, 180));
    }
  };
  try {
    await Promise.all(Array.from({ length: 3 }, () => worker()));
    job.results = results;
    job.summary = {
      totalAuditMovies: rahmanTamilAuditInput.length,
      processed: job.processed,
      confidentTmdbMatches: results.filter((r) => r?.matched).length,
      confirmedRahmanMovies: results.filter((r) => r?.rahmanMatch).length,
      matchedWithoutRahmanCredit: results.filter((r) => r?.matched && !r?.rahmanMatch).length,
      unmatched: results.filter((r) => !r?.matched && !r?.error).length,
      lookupErrors: results.filter((r) => Boolean(r?.error)).length,
      uniqueConfirmedEinthusanMovieIds: new Set(results.filter((r) => r?.rahmanMatch).map((r) => r.movieId)).size,
      tmdbPersonId: RAHMAN_TMDB_PERSON_ID,
    };
    job.status = "completed";
  } catch (error) {
    job.status = "failed";
    job.error = error instanceof Error ? error.message : String(error);
  } finally {
    job.finishedAt = new Date().toISOString();
  }
}


async function runRahmanAllAudit(job) {
  const results = new Array(dailyAuditCreditsInput.length);
  let cursor = 0;
  const retryLookup = async (item) => {
    let lastError;
    for (let attempt = 0; attempt < 5; attempt += 1) {
      try {
        return await findMovieCredits(item);
      } catch (error) {
        lastError = error;
        const message = error instanceof Error ? error.message : String(error);
        const retryable = /rate limit|HTTP 5\d\d|fetch failed|timed out|timeout/i.test(message);
        if (!retryable || attempt === 4) break;
        const delay = /rate limit/i.test(message) ? 5000 * (attempt + 1) : 1500 * (attempt + 1);
        await new Promise((resolve) => setTimeout(resolve, delay));
      }
    }
    throw lastError || new Error("TMDB lookup failed.");
  };
  const worker = async () => {
    while (cursor < dailyAuditCreditsInput.length) {
      const index = cursor++;
      const item = dailyAuditCreditsInput[index];
      try {
        const result = await retryLookup(item);
        const rahmanCredits = result.musicCredits.filter((credit) => credit.personId === RAHMAN_TMDB_PERSON_ID);
        results[index] = {
          movieId: item.movieId, title: item.title, year: item.year, language: item.language,
          sourceUrl: item.sourceUrl, matched: result.matched, tmdbMovie: result.movie,
          musicCredits: result.musicCredits, rahmanMatch: rahmanCredits.length > 0, rahmanCredits,
        };
      } catch (error) {
        results[index] = {
          movieId: item.movieId, title: item.title, year: item.year, language: item.language,
          sourceUrl: item.sourceUrl, matched: false,
          error: error instanceof Error ? error.message : String(error), rahmanMatch: false,
        };
      }
      job.processed += 1;
      job.progressUpdatedAt = new Date().toISOString();
      if (job.processed % 100 === 0 || job.processed === dailyAuditCreditsInput.length) {
        job.partialResults = results.filter(Boolean);
        job.lastCheckpoint = job.processed;
      }
      // Two workers and a pause keep the full multilingual pass below TMDB's
      // practical request ceiling; retryable upstream failures use backoff.
      await new Promise((resolve) => setTimeout(resolve, 350));
    }
  };
  try {
    await Promise.all(Array.from({ length: 2 }, () => worker()));
    job.results = results;
    job.partialResults = undefined;
    const byLanguage = {};
    for (const language of Object.keys(LANGUAGE_LOCALES)) {
      const rows = results.filter((row) => row?.language === language);
      byLanguage[language] = {
        totalAuditMovies: rows.length,
        confidentTmdbMatches: rows.filter((row) => row.matched).length,
        confirmedRahmanMovies: rows.filter((row) => row.rahmanMatch).length,
        matchedWithoutRahmanCredit: rows.filter((row) => row.matched && !row.rahmanMatch).length,
        unmatched: rows.filter((row) => !row.matched && !row.error).length,
        lookupErrors: rows.filter((row) => Boolean(row.error)).length,
        uniqueConfirmedEinthusanMovieIds: new Set(rows.filter((row) => row.rahmanMatch).map((row) => row.movieId)).size,
      };
    }
    job.summary = {
      totalAuditRecords: dailyAuditCreditsInput.length,
      uniqueEinthusanMovieIds: new Set(dailyAuditCreditsInput.map((row) => row.movieId)).size,
      processed: job.processed,
      confidentTmdbMatches: results.filter((row) => row?.matched).length,
      confirmedRahmanMovies: results.filter((row) => row?.rahmanMatch).length,
      matchedWithoutRahmanCredit: results.filter((row) => row?.matched && !row?.rahmanMatch).length,
      unmatched: results.filter((row) => !row?.matched && !row?.error).length,
      lookupErrors: results.filter((row) => Boolean(row?.error)).length,
      uniqueConfirmedEinthusanMovieIds: new Set(results.filter((row) => row?.rahmanMatch).map((row) => row.movieId)).size,
      tmdbPersonId: RAHMAN_TMDB_PERSON_ID,
      byLanguage,
    };
    job.status = "completed";
  } catch (error) {
    job.status = "failed";
    job.error = error instanceof Error ? error.message : String(error);
  } finally {
    job.finishedAt = new Date().toISOString();
  }
}


const server = createServer(async (request, response) => {
  if (request.method === "OPTIONS") {
    response.writeHead(204, {
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "GET, OPTIONS",
      "access-control-allow-headers": "content-type",
    });
    return response.end();
  }

  const url = new URL(request.url || "/", "http://localhost");
  if (request.method === "GET" && url.pathname === "/health") {
    return sendJson(response, 200, { ok: true, service: "einthusantv-live-artwork", tmdbConfigured: Boolean(TMDB_TOKEN), version: process.env.RENDER_GIT_COMMIT || "local" });
  }
  if (!((request.method === "GET" && ["/v1/subtitles/search", "/v1/artwork", "/v1/discovery/people", "/v1/credits", "/v1/audit/rahman-tamil/start", "/v1/audit/rahman-tamil/status", "/v1/audit/rahman-tamil/result", "/v1/audit/rahman-all/start", "/v1/audit/rahman-all/status", "/v1/audit/rahman-all/result", "/v1/audit/rahman-all/start", "/v1/audit/rahman-all/status", "/v1/audit/rahman-all/result"].includes(url.pathname)) || (request.method === "POST" && url.pathname === "/v1/subtitles/download"))) {
    return sendJson(response, 404, { error: "Not found" });
  }
  if (url.pathname === "/v1/subtitles/search" && request.method === "GET") {
    const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
    if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many subtitle requests. Please retry shortly." });
    const title = (url.searchParams.get("title") || "").trim().slice(0, 160);
    const year = String(url.searchParams.get("year") || "").match(/^(19|20)\d{2}$/)?.[0] || "";
    const language = (url.searchParams.get("language") || "").trim().slice(0, 30);
    const imdbId = (url.searchParams.get("imdb_id") || "").replace(/^tt/i, "");
    if (!title || !language) return sendJson(response, 400, { error: "Title and subtitle language are required." });
    try {
      const result = await searchOpenSubtitles({ title, year, language, imdbId });
      return sendJson(response, 200, result, "no-store");
    } catch (error) {
      console.error("OpenSubtitles search failed:", error instanceof Error ? error.message : "unknown error");
      return sendJson(response, 502, { error: error instanceof Error ? error.message : "Subtitle search failed." });
    }
  }

  if (url.pathname === "/v1/subtitles/download" && request.method === "POST") {
    const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
    if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many subtitle requests. Please retry shortly." });
    let raw = "";
    try {
      for await (const chunk of request) {
        raw += chunk.toString("utf8");
        if (raw.length > 4096) return sendJson(response, 413, { error: "Request body too large." });
      }
      const body = JSON.parse(raw || "{}");
      const fileId = Number(body.fileId);
      if (!Number.isSafeInteger(fileId) || fileId <= 0) return sendJson(response, 400, { error: "A valid subtitle fileId is required." });
      const result = await downloadOpenSubtitle(fileId);
      return sendJson(response, 200, result, "no-store");
    } catch (error) {
      console.error("OpenSubtitles download failed:", error instanceof Error ? error.message : "unknown error");
      return sendJson(response, 502, { error: error instanceof Error ? error.message : "Subtitle download failed." });
    }
  }

  if (!TMDB_TOKEN) return sendJson(response, 503, { error: "Artwork service is not configured." });



  if (url.pathname.startsWith("/v1/audit/rahman-all/")) {
    const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
    if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many audit requests. Please retry shortly." });
    if (request.method === "GET" && url.pathname === "/v1/audit/rahman-all/start" && url.searchParams.get("confirm") === "run") {
      if (rahmanAllAuditJob) return sendJson(response, 409, { error: "The full multilingual Rahman audit has already been started on this service instance.", status: rahmanAllAuditJob.status });
      rahmanAllAuditJob = {
        status: "running", total: dailyAuditCreditsInput.length, processed: 0,
        startedAt: new Date().toISOString(), progressUpdatedAt: new Date().toISOString(),
        sourceCatalogueSha: "3c245a1dc475fd40ac08957b2bb46c116cde1356",
        languages: Object.keys(LANGUAGE_LOCALES),
      };
      void runRahmanAllAudit(rahmanAllAuditJob);
      return sendJson(response, 202, {
        accepted: true, status: rahmanAllAuditJob.status, total: rahmanAllAuditJob.total,
        statusUrl: "/v1/audit/rahman-all/status", resultUrl: "/v1/audit/rahman-all/result",
      });
    }
    if (request.method === "GET" && url.pathname === "/v1/audit/rahman-all/status") {
      if (!rahmanAllAuditJob) return sendJson(response, 404, { error: "Audit has not been started." });
      const { results, partialResults, ...status } = rahmanAllAuditJob;
      return sendJson(response, 200, { ...status, checkpointedResults: partialResults?.length || 0 });
    }
    if (request.method === "GET" && url.pathname === "/v1/audit/rahman-all/result") {
      if (!rahmanAllAuditJob || rahmanAllAuditJob.status !== "completed") {
        return sendJson(response, 409, {
          error: "Full audit results are not ready.", status: rahmanAllAuditJob?.status || "not_started",
          processed: rahmanAllAuditJob?.processed || 0, total: rahmanAllAuditJob?.total || dailyAuditCreditsInput.length,
        });
      }
      return sendJson(response, 200, { summary: rahmanAllAuditJob.summary, results: rahmanAllAuditJob.results }, "no-store");
    }
  }


  if (url.pathname.startsWith("/v1/audit/rahman-tamil/")) {
    const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
    if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many audit requests. Please retry shortly." });
    if (request.method === "GET" && url.pathname === "/v1/audit/rahman-tamil/start" && url.searchParams.get("confirm") === "run") {
      if (rahmanAuditJob) return sendJson(response, 409, { error: "The one-time Tamil Rahman audit has already been started on this service instance.", status: rahmanAuditJob.status });
      rahmanAuditJob = { status: "running", total: rahmanTamilAuditInput.length, processed: 0, startedAt: new Date().toISOString(), progressUpdatedAt: new Date().toISOString() };
      void runRahmanTamilAudit(rahmanAuditJob);
      return sendJson(response, 202, { accepted: true, status: rahmanAuditJob.status, total: rahmanAuditJob.total, statusUrl: "/v1/audit/rahman-tamil/status", resultUrl: "/v1/audit/rahman-tamil/result" });
    }
    if (request.method === "GET" && url.pathname === "/v1/audit/rahman-tamil/status") {
      if (!rahmanAuditJob) return sendJson(response, 404, { error: "Audit has not been started." });
      const { results, ...status } = rahmanAuditJob;
      return sendJson(response, 200, status);
    }
    if (request.method === "GET" && url.pathname === "/v1/audit/rahman-tamil/result") {
      if (!rahmanAuditJob || rahmanAuditJob.status !== "completed") return sendJson(response, 409, { error: "Audit results are not ready.", status: rahmanAuditJob?.status || "not_started", processed: rahmanAuditJob?.processed || 0, total: rahmanAuditJob?.total || rahmanTamilAuditInput.length });
      return sendJson(response, 200, { summary: rahmanAuditJob.summary, results: rahmanAuditJob.results }, "no-store");
    }
  }

  if (url.pathname === "/v1/credits") {
    const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
    if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many credits requests. Please retry shortly." });
    const item = {
      title: (url.searchParams.get("title") ?? "").slice(0, 160),
      year: url.searchParams.get("year"),
      language: url.searchParams.get("language") || "Tamil",
    };
    if (!item.title.trim()) return sendJson(response, 400, { error: "The title query parameter is required." });
    try {
      const result = await cachedCreditsLookup(item);
      return sendJson(response, 200, result, "no-store");
    } catch (error) {
      console.error("TMDB credits lookup failed:", error);
      return sendJson(response, 502, { error: error instanceof Error ? error.message : "TMDB credits lookup failed." });
    }
  }
  if (url.pathname === "/v1/discovery/people") {
    const kind = url.searchParams.get("kind") === "directors" ? "directors" : "actors";
    const language = url.searchParams.get("language") || "All";
    const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
    if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many discovery requests. Please retry shortly." });
    try {
      const people = await discoveryPeople(kind, language);
      return sendJson(response, 200, { kind, language, people }, "public, max-age=86400");
    } catch (error) {
      console.error("People discovery failed:", error);
      return sendJson(response, 502, { error: "People discovery is temporarily unavailable." });
    }
  }

  const ip = request.headers["x-forwarded-for"]?.split(",")[0]?.trim() || request.socket.remoteAddress || "unknown";
  if (isRateLimited(ip)) return sendJson(response, 429, { error: "Too many artwork requests. Please retry shortly." });

  const item = {
    id: (url.searchParams.get("id") ?? "").slice(0, 200),
    title: (url.searchParams.get("title") ?? "").slice(0, 160),
    year: url.searchParams.get("year"),
    language: url.searchParams.get("language"),
    includeTrailer: url.searchParams.get("includeTrailer") !== "false",
    includePlayerLabAssets: url.searchParams.get("playerLab") === "true",
  };
  if (!item.id || !item.title.trim()) {
    return sendJson(response, 400, { error: "Both id and title query parameters are required." });
  }

  try {
    const result = await cachedLookup(item);
    return sendJson(response, 200, result, "public, max-age=86400");
  } catch (error) {
    console.error("Artwork lookup failed:", error);
    return sendJson(response, 502, { error: error instanceof Error ? error.message : "Artwork lookup failed." });
  }
});

server.listen(PORT, "0.0.0.0", () => {
  console.log("EinthusanTV live artwork API listening on port " + PORT);
});
