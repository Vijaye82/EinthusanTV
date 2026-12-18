#!/usr/bin/env python3
"""Fail-closed regression guard for the verified Composer search experience.

Changing a protected behaviour requires an intentional review and update here.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
main = MAIN.read_text(encoding="utf-8")


def require(fragment: str, description: str) -> None:
    if fragment not in main:
        print(f"COMPOSER GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)


# Protect the Composer landing shelf and selected-person browse flow.
require('LaunchedEffect(page, searchSelectedOption, einthusanBrowseData, language)',
        "Composer landing previews must react to page, option, browse data and language.")
require('einthusanBrowseData?.composers.orEmpty()',
        "The Composer shelf must use the official composers browse list.")
require('val roles = if (searchSelectedOption == "Director") listOf("director") else listOf("composer", "music director")',
        "Composer previews must include both composer and music-director credits.")
require('people = browseData?.composers.orEmpty()',
        "The visible Composer shelf must use the browse-data composer list.")
require('selectedName = composerQuery',
        "The shelf must visibly retain the selected composer.")
require('composerQuery = person.name',
        "Selecting a composer must update the selected composer query.")
require('onBrowseHref(person.href)',
        "Selecting a composer must use that person's official Einthusan browse URL.")
require('val effectiveQuery = if (page == "MOVIES" && searchSelectedOption == "Composer") catalogQuery.copy(resultPage = searchAlphabetPage) else catalogQuery',
        "Composer pagination must be passed to the search repository without changing other search-page paging.")
require('if (page == "MOVIES" && searchSelectedOption == "Composer")',
        "Composer search must remain an explicit, independently paged search mode.")

# Protect complete Composer movie cards and the TV grid viewport.
require('selectedOption == "Alphabet" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Composer"',
        "Composer results must remain in the full-height results-grid branch.")
require('columns = GridCells.Fixed(5)',
        "Composer results must retain the five-column TV grid.")
require('Modifier.weight(1f)',
        "Composer results must use the available vertical viewport.")
require('compactCastPoster = selectedOption == "Composer"',
        "Composer cards must retain the compact complete-poster frame.")
require('aspectRatio(if (compactCastPoster || compactPopularityPoster) 0.78f else 2f / 3f)',
        "Compact Composer posters must retain their established aspect ratio.")
require('PosterArtwork(movie, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Fit)',
        "Composer posters must fit the complete artwork without cropping.")

# Protect D-pad movement between the composer shelf, result cards and pagination.
require('index < 5 && selectedOption == "Composer" -> browseData?.composers?.firstOrNull { it.name.equals(composerQuery, true) }?.let { composerPersonFocusRequesters[it.id] }',
        "Up from the first Composer results row must return to the selected composer.")
require('(selectedOption == "Alphabet" || selectedOption == "Rating" || selectedOption == "Composer") && index >= lastRowStart -> alphabetPaginationFocusRequester',
        "Down from the final Composer results row must reach pagination.")
require('selectedOption == "Alphabet" || selectedOption == "Rating" || selectedOption == "Composer" -> alphabetPaginationFocusRequester',
        "Composer pagination must retain its dedicated focus target.")
require('selectedOption == "Alphabet" || selectedOption == "Year" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Director" || selectedOption == "Composer"',
        "Composer pagination controls must remain visible when multiple pages exist.")
require('onClick = { if (selectedOption == "Director") directorPage = (directorPage + 1).coerceAtMost(directorPageCount - 1) else onAlphabetPage((alphabetPage + 1).coerceAtMost(alphabetPageCount - 1)) }',
        "The Next control must advance Composer pages through the shared page state.")

# Protect the shared focused-card visibility fix so search tiles are not clipped
# when focus moves to cards outside the currently visible viewport.
require('import androidx.compose.foundation.relocation.bringIntoViewRequester',
        "The bring-into-view modifier extension must be imported.")
require('@OptIn(ExperimentalFoundationApi::class)\n@Composable\nprivate fun SearchMovieTile(',
        "SearchMovieTile must explicitly opt into the experimental foundation API.")
require('val tileBringIntoView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }',
        "Each result tile must own a bring-into-view requester.")
require('.bringIntoViewRequester(tileBringIntoView)',
        "The focused result tile must be registered with its bring-into-view requester.")
require('tileFocusScope.launch { tileBringIntoView.bringIntoView() }',
        "Focusing a result tile must scroll it fully into the visible viewport.")

print("Composer search regression guard passed (official shelf, selected-person flow, page-aware search, full poster cards, five-column viewport, D-pad pagination and focused-card visibility).")
