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
require(main, '"action" to "Action"', "Rating must send the Action threshold to Einthusan.")
require(main, '"comedy" to "Comedy"', "Rating must send the Comedy threshold to Einthusan.")
require(main, '"romance" to "Romance"', "Rating must send the Romance threshold to Einthusan.")
require(main, '"storyline" to "Storyline"', "Rating must send the Storyline threshold to Einthusan.")
require(main, '"performance" to "Performance"', "Rating must send the Performance threshold to Einthusan.")
require(main, '"$parameter=${(ratingFilters[category] ?: 0.0).toInt()}"', "Each Rating threshold must use its selected dropdown value.")
require(main, 'onBrowseHref("find=Rating&$ratingParameters&ratecount=1")', "Rating must request the complete official Einthusan filter URL.")
require(main, '"Rating" -> movies', "Rating must trust the server-filtered website result set without a second local filter.")
catalogue_source = (ROOT / "app/src/main/java/tv/einthusan/app/catalog/CatalogRepository.kt").read_text(encoding="utf-8")
require(catalogue_source, "val isRatingBrowse = query.websiteQuery", "Rating must have an explicit website-query mode.")
require(catalogue_source, "allowPartialPageFailures = isYearBrowse || isRatingBrowse || isRecentBrowse || isRegionalHitsBrowse || isPopularityBrowse,", "Rating and curated Home shelves must publish successful website pages when another page fails.")
require(catalogue_source, "val isPopularityBrowse = websiteQuery", "Popularity must be recognised as a curated partial-results feed.")
require(catalogue_source, "val isRecentBrowse = websiteQuery", "Recently Added must be recognised as a curated partial-results feed.")
require(catalogue_source, "val isRegionalHitsBrowse = websiteQuery", "Regional Hits must be recognised as a curated partial-results feed.")
require(catalogue_source, '"RATING_EMPTY language=$language pageWindow=$targetFirstPage..$firstWindowEnd "', "An empty Rating result must record its language and requested page window.")
require(catalogue_source, "Einthusan's Rating listing reported", "Rating must show a Rating-specific upstream failure, not a Year error.")
require(main, 'runCatching { withContext(Dispatchers.IO) { castSnapshotStore.refreshIfNeeded() } }', "The daily audit must refresh opportunistically without blocking website results.")
require(main, 'val useAuditEnrichment = true', "Every live website search mode must use the shared batched audit-enrichment path.")
require(main, 'val auditById = if (useAuditEnrichment)', "Website-backed audit enrichment must be gated by the shared scoped-enrichment decision.")
require(main, 'castSnapshotStore.findByMovieIds(websiteMovies.map { movie ->', "Rating website results must be enriched in one batched lookup keyed by movie ID and language.")
require(main, 'genreRatings = categoryRatings', "Matching audit category scores must be attached to website results.")
require(main, 'ratingCount = audit?.getAsString("rating_count")?.toIntOrNull() ?: 0', "Matching audit vote counts must enrich website results.")
if 'ratingAuditMovies' in main or 'ratingPageSize' in main:
    print("RATING GUARD FAILED: Rating must not use an audit-only catalogue or local page slicing.", file=sys.stderr)
    raise SystemExit(1)
require(main, 'Modifier.fillMaxWidth().height(42.dp)', "Rating filters must stay in the compact single-row header.")
require(main, 'ratingFilterChoices.forEach { category ->', "All Rating controls must remain in the same horizontal row.")
require(main, 'Modifier.weight(1f)', "Rating filters must share the available header width.")
require(main, '.background(SurfaceRaised)', "Rating dropdowns must retain the grey raised-surface palette.")
require(main, 'containerColor = Color(0xFF292929)', "Dropdown menus must retain the readable dark-grey surface.")
require(main, 'resultPage = if (alphabetical || (page == "MOVIES" && (searchSelectedOption == "Year" || searchSelectedOption == "Popularity" || searchSelectedOption == "Rating" || (searchSelectedOption == "Cast" && websiteBrowseQuery != null)))) searchAlphabetPage else 0', "Rating pagination must be requested from the live website.")
require(main, 'ratingBesideLanguage = selectedOption == "Rating"', "Ratings must remain beside language on Rating cards.")
require(main, '(selectedOption == "Alphabet" || selectedOption == "Rating" || selectedOption == "Composer") && index >= lastRowStart -> alphabetPaginationFocusRequester', "D-pad navigation from the last Rating and Composer rows must reach their shared pagination target.")
require(main, 'ratingActionFocusRequester.requestFocus()', "Entering Rating search must focus the first filter.")
require(main, 'val displayLanguage = movie.language.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }', "Rating cards must capitalize the first language letter.")
print("Rating search regression guard passed (filters, Atleast semantics, website pagination, grey dropdowns, single-row layout, card metadata and D-pad focus).")
