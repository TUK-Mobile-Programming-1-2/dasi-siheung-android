# Independent rotation draft fix review

Verdict: **APPROVE this exact scoped source correction, with new-APK runtime acceptance pending.** No blocking defect was found in the two-file change. This is independent non-author review, not a claim that Android rotation, attachments, security or production behavior passed.

Reviewer: Codex task `task_f5c05bd3f1db`, dispatch `ctx_9c863989cd9d`. The source author is a different Codex dispatch, `ctx_7fe4c58e9faf`; this reviewer did not implement the fix. No Claude or helper was used. Only this report and `.cache/rotation-review/` were written; no source writes, builds/tests, Git, device/ADB, installs, services or external mutations were performed.

## Source assessment

The executable change at `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt:45` is one condition: `destinationFor` returns null while `topRoute == null`. Other production logic is byte-identical to the previously reviewed rev3 revision, apart from explanatory KDoc. The other changed file adds four reconciliation tests. Frozen previous copies were accepted for comparison only after their hashes matched the independently reviewed rev3 Logic/Test hashes.

The unchanged caller at `ProviderCombinedHost.kt:72–82` observes `currentBackStackEntryAsState`, derives the route/provider entry/scope, then captures them for its reconciliation effect. Its navigation command uses whole-stack `popUpTo(0)`. An initial null observation could previously request replacement of a just-restored entry and its ViewModel owner, even when the route scope string matched. Waiting for an actual route observation removes that destructive startup command.

The cached Navigation disassembly shows `currentBackStackEntryAsState` collecting `currentBackStackEntryFlow` with **null as its initial value**, the Android saver calling `restoreState`, and NavHost calling `setViewModelStore`/`setGraph` during composition. The cached compose jar's own `META-INF/androidx.navigation_navigation-compose.version` is **2.10.2**, agreeing with the declared dependency. This supports the initial-null diagnosis against the project's cached binary. Stored disassembly was inspected; no library/app runtime was executed here.

| Scenario | Reviewed result |
| --- | --- |
| Same-process configuration restoration | Initial null requests no replacement. A subsequently observed provider/common/settings route with the matching provider scope also requests no replacement. This avoids explicitly popping the restored owner; actual Android VM/draft retention remains untested here. |
| Cold start | Null waits, while `renderable` still allows the blank ENTRY graph to initialize. Observing the real ENTRY then chooses provider/signed-out/mismatch as appropriate. No normal startup stall is introduced. |
| Account replacement during restore | Old callbacks already fail direct identity checks. Once the restored old route/scope is observed, existing cover/reconciliation replaces it with the new scope. The deferred command does not authorize the old account. |
| Signed-out/process recreation | The old process epoch remains rejected and the fixture remains signed-out. After observing restored provider/common navigation, existing reconciliation clears it. No credentials or persistent fixture session were added. |

H1–H4 mechanisms remain unchanged: owned-snapshot compare-and-clear on finishing destruction, immutable provider session/entry callbacks, gate guards keyed by rendered snapshot and entry, and exact source/result sign-out receipts. Full source-hash comparison confirms no Activity, Compose caller, receipt, DI, manifest, common/provider VM/attachment or build-configuration changes. The previous reusable-receipt/main-thread notes still apply to these bytes; this review grants no additional security/runtime acceptance.

The correction removes a concrete destructive reconciliation command. It does not itself establish end-to-end registration/attachment restoration or first-frame cover behavior. Those remain independent runtime gates.

## Regression and existing artifacts

The saved red XML corroborates **three red-old failures**: rotation restoration, replacement-account restore, and signed-out process restoration. Its 30 tests contain 3 failures, 0 errors and 27 passes. The fourth cold-start regression was added after that red run; it has green coverage and is not claimed to have failed against old code.

Current XML across 31 suites contains **295 cases, 1 skipped, 294 executed, 0 failures/errors**. The host suite has 31 tests: 27 prior tests plus four added, timestamp `2026-11-04T02:58:01.070Z`. These test the real reconciliation/ownership/guard helpers with simulated entry inputs. They do not instantiate Compose/NavBackStackEntry, rotate an Activity or observe an actual retained VM. Provider SavedStateHandle/attachment tests are separate unit evidence, not end-to-end NavHost restoration proof.

The existing final log contains all-module unit tests, debug assemble/lint, release Hilt and `BUILD SUCCESSFUL`. Current lint XML records **0 errors/fatal and 13 warnings**. The catalog hash remains unchanged at AGP **9.5.0**. Author Git diff/index checks remain reported evidence; this reviewer ran no Git/build command. Counts and full artifact hashes are independently recorded in `.cache/rotation-review/artifact-check.json`.

The current APK was directly hashed and matches the dispatched identity:

`f7c2adb9723d9c87762511e5307e0a6a368999991130374e75fe8fba8bf6fb4a`

Terra's old-APK rotation/process observations described by the author concern baseline `7e2a20b5…`; they do not prove this APK passed. No new-APK runtime result is claimed here.

## Exact source identity and drift

| File | Reviewed SHA-256 |
| --- | --- |
| `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `123443d432db94f57b7f70939725f407bb7baf748276616021c197f363058de1` |
| `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `6c09627d587394f0118f1549ea3af9f8fb48aa5391dbf234fbab27d6db3426fe` |
| `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` (unchanged caller) | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` |

Comparing all **199** rev3 source/config entries found exactly the assigned Logic/Test delta. At the final check, the 198 overlapping entries in the author's new manifest match current bytes; `settings.gradle.kts`, omitted by that new manifest, remains unchanged against rev3. For precision, the new manifest actually has 207 paths, including nine additional local `.claude-flow` metadata paths; it is not literally the same 199-entry set. Those metadata contents were not reviewed. This format difference does not change the independently established two-source-file scope.

Observed source/report/config hashes remained identical between review-start and review-end checks: **no drift observed**. No Git command was used to inspect recorded manifests. Evidence: `.cache/rotation-review/source-initial.json`, `source-final.json` and `artifact-check.json`.

## Remaining acceptance gates

Terra must independently exercise the exact new APK for registration values/step through both orientations, Back/Next and common-tab round trips, checking provider owner retention where feasible. Attachments, URI grants, picker callbacks and decoder behavior require authorized content/device fixtures. Recheck cold start, logout/switch/withdraw/retry/account replacement and stale callbacks during restore/background-resume, plus intentionally signed-out process recreation.

Argon security and Terra runtime acceptance remain independently pending for this revision. No production authentication, real backend/conversation behavior, incoming-link redelivery, accessibility, Figma or frame-by-frame security/visual success is claimed. The scoped source may advance to those gates without further code changes required by this review.
