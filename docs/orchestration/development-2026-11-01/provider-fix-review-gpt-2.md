# Provider fix review 2 — 2026-11-01

Independent reviewer: GPT; did not author the changes. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`; HEAD `8dd3cf9` plus the current cumulative diff.

**Overall: NO-GO for proposing this patch to integration.** Normal photo rechecks and fresh-input bounds are improved, but restored drafts bypass the bounds, multiple legacy violations cannot be repaired field by field, and proof selection still misses invalidation of a photo sharing its URI.

| Fix | Verdict | Closure of earlier finding |
| --- | --- | --- |
| R-2 / A-1 | **REJECT** | The exact earlier photo-recheck sequence is fixed. Shared photo/proof URI invalidation is still wrong (S-3); token cleanup also misses successful submission (S-4). |
| R-3 | **ACCEPT** | Stale missing/nonpending Review entry is refused; a missing Review now has a visible recovery screen. No current historical-view flow was newly blocked. |
| R-4 | **REJECT** | Fresh edits are bounded without truncation, but restoration is unbounded and legacy drafts can become unrepairable through individual fields (S-1/S-2). |
| R-1, provider side | **REJECT** | Fresh edits are limited to 10 characters; restored prices can still reach the quadratic formatter without this limit (S-1). Int overflow is safely handled by existing validation. |
| A-4 | **ACCEPT** | Typed terminal rejection and its error mapping remain intact. |
| A-5 | **ACCEPT WITH NOTE** | Cleanup, root/filter/draft preservation and decision handling remain intact. The previously documented single-toast overwrite behavior remains unchanged. |

CONFIRMED below means a source/state-transition proof; it does not imply device execution. ANR timing and Android saved-state transaction consequences remain runtime-unverified. No new P0/P1 or demonstrated remote exploit was found.

Paths: `P/` = `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/`; `T/` = corresponding `feature-provider/src/test/kotlin/.../provider/` directory.

## Findings, ranked

### S-1 — CONFIRMED · P2/Medium — restored drafts bypass both new limits before rendering and saving

**Location:** `P/ProviderViewModel.kt:53`; persistence `:73`; gate only at `:239`; `P/ProviderData.kt:82`; price renderer `P/ProviderScreens.kt:520`.

The constructor restores `SpaceDraft` directly through `forRestore()`. That helper changes only attachment access flags. Neither MAX_TEXT nor MAX_DIGITS is checked before the restored draft becomes observable, is written back into SavedStateHandle, or is rendered. Only later calls to `editDraft` use `inputLimitError()`.

Concrete earlier-R-1 replay: restore a handle containing `provider_register_step = 2` and a legacy draft with `pricePerDay = "1".repeat(30_000)`. The new state still contains all 30,000 digits; the existing grouped transformation receives them immediately. The quadratic implementation in `core-ui/.../Components.kt:194–198` is unchanged. Thus the previous large-input execution path is still reachable through supported saved-state restoration, although it is blocked for a fresh paste. No actual ANR duration was measured.

Earlier-R-4 replay: restore over-limit address/period/equipment values. They are kept and saved again. `nextStep()` and its final all-step checks call only `stepError`, which does not enforce MAX_TEXT; nonblank legacy text can pass those checks. The edit-time limit therefore does not establish the claimed saved-state invariant. Runtime transaction failure is still only a suspected consequence; the bypass itself is confirmed.

**Minimal fix sketch:** validate/migrate legacy restored data before publishing it to UI or saving it again, with an explicit recovery policy that preserves valid fields and reports any necessary loss. Guard the render/submit boundary as well. Add tests seeded with over-limit SavedStateHandle data; an edit-only test cannot cover this path. Keep the common formatter fix outside this lease.

### S-2 — CONFIRMED · P2/Medium — two restored violations prevent independent repair

**Location:** `P/ProviderViewModel.kt:238–246`; UI single-field edits `P/ProviderScreens.kt:499`, `:512`, `:522`.

Restore address and period with 1001 characters each. Change address to a valid short value: `inputLimitError()` still sees the old 1001-character period and rejects the entire candidate draft. Change period instead: the oversized address rejects that edit. Neither value changes. The same deadlock occurs with two equipment values, or one overlong numeric field and another overlong field. Current UI callbacks edit one field at a time; there is no UI action that repairs all offending fields atomically. Save-and-exit retains the draft rather than providing recovery.

These need only two slightly over-limit fields, not a speculative megabyte paste. Old versions allowed such address/period inputs. The fixer's note that shortening the offending field passes is true only when no other violation remains. This new whole-draft rejection rule prevents repair even though it does not itself erase the draft.

**Minimal fix sketch:** establish a valid restored-state invariant, or allow edits that independently reduce legacy violations without enlarging another one, while keeping formatting and persistence bounded. Do not force users to discard the entire draft. Test two simultaneous legacy violations and repair them in either order.

### S-3 — CONFIRMED · P2/Medium — proof reselect of a shared URI leaves that photo stale

**Location:** `P/ProviderViewModel.kt:278`; consumer `P/ProviderAttachmentUi.kt:97`, `:180`.

A JPEG may be both a photo and a proof: both MIME sets allow it, and the existing suite explicitly supports the same URI in both roles. Display photo A from URI X. Change X's JPEG bytes without changing its metadata, then select/reselect X as the proof. The reader inspects the new content, but the successful selection bumps tokens only when `kind == Photo`. The existing photo's LocalAttachment and token remain equal, so its PhotoThumb keeps the old bitmap. The normal resume hook does not repair this while all files remain LocalSelected.

This is a related URI, not an unrelated proof. HEAD's global attachmentVersion bump on proof selection used to refresh it. The new per-photo scheme correctly avoids refreshing other photos, but loses this particular required invalidation. The new token test selects a separate proof URI and therefore misses the shared-URI case.

**Minimal fix sketch:** on successful selection, invalidate selected photo URIs and any already-selected photo URI that was just inspected through the proof role. Leave every other photo's token unchanged. Add a shared JPEG URI test plus an unrelated proof test; retain proof/photo removal independence.

### S-4 — CONFIRMED · P3/Low — successful submission leaves obsolete preview token entries

**Location:** `P/ProviderViewModel.kt:394`; token merging `:419`.

Select photo A and submit successfully. The success state resets draft to SpaceDraft but preserves previewTokens[A]. Register and submit another space with B: the map now retains A and B although there are no active draft photos. Repeating this accumulates old URI keys for the ViewModel lifetime and makes later map copies larger. The active-photo limit of 10 does not bound this map across submissions. Tokens are not persisted through process death, so this is in-memory lifecycle retention, not a claim of permanent storage or a remote leak.

**Minimal fix sketch:** clear previewTokens atomically when resetting the draft after successful submission; maintain the invariant that token keys belong to current draft photos. Preserve draft/tokens on failed submission and when merely leaving registration. Add successful submit → empty token map → new registration coverage. The existing removal assertion covers only explicit photo deletion.

### S-5 — CONFIRMED · P3/Low — numeric test masks missing field-specific gates

**Location:** `T/ProviderViewModelTest.kt:383`.

`overlongPriceDigitsAreRejectedNotTruncatedOrReformatted` sets price, area and capacity over limit in the same transform. A mutant checking **only area.length > 10**, with no price or capacity gate, still rejects both large candidates and satisfies every current rejection assertion. Its final 10-digit price remains accepted, so that assertion passes too. The original unbounded price-only paste defect could therefore return while this new test remains green.

**Minimal fix sketch:** make independent edits with only one invalid numeric field at a time, and assert all three stored fields remain unchanged. Also cover 10-digit overflow through nextStep/final submission, and restored over-limit input. Full removal of the current gate would fail this test; the weakness is the partial reversion that matters to the named price fix.

## R-2 / A-1 lifecycle trace

| Event | Actual token/key behavior |
| --- | --- |
| Add photo A, then unrelated B | Each selected URI gets its own token bump; A's token/file do not change when adding B. Outer URI keys retain row identity. No global invalidation remains. |
| Reselect A with equal metadata | A's token increments; `key(file, reader, token)` changes even when file equality holds. B is unchanged. |
| Explicit recheck after A's bytes changed in place | `checkedAttachments` rereads every current file; all reread photo tokens increment. The exact previous R-2 sequence and transient thumbnail decode retry now restart produceState. |
| Proof selection | Separate proof URI leaves photos unchanged as desired. Shared photo/proof URI is the missing case S-3. Proof removal, including a shared URI, correctly leaves photo/tokens intact. |
| Photo removal | Removes that URI's token and photo, without touching proof. Re-adding gets a token in the new row lifecycle. |
| Resume with all files LocalSelected | `onlyIfNeeded` returns without reads or bumps. This remains the pre-existing policy, not automatic revocation detection. |
| Resume after process restoration / any NeedsCheck file | All current attachments are actually reread, including already-validated photos if one other file needs checking; tokens for all reread photos increment. This matches the actual reader scope. |
| Failed/cancelled selection or recheck | Existing revision/cancellation guards prevent obsolete successful batches from publishing tokens. Busy state cleanup is unchanged. Access denial changes file access and renders the fallback rather than a cached granted image. |
| Rotation / saved-state recreation | A surviving VM retains tokens. A new VM starts with an empty map, marks restored attachments NeedsCheck, and creates fresh Compose preview state; no bitmap is restored. Tokens need not be persisted. |
| Save-and-exit / failed submit | Draft stays, so keeping tokens is appropriate. Successful submit is the cleanup gap S-4. |

No new cancellation swallowing or mutation of unrelated photo records was found. The reader files were not changed. The new map counters are changed inside the guarded state update, not through a mutable shared map.

## R-3 entry eligibility and fallback

The earlier sequence `load() removes r1 → old row callback calls open(Review(r1))` now leaves the root unchanged and emits the missing-request toast. A currently Pending r2 still opens. Reopening r1 immediately after approval sees Confirmed and is refused; reopening after rejection sees a missing row and is refused. While the decision is in flight, submitting already prevents entry. These are stale decision actions, not legitimate current Review entries.

Confirmed and AutoCancelled rows were already non-clickable at `ProviderScreens.kt:343` in HEAD. There is no Rejected enum or rejected-detail list: the fake removes rejected requests. Consequently the new Pending guard does not remove a previously available Confirmed/Rejected detail flow in this module. Future read-only history would need an explicit mode; it is not a reason to bypass the present decision-screen guard.

The missing-request branch at `ProviderScreens.kt:362–365` now renders text and a TopBar with back. No missing-ID path that emits a blank Review was found. Back remains blocked while submitting under the existing VM policy. The broad same-screen-class duplicate guard is unchanged and has no current direct Review-to-another-Review caller.

## R-4 and R-1 normal edits, errors and overflow

- For a valid starting draft, an over-limit edit changes only draftError. It does not truncate the candidate or overwrite the stored draft, tokens, stack or choices. A valid subsequent edit clears the error. Step changes retain the existing clear-on-navigation behavior.
- MAX_TEXT checks name, address, period and **every** equipment value, not just the Included category. There are four bounded equipment keys. The new test exercises only Included; independent coverage of each category and the exact boundary would strengthen it.
- The existing 50-character name rule is unchanged. The UI already applies `take(50)` before calling editDraft; the VM accepts an intermediate 51–1000-character name but stepError(0) still rejects it. The direct-VM huge-name test is not evidence that the UI stopped its pre-existing 50-character truncation.
- MAX_DIGITS is a technical length bound. Fresh 11-digit input is refused while retaining the previous value. Numeric UI callbacks filter digits but do not truncate their count.
- **9999999999 is handled safely:** it has 10 digits and may enter the draft, but `toIntOrNull()` returns null. `ProviderData.kt:94–95` rejects overflowing area/capacity at step 0, and `:100` rejects overflowing price at step 2. Final all-step validation also catches a skipped invalid step before repo.submit. Formatting at 10 digits is bounded, summary conversion is nullable, and no NumberFormatException/overflowed Int is used. Accepting 10 digits at edit time is not a new correctness bug; immediate validity and resource bounds are different checks.
- These conclusions apply to normal bounded starting state. S-1/S-2 explain why the fixer's absolute claims about restoration and every later edit are not established.

## A-4 / A-5 and earlier notes

A-4 remains the same typed exception at `ProviderData.kt:149`, mapped through `ProviderViewModel.kt:227` without modifying repository data on that failure. A-5 retains the exact applied-dataset cleanup at `ProviderViewModel.kt:92–96`: roots cannot be removed, root/filter and draft remain intact, and completed decisions remove matching reviews rather than popping a root. The new input gate does not alter these paths.

A-5 still replaces an existing toast when a missing review is removed; later decision results may replace that notice. The one String-keyed snackbar effect and non-ID acknowledgment remain unchanged. No toast delivery guarantee or new regression is claimed. This is the same ACCEPT WITH NOTE as before.

A-2/A-3, R-5/R-6 and opus-1 were deliberately not addressed. They remain the prior scoped notes; they do not justify an out-of-lease change here. The common formatter is unchanged, and no provider endpoint beyond the mock repository is introduced. Only ping is treated as confirmed.

## Tests, mutation judgment and lease

- Compared **all seven existing test files against git HEAD**. Five are byte-identical. For ProviderViewModelTest and ProviderAttachmentStateTest, the complete HEAD class body before its final closing brace is a verbatim prefix of the current file. Therefore **no existing method, name, assertion or fixture was removed, inverted, renamed or weakened**. VM tests increased 23 → 28; attachment-state tests 11 → 12. Cumulatively all six new methods are additions.
- Preview-token test (`T/ProviderAttachmentStateTest.kt:217`): reverting its token bumps breaks its state assertions; reverting only the PhotoThumb key/consumer still passes. It proves selected/reselected/rechecked/removal token state, not actual bitmap decoding. It misses shared proof URI, submit reset, restore/resume and cancelled operations with token assertions.
- Missing-review test (`T/ProviderViewModelTest.kt:342`): removing the entry guard leaves a pushed Review and fails the stack assertion. The final r2 check protects normal Pending entry. Removing only the UI fallback would still pass; Confirmed refusal and post-decision entry are not newly asserted.
- Text-bound test (`:357`): removing the gate admits a huge value and fails; it covers independent fresh field candidates and an accepted address boundary. It starts with bounded state and cannot detect S-1/S-2.
- Numeric test (`:377`): full gate removal fails, but the partial mutant S-5 passes. It does not drive Next on the accepted overflowing 10-digit value; safe validation was verified from source instead.
- Earlier A-4/A-5 tests retain their original, meaningful rejection-message and reload-cleanup assertions. No production/test mutation was performed to test these judgments.
- `git diff --check`: PASS. Cumulative tracked diff is exactly the six provider production/test files listed in Fix result 2, **133 additions / 12 deletions**, within the original lease and its explicit R-1..R-4 extension. The screen change is only the missing-review fallback. No core-ui, build configuration or unrelated tracked file changed. Untracked files in this folder are the audit and review reports.
- Inspected the existing local XML: **70 tests, zero failures/errors/skips**, approximately `2026-11-01T13:18:49Z`. These are existing fixer results, **not this reviewer's execution**. No unit-test rerun was needed to establish the uncovered source paths; the current tests do not contain those scenarios. No independent runtime pass is claimed.
- No ADB/device, emulator, Compose preview test, benchmark or Parcel migration test. No caches, source/test files, settings, branches or external services were written by this review. All commands used this worktree as cwd. Existing changes remain uncommitted.

## worker_done

Status: **REVIEW COMPLETE — NO-GO FOR INTEGRATION PROPOSAL**. R-2/A-1 **REJECT**, R-3 **ACCEPT**, R-4 **REJECT**, R-1 provider side **REJECT**, A-4 **ACCEPT**, A-5 **ACCEPT WITH NOTE**. Five confirmed findings recorded: three P2 source-path defects and two P3 lifecycle/test issues; runtime ANR/transaction consequences remain unverified. Required next work is bounded legacy restoration with recoverable edits and shared-URI preview invalidation; token cleanup and independent numeric tests are also recorded. Sole write: `docs/orchestration/development-2026-11-01/provider-fix-review-gpt-2.md`. No fixes applied by the reviewer.
