const IMDB_NUMERIC_PATTERN = /^\d{5,12}$/;
const YEAR_PATTERN = /^(19|20)\d{2}$/;

export function buildSubtitleSearchAttempts({ title, year, imdbId }) {
  const cleanTitle = String(title || "").trim().slice(0, 160);
  const cleanYear = YEAR_PATTERN.test(String(year || "")) ? String(year) : "";
  const imdbNumeric = String(imdbId || "").replace(/^tt/i, "").replace(/^0+(?=\d)/, "");
  const cleanImdb = IMDB_NUMERIC_PATTERN.test(imdbNumeric) ? imdbNumeric : "";
  const attempts = [];
  const add = (query, withYear, withImdb) => {
    if (!query && !withImdb) return;
    const attempt = { query: query || "", year: withYear ? cleanYear : "", imdbId: withImdb ? cleanImdb : "" };
    const key = JSON.stringify(attempt);
    if (!attempts.some((item) => JSON.stringify(item) === key)) attempts.push(attempt);
  };
  add(cleanTitle, Boolean(cleanYear), Boolean(cleanImdb));
  add(cleanTitle, Boolean(cleanYear), false);
  if (cleanYear) add(cleanTitle, false, false);
  if (cleanImdb) add("", false, true);
  return attempts;
}

export function buildCanonicalSubtitleSearchUrl(baseUrl, languageCode, attempt) {
  const values = { languages: String(languageCode || "").trim().toLowerCase() };
  if (attempt.imdbId) values.imdb_id = String(attempt.imdbId).replace(/^0+(?=\d)/, "");
  if (attempt.query) values.query = String(attempt.query).trim().toLowerCase();
  if (attempt.year) values.year = String(attempt.year);
  const params = new URLSearchParams();
  Object.keys(values).sort().forEach((key) => params.set(key, values[key]));
  return baseUrl + "?" + params.toString();
}

export function supportedSubtitleFiles(files) {
  if (!Array.isArray(files)) return [];
  return files.filter((file) => {
    const name = String(file?.file_name || "").trim();
    const id = Number(file?.file_id);
    return /\.(srt|vtt)$/i.test(name) && Number.isSafeInteger(id) && id > 0;
  });
}
