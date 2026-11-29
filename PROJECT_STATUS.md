# EinthusanTV — Project Handover

_Automatically refreshed by the Android TV APK build workflow._

## Repository
- GitHub: https://github.com/Vijaye82/EinthusanTV
- Main branch: `main`
- App: Kotlin / Jetpack Compose streaming-stick application
- Primary target devices: Amazon Fire TV Stick (Fire OS) and Thomson Google TV Stick (Google TV)
- No Hisense television-specific implementation or testing is assumed

## Latest build checkpoint
- Workflow run: #233
- Build result: success
- Source commit: 1e1436cd3f4e2e6175aab17886dac73e206c4391
- Workflow: https://github.com/Vijaye82/EinthusanTV/actions/runs/46267464328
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


## Latest device crash report (2026-11-29)
- Reported on Android TV during startup in `CinematicIntro`.
- Exception: `androidx.compose.ui.res.ResourceResolutionException` while loading the bundled WebP logo via `painterResource(R.drawable.einthusantv_approved_master)`; cause shown as a null drawable cast to `BitmapDrawable`.
- Fix committed: render the EinthusanTV wordmark and tagline with native Compose text in the intro, avoiding bitmap resource decoding on the startup path.
- Fix commit: `44b62ee7a5a59aff8a88e57bd6a6a60dbc62a4f7`.
- Validation pending: Android TV APK workflow must pass, followed by on-device startup verification.


## Cinematic intro and launcher identity (2026-11-29)
- Implemented a redesigned Compose intro: deep violet nebula background, star field, animated orbital light, sweeping color beam, branded E monogram, EinthusanTV wordmark, tagline and animated reveal.
- Replaced the generic play-button placeholder with a custom Einthusan E brand mark in the app UI.
- Rebuilt launcher artwork for adaptive Android icons, legacy launcher icons and Android TV banner using the same violet / magenta / warm-orange identity.
- Updated AndroidManifest launcher icon and round icon to `@mipmap/ic_launcher`, removing the problematic WebP from the launcher-icon path.
- Changes are committed on main; final CI validation and real-TV visual verification are pending.


## Supported device targets clarified (2026-11-29)
- Hardware targets are Amazon Fire TV Stick running Fire OS and Thomson Google TV Stick running Google TV.
- Do not use Hisense TV as the assumed test device or compatibility target.
- Validate launcher artwork, startup, D-pad navigation, catalogue, sign-in and playback separately on both streaming sticks.


## Branding deliverable clarification (2026-11-29)
- Launcher icon resources have been changed to a custom violet E monogram design and committed. This confirms code implementation only; visual approval against the exact icon concept agreed with the user has not been confirmed in this chat.
- The intro currently uses a Jetpack Compose animation. An actual intro GIF asset has NOT been created or integrated.
- Do not describe the intro GIF as complete. Outstanding: confirm/use the agreed icon artwork and create/integrate the requested intro GIF, then validate the resulting APK on Amazon Fire TV Stick and Thomson Google TV Stick.


## User-approved logo reference saved (2026-11-29)
- Saved the image supplied in chat to `branding/einthusantv-approved-icon-reference.jpg`.
- Commit: `8bb7045350ba30d37f9ef0717282141d16f442e2`.
- This is a 256x256 optimized JPEG reference copy of the supplied 1254x1254 image, retained in the repository so future development chats can access the approved design. It is a reference asset, not yet integrated as the production launcher icon or intro animation.
