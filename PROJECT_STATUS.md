# EinthusanTV — Project Handover

_Automatically refreshed by the Android TV APK build workflow._

## Repository
- GitHub: https://github.com/Vijaye82/EinthusanTV
- Main branch: `main`
- App: Kotlin / Jetpack Compose streaming-stick application
- Primary target devices: Amazon Fire TV Stick (Fire OS) and Thomson Google TV Stick (Google TV)
- No Hisense television-specific implementation or testing is assumed

## Latest build checkpoint
- Workflow run: #246
- Build result: failure
- Source commit: 1483ce44eebe44e3e7bf08a2bae23fea1f37b3ef
- Workflow: https://github.com/Vijaye82/EinthusanTV/actions/runs/46281732068
- APK: workflow artifact `EinthusanTV-preview-apk` and prerelease.

## Latest intro integration
- The approved startup clip is present at `app/src/main/res/raw/einthusantv_intro.mp4` (H.264/AVC MP4).
- Startup now plays the bundled clip full-screen with aspect-ratio fit and no playback controls, then transitions to Home when playback ends. Playback errors also exit the intro rather than trapping the user.
- CI build and physical-device playback are pending; no Fire TV Stick or Thomson Google TV Stick hardware test is claimed yet.

## Current direction
Netflix-inspired TV presentation while retaining Einthusan branding, features and Android TV / Fire TV remote usability.

## Implemented areas
- Compose TV interface, catalogue browsing, language and genre filters, search and My List.
- Movie detail screen and Media3 / ExoPlayer playback screen.
- Einthusan account sign-in and direct playback resolution integration.
- Separate Einthusan source ID mapping from IMDb/catalogue IDs.
- Initial Netflix-inspired refresh: dark surfaces, red accent, featured hero banner, horizontal shelves and taller posters.

## Next steps
1. Verify this build; inspect Actions logs if it fails.
2. Refine D-pad focus states and remote navigation across the home screen and shelves.
3. Test catalogue loading, sign-in and authorised playback on a Amazon Fire TV Stick and Thomson Google TV Stick.
4. Capture real device screenshots.
5. Keep this handover current as implementation and priorities change.

## Testing notes
- CI success confirms compilation and packaging, not live Einthusan sign-in or stream playback.
- Direct playback still needs real account/session testing.
- Auto and HD use the standard watch route; UHD adds the UHD request option. Do not assume Auto and HD are distinct stream variants without verification.
- Stable signing secrets are needed for reliable in-place APK updates; otherwise CI uses a debug-signed APK.

## Working agreement
- GitHub source and latest Actions runs are the source of truth.
- Inspect current files, commits and build status before editing.
- Make changes directly in the repository, commit them and verify the resulting build.
- Update this file when priorities, implementation status or known issues change.
- Continue from the latest verified checkpoint; do not duplicate completed work.
