#!/usr/bin/env python3
"""Fail-closed regression guard for the user-verified Popularity search experience."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
main = MAIN.read_text(encoding="utf-8")


def require(fragment: str, description: str) -> None:
    if fragment not in main:
        print(f"POPULARITY GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)


# All three period-filter rows move together in one horizontal scroll container.
require("val periodRowsScrollState = rememberScrollState()", "Popularity period rows must retain their shared scroll state.")
require("Modifier.weight(1f).horizontalScroll(periodRowsScrollState)", "All three period rows must scroll together as one horizontal block.")
require("periodRows.forEach { rowPeriods ->", "Popularity must retain its three-row period-filter structure.")
require("contentAlignment = Alignment.Center", "Popularity filter labels must remain vertically centred in their buttons.")
require("textAlign = androidx.compose.ui.text.style.TextAlign.Center", "Popularity filter labels must remain horizontally centred.")

# Keep complete poster artwork in the five-column TV results grid.
require("columns = GridCells.Fixed(5)", "Popularity results must retain the five-column TV grid.")
require('compactPopularityPoster = selectedOption == "Popularity"', "Popularity cards must use their dedicated compact poster frame.")
require("aspectRatio(if (compactDirectorLandingPoster) 0.78f else if (compactCastPoster || compactPopularityPoster) 0.78f else 2f / 3f)", "Popularity poster frames must retain the compact dimensions alongside the isolated Director landing layout.")
require("PosterArtwork(movie, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Fit)", "Popularity posters must fit the complete artwork without cropping.")
require('Modifier.weight(1f) else Modifier.heightIn(min = 360.dp, max = 680.dp)', "Popularity results must use the flexible available vertical viewport.")

# Direct remote navigation from the last row to pagination.
require('selectedOption == "Popularity" && index >= lastRowStart -> popularityPaginationFocusRequester', "Down from every tile in the last Popularity row must reach pagination.")
require('selectedOption == "Popularity" -> popularityPaginationFocusRequester', "Popularity pagination must own the pagination focus target.")
require('modifier = Modifier.height(if (selectedOption == "Popularity") 26.dp else 32.dp)', "Popularity pagination controls must retain their compact fit.")

print("Popularity search regression guard passed (shared filter scrolling, centred labels, full poster fit, five-column viewport and direct D-pad pagination).")
