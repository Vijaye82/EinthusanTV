# EinthusanTV Development Roadmap

Working branch: `feature/live-artwork-service`

> Keep changes small and focused. Finish one feature, build it, and test it before moving on. Do not merge to `main` or modify the recovery branch without explicit approval.

## Phase 1 — Current work and verification

- [ ] **Search page:** Test the new website-backed Search page on the TV app.
  - [ ] Confirm the Search tile opens the dedicated Search page.
  - [ ] Confirm search queries return the expected Einthusan website results.
  - [ ] Check poster artwork, result selection, and playback navigation.
  - [ ] Check remote-control focus and keyboard behaviour.
  - [ ] Confirm the existing Alphabet page and its pagination still work unchanged.
  - [ ] Review Search pagination; it may still need a dedicated page-state path.
- [ ] **Account page:** Test profile details and payment history on device.
  - [ ] Confirm registration and IP details display correctly.
  - [ ] Confirm the four latest payment rows display with the correct headings and expiry dates.
  - [ ] Check empty or unavailable account data states.

## Phase 2 — User experience improvements

- [ ] Polish the Movie Details page and its navigation.
- [ ] Improve Continue Watching presentation and resume behaviour.
- [ ] Review My List experience.
- [ ] Check consistent remote navigation and focus feedback across pages.

## Phase 3 — Custom in-app ExoPlayer

- [ ] Design and build a custom in-app video player using AndroidX Media3 ExoPlayer (playback stays inside EinthusanTV, not an external player app).
  - [ ] Review the current playback flow and define requirements before replacing anything.
  - [ ] Design a TV-friendly player screen and remote-control interactions.
  - [ ] Implement play/pause, seek, skip, and playback-position display.
  - [ ] Add subtitle selection and audio-track selection where streams provide them.
  - [ ] Support resume position and reliable playback recovery/error handling.
  - [ ] Test stream compatibility, buffering, and playback across Android TV and Fire TV devices.
  - [ ] Keep the existing player available until the new player is verified, then plan a safe switch-over.
- [ ] Improve playback reliability and recovery from playback errors.
- [ ] Verify resume position accuracy.
- [ ] Test compatibility on Android TV and Fire TV devices.

## Phase 4 — Account and Premium

- [ ] Complete the Premium experience.

## Phase 5 — Stability and release polish

- [ ] Review app performance and loading times.
- [ ] Check loading, empty, and error states throughout the app.
- [ ] Run device compatibility and regression tests.
- [ ] Prepare and verify a release candidate.

## Working notes

- Search implementation is committed, and the latest checked workflow compiled the app and uploaded an APK artifact. The workflow itself ended with a GitHub release-publishing error, so the feature still needs installation and device testing.
- Account profile and payment-history parsing changes are implemented; device verification is still pending.
- Keep the Alphabet page unchanged while working on Search.
- The custom player is a planned feature only; no playback code has been changed for it yet.
- Update this roadmap as tasks are completed or priorities change.
