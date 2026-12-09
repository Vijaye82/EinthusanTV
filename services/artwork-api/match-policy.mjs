export const EXPECTED_ORIGINAL_LANGUAGES = {
  tamil: "ta", telugu: "te", hindi: "hi", malayalam: "ml",
  kannada: "kn", bengali: "bn", punjabi: "pa", marathi: "mr",
};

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
