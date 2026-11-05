# Independent common integration review — 2026-11-04

**Verdict: REQUEST CHANGES.** Five findings below require Claude correction and independent recheck of the updated hashes. This completes the assigned code review, not integration/security/backend/UI acceptance. Argon acceptance remains pending because the shared Gemini credit pool is exhausted; this Codex review does not replace it.

## Scope, ownership and immutable evidence

- Reviewer: Codex, task `task_39818a59173f`, dispatch `ctx_dc252c957303`; no helper agents, source/test edits, builds, device actions or remote changes.
- Sole report lease: this file; supporting evidence only in test `.cache/common-user-review/`. Source inspected read-only: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (not the concurrently assembled test source).
- Source base HEAD: `652a90d6a5f506c86255c6ab0dd8662a1bde2c7f` plus frozen uncommitted integration. A HEAD alone does not identify these changes.
- Reference: test `.cache/user-reference/42683857a1010b6cbbcd4231a7cce95fde331a1c/source`; pin manifest identifies user commit `42683857a1010b6cbbcd4231a7cce95fde331a1c`, 85 files. No user original was changed or executed.
- Reviewed the common writer's `docs/orchestration/development-2026-11-04/common-user-integration.md`, all feature-common source/tests, core-data common source/tests and theme setting, core-ui additions/compatibility, app manifests/build/dependency/Hilt wiring, MainActivity/AuthHostLogic and the Signup legal callback. Compared imported source with the pin and protected existing APIs with HEAD.
- Full exact per-file SHA-256 values (84 source/config/report files, including resources), pin comparisons and byte sizes: `.cache/common-user-review/source-hashes.json`. Readable import changes: `.cache/common-user-review/pin-differences.diff`. Protected-source comparisons: `.cache/common-user-review/protected-baseline.json`. Artifact hashes and XML suite details: `.cache/common-user-review/artifact-evidence.json`.
- Canonical AGENTS/model-routing/session/shared-skills and implementation/backend-reference guidance read. The historical `development-2026-10-26/work-plan.md` reference is missing in test; the current dispatch supplies the explicit review-only integration scope. Skills used: code-review-excellence (including its two review references), Orca CLI and orchestration for the result handoff.

## Findings

Paths below are relative to the frozen common source root. P1 means high priority; P2 means a required correctness fix. Reachability limits are explicit: commonGraph is currently a debug preview, while the new legal viewer is in the main auth graph.

### F1 — P1: Signup presents example policies as operative legal documents

**Location:** `app/src/main/java/com/dasisiheung/android/MainActivity.kt:132` and `:146`; `feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt:399–429`; related withdrawal copy at `AccountScreens.kt:174` and `:184`.

**Trigger:** From the normal signup Terms step, tap Service/Privacy/Location 보기. The newly wired callback opens DocumentScreen in the main graph, including release. The enum itself says the text is a design example; the screen only displays a title and “시행일 2026.10.01”, with no pending/example indication. It asserts free cancellation until three days before use, a 14-day review deadline, 30-day post-withdrawal retention and no server storage of location. Approved policy text/provenance is not supplied by this integration; the read-only pending-decisions source explicitly leaves retention/cancellation/location policy unresolved. Two withdrawal prompts also still promise 30 days despite the completion screen's wording fix.

**Impact:** The integration promotes fixture policy text into the actual consent flow. This is an observable source-level regression from the previous unavailable-document dialog, not a request to invent missing legal policy. `signupTermsOpenTheirRealDocuments` tests enum mapping only and does not establish that the displayed text is real/approved.

**Minimal fix:** Keep the existing unavailable viewer for unapproved documents, or gate a clearly labelled preview outside the actual consent path; only enable the production callback when approved document content/version is supplied. Remove unsupported retention promises from the remaining account row/dialog rather than choosing a policy. Recheck the three links and navigation back without altering consent state.

### F2 — P2: Pending notification writes are uncaught at both callers

**Location:** `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:126–128` and `:265–267`; `core-data/src/main/java/com/dasisiheung/android/core/data/common/PendingCommonRepositories.kt:52–54`.

**Trigger:** Use the supplied PendingNotificationSettingsRepository with SettingsViewModel or DndViewModel and toggle a notification/DND value. The repository deliberately throws PendingBackendException, but each ViewModel invokes it directly in viewModelScope.launch without a catch or error state.

**Impact:** A supported “backend unavailable” result escapes as an unhandled coroutine exception instead of a controlled screen state (and can terminate the process under normal Android exception handling). Debug Fake bindings conceal this. The current release host does not mount commonGraph, so this is a deterministic defect in the delivered Pending integration seam, not an already observed release-screen crash.

**Minimal fix:** Catch PendingBackendException/ordinary failures in both callers, preserve CancellationException, retain the old settings and expose an explicit unavailable/error message. Add focused tests of the Pending callers; do not turn Pending.update into fake success.

### F3 — P2: Failed or cancelled phone-code requests still report “sent”

**Location:** `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:239–245`; toast/submit callers at `AccountScreens.kt:299` and `:314–328`; Pending rejection at `PendingCommonRepositories.kt:45`.

**Trigger:** Request a phone code with PendingAccountRepository, a throwing repository, or cancellation during the request. runCatching's result is ignored; codeSent is always set true and onSent is always invoked.

**Impact:** The UI claims an SMS was sent, enables code entry and can enable change submission even though no request succeeded. This is specifically false actionable success on the genuine Pending path, not the intentionally labelled debug fixture. Cancellation is swallowed and can call the old screen's success callback after cancellation.

**Minimal fix:** Set codeSent and invoke onSent only after success; keep/reset the correct prior request state on failure, show an unavailable/error message, and rethrow CancellationException. Clear busy in finally. Test Pending, ordinary failure, cancellation and successful resend independently.

### F4 — P2: The replacement photo decoder is not bounded by output pixels

**Location:** `feature-common/src/main/java/com/dasisiheung/android/feature/common/ReportAndSystemScreens.kt:418–429` (especially `:425`).

**Trigger:** Pick a very wide/tall image whose short edge is smaller than twice the thumbnail target. The loop requires both edges to remain above the target, so it stops while the long edge is still huge. For example, applying the actual loop to bounds 40,000×400 and target 312 px gives inSampleSize=1: 16 million decoded pixels, approximately 61 MiB at four bytes/pixel for one thumbnail. Up to ten selected photos per tab can be retained/displayed.

**Impact:** A thumbnail load can allocate a large fraction of the app heap or fail under memory pressure; the “bounded sample size” comment overstates the guarantee. IO dispatch and runCatching do not impose an allocation ceiling. This is a source arithmetic finding; no image/device/OOM experiment was run.

**Minimal fix:** Reject invalid/excessive bounds and choose sampling/output dimensions against a hard maximum decoded pixel/long-edge budget, including extreme aspect ratios; bound simultaneous decodes if necessary. Preserve stream use/close and IO work. Verify portrait, panorama, malformed bounds, unreadable URI and cancellation paths with the source writer's appropriate checks.

### F5 — P2: The new role-aware fixture projection retains another preview account's edits

**Location:** `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt:18–36`, `:39–49`, `:58–65`; `CommonSession.kt:33–37`; singleton bindings at `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt:28–34`.

**Trigger:** In CommonPreviewActivity choose Provider, change the phone or intro, log out, then choose Creator. signOut clears only role; the singleton FakeAccountRepository's state remains. Its projection changes role/loginId/nickname but retains intro, maskedPhone and other profile fields. Even with role null it returns the old profile with only role replaced. Fixture withdraw also reports Accepted without clearing the fixture role.

**Impact:** Account switching appears isolated by role labels while carrying prior preview-account fields into another identity. This is observable fixture-state contamination in the current debug host; there is no claim that a real production member's data has leaked (release uses blank Pending state). A role-only session seam also cannot identify a future same-role account change, so a real adapter will need an account/session scope contract before authenticated data is mounted.

**Minimal fix:** Reset or separately scope the fixture account state on fixture signout/withdraw and preview identity changes; expose a blank profile when no fixture session exists and prevent an in-flight old-scope mutation from landing in a new scope. Test Provider → null → Creator and withdraw, including a delayed edit. Do not substitute a real login/session implementation within this fix.

## Additional observations and coverage limits

- **Fixture nickname update is discarded:** `FakeCommonRepositories.kt:34–35` always overwrites state.nickname with a generated role label, even after `updateProfile` stores a different nickname at `:41`. ProfileScreen then shows a success toast. Preserve a role-appropriate initial/default nickname while allowing subsequent fixture edits; no backend work is needed. This is a debug correctness issue adjacent to F5.
- **Role labels/null handling:** `quickTiles` returns no tiles for null; Provider gets only 받은 신청/채팅 regardless of optional favorites/reviews callbacks. `switchTarget(null)` returns null. Provider empty-chat text offers 내 공간 보기. Pending profile is blank and follows nullable role without manufacturing a Creator. Non-empty chat lists are not gated/cleared on role change (`CommonViewModels.kt:82–92`, `ChatListScreen.kt:111–119`); future account-backed hosting must cancel/clear old scope requests and restored state. Current release has no such data.
- **Logout/switch/withdraw Unavailable:** signOutThen invokes navigation only for Done, maps ordinary bridge failure to Unavailable and rethrows cancellation. Settings routes both logout and switch through it. Withdraw Unavailable/null maps to the unavailable dialog, never the Withdrawn navigation. Session-expired/other-device screens intentionally call the host's login callback directly and depend on the host having invalidated the session; they are not proof of credentials being cleared.
- **Debug/release isolation:** CommonPreviewActivity and common Fake bindings live in app/src/debug; release CommonDataModule binds all six Pending implementations. The inspected compiled release module contains Pending classes and no FixtureAuthenticatedSession/FakeAccountRepository reference. Fake implementation types/Compose preview values still live in library main sources; “not bound by release common DI” is the verified statement, not “no fixture bytecode can exist in release”. Existing release FakeAuthRepository is unchanged and remains a reported limitation.
- **Auth contracts/core-ui compatibility:** Auth.kt, RemoteAccounts.kt, Session.kt and SessionTest.kt are byte-identical to HEAD; hashes are in protected-baseline.json. Existing Components.kt's DsTextField(label, value, …), DsSegmented(selected=…), and ProviderBottomNavigation.kt are unchanged. New names DsInputField/DsPillSegmented avoid the collision; theme retains field/bodyMedium/captionMedium aliases, old color values and system-dark default. Theme differences include added tokens and some letter spacing; visual parity is unverified. Signup's only diff is the optional legal callback and delegation; ordinary default/named vm call sites remain usable (a downstream positional fifth vm argument would need migration because the callback was inserted before vm; no such in-scope caller was found).
- **Theme/host:** SYSTEM/LIGHT/DARK mapping and unknown stored-value fallback are coherent; ThemeModeRepository is constructor-injected as a singleton with application context. MainActivity retains the opaque themed host, startup role gating, preexisting role confirmation/signup routes, adds system-bar style updates and 280/0 ms fades. Theme DataStore IO failure handling/persistence and dynamic changes to the cached reduce-motion setting were not runtime verified. AuthHostLogic correctly maps null roles and Terms/Privacy/Location, but authEntryRoute is a helper, not an installed authenticated host.
- **Navigation/restore:** report/photo ids and query text are Uri.encode'd once and read through navigation arguments/SavedStateHandle; legal/license route segments are fixed enum strings. CommonRoutes.notice(id) inserts an unescaped id, and report kind is raw (documented fixed kind set); special-character notice IDs need a contract/encoding check if introduced. Returning from a legal destination retains the signup back-stack entry/VM in the ordinary graph path. Navigation arg decoding, hardware back, popUpTo pattern behavior, process restoration and dialog restore were not executed; existing tests do not exercise Compose navigation or encoded argument round-trips. Photo/report draft edits are not persisted in SavedStateHandle, so only their route identifiers/metadata are restored by the graph. Provider cold-link redelivery remains the documented host responsibility.
- **Photo URI/IO/cancellation:** both streams are closed with use and decoding runs on Dispatchers.IO. The picker requests ImageOnly; no broad storage grant, URI logging, persisted URI export, upload endpoint or photo bytes are introduced. URI lists are transient VM/Compose state and there is no background upload, so a persistent URI grant is not currently needed. Permission/provider/read errors render no bitmap. Blocking stream/decode operations have no cooperative cancellation checks; withContext prevents delivery to a cancelled producer, but does not prove an in-progress decode stops. No URI permission/device check was performed. Inquiry and photo-record repositories currently receive counts, not image bytes; fixture save/send success is not upload acceptance.
- **Pending versus fixture:** release Pending profile/password/phone/support/photo writes reject and withdraw/logout refuse; notices/chats/FAQ/reports/blocked reads are empty placeholders, not server success. Report on an empty Pending reasons list currently attempts index 0 inside runCatching and lands in Failed; guard/disable submission explicitly when no reason is available. Profile write failure currently has no visible error, and several other imported ViewModels swallow cancellation via runCatching; these remain error/cancellation quality gaps, not evidence of successful server calls. The debug chooser/manifest labels the preview as mock, while success screens use ordinary product copy; keep that classification clear in acceptance evidence.
- **Intentionally outside fixes:** no Creator home/community/activity implementation, OTP/recovery route activation, secure SessionStore implementation, invented endpoint, real chat conversation mapping, or release commonGraph mounting is required by this review. The existing omissions are not independently promoted to review blockers.

## Existing verification artifacts independently inspected

These are artifacts of the writer's previous commands, read-only. No Gradle command, test, install, emulator or ADB command was run by this reviewer, and no build/test command was run in common.

| Module | JUnit cases | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| core-ui | 2 | 0 | 0 | 0 |
| core-data | 53 | 0 | 0 | 1 |
| feature-auth | 32 | 0 | 0 | 0 |
| feature-common | 24 | 0 | 0 | 0 |
| feature-provider | 23 | 0 | 0 | 0 |
| app | 4 | 0 | 0 | 0 |
| **Total** | **138** | **0** | **0** | **1** |

- Parsed all XML suites under common `.cache/build/<module>/test-results/testDebugUnitTest/`; suites are dated 2026-11-04. This is 138 recorded cases including one skip, not 138 executed non-skipped tests. feature-common suites are timestamped approximately 01:33:31Z; other suites approximately 01:29Z.
- Parsed `.cache/build/app/reports/lint-results-debug.xml`: zero Error/Fatal, five Warning entries (OldTargetApi, ObsoleteSdkInt, two IconLauncherShape, SetTextI18n). SHA-256 `55e330809a8317dc0a1727568dd407c34e356aa775cf66159ca56d5e00f8e21e`.
- Existing debug APK: `.cache/build/app/outputs/apk/debug/app-debug.apk`, 53,005,708 bytes, SHA-256 `d115e173858cb9cc0965e030f3872f101ac4a59697a11925b5f1c06c4d768a75`, modified 2026-11-04 01:29:34Z. Existence/hash is corroborating prior assembly evidence, not a reviewer rerun or device acceptance.
- Existing release Hilt generated component references CommonDataModule factories; the compiled `CommonDataModule.class` references Pending implementations. Compiled graph artifact `.cache/build/app/intermediates/classes/release/hiltJavaCompileRelease/com/dasisiheung/android/DaggerDasiApp_HiltComponents_SingletonC.class`, SHA-256 `0aedf04085cf6bd894499de9f9e4ed5e99e0dc15709fa2f78467ff27a4defada`; generated component Java SHA-256 `4671a349d2796cc735630e67036929a445952260816b560ad1b2c9b8098b6058`. This corroborates the prior release graph compile; it does not claim a new release APK build.
- Read-only `git diff --check` in common exited 0. No index/branch changes were made. Existing module `build/` artifacts are older; the writer's `.cache/common-init.gradle` redirects current build output into `.cache/build/`, which is the evidence used here.
- No cryptographically complete input→artifact attestation exists; matching source prefixes, generated bindings and timestamps support the recorded run but do not replace a future recheck after fixes. Writer-reported red/mutation checks were not independently rerun.

## Exact key source hashes

All values below were read from common, not copied test assembly. Complete inventory and pin hashes are in source-hashes.json.

| File | SHA-256 |
| --- | --- |
| CommonNavigation.kt | `4707bb072d2a68811373ab916a3e3e1fbf338273773e592f88bdafa9fdd67213` |
| CommonSessionLogic.kt | `f700215183f554824080702f4f523344a2f02265d0af62250de2df1fd1532de0` |
| RoleLabels.kt | `a311376665f4d8dba7f9e6875716b6ae89aabd39aba45aad4573897bf7e4fae7` |
| CommonViewModels.kt | `0160af0812ca80b87dec25614f4d66aaa29bea2489ad53bb36e67e0f20085f8b` |
| CommonSession.kt | `a112378ff9c9e94f66197fe712a2beeb169dd07a61839d4f71d43109c3e784c4` |
| PendingCommonRepositories.kt | `ac34f405fb235f0b0d3fcd68e09162d4e5d773df83a9c759c01813817227053d` |
| FakeCommonRepositories.kt | `9ff050130b693767bd30dcc8330af10213dfa90bada44bed7ca9de05e9abd406` |
| SupportScreens.kt | `613d12eeab40320297a3de1e49a1ce9dbde0bb668b1a4b692347aa8cb2b2454a` |
| ReportAndSystemScreens.kt | `165769750519fb28431fda064e59a2772cb27b785b5e39cde8191ae92f6f5423` |
| AccountScreens.kt | `63eb78906952eb1746ea31db1e3209a55942a02a0c14c8070067cc138cd56f71` |
| ThemeModeRepository.kt | `e2215b034e9ceb99c5e7e2c64a661fbad1844d1a15bb52241e99d2891243259b` |
| Theme.kt | `52b82ab1ee85b6450339bf7f757f7da9e55988a15d1a12fefb8b6652c005215e` |
| MainActivity.kt | `1a08945aaf60b8d3d1a32a05c66e4a0a63f44b14e31016b29cdaa864b499b680` |
| AuthHostLogic.kt | `b7e6c60ac35156d568a12d0958c9623db317c77df719313099c79f992e16597a` |
| Signup.kt | `7063f1a356fcb10ae47c6b76e4c77274ce2acc26aeb3c006a2cf12d551a16fe5` |
| app debug CommonDataModule.kt | `6a3da7e2e3bfbde46aa2d1c8111244680f9ddbf3cf7c9a41d9baeb00ecf40a13` |
| app release CommonDataModule.kt | `f036bd4bf28e7d067b7f166ce59e8139e923c926f9bde36fe71d56e1ef0c1567` |
| protected RemoteProviderSpaces.kt | `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f` |
| protected RemoteProviderSpacesTest.kt | `7d2597355640e21c22a558da6e52fe2876434ab3d16fc2449b6df380ce3026c0` |

The nine abbreviated integration hashes recorded by the source writer match these full observed values. Independent source fixes/rechecks and Argon review remain outstanding; real auth/backend, Compose navigation, device UI, TalkBack, large text, theme persistence and photo-picker behavior remain unaccepted.

Final freeze check: all 84 inventoried common files remained byte-identical across this review; see `.cache/common-user-review/freeze-check.json`. Source manifest SHA-256: `a8e2a46aaa564b4a3bdf0e0109dedc9141f9ea09a8fd8c905ddd3b36c7b3bca7`.

## Independent recheck — fix round 1, task_ef56df947742

**Updated verdict: REQUEST CHANGES. F1/F2/F3 accepted; F4/F5 partially fixed and not fully accepted.** Review scope remains source/static analysis and existing-artifact inspection only. This appended verdict supersedes the original finding statuses for this new byte revision; the original review above is retained as history.

### Revision identity and review method

- Dispatch `ctx_49198593f06a`, reviewer Codex; the common author's updated integration report and all changed implementations/new tests were read independently. No new workers or source fixes were used.
- Author-reported base remains `652a90d` plus uncommitted WIP. No Git command was used in this recheck, as required by this dispatch. Source identity is the full SHA-256 inventory in test `.cache/common-user-review/round1-source-initial.json`, not the author-reported commit alone.
- The inventory records **135** source/resource/test/config/report files, expanding the earlier 84-file inventory to include the protected auth/data/provider source trees. Thirteen previously inventoried files changed since the original review, including the author's report; new ThumbnailSizing/ReviewFixes/PhotoSizing/FixtureScope files are recorded separately by their hashes. The original evidence files were preserved.
- Supporting evidence: `round1-artifact-evidence.json`, `round1-protected-comparison.json`, `round1-public-surface-notes.json`, `round1-static-traces.json`, and the final freeze check under the same allowed cache directory. This reviewer did not execute app tests, a build, Git, installs, device actions or BitmapFactory. Sampler arithmetic and the logout interleaving below are static source traces, not claimed runtime reproductions.

### Findings accepted

| Finding | Recheck result and exact source evidence |
| --- | --- |
| **F1 P1 — accepted** | MainActivity now has only role/email/signup routes (`:97–141`), supplies no onViewTerm callback and has no legal destination; AuthHostLogic's legalDoc mapping is gone. Signup.kt is unchanged from the original reviewed callback-bearing version, so its default unavailable dialog is restored in production. CommonDoc entries contain route/title and empty sections only (`SupportScreens.kt:405–408`); DocumentScreen displays the explicit unapproved/unavailable notice at `:415`, with no effective date. Withdrawal row/confirmation use retention-free constants (`AccountScreens.kt:174`, `:184`, `:214–215`), and the completion screen no longer promises retention (`:119`). The original production legal/retention exposure is closed. |
| **F2 P2 — accepted** | Both SettingsViewModel.update (`CommonViewModels.kt:131–133`) and DndViewModel.update (`:289–291`) use applyNotificationUpdate (`CommonSessionLogic.kt:45–49`). attempt rethrows CancellationException and catches ordinary exceptions (`:35–40`); PendingNotificationSettingsRepository still rejects without mutation. Both screens collect the message and display/consume it through a toast (`SettingsScreen.kt:79–93`, `:119`; `AccountScreens.kt:340–357`). The old setting is retained on the actual Pending path. Existing tests exercise the helper, ordinary success, cancellation and the DND VM error/consume path; Settings shares the inspected helper but is not separately instantiated in these new tests. |
| **F3 P2 — accepted** | requestCode (`CommonViewModels.kt:250–265`) calls onSent and sets codeSent only on successful attempt, reports PHONE_CODE_FAILED on rejection while preserving prior codeSent, and clears busy in finally even on cancellation. Existing tests cover first Pending failure, failed resend after a successful send, cancellation via a suspended gate and successful initial/resend callbacks. No success callback follows a rejected/cancelled request in these paths. |

The statement that **all fixture policy promises** were removed is broader than the source supports: FakeSupportRepository still has example cancellation/review/location statements (`FakeCommonRepositories.kt:124–142`), CommonPreviewData retains the three-day cancellation example, and the nickname field still says once per 30 days (`AccountScreens.kt:262`). These remain labelled debug/design examples, not the production legal viewer; they do not reopen the original F1 after the consent route and retention promises were removed. Do not describe them as approved policy or as completely absent from the source.

### F4 — P2 residual: floor-rounded geometry does not enforce the declared hard cap

**Location:** `feature-common/src/main/java/com/dasisiheung/android/feature/common/ThumbnailSizing.kt:16–17`; `PhotoSizingTest.kt:10–18`; decoding at `ReportAndSystemScreens.kt:429–432`.

**What is fixed:** The 40,000×400/312 example now selects sample 32. Width/height/target validity checks reject invalid or source bounds above 100,000, the product is promoted to Long, and the loop terminates safely under those source limits (no Int overflow in the sample doubling is indicated). A global Semaphore(2) with withPermit covers IO decoding; streams are closed and cancellation is rethrown with checks between bounds/decode steps. These changes resolve the original large unbounded-output case and improve cancellation/concurrency behavior.

**Remaining trigger:** The budget predicate uses floor divisions for each decoded dimension. For a 1,265×1,265 image at target 416, the actual function selects sample 2 because `632 * 632 = 399,424` passes the 400,000-pixel check. A JPEG scaled by two can instead be **633×633 = 400,689 pixels**. Likewise 4,097×97 at target 312 selects sample 2 after the edge loop; floor width is 2,048, whereas JPEG native scaling can produce **2,049×49**, exceeding the declared 2,048 edge. These are valid dimensions within the source limit; the latter example uses native sample 2, not a speculative huge JPEG beyond format bounds.

**Evidence/impact:** This is a narrow cap overshoot, not a return to the original huge allocation. Nevertheless, the explicitly named hard pixel/long-edge limits and their tests are not conservative for supported decoder rounding. PhotoSizingTest currently repeats floor division (with a minimum-one adjustment only) and therefore misses these near-boundary cases. Primary codec sources establish why assuming floor dimensions is unsafe: [SkSampledCodec's native JPEG sample handling](https://skia.googlesource.com/skia/+/refs/heads/main/src/codec/SkSampledCodec.cpp) uses the codec's dimensions for samples 2/4/8; [SkJpegCodec](https://skia.googlesource.com/skia/+/refs/heads/main/src/codec/SkJpegCodec.cpp) obtains those dimensions through jpeg_calc_output_dimensions; [libjpeg-turbo output dimension calculation](https://raw.githubusercontent.com/libjpeg-turbo/libjpeg-turbo/main/src/jdmaster.c) rounds native scaled dimensions up. These are source-based inferences, not a device-version decoder test or proof of that device's exact vendored revision.

**Minimal fix:** Budget against conservative ceiling-divided dimensions (minimum one, Long arithmetic), and add independent near-boundary tests for 1,265×1,265/416 and 4,097×97/312 rather than reproducing the same floor predicate in the assertion. Inspect any actual decoded bitmap against the declared geometry policy before retaining/displaying it if a strict output cap is promised. BitmapFactory/stream behavior and memory under real codecs remain runtime gates; no device or image-decoding rerun was performed here.

### F5 — P2 residual: an old delayed logout still signs out a new identity

**Location:** `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt:78–80`; related fixture identity updates `CommonSession.kt:45–46` and navigation outcome `CommonSessionLogic.kt:22–31`.

**What is fixed:** accountScope is added and documented to advance for every identity change, including a same-role selection. The account profile is blank while signed out, edits are scope-tagged, nickname/intro edits are now retained in their own scope, delayed profile/phone mutations detect a changed scope after latency, and sequential fixture withdraw clears the fixture role. FixtureScopeTest covers these sequential scenarios and one delayed **edit**, not delayed logout.

**Remaining trigger (static interleaving):**

1. Identity A is signed in with Creator role and scope `n`; start `repo.logout()` and let it suspend in the 400 ms delay.
2. Select another Creator preview identity through `session.setRole(CREATOR)`, advancing scope to `n+1` without changing role.
3. Resume A's old logout. It has captured/checked no scope and unconditionally calls `session.signOut()`, clearing **B** and reporting Done. A Settings signOutThen caller can consequently navigate after clearing the wrong fixture identity.

**Impact:** F5's central rule that work from an old account must not affect a new account remains false for logout. This is a debug fixture/session-seam defect, not a claimed real-production token leak. A guard on updateProfile does not cover this path, and current tests' Provider→logout→Creator order never switches while logout is pending.

**Minimal fix:** Scope the entire logout operation to the identity that requested it and make the final signout conditional on that still-current scope; stale work must fail/refuse without clearing the new identity or reporting Done/navigation. Add a suspended old logout → same-role account selection → resume test, plus different-role and cancellation variants. Review the check-and-signout boundary coherently rather than relying on two unrelated reads if callers may execute on different dispatchers.

**Additional coherence limitation:** FixtureAuthenticatedSession currently writes role first and scope second as separate StateFlows (`CommonSession.kt:45–46`); FakeAccountRepository combines them separately (`FakeCommonRepositories.kt:26–32`). A concurrently resumed collector can receive a new role paired with the prior scope and prior-scope edits during that transition, even though `.value` read only after setRole completes appears correct. Treat role/scope as one coherent identity snapshot for isolation, or prove an equivalent serialization/emission invariant and test collected emissions during transitions; current tests only inspect settled values. This matters before any real adapter is attached. A real adapter must advance scope for **every account/session identity replacement**, not just role changes, and mounting/restoring VMs must scope cached lists/drafts as already noted in the original review.

### Adjacent changes and source compatibility

- Profile Pending failure now calls onFailed and shows an error toast rather than silently doing nothing; success callback remains conditional on actual save success. Its busy state is cleared in finally; cancellation reports neither callback.
- Empty report reasons disable ordinary submission through reasonsAvailable; submit uses getOrNull and refuses before invoking the repository for an invalid/no reason. Selected reason, rather than index zero, is supplied. Report/photo cancellation restores Editing and rethrows.
- attempt replaces the former cancellation-swallowing runCatching in the changed profile, unblock, inquiry, report and photo flows; inquiry busy now clears in finally. This is not a claim that every other busy flag or async callback in the module is fully cancellation/scope safe (logout/withdraw/change-phone submit still have their separately existing control paths).
- PendingAuthenticatedSession has a stable accountScope and still refuses signout; Pending repositories and release Hilt bindings have not been replaced with fixture success. Null/provider labels and Unavailable navigation logic remain unchanged.
- Public source compatibility is **not unconditional**: AuthenticatedSession now requires accountScope on implementations, ProfileViewModel.save now requires a fourth onFailed callback, and CommonDoc.effective is removed. In-tree callers were updated and the prior build artifacts corroborate compilation, but external consumers need migration or a deliberate compatibility strategy. The existing Signup optional-callback signature is byte-identical to the previously reviewed one, including the previously noted positional-vm limitation; production no longer passes it. No new change to existing auth/data network contracts was found.
- ThemeModeRepository, core-ui, build wiring, CommonNavigation and debug/release common modules match the original reviewed hashes. The real auth adapter, authenticated post-login host, conversation contract, navigation/restoration, DataStore/device checks and URI permissions remain unaccepted; they are not silently completed by this patch.

### Existing verification evidence for the updated revision

Read-only parsing of common `.cache/build` artifacts corroborates the author's new total, with no build/test rerun by this reviewer:

| Module | Cases | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| core-ui | 2 | 0 | 0 | 0 |
| core-data | 60 | 0 | 0 | 1 |
| feature-auth | 32 | 0 | 0 | 0 |
| feature-common | 44 | 0 | 0 | 0 |
| feature-provider | 23 | 0 | 0 | 0 |
| app | 2 | 0 | 0 | 0 |
| **Total** | **163** | **0** | **0** | **1** |

This is **162 executed cases**, including the new FixtureScopeTest/PhotoSizingTest/ReviewFixesTest cases. Removing the two legalDoc mapping tests is consistent with deleting that mapping. Existing XML test names/timestamps/full hashes are captured in `round1-artifact-evidence.json`; mutation/red-run claims were not rerun.

- Lint XML still contains zero Error/Fatal and five Warning entries, SHA-256 `55e330809a8317dc0a1727568dd407c34e356aa775cf66159ca56d5e00f8e21e`, modified 2026-11-04 01:55:30Z. Identical lint bytes are compatible with the unchanged warning set.
- Updated debug APK SHA-256 `98ffdf804a52e372b77f96de9bdcd3d24b84f71cd6ee86420613df525bc2ff0d`, 53,005,708 bytes, modified 01:55:24Z. Its hash differs from the original reviewed APK; it was not installed/executed here.
- Release Hilt compiled component SHA-256 `0aedf04085cf6bd894499de9f9e4ed5e99e0dc15709fa2f78467ff27a4defada` and generated component Java `4671a349d2796cc735630e67036929a445952260816b560ad1b2c9b8098b6058`, modified approximately 01:55:25Z; existing release module class `08b5c43af8a48177f1b988dfacc23faebddf38fa39b2553457e2329695feafad` still references all six Pending classes and no FakeAccountRepository/FixtureAuthenticatedSession. This corroborates prior graph compile, not a new reviewer build or release APK acceptance.
- Session.kt, SessionTest.kt, RemoteProviderSpaces.kt/Test, Auth.kt, RemoteAccounts.kt and existing core-ui Components/ProviderBottomNavigation are byte-identical to the hashes captured in the original review (`round1-protected-comparison.json`). No Git command was required for that comparison.
- The current common feature-provider hashes are recorded below and in the expanded inventory. The original common-review inventory did **not** include all feature-provider source files, so it cannot retrospectively prove those files unchanged since the original review; “untouched throughout the author's fixes” remains the author's statement. The independently reviewed **provider worktree** is a different, evolved revision and is not a valid baseline for these common-worktree files. No provider source was edited here.

### Exact updated and protected source hashes

All paths are under the frozen common worktree. Complete 135-file values are in `round1-source-initial.json`.

| File | SHA-256 |
| --- | --- |
| CommonViewModels.kt | `f7d972a24541c096d9ca363250c3dec750deb556c1db8330bccc119d941e891e` |
| CommonSessionLogic.kt | `ea93f541210ff8047f207b29365b628a1eb09f4f47b41cc57186d2ea714db922` |
| ThumbnailSizing.kt | `79412c39a170438c272cb25b67c00e28985637ea51a6c6a59b05da5bec3d1168` |
| SupportScreens.kt | `bf616548eca9fda748cabc2534f8e984401c465cfc1e445064e82599ce4f1076` |
| AccountScreens.kt | `4200bcd4b03ce0cf4fdcb7433a6e00f8c9e756d8292a6a732aa97e148f494be3` |
| SettingsScreen.kt | `615d46e7905c384e0bdf28bf7fe80f8dfbc58c6fa58765f905f290beb9c3d9fc` |
| ReportAndSystemScreens.kt | `c85aca5cca5dd699dad531b57fa08219e2b818dd453b43938fd85d8ea62c5059` |
| CommonSession.kt | `fd0208f82236bced0edc6a2effb88137bf0d979df772dd603a00f364730a8ce6` |
| FakeCommonRepositories.kt | `c573f4565aeb7e4e62628ccacfa588ddda09d86efde171583b217ad1d731f22d` |
| CommonModels.kt | `035b50748ebc14246aeebb31d8e2f38ae0fa604c274efe8e17961482b64979b1` |
| PendingCommonRepositories.kt | `ac34f405fb235f0b0d3fcd68e09162d4e5d773df83a9c759c01813817227053d` |
| MainActivity.kt | `a4d6ee1b819a842e0585479f991baaa9ae745084570b747700a9fed476095ee0` |
| AuthHostLogic.kt | `50637854e6101f6df11202281d71cb01f15839e392aa897943f373019effb825` |
| ReviewFixesTest.kt | `a4534b622a2498c0619616d60530aa71af63c5f342a3ac134863f3041be858c9` |
| PhotoSizingTest.kt | `c8ebe72b3474ac3d60886fdcd51effc3709ca1d3cdb537ffde706d8a876574fa` |
| FixtureScopeTest.kt | `ca03fe075fa8a511e05382036cfe9b80c0eaf0921a17fbd29c51399b76dfab08` |
| AuthHostLogicTest.kt | `c6d501e81e92b6773d13a6b87fed7f4ab5f5ec99c5283be34a2a1538df6b692b` |
| Signup.kt (unchanged since original review) | `7063f1a356fcb10ae47c6b76e4c77274ce2acc26aeb3c006a2cf12d551a16fe5` |
| Session.kt (protected) | `a410e86d3fbc5cfbadcee37645e466e82be6a9a38cbcec6f6776bad3ae04c2ba` |
| SessionTest.kt (protected) | `01b780d621b03c3e8ab48c171faa6f6035f3437db93b4884977e3e8220ae0f7b` |
| RemoteProviderSpaces.kt (protected) | `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f` |
| RemoteProviderSpacesTest.kt (protected) | `7d2597355640e21c22a558da6e52fe2876434ab3d16fc2449b6df380ce3026c0` |
| common feature-provider ProviderData.kt | `e44284c8a42548250c02c9bc9a31bf9a3447e1c6938b52ece96cb52c3ecb1646` |
| common feature-provider ProviderScreens.kt | `ecd72385c2f60405d380c6423d09cb86bab16b83d88802ff8bc5d40d22b6768b` |
| common feature-provider ProviderViewModel.kt | `256b65c74a9ec0d15e66f54096cbcf458a010c18b9b27d80f94c7dff6723472e` |
| common feature-provider NumberUnitTransformationTest.kt | `5e7ccd393c7865f3fb6b0c4ce4bcbdd8118e63a315f8638174dde0fa3eb8d974` |
| common feature-provider ProviderViewModelTest.kt | `a4a160e25029e2375a4d496b3083ce7e4a77d07b350428eb813de618620e131a` |

All seventeen updated hash prefixes in the author's fix-round report match the observed full values. Outstanding gates: Claude corrections/recheck for the F4/F5 residuals, coherent real-auth account/session scope contract, independent Argon security acceptance, combined authenticated host/navigation/restore verification and device/runtime checks (including actual decoder/URI behavior). No real auth/backend/UI acceptance is claimed.

Recheck freeze result: 135 inventoried files checked; 0 changed during this recheck. Initial manifest SHA-256 `4c477a8fb333b1e8ebc00825bee9d9b1bef88e6df14dbb124d646888fa850c39`; see `round1-source-final.json`.

## Independent recheck — fix round 2, task_f4428bbbf923

**Latest verdict: APPROVE the reviewed F1–F5 corrections for this exact frozen common revision.** Both F4/F5 residuals from the prior recheck are resolved; F1–F3 remain accepted. This supersedes the previous REQUEST CHANGES statuses for these findings, while preserving the historical reports above. It is a scoped code-review approval for the Pending/debug-fixture integration, with **Argon security, real-auth/host integration and runtime/device acceptance still pending**.

### Revision and boundary evidence

- Dispatch `ctx_fda71c062f53`; reviewer Codex. Read the author's round-two integration report, current session/fixture/decoder implementations, affected ViewModels and all new/updated regression tests. No source fix, Git command, build/test rerun, new worker, device/ADB action or external write was performed.
- Source root remains `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, author-reported base `652a90d` plus uncommitted WIP. Identity is the full **136-file** SHA-256 inventory in test `.cache/common-user-review/round2-source-initial.json`; no Git revision verification was attempted under this dispatch.
- The changed paths match the reported focused round: nine implementation/test files, including new SessionSnapshotTest, plus the author's integration report. All **nine** full source hashes printed in the author's round-two table match the independent reads (`round2-author-hash-comparison.json`).
- Protected comparison: **29 files**, all byte-identical to the prior recheck, including Session.kt/SessionTest.kt, RemoteProviderSpaces.kt/Test, Auth.kt, RemoteAccounts.kt, existing core-ui Components/ProviderBottomNavigation and **all 21 recorded common feature-provider source/resource files**. Full values are in `round2-protected-comparison.json`. This now establishes provider stability across round one → round two; it does not retroactively create the missing pre-original-review provider inventory.

### F4 — accepted: conservative sampling and actual geometry rejection

**Locations:** `feature-common/.../ThumbnailSizing.kt:9–26`; `ReportAndSystemScreens.kt:416–443`.

- The budget loop now evaluates ceiling-divided dimensions in Long, with a minimum one pixel per side. It checks both the 400,000-pixel budget and the 2,048-pixel long edge. Invalid/nonpositive dimensions/target and source edges above 100,000 are rejected before sampling arithmetic.
- Static arithmetic on the previously failing examples now gives:

| Input / target px | Sample | Conservative output | Pixels |
| --- | ---: | --- | ---: |
| 1,265×1,265 / 416 | 4 | 317×317 | 100,489 |
| 4,097×97 / 312 | 4 | 1,025×25 | 25,625 |
| 40,000×400 / 312 | 32 | 1,250×13 | 16,250 |
| 100,000×1 / Int.MAX_VALUE | 64 | 1,563×1 | 1,563 |
| 100,000×100,000 / 1 | 65,536 | 2×2 | 4 |

These are reviewer calculations from the source, not execution of Kotlin tests or BitmapFactory. Under the accepted source bounds, the first loop cannot require sample above 65,536, so `sample * 2` does not overflow Int; the initial maximum area is 10 billion and is computed in Long. The actual geometry helper also promotes before multiplication, so positive Int.MAX_VALUE inputs cannot wrap into a small accepted pixel count.

- The production decode path calls decodedWithinBudget on the **actual returned bitmap** before returning it to PickedPhoto. Over-budget output is recycled and returns null; only accepted output reaches the Compose bitmap state. Null decode/read failure is not retained. This directly addresses the previous gap between predicted sampling and actual retained dimensions.
- Semaphore(2), IO dispatch, use/close of both streams, cancellation checks between steps and CancellationException rethrow remain present. withPermit releases the gate through normal/error/cancellation paths. The actual decoder remains blocking; there is no claim that cancellation interrupts native decode mid-call. A cancellation that discards a completed result does not have a separate explicit bitmap-recycle hook; unreachable results rely on normal bitmap/GC lifecycle. The approval is for bounded **retained output geometry**, not a formal cap on all native scratch/peak allocations or immediate release timing.
- PhotoSizingTest has explicit 400,689-pixel and 2,049-edge regression arithmetic, the new ceiling oracle, boundary-neighborhood coverage, extreme aspect ratios, invalid/excessive source bounds and decodedWithinBudget boundary/overflow cases. The helper tests do not instantiate an actual bitmap or execute the recycle branch; that source branch was inspected, and codec/URI/device behavior remains unverified.

### F5 — accepted: coherent identity and expected-snapshot signout

**Locations:** `core-data/.../common/CommonSession.kt:19–67`; `FakeCommonRepositories.kt:28–32`, `:51–56`, `:75–87`; `CommonSessionLogic.kt:22–31`; `CommonViewModels.kt:146–151`, `:199–204`, `:216–224`.

- SessionSnapshot(role, scope) is one immutable StateFlow value. setRole uses a single atomic update and advances scope even for another account with the same role. Fake profile consumes that single snapshot and only applies edits whose scope matches; signed-out profiles are blank. The previous separate-flow mixed role/scope pairing is removed.
- Fixture signOut(expected) reads current, returns Stale for mismatch/signed-out, and clears through `compareAndSet(current, SessionSnapshot(null, scope+1))`. The CAS is the linearization point. If another identity wins before CAS, retry observes a mismatch and returns Stale; it cannot fall through to clearing the replacement. Repeated old requests cannot both report Done for the same snapshot. The default no-argument method captures the current snapshot immediately; delayed operations correctly avoid re-reading it after latency.
- Both FakeAccountRepository.logout and withdraw capture the expected snapshot **before** the 400 ms delay. Logout returns Stale on an obsolete identity; withdraw only returns Accepted after expected-snapshot signout returns Done and otherwise throws StaleSessionException. Thus the reported Provider A → delayed logout → Provider B same-role replacement → resume interleaving no longer clears B or reports Done. The different-role case is also covered.
- signOutThen still invokes navigation only for Done. SettingsViewModel now invokes onUnavailable only for Unavailable, so Stale neither navigates nor raises the ordinary unavailable toast. A stale withdraw exception is caught as a failed result by AccountViewModel and mapped to WithdrawUnavailable, never Withdrawn/navigation. A stale profile write reaches onFailed through cancellation-safe attempt and does not call onSaved; ordinary same-scope nickname/intro edits remain visible.
- Existing tests inspect stale/current expected-snapshot signout, same-role and different-role delayed logout, signed-out logout, cancelled delayed logout, delayed stale withdraw, blank profile after accepted withdraw, late same-role edit rejection and Pending refusal. The collected-profile test uses an UnconfinedTestDispatcher through edited Provider A → signed-out → Creator → Provider B, checks no A edits escape into later emissions and verifies blank signed-out emissions; another collector checks advancing coherent snapshot pairs. Direct same-role replacement is covered by delayed logout/edit and settled-profile tests; there is no parallel-thread stress test. CAS correctness was independently inspected rather than inferred solely from the test named “atomic”.
- Profile/phone/password fixture mutations capture the snapshot before latency, check it afterward and scope-tag edits. This is sufficient for the existing serialized preview UI callers and prevents cross-scope values from being projected as the new identity. It is **not** a declaration that the separate final snapshot check and edits.update form an atomic cross-dispatcher transaction: introducing parallel fixture mutations could require stronger commit ordering to prevent an old tagged write displacing a newer edit. Likewise cached lists/drafts and ViewModel callback ownership must be scoped when a real authenticated host is added. These remain explicit integration limits, not approval of a real multithreaded session store.

The original repeated residuals are closed, so the second-focused-cycle escalation condition is not triggered. No further source-fix loop is requested by this review.

### F1–F3 and adjacent corrections preserved

- MainActivity/AuthHostLogic/Signup, empty CommonDoc bodies, unavailable DocumentScreen, retention-free withdrawal copy and the prior F1 correction files match round-one hashes. No legal consent route was reintroduced.
- Shared notification update/attempt handling and both screens' error-message presentation match round one. Pending notification writes continue to reject, not pretend to save.
- Phone request success remains conditional on actual request success, cancellation is rethrown and busy clears in finally. Previously accepted profile error feedback, empty report-reason guarding and cancellation-safe attempt changes remain present.
- Null/provider labels, release Pending bindings, debug-only preview wiring, unchanged core-ui compatibility and theme behavior remain as previously reviewed. Fixture policy examples are still examples, as documented in the prior recheck.

### Public session API migration and remaining host gates

The revised API is deliberately different from round one:

```kotlin
data class SessionSnapshot(val role: AccountRole?, val scope: Long)
interface AuthenticatedSession {
    val snapshot: StateFlow<SessionSnapshot>
    val role: StateFlow<AccountRole?> // default derived view
    suspend fun signOut(expected: SessionSnapshot): SignOutOutcome
    suspend fun signOut(): SignOutOutcome // default captures snapshot.value immediately
}
// SignOutOutcome: Done, Stale, Unavailable(reason)
```

accountScope is removed; adapters must supply snapshot and atomic expected-snapshot signout. Exhaustive outcome handling must include Stale. This is an intentional breaking adapter migration, not unconditional public source compatibility with the earlier interface; the existing no-argument call shape and fixture constructor/setRole shape remain available. Existing auth/data network contracts and protected Session.kt are unchanged. The previous ProfileViewModel.save(onFailed) and CommonDoc.effective migrations also still apply.

A real adapter must advance scope for **every account/session identity replacement**, including same-role replacement, expose role/scope coherently, and compare-and-clear the expected secure-store identity atomically. The preview CAS does not certify such a future adapter. Argon review, real credentials/backend acceptance, combined authenticated host/callback ownership, back-stack/process restoration, photo picker/URI grants, actual decoder behavior, theme persistence, visual/accessibility checks and device QA remain pending.

### Existing updated verification artifacts

Read-only XML/artifact inspection corroborates **179 cases, one skipped, 178 executed, zero failures/errors**. No build or test was rerun by this reviewer.

| Module | Cases | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| core-ui | 2 | 0 | 0 | 0 |
| core-data | 71 | 0 | 0 | 1 |
| feature-auth | 32 | 0 | 0 | 0 |
| feature-common | 49 | 0 | 0 | 0 |
| feature-provider | 23 | 0 | 0 | 0 |
| app | 2 | 0 | 0 | 0 |
| **Total** | **179** | **0** | **0** | **1** |

All suite timestamps/test names/full hashes are in `round2-artifact-evidence.json`, from common `.cache/build/<module>/test-results/testDebugUnitTest/`. These include eleven SessionSnapshotTest cases and the additional PhotoSizing/CommonSessionLogic cases; author's red/mutation checks were not rerun.

| Artifact | SHA-256 / observed result |
| --- | --- |
| app debug lint XML | `55e330809a8317dc0a1727568dd407c34e356aa775cf66159ca56d5e00f8e21e`; 0 Error/Fatal, 5 Warning; modified 02:12:11Z |
| debug APK | `2b3bd70f60cc0c6777f434f86da2e320416edf568248a65309c824aa630e29de`; 53,005,708 bytes; modified 02:12:05Z |
| release generated Hilt component Java | `4671a349d2796cc735630e67036929a445952260816b560ad1b2c9b8098b6058`; modified 02:12:06Z |
| release compiled Hilt component | `0aedf04085cf6bd894499de9f9e4ed5e99e0dc15709fa2f78467ff27a4defada`; modified 02:12:07Z |
| release CommonDataModule class | `08b5c43af8a48177f1b988dfacc23faebddf38fa39b2553457e2329695feafad`; all six Pending references present; no FixtureAuthenticatedSession/FakeAccountRepository reference |

Dates are 2026-11-04 UTC. These corroborate the prior debug assembly and release graph compile; no new reviewer build, release APK build, install or actual UI/backend execution is claimed. Byte/timestamp inspection is not a complete source-to-artifact attestation.

### Full SHA-256 of this round's changed source/test files

| File | SHA-256 |
| --- | --- |
| core-data common/CommonSession.kt | `e0f66d43695f5ff8ebf6bfebc6658143467d54b0c7243535452d203d0c0b9068` |
| core-data common/FakeCommonRepositories.kt | `720f43216f6ae4c78b2d528a73d0127212c9e0eaf3cae8b1f8f38986eebf973c` |
| core-data common/SessionSnapshotTest.kt | `36ab2e44f045292379ade509f8055cdac2ed1be4ae0bdd8cdd8f8375bc631078` |
| core-data common/FixtureScopeTest.kt | `d0597fbaa115336cc4ca9db586564ac49bee8ff5ea439feb727ffd44d0938edf` |
| feature-common/ThumbnailSizing.kt | `bb73746abaf51fbfeaf9df1e66fb11f4de86d84ab90508f941f2198e6c8f8bf8` |
| feature-common/ReportAndSystemScreens.kt | `b86dd63b634e84fe1311ddefa5423f23184cbdf3f4c0a317ae7afe2d9e922796` |
| feature-common/CommonViewModels.kt | `1904db130e3e8e66e5efc155e65021921153776a863ff6cc331bd30cdd0910ff` |
| feature-common/PhotoSizingTest.kt | `ad647a3b74cf73d572a6e0cf22d6f3b5631df50db33af61cb6c31970aaf99316` |
| feature-common/CommonSessionLogicTest.kt | `6c61936964b424809fcfef0541f9dc79f56a0b4beef4e66c7ea1d7366f305367` |

Full paths for all 136 source/config/report files, unchanged protected source hashes, static calculation traces and author-hash comparison are stored under `.cache/common-user-review/round2-*`. The author report's own SHA-256 at review start is `838c738e08dcd7988c4ba911c908ad7113a5a8ca73dd8996e99c47f1adc944b5`.

Round-two final freeze check: 136 inventoried files, 0 changed during this recheck. Source manifest SHA-256 `6a7f9cbb6f31ef6fcf852f02714d7ae99304364f4523fffa25811571dcc3d6a0`; final comparison in `round2-source-final.json`.
