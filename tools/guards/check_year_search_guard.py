#!/usr/bin/env python3
"""Fail-closed regression guard for Year results parsing and diagnostics."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/java/tv/einthusan/app/catalog/CatalogRepository.kt"
source = SOURCE.read_text(encoding="utf-8")
MAIN = ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt"
main = MAIN.read_text(encoding="utf-8")


def require(fragment: str, description: str) -> None:
    if fragment not in source:
        print(f"YEAR GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)

def require_main(fragment: str, description: str) -> None:
    if fragment not in main:
        print(f"YEAR GUARD FAILED: {description}", file=sys.stderr)
        raise SystemExit(1)


# Keep Year/Decade requests on the official Einthusan results endpoint.
require('val base = "https://einthusan.tv/movie/results/"',
        "Year results must continue to use the official Einthusan results endpoint.")
require('websiteQuery?.contains("find=Year"',
        "Year browse queries must retain their dedicated cache/search classification.")
require('websiteQuery?.contains("find=Decade"',
        "Decade browse queries must retain their dedicated cache/search classification.")

# Require actionable HTTP and parser diagnostics on every fetched page.
require("YEAR_HTTP status=$responseStatus requestedUrl=$pageUrl finalUrl=$responseFinalUrl",
        "Log HTTP status and requested/final URLs for Year responses.")
require("contentType=$responseContentType htmlChars=",
        "Log response content type and HTML size.")
require("YEAR_PARSE_COUNTS page=$pageNumber requestedUrl=$pageUrl finalUrl=$responseFinalUrl",
        "Log page URL and raw markup/card selector counts.")
require("watchLinks=${watchAnchors.size}",
        "Log the number of watch links discovered.")
require("parsedCards=${movies.size} posterUrls=${posterUrlsExtracted}",
        "Log parsed card and extracted poster URL counts.")

# Keep resilient card identification and poster extraction, without weakening identity.
require('it.attr("href").contains("/watch/", ignoreCase = true)',
        "Identify movie records through official watch links.")
require('candidate.tagName().equals("li", ignoreCase = true)',
        "Prefer the official list-item movie card structure.")
require('candidate.selectFirst(".block1") != null',
        "Recognise the poster block in the established result-card structure.")
require('candidate.selectFirst(".block2") != null',
        "Recognise the details block in the established result-card structure.")
require("extractPosterUrl(posterImage, pageUrl)",
        "Extract poster URLs from the result-card poster image.")
require("extractPosterFromStyles(posterBlock, pageUrl)",
        "Retain the background/style poster URL fallback.")
require('if (title.isBlank()) return@mapNotNull null',
        "Reject cards without a title rather than creating invalid records.")
require('if (watchAnchors.isNotEmpty() && movies.isEmpty())',
        "Reject pages where watch links exist but no cards parse.")
require('if (pageNumber > 1 && movies.isEmpty())',
        "Reject empty later result pages.")
require('if (pageNumber == 1 && pageCount > 1 && movies.isEmpty())',
        "Reject paginated first pages with no parsed cards.")

# Audit enrichment must be batched and must not replace live Year results.
require_main('castSnapshotStore.findByMovieIds(websiteMovies.map { movie ->',
        "Year result pages must use one batched audit lookup rather than one query per movie.")
require_main('val useAuditEnrichment = true',
        "Every live website search mode, including Year/Decade, must opt into audit metadata enrichment.")
require_main('auditById["${movie.language.lowercase()}|$movieId"]',
        "Audit matches must be keyed by exact language and Einthusan movie ID.")
require_main('posterUrl = auditPoster ?: movie.posterUrl',
        "Missing audit posters must fall back to the live result artwork.")

# Preserve progressive Year publication independently of layout code.
require('if (allowPartialPageFailures && pages[1].orEmpty().isNotEmpty())',
        "Publish parsed page one before waiting on subsequent page fetches.")
require('publish(listOf(1), enrich = false)',
        "Publish initial Year cards without blocking on enrichment.")

print("Year results regression guard passed (HTTP diagnostics, URL/count telemetry, card parsing, poster fallbacks and empty-page rejection).")
