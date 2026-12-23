#!/usr/bin/env python3
"""Fail-closed regression guard for the verified Alphabet search experience.

Changing a protected behaviour requires review and an intentional update here.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
CATALOG = ROOT / "app/src/main/java/tv/einthusan/app/catalog/CatalogRepository.kt"

def require(source: str, fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"ALPHABET GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)

main = MAIN.read_text(encoding="utf-8")
catalog = CATALOG.read_text(encoding="utf-8")

require(main, 'LaunchedEffect(page, searchSelectedOption, query, language, genre, year, alphabetical, searchAlphabetPage, websiteBrowseQuery, searchSelectedOption == "Rating")',
        "Alphabet state must remain a dependency of the search request effect.")
require(main, 'alphabet = query.trim().takeIf { alphabetical && (it == "#" || it.length == 1) }',
        "A selected letter (including #) must be sent as the Alphabet query, not text search.")
require(main, 'alphabetical -> CatalogQuery.Sort.TITLE_ASC',
        "Alphabet results must retain title-ascending ordering.")
require(main, 'resultPage = if (alphabetical || (page == "MOVIES" && (searchSelectedOption == "Year" || searchSelectedOption == "Popularity" || searchSelectedOption == "Rating" || (searchSelectedOption == "Cast" && websiteBrowseQuery != null)))) searchAlphabetPage else 0',
        "Alphabet pagination must continue to use its own selected page.")
require(main, 'val effectiveQuery = if (page == "MOVIES" && searchSelectedOption == "Composer") catalogQuery.copy(resultPage = searchAlphabetPage) else catalogQuery',
        "Composer paging must use a copied query so Alphabet's protected page expression stays independent.")
require(main, 'alphabetical = alphabetical, onAlphabetical = { alphabetical = it }',
        "The Alphabet selector must remain wired to the discovery screen.")
require(main, 'val searchFiltered = (when {',
        "Search result selection must remain an explicit, isolated provisional-preview decision.")
require(main, 'castSnapshotStore.findByMovieIds(websiteMovies.map { movie ->',
        "Alphabet results must use one batched audit lookup keyed by movie ID and language.")
require(main, 'val useAuditEnrichment = true',
        "Every live website search mode, including Alphabet, must use the shared exact ID + language audit enrichment.")
require(main, 'else -> remoteSearchMovies',
        "Final Alphabet and website-backed results must continue to use the independent remote search result set.")
require(main, 'page == "MOVIES" && searchSelectedOption in setOf("Director", "Composer")',
        "Local professional previews must remain limited to the Director and Composer landing states.")
require(main, '(page == "SEARCH" || (page == "MOVIES" && searchSelectedOption == "Search"))',
        "Local text previews must remain limited to the active text Search page.")
require(main, '// Movie Search owns the query/alphabet state. Never apply that transient value',
        "Alphabet state must remain isolated from Home shelf filtering.")

require(catalog, 'val alphabet = query.alphabet?.trim()?.uppercase()',
        "The repository must normalize the selected Alphabet character.")
require(catalog, '"website-v17|" + language + "|" + alphabet.orEmpty() + "|" + searchTerm.lowercase() + "|" + websiteQuery.orEmpty()',
        "Alphabet values must remain part of the search cache key.")
require(catalog, 'alphabet == "#" -> add("find=Numbers")',
        "The # selector must use Einthusan's Numbers result route.")
require(catalog, 'add("find=Alphabets")',
        "Letter selectors must use Einthusan's Alphabets result route.")
require(catalog, 'add("alpha=${URLEncoder.encode(alphabet, "UTF-8")}")',
        "The selected letter must be URL-encoded into the website request.")
require(catalog, 'requestWebsiteResults(\n                                language, searchTerm, alphabet, query,',
        "The selected letter must reach the website results loader.")
require(catalog, 'pagesPerAppPage = if (selectedLanguages.size > 1) 1 else 5',
        "The established Alphabet page-size mapping must not be changed accidentally.")


# Search detail return keeps the active page and selected item for every search mode.
assert "val searchPageSession = remember { SearchPageSession() }" in main
assert "session = searchPageSession" in main
assert "var directorPage by session.directorPageState" in main
assert "var selectedCastPersonId by session.selectedCastPersonIdState" in main
assert "searchPageSession.returningFromYearDetails = searchSelectedOption == \"Year\"" in main
assert "val restoredIndex = restoreId?.let" in main
assert "gridState.scrollToItem(restoredIndex)" in main

print("Alphabet search regression guard passed (UI wiring, #/letter routes, cache key, ordering, pagination, Home isolation).")
