# Common fixes — independent acceptance review

- Reviewer: common GPT/Codex, independent acceptance reviewer; not the author of these fixes.
- Date: 2026-11-01. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`; branch: `dldnwls07/common`; HEAD: `5ba2b06254a8933c879e1a536deeba3b95452b82`.
- Sole review write: this file. Production code, tests and the fixer's report were not edited. Everything remains uncommitted.
- Read `AGENTS.md`, shared skill constraints, `code-review-excellence` and its required review references, the audit's lease and its final `## Fix result` section. Reviewed every tracked diff line and both new test files, then searched all Kotlin source for changed symbols and read their callers. Findings below follow actual source, not the fixer's conclusions.
- `CONFIRMED` denotes a directly traceable source/test property unless execution is explicitly stated. No device reproduction, live auth result or reviewer-executed mutation run is claimed.

## Verdicts

| Fix | Verdict | Reason |
| --- | --- | --- |
| F1: corruption handler, retry stream, injected DataStore | **REJECT** | Corruption recovery and eventual observation are improved, but an IO failure still becomes an absent role and can make signup use CREATOR. The retry delay leaves an explicit stale-role window. See R1. |
| F2: state `toString()` redaction | **ACCEPT** | All four overrides omit credential and free-text fields; the new test is sensitive to reverting any override. |
| F5: input caps and signup phone normalization | **REJECT** | Persisted input is bounded after new edits, and signup/recovery retain invalid sentinel lengths correctly. Login silently truncates a password and then submits its prefix; shortening the old test hides this regression. See R2. |

Overall: request changes for R1 and R2. R3 is an additional, nonblocking test-coverage issue.

## Findings

### R1 — Medium · CONFIRMED (static) — IO failure still substitutes CREATOR for an unknown/confirmed PROVIDER role

- Changed location: `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:45`.
- Caller chain: `app/src/main/java/com/dasisiheung/android/MainActivity.kt:49`, `:75`, `:78`, `:88`; `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:38`; `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:183`, `:159`.

`retryWhen` emits `emptyPreferences()` on every IOException. The following map converts that into `null`; MainActivity's list wrapper distinguishes it from initial loading, so the graph is shown with `savedRole == null`. `AuthNavHost` then explicitly chooses `UserRole.CREATOR`. Read failure and genuinely missing preference remain indistinguishable.

A concrete permitted sequence is:

1. The role collector gets an IOException, emits `null`, then suspends for 1,000 ms without collecting `store.data`.
2. During that interval, `setRole(PROVIDER)` can succeed. `RoleViewModel` publishes PROVIDER and the role route navigates, but MainActivity ignores the callback's role argument.
3. Until a successful resubscription/emission, MainActivity still supplies CREATOR to signup. Submission captures that argument and passes it to `AuthRepository.signup`. Further read failures can extend the interval; successful writes are not evidence that the current collector has observed them.

There is also no protection against an IO failure on a later collection, for example after lifecycle restart while signup is already open: the fallback can replace the previously displayed provider role with CREATOR. `start` is remembered, so this is not reliably resolved by returning the user to role selection.

The fix removes the old *permanently completed stream*, but does not guarantee a correct role at navigation or submission. Auth is currently fake (`Auth.kt:69`), so this is a confirmed local role/argument defect, not evidence of an incorrectly created server account. The old audit's claim that account type is immutable is unnecessary to establish this bug; current signup copy says role changes are possible later (`Signup.kt:288`).

Required correction: distinguish read-unavailable/loading from an authoritative missing preference, and prevent signup from substituting a default role. Preserve/pass the successfully confirmed selection into navigation or otherwise require a known role before signup submission. Retrying alone does not establish that invariant.

Coverage needed: save PROVIDER *before* the first retry delay expires; verify the role supplied to signup without advancing to a successful read. Also exercise a read failure after PROVIDER has already been observed. `OnboardingRepositoryTest.kt:66` currently advances five seconds before saving, so it misses both paths.

### R2 — Medium · CONFIRMED (static) — password cap changes the credential submitted by login; existing regression assertion was weakened

- Changed location: `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:235`.
- Submission: the same file `:241`, `:242`, `:251`.
- Weakened test: `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/AuthViewModelsTest.kt:45`, `:50`.

Login now stores only `v.take(65)`, while `submit()` still deliberately checks only nonblank values. Consequently any nonblank input longer than 65 characters is submitted as a different credential, without a length error. For the former test's 105-character password, the repository receives its first 65 characters. This does not depend on a real server and follows directly from the captured state passed to `auth.login`.

The 65-character sentinel is coherent for **signup and recovery**: `AuthValidation` accepts 8–64 characters (`core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:84`, `:97`), so their 65-character state stays invalid and their submission gates reject it (`Signup.kt:104`, `:155`; `PasswordRecoveryViewModel.kt:43`, `:139`). Login intentionally does not apply signup rules and has no equivalent sentinel rejection or length hint. The signup maximum alone does not establish a new login restriction.

Changing the original password from 105 to 55 characters retains checks for whitespace preservation, duplicate submission and frozen fields, but removes the assertion that exposed credential truncation. The new cap test only checks stored length; its `NoAuth` does not record calls and it never submits. Green tests therefore do not justify this behavioral change. The earlier local integration report also explicitly described login passwords as unmodified (`docs/orchestration/development-2026-10-28/common-codex-report.md:47`).

Required correction: bound memory without silently authenticating with a truncated password. If an input limit is retained, reject an oversize login input explicitly and retain enough overflow state to block submission; otherwise preserve the existing verbatim-login contract within a separately agreed safe bound. Add repository-argument assertions at the boundary and above it. Do not only lower the old test's input length.

Impact is currently limited by FakeAuthRepository; no claim is made that a real server accepts passwords above 64 characters or that a real login failed. The confirmed regression is the changed credential passed across the existing repository contract.

### R3 — Low · CONFIRMED (static test sensitivity) — corruption test bypasses the production handler registration

- Test: `core-data/src/test/java/com/dasisiheung/android/core/data/OnboardingRepositoryTest.kt:36`.
- Production wiring: `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:33`, `:39`.

The real-file test constructs its own factory and explicitly supplies `onboardingCorruptionHandler`. It proves that this handler can recover a corrupt preferences file and that the repository observes a later save. It does **not** prove that the Context-backed production DataStore uses it.

Mutation thought experiment: remove only `corruptionHandler = onboardingCorruptionHandler` from the production `preferencesDataStore` declaration, leaving the handler constant and injected seam in place. Both new repository tests still use the test-created stores, so both pass while launch-time corruption recovery is broken again. This is a static sensitivity judgment, not an executed source mutation.

Nonblocking improvement: cover production store construction, or share a production construction function that the test actually exercises. Keep the current real-file test as behavioral coverage; describe its limitation accurately.

## Retry, lifecycle and DI checks

- **Unbounded fixed retry: CONFIRMED, Low operational limitation.** `Auth.kt:45` retries upstream IOExceptions indefinitely at a fixed one-second interval with no backoff or terminal read-error state. This is not a tight CPU loop: `delay` suspends. However, MainActivity observes the flow for the whole STARTED activity, including login/signup, not merely the role-selection destination. Persistent storage failure can therefore cause foreground disk-read attempts indefinitely. This is disclosed in the fixer report; it is not by itself the blocking reason for F1 rejection.
- **Cancellation: no new defect found by static inspection.** CancellationException is not an IOException. Cancellation during the fallback emission or delay propagates; the retry predicate does not swallow it. The caller uses `collectAsStateWithLifecycle`, so activity stop/disposal cancels collection and a lifecycle restart recollects. No repository-owned retry job or new application scope was added. Exceptions thrown downstream of `retryWhen`, including by the role map, are not an upstream retry policy. There is no automated persistent-error/cancel/restart test in this patch, so runtime lifecycle behavior remains unverified.
- **Corruption: implementation is present.** The actual production delegate uses `ReplaceFileCorruptionHandler { emptyPreferences() }`; this replaces corrupt data before normal reads/writes resume. This does not repair permission/disk/full-storage failures, which correctly remain IO failures. Both the delegate and test factory were inspected, rather than inferring correctness from the test alone.
- **Hilt constructor: no defect found.** There is one `@Inject` constructor, taking qualified ApplicationContext, delegating to the non-injected DataStore constructor. No DataStore Hilt binding is required. Class `@Singleton` and `AuthModule.roleStore` remain. Existing generated `OnboardingRepository_Factory.java` uses Context; generated `DaggerDasiApp_HiltComponents_SingletonC.java:429`, `:532`, `:633`, `:673` shows MainActivity and RoleViewModel sharing the same singleton provider and constructing through Context. This corroborates existing compilation, rather than claiming a new reviewer build.

## Input and redaction checks

- F2 locations inspected: `AuthViewModels.kt:76`, `:211`; `Signup.kt:106`; `PasswordRecoveryViewModel.kt:44`. Only booleans and fixed enums are printed. No code/password/confirm/demoCode, PII or free-text message/error is interpolated. Data-class copying/equality and UI state access are unchanged. This addresses `toString()` exposure; it does not purport to erase in-memory strings or protect deliberate field logging.
- Email caps trim and retain 254 characters; name retains 31 so the 30-character rule can still fail; signup/recovery retain 65 so their 64-character rule can still fail. The changed setters retain the previous submitting/busy/step guards. Persisted fields after these edits are bounded; passwords and confirmation remain outside SavedStateHandle.
- Signup phone filtering now occurs at the ViewModel boundary and caps to 11 characters (`Signup.kt:149`). The UI already strips ASCII nondigits (`:343`), `PhoneHyphens` expects digit state (`AuthScreens.kt:261`), and submission normalizes the phone (`Signup.kt:156`). Freshly edited, saved and restored phone values therefore use digits; repository submission remains normalized as before. The updated restoration assertion is an appropriate expectation change for values written by the new setter.
- This is **not a migration of existing saved state**. `Signup.kt:123`–`:125` and `AuthViewModels.kt:223` restore raw strings, without caps/phone normalization. Previously saved hyphenated or oversized values remain as-is until the relevant field is edited; signup's generic `edit()` can write them back. The fixer's blanket description of restored phone format applies to new saves, not every old snapshot. This is a pre-existing-state limitation, not a newly introduced crash confirmed here. Neither restoration of an old formatted phone nor restoration of oversized fields is covered by the new tests.
- Truncating email/phone at the allowed maximum can turn an overlong paste into a valid prefix; characters after the cap are dropped rather than reported as invalid. This is a disclosed input-policy change, not evidence that server validation or a device save succeeded. No UI/IME/cursor behavior was tested.

## Mutation-minded assessment of tests

These are source-based sensitivity judgments; no production/test file was reverted or modified. A literal full revert of the constructor seam would make the new tests fail to compile, which is not behavioral proof. The comparisons below keep that seam and revert the relevant behavior.

| Test | Would fail without its targeted behavior? | What it still misses |
| --- | --- | --- |
| `corruptFileReadsAsNoRoleThenSavedRoleArrives` | Yes if the test factory's handler is absent/nonrecovering: fallback reads alone cannot make the corrupt store writable. | Removing only **production** handler registration survives; see R3. Android's real Context path is not exercised. |
| `transientReadErrorDoesNotEndTheRoleStream` | Yes if retry is restored to the old catch-and-complete behavior: later PROVIDER is not emitted. | Saves only after 5 s; no save-during-delay, second error, persistent IO, cancellation, lifecycle restart or signup-role assertion. |
| `stateToStringNeverContainsSecrets` | Yes for independently reverting any of the four overrides; the joined result then contains one of the unique synthetic secret values. | PII/free-text omissions are verified in source, not asserted by this test. |
| `loginCapsEmailAndPasswordSoSavedStateStaysBounded` | Yes for removing either new cap: state/handle lengths differ. | No repository call, 64/65/66 boundary behavior, overflow rejection or credential-preservation assertion. |
| `signupCapsKeepOneOverLimitSoValidationErrorsStillShow` | Yes for removing individual email/name/phone/password/confirm caps; the corresponding length/value assertion detects it. | No actual submit at 64 vs 65, old-state migration or multi-field saved-state-size reproduction. |
| `signupPhoneKeepsDigitsOnlyAndStillValidates` | Yes if the ViewModel stops removing hyphens; state equality fails, even though normalizePhone alone would still pass. | Not a restoration test; not a phone-cap test. |
| `recoveryPasswordIsCapped` | Yes for removing either cap; it reaches the Password step before editing and verifies both lengths. | Does not assert `canSave == false` at 65 or accepted 64-character submission; the gates were checked in source. |
| Edited login test (105 → 55 characters) | Both old and new production versions pass the edited case. | Meaningfully weaker for long-password preservation; R2. Leading whitespace and submit-freezing assertions remain useful. |
| Edited signup restoration test | Reverting ViewModel phone filtering would fail the new digits expectation. | Reuses a handle populated through current setters; does not demonstrate legacy-snapshot migration. |

## Verification and scope

Reviewer-executed checks: `git status --short`, complete tracked `git diff` (including imports/comments and both existing-test edits), empty staged diff, symbol/caller searches, direct source/test reads, HEAD comparison for the changed login test, generated DI inspection, existing result XML/log inspection, and `git diff --check` (passed).

Existing artifacts corroborate the fixer's final run, **not a reviewer rerun**:

| Module | Existing XML tests | Failures / errors | Skipped |
| --- | ---: | ---: | ---: |
| core-data | 31 | 0 / 0 | 1 |
| feature-auth | 21 | 0 / 0 | 0 |
| core-ui | 2 | 0 / 0 | 0 |

The new suites' XML timestamps are `2026-11-01T12:58:38.456Z` (OnboardingRepositoryTest) and `2026-11-01T12:58:42.773Z` (InputSafetyTest), under `.cache/build/<module>/test-results/testDebugUnitTest/`. The existing red log records two repository and five input-safety failures; the green log ends with BUILD SUCCESSFUL and includes lint. Neither log substitutes for mutation coverage of the current production wiring. No new build/unit rerun was necessary to establish the source-level blockers, and none was started; no reviewer build caches or temp files were created.

The reviewed tracked diff consists of four production files (`Auth.kt`, `AuthViewModels.kt`, `Signup.kt`, `PasswordRecoveryViewModel.kt`) and two existing test edits, plus the two new test files and the fixer's audit report. These are within the stated F1/F2/F5 lease. MainActivity has no diff; no unrelated tracked edits or staged changes were found. The pre-existing untracked `development-2026-10-26/common-report.md` was not attributed to this fix and was left untouched.

The fixer's reported first red-run temp-file write outside the worktree was an execution-boundary exception, even though the report says it was removed. Current test code supplies an explicit directory which, under Gradle's core-data module working directory, resolves to this worktree's `.cache/tmp`. I did not search the OS temp directory or independently certify the earlier cleanup. Diff scope compliance does not certify the entire historical execution boundary.

Not run: reviewer module/build/lint rerun, executable mutations, ADB/device/emulator/UI, persistent-IO lifecycle experiment, live auth or server integration. No other worktree/repository was modified; no services, extra agents/sessions/branches, global settings, secrets, commit/push/PR/merge or remote document writes were used.

## worker_done

- Status: REVIEW_COMPLETE / CHANGES_REQUESTED.
- Verdicts: F1 REJECT; F2 ACCEPT; F5 REJECT.
- Blocking: R1 (read failure/lag still supplies CREATOR), R2 (login credential truncation plus weakened regression test).
- Additional: R3 (production corruption-handler wiring can regress without failing new tests).
- Deliverable: `docs/orchestration/development-2026-11-01/common-fix-review-gpt.md` only.
- Production/tests unchanged; no reviewer test rerun; work left uncommitted.
