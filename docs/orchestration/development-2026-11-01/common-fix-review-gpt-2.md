# Common fixes — second independent acceptance review

- Reviewer: common GPT/Codex; independent acceptance reviewer, not the implementation author.
- Date: 2026-11-01. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`; branch: `dldnwls07/common`; HEAD: `5ba2b06254a8933c879e1a536deeba3b95452b82`.
- Sole write: this report. The first review, production code, tests and fixer report were not edited. All changes remain uncommitted.
- Method: read `AGENTS.md`, shared skill constraints, the previous independent review, both lease statements and `## Fix result 2`; inspect the complete current diff against HEAD, both untracked test files and callers of every changed production symbol. Applied the previously loaded code-review-excellence review method. Checked existing test artifacts separately from reviewer-executed checks.
- Labels: **CONFIRMED** means established from the cited source, test or artifact; **SUSPECTED** identifies an unobserved risk. Runtime/process-death/UI execution is not implied by static tracing.

## Verdicts and integration gate

| Fix | Verdict | Acceptance decision |
| --- | --- | --- |
| F1/R1: IO semantics and role hand-off | **REJECT** | The original CREATOR substitution is removed in the traced paths. However, first-read failure now blocks the entire authentication graph indefinitely with only a background frame and no recovery UI. S1 must be addressed. |
| R2/F5: verbatim login password, persisted-input caps | **ACCEPT WITH NOTE** | Credential truncation and the weakened 105-character test are corrected. Remaining legacy saved-state limitations are unchanged and nonblocking; no claim that every in-memory field is bounded. |
| R3: shared production DataStore construction | **ACCEPT** | The production constructor and corrupt-file test now call the same handler-configuring function. The original wiring mutation is no longer invisible to that test. |
| F2: secret-redacted state strings | **ACCEPT** | Still intact; no new exposure in the diff. |
| F12: number/unit transformation | **ACCEPT WITH NOTE** | Linear formatting and equivalent valid-offset mapping are established; the single-shot 500 ms test has an environment-dependent flakiness risk, S3. |

**Overall: NO-GO for proposing this complete patch to integration as accepted.** Resolve S1 without restoring an invented/default role. R2, R3 and F12 do not need to be rejected for the earlier defects, and missing navigation automation alone is not the blocking reason.

## Findings

### S1 — Medium · CONFIRMED (static) — an initial persistent IOException leaves the entire app on a featureless frame indefinitely

- `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:51`
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt:54`, `:60`, `:61`

For a store whose reads always throw IOException, `role` emits nothing and retries once per second forever. MainActivity's collector therefore keeps its initial outer `null`, and `saved?.let { AuthNavHost(...) }` never executes. The only rendered content is the opaque background Box: no role selection, login, error explanation, retry action or in-app exit/recovery control. This is a direct source-level liveness failure, not a claim that the thread is blocked or that a device hang was reproduced.

The corruption handler repairs malformed preference data when replacement can succeed; it does not turn every non-corruption IO failure into a successful read. Thus it does not eliminate this path. Lifecycle stop cancels retries; restarting the activity/process starts another initial read and can reproduce the same blank frame. A process-restored confirmed role cannot help because its `rememberSaveable` is inside the AuthNavHost that has not been composed yet.

This is distinct from the first review's nonblocking note about background polling: the revised policy uses the first read as an indefinite gate on **all** authentication UI. The role-integrity correction is sound, but the new failure presentation regresses from visible role-selection/save-error handling to an unexplained empty screen.

Required correction: expose a read-unavailable/error state and a visible recovery/retry path after a bounded loading phase, while keeping unavailable distinct from a successful missing-role result. It is acceptable to keep signup disabled until a known/confirmed role exists. Do not fix this by emitting an empty role or silently substituting CREATOR again. Add a persistent-error host/state test demonstrating that an error/recovery state becomes visible and that a later successful read can resume.

### S2 — Low · CONFIRMED (test coverage) — helper tests still do not protect the MainActivity hand-off or restoration wiring

- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/SignupViewModelTest.kt:83`, `:92`
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt:81`, `:86`, `:95`

The new tests call `signupRole` and the ViewModels directly. They do not construct the host, navigate, save/restore its state or execute its unknown-role effect. Removing `confirmed = it` from MainActivity, replacing `rememberSaveable` with `remember`, or reintroducing a host-local default while leaving the helper intact would leave these tests green. These are static mutation-sensitivity judgments; I did not mutate files.

The helper tests are useful, and the inspected host wiring is currently correct for the role paths below. Their names must not be treated as evidence that process death, back-stack behavior or `onChangeRole` ran. Navigation/state-restoration coverage would protect those integration points; lack of that coverage is a nonblocking note rather than an invented runtime failure.

### S3 — Low · SUSPECTED CI flakiness; hard timing dependency CONFIRMED — 500 ms is not a deterministic complexity assertion

- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/NumberUnitTransformationTest.kt:55`, `:57`, `:64`

The ordinary unit test times one invocation, including mapping/assertion work, and requires `< 500 ms` without warmup or control of scheduling/GC/CPU contention. Correct linear code can fail on a sufficiently stalled worker; sufficiently fast execution of old code is not universally excluded by a wall-clock threshold. No actual flaky CI failure was observed here.

The red log and fixer report are consistent with the old algorithm failing locally, but do not make the budget portable. Keep deterministic output/mapping coverage and move timing enforcement to a controlled performance check, or otherwise separate this environment-dependent signal from ordinary functional acceptance. This does not invalidate the production rewrite's structural complexity improvement.

## R1: replay of the original defect and requested role scenarios

The previous review's sequence was: IOException emits `null` → PROVIDER saved during retry delay → MainActivity ignores confirmed selection → signup receives CREATOR. The revised sequence differs at both critical edges: IOException produces **no** role emission (`Auth.kt:51`), and a successful confirmation is captured before navigation (`MainActivity.kt:85`–`:88`). The helper returns `confirmed ?: saved`, and signup cannot render with a null result.

| Scenario | Source trace and conclusion |
| --- | --- |
| PROVIDER saved during the first retry delay | No fake `null` is emitted. After successful reading, PROVIDER arrives. In a fresh launch the host is still gated until that read; the direct ViewModel/helper test does not remove this host gate. No CREATOR fallback occurs; persistent gate failure is S1. |
| Failure after PROVIDER was observed | No new value replaces it. MainActivity's existing collector state retains the last observation. The repository is a cold Flow, not a replay cache; a new activity's collector starts from loading. The new scripted-store test covers the same-collector case. |
| Confirmed PROVIDER, stored CREATOR lags | `signupRole(PROVIDER, CREATOR)` returns PROVIDER. The callback assigns `confirmed` before navigating. The reverse choice also works because the expression is symmetric with respect to the role values: the confirmed value wins. |
| Both role sources unknown | `signupRole(null, null)` returns null. The signup destination returns before calling SignupRoute and schedules navigation to COM-00, clearing the old graph stack (`MainActivity.kt:95`–`:97`). No signup submission can originate from that rendered branch. |
| Back from signup to login, then signup again | `confirmed` belongs to AuthNavHost, outside destination entries, so popping signup does not discard it. Both transitions use the same nullable guard and helper. There is no route-specific CREATOR default. |
| `onChangeRole` from signup | It clears the old graph stack and opens COM-00 (`MainActivity.kt:101`). The earlier role entry was popped on confirmation, so the new entry obtains a fresh RoleViewModel. Its confirmed state begins null (`AuthViewModels.kt:26`), and another successful setRole is required. The new callback replaces the parent `confirmed`; the old stored role cannot override it. Simply opening COM-00 does not overwrite the previous confirmation. Backing out of that new root does not reveal the popped signup form. |
| Ordinary saved-instance/process restoration | The parent selection is a nullable enum held with `rememberSaveable`; enum values are Serializable and suitable for Android saved state. Once the host is composed, the saved selection can be restored with the NavController and wins over a lagging store value. `start` is recomputed on a new host, while NavController may restore its stack; even a restored signup destination still passes through the null guard. This is a source trace, not an executed process-death test. |
| No usable restored selection | A successful store read supplies the persisted role; a successful empty/unknown role causes COM-00 selection or the signup guard. A failure supplies no result and causes S1. No value is synthesized as CREATOR. |

`RoleSelectionScreen` still initially highlights CREATOR (`AuthScreens.kt:112`), but the user must explicitly confirm it and saving must succeed before the callback. That existing visible selection default is different from the removed invisible substitution. `Auth.kt:52` can also map an unrecognized stored enum to null, so the report's wording that null means only an absent key is slightly too narrow; this case is safely guarded as well.

I found no remaining automatic CREATOR substitution in these inspected paths. This is not a proof about arbitrary platform failures or unsaved state; device restoration and navigation remain unexecuted. The original R1 role-integrity defect is closed, while S1 prevents acceptance of F1 as a whole.

Cancellation remains sound by inspection: retry handles only IOException; CancellationException and cancellation of `delay` propagate. `collectAsStateWithLifecycle` scopes collection to the activity lifecycle. The fixed one-second retry remains unbounded while collected, including on login/signup, and there is still no explicit terminal read-error state. No persistent-error/cancellation/restart unit test was added.

## R2 and F5: source and test changes are justified

`EmailLoginViewModel.onPassword` now copies the input unchanged (`AuthViewModels.kt:235`); `submit()` captures that state and sends the same password to the repository (`:251`). Its original nonblank-only login contract and submitting guard remain. Replaying the prior 105-character example now sends all 105 characters.

I compared with **git HEAD**, not only the previous review:

- The original `loginSubmitsOnceTrimsEmailAndKeepsPasswordVerbatim` body is restored, including `"  pw " + "x".repeat(100)` and the exact repository-password assertion. Its previous 105→55 weakening is gone; the current tracked diff adds a test rather than weakening that existing body.
- The added boundary test (`AuthViewModelsTest.kt:54`) checks repository arguments at lengths 64, 65, 66, 105 and 10,000. Reintroducing `take(65)` would fail at 66; 64/65 intentionally pass with or without that cap. The original test also protects leading whitespace and submission locking.
- `InputSafetyTest.kt:43` was renamed to `loginCapsEmailSoSavedStateStaysBounded` and no longer inputs/asserts a capped password. **This removal is justified**: the discarded assertion encoded the rejected behavior, passwords are never written to SavedStateHandle, and their actual submission behavior now has stronger tests elsewhere. Both state and handle still assert the email cap of 254. This is not loss of a HEAD regression test: InputSafetyTest remains an untracked addition and is absent from HEAD.
- Signup/recovery retain their 65-character sentinels, with 8–64 validation and submission gates, and remain distinct from login. Name 31 and phone 11 caps remain. The changed signup restoration expectation still reflects newly saved digit-only input rather than a migration of legacy input.

The previous legacy-snapshot note remains: `Signup.kt:123`–`:125` and `AuthViewModels.kt:223` restore raw fields. Previously saved overlong/formatted values are not sanitized until edited and can be written back by signup's generic edit function. Silent email/phone cutoff and lack of UI/IME testing are unchanged, nonblocking limitations of this scoped fix. Login passwords remain unbounded **in memory**, as before HEAD; acceptance here concerns persisted-state size and verbatim credential behavior, not a universal memory-size guarantee or a live login.

F2's four redacted `toString()` overrides are unchanged, still interpolate only fixed state/booleans, and remain covered by the unique-secret test. No new logging or saved password/code path was introduced.

## R3: original mutation gap is closed

`onboardingStore` in `core-data/.../Auth.kt:38`–`:39` installs the corruption handler. The production Context constructor (`:45`) calls that function with `preferencesDataStoreFile("onboarding")`, retaining the old filename/location. The corrupt-file test (`OnboardingRepositoryTest.kt:33`) calls the same function with its controlled file and scope, rather than installing a separate test-only handler.

Removing the shared handler now changes both production construction and the test. The existing `.cache/fix2-r3-mutation-2026-11-01.log` specifically records `corruptFileReadsAsNoRoleThenSavedRoleArrives` failing with TimeoutCancellationException, four tests/one failure; this matches repeated corruption read failures with no emission under the revised retry contract. The current source contains the handler again, and the later XML shows all four repository tests passing. This corroborates the reported mutation/restoration; I did not independently execute the mutation or certify an unrecorded source snapshot.

Production's factory default scope is IO + SupervisorJob; callers/tests may inject a scope. The old process-wide delegate has become a singleton-owned factory instance. Caller search and generated Hilt code show only the singleton repository constructing the production file; MainActivity and RoleViewModel share that provider. No duplicate production DataStore for the same path, DI binding requirement or new constructor qualifier problem was found. Directly constructing multiple Context repositories in future would violate that ownership, but no current caller does so.

## Test assertion changes and mutation sensitivity

`transientReadErrorDoesNotEndTheRoleStream` is absent from git HEAD, so its first-round assertion cannot be compared as a tracked deletion against HEAD. I compared its current source to the first review and first fix result. Changing its first expectation from `[null]` to `[]` is a **legitimate contract correction**: IO-unavailable must not become an authoritative missing preference. Its final exact `[PROVIDER]` assertion (`OnboardingRepositoryTest.kt:66`) still requires resubscription and also rejects an extra false-null emission. Catch-and-complete or retry-with-fallback regressions fail that test; a stream that never emits anything fails the final assertion.

The new save-during-delay test covers the earlier missing interval at 100 ms; the late-error test covers keeping the previous observation. These tests do not exercise the host gate or Android lifecycle. The new helper tests fail if the helper itself is reverted to the extracted `saved ?: CREATOR` behavior, but not for host-only regressions (S2). The source-reviewed builder mutation is sensitive as described above. Redaction, signup caps, phone filtering and recovery caps remain sensitive to reverting their respective behaviors. No existing provider test assertion was removed; its original two tests are unchanged against HEAD.

## F12: output and cursor equivalence

Inspected `core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt:189`–`:215`, the actual old algorithm from git HEAD, the copied reference in the test, and all production callers. Provider area/capacity fields use ungrouped units; price uses grouped `원` (`ProviderScreens.kt:460`, `:461`, `:473`), via Field → DsTextField → BasicTextField's visualTransformation. Their inputs are still filtered to digit state; no field policy was changed.

For nonempty input of length n, the old separator positions are exactly `k` in `1..n-1` with `(n-k) % 3 == 0`. The new first separator is `n % 3`, except remainder zero uses **3**, not 0. With `m = min(i,n-1)`, the count is zero for `m < first`, otherwise `floor((m-first)/3)+1`. All divisions occur on nonnegative values in that branch. Thus the new count equals the old predicate count for every valid original offset.

- n=1 or 2: no separator. n=3: first=3 but m≤2, so no separator. n=6: exactly k=3; n=9: k=3,6. Other remainder classes are handled by first=1 or 2.
- The body inserts a comma at those exact positions in one pass and appends the same suffix. Empty input returns the original AnnotatedString and identity mapping before any suffix/count calculation, as before.
- `f(i)=i+commas(i)` is strictly increasing. The binary search returns the largest i satisfying `f(i)≤offset`, exactly the old `.last` rule. Comma gaps select the preceding original position; suffix offsets select n. Ungrouped mapping is identity over the digits and clamps suffix positions to n. Nonempty span handling is unchanged from the old recreated AnnotatedString.
- Equivalence is asserted for valid Compose offsets, not invalid negative indices outside the mapping contract.

Reviewer-executed independent mathematical check (inline Python, no files/caches): compared the old predicate count against the new formula, old/new output, and floor inverse versus the new binary search for every length **0–512**, grouped/ungrouped, with suffixes `""`, `"원"`, `" m²"`, and an emoji suffix using its UTF-16 length. **4,104 output configurations and 1,234,612 transformed-offset comparisons passed**, plus all original offsets. This is an independently transcribed algorithm check, not a Kotlin/JUnit execution. The derivation above establishes why the agreement extends beyond sampled lengths.

The patch's reference test correctly matches the HEAD algorithm for lengths 0–13 and all valid offsets, including every remainder class. It is expected to pass when the optimization is reverted: it protects compatibility, not speed. The explicit comma-boundary test has the same role. The 30,000-digit case checks output length, selected round trips and suffix end; those correctness assertions also pass on the old implementation. Only its timing assertion distinguishes the old implementation on the reported machine. S3 records the limit of that evidence. Structurally, filter is now O(n + suffix length), original-to-transformed O(1), and inverse O(log n), instead of repeated linear counts and a linear inverse scan containing those counts.

## Verification, remaining notes and boundaries

Reviewer-executed: full tracked diff/status/staged-diff inspection, new-file reads, caller and builder searches, HEAD comparisons, previous-review reconciliation, generated DI inspection, existing XML/log inspection, the independent mapping check above, and `git diff --check` (passed). No module rerun was needed to establish the static liveness blocker and algebraic mapping result; none was started, and no reviewer build caches were created.

Existing artifacts, **not reviewer reruns**:

| Module | XML tests | Failures / errors | Skipped |
| --- | ---: | ---: | ---: |
| core-data | 33 | 0 / 0 | 1 |
| feature-auth | 24 | 0 / 0 | 0 |
| feature-provider | 23 | 0 / 0 | 0 |
| core-ui | 2 | 0 / 0 | 0 |

OnboardingRepositoryTest's XML timestamp is `2026-11-01T13:26:34.970Z`; the feature-auth suites are at `13:24:43Z` and NumberUnitTransformationTest at `13:24:39.762Z`. The existing green log ends BUILD SUCCESSFUL; the mutation log records the expected named test failure. Those artifacts corroborate the fixer's runs but cannot cover missing host/restoration cases or prove a portable timing budget.

The tracked diff comprises ten files and stays within the original lease plus its **22:17 extension**: MainActivity; core-data Auth; core-ui Components; feature-auth AuthScreens/AuthViewModels/Signup/PasswordRecoveryViewModel; auth tests; and the specifically permitted provider transformation test. AuthScreens changes are confined to the hand-off helper. The two untracked test files are permitted. No unrelated tracked edit or staged change was found. The older untracked common report and first independent review were left untouched. F3/F4/F6–F11 were not opportunistically changed.

Earlier notes resolved/retained: original R1 substitution **resolved**, R2 truncation/test weakening **resolved**, R3 shared-handler mutation gap **resolved**; persistent retry remains and its first-load UX now blocks acceptance (S1); cancellation/DI static checks remain sound; legacy saved-state migration and cutoff UX limitations remain noted rather than reclassified as new regressions. The first-round temp-directory incident was not re-investigated outside this worktree. This review used no device, ADB, emulator, live server, extra agent/session/branch, global setting, secret-bearing file or external write. No commit, push, PR or merge was performed.

## worker_done

- Status: REVIEW_COMPLETE / CHANGES_REQUESTED.
- Integration proposal: **NO-GO** for the complete patch until S1 is resolved.
- Original R1 role substitution, R2 credential truncation and R3 wiring gap: closed in current source.
- Verdicts: F1/R1 REJECT (first-load failure UX); R2/F5 ACCEPT WITH NOTE; R3 ACCEPT; F2 ACCEPT; F12 ACCEPT WITH NOTE.
- Notes: S2 host/restoration coverage gap; S3 suspected timing-test flakiness; legacy saved-state limitations unchanged.
- Sole deliverable: `docs/orchestration/development-2026-11-01/common-fix-review-gpt-2.md`. Production/tests/first review unchanged; no reviewer module rerun; everything left uncommitted.
