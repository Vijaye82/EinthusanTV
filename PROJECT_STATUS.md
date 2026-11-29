# EinthusanTV — Project Handover

_Automatically refreshed by the Android TV APK build workflow._

## Repository
- GitHub: https://github.com/Vijaye82/EinthusanTV
- Main branch: `main`
- App: Kotlin / Jetpack Compose Android TV and Fire TV application

## Latest build checkpoint
- Latest completed build: #231 — failed during Android resource merging.
- Source commit: `0510cf6372aeb1d07ed47c2b7753018566c1fb78`
- Failure: duplicate `einthusantv_approved_master` resources existed as both JPG and WebP in `drawable-nodpi`.
- Resolution committed: remove the duplicate JPG and retain the existing WebP resource, preserving the shared Android resource name used by the manifest and Compose.
- Fix commit: `c7fd5654ac376d642ca7ba987e9bd1932b168595`
- Build 230 was successful: https://github.com/Vijaye82/EinthusanTV/actions/runs/46257070604
- Build 231 logs: https://github.com/Vijaye82/EinthusanTV/actions/runs/46258013657
- The fix commit triggers the next APK build; update this checkpoint after that run completes.

## Current direction
Netflix-inspired TV presentation while retaining Einthusan branding, features and Android TV / Fire TV remote usability.

## Implemented areas
- Compose TV interface, catalogue browsing, language and genre filters, search and My List.
- Movie detail screen and Media3 / ExoPlayer playback screen.
- Einthusan account sign-in and direct playback resolution integration.
- Separate Einthusan source ID mapping from IMDb/catalogue IDs.
- Initial Netflix-inspired refresh: dark surfaces, red accent, featured hero banner, horizontal shelves and taller posters.
- Home shelf D-pad focus ordering and full featured hero view.
- Approved EinthusanTV master logo integrated into launcher and cinematic startup intro; Android resource naming collision corrected by retaining one WebP resource.

## Next steps
1. Verify the post-fix APK build and inspect Actions logs if it fails.
2. Continue refining D-pad focus states and remote navigation across the home screen and shelves without regressing the restored hero layout.
3. Test catalogue loading, sign-in and authorised playback on a real Android TV / Fire TV device.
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
