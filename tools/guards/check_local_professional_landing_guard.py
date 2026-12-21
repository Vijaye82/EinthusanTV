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
require('val localProfessionalLanding = page == "MOVIES" &&',
        "The local-first decision must be scoped to the Movies discovery page.")
require('searchSelectedOption in setOf("Cast", "Director", "Composer")',
        "The local-first decision must cover exactly Cast, Director and Composer.")
require('websiteBrowseQuery == null',
        "Unselected professional landing pages must stay local until a person URL is selected.")
landing_block = main.split("val localProfessionalLanding =", 1)[1].split("if (localProfessionalLanding)", 1)[0]
for out_of_scope_state in ("selectedCastPersonId", "composerQuery", "director.isBlank()"):
    if out_of_scope_state in landing_block:
        print(f"LOCAL LANDING GUARD FAILED: landing decision references out-of-scope state {out_of_scope_state}", file=sys.stderr)
        raise SystemExit(1)
require('if (localProfessionalLanding) {',
        "Local landing entry must bypass the general live search.")
landing_bypass = main.split("if (localProfessionalLanding) {", 1)[1].split('if (page == "MOVIES" && searchSelectedOption == "Rating")', 1)[0]
if "remoteSearchMovies = emptyList()" not in landing_bypass or "return@LaunchedEffect" not in landing_bypass:
    print("LOCAL LANDING GUARD FAILED: local landing bypass must clear live results and return.", file=sys.stderr)
    raise SystemExit(1)
require('searchStatus = "Showing locally cached catalogue previews."',
        "Local landing state must not display the live-search loading message.")
require('return@LaunchedEffect',
        "The local landing branch must return before artworkRepository.search.")

# Local preview data remains sourced from the installed SQLite audit catalogue.
require('castSnapshotStore.findMoviesByProfessional(person.name, snapshotLanguage, 20)',
        "Cast preview candidates must continue to come from the local professional index.")
require('val usedMovieIds = mutableSetOf<String>()',
        "Cast landing previews must track movie IDs already assigned to earlier people.")
require('snapshotMovies.firstNotNullOfOrNull { record ->',
        "Cast previews must scan each person's recent audited films until an unused movie is found.")
require('if (movieId in usedMovieIds) return@firstNotNullOfOrNull null',
        "Cast previews must skip a movie already assigned to an earlier person.")
require('if (!usedMovieIds.add(chosenMovieId)) continue',
        "Each Cast landing movie must be assigned only once.")
require('val previewCacheKey = "cast-landing-previews-v2|$castBrowseRole|$language"',
        "Cast preview cache must be versioned after changing the uniqueness policy.")
require('castSnapshotStore.findLatestMoviesByProfessionals(',
        "Director and Composer preview movies must continue to come from the batched local role-index lookup.")
require('personLanguages.entries.groupBy({ it.value }, { it.key })',
        "Batched professional lookups must remain separated by profile language.")
require('for (person in people) {',
        "Cast landing previews must preserve the official website browse-person order.")
require('professionalLandingPreviewMovies = if (resolvedPreviews.isNotEmpty()) resolvedPreviews else withContext(Dispatchers.IO)',
        "Publish the completed audit/website previews atomically and use Home only as the final fallback.")
require('artworkRepository.search(',
        "Missing professional audit previews must fall back to the official Einthusan website.")
require('catalogueMovies.sortedByDescending',
        "Home Recently Added movies must be the final landing fallback.")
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
