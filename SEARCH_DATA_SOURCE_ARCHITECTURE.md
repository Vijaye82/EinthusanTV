# Search Pages and Daily Audit Data Architecture

**Repository:** `Vijaye82/EinthusanTV`  
**Branch reviewed:** `feature/live-artwork-service`  
**Code baseline reviewed:** `61517e841e22900531a88fa94a7498349b4b136f`

This note records the observed search-page behaviour at the code baseline above and the agreed target architecture. It is documentation only; it does not change application behaviour.

## Core principle

The Einthusan live website should be the **single source of truth for search results**:

- Which films appear in a listing.
- Search/filter membership.
- Result ordering.
- Pagination and page availability.

The daily catalogue audit is a **supplementary enrichment source**, not a competing catalogue. When a live website result has a matching audit record (matched by movie ID), the app may add or improve metadata. When no audit record exists, the live website result must remain visible with its website-provided data.

Conceptually:

`Einthusan live listing -> website result set and order -> match audit records by movie ID -> enrich matching films -> display all website results`

## Current behaviour by search page

### 1. Cast

- Cast/actress names and their order come from the live Einthusan browse page via `artworkRepository.loadBrowseOptions(language)`.
- Landing previews first query the daily audit database using `findMoviesByProfessional(person.name, language, 1)` for a Lead/Supporting credit.
- If the audit has no match, the app falls back to the live profile filmography.
- If no previews resolve, it falls back to Home catalogue movies enriched with audit data using `findByMovieId`.
- Selecting a person uses live website search/filmography.
- Final live Cast results are enriched by movie ID using audit metadata such as year, synopsis, poster, quality label, dubbed and subtitle flags.

**Assessment:** Final results are website-backed and audit-enriched. Landing previews can be audit-first.

### 2. Year

- Year options come from live browse data.
- Selecting a year queries the live Einthusan catalogue.
- Result membership, order and pagination are website-backed.
- No direct audit lookup is used in the final search path.

**Assessment:** Already follows the website-first result model.

### 3. Popularity

- Popularity options come from live browse data.
- The app queries the live website catalogue.
- The website controls result membership, order and pagination.
- No direct audit lookup is used in the final search path.

**Assessment:** Already follows the website-first result model.

### 4. Director

- Director list and order come from the live website browse page.
- Landing previews use the audit database's batched `findLatestMoviesByProfessionals(... roles = ["director"])` query.
- Missing audit matches fall back to the live director profile filmography.
- If no previews resolve, the Home catalogue fallback is enriched using audit `findByMovieId`.
- Selecting a director uses live website filmography.
- Selected Director results are not directly audit-enriched in the final search path.

**Assessment:** Selection/results are website-backed, but landing previews may be audit-driven.

### 5. Composer

- Composer list and order come from the live website browse page.
- Landing previews use batched audit lookups with roles `["composer", "music director"]`.
- Missing audit matches fall back to the live composer profile filmography.
- If no previews resolve, the Home catalogue fallback is enriched from audit by movie ID.
- Selecting a composer uses live website filmography.
- Selected Composer results are not directly audit-enriched in the final search path.

**Assessment:** Similar to Director: website-backed selection/results, with audit-first landing previews.

### 6. Text Search

- The app queries the daily audit database for a temporary title preview using `searchPreviewTitles(term, language, 12)` while the live website request is in flight.
- The audit preview is provisional only.
- Final results come from the live website.

**Assessment:** Website is authoritative for final results.

### 7. Alphabet

- Selecting a letter or `#` invokes live catalogue search.
- Result membership, order and pagination come from the website.
- No direct audit lookup is used in the final search path.

**Assessment:** Already follows the website-first result model.

### 8. Rating

**This is the current architectural exception.**

- The app does not fetch a live Rating listing.
- On entry, it refreshes the daily audit and reads all records for the selected language using `findAllByLanguage`.
- The entire displayed result list is constructed from audit records.
- Overall average is calculated from five audited category scores: Action, Comedy, Romance, Storyline and Performance.
- The audit controls which films appear and supplies fields including title, poster, synopsis, year, trailer URL, quality, dubbed/subtitle flags and rating count.

**Assessment:** Rating currently uses the audit as its primary catalogue source. This conflicts with the agreed website-first architecture.

## Target architecture for every search page

1. Request the listing/results from the live Einthusan website.
2. Preserve the website's result set, order, filters and pagination.
3. For each returned film, look up the daily audit record by the stable movie ID.
4. If a matching record exists, enrich the website film with available audit fields (for example category ratings, overall rating, synopsis, year, poster, quality, dubbed/subtitle markers).
5. If no audit record exists, retain the website film and its existing metadata. Do not remove it, replace it, or change its position because the audit has no match.
6. Do not let audit-only records introduce extra films into a website search result list.

The audit may be used for supplementary display metadata or temporary UI hints, but it must not silently become the authority for a page's film membership.

## Recommended correction order

### Priority 1: Rating

- Fetch the live Rating listing from Einthusan.
- Keep the website's film set, ordering and pagination.
- Match each website result to the audit by movie ID.
- Attach category scores and the calculated overall rating where a match exists.
- Enrich other metadata where appropriate.
- Keep every website result even when no audit match exists.
- Do not append audit-only films to the listing.

### Priority 2: Professional landing previews

Review Cast, Director and Composer landing previews so the live website remains the authority for which films are associated with a selected professional. The audit can enrich those live films, but should not independently determine the preview set or force an audit-derived Home fallback where that changes the website-backed association.

### Other pages

Year, Popularity, Alphabet and final Text Search already use live website results. Keep that behaviour. Cast final results already have audit enrichment; consider consistent enrichment for Director and Composer final results if the relevant metadata is useful and available.

## Daily audit data lifecycle

The app's `GitHubCatalogueStore` downloads/opens the daily catalogue snapshot and exposes it through a local SQLite database. The database supports indexed lookups used by the search flows above. The store's refresh outcomes include `UNCHANGED`, `DOWNLOADED`, `CACHED` and `NO_SNAPSHOT`; the current app refreshes it once per app session, with Rating also refreshing on entry.

This local database is a read-optimised enrichment index. Its availability or coverage must not determine whether a live website result is shown.

## Scope and status

- This document describes the implementation observed at baseline commit `61517e841e22900531a88fa94a7498349b4b136f`.
- The Rating behaviour described above is an observed deviation, not the desired design.
- The target architecture is the agreed direction for future implementation.
- No Kotlin, UI, playback, workflow or catalogue-generation code is changed by adding this document.
- Re-check the relevant source before implementing, because behaviour may have changed since the baseline commit.
