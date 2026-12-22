# EinthusanTV — Persistent Project Reference

_Last consolidated: 14 December 2026. Source branch: `feature/live-artwork-service`._

This is the durable product and engineering reference for future development sessions. Use it with the concise live checkpoint in [PROJECT_STATUS.md](PROJECT_STATUS.md). Verify the repository and Actions before treating any status below as current.

## Master development roadmap — mandatory reading

- The repository's authoritative feature roadmap is [ROADMAP.md](ROADMAP.md) on `feature/live-artwork-service`.
- Every new chat/development session must read `ROADMAP.md` **as well as** the opening live checkpoint in [PROJECT_STATUS.md](PROJECT_STATUS.md) and this reference. Do not omit the roadmap or use this reference as a substitute for it.
- `ROADMAP.md` owns the phased feature checklist, planned sequencing, task-level checkboxes and working notes. Use it to determine what remains planned and to select the next task only after agreement with the user.
- `PROJECT_STATUS.md` owns the current branch/commit, latest verified Actions build, blockers and dated implementation history. This reference owns durable architecture, principles and engineering guardrails.
- When work is completed, reconcile the relevant `ROADMAP.md` checkboxes and working notes with the actual source, successful CI and device evidence. Do not mark TV-dependent work complete from CI alone.
- Preserve the roadmap's explicit boundaries: keep Player Lab experimental and separate from normal playback; do not switch the default player without explicit user approval; keep the catalogue snapshot integration scoped and preserve live-site result ordering/IDs and safe fallback behaviour.

## Diagnostic ZIP automation — mandatory session handover

- Private diagnostic uploads are stored in the separate private repository: [Vijaye82/EinthusanTV-Diagnostics](https://github.com/Vijaye82/EinthusanTV-Diagnostics).
- **When the user says a new diagnostic was sent/uploaded, do not ask them to attach the ZIP again.** First inspect the corresponding diagnostic GitHub issue and the private repository's GitHub Actions workflow named **Analyse private diagnostic archive**.
- The workflow file is `.github/workflows/analyse-diagnostics.yml`. It is configured to run on pushes that change `reports/**/*.zip`, while retaining a manual `workflow_dispatch` fallback.
- The analysis script is `tools/analyse_diagnostics.py`. It retrieves the archive using the workflow token, validates and extracts `.log`, `.txt`, `.json`, and `.csv` files, produces `analysis-output/analysis-report.md`, and uploads the extracted files/report as a private Actions artifact with 14-day retention.
- For each new upload: check the latest workflow run and confirm it corresponds to the upload; inspect job steps/logs; retrieve the `diagnostic-analysis` artifact; read the extracted logs and report; then compare the evidence with earlier diagnostics before proposing a code change.
- **Do not claim analysis is complete merely because an issue exists or a workflow is queued.** Verify the run completed successfully and inspect its artifact contents. If automatic triggering failed, use the manual workflow dispatch with the exact ZIP path if the available GitHub action supports it; otherwise explain the tool limitation honestly.
- The automation change was committed in the diagnostics repository on 22 December 2026 (workflow commit `f52713a176934c1b450c6f13fdda9df5d8b61c26`). Its initial validation run was queued at last check; automatic processing of a newly uploaded ZIP has not yet been confirmed. Existing issue #15 predates the trigger change and is not retroactively processed by it.
- Keep diagnostic archives, extracted logs and reports private. Never expose cookies, session tokens, passwords or private account values in chat or project documentation.

## 1. App blueprint

### Purpose
EinthusanTV is a native, TV-first application for browsing the official Einthusan catalogue and accessing playback through the user's own authorised Einthusan account/session. The intended experience is a polished, Netflix-inspired interface that retains Einthusan branding and works naturally with a television remote.

### Target platforms
- Amazon Fire TV / Fire OS, including older Fire TV Stick hardware.
- Android TV / Google TV devices, including the Thomson Google TV Stick.
- Keep the app independent of Google Play Services so sideloaded Fire TV builds remain viable.
- Do not claim support or testing for other TV platforms unless separately verified.

### Product principles
- Remote-first navigation: clear focus, predictable Back behaviour, accessible shelf/grid movement.
- Preserve existing functionality while improving presentation and reliability.
- The official Einthusan website is the source for Einthusan catalogue/account/watch-page data. Do not substitute third-party movie sites as an Einthusan data source.
- Respect the user's own authorised account access. Do not expose cookies, session tokens or private account values.
- Distinguish website quality labels (such as 4K) from stream availability/resolution checks. Never infer one from the other.
- Catalogue metadata and artwork enrichment must not silently change movie IDs, ordering, counts or pagination.
- A successful CI build proves compilation/package creation, not real-device behaviour or successful live sign-in/playback.

## 2. Current architecture

### Android application
- Native Android application written in Kotlin.
- UI: Jetpack Compose / Material 3, designed for Android TV and Fire TV remote interaction.
- Application namespace and package: `tv.einthusan.app`.
- App entry points: `.EinthusanTvApplication` and `.MainActivity` (see `app/src/main/AndroidManifest.xml`).
- Android SDK: compile SDK 35, minimum SDK 23, target SDK 28. The lower target is an intentional compatibility choice for sideloaded TV distribution; review before changing.
- Java/JVM target: 17.
- Android Gradle Plugin: 8.7.3.
- Kotlin and Compose compiler plugin: 2.0.21.
- Gradle wrapper properties were not available at the path checked during this consolidation; verify the actual wrapper version from the repository before documenting it.

### Main libraries observed in `app/build.gradle.kts`
- Jetpack Compose BOM 2024.12.01; Activity Compose 1.10.0; Core KTX 1.15.0.
- AndroidX Security Crypto 1.1.0-alpha07.
- Lifecycle Runtime KTX 2.8.7.
- AndroidX Media3 ExoPlayer/UI 1.5.1.
- Coil Compose 2.7.0 for image loading.
- Jsoup 1.14.3 for HTML parsing, selected with older Fire OS runtime compatibility in mind.
- Android YouTube Player core 13.1.0 for the isolated Home trailer-preview experiment.

### Data and integrations
- Official Einthusan website: catalogue/browse/search and public movie watch-page metadata; no official API is assumed.
- Artwork service: configured through `ARTWORK_SERVICE_BASE_URL`, defaulting to `https://einthusantv-live-artwork.onrender.com`.
- Catalogue service base URL: Gradle property `einthusanCatalogBaseUrl`, defaulting to `https://einthusantv-k9mh.onrender.com`.
- Crash report endpoint: Gradle property/environment override, defaulting to `https://einthusantv-crashreporter.onrender.com/crash-report`.
- GitHub-hosted catalogue snapshot: `catalogue/current/catalogue.json`, with dated history under `catalogue/history/YYYY-MM-DD/`.
- Local persistence includes account/session handling, catalogue/cache state, My List/watch progress and other app preferences; confirm exact storage classes before changing.
- Do not put secrets, cookies, passwords, private session values or account identifiers in project documentation or diagnostics.

### Catalogue snapshot boundary
The audit/publisher remains a separate tooling pipeline, and the accepted snapshot is downloaded, validated and indexed locally in SQLite. Its use is deliberately scoped rather than universal:
- Cast/Director/Composer landing previews use the professional-credit index.
- Live Alphabet and Year/Decade result pages remain sourced and ordered by Einthusan; the app performs one bounded, batched SQLite lookup per published result page, keyed by exact language + Einthusan movie ID, to enrich matching cards (poster, synopsis, year, quality, dubbed/subtitle markers).
- Missing audit matches preserve the live result unchanged. The audit index never inserts/removes results or controls ordering, totals or pagination.
- Search text, playback/watch-page resolution and unrelated catalogue flows remain on their existing paths. Do not generalise snapshot use without explicit review.

### Repository layout confirmed
- `app/`: Android application.
- `tools/einthusan_catalogue_audit/`: independent official-site catalogue audit and snapshot publisher.
- `catalogue/current/`, `catalogue/history/`: accepted snapshot data and history.
- `catalogue/README.md`: snapshot acceptance rules and data scope.
- `.github/workflows/`: CI/build and audit workflows.
- `PROJECT_STATUS.md`: concise live checkpoint plus dated implementation history.
- `CATALOGUE_SNAPSHOT_HANDOVER.md`: detailed snapshot pipeline notes.
- `WORKING_APP_BACKUP_HANDOVER.md`: recovery branch rules.

## 3. Feature tracker

Status meanings: **Implemented** means documented as present in the source/status notes; it does not automatically mean device-verified. **Verify** means inspect current code/build/device before calling it complete.

### Implemented areas (verify current branch/build before relying on them)
- TV-first Compose interface, Einthusan branding and Netflix-inspired dark presentation.
- Home catalogue shelves, featured hero artwork, poster cards and remote navigation.
- Browse/discovery modes including Alphabet, Year, Cast, Popularity, Rating, Director and Composer; Search and filters.
- Movie Details screen with synopsis/credits and trailer-preview integration.
- Media3/ExoPlayer playback screen and Einthusan watch-route resolution.
- Einthusan account sign-in/session handling and sign-out confirmation.
- My List and Continue Watching/watch-progress persistence.
- App update UI/download-install flow.
- Account/session and startup/player diagnostics with privacy restrictions.
- Artwork recovery and metadata enrichment for visible search results.
- Independent official-site catalogue audit, validation, comparison and snapshot publishing.
- Android-side asynchronous snapshot download/validation/cache preload, isolated from existing app data flows.

### In progress / needs verification
- Verify the current head commit's Android Actions build and identify the latest distributable APK before sharing one.
- Verify current Fire TV and Google TV behaviour for remote focus, Back navigation, Home shelves, long movie titles, poster/trailer rendering and playback.
- Recheck account subscription/expiry parsing against current official account-page structure; never document private payment/account values.
- Confirm the featured artwork/trailer fallback chain behaves on actual devices and does not substitute posters for required landscape artwork.
- Confirm the latest enriched audit snapshot's coverage and acceptance report; keep absent labels distinct from proof that a feature is absent.
- Decide, only with explicit user approval, whether and how the isolated catalogue snapshot should later be integrated into app data flows.

### Future developments — deferred by user
- **Account session recovery and device migration:** revisit when prioritised. Investigate why a saved Einthusan session is rejected after moving to a replacement Fire TV; improve the distinction between rejected sessions and transient verification/network failures; make re-authentication transactional so an unsuccessful login cannot overwrite a previously saved session; and investigate official Einthusan-supported renewable authentication or device pairing.
- Do not transfer or copy session cookies between devices, assume token renewal is supported, or implement unofficial account/session sharing. Any migration design must use an authentication mechanism explicitly supported by Einthusan and protect credentials/session values.
- No implementation is authorised by this backlog entry. Reopen only when the user asks to prioritise this work.

### Outstanding validation
- Physical testing on actual Fire TV Stick and Thomson Google TV Stick hardware.
- Live authorised sign-in and playback validation.
- D-pad/Back/focus regression pass across Home, discovery, result grids, Movie Details and Settings.
- Startup reliability/memory behaviour on older Fire TV hardware.
- Verify app update installation and signing continuity on devices.
- Capture real device screenshots/videos for visual regressions.
- Reconcile any stale build numbers and queued/pending notes in the dated history against current GitHub Actions.

## 4. Technical decisions and guardrails

| Decision | Rationale / constraint |
|---|---|
| Kotlin + Jetpack Compose | Native Android TV UI with maintainable declarative screens and remote focus handling. |
| Minimum SDK 23 / target SDK 28 | Compatibility choice for older Fire TV and sideloaded distribution; don't change casually. |
| Avoid Google Play Services dependency | Keep Fire TV support viable. |
| Official Einthusan source for Einthusan data | Avoid third-party catalogue substitution and mismatched IDs/metadata. |
| Separate Einthusan source IDs from IMDb/catalogue IDs | Prevent identity collisions and incorrect watch-page resolution. |
| Listing counts are language-specific | The same film in two language listings counts twice; global unique movie IDs are tracked separately. |
| Snapshot publisher validates before replacing current | Prevent partial/truncated scans or large unexplained drops from replacing accepted data. |
| Snapshot use is scoped enrichment | Live Einthusan controls discovery, identity, ordering and pagination; SQLite audit data enriches only approved result/landing surfaces with exact ID + language matches. |
| Website quality marker differs from playback availability | A 4K website badge must not be inferred from UHD stream availability, or vice versa. |
| Preserve result IDs/order/counts/pagination during enrichment | Metadata/artwork improvements must not remove or reorder catalogue results. |
| Keep updater and stream-quality logic out of unrelated changes | These are sensitive existing flows; inspect and obtain approval before changing. |
| CI is not device testing | Build success only confirms the CI build/package stage. |

### Protected branch rules
- Active Android development branch: `feature/live-artwork-service`.
- Do not switch to, modify or merge into `main` unless the user explicitly instructs it.
- Protected recovery branch: `backup/nearly-working-app-2026-12-12`.
- Recovery commit: `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`.
- Recovery URL: https://github.com/Vijaye82/EinthusanTV/tree/backup/nearly-working-app-2026-12-12
- Treat the recovery branch as read-only forever: do not develop on it, delete it, rewrite it or force-push it.
- For recovery, inspect the backup and create a new working branch from it. Never overwrite the active branch without the user's explicit rollback decision.
- Keep catalogue audit/benchmark tooling separate from the production app unless explicitly approved.

## 5. Current working state

### Last documented state
The active feature-branch `PROJECT_STATUS.md` contains entries through 12 December 2026. It records:
- A separate official-site catalogue snapshot publisher and acceptance rules.
- Enriched listing-card metadata extraction.
- Android snapshot download/validation/cache preload, explicitly not consumed by existing app features.
- A protected recovery branch and strict branch rules.

### Verification caveat
The feature-branch status file contains dated historical build references, including old queued/pending runs. Those are not reliable proof of the current branch-head build. The latest branch head, current Actions status, and APK artifact must be checked at the start of the next coding session. No current physical device verification is asserted by this reference.

### Immediate next task
1. Read this reference and the top/current checkpoint in `PROJECT_STATUS.md`.
2. Inspect the actual `feature/live-artwork-service` head and latest Actions run.
3. Reconcile stale pending build notes and feature statuses against source and CI.
4. Update `PROJECT_STATUS.md` with a concise, accurate live checkpoint and link back here.
5. Continue only with the next user-approved feature/bugfix, on the active branch.

## 6. Session handover checklist
Before ending a development session, update:
- Current branch and exact commit SHA.
- Latest relevant build run, result and artifact link (if successful).
- Files changed and concise explanation.
- Tests/builds actually run.
- Device tests actually performed by the user (or explicitly state none).
- Known bugs and unresolved questions.
- Immediate next task.
- Protected recovery branch name/commit/URL and the no-main-without-permission rule.

Do not copy the entire chat into this file. Record durable decisions, verified state and actionable next steps only.


## Production promotion and branch policy — agreed 22 December 2026

- Continue all Android TV development, regression fixes, CI builds and preview APK production on `feature/live-artwork-service`.
- Do not treat APKs built from `main` as current development or production candidates while `main` remains behind the feature branch.
- When development is complete, and only after the user explicitly approves release readiness, validate the feature branch with successful CI/regression checks and physical TV testing (including navigation, sign-in and playback).
- Then promote the tested feature-branch app to `main` through a controlled merge/release. The feature branch remains the source of truth until that promotion is approved and completed.
- Before promotion, separate catalogue-audit scheduling from Android APK publishing. Audit-only changes on `main` must never trigger or publish an Android APK from older app source.
- Do not merge, replace, or otherwise modify app source on `main` as part of routine development. Do not touch the protected recovery branch.
- No automatic promotion: completion of development or CI success alone does not authorise a merge. Obtain the user's explicit approval before promoting to `main`.
