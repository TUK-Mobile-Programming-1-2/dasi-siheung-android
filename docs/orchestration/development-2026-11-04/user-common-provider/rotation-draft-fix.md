# Rotation draft fix — locally verified and FROZEN

Task `task_f3b14c13b873`, dispatch `ctx_7fe4c58e9faf`, author Codex terminal `term_09b40206-7e48-4e45-a5cc-876ac5cfc236`. The user explicitly excluded Claude and authorized Codex for this focused implementation. **Status: implementation and local checks complete; independent non-author review and new-APK runtime acceptance remain pending. This is not self-approval.**

## Lease and changes

Acknowledged sole test-root source lease for ProviderPreviewActivity / ProviderCombinedHost / ProviderHostLogic and focused tests before editing. Changed only `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` and `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt`, plus this assigned report and worktree-local `.cache/rotation-draft-fix/` evidence. No Activity, Compose host, provider ViewModel, attachment, common, receipt, DI, manifest, catalog or build-configuration changes were needed. No dependencies were added.

All 199 source/config entries in the frozen rev3 manifest were checked; exactly the two source/test files above differ. The broader before/after file manifests also match everywhere else except the expected newly built APK. Existing Git index bytes are identical (`git diff --cached --binary` compared to the saved before patch); no stage/commit/branch/fetch/push/merge/PR/deploy occurred. All existing WIP is preserved. Source, logs, JVM temp/home, Android user directory and Gradle writable cache stayed inside this test root; the existing global dependency cache was configured read-only. No other repository/worktree was written, built, tested, installed or run; no device/emulator/ADB or external messaging operation was performed. Coordinator messages used Orca only.

## Observed defect and cause

Baseline APK SHA-256: `7e2a20b54c359273c0aef75bc551db53504204aa56fa142fb5aa8575c6639b34`. Terra's final rev3 report is `latest-apk-terra-qa.md` in this directory. Read its actual-results section and inspected the existing screenshots/UI trees under `.cache/emulator-test-2026-11-04/terra/combined-host/`: `38-draft-return` shows the four synthetic registration values after NextEquipment/Back; `39-rotated` shows MySpace after one clockwise rotation; `40-restored` still shows MySpace in portrait; `42-draft-after-rotation` shows empty registration inputs. Terra recorded unchanged PID 4190 across that sequence. Those are **old-APK runtime observations**, not new-APK results. Terra separately observed old-APK tabs/Back, fixture switch/retry and a background process-kill returning signed-out; no selected attachment was present during the failed rotation.

The source-level causal chain is:

1. `ProviderPreviewActivity.onCreate` restores `PreviewOwnership` with saved scope and process epoch. It does not reacquire a fixture on configuration recreation. `onDestroy` releases only when `isFinishing`. `PreviewOwnership.restore` keeps the same token in the same process and rejects an old process epoch. Therefore the same-process ownership path does not itself replace the fixture identity.
2. `ProviderCombinedHost` lines 72–82 observes `nav.currentBackStackEntryAsState()`, calculates `route`, remembers the provider entry keyed by that observed entry, and captures these values for its reconciliation `LaunchedEffect`. On the initial composition, the observed route/provider scope are null.
3. This ordering was verified against the **cached, actually resolved Navigation 2.10.2 AAR bytecode**, rather than assuming library behavior: `NavHostControllerKt__NavHostControllerKt.currentBackStackEntryAsState` invokes `collectAsState` with an initial null; the Android NavController saver invokes `restoreState`; `NavHostKt` then calls `setViewModelStore` and `setGraph` while composing the NavHost. The bytecode excerpts are saved as `nav-controller-bytecode.txt` and `nav-host-bytecode.txt` in the evidence directory. They show why the first observed null is an uninitialized observation, not proof that the restored provider entry is absent.
4. Previously `destinationFor(Provider(scope), null, null)` returned `preview/provider/scope`. Once the initial composition committed, the captured null-based effect navigated with `popUpTo(0) { inclusive = true }`, replacing the just-restored stack even when its provider scope was correct. This also replaced the provider entry's ViewModel ownership; using the same route scope does not preserve a popped entry ID.
5. Both host call sites use `providerViewModel(providerEntry/entry)`; `ProviderHost.kt` supplies that `NavBackStackEntry` as the ViewModelStoreOwner, with registry restoration preserved while default route arguments are blanked. `ProviderViewModel` already saves/restores draft, registration step, root and filter through that entry's SavedStateHandle. Attachments are metadata in the draft, with access rechecked on restoration. Discarding this owner explains the return to a fresh Home stack and empty draft together. Changing field serialization or storing fixture credentials would not address that unnecessary replacement.

This is a deterministic source/bytecode explanation supported by the failing JVM inputs and the old-APK symptoms. No new Android lifecycle trace or runtime NavController execution was collected by this worker. Android's [ViewModel scoping documentation](https://developer.android.com/topic/libraries/architecture/viewmodel/viewmodel-apis) also describes the destination/owner relationship; the ordering evidence above comes from this project's cached binary.

## Minimal correction and preserved boundaries

`destinationFor` now returns null while `topRoute == null`, waiting for a real observed navigation route before deciding whether to replace the stack. The next observation of a matching provider scope requests no navigation, preserving the existing provider entry/VM, its registration step, draft and attachment metadata. A cold graph's real `HostRoutes.ENTRY` still routes to the correct gate. A restored old account, signed-out fixture or mismatched role still takes the existing whole-stack cleanup path after observation; `renderable` and all delivery-time callback guards are unchanged.

- H1: same-process ownership token/epoch and atomic expected-snapshot finish release unchanged; stale activity finish cannot sign out a replacement account.
- H2: immutable originating SessionSnapshot and provider entry ID, direct delivery-time session/entry checks and mismatch cover unchanged; no old callback is rebound to a newer VM.
- H3: signed-out/mismatch guards still key on the rendered snapshot and entry ID, including same-route conflated identity transitions.
- H4: only the existing exact sign-out receipt can deliver a post-Done completion; Stale, third-party logout or a newer identity still rejects it.
- Process death intentionally leaves the in-memory fixture signed-out, rejects the old epoch and clears restored provider navigation after its route is observed. No credentials, bitmap bytes or extra persistent draft/session storage were introduced.

## Regression scope and execution

Added four focused tests in the existing host JVM suite:

1. Same-process ownership restoration plus initial null navigation observation, followed by provider/common/settings tops at the matching provider scope: requests no replacement of the VM owner and retains live entry-bound guard policy.
2. Account B replaces A while navigation restore is pending: initial null waits, A's callbacks are already rejected, restored A content is covered and its entry is replaced with B's scope.
3. New-process signed-out fixture rejects the old ownership epoch, waits for navigation observation and redirects restored provider/common content to signed-out.
4. All three cold session gates leave the actual blank ENTRY destination after the initial null observation, preventing a startup stall.

The first three tests were run **before the fix**: the old production `destinationFor` failed all three, returning provider/signed-out destinations for the startup null inputs. The other 27 existing H1–H4/mapping tests passed. Frozen evidence: `red-tests.log` and `red-ProviderHostLogicTest.xml` (30 cases, 3 failures). After the one-condition correction, those 30 host tests passed; the fourth cold-start check was then added and included in the final full rerun. Initial verification-launch setup issues (JVM option quoting for a path containing spaces, then a read-only cache parent path) were corrected before obtaining the recorded red/green results; no project configuration was changed to resolve them.

These additions test the **production host reconciliation function** called by its actual LaunchedEffect, real `FixtureAuthenticatedSession`, `PreviewOwnership`, `SessionPort` and `OriginGuard`. Navigation entry inputs/IDs are simulated. They do **not** instantiate an Android NavBackStackEntry, run Compose, rotate an Activity, or prove actual ViewModel retention across recreation. Existing provider JVM tests were rerun against real `ProviderViewModel` / `SavedStateHandle`, including `registrationDraftAndStepSurviveRecreation`, `leavingRegistrationIsNotRestoredAsRegistration` and `restorationRequiresRecheckAndRevocationKeepsMetadataButBlocksAdvance`; these validate VM state and attachment metadata/recheck behavior separately, not end-to-end NavHost restoration.

Reproducible local environment/command wrapper: `.cache/rotation-draft-fix/gradle-local.sh`. It uses the existing JBR, worktree-local `GRADLE_USER_HOME`, Android user directory, XDG cache, JVM user.home/temp, read-only existing dependency cache, `--offline --no-daemon --console=plain`. The declared catalog remains **AGP 9.5.0**, Gradle 9.8.0; no downgrade or dependency change.

Final command:

```sh
zsh .cache/rotation-draft-fix/gradle-local.sh \
  testDebugUnitTest :app:assembleDebug :app:lintDebug :app:hiltJavaCompileRelease \
  --rerun-tasks
```

**BUILD SUCCESSFUL in 33s; all 358 actionable tasks executed.** Unit results: **295 cases, 294 executed, 1 skipped, 0 failures, 0 errors** across 31 suites. Modules: app 33 (31 host + 2 auth), core-data 59 including the existing opt-in SystemRepository skipped test, core-ui 2, feature-auth 32, feature-common 49, feature-provider 120. Debug lint: **0 errors/fatal, 13 warnings**, unchanged from rev3. Debug APK assembly and release Hilt compilation passed. `git diff --check` passed. Machine-readable results, exact suite hashes/timestamps and source/index comparisons are in `.cache/rotation-draft-fix/verification.json`.

## Frozen hashes

Hashes below are SHA-256. Before source hashes match the independent rev3 review; only the first two rows changed.

| File | Before | After |
| --- | --- | --- |
| `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `e8421c26e77120a389675f2b131e92c0a4c327f80b11d7930a2e1c362fa2f155` | `123443d432db94f57b7f70939725f407bb7baf748276616021c197f363058de1` |
| `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `b93c25ec016af12b24fb323c333a008fd848bc40b12e6bf1bff408f7d0e47582` | `6c09627d587394f0118f1549ea3af9f8fb48aa5391dbf234fbab27d6db3426fe` |
| `app/src/debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt` | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` |
| `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt` | `bd4948ecea4f33214ddb4500c5130a4e1f6035bb849a9c25e2c32800de4d5222` | `bd4948ecea4f33214ddb4500c5130a4e1f6035bb849a9c25e2c32800de4d5222` |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderHost.kt` | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` |
| `app/src/debug/java/com/dasisiheung/android/SignOutReceipts.kt` | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` |

| Artifact | SHA-256 |
| --- | --- |
| Baseline APK (Terra runtime evidence) | `7e2a20b54c359273c0aef75bc551db53504204aa56fa142fb5aa8575c6639b34` |
| New `app/build/outputs/apk/debug/app-debug.apk` (not installed/run here) | `f7c2adb9723d9c87762511e5307e0a6a368999991130374e75fe8fba8bf6fb4a` |
| Final host JUnit XML (31 tests, timestamp `2026-11-04T02:58:01.070Z`) | `4dd6951faef1a82de35aff7fcc9ee1bb4d216297054ea60be301fee3e0a81452` |
| `.cache/rotation-draft-fix/red-ProviderHostLogicTest.xml` | `3897e80f2bfce23d88a679572e2ca715f35ee62e78d786cece63ff5b77c9873b` |
| `.cache/rotation-draft-fix/verify-final.log` | `6307b58a301d8cf828cd7b4c0b434ab184a92d7f52704e6bfd5a1c7bf80ed123` |
| `app/build/reports/lint-results-debug.xml` | `13faf823e1b3217146bde92c9aa8c8e675e218bfd2f4e851d9f63fc53bcf911c` |
| `gradle/libs.versions.toml` | `754137b7e92cfd360dd51aff22cd3d2097bf60fdd2c8cfdaf9a5f608d665d586` |
| `.cache/rotation-draft-fix/source-manifest.sha256` (sorted source/config hashes; no Git-status text) | `c5f2994d116b2dea558ec5b847439724dc7f8a9719986567ab78751923d166db` |

The source-manifest digest uses a different format from the historical rev3 mixed Git-status/source manifest; the direct comparison of its 199 file entries established the two-file delta. `before-hashes.json` / `after-hashes.json` and `verification.json` contain full per-file evidence. The generated APK is only a local artifact; the emulator remains on Terra's prior installed rev3 APK unless the coordinator separately directs an update.

## Pending independent acceptance and runtime gaps

No source writes or build/test child processes remain; this revision is frozen, uncommitted and released for coordinator-directed independent **non-author** re-review. Prior rev3 Codex/Argon approvals do not approve this new condition. This author does not grant acceptance.

Coordinator must arrange Terra's new-APK QA using the exact hash above before claiming the rotation defect closed at runtime. Retest synthetic title/address/area/capacity through NextEquipment/Back and both orientations, retain the registration step, and verify a round trip through common tabs keeps the same provider entry/VM. Attachment metadata/access after rotation still needs approved content fixtures; URI grants, picker callbacks, decoder output and bitmap behavior remain device-only gaps. Also recheck cold start, account replacement/logout/withdrawal/switch/retry and stale callbacks during restore, background/resume, and intentionally signed-out process recreation. No lifecycle instrumentation was added or run because the existing project has no such harness/dependencies, and this task prohibits device operations and requires dependency reuse.

Terra's old-APK baseline tabs/Back/switch/retry/process-death passes are preserved as historical results; new-APK behavior is unrun. No real authentication, server mutation, persistent draft backend, incoming-link redelivery, accessibility or frame-by-frame flash acceptance is claimed. No extra product/API decision is needed for the minimal source correction; independent review and runtime evidence are the remaining gates.
