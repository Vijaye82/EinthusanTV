export const EXPECTED_ORIGINAL_LANGUAGES = {
  tamil: "ta", telugu: "te", hindi: "hi", malayalam: "ml",
  kannada: "kn", bengali: "bn", punjabi: "pa", marathi: "mr",
};

// Canonicalise equivalent conjunction spellings before title comparison.
// This is deliberately symmetric: either catalogue may use "&" or "and".
export function normaliseMovieTitle(value) {
  return String(value ?? "").trim().normalize("NFKD").replace(/\p{M}/gu, "")
    .toLocaleLowerCase().replace(/&/gu, " and ")
    .replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}


/**
 * Return a TMDB movie only when both its normalized title and release year
 * exactly match the catalogue identity. Ambiguous same-title results are rejected.
 */
export function findExactMovieIdentityMatch(results, title, year) {
  const expectedTitle = normaliseMovieTitle(title);
  const expectedYear = String(year ?? "").trim();
  if (!expectedTitle || !/^(19|20)\\d{2}$/.test(expectedYear) || !Array.isArray(results)) return null;
  const matches = results.filter((movie) => {
    if (!movie || !Number.isInteger(Number(movie.id)) || Number(movie.id) <= 0) return false;
    const releaseYear = String(movie.release_date ?? "").slice(0, 4);
    const candidateTitles = [movie.title, movie.original_title].filter(Boolean);
    return releaseYear === expectedYear &&
      candidateTitles.some((candidate) => normaliseMovieTitle(candidate) === expectedTitle);
  });
  const uniqueIds = new Set(matches.map((movie) => String(movie.id)));
  return uniqueIds.size === 1 ? matches[0] : null;
}

export function isConfidentMovieMatch(movie, { similarity, year, language }) {
  if (!movie || similarity < 0.9) return false;

  // When catalogue metadata supplies a year, TMDB must confirm that exact year.
  // Missing dates are not evidence that two same-title films are identical.
  if (year) {
    const releaseYear = String(movie.release_date ?? "").slice(0, 4);
    if (releaseYear !== String(year)) return false;
  }

  // Einthusan language boards can contain dubbed editions of a film whose
  // original language differs from the board language. Permit a cross-language
  // match only when both the release year is explicitly confirmed and the title
  // is an exact normalized match; otherwise retain the strict language guard.
  const expectedLanguage = EXPECTED_ORIGINAL_LANGUAGES[String(language ?? "").toLowerCase()];
  if (expectedLanguage && movie.original_language !== expectedLanguage) {
    if (!year || similarity < 0.999) return false;
  }

  return true;
}

// Prefer the requested film's original language before poster availability.
// This matters for multilingual releases: a dubbed listing with a poster must
// not outrank the original-language film simply because its artwork is populated.
export function compareMovieCandidates(a, b, expectedLanguage) {
  const matchesLanguage = (candidate) =>
    Boolean(expectedLanguage && candidate.movie?.original_language === expectedLanguage);
  return (
    Number(matchesLanguage(b)) - Number(matchesLanguage(a)) ||
    Number(Boolean(b.movie?.poster_path)) - Number(Boolean(a.movie?.poster_path)) ||
    (b.similarity - a.similarity)
  );
}


// TMDB movie crew contains many departments. Keep only credits that can
// identify the film's composer/music director; preserve the TMDB person ID
// because it is a stronger identity signal than a display-name spelling.
const MUSIC_CREDIT_JOBS = new Set([
  "composer",
  "original music composer",
  "music director",
  "music",
  "original score",
  "score",
]);

export function selectMusicCredits(crew) {
  const rows = Array.isArray(crew) ? crew : [];
  const seen = new Set();
  return rows
    .filter((person) => {
      if (!person) return false;
      const department = String(person.department || "").trim().toLowerCase();
      if (department !== "music" && department !== "sound") return false;
      const job = String(person.job || "").trim().toLowerCase();
      if (!MUSIC_CREDIT_JOBS.has(job)) return false;
      const id = String(person.id ?? "").trim();
      const name = String(person.name ?? "").trim();
      if (!id || id === "0" || !name) return false;
      const key = id + "|" + job;
      if (seen.has(key)) return false;
      seen.add(key);
      return true;
    })
    .map((person) => ({
      personId: String(person.id),
      name: String(person.name).trim(),
      job: String(person.job).trim(),
      department: String(person.department || "").trim(),
    }));
}
