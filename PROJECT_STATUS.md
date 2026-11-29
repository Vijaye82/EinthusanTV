# EinthusanTV — Project Handover

_Automatically refreshed by the Android TV APK build workflow._

## Repository
- GitHub: https://github.com/Vijaye82/EinthusanTV
- Main branch: `main`
- App: Kotlin / Jetpack Compose streaming-stick application
- Primary target devices: Amazon Fire TV Stick (Fire OS) and Thomson Google TV Stick (Google TV)
- No Hisense television-specific implementation or testing is assumed

## Latest build checkpoint
- Workflow run: #249
- Build result: failure
- Source commit: 3cb98d7d5a2eebd49dd5d299e397136a2646ac23
- Workflow: https://github.com/Vijaye82/EinthusanTV/actions/runs/46311859719
- APK: workflow artifact `EinthusanTV-preview-apk` and prerelease.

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

## Approved startup intro source
- Use `app/src/main/res/raw/EinthusanTV_NoFlash_1080p.mp4` as the approved startup video. Android resource identifier: `R.raw.einthusantv_noflash_1080p`.
- The earlier `einthusantv_intro` asset is not the intended video. The startup player now references the exact NoFlash 1080p file.
- Build and Fire TV Stick / Thomson Google TV Stick playback verification are still required.
