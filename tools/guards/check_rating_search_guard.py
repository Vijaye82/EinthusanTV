#!/usr/bin/env python3
"""Fail-closed regression guard for the user-verified Rating search experience."""
from pathlib import Path
import sys
ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
def require(source: str, fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"RATING GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)
main = MAIN.read_text(encoding="utf-8")
require(main, 'val ratingFilterChoices = listOf("Action", "Comedy", "Romance", "Storyline", "Performance", "Atleast")', "All six Rating filters must remain available.")
require(main, 'mutableStateOf(mapOf("Action" to 4.0, "Comedy" to 4.0, "Romance" to 4.0, "Storyline" to 4.0, "Performance" to 4.0, "Atleast" to 0.0))', "Rating filter defaults must remain unchanged.")
require(main, 'if (minimum <= 0.0) true', "ANY must disable that individual score threshold.")
require(main, 'val score = if (category == "Atleast") movie.rating', "Atleast must use the overall movie rating.")
require(main, 'score != null && score >= minimum', "Selected thresholds must be enforced inclusively.")
require(main, '}.sortedWith(compareByDescending<CatalogMovie> { it.rating ?: 0.0 }.thenByDescending { it.ratingCount }.thenBy { it.title.lowercase() })', "Rating results must retain rating/count/title ordering.")
require(main, 'Modifier.fillMaxWidth().height(42.dp)', "Rating filters must stay in the compact single-row header.")
require(main, 'ratingFilterChoices.forEach { category ->', "All Rating controls must remain in the same horizontal row.")
require(main, 'Modifier.weight(1f)', "Rating filters must share the available header width.")
require(main, '.background(SurfaceRaised)', "Rating dropdowns must retain the grey raised-surface palette.")
require(main, 'containerColor = Color(0xFF292929)', "Dropdown menus must retain the readable dark-grey surface.")
require(main, 'val ratingPageSize = 30', "Rating results must retain 30 movies per page.")
require(main, 'selectedOption == "Rating" -> displayedMovies.drop(alphabetPage * ratingPageSize).take(ratingPageSize)', "Rating pagination must use its 30-item local page window.")
require(main, 'ratingBesideLanguage = selectedOption == "Rating"', "Ratings must remain beside language on Rating cards.")
require(main, '(selectedOption == "Alphabet" || selectedOption == "Rating" || selectedOption == "Composer") && index >= lastRowStart -> alphabetPaginationFocusRequester', "D-pad navigation from the last Rating and Composer rows must reach their shared pagination target.")
require(main, 'ratingActionFocusRequester.requestFocus()', "Entering Rating search must focus the first filter.")
require(main, 'val displayLanguage = movie.language.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }', "Rating cards must capitalize the first language letter.")
print("Rating search regression guard passed (filters, Atleast semantics, ordering, grey dropdowns, single-row layout, paging, card metadata and D-pad focus).")
