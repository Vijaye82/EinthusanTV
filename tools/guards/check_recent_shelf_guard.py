#!/usr/bin/env python3
"""Protect Recently Added startup loading and stable Home shelf geometry."""

from pathlib import Path

source = Path("app/src/main/java/tv/einthusan/app/MainActivity.kt").read_text(encoding="utf-8")

required = {
    "synchronous language-keyed cache restore": "var recentMovies by remember(language)",
    "startup cache restore": "restoreRecentShelf(context, it)",
    "direct five-page Recent query": 'websiteQuery = "find=Recent&lang=$selectedLanguage"',
    "five-page bound": "websiteEndPage = 5",
    "progressive results": "onPartialResults = { snapshot ->",
    "cached data retained during refresh": "cachedByLanguage.forEach { (cachedLanguage, movies) ->",
    "loading state cleared on completion": "recentShelfLoading = false",
    "fixed empty/loading shelf height": ".height(222.dp)",
    "loading state passed to Recently Added": "isLoading = recentShelfLoading, reserveEmptyHeight = true",
    "loading copy": "Loading Recently Added",
}
missing = [name for name, text in required.items() if text not in source]
if missing:
    raise SystemExit("Recently Added guard failed: missing " + ", ".join(missing))

recent_start = source.index("// Refresh Recently Added directly")
recent_end = source.index('LaunchedEffect(language) {\n        regionalHitMovies = emptyList()', recent_start)
recent = source[recent_start:recent_end]
if "RECENT_SHELF_HEAD_CHECK_START" in recent or "websiteEndPage = 1" in recent:
    raise SystemExit("Recently Added must not perform a separate page-one preflight")
if "finally {" not in recent or "recentShelfLoading = false" not in recent:
    raise SystemExit("Recently Added loading state must finish on success and failure")

print("Recently Added startup/loading regression guard passed.")
