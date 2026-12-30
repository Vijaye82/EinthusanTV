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

- Normal movie launches now route back to the existing `PlayerScreen` playback path instead of `PlayerLabScreen`, while keeping the current cinematic loading page. Commits `49b0ced9e43bfa17b4ee2dfa422a86dca381b835` and `6a3d08f819473d8ba15332edffcdb62a3ab5405a` preserve account-aware stream resolution, direct-playback support, quality selection and resume handling, and pass the cached transparent logo/backdrop into the current loading component. The video surface stays mounted without Compose alpha; loading artwork remains until a real first frame and logo fill are both complete. Audio is muted behind the loading page and unmuted after the handoff. The staged logo fill and **Loading movie** label are retained.
- Guard commits `8bf5e299c616f2b044decb50f1ed9dcad3a94eda` and `7383a913f5539d75d61510952a21cc0297e9466a` cover the route and handoff. Fresh CI and physical Fire TV/Google TV playback validation are pending.

## Player Lab black-screen handoff fix — 30 December 2026

- User confirmed both audio and video stop/become absent after the loading screen disappears. Source commit `d3cbc1d80f5c2939baad162f6eaf3fd8c8ef1642` removes the alpha layer from the Media3 `PlayerView`, keeps the loading artwork above the video until both the logo animation and first-frame callback are complete, and gates audio unmute on both conditions. This avoids using Compose alpha on the underlying TV video surface.
- The logo progress animation and **Loading movie** text are unchanged. Guard commit `1d7068728fa42e2384b1538a407a3d216be3e9f2` checks the handoff. CI and physical device playback validation remain pending.

## Player Lab loading label and black-screen report — 30 December 2026

- Reviewed the new TV recording: video is visible briefly after the loading sequence, then the screen turns black. Root cause remains unconfirmed (video surface vs stream/decoder); no speculative playback change has been made.
- Commit `b1cd901183e647366bc7096b55656686399c21ef` changes the normal Player Lab subtitle beneath the logo to the fixed text **Loading movie** without changing progress animation or playback handoff.
- Await fresh CI and one device diagnostic: determine whether audio continues after the picture turns black.

## CI #2154/#2155 guard correction — 30 December 2026

- Both runs failed in the Player Lab guard at the AccountState import count check. The helper expects a string fragment, but received a Boolean count comparison, causing `TypeError: 'in <string>' requires string as left operand, not bool`.
- Guard-only commit `9846f905c7f53c1a91cf0ac16f026922ddcc633e` separates the existence check from a direct count assertion. No app source changed.
- Await a fresh CI run; #2151 remains the last full green build.

## CI #2152/#2153 regression guard invocation fix — 30 December 2026

- #2152 and #2153 failed in the Player Lab guard before compilation because the new AccountState uniqueness check omitted the required first `source` argument to the helper `require(source, condition, description)`.
- Guard-only commit `f5095a55468445e6efb9cdcbb6fee093dad1760b` corrects the helper invocation. No app source change.
- Fresh CI is required; #2151 remains the last successful full build.

## CI #2141–#2150 failure audit and duplicate import fix — 29 December 2026

- Audited Actions #2141 through #2150. #2141–#2148 failed at the stale loading-layer assertion; #2149 and #2150 passed that guard but failed Kotlin compilation because `MainActivity.kt` contained duplicate imports of `tv.einthusan.app.account.AccountState`.
- Source commit `84e410cef6906fb8ba177a56bdced912fe299e12` removes the duplicate import.
- Regression guard commit `cd8129c7785edb0e80573a20a0f85a8010b5f10b` checks that AccountState is imported exactly once.
- Fresh CI is required to verify compilation, JVM tests and APK packaging. No device verification is claimed.

## CI #2141–#2146 loading-layer guard correction — 29 December 2026

- Actions #2141, #2142, #2143, #2144, #2145 and #2146 all stopped at the Player Lab regression guard before Kotlin compilation. The stream-error implementation changed the loading condition to `if (!firstFrameRendered && playbackError == null)` so playback errors can replace the loading screen; the guard still asserted the old `if (!logoFillComplete)` string.
- Guard-only commit `d56ba398f7ea78e3dc4366cbeaac99ce56dd086d` updates that assertion. No app source changed.
- Verify #2147/#2148 independently and await a fresh green build before claiming the staged logo progress or expired-session handling is CI-verified.

## Continuous staged logo progress — 29 December 2026

- Reviewed the user's latest 22.6-second Fire TV recording. The logo fill looked stalled during stream resolution, then rushed through the remaining portion.
- Commits `eabab3aa93b938a117322fee81207eb685e68055` and `105c69cc71eb87d6e1bf1b221623061bd5d12fef` separate visual fill from raw resolver/buffer milestones. It now advances continuously and slowly to 72% while resolving, accelerates in small steps to 96% once a playable source is prepared, and only completes on the actual first video frame. Buffer milestone jumps cannot snap the visible fill. Existing timeout and playback error handling are unchanged.
- Guard `4e02ad92c39313a03684850c60f6fb07fc5ab348` protects the staged progress behaviour.
- CI and Fire TV/Google TV visual verification are pending. Progress is explicitly a cinematic readiness animation, not a literal download percentage; video reveal and audio unmute still require first-frame/logo completion.

## Expired-session and stalled-stream feedback — 29 December 2026

- User observed that another Fire TV still appeared signed in after session expiry, while UHD playback remained on the loading artwork.
- Commit `23cbdb9a1310004840fb6fbb335623ab0b308bd5` validates the live account state before UHD/4K resolution. Explicit signed-out or server-rejected sessions produce a sign-in prompt; inconclusive checks preserve the saved session and allow normal resolution.
- Player errors now replace the loading screen with a stream-unavailable message, and a 30-second no-first-frame timeout prevents indefinite loading. The prompt advises checking Einthusan login status and returning to Account to sign in again.
- Commit `c25b053d92fe08eb7683deee2927259344c2c471` fixes the loading image to use the resolved cached/fallback backdrop state. Guard `0f604109a391e9ba5c357dbc98ad35fc7d2da9f8` protects the new behaviour.
- CI and physical session-expiry validation on both Fire TV devices are outstanding. Do not claim that a session was expired unless the server explicitly rejected it.

## Android CI #2135/#2136 nullable artwork fix — 29 December 2026

- Runs #2135 and #2136 both failed during Kotlin compilation at MainActivity.kt lines 2818 and 3898. Both were caused by calling `takeIf` on nullable `backgroundUrl` values without a safe call.
- Source fix `5939bc2c9f5ff12439ea98e59309ae7e8ddee823` uses `backgroundUrl?.takeIf { it.isNotBlank() }` in the normal route and Player Lab fallback.
- Regression guard update `4e513771acf59697f6573dc886a30973c46a018a` checks both safe-call expressions. Await a fresh CI run for compilation, JVM tests and APK packaging; physical TV validation remains separate.

## Logo spring regression guard correction — 29 December 2026

- Workflows #2132–#2134 failed at the same pre-compilation guard: it expected spring stiffness `42f`, but the smoother animation implementation uses `180f`.
- Guard-only commit `46ff50d636eae52df6919dbe3746f3a60d575d4e` updates the assertion. No app source changed.
- Re-run CI to validate compilation, JVM tests and APK packaging. Fire TV/Google TV visual testing remains outstanding.

## Smoother logo fill and missing-artwork fallback — 29 December 2026

- Reviewed both user recordings and the TV screenshot. The prior squared progress target combined with a low-stiffness spring caused visible lag and catch-up between real progress milestones.
- Commit `cfb01c063f9c78d9ad4b87f84cf4aced13c57b7f` now animates directly toward real resolver/buffer progress with a more responsive spring. No artificial timer progress was added. If no dedicated loading backdrop exists, reuse the movie's own background. If no logo exists, centre the title and increase it to 50sp.
- Regression guard `4c742600523297e896de687532b2358f35527d85` checks the smoother animation and fallback rules. CI #2130 passed all guards, JVM tests and APK build for the previous artwork-cache commit; this follow-up still needs its own CI run and TV visual verification.

## Player Lab artwork guard scope correction — 29 December 2026

- Workflow #2128 failed at the cached-logo guard after the backdrop assertion was corrected. The guard's normal-route substring was cut off at an inner `} else {` in the progress callback, before the artwork arguments later in the PlayerLabScreen call.
- Guard-only commit `efd3bf86656d87c102fb741bdc338adc9afecd16` checks the artwork handoff against the complete source. No app source changes.
- Fresh CI is required; do not claim compile/APK or TV verification until confirmed.

## Player Lab cached-backdrop guard correction — 29 December 2026

- Android workflows #2124, #2125, #2126 and #2127 all failed at the Player Lab regression guard before compilation. The failing assertion still required `if (!backdropUrl.isNullOrBlank())`, but the artwork implementation now correctly uses `activeBackdropUrl` for the cached/fallback image state.
- Guard-only correction `bc9196bceb165cc16e737c5d30d660b655d52b82` updates the assertion. No player source changes were made for this correction.
- Fresh CI is required; compilation, JVM tests, APK packaging and Fire TV/Google TV visual checks are not yet verified.

## Default player loading artwork cache — 29 December 2026

- Fixed the missing loading artwork path reported on the TV. Normal movie launches had been passing null logo/backdrop values.
- Commits `e36960c` and `498004b` prefetch dedicated Player Lab artwork from Movie Details into an in-memory cache keyed by movie ID, pass the cached logo/backdrop to the default player, and retain a fallback lookup if the user presses Play before prefetch completes. The loading artwork lookup is separate from the Movie Details backdrop lookup.
- Guard `0141c1b` protects the prefetch/cache handoff and fallback. CI and Fire TV/Google TV visual verification are pending; no device success is claimed.

## Player Lab default-route guard correction — 29 December 2026

- Workflows #2120 and #2121 failed at the Player Lab guard before compilation. The assertion expected the literal `EinthusanAccountRepository` in the normal launch branch, but the branch correctly passes the existing `accountRepository` object to `PlayerLabScreen`.
- Guard-only correction `4daa28160d33584c389dcf056b3d117650ad8a54` now verifies `accountRepository = accountRepository`, `guestMode = guestMode`, and the actual `EinthusanPlaybackRepository(accountRepository)` / `PlaybackRequest` implementation. No playback source change was made.
- Fresh CI is required. Do not infer compile/APK success from passing guards; physical TV validation remains outstanding.

## Player Lab promoted to default movie route — 29 December 2026

- User authorised making Player Lab the default player for all normal videos.
- Commits `e8a2fe894d288d57d74a0942bc286ee42b374ec0` and `053e6c3010935608cf8a09565507fdfbe512b6f7` update PlayerLabScreen to perform standard account/guest-aware Einthusan stream resolution, respect the selected initial quality, restore resume position and persist watch progress. The normal movie launch branch now calls PlayerLabScreen rather than PlayerScreen.
- Old PlayerScreen code is retained as a source fallback; it is no longer the default route. The isolated Jailer 2 test shelf remains separate.
- Regression guard commit `ad4cd0cd0407487f44184f5e1013074cbb2bbf40` asserts default route wiring and preservation of resolution/watch-progress hooks.
- Pre-promotion snapshot created: `backup/player-lab-promotion-candidate-2026-12-29`. Protected recovery branch `backup/nearly-working-app-2026-12-12` was not changed or deleted.
- Await CI for this exact promotion and guard. Physical device verification is still required for varied stream formats, quality, account/guest, resume, remote focus, subtitles and playback continuity. Do not claim rollout is verified until both CI and device checks pass.

## Player Lab Compose focus API opt-in — 29 December 2026

- Workflow #2115 passed all regression guards, including Player Lab, but failed at `:app:compileDebugKotlin` on the experimental Compose UI API used by `FocusRequester.Cancel` in the three Player Lab focus-group exit declarations. The account parser JVM test task failed before tests could execute; APK packaging/upload/release were skipped.
- Commit `c4c8584e09e23bcc860f373f6f74f1a7d6d2244b` adds `@OptIn(ExperimentalComposeUiApi::class)` to `PlayerLabScreen` only. Focus containment behaviour is unchanged.
- Fresh CI verification is still required. No successful compile, APK or physical TV test is claimed.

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

## Live checkpoint — 29 December 2026

- Active branch: `feature/live-artwork-service`.
- Latest Player Lab source change: `d409c6226f07ea1e397973c96232519894490e56`; latest guard update: `79deb5b4eafa129164bc2a947e6d8d9381553731`.
- Player settings, subtitle settings and subtitle search now use focus-group exit cancellation so D-pad focus stays inside the active panel; Back continues to close nested panels in stages.
- External OpenSubtitles SRT/VTT/ASS/SSA text is downloaded and parsed on IO, then rendered against ExoPlayer's live playback clock. Delay changes adjust cue timing only. The external subtitle flow no longer replaces the media source or calls prepare(), avoiding a deliberate playback reset.
- Android workflow #2099 failed at the Player Lab guard because its assertions had not yet been updated for the new subtitle renderer. #2100 also failed at that guard because its checked-out guard version still required removed Media3 subtitle-language calls. Guard corrections are now committed in #79deb5b; a fresh CI run for the final source and guard is still outstanding.
- Do not claim Kotlin compilation, APK packaging or successful Fire TV behaviour until a workflow for the final branch head passes. Device testing must cover focus containment, Back behaviour, positive/negative subtitle delay, SRT/VTT/ASS/SSA and playback continuity.
- Issue #36's FocusRequester crash fix remains pending CI/device verification. Preserve branch rules: work only on `feature/live-artwork-service`; keep `backup/nearly-working-app-2026-12-12` read-only; do not modify `main`; keep Player Lab isolated from normal playback.

## Live checkpoint — 29 December 2026

- Active branch: `feature/live-artwork-service`.
- Latest source fix: `e6ef27ada6f2463cd27e7a3c44df0fa6cff6a5b9` (Player Lab subtitle-search focus targets).
- Reviewed user-submitted crash issue [#36](https://github.com/Vijaye82/EinthusanTV/issues/36), from app 0.1.2095 on Amazon AFTKRT / Fire OS 11 (SDK 30). The crash is a main-thread Compose `FocusRequester is not initialized` exception during remote-key dispatch.
- Root cause: while the subtitle-search panel was displayed, its Search button's empty-results Down fallback and the final result row's Down target pointed at `subtitleDelayFocus`, which is attached only to the hidden subtitle-settings panel. The source fix removes those dangling focus links; it leaves normal Compose focus search in place when there is no next result.
- Source fix committed as `e6ef27ada6f2463cd27e7a3c44df0fa6cff6a5b9`. CI for this exact commit has not yet been confirmed, and physical reproduction/verification on the affected Amazon AFTKRT remains outstanding. Keep issue #36 open until both are checked.
- Android workflow #2094 passed for earlier source commit `d43126ee35d38ab45d88db671a0287ea44e8260e`: all 14 regression guards, Gradle JVM tests, universal APK build, artifact upload and preview release succeeded. That artifact predates the FocusRequester fix and must not be presented as containing it.
- Preserve branch rules: work only on `feature/live-artwork-service`; keep `backup/nearly-working-app-2026-12-12` read-only; do not modify `main`; keep Player Lab isolated from normal playback; do not change updater or catalogue behaviour outside approved scope.

## Live checkpoint — 28 December 2026

- Active branch: feature/live-artwork-service.
- Latest source fix: `d43126ee35d38ab45d88db671a0287ea44e8260e` (Player Lab first-frame progress callback).
- Workflows #2091 and #2092 both failed during `:app:compileDebugKotlin` with `MainActivity.kt:3935:17 Unresolved reference: logoLoadProgress`. All regression guards passed; the APK, artifact and preview-release steps were skipped. Despite the workflow step label, the Gradle task `:app:testDebugUnitTest` failed at Kotlin compilation before unit tests ran.
- Root cause fixed: `onRenderedFirstFrame` still assigned the removed `logoLoadProgress` variable. It now calls the existing `onLoadProgress(1f)` callback and then marks the first frame rendered.
- Android workflow #2094 is queued for exact source commit `d43126ee35d38ab45d88db671a0287ea44e8260e`. No successful APK is claimed yet. Physical Fire TV/Google TV checks remain outstanding.
- Preserve branch rules: work only on `feature/live-artwork-service`; keep `backup/nearly-working-app-2026-12-12` read-only; do not modify `main`; keep Player Lab isolated from normal playback; do not change updater or catalogue behaviour outside approved scope.


## Rating request correction — 27 December 2026

- User provided the canonical Tamil Rating URL with `find=Rating`, five category parameters and `ratecount=1`.
- Confirmed the app previously sent only `find=Rating`. Commit `a102929` now sends all five category values from the TV dropdowns plus `ratecount=1`, and reissues the request when a category filter changes.
- Rating response diagnostics remain enabled from `b5dbd4e`. Request correction is committed; successful parsing, CI and physical TV verification remain pending. Rating is not yet marked fixed.

## Rating browse diagnosis — 27 December 2026

- User reconfirmed Rating browse still fails on Fire TV build #2007. Source confirms the empty-card exception is raised before local rating threshold filters run.
- Commit `b5dbd4e` adds targeted `RATING_PAGE_DIAGNOSTICS` logging for the requested/final URL, response status/type, page title/size, watch links, known card selectors, movie-like nodes, candidate watch/data URLs and a short page-text sample.
- No speculative fallback or substitute catalogue data has been added. Next step is to inspect the captured response diagnostics and implement a Rating-only parser against the actual returned markup. Rating remains unresolved; this commit is not a user-installable fix.

## Player Lab remote focus correction — 27 December 2026

- Commit `a8e9237` addresses two focus defects visible in user photos: the subtitle submenu reused a FocusRequester attached to a hidden parent-screen row, and centre transport controls relied entirely on automatic D-pad focus search.
- Subtitle submenu now receives focus on its On/Off row when opened; rewind/play/forward controls have explicit horizontal focus links.
- This is a source-level correction only. No Android build or Fire TV test has run for this commit. Subtitle file loading/rendering itself remains unverified.

## Player Lab loading logo alignment fix — 27 December 2026

- User photos exposed a layout bug in the Player Lab progress logo: the clipped foreground was also being measured at its reduced width. This caused the image to shrink/shift and the text fallback to wrap, creating doubled/ghosted lettering.
- Commit `67f667d` keeps both layers full-size and clips only the foreground drawing with `drawWithContent` + `clipRect`. This affects the resolving screen and the preparing/rebuffering overlay only.
- No Android build/CI or physical Fire TV validation has yet been run for this commit. The earlier successful build #2005 is for commit `c291cc4` and does not include this visual correction.
## Build failure follow-up — 27 December 2026

- Inspected Android TV workflow runs `2003` and `2004`: both failed at `:app:compileDebugKotlin`, before APK packaging. Exact compiler error: `CatalogRepository.kt:187:76 Unresolved reference 'isRatingBrowse'`.
- Root cause: `isRatingBrowse` existed only as a local variable inside `requestWebsiteResults`, but was referenced in the outer `search` scope to decide whether partial page failures were allowed.
- Commit `47fe0c0` adds the same Rating query predicate in the outer search scope. It is a narrowly scoped compile fix; inner predicate retained for Rating-specific empty-result diagnostics.
- Fix uses `[skip ci]`; build not rerun. Next explicitly authorised build must confirm Kotlin compilation and APK packaging. Player Lab subtitle menu remains unverified by CI and physical Fire TV test.

## Active handover — 27 December 2026 (Player Lab subtitle menu and compact playback settings committed; build intentionally skipped)

- Commits `4d7025b` and `b191158` set text tracks disabled by default and replace the tall playback settings panel with a compact panel. Subtitle controls now live on a separate screen with On/Off, embedded subtitle selection, OpenSubtitles search and release selection, plus delay, text size, text colour and background controls.
- Subtitle size, colour and background are applied to the Media3 SubtitleView. Delay is implemented as a positive cue-display delay (0–5 seconds); negative/early subtitle offsets are not currently exposed.
- Changes are confined to Player Lab. No build/CI was triggered (`[skip ci]`); compile/API compatibility and physical remote/visual behaviour remain unverified until the user authorises a build and Fire TV test.

## Active handover — 27 December 2026 (Player Lab subtitle search fallback updated; build intentionally skipped)

- Branch: `feature/live-artwork-service`. Commits `755b3f0`, `0f2a5a7` and `0084a32` broaden OpenSubtitles search: exact title/year + verified IMDb first, then title/year without IMDb, title-only and IMDb-only fallbacks if no supported file is found. Language names/locale variants are normalised; candidate files are restricted to SRT/VTT and deduplicated by file ID.
- Android Player Lab search now uses a longer service response timeout and surfaces HTTP/API errors rather than silently treating unsupported formats as available. Download/playback selection remains a separate follow-up; no claim that subtitles are now visible.
- No Android build/CI was triggered (`[skip ci]`); build is still deferred pending explicit user approval. Live service smoke test, compile/CI and physical Fire TV verification remain outstanding.

## Active handover — 27 December 2026 (Player Lab logo fill tied to actual stream readiness; build intentionally skipped)

- Commits `103c18d` and `4367470` replace the repeating timed logo sweep with a monotonic, progress-driven fill. During Einthusan resolution the logo starts at a small initial stage; once the playable source is returned it advances to the resolver milestone. In PlayerLabScreen, ExoPlayer's real buffered percentage drives the remaining fill, and `onRenderedFirstFrame` sets it to 100% and reveals the video in the same UI transition.
- The Player Lab player view is kept visually hidden until the first video frame; the dedicated Player Lab backdrop remains behind the filling TMDB logo. TMDB text fallback uses the same fill. Controls are hidden until the first frame. Later rebuffering reuses the logo treatment.
- Changes are limited to Player Lab. Movie Details, normal playback, account, catalogue, subtitles, and standard player remain unchanged.
- No build was requested or manually started. Source commits use `[skip ci]`; verify no new Android workflow was created for these commits. Compile and physically test on Fire TV only after the user explicitly authorises a build.
- Caveat: Einthusan's resolver does not expose byte-level progress. The resolver stage therefore advances at the actual source-ready event; the final stage follows ExoPlayer buffered percentage and the first-frame callback, not a fabricated timer. Physical verification is still required for timing/appearance.

## Active handover — 27 December 2026 (Rating empty-result diagnosis prepared; build deliberately not triggered)

- Commits `1d9502e` and `359ee97` make Rating an explicit browse mode in the shared website pagination path, retain partial-page publication, and add a Rating-specific empty-result diagnostic with language, requested page window, page count, expected result count and cached-page keys. The user-facing failure no longer incorrectly says “for this year”.
- The regression guard now checks the explicit Rating mode and diagnostic. No Android build or CI workflow was triggered, per the user's instruction to wait until they explicitly request a build.
- Important: this is a diagnostic/handling correction, not proof that the underlying upstream HTML response or card extraction issue is fixed. The next authorised build should be installed and tested on the TV; if the result remains empty, capture the `RATING_EMPTY`, `YEAR_HTTP`, `YEAR_PARSE_COUNTS` and `YEAR_PARSE_RESULT` log lines to identify whether Einthusan returned a challenge/redirect, no watch links, or malformed cards. Do not mark Rating fixed or claim 28/28 until verified.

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

## Live checkpoint — 27 December 2026 (Player Lab timeline restored; subtitle search fallback added; CI pending)

- Active branch `feature/live-artwork-service`; latest source commit `73f7d320dd50d295f2502b1a0052aaf0db0023c4`. Main and protected recovery branch untouched.
- User's latest Fire TV screenshots identify a visual regression: the thick Material Slider replaced the previously approved slim turquoise line with a solid circular thumb. Commit `cf9fd465` restores the thin Canvas timeline, keeps it focusable, and supports D-pad left/right seeking in 10-second increments. This is Player Lab only; no normal playback changes. Physical verification pending.
- Public subtitle indexes list Tamil SRT releases for Jailer 2 (2026), including a release-matched CHORTLE WEB-DL entry. This confirms that compatible community subtitle files exist somewhere in the indexed providers, but does not alone prove the OpenSubtitles API itself returns those exact entries.
- Commit `73f7d320` changes OpenSubtitles search to retry by title/year/language without the TMDB-resolved IMDb filter when the IMDb-filtered search returns zero results. It also prefers an SRT/VTT file from the upstream file list rather than blindly selecting the first file. These address two plausible causes of an empty app list; neither has been proven as the sole cause until the live API and TV search are tested.
- Android workflow #52079521214 and API validation workflow #52079521275 are queued/pending for the latest commit. Earlier Android workflow #52079510580 is running for the preceding UI-only commit and does not validate the latest combined head.
- Render service auto-deploys from this branch; verify deployment and live subtitle endpoint after CI. Then test Jailer 2 Tamil search on Fire TV. Do not claim subtitle discovery/playback fixed until actual TV search, download and playback are confirmed.
- Sign-in remains physically confirmed by user after app restart; UHD playback also confirmed by user. Do not change the Account UI or authentication flow as part of this subtitle/timeline task.

## Live checkpoint — 27 December 2026 (Einthusan sign-in handshake diagnostics added; CI pending)

- Active branch `feature/live-artwork-service`; source commit `4fa5baffecbbcd91890121c752d59a3d294e42cc`. Main and protected recovery branch remain untouched.
- Reviewed the private TV diagnostic archive. It shows a valid `sid` restored before the user's explicit sign-out. After sign-out, subsequent login attempts sent/received only the tracking cookie and never established `sid`; earlier account-page markup was not proof of successful authentication. This corrects the prior interpretation: no successful login after sign-out is evidenced.
- Updated `EinthusanAccountRepository.kt` to record privacy-safe login-page and AJAX response metadata: final login-page path, CSRF presence/length, presence of password form, JSON response keys/event, coarse response-message category, response length, and cookie names only. No passwords, cookie values or page contents are logged. No authentication acceptance checks or Account UI were weakened/changed.
- Next step: install a CI-passed build, make one sign-in attempt, upload diagnostics, and inspect the actual server event/message category to identify whether the rejection is credentials, CSRF, challenge, or another response. Do not claim the sign-in bug fixed yet. Physical TV retest required.
- Latest prior Android workflow #1982 passed for `b0750500...`; the new diagnostic commit requires its own build. No source changes to normal playback/catalogue behaviour.

## Live checkpoint — 26 December 2026 (verified IMDb matching committed; Android build pending)

- Active branch `feature/live-artwork-service`, latest source commit `78f8af6a0f6c9cb06c005bd8e6c40e84f1b2d468`. This is the working branch only; protected recovery branch and `main` remain untouched.
- Latest Android TV build observed before this change: workflow #1970 passed for source commit `89f3de02e73600c2a6375f3fea47346e7627f231`. Earlier #1968 failed and #1969 passed; these are distinct runs and #1969/#1970 do not retroactively make #1968 successful.
- Implemented in `services/artwork-api/server.mjs`: backend resolves IMDb IDs through TMDB only when normalized title and year match exactly and the result is unambiguous; otherwise it retains the title/year OpenSubtitles query. Lookup results are cached for six hours. No client secret was added.
- Test case supplied by user: Jailer 2 (2026), Tamil. The screenshot confirms Einthusan lists it with a CC Subtitle label, but this does not prove OpenSubtitles has a matching subtitle file.
- Backend validation workflow #64 passed, including JavaScript syntax, matching tests and service startup. Android APK workflow #1979 for source commit `78f8af6a0f6c9cb06c005bd8e6c40e84f1b2d468` is pending. Live endpoint response and physical TV subtitle search/download/playback are not yet verified. Do not mark OpenSubtitles complete until live endpoint smoke test and physical Fire TV/Google TV validation. Player Lab only; normal playback, Account UI, catalogue flows and protected recovery branch remain unchanged.



## Live checkpoint — 26 December 2026 (Player Lab resolution placement and initial focus committed; CI pending)

- Commit `75f8eeb` places resolution beneath movie title and sets initial/restore focus to central Play/Pause. Gear settings has independent focus. CI/device validation pending.
- OpenSubtitles.com API integration remains planned. Current official API is REST v1 at `api.opensubtitles.com`; app API key must not be shipped in client source. Plan a protected backend/proxy for API-key operations and in-player subtitle search/download/load. No USB/local picker.

## Live checkpoint — 26 December 2026 (Movie Details metadata narrowed to language and year; CI pending)

- Commit `c25527d` removes the rating from the Movie Details metadata row. Together with `fc61dead`, the row now contains only language and year. Other badges/rows remain unchanged. CI and device verification pending.

## Live checkpoint — 26 December 2026 (Movie Details genre removed; CI pending)

- Commit `fc61dead` removes the genre tag from the Movie Details metadata row only. Language/year, rating, quality badges and other metadata remain unchanged. Genre remains available to filters and other existing features.
- CI pending; no device verification yet.

## Live checkpoint — 26 December 2026 (Fire TV wide banner exposed; CI pending)

- User confirms the app icon artwork now appears after reboot and opening the app, but Fire TV Recent Apps still shows blue side panels around the square icon.
- Commit `b3dc2bb` adds the generated landscape brand banner to the MainActivity launcher entry as well as the existing application-level banner. CI and device validation pending.

## Live checkpoint — 26 December 2026 (Player Lab control refinement committed; CI pending)

- Commit `6871214` reduces the centre transport controls, places smaller “10” labels below rewind/forward icons, changes the displayed resolution to white, moves Settings to a gear-only top-right action, and removes the non-functional bottom speed/fullscreen actions. Timeline retained.
- CI and physical Fire TV validation pending.

## Live checkpoint — 26 December 2026 (Fire TV launcher missing-icon fix committed; CI pending)

- User photo shows Fire TV Home rendering its generic missing-image tile for EinthusanTV. The manifest used XML layer-list drawables as app icons, likely unsupported/unreliably decoded by the Fire OS recent-app launcher.
- Commit `b6a0975` points launcher icon/roundIcon to a generated raster `mipmap-nodpi/einthusantv_launcher.png`, compositing the existing approved source artwork over the established dark background during Gradle resource generation.
- CI and physical Fire TV validation pending; no claim of a confirmed fix until installed and checked.

## Live checkpoint — 26 December 2026 (Player Lab backdrop and remote controls committed; CI pending)

- Commits `63a6cb9` and `e639923` switch the loading artwork lookup from the poster result (`.first`) to the dedicated landscape backdrop result (`.second`), matching Movie Details' artwork mapping. The dark fallback remains if no backdrop is available.
- Rewind/play/forward actions are circular; the rewind/forward “10” labels sit smaller beneath their arrows. Transport, bottom rail and settings panel use focus groups; the non-interactive timeline canvas no longer takes D-pad focus.
- CI and physical TV navigation/artwork validation pending. Changes confined to Player Lab.

## Live checkpoint — 26 December 2026 (Fire TV launcher icon background committed; CI pending)

- Commit `c478f40` changes the square launcher icon's backing colour from pure black to brand navy `#090615` to better blend the EinthusanTV icon into the Fire TV recent-app tile. This is launcher artwork only; app UI and playback are unchanged.
- CI and physical Fire TV verification pending. Fire TV may render the grey-blue side strips as part of its own selected-tile frame; if so, those pixels are outside the app icon and cannot be recoloured from the app manifest.

## Live checkpoint — 26 December 2026 (Player Lab control refinements committed; CI pending)

- User tested the new control UI on TV and requested a thin seek line with circular thumb, actual resolution label, removal of duplicate Audio & Subtitles and ineffective Volume controls, 100% default player gain, and clearer D-pad focus.
- Commits `f00039a` and `0dfa1e6` implement the custom timeline line/thumb, current/total time, Media3-reported video dimensions, remove the bottom duplicate audio/subtitle and volume actions, set ExoPlayer gain to 1.0 at creation, and add a stronger focus background/border to the central transport actions.
- Settings now labels the current subtitle toggle as embedded subtitles. It controls detected Media3 text tracks only; OpenSubtitles.com external search/download/load is not implemented and remains a separate planned integration.
- CI and physical TV verification for these changes pending. Player Lab only; normal playback and Account UI unchanged.

## Live checkpoint — 26 December 2026 (Player Lab compile fix committed; CI pending)

- Workflow #1940 failed in `:app:compileDebugKotlin` at `MainActivity.kt:3635`: the PlayerView `apply` scope shadowed the outer ExoPlayer variable, causing “val cannot be reassigned” and “Unresolved label”.
- Commit `e302021` captures the ExoPlayer as `playbackEngine` before the AndroidView factory and assigns `this.player = playbackEngine`.
- This is a compile-only correction to the Player Lab redesign. Await a fresh successful Actions run for this exact commit before treating the APK as ready. Prior run #1941/#1942 are not validation of this fix.

## Live checkpoint — 26 December 2026 (Player Lab controls redesign committed; CI pending)

- User approved the reference design. Commits `2c0f73d` and `435f778` redesign Player Lab controls with top title/back, central transport controls, 10-second seek, translucent bottom timeline/actions and right-side settings panel.
- Functional subset: playback speed, player gain volume, subtitle track enable/disable, audio language preference cycling from detected tracks, and current resolved stream label. No alternate quality options are fabricated. External subtitles, subtitle styling/delay, audio delay, device/system volume, passthrough, sleep timer and real alternate quality switching remain unimplemented.
- Changes are confined to PlayerLabScreen. CI and TV validation pending; no normal player or Account UI changes intended. Current focus navigation across Home shelves remains a separate issue.
- Build #1938 passed for commit `582037a`; new Player Lab source commit requires its own workflow.

## Live checkpoint — 26 December 2026 (Coming Soon poster fallback committed; CI pending)

- User identified Anomie missing its poster on Coming Soon although Movie Details has one. Source commit `582037a` adds a shelf-scoped fallback using the existing artwork repository's identity-based lookup and poster result. Existing Coming Soon posters take priority; landscape backdrops are not substituted; enriched results are persisted in the Coming Soon cache.
- Scope is only Coming Soon poster display/data enrichment. Movie Details, other shelves, catalogue ordering/identity and playback are unchanged. Await CI and physical TV verification.
- Player Lab follow-up build #1936 was still in progress at the last check for commit `2c46a51`; this separate Coming Soon change triggers another build.

## Live checkpoint — 26 December 2026 (Player Lab TV feedback follow-up committed; CI pending)

- User physically tested build #1934 (CI passed) and reports: artwork is still absent on the stream-resolving screen; buffering spinner appears in the control bar instead of screen centre; opening the volume row traps D-pad navigation away from the main controls; Playback Settings still contains no actual options.
- Follow-up commit `2c46a51` starts the separate Jailer 2 poster-art lookup as soon as Player Lab opens (including while resolving), moves the buffering indicator to the screen centre, and adds a D-pad Up focus return from the volume row to the first control. These are source changes only; fresh CI and physical TV verification pending.
- Playback Settings remains a placeholder. Real audio/subtitle settings are still planned, not implemented. Do not describe the settings menu as functional.
- Build #1934 passed for source `7b6ca35`; it did not include follow-up `2c46a51`. Active branch remains `feature/live-artwork-service`; main and recovery branch untouched.

## Live checkpoint — 26 December 2026 (Player Lab artwork and buffering UI committed; CI pending)

- Active branch: `feature/live-artwork-service`. Player Lab-only UI changes committed: `73439dc` adds a real Media3 buffering indicator in the control row, changes the floating bar to approximately 60% transparent, tightens its proportions, adds a root focus target/focus handoff, and avoids auto-hiding while buffering; `7b6ca35` adds a darkened Jailer 2 poster-art backdrop to the Player Lab no-stream/error screen. Movie Details continues to use its separate landscape artwork field.
- These changes are committed but not yet CI-verified or physically tested. Do not claim the remote-focus issue is resolved until the user tests the new build on TV. Normal playback and Account UI were not intentionally changed.
- Previous documentation-only build #1932 passed; it did not include these source changes. A new Android TV workflow should run for the latest source/docs commits; check its result before distributing an APK.
- The active Player Lab work remains isolated from normal playback; no default-player switch. Main and the protected recovery branch remain untouched.

## Live checkpoint — 26 December 2026 (Player Lab feature scope agreed; implementation not started)

- Latest verified branch source before this documentation update: c1e9a435e94c22c0026ba283c7d13672f47a131b; Android TV workflow #1931 passed for the latest prior source/documentation commit a239ba6. This documentation update will trigger a fresh build; do not treat it as passed until Actions completes.
- User confirms account session persists after app relaunch and Jailer 2 plays in Player Lab. Remote controls are accessible during buffering/loading but inaccessible once playback starts; this is the immediate implementation blocker.
- New Player Lab scope agreed, all **planned / not implemented**: OpenSubtitles.com search/download for external subtitles (no USB/local file picker); subtitle delay and appearance controls; audio track selection and audio delay; Android TV device volume/mute; capability-gated audio passthrough; actual Einthusan stream quality switching between resolved alternatives; playback speed; Skip Intro and Skip Credits only with reliable timestamps; video fit/fill/zoom and playback diagnostics.
- Agreed implementation order: remote focus/D-pad fix first; translucent reference-matched controls and device volume; audio/subtitle tracks and delay/style; OpenSubtitles integration; Einthusan quality switching; then passthrough, skip features and diagnostics.
- Quality menu must reflect actual Einthusan stream alternatives (or actual adaptive Media3 representations), never assumed labels. UHD remains unverified. Skip Intro/Credits must not use guessed timestamps. Passthrough and track choices must reflect device/stream capabilities.
- Account page presentation is explicitly out of scope: preserve every currently displayed account field and layout. Player Lab remains separate from normal playback; no default-player switch.
- Latest prior CI: #1931 passed. The current docs commit will trigger the next CI run.
- Active branch: feature/live-artwork-service; main and protected recovery branch untouched.

---

## Live checkpoint — 26 December 2026 (session persistence and Player Lab playback confirmed on TV)

- Authentication validation now requires an active server-issued `sid`, an account request that remains on `/account`, and account markup. A successful-looking AJAX response or cached profile/payment-history HTML alone cannot mark the user signed in. Source commits: `9660007` and regression guard `17e652f`.
- Android TV CI: [#1928](https://github.com/Vijaye82/EinthusanTV/actions/runs/51931940659) passed for the authentication source; [#1929](https://github.com/Vijaye82/EinthusanTV/actions/runs/51931949998) passed with the regression guard. Latest APK artifact: `EinthusanTV-universal-apk`, ID `17905558451`, 29,174,240 bytes, SHA-256 `60056a55de09e68486e92fe3887ae8540fc761c2d370a9fec6b0451410e2a89e`, expires 25 January 2027.
- User's physical TV report: account remains signed in after app relaunch and Jailer 2 plays in Player Lab. Controls are accessible during buffering/loading but become inaccessible once playback starts. Session persistence and basic stream playback are confirmed; remote-control access during active playback is an open blocker.
- The Account page itself was deliberately left unchanged. Existing profile, Premium, registration and payment-history presentation remains intact; future auth work must not alter those displayed fields/layout.
- Player Lab is still experimental and separate from the normal player. Current blocker: the control overlay auto-hides after 3.5 seconds of active playback and remote input does not reliably restore access. The current Compose root only handles key input while the overlay is hidden, but does not explicitly own focus when the overlay is gone; the first-control FocusRequester alone is insufficient. Fix root focus/key handling and prevent auto-hide while a control has focus. Then re-test on the TV. Also verify actual stream resolution (UHD not yet proven), match the supplied player reference (including ~60% bar transparency), individual button actions/seeking, subtitles/audio, recovery/resume, Back/exit and normal-player regression. No default-player switch is authorised.
- User-confirmed complete: Search bits, Account/profile display, Coming Soon shelf and Home vertical scrolling. See the roadmap for updated checkboxes and remaining work.
- Active branch remains `feature/live-artwork-service`; `main` and the protected recovery branch are untouched.

---

## Live checkpoint — 23 December 2026 (weekly Most Watched Home Test Shelf)

- Repurposed the existing bottom Test Shelf as **TEST – MOST WATCHED**; no second shelf was added.
- The shelf reads only approved daily-audit catalogue records whose `must_watch` field is true. It randomly selects up to 15 distinct movie/language identities; if fewer than 15 qualify, it shows all available matches.
- Selection follows the app's language setting. Each language (including the `All` view) has an independent weekly selection.
- Rotation uses the device's local Monday boundary. The chosen movie snapshots and week key are stored in app preferences, restored after app restarts, and regenerated at the next Monday. A running app also waits for the next Monday boundary.
- Added a language-scoped indexed audit lookup and extended `tools/guards/check_test_shelf_guard.py`; the Android TV workflow runs that guard.
- Source commits: `dc25f3b` (audit lookup), `dd24802` (weekly shelf), `f03e49f` (regression guard), `af13988` (CI guard step). Android CI/build and physical TV validation pending.

## Live checkpoint — 23 December 2026 (dubbed trailer fallback and SD false-positive fix)

- Active branch: `feature/live-artwork-service`. Latest source commit: `5e7fb9fd7dae280fc1c93eb75258a6197065b965`. `main` and the protected recovery branch were not modified.
- **Dubbed-only cross-language trailer fallback:** Movie Details and Home trailer lookup now try the movie's own language first. Only when the movie is marked dubbed and its own lookup has no trailer does the app consult the approved local catalogue for an original-language record with the exact same `wiki_url` identity. It accepts only a valid 11-character YouTube ID from a non-dubbed record. It does not use title-only matching, and original-language movies do not borrow trailers. Commits: `18cdc7e` (SQLite lookup), `a7b59f2` (store API), `91070bd` (Home/Details integration).
- **SD/HD false-positive correction:** Movie Details previously treated any `Ready` source as proof that SD or HD existed. The legacy HLS fallback also labelled a generic HLS URL as SD merely because an SD request had been made. The app now requires an explicitly labelled SD/HD source for those badges, and generic HLS fallback sources remain unclassified. Commits: `67f4462` (strict availability checks), `5e7fb9f` (generic HLS label correction).
- Android TV workflows for the exact commits all completed successfully: [#1846](https://github.com/Vijaye82/EinthusanTV/actions/runs/51370405049), [#1847](https://github.com/Vijaye82/EinthusanTV/actions/runs/51370411778), [#1848](https://github.com/Vijaye82/EinthusanTV/actions/runs/51370420814), [#1849](https://github.com/Vijaye82/EinthusanTV/actions/runs/51371154699), and [#1850](https://github.com/Vijaye82/EinthusanTV/actions/runs/51371158855). The latest workflow #1850 passed for exact HEAD `5e7fb9f`.
- **Still required on physical TV:** install the latest successful APK; test Killer (Tamil, dubbed) and confirm its trailer can resolve from the exact-identity original-language entry; test an original-language movie with no own trailer and confirm it does not borrow one; verify Killer never displays SD unless a genuinely SD-labelled source is returned; verify a movie with a real SD stream still displays SD; test playback, Back navigation and return to Movie Details. CI passing is not a substitute for these device checks.
- The earlier observation that SD appeared after a delay / after returning from playback is now traced to the generic-HLS-as-SD labelling path. Do not add SD caching as a workaround; first validate the strict source-label fix on device. If SD still flickers, capture fresh diagnostics and investigate state lifecycle separately.
- Keep both fixes on the feature branch until the user explicitly approves a merge. Do not modify `main` or the protected recovery branch.

---

## Live checkpoint — 22 December 2026 (Android TV CI guard repair)

- Active branch: `feature/live-artwork-service`; project handover updates follow the source/guard fixes. `main` and the protected recovery branch were not modified.
- Latest confirmed successful Android TV APK workflow: [#1782](https://github.com/Vijaye82/EinthusanTV/actions/runs/51143865459), source `3c45017b9664bcf1e84425b0087726b8ae94b0d7`. All 12 regression safeguards, production account-parser JVM tests and universal APK build passed. Artifact `EinthusanTV-universal-apk`, ID `17584287270`, 28,479,268 bytes, SHA-256 `1453a5a28f00d656eb14e946bcf7351fbc632a5581018872acf32f28aae88a4a`, expiry 21 January 2027.
- Android TV APK runs #1775–#1779 all failed at the same source guard, `Protect verified Rating search behaviour`, with message: `Rating website results must be enriched by movie ID from the audit.` The application now uses a shared `useAuditEnrichment` decision and batched `castSnapshotStore.findByMovieIds(...)` lookup, so the old guard's exact Cast/Rating expression was stale. Alphabet and Cast guards passed in these runs; Kotlin compilation and APK packaging were skipped because the Rating guard stopped the job.
- Fixed `tools/guards/check_rating_search_guard.py` in commit `3203858c9de24bbd7416513a03dad23d81963609`. The guard now checks that Rating remains in the shared enrichment decision and that the decision gates the batched movie-ID lookup. Run #1780 passed the repaired Rating guard but then exposed stale Year guard assertions that searched CatalogRepository.kt for UI enrichment code. Updated tools/guards/check_year_search_guard.py in commit 3c45017b9664bcf1e84425b0087726b8ae94b0d7 to check those assertions against MainActivity.kt. Android workflow #1782 subsequently passed all 12 regression safeguards, production account-parser JVM tests and universal APK packaging, producing the artifact recorded above.
- The earlier #1769 failure was a separate account-parser guard issue and was followed by successful run #1770; it is not the cause of #1775–#1779.
- Android workflow #1783 failed at `:app:checkDebugAarMetadata` during `:app:testDebugUnitTest`, before app compilation, because Maven Central and repo1.maven.org returned HTTP 429 for `org.jsoup:jsoup:1.14.3` and `com.pierfrancescosoffritti.androidyoutubeplayer:core:13.1.0`. This is an external dependency-repository rate limit, not a regression-guard or Kotlin source failure. GitHub's failed-job rerun was requested for #1783 to retry the transient downloads.
- Alphabet/Year daily-audit enrichment is now covered by successful CI and a built APK from #1782; physical TV validation remains outstanding. Live sign-in/playback and physical TV validation remain separate checks.

---

## Live checkpoint — 22 December 2026 (Test Shelf minimum composer filmography)

- Test Shelf composer eligibility now requires at least 8 distinct audited movies with nonblank titles in the selected language.
- When Settings is All, only languages containing at least one composer who meets the 8-film minimum are eligible for the random language selection. The composer is then chosen from that eligible language.
- The shelf continues to display up to 20 valid cards. A composer with 8–19 eligible movies can therefore fill the shelf with all available movies; a composer with 20 or more can fill all 20.
- Selection seed, daily rotation, poster language casing, heading subtitle removal, and D-pad shelf behaviour remain unchanged. CI and physical TV verification pending.

---

## Live checkpoint — 21 December 2026 (Cast re-entry and unique preview CI repair)

- Cast re-entry resets the selected person, focus ID, page, search/actor text and stale browse URL while preserving the role tab and Settings language.
- Cast landing preview assignment is unique per movie ID. Each person receives their latest unused audited film; the existing official-site fallback also skips already assigned IDs. Preview cache is versioned.
- CI #1710–#1712 failed on the old local-professional guard expecting a one-film lookup. The guard was updated in #1713. That run then exposed a Kotlin compile error: the fallback pacing check still referenced the removed `snapshotMovie` variable. It now checks `snapshotPreview`, which correctly indicates whether the local index found a preview.
- New CI required after this compile correction. Do not distribute an APK until full CI passes; physical TV verification remains pending.

---

## Live checkpoint — 21 December 2026 (reset Cast landing on re-entry)

- Each entry into the Cast browse option now resets to the actor/actress landing row: clears the previously selected person and focus ID, returns pagination to page zero, clears stale actor/search text and the previous website browse URL.
- The chosen Actors/Actresses tab and Settings language are preserved. The landing preview loader then refreshes using the existing language-aware, unique-movie assignment logic.
- Selecting a person still opens their normal filmography. Other browse modes are unchanged. CI and physical TV verification pending.

---

## Live checkpoint — 21 December 2026 (unique Cast landing previews)

- Cast landing previews now choose the latest available movie per actor/actress while preventing a movie from appearing twice in the same actor/actress row. When a candidate is already assigned to an earlier person, the next person's ordered filmography is scanned for their next most recent unused movie.
- The uniqueness check applies to both local audit-index filmographies and the existing live fallback. The preview cache key is versioned so cached duplicate rows from the previous selection logic are not reused.
- Actor/actress order, role selection, selected-person full filmography, and other catalogue flows remain unchanged. CI and physical TV verification pending.

---

## Live checkpoint — 21 December 2026 (Test Shelf poster metadata and count)

- Test Shelf poster language labels now use an uppercase first letter (for example, Tamil).
- The composer’s shuffled film list is validated into displayable cards before taking the first 20, so invalid audit rows do not prevent filling all 20 slots when enough valid films exist. The shelf naturally shows fewer when fewer valid films are available.
- Removed the daily-audit random-film subtitle beneath the Test Shelf heading. Existing language selection, composer rotation, shelf cards and D-pad navigation remain unchanged.
- CI and physical TV verification pending.

---

## Live checkpoint — 21 December 2026 (Diagnostics page compact layout)

- Tightened only the Settings → Diagnostics panel to fit more content within the TV viewport: reduced panel padding and inter-item spacing, shortened helper copy, reduced heading sizes, and made the capture/benchmark actions more compact.
- Kept the same diagnostics actions, upload confirmation, clear confirmation, focus grouping and scroll fallback. No diagnostic collection or upload behaviour changed.
- Android Actions and physical TV fit verification pending; confirm the full panel is visible on the target TV before marking complete.

---

## Live checkpoint — 21 December 2026 (language-aware daily composer Test Shelf)

- Test Shelf honours the Settings language. A specific language restricts both composer candidates and film cards to that language. When Settings is set to All, the shelf first chooses a random language that has audited Composer/Music Director credits, then chooses a composer and up to 20 films from that same language.
- The UTC-day + audit-version + Settings-language seed keeps the selection stable across recompositions and app restarts, while a language change immediately rebuilds the shelf. A new UTC day or accepted audit version rotates the selection.
- The SQLite queries enforce the language boundary for both composer candidates and films. Existing Home shelf position, MovieShelf cards, D-pad focus/navigation, empty state and no-extra-network-request behaviour are preserved.
- Source changes: MainActivity.kt, CatalogueDatabase.kt, GitHubCatalogueStore.kt, and the account-profile regression guard. Android Actions and physical TV verification pending; do not distribute an APK until CI passes.

---

---

## Live checkpoint — 21 December 2026 (embedded WebView lifecycle diagnostics)

- Added diagnostic-only instrumentation in FeaturedYouTubeTrailer.kt to trace the embedded YouTube WebView host lifecycle without changing playback, layout, focus, or navigation behaviour.
- Records host attach/detach events and a bounded child-WebView snapshot (class, attachment/visibility, dimensions, hardware acceleration and layer type). On Compose disposal it records the WebView snapshot before YouTubePlayerView.release(), then records the remaining child count and WebView snapshot after release returns. No page URL, cookies, JavaScript contents, or account/session data are collected.
- Combined with the player screen/reason attribution, the next ZIP can show whether Home/Details player views detach and whether the embedded WebView remains in the host after release. This is lifecycle evidence only; it cannot directly prove that Chromium's renderer process has exited or stopped consuming CPU.
- Source commit: d3925b1. Android Actions run for this exact commit has not yet appeared; build and physical Fire TV verification are pending. Do not distribute an APK until CI passes.

---

## Live checkpoint — 21 December 2026 (trailer player lifecycle attribution)

- Added explicit player ownership/creation attribution to the existing trailer lifecycle diagnostics. Each PLAYER_VIEW_LIFECYCLE event now records its screen (HOME_FEATURED or MOVIE_DETAILS), creation reason, video ID, instance ID, active count and cumulative create/dispose counts; disposal records the original screen/reason, Compose-disposal reason and lifetime.
- Active-player snapshots now include active counts grouped by screen. Home creation is labelled hero-trailer-visible-after-focus; Movie Details creation is labelled details-trailer-visible or details-replay based on its restart token.
- This is instrumentation only: no player lifecycle, focus, playback, or navigation behaviour was changed. The next diagnostic ZIP should identify whether the 18 historical creations came from Home focus re-entry, Movie Details entry/replay, or another lifecycle path.
- Source commits: 4a9af58 (lifecycle attribution), 2d3a964 (player component tags), ca9f6dd (Home/Details ownership labels). Android TV Actions run #1701 for exact HEAD ca9f6dd is pending; do not distribute an APK until it passes. Physical TV verification is pending.

---

# EinthusanTV — Current Project Status

## Live checkpoint — 21 December 2026 (Cast landing preview cache)

- Active branch: `feature/live-artwork-service`; baseline before this scoped task: `faee9d4490d0432a6d8bee9397f5c0c4a59359a5`. Protected recovery branch remains read-only; `main` is untouched.
- Cast landing preview query selects the latest available release date (falling back to year) in the indexed SQLite audit database. Added a persistent local preview cache keyed by Actors/Actresses role and language, validated against the live browse-person list and installed audit catalogue version.
- Startup audit manifest check is throttled to once per 24 hours. If the manifest is unchanged, cached previews are reused; if a newer catalogue is downloaded, the version mismatch rebuilds the previews. Failed manifest checks do not advance the daily-check timestamp.
- Selecting an actor/actress and the live website-backed filmography/pagination path are unchanged. Physical TV verification remains pending.
- Baseline Actions run #1687 passed for `faee9d4`; the Cast cache change requires its own CI run before APK distribution.

---

## Live checkpoint — 21 December 2026 (manual diagnostic ZIP integration in progress)

- Active branch: `feature/live-artwork-service`; current HEAD: `dcdb65e7119fb76f538beb9f6d5d3aac81c678a6`. Protected recovery branch remains read-only at `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`; `main` is untouched.
- Added the Settings → Diagnostics manual ZIP workflow: Review Diagnostics, Save Diagnostic ZIP, Send Diagnostic ZIP with explicit confirmation, upload status and links, and Clear Diagnostics with confirmation. Existing automatic JSON crash-report route and client are unchanged.
- Added ZIP creation with `trailer-player.log`, `account-session.log`, `startup.log`, `home-layout.log`, `device-info.txt`, and `summary.txt`; archives are bounded to 8 MiB and apply client-side redaction. Added a separate HTTPS upload client and `DIAGNOSTIC_ZIP_URL` BuildConfig setting defaulting to the deployed crash reporter's `/crash-report-zip` path.
- Backend ZIP endpoint is in CrashReporter `dd0647cab0788bf9dcdf134486a43a25c141b899`; Crash Reporter Tests run #5 passed. The private archive repository `Vijaye82/EinthusanTV-Diagnostics` exists.
- Android Actions run #1679 for exact HEAD `dcdb65e` is pending; no APK build success is claimed yet. Earlier intermediate runs #1674–#1678 are also pending. Render deployment of the ZIP endpoint and an end-to-end upload have not been verified from this session. No physical TV test has been performed.
- Next: wait for run #1679, fix any compile/guard failures, confirm Render is running the ZIP-enabled server commit, then perform one consented end-to-end upload and inspect the private archive. Do not mark the roadmap item complete before that test.
- Existing automatic crash reporting, normal playback, updater, catalogue behaviour, `main`, and the recovery branch remain unchanged.

---

## Live checkpoint — 19 December 2026 (Movie Details trailer safeguarded)

- Active branch: `feature/live-artwork-service`; current source/documentation work remains isolated from `main`. Protected recovery branch `backup/nearly-working-app-2026-12-12` remains read-only at `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`.
- Fire TV Stick 4K Max: user physically confirmed that both compact and Large Trailer video render after removing ancestor `.clip(detailPanelShape)` from the details-panel container. The rounded clipping remains on decorative artwork/gradient layers only. This was the device-specific video rendering fix.
- Large Trailer presentation: user confirmed the centred inset 16:9 sizing and cinematic black expanded panel. Compact mode restores the normal artwork/gradient. The embedded YouTube AndroidView remains untransformed; do not add ancestor clipping or graphicsLayer transforms around it.
- Top navigation: the `All` language filter now appears once; named languages retain English and native labels.
- Movie Details focus policy: Large Trailer is requested when a trailer becomes available; after trailer end/failure or no trailer, focus moves to the first available quality Play button. CI source guard protects this policy; explicit remote-control verification remains pending.
- Regression protection added: `tools/guards/check_movie_details_trailer_guard.py`, wired into `.github/workflows/android-tv-apk.yml`. It checks the Fire TV-safe no-ancestor-clip/no-graphicsLayer rule, expanded black background and centred 16:9 inset, compact preview sizing, single All label and focus lifecycle. Source guard commit `41b31e5`; workflow wiring commit `65ea6a9`; roadmap record commit `ee6774a`.
- Most recent app presentation commit: `c223807c83ff363e51a143a392074c36957589ab`. Latest CI known before safeguard wiring: run #1535 passed for that commit. The new guard has not yet been confirmed by a workflow run for the current branch head; verify Actions before distributing another APK.
- Physical verification confirmed: trailer video rendering and expanded visual layout on Fire TV Stick 4K Max. Still pending: remote focus on initial Large Trailer, focus transfer to best available quality after trailer ends, compact/expanded/back transitions after the new guard, and other device coverage.
- CI success proves source guards and APK packaging only; it does not replace physical TV checks.
- Continue only with the next user-approved task. Do not modify or merge `main` without explicit permission. Do not modify the protected recovery branch.

_Last documentation update: 19 December 2026._

---

# EinthusanTV — Current Project Status

## Live checkpoint — 18 December 2026 (My List identity fix)

- Reported issue: films saved from the Alphabet browse cards did not appear on My List.
- Root cause confirmed in code: browse cards pass `movie.id` into the saved set, but My List filtered `catalogueMovies` by `movie.title`. The preferences persistence itself stores the set correctly.
- Fix in `MainActivity.kt`: My List now checks stable movie IDs and also accepts legacy title keys so older saved entries remain visible. Movie Details save/unsave now toggles the same stable movie ID used by browse cards.
- Source commit: `786bc831250c20603d6e72de734ee635adfaa634`.
- Android CI and physical TV verification are pending. Test: save a film from Alphabet, navigate to My List, confirm it appears; leave/reopen the app and confirm persistence; unsave it and confirm it disappears. Also verify an existing title-keyed legacy saved item remains visible.


## Live checkpoint — 18 December 2026 (Director/Composer and trailer follow-up)

- Active branch: `feature/live-artwork-service`; work remains isolated from `main` and the protected recovery branch.
- Director/Composer landing preview lookup now batches all visible people into one indexed SQLite audit query per language instead of issuing one query per person. It keeps official Einthusan browse ordering and only publishes the complete preview list after the local query finishes. Selecting a person still uses the official website filmography URL. This does not remove the current website browse-options dependency for obtaining the people list.
- Trailer iframe is scaled to 94% inside its existing black player surface to add a small safety margin for bottom-edge subtitles. This is a visual adjustment only; the YouTube player instance and playback callbacks are unchanged.
- Source commits: `48b4f7719a77eae31a27213e43bd3defa8484d02` (batched DB query), `3c095a4cb37bf2fd2003c368c4847043cf34dab0` (store API), `fbbaaa1ca005e270cda74f4648814512af4a4585` (landing effect), `8fdd0676ab2f0b641e940df0933ee5fdace59996` (trailer inset).
- Android TV workflow runs #1509–#1512 were queued/in progress at the time of this checkpoint; no pass is claimed yet. Verify the exact latest source SHA and APK artifact after the workflow completes.
- Physical Fire TV / Google TV checks are still required to confirm Director/Composer landing speed, focus navigation, and subtitle visibility. Do not mark these TV behaviours complete from CI alone.


_Last documentation update: 18 December 2026._

## Live checkpoint — 18 December 2026

- Active development branch: `feature/live-artwork-service`.
- Current branch HEAD at handover: `d1eb2fd5e3df7f748df97d8fa9c836930d1f34a3`.
- Movie Details Large Trailer: the existing single YouTube player remains composed in the details panel while its layout changes between the compact preview and expanded panel. The expanded view leaves the top app banner outside the player area. A TV focus target handles remote Back and restores focus to the Large Trailer action; trailer end/error returns to the normal detail layout. No second player is created, preserving playback position in principle; this requires physical device verification.
- Android TV CI: runs #1470 and #1471 passed before this feature. Runs #1472/#1473 were triggered by intermediate implementation commits; latest code commit #d1eb2fd still requires a fresh build result. CI proves compilation/package only, not continuous playback or remote Back behaviour.
- Physical Fire TV / Google TV verification for Large Trailer: pending.
- Do not modify or merge into `main` without explicit permission. Protected recovery branch `backup/nearly-working-app-2026-12-12` remains read-only at `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`.


_Last documentation update: 17 December 2026._

## Live checkpoint — 17 December 2026

- Active development branch: `feature/live-artwork-service`.
- Current branch HEAD: documentation-only follow-up commits record the Movie Details long-title layout fix; latest Android source commit is `7a9c856448d5c4195a438b2509416ea702d41f79` ("Prevent long movie titles clipping detail badges").
- Latest Android TV APK workflow: [run #1398](https://github.com/Vijaye82/EinthusanTV/actions/runs/50171790411), built from the exact branch HEAD `5f565f05287630bef16fb39e3e6006af2711b40e`. All five regression safeguards (Alphabet, Cast, Rating, Popularity and Year), universal APK build, artifact upload and preview-release steps passed.
- APK artifact: `EinthusanTV-universal-apk`, artifact ID `17169129187`, 28,319,370 bytes; expires 16 January 2027. SHA-256: `4a0c48b31d46fb067818b05af2e91fcc64819803f49e5c10a5e7e9c396cc30c1`.
- CI recovery: runs #1380–#1397 exposed stale source-regression expectations after Composer paging was isolated and the Director poster frame returned to the standard portrait ratio. Updated the Alphabet guard to explicitly protect Composer's copied query, aligned Cast and Popularity guards with the intended poster ratios, and extended the Rating focus guard to include Composer's shared pagination target. All five guards and APK packaging passed in #1398.
- Movie Details long-title layout fix: the header now grows to its measured title/metadata/badge content height instead of clipping within a fixed 180dp band; trailer height remains 180dp. This applies equally to dubbed and original listings. Source commit `7a9c856`. No Actions run/status was returned for this commit; APK build and physical TV verification remain pending.
- CI success confirms build/package creation only. Physical Fire TV / Google TV testing, live sign-in and playback verification remain outstanding unless separately confirmed by the user.
- The previous documented Popularity guard failure is resolved. The Director landing and bounded Year viewport changes are now included in a successful build.
- CI success confirms build/package creation only. Physical Fire TV / Google TV testing, live sign-in and playback verification remain outstanding unless separately confirmed by the user.
- Catalogue audit runs #15 and #16 have now been inspected. Run #15 completed the full website scan (16,732 listings; 2,886 pages succeeded; zero failed pages, count mismatches or truncations) and its comparison accepted the candidate snapshot (+24 listings), but both Git publication pushes were rejected because the feature branch advanced during the long-running audit. Run #16 subsequently completed successfully, including snapshot publication and persistent run-log publication. The workflow already serializes audit runs with a non-cancelling concurrency group; the #15 failure was an external branch-update race, not overlapping audit jobs. Fixed both publication paths in `.github/workflows/einthusan-catalogue-audit.yml` to fetch/rebase onto the latest branch and retry a non-fast-forward push up to five times. Workflow fix commit: `86faf24b0d31defdf64748bc3828990631dc9a3a`. A fresh audit run will verify the fix.
- No Android application code was changed as part of the 17 December documentation/roadmap handover updates.
- **Master roadmap:** [ROADMAP.md](ROADMAP.md) — read this on every new session alongside this status file and `PROJECT_REFERENCE.md`. It is the authoritative feature-by-feature development checklist and priority/order record. Do not rely on this status file or the reference alone to choose the next feature.
- [PROJECT_REFERENCE.md](PROJECT_REFERENCE.md) contains the durable architecture, product principles and engineering guardrails. This file records the live build/status checkpoint and implementation history.
- Continue only with the next task agreed with the user. Keep work on `feature/live-artwork-service`; do not modify or merge into `main` without explicit permission.
- Protected recovery branch `backup/nearly-working-app-2026-12-12` remains read-only at `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`.

## Composer browse link compatibility — 18 December 2026

- Follow-up after the TV still showed an empty Composer shelf: current Einthusan browse HTML exposes composer credits under the role label `Music Director`, not consistently `Composer`. Parser now accepts official `find=Cast` links with either `role=Music Director` or `role=Composer`, and only accepts blank-role links when they occur inside the Top Composers section. This collects official linked IDs/URLs from the browse page's music-director credits without fabricating names. Source commit `ff3b99563b1ac2fab1dc8e9f38b143fab9c87821`; CI/device validation pending.

- The live Tamil Einthusan browse page exposes Top Composers person links as `find=Cast&id=…&role=` with an empty role parameter. The previous parser accepted only `role=Composer`, so it discarded the current official Composer list. It now accepts blank-role links only when they are inside the Top Composers section; older explicit `role=Composer` links remain supported by the fallback. Source commit `d87287f35cf6fae6adc71628e0bffd2cdef907b3`. Android CI and physical TV validation pending.

## Catalogue Health per-language change breakdown — 18 December 2026

- Extended the audit publisher comparison to calculate new and removed listings plus core-listing and metadata-changed records independently for each language, using the stable `(language, movie_id)` key. The existing global counters remain unchanged.
- Extended the comparison markdown report with the same per-language change columns.
- Catalogue Health now presents each language's current listing count and net change; selecting a language row expands its new, removed, core-change and metadata-change counts. Missing comparison baselines display as unavailable (`—`), not zero.
- Source commits: `abaf1d69f778a49f22c0e11f19751344b60a8823` (publisher), `61328e537f9607685660df7f1f94e515e37dae29` (TV UI). CI and the next audit comparison are pending; TV layout/D-pad validation remains required.

## Shared local previews — 18 December 2026

- Added a shared SQLite-backed local preview path for Director, Composer and text Search. The importer now retains official professional role labels (rather than dropping everything except Lead/Supporting); the store exposes exact role lookup and bounded local title-substring lookup.
- Director and Composer landing grids can show a local one-film-per-person preview when the installed snapshot contains a matching official credit. Text Search can show local title matches while the website-backed request is in flight. These are provisional previews only: selecting a person and the final live Einthusan search retain their existing official website query, IDs, order and pagination.
- No automatic catalogue download was added to app startup. The schema migration invalidates the old local import metadata; the next explicit catalogue refresh must re-import the currently accepted snapshot before Director/Composer role previews can appear. Until then, the existing live paths remain available.
- Source commits: `e9bb62f14b2856f551e6c766fd7ae3a8f7af0647`, `9f6a18383d68ae6a9326ec67866147a2b0810f49`, `24993e7db26f1c54dc49199fe24b86387309acc8`.
- Android Actions #1435–#1437 are pending. The Director/Composer browse-name lists still load from Einthusan live, so this does not remove that initial browse-page network wait. Verify role-label coverage, local snapshot refresh, APK installation and D-pad navigation on device before marking the roadmap items complete.

## Director landing poster sizing fix — 17 December 2026

- Reviewed the supplied TV video. The mismatch is limited to the unselected Director landing state, while a selected director's result posters already use the correct frame.
- Removed the special short `0.78f` landing-only frame override. Director landing posters now use the same standard 2:3 portrait frame as selected-director results; the existing `ContentScale.Fit` behaviour remains, so artwork is not cropped or stretched.
- This does not change the selected Director layout, poster grid, or Composer shelf. Composer already uses the standard 2:3 frame for its unselected movie set.
- Android source fix: `a9da018`. The first build attempt exposed an overly broad Composer pagination edit that tripped the protected Alphabet regression guard; corrected Composer paging by applying its page number to a separate copied `CatalogQuery`, leaving the guard-protected Alphabet `resultPage` expression byte-for-byte unchanged (source commit `ed7e153`).

## Composer discovery page — 17 December 2026

- Composer is being implemented as an isolated copy of the working Director discovery page. The Director UI, data state, focus requesters, selection behaviour and pagination logic remain untouched.
- Composer reuses the Director shelf's exact visual structure (100 dp title column, 68 dp row, portrait cards, focus ring, spacing and remote focus pattern) through a separately named `ComposerDiscoveryShelf`.
- Added `composers` to `EinthusanBrowseData`; browse-page parsing now reads the Top Composers section and official `find=Cast&id=…&role=Composer` filmography hrefs, with a cache-key bump to v5 so stale cache entries cannot mask the new field.
- Composer selection opens the official composer filmography query; results use the existing website-backed search/paging path and independent composer focus targets. The poster grid and pagination use the same presentation as Director.
- Source commits: `e2a1c21` (model), `4a049c0` (official composer link parsing), `33b9caf` and `9941275` (isolated UI/focus and cloned shelf).
- APK workflow #1381 was pending at the time of this note: [run #1381](https://github.com/Vijaye82/EinthusanTV/actions/runs/50134423602). Device verification remains outstanding.
- Explicit guardrail: do not modify Director while refining Composer; only adjust the new Composer implementation unless a separate approval is given.

## Search page layout refinement — 17 December 2026

- User supplied Fire TV screenshots comparing the website-backed Search page with the working Alphabet page and approved matching the compact Alphabet header arrangement.
- Updated only the Search page presentation in `MainActivity.kt`: a narrow left title/description column, a search field aligned to its right, a drawn magnifying-glass leading icon, and the placeholder text “Movie name” (removed the separate floating label).
- Search now uses the same full-height results viewport and compact vertical spacing as Alphabet. The existing five-column poster grid, search query/debounce/repository path, result order, card content, and focus restoration logic are unchanged.
- Source commit: `3c9e13a83bea6d5337352d4f24bf9f32a3dc6cde`.
- Android TV APK workflow #1376 was queued against this exact source commit at the time of the update: [run #1376](https://github.com/Vijaye82/EinthusanTV/actions/runs/50133192635). Build and regression safeguards must pass before device testing; the user must verify the final layout on TV.
- No changes to Alphabet behaviour were made.

## Featured Home hero Dubbed badge refinement — 18 December 2026

- Removed the standalone Dubbed image badge from `FeaturedHero`; retained the `DUBBED` text in the language/year metadata row as requested. Other badge placements (movie cards and Movie Details) are unchanged.
- Source commit: `816633ea4ece279ce3437c08e78d26076315db36`. No Actions run was associated with this source commit at the time checked; APK and physical TV verification remain pending.

## Year page scrolling refinement — 18 December 2026

- The active Movies discovery page no longer receives the outer vertical scroll container when a discovery mode is selected. The Year results grid now fills the available viewport with `weight(1f)` rather than a separate fixed-height scroll area. This removes the competing vertical scroll owners while retaining the five-column grid, year filters, and existing focus links.
- Source commit: `93744d32954a3907e08bd1355ae4441029742bb1`. No Actions run was returned for this commit; Android build and physical TV verification remain pending.

## Director landing poster presentation — 18 December 2026

- Added Director mode to the full-height results viewport and compact discovery spacing. The initial five-column grid now has the same bounded layout as filtered results; poster aspect ratio and focus/pagination wiring remain unchanged.
- Badge metadata note: `SearchMovieTile` only renders quality/Dubbed/CC badges when the underlying `CatalogMovie` has the corresponding fields. Initial Director landing records can have these fields empty/defaulted, unlike website-filtered results. This layout-only change does not invent badge metadata; a metadata-source/enrichment fix remains separate.
- Source commit: `3fa81b8b5fbcf78d73ce3be96119847ad14fd83f`. Build and physical TV verification pending.

## Search-by-text landing poster badges — 18 December 2026

- Blank-query Search catalogue results now pass through the existing browse-index enrichment and then the existing identity-keyed Einthusan Search-results marker enrichment. This supplies authoritative `qualityLabel`, `isDubbed`, and `hasSubtitles` fields to landing cards when an exact title/year/language result is found; unmatched entries retain browse-index metadata. No badges are fabricated.
- Source commit: `a8e002f20f88852dec67cf8d63b7d86a560c106c`. No Actions run was returned for this commit; APK build and physical TV verification remain pending.

## Roadmap and session-start reading order

Every new development chat/session must read these three files before proposing or starting implementation:

1. [ROADMAP.md](ROADMAP.md) — **master development roadmap**: phases, feature checklists, intended sequencing and working notes. Treat it as the source of truth for what work is planned and what remains to be done. Update its checkboxes and notes as tasks are completed or priorities change.
2. [PROJECT_STATUS.md](PROJECT_STATUS.md) — current branch/commit, latest verified Actions build, current blockers and dated implementation/build history.
3. [PROJECT_REFERENCE.md](PROJECT_REFERENCE.md) — app architecture, product principles, feature tracker, technical decisions and safety/branch guardrails.

Do not skip `ROADMAP.md` or infer the next task from old handover notes. Reconcile roadmap checkboxes against current source, CI and actual device testing; never mark a feature complete based on CI alone where TV verification is required.

## Start here
- **Master development roadmap:** [ROADMAP.md](ROADMAP.md) — mandatory reading; use it to select and track the next agreed development task.
- **Persistent project reference:** [PROJECT_REFERENCE.md](PROJECT_REFERENCE.md) — app blueprint, architecture, feature tracker, technical decisions and engineering guardrails.
- **This file:** concise live checkpoint followed by dated implementation history. Check current Actions rather than treating old dated build notes as current.
- **Catalogue pipeline details:** [CATALOGUE_SNAPSHOT_HANDOVER.md](CATALOGUE_SNAPSHOT_HANDOVER.md) and [catalogue/README.md](catalogue/README.md).
- **Recovery instructions:** [WORKING_APP_BACKUP_HANDOVER.md](WORKING_APP_BACKUP_HANDOVER.md).

## Year page first-card publication correction — 15 December 2026

- User supplied a TV video showing Year page pagination (1/9) and a persistent Loading indicator, but no movie cards.
- Re-inspected the live branch code. The parsed first page was only published from inside `fetchBatch`; that batch can be empty for a one-website-page first window (notably when multiple languages are selected), so the UI could retain page-count metadata while waiting on later requests.
- Moved the Year/Decade raw page-one publication outside `fetchBatch`, immediately after page-one parsing/cache persistence and before any additional website-page fetches. Later successful pages continue to publish progressively; the existing 30-title window, ordering and enrichment flow are retained.
- Updated the Cast safeguard to explicitly protect the shared compact poster ratio for both Cast and Popularity. Run #1288 had failed this guard because the Popularity compact ratio extended the original invariant; the safeguard now reflects the intentional shared behaviour.
- The correction is build-verified by successful Android TV APK run #1290. Physical device verification remains outstanding; this is not yet a confirmed fix on TV.
- `main` and the protected recovery branch remain untouched.

## Cast search regression protection — 15 December 2026

- User confirmed the Cast discovery/search page is now fixed and requested the same ongoing protection as Alphabet.
- Added `tools/guards/check_cast_search_guard.py`, a fail-closed source regression check covering Actors/Actresses switching, person selection and Einthusan browse URL, compact portrait shelf sizing, two-line actor names, full-fit Cast posters, five-column results and D-pad pagination.
- Added the Cast guard as a required step in `.github/workflows/android-tv-apk.yml`, immediately alongside the existing Alphabet guard. Both checks run before Android compilation on every APK workflow build.
- This guard intentionally protects the currently verified behaviour without forbidding unrelated future Cast improvements; if a protected invariant is deliberately changed, the guard must be reviewed and updated in the same change.
- The Cast guard has since passed in Android TV APK run #1291 (step: Protect verified Cast search behaviour).
- Changes are confined to `feature/live-artwork-service`; `main` and the protected recovery branch remain untouched.

## Rating metadata layout build failure — 15 December 2026

- User reported runs #1279 and #1281 failed. Inspected Actions records and #1281 build log.
- #1279 has no jobs attached to the run record; it was triggered by the first Cast-guard workflow edit, which contained literal escaped newline sequences. The workflow formatting was corrected in the subsequent commit.
- #1281 reached Kotlin compilation but failed in `MainActivity.kt:3301`: the new `ratingBesideLanguage` argument was missing a comma after the preceding `downFocusRequester` argument. The compiler consequently reported unresolved reference/syntax errors.
- Fixed the comma in commit `c26cae1e35563af4b781eb17782ef6dd0949f87d`. The current branch head is this corrected source commit. Run #1281 used the preceding commit `9b6af7d`, so it does not test the correction.
- The Rating-only UI change remains scoped to the Rating search tile: language display capitalization and star rating beside year/language. Alphabet and Cast guards passed in #1281 before Kotlin compilation.
- A fresh build against `c26cae1` is required before distributing an APK. Do not use artifacts from #1279 or #1281.
- Keep `main` and the protected recovery branch untouched.

## Rating filter colour refinement — 15 December 2026

- User approved changing only the six Rating filter controls to a grey/white palette to match the rest of the TV interface.
- Updated `RatingFilterDropdown` in `MainActivity.kt`: neutral raised-grey control background, grey inactive outline, white focused outline, charcoal dropdown menu, grey menu border, and white option text.
- No filter layout, sizing, ordering, focus navigation, filtering behaviour, movie cards, or other search pages were intentionally changed.
- Source commit: `e93f8a63563efa5bf67c708237a60ac1c2b79d25`.
- Superseded by successful APK workflow #1332 (source lineage includes this change); physical TV verification remains outstanding.

## Popularity results viewport and filter text alignment — 15 December 2026

- User's TV photo showed Popularity result cards retaining a previous vertical scroll offset: the first row was partially scrolled above the viewport, leaving card metadata visible above the next row's posters. The root cause was the shared Popularity grid-state key not including the selected Popularity type/date period, so changing those filters reused the previous scroll position.
- Updated the grid-state key to include `popularityType` and `popularityPeriod` when Popularity is selected. A filter change now gets a fresh results grid at item zero; the poster frame remains the standard full 2:3 portrait frame with fit artwork (no poster shrinking/cropping).
- Updated the Views/Comments/Rates button labels and date-period chip labels to fill the button width and use centered text alignment; parent controls already vertically center their content.
- Change is isolated to Popularity result scroll state and Popularity filter label alignment. No changes to filter ordering/data, pagination, poster aspect ratio, or Alphabet/Cast behaviour.
- Source commit: `4cf96fdfdeac3c201f9bf229ce7a2895005b8917`. Included in successful APK workflow #1332; physical TV verification remains outstanding.

## Popularity fix compile correction — 15 December 2026

- Build #1283 failed in `RatingFilterDropdown` because the previous grey-border palette edit accidentally inserted `.if` in a Kotlin conditional expression. The Alphabet and Cast guards both passed; compilation then failed at `MainActivity.kt:192`.
- Corrected the expression to `if (focused) Color.White else Color(0xFF777777)` in commit `0578813d0b0d782d6de496fc54753f45bb962593`.
- The Popularity grid scroll-key and centred-label changes are in the same source lineage. Run #1284 was already queued against the immediately preceding commit and cannot verify this syntax correction. Await the fresh workflow run against `0578813`.
- Do not distribute APKs from #1283 or #1284.

## Latest CC subtitle artwork replacement — 15 December 2026

- User resent the intended new CC subtitle artwork in this conversation. Replaced the existing `app/src/main/res/drawable-nodpi/badge_subtitle.webp` binary asset with that exact supplied artwork.
- Preserved transparency, trimmed only transparent outer margins, and optimized the badge asset to 360 × 124 pixels for its small in-app display. The existing `SubtitleBadge` implementation and all call sites remain unchanged.
- Source asset replacement commit: `9edade318818be5dc5f1b8976000ed01252c7344`.
- Included in successful APK workflow #1332; physical TV verification remains outstanding.
- `main` and the protected recovery branch remain untouched.

## Start here
- **Persistent project reference:** [PROJECT_REFERENCE.md](PROJECT_REFERENCE.md) — app blueprint, architecture, feature tracker, technical decisions and engineering guardrails.
- **This file:** concise current checkpoint followed by dated implementation history. Do not treat old dated build notes as current without checking GitHub Actions.
- **Catalogue pipeline details:** [CATALOGUE_SNAPSHOT_HANDOVER.md](CATALOGUE_SNAPSHOT_HANDOVER.md) and [catalogue/README.md](catalogue/README.md).
- **Recovery instructions:** [WORKING_APP_BACKUP_HANDOVER.md](WORKING_APP_BACKUP_HANDOVER.md).

## CI failure investigation — 15 December 2026

- User flagged that Android APK workflow runs from #1268 onward were failing. Inspected GitHub Actions run/job records and decoded job logs for #1268, #1269, #1273, #1274 and #1275.
- Primary repeated Kotlin compile error in #1268, #1269 and #1273–#1275: `EinthusanAccountRepository.kt:666:9 Unresolved reference 'Log'`. The account parser's `onFailure` diagnostic called `Log.w` but the file imported `android.util.Base64` and not `android.util.Log`.
- Added the missing `import android.util.Log` in commit `d43861fcb2ce0b0158b657e8f44dc90f8ed78442` on `feature/live-artwork-service`. This is the direct compile fix for the repeated failure.
- #1271 and #1272 failed earlier at the new Alphabet regression-guard step; the guard was corrected, and it passed in #1273, #1274, #1275 and the then-running #1276.
- #1276 was still running against pre-import commit `caaa674` at the last check, so it cannot verify the import fix. A subsequent build for `d43861f` must pass before distributing any APK.
- No APK should be taken from failed runs #1268–#1275. The last confirmed successful source build before this failure streak remains #1267 (`a0d07bf`).
- Keep work on `feature/live-artwork-service`; `main` and protected recovery branch remain untouched.

## Rating filter layout correction — 15 December 2026

- User reported six Rating filters occupying two rows, dropdown menus with poor contrast, and insufficient vertical room for the poster grid.
- Replaced the two-row, three-column filter layout with one compact horizontal row containing the Rating label and all six category dropdowns (Action, Comedy, Romance, Storyline, Performance, Atleast). The row is 42dp high, freeing vertical room for results.
- Improved dropdown field contrast with a blue surface and menu contrast with an opaque dark navy background, blue outline, and bold white option labels.
- Filter values, default thresholds, selection callbacks, rating membership/sorting and pagination logic were not changed.
- Changes are isolated to Rating presentation and `RatingFilterDropdown`. Alphabet regression guard remains enabled. CI and TV verification pending.

## Popularity filter layout correction — 15 December 2026

- User reported Popularity poster cards clipped at the bottom because the three-row sub-filter area consumes too much vertical space, and requested all three date-filter rows scroll horizontally together.
- Reduced the Popularity filter header from 74dp to 60dp, tightened the Views/Comments/Rates selector, and reduced date-chip height/padding/font size to reclaim vertical room for movie posters.
- Replaced three independent horizontal scroll states with one shared horizontal scroll container around all three period rows. Changing Views/Comments/Rates resets the shared scroll position to the start.
- Changes are isolated to the Popularity presentation and `PopularityPeriodChip`; no search repository, result ordering, pagination, or Alphabet/Year/Cast logic changed.
- CI and physical-TV verification pending.

## Cast search layout correction — 15 December 2026

- User reported Cast movie posters appearing cut off and actor names clipped in the horizontal portrait strip.
- Updated only the Cast presentation in `MainActivity.kt`: the Cast portrait shelf is 72dp high; portrait images are smaller (30×34dp) while each person's label has a wider 66dp slot and two-line text space. The Cast header row was increased to 74dp to accommodate it.
- Added a Cast-only shallower poster frame to `SearchMovieTile` (0.78 width/height ratio) while explicitly retaining `ContentScale.Fit`, so the complete poster artwork is fitted inside the frame rather than cropped. Non-Cast tiles retain their existing 2:3 frame and layout.
- Alphabet-specific UI, search request construction, repository routes, caching, sorting and pagination were not edited. The mandatory Alphabet regression guard remains in the APK workflow.
- CI and physical-TV verification are pending for this Cast-only layout adjustment. Check the build before distributing; then verify poster edges and actor labels on the user's TV.

## Alphabet search protection — 15 December 2026

- User confirmed the Alphabet browse page is now working and explicitly asked that it not be broken by future work.
- Added `tools/guards/check_alphabet_search_guard.py`, a fail-closed source-contract regression check for the Alphabet UI wiring, letter and # routing, title-ascending ordering, dedicated pagination state, cache-key isolation, request forwarding, established page sizing, and separation from Home shelf filtering.
- Added the guard as a mandatory step immediately after checkout in `.github/workflows/android-tv-apk.yml`. Every Android APK build on the active feature branch (and main) now stops before compilation if a protected Alphabet contract disappears or is changed without an intentional guard review.
- This is a CI regression barrier, not a claim that no code can ever change: any deliberate Alphabet feature change must update the guard in the same reviewed change and be verified on a TV. Avoid editing Alphabet-specific logic while working on unrelated Year, Rating, Cast, Popularity, account, playback or artwork tasks.
- No Alphabet UI or repository behaviour was changed to add this safeguard; only the guard script, build workflow and this handover were changed.

## Rating search regression protection — 15 December 2026

- User confirmed the Rating search page is complete and requested the same CI safeguard as Alphabet and Cast.
- Added `tools/guards/check_rating_search_guard.py`, a fail-closed source-contract check covering all six filters/defaults, inclusive thresholds and overall-rating `Atleast` semantics, stable result ordering, compact single-row grey filters and dropdown palette, 30-item local pagination, rating beside language, language capitalization, and D-pad focus to pagination.
- Added the Rating guard as a mandatory pre-compilation step in `.github/workflows/android-tv-apk.yml`. Alphabet, Cast and Rating checks now run before the Android build.
- This protects completed behaviour against accidental source regressions. Intentional Rating changes require reviewing/updating the guard and TV verification. It does not replace device testing.
- Awaiting CI to prove the three guards pass. No Rating UI or search behaviour was changed by adding this protection.
- Changes are confined to `feature/live-artwork-service`; `main` and the protected recovery branch remain untouched.

## Popularity page follow-up — poster sizing and pagination focus — 15 December 2026

- User reviewed the Popularity page on TV and supplied a video showing that posters were still too tall for the scrolling viewport, D-pad navigation did not land on pagination from the final row, and filter labels needed clearer two-axis centering.
- Updated only the shared search tile call used by Popularity to opt into a shorter 0.78 width/height poster frame; other search pages retain their existing poster proportions.
- Added a dedicated Popularity pagination FocusRequester. Every tile in the final visible Popularity row now sends Down directly to the Previous button; the button is wired to that requester.
- Made the period-chip label's centered alignment explicit and set a controlled line height. Existing Popularity period row grouping, filter values/order, URL routing and grid-state key are preserved.
- Source change is on `feature/live-artwork-service`; the existing Alphabet, Cast and Rating CI guards remain in place. Awaiting CI and TV verification; this is not yet marked fixed.
- `main` and the protected recovery branch remain untouched.

## Current working checkpoint

- Repository: https://github.com/Vijaye82/EinthusanTV
- Active development branch: `feature/live-artwork-service`; latest Android source commit is `64967be24210f2a00d880c45cb5a4f2f60f9dbfc`. Later handover reconciliation commits changed documentation only.
- Latest successful APK workflow: #1332 at `1776c7dbd37b74601a067aaf8eee6a8b0a5b7d44`; see the live checkpoint above. This artifact predates current HEAD.
- Current HEAD build #1335 failed before compilation because the Popularity guard still expects the prior compact-poster condition. The Cast guard was updated for Director landing, but the Popularity guard was not. The new Director poster sizing and bounded Year viewport have no successful build yet.
- Latest three commits since #1332: Director landing compact poster option, bounded Year grid viewport, and Cast guard update. No other files changed in that three-commit range beyond `MainActivity.kt` and `tools/guards/check_cast_search_guard.py`.
- Earlier Rating filter colour, Popularity viewport/text alignment and CC subtitle artwork work are covered by #1332's successful build. The earlier Year first-card publication correction was build-verified by #1290; its physical-device result remains unverified.
- No physical TV testing, live sign-in, or playback validation is asserted here.
- Immediate next engineering action, subject to user agreement: reconcile the Popularity poster regression guard with the intentional Director-landing-only compact poster option, then verify a fresh APK workflow against the resulting branch HEAD. Do not change the guard merely to silence CI; preserve the existing Cast and Popularity layout invariants.
- Account session recovery/device migration remains deferred. The isolated catalogue snapshot remains unintegrated into production app data flows.

## Branch and recovery rules — mandatory

- Develop only on `feature/live-artwork-service` unless the user explicitly directs otherwise.
- Never switch to, modify or merge into `main` without explicit user permission.
- Keep `backup/nearly-working-app-2026-12-12` read-only; never delete, rewrite, force-push or develop on it.
- Recovery snapshot commit: `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`.
- Recovery branch URL: https://github.com/Vijaye82/EinthusanTV/tree/backup/nearly-working-app-2026-12-12
- If rollback is needed, inspect the backup and create a fresh working branch from it. Do not overwrite the active branch unless the user explicitly chooses rollback.
- Keep the independent catalogue audit/benchmark separate from production app behaviour unless explicitly approved.
- Never claim device testing based solely on CI success.

## Development history

The dated implementation notes below are retained as historical context. Their build statuses, pending states and "latest" descriptions are time-bound; always verify against the current branch and Actions before acting.

## Year/Decade progressive loading — 15 December 2026

- User-reported issue: Year results showed pagination (for example, page 1 / 9) but no movie cards. Intended window is 60 titles: first 30 from five Einthusan result pages, followed by the next 30 from another five pages.
- Inspection found Year's partial-publish path called `enrichWebsiteBatch()` before each visible update. That enrichment can perform individual watch-page metadata and artwork-service requests, delaying cards even after results HTML has been parsed.
- Commit `5be9bb1b21218addda3b011c23494a89c0103f4f` changes only `app/src/main/java/tv/einthusan/app/catalog/CatalogRepository.kt`: Year/Decade publishes parsed cards without detail/artwork enrichment, fetches the next 30, then enriches the first visible batch. Existing page sizing, filter URLs, sort/order and ID mapping are unchanged by this patch.
- Android Actions run #1258 targets this commit and was in progress at last inspection. Run #1257 is a successful build of the preceding source and does not contain this fix.
- No physical-device verification has yet been performed for this change. After a successful build, ask the user to retry the previously blank Year page and report whether the first 30 cards appear before artwork enrichment finishes.

## Rating discovery — 14 December 2026 (implementation and CI verification in progress)

- User requested a separate Rating search experience based on the existing Alphabet grid/page layout; Alphabet itself must remain unchanged.
- Added language-scoped audit-record access through `CatalogueDatabase` and `GitHubCatalogueStore`. Rating mode now loads records from the approved `catalogue/current/catalogue.json` snapshot via the existing verified local index rather than using website-paged results for membership.
- Added six dropdown filters: Action, Comedy, Romance, Storyline, Performance and Atleast. The five category filters default to 4+ stars; Atleast defaults to ANY. A selection applies immediately without a Continue button. The current source applies Atleast as a threshold on the overall `movie.rating` field; the five named category filters use their matching category scores. Verify that this matches the live Einthusan page before finalising.
- Rating results use the same five-column movie grid/tile presentation as Alphabet and local 30-title pagination. Filter changes reset to the first page. Rating filter initial focus and pagination focus have been wired for TV remote use.
- Alphabet filter and result logic were not intentionally changed; shared grid conditionals only add Rating-specific behaviour.
- Code commits: `204a8c670a5caf8687bebe4def75efb34ce01c5f` (audit DB language query), `f1f6e7073a8f9399ef32498f47a3b8082c62cadc` (Rating filters and audit integration), `282a80354fc065e78bed7f66d7d1ac7376585a2b` (heading and URL parsing correction), `48ee5d2d26791a84770f20d796fc27785d48a5f8` (remote focus and pagination), and `d1d45d19b3ed3f77c68a03531b40c6a0b1ffa4cf` (store API forwarding).
- Android Actions runs #1222–#1226 are queued/in progress; #1226 targets current branch tip `d1d45d19b3ed3f77c68a03531b40c6a0b1ffa4cf`. No successful build of this implementation has yet been verified.
- No physical Fire TV / Google TV testing has been performed for this change. Keep the approved snapshot integration isolated to Rating only; other screens and catalogue flows remain unchanged.
# Catalogue snapshot pipeline — 12 December 2026

- Implemented a separate GitHub snapshot publisher: `tools/einthusan_catalogue_audit/publish_snapshot.py`.
- Snapshot space: `catalogue/current/` and `catalogue/history/YYYY-MM-DD/`; rules and data scope are documented in `catalogue/README.md`.
- First valid scan becomes the baseline if no current snapshot exists. Increases/no change and decreases up to 1% are accepted; a decline greater than 1% is rejected and the previous accepted snapshot is retained. Page failures and truncated scans reject publication; per-filter count discrepancies remain warnings.
- The audit now extracts additional fields directly from each official results-page card: dubbed label, visible quality indicator, subtitle marker, synopsis, listed professionals/roles, release timestamp, rating/comment counts, category ratings, Wiki and trailer links. Absent labels are recorded as not marked, not as proof a feature is absent; actual stream quality is not inferred. The enriched catalogue keeps JSON schema version 1 for compatibility and adds fields without changing app consumers. Snapshot comparison reports per-language deltas, added/removed listings and changed core/metadata records.
- Android now downloads, validates, atomically caches and parses the approved JSON asynchronously into `EinthusanTvApplication.approvedCatalogueSnapshot`. This is intentionally isolated: no existing Home, Alphabet, Year, Cast, search, artwork, playback or catalogue repository path consumes it.
- If no GitHub snapshot exists and no local cache is present, the current live catalogue path remains unchanged.
- Workflow is manual-dispatch / feature-branch-triggered. A daily schedule is not active because GitHub scheduled workflows require the workflow file on the default branch. Do not modify `main` without explicit user permission.
- Detailed handover: `CATALOGUE_SNAPSHOT_HANDOVER.md`; protected backup instructions remain in `WORKING_APP_BACKUP_HANDOVER.md`.

## Protected working-app backup — mandatory
- Backup branch: `backup/nearly-working-app-2026-12-12`
- Snapshot commit: `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`
- URL: https://github.com/Vijaye82/EinthusanTV/tree/backup/nearly-working-app-2026-12-12
- Keep it read-only; never delete, rewrite, force-push or develop on it. For recovery, inspect it and create a fresh working branch from it. Never overwrite the active branch unless the user explicitly chooses rollback.
- Continue development only on `feature/live-artwork-service`. Never switch to or merge into `main` unless explicitly asked.

## Working app backup and mandatory handover reminder — 12 December 2026

- A full-repository recovery branch has been created on GitHub: `backup/nearly-working-app-2026-12-12`.
- It points to the exact snapshot commit `1cf82f7cf7a4061a78fdbcbebd6fe07297705e17`, taken from `feature/live-artwork-service`. This is the saved nearly-working app recovery point.
- Backup branch: https://github.com/Vijaye82/EinthusanTV/tree/backup/nearly-working-app-2026-12-12
- Detailed recovery instructions are in [WORKING_APP_BACKUP_HANDOVER.md](WORKING_APP_BACKUP_HANDOVER.md).
- Treat this branch as read-only: do not develop on it, delete it, rewrite it, or force-push it. If rollback is needed, inspect it and create a fresh working branch from it; do not overwrite the current feature branch without the user's explicit decision.
- Continue normal work on `feature/live-artwork-service`. Never switch to, modify, or merge into `main` unless the user explicitly asks.
- The independent catalogue audit remains separate from Android app functionality unless the user explicitly approves integration.
- **Mandatory chat handover:** whenever a conversation is nearing its limit or a handover is prepared, include the backup branch name, snapshot commit, branch URL, rollback rule, current working branch, and the instruction not to touch `main` without explicit permission. Preserve this reminder in every future handover note so it is not lost.
- This is a source-code recovery point; it does not claim physical TV testing or guarantee that every feature has been device-verified.

## Search viewport restoration refinement — 10 December 2026
- Follow-up commit `e5080c2796c88e23049c7572985cc2b7e01f5c16` keeps each Search mode's `LazyGridState` in parent-owned state while Movie Details temporarily replaces SearchPage. Returning from a result scrolls the grid back to the selected movie's index before restoring its focus. Alphabet mode retains its existing outer scroll/page state and now restores the matching card focus.
- The title/trailer layout and Search focus changes are in commits `18bdefef1d47a5da19897d6df1c8dd55ad7010ed` and `e5080c2796c88e23049c7572985cc2b7e01f5c16`. Latest branch head is the latter.
- CI run #934 was queued for the earlier layout/focus commit; the newest commit is awaiting its queued branch build. Run #932 (catalogue recovery) was still in progress, with #933/#934 queued behind it. Wait for a successful build of the latest branch head before sharing an APK.
- No device validation has been performed yet. Test long movie titles with the trailer loading and press Back from both Alphabet and other Search result modes to confirm the same movie card regains focus and viewport position.
- The app updater, playback resolution, startup intro, Home shelf navigation and `main` are unchanged.

## Movie details layout and exact Search return focus — 10 December 2026
- User reported from a TV photo that the Movie Details title for "1 Pandhu 4 Run Wicket" extended behind the trailer preview while it loaded, and Back returned to the top of Search instead of the selected movie.
- Commit `18bdefef1d47a5da19897d6df1c8dd55ad7010ed` fixes the Movie Details row sizing: the title/metadata column receives a defined weighted slot, is clipped to its bounds, and supports up to three title lines; the trailer preview is clipped inside its own weighted slot and no longer derives a potentially oversized width from its aspect ratio.
- The same commit registers a stable `search|<movie-id>` FocusRequester for Search result cards and requests focus on the selected result when SearchPage is recreated after closing Movie Details. The existing query, discovery option, alphabet page and saved vertical scroll offset remain the return context.
- Build verification for this latest code is pending: Actions run #934 targets this commit. Earlier catalogue recovery run #932 is still in progress and #933 remains queued. Do not distribute an APK until a successful build for the latest branch head is available.
- No physical TV validation has been performed; verify the title/trailer layout and Back-to-selected-result behavior on the user's Fire TV/Google TV after installing the new successful preview.
- App updater, playback resolution, startup intro, Home shelf navigation, and `main` were not changed. All work remains on `feature/live-artwork-service`.

## Featured artwork and catalogue build recovery — 10 December 2026
- Rechecked the actual branch history and Actions: Preview #925 succeeded at source commit `091bdf814ee579b1f78d34dac7afa4dc136d3f88`; builds #926–#930 failed during Kotlin compilation. Build #931 was still running when this update was prepared. Builds #932 and #933 were queued for the fixes below. Do not distribute the #925 APK as if it contained the later source changes.
- Root cause of the new compile failures: the staged website-search refactor renamed the per-window artwork recovery helper to `enrichWebsiteBatch`, but the outer multi-language search coordinator still called the removed `recoverVisibleWebsiteMetadata` helper. Commit `b540dd1d2f343972ee601330a823d0a49a02c873` removes the obsolete second/global recovery pass and uses the per-language bounded batch enrichment already performed before partial and final search publication. Existing IDs, ordering, pagination and the first/second 30-title windows are retained.
- Commit `3182145f4e2ce7593ef7509b1253063890733ca6` tightens the featured hero to Tamil catalogue entries only, regardless of whether the Home language filter is set to All. The saved featured-art cache is also rejected unless its stored movie language is Tamil. The artwork service must still independently confirm Tamil and return a landscape backdrop; no poster fallback is permitted.
- Current build checks: #932 targets the catalogue compile fix; #933 targets the Tamil-only featured selection. Both were queued when this note was written. Verify the latest branch-head build before sharing an APK.
- Trailer lookup/player code was inspected but not changed in these fixes: Home checks the exact Einthusan watch page first, then a validated cached/feed YouTube ID, then the TMDB-backed artwork service. Inline playback remains focus-triggered and muted until the device-specific readiness check succeeds.
- No physical Fire TV or Google TV test has been performed. CI success confirms compilation and packaging only, not real-device trailer playback or image rendering.
- The existing app updater was not modified. Home shelf navigation and cold-launch intro behavior were not modified. All changes remain on `feature/live-artwork-service`; `main` has not been merged or modified.

## Alphabet posters, trailer discovery and Movies Back navigation — 9 December 2026
- User supplied a TV photo showing the Alphabet results screen displaying actor/profile-style portraits instead of film artwork, missing trailer previews for some titles, and Back returning directly to Home rather than the Movies discovery menu.
- A–Z visible-page artwork recovery now rechecks each of the 20 visible titles against its own public Einthusan watch page and then asks the strict title/year/language artwork matcher for verified poster art for every visible title. A confident TMDB poster can replace a cast/profile thumbnail even when the result-card URL is non-empty. Search cache key advanced from v6 to v7 so cached entries created with the previous thumbnail selection are refreshed. Existing result IDs, ordering, pagination and total counts are unchanged; only the visible page is enriched, with four concurrent requests.
- Movie Details and the Home featured hero now check the exact Einthusan movie page for a publisher-provided trailer before falling back to a valid cached 11-character YouTube ID and then the TMDB artwork service. This prevents an old feed trailer ID from suppressing a newer trailer published on Einthusan.
- Android Back from an Alphabet/Year/Cast/etc. sub-page now returns to the Movies discovery menu by clearing the selected discovery option; it no longer exits to Home. Back from the discovery menu retains the existing Home destination.
- Source commits on `feature/live-artwork-service`: `b94e7ef4cb2a3a2d87edbd77b4ce0b651cefba0b` (watch-page poster recovery/cache v7), `9b8acda2ccf7073e4c51455bfa6a9a79d8f55e44` (Back navigation and Movie Details trailer priority), `cae071ebed2c4533a0f0fcc9c008cefa60bb4d28` (featured trailer priority), and `fd601d8a6f1e79962a94817bbb12f85da44076d2` (prefer strict verified film posters over non-empty ambiguous thumbnails).
- Android builds #775, #776 and #777 were triggered for these successive commits; results were pending at this handover update. Earlier builds #772–#774 failed during Kotlin compilation with a diagnostic in `UpdateChecker.kt` (experimental API at line 202 in those build revisions). The existing app updater is explicitly out of scope and was not edited for this work; inspect the later build results before deciding next steps.
- No physical Fire TV or Google TV validation has been performed. A successful build will not be treated as proof that posters/trailers render correctly on a TV. Do not distribute a new APK until the build for the latest branch head succeeds.
- Existing app updater code, Home shelf navigation, intro playback, website catalogue result ordering/pagination and `main` remain untouched.

## Account subscription parsing and A–Z metadata/badges — 9 December 2026 (in progress)
- User confirmed Settings spacing looks fine; no further spacing changes planned. Priority is account subscription/expiry and search poster/year/quality metadata.
- Account diagnostics from the TV confirm the authenticated `/account/?lang=tamil` page is returned (HTTP 200), the profile/session is recognised, and the page contains Payment History and Premium markers. The previous parser found no HTML tables, rows or cells. Reworked extraction to support a div-based Payment History section and added privacy-safe structural diagnostics (element tags/classes and label counts only; no payment values or cookie contents).
- Search changes preserve the movie result list and ordering: metadata is still enrichment on existing movie IDs only. The parser now checks the nearest single-movie container for poster images/background styles and adds source quality extraction for SD/HD/UHD/4K from the same movie card. Search cache key advanced to v6 and the cache now persists quality labels.
- Search tiles now place quality badges at the bottom-right to match Home; SD uses a grey badge, HD orange, UHD blue. If Einthusan explicitly reports UHD, HD is also shown as a secondary badge.
- Source commits in this work: `5af16e9af774d461e3cad8f3f7eb9ef2e788a475`, `49dba30e9f29d5b6aac2f1aff7ea96a258266fb0`, `e17c30d82a23607450bba6c774c7a153dfe7960e`, `220d71f2632c56f673b908c8a7a681115482dac7`, `0e2152008f45da002f55a6dec25211f3c6b647b0`, `96df63218934803ebe7b5c0097069ed59e1923f8`, `de25737714d39cb8e595a870986d8198ec607b38`, `d7a1db67e3ce13e73d095019b58c313e26a694f6`, `2041ca9eed319cd3ca4bce2bfe2b292a5199ee79`, and `a4e149b8352fe85453f92712ce57b18fa329b5a5`.
- First attempt build #709 failed on a Kotlin collection-size syntax error; corrected in commit `a4e149b8352fe85453f92712ce57b18fa329b5a5`. Builds #710–#716 were queued against intermediate commits. Awaiting a build of the latest HEAD, then inspect compiler logs/artifact before sharing. No device validation yet.
- Strict guardrail: do not change A–Z result IDs, result order, counts or pagination; never drop a result because metadata is missing. Existing updater and playback flows remain out of scope.
 
## A–Z result artwork, year metadata and quality badges — 9 December 2026
- Search result tiles now use the same resilient poster/fallback artwork component as the rest of the app, rather than rendering a blank image when a poster URL is missing or fails.
- The website parser now checks all images in the movie card and card background-image metadata, not just the first image.
- When an A–Z page still lacks a year or poster, the app checks the matching public movie watch page for metadata for the 20 titles on the currently visible result page only (four requests maximum at once). It does not crawl every title's watch page.
- Search cache key version increased to v5 so previously cached incomplete A–Z cards are refreshed.
- Search result tiles now request the existing signed-in UHD availability check when focused and show the corresponding HD/UHD badge once confirmed.
- The A–Z page number is now a search effect key, so changing result pages also refreshes the visible page's missing metadata.
- Source commits: `d753f5f77938c77bdf43c193e7b444f6b391f33e`, `c8d7a1ebabac58763b523c4956c2e54814b4a17c`, `4f6e9a32f6bff3916e23da192d5fab6b919a7c3e`, `1c8e46e3b6ae52a51d48a054d258030483c4e360`, `5aa00c0b1e2e1ace58ae9be9f98598ffb7fd5e4e`, and `b1cb9af36692c3a0f2f282f93dc542e42b90273d`. Build verification and physical TV validation pending.

## Movies discovery layout and TV remote focus — 9 December 2026
- Top-navigation Movies now opens the Search Einthusan discovery tile screen shown in the user's TV photo.
- The previous Explore Movies catalogue/filter screen is now opened by the bottom-right Search tile, with a magnifying-glass glyph and focus highlight.
- Removed the Back to Movies button from the discovery screen. The existing A–Z, Year, Cast, Popularity, Rating, Director and Composer destinations remain in place.
- Updated discovery-person loading to follow the new Movies landing page. Website-backed catalogue search and the app updater were not changed.
- Source commits: `73de3c952017d1dca649f502344bd40135ccde5c` and `5a554bd88938b69bad412eb13f8c62ddeb270bf1`. Android build and Fire TV remote validation pending.

## Settings and manual-update remote focus corrections — 9 December 2026
- Settings now requests focus on the Account row when opened from the top navigation.
- The manual Check for updates button remains enabled during its request so Compose does not drop focus when its label changes to Checking; duplicate activation is ignored.
- Source commits: `7d782c5415df687d7b969af61aa1d4b37f82829e` and `c047553d850697102d783b6303e4071aa03bc83e`. Build #699 passed; build #700 pending at last check. Physical TV validation pending.

## Search responsiveness, cancellation and poster parsing — 7 December 2026
- Search now publishes the first website page as soon as it is parsed, then adds later pages as they complete. Remaining pages are fetched with a bounded four-request concurrency limit instead of a 60-page serial walk.
- Switching letters cancels the previous Compose search. Cancellation is rethrown rather than being converted into a normal empty/failure result, preventing an older search from overwriting the newer letter or clearing its loading indicator.
- Poster parsing now prioritises lazy-load attributes (`data-src`, `data-original`, `data-lazy-src`, and srcsets), skips data/placeholder images, and searches card ancestors for the actual poster image.
- No updater or playback code changed. Physical TV validation and confirmation that Einthusan's current poster markup is fully covered are pending.

## Trailer buffering investigation instrumentation — 7 December 2026
- Added structured player samples at start, on BUFFERING/PLAYING transitions, and every five seconds while playback reports progress.
- Diagnostics now capture Fire TV manufacturer/model, Android version, network transport type (Wi-Fi/Ethernet/cellular/other only; no SSID, IP address or network identifiers), playback position, duration, YouTube loaded fraction, estimated buffered-ahead seconds, buffering episode count, individual buffering duration, cumulative buffering duration and elapsed playback time.
- The embedded Android YouTube player wrapper does not expose the selected video quality, so the report explicitly marks quality as unavailable rather than guessing.
- Added only the Android network-state permission needed to identify the connection transport. No updater code changed.
- Source change pending Android build and Fire TV testing. This instrumentation gathers evidence; it does not itself claim to fix buffering.

## Settings menu visual focus and Back to Home navigation — 7 December 2026
- The Account row now uses the same neutral grey background as the other rows until it actually receives remote focus; the focused row alone turns blue.
- Moved Back to Home into the left-hand menu as the final navigable item. Up/Down can reach it after About; OK/Enter/Right or click activates it. Up returns to About.
- Source commit: `79591f34c80313b31c899b6b657f479f42a70250`. Android build and physical remote validation pending.

## Sign-in session persistence and diagnostics cleanup — 7 December 2026
- Stopped writing a diagnostic entry after every HTTP request. Cookie storage is now written/logged only when cookie state or the saved display name changes, and the report lists changed cookie names only (never values).
- Preserved each unchanged cookie's previously calculated absolute expiry, so unrelated requests no longer restart its Max-Age countdown. A cookie expiry is refreshed only when Einthusan actually sends a Set-Cookie header for that cookie.
- Diagnostic cookie summaries now show remaining time from the saved absolute expiry instead of the original HttpCookie maxAge value.
- Source commits: `2b8d466d9c59560e7c084e5e502ee32ac872d32c` and `f3893e3422ab95209e03998d72a1908446ecc0c4`. Android build and real-world sign-in retention validation pending.

## Settings two-pane remote navigation and manual app updates — 7 December 2026
- Corrected Settings focus behaviour to use explicit two-pane navigation: Up/Down stays in the left section list and updates the selected blue section/right panel; Right moves focus to the first option in the selected panel; Left returns focus to the currently selected left-menu item.
- Added a Settings > App update action to manually check the latest published release and, when available, download the APK and launch Android's installer. Reuses the existing release lookup, download, FileProvider and pending-install flow; the automatic startup updater is unchanged.
- Source commits: `da6332ae41cad6a331edf4d2654c7412a24aca1b`, `333ff518048cf4710cd9203835f530a792e3eab9`, and `cd07022337dc37f81f623c4f522fef74203a0ed4`. Android build and physical TV remote validation pending.
- Build #560 passed for the preceding website-search changes; it does not include these Settings changes.

## Website-backed search and A–Z catalogue — 6 December 2026
- Replaced the limited Stremio search source for title searches and A–Z selections with the public Einthusan website results pages, following the current EinTamil Kodi add-on's approach.
- Search uses `/movie/results/?lang=<language>&query=<term>`; A–Z uses `find=Alphabets&alpha=<letter>`; Numerical uses `find=Numbers`.
- The Android repository extracts movie ID, title, poster and synopsis, then follows the site's published next-page link (bounded to 20 pages / 120 titles per language per request). Home and non-search discovery continue using the existing Stremio feed; updater and playback code are untouched.
- This is the first implementation pass. Android build and live TV runtime validation are pending; verify the live HTML card parser and page navigation before describing website parity as complete.

## Latest fixes requested from TV diagnostics — 6 December 2026
- Featured synopsis: removed the fade and horizontal translation entirely. The copy stays stationary and fully opaque while its width naturally reflows with the animated details column; adjusted type size/line spacing and allowed up to seven lines before a clean ellipsis. No YouTube player, trailer frame, or playback lifecycle code changed.
- Sign-in diagnostics: corrected report line breaks so events display as separate lines rather than literal `\\n` text. Added explicit account-check begin, result, confirmation, inconclusive, and exception events, including response length and safe cookie metadata only. No passwords, cookie values, page contents, or request bodies are recorded.
- Current branch HEAD before these fixes: `2d93345bc7929dc06e07c1f4b040afa6a700b205`. Android build verification pending.

## First-generation Fire TV 4K trailer preparation and square movie-detail frame — updated 7 December 2026
- For Fire TV Stick 4K first generation (Amazon model `AFTMM`) only, the embedded YouTube player now cues the trailer and waits 10 seconds before requesting playback. The 4K Max and other devices retain their existing immediate start path.
- This is a best-effort player warm-up, not a guaranteed 15-second locally stored video buffer; YouTube controls actual streaming and may still rebuffer.
- Pending delayed start is cancelled when the player view is disposed. Diagnostic events record the device-specific warm-up and delayed start without recording personal data.
- Movie Details trailer outline now uses square corners, matching the Featured trailer. Only the outline changed; the YouTube WebView is not clipped or masked.
- Original commits: `34b2b54b8b333a0ded6fd284be8323a9badb2d6b` and `e91afd9c7f0982b277216620583a69a8c10e064d`. Delay reduced from 15 to 10 seconds in `e24043afed927985b4047dfe0595a1668c17fbb6`; Android build and TV validation pending.

## Square-corner featured trailer outline — 6 December 2026
- Changed the featured inline trailer's decorative outline from rounded corners to square/right-angle corners so it follows the rectangular 16:9 video frame.
- Outline only; no clipping, masking, or rounded shape is applied to the YouTube WebView surface, protecting Fire TV playback.
- Source commit: `973ec9e9b522ea211807a8ed36affd557370c831`. Android build verification pending.

## Featured synopsis readability correction — 6 December 2026
- User's Fire TV photo showed the synopsis fading too far while the inline trailer appeared and the visible text ending abruptly.
- Removed the 92% opacity fade. The synopsis now remains fully opaque/readable while its width animates; retained only a subtle horizontal glide.
- Added ellipsis overflow so a narrowed preview ends cleanly instead of appearing cut off mid-line. Trailer border and player lifecycle/playback code are untouched.
- Source commit: `b46ae0b081b9de7da6088db2e2f5afb910fc0892`. Android build verification pending; physical TV check still required.

## On-screen sign-in diagnostics — 6 December 2026
- Replaced the Account settings "Share sign-in diagnostics" action with "View sign-in diagnostics".
- Added a dedicated on-screen report page that reads the existing app-private diagnostic log, displays an empty-state message when no events have been recorded, and supports remote-control scrolling with Up/Down, Page Up/Down, and Top/More/Bottom controls.
- Kept the existing privacy protections: the report contains technical session events and cookie names/expiry metadata, never passwords or cookie values. No sign-in flow or updater changes.
- Source commit: `5227673940e8d96465f05b627c45a2f04687d2bf`. Android build verification pending.

## Featured trailer focus-lifecycle and synopsis visibility fix — 6 December 2026
- User-provided Trailer diagnostics show repeated `PLAYER state=BUFFERING` / `PLAYING` cycles, plus `PLAYER_VIEW disposed` after the featured hero loses focus and another player creation after focus returns.
- Root cause found in `FeaturedHero`: the focus-keyed trailer lookup effect set `trailerId = null` whenever the hero lost focus. That removed `FeaturedYouTubeTrailer`, released its YouTube WebView, and forced a fresh player/stream initialisation on refocus.
- Changed lookup to wait for the hero's first focus (and the existing 5-second delay), then keep the trailer ID/player alive when focus moves away. The player is still released naturally when the featured hero/movie is actually removed or changed. No clipping or border changes.
- Synopsis now fades almost completely while moving right into the trailer area, and uses a shorter five-line preview while the trailer is present so it does not visibly run into the narrowed column; it returns to nine lines when the trailer leaves.
- Source commit: `2972ee395d6f1ac6303702b510882fd16e5598ce`. Android build verification pending. Physical Fire TV test is still required to confirm the repeated buffering and text transition are resolved.
- Build #549 passed after adding the missing Compose animation imports (`a95694e25ea31aede8429dd811660759c1c472c7`).

## Build #548 compile fix — 6 December 2026
- Build #548 failed at Kotlin compilation because the synopsis transition refinement referenced `FastOutSlowInEasing` and `animateContentSize` without importing them.
- Added the two missing Compose imports. No UI logic or playback behaviour changed in this correction.
- Fix commit: `a95694e25ea31aede8429dd811660759c1c472c7`. New Android build verification pending.

## Featured synopsis / trailer transition refinement — 6 December 2026
- Clarified from user feedback that the visual issue is the synopsis transition as the featured trailer appears/disappears, not the banner artwork corners.
- Refined only the synopsis transition: use a 900ms FastOutSlowIn easing, animate the synopsis container's content size as the text column changes width, glide the text 42dp toward the right while fading it by 42%, and reverse the same motion when the trailer leaves.
- Removed the conditional 8/9-line switch so the synopsis keeps a consistent line limit during the width animation, avoiding an abrupt text reflow jump.
- No changes to the trailer player, its frame/border, or playback/lifecycle behaviour.
- Source commit: `4622a604873fb115b858f85eb97c11eec4237bcd`. Android build verification pending; judge the transition on TV after installing.

## Featured banner artwork corner fit — 6 December 2026
- TV screenshot clarified that the remaining visual issue is the static featured landscape backdrop extending square into the rounded hero border, not the YouTube trailer frame.
- Applied a 13dp rounded clip to the featured background AsyncImage only, matching the hero panel's rounded border. The clip is on the image modifier itself; it does not wrap or clip the parent container or YouTube player.
- Trailer frame and FeaturedYouTubeTrailer implementation are untouched by this change. This is intended to make the still image fit neatly inside the curved banner border.
- Source commit: `d95da35f0a3f8f4eefe616aa036d421ce79c6785`. Android build verification pending; check the banner corners on TV after install.

## Trailer playback border regression reverted — 6 December 2026
- User reported trailer playback stopped working properly after the rounded-frame border change.
- Reverted only the trailer-frame modifications from commit `b5e1be69ed15a68fd718deb573556f8a038a356c`: removed clipping from the Home featured trailer container, removed the forced `Modifier.fillMaxSize()` from the YouTube player call, and removed clipping from the Movie Details trailer frame.
- Restored the original behaviour of drawing the outline without clipping the WebView video surface. No playback logic, synopsis transition, Settings, catalogue, or updater code was changed.
- Revert commit: `7529615b06c983f2e435593ceab4972a2499bc81`. Android build verification pending; user should retest trailer playback after installing the successful build.

## Settings remote-focus navigation — 6 December 2026
- Settings sidebar selection now follows Android TV / Fire TV remote focus. As the user moves Up/Down through sections, the focused section becomes the selected blue item and the right-hand panel immediately switches to that section.
- Clicking/tapping a section continues to work. Existing selected/focused colour treatment is retained; no Settings actions or updater behaviour changed.
- Source commit: `ada0e91b3a6053d890daaea6fe301234473a0cd3`. Android build verification pending; confirm focus movement and right-panel updates with the TV remote.

## Alphabet selector two-row layout and catalogue-source diagnosis — 6 December 2026
- Reworked Search > Alphabet into exactly two balanced rows: Numerical plus A–M on the first row, N–Z on the second. Each option remains individually focusable, with a white focus border and persistent blue selected state.
- Investigated the incomplete results against the upstream sources. The configured app feed is the public Asaddon Stremio addon at `einthusantv-k9mh.onrender.com`. Its README describes a recently-added catalogue, and its catalogue route obtains titles via `getAllRecentMovies(15, language)`; this is not the website's full alphabetical archive.
- Confirmed the website's own alphabet pages use `/movie/results/?alpha=A&find=Alphabets&lang=tamil` and `/movie/results/?find=Numbers&lang=tamil`, with their own `page=` pagination. The live A page advertises hundreds of results (currently 341) while the Numerical page advertises 56. These cannot be reconstructed reliably from the recent-movies addon feed.
- Do not describe the existing addon feed as the full website catalogue. A true fix needs a supported/authorised data interface for the website's alphabetical result pages, or explicit permission/technical details for a server-side integration. No speculative HTML scraper or guessed page parser has been added.
- Source commit for two-row selector: `2568ac6883d97c01bb633f84ee318772eca83696`. Android build verification pending.

## Featured synopsis transition — 6 December 2026
- Added a smooth 850ms synopsis transition tied to inline trailer visibility on the Home featured banner.
- As a trailer appears, the synopsis subtly fades and glides toward the right while the existing details column narrows; when the trailer disappears, the animation reverses and the synopsis fades back across the wider banner.
- Kept the synopsis readable during the transition (subtle 18% fade only) and left trailer playback, sizing, and movie details behaviour unchanged.
- Source commit: `c0c8edc70832671ba74ecf7ab3bbc3663676bd6a`. Android build verification pending; visual timing should be checked on TV.

## Trailer frame border alignment — 6 December 2026
- Updated both the Home featured trailer frame and Movie Details inline trailer frame so the player surface is clipped to the same rounded rectangle used by its border.
- The featured trailer player now explicitly fills its 16:9 frame. This avoids the outline appearing larger than the actual video surface and keeps the border aligned with the video corners.
- No YouTube player, buffering, playback, or lookup behaviour was changed.
- Source commit: `b5e1be69ed15a68fd718deb573556f8a038a356c`. Android build verification pending; verify both trailer surfaces on TV after installing.

## Settings sidebar fit refinement — 6 December 2026
- Tightened the left navigation spacing again after TV feedback showed the final Back to Home option still pushed the sidebar into vertical scrolling.
- Reduced each Settings option and Back to Home button from 38dp to 32dp, reduced gaps from 5dp to 3dp, and trimmed inner padding. The outer panel retains visible rounded borders with a balanced top/bottom inset.
- All seven Settings options plus Back to Home should now fit together in the visible left panel without scrolling; the right-hand content panel remains alongside it.
- Source commit: `76b49710f2bb77ec0c2ac5c7d5097604ebea7f94`. Android build verification pending; physical TV check still required.

## Alphabet selector and catalogue results — 6 December 2026
- Removed the individual 0–9 selector buttons and added one **Numerical** option; selecting it filters titles whose first non-space character is a digit.
- Alphabet letters retain the blue selected state after focus moves away. The currently focused letter/option receives a separate white outline, so focus and selection are visually distinct.
- Alphabet browsing now requests the full language catalogue feed rather than sending a one-character search term to the add-on search endpoint. The existing catalogue adapter pages through the feed with `skip` and the UI filters the returned titles by starting character. Single-character selections do not trigger a new catalogue download for every letter.
- Important source distinction: the Android app currently reads the configured Stremio-compatible Einthusan catalogue JSON feed, not the Einthusan website's rendered HTML page. The app now uses the complete paginated feed for alphabet filtering, but this does not guarantee an exact match to every item/order shown on the website. Do not claim direct website-page parity unless Einthusan provides an authorised endpoint for it; avoid automated scraping/crawling of the website.
- Source commits: `1c13bf6016c3cb6f2159e9bfbee01871dda305c0` (selector/focus) and `f18b98ccb5aa0d12b76b63442c34e72f41ce7184` (full-feed alphabet browse). Android build verification pending.

## Settings panel top spacing — 6 December 2026
- Increased the Settings content area's top inset from 10dp to 18dp while retaining the compact left navigation and wider right content panel.
- This gives both rounded panel borders additional breathing room below the top navigation so their upper corners are not visually clipped. Menu sizing and Settings actions are unchanged.
- Source commit: `0c7eb6308145ed6c367da39cf88b5b20f30f1ca9`. Android build verification pending; inspect the updated page on the TV for the border/corner result.

## Settings navigation layout — 6 December 2026
- Reduced the left Settings navigation panel's padding, heading size and gaps, and replaced the tall menu buttons with compact 38dp focusable options.
- All seven Settings sections plus Back to Home are intended to fit in the sidebar without vertical scrolling. The content panel now receives 70% of the available width, keeping the selected section visible alongside the menu.
- Existing Settings sections and actions are unchanged; this is a layout/focus presentation change only.
- Source commit: `c015ce17560d9f74ff69758719ee0c24c81ec69c`. Android build verification pending; confirm the complete menu fits on the user's TV.

## Alphabet search improvements — 6 December 2026
- Reworked Search > Alphabet to show digits 0–9 first, followed by A–Z, in two compact rows of 18 selectable characters. This keeps the complete selector visible without horizontal scrolling.
- Selecting a character filters results to titles that begin with that character and resets pagination.
- Alphabet results are shown 20 movies at a time in the existing scrollable poster grid, with Previous / Next page controls and a page counter.
- Entering Alphabet clears any previous search term so the selected initial is applied cleanly.
- Source commit: `8cd17fa19743a1e0284dfbadbd4e9e53fb6d6aa8`. Android build verification pending; physical TV remote testing is still required.

# Current handover — 6 December 2026

## Einthusan session diagnostics — 6 December 2026
- User confirmed the Settings account action changes to "Sign in" when the issue occurs. This corresponds to the app's `AccountState.SignedOut` path, not merely an inconclusive account-page verification warning.
- Added bounded app-private `account-session-diagnostics.txt` logging for cookie restore/persist summaries, cookie names/domains/paths/expiry metadata (never values), account-page marker outcomes, relevant HTTP status/final path, and explicit sign-out events.
- Settings > Account now includes **Share sign-in diagnostics**. It shares the app-private report through the existing FileProvider only after the user chooses a destination; there is no automatic upload. The report contains cookie metadata and account-page markers only, never passwords or cookie values.
- Diagnostics do not log passwords, cookie values, account page contents, or request bodies. They are local to the app and bounded to avoid unbounded file growth.
- Source commit: `9a9c5b9dd30544ff356e21f543e13178a5885ed6`. Android build verification pending.
- After installing the build with the sharing action, reproduce a sign-out if it happens again and use Settings > Account > Share sign-in diagnostics to send the report.

## Home catalogue cache — 6 December 2026
- Home now restores up to 350 cached catalogue entries from app-private SharedPreferences before the network refresh, allowing the existing Home shelves to populate immediately after launch.
- A successful fresh catalogue load replaces the in-memory list and refreshes the local cache. Cache lifetime is seven days; failed network refreshes leave the saved shelf content visible.
- Cache includes the movie metadata and artwork URLs used by the existing cards. Search remains independently queried; the verified featured hero cache and its focus behaviour are unchanged.
- Source commit: `82e3758c08ae1f8f36675dd3b24b2851660585a5`. Android build verification pending.

## Daily sign-out investigation — 6 December 2026
- Current account repository already stores Einthusan cookies in Android EncryptedSharedPreferences and restores unexpired cookies at app startup. Passwords are not stored.
- `currentState()` checks the remote account page for profile/logout/sign-out markers. If markup is inconclusive, it returns an Error and deliberately retains saved cookies; it does not clear the session.
- Cookies are saved with their expiry metadata. A cookie being present locally does not prove Einthusan still accepts it; the server can invalidate a session independently.
- No evidence yet identifies the exact daily sign-out cause. Do not extend or fabricate cookie lifetimes. Next diagnostic step should record cookie names/domains/expiry metadata (never values), HTTP status/redirect outcome, and a safe account-page marker result to distinguish server expiry from response-detection issues.
- No account/session code changed in this checkpoint.

## TMDB poster matching safety — 6 December 2026
- Tightened the live artwork service so a TMDB result is only eligible when title similarity is at least 0.90.
- When catalogue year is present, TMDB must return that exact release year; missing or different years are rejected.
- For supported regional catalogue languages, TMDB original language must match the requested language. Unknown or conflicting language results are rejected.
- Rejected matches return no TMDB poster/backdrop, allowing Android to retain the original Einthusan catalogue artwork. Trailer lookup is also skipped for rejected matches.
- Added Node tests for exact Tamil/year match, wrong language, wrong year, missing year, weak title similarity and missing catalogue year; CI now runs these tests.
- Files changed: `services/artwork-api/match-policy.mjs`, `match-policy.test.mjs`, `server.mjs`, package scripts and artwork validation workflow.
- Changes are on `feature/live-artwork-service`; artwork API validation run pending. No Android app code or updater was changed.
- Haiku's precise TMDB match is not yet proven from a live service request; this change prevents uncertain same-title matches from replacing catalogue artwork.

## Active development checkpoint
- Repository: https://github.com/Vijaye82/EinthusanTV
- Active branch: `feature/live-artwork-service`
- Latest commit: `042385fc7c0b26471533e07735bcae446aebf402` — **Polish movie details trailer and action button sizing**
- Previous confirmed successful build: Preview 522, run https://github.com/Vijaye82/EinthusanTV/actions/runs/47593354348
- Preview 523 — **SUCCESS** for the Movie Details layout changes, source commit `042385fc7c0b26471533e07735bcae446aebf402`: https://github.com/Vijaye82/EinthusanTV/actions/runs/47594410137
- The handover refresh itself is committed separately as `f6064773caa050d5da084bca1a66b2d975c46d9d`.
- User confirms that featured Tamil selection / landscape artwork and YouTube trailer fixes (handover items 1 and 2) are DONE. Do not repeat that work unless a new issue is reported.

## Latest change — Movie Details layout polish
- Back, Play and My List actions now use matching 112dp × 44dp dimensions.
- Trailer band height increased to 160dp / 175dp / 190dp based on synopsis length.
- Trailer column receives more horizontal weight; title/details column slightly reduced.
- Gap below the trailer/title row reduced from 40dp to 22dp.
- Physical TV verification of the new sizing is still required; do not claim it is confirmed until the user tests it.

## Latest change — Movie Details label cleanup
- Removed the Einthusan brand prefix from the small section heading; it now reads **MOVIE DETAILS**.
- Suppressed the generic `Cinema` category from the language/year metadata row, while preserving meaningful genres and ratings.
- Source commit: `3782e65215308321eb20ee8c759d2d792fb29946`.
- Android TV build and physical TV verification pending.

## Feature shelf speed improvements — 6 December 2026
- The TV now restores the last independently verified feature and genuine landscape backdrop from a 7-day local cache, so a repeat launch can show the shelf immediately while refreshing in the background.
- Refresh checks up to 12 candidates in batches of three and stops after the first successful batch match rather than waiting for all 12 requests.
- Featured artwork verification now calls the artwork API with `includeTrailer=false`, avoiding an unnecessary YouTube trailer lookup during shelf selection. Trailer requests remain enabled by default for existing callers; cache keys distinguish artwork-only and trailer-inclusive results.
- The featured hero no longer repeats the same artwork lookup after selection because it already receives the verified backdrop.
- Changes are on `feature/live-artwork-service`:
  - `adf24efe035d5370ec75d0d2c27d2d3b0f147e44` — local cache and early candidate selection
  - `7f115f0fde857b370b000d464b8e4292c5389295` — skip trailer lookup for feature verification
  - `ec17b218b2c95f48c1d1f9e3a9e9921c03d782b6` — optional trailer lookup and separate cache keys
- Artwork API workflow run #17 succeeded: https://github.com/Vijaye82/EinthusanTV/actions/runs/47595634181
- Android TV build #527 and earlier queued builds for the same change set are pending/in progress. Do not distribute an APK until the final branch-head build succeeds.
- Physical TV testing is still required to confirm the shelf appears immediately on subsequent launches and refreshes correctly.

## User guardrails
- Never merge into `main` without explicit permission.
- Do not modify the existing working app updater.
- Work only on `feature/live-artwork-service`.
- Build success confirms compilation and packaging, not physical Fire TV / Google TV behaviour.
- User prefers simple, nontechnical instructions and expects the assistant to make repository changes, commits and build checks.

---

## User-approved Home navigation baseline — 4 December 2026 (checkpoint)
- **Treat this as the known-good baseline and first revert point** for future Home-screen navigation/layout work.
- Branch: `feature/live-artwork-service`
- Baseline commit: `a7808cce72b32a51b9436232e9f9afadae9b45ab`
- Android TV APK build: **#435 — success**. Run: https://github.com/Vijaye82/EinthusanTV/actions/runs/47277622179
- Home shelves are ordinary vertically stacked sections in one shared vertical scroll area: Continue watching (when populated), Recently added (with its heading), then Your next favourite film. Each shelf scrolls horizontally through films; Up/Down navigates naturally between shelves. The old Recently added hide/show state and custom shelf visibility handlers are removed.
- The featured hero keeps its existing hide/restore behaviour. Do not change that behaviour as part of shelf navigation work unless the user explicitly asks.
- The user has approved this state as the baseline. Before future Home navigation changes, preserve this checkpoint; if a change regresses the agreed behaviour, revert to this commit rather than layering more speculative focus fixes.
- This is a development-branch checkpoint only; it has **not** been merged into `main`. Build success verifies compilation/APK packaging, while physical TV behaviour remains subject to the user's device testing.

## Featured Home shelf — cold-start recovery (3 December 2026)
- The Home shelf was showing the Tamil placeholder because featured lookup only examined the first eight Tamil catalogue entries and abandoned the whole selection after 20 seconds. The artwork client also used a 10-second read timeout, shorter than the documented Render free-service cold start.
- The correction checks the first 12 Tamil candidates, allows up to 75 seconds for the selection pass, and gives each artwork request up to 70 seconds to complete. The selection still requires TMDB original-language verification as Tamil and a real landscape backdrop; posters are not substituted.
- The Home feature shelf layout, focus group, focus observer and 450ms scroll-settle behaviour are unchanged. App updater is untouched.
- CI build and physical Fire TV / Google TV verification are pending. A successful build will not be treated as proof of a live artwork result or device behaviour.

- Featured movie restoration: build #378 logs showed `ARTWORK_SERVICE_BASE_URL` was passed as an empty string by GitHub Actions. Since an empty environment value overrode the Gradle default, the app could not contact the artwork API and remained on the Tamil placeholder. Commit `ab3f414` changes Gradle configuration to ignore blank overrides and fall back to `https://einthusantv-live-artwork.onrender.com`. The featured selection continues to require TMDB-verified Tamil original language plus a landscape backdrop still; it does not stretch a poster into a banner. Build and live service/device verification pending.

## Home feature shelf — confirmed TV behaviour (protect this)
- **User-confirmed working on the TV** after commit `b23ae0e` (build #378 passed): when Home navigation is focused, the complete feature shelf is visible; moving Down onto the feature shelf must leave its entire top and bottom visible; moving Down again into the shelves scrolls the feature shelf away; moving Up from lower shelves restores the complete feature shelf.
- Keep the top navigation outside the Home vertical scroll container. Keep the feature shelf and the Home shelves together inside the same `homeContentScrollState` vertical scroll container.
- **Do not remove or bypass** the outer feature `Box`'s `.focusGroup()` and `.onFocusChanged` handler. It is essential for the fallback `Tamil cinema` / `Browse Tamil films` placeholder as well as the populated `FeaturedHero`. When focus enters the outer feature area, wait 450ms for Compose/TV automatic child focus scrolling to settle, then call `homeContentScrollState.scrollTo(0)` to reveal the full shelf.
- The inner `FeaturedHero` focus handling is separate and must remain compatible. Do not move the feature shelf outside the shared scroll container, pin it, or replace this behaviour with a child-only `bringIntoView` request.
- Treat any change to this layout, focus routing, focus modifiers, or the 450ms settle-and-reset sequence as a regression risk. Preserve this behaviour and re-test the complete D-pad path on a physical TV before accepting such changes.
- Confirmed by the user on their TV; build #378 verifies compilation/package only. Run: https://github.com/Vijaye82/EinthusanTV/actions/runs/47008219420

- Commit `b23ae0e` adds focus observation to the outer hero container for both the placeholder and populated-hero states. The user has now confirmed this behaviour works on their TV; build #378 passed.

- Earlier attempts to correct hero focus scrolling are superseded by the user-confirmed outer-container fix in `b23ae0e`.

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

- Latest Home focus correction (commit `29fd8ad`): the feature banner now requests visibility for its full 320dp rectangle when focus enters the hero, instead of merely resetting the scroll offset. This targets the reported case where Home shows the full banner but moving Down to the hero clips its top. Build/device verification is pending.

## Latest verified development build
- Workflow: Android TV APK
- Latest completed APK workflow: #367 — success
- Run URL: https://github.com/Vijaye82/EinthusanTV/actions/runs/46911787757
- Source commit: `430b9c6a9e358eed5043efca92ee23e126df04d0`
- Commit: Move the Home featured banner out of the vertically scrolling shelves container so the top navigation and full banner remain fixed while shelves scroll beneath. The earlier focus-routing changes and removal of the Browse by language shelf are retained. Build success verifies compilation, APK packaging, artifact upload and preview release; physical-device Up-navigation behaviour still needs confirmation.
- APK artifact and preview release published successfully: https://github.com/Vijaye82/EinthusanTV/releases/tag/preview-367
- Device verification is still required on Fire TV Stick and Thomson Google TV Stick.

## Previous verified development build
- Build #349 — success; added HD and confirmed-UHD poster badges. https://github.com/Vijaye82/EinthusanTV/releases/tag/preview-349

## Previous verified development build
- Workflow: Android TV APK
- Latest completed APK workflow: #348 — success
- Run URL: https://github.com/Vijaye82/EinthusanTV/actions/runs/46863833355
- Source commit: `b10b4c6115bdaa09b285c818f9e8187644229e71`
- Commit: Launch the fallback trailer directly in the YouTube app, start the inline preview muted through the YouTube IFrame API, hide player controls, and remove the preview when playback ends. The Home hero now restores scroll position immediately on entry to avoid a visible animated jump. This verifies release compilation and APK packaging, not physical-device playback.
- APK artifact and preview release published successfully.
- APK artifact: `EinthusanTV-preview-apk` (uploaded successfully; preview release published)
- Builds #314 and #315 both passed, including APK packaging, artifact upload and preview release. Build #315 includes the conservative UHD/HLS labelling correction.
- Main branch remains at build #284 (success), source commit `8b4c9c86d22e20dcd84e86662291bd7705882627`. Do not describe feature-branch changes as merged into main.

## Current direction
Netflix-inspired TV presentation while retaining Einthusan branding, existing features and Android TV / Fire TV remote usability.

## Implemented areas
- Compose TV interface, catalogue browsing, language and genre filters, search and My List.
- Home featured hero: only shows a film when TMDB's confident match reports Tamil as the original language; avoids silently labelling a Hindi-original title as Tamil. Artwork API returns the matched original language; featured backdrop requests a dedicated TMDB movie still when one is missing. This is a language-origin check, not a guarantee that a dubbed release is the Tamil edition.
- Home featured trailer: parses Einthusan's own `trailers[].source` ID (including raw IDs with query suffixes), then falls back to TMDB. A muted YouTube IFrame API preview attempts autoplay without visible player controls and removes itself when the trailer ends. On embed failure, a fallback action targets the YouTube app directly (no Android app chooser). WebView logs YouTube console and navigation errors. Autoplay and the YouTube-app intent still require physical Fire TV / Google TV verification.
- Movie detail screen and Media3 / ExoPlayer playback screen.
- Einthusan account sign-in and direct playback resolution integration.
- Separate Einthusan source ID mapping from IMDb/catalogue IDs.
- Dark surfaces, Einthusan red accent, featured hero banner, horizontal shelves and taller posters.
- HD/UHD playback selection and corrected playback badge artwork.
- Live TMDB artwork API in `services/artwork-api`, with the TMDB token kept on the service rather than in the APK.
- Catalogue artwork enrichment (up to 40 titles per refresh, four concurrent lookups), on-demand lookup when movie details open, and fallback to Einthusan catalogue artwork.
- Movie poster quality badges: use the supplied HD and UHD badge artwork at the top edge of every shared movie card; UHD is shown only when a confirmed positive UHD availability result is cached for that Einthusan ID and language. HD remains the standard app playback quality badge.
- Movie-details viewport/focus work and UHD availability caching/checking.
- TV remote focus routing: filter rows connect vertically to neighbouring sections; top navigation has explicit horizontal and page-entry targets; the Home hero connects to navigation and the first shelf; movie details return Up to the active navigation item; Settings has a defined entry target.
- Focus restoration after closing movie details returns to the originating shelf card (or the hero when opened there); returning from the player restores focus to the detail Play action.

## Next steps
1. Physically verify that Home selects a Tamil-original feature and uses a genuine movie still backdrop on Fire TV and Google TV.
2. Physically verify that the new YouTube IFrame API preview autoplays, disappears at the end, and that the fallback opens YouTube directly.
3. Continue investigating the user's report that all app data appears reset after updates; the welcome intro is now remembered after first completion, but persistence loss is not yet explained.
1. After the combined UHD and trailer workflows pass, install the latest preview APK on both Amazon Fire TV Stick and Thomson Google TV Stick and validate the full D-pad path: top navigation, hero, filters, shelves, details, Settings, and return from player.
2. Re-test the featured trailer preview on both target sticks after the IFrame API autoplay change; confirm it starts automatically and disappears at the end.
3. Re-test the hero return-to-top behaviour after the scroll coordination change; check that the full top edge remains visible after moving down and back up.
4. Inspect Android logs for `EinthusanTrailer` messages after a failed preview. The Render `/health` response confirmed `tmdbConfigured:true`; a diagnostic artwork lookup returned a valid poster, background and 11-character YouTube trailer ID. This verifies API lookup, not embedded WebView playback. Standalone YouTube plays on the user's stick but requires pressing Play.
5. Add the required TMDB attribution in the app before public distribution; review TMDB's current attribution and usage requirements.
6. Test catalogue loading, artwork, sign-in, UHD checks and authorised playback.
7. Verify focus-triggered UHD checks, cache hits, background priority order and the server-rendered fast path on a signed-in device; compare timing with the previous resolver.
8. Verify inset live trailer playback on both devices; if embedded playback fails, use `Open in YouTube` and confirm the YouTube app opens without an app chooser.
9. Capture real device screenshots and keep this handover current.

## Testing notes
- Build #318 confirms release compilation, APK packaging, artifact upload and preview release; it does not confirm physical-remote behaviour, embedded trailer playback, live Einthusan sign-in or stream playback.
- Latest hero focus change restores the Home scroll position immediately rather than animating it, avoiding a visible vertical jump that could clip the top of the feature banner. The Continue Watching shelf fix is preserved.
- Einthusan addon metadata includes `trailers: [{ source, type: "Trailer" }]`; Android parses this source first and uses TMDB only as fallback. The upstream addon repository was not modified.
- The artwork API now includes the matched TMDB `original_language` code; Android maps supported regional codes and marks those matches as language-verified before selecting the Home Tamil hero. Original language may differ from the language of a dubbed Einthusan edition.
- Featured hero requests a dedicated movie still if the current item has no backdrop; the shelves retain their poster-card layout.
- Commits `acf8a2ec`, `410b2c07`, `b587519b` and `d6272a74` add/refine focus routing and focus restoration. Build #304 verifies the corrected Compose implementation compiles; actual navigation still requires physical-device testing.
- Runs #302 and #303 failed on Compose focus-handler return types; #304 contains the fix and passed.
- Render free web services can spin down; the first artwork lookup after inactivity may be delayed.
- Direct playback still needs real account/session testing.
- Auto and HD use the standard watch route; UHD adds the UHD request option. Do not assume Auto and HD are distinct stream variants without verification.
- Stable signing secrets are needed for reliable in-place APK updates; otherwise CI uses a debug-signed APK.
- UHD availability is conservative: only a confirmed source labelled UHD enables the option; transient failures remain unknown, old schema-1 cache entries are ignored, and generic HLS fallback is no longer labelled UHD. Some genuine UHD delivered only through HLS may therefore not be advertised until resolution can be verified.
- UHD check improvements in progress: focused movie cards in Home/Movies trigger a debounced on-demand check; background scanning prioritises saved titles, newer releases and higher-rated titles and expands from 30 to 60 titles; cached results continue to display immediately and are retained for seven days; duplicate checks are guarded by an in-flight map and checks remain serial.
- Resolver fast path: UHD requests first make a short-timeout HTTP probe for a server-rendered `#download-content` direct MP4 URL. A positively identified UHD MP4 returns immediately without creating a WebView. If the probe times out or finds no direct UHD link, the existing WebView and AJAX/HLS resolver path remains the fallback. This fast path has not yet been runtime-verified against Einthusan.
- Live artwork service validation is defined in `.github/workflows/validate-live-artwork.yml`; APK builds run through `.github/workflows/android-tv-apk.yml`.

## Working agreement
- GitHub source and latest Actions runs are the source of truth.
- Inspect current files, commits and build status before editing.
- Make changes directly in the active development branch, commit them and verify the resulting build.
- Keep feature-branch and main-branch checkpoints distinct until changes are merged.
- Continue from the latest verified checkpoint; do not duplicate completed work.


## Settings and website search correction — 2026-12-07
- Build #568 passed on `feature/live-artwork-service`, but that is compilation/package verification only; Settings directional focus and website result completeness remain unverified on a TV.
- Settings focus correction: route the Settings entry focus requester to the Account item in the left menu, so entering Settings lands on the sidebar; preserve explicit Right-to-panel and Left-to-sidebar handoff. Right/Left handlers now return the actual focus-request result rather than treating any non-throwing request as success.
- Website A–Z/search parser correction in progress: replace fragile nested HTML regular expressions with Jsoup DOM parsing for each `div.block1`, reading the watch link, language, title, synopsis and image attributes; retain explicit page-number iteration and website-reported page count.
- Validate the next APK build before asking for device testing. On Tamil A, the live Einthusan page currently reports 343 results over 58 pages; do not claim the app returns all results until this is confirmed.


## Account session investigation build — 2026-12-08
- Commit `66c24b7f65ba96afafc8f28a5c88b889b1f8c2f6` improves sign-in diagnostics on `feature/live-artwork-service`; no updater files were changed.
- Session restoration now treats the `sid` cookie specifically as the active-session indicator instead of treating any unexpired cookie (including CSRF/tracking cookies) as proof of sign-in.
- Account/login HTTP diagnostics now record only cookie names sent and cookie names received, HTTP status, redirect destination, and whether an active `sid` remains after the response. Cookie values, passwords and page contents are never logged.
- The existing Settings > Sign-in Diagnostics screen exposes the diagnostic report. This build is for diagnosis; it does not establish whether Einthusan revokes concurrent sessions. Do not claim a fix until the user tests the APK and supplies the diagnostic report after a sign-out.


## Future idea: secure automatic re-login — 2026-12-08
- User-approved idea to consider after the current account-session diagnostic build has been tested: optionally store Einthusan login credentials securely on-device using Android encrypted storage, then automatically re-authenticate at app startup only when the existing saved session is confirmed invalid.
- Intended flow: normal manual sign-in once; store credentials encrypted; validate existing session on startup; if invalid, attempt one automatic login; if login is blocked/rejected or requires CAPTCHA/extra verification, fall back to manual sign-in.
- Requirements: opt-in setting; never log credentials or include them in diagnostics; no repeated login on every launch when the session is still valid; clear stored credentials on explicit sign-out; handle network errors separately from confirmed invalid sessions.
- This is a proposal only, not implemented. First test the session diagnostics build and determine whether Einthusan is expiring/revoking sessions before deciding whether to implement.


## Search result focus styling — 2026-12-08
- Commit `e6a6a2095146cbdd44bcc78b2e668496cfb1a084` updates Search page movie result tiles to match the Settings sidebar focus treatment: Einthusan red focused background (`#E50914`) with a 2dp white focus border; unfocused tiles retain the dark surface and subtle border.
- Build/device verification is pending; confirm remote-control focus appearance on TV after installing the resulting APK.


## Featured hero trailer and synopsis polish — 2026-12-08
- User-reported issues: newer Fire TV Stick 4K Max shows the trailer preparation overlay longer than expected; compact synopsis is truncated despite apparent banner space; featured action label should be Watch Now; inline trailer should stop when focus leaves the featured hero; synopsis transition should be a simple fade rather than a line-by-line reflow.
- Commit `cede3eea8f1aedeb4abf69cfd68301f5d213858b` updates `MainActivity.kt`: inline trailer now starts after hero focus and is cleared/disposed when focus leaves; synopsis compact width changes without an animated width reflow; compact synopsis limit increased from five to eight lines; compact/full-width synopsis use short fade transitions; primary action renamed Watch Now.
- Commit `26d2cf4b7d0f4d77a6a1bbca5d27afccb0f33853` updates `FeaturedYouTubeTrailer.kt`: Fire TV 4K Max models AFTKA/AFTKRT use a shorter playback-confirmed reveal threshold (0.75s progress and 1s estimated buffered-ahead); older Fire TV sticks retain the conservative threshold.
- APK builds #656 and #657 are queued/running for the two sequential commits. Build #657 includes both changes and is the final validation target: https://github.com/Vijaye82/EinthusanTV/actions/runs/48177392368
- No updater code was changed. No merge to `main` was made. Actual focus exit, trailer teardown/re-entry, 4K Max reveal timing and synopsis layout still require device testing after installing the successful APK.


## Account subscription label parsing — 8 December 2026
- Fixed the sign-in success path so it extracts and populates the subscription label immediately, matching the later account-refresh path.
- Improved subscription extraction for Einthusan's div-based/mobile account layout: when the Subscription/Expiry table is absent, the parser now checks the visible Payment History section and reports Premium only when that section explicitly contains a Premium entry.
- This addresses the observed mismatch where the app displayed “Lifetime membership” from the expiry text but showed “Not shown by Einthusan” for the subscription label.
- Source commit: `06c84a50a9d60834273a3005eaf66d5a181b2f13`. Android build and physical account-screen validation pending. No updater code changed; no merge to `main`.


## Alphabet search pagination recovery — 8 December 2026
- Investigated the TV report that an alphabetical search showed 30 movies when the Einthusan results page indicated 61 results.
- Confirmed Einthusan's public results pages use a numbered `page=` query parameter and expose a total page count in text such as `Page 1 of 11 (61 results)`. The app already detects that page count and parses all result pages.
- Identified a failure mode in parallel page loading: one page exhausting its retry attempts threw from a child coroutine, cancelling the overall search while leaving previously published partial results visible as if complete.
- Updated `CatalogRepository.kt` so page outcomes are collected independently, each page gets four parallel attempts, and failed pages are retried sequentially with backoff before the search can complete. A page that still cannot be loaded now fails explicitly rather than silently returning the partial set.
- Source commit: `842940c84af5472846d80a25141422de7b65de0e`. Build and TV validation pending; no updater code changed and no merge to `main`.


## Alphabet result release-year metadata — 8 December 2026
- Reviewed the user's TV photos: alphabet result cards and the selected movie detail panel both show the release year as unavailable (for example, `36 Vayadhinile`). The detail screen receives its year from the same `Movie.year` field populated by the catalogue search parser, so the issue originates upstream rather than in the two UI labels.
- Expanded the Einthusan results-card parser to inspect the selected card's visible text, link/image labels, `data-year` and `data-release-year` attributes, and semantic date metadata (`time[datetime]` / `itemprop=datePublished`). It deliberately avoids broad page ancestors to prevent accidentally assigning a neighbouring movie's year.
- Source commit: `831ccd29c7b17ceadc692550d5cc94de119afc7a`. Build and on-device validation pending. This improves year extraction when Einthusan exposes the metadata in its card markup; if a title still has no year, next step is to inspect its public movie page / metadata source and add a reliable fallback. No updater changes; no merge to `main`.


## Correct latest account payment-history plan and expiry — 8 December 2026
- User supplied the official account page URL and screenshot showing the latest Payment History transaction as Subscription `Three Years` and Expiry `in 1 year`. The older transaction appears above it, so the latest row must take precedence.
- Root cause: subscription extraction incorrectly required the plan name to contain the word `Premium`, so it discarded the actual `Three Years` value. Expiry extraction also searched for a Premium row and could fall back to an older transaction's lifetime wording, producing the contradictory app display.
- Updated the table parser to read the subscription value from the newest non-empty Subscription row regardless of plan wording, and to take the expiry from that same newest plan row. The UI now consistently labels the value as `Expiry:` and strips internal wording prefixes, so the shown value should be `Expiry: in 1 year`.
- Commits: `e60ea324236a7e4188a112d89c77def68c2ed567` (latest plan/expiry parser), `97ad1eb308a61b9a1f39d726cb0de0764f7750e1` (account expiry UI).
- Build and on-device validation pending. The live account URL was not directly readable by the web retrieval tool; implementation is grounded in the user's screenshot and the existing account HTML parser. No updater changes; no merge to `main`.


## Reveal featured trailer immediately on Fire TV Stick 4K Max — 8 December 2026
- User clarified that the trailer does eventually appear/play; the problem was that the app kept the black `Preparing trailer…` cover visible too long after the video had started rendering.
- Updated `FeaturedYouTubeTrailer.checkPlaybackReadiness`: on Fire TV Stick 4K Max models (AFTKA/AFTKRT), the first actual YouTube `PLAYING` state now immediately marks playback ready, unmutes, and calls the reveal callbacks. It no longer waits for the loaded-fraction/buffer-ahead threshold on those models.
- Older Fire TV sticks and other Android TV devices retain their existing conservative playback/buffer confirmation thresholds.
- Commit: `187f298fbf017b2e0b197d8ae524a310850e3053` — `Reveal featured trailer immediately on 4K Max playback`.
- Build and physical 4K Max validation pending. Existing queued account-screen build #662 was still pending at time of this change; new source push should queue a fresh APK build. No updater changes; no merge to `main`.


## Session persistence hardening after user-reported sign-out following app update — 8 December 2026
- User's sign-in diagnostics photo confirms successful login and account requests (HTTP 200), with `sid` and `tid` cookies received and an active SID. At the time shown, the SID expiry was approximately 11.5 hours and TID approximately 30 minutes. The screenshot does not establish whether a later app update cleared preferences or Einthusan invalidated the server-side session.
- Investigated build #662: it failed before APK packaging because Maven Central returned HTTP 429 Too Many Requests resolving `org.jsoup:jsoup:1.14.3` and `com.pierfrancescosoffritti.androidyoutubeplayer:core:13.1.0`. This was dependency repository rate limiting, not a Kotlin compile error; no APK was produced by #662.
- Hardened `EinthusanAccountRepository`: changed encrypted cookie persistence from asynchronous `apply()` to synchronous `commit()` when cookie values, names, or refreshed expiries change; explicit sign-out now also commits the clear. `currentState()` now derives the signed-in flag from the restored active `sid` cookie rather than trusting a potentially stale in-memory flag after Android process recreation.
- Commit: `33606418a72f7619907c8ec229cf4a0f2ca05a8c`. Build and device validation pending. The updater itself was not changed. No merge to `main`.


## Numbers# alphabet collection count and label — 8 December 2026
- Verified the user's official Tamil Numbers results URL. Einthusan currently reports `Page 1 of 11 (61 results)`, with 6 titles per page across 11 pages. The official heading is `Numbers #`.
- Root cause of the app's 29 count: after correctly requesting the website's `find=Numbers` collection, the Alphabet UI applied a second local filter requiring the first visible character of each title to be a digit. Einthusan's Numbers# collection is broader (it includes hash-prefixed and other catalogue entries), so that extra filter removed valid website results.
- Removed the client-side digit-only filter for query `#`; the screen now trusts the server-returned Numbers collection. Renamed the button from `Numerical` to `Numbers#` as requested.
- Commit: `fe12089f8b78d08f70f5f9c4ae6f6f11c25c4e2c`. Build and TV validation pending. No updater changes; no merge to `main`.


## Restore Search context after opening a movie — 8 December 2026
- User reports that selecting a movie from Search and pressing Back returns to the Search start menu instead of the exact results view they left.
- Root cause: `SearchPage` held `selectedOption` and `alphabetPage` in local `remember` state. Opening details replaces/disposes the SearchPage composable, so these values reset on return. The shared content `ScrollState` was also explicitly reset to zero when details opened.
- Hoisted Search sub-screen selection and alphabet pagination into `EinthusanTvApp`, so Alphabet/Numbers#/other Search modes remain selected while details are displayed. Search selection now records the shared scroll offset before opening details; the existing details entry animation can start at the top, then Back restores the previous search scroll position. Existing per-movie `returnFocusKey` focus restoration remains in place.
- Commit: `f12a1364948fd5db6bdcc6c94b98fdfd6e6714af` — `Restore search results and position after movie details`.
- Build and TV validation pending. No updater changes; no merge to `main`.


## Account subscription and expiry parsing correction — 8 December 2026
- User's TV screenshot still showed `Subscription: Premium` and `Expiry: Lifetime membership`, while the previously supplied signed-in Einthusan account screenshot showed the latest Payment History row as `Free Three Years` with expiry `in 1 year`.
- Root cause in the parser: when it failed to recognise the payment-history table, it fell back to searching broad profile text for the word `Premium` and lifetime/expiry terms. That could report an old plan or account/profile text rather than the latest purchased plan.
- Replaced those unsafe fallbacks with a single latest-payment-row parser. It scopes parsing to the Payment History section, locates the Subscription and Expiry table columns, selects the latest non-empty transaction (the site displays oldest first), and derives both labels from that same row. If the actual row cannot be read, the app now shows that Einthusan did not provide the value rather than inventing Premium/Lifetime.
- Commits: `539c407ccb581e830d03a166c9da6a4270373d7e` (parser), `26c1728fb869b459f173ad3322d3791cb66493f5` (HTML expressions), `980e92a88bf97344d199018c260d6df07c7a6f4d` (expiry matching), `94e90a7b2452b30f5e420beb275f21b1b8b46284` (final raw-regex correction).
- Preview build for final parser commit: #669, currently queued at handover. Build and live-account validation pending. The authenticated account HTML is not available to automated repository checks, so confirm on the TV after installing the preview. No updater changes; no merge to `main`.

- Follow-up build check: Preview #666 exposed four Kotlin compile errors in the Search state-hoisting change because two letter-selection handlers and the pagination controls still assigned to the now-hoisted read-only `alphabetPage` parameter. Updated all remaining mutations to call `onAlphabetPage(...)` instead. Fix commit: `456f8a1c34696b07687fbe7755e2dd45a8f4570e`. The next preview run will validate both the Search restoration and account parser changes together.


## Account page refresh on entry — 8 December 2026
- User diagnostics showed only cookie-storage events because account verification was performed at app launch, not when the Account section was revisited. Settings > Account now triggers a fresh `currentState()` request each time the section is selected, so the membership parser runs when the user opens Account and its diagnostic result is recent and visible.
- This is a diagnostic/refresh correction only; it does not yet fix the membership parser itself or claim subscription/expiry values are correct. Next test: open Settings > Account, then View sign-in diagnostics and inspect the new `account membership parse` event. No updater or playback code changed; no merge to `main`.
- Source commit: `abac892d9f39b4a08aa0029cec88e0a9289f2912`. Android build and TV validation pending.


## Payment History parser robustness pass — 8 December 2026
- User supplied a clear screenshot of the signed-in `/account/?lang=tamil` page. The latest green Payment History transaction visibly shows Subscription `Free Three Years` and Expiry `in 1 year`; older transaction is above it and must not be used.
- Reworked `latestPaymentHistoryRow` to scan individual HTML tables for a header row containing Subscription and Expiry instead of slicing the page at the first literal “Payment History” occurrence. Header matching tolerates surrounding labels/markup, and the parser takes both fields from the same latest row only when both values are present. No profile-wide Premium/Lifetime fallback is used.
- Corrected the relative-expiry regex escaping. Source commits: `cf80eb5b2d946e315a9684b0e4b7c53c79fc2b0b`, `bcc80eb572d9620c380a75cf8d07ab41dbeef4d1`. Build and live TV validation pending. The account page is authenticated, so its raw HTML is not available for automated inspection; the screenshot grounds the expected values. No updater changes; no merge to `main`.


## Settings left-menu vertical spacing — 9 December 2026
- User's latest TV screenshot confirms the left Settings options still occupy only the upper part of the panel. Updated each of the eight menu entries to use equal available vertical weight, with a 32dp minimum height, so they distribute down the panel instead of leaving a large empty gap. Existing D-pad ordering, focus requesters, and Back to Home placement are unchanged.
- Source commit: `e073514e2a68eff0126e041bd53f4f1e0993a53d`. Build and Fire TV visual validation pending. No updater changes; no merge to `main`.


## Search catalogue persistence and completeness validation — 9 December 2026
- User approved a reversible search/catalogue experiment. The active branch is `feature/live-artwork-service`; no changes to the updater and no merge to `main`.
- Added a lightweight JSON metadata cache in the app's no-backup files directory. It stores only completed search collection metadata (IDs, titles, language, year and available text/metadata); poster images remain remote and are still loaded on demand by the existing image loader. Cache expires after seven days and is bounded to 40 query collections / 8 MB.
- Search now displays a previously completed cached collection immediately while it refreshes. For a first-time query, it waits for the complete result instead of publishing page-by-page counts that can look final and fluctuate. Cache writes happen only after every page has loaded and the unique movie count matches Einthusan's advertised result count.
- Tightened card extraction to prefer the nearest `.block1` movie-card wrapper before generic ancestors, preventing a parent grid/container from supplying another card's image/title. Added diagnostics for advertised count, page count, per-page parsed count, and final unique count. A mismatch fails explicitly and is not cached.
- Live public Tamil Numbers# listing currently reports 61 results across 11 pages (checked 9 December 2026). The first acceptance test is to install the preview, open Tamil Numbers#, verify all 61 appear, leave and return to confirm the cached count appears immediately and stays stable, then repeat after app restart. Also check that Search remains responsive and the APK size is not materially increased.
- Source commits: `56929c2cb4570ce6f1fddaea2049273ddac05afb` (cache), `d783776ba2db5e67777bdf8df4bdaaf52a400471` (cache/completeness integration), `d26dedce132037aefd05401ddee2721be4625efe` (only publish completed snapshots), `8cdfcfeb033f214c5304db954ea51be5431f9e2b` / `1fb39778b477284c163b92c4585374e200aea230` (app wiring), `a75632ee3340c7bc18d681883b742efa394b6228` (count regex), `057899bc9a32a73aba38250abd00b86f406b9902` (cache visibility).
- Build and TV runtime validation pending. Rollback plan: revert the catalogue experiment commits on this feature branch only if the Fire TV test shows a regression; do not merge to `main`.


## Alphabet page validation follow-up — 9 December 2026
- User tested preview build #682 and supplied a screenshot from Tamil Alphabet A. Einthusan reports 343 titles over 58 pages; the app extracted only 205 and correctly rejected the incomplete result rather than caching it.
- Independently opened the live official listing: page 1 explicitly says `Page 1 of 58 (343 results)`; page 2 explicitly says `Page 2 of 58` and has six movie cards. This confirms the advertised count/page total are genuine and the request format `?alpha=A&find=Alphabets&lang=tamil&page=2` works in the browser.
- Likely failure mode to test: one or more HTTP 200 responses for later pages may be stale/challenge/empty responses and are being treated as successfully fetched pages. Added page-marker validation (requested page must match returned page) and rejection of empty movie pages so the existing retry/fallback logic retries them rather than silently accepting them. Added returned page number to diagnostics.
- Source commit: `b56489facdec93d7f1589b29e87058c3e0e106e9`. Build and Fire TV test pending. Do not claim fixed until the 343-title A collection completes and is confirmed on device. No updater changes; no merge to `main`.


## Settings Account Up navigation — 9 December 2026
- User reports pressing Up from Account does not return to Home in the top navigation. Inspection found the Settings right/detail panel only handled Left (back to the selected left-menu section); it had no explicit Up destination. The top navigation's Home FocusRequester is now passed into SettingsPage and the right panel routes Up to it. Left/right section navigation and left-menu Up/Down ordering remain unchanged.
- Source commit: `874f546a0c6446c04eb1f1d295b0fa455a750cba`. Build and Fire TV remote validation pending. No updater changes; no merge to `main`.


## Known-good Alphabet search checkpoint — 9 December 2026
- User-tested Fire TV screenshots now confirm Tamil Alphabet/Numbers search can return the correct **61 movies** for Numbers# and render a populated poster row. Opening a result also shows a poster and a working trailer. This is the first user-confirmed working search/count baseline; preserve it.
- Current tested baseline includes the catalogue cache/completeness work through `b56489facdec93d7f1589b29e87058c3e0e106e9` (and preceding cache commits `56929c2cb4570ce6f1fddaea2049273ddac05afb`, `d783776ba2db5e67777bdf8df4bdaaf52a400471`, `d26dedce132037aefd05401ddee2721be4625efe`, `057899bc9a32a73aba38250abd00b86f406b9902`). Build #683 passed. Build #684 passed with the separate Settings Up-to-Home navigation change (`874f546a0c6446c04eb1f1d295b0fa455a750cba)); the current branch tip is `3ee87debbcf05e10fc2703b40aa918b922d5630e` including this status note.
- Known remaining search metadata issue from user's screenshots: search cards now show posters but not year; movie detail page has a poster and working trailer but year is absent. Do not alter the successful page traversal, deduplication, completeness check, cache publication, or count handling while investigating metadata enrichment. Make metadata extraction additive and independently fall back to the existing detail-page lookup.
- Rollback checkpoint: retain the current branch tip / the above search commits as the known-good search baseline. If a future metadata change breaks search counts, posters, or result navigation, revert only that metadata change to this baseline. Do not revert the successful catalogue/page-validation commits. Do not merge to `main`.
- Separate outstanding items: account Subscription/Expiry extraction still displays “Not shown by Einthusan”; Settings left-menu spacing remains unresolved; Account Up-to-Home navigation source change is in build #684 and awaits user remote test. Existing app updater must remain untouched.

## Search speed and release-year metadata improvements — 9 December 2026
- User requested the missing year metadata and faster search, while preserving the user-verified 61-result Alphabet/Numbers search baseline.
- Search now treats a fresh completed query cache as authoritative and returns it immediately without re-downloading all website pages. The cache remains local metadata only; poster files still load on demand. Cache key namespace bumped from website-v2 to website-v3 so older entries missing metadata are refreshed once rather than reused indefinitely. Cache freshness remains seven days.
- First-time catalogue fetch now publishes the first page immediately, then progressive snapshots every four completed pages while the UI's existing loading indicator remains active; the final advertised count is still validated before a completed collection is cached. Bounded page concurrency increased from 2 to 4. No unbounded request burst; existing retries/page-marker validation remain.
- Year extraction now checks the nearest ancestor containing exactly one Einthusan watch link and a year, in addition to the existing poster-card and metadata attributes. This targets the visible year/language line that can sit outside the .block1 poster wrapper while avoiding borrowing a neighbouring film's year.
- Source commits: cbf7dbaade9778dc93ccaa516081fb4da0f8d3b7 (fresh-cache fast path, progressive first-page results and 4-page concurrency), 44eddc5828e982928eb0e997004b944575aa31a0 (metadata ancestor year extraction), 272707d8a2a4a31aa7ee2c7701720b6450fe2d4d (regex correction). Build and Fire TV validation pending.
- Preserve user-confirmed baseline from commits documented in Known-good Alphabet search checkpoint. If this additive change regresses search counts/posters/navigation, revert only these search speed/year commits, not the catalogue completeness/page traversal fixes. No updater changes; no merge to main.

## Follow-up from user Fire TV account screenshot — 9 December 2026
- User re-tested and reports Subscription/Expiry still show Not shown by Einthusan. Do not claim the account parser is fixed; the Payment History HTML structure remains unconfirmed and prior table-only parser is demonstrably insufficient.
- User also reports Up from the Account item in the left Settings menu still does not move to Home. Root cause confirmed in source: the left-menu key handler ignored Up at index 0 (Account), while the earlier #684 fix covered only Up from the right-hand details panel. Updated the left-menu first item so Up explicitly requests focus on the primary Home navigation tab. Source commit: 6f8cf7ea141cfbabffafc0bb9aaf641ba3cc8c42.
- Added privacy-safe Payment History DOM structure diagnostics (element tag/class hierarchy and row/cell counts only; no transaction text, names, cookie values or credentials) to the existing account troubleshooting report. This is intended to identify the actual markup before another parser change is attempted. Source commit: c5b83e8a4c8f9a68b1d7cfab37fef17ff741b823.
- Next: wait for CI on the two commits. Then ask user to test Up from left-menu Account on the resulting build. For account fields, use the new structure diagnostics to target the live DOM instead of guessing at another HTML table parser. No updater changes; no merge to main.
## Alphabet metadata and movie-detail presentation follow-up — 9 December 2026
- User supplied matching app/website screenshots for the final Tamil Alphabet A entry, Azhagu Kutti Chellam. The app reaches the correct final entry/count (343), but the result card has no poster/year; details title is visually truncated to Azhagu Kutti; the website has a trailer link but the app trailer did not play. User also requests no empty trailer border when no trailer exists and a brighter right side of the detail backdrop.
- Preserved the existing catalogue pagination, deduplication, completeness validation, and cache publication logic. Bumped only the completed-search cache namespace from website-v3 to website-v4 so older cached entries without newly extracted metadata cannot mask parser improvements. Broadened recognised lazy image attributes for poster extraction. This forces a one-time fresh catalogue scrape; poster/year extraction still requires user verification.
- Movie details title now allows up to three lines at a slightly smaller size so long titles such as Azhagu Kutti Chellam are not clipped. Trailer outline/player surface now appears only after a real trailer ID is found; no trailer leaves no empty bordered box. Reduced the dark overlay opacity across the detail backdrop, especially on the right.
- Added direct trailer discovery from the film's own Einthusan watch page, parsing YouTube embed/watch/youtu.be links. Movie detail and featured trailer lookups now prefer that official page link before the existing artwork-service fallback. This is a new source path and is not yet proven against the supplied film until a successful build and TV test.
- Source commits: 0ebf8b39a14b5535fbb454a2771a4da0bd12a2e1 (detail UI), e86573bfacc917fddc3d09cec6f744e995187b5c (fresh metadata cache + poster attrs), 4601c6e46763f6a306d236e3d801fdebe92b4c09 (website trailer lookup), 315b1b5f16d7e179975dab320d712f1adb93aee3 (use website trailer lookup).
- Important: do not claim missing search posters/year or official trailer playback fixed until tested on Fire TV. If the direct watch-page parser does not find the trailer, inspect the exact page markup and/or trailer diagnostics rather than guessing. No updater changes; no merge to main.

## Account payment-history parser follow-up — 9 December 2026
- Reviewed the latest Fire TV sign-in diagnostics supplied by the user. The account request returns HTTP 200, the session is confirmed active, and the page contains Payment History and Premium markers.
- The diagnostic identifies the actual non-table layout: `div.payments` containing `ul.table` / `li` / `th` / `p` elements. The parser detects exactly one subscription label and one expiry label, but still returns no complete payment-history record.
- Updated `EinthusanAccountRepository.kt` to look for a value later in the same list item and in the next list item, in addition to the existing adjacent-sibling logic. This specifically covers the observed list-based layout.
- Commit: `e682425af154229a8956bf9c33440f399ec2d206` (`Handle Einthusan div-based payment history values`).
- Physical TV validation is pending. Do not claim subscription/expiry extraction is fixed until the user verifies the displayed values. No updater changes; no merge to main.
- Build #721 completed successfully for the parser change and published preview release `preview-721`. APK: https://github.com/Vijaye82/EinthusanTV/releases/download/preview-721/EinthusanTV.apk. This confirms compilation/package creation only; actual subscription/expiry extraction still requires TV verification.


## Consistent movie-card title layout — 9 December 2026
- User approved a shared two-line title layout to prevent longer movie names from pushing metadata lower than neighbouring cards.
- Updated the shared `MovieCard` used by the catalogue grid to reserve a fixed 26dp title area (two 13sp lines), retain the existing 11sp bold font, and truncate overflow with an ellipsis. Card dimensions, poster rendering, focus animation, remote navigation, progress indicator and quality badges are unchanged.
- Commit: `ff46f3571df4b002c79fecc73580c21e14d0c0d4` (`Reserve consistent two-line movie card titles`).
- Build and TV visual verification pending. No updater changes; no merge to main.


## Settings navigation icon treatment — 9 December 2026
- User requested removal of the rectangular grey tile behind the top-right account/settings icon, with a matching grey-blue circular outline only while focused.
- Updated shared `NavButton`: Settings icon now has a transparent background, a 48dp circular target, and a 2dp `#43536A` circular focus ring. Other navigation buttons retain their existing filled treatment and focus behavior.
- Source commits: `dad33a8f21598668b417297439cde43baaa750d0` and `f39ddf81e291eb4085b4049f774be6c585f9d281`.
- Build and TV verification pending. No updater changes; no merge to main.


## Movies discovery / A–Z browsing fixes — 9 December 2026
- Reviewed user video (53.8 seconds). The category tiles needed a clearer focus state; the Alphabet screen used a separate Back chip and two rows of letters; paging triggered another catalogue search and cleared the grid; visible-page poster metadata was not consistently recovered.
- Updated discovery category focus with a white 3dp focus outline, red fill, subtle scale and shadow.
- Alphabet now has no in-screen Back chip; its subtitle reads “Browse [language] movies by letter”. The #/A–Z controls share one compact horizontal row to the right of the Alphabet heading.
- Pagination retains the complete result set while refreshing metadata for the newly visible page. A genuine search-criteria change still clears stale results, so switching letters does not show the previous letter's films.
- Search poster recovery now checks the Einthusan movie page, then the artwork service for any still-missing poster on the visible page; recovered URLs are written back to the correct per-language search cache.
- Commits: `9ac504e` (layout/pagination), `3c44cc2` and `af37902` (poster recovery/cache), `92f94db` (focus styling), `3a78b14` (alphabet branch correction), `704eb2c` (criteria-aware result retention).
- Build and TV verification pending. No updater changes; no merge to main.


## Build failure follow-up — 9 December 2026
- Runs #725–#732 all failed at `:app:compileReleaseKotlin` in `MainActivity.kt`; no APK was published from these runs.
- Reviewed the job logs. Early runs exposed missing `CircleShape` references and a malformed settings-button modifier argument. Intermediate commits also briefly introduced an unbalanced Alphabet/SearchPage block, producing cascading unresolved composable errors.
- The current #732 log narrowed the remaining compiler failure to the missing `CircleShape` import. Added `androidx.compose.foundation.shape.CircleShape` in commit `8a2749d`.
- Next build must be green before releasing/testing this set of changes. No updater changes; no merge to main.


## Account Payment History extraction follow-up — 9 December 2026
- User-provided TV diagnostics confirm the account page has a Payment History section rendered as `div.payments` / `ul.table` / `li` / `th` / multiple `p` elements (not an HTML table). The parser found one Subscription and one Expiry label but displayed the neighbouring label as the value.
- Updated the non-table parser to match the label within its own `ul.table > li` item and read the last paragraph in that same item (the bottom value), before using the generic sibling fallback.
- Change committed on `feature/live-artwork-service` as `2fdbc523`; build verification pending. Build #733 passed after the earlier CircleShape import fix.
- No updater changes; no merge to main.


## UHD / 4K shelf badge follow-up — 9 December 2026
- User reports Continue Watching cards still show a blue `UHD` text badge rather than the intended `4K` icon.
- `QualityIndicator` already supported `4K_ICON`, but shelf cards passed the availability label `UHD` directly. Updated the indicator so `UHD` also renders the purple 4K icon; the separate HD badge remains unchanged.
- Commit: `727398a` on `feature/live-artwork-service`; build verification pending. The preceding account parser change is commit `2fdbc52`, with build #734 still running at last check.
- No updater changes; no merge to main.


## Movies navigation return fix — 9 December 2026
- User reports selecting Movies from the Alphabet sub-screen leaves them on Alphabet rather than returning to the Movies landing menu.
- Root cause: `searchSelectedOption` is held above `SearchPage` and was never reset by top navigation. Selecting MOVIES while already on the MOVIES page does not change `page`, so the Alphabet sub-screen stayed selected.
- Top navigation handler now clears `searchSelectedOption` and resets alphabet pagination whenever MOVIES is selected, including when already on MOVIES.
- Commit: `ace5ecc` on `feature/live-artwork-service`; build verification pending. User reports build #735 passed for the preceding 4K badge change.
- No updater changes; no merge to main.


## Distinguish UHD text badge from 4K icon — 9 December 2026
- User tested build #735 and confirmed the purple 4K artwork appears, but noticed every movie previously marked UHD was also converted to 4K.
- Root cause: `QualityIndicator` rendered both `UHD` and `4K_ICON` using the 4K icon. The catalogue parser already distinguishes dedicated 4K artwork badges (`4K_ICON`) from text-based UHD/HD/SD labels.
- Corrected: only explicit `4K_ICON` metadata renders the purple 4K icon; `UHD` remains the blue UHD badge; HD remains orange.
- Commit: `9f6914a` on `feature/live-artwork-service`; build verification pending. No updater changes; no merge to main.


## Account column diagnosis and SD badge confirmation — 9 December 2026
- User confirms account fields remain mispaired: displayed Subscription is "Expiry" and Expiry is "Lifetime membership". Previous parser assumption (last paragraph in each list item) was not sufficient.
- Added a privacy-scoped diagnostic that reports the ordered direct-child labels/values from the Payment History `ul.table` list (short text only; no account name, cookies, credentials, transaction IDs or full page text). Use this to identify actual heading/column order and the bottom data row before changing extraction again.
- SD is already parsed separately as `SD` and rendered by the grey SD badge; it is not promoted to UHD or 4K. Dedicated 4K remains `4K_ICON`, UHD remains blue UHD.
- Diagnostic change commit: `73d68aa`; build verification pending. No updater changes; no merge to main.


## 4K badge detection refinement — 9 December 2026
- User reports the shelf reverted to UHD for Scene and Jailer 2, despite those titles showing the dedicated 4K badge on the website.
- The existing parser detected 4K only from class names, image asset filenames, or accessible labels. It did not inspect visible text inside the website's own quality/badge element, so it could miss a text-rendered 4K badge and fall back to UHD.
- Added a strict exact-text detector for `4K` / `4K UHD` inside quality/resolution/badge/label elements scoped to the individual movie card. Plain `UHD` is not promoted. This aims to preserve per-title distinction.
- Commit: `84daa91` on `feature/live-artwork-service`; build verification pending. Build #738 passed for diagnostic change. No updater changes; no merge to main.


## Payment History DOM structure refinement — 9 December 2026
- User supplied a clearer photo of sign-in diagnostics. It confirms the Payment History diagnostic currently begins with column headings `Status`, `Date`, `Amount`, `Purchaser ID`, and `Subscription`, but the displayed report is truncated before useful value cells.
- Existing parser's assumption that each `ul.table > li` has a `th` heading followed by value paragraphs is not supported by the diagnostic output. Do not swap fields based on the current partial report.
- Updated the safe diagnostic to report row count and ordered descendant cell tag/text values (shortened), so the next report can identify the actual bottom data row and column positions. It still excludes account names, cookie values, credentials and transaction identifiers.
- Commit: `8d8d5ea` on `feature/live-artwork-service`; build verification pending. No updater changes; no merge to main.


## Einthusan 4K marker source confirmed — 9 December 2026
- User supplied the exact Tamil browse URL. Live page extraction shows Scene and Jailer 2 each have a metadata row reading `2026 Tamil 4K` (with the site's 4K glyph), while other cards show the alternate quality glyph / no 4K text. This is the per-title source marker; the separate "UltraHD Quality" control is only a filter and must not be used to classify titles.
- Root cause in parser: the 4K detector searched the narrow one-watch-link container, while the year/language/quality row can live in the wider one-movie metadata container. It therefore missed the exact `2026 Tamil 4K` marker and fell back to UHD.
- Updated parsing to detect the exact year + language + 4K sequence in the same movie's metadata card, and widened existing badge inspection to that same one-movie card. UHD alone is not promoted.
- Commit: `04d0d143` on `feature/live-artwork-service`; build verification pending. No updater changes; no merge to main.


## Payment History rows now reported compactly — 9 December 2026
- Latest user photo confirms `ul.table` contains exactly three `li` rows and the first row begins with column labels Status, Date, Amount, Purchaser ID, Subscription. The screen cuts off before row 1/2 and before the end of the header.
- Updated diagnostic to compactly show up to four rows and their ordered cell text, while omitting the Purchaser ID column and limiting each value. This should expose the actual data rows without leaking purchaser identifiers.
- Commit: `3f9a0c7` on `feature/live-artwork-service`; build verification pending. No account value extraction changes yet; no updater changes; no merge to main.


## Build #741 failure and correction — 9 December 2026
- Build #741 failed at `:app:compileReleaseKotlin` with one error in `CatalogRepository.kt:497`: unsupported Kotlin string escape `\s`.
- Cause: a regex whitespace pattern was inserted as a normal Kotlin string instead of a raw string. Replaced it with `Regex("""\s+""")`.
- Fix commit: `f78ef1f` on `feature/live-artwork-service`; build verification pending. Build #740 passed the expanded Payment History diagnostic.
- The latest user diagnostics show Payment History has three direct list children and begins with Status / Date / Amount / Purchaser ID / Subscription headings, but the value rows are truncated in the photo. Account extraction remains unresolved; do not change displayed values until the actual value-row/cell structure is visible.
- No updater changes; no merge to main.


## Payment History bottom-row extraction correction — 9 December 2026
- Latest TV diagnostic confirms the Payment History list has three horizontal rows; row 0 contains column labels (Status, Date, Amount, Purchaser ID, Subscription, etc.). This supports the user's instruction to use the bottom row for the actual current values.
- Replaced the incorrect per-list-item heading/last-paragraph parser with row-based extraction: read headers from the first row, values from the bottom row, and map Subscription and Expiry by their header column indexes. Purchaser ID is never read for diagnostics or display.
- Commit: `91d70bc` on `feature/live-artwork-service`; build verification pending. The exact value cells remain to be confirmed by the next successful build/TV test.
- No updater changes; no merge to main.


## Home quality badges and browse focus styling — 9 December 2026
- User's latest TV photo shows Scene and Jailer 2 still displaying UHD on Continue Watching despite the website showing a dedicated 4K marker. Root cause: Home uses the Stremio board feed, which has no Einthusan website quality label, and the UI incorrectly inferred a website badge from the separate UHD stream-availability check.
- Home loading now enriches board-feed movies with the source website's per-title quality marker from the public browse results, matched by language + Einthusan ID. UHD stream availability is no longer used as a fallback badge on Home shelves or Search tiles. A missing website marker now means no quality badge rather than an invented UHD label.
- Updated browse-option and Search focus styling: focus retains the blue card fill and gains a stronger grey outline like the Settings selection. Alphabet letters use the same grey focus outline; the selected letter uses the existing reddish accent for its text and selected background.
- Commits: `bd396be`, `1406454`, `680e2be`, `a33baaa` on `feature/live-artwork-service`. Build verification pending; latest UI commit's Actions run: [#48321522466](https://github.com/Vijaye82/EinthusanTV/actions/runs/48321522466). No updater changes; no merge to main.


## GitHub Actions failure review and compile fixes — 9 December 2026
- Reviewed failed Android TV APK builds #741, #742, #744, #745 and #746 using their job logs.
- #741 and #742 shared one Kotlin source error in `CatalogRepository.kt:497`: unsupported `\\s` escape in a normal Kotlin string. Corrected to a raw regex string; build #743 then passed.
- #744 failed because the Payment History row parser referenced Jsoup `Element` without importing it. #745 added the import, exposing the next compiler issue: Jsoup `Elements.first()/last()` are nullable but were passed to a non-null `Element` function.
- #746 also exposed a separate malformed UTF-8 query-encoding expression in the new Home quality lookup, in addition to the same nullable-row errors.
- Fixed nullable row access with explicit `firstOrNull()/lastOrNull()` guards (commit `b65351c`) and changed URL encoding to `URLEncoder.encode(language, Charsets.UTF_8.name())` (commit `f540f10`).
- These fixes are on `feature/live-artwork-service`; verification is pending in the queued Actions builds. No updater changes; no merge to main.


## Home shelves intermittently incomplete — 9 December 2026
- Reviewed user video: on one Home visit, Recently added contained only one title and Your next favourite was empty; after leaving/reopening the app, Home populated normally.
- Root cause risk found: Home accepted any non-empty upstream catalogue response and overwrote the saved Home catalogue. A transient partial response could therefore replace a fuller cache. Both shelves are derived from the same filtered Home movie list, explaining why they could be sparse together.
- Updated `CatalogRepository.loadHome()` to reject responses with fewer than 20 titles as incomplete.
- Updated Home refresh to retry failed/incomplete loads three times with short delays, preserve the existing cache on failure, and merge fresh results ahead of cached titles instead of dropping cached entries.
- Changes committed on `feature/live-artwork-service`; Android build and TV verification pending. No updater changes; no merge to main.


## Correction to build #751 review and Home cache reconciliation — 9 December 2026
- Re-opened #751's actual compiler log. The failure was in `CatalogRepository.kt` line 62: a Kotlin interpolation had been escaped as a literal `\${...}`, leaving the nested `"UTF-8"` expression syntactically invalid. The earlier note attributing #751 to the Payment History nullable-row fix was inaccurate.
- Corrected the query expression using string concatenation and corrected an escaped interpolation in the Home load-status string.
- Restored the intended Home cache behaviour: show cached titles immediately; refresh from all language boards; only accept a complete snapshot; on success replace the cache so new titles are added and removed titles disappear; on incomplete/failing refresh leave the existing cache untouched and retry.
- The complete-snapshot validation rejects any empty language board and total snapshots under 20 titles. Build #757 is the latest run for the latest source and is pending; no APK is verified yet.


## Latest Home refresh build failures — 9 December 2026
- Reviewed builds #752–#755. #752–#755 all failed at Kotlin compilation in `CatalogRepository.kt` around the Home website-quality lookup's URL encoding. The compiler interpreted the nested `"UTF-8"` string incorrectly and reported `Unresolved reference UTF` / syntax errors. This was a source-code issue, not a Maven/network issue.
- Replaced the encoding argument with `Charsets.UTF_8` in commit `a3e08ebb` to avoid the string-literal issue.
- Build #758 (`48325836445`) is queued for this exact latest commit. Builds #756 and #757 are older commits and remain in progress/pending; do not treat them as verification of latest source. No successful APK yet.
- Home cache semantics remain: cached titles show immediately; only a complete response from all configured language boards can replace the cache; a failed/incomplete refresh preserves old cache and retries. No updater changes; no merge to main.


## 2026-12-09 — Independent movie discovery filters

- Fixed the shared-filter leak between the Movies discovery modes.
- Selecting any discovery mode now clears unrelated year, genre, cast, director, query, and alphabet-page state before showing that mode. Alphabet starts on the Numbers collection; non-Alphabet modes clear the alphabet query and sorting flag.
- This specifically prevents a previously selected Year from silently filtering Alphabet results after leaving the Year screen.
- Code commit: `d82d12bdb34e82fc2da592c289d38d2989157847` on `feature/live-artwork-service`.
- A GitHub Actions run was not yet returned for this commit at the time of this update; build verification is still pending.
- No changes were made to the app updater, and nothing was merged into `main`.


## 2026-12-09 — Restore discovery focus selection and Home quality badges

- User supplied TV photos showing the Movies discovery tiles still used the neutral blue/grey appearance while focused. Focused discovery tiles now use the agreed red selected fill, with the separate light focus outline, scale and shadow retained. Alphabet letter selection remains red, with its independent focus outline.
- Restored a visible quality badge on Home movie cards when the Home feed lacks Einthusan's per-title marker: show UHD only when a positive UHD playback-availability result is confirmed for that title; otherwise show the standard HD badge. If the website provides a specific SD/HD/UHD/4K marker, that exact marker takes precedence. In particular, stream UHD availability is never promoted to the website's dedicated 4K icon.
- Code commit: `4509a148e0fdcb786a1ca47ac67f6e4a45cdceac` on `feature/live-artwork-service`.
- Build and Fire TV verification pending. No updater changes; no merge to `main`.


## 2026-12-09 — Correct agreed discovery focus and remove Continue Watching entries

- Corrected the prior styling change: discovery tiles retain their normal blue fill; focus is indicated by a grey outline only (no red focused fill). Alphabet selection remains the existing red selected-letter state, separate from its grey focus outline.
- Added a small, individually focusable × control at the top-right of each Continue Watching poster. Activating it removes that title's saved watch-progress entry, so it disappears from the shelf and stays removed after relaunch; it does not delete the movie or its My List entry.
- Code commit: `ca5ce075f6e6cce38cfb2201892f841213291200` on `feature/live-artwork-service`.
- Build #761 pending. Build #760 contains the earlier, incorrect red-fill styling and should not be used as the final version.
- No updater changes; no merge to `main`.


## 2026-12-09 — Include search-played movies in Continue Watching

- Root cause: playback progress was saved for any selected movie, but the Home Continue Watching shelf resolved entries only by searching the Home catalogue list. A movie found through Alphabet/Year/Cast/Search that was absent from the Home feed therefore had saved progress but no Home catalogue card to display.
- Watch-progress records now also persist a compact snapshot of the movie metadata (title, language, year, poster/background, Einthusan ID and related display fields). Home resolves each Continue Watching item from the current Home catalogue first, then uses the saved snapshot as a fallback. Existing watch-progress entries remain backward-compatible; new playback updates populate the snapshot.
- Code commit: `7ab890df25a103611f1096d0cb72c87076289aad` on `feature/live-artwork-service`.
- Build verification pending. No updater changes; no merge to `main`.


## 2026-12-09 — Confirm account sign-out

- Both Sign out entry points (Settings > Account and the signed-in state on the Sign In page) now open a confirmation dialog rather than immediately ending the Einthusan session.
- Dialog offers Cancel (dismisses without changing account state/session) and Sign out (performs the existing sign-out operation and returns Home).
- Code commit: `6f9399e869676ab7b1333667ecdac8c10167802c` on `feature/live-artwork-service`.
- Build verification pending. No changes to updater; no merge to `main`.


## 2026-12-09 — Stack all known quality badges on Home movie cards

- Replaced the single quality badge with a vertical stack, highest quality first: 4K, UHD, HD, SD.
- The exact Einthusan 4K marker is kept distinct from the app's UHD playback-availability check. When a title has the 4K marker, the boolean UHD probe is not used to incorrectly relabel that title as UHD; the card shows 4K and HD. Confirmed UHD titles without the 4K marker show UHD and HD. SD is shown when the source metadata explicitly identifies SD.
- Code commits: `57c51bea4de57807a936b3bc28b175e20f301065`, follow-up `1a6e589fd1b450c604dbde14364f2fcd2a23f433` on `feature/live-artwork-service`.
- Build verification pending. No updater changes; no merge to `main`.


## 2026-12-09 — Make discovery-option focus ring more visible

- User supplied a TV photo showing the Movies discovery tiles; the grey focus outline was not sufficiently visible in normal viewing.
- Increased the focused tile border to a clearly visible 3 dp light grey (`#B8C0CA`), retaining the normal blue/charcoal tile fill and existing red option icon/text accents. No red tile fill.
- Code commit: `2dbda164d6c73e0d39b52ffe86e5c5fb77c6858e` on `feature/live-artwork-service`.
- Build verification pending. No updater changes; no merge to `main`.


## 2026-12-09 — Update screen remote Up navigation

- Fixed the Settings > App update focus path when an update is available: pressing Up while Download and install is focused now moves focus to Check for updates. Pressing Up again from Check for updates is left to the existing Settings navigation, which returns to the primary Home navigation as intended.
- Added a narrowly scoped Up-key handler to the update action button; other directions and button actions remain unchanged.
- Code commit: `734b59e20f9ab6d6b78accb7e94043c52bfca5a3` on `feature/live-artwork-service`.
- Build verification pending. App updater download/install implementation itself was not changed; only remote focus navigation was adjusted. No merge to `main`.


## 2026-12-09 — Broaden per-movie 4K badge detection

- User confirmed stacked stream-quality badges now display correctly, but the separate Einthusan website 4K marker is still missing from Home cards.
- Verified the current official Tamil browse page explicitly shows the 4K marker on Scene and Jailer 2 after the year/language metadata. The parser had only inspected one narrow metadata container for that exact text, which could omit the marker when Einthusan places it beside the watch-link wrapper.
- Updated detection to normalize and inspect text from the selected movie's metadata container, watch-link container, and card, while still requiring the explicit year + language + 4K sequence and staying within that individual movie card. This does not treat UHD as 4K.
- Code commit: `ecceb6bec48c720687e732ad7563f142a8c0f5ee` on `feature/live-artwork-service`.
- Build verification pending. No updater changes; no merge to `main`.


## 2026-12-09 — Correct App Update DPAD Up key compilation

- Build #767 failed in `UpdateChecker.kt`: the Compose key event type/key properties were referenced without the required compatible API shape.
- Replaced the faulty comparison with the Android native key event's action and keyCode checks for DPAD_UP. This keeps the narrow focus-navigation behaviour: Download and install -> Check for updates.
- Code commit: `f3beb476a7bcaced9dbd59510efa626a7a0ac8a8` on `feature/live-artwork-service`.
- Build verification pending. Download/install logic remains unchanged; no updater backend changes and no merge to `main`.


## 2026-12-09 — Stronger discovery tile focus visibility

- User tested the prior 3 dp grey border and reported it was still difficult to see on the TV from normal viewing distance.
- Increased the focused discovery tile outline to 5 dp in a much brighter grey-white (`#E5E9EE`), increased focus scale to 1.055x and shadow elevation to 28f. Unfocused tiles retain the subtle 1 dp border and existing blue/charcoal styling and pink icons.
- Code commit: `f84f7c9c51435de4a0329093bd6bf805be6ac391` on `feature/live-artwork-service`.
- Build verification pending. No updater changes; no merge to `main`.


## 2026-12-09 — Replace broken update-screen key event handler

- Build #768 was built from the earlier 4K-parser commit before the remote-navigation correction was in its source, and failed on the old invalid Compose `event.type/key` references.
- Build #769 tested the attempted native-key-event correction and failed because this Compose version does not expose the imported `nativeKeyEvent` extension.
- Removed the key-event listener entirely. The Download and install button now declares an explicit Compose focus-property Up target pointing to the Check for updates button. This uses Compose's focus system directly rather than manually interpreting remote key events.
- Code commit: `48c1e07b65e33fd7c2dda29fe25ca0dc4a59d9b6` on `feature/live-artwork-service`.
- Build verification pending. Update download/install logic unchanged; no updater backend changes and no merge to `main`.


## 2026-12-09 — Keep focus on Download and install when pressing Down

- User reported that pressing Down while the App Update screen's Download and install button is focused moved focus into Settings > Storage.
- Added a scoped Compose focus rule to that button: Up still moves to Check for updates, while Down is cancelled and focus remains on Download and install. Other controls and navigation remain unchanged.
- Code commit: `4c6e4f6f33ef9669049d2203a91b1188835f9f82` on `feature/live-artwork-service`.
- Build verification pending. No changes to the update download/install implementation; no merge to `main`.


## 2026-12-09 — Correct Home 4K metadata source endpoint

- User's latest TV photo confirms UHD and HD badges are present but the website's separate 4K marker is still absent.
- Re-inspection of the live Einthusan Tamil browse page shows the 4K marker as a separate item immediately after each movie's year/language row (e.g. Scene and Jailer 2). The Home enrichment code was scraping `/movie/results/`, whereas the page that visibly exposes the marker is `/movie/browse/?lang=...`.
- Changed Home quality enrichment to parse the public `/movie/browse/` page per language. Existing per-movie 4K detection remains scoped to the individual movie card; UHD is not treated as 4K.
- Code commit: `e9fce4ff09d020ac0053f0c2232e20284cbc7788` on `feature/live-artwork-service`.
- Build verification pending. This change affects only the source page used for Home quality metadata; no updater changes and no merge to `main`.


## Enriched Einthusan listing metadata — 12 December 2026

- User supplied the saved HTML for the official Tamil Numbers results page, demonstrating that each result card contains much richer data than the original audit extracted.
- Updated `tools/einthusan_catalogue_audit/audit.py` to parse the card's dubbed marker, visible quality badges, subtitle marker, synopsis, professionals and roles, release timestamp, rating/comment counts, category ratings, Wiki link and trailer URL. The crawl still uses the same eight languages, 27 filters per language, page pagination, pacing and retry policy.
- Updated `publish_snapshot.py` to write these fields into the existing schema-version-1 catalogue format and compare per-language counts, added/removed listing IDs, changed core fields and changed metadata against the previous snapshot.
- This is an independent catalogue-only change. No Android source, screen, catalogue repository, search, artwork, playback or cache-loader code was changed. The added fields are not consumed by the app.
- Run the audit workflow on `feature/live-artwork-service` and inspect the coverage report and snapshot comparison before treating the enriched snapshot as accepted. `main` and the protected backup branch remain untouched.

## Popularity search regression protection — 15 December 2026

- Added a dedicated fail-closed safeguard for the verified Popularity search layout and remote navigation.
- The guard protects the shared horizontal scroll state for all three period-filter rows, vertically and horizontally centred filter labels, the five-column results grid, compact poster frame with full-artwork Fit scaling, a flexible results viewport, direct Down navigation from the last poster row to pagination, and compact pagination controls.
- Added the guard to the Android TV APK workflow alongside the existing Alphabet, Cast and Rating safeguards.
- Android TV APK run #1291 passed this new Popularity guard, as well as the Alphabet, Cast and Rating safeguards, then built and uploaded the universal APK. The run used the exact current branch head `c4b8e94e8297ea0631f6b23affb757c507129fd6`.
- Physical TV verification remains outstanding. Changes remain on `feature/live-artwork-service`; `main` and the protected recovery branch remain untouched.
## My List banner sizing — 18 December 2026

- Made the collection banner a fixed 104dp height with tighter vertical padding and smaller typography. The saved-count area has a fixed width and uses a stable `SAVED` label, so changing the number of saved films cannot resize the banner or shift its contents horizontally.
- Source commit: `c2c2bfd5536e6294cf0841e3a1a152b57c9b9c9c`. Build and physical TV verification are pending; this is a layout stabilization change only.


## Account profile and payment history parser follow-up — 18 December 2026

- Aligned account parsing with the supplied current Einthusan DOM: Active and Registration values are read from their own labelled profile detail blocks; payment column labels come directly from `.payments ul.table > li.th`; transaction rows are read from the corresponding list items.
- The TV payment table now uses those source-provided headings and shows only the latest three rows. Expiry uses the nested `time[title]` value with the trailing GMT offset removed, instead of the relative text (for example, “in 1 year”).
- Registration displays the source relative value without an added “Registered” prefix. No account email, purchaser ID or IP value was added to project documentation.
- Source commits: `d88b006` (model), `c6083bb` (parser), `eebf349` (UI). CI and physical TV validation pending.


## Composer browse list follow-up — 18 December 2026

- TV screenshot confirms the Composer landing list still reports unavailable while the general movie grid renders. Root cause is in the independent Top Composers extraction path, not the shared movie grid or local poster preview.
- Parser hardening commit `ddd4fe9` now resolves the Top Composers heading by visible text if the expected DOM id is absent, and adds a scoped wrapper fallback for official blank-role `find=Cast` links. It deliberately does not accept blank-role Cast links across the whole page.
- Build and physical TV verification pending; Director parsing and other browse flows are left unchanged.


## Home Continue Watching focus navigation — 18 December 2026

- Resolved the Continue Watching list once and reused that same list for both the featured hero's Down-focus destination and the Home shelf rendering. This removes the previous mismatch where hero navigation checked only catalogue IDs while the shelf also accepted saved movie snapshots.
- Source commit: `7e23a10318bdb79352666e81d14d1b8f592431ab`. Android TV CI and physical D-pad verification pending; no device behaviour is claimed as verified.


## Circular Composer and Cast portraits — 18 December 2026

- Composer and Cast portrait shelves now use the same circular image and image-level focus/selection ring as Director. Person labels remain below the image. Cast focus callbacks and browse selection behaviour are retained.
- Source commit: `6e7312ac9fa4b894a778eebd8f3d8768c9fc9197`. Android TV CI and physical TV visual/focus verification pending.


## Account DOM parsing follow-up — 18 December 2026

- The user's supplied DOM screenshots identify `section#PGAccount > section#content > .wrapper > .profile` and `.payments > ul.table > li.th/li.flex` as the source structure. Updated the account parser to anchor on that mixed-case account section, resolve its nested content/profile, locate the payment list under `.payments`, and prefer `<time title>` values for payment date/expiry while stripping the GMT suffix.
- Active and Registration continue to be read from their own labelled detail blocks (including nested `<time>` text); the UI's membership summary remains only a fallback when Active is absent.
- Source commit: `be0939c31d3cda00991d17ddf8008badd58719e2`. CI and physical TV validation pending.


## Account parsing and Cast guard follow-up — 18 December 2026

- Account parser source commit `be0939c31d3cda00991d17ddf8008badd58719e2` is in CI run #1468, which failed before compilation because the existing Cast regression guard still expected the previous rectangular 72dp tile. The guard is updated in `40a0d932598dd61e62c8e0992ab61ee87034fd9d` to assert the intended 62dp circular portrait layout while preserving its other Cast behaviour checks. Fresh CI pending.


## Alphabet and Year audit enrichment — 22 December 2026
- Added `CatalogueDatabase.findByMovieIds`: a language-scoped, chunked SQLite lookup for bounded live result pages, exposed through `GitHubCatalogueStore`.
- Alphabet and Year/Decade result publication now enriches matching live Einthusan cards from the installed daily audit index. Exact language + Einthusan movie ID matching is used; missing rows leave live metadata/artwork intact.
- Existing live Cast filmography and Rating enrichment now share the batched lookup, removing the previous one-query-per-movie pattern.
- The website remains authoritative for result membership, IDs, ordering, totals and pagination. Text Search, playback and watch-page resolution are not changed.
- Commits: `205698de` (database), `2e61f00b` (store), `b5ad6dba` (UI).
- Android TV APK run #1774 ([workflow](https://github.com/Vijaye82/EinthusanTV/actions/runs/51140410278)) is the latest confirmed successful APK build. It used source commit `2e61f00b6aac5f526bb4fea11a6509a817df49eb`; artifact `EinthusanTV-universal-apk` ID `17582498837`, 28,478,576 bytes, SHA-256 `7528809ca8a929b4373a5b5dd5e0ab6eb9483f9facd10f517e3545320960f8bd`, expires 21 January 2027. Runs #1775–#1779 all failed at the stale Rating regression guard before compilation/packaging. Guard repair commit `3203858c9de24bbd7416513a03dad23d81963609` updates the assertion to the shared scoped `useAuditEnrichment` + batched `findByMovieIds` path; a fresh successful CI run for this fix is not yet confirmed. Do not distribute the Alphabet/Year-enriched APK until full CI passes. Physical TV verification remains outstanding.


## Authoritative playback-quality rule — 23 December 2026
- The only valid quality combinations are `SD`, `HD`, `HD + UHD`, and `HD + 4K`. `SD` is mutually exclusive with `HD`; `UHD` and `4K` are alternatives; `UHD`/`4K` may appear only alongside `HD`.
- The audited catalogue badge is the initial authority. Once the live Einthusan search-page badge resolves for Movie Details, that live badge is the current authority. Playback resolution/probes must never add, remove, upgrade, downgrade, or infer a displayed quality badge.
- Movie Details no longer probes SD/HD/UHD/4K to decide which quality buttons/badges to display. It derives the available choices from the authoritative badge only. Resolver URLs without positive stream identification remain generically labelled, not HD/SD. A requested quality is not proof that the returned URL has that quality.
- Added `tools/guards/check_quality_authority_guard.py` to Android CI to protect the four allowed combinations, prohibit probe-based Movie Details quality discovery, and prevent resolver-request labels from masquerading as verified stream quality.
- Source commits: `8db5767` (Movie Details authority), `cc1d730` (resolver labels), `5609b56` (guard), `e8de1bf` (CI wiring). Android CI and device verification pending. Confirm the exact expected badges on Killer (2026 Tamil dubbed: HD only) and Parasakthi (1952: SD only) on TV after installing the resulting APK.
