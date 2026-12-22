#!/usr/bin/env python3
"""Regression guard for Home Test Shelf composer language matching."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
DATABASE = ROOT / "app/src/main/java/tv/einthusan/app/catalogue/CatalogueDatabase.kt"
source = DATABASE.read_text(encoding="utf-8")


def require(fragment: str, description: str, text: str = source) -> None:
    if fragment not in text:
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
require(
    "SELECT LOWER(TRIM(m.language)) AS language, p.name, p.name_folded",
    "Diagnostic grouping must report canonical language keys.",
)

print("Test Shelf regression guard passed (normalised language joins, selected-language candidate lookup, film lookup and diagnostics).")

# Verified aliases live in a separate registry; raw snapshot and imported names are
# never rewritten. The current implementation unions movie IDs in Kotlin sets,
# rather than using a SQL COUNT(DISTINCT ...) expression.
ALIASES = ROOT / "app/src/main/java/tv/einthusan/app/catalogue/ComposerAliasRegistry.kt"
alias_source = ALIASES.read_text(encoding="utf-8")
for fragment, description in [
    ('fun canonicalKey(language: String, name: String)', "Language/name canonicalisation must be explicit."),
    ('names = setOf("Debojyoti Mishra", "Debajyoti Mishra")', "Verified Bengali/Hindi spelling aliases must be curated."),
    ('names = setOf("A. R. Rahman", "A.R. Rahman", "A.R Rahman", "A.R.Rahman")', "Tamil A. R. Rahman punctuation aliases must be curated."),
]:
    require(fragment, description, alias_source)

for fragment, description in [
    ("ComposerAliasRegistry.canonicalKey(language, name)", "Language eligibility must group verified aliases."),
    ("ComposerAliasRegistry.canonicalKey(foldedLanguage, name)", "Composer eligibility must group verified aliases."),
    ("MutableSet<String>", "Composer film counts must accumulate distinct movie IDs in sets."),
    ("groups.getOrPut(language to identity) { linkedSetOf() }.add(movieId)", "Language eligibility must union movie IDs per canonical identity."),
    ("entry.second.add(movieId)", "Composer eligibility must union movie IDs per canonical identity."),
    (".filter { it.value.size >= minimum }", "Language eligibility must apply the minimum to the distinct-ID set size."),
    ("groups.values.filter { it.second.size >= minimum }", "Composer eligibility must apply the minimum to the distinct-ID set size."),
    ("ComposerAliasRegistry.aliasesFor(foldedLanguage, name)", "Film retrieval must include the selected identity's verified aliases."),
    ("LOWER(TRIM(p.name)) IN ($placeholders)", "Film retrieval must query all verified alias names."),
]:
    require(fragment, description)

# The diagnostics intentionally uses SQL DISTINCT counts; verify it still
# reports distinct movie IDs independently of the in-memory eligibility path.
require("COUNT(DISTINCT movie_id)", "Diagnostic counts must remain distinct by movie ID.")

print("Test Shelf verified-alias guard passed (separate registry, Kotlin distinct-ID unions and alias-aware retrieval).")
