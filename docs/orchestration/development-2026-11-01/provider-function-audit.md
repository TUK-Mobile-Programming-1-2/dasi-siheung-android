# feature-provider per-function audit (security · efficiency · exception handling)

> **Lease (2026-11-01 fix A-1/A-4/A-5, sole writer Claude Opus 5.5):** feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/{ProviderAttachmentUi.kt, ProviderData.kt, ProviderViewModel.kt, ProviderScreens.kt (only if A-5 needs it)} and feature-provider/src/test/**. A-2, A-3, opus-1 untouched.

> **Lease extension (2026-11-01 rework after `provider-fix-review-gpt.md`, R-1..R-4, sole writer Claude Opus 5.5):** same provider main files incl. `ProviderScreens.kt` (R-1 VM-side, R-3 fallback), `ProviderAttachments.kt`/`AndroidProviderAttachments.kt` only if needed (not needed, untouched), and feature-provider/src/test/**. A-2, A-3, R-5, R-6, opus-1 and core-ui untouched.

> **Lease extension 2 (2026-11-01 round 3 after `provider-fix-review-gpt-2.md`, S-1..S-5, sole writer Claude Opus 5.5):** ProviderViewModel.kt, ProviderData.kt, ProviderScreens.kt, ProviderAttachmentUi.kt and feature-provider/src/test/**. Only ProviderViewModel.kt and the two test files actually changed in this round. A-2, A-3, R-5, R-6, opus-1 and core-ui untouched.

Auditor: Claude Opus 5.5 (claude-opus-5-5), low effort. Worktree `provider`, branch `dldnwls07/provider`, HEAD `8dd3cf9`, clean tree at start.
Audit only: **no production or test code changed, no Gradle/lint/tests run** (static source review). This file is the only write.
The graphify test-root graph was not opened; I read every main source file directly, so the 3 parser-gap files (`ProviderAttachmentUi.kt`, `ProviderChoiceUi.kt`; `Signup.kt` is out of scope) were covered from source.

## Summary

| Severity | Security | Efficiency | Exception handling |
| --- | --- | --- | --- |
| High | 0 | 0 | 0 |
| Medium | 0 | 1 (A-1) | 0 |
| Low | 0 | 1 (A-2) | 3 (A-3, A-4, A-5) |

No security finding in feature-provider. The trust boundary (SAF URIs, attachment bytes, MIME claims, display names) is handled carefully. Details are under "Checked and fine".

## Findings

### A-1 · Medium · Efficiency · CONFIRMED — every attachment change re-decodes every photo thumbnail
- **Where:** `ProviderAttachmentUi.kt:97` and `:179` (`PhotoThumb`, keyed on `version`); the version is bumped at `ProviderViewModel.kt:262` (`selectAttachments`) and `:310` (`recheckAttachments`).
- **Evidence:** `attachmentVersion` is one global counter. Every `PhotoThumb` puts it in `key(file, reader, version)`, so adding one photo or one proof restarts `produceState` for all photos. Each `AndroidProviderAttachments.preview` opens the document twice: once for the bounds read (`:78`) and once to decode (`:83-86`).
- **Impact:** with 10 photos, one more pick causes about 20 content-resolver opens and 10 sampled decodes on IO. Each thumbnail also flickers back to its spinner, and the extra IPC load lands on the attachment step.
- **Minimal fix:** drop `version` from the key. A recheck that changes `access` already produces a new `LocalAttachment`, which changes `file` and so the key.
  ```kotlin
  val preview by key(file, reader) { produceState(Preview()) { … } }
  ```
  Then also remove the now-unused `version` parameter and `attachmentVersion` (only if no other reader uses it; grep shows UI only).
- **Test:** a Compose UI test counting `preview` calls. Not JVM-unit-testable with the current dependencies.

### A-2 · Low · Efficiency · CONFIRMED — attachments are fully re-read several times; final submit is serial
- **Where:** `ProviderAttachments.kt:63-73` (reads up to `maxBytes + 1`), `AndroidProviderAttachments.kt:45-49` (a second open for image bounds), `ProviderViewModel.kt:327-337` and `:366` (`checkedAttachments` on submit).
- **Evidence:** every inspect streams the whole file to count bytes regardless of the declared size. On final submit, the proof and all photos are re-inspected sequentially: worst case 20 MB + 10 × 10 MB ≈ 120 MB read through binder, plus the bounds re-opens. Back is blocked the whole time (`back()` returns true while `submitting`, `:114`).
- **Impact:** a multi-second "submitting" state on slow providers such as cloud documents. Correctness is fine, and reading the full file is a deliberate choice not to trust size claims.
- **Minimal fix (optional):** keep the full-read policy but bound the latency. Run the per-file checks concurrently with a small limit, or accept a declared size ≤ limit together with a header sniff on the re-check pass only. This is a product/security trade-off; I'd keep it as-is until a real upload API exists.
- **Test:** a JVM test with a counting fake reader can assert how many inspects happen per submit.

### A-3 · Low · Exception · SUSPECTED (only a fake repo exists) — no timeout while back is locked
- **Where:** `ProviderViewModel.kt:114` (`back()` returns true while submitting), `:204-225` (`act`), `:364-385` (submit), `:298-316` (recheck, no `onlyIfNeeded` escape for a stuck reader).
- **Evidence:** `repo.approve/reject/submit` and `attachmentReader.inspect` run with no `withTimeout`. If a call never completes, `submitting` stays true forever. The bar, back, edits and dialogs are all gated on it, so the user's only exit is killing the app.
- **Impact:** a stuck UI once a real network repository or a hung document provider is involved. With the current `FakeProviderRepository` it cannot happen (fixed `delay`). `Session.kt:20` already notes the Retrofit client needs a bounded `callTimeout`.
- **Minimal fix:** wrap the suspend calls inside `act`/submit in `withTimeout(…)` and map `TimeoutCancellationException` to the existing retry toast. Catch it before the generic `CancellationException` rethrow, because it is a subclass. Alternatively, rely on a bounded `callTimeout` in the real repository and document that the contract requires it.
- **Test:** yes (JVM). Use a repo whose `approve` awaits a never-completed `CompletableDeferred`, call `advanceTimeBy(timeout + 1)`, then assert `submitting == false` and that the toast is set.

### A-4 · Low · Exception · CONFIRMED — "already processed" on reject is shown as a retryable error
- **Where:** `ProviderData.kt:148` (`check(...) { "이미 처리된 신청이에요" }` throws `IllegalStateException`) and `ProviderViewModel.kt:222` (only `ApprovalBlockedException` messages reach the UI).
- **Evidence:** `approve` signals the terminal state with `ApprovalBlockedException`, but `reject` uses a plain `check`. `act` maps the plain exception to "처리하지 못했어요. 다시 시도해 주세요", and a retry can never succeed.
- **Impact:** a fatal error looks retryable. The fake is also the contract example a real repository will copy.
- **Minimal fix:** in `reject`, `if (requests.none { it.id == id && it.status == RequestStatus.Pending }) throw ApprovalBlockedException("이미 처리된 신청이에요")`. Also document on `ProviderRepository.reject` that it throws `ApprovalBlockedException`, mirroring `approve`.
- **Test:** yes (JVM). Set the fake's request to Confirmed, open Review, ask/confirm reject (the VM `isPending` guard must be bypassed via a repo whose state diverged), then assert the toast is "이미 처리된 신청이에요".

### A-5 · Low · Exception · SUSPECTED — Review renders blank when its request disappears
- **Where:** `ProviderScreens.kt:362` (`state.requests.firstOrNull { … } ?: return`).
- **Evidence:** if the request is missing, `ReviewScreen` emits nothing: no top bar, no message, no back arrow, and only system back works. Today, reject/approve remove the Review from the stack (`ProviderViewModel.kt:216`), so the fake data cannot reach this. A future `load()` refresh that drops the request while Review is open would.
- **Minimal fix:** in `load()`, when the new `requests` lack the open Review's id, drop that Review from the stack and toast "신청을 찾을 수 없어요". Or render the TopBar plus that message instead of `return`.
- **Test:** yes (JVM) for the VM variant, using a repo whose second `requests()` omits `r1`.

## Checked and fine (by function)

**ProviderAttachments.kt**
- `requireContentUri`: content scheme + non-blank authority only, with no file/path handling, so no traversal surface.
- `inspectAttachmentStream`: bounded to limit + 1 bytes and an 8 KB buffer, never buffers the whole file; magic-byte sniffing; a MIME claim mismatch is rejected; display name stripped of control/bidi characters and capped at 200; a 0-byte read is guarded.
- `headerType`: bounds checked. `tooLarge` and `UnavailableAttachmentReader` are fine.
- `LocalAttachment` keeps only metadata, so no bytes or credentials reach saved state.

**AndroidProviderAttachments.kt**
- `inspect`: runs on IO via `runInterruptible`. `CancellationException` is rethrown first, an `IOException` after interrupt is mapped back to cancellation, and Security/IO/IllegalArgument exceptions map to safe Korean text with no internals leaked.
- `preview`: bounds read first, then a sampled decode (≤512 px), with the input byte-limited. The `OutOfMemoryError` catch is a narrow, deliberate exception, and a cancelled decode is recycled. Publishing a bitmap never recycles it.
- `LimitedInput`: `skip`/`reset`/`mark` cannot bypass the budget.
- No persistent URI grant is taken.

**ProviderViewModel.kt**
- `load`: per-dataset revisions; cancellation rethrown; `loading` always reset.
- `open`, `back`, `selectRequestTab`, `showPendingRequests`, `selectTab`, `onBottomTab`, `openChat`, `hostUnavailable`: tap-time gates; no stuck state.
- `ask`, `cancelConfirm`, `isPending`, `act`: `submitting` is reset on success, failure and cancellation.
- `editDraft`, `selectBuildingUse`, `setFacilitySelected`, `clearFacilities`: fine.
- `selectAttachments`: photo cap enforced before any IO; a failed batch is all-or-nothing; the revision guards prevent stale writes; `attachmentBusy` is reset in `finally` and by `cancelAttachmentWork`.
- `removeAttachment`, `cancelAttachmentSelection`, `attachmentPickerUnavailable`, `recheckAttachments`: the per-file catch converts failures to `Unavailable` and rethrows cancellation.
- `inspectAttachment`: re-validates the reader output (uri, kind, size, MIME), so the reader is not trusted.
- `checkedAttachments`, `goToStep`, `nextStep`: final all-step gate; on failure the draft is kept.
- `saveDraftAndExit`, `toastShown`, `replaceTop`: fine.
- Saved state (`init` collector, constructor restore): only draft metadata, step, root and filter are saved. Restored attachments are forced to `NeedsCheck`; mistyped keys fall back safely; there are no unchecked casts (`as?` everywhere).

**ProviderData.kt**
- `overlaps`, `conflictsOf`, `confirmedOverlap`: O(n) per call over a small list.
- `approve` is all-or-nothing.
- `SpaceDraft.forRestore` and `stepError` (`toIntOrNull` handles overflow).
- `FakeProviderRepository` is clearly marked fake and has no I/O.

**ProviderPresentation.kt**
- `forDisplay` rejects blank or duplicate codes; `choice` uses `singleOrNull`; `describeProviderChoice`, `withBuildingUse` and `withFacility` never persist labels and accept no stale codes.

**ProviderAttachmentUi.kt**
- `rememberProviderAttachments`: uses the application-context resolver, so no Activity leak.
- `rememberAttachmentPickers`: registered at the route, survives rotation; launch failures are caught (`ActivityNotFoundException`, `IllegalStateException`).
- `LocalAttachmentSection`, `AttachmentRow` (delete has a labelled 48dp target), `AddButton` and `attachmentSize` are fine.
- `PhotoThumb` disposal is fine (A-1 covers only its key).

**ProviderChoiceUi.kt**
- `ProviderChoiceField`: `retry!!` at `:102` is safe because `showRetry` requires `retry != null` and `retry` is a local `val`. The `LaunchedEffect(shown, enabled)` keys are correct, and the `rememberSaveable(title)` open flag is fine.

**ProviderScreens.kt**
- `ProviderRoute`: lifecycle-aware `collectAsStateWithLifecycle`; ON_RESUME recheck uses `onlyIfNeeded`; the toast `LaunchedEffect(state.toast)` re-shows after rotation and is cleared only after display.
- `defaultProviderViewModel`: empty DEFAULT_ARGS, so intent extras cannot seed state.
- `Icon`, `Pill`, `Btn` (48dp minimum), `TopBar`, `StateBox` (retry path), `ReviewScreen` dialogs (all guarded VM actions) and `KV` are fine.
- No `Log`/`println` anywhere in the module, so no PII or URI logging.

**ProviderTabBar.kt** was reviewed on 2026-10-29 (`codereview-opus.md`); there is no security, efficiency or exception surface.

**Manifest:** feature-provider has no `src/main/AndroidManifest.xml`, so it declares no components and no exported surface.

## Not reached / only skimmed
- `ProviderScreens.kt:215-355`: `HomeScreen` body, `SpaceCard`, `Stat`, the `RequestsScreen` list. I only checked them by grep for `!!`, casts, `remember`/`LaunchedEffect`, logging and list ops (only O(n) `count`/`filter`/`firstOrNull` over small lists).
- `ProviderScreens.kt:470-636`: the `RegisterScreen` step bodies, `RegisterActions`, `Field`, `EquipRow`, `Summary`, `NumberUnitTransformation`, `dashedBorder`. Same grep-only depth. Input filtering is digits-only (`:498,499,517`), and validation lives in `stepError`, which was reviewed.
- Tests: I did not judge coverage line by line. I only identified the JVM-testable gaps per finding (A-2 to A-5 have no existing test; A-1 needs Compose UI tests).
- No device, TalkBack, rotation, Gradle, lint or unit-test run, so nothing in this report is runtime-verified.

## For common (read as callers only; not provider-owned)
- `app/src/main/AndroidManifest.xml:4-10`: `android:allowBackup` and `dataExtractionRules`/`fullBackupContent` are unset, so they default to on, and the DataStore `onboarding` file (role choice) is included in cloud/device-transfer backup. Low today. It becomes important once `SessionStore` gets a real implementation: tokens must be excluded or kept in a Keystore-backed store, as `Session.kt:10-11` already requires.
- `app/src/debug/AndroidManifest.xml:6-8`: `ProviderPreviewActivity`, `ServerCheckActivity` and `MapCheckActivity` are `exported="true"`. They exist in the debug source set only; ensure they never move to main.
- `app/src/debug/res/xml/network_security_config.xml`: cleartext is limited to `10.0.2.2` in debug only, with base-config cleartext off. Fine.
- `core-data/.../Session.kt`: `SessionTokens.toString` is redacted, and refresh/logout are serialized with a mutex plus a generation counter. There is no production `SessionStore` yet, so storage cannot be audited.

## Fix result

Fixer: Claude Opus 5.5, 2026-11-01. Fixed A-1, A-4, A-5 only; A-2, A-3 and opus-1 (tab bar vs common bar) untouched. Uncommitted.

| Finding | Change | Test |
| --- | --- | --- |
| A-1 | `ProviderAttachmentUi.kt:97,178-180`: `PhotoThumb` keyed on `(file, reader)` only; `version` param removed. `ProviderViewModel.kt`: `attachmentVersion` field and its two bumps removed (grep: UI was the only reader, no test referenced it). | Not JVM-testable (Compose `produceState`/`key`). **Manual check needed:** with 2+ photos selected, add one more and confirm the existing thumbnails don't flash back to the spinner; after background→resume with a revoked grant, the affected row updates. Not run. |
| A-4 | `ProviderData.kt`: `FakeProviderRepository.reject` throws `ApprovalBlockedException("이미 처리된 신청이에요")` (mirrors `approve`); KDoc added on `ProviderRepository.reject`. | `ProviderViewModelTest.rejectOfAlreadyProcessedRequestSaysSoInsteadOfRetry` (the fake's request is confirmed behind the VM's back) |
| A-5 | `ProviderViewModel.kt` `load()`: a Review whose id is missing from the applied requests is removed from the stack, and the toast is set to "신청을 찾을 수 없어요". `ProviderScreens.kt` not needed. | `ProviderViewModelTest.reloadWithoutOpenReviewRequestPopsReview` (second `requests()` omits r1) |

TDD: both new tests were written first, and the red run failed exactly them ("25 tests completed, 2 failed"). They pass after the fix.

### Commands (inside this worktree, caches `.cache/audit-2026-11-01/opus/`)
Env: `GRADLE_USER_HOME=$PWD/.cache/audit-2026-11-01/opus/home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ANDROID_USER_HOME=$PWD/.cache/android JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=$PWD/.cache/audit-2026-11-01/opus/tmp`, gradle 9.8.0 wrapper dist, `--offline --no-daemon --project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle -Pkotlin.compiler.execution.strategy=in-process`.
1. Red: `:feature-provider:testDebugUnitTest --tests '*ProviderViewModelTest'`: 25 tests, 2 failed (the two new tests). Expected.
2. Green: `:feature-provider:testDebugUnitTest --rerun :feature-provider:lintDebug`. XML totals: NumberUnitTransformation 2, ProviderAttachmentState 11, ProviderAttachments 7, ProviderChoiceState 3, ProviderNavigation 11, ProviderPresentation 7, ProviderViewModel 25, for **66 tests, 0 failures, 0 errors, 0 skipped**. Lint (`lint-results-debug.txt`): **0 errors, 7 warnings**, all pre-existing (ConfigurationScreenWidthHeight ProviderScreens:478, VisibleForTests ×2 ProviderViewModel:44 default ctor, UseKtx ×2 AndroidProviderAttachments, VectorPath ×2 drawables). None is on a changed line.

### git diff --stat
```
 .../feature/provider/ProviderAttachmentUi.kt       |  7 ++++---
 .../android/feature/provider/ProviderData.kt       |  3 ++-
 .../android/feature/provider/ProviderViewModel.kt  | 13 ++++++------
 .../feature/provider/ProviderViewModelTest.kt      | 23 ++++++++++++++++++++++
 4 files changed, 36 insertions(+), 10 deletions(-)
```
(plus this untracked report directory)

### Not verified
No device/emulator, no Compose UI test, so A-1 is only confirmed to compile, by reasoning about the key change. No `:app:assembleDebug`, TalkBack or rotation check.

## Fix result 2

Rework after `provider-fix-review-gpt.md` (A-1 REJECT, A-4 ACCEPT, A-5 ACCEPT WITH NOTE). Fixed R-1 (provider side), R-2, R-3 and R-4; left A-2, A-3, R-5, R-6, opus-1 and core-ui alone. Earlier A-4/A-5 changes are kept. No existing test was changed or weakened; all new tests are additions.

| Finding | Change | Test |
| --- | --- | --- |
| R-2 (A-1 rework) | `ProviderViewModel.kt`: `ProviderUiState.previewTokens: Map<String, Int>` (per photo URI). Photos selected or reselected bump only their own URIs; an explicit or resume recheck bumps the photos it re-read; removing a photo drops its entry. Proof selection and unrelated adds leave the other tokens alone. `ProviderAttachmentUi.kt`: `PhotoThumb` is keyed on `(file, reader, token)`. The global `attachmentVersion` stays removed. Reader files untouched. | `ProviderAttachmentStateTest.previewRefreshTokenChangesOnlyForReselectedOrRecheckedPhotos` (VM state only) |
| R-3 | `ProviderViewModel.open()`: a `Review` whose request is not currently pending is refused with toast "신청을 찾을 수 없어요" and nothing is pushed. `ProviderScreens.kt` `ReviewScreen`: the missing-request branch now renders the TopBar with back plus "신청을 찾을 수 없어요" instead of a blank return. | `ProviderViewModelTest.openingAReviewForAMissingRequestSaysSoWithoutPushing` (load omits r1, then open(Review("r1")); r2 still opens) |
| R-4 | `ProviderViewModel.editDraft`: an edit leaving any free-text field (`name`, `address`, `period`, each `equipment` value) over `MAX_TEXT = 1000` chars is refused. The draft is unchanged and `draftError` = "한 칸에 1000자까지 입력할 수 있어요", so SavedStateHandle never holds unbounded text. These are technical bounds, not product rules (name's 50-char rule in `stepError` is unchanged). | `ProviderViewModelTest.hugePastesAreRejectedWithAnErrorAndNeverReachTheDraft` (100,000-char pastes into each field; exactly 1000 accepted) |
| R-1 (provider side) | Same gate: `area`, `capacity`, `pricePerDay` longer than `MAX_DIGITS` (= `Int.MAX_VALUE` digit count, 10) are refused with "숫자는 10자리까지 입력할 수 있어요". The amount is kept unchanged (no truncation), so `NumberUnitTransformation` never receives more than 10 digits. The core-ui formatter itself is untouched (common owns it). | `ProviderViewModelTest.overlongPriceDigitsAreRejectedNotTruncatedOrReformatted` (11 digits and a 30,000-digit paste rejected; 10 digits accepted) |

### Red / green evidence
- Red 1: the new tests did not compile (missing `previewTokens`/`MAX_TEXT`). I then added only those two declarations with no behaviour.
- Red 2: `:feature-provider:testDebugUnitTest` → "70 tests completed, 4 failed". The failures were exactly the four new tests; all 66 existing tests passed.
- Green: `:feature-provider:testDebugUnitTest --rerun :feature-provider:lintDebug :app:assembleDebug` → **BUILD SUCCESSFUL**. XML totals: NumberUnitTransformation 2, ProviderAttachmentState 12, ProviderAttachments 7, ProviderChoiceState 3, ProviderNavigation 11, ProviderPresentation 7, ProviderViewModel 28 = **70 tests, 0 failures, 0 errors, 0 skipped**. Lint: **0 errors, 7 warnings** (same count and categories as before, none new). `git diff --check` is clean.
- Env/flags as in "Fix result" (`.cache/audit-2026-11-01/opus/` caches, offline, `--project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle`).

### Not verified
- **R-2 Compose behaviour needs a manual check.** With two photos shown: (1) add a third and confirm the first two thumbnails do not flash to the spinner; (2) replace photo A's bytes in place, keeping name and size (or reselect the same document), then tap "선택한 파일 다시 확인" or reselect, and confirm A's thumbnail updates. The JVM test proves only the token state. Not run.
- **R-3 fallback screen** is checked at compile/assemble level only.
- **R-4 Parcel/TransactionTooLarge** is not exercised. The bound is shown at VM state level only. A draft restored from saved state written *before* this change that already exceeds a bound would make every later edit fail until that field is cleared (an edit that shortens it passes). This is only theoretical, since earlier builds had no huge-paste evidence.
- **R-1 formatter:** I did not benchmark the core-ui O(n²) path, and it is still unfixed there (common's lease).
- **A-5 toast overwrite** is the reviewer's note, not addressed (out of scope).
- No device, emulator, TalkBack or rotation checks.

### git diff --stat (cumulative, uncommitted)
```
 .../feature/provider/ProviderAttachmentUi.kt       |  7 ++-
 .../android/feature/provider/ProviderData.kt       |  3 +-
 .../android/feature/provider/ProviderScreens.kt    |  5 +-
 .../android/feature/provider/ProviderViewModel.kt  | 37 ++++++++---
 .../provider/ProviderAttachmentStateTest.kt        | 20 ++++++
 .../feature/provider/ProviderViewModelTest.kt      | 73 ++++++++++++++++++++++
 6 files changed, 133 insertions(+), 12 deletions(-)
```

## Fix result 3

Round 3 after `provider-fix-review-gpt-2.md`, implementing the user's restore policy. All earlier uncommitted fixes are kept. No existing test was removed, renamed, shortened or weakened. A HEAD-prefix check for both changed test classes returns true, and `git diff -U0` of the tests has 0 removed lines. The only edit to an already-written test was to my own new round-3 test, `overLimitRestoredDraftIsCutOnceKeepingValidFields`, before it ever passed: its seed `"1"×30000` assumed 1111111111 overflows Int, which is wrong (it fits). It became `"3"×30000` (3333333333 overflows) so it exercises the "cleared" branch as intended. The "cut stays valid" branch is covered by `area`.

| Finding | Change (`ProviderViewModel.kt`) | Tests |
| --- | --- | --- |
| S-1 restore bypass | The constructor runs `forRestore().bounded()` once, before the state is published or written back. `bounded()` cuts text fields (`name`, `address`, `period`, each `equipment` value) to their leading `MAX_TEXT` chars. A number longer than `MAX_DIGITS` keeps its leading 10 digits only if they still form a positive Int; otherwise it is cleared. Valid fields are untouched. If anything was cut, the initial `toast` = "일부 입력이 너무 길어 줄였어요". Submit boundary: `nextStep()` refuses to advance or submit if `bounded() != draft` (defence in depth; unreachable while the invariant holds). | `ProviderViewModelTest.overLimitRestoredDraftIsCutOnceKeepingValidFields` (30,000-digit price → cleared; 13-digit area → valid 10; 1001-char address/period and 5000-char equipment → 1000; name/capacity/other equipment unchanged; written back bounded; a second restore shows no toast) |
| S-2 repair deadlock | `inputLimitError(prev)` judges only fields the edit changed. Each field is checked independently, including each `Equip` entry, so an untouched over-limit field can never block an edit. | `twoRestoredLongFieldsCanBeRepairedInEitherOrder` (two 1001-char fields, both orders) |
| S-3 shared photo/proof URI | On a successful selection of either kind, tokens bump for the selected URIs that are present as photos in the new draft. A proof that is also a photo refreshes that photo; an unrelated proof bumps nothing; other photos are unchanged. | `ProviderAttachmentStateTest.proofSelectionRefreshesOnlyAPhotoSharingItsUri` |
| S-4 token cleanup | A successful submission sets `previewTokens = emptyMap()` together with `draft = SpaceDraft()`. Failed submission and `saveDraftAndExit` keep them. Entry paths grepped: tokens are written only by select/recheck (photos in the draft), removal (minus key) and submit success (cleared); `draft = SpaceDraft()` appears only at submit success. | `previewTokensAreClearedOnlyWhenASubmissionResetsTheDraft` (leave registration keeps; failed submit keeps; success → empty; new registration empty) |
| S-5 weak numeric test | Test-only. The existing `overlongPriceDigitsAreRejectedNotTruncatedOrReformatted` is kept unchanged. | `eachNumericFieldIsGatedIndependently` (price-only, area-only, capacity-only edits; all three stored values asserted unchanged) and `tenDigitOverflowIsStoppedByNextAndFinalSubmit` (9999999999 stored, Next refused with "기본 요금을 숫자로 입력해 주세요", final submit makes 0 repo calls) |

Entry paths to draft text (grep `draft =`/`draft.copy`): only the constructor restore and `editDraft` write text fields. The attachment/submit paths copy text from an already-bounded snapshot.

### Red / green / mutation evidence
- **Red:** with the tests added and before the fix, `:feature-provider:testDebugUnitTest` gave "76 tests completed, 4 failed". The failures were the S-1, S-2, S-3 and S-4 tests. The two S-5 tests passed on purpose, because they strengthen coverage of behaviour that already works; their value is shown by the mutation below.
- After the fix, one red remained: the test seed bug described above, fixed in the test.
- **Mutation (S-5):** with the numeric gate reduced to area only (the reviewer's mutant), `--tests '*ProviderViewModelTest'` gave "32 tests completed, 1 failed": the failure was `eachNumericFieldIsGatedIndependently`, while the old test still passed, confirming S-5. The file was restored from `.cache/audit-2026-11-01/opus/vm-fixed.kt`, and `cmp` printed `restored-identical`.
- **Green:** `:feature-provider:testDebugUnitTest --rerun :feature-provider:lintDebug :app:assembleDebug` gave **BUILD SUCCESSFUL**. XML: NumberUnitTransformation 2, ProviderAttachmentState 14, ProviderAttachments 7, ProviderChoiceState 3, ProviderNavigation 11, ProviderPresentation 7, ProviderViewModel 32 = **76 tests, 0 failures, 0 errors, 0 skipped**. Lint: **0 errors, 7 warnings** (unchanged set). `git diff --check` is clean.
- Env/flags are the same as in "Fix result" (offline, `.cache/audit-2026-11-01/opus/` caches, `--project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle`).

### Not verified / honest limits
- **S-2 gate independence has no killing test.** After restore-time sanitizing, no public API can produce an over-limit untouched field, so reverting to the whole-draft check would still pass all tests. The invariant is shown by reasoning and by the restore tests. The same applies to the new `nextStep` bounded guard.
- **Toast:** the restore toast is the single `toast` slot. The first load cannot overwrite it (load sets no toast), but any later toast replaces it. This is the same single-slot behaviour noted for A-5.
- **R-2/S-3 thumbnails:** the bitmaps are still unverified on a device. Manual check: use one JPEG as both photo and proof, change its bytes in place, reselect it as the proof, and confirm the photo thumbnail updates while the others do not flash.
- **Not run:** SavedStateHandle Parcel size or TransactionTooLarge, device or emulator, Compose UI tests, TalkBack.
- **Boundary note:** one verification shell loop accidentally wrote a scratch copy of a HEAD test file to `/tmp/x`, outside the worktree. It was deleted immediately (`/tmp/x` no longer exists). No other path outside the worktree was written.

### git diff --stat (cumulative, uncommitted)
```
 .../feature/provider/ProviderAttachmentUi.kt       |   7 +-
 .../android/feature/provider/ProviderData.kt       |   3 +-
 .../android/feature/provider/ProviderScreens.kt    |   5 +-
 .../android/feature/provider/ProviderViewModel.kt  |  86 ++++++++++---
 .../provider/ProviderAttachmentStateTest.kt        |  54 +++++++++
 .../feature/provider/ProviderViewModelTest.kt      | 135 +++++++++++++++++++++
 6 files changed, 266 insertions(+), 24 deletions(-)
```
