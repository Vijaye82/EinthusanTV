# Approved catalogue snapshots

This directory is reserved for the official Einthusan website catalogue snapshots.

## Published files

- `current/catalogue.json`: latest accepted listing-level snapshot consumed by the app's isolated preload/cache.
- `current/manifest.json`: schema, UTC generation time, record count and acceptance comparison.
- `history/YYYY-MM-DD/catalogue.json`: dated copy of each accepted snapshot.
- `history/YYYY-MM-DD/manifest.json`: dated acceptance record.

The workflow compares the new audit with `current/manifest.json`. If there is no prior accepted snapshot, the first valid scan becomes the baseline. If the listing count is higher or unchanged, it is accepted. If it is lower by no more than 1%, it is accepted with a warning. A decrease greater than 1% is rejected and the previous current snapshot is retained. Page failures and page-limit truncation always reject publication. Per-filter expected-count discrepancies remain visible warnings and do not by themselves reject an otherwise successful scan.

The total is the sum of distinct movie IDs within each language listing. A movie appearing in two language sections counts twice in the listing total; the global unique-ID count is reported separately.

## Current data scope

The first schema is based on official Einthusan result-listing pages: movie ID, title, language, year when present, poster URL when present, and source URL. Detail-page fields (stream quality, dubbed status, subtitle/CC availability, trailer, cast and other metadata) are not yet collected by this listing audit. Those fields are marked as not collected/unavailable rather than guessed.

## Workflow

Run **Einthusan catalogue audit** manually from GitHub Actions on `feature/live-artwork-service`, or let an audit-tool change trigger it. The workflow currently does not have a working daily schedule: GitHub scheduled workflows require the workflow file to be present on the repository's default branch. The default branch has deliberately not been changed; do not copy this workflow to `main` without the user's explicit permission.

## App integration boundary

The Android app downloads `current/catalogue.json` from the raw GitHub URL into a separate local cache and parses it into an application-level property. No existing screen, catalogue repository, search, browse, artwork or playback code reads this snapshot yet. The live app data paths remain authoritative until the user explicitly approves a later integration stage.
