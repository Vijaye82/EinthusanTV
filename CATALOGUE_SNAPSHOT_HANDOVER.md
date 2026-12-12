# Catalogue snapshot pipeline — handover

## Active development branch
- Continue on `feature/live-artwork-service` only.
- Do not switch to, merge into, or modify `main` unless the user explicitly asks.
- The catalogue audit is independent of app behaviour. Do not connect the snapshot to existing UI/data flows without explicit approval.

## Protected working-app backup
- Backup branch: `backup/nearly-working-app-2026-12-12`
- Snapshot commit: `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`
- URL: https://github.com/Vijaye82/EinthusanTV/tree/backup/nearly-working-app-2026-12-12
- This is a read-only full-repository recovery point. Never delete, rewrite, force-push, or develop on it.
- If rollback is needed, inspect it and create a fresh working branch from it. Do not overwrite the active feature branch unless the user explicitly chooses rollback.
- It is a source-code recovery point, not proof that every feature has been physically tested on a TV.

## Catalogue pipeline implemented
- Audit source: official `https://einthusan.tv/` result listings only.
- Existing audit script: `tools/einthusan_catalogue_audit/audit.py`.
- Snapshot comparator/publisher: `tools/einthusan_catalogue_audit/publish_snapshot.py`.
- GitHub workflow: `.github/workflows/einthusan-catalogue-audit.yml`.
- Snapshot storage: `catalogue/current/` and `catalogue/history/YYYY-MM-DD/`.
- First valid scan is accepted when there is no baseline.
- Candidate is accepted when listings increase or remain the same; a decline of up to 1% is accepted with a warning; a decline greater than 1% is rejected and the last accepted current snapshot remains untouched.
- Page request failures or page-limit truncation reject publication. Per-filter count discrepancies are reported as warnings.
- Listing count is language-listing count, not globally unique film count. The same movie ID in two language sections counts twice; global unique IDs are reported separately.

## App preload boundary
- `app/src/main/java/tv/einthusan/app/catalogue/GitHubCatalogueStore.kt` downloads and validates the current JSON snapshot and atomically caches it.
- `EinthusanTvApplication` starts the preload asynchronously and retains the parsed JSON separately in `approvedCatalogueSnapshot`.
- No current screen, Home, Alphabet, Year, Cast, search, artwork, playback or existing catalogue repository consumes it. If the GitHub snapshot is absent and there is no local cache, the existing live catalogue path remains in use.
- Do not wire the snapshot into existing app features until the user explicitly asks for the next integration stage.

## Current data-scope limitation
The audit currently extracts listing-level ID, title, language, year, poster URL and source URL. It does not yet crawl every film detail page for stream quality, dubbed status, CC/subtitles, trailer, cast, runtime or other fields. These are explicitly identified as not collected; do not infer them.

## Scheduling limitation
The workflow supports manual dispatch and feature-branch changes. GitHub scheduled workflows only run when their workflow file exists on the repository's default branch. Do not add it to `main` without the user's explicit permission. Until then, do not claim the audit runs daily automatically.

## Latest relevant prior verification
- Audit run #4: https://github.com/Vijaye82/EinthusanTV/actions/runs/48994649248 — succeeded for the listing scan and report export; four per-filter count discrepancies remained warnings.
- Android build #1094: https://github.com/Vijaye82/EinthusanTV/actions/runs/48994649104 — succeeded before the new preload code was added. A new build is required for the latest app changes.
