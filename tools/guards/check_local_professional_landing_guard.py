#!/usr/bin/env python3
"""Guard the local-first movie source for Cast, Director and Composer landing pages."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
main = MAIN.read_text(encoding="utf-8")


def require(fragment: str, message: str) -> None:
    if fragment not in main:
        print(f"LOCAL LANDING GUARD FAILED: {message}", file=sys.stderr)
        raise SystemExit(1)


# Initial landing grids must not launch the general/live catalogue search.
require('val localProfessionalLanding = page == "MOVIES" && when (searchSelectedOption)',
        "The local-first decision must be scoped to the Movies discovery page.")
require('"Cast" -> selectedCastPersonId == null && websiteBrowseQuery == null',
        "Unselected Cast landing movies must stay local.")
require('"Director" -> director.isBlank() && websiteBrowseQuery == null',
        "Unselected Director landing movies must stay local.")
require('"Composer" -> composerQuery.isBlank() && websiteBrowseQuery == null',
        "Unselected Composer landing movies must stay local.")
require('if (localProfessionalLanding) {\n            remoteSearchMovies = emptyList()',
        "Local landing entry must bypass and clear live search results.")
require('searchStatus = "Showing locally cached catalogue previews."',
        "Local landing state must not display the live-search loading message.")
require('return@LaunchedEffect',
        "The local landing branch must return before artworkRepository.search.")

# Local preview data remains sourced from the installed SQLite audit catalogue.
require('castSnapshotStore.findMoviesByProfessional(person.name, snapshotLanguage, 1)',
        "Cast preview movies must continue to come from the local professional index.")
require('castSnapshotStore.findMoviesByProfessionalRole(person.name, profileLanguage, roles, 1)',
        "Director and Composer preview movies must continue to come from local role-index lookups.")
require('if (searchSelectedOption == "Director") listOf("director") else listOf("composer", "music director")',
        "Director and Composer must retain their distinct official credit roles.")

# Selecting a person must still re-enter the existing live website search path.
require('onBrowseHref(person.href)',
        "Cast selection must retain the official person browse URL.")
require('onBrowseHref(person.href)',
        "Professional selection must retain the official person browse URL.")
require('val browseLanguage = websiteBrowseQuery?.let',
        "Selected-person search must continue deriving its language from the official browse URL.")
require('val result = artworkRepository.search(effectiveQuery)',
        "Selected-person and other website-backed searches must still use the existing repository path.")

print("Local landing guard passed (Cast, Director and Composer initial movies use SQLite; selected-person results remain website-backed).")
