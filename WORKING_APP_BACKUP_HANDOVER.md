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


## Authoritative playback-quality rule — 23 December 2026
- The only valid quality combinations are `SD`, `HD`, `HD + UHD`, and `HD + 4K`. `SD` is mutually exclusive with `HD`; `UHD` and `4K` are alternatives; `UHD`/`4K` may appear only alongside `HD`.
- The audited catalogue badge is the initial authority. Once the live Einthusan search-page badge resolves for Movie Details, that live badge is the current authority. Playback resolution/probes must never add, remove, upgrade, downgrade, or infer a displayed quality badge.
- Movie Details no longer probes SD/HD/UHD/4K to decide which quality buttons/badges to display. It derives the available choices from the authoritative badge only. Resolver URLs without positive stream identification remain generically labelled, not HD/SD. A requested quality is not proof that the returned URL has that quality.
- Added `tools/guards/check_quality_authority_guard.py` to Android CI to protect the four allowed combinations, prohibit probe-based Movie Details quality discovery, and prevent resolver-request labels from masquerading as verified stream quality.
- Source commits: `8db5767` (Movie Details authority), `cc1d730` (resolver labels), `5609b56` (guard), `e8de1bf` (CI wiring). Android CI and device verification pending. Confirm the exact expected badges on Killer (2026 Tamil dubbed: HD only) and Parasakthi (1952: SD only) on TV after installing the resulting APK.


## Weekly Most Watched Home Test Shelf — 23 December 2026
- The user explicitly approved connecting the existing bottom Test Shelf to the daily audit catalogue.
- Shelf title: `TEST – MOST WATCHED`. It uses only records with the audit `must_watch` flag set; it does not infer Most Watched from the poster artwork or a live popularity result.
- It selects up to 15 distinct films at random per app language selection (including a separate `All` selection). The device-local week starts Monday.
- Selected movie snapshots and the Monday week key are persisted per language in app preferences. The same selection is restored after app restarts; an app left running regenerates at the next Monday boundary.
- If fewer than 15 films qualify, all qualifying films are shown. The existing shelf identity is reused; no duplicate shelf is created.
- The Android workflow runs the expanded `tools/guards/check_test_shelf_guard.py` regression guard. CI and physical TV validation remain pending until the latest workflow completes and the APK is tested.
- The earlier instruction that the audit snapshot must remain disconnected from Home is superseded only for this explicitly approved Most Watched shelf. Other screens remain unchanged.
