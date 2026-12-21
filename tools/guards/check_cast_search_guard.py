#!/usr/bin/env python3
"""Fail-closed regression guard for the user-verified Cast discovery experience.

Changing a protected behaviour requires an intentional review and update here.
"""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
DATABASE = ROOT / "app/src/main/java/tv/einthusan/app/catalogue/CatalogueDatabase.kt"


def require(source: str, fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"CAST GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)


main = MAIN.read_text(encoding="utf-8")
database = DATABASE.read_text(encoding="utf-8")

# Preserve the Cast landing-page source, role switching and selected-person flow.
require(main, 'LaunchedEffect(page, searchSelectedOption, castBrowseRole, einthusanBrowseData, language)',
        "Cast landing previews must continue to react to page, role and browse-data changes.")
require(main, 'val people = if (castBrowseRole == "Actors") einthusanBrowseData?.actors.orEmpty() else einthusanBrowseData?.actresses.orEmpty()',
        "Actors and Actresses must use their matching browse lists.")
require(main, 'listOf("Actors", "Actresses").forEach { role ->',
        "Both Top Actors and Top Actresses controls must remain available.")
require(main, 'onCastRole(role)',
        "Changing the Cast role must remain connected to the selected role.")
require(main, 'people = if (castRole == "Actors") browseData?.actors.orEmpty() else browseData?.actresses.orEmpty()',
        "The portrait shelf must display the currently selected role.")
require(main, 'onSelect = { person ->\n                            selectedCastPersonId = person.id',
        "Selecting a person must continue to enter that person's movie results.")
require(main, 'onBrowseHref(person.href)',
        "Selecting a person must continue to use the person's Einthusan browse URL.")

# Landing previews are newest-first in the audit index and persist until the daily
# manifest check installs a different catalogue version or the live people list changes.
require(main, 'refreshIfNeededDaily()', "The audit manifest must be checked no more than once per day for landing previews.")
require(main, 'catalogueSearchCache.readTextLastKnown(previewCacheKey)', "Cast landing previews must be restored from the persistent local cache.")
require(main, 'catalogueSearchCache.writeText(', "Newly resolved Cast landing previews must be persisted.")
require(main, 'cached.optString("auditVersion") == auditVersion', "A changed audit snapshot must invalidate cached Cast previews.")
require(main, 'cached.optString("peopleSignature") == peopleSignature', "Changed live actor/actress lists must invalidate cached previews.")
require(database, "ORDER BY CASE" + "\n                    WHEN m.release_date IS NOT NULL AND TRIM(m.release_date) <> '' THEN m.release_date" + "\n                    ELSE printf('%04d-12-31', COALESCE(m.year, 0))" + "\n                END DESC, COALESCE(m.year, 0) DESC, m.title COLLATE NOCASE ASC",
        "The one-movie audit lookup must select the newest available film first.")

# Protect the TV portrait shelf dimensions and readable actor-name treatment.
require(main, 'modifier = modifier.height(62.dp)',
        "The Cast portrait shelf must retain its compact fixed-height layout.")
require(main, 'Modifier.width(66.dp).fillMaxHeight()',
        "Portrait tiles must retain the width that allows names to be shown.")
require(main, 'Modifier.size(40.dp)',
        "Cast portraits must use the circular Director-sized portrait treatment.")
require(main, '.clip(CircleShape)',
        "Cast portrait photos must be circular.")
require(main, 'CircleShape\n                                )',
        "Cast focus and selection borders must wrap the circular portrait rather than the tile.")
require(main, 'person.name, color = if (selected) Color(0xFFFF8A9A) else Color.White',
        "Actor names must remain visible in the portrait tiles.")
require(main, 'modifier = Modifier.fillMaxWidth(), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,',
        "Actor names must be allowed two centered lines rather than being clipped to one.")
require(main, 'overflow = TextOverflow.Ellipsis, lineHeight = 9.sp',
        "Long actor names must truncate safely within the available portrait-tile space.")

# Protect the Cast movie-card poster treatment and D-pad/pagination wiring.
require(main, 'compactCastPoster: Boolean = false',
        "Cast cards must retain their dedicated poster layout option.")
require(main, 'aspectRatio(if (compactCastPoster || compactPopularityPoster) 0.78f else 2f / 3f)',
        "Cast and Popularity must retain their compact full-artwork fit while Director uses the standard portrait frame.")
require(main, 'PosterArtwork(movie, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Fit)',
        "Cast posters must show the complete artwork without cropping.")
require(main, 'compactCastPoster = selectedOption == "Cast"',
        "The compact poster treatment must be applied to Cast results.")
require(main, 'val castColumns = 5',
        "Cast results must retain the five-column TV layout.")
require(main, 'isLastCastRow -> castPaginationFocusRequester',
        "D-pad navigation from the final Cast row must still reach pagination.")

print("Cast search regression guard passed (role switching, people selection, readable names, full poster fit, five-column layout and D-pad pagination).")
