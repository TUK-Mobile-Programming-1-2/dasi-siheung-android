# Common fixes — third independent acceptance review

- Reviewer: common GPT/Codex, independent acceptance reviewer; not the implementation author.
- Date: 2026-11-01. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`; branch: `dldnwls07/common`; HEAD: `5ba2b06254a8933c879e1a536deeba3b95452b82`.
- Sole write: this report. Production/tests, the fixer report and both previous reviews were left unchanged and uncommitted.
- Read `AGENTS.md`, shared skill constraints, both previous reviews, the three lease statements and `## Fix result 3`. Reviewed every tracked diff line against HEAD, all three untracked test files and changed-symbol callers. Used the previously loaded code-review-excellence method. Also inspected the locally cached library implementations relevant to collection/restoration and executed a targeted cancellation probe against the actual compiled holder.
- **CONFIRMED** denotes a source trace or explicitly identified executed check. No device, ADB or live-server verification is implied.

## Decision

**NO-GO for proposing the complete patch to integration as accepted. One blocking defect remains: T1.** The ordinary first-read timeout is fixed, but a cancelled, undelivered successful read can disable the timeout permanently on the same holder and recreate the blank startup state. This is a reproduced sibling entry into S1, not a new speculative requirement.

| Fix | Verdict | Result |
| --- | --- | --- |
| S1: bounded startup/error/retry state | **REJECT** | Direct never-emitting startup reaches Unavailable, but cancellation before Known delivery leaves an unsafe `known=true` holder; T1. |
| F1/R1: corruption recovery, IO retry, confirmed role hand-off | **ACCEPT WITH NOTE** | Original corruption/CREATOR-substitution defects remain fixed; acceptance of the overall startup flow is blocked by S1, not a reintroduced default role. |
| R3: shared production store construction | **ACCEPT** | Production and real-file test still share the handler-configuring builder. |
| F2: redacted state strings | **ACCEPT** | All four overrides remain intact. |
| F5/R2: persisted-input caps, verbatim login password | **ACCEPT WITH NOTE** | Original credential regression and test weakening remain corrected; legacy saved-state migration remains out of scope. |
| F12/S3: linear transformation, deterministic budget | **ACCEPT** | Output/mapping are unchanged; deterministic counts distinguish the instrumented quadratic implementation and remove wall-clock flakiness. |

## T1 — Medium · CONFIRMED (executed holder probe + source trace) — cancellation can mark the holder known without delivering Known, disabling startup recovery

- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:70`, `:72`, `:73`
- Host consequence: `app/src/main/java/com/dasisiheung/android/MainActivity.kt:59`, `:60`, `:68`
- Missing case in the restart test: `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/StartupRoleStateTest.kt:55`.

`known` records an upstream read before the host has received the corresponding event. `channelFlow` introduces a cancellable channel boundary: a successful send/enqueue does not guarantee downstream delivery. The holder retains only this Boolean, not the actual Known value, and suppresses its timer on every subsequent collection when the flag is true.

Concrete sequence:

1. MainActivity still displays Loading. The upstream emits PROVIDER; the holder sets `known=true`, cancels its timer and sends Known into the channel.
2. Collection is cancelled before the host receives that buffered event, as can occur at lifecycle stop. The host never changes from Loading, but the holder's Boolean remains true.
3. The same composition/holder is recollected at lifecycle restart. Later reads produce no value, the established contract for ongoing IO failure.
4. Because `known` is true, there is no new timer. Because the holder does not replay the successful read, there is no Known either. The host remains on the Loading branch indefinitely and has no retry button. Recomposition alone does not create a fresh holder.

I reproduced this with the **existing compiled StartupRoleState**, coroutines 1.10.2 and StandardTestDispatcher/TestCoroutineScheduler. An inline, in-memory JVM probe emitted PROVIDER on its first upstream subscription, cancelled the collecting job immediately after the producer's emit returned and before the scheduled consumer ran, then recollected the same holder with a silent upstream. It produced:

```text
after cancel-before-delivery: known=true, received=[]
after restarted collection at +10000 ms: received=[], subscriptions=2
CONFIRMED: the compiled holder can suppress its timeout without ever delivering Known to its collector.
```

The probe cancelled the jobs and exited successfully. It used existing class/dependency artifacts under this worktree, no source mutation, no probe source file, no device and no external temp directory. This establishes the holder defect; the Android lifecycle timing itself was not exercised on a device.

Required correction: preserve/replay an authoritative Known value across recollection, or otherwise ensure that absence of a delivered/replayable value always retains bounded error recovery. Merely moving the Boolean assignment after `send` is insufficient: a buffered send can finish before the host consumes it. Add the cancel-before-delivery/recollect-with-silent-reads regression case. The current restart test first waits until its list has received Known and therefore assumes away this path.

## S1 host, retry, cancellation and restoration checks

| Entry/path | Actual result |
| --- | --- |
| First collection never receives a role | The timer emits Unavailable after 3 s. MainActivity renders StartupErrorScreen; the old direct infinite-blank path is fixed. |
| Successful empty read | Emits **Known(null)**, cancels timeout and builds the graph at COM-00. It is distinct from Loading/Unavailable and creates no CREATOR value. |
| Successful role before timeout | Known builds the graph; later successful role emissions update it. |
| Success after the error is displayed | The original role subscription remains active; Known can replace Unavailable automatically. No retry tap is required. |
| Ordinary recomposition | `remember(attempt)` retains the holder and its `events` Flow. A changed observed startup value does not rebuild the holder or restart the timer. |
| Lifecycle stop/start before any upstream success | Cancels the channel producer, its child timer and the role collector; recollection starts a new 3 s timer on the same still-unknown holder. Background time is not counted as one continuous foreground wait. |
| Lifecycle stop/start after Known reached host state | Host state remains Known; the holder suppresses later timeouts, so a temporarily silent reread does not remove the graph. This is the existing test's covered case. |
| Lifecycle stop after upstream success but before host delivery | **T1: no retained host value, no replay and no timeout.** This was the missing sibling path. |
| Retry from Unavailable | `attempt++` creates a new holder/Flow and restarts collection; the previous producer/timer are cancelled through the collection effect. No detached job or stale-holder leak was found in this wiring. |
| Activity/process recreation | A new holder starts unknown and must read or time out again. Graph restoration is deferred until Known, not converted into a default role. |

**Retry presentation discrepancy, nonblocking:** `MainActivity.kt:59`–`:60` changes the Flow key but does not recreate the Compose State returned at that call site. `collectAsStateWithLifecycle(initialValue=Loading)` uses `produceState`, whose remembered value survives producer-key changes. The holder never emits Loading itself. Consequently retry actually keeps the current Unavailable/error screen until Known arrives; it does **not** show a fresh Loading frame as claimed in Fix result 3. The read is genuinely resubscribed, so this is not a second indefinite-blank defect. If the intended policy requires visible loading per retry, initialize the new attempt's UI explicitly while preserving Known on ordinary lifecycle recollection.

I checked this key-retention behavior in the cached lifecycle-runtime-compose 2.11.0 and Compose runtime 1.12.1 implementations, rather than assuming a changed Flow resets `initialValue`. Timer and role collection are children of channelFlow, not jobs launched by holder construction; cancellation propagates. No concurrent multi-collector production caller was found. The mutable Boolean does not require a speculative thread-safety finding for the current single-host usage; T1 occurs even on a deterministic single-thread scheduler.

**Delayed graph/saveable state:** AuthNavHost remains behind the Known branch. Its saved confirmed enum and NavController state can be consumed when that same call site finally composes; they need not be consumed during the initial frame. Cached Compose SaveableStateRegistryImpl preserves unconsumed restored entries when saving again. Delaying composition through Loading/Unavailable therefore does not by itself prove lost restored graph state. Once Known is delivered, normal IO silence does not emit Loading/Unavailable or remove the graph, and `rememberSaveable confirmed` remains outside destination entries (`MainActivity.kt:92`). Actual configuration/process restoration with navigation remains a manual item (S2), not a second asserted bug.

## Earlier fixes and findings reconciled

- **Original R1 CREATOR substitution: still closed.** Repository IO failure emits nothing (`core-data/.../Auth.kt:51`); confirmation assigns the actual selection before navigation (`MainActivity.kt:97`); `signupRole(confirmed,saved)` still prefers it; null prevents SignupRoute from being built and returns to COM-00 (`:106`–`:108`). A lagging stored CREATOR cannot override confirmed PROVIDER. Back to login/return to signup retains the parent confirmation; onChangeRole clears the previous stack and requires a new successful role confirmation. T1 affects availability, not this role argument contract.
- **F1/R3 corruption and DI: still closed.** `onboardingStore` installs ReplaceFileCorruptionHandler (`Auth.kt:38`–`:39`); the Context secondary constructor calls that builder with the existing preferences filename (`:45`), and the corrupt-file test calls it as well (`OnboardingRepositoryTest.kt:33`). Singleton ownership, qualified Context construction and RoleStore binding are unchanged. The first-round production-wiring mutation gap has not returned.
- **F2: still closed.** `AuthViewModels.kt:102`, `:237`; `Signup.kt:106`; `PasswordRecoveryViewModel.kt:44` still print only fixed enum/Boolean state, omitting secrets, PII and free-text errors/messages.
- **F5/R2: still closed within scope.** Login copies the password verbatim (`AuthViewModels.kt:261`) and submits the captured value (`:277`). Saved email remains capped at 254. Signup name/phone/password/confirm and recovery password/confirm caps remain, with 65-character signup/recovery passwords invalid under the 8–64 rule. Passwords/codes remain outside SavedStateHandle. Legacy raw saved-field restoration and silent email/phone cutoff remain the previously documented, nonblocking limitations.
- **S2:** host navigation/restoration automation is still absent. Holder JVM tests do not establish MainActivity's saveable hand-off or rendered retry behavior. Retained as a verification limitation, not a new blocking demand.
- **Previous S1:** the always-silent fresh-start sequence now times out correctly. The same user-visible failure remains reachable through T1, so the finding cannot be closed in full.
- **Previous S3:** the 500 ms dependency is removed. The replacement is assessed below; no environment-dependent timing finding remains.

## S3/F12: deterministic seam and exact behavior

`core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt:190` adds a default no-op `step` lambda. Existing production calls still supply only unit/grouped (`ProviderScreens.kt:460`, `:461`, `:473`), so they execute the same separator/output/mapping arithmetic with constant-cost no-op calls. No existing source caller was rebound or given a different unit/grouping mode. No binary compatibility promise for a separately published library is involved in this monorepo build.

The round-2 proof still applies: separator positions are `k in 1..n-1` with `(n-k)%3==0`, the first separator is 3 when `n%3==0`, the closed-form count matches the old count, and the binary inverse selects the same largest original offset. Empty input still returns the original text and identity mapping. Default seam calls do not change these values. The reference test copied from HEAD and the comma-boundary checks are unchanged; their intentional purpose is compatibility, so passing them on the old algorithm is expected.

I independently counted the current source's callback invocations for the test's five round trips plus suffix-end mapping:

| Implementation/counting convention | 3,000 digits | 30,000 digits | 10× input ratio |
| --- | ---: | ---: | ---: |
| Current linear seam | 3,143 | 30,181 | 9.603× |
| Old algorithm, instrumenting the actual inner predicate visits and inverse iterations as in the reported red run | 36,031,500 | 3,600,315,000 | 99.921× |

The current values meet both `large <= 90_000` and `large <= 12*small` (`NumberUnitTransformationTest.kt:67`–`:68`). For the instrumented old code, **both** are false. Counting the old work gives `4*n*n + 21*n/2` for these even test lengths, matching the fixer's reported 3,600,315,000. The red log fails at the first absolute assertion; that alone does not demonstrate execution of the ratio assertion, but the independent counts establish that the ratio also rejects it.

The deterministic budget measures the supplied instrumentation, not elapsed time or arbitrary uninstrumented work. Removing all step calls would make zero counts pass; a quadratic rewrite that omits its inner-work instrumentation is not a faithful complexity mutation. This is an instrumentation limitation, not a current production defect or an additional blocking finding. Current source does call the seam at its stated work points.

Correctness assertions were retained when replacing timing: `n+(n-1)/3+1` equals the previous 40,000 result at n=30,000, and now checks both sizes; the five round trips and end-of-unit assertion remain. The strict wall-clock comparison, and therefore the previously suspected CI scheduling flakiness, is gone.

## Test edits against HEAD and mutation assessment

Verified with the actual git diff/numstat:

- `AuthViewModelsTest.kt`: **9 additions, 0 deletions**. The original 105-character whitespace-preserving repository assertion remains unchanged; the added 64/65/66/105/10,000 checks still fail if login truncation is reintroduced.
- `SignupViewModelTest.kt`: **18 additions, 1 deletion**. The only removed line is the combined restored step/name/phone assertion. Its replacement changes only `"011-123-4567"` to `"0111234567"` (`:66`); step/name, empty secrets, canSubmit, Done restoration, cancellation and prior submission assertions remain. This is exactly the documented round-1 setter normalization, not another weakened assertion.
- `NumberUnitTransformationTest.kt`: **44 additions, 0 deletions against HEAD**. Its original two tests remain unchanged. The round-2 timing test was an addition, not a HEAD test; replacing its timing assertion is justified by S3, with compatibility checks retained and deterministic complexity coverage added.
- OnboardingRepositoryTest, InputSafetyTest and StartupRoleStateTest are absent from HEAD; all were read as untracked additions. The earlier `[null]` → `[]` repository expectation remains appropriate for IO-unavailable, and its final exact PROVIDER assertion still catches catch-and-complete/false-null regressions. The renamed login-email-only safety test still protects the persisted cap; password behavior belongs to the restored/expanded verbatim tests.

New StartupRoleStateTest coverage: the timeout, late-success and retry cases fail without a timeout; Known(null) and delivered-Known restart are deliberate guards that also pass a timeout-free stub. None covers T1. In particular, `onceKnownARestartedCollectionNeverTimesOut` asserts the first list already received Known before cancelling, and the retry test creates a second collector without first modelling host disposal of the old one. Neither is evidence of cancellation-before-delivery safety or MainActivity rendering. Removing the host's confirmation assignment or the error-screen branch could still evade these module tests; S2 remains manual.

## Checks, artifacts and boundaries

Reviewer-executed: full diff/status/staged-diff inspection; current source/new tests/callers and HEAD comparison; both prior-review reconciliation; local library bytecode inspection; the actual compiled-holder cancellation probe described in T1; independent operation-count calculation; `git diff --check` (passed). No production/test mutation, module rebuild or full module test rerun was needed. The probe ran in memory using this worktree's existing compiled classes and jars; JVM temporary location was explicitly this worktree's `.cache/tmp`, performance-data file creation was disabled, and no probe source/output file was created.

Existing XML, **not a reviewer module rerun**:

| Module | Tests | Failures / errors | Skipped |
| --- | ---: | ---: | ---: |
| core-data | 33 | 0 / 0 | 1 |
| feature-auth | 29 | 0 / 0 | 0 |
| feature-provider | 23 | 0 / 0 | 0 |
| core-ui | 2 | 0 / 0 | 0 |

StartupRoleStateTest XML is timestamped `2026-11-01T13:49:11.795Z`; NumberUnitTransformationTest is `13:49:05.698Z`. The existing red log records the three timeout-related failures and first step-budget failure; the green log ends BUILD SUCCESSFUL. These corroborate the reported checks but do not cover T1 or a device flow.

The ten tracked files and three untracked tests remain within the original lease and its 22:17/22:44 extensions, including StartupErrorScreen, holder code and the explicitly permitted provider transformation test. No unrelated tracked edit or staged change was found. F3/F4/F6–F11 were left alone. Earlier reports and the pre-existing October report were not modified. No other worktree/repository, global setting, secret-bearing file, external temp directory, Figma/Notion/Docs write, agent/session/branch, commit/push/PR/merge or device command was used.

## Items still requiring manual device validation in this task

These can be automated in a future Android UI test harness, but were not verified by the present JVM/source checks:

1. Forced persistent storage-read failure: themed frame for about 3 s, then readable error and tappable retry; check current retry presentation versus the intended policy.
2. Success while the error is visible; repeated retry taps and background/foreground around success, especially near event delivery (T1 must first be corrected/tested deterministically).
3. Configuration change and real saved-instance/process recreation on signup, with reads delayed past 3 s and through the error screen: restored destination, confirmed role and nonsecret form fields, including another recreation before graph composition.
4. PROVIDER confirmation with lagging stored CREATOR; signup → role change → login/signup; Back at each stage; no silent role substitution or resurrected old form.
5. Actual Context-backed corrupt DataStore recovery and a failed COM-00 role write, including visible save error and later retry.
6. Error-screen large text/TalkBack/insets and input-cap/IME/cursor behavior; number grouping and cursor positioning in the real provider fields. No Figma visual conformance or device performance gain is claimed.

## worker_done

- Status: REVIEW_COMPLETE / CHANGES_REQUESTED.
- Integration proposal: **NO-GO**, solely blocked by T1's reproduced cancellation/recollection route back to indefinite loading.
- S1 REJECT; F1/R1 ACCEPT WITH NOTE; R3 ACCEPT; F2 ACCEPT; F5/R2 ACCEPT WITH NOTE; F12/S3 ACCEPT.
- S2 remains a manual/navigation coverage limitation. Retry does resubscribe, but the report's fresh-Loading presentation claim is inaccurate and nonblocking.
- Sole deliverable: `docs/orchestration/development-2026-11-01/common-fix-review-gpt-3.md`. Production/tests/prior reviews unchanged; no module rerun or source mutation; all work left uncommitted.
