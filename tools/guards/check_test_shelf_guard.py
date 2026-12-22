#!/usr/bin/env python3
"""Regression guard for Home Test Shelf composer language matching."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
DATABASE = ROOT / "app/src/main/java/tv/einthusan/app/catalogue/CatalogueDatabase.kt"
source = DATABASE.read_text(encoding="utf-8")


def require(fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"TEST SHELF GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)


# Snapshot import historically lowercases professional-credit languages while
# movie language strings can retain source casing/whitespace. Every Test Shelf
# query must compare normalised language values on both sides of the join.
normalised_join = "LOWER(TRIM(p.language)) = LOWER(TRIM(m.language))"
require(normalised_join, "Composer queries must match credit and movie languages case/whitespace-insensitively.")
if source.count(normalised_join) + source.count("LOWER(TRIM(m.language)) = LOWER(TRIM(p.language))") < 4:
    print("TEST SHELF GUARD FAILED: language-normalised joins must cover language discovery, composer candidates, diagnostics and film lookup.", file=sys.stderr)
    raise SystemExit(1)

require("WHERE LOWER(TRIM(p.language)) = ?", "Composer candidate lookup must normalise the selected language.")
require("WHERE LOWER(TRIM(m.language)) = ? AND LOWER(TRIM(p.language)) = ?", "Composer film lookup must constrain both sides to the selected language.")
require("SELECT LOWER(TRIM(m.language)) AS language", "All-mode language discovery must return canonical language keys.")
# The diagnostic query now computes the canonical key in its joined_rows CTE
# and carries that value through the later grouped CTEs. Assert that projection
# rather than requiring the previous pre-CTE SELECT shape.
require(
    "SELECT LOWER(TRIM(m.language)) AS language, p.name, p.name_folded",
    "Diagnostic grouping must report canonical language keys.",
)

print("Test Shelf regression guard passed (normalised language joins, selected-language candidate lookup, film lookup and diagnostics).")
