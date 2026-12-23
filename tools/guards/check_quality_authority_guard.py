#!/usr/bin/env python3
"""Regression guard: source badges, never playback probes, own quality tiers."""
from pathlib import Path

main = Path("app/src/main/java/tv/einthusan/app/MainActivity.kt").read_text()
account = Path("app/src/main/java/tv/einthusan/app/account/EinthusanAccountRepository.kt").read_text()

start = main.index("private fun websiteQualityLabels(")
end = main.index("\nprivate fun qualityBadgesForMovie", start)
quality_fn = main[start:end]
assert 'if ("SD" in source) -> listOf("SD")' in quality_fn
assert '"HD" in source && "4K" in source -> listOf("4K_ICON", "HD")' in quality_fn
assert '"HD" in source && "UHD" in source -> listOf("UHD", "HD")' in quality_fn
assert '"HD" in source -> listOf("HD")' in quality_fn
assert "fourKAvailable" not in quality_fn.split("// The parameters remain", 1)[-1].split("val source", 1)[-1]
assert "uhdAvailable" not in quality_fn.split("// The parameters remain", 1)[-1].split("val source", 1)[-1]

effect_start = main.index("// Quality choices are metadata-only:")
effect_end = main.index("// The synopsis reports its real wrapped line count", effect_start)
details_effect = main[effect_start:effect_end]
assert "websiteQualityLabels(authoritativeLabel)" in details_effect
assert "repository.resolve(" not in details_effect
assert "probe(" not in details_effect

assert "selectedMovie = detail.copy(qualityLabel" not in main
assert "item.copy(qualityLabel = mergeQualityLabels" not in main
assert "item.copy(qualityLabel = reconcileDiscoveredQualityLabels" not in main

assert 'else -> "Einthusan Direct"' in account
assert 'PlaybackRequest.Quality.SD -> "SD"' not in account
assert 'PlaybackRequest.Quality.HD -> if (isUhd) "UHD" else "HD"' not in account
assert 'PlaybackRequest.Quality.AUTO -> if (isUhd) "UHD" else "HD"' not in account

print("Quality authority guard passed: only SD, HD, HD+UHD, HD+4K can be emitted; probes cannot mutate badges.")
