#!/usr/bin/env python3
"""Regression guard for Home Test Shelf language matching and weekly Most Watched selection."""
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

# The repurposed bottom shelf must use the exact audited must_watch flag,
# scope records to the selected language, and persist a random weekly set.
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
main_source = MAIN.read_text(encoding="utf-8")
for forbidden in [
    "java.time.LocalDate.now()",
    "java.time.temporal.TemporalAdjusters",
    "java.time.ZoneId.systemDefault()",
]:
    if forbidden in main_source:
        print(f"TEST SHELF GUARD FAILED: Fire OS-incompatible java.time call remains: {forbidden}", file=sys.stderr)
        raise SystemExit(1)
DATABASE = ROOT / "app/src/main/java/tv/einthusan/app/catalogue/CatalogueDatabase.kt"
database_source = DATABASE.read_text(encoding="utf-8")
BUILD = ROOT / "app/build.gradle.kts"
build_source = BUILD.read_text(encoding="utf-8")
for fragment, description in [
    ("isCoreLibraryDesugaringEnabled = true", "Older Fire OS must receive Java library API desugaring."),
    ('coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:', "The desugared Java library must be packaged for older Android runtimes."),
]:
    require(fragment, description, build_source)
for fragment, description in [
    
    ("private fun mostWatchedWeekStart()", "Weekly rotation must use a Monday week boundary."),
    ("Audit snapshot refresh source=", "Startup diagnostics must report snapshot refresh and Most Watched counts."),
    ("java.util.Calendar.MONDAY", "The persisted weekly key must begin on Monday using Fire OS-compatible calendar APIs."),
    ("calendar.add(java.util.Calendar.DAY_OF_MONTH, -daysSinceMonday)", "The weekly key must rewind to the Monday of the current week."),
    ("MOST_WATCHED_SHELF_CACHE_PREFIX", "Selections must be persisted separately by language."),
    ("restoreMostWatchedShelf(context, selectedLanguage, weekStart)", "The current weekly selection must be restored across app restarts."),
    ("persistMostWatchedShelf(context, selectedLanguage, weekStart, selected)", "New selections must be persisted for the current language and week."),
    ("val selected = candidates.shuffled().take(15)", "The shelf must randomly choose no more than 15 audited candidates."),
    ('val testShelfTitle = "Films you must watch"', "The audited Most Watched shelf must retain its approved Home title."),
    ('"home-test-most-watched"', "The existing test shelf identity must be repurposed, not duplicated."),
    ("findMostWatched(selectedLanguage.takeIf", "The shelf must follow the app's selected language."),
]:
    require(fragment, description, main_source)

PUBLISHER = ROOT / "tools/einthusan_catalogue_audit/publish_snapshot.py"
publisher_source = PUBLISHER.read_text(encoding="utf-8")
for fragment, description in [
    ('"must_watch":metadata.get("must_watch",False)', "The published catalogue must preserve the audited Most Watched flag."),
    ('"must_watch":"marked" if metadata.get("must_watch") else "not_marked"', "The published metadata status must expose Most Watched marking."),
]:
    require(fragment, description, publisher_source)

STORE = ROOT / "app/src/main/java/tv/einthusan/app/catalogue/GitHubCatalogueStore.kt"
store_source = STORE.read_text(encoding="utf-8")
for fragment, description in [
    ("database.mostWatchedRecordCount() > 0L", "A cached snapshot missing Most Watched flags must be re-imported."),
    ("indexedMostWatchedCount > 0L", "The 24-hour refresh throttle must be bypassed while the Most Watched index is empty."),
    ("Most Watched index is empty; bypassing daily catalogue refresh throttle", "The forced refresh path must be visible in diagnostics."),
    ("fun mostWatchedRecordCount(): Long", "The audit store must expose the indexed Most Watched record count."),
]:
    require(fragment, description, store_source)

for fragment, description in [
    ("fun findMostWatched(language: String? = null)", "The audit index must expose Most Watched records by language."),
    ('"must_watch=1 AND LOWER(TRIM(language))=?"', "A selected language must constrain the audited Most Watched query."),
]:
    require(fragment, description, database_source)

print("Most Watched weekly Test Shelf guard passed (audited flag, selected language, Monday rotation, persistence and 15-film cap).")
