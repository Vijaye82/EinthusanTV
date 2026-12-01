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
- Latest APK workflow: #315 — success
- Run URL: https://github.com/Vijaye82/EinthusanTV/actions/runs/46737436762
- Source commit: `c409e3064e1783cb42a0c2412d393639f5eeed4c`
- Commit: Do not label unverified HLS streams as UHD
- Previous UHD classifier workflow: #314 — success, https://github.com/Vijaye82/EinthusanTV/actions/runs/46737422832
- APK artifact: `EinthusanTV-preview-apk` (uploaded successfully; preview release published)
- Builds #314 and #315 both passed, including APK packaging, artifact upload and preview release. Build #315 includes the conservative UHD/HLS labelling correction.
- Main branch remains at build #284 (success), source commit `8b4c9c86d22e20dcd84e86662291bd7705882627`. Do not describe feature-branch changes as merged into main.

## Current direction
Netflix-inspired TV presentation while retaining Einthusan branding, existing features and Android TV / Fire TV remote usability.

## Implemented areas
- Compose TV interface, catalogue browsing, language and genre filters, search and My List.
- Home featured hero trailer preview: focus-triggered five-second delay, TMDB-selected YouTube Trailer/Teaser lookup, artwork fallback, and teardown when focus leaves the hero. The embedded player now attempts muted autoplay to better comply with TV WebView autoplay restrictions; device playback still requires testing.
- Movie detail screen and Media3 / ExoPlayer playback screen.
- Einthusan account sign-in and direct playback resolution integration.
- Separate Einthusan source ID mapping from IMDb/catalogue IDs.
- Dark surfaces, Einthusan red accent, featured hero banner, horizontal shelves and taller posters.
- HD/UHD playback selection and corrected playback badge artwork.
- Live TMDB artwork API in `services/artwork-api`, with the TMDB token kept on the service rather than in the APK.
- Catalogue artwork enrichment (up to 40 titles per refresh, four concurrent lookups), on-demand lookup when movie details open, and fallback to Einthusan catalogue artwork.
- Movie-details viewport/focus work and UHD availability caching/checking.
- TV remote focus routing: filter rows connect vertically to neighbouring sections; top navigation has explicit horizontal and page-entry targets; the Home hero connects to navigation and the first shelf; movie details return Up to the active navigation item; Settings has a defined entry target.
- Focus restoration after closing movie details returns to the originating shelf card (or the hero when opened there); returning from the player restores focus to the detail Play action.

## Next steps
1. Install the latest preview APK on both Amazon Fire TV Stick and Thomson Google TV Stick and validate the full D-pad path: top navigation, hero, filters, shelves, details, Settings, and return from player.
2. Re-test the featured trailer preview on both target sticks after the muted-autoplay change; confirm whether it starts automatically while the hero is focused.
3. Test focus-loss stop/disposal and artwork fallback on both target sticks. Preview is intentionally muted; opening the full trailer in YouTube remains available for audio.
4. Confirm YouTube embed playback/policy compatibility on both devices before considering a merge to main. The Render `/health` response confirmed `tmdbConfigured:true`; a diagnostic artwork lookup returned a valid poster, background and 11-character YouTube trailer ID. This verifies API lookup, not embedded WebView playback.
5. Add the required TMDB attribution in the app before public distribution; review TMDB's current attribution and usage requirements.
6. Test catalogue loading, artwork, sign-in, UHD checks and authorised playback.
7. Capture real device screenshots and keep this handover current.

## Testing notes
- Build #315 confirms release compilation, APK packaging, artifact upload and preview release; it does not confirm physical-remote behaviour, embedded trailer playback, live Einthusan sign-in or stream playback.
- Commits `acf8a2ec`, `410b2c07`, `b587519b` and `d6272a74` add/refine focus routing and focus restoration. Build #304 verifies the corrected Compose implementation compiles; actual navigation still requires physical-device testing.
- Runs #302 and #303 failed on Compose focus-handler return types; #304 contains the fix and passed.
- Render free web services can spin down; the first artwork lookup after inactivity may be delayed.
- Direct playback still needs real account/session testing.
- Auto and HD use the standard watch route; UHD adds the UHD request option. Do not assume Auto and HD are distinct stream variants without verification.
- Stable signing secrets are needed for reliable in-place APK updates; otherwise CI uses a debug-signed APK.
- UHD availability is now conservative: only a confirmed source labelled UHD enables the option; transient failures remain unknown, old schema-1 cache entries are ignored, and generic HLS fallback is no longer labelled UHD. Some genuine UHD delivered only through HLS may therefore not be advertised until resolution can be verified.
- Live artwork service validation is defined in `.github/workflows/validate-live-artwork.yml`; APK builds run through `.github/workflows/android-tv-apk.yml`.

## Working agreement
- GitHub source and latest Actions runs are the source of truth.
- Inspect current files, commits and build status before editing.
- Make changes directly in the active development branch, commit them and verify the resulting build.
- Keep feature-branch and main-branch checkpoints distinct until changes are merged.
- Continue from the latest verified checkpoint; do not duplicate completed work.
