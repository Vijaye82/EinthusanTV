#!/usr/bin/env python3
"""Fail-closed safeguards for Player Lab subtitle search, toggle and D-pad focus."""
from pathlib import Path
import sys
ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
SERVER = ROOT / "services/artwork-api/server.mjs"
SEARCH = ROOT / "services/artwork-api/subtitle-search.mjs"
def require(source: str, fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"PLAYER LAB GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)
main = MAIN.read_text(encoding="utf-8")
server = SERVER.read_text(encoding="utf-8")
search = SEARCH.read_text(encoding="utf-8")
require(server, "buildSubtitleSearchAttempts", "Search must use the tested fallback strategy.")
require(server, "buildCanonicalSubtitleSearchUrl", "Search must use canonical OpenSubtitles URLs.")
require(server, "supportedSubtitleFiles(files)", "Search must validate OpenSubtitles file IDs.")
require(server, "resolveOpenSubtitlesMovieIdentity", "Search must resolve original and alternative movie titles.")
require(server, "if (httpStatus === 400) continue;", "A rejected query must not cancel later fallback searches.")
require(search, "values.year = String(attempt.year)", "Year must be sent as a separate API filter.")
require(search, 'cleanYear + " - " + candidate', "Search must try year-prefixed release names.")
require(search, 'if (cleanImdb) add("imdb")', "IMDb searches must be separate from title filters.")
require(search, "Object.keys(values).sort()", "OpenSubtitles parameters must be alphabetically sorted.")
require(search, "Number.isSafeInteger(id) && id > 0", "Valid OpenSubtitles file IDs must be accepted even when release names lack extensions.")
require(main, "val settingsGearFocus = remember { FocusRequester() }", "Gear must have its own focus target.")
require(main, "val settingsMenuFocus = remember { FocusRequester() }", "Settings menu must have a separate focus target.")
require(main, 'focusedAction == "play" && event.key == Key.DirectionUp -> {', "One Up press from Play/Pause must move focus to the gear.")
require(main, 'focusedAction == "play" && event.key == Key.DirectionDown -> {', "One Down press from Play/Pause must focus the timeline.")
require(main, 'focusedAction == "seek" && event.key == Key.DirectionUp -> {', "Up from the timeline must return to Play/Pause in one press.")
require(main, ".focusRequester(settingsGearFocus)", "The gear must remain a stable focus target.")
if ".focusProperties { down = settingsMenuFocus }" in main:
    print("PLAYER LAB GUARD FAILED: Hidden settings must not be a directional focus target.", file=sys.stderr)
    raise SystemExit(1)
require(main, "showSettings -> settingsMenuFocus.requestFocus()", "Returning to settings must restore focus.")
require(main, "runCatching { rootFocus.requestFocus() }", "Hidden controls must return focus to the player root.")
require(main, "animationSpec = spring(dampingRatio = 1f, stiffness = 180f)", "Logo progress must smoothly follow frequent buffered milestones.")
require(main, "animationSpec = spring(dampingRatio = 1f, stiffness = 180f)", "Logo fill must smoothly follow real progress milestones without a long lagging spring.")
require(main, "textAlign = TextAlign.Center", "The fallback movie title must be centred when no transparent logo exists.")
require(main, "fontSize = 50.sp", "The fallback movie title must be large enough to read on TV.")
require(main, "?: selectedMovie!!.backgroundUrl?.takeIf { it.isNotBlank() }", "The movie details backdrop must be reused when no dedicated loading backdrop exists.")
require(main, "assets?.first ?: movie.backgroundUrl?.takeIf { it.isNotBlank() }", "The player artwork fallback must reuse the movie background when no separate backdrop is available.")
require(main, "onFillComplete = { logoFillComplete = true }", "Logo completion must not reveal or unmute video before the first frame is ready.")
require(main, "volume = 0f // Keep audio behind the logo until the first-frame handoff completes.", "Player Lab audio must not start beneath the loading logo.")
require(main, "modifier = Modifier.fillMaxSize())", "The video surface must not be hidden using Compose alpha, which can break SurfaceView composition on TV devices.")
require(main, "if ((!firstFrameRendered || !logoFillComplete) && playbackError == null)", "Keep the loading artwork over the video until both first-frame readiness and logo completion.")
require(main, "player.volume = if (firstFrameRendered && logoFillComplete && playbackError == null) 1f else 0f", "Audio must unmute only after a real frame and the completed logo handoff.")
require(main, "if (!firstFrameRendered && playbackError == null)", "The cinematic loading layer must remain visible until the first-frame/logo handoff, while allowing a clear playback error state.")
if "val timeDriven =" in main or "playerLabLoadProgress = (playerLabLoadProgress + 0.0035f)" in main:
    print("PLAYER LAB GUARD FAILED: Logo progress must not be advanced by an artificial timer.", file=sys.stderr)
    raise SystemExit(1)
require(main, "if (!activeBackdropUrl.isNullOrBlank())", "Player Lab loading must use only its dedicated landscape backdrop, including cached/fallback artwork.")
require(main, "var chromeVisible by remember { mutableStateOf(false) }", "Player navigation must start hidden until remote input.")
normal_route = main.split("} else if (playerOpen && selectedMovie != null) {", 1)[1].split("} else {", 1)[0]
require(normal_route, "PlayerLabScreen(", "Every normal movie launch must use the cinematic Player Lab player.")
if "PlayerScreen(" in normal_route:
    print("PLAYER LAB GUARD FAILED: Normal movie launches must not fall back to the legacy player.", file=sys.stderr)
    raise SystemExit(1)
require(normal_route, "accountRepository = accountRepository", "The promoted player route must pass the active Einthusan account repository.")
require(normal_route, "guestMode = guestMode", "The promoted player route must preserve guest-mode resolution.")
require(main, "EinthusanPlaybackRepository(accountRepository)", "Player Lab must resolve ordinary movies through the account-aware playback repository.")
require(main, "PlaybackRequest(", "Player Lab must build the standard Einthusan playback request.")
require(normal_route, "resumePositionMs =", "The promoted player route must restore watch progress.")
require(normal_route, "onProgress =", "The promoted player route must continue saving watch progress.")
require(normal_route, "onLookupPlayerLabArtwork =", "Every movie launch must recover missing cinematic loading artwork.")
require(normal_route, "loadProgress = normalPlayerProgress", "The default player must receive its staged loading progress.")
require(normal_route, "onLoadProgress = { normalPlayerProgress = maxOf(normalPlayerProgress, it) }", "The default player must retain event-driven loading progress.")

legacy_player = main.split("private fun PlayerScreen(", 1)[1].split("\n@Composable", 1)[0]
require(legacy_player, "if (continueWatchingEntry && (activeLogoUrl.isNullOrBlank() || activeBackdropUrl.isNullOrBlank()))", "Only Continue Watching should perform the missing-artwork lookup.")
require(legacy_player, "kotlinx.coroutines.withTimeoutOrNull(30_000L)", "Continue Watching must use one cancellable 30-second timeout covering resolution and first-frame startup.")
require(legacy_player, "while (!firstFrameRendered) delay(250L)", "Continue Watching must wait for an actual first video frame inside the timeout window.")
require(legacy_player, "                null -> {", "A nullable playback resolver result must be handled explicitly.")
require(legacy_player, "if (continueWatchingEntry && playbackError != null)", "Continue Watching must replace the loading artwork with a clear stream error.")

require(main, "logoUrl = playerLoadingArtwork[selectedMovie!!.id]?.second", "The default player must receive its cached dedicated loading logo.")
require(main, "backdropUrl = playerLoadingArtwork[selectedMovie!!.id]?.first", "The default player must receive its cached dedicated loading backdrop.")
require(main, "onPlayerLabArtworkResolved(movie.id, loadingArtwork)", "Movie Details must prefetch and cache dedicated loading artwork before playback.")
require(main, "activeBackdropUrl = assets?.first", "The player must fetch missing loading artwork when the details-page prefetch has not completed.")

first_frame = main.split("override fun onRenderedFirstFrame()", 1)[1].split("override fun onCues", 1)[0]
if "chromeVisible = true" in first_frame:
    print("PLAYER LAB GUARD FAILED: First video frame must not reveal navigation controls.", file=sys.stderr)
    raise SystemExit(1)
require(main, "subtitleSearchFocus = remember { FocusRequester() }", "Subtitle search must have a stable focus target.")
require(main, "subtitleDelayFocus = remember { FocusRequester() }", "Subtitle delay must be reachable by remote focus.")
require(main, "subtitleResultFocus[resultIndex]", "Subtitle results must remain reachable by D-pad focus.")
if 'focusedAction = "subtitle-result-$resultIndex"' in main or 'focusedAction == "subtitle-result-$resultIndex"' in main:
    print("PLAYER LAB GUARD FAILED: Subtitle result rows must retain their original, unembellished appearance.", file=sys.stderr)
    raise SystemExit(1)
require(main, 'settingsFocusModifier("settings-menu")', "Playback settings focus must be clearly highlighted.")
require(main, 'settingsFocusModifier("subtitle-search")', "Subtitle settings controls must use the clearer focus treatment.")
require(main, "subtitleTextSizeFocus = remember { FocusRequester() }", "Subtitle text size must be reachable by remote focus.")
require(main, "if (subtitleResultFocus.isNotEmpty()) down = subtitleResultFocus.first()", "Search must navigate into available results without targeting hidden subtitle controls.")
require(main, "if (resultIndex < subtitleResultFocus.lastIndex) {", "The final subtitle result must not point Down to a hidden settings control.")
require(main, "down = subtitleResultFocus[resultIndex + 1]", "Subtitle result rows must navigate to the next available result.")
if "down = if (subtitleResultFocus.isNotEmpty()) subtitleResultFocus.first() else subtitleDelayFocus" in main:
    print("PLAYER LAB GUARD FAILED: Empty search results must not target the hidden subtitle-delay control.", file=sys.stderr)
    raise SystemExit(1)
if "down = if (resultIndex == subtitleResultFocus.lastIndex) subtitleDelayFocus" in main:
    print("PLAYER LAB GUARD FAILED: The final subtitle result must not target the hidden subtitle-delay control.", file=sys.stderr)
    raise SystemExit(1)
require(main, "down = subtitleTextSizeFocus", "Subtitle delay must navigate to text size.")
require(main, "showSettings = false\n                        showSubtitleSettings = false\n                        runCatching { settingsGearFocus.requestFocus() }.isSuccess", "Up from Play/Pause must focus the gear before the settings panel opens.")
require(main, "Switch(", "Subtitle toggle must use a native sliding switch.")
require(main, 'response.optString("fileName")', "Downloaded subtitle format must come from download metadata.")
require(main, "if(id>0) {", "Android must keep extensionless OpenSubtitles release names with valid file IDs.")
if "name.endsWith(\".srt\"" in main or "name.endsWith(\".vtt\"" in main:
    print("PLAYER LAB GUARD FAILED: Android must not filter extensionless release names.", file=sys.stderr)
    raise SystemExit(1)
require(main, 'textPreview.startsWith("WEBVTT",true)', "Extensionless WebVTT files must be detected from content.")
require(main, "if (!enabled) subtitleOverlayText = \"\"", "Turning subtitles off must clear external subtitle overlay text.")
require(main, "parsePlayerLabSubtitleCues(file)", "Downloaded external subtitles must be parsed off the playback thread.")
require(main, "externalSubtitleCues.firstOrNull", "External subtitle cues must be timed against the live playback clock.")
require(main, "playbackMs >= it.startMs + offsetMs && playbackMs < it.endMs + offsetMs", "Subtitle delay must shift cue timing without replacing the video source.")
require(main, 'Text(\n                subtitleOverlayText,', "External subtitles must render in a non-disruptive overlay.")
playback_effect = main.split("LaunchedEffect(player) {", 1)[1].split("LaunchedEffect(Unit)", 1)[0]
if "Text(" in playback_effect or "Modifier.align(Alignment.BottomCenter)" in playback_effect:
    print("PLAYER LAB GUARD FAILED: Subtitle UI must stay in the Compose layout, outside the playback coroutine.", file=sys.stderr)
    raise SystemExit(1)
require(main, ".focusProperties { exit = { FocusRequester.Cancel } }", "Settings focus must not escape to player transport controls.")
subtitle_delay_effect = main.split("LaunchedEffect(subtitleDelaySeconds, externalSubtitleSourceFile)", 1)[1].split("BackHandler(enabled", 1)[0]
if "setMediaSource" in subtitle_delay_effect or "player.prepare()" in subtitle_delay_effect:
    print("PLAYER LAB GUARD FAILED: Changing subtitle delay must not rebuild or prepare the video source.", file=sys.stderr)
    raise SystemExit(1)
subtitle_download = main.split("val file = downloadPlayerLabSubtitle", 1)[1].split("finally { subtitleBusy = false }", 1)[0]
if "setMediaSource" in subtitle_download or "player.prepare()" in subtitle_download or "player.pause()" in subtitle_download:
    print("PLAYER LAB GUARD FAILED: Loading external subtitles must not interrupt video playback.", file=sys.stderr)
    raise SystemExit(1)
require(main, "accountRepository.currentState()", "UHD/4K playback must verify the saved Einthusan session instead of trusting a stale sid cookie.")
require(main, "session.sessionRejected", "A server-rejected session must stop UHD/4K playback with a sign-in prompt.")
require(main, "override fun onPlayerError(error: androidx.media3.common.PlaybackException)", "CDN/player errors must be surfaced instead of leaving the loading artwork indefinitely.")
require(main, "withTimeoutOrNull(30_000L)", "Playback must time out if no first video frame arrives.")
require(main, "Stream unavailable. Check your Einthusan login status", "Playback errors must explain that the stream may be unavailable or the login session expired.")
require(main, "if ((!firstFrameRendered || !logoFillComplete) && playbackError == null)", "The loading screen must remain until both logo and first frame are ready, and be replaced by a clear error state after playback fails.")
require(main, "Press Back to return to Movie Details and check your Account sign-in.", "The error state must explain how to recover.")
require(main, ".data(activeBackdropUrl)", "The loading artwork must render the resolved cached/fallback backdrop URL.")
legacy_player = main.split("private fun PlayerScreen(", 1)[1].split("\n@Composable", 1)[0]
require(legacy_player, "override fun onRenderedFirstFrame()", "The default player must reveal the stream only after Media3 renders a real video frame.")
require(legacy_player, "PlayerLabLogoProgress(", "The proven playback path must use the current cinematic logo loading component.")
require(legacy_player, 'Text("Loading movie"', "The default loading page must use the requested fixed label.")
require(legacy_player, "if (!firstFrameRendered || !logoFillComplete)", "Keep the current loading page over the proven video stream until both handoff conditions complete.")
require(legacy_player, "player.volume = 0f", "Keep playback muted behind the loading page.")
require(legacy_player, "if (firstFrameRendered && logoFillComplete) player.volume = 1f", "Unmute only after the first video frame and logo completion.")
require(legacy_player, "val phaseLimit = if (streamPrepared) 0.96f else 0.72f", "The restored player must retain the current staged logo progress.")
require(legacy_player, "val step = if (streamPrepared) 0.010f else 0.008f", "The restored player must keep gradual fill increments.")
require(legacy_player, "streamPrepared = true", "The faster logo phase must begin only after the working playback source is prepared.")
require(main, "var streamPrepared by remember { mutableStateOf(false) }", "Logo progress must distinguish stream resolution from actual playback readiness.")
require(main, "var logoProgress by remember(movie.id)", "Logo fill needs its own continuous visual progress state.")
require(main, "val phaseLimit = if (streamPrepared) 0.96f else 0.72f", "Logo fill must progress gently while resolving and accelerate only after a playable source is prepared.")
require(main, "val step = if (streamPrepared) 0.010f else 0.008f", "Logo fill phase speeds must remain gradual rather than jumping to completion.")
require(main, "val interval = if (streamPrepared) 120L else 200L", "Logo fill must advance continuously between resolver milestones.")
require(main, "while (logoProgress < phaseLimit && !firstFrameRendered && playbackError == null)", "Logo fill must wait for actual first-frame readiness before completing.")
require(main, "progress = logoProgress", "The displayed logo must use the smoothed progress state, not raw buffer milestones.")
if "logoProgress = maxOf(logoProgress, loadProgress.coerceIn(0f, 1f))" in main:
    print("PLAYER LAB GUARD FAILED: Raw resolver/buffer milestones must not snap the visual logo fill.", file=sys.stderr)
    raise SystemExit(1)
most_watched_restore = main.split("private fun restoreMostWatchedShelf(", 1)[1].split("private fun persistMostWatchedShelf(", 1)[0]
require(most_watched_restore, "filterNot { it.isDubbed }", "The cached Films you must watch shelf must exclude dubbed movies.")
most_watched_generation = main.split("val candidates = auditedRows.mapNotNull", 1)[1].split("val selected = candidates.shuffled()", 1)[0]
require(most_watched_generation, "filterNot { it.isDubbed }", "New Films you must watch selections must exclude dubbed movies before random selection.")
require(main, "import tv.einthusan.app.account.AccountState", "AccountState import must be present for playback session validation.")
if main.count("import tv.einthusan.app.account.AccountState") != 1:
    raise SystemExit("PLAYER LAB GUARD FAILED: AccountState must be imported exactly once to keep the playback session check compiling.")
print("Player Lab regression guard passed.")
