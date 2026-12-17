export const EXPECTED_ORIGINAL_LANGUAGES = {
  tamil: "ta", telugu: "te", hindi: "hi", malayalam: "ml",
  kannada: "kn", bengali: "bn", punjabi: "pa", marathi: "mr",
};

// Canonicalise equivalent conjunction spellings before title comparison.
// This is deliberately symmetric: either catalogue may use "&" or "and".
export function normaliseMovieTitle(value) {
  return String(value ?? "").trim().normalize("NFKD").replace(/\\p{M}/gu, "")
    .toLocaleLowerCase().replace(/&/gu, " and ")
    .replace(/[^\\p{L}\\p{N}]+/gu, " ").trim();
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
