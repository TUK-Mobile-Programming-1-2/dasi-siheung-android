# Provider fix acceptance review — 2026-11-01

Reviewer: GPT, independent acceptance reviewer; did not author these fixes. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`; HEAD: `8dd3cf9`, plus the current uncommitted changes.

**Overall: changes requested. A-1 REJECT; A-4 ACCEPT; A-5 ACCEPT WITH NOTE.** A-1 removes the reported redundant decoding but introduces an explicit-recheck refresh regression. The deeper screen review also found a reachable quadratic formatter path that the original audit missed.

CONFIRMED means supported by actual source and a concrete state/input sequence, not device execution. SUSPECTED identifies a plausible runtime consequence that still needs runtime evidence. Severity uses P2/Medium and P3/Low; no remotely exploitable security defect or P0/P1 finding was established.

## Scope and method

- Read `AGENTS.md`, shared skill constraints, and the entire `provider-function-audit.md`, including its final **Fix result** and file lease. Applied the code-review, coroutines and Compose-performance skills, with the relevant reference material.
- Ran `git diff` in this worktree and read every changed line in `ProviderAttachmentUi.kt`, `ProviderData.kt`, `ProviderViewModel.kt` and `ProviderViewModelTest.kt`. Traced changed symbols through their callers, attachment models/readers, saved-state collection, route snackbar handling, decisions and navigation.
- Read `ProviderScreens.kt:215–355` and `:470–636` line by line, including helpers and the implementations called in core-ui. Reviewed `NumberUnitTransformation`, choice-label resolution and existing relevant tests. This was not a grep-only inspection.
- Only `GET /api/v1/system/ping` is treated as a confirmed endpoint. No provider operation was treated as a live server integration.

Paths below are relative to this worktree. `P/` abbreviates `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/`; `T/` abbreviates the corresponding `feature-provider/src/test/kotlin/.../provider/` directory.

## Findings, most severe first

### R-1 — CONFIRMED · P2/Medium · Efficiency / local resource exhaustion: unbounded price paste invokes quadratic formatting

**Location:** `P/ProviderScreens.kt:517`; callee `core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt:194` and `:195`.

The price callback retains every digit with no length bound and passes the result to `NumberUnitTransformation("원", grouped = true)` during text rendering. Its `commas(i)` counts a range from 1 through i; body construction calls it twice for every noninitial character. For n digits, the body alone evaluates `(n - 1)^2` predicates. At 30,000 pasted digits that is **899,940,001** predicate evaluations, before cursor mapping; this count follows from the code, not a timing benchmark. Cursor mapping also repeats range scans. This work runs on the UI path before pressing Next, so `toIntOrNull()` validation cannot protect it. A large numeric paste can stall the registration UI; an actual ANR duration was not measured.

**Minimal fix sketch:** reject overlong edits before formatting using the existing positive-Int representation bound, with an explicit input error rather than silently changing the amount. Have the common owner replace range-counting with constant-time comma arithmetic and efficient offset mapping. No business price maximum or endpoint needs to be invented. Existing formatter tests use at most seven digits and do not detect the complexity defect. Add a large-input/operation-budget check and boundary cursor tests under the common owner's lease.

### R-2 — CONFIRMED · P2/Medium · A-1 regression: successful recheck can retain a stale thumbnail

**Location:** `P/ProviderAttachmentUi.kt:180`; related `P/ProviderViewModel.kt:311`, `P/ProviderAttachments.kt:20`, `P/AndroidProviderAttachments.kt:45`.

Keep the attachment screen mounted with a decoded photo. Change the selected document's bytes in place while preserving URI, name, MIME and byte length, then press **선택한 파일 다시 확인**. Inspection validates the new bytes but returns a structurally equal `LocalAttachment`, including `LocalSelected`. `key(file, reader)` therefore does not change and `produceState` does not rerun: the bitmap remains the old image. This is a regression from the removed recheck version bump. A successful explicit recheck also cannot retry an earlier transient thumbnail decode failure when metadata is unchanged.

**Minimal fix sketch:** use a per-URI preview refresh token for explicit rechecks/reselection, while leaving unrelated photos' tokens unchanged during an add/remove/proof operation. Alternatively add a trustworthy per-document content revision to the preview key. Do not restore the global counter that invalidates every photo on every unrelated attachment change. Cover equal-metadata changed bytes and transient decode recovery, as well as unchanged thumbnails when adding another attachment.

Access-state changes are handled correctly: `LocalSelected → Unavailable` changes the key and removes the old image; `Unavailable/NeedsCheck → LocalSelected` changes it again. The regression is the successful equal-metadata case, not the denial case.

### R-3 — CONFIRMED · P2/Medium · A-5 residual: a stale row event can reopen the missing request after cleanup

**Location:** `P/ProviderScreens.kt:343`; gate `P/ProviderViewModel.kt:107`; blank return `P/ProviderScreens.kt:362`.

A refresh applies a list without r1. Before the old request-list composition is replaced, its retained/queued click callback can call `open(Review("r1"))`. `open()` checks only submitting and the current screen class; it does not check that r1 still exists or remains pending. The refresh has already finished, so the new A-5 cleanup does not run again. The missing review is pushed and renders blank. The equivalent direct VM sequence is `load()` omits r1, then `open(Review("r1"))`.

**Minimal fix sketch:** validate existence and review eligibility at the Review entry event, using current state, and return the missing-request message without pushing. Also give the screen's missing-request branch a recoverable fallback. This is pre-existing entry validation, not a new stack corruption introduced by A-5. A-5 is accepted narrowly for removal of an already-open review during an applied load; it does not eliminate every blank-review path. The queued UI trigger was not reproduced on a device.

### R-4 — SUSPECTED · P2/Medium · Security/resource bounds / exception handling: unbounded form text enters saved state

**Location:** `P/ProviderScreens.kt:496`, `:509`, `:519`; persistence `P/ProviderViewModel.kt:71`.

Address, equipment text and available-period input have no length or aggregate payload budget. All are retained in the serializable draft and copied into `SavedStateHandle`. A sufficiently large paste can create an oversized activity saved-state payload on background/save, with a possible transaction-size failure or failed restoration/draft recovery. The unbounded path is confirmed; the Android save/restore failure is SUSPECTED because no device or Parcel-level test was run. This is local input/resource exhaustion, not demonstrated remote compromise.

**Minimal fix sketch:** enforce technical text/payload bounds at the provider input/VM boundary, and keep large drafts outside activity saved state behind a small reference if large text is intentional. Test a large address/equipment paste and serialized/saved payload size. `ProviderAttachmentStateTest.kt:122` only measures a small fixed fixture; it does not establish a bound for arbitrary form text.

### R-5 — CONFIRMED · P3/Low · Efficiency: repeated list and option scans in composition

**Location:** `P/ProviderScreens.kt:243`, `:329`, `:336`, `:348`, `:543`; callee `P/ProviderPresentation.kt:25`, `:35`, `:42`.

Each composed Home card rescans all requests for its pending count; each composed request row linearly searches spaces. Tab counts and the filtered request list are recomputed on each RequestsScreen execution, including toast-only state changes. The summary resolves every selected facility separately; each resolution revalidates the entire option list (allocating map/set collections) and then scans it again. Costs grow with visible rows × source-list size and selected facilities × option-list size. The work is confirmed, but jank is not established for today's two-space/three-request fake.

**Minimal fix sketch:** derive pending counts/status groups and a space-by-ID map once per changed dataset. Validate/index option content once and resolve selected codes through that index. Cache the filtered list by requests and selected tab if representative data justifies it. Preserve ordinary Kotlin collections and existing stable ID keys; adding stability annotations or immutable collection wrappers is not the fix. Benchmark representative sizes before broad caching of tiny lists.

### R-6 — CONFIRMED · P3/Low · Efficiency: dashed border allocates drawing objects on every redraw

**Location:** `P/ProviderScreens.kt:633`; callers `ProviderScreens.kt:248`, `ProviderAttachmentUi.kt:165`.

The `drawBehind` block constructs a float array, native dash `PathEffect`, and `Stroke` every time the border redraws, even though the dash pattern is constant. This is avoidable draw-phase allocation. Its frame-time impact has not been measured; it is not an explanation for a proven rendering failure.

**Minimal fix sketch:** create the pattern/effect/stroke in `drawWithCache`, keyed by the relevant density, size and parameters, then draw with the cached objects. Keep the existing modifier ordering that preserves the visible border.

## Per-fix acceptance

| Fix | Verdict | Source-based assessment |
| --- | --- | --- |
| A-1 | **REJECT** | Unrelated adds/proof changes no longer restart every thumbnail, but removing all refresh identity breaks successful equal-metadata rechecks/reselection (R-2). No new preview test covers this. |
| A-4 | **ACCEPT** | `ProviderData.kt:149` now throws `ApprovalBlockedException` before modifying requests. `confirmReject → act` preserves the safe terminal message via `ProviderViewModel.kt:223`; failure resets submitting. The success list update is unchanged. No new suspension, retry, cancellation swallowing or draft mutation was introduced. |
| A-5 | **ACCEPT WITH NOTE** | `ProviderViewModel.kt:90–94` cleans missing reviews from the applied request dataset and emits the explanation. Roots, current filter and drafts are preserved. Acceptance is for this load-time case; R-3 and the behavior/test limitations below remain. |

### A-1 access/cancellation clarification

`LocalAttachment` equality covers metadata and access, not content bytes. A new object by itself is insufficient to change a Compose key. Denial during an **explicit** recheck does change access and reset the preview safely. The reader already rethrows cancellation and recycles an undelivered bitmap; key disposal retains that behavior.

The fixer's proposed background/resume revocation check is not a valid acceptance procedure for already-validated files: `ProviderScreens.kt:103` passes `onlyIfNeeded = true`, and `ProviderViewModel.kt:302` returns when all attachments remain LocalSelected. No pause event marks them NeedsCheck. That is a pre-existing, deliberate policy; explicit recheck/final-submit validation still catches revoked access. Do not report resume-time revocation coverage from that procedure.

### A-5 stack, saved state, drafts, races and toast behavior

- **Nonempty stack:** construction anchors the stack with Home or Requests. Cleanup removes only Review entries, so a reachable root cannot be removed. It also removes missing reviews below the top, rather than blindly popping another screen.
- **Back/filter:** Requests' current filter remains in its unchanged root; back still goes to Home, then exits. Home-root stacks stay Home-root stacks.
- **Saved state/drafts:** the copy leaves `draft`, attachment state and registration step untouched. The collector still saves draft, top registration step, root and filter. A Register above a removed Review remains Register. Reviews/toasts are intentionally not restored after process recreation. No draft-loss path was found in these changed lines.
- **Decisions in flight:** load can remove the current Review while submitting. It does not cancel that decision. On success, `act` filters matching reviews instead of popping a root; on failure/cancellation it clears submitting. No new empty-stack/double-submit path was found. The UI can temporarily return to a root while its actions remain blocked until the pending decision ends; the fixer did not flag that behavior.
- **Dataset revision:** cleanup uses retained `it.requests` if a newer decision changed the requests revision, so the obsolete loaded dataset is not used to remove reviews in that case. Existing cancellation catches still rethrow. No new cancellation boundary was added.
- **Toast overwrite — CONFIRMED behavior, P3/Low note:** line 94 preserves an existing toast when nothing disappears, but unconditionally replaces it with the missing-request toast when a Review is removed. A later decision result may replace that message again. `ProviderScreens.kt:107` uses one String-keyed snackbar effect and `toastShown()` clears the slot without an event ID; it is not a message queue or proof that every notice was displayed. No required toast priority is specified, so this is a behavior note rather than an additional rejection. Minimal follow-up, if every notice must be delivered: queue identified events and acknowledge the displayed event only.

## Mutation-minded test assessment

No production/test mutation was performed for this review.

- **A-4 new test, `T/ProviderViewModelTest.kt:319`: meaningful for its claim.** The VM initially holds Pending; only the repository changes r1 to Confirmed, so the VM guard does not short-circuit. Reverting A-4 makes the fake throw plain IllegalStateException and the toast become the generic retry message; line 325 fails. The existing approval exception would not make that reverted reject path pass. This test does not assert repository data preservation or rejection of a missing ID, but that does not invalidate its message assertion.
- **A-5 new test, `T/ProviderViewModelTest.kt:329`: meaningful but narrow.** Reverting A-5 leaves Requests → Review(r1) and a null toast; both assertions fail. However, code that also clears the draft, resets the filter, or removes valid reviews could still pass this test because it starts with an empty draft/default filter and checks no retained records. A blanket pop of every review would also pass it.
- **A-1: no new test.** Attachment-state JVM tests check inspect counts/access flags, not decoded preview identity, so they would pass with the old global invalidation and also pass with the new stale-preview regression. Manual inspection or a Compose/reader seam is needed to count preview invocations and verify bitmap changes. Compile success cannot establish this fix's behavior.
- **Missing targeted cases:** valid/missing Review reload; Home and nondefault Requests roots; confirmation open; registration/draft/attachments retained; slow load with a decision completing before/after it; cancelled load publishes no cleanup; pre-existing toast; stale row event after cleanup; equal-metadata changed photo; transient thumbnail failure followed by retry. These are proposed follow-ups only, not tests claimed as executed.

## Detailed completion of the previously skimmed ranges

| Source range | Security / exception check | Efficiency / state check |
| --- | --- | --- |
| `ProviderScreens.kt:215–266` Home header/statistics/empty/new-space action | Text-only display; no log, URL execution, storage, permission or server operation. New-space action reaches the VM's submitting/duplicate-entry gate. | Lazy list uses space IDs. Per-card pending scans are R-5. Constants and bounded header content need no new state machinery. |
| `:269–316` SpaceCard | Name/summary/fix reason are rendered as text. No raw HTML/WebView, file access or live mutation. Disabled edit/resubmit buttons remain deliberate backlog placeholders. | Placeholder is a vector, not synchronous photo decoding. Gradient/shape allocations are small; no measured bottleneck justifies a standalone defect. |
| `:321–355` RequestsScreen | Dates are typed LocalDate and amounts are Int; no unsafe cast or force unwrap. Review-entry gap is R-3. Repository failures are handled through StateBox/VM, not a missing UI try/catch. | Stable row IDs; R-5 covers counts/filter/lookup. Mixed Home items and the Requests footer share null content types: explicit header/card/footer types are an optional reuse optimization, not proven jank or a correctness failure here. |
| `:470–488` registration shell | No external side effects in composition. Step values from restore/goToStep are clamped and the VM controls forward transitions. | Scroll identity is keyed by step. Configuration/IME/layout measurements were inspected but not device-verified. |
| `:489–535` input steps | Name has a 50-character cap. Other payload bounds are R-4; price's reachable formatter cost is R-1. Digit filtering is not authorization or a server contract. Optional choices still validate membership through the VM; files use the attachment seam. | Four equipment rows/five step labels are appropriately bounded ordinary loops. No list conversion or stability annotation is warranted. |
| `:537–573` summary/actions | Submit is explicitly local mock; action guards preserve the snapshot and retain drafts on failure. No upload/private-proof exposure is performed here. | Selected-option resolution is R-5. Primary button also disables clicks while loading through core-ui; appearance alone was not used to infer concurrency safety. |
| `:575–636` helpers | Text inputs/descriptions remain text; Field delegates to core-ui. No catch-all in composition is needed around ordinary Text/layout. | R-6 covers drawing allocations; R-1 traces the grouped transformer. Tiny object/lambda allocations alone are not proof of jank. |

Unstable-lambda/collection review: Kotlin 2.3.21 is configured and no strong-skipping opt-out was found in the reviewed build configuration. Capture changes can cause real recompositions, but merely seeing lambdas, a ViewModel, or List/Map/Set parameters is not a confirmed defect. The report flags the actual repeated work rather than claiming every lambda must be manually remembered. Choice-list callbacks, provider events and attachment reads were followed into their implementations. No new confirmed injection, secret leak, unauthorized API write or swallowed cancellation was found in these screen ranges.

## Verification, lease and boundaries

- `git diff --check`: PASS.
- Observed tracked diff: exactly four files, **36 insertions / 10 deletions**, all inside the fixer's declared production/test lease. Every change maps to A-1, A-4 or A-5. ProviderScreens, build configuration and unrelated A-2/A-3/opus-1 were not changed by this diff. The untracked original audit is the fixer's report.
- Existing result XML under `.cache/pr-gradle/build/feature-provider/test-results/testDebugUnitTest` contains **66 tests, 0 failures/errors**, timestamps `2026-11-01T12:53:08Z` (approximately). These are the existing fixer's results, inspected read-only; they are **not an independent rerun**. The older normal-build results contain 64 tests and were not mistaken for the current suite.
- No Gradle rerun was necessary to establish the source/equality/algorithm findings or judge the two narrow tests. No test result is claimed for the new scenarios. No mutation experiment was run because production and test edits were prohibited.
- No ADB/device, emulator, Compose runtime test, benchmark or Android saved-state stress test. In particular, R-1's operation count is analytical; R-4's lifecycle consequence remains suspected.
- Commands ran from this worktree. No other worktree/reference repository was changed or executed, no external service was written, and no install/global setting/secret output/session/agent/branch/commit/push/PR/merge action was performed. No review caches were created.
- **Sole reviewer write:** this report. Production code and tests remain unedited by this reviewer; all existing work stays uncommitted.

## worker_done

Status: REVIEW COMPLETE / CHANGES REQUESTED. A-1 **REJECT**, A-4 **ACCEPT**, A-5 **ACCEPT WITH NOTE**. Six ranked findings recorded: five confirmed code mechanisms and one suspected saved-state consequence; A-5 toast overwrite is separately documented as a low-severity behavior note. Highest-priority follow-ups: selective explicit thumbnail refresh and bounded/linear grouped price formatting. Only `docs/orchestration/development-2026-11-01/provider-fix-review-gpt.md` authored; no source/test fixes applied. Independent runtime acceptance remains unverified where stated.
