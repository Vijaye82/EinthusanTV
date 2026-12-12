# Working app backup — handover note

## Purpose
A protected working copy of the EinthusanTV repository has been saved on GitHub so development can be rolled back to the current nearly-working app state if later catalogue or app work causes problems.

## Backup location
- Repository: https://github.com/Vijaye82/EinthusanTV
- Backup branch: `backup/nearly-working-app-2026-12-12`
- Snapshot commit: `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`
- Snapshot source branch: `feature/live-artwork-service`

The backup branch was created directly from that exact commit. It is a full repository snapshot, not just an APK or selected app files.

## Important working rules
- Continue normal development on `feature/live-artwork-service`.
- Do not develop directly on or move the backup branch.
- Do not delete, rewrite, or force-push the backup branch.
- Do not switch to `main`, merge into `main`, or modify `main` unless the user explicitly asks.
- Keep the independent Einthusan catalogue audit separate from Android app functionality unless the user explicitly approves app integration.

## Rollback / recovery
If later work breaks the app, inspect this backup first. To resume from the saved state, create a new working branch from `backup/nearly-working-app-2026-12-12` (or check out that branch locally for inspection). Do not overwrite the current feature branch until the user explicitly chooses the rollback.

GitHub branch URL:
https://github.com/Vijaye82/EinthusanTV/tree/backup/nearly-working-app-2026-12-12

## Snapshot caveat
This preserves the repository source exactly as it existed at commit `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`. It is a recovery point, not a claim that every feature has been physically tested on a TV. Check the relevant GitHub Actions build and perform device testing before treating any APK as fully verified.

## Handover reminder
Always tell the next development session that this backup exists and must be retained as the rollback point. The user specifically requested that this arrangement not be lost between handovers.


## Catalogue snapshot pipeline — 12 December 2026
- Snapshot pipeline handover: [CATALOGUE_SNAPSHOT_HANDOVER.md](CATALOGUE_SNAPSHOT_HANDOVER.md).
- Snapshot storage is in `catalogue/current/` and `catalogue/history/YYYY-MM-DD/`; see [catalogue/README.md](catalogue/README.md) for acceptance rules and current field scope.
- Android preload is deliberately isolated: it downloads/parses/caches the snapshot but does not feed any existing app screen or repository. Do not connect it to Home, Alphabet, Year, Cast, search, artwork or playback without explicit user approval.
- Keep working on `feature/live-artwork-service`; never touch `main` unless explicitly asked. Preserve the protected backup branch above unchanged.
