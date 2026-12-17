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

## Phase 3 — Custom in-app ExoPlayer (parallel test track)

- [ ] Keep the existing player as the default for all normal movie playback.
- [ ] Add a separate **Player Lab** area in the app to launch and test the experimental custom player.
  - [ ] Decide how testers access Player Lab (for example, a clearly labelled section in the app).
  - [ ] Launch the experimental player with a selected test stream/movie without changing the normal playback route.
  - [ ] Build a TV-friendly player screen and remote-control interactions.
  - [ ] Implement play/pause, seek, skip, and playback-position display.
  - [ ] Add subtitle selection and audio-track selection where streams provide them.
  - [ ] Test buffering, errors, playback recovery, and resume behaviour.
  - [ ] Test stream compatibility on Android TV and Fire TV devices.
  - [ ] Verify that exiting Player Lab returns to the app cleanly and normal playback remains unaffected.
- [ ] Compare the experimental player with the existing player and fix issues before considering a default-player change.
- [ ] **Only after explicit approval and successful testing:** consider switching normal playback to the custom player. Keep a straightforward way to revert if needed.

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
- The custom player is a planned, isolated experiment in Player Lab; no playback code has been changed for it yet.
- Update this roadmap as tasks are completed or priorities change.
