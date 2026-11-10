# Provider independent review 3 — 2026-11-01

Reviewer: GPT; independent acceptance reviewer, not the fix author. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`, HEAD `8dd3cf9` plus the current cumulative changes.

**Overall: GO for proposing this patch to integration.** The concrete production defects that blocked the previous two reviews are resolved. No new confirmed production defect was found in the reviewed paths. One non-blocking test-quality limitation remains below. This is source-review acceptance for an integration proposal, not a device/runtime acceptance or merge authorization.

Read AGENTS.md, both previous review files, Fix result 3 and its lease extension. Read the cumulative git diff, all newly added tests and callers of changed symbols. The untracked inventory contains only the audit and two earlier review reports; there are no untracked test files to inspect.

Paths: `P/` = `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/`; `T/` = corresponding `feature-provider/src/test/kotlin/.../provider/` directory. CONFIRMED means verified from source/state transitions; runtime-only consequences are not claimed as executed.

## Per-fix decisions

| Finding | Verification and location | Verdict |
| --- | --- | --- |
| S-1, restore bypass; R-1/R-4 | **CONFIRMED FIXED**, previous P2. `P/ProviderViewModel.kt:53–62` bounds restored form text before publishing state; `:79` saves that bounded state. `:264–268` implements the disclosed cut/clear policy, and `:396` protects advance/submit. | **ACCEPT** |
| S-2, two-field repair deadlock | **CONFIRMED FIXED**, previous P2. Restore sanitizes both fields before editing; `P/ProviderViewModel.kt:253–259` examines only changed fields, including each Equip key. | **ACCEPT** |
| S-3, shared photo/proof URI | **CONFIRMED FIXED**, previous P2. `P/ProviderViewModel.kt:301` bumps selected URIs intersecting the resulting photos, regardless of selection kind. `P/ProviderAttachmentUi.kt:180` consumes that token in its key. | **ACCEPT** |
| S-4, token-map retention | **CONFIRMED FIXED**, previous P3. `P/ProviderViewModel.kt:419` resets draft and tokens atomically only on successful submission. | **ACCEPT** |
| S-5, masked numeric-field test | **CONFIRMED FIXED** for the reported partial mutant, previous P3. `T/ProviderViewModelTest.kt:427–437` independently rejects price-only, area-only and capacity-only candidates. Note N-1 below concerns the additional final-submit test. | **ACCEPT WITH NOTE** |
| R-2 / A-1, stale previews versus unrelated invalidation | Equal-metadata photo reselect/recheck changes its token; unrelated additions/proofs do not. Shared URI and success-reset gaps are now closed. | **ACCEPT** |
| R-3, stale review entry / blank fallback | `P/ProviderViewModel.kt:117` refuses missing/nonpending entry; `P/ProviderScreens.kt:362–365` renders missing-request text and back. | **ACCEPT** |
| A-4, terminal reject exception | `P/ProviderData.kt:149` still throws ApprovalBlockedException, mapped at `P/ProviderViewModel.kt:233`; failure preserves repository data and resets submitting. | **ACCEPT** |
| A-5, missing review during reload | `P/ProviderViewModel.kt:98–102` still cleans only missing reviews using the applied request dataset. Root/filter/draft remain intact. The prior single-toast-slot limitation is unchanged. | **ACCEPT WITH NOTE** |

## S-1/S-2: replay and sibling-path audit

The previous 30,000-digit restored price no longer reaches the formatter: `forRestore().bounded()` executes before MutableStateFlow construction. Under the disclosed policy, a long number keeps the first 10 characters only if that prefix parses as a positive Int. `"1".repeat(30_000)` becomes `1111111111`, which fits; `"3".repeat(30_000)` is cleared because `3333333333` overflows. Existing values of length at most 10 are left unchanged for normal validation. This matches the stated cut policy; it is not validation of the original, longer amount.

Name/address/period and every equipment value retain their first 1000 UTF-16 characters. Valid fields, negotiable, choices and attachment references are preserved. The previous address=1001/period=1001 state starts with both cut to 1000, so either can now be edited first. The per-field gate also no longer lets an unchanged violation veto another field. Rejected new edits preserve the old draft and set draftError; valid edits clear it. The existing UI name cap of 50 and stepError's 50-character name rule remain in force; restore's technical 1000-character cap does not replace the product rule.

The restore notice is set only when bounding changes the already-forRestore draft. Attachment access changing to NeedsCheck alone does not cause a false cut notice. The collector writes the bounded draft back. A second restoration of that state does not show another cut notice. Initial load preserves the notice: the initial stack has only a root and optional Register, so its missing-review cleanup has nothing to remove. As previously disclosed, later toast events can replace the notice; this is a single-slot notification, not guaranteed delivery.

Traced all draft publishers:

- Default/empty draft and successful reset are bounded by construction.
- Restore is bounded before publication; unknown root/filter values use defaults, saved step is type-checked and clamped to 0..4, and no arbitrary saved stack or Review is restored.
- UI text callbacks enter editDraft. Its three numeric checks and three scalar text checks cover all edited fields. Equipment keys are the four-valued Equip enum, not user text; restore maps every existing value and edit checks every enum entry. No string-key equipment entry path exists in the supported Kotlin/UI model.
- Choice callbacks retain codes selected from the host's validated choice list; server labels are not persisted as draft text. They do not write area/price/address/equipment text.
- Selection, removal and recheck copy only attachment fields into the current draft. Recheck merges attachment results into current text rather than reverting to the text snapshot. Final checking copies a bounded submitted snapshot; edits are blocked while submitting. These paths do not reintroduce pre-sanitization form text.
- nextStep compares against bounded() before any advance or submit, then performs ordinary step validation and the existing final all-step gate. `9999999999` is bounded in length but remains invalid via toIntOrNull; area/capacity fail step 0 and price fails step 2. The final gate includes step 2. No overflowed Int or unsafe parse is used.

Attachment metadata was checked separately rather than assumed covered by bounded(). The wired Android reader passes display names through `ProviderAttachments.kt:84–85`, stripping control/bidi characters and limiting them to 200 characters. MIME is selected from fixed allowed sets; no file bytes, bitmap or public upload URL is stored. Existing and previous versions of this wired path therefore do not produce the overlong restored attachment-name scenario. Intent extras cannot seed provider state (`ProviderScreens.kt:128–130`).

Scope limit: bounded() is not a universal size validator for arbitrary fabricated SpaceDraft objects. Opaque document URIs, host option codes and supplied custom-reader metadata are separate producer contracts; the method does not truncate them, and this review does not assert a total Parcel-size bound for arbitrary injected/corrupted state. No current wired producer/caller was found that bypasses the repaired form-text paths. I am not treating hypothetical invalid custom implementations as a new integration blocker.

The prefix cut/clear loss is intentional and notified under the disclosed restore policy. I found no unintended whole-draft reset, loss of valid fields, or remaining supported text path reproducing S-1/S-2.

## S-3/S-4 and R-2: preview lifecycle

Photo A plus unrelated photo B: adding B bumps B only. Reselecting A with equal metadata bumps A. Explicit recheck rereads current attachments and bumps the photos it actually reread, restarting their PhotoThumb producers even if metadata compares equal.

For the previously failing shared URI X, proof selection now computes the selected/resulting-photo intersection and bumps X. Photo Y stays unchanged. An unrelated proof yields an empty intersection and changes no photo token. This resolves the exact prior byte-change → proof-reselect → stale-photo sequence at the key/state level.

Photo removal deletes its entry; proof removal leaves photo entries intact, including a shared URI. Save-and-exit and failed/cancelled submissions preserve the draft/tokens. Successful submission clears both; subsequent registration starts empty, so previous URIs no longer accumulate. No other normal UI path replaces the photo collection wholesale through editDraft.

Selection/recheck retain revision guards and CancellationException propagation. Final submission cannot start while attachment checking is busy; submitting then prevents a concurrent selection/recheck from repopulating cleared tokens. Ordinary loads do not write tokens. A newly restored VM starts with no token map and NeedsCheck attachment access; fresh Compose producer state plus recheck handles regeneration. Routine resume still intentionally skips already-LocalSelected files. No claim of automatic revocation detection on every resume is made.

## R-3/A-4/A-5 and earlier notes

The stale request callback after reload is refused using current Pending status. Pending requests still open. A request just approved or rejected is correctly refused on a delayed/repeated callback. Confirmed/AutoCancelled list rows were already non-clickable in HEAD; Rejected is not a retained enum/list entry in this fake. No existing legitimate historical-detail flow is newly blocked.

Missing Review fallback has content and a back action. A-5 cannot remove Home/Requests roots; it preserves the root filter and draft. If a decision is in flight when a load removes its Review, its later success filters matching reviews rather than popping a root, and failure/cancellation clears submitting. No new empty-stack or duplicate-submit path was found.

A-5's notice can still replace a prior toast and be replaced by a later decision result (`ProviderViewModel.kt:102`, `ProviderScreens.kt:107`). This is the previously accepted low-severity behavior note, not a new defect or an assertion that all notices are displayed. R-5/R-6, A-2/A-3, opus-1 and the common formatter's general complexity remain outside this fix lease; the provider's reachable form-input complexity is now bounded. Only ping is treated as a confirmed live endpoint.

## Tests and one non-blocking finding

**N-1 — CONFIRMED · P3/Low · final-submit overflow assertion does not isolate price.** `T/ProviderViewModelTest.kt:440–451` initializes only price and period. Name/address/area/capacity/equipment/proof remain invalid. The step-2 Next assertions genuinely detect price overflow. However, the final goToStep(4) assertions still pass if final validation skips step 2, because step 0 already blocks the request. Thus that part of the test is weaker than its name. **Minimal fix sketch:** start from a valid draft with a fixture attachment reader, change only price to the overflowing 10-digit value, and assert final submission returns specifically to step 2 with the price error and no repository call. Production final validation was independently traced and includes step 2, so this is not a production blocker.

Mutation-minded assessment, without mutating source/tests:

- Restore test fails if constructor bounding is removed; it observes immediate bounded state, preserved valid fields, cut and clear numeric branches, saved-handle write-back and absence of a second notice.
- The fixer's new test seed correction from `1` to `3` is mathematically justified: 1111111111 fits Int and 3333333333 does not. This is an added test, not a changed HEAD assertion; the kept-prefix branch is covered by area.
- Shared-URI test fails if proof invalidation is reverted to Photo-only; it also fails for unconditional invalidation of an unrelated proof. It verifies token routing, not JPEG decoding—the fixture reader is synthetic. Bitmap behavior remains manual.
- Token-reset test fails if the success reset is removed and checks preservation on exit/failure. The original preview-token test still protects reselect/recheck/removal behavior.
- Each-numeric-field test fails for the earlier area-only mutant. The old combined-field test remains unchanged rather than being used as sole evidence.
- The repair-order test proves the end-to-end repair after sanitization. It cannot independently kill reverting only per-field checks to whole-draft checks, because restored state is now bounded. The bounded nextStep guard likewise has no isolated killing test while public paths maintain the invariant. These disclosed limitations do not reopen the original defect or require manufacturing an invalid production entry.

Compared all seven test files against HEAD. Five are identical. Both changed test classes retain the entire existing HEAD class body verbatim before appended additions; no existing method/assertion was removed, renamed or inverted. ProviderViewModelTest has one added SavedStateHandle import, required by its new helper. Counts increased 23→32 and 11→14; additions only.

Existing local XML contains **76 tests, zero failures/errors/skips**, timestamp approximately `2026-11-01T13:49:20Z`. These are inspected fixer outputs, not an independent rerun. No Gradle/test mutation/run was necessary to decide the traced source paths; no independent runtime pass is claimed. `git diff --check` passes.

## Device-only verification still required

1. Use a real JPEG for both photo and proof; replace bytes in place with unchanged metadata, reselect proof, and observe only its thumbnail refresh. Also verify equal-metadata photo reselect/recheck and unrelated adds without flicker.
2. Real SAF providers: temporary grants, revoked access, cancelled/slow reads, image decoder fallback, removal during inspection and return from picker.
3. Actual activity/process death and Android Parcel save/restore: bounded legacy fields, preserved valid inputs/attachments, step/filter restoration and the user-visible one-time cut notice.
4. IME/paste behavior: reject an overlong new value without truncating the stored numeric amount; show validation for 10-digit overflow; confirm 50-character name behavior and 1000-character equipment/text boundaries.
5. Missing-request fallback/back and notification ordering with the real host bar, TalkBack, large fonts and window/IME insets. Source presence and fixture tests do not verify these rendered behaviors.

No ADB/device/emulator or Compose runtime QA was performed.

## Lease, scratch-file disclosure and boundaries

The cumulative tracked diff is exactly the six provider production/test files in the declared lease/extensions: **266 insertions / 24 deletions**. No core-ui, reader, build configuration or unrelated tracked file changed. There are no staged changes. Untracked nonignored files before this review were only the audit and two prior reports.

The fixer disclosed a historical write to `/tmp/x`, which violated the stated boundary, and reported deleting it. I did not inspect or write `/tmp` and therefore cannot independently attest to that external deletion. A read-only inventory of this worktree, including ignored/hidden files without following directory symlinks and excluding .git, found **no file with exact basename x**. Git inventory also found no unexpected source/test copy or untracked test. No worktree residue of that scratch copy was found; the historical violation is documented rather than represented as compliant.

This review's commands stayed in the assigned worktree. No installs, caches, settings, secrets output, external writes, extra sessions/agents/branches, commits/pushes/PRs/merges or source/test edits were made. Sole reviewer write: this report. All prior changes remain uncommitted.

## worker_done

**REVIEW COMPLETE — GO FOR INTEGRATION PROPOSAL.** S-1/S-2/S-3/S-4 and R-1/R-2/R-3/R-4/A-4 **ACCEPT**; S-5 and A-5 **ACCEPT WITH NOTE**. Earlier production blockers are closed; N-1 is a non-blocking test isolation issue. Manual runtime items above remain unverified. No implementation changes applied. Sole write: `docs/orchestration/development-2026-11-01/provider-fix-review-gpt-3.md`.
