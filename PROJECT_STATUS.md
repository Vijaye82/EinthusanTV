# EinthusanTV — Project Handover

_Development handover for the active feature branch. The Android TV APK workflow refreshes this file automatically on `main`; feature-branch checkpoints are maintained manually._

## Repository
- GitHub: https://github.com/Vijaye82/EinthusanTV
- Production/default branch: `main`
- Active development branch: `feature/live-artwork-service`
- App: Kotlin / Jetpack Compose streaming-stick application
- Primary target devices: Amazon Fire TV Stick (Fire OS) and Thomson Google TV Stick (Google TV)
- No Hisense television-specific implementation or testing is assumed
- The active feature branch contains work newer than the main branch and has not been merged into `main`.

## Latest verified development build
- Workflow: Android TV APK
- Run: #298 — success
- Run URL: https://github.com/Vijaye82/EinthusanTV/actions/runs/46594134554
- Source commit: `03e3e1faaa67ca12048b49e692519d077ff90356`
- Commit: Fix artwork binding on movie details background
- APK artifact: `EinthusanTV-preview-apk` (about 13.4 MB; uploaded successfully)
- Previous run #297 failed during Kotlin compilation because `FeaturedHero` referenced an out-of-scope `artworkMovie`; commit #298 corrected the hero and details artwork references and the subsequent build passed.
- Main branch remains at build #284 (success), source commit `8b4c9c86d22e20dcd84e86662291bd7705882627`. Do not describe feature-branch changes as merged into main.

## Current direction
Netflix-inspired TV presentation while retaining Einthusan branding, existing features and Android TV / Fire TV remote usability.

## Implemented areas
- Compose TV interface, catalogue browsing, language and genre filters, search and My List.
- Home featured hero trailer preview: focus-triggered five-second delay, TMDB-selected YouTube Trailer/Teaser lookup, artwork fallback, and teardown when focus leaves the hero. Audible autoplay remains device/policy dependent and requires Fire TV / Thomson Google TV testing.
- Movie detail screen and Media3 / ExoPlayer playback screen.
- Einthusan account sign-in and direct playback resolution integration.
- Separate Einthusan source ID mapping from IMDb/catalogue IDs.
- Dark surfaces, Einthusan red accent, featured hero banner, horizontal shelves and taller posters.
- HD/UHD playback selection and corrected playback badge artwork.
- Live TMDB artwork API in `services/artwork-api`, with the TMDB token kept on the service rather than in the APK.
- Catalogue artwork enrichment (up to 40 titles per refresh, four concurrent lookups), on-demand lookup when movie details open, and fallback to Einthusan catalogue artwork.
- Movie-details viewport/focus work and UHD availability caching/checking.

## Next steps
1. Verify the deployed Render artwork service at its `/health` endpoint and confirm its `TMDB_READ_ACCESS_TOKEN` is configured, then verify a known TMDB match returns an eligible YouTube trailer.
2. Test audible autoplay, focus-loss stop/disposal, and artwork fallback on Amazon Fire TV Stick and Thomson Google TV Stick.
3. Confirm YouTube embed playback/policy compatibility on both devices before considering a merge to main. The latest APK build used the default service URL, but CI success does not verify the external service or TMDB responses.
4. Add the required TMDB attribution in the app before public distribution; review TMDB's current attribution and usage requirements.
5. Continue refining D-pad focus states and remote navigation across home shelves, navigation and movie details without disrupting existing focus paths.
6. Test catalogue loading, artwork, sign-in, UHD checks and authorised playback.
7. Capture real device screenshots and keep this handover current.

## Testing notes
- Build #298 confirms release compilation, APK packaging, artifact upload and preview release; it does not confirm runtime service availability, live Einthusan sign-in or stream playback.
- Render free web services can spin down; the first artwork lookup after inactivity may be delayed.
- Direct playback still needs real account/session testing.
- Auto and HD use the standard watch route; UHD adds the UHD request option. Do not assume Auto and HD are distinct stream variants without verification.
- Stable signing secrets are needed for reliable in-place APK updates; otherwise CI uses a debug-signed APK.
- Live artwork service validation is defined in `.github/workflows/validate-live-artwork.yml`; APK builds run through `.github/workflows/android-tv-apk.yml`.

## Working agreement
- GitHub source and latest Actions runs are the source of truth.
- Inspect current files, commits and build status before editing.
- Make changes directly in the active development branch, commit them and verify the resulting build.
- Keep feature-branch and main-branch checkpoints distinct until changes are merged.
- Continue from the latest verified checkpoint; do not duplicate completed work.
