## Playback diagnostics without changing stream behaviour — 30 December 2026

- Added structured Android logcat events under tag `EinthusanPlayback` for playback attempt start, UHD/4K session-state classification, resolver result and duration, selected stream host/MIME/header names, Media3 state transitions, first rendered frame, HTTP response status where exposed, underlying exception class chain, and first-frame timeout.
- Stream URLs, query strings, cookie values and header values are deliberately not logged. Existing resolver, media-source construction, playback, timeout, error UI and audio/video handoff behaviour are unchanged.
- Guard assertions protect the diagnostic fields and privacy boundary. CI and physical Fire TV reproduction are still required; collect `EinthusanPlayback` logcat entries during a failed attempt before diagnosing a CDN, decoder, session or surface root cause.

## Continue Watching-only loading recovery — 30 December 2026

- Source commit `38c0284` scopes the artwork recovery and first-frame timeout to launches originating from the Home **Continue Watching** shelf. If cached logo/backdrop assets are missing, that entry performs the existing dedicated loading-artwork lookup and falls back to the movie background. Its existing PlayerScreen stream resolver is retained; resolver and first-frame waits are bounded to 30 seconds, and timeout/player failures replace the loading page with a clear recovery message.
- Recently Added and all other player entry points remain on their existing path. Player Lab, subtitles, quality UI, catalogue, updater and unrelated shelves are unchanged. Guard commit `d7be50f` protects the Continue Watching-only opt-in, artwork lookup, timeout and error state. CI and physical Fire TV verification are pending.

## Films you must watch — exclude dubbed titles — 30 December 2026

- User requested that the Home **Films you must watch** shelf exclude dubbed movies. Source commit `a2d90ff` filters `isDubbed` titles before random selection and also filters restored weekly cached entries, so previously cached dubbed films cannot leak back into the shelf. Guard commit `0283174` protects both paths. Other shelves and catalogue results are unchanged. CI is pending.

## Restore proven movie playback with current loading presentation — 30 December 2026

- Follow-up guard-only commit `09e4e27` removes an artwork assertion from a prematurely scoped route substring; the artwork is still asserted against the full source. No application source changed.

- User approved returning normal movie launches to the previously working `PlayerScreen` playback path while keeping the current cinematic loading page. Source commits `49b0ced` and `6a3d08f` route normal playback through the existing account-aware ExoPlayer resolver, direct-playback support, quality selection and resume handling, while reusing the current cached loading backdrop, transparent logo, `PlayerLabLogoProgress` component and exact **Loading movie** label. The stream starts behind the loading artwork; it is revealed only after both a real rendered video frame and logo-fill completion. Audio remains muted until that handoff. The staged 72%/96%/100% progress behavior is retained. Player Lab remains available separately.
- Guard commit `8bf5e29` plus follow-up `7383a91` protect the restored playback path and presentation handoff. CI and physical Fire TV playback verification are pending; do not treat this as fixed until a fresh APK is installed and tested.

## Player Lab black-screen handoff fix — 30 December 2026

- User confirmed that after the loading page disappears there is neither audio nor video. Source commit `d3cbc1d` removes the Compose alpha animation from the Media3 `PlayerView` surface (which can interfere with SurfaceView composition), keeps the loading artwork visible until both the logo fill and an actual first video frame are ready, and unmutes audio only after both gates complete. The logo progress animation is unchanged; the subtitle remains **Loading movie**.
- Guard commit `1d70687` protects the no-alpha video surface and two-signal reveal/audio handoff. Android CI and physical Fire TV playback validation are pending; this is a targeted diagnosis/fix, not yet proven on-device.

## Player Lab loading label and black-screen report — 30 December 2026

- Reviewed the user's Fire TV recording. The logo fill completes and the film becomes visible briefly, then the TV display turns black. This is not yet diagnosed as a UI-surface issue versus a stream/decoder stall; do not change the resolver or progress animation until evidence distinguishes them.
- Source commit `b1cd901` changes the normal Player Lab label beneath the logo to the fixed text **Loading movie**. The progress animation and first-frame handoff are unchanged.
- CI for the label-only change and physical playback diagnosis are pending.

## CI #2154/#2155 guard correction — 30 December 2026

- #2154 and #2155 failed in the same new AccountState uniqueness assertion. The guard helper's signature is `require(source, fragment, description)`; the attempted count expression was passed as the fragment, causing Python's `in` operator to raise TypeError.
- Guard-only commit `9846f90` now uses the helper to assert the import exists, then performs the count check with a direct explicit failure.
- No application source changed. Fresh CI must confirm the guard, Kotlin compile, JVM tests and APK packaging.

## CI #2152/#2153 regression guard invocation fix — 30 December 2026

- Runs #2152 and #2153 both stopped in the Player Lab regression guard before compilation. The newly added AccountState uniqueness assertion called `require(condition, description)`, but this guard helper signature is `require(source, condition, description)`. Python raised a TypeError; the assertion itself was not evaluated.
- Guard-only commit `f5095a5` passes `main` as the source argument. No application source changed.
- Await fresh CI to confirm guards, Kotlin compilation, JVM tests and APK packaging.

## CI #2141–#2150 failure audit and duplicate import fix — 29 December 2026

- Audited Actions #2141–#2150. Runs #2141–#2148 failed at the Player Lab regression guard because it still expected the old loading-layer condition after the stream-error UI was added. Guard-only commit `d56ba39` corrected that assertion.
- Runs #2149 and #2150 then reached Kotlin compilation and exposed a second issue: `MainActivity.kt` imported `tv.einthusan.app.account.AccountState` twice (lines 133 and 138). Source commit `84e410c` removes the duplicate import.
- Guard commit `cd8129c` asserts that AccountState is imported exactly once.
- The latest source/guard commits need a fresh CI run. Do not mark the stream-error, session validation or logo progress work as CI-verified until compilation, JVM tests and APK packaging all pass.

## CI #2141–#2146 loading-layer guard correction — 29 December 2026

- Runs #2141 through #2146 all failed before compilation at one stale Player Lab assertion. The expired-stream UX correctly changed the loading-layer condition to `if (!firstFrameRendered && playbackError == null)`, so an explicit playback error can replace the loading screen. The guard still expected the older `if (!logoFillComplete)` condition.
- Guard-only commit `d56ba39` updates the assertion to match the intended error-aware loading layer. No application source changed in this correction.
- CI runs #2147/#2148 must be checked separately; this guard correction needs a fresh successful run before claiming the stream timeout/session UX or staged logo progress builds cleanly.

## Continuous staged logo progress — 29 December 2026

- User supplied a 22.6-second Fire TV recording showing the loading artwork/logo remaining visually static for much of the resolver wait, followed by a rapid completion/error transition.
- Source commits `eabab3a` and `105c69c` add a separate visual progress state: gradual continuous fill capped at 72% while resolving, a faster but still incremental fill capped at 96% after a playable source is prepared, and completion only after the actual first video frame. Raw buffer milestones no longer snap the logo to their value. Playback/error timeout behaviour is unchanged.
- Guard commit `4e02ad9` checks staged progress, gradual increments, first-frame completion and separation from raw buffer milestones.
- CI and physical TV visual validation are pending. This is a presentation progress indicator, not a measured percentage of network bytes downloaded; the actual video readiness gate remains first-frame rendering.

## Expired-session and stalled-stream feedback — 29 December 2026

- User reported a second Fire TV showing a stale signed-in appearance after the Einthusan session had expired; UHD playback stayed on the cinematic loading screen.
- Source commit `23cbdb9` checks the live account state before authenticated UHD/4K resolution. A confirmed signed-out or server-rejected session now stops playback with a clear sign-in prompt; inconclusive account checks do not force sign-out.
- Player errors are surfaced, and playback now times out after 30 seconds without a first frame instead of remaining on “Loading film…”. The error explains that the stream may be unavailable and recommends checking Einthusan sign-in. The loading UI shows the current status.
- Follow-up source commit `c25b053` ensures the loading screen renders the resolved cached/fallback backdrop URL. Guard commit `0f60410` protects session validation, player-error handling, timeout, user guidance and artwork binding.
- CI and physical two-device session-expiry validation are pending. A session can only be declared rejected when Einthusan explicitly rejects it; inconclusive network/challenge responses must not clear saved cookies.

## Android CI #2135/#2136 nullable artwork fix — 29 December 2026

- Both workflows passed all 14 regression guards, then failed Kotlin compilation at MainActivity.kt lines 2818 and 3898. Both diagnostics were the same nullable String issue: `backgroundUrl.takeIf { it.isNotBlank() }` called a String extension on a nullable value.
- Source commit `5939bc2` changes both expressions to safe-call `backgroundUrl?.takeIf { it.isNotBlank() }`, preserving the fallback semantics when a background exists and returning null otherwise.
- Guard commit `4e51377` now asserts the nullable-safe expressions. A fresh workflow must pass Kotlin compilation, JVM tests and APK packaging before this fix is considered verified.

## Logo spring regression guard correction — 29 December 2026

- Workflows #2132, #2133 and #2134 all failed before compilation at the Player Lab guard. The guard still required the previous spring stiffness `42f`, while the approved smoothing change uses `180f`.
- Guard-only commit `46ff50d` updates the assertion to the current responsive spring. No application source changed in this correction.
- Fresh CI is required to verify compile, JVM tests and APK packaging for the smoothing/fallback change.

## Smoother logo fill and missing-artwork fallback — 29 December 2026

- Reviewed the user's two TV recordings and screenshot. The progress curve was using a squared target plus a low-stiffness spring, which could lag behind frequent resolver/buffer milestones and then catch up abruptly.
- Source commit `cfb01c0` removes the compounded ease-in target and uses a more responsive spring following real resolver/buffer progress; it does not invent or time-drive completion. When no dedicated Player Lab loading backdrop exists, the player now reuses the movie's existing Movie Details background. When no transparent logo exists, the title is larger (50sp) and centred.
- Guard commit `4c74260` protects the new animation and artwork fallback behaviour. Await CI and verify the visual result on Fire TV/Google TV; CI #2130 verified the previous artwork-cache implementation, not this follow-up.

## Player Lab artwork guard scope correction — 29 December 2026

- Workflow #2128 passed the updated backdrop assertion but then failed the new cached-logo assertion. The guard extracted the normal player route using the first `} else {`, which occurs inside the progress callback before the artwork arguments. The implementation did pass the logo/backdrop cache values; the guard's substring ended too early.
- Guard-only commit `efd3bf8` checks those artwork arguments against the full source instead of the prematurely truncated route substring. No application code changed.
- Await a fresh CI run for compilation, JVM tests and APK packaging. Device visual verification remains outstanding.

## Player Lab cached-backdrop guard correction — 29 December 2026

- Workflows #2124–#2127 all stopped at the Player Lab regression guard before Kotlin compilation. The artwork change uses `activeBackdropUrl` to support cached artwork and a fallback lookup, while the pre-existing guard still expected the old `backdropUrl` conditional.
- Guard-only correction `bc9196b` updates that assertion to the new state variable. No application source changed in this correction.
- A fresh Android CI run is required to establish compilation, JVM tests and APK packaging. Device artwork verification remains outstanding.

## Default player loading artwork cache — 29 December 2026

- The user reported that normal movie playback showed only a dark loading screen and title. The normal route passed null artwork URLs, while the dedicated Jailer 2 Player Lab entry fetched its own artwork.
- Commits `e36960c` and `498004b` add a per-movie in-memory cache for the dedicated Player Lab loading backdrop and transparent logo. Movie Details prefetches these assets independently of its own backdrop; Play passes the cached pair to PlayerLabScreen. If prefetch has not finished, PlayerLabScreen performs a fallback lookup.
- The Player Lab artwork remains distinct from Movie Details artwork. Guard commit `0141c1b` checks the cache handoff and fallback. CI and physical TV visual validation are still required; verify title/logo/backdrop on normal movie launches and ensure no stale artwork leaks between movies.

## Player Lab default-route guard correction — 29 December 2026

- Android workflows #2120 and #2121 both stopped at the Player Lab regression guard before compilation. The guard incorrectly searched the normal movie route for the literal `EinthusanAccountRepository`, although the route correctly passes the existing `accountRepository` instance into `PlayerLabScreen`.
- Commit `4daa281` corrects the guard to assert that the route passes `accountRepository` and `guestMode`, and that PlayerLabScreen uses `EinthusanPlaybackRepository(accountRepository)` with a standard `PlaybackRequest`. No application playback source was changed for this guard-only correction.
- Re-run Android CI on the corrected guard. The Player Lab promotion is still not considered verified until JVM tests and APK packaging pass, followed by Fire TV/Google TV device checks.

## Player Lab promoted to default movie route — 29 December 2026

- User authorised promotion of the experimental Player Lab experience to the default player for all normal movie launches.
- Source commits `e8a2fe8` and `053e6c3` adapt PlayerLabScreen to resolve ordinary Einthusan movies itself, retain account/guest-aware quality resolution, restore saved watch position and report progress for Continue Watching. The normal `playerOpen && selectedMovie != null` route now launches PlayerLabScreen. The old PlayerScreen implementation remains in source as a fallback, not the default.
- The dedicated Jailer 2 test entry remains separate and still uses its explicit test resolver; the new normal route does not hardcode that movie.
- Guard commit `ad4cd0c` asserts normal movie launches use PlayerLabScreen and retain account-aware resolution and watch-progress callbacks.
- Backup snapshot branch `backup/player-lab-promotion-candidate-2026-12-29` was created before promotion. The protected recovery branch `backup/nearly-working-app-2026-12-12` remains untouched.
- Promotion is source-committed but not yet CI/device-verified. Run Android regression/compile/JVM/APK checks and test diverse movies, quality tiers, account/guest playback, resume/progress, D-pad/Back, embedded/external subtitles and playback continuity on Fire TV/Google TV before calling rollout verified.

## Player Lab Compose focus API opt-in — 29 December 2026

- Android workflow #2115 passed all 14 regression guards, then failed during `:app:compileDebugKotlin` at three Player Lab `focusProperties { exit = { FocusRequester.Cancel } }` sites (MainActivity.kt lines 4397, 4449 and 4522). The diagnostics were experimental Compose UI API errors; account parser tests did not execute because compilation failed first.
- Commit `c4c8584` adds the narrowly scoped `@OptIn(ExperimentalComposeUiApi::class)` annotation to `PlayerLabScreen` and imports the corresponding Compose UI annotation. It does not change focus behaviour or affect normal playback.
- A fresh Android CI run is needed to verify Kotlin compilation, JVM tests and APK packaging. No build or device success is claimed yet.

## Player Lab subtitle overlay Kotlin compile fix — 29 December 2026

- Investigated failed Android workflows #2101 and #2103. Both passed the regression guards and reached Kotlin compilation, then failed because the external subtitle `Text` composable and its `Modifier.align` were mistakenly placed inside the `LaunchedEffect(player)` playback polling coroutine. This is a source-scope error, not an account-parser unit-test assertion failure; APK packaging was skipped.
- Commit `d90b1e0` moves the subtitle overlay back into the root Compose `Box` layout, outside the playback coroutine. Guard commit `653583d` protects that separation.
- A fresh workflow for this correction is required. Do not claim compile or APK success until it completes. Fire TV visual/timing validation remains outstanding.

## Player Lab logo fill easing — 29 December 2026

- Follow-up to the loading-video report: the logo fill now applies an ease-in curve (`progress × progress`) to the monotonic resolver/buffer progress. Early movement is deliberately gentle and the fill accelerates as it approaches completion, smoothing the resolver milestone instead of displaying a large mid-way jump.
- Source commit `113ea2d`; regression guard commit `fedaaa8`. The full-fill handoff, hidden video/controls and muted audio remain in place.
- Player Lab only. Android CI and physical TV validation remain outstanding; verify that the visual curve feels natural on Fire TV and that long buffering remains honestly represented.

## Player Lab logo progress and first-frame handoff — 29 December 2026

- User video showed the logo fill stalling around halfway before the movie appeared. Source inspection found two artificial progress timers: one advanced resolver progress by 0.0035 every 200 ms, and another advanced player progress independently of actual buffering. The first-frame callback requested 100%, but the video was revealed immediately while the logo spring could still be mid-fill.
- Commits `c7d3ad7`, `fab03b0`, `0186f0e` and guards `4fbc823`/`e83b1f9` remove timer-driven progress, keep progress tied to resolver/buffer/first-frame events, and gate video visibility, player controls and audio on the logo animation's completion callback. The first rendered frame is held behind the loading treatment, with audio muted, until the logo reaches full fill.
- Player Lab only. Normal playback, updater and catalogue flows are untouched. CI/compile and physical Fire TV visual validation are still required; do not claim the issue is fully verified until those pass.

## Player Lab modal settings and uninterrupted subtitles — 29 December 2026

- User requested that focus remain inside player settings until backing out, and that external subtitle loading/delay changes must not pause or restart a playing film.
- Source commit `d409c6226f07ea1e397973c96232519894490e56` adds `FocusRequester.Cancel` as the focus-group exit for playback settings, subtitle settings and subtitle search. The Back handler continues to close nested panels in stages.
- External OpenSubtitles files are downloaded and parsed on IO, then rendered as timed Compose subtitle cues against the current ExoPlayer playback position. Delay changes shift cue timing in the overlay; subtitle selection and delay no longer call `setMediaSource` or `prepare()` and therefore do not intentionally reset/rebuffer the video.
- Supports basic SRT, WebVTT and ASS/SSA text parsing. This is a Player Lab-only experimental renderer; styling is applied to the overlay. Embedded Media3 subtitle tracks remain separate.
- CI follow-up: #2099 failed because the guard still asserted the old Media3 source-replacement behaviour; #2100 failed because its checked-out guard still required the removed Media3 language-selection calls. Updated the guard in commits `ce07e13` and `79deb5b` to assert modal focus containment and non-disruptive subtitle rendering instead. A fresh run against the final source + guard is still required; do not claim compile success or device verification yet.
- Physical Fire TV validation remains necessary for D-pad focus trapping, subtitle timing (positive/negative delay), all supported file formats, and uninterrupted playback during download/adjustment.

## Fire TV FocusRequester crash — 29 December 2026

- Reviewed user-submitted crash issue [#36](https://github.com/Vijaye82/EinthusanTV/issues/36): app 0.1.2095 on Amazon AFTKRT / Fire OS 11 (SDK 30). The main-thread crash is `IllegalStateException: FocusRequester is not initialized`, raised by Compose focus search while dispatching a remote key.
- Root cause found in Player Lab subtitle search: Down navigation from the Search button and final result row could target `subtitleDelayFocus`, but that focus target belongs to the subtitle-settings panel, which is removed while the search panel is displayed. With zero results or from the last result, Fire TV could therefore traverse to an unattached FocusRequester.
- Fixed on `feature/live-artwork-service` in commit `e6ef27ada6f2463cd27e7a3c44df0fa6cff6a5b9`: search navigation now only assigns Down to a result requester when that result exists; the last result and empty state leave Down to Compose's normal focus search. No normal playback, updater or catalogue behaviour was changed.
- Android workflow #2094 passed for earlier source commit `d43126ee35d38ab45d88db671a0287ea44e8260e`, including all 14 regression guards, Gradle JVM tests, universal APK packaging, artifact upload and preview release. Its APK does **not** include this later focus fix. CI and physical Fire TV verification for `e6ef27a` remain pending; keep issue #36 open until the fix is built and tested on the affected device.

## Android CI follow-up — 28 December 2026

- Follow-up workflows #2091 (source commit 1167e45) and #2092 (documentation commit 32fe55d) both reached the Android compile stage and failed at the same Kotlin error: `MainActivity.kt:3935:17 Unresolved reference: logoLoadProgress`. All regression guards passed; the APK build, artifact upload and preview release were skipped. The step label "Run production account parser JVM tests" is misleading here: the Gradle task `:app:testDebugUnitTest` failed during `:app:compileDebugKotlin`, before unit tests could execute.
- Root cause: the Player Lab `onRenderedFirstFrame` listener retained an obsolete assignment to `logoLoadProgress` after progress ownership had moved to the `onLoadProgress` callback.
- Fixed on `feature/live-artwork-service` in commit `d43126ee35d38ab45d88db671a0287ea44e8260e`: first-frame callback now calls `onLoadProgress(1f)` before revealing the first frame. This preserves the shared monotonic progress flow and Player Lab-only scope.
- Android workflow #2094 is queued for exact fix commit `d43126ee35d38ab45d88db671a0287ea44e8260e`. Await its result before claiming Kotlin compilation, APK packaging or artifact availability. Physical TV checks remain separate and outstanding.

## Android CI failure repair — 28 December 2026

- Investigated the three latest failed Android TV APK workflows: #2088 (c04304c), #2089 (5cab0a7) and #2090 (55d61a9).
- Workflows #2088 and #2089 both failed Kotlin compilation in PlayerLabScreen: a LaunchedEffect for subtitle-delay reloading was placed before the local Compose state declarations it referenced (subtitleDelaySeconds, externalSubtitleSourceFile, appliedSubtitleDelaySeconds, subtitle status/language/resume state). Moved the effect below all related declarations without changing its behaviour.
- Workflow #2090 failed tools/guards/check_player_lab_guard.py: the logo progress animation had been changed from the approved spring to a 200 ms tween. Restored spring(dampingRatio = 1f, stiffness = 42f); retained the shared monotonic progress callback across Player Lab phases.
- Combined source repair committed on feature/live-artwork-service: 1167e45fbc1c60ee63a43f7dc3d6a190f95720a8.
- Source placement and branch head were rechecked after commit. Android workflow #2091 is running against exact source repair commit 1167e45fbc1c60ee63a43f7dc3d6a190f95720a8. All regression-guard steps passed, including Player Lab; production account-parser JVM tests are in progress, with APK packaging and artifact upload pending. No successful APK is claimed yet. Do not mark the build or device checks complete until a workflow for this exact commit passes and physical TV testing is performed.

## Player Lab subtitle search and remote navigation — 27 December 2026

- Commit `dde74126a966a6afe107c4554f41a3fd70588928` refactors OpenSubtitles search into a separately tested helper. The API now receives canonical alphabetically sorted parameters, a separate release-year filter, normalised language/IMDb identifiers, and bounded IMDb/title/year fallbacks. All valid SRT/VTT files with positive file IDs are collected and deduplicated instead of taking only the first supported file per listing.
- Added Node tests for search fallback ordering, year/IMDb validation, canonical query construction and SRT/VTT file filtering. API validation workflow #70 passed, including JavaScript syntax, `npm test` and service startup.
- Player Lab keeps its dedicated subtitle On/Off control; turning subtitles off now clears visible cues immediately. D-pad Up/Down from Play/Pause now explicitly requests focus on Settings/the timeline, and Up from the timeline explicitly returns to Play/Pause.
- Added/updated `check_player_lab_guard.py` to protect subtitle search, toggle and focus behaviour in Android CI. Android workflow #2021 is pending for the implementation commit; physical Fire TV subtitle search/download/render and remote-navigation verification remain outstanding. Do not mark this feature complete until tested on device.
- Rating browse implementation and its existing regression guard were not changed.

## Rating request correction — 27 December 2026

- User supplied the canonical Tamil Rating URL: `/movie/results/?lang=tamil&find=Rating&action=4&comedy=4&romance=4&storyline=4&performance=4&ratecount=1`.
- Root request mismatch confirmed: the app sent only `find=Rating`, leaving out the five server-side category thresholds and `ratecount=1`.
- Commit `a102929` now builds the Rating request from the selected Action/Comedy/Romance/Storyline/Performance dropdown values and includes `ratecount=1`. Changes to those filters now retrigger the Rating request.
- The existing Rating-only response diagnostics from `b5dbd4e` remain in place. This corrects the request shape but does not yet prove the website parser can extract cards from the response.
- Build and physical TV validation are pending. Do not mark Rating complete until CI succeeds and the page is verified on TV.

## Rating browse diagnosis — 27 December 2026

- Latest Fire TV photo confirms Rating still returns zero parsed cards in APK build #2007. The failure occurs inside the website-page parser before the Action/Comedy/Romance/Storyline/Performance/Atleast client-side rating thresholds are applied.
- Commit `b5dbd4e` adds Rating-only response diagnostics: requested/final URL, HTTP status/content type, HTML size/title, standard watch-link count, #UIMovieSummary card count, movie-like node count, candidate watch-related href/data-href/data-url values, and a short visible-text sample.
- No movie fallback or alternate catalogue source has been introduced. This is deliberate: do not fabricate Rating entries or substitute another category. Inspect a TV diagnostic capture containing `RATING_PAGE_DIAGNOSTICS` before writing a Rating-specific parser.
- Android build and physical TV validation for this diagnostic commit are pending. Rating remains unresolved.

## Player Lab remote focus correction — 27 December 2026

- User photos showed the subtitle submenu opening without a usable selected item and unreliable D-pad movement among playback transport controls.
- Commit `a8e9237` gives the subtitle submenu its own focus targets and explicitly moves focus to the Subtitles On/Off row when the submenu opens. The previous implementation incorrectly reused the playback-settings row's FocusRequester while that row was hidden.
- Rewind, Play/Pause and Forward now have explicit left/right focus links, reducing reliance on TV-device geometric focus search.
- Source change only. Android compile/CI and physical remote testing are pending. Subtitle search/download/render correctness remains unverified and is not claimed fixed.

## Player Lab loading logo alignment fix — 27 December 2026

- User-provided Fire TV photos showed the progress logo/fallback title appearing doubled or wrapped while loading. Root cause was the foreground progress layer being measured at the clipped fill width, causing Compose to re-scale the image or wrap the fallback title independently of the dim base layer.
- Commit `67f667d` changes only `PlayerLabLogoProgress`: both base and foreground now retain identical full-size layout constraints, while `drawWithContent`/ `clipRect` clips only the foreground drawing to the animated fill width. This keeps the logo aligned and prevents the fallback title from wrapping into a second line.
- Applies to both the pre-resolve Player Lab screen and the in-player preparing/rebuffering overlay. No normal playback, artwork lookup, subtitle, account, catalogue or updater behaviour is changed.
- Source committed on `feature/live-artwork-service`. Android build/CI and physical TV verification are still pending; do not claim the visual fix is confirmed until installed and checked on Fire TV.

## Authorised Android TV build — 27 December 2026

- User explicitly authorised the full Android TV build after compile fix `47fe0c0`.
- This handover-only commit intentionally triggers the `Android TV APK` workflow on `feature/live-artwork-service`. Build source includes the compile fix and all pending Player Lab changes at the branch head.
- Await workflow result; inspect tests, Kotlin compilation, APK packaging, signing mode and artifact availability. CI is not physical Fire TV testing.

## Build failure follow-up — 27 December 2026

- Android TV workflow runs `2003` and `2004` both failed during Kotlin compilation, before APK packaging. The exact error was `CatalogRepository.kt:187:76 Unresolved reference: isRatingBrowse`. The Rating browse flag was declared inside `requestWebsiteResults` but referenced earlier in the outer `search` method.
- Commit `47fe0c0` declares the Rating browse predicate in the outer search scope, where the partial-page policy uses it. The existing inner declaration remains for the page-fetch diagnostics.
- Fix committed with `[skip ci]`; no build rerun has been started. Verify compilation and APK packaging on the next explicitly authorised build. The Player Lab subtitle UI changes have not yet been validated by CI.

## Active handover — 27 December 2026 (Player Lab subtitle settings redesigned; build deferred)

- Commits `4d7025b` and `b191158` redesign Player Lab's playback settings. Subtitle tracks now default disabled at player creation. The main playback settings panel is narrower/shorter and its subtitle row opens a dedicated subtitle settings screen.
- The dedicated screen contains an explicit subtitle On/Off control, embedded-track choices, the OpenSubtitles language/search/release flow, and appearance controls for text delay, size, colour and background. Size/colour/background are applied to Media3's subtitle view; the delay control delays cue display by the selected non-negative interval.
- Scope remains Player Lab only. No build/CI or physical TV test has been started. Validate D-pad navigation, default-off behaviour, embedded/external selection, cue timing and appearance on Fire TV after the user authorises a build. Do not mark TV-dependent behaviour complete from source inspection.

## Active handover — 27 December 2026 (Player Lab subtitle search broadened; validation pending)

- Commits `755b3f0`, `0f2a5a7` and `0084a32` update the OpenSubtitles search pipeline and Player Lab client. The service now normalises language names/codes, searches exact title+year first, then retries without IMDb filtering, with title-only and IMDb-only fallbacks when no selectable SRT/VTT file is found. Results are deduplicated by file ID, and non-SRT/VTT files are no longer substituted as if they were loadable subtitles.
- Android no longer silently treats arbitrary upstream filenames as supported; the service only returns real SRT/VTT candidates. HTTP/API failures remain visible in the Player Lab subtitle status.
- Changes are Player Lab/subtitle-service scoped. No Android build was started (`[skip ci]`); build remains deferred until explicitly authorised. Live OpenSubtitles endpoint smoke test, Android CI/compile and physical TV search/selection testing are still pending. Do not mark subtitles complete until a real search returns selectable files on TV.

## Active handover — 27 December 2026 (Player Lab logo fill tied to actual stream readiness; build intentionally skipped)

- Commits `103c18d` and `4367470` replace the repeating timed logo sweep with a monotonic, progress-driven fill. During Einthusan resolution the logo starts at a small initial stage; once the playable source is returned it advances to the resolver milestone. In PlayerLabScreen, ExoPlayer's real buffered percentage drives the remaining fill, and `onRenderedFirstFrame` sets it to 100% and reveals the video in the same UI transition.
- The Player Lab player view is kept visually hidden until the first video frame; the dedicated Player Lab backdrop remains behind the filling TMDB logo. TMDB text fallback uses the same fill. Controls are hidden until the first frame. Later rebuffering reuses the logo treatment.
- Changes are limited to Player Lab. Movie Details, normal playback, account, catalogue, subtitles, and standard player remain unchanged.
- No build was requested or manually started. Source commits use `[skip ci]`; verify no new Android workflow was created for these commits. Compile and physically test on Fire TV only after the user explicitly authorises a build.
- Caveat: Einthusan's resolver does not expose byte-level progress. The resolver stage therefore advances at the actual source-ready event; the final stage follows ExoPlayer buffered percentage and the first-frame callback, not a fabricated timer. Physical verification is still required for timing/appearance.

## Rating page investigation note — 27 December 2026

- Commits `1d9502e` and `359ee97` add explicit Rating browse identification and Rating-specific empty-result diagnostics while preserving official Einthusan membership/order and partial-page recovery.
- No build was triggered, in accordance with the user's build approval instruction. The root cause of zero parsed cards is not yet confirmed; verify with the next authorised build and TV logs before marking this item complete.

## Active handover — 27 December 2026 (Rating page partial-result resilience committed; CI pending)

- User screenshot confirms the official Einthusan Rating page has 28 results across five website pages. The Android Rating path requests the official `find=Rating` listing and maps five site pages into one app page.
- Source inspection found Rating used all-or-nothing page fetching: if any one of the five page requests failed, the entire search threw before publishing any results, leaving the app grid empty even when other pages succeeded. Year/Decade already had a partial-page recovery path, but Rating did not.
- Commit `9b08fee` enables the existing bounded retry + incremental publish path for Rating too. Successful pages can now appear when another page times out or is challenged; this does not invent movies or change Einthusan ordering/IDs. Commit `5647985` adds a Rating regression-guard assertion.
- Android CI and guard execution are pending. The app should show successful pages while retry failures are logged; full 28/28 parity still depends on the five source requests succeeding. Verify on TV and inspect diagnostics if results remain incomplete.
- Existing default filters remain 4+ for Action, Comedy, Romance, Storyline and Performance; overall Atleast remains ANY. Audit enrichment remains metadata-only; website results remain authoritative.

## Active handover — 27 December 2026 (Player Lab TMDB logo fill held through first frame; CI pending)

- Commit `dfc7ea0` keeps the logo-fill overlay visible after Media3 enters READY until `onRenderedFirstFrame` fires, so the logo reaches full colour before revealing the first video frame. During later buffering, the same logo sweep reappears. This is Player Lab only.
- Latest source includes distinct TMDB Player Lab backdrop/logo lookup, text fallback, logo fill animation and first-frame transition. API validation and Android build for the final combined source commit are still required; TV visual verification remains required.
- Preserve normal Movie Details artwork lookup and all standard playback/account/catalogue flows.

## Active handover — 27 December 2026 (Player Lab logo-fill startup treatment committed; validation pending)

- Player Lab now requests dedicated artwork assets through the existing TMDB artwork service using a Player Lab-only query flag. The service selects a second verified movie backdrop distinct from Movie Details' primary backdrop and retrieves a transparent TMDB movie logo, preferring the requested original language, then language-neutral, then English.
- Android artwork repository exposes a separate `lookupPlayerLabArtwork`; the normal `lookupArtwork` contract and Movie Details artwork fields remain unchanged. Extra TMDB images/logo lookup is performed only for Player Lab requests, not catalogue enrichment.
- Player Lab resolving screen displays the TMDB logo with a left-to-right turquoise fill animation. If no logo exists, it uses the film title text with the same animation. Player Lab's in-player buffering overlay uses the same treatment; the player screen and Movie Details remain otherwise unchanged.
- Source commits: `67de7a1` (API logo/alternate backdrop), `223b924` (preserve Movie Details lookup and add Player Lab-specific repository method), `ed2ee0b` (scope TMDB image request), `d3c4a36` (Android request flag), `dc17ce6` (loading/buffering UI). Current branch head at this checkpoint: `d3c4a364dc66a37d38acb37762a1dd744c8c44bd`.
- API validation workflow #68 is running. Android workflow #1994 is pending for current source. Earlier Android runs for intermediate commits do not validate this combined head. Render deployment and actual TMDB logo/backdrop availability still need verification.
- Physical Fire TV testing required for logo rendering, animation clipping/fill, text fallback, loading-to-first-frame transition and buffering overlay. Do not mark complete from CI alone. Normal playback, Movie Details, Account UI, sign-in and catalogue behaviour must remain unchanged.

## Active handover — 27 December 2026 (direct D-pad timeline seeking added; CI pending)

- Commit `7e9a6c9` adds an explicit Down-key focus handoff from Player Lab's central Play/Pause control to the slim timeline. Once focused, Left/Right seek in 1-second increments (instead of 10-second jumps), clamped to the start/end of the video. The 10-second circular skip controls remain unchanged. This is Player Lab only; CI and physical remote testing pending.
- User should be able to focus the timeline using Down from Play/Pause, then hold or tap Left/Right to move through the timeline precisely. Confirm on Fire TV after installing the CI-passed APK; this has not yet been physically verified.

## Active handover — 27 December 2026 (Player Lab timeline restored; subtitle search fallback added; validation pending)

- User's reference screenshot shows the previously approved slim turquoise progress line and solid circular thumb. Commit `cf9fd465` restores a thin Canvas timeline in Player Lab with a small solid thumb and stronger focus ring; D-pad left/right seek by 10 seconds. CI and physical TV verification pending.
- Public subtitle indexes show Tamil SRT listings for Jailer 2 (2026), including a CHORTLE WEB-DL release match. This is evidence that suitable subtitle files exist in external indexes, not proof that OpenSubtitles REST API returns the same results.
- Commit `73f7d320` adds a title/year/language retry without the resolved IMDb filter when the IMDb-filtered OpenSubtitles query returns no results, and chooses an SRT/VTT file from the upstream files array instead of assuming the first file is supported. Live API response and physical TV validation pending; do not mark subtitle search complete.
- Android workflow #52079521214 and API validation workflow #52079521275 are pending for combined source head `73f7d320...`. Render auto-deploys the backend from this branch; verify live deployment and endpoint before TV retest.
- Account sign-in persistence and UHD playback are user-confirmed after app restart. Keep auth/account UI and normal playback unchanged.

## Active handover — 26 December 2026 (verified IMDb matching committed; Android build pending)

- Working branch `feature/live-artwork-service`; latest source commit `78f8af6a0f6c9cb06c005bd8e6c40e84f1b2d468`. Do not modify `main` or the protected recovery branch.
- User's TV test case is Jailer 2 (2026), Tamil. Einthusan's listing screenshot shows a CC Subtitle label; OpenSubtitles availability remains unconfirmed.
- Implemented in `services/artwork-api/server.mjs`: resolve IMDb IDs through TMDB only when normalized title and release year match exactly and the result is unambiguous, then include that ID in the OpenSubtitles REST v1 search. Cache results for six hours; retain title/year search fallback if no verified ID is available.
- Existing external subtitle feature remains Player Lab only. Keep normal playback, Account UI, catalogue behaviour and SRT/VTT-only scope unchanged. No USB/local-file picker.
- Latest Android workflow observed before this task: #1970 passed for commit `89f3de02e73600c2a6375f3fea47346e7627f231`; #1968 failed, #1969 passed. These statuses must remain distinct.
- Backend validation workflow #64 passed, including syntax, tests and service startup. Android APK workflow #1979 for source commit `78f8af6a0f6c9cb06c005bd8e6c40e84f1b2d468` is pending. Still required: live search/download proxy smoke test, then physical Fire TV/Google TV subtitle search, selection, download and playback. Do not mark the feature complete from CI alone.



## Active handover — 26 December 2026 (Player Lab title/resolution and initial focus refined; CI pending)

- Commit `75f8eeb` moves the live video resolution readout directly beneath the movie title in the top-left header, keeping both white. The gear remains top-right.
- On controls becoming visible, default D-pad focus now targets the central Play/Pause button; Settings has its own focus requester so it is no longer the initial focus target.
- CI and physical Fire TV validation pending. OpenSubtitles.com integration remains planned, not implemented; use REST API v1, secure API-key handling, in-player search/select/download/load flow, no USB/local picker.

## Active handover — 26 December 2026 (Movie Details metadata narrowed to language and year; CI pending)

- Follow-up clarification: the Movie Details metadata row must contain only language and year. Commit `c25527d` removes the rating display as well as the previously removed genre. Quality badges and the separate dubbed/subtitle indicators remain in their existing rows; no other screens or catalogue data are changed.
- CI and physical TV verification pending.

## Active handover — 26 December 2026 (Movie Details genre label removed; CI pending)

- User screenshot showed the movie genre appearing after the year in the Movie Details metadata row (e.g. “Action”). This was an unintended display field, not part of the approved detail-header design.
- Commit `fc61dead` removes only the genre separator/text from the Movie Details metadata row. Language, year, rating, quality badges, dubbed/subtitle indicators and genre usage elsewhere (filters, artwork fallbacks, featured hero) are unchanged.
- CI pending; no physical TV verification yet.

## Active handover — 26 December 2026 (Fire TV recent-app wide banner exposed; CI pending)

- User confirms the raster app icon now appears after a Fire TV reboot and opening the app, but the Recent Apps selected tile still letterboxes the square icon with Fire OS blue side panels.
- This indicates the package icon is now being decoded; the remaining visual issue is the wide tile artwork path. The application already declares a Leanback banner, but MainActivity did not declare one. Commit `b3dc2bb` adds the same generated brand banner to the launcher activity as well as the application.
- CI and physical Fire TV validation pending. Reboot/open cycle suggests launcher caching; don't claim this is eliminated until tested after installing the new build.

## Active handover — 26 December 2026 (Player Lab controls refinement committed; CI pending)

- Player Lab transport circles reduced in size (rewind/forward 58dp, play/pause 66dp); the 10-second labels are smaller beneath their icons.
- Video resolution text in the top-right header is now white. Settings is a compact gear icon in the top-right header.
- Removed the non-functional playback-speed and fullscreen actions from the bottom rail; the progress timeline remains.
- Commit `6871214`. CI and physical Fire TV validation pending. No claim of verified device appearance until user tests the build.

## Active handover — 26 December 2026 (Fire TV launcher missing-icon fix committed; CI pending)

- Fire TV Home displayed its generic missing-image tile instead of EinthusanTV. The app manifest had been pointing at custom XML layer-list drawables that reference a generated bitmap. This appears to be a Fire OS launcher compatibility issue; the screenshot confirms the launcher is not rendering the package icon, rather than showing the artwork with the wrong side-bar colour.
- Commit `b6a0975` changes the manifest launcher icon references to a concrete `mipmap-nodpi` PNG generated during the Gradle brand-resource task. The PNG composites the existing approved icon artwork over the same dark brand background. This avoids asking Fire OS to render the XML layer-list at launcher time.
- CI and physical Fire TV validation pending. After installing, the Fire TV launcher may need to refresh its cached app tile; if it remains blank, remove/reinstall the app only after preserving any required app data/session information.

## Active handover — 26 December 2026 (Player Lab backdrop and remote controls refinement)

- Commits `63a6cb9` and `e639923` fix the loading artwork source: Player Lab now takes the second value from `lookupArtwork`, matching Movie Details' `backgroundUrl` field. It no longer stretches the poster into the loading backdrop. If no landscape backdrop is returned, the dark fallback remains.
- Transport controls are now circular: rewind and forward arrows have a smaller “10” beneath the icon, and play/pause is also in a circle. The transport, bottom action rail and settings panel are grouped for more coherent D-pad focus traversal.
- The timeline canvas is no longer a focusable dead-end in the D-pad path. This is a targeted navigation improvement, not yet verified on physical TV.
- CI and physical-device validation pending. Player Lab only; normal playback, catalogue and Account UI unchanged.

## Active handover — 26 December 2026 (Fire TV launcher icon background)

- User supplied a Fire TV home-screen photo showing grey-blue side strips around the square EinthusanTV icon in the selected recent-app tile. Commit `c478f40` changes only the backing colour in `einthusantv_current_app_icon.xml` from pure black to the brand-matched dark navy `#090615`, aligning it with the existing launcher background colour. No application screens, playback, or account behaviour changed.
- Android CI and physical Fire TV appearance verification pending. The Fire TV launcher controls the selected-tile frame itself; if those side strips remain system-rendered outside the app icon, an app icon background colour change cannot recolour them. Confirm on device before claiming visual parity.

## Active handover — 26 December 2026 (Player Lab controls refinement)

- User TV-tested the redesigned Player Lab and approved further refinements. Commits `f00039a` and `0dfa1e6` replace the thick seek slider with a slim line and solid circular progress thumb; display Media3-reported video dimensions in the top-right (unknown until format is reported); remove the duplicate Audio & Subtitles shortcut and non-working volume slider; initialise ExoPlayer gain to 100%; and add a stronger turquoise focus treatment to the central rewind/play/forward controls.
- The Settings subtitle row is now explicitly labelled for embedded subtitles, which toggles Media3 text tracks when present. This is not OpenSubtitles integration. OpenSubtitles.com search/download-and-load inside Player Lab remains outstanding and must not be described as implemented.
- Settings still includes playback speed, audio-track preference and a current-stream label. Quality switching remains unavailable unless the resolver provides actual alternate sources. No actual TV verification of these latest refinements yet; CI pending.
- All changes are confined to PlayerLabScreen. Normal playback and Account UI remain out of scope.

## Active handover — 26 December 2026 (Player Lab compile fix)

- Android TV workflow #1940 failed at `:app:compileDebugKotlin` in `MainActivity.kt` because the PlayerView `apply` scope shadowed the outer ExoPlayer variable (Kotlin reported “val cannot be reassigned” and “Unresolved label” at line 3635).
- Commit `e302021` fixes the binding by capturing the ExoPlayer instance as `playbackEngine` before constructing PlayerView and assigning `this.player = playbackEngine`.
- The visual redesign remains as previously agreed; fix awaits CI. Build #1941/#1942 for prior commits must not be used as evidence that this fix passed.

## Active handover — 26 December 2026 (Player Lab control-bar and settings redesign)

- User approved the visual direction based on supplied streaming-player references. Source commits `2c0f73d` and `435f778` replace the Player Lab control UI with a title/back row, large central transport controls, 10-second seek actions, translucent bottom timeline/action rail, and a right-side settings panel.
- Implemented controls include play/pause, seek, playback speed, per-player volume, subtitle track enable/disable, audio-language preference cycling over detected audio tracks, and display of the actual resolved stream label. Quality row currently reports the active stream only; there are no alternate stream choices in this test screen, so no fake quality options are offered.
- This is Player Lab-only. The settings panel is a first functional subset, not completion of all planned audio/subtitle features: external OpenSubtitles, subtitle styling/delay, audio delay, system-volume integration, passthrough, sleep timer and quality switching remain planned.
- CI and physical TV verification pending. Do not mark TV remote navigation or visual parity complete until tested.

## Active handover — 26 December 2026 (Coming Soon poster fallback)

- User noticed Anomie has no poster on the Coming Soon shelf despite having one on Movie Details. Commit `582037a` adds a Coming Soon-only fallback: when a Coming Soon item has no poster URL, resolve artwork by the same movie identity/title/year/language through the existing artwork repository and use its poster result. Preserve the original Coming Soon poster when present; never substitute a landscape backdrop. Enriched posters are persisted in the Coming Soon cache.
- This is a targeted Coming Soon shelf fallback only. Movie Details, other shelves, catalogue identity/order and normal playback are unchanged. CI pending; physical verification pending.

## Active handover — 26 December 2026 (Player Lab TV feedback follow-up)

- User tested build #1934 and reports the resolving/loading screen still has no artwork, although the error fallback had a background implementation. Follow-up commit `2c46a51` moves the separate Jailer 2 poster lookup to the whole Player Lab route so it starts while the stream is resolving.
- User reports the buffering spinner is in the control bar; follow-up moves the indicator to the centre of the playback screen while Media3 is in STATE_BUFFERING.
- User reports D-pad focus becomes trapped in the expanded volume row; follow-up adds an Up-key focus return to the first playback control. Physical validation pending.
- Playback Settings remains a placeholder dialog with no real options. Audio/subtitle/track settings are planned in the later agreed implementation stages and are not implemented by this follow-up.
- Build #1934 passed for source `7b6ca35`; follow-up source `2c46a51` requires a fresh CI run and TV retest.

## Active handover — 26 December 2026 (Player Lab artwork and buffering UI implementation)

- Player Lab fallback/error screen now requests the Jailer 2 poster artwork and uses it as a full-screen, darkened backdrop. Movie Details continues to use the separate landscape artwork field, so the two surfaces do not intentionally share the same background asset.
- Player Lab playback controls now use an animated Material circular progress indicator while Media3 reports STATE_BUFFERING, rather than displaying “Buffering…” in the control bar.
- Floating control bar alpha changed to 0x66 (approximately 40% opacity / 60% transparent), with slightly tighter corner radius and padding.
- Added a focusable root target and focus handoff between the hidden player surface and first control. Auto-hide is paused while buffering. CI and physical TV verification pending; do not mark the remote-focus blocker resolved until tested on TV.
- Source commits: 73439dc and 7b6ca35. Normal playback and Movie Details source paths were not intentionally changed.

## Active handover — 26 December 2026 (Player Lab feature scope agreed)

- **Newly agreed Player Lab scope — planned, not yet implemented:** OpenSubtitles.com integration only for external subtitles (no USB or local-file subtitle picker); search by movie identity and subtitle language, list matching releases/languages, download and load a selected subtitle, and expose subtitle delay, size, text colour, background/opacity, outline/shadow and position where supported.
- **Audio settings planned:** available audio-track selection, audio delay, device volume/mute, and audio passthrough only for formats supported by the Android TV device, Android audio output path and stream.
- **Video settings planned:** Einthusan-specific quality switching between the actual independently resolved SD/HD/UHD/4K stream alternatives when supplied; if the selected stream is adaptive, use Media3 track selection instead. Do not fabricate quality choices. Preserve playback position when switching where possible and show only verified available choices.
- **Playback settings planned:** playback speed, configurable seek intervals, Skip Intro and Skip Credits. Skip actions must only appear when reliable segment timestamps are available; do not guess intro/credit boundaries.
- **Other useful diagnostics considered:** current resolution/bitrate, frame rate, codec/decoder, HDR and audio-output capability, dropped frames and buffering/network information. Device/stream-dependent features must be capability-gated.
- **Implementation order agreed:** (1) fix remote focus and D-pad control access during active playback; (2) implement real translucent floating controls and device volume/mute; (3) implement audio/subtitle tracks, audio delay, subtitle delay and subtitle styling; (4) OpenSubtitles.com integration; (5) Einthusan stream-quality switching; (6) passthrough, skip intro/credits, playback speed and diagnostics. Keep Player Lab isolated from normal playback and do not change the default player.
- **Visual target:** match the user-supplied reference with a slim floating charcoal control bar, approximately 60% transparent, turquoise progress and white controls.
- **Account UI boundary:** no changes to the Account page layout or displayed profile, Premium, registration, payment-history or expiry information.
- **Current TV evidence remains:** account session persists after relaunch and Jailer 2 plays; controls work while buffering but cannot be accessed once playback starts. Actual UHD tier remains unverified.
- Main and the protected recovery branch remain untouched. Work only on feature/live-artwork-service.

## Active handover — 26 December 2026 (authentication persistence and Player Lab TV validation)

- **Account/session authentication:** sign-in now requires an active server-issued `sid` cookie, an account-page response that remains on `/account`, and account markup. Cached profile/payment-history HTML is not accepted as proof of a live session. This changes authentication validation only; the Account page layout and displayed profile, Premium, registration, payment-history and expiry fields are intentionally unchanged. Commits `9660007` and `17e652f`.
- **CI:** Android TV workflow #1928 passed for the sign-in source commit; #1929 passed for the authentication regression guard and current branch head. Latest build: [#1929](https://github.com/Vijaye82/EinthusanTV/actions/runs/51931949998). Universal APK artifact ID `17905558451`, SHA-256 `60056a55de09e68486e92fe3887ae8540fc761c2d370a9fec6b0451410e2a89e`.
- **Physical TV report after the fix:** user confirms the account remains signed in and Jailer 2 plays in Player Lab. Controls can be accessed during buffering/loading, but become inaccessible once playback starts. Session persistence and basic stream playback are confirmed; Player Lab remote-control focus/auto-hide remains a blocker for TV validation.
- **Player Lab still in progress:** keep it separate from normal playback; do not switch the default player. Actual UHD resolution has not been independently verified. Current TV blocker: the remote can reach controls during buffering, but not once playback is running. Source currently auto-hides the Compose control overlay after 3.5 seconds and only tries to restore focus to the first control; root key handling/focus ownership needs correction so any D-pad press reliably reveals and focuses the controls during playback. The floating bar / overall appearance still differs from the supplied reference (including requested ~60% transparency); detailed button actions, seeking, audio/subtitle selection, recovery/resume, Back/exit and normal-player regression remain to test.
- **Account UI boundary:** do not change the Account page presentation or remove/rearrange any displayed account information as part of further session or playback work.
- **Previously user-confirmed complete:** Search bits; Account/profile display; Coming Soon shelf; Home vertical scrolling. Their confirmation is recorded here; keep unrelated catalogue and playback behaviour stable.
- `main` and the protected recovery branch remain untouched. Continue on `feature/live-artwork-service` only.

## Active handover — 23 December 2026 (Most Watched Test Shelf)

- [ ] **Weekly Most Watched bottom Test Shelf — CI/device validation:** the existing bottom shelf is now titled **TEST – MOST WATCHED** and reads only daily-audit `must_watch=true` records. It selects up to 15 distinct films randomly per selected language, persists the set through restarts, and rotates on the device-local Monday boundary. If fewer than 15 audited films qualify, it displays all of them. Verify the selected language, shelf title, stable set after restart, and Monday regeneration on TV. Commits `dc25f3b`, `dd24802`, `f03e49f`, `af13988`; CI pending.

# EinthusanTV Development Roadmap

Working branch: `feature/live-artwork-service`

> Keep changes small and focused. Finish one feature, build it, and test it before moving on. Do not merge to `main` or modify the recovery branch without explicit approval.


## Active handover — 23 December 2026

Latest source: `feature/live-artwork-service` at `5e7fb9fd7dae280fc1c93eb75258a6197065b965`. See the newest entry at the top of [PROJECT_STATUS.md](PROJECT_STATUS.md) for implementation details and CI links.

- [ ] **Dubbed-only original-language trailer fallback — physical TV validation:** implemented and CI-passed. Own-language trailer lookup remains first. A dubbed movie with no own-language trailer may use a trailer only from an original-language catalogue record with the exact same `wiki_url` identity. Title-only matches are not accepted. Test Killer (Tamil) on TV and verify original-language movies never borrow another entry's trailer. Commits `18cdc7e`, `a7b59f2`, `91070bd`; workflows #1846–#1848 passed.
- [ ] **Prevent false SD/HD badges — physical TV validation:** implemented and CI-passed. SD/HD availability now requires a returned source explicitly labelled for that tier. Generic HLS fallback sources remain unclassified rather than being called SD because an SD request was made. Test Killer (known not to have SD), a title with a real SD stream, and return-from-playback behaviour. Commits `67f4462`, `5e7fb9f`; workflows #1849–#1850 passed.
- [ ] Install the latest successful APK and complete the TV checks before marking either item done. If SD still flickers after this fix, collect a new diagnostic ZIP and investigate state lifecycle; do not introduce caching as a substitute for correct source classification.

## Phase 1 — Search, catalogue lookup and verification

- [x] **Account profile and payment history display:** parser and existing Account page fields were physically reviewed by the user. Profile, Premium status, registration, payment history and expiry remain displayed. Authentication/session validation is tracked separately in the 26 December handover; do not redesign or remove Account page information.

- [ ] **Composer and Cast portrait styling:** both browse shelves now match Director's circular portraits, with focus/selection rings around the circle and names underneath. Source commit `6e7312a`; CI and physical TV verification pending.

- [ ] CI guard follow-up: the Cast regression guard initially failed because it still enforced the old rectangular 72dp tile treatment. Updated the guard to require the approved 62dp shelf, 40dp circular portraits and circle-shaped focus ring while retaining existing Cast role, selection, names, poster and D-pad safeguards. Rerun pending.

- [ ] **My List save identity fix:** Alphabet/search cards save by stable movie ID, while My List previously filtered by title, causing saved search results to be omitted. My List now matches stable IDs and accepts legacy title keys for backward compatibility; Movie Details now toggles the same stable ID. Source commit `786bc83`; Android CI and TV verification pending.

- [x] **Search:** user-confirmed complete (Search bits DONE). Preserve the existing website-backed Search behaviour and Alphabet pagination; reopen only if a regression is reported.
  - [ ] Review Search pagination; it may still need a dedicated page-state path.
- [ ] **Local-first Cast / Director / Composer landing performance:** initial movie grids bypass the general live catalogue search and use the installed SQLite professional-credit index; selecting a person still enters the existing official Einthusan website-backed filmography path. Follow-up batches Director/Composer preview resolution into one indexed SQLite query per language instead of one query per person, preserving official browse order and publishing the completed preview list atomically. Commits `48b4f77`, `3c095a4`, `fbbaaa1`; Android CI pending, then verify landing speed and D-pad behaviour on TV. Note: browse-person discovery still refreshes from the official website; this change batches the audit movie lookup, it does not remove that website browse-options dependency.
  - CI failure follow-up: runs #1486–#1493 all reached `:app:compileReleaseKotlin` and failed because the root-level search effect referenced `selectedCastPersonId` and `composerQuery`, which are scoped inside `MovieScreen`. The landing decision now uses the shared `websiteBrowseQuery == null` selection boundary and includes `searchSelectedOption` in the effect keys; the guard rejects out-of-scope state references. Source fix `77a4cd7`; guard updates `fe4894a`, `8486d74` and `8f52d74`; the Alphabet guard was aligned to the expanded effect-key list in `2323325`; fresh CI verification pending.
- [ ] **Composer search:** Build and verify the Composer search experience.
  - [ ] Current parser follow-up accepts Einthusan `role=Music Director` credits as official Composer entries as well as `role=Composer`; blank-role links remain restricted to the Top Composers section. Source commit `ff3b995`; build and device verification pending.
  - [ ] Confirm composer names and links are loaded correctly.
  - [ ] Latest parser hardening commit `ddd4fe9` adds visible “Top Composers” heading fallback and a heading-scoped wrapper fallback for blank-role official Composer links. Runs #1454 and #1455 both failed at Kotlin compilation because this change referenced `Locale` without importing it; import fixed in the follow-up commit. Rebuild and TV confirmation pending.
  - [ ] Confirm selecting a composer opens the correct filmography/results.
  - [ ] Test result cards, pagination, and remote navigation.
- [ ] **Director search:** Fix the Director search page.
  - [ ] Verify director selection and the correct Einthusan filmography query.
  - [ ] Check result loading, pagination, and D-pad focus/navigation.
  - [ ] Keep the existing Alphabet and Cast experiences unchanged.
- [ ] **Move Popularity metadata lookup to the daily audit snapshot.**
  - [ ] Keep Popularity's ordered movie results and Einthusan movie IDs sourced from the live website.
  - [ ] Wire the downloaded daily-audit catalogue snapshot into the main catalogue repository; it is currently passed as `approvedCatalogueProvider = { null }`.
  - [ ] Match audit records by Einthusan movie ID plus language.
  - [ ] Use audit data for available metadata (poster, year, synopsis, cast/director, quality indicators, dubbed/subtitle flags and trailer).
  - [ ] Define and log a safe fallback for IDs/languages missing from the snapshot.
  - [ ] Verify Popularity works when the snapshot is current, missing, stale, or has no matching record.
  - [ ] Confirm the daily audit refresh can update the app's local lookup data without an APK update.
  - [ ] Once validated for Popularity, assess migrating other website-backed browse/search lookups to the same audit data separately.
- [x] **Account page — profile and payment history display:** user has physically reviewed the profile, Premium status, registration, payment history and expiry fields. Keep the separate parser edge-case and session-management checks below open where applicable.
  - [ ] Account parser/UI now reads Active and Registration from their labelled profile blocks, derives payment headings from `ul.table > li.th`, displays the latest three transaction rows, and uses the Expiry `<time title>` without the GMT offset. Source commits `d88b006`, `c6083bb`, `eebf349`; build and device verification pending.
  - [ ] Confirm registration and IP details display correctly.
  - [ ] Confirm the four latest payment rows display with the correct headings and expiry dates.
  - [ ] Check empty or unavailable account data states.

## Phase 2 — User experience improvements

- [ ] Polish the Movie Details page and its navigation.
- [ ] **Movie Details trailer auto-expansion and replay:** after five seconds of real YouTube PLAYING progress, automatically expand the existing single player without restarting it (only once per Movie Details visit); Back returns to compact mode with playback continuing; Play Trailer recreates the player from zero directly in expanded mode. Playback-progress counting is cancelled with the Movie Details composition, and ended/failed trailers never auto-expand. Preserve Fire TV AndroidView rendering and focus safeguards. Source implementation and guard update pending CI and physical TV verification.
- [ ] **Movie Details — Large Trailer:** added a Large Trailer action after the available stream buttons. The existing inline YouTube player remains a single AndroidView while its layout expands to fill the Movie Details panel; the top app banner stays outside the panel. Remote Back returns to the compact preview and restores focus to the Large Trailer action; trailer completion returns to the regular details layout. Source commit `d1eb2fd`; CI and physical TV playback/remote verification pending.
- [ ] **Movie Details backdrop corner alignment:** clip the cinematic backdrop image and gradient to the same 18dp rounded shape as the detail panel. Source commit `c11b16f`; CI and physical TV visual verification pending.
- [ ] **Movie Details — expanded trailer border:** remove the thin white outline and 1dp inset from the expanded/large trailer only; retain the subtle outline on the compact inline preview. Source commit `01014dd`; CI and physical TV visual verification pending.
- [ ] Improve Continue Watching presentation and resume behaviour.
- [ ] Review My List experience.
- [ ] Check consistent remote navigation and focus feedback across pages.

## Phase 3 — Custom in-app ExoPlayer (parallel test track)

- [x] Promote Player Lab to the default player for all normal movie playback — explicitly authorised by the user on 29 December 2026; implemented in source commits `e8a2fe8` and `053e6c3`. The previous PlayerScreen remains in source as a fallback. This checkbox records the approved source-route change only; CI/APK and physical-device verification are tracked separately below.
- [x] Add a separate **Player Lab** area in the app to launch and test the experimental custom player.
  - [x] Decide how testers access Player Lab: separate bottom Home shelf.
  - [x] Launch the Jailer 2 Tamil test stream in a separate ExoPlayer route without changing the normal playback route; user confirms video playback on TV. Actual UHD resolution remains unverified.
  - [ ] Build/refine the TV player screen and remote-control interactions: remote controls are now reachable during buffering and playback, but visual matching to the supplied reference and full button-action verification remain open.
  - [ ] Implement play/pause, seek, skip, and playback-position display.
  - [ ] Add subtitle selection and audio-track selection where streams provide them.
  - [ ] Test buffering, errors, playback recovery, and resume behaviour. Buffering-to-playing and control accessibility are physically confirmed; error/recovery/resume paths remain open.
  - [ ] Test stream compatibility on Android TV and Fire TV devices. Basic playback has been confirmed on the user's tested TV; other devices and full compatibility remain unverified.
  - [ ] Verify that exiting Player Lab returns to the app cleanly and normal playback remains unaffected.
- [ ] Complete the post-promotion comparison and regression testing against the retained PlayerScreen fallback; keep the fallback available until the new default is validated.
- [ ] **Default-player rollout validation:** verify account/guest resolution, quality selection, resume/progress, D-pad/Back, embedded/external subtitles, buffering/recovery and artwork on Fire TV and Google TV. CI #2135/#2136 exposed nullable artwork compile errors; safe-call fix is committed and workflow #2137 is pending. Do not mark rollout fully verified until CI and physical-device checks pass.

## Phase 4 — Account and Premium

- [ ] Complete the Premium experience.

## Diagnostics — manual ZIP export and upload

- [ ] **Settings → Diagnostics: manual diagnostic ZIP** — collect bounded, sanitised copies of trailer/player/performance, account-session/parser, startup/lifecycle, Home marker and Movie Details layout diagnostics; include `device-info.txt` and `summary.txt`. Provide Review Diagnostics, Save Diagnostic ZIP, Send Diagnostic ZIP (with explicit size/contents confirmation and upload progress/result), and Clear Diagnostics (confirmed). Upload only to the additive `/crash-report-zip` endpoint and retain the existing automatic `/crash-report` flow unchanged. Server ZIP endpoint is committed in CrashReporter `dd0647c`; Android integration, live Render deployment verification, CI and physical TV testing pending. Do not mark complete until the uploaded private archive can be opened and inspected.

## Phase 5 — Stability and release polish

- [ ] Review app performance and loading times.
- [ ] Check loading, empty, and error states throughout the app.
- [ ] Run device compatibility and regression tests.
- [ ] Prepare and verify a release candidate.

## Working notes

- **TV verification confirmed — Diagnostics layout:** user confirmed the compact Settings → Diagnostics page now fits on one screen. This verifies the layout only; the separate manual diagnostic ZIP export/upload workflow remains unchecked until its collection, confirmation, upload, and private-archive inspection steps are verified.
- **TV verification partial — Home Test Shelf:** user confirmed the basic Test Shelf works. The latest 8-film composer eligibility rule and related All-language selection changes have not yet been tested on TV, so the Test Shelf implementation remains open for final verification.
- **Cast landing and Search page:** user has not yet tested the latest Cast duplicate-prevention/re-entry changes or the dedicated Search page; all related verification checkboxes remain open.


- **Cast landing re-entry reset:** returning to Cast clears the previous person selection, focus ID, page, actor/search text and stale browse URL, restoring the actor/actress landing row while preserving the chosen role and Settings language. The existing unique-movie preview selection is retained. CI and physical TV verification pending.
- **Cast landing previews — unique latest films per person:** the Cast actor/actress landing row assigns each movie to at most one person. If a person's newest film is already used by an earlier person, use that person's next newest unused film, for both local audit-index and live-fallback results. The preview cache is versioned to discard older duplicate selections. CI and physical TV verification pending.

- **Test Shelf minimum composer credits:** a composer is eligible only with at least 8 distinct audited films with titles in the selected language. In All mode, random language selection is restricted to languages containing at least one eligible composer. Eligible composers then supply up to 20 valid cards.
- **Test Shelf — language-aware daily random composer collection:** a selected Settings language limits both the composer and up to 20 films to that language. When Settings is All, choose a random language that has audited Composer/Music Director credits first, then choose a composer and films from that language. Selection is deterministic for UTC day + audit version + Settings language and refreshes when the Settings language changes. Shelf poster language labels use sentence case; valid cards are collected before the 20-film cap so the shelf fills all 20 slots when available. The daily-audit count subtitle is removed. Shelf title: `Test - Musical by [Composer]`. If no eligible language/composer is available, retain a neutral empty state. Scoped to Home Test Shelf; CI and physical TV focus/card verification pending.

- My List collection banner: fixed its height at 104dp, tightened vertical padding and typography, and gave the saved-count column a fixed width with a stable `SAVED` label. The banner no longer changes size when the saved-film count changes; visual verification on the TV is pending. Source commit `c2c2bfd`.
- Catalogue Health per-language audit breakdown: the publisher now records new, removed, core-changed and metadata-changed record counts per language, keyed by language + Einthusan movie ID. The TV screen shows each language's listing total/net change and lets the row expand to show those four change counts. First-snapshot comparisons show unavailable change counts as — rather than inventing a zero. Publisher source `abaf1d6`; TV UI source `61328e5`; the Alphabet guard was aligned to preserve the final remote-results fallback while allowing the existing provisional previews (`22213a0`). CI/audit and device verification pending.

- Search implementation is committed, and the latest checked workflow compiled the app and uploaded an APK artifact. The workflow itself ended with a GitHub release-publishing error, so the feature still needs installation and device testing.
- Account profile and payment-history parsing changes are implemented; device verification is still pending.
- Popularity currently gets its ordered result cards and movie IDs from Einthusan's live website. The daily-audit snapshot matching code exists, but the main repository provider is currently disabled (`approvedCatalogueProvider = { null }`), so Popularity is not yet using the audit snapshot for metadata lookup.
- The daily-audit snapshot is downloaded locally and is currently used by Cast landing-page previews.
- Keep the Alphabet page unchanged while working on Search.
- The custom player is a planned, isolated experiment in Player Lab; no playback code has been changed for it yet.
- Catalogue audit publishing: runs are serialized, and both snapshot and run-log pushes now fetch/rebase and retry safely if the feature branch advances during a scan (workflow fix `86faf24`). Run #15's scan/comparison succeeded but its pushes raced with branch updates; run #16 completed successfully. Verify the retry behaviour in the next audit run.
- Search page visual refinement: align its title/short description and search field in one compact row like Alphabet, add a magnifying-glass icon and “Movie name” placeholder, and give the five-column poster grid the full results viewport. Implemented in `MainActivity.kt` commit `3c9e13a`; APK run #1376 and physical TV verification pending.
- Composer browse parser follow-up: the live Tamil page's Top Composers links may carry `find=Cast&id=…&role=` (empty role). The parser now accepts blank-role links only inside the official Composer section, while retaining the explicit `role=Composer` fallback for older markup. Source commit `d87287f`; CI and TV verification pending.
- Composer discovery: build a separate carbon copy of Director's proven portrait-shelf layout and connect each composer to Einthusan's official `find=Cast&id=…&role=Composer` filmography link. Keep Director entirely unchanged. Initial implementation is in `MainActivity.kt`, `CatalogModels.kt`, and `CatalogRepository.kt` (commits `e2a1c21`, `4a049c0`, `33b9caf`, `9941275`); APK run #1381 and device verification pending.
- Director landing poster sizing: remove the shorter landing-only poster frame so the unselected/loading movie set uses the same 2:3 portrait frame as selected-director results. Preserve `ContentScale.Fit`; selected Director results and Composer layout remain unchanged. Source fix `a9da018`; APK verification pending.
- Movie Details long-title layout: the details header now measures its content height instead of clipping the title/quality/language-badge column to a fixed 180dp band; the trailer keeps its existing 180dp height. This should preserve quality, Dubbed and CC badges for long original and dubbed titles. Android source commit `7a9c856`; build/CI and physical TV verification are still pending.
- Featured Home hero Dubbed badge: removed the separate image badge while retaining the `DUBBED` text alongside language/year metadata. Scoped only to `FeaturedHero`; movie cards and Movie Details badges are unchanged. Source commit `816633e`; APK/CI and TV verification pending.
- Year results scrolling: removed the nested outer vertical scroll from the active Movies discovery page (including Year mode) and made the Year `LazyVerticalGrid` fill the available results viewport, matching Alphabet's single-scroll ownership. Five-column layout, year filters and focus requesters are preserved. Source commit `93744d3`; build and physical TV verification pending.
- Director landing poster layout: included `Director` in the full-height SearchPage results viewport and compact discovery spacing, so its initial grid receives the same bounded height as the filtered results. Five-column poster ratio and focus/pagination behaviour are unchanged. Source commit `3fa81b8`. Initial landing cards may still lack quality/Dubbed/CC badges when their catalogue records have no `qualityLabel`, `isDubbed`, or `hasSubtitles` metadata; no badge values are fabricated. Build and TV verification pending.
- Search-by-text landing badges: blank-query catalogue results now retain the daily Einthusan browse-index enrichment and then reuse the identity-keyed Search-results marker enrichment used by Home. This supplies real quality, Dubbed and CC metadata to the initial poster grid where title/year/language matches exist; no labels are inferred. Source commit `a8e002f`; CI/APK and TV verification pending.
- Movie Details trailer/title overlap: the trailer frame now derives its 16:9 height from the width actually allocated by the trailer slot (`fillMaxWidth().aspectRatio(16f / 9f)`) instead of forcing 180dp height and overflowing horizontally. Trailer slot height, playback callbacks, title column and other details content are unchanged. Source commit `70b5a74`; Android TV APK build/regression checks and physical TV verification pending.
- Year results card-bottom clipping: reclaimed vertical room inside the Year-only results grid by reducing its top content inset from 18dp to 6dp, bottom inset from 6dp to 2dp, and row spacing from 12dp to 8dp. Poster/card dimensions, five columns, badges, focus requesters and pagination are unchanged. Source commit `70fbc74`; APK/regression and physical TV verification pending.
- Composer discovery not populating: changed the browse parser to scan all page anchors and match decoded `find=Cast`, `role=Composer`, and nonblank `id` query parameters case-insensitively, rather than relying on the heading's sibling tab and case-sensitive CSS fallback. Added image alt/title fallback for composer names and composer samples to browse diagnostics. Source commit `daaef61`; APK/CI and physical TV verification pending.
- Movie Details UHD/4K Play label clipping: increased the shared `QualityPlayButton` fixed width from 112dp to 136dp so the quality badge and `▶ Play` text fit without truncating the final character. Button height, badge artwork, focus handling, click callbacks and playback selection are unchanged. Source commit `29f78af`; CI/APK and physical TV verification pending.
- My List page heading: removed the redundant `PageHeading("My List", ...)` title and subtitle above the collection panel. The app's top navigation and the collection's own content remain unchanged. Source commit `8209a49`; Android TV CI/APK and device verification pending.
- Year results card-bottom clipping follow-up: added a Year-only 0.84 poster-frame ratio (shorter than the prior 0.78 compact frame while retaining `ContentScale.Fit`) and removed the reserved empty 12dp rating row when a movie has no rating. This reduces Year card height without changing other search modes, poster cropping, columns, badges, or pagination. Source commit `f65ed7e`; CI/APK and physical TV verification pending.
- CI follow-up for Year card sizing: workflows #1429 and #1430 both stopped at the Cast regression guard because the Year-specific poster ratio was expressed as a shared `when` expression, changing the exact protected Cast/Popularity expression. Refactored the ratio into a Year-only value while restoring the original Cast/Popularity conditional verbatim. No Cast/Popularity sizing behaviour changed. Source commit `b77f4ab`; rerun all guards and APK build before device testing.
- CI diagnosis after #1431/#1432: both failures are the same exact-string Cast guard check. The Year ratio variable still altered the required protected expression. Separated the Year-only `0.84f` modifier into its own branch and restored the original Cast/Popularity `aspectRatio(if (compactCastPoster || compactPopularityPoster) 0.78f else 2f / 3f)` expression verbatim in the non-Year branch. This preserves the intended runtime sizing and satisfies the guard's source-level contract. Source commit `55ccf24`; rerun guards/build pending.
- Shared local preview engine (source implementation in progress): expanded the SQLite professional-credit importer to retain official role labels beyond Lead/Supporting, added exact role lookup for Director/Composer plus bounded local title-substring lookup, and connected provisional local previews to the Director/Composer landing grids and text Search while the official live search is pending. Live Einthusan selection/filmography results remain the authoritative result set; no snapshot download was added to startup. Database schema v4 invalidates the old import metadata so the next explicit catalogue refresh reimports role credits. Source commits: `e9bb62f` (SQLite schema/import/query), `9f6a183` (store API), `24993e7` (UI preview wiring). CI runs #1435–#1437 are pending; role-label coverage, Fire TV/Google TV focus and real-device behaviour still require verification. The Director/Composer browse-name lists still come from the live Einthusan browse page, so this preview work does not remove that initial network wait.

- **Home Continue Watching focus navigation:** unified the resolved Continue Watching entries used by the featured hero's Down target and the shelf itself. Saved movie snapshots now count consistently even when their IDs are absent from the currently loaded catalogue, preventing Down from skipping the shelf while Up routes into it. Source commit `7e23a10`; Android TV CI and physical TV D-pad verification pending.

- Update this roadmap as tasks are completed or priorities change.

- **Movie Details Large Trailer — Fire TV 4K Max verified presentation and regression protection:** user-tested the expanded trailer rendering on Fire TV Stick 4K Max after removing ancestor clipping from the embedded YouTube surface. Expanded view is a centred inset 16:9 frame with a black panel; compact mode restores artwork/gradient. The `All` language label is single-line. Added `tools/guards/check_movie_details_trailer_guard.py` to CI to protect the no-ancestor-clip/no-graphicsLayer rule, expanded geometry/background, compact layout, language label and focus lifecycle. Visual playback/layout is device-verified; initial Large Trailer focus and post-trailer best-quality focus still need explicit remote-control confirmation. Guard/workflow commits: `41b31e5`, `65ea6a9`.

- **Cast landing preview freshness/cache:** Cast's indexed audit lookup selects the latest available release date (falling back to year). Landing previews now persist locally by role/language and live people-list signature; a changed audit snapshot or people list rebuilds them. Startup checks the audit manifest at most once per 24 hours and downloads/reindexes only when the published snapshot changes. Selected actor/actress filmography and its website paging/cache remain unchanged.


## Daily audit enrichment for Alphabet and Year — 22 December 2026
- [x] Added a bounded bulk lookup to the installed SQLite audit index, grouping requests by language and chunking IDs below SQLite's bind-parameter limit.
- [x] Wired live Alphabet and Year/Decade result pages to enrich matching cards from the audit index. Existing Cast live-filmography and Rating enrichment now reuse the same batched lookup instead of per-result SQLite calls.
- [x] Live Einthusan result membership, IDs, ordering, totals and pagination remain authoritative. Missing audit matches fall back to the original live card; text Search and playback paths are unchanged.
- [x] Android CI and universal APK build verified by workflow #1782; artifact ID `17584287270` was uploaded successfully. Physical TV verification remains pending.


- CI diagnosis — 22 December 2026: Android TV APK runs #1775–#1779 all stopped at the Rating regression guard before Kotlin compilation or APK packaging. The guard still required the pre-batching Cast/Rating condition, while MainActivity now uses the shared `useAuditEnrichment` decision and `findByMovieIds` batch lookup for Rating as well as the other approved live-result modes. Updated `tools/guards/check_rating_search_guard.py` in commit `3203858c9de24bbd7416513a03dad23d81963609` to assert the new scoped/batched path. Full CI and APK verification subsequently succeeded in workflow #1782 after the follow-up Year guard repair.

- Follow-up guard repair: run #1780 passed the Rating guard after commit `3203858c9de24bbd7416513a03dad23d81963609`, then exposed stale Year guard assertions that searched `CatalogRepository.kt` for UI enrichment code. Updated `tools/guards/check_year_search_guard.py` in commit `3c45017b9664bcf1e84425b0087726b8ae94b0d7` to check those assertions against `MainActivity.kt`. Android workflow #1782 subsequently passed all 12 regression safeguards, production account-parser JVM tests and universal APK packaging; artifact `EinthusanTV-universal-apk` ID `17584287270` was uploaded. Physical TV verification remains outstanding.

- Later CI result — 22 December 2026: workflow #1783 passed all 12 regression safeguards but failed during `:app:testDebugUnitTest` at `:app:checkDebugAarMetadata` because Maven Central and repo1.maven.org returned HTTP 429 Too Many Requests while resolving `org.jsoup:jsoup:1.14.3` and `com.pierfrancescosoffritti.androidyoutubeplayer:core:13.1.0`. This is an external repository rate-limit failure, not an application source or regression-guard failure. A rerun of the failed job was requested to retry dependency resolution. Successful APK baseline remains #1782 (source `3c45017b9664bcf1e84425b0087726b8ae94b0d7`, artifact `17584287270`).


## Authoritative playback-quality rule — 23 December 2026
- The only valid quality combinations are `SD`, `HD`, `HD + UHD`, and `HD + 4K`. `SD` is mutually exclusive with `HD`; `UHD` and `4K` are alternatives; `UHD`/`4K` may appear only alongside `HD`.
- The audited catalogue badge is the initial authority. Once the live Einthusan search-page badge resolves for Movie Details, that live badge is the current authority. Playback resolution/probes must never add, remove, upgrade, downgrade, or infer a displayed quality badge.
- Movie Details no longer probes SD/HD/UHD/4K to decide which quality buttons/badges to display. It derives the available choices from the authoritative badge only. Resolver URLs without positive stream identification remain generically labelled, not HD/SD. A requested quality is not proof that the returned URL has that quality.
- Added `tools/guards/check_quality_authority_guard.py` to Android CI to protect the four allowed combinations, prohibit probe-based Movie Details quality discovery, and prevent resolver-request labels from masquerading as verified stream quality.
- Source commits: `8db5767` (Movie Details authority), `cc1d730` (resolver labels), `5609b56` (guard), `e8de1bf` (CI wiring). Android CI and device verification pending. Confirm the exact expected badges on Killer (2026 Tamil dubbed: HD only) and Parasakthi (1952: SD only) on TV after installing the resulting APK.


## Account session recovery and remembered sign-in — 28 December 2026

- [x] Phase 1 baseline: retain encrypted session cookies per device, restore them at app startup, and validate the saved session against Einthusan before showing the signed-in state. Existing account checks distinguish an explicit server redirect to login from an inconclusive response; inconclusive responses retain saved cookies rather than forcing logout.
- [x] Phase 2 initial UX: remember the last submitted account identifier (username/email) in local app preferences so an expired session can be recovered with less TV-remote typing. The password is never saved; the user must enter it again. The identifier is local to this device; a dedicated clear control is planned.
- [ ] Phase 3 — optional encrypted credential vault: evaluate only after observing real expiry cases and confirming the site's login flow permits automated re-authentication. Must be opt-in, Android Keystore protected, disabled by default, and provide explicit disable/erase controls. Never log credentials.
- [ ] Phase 4 — session management controls: add UI to clear the remembered account identifier, inspect the device's remember-device setting, and explicitly revoke/clear local session data on sign-out.
- [ ] Phase 5 — cross-device/browser continuity: investigate official Einthusan server support for renewable sessions, refresh tokens or shared browser sessions. Do not promise cross-device SSO or attempt to extend server expiry without supported mechanisms.
- Validation required: test app restart/reboot, valid restored session, confirmed expiry, temporary network outage, inconclusive/challenge response, explicit sign-out, account switching, and website login separately. This roadmap entry records scope; it is not a claim that all phases are implemented or device-verified.
