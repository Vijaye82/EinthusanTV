const IMDB_NUMERIC_PATTERN = /^\d{5,12}$/;
const TMDB_NUMERIC_PATTERN = /^\d{1,12}$/;
const YEAR_PATTERN = /^(19|20)\d{2}$/;

export function buildSubtitleSearchAttempts({ title, year, imdbId, tmdbId, aliases = [] }) {
  const cleanTitle = String(title || "").trim().slice(0, 160);
  const cleanYear = YEAR_PATTERN.test(String(year || "")) ? String(year) : "";
  const imdbNumeric = String(imdbId || "").replace(/^tt/i, "").replace(/^0+(?=\d)/, "");
  const cleanImdb = IMDB_NUMERIC_PATTERN.test(imdbNumeric) ? imdbNumeric : "";
  const cleanTmdb = String(tmdbId || "").replace(/^0+(?=\d)/, "");
  const validTmdb = TMDB_NUMERIC_PATTERN.test(cleanTmdb) ? cleanTmdb : "";
  const titles = [...new Set([cleanTitle, ...aliases]
    .map((value) => String(value || "").trim().slice(0, 160))
    .filter((value) => value.length >= 3))];
  const attempts = [];
  const seen = new Set();
  const add = (mode, query = "", withYear = false) => {
    const attempt = { mode, query, year: withYear ? cleanYear : "", imdbId: "", tmdbId: "" };
    if (mode === "imdb") attempt.imdbId = cleanImdb;
    if (mode === "tmdb") attempt.tmdbId = validTmdb;
    const key = JSON.stringify(attempt);
    if (seen.has(key)) return;
    seen.add(key);
    attempts.push(attempt);
  };
  if (cleanImdb) add("imdb");
  if (validTmdb) add("tmdb");
  for (const candidate of titles) {
    if (cleanYear) add("title-year", candidate, true);
    if (cleanYear) add("release-name", cleanYear + " - " + candidate);
    add("title", candidate);
  }
  return attempts;
}

export function buildCanonicalSubtitleSearchUrl(baseUrl, languageCode, attempt) {
  const values = { languages: String(languageCode || "").trim().toLowerCase() };
  if (attempt.imdbId) values.imdb_id = String(attempt.imdbId).replace(/^0+(?=\d)/, "");
  if (attempt.tmdbId) {
    values.tmdb_id = String(attempt.tmdbId).replace(/^0+(?=\d)/, "");
    values.type = "movie";
  }
  if (attempt.query) values.query = String(attempt.query).trim().toLowerCase();
  if (attempt.year && attempt.query) values.year = String(attempt.year);
  const params = new URLSearchParams();
  Object.keys(values).sort().forEach((key) => params.set(key, values[key]));
  return baseUrl + "?" + params.toString();
}

export function supportedSubtitleFiles(files) {
  if (!Array.isArray(files)) return [];
  return files.filter((file) => {
    const id = Number(file?.file_id);
    // OpenSubtitles file_name is often a release label without an extension.
    // A positive file_id is the authoritative downloadable file reference;
    // validate the actual format after /download returns its filename.
    return Number.isSafeInteger(id) && id > 0;
  });
}
