#!/usr/bin/env python3
"""Fail-closed safeguards for Player Lab subtitle search, toggle and D-pad focus."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
SERVER = ROOT / "services/artwork-api/server.mjs"

def require(source: str, fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"PLAYER LAB GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)

main = MAIN.read_text(encoding="utf-8")
server = SERVER.read_text(encoding="utf-8")

require(server, r"/^(19|20)\d{2}$/.test(String(year || \"\"))", "Subtitle year validation must accept four-digit release years.")
require(server, r"/^\d{5,12}$/.test(imdbNumeric)", "IMDb ID validation must accept numeric IDs.")
require(server, r"/\.(srt|vtt)$/i.test(String(file?.file_name || \"\"))", "OpenSubtitles must recognise real SRT and VTT filenames.")
require(server, 'params.set("languages", languageCode)', "Search must retain the selected subtitle language filter.")
require(server, 'addAttempt([titleQuery, yearQuery].filter(Boolean).join(" "), false)', "Search must retry title/year without IMDb filtering.")
require(server, 'if (results.size > 0) break;', "Search must stop relaxing the query once selectable subtitle files are found.")
require(main, 'val settingsGearFocus = remember { FocusRequester() }', "The player gear must have its own focus target.")
require(main, 'val settingsMenuFocus = remember { FocusRequester() }', "The settings menu must have a separate focus target.")
require(main, '.focusProperties { left = rewindFocus; right = forwardFocus; up = settingsGearFocus; down = seekFocus }', "Play/Pause must navigate directly Up to Settings and Down to the timeline.")
require(main, '.focusProperties { up = playPauseFocus }', "The timeline must navigate directly Up to Play/Pause.")
require(main, '.focusProperties { down = settingsMenuFocus }', "The gear must navigate into the settings menu.")
require(main, 'showSettings -> settingsMenuFocus.requestFocus()', "Opening or returning to playback settings must restore focus to the settings menu.")
require(main, 'CC   Subtitles', "Subtitle On/Off must be clearly exposed as a dedicated toggle.")
require(main, 'setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, !subtitlesEnabled)', "Subtitle toggle must enable and disable Media3 text tracks.")
require(main, 'TextButton(enabled = !subtitleBusy, onClick = {', "Subtitle search must remain available independently of the subtitle display toggle.")
print("Player Lab guard passed (SRT/VTT parsing, year/IMDb validation, search fallback, subtitle toggle and explicit D-pad focus graph).")
