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

  // Regional catalogue boards represent the requested original-language
  // edition. Unknown or conflicting TMDB language must fall back to Einthusan art.
  const expectedLanguage = EXPECTED_ORIGINAL_LANGUAGES[String(language ?? "").toLowerCase()];
  if (expectedLanguage && movie.original_language !== expectedLanguage) return false;

  return true;
}
