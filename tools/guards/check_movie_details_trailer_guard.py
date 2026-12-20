#!/usr/bin/env python3
"""Protect the Fire TV-tested Movie Details trailer presentation and focus flow."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = (ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt").read_text(encoding="utf-8")
PLAYER = (ROOT / "app/src/main/java/tv/einthusan/app/FeaturedYouTubeTrailer.kt").read_text(encoding="utf-8")


def require(condition: bool, message: str) -> None:
    if not condition:
        print(f"MOVIE DETAILS TRAILER GUARD FAILED: {message}", file=sys.stderr)
        raise SystemExit(1)


# Top navigation: the All filter is a single-line label; named languages retain
# their English code/name and native-language label.
nav_start = MAIN.index("private fun TopNavigation(")
nav_end = MAIN.index("@Composable", nav_start + 20)
nav = MAIN[nav_start:nav_end]
require('if (selectedLanguage == "All")' in nav,
        "All must use the dedicated single-label branch.")
all_branch = nav.split('if (selectedLanguage == "All")', 1)[1].split("} else {", 1)[0]
require(all_branch.count('text = "All"') == 1 and "selectedLanguage.uppercase()" not in all_branch,
        "The All branch must render exactly one All label.")
require("selectedLanguage.uppercase()" in nav and "nativeName ?: selectedLanguage" in nav,
        "Named languages must retain their English and native labels.")

# Movie Details panel: never put a Compose clip on the ancestor containing the
# embedded YouTube AndroidView. Only the decorative artwork/gradient are clipped.
details_start = MAIN.index("private fun MovieDetails(")
details = MAIN[details_start:]
panel_start = details.index("BoxWithConstraints(")
panel_end = details.index(") {", panel_start)
panel_modifier = details[panel_start:panel_end]
require(".background(if (trailerExpanded) Color.Black else SurfaceDark, detailPanelShape)" in panel_modifier,
        "Expanded mode must switch the details panel to black and compact mode to SurfaceDark.")
require(".clip(detailPanelShape)" not in panel_modifier,
        "Do not restore ancestor clipping around the embedded YouTube surface.")
require(details.count(".clip(detailPanelShape)") >= 2,
        "Keep rounded clipping on the decorative backdrop image and gradient.")

# Expanded video geometry: centred, inset 88%, and 16:9. Compact preview stays
# on its existing independent top-right 37% / 180dp layout.
require(".align(Alignment.Center)" in details and
        ".width(maxWidth * 0.88f)" in details and
        ".aspectRatio(16f / 9f)" in details,
        "Large Trailer must remain centred in its inset 16:9 frame.")
require(".width(maxWidth * 0.37f)" in details and ".height(180.dp)" in details,
        "Compact preview sizing must remain unchanged.")
require("if (trailerExpanded) Color.Black else SurfaceDark" in details,
        "Large Trailer background must be black only while expanded.")

# Movie Details opens the trailer lookup immediately on page entry. On 4K Max,
# do not cover the video or show a "Preparing trailer" message; other devices
# retain their readiness-gated startup cover.
require('LaunchedEffect(movie.id) {\n        trailerLoading = true\n        val result = runCatching { onLookupTrailer(movie) }' in details,
        "Trailer lookup must begin as soon as Movie Details loads.")
require('if (!trailerPrepared && !isFireTv4kMax)' in details,
        "4K Max must not show the opaque Preparing trailer cover.")
require('Text("Preparing trailer…"' in details,
        "Keep the existing preparing message available for non-4K-Max devices.")

# Focus: always open on the first (best available) quality action. Keep that
# action focused while the replay button is hidden during playback.
require("LaunchedEffect(movie.id)" in details and
        "playFocus.requestFocus()" in details,
        "Movie Details must initially focus the best available stream-quality action.")
require("LaunchedEffect(trailerEnded, trailerFailed)" in details,
        "Natural trailer completion/failure must return focus to stream quality.")
require("runCatching { playFocus.requestFocus() }" in details,
        "Back from expanded playback must restore focus to stream quality while replay is hidden.")
require('"Play Trailer"' in details and '"Large Trailer"' not in details,
        "The replay action must be labelled Play Trailer.")
require("if (trailerId != null && trailerEnded && !trailerFailed)" in details,
        "Play Trailer must remain hidden until the trailer completes naturally.")
require("trailerEnded = true" in details and
        "Keep the video ID so Play Trailer can replay it after natural completion." in details,
        "Natural completion must retain the trailer ID for replay.")
require("trailerAutoExpandStartSecond" in details and "second - startedAt >= 5f" in details and
        "trailerAutoExpandDone" in details,
        "Compact playback must auto-expand after five seconds of actual PLAYING progress.")
require("restartToken = trailerRestartToken" in details and "trailerRestartToken += 1" in details and
        "key(trailerRestartToken)" in details,
        "Manual Play Trailer must recreate the single player from the beginning.")
require("onPlaybackProgress: (Float) -> Unit = {}" in PLAYER and
        "if (isPlaying) currentOnPlaybackProgress.value(second)" in PLAYER,
        "Only actual playing progress may advance the auto-expand threshold.")
require("remember(videoId, restartToken)" in PLAYER,
        "Manual replay must restart the same single-player component from time zero.")
require("trailerEnded = true" in details and "trailerFailed = true" in details,
        "Ended and failed callbacks must drive the quality-button focus fallback.")
require("focusRequester = if (index == 0) playFocus else null" in details,
        "The first available quality option must own the fallback Play focus requester.")

# The working Fire TV compositing fix must not regress to a graphicsLayer
# transform around the embedded YouTube view.
require("graphicsLayer" not in PLAYER,
        "Do not add graphicsLayer transforms to FeaturedYouTubeTrailer.")
require("AndroidView(" in PLAYER and "modifier = modifier" in PLAYER,
        "Keep the embedded YouTube AndroidView hosted with the caller's untransformed modifier.")

# Catalogue startup resilience: a transient SQLite lock must receive bounded
# retries, and the refresh fallback must not issue an unguarded second read.
DB = (ROOT / "app/src/main/java/tv/einthusan/app/catalogue/CatalogueDatabase.kt").read_text(encoding="utf-8")
STORE = (ROOT / "app/src/main/java/tv/einthusan/app/catalogue/GitHubCatalogueStore.kt").read_text(encoding="utf-8")
require("withDatabaseLockRetry" in DB and "SQLiteDatabaseLockedException" in DB,
        "Catalogue version/count reads must retry transient SQLite lock contention.")
require("longArrayOf(40L, 100L, 220L, 400L, 700L)" in DB,
        "SQLite lock retries must remain bounded with backoff.")
require("runCatching { database.recordCount() }" in STORE and
        "runCatching { database.currentVersion() }" in STORE,
        "Catalogue refresh recovery must tolerate a still-locked database.")
require("Source.NO_SNAPSHOT" in STORE and "Source.CACHED" in STORE,
        "A failed refresh must preserve cached/live-path fallback behaviour.")

# Horizontal poster focus must not scale cards; scale transforms make shelves bob vertically.
movie_card_start = MAIN.index("private fun MovieCard(")
movie_card_end = MAIN.find("@Composable", movie_card_start + 1)
movie_card = MAIN[movie_card_start:movie_card_end if movie_card_end >= 0 else len(MAIN)]
require("cardScale" not in movie_card and "scaleX =" not in movie_card and "scaleY =" not in movie_card,
        "Poster cards must not scale on focus; keep shelf geometry steady.")
require("shadowElevation = if (focused) 14f else 0f" in movie_card,
        "Keep the focused poster's subtle elevation highlight.")

print("Trailer and catalogue resilience guards passed: five-second playback auto-expansion, from-zero replay, Fire TV-safe clipping, centred 16:9 expansion, black expanded backdrop, compact artwork, single All label, focus lifecycle, and untransformed YouTube surface.")
