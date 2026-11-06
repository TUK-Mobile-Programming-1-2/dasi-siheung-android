# Codex independent signup review

Current source reviewed: Signup.kt, Auth.kt password/signup seam, SignupViewModelTest, notes.md, core-ui component changes and MainActivity routing. Claude author; Codex non-author reviewer. No source edits during review.

## Findings / request changes (current fake-data scope)

1. Medium state-integrity: SignupViewModel.submit only checks submitting/canSubmit/verifiedPhone!=null. It does not require step==Account, required terms still agreed, or verifiedPhone==current phone. After completing demo Done, another submit() call is accepted, and after stepping back/changing phone old verifiedPhone remains. Current UI usually restricts this path, so no real account/auth bypass exists; nevertheless the VM submission gate must own these invariants before real signup integration. Add regression tests for repeat after Done and revoked terms/changed phone. Source Signup.kt submit and onPhone.
2. Low lifecycle/state consistency: verify cancels countdown but retains positive remainingSec and challenge. Back from Account to Phone leaves a frozen challenge shown as unexpired indefinitely. Make returning to phone invalidate/re-request challenge (or resume against a monotonic expiry), and test back/expiry behavior. Demo countdown remains provisional; server verification will still be mandatory.
3. Low sensitive-state minimization: Done retains password and confirm in VM state after fake submission completes; clear both on completion. Never truncate or normalize the actual submitted password.

4. Low visible state consistency: account field handlers still accept edits while submit is in flight. The repository receives the captured old ID/password but Done renders the current mutable state ID. Editing ID during the fake delay can display a different ID than the submitted snapshot. Disable/guard account edits while submitting or render completion from the captured submitted values; test this behavior.

Confirmed: required term set excludes only optional marketing; password rule requires8–20 plus ASCII English letter, a digit, non-whitespace symbol and differs from ID; duplicate in-flight submit guard, generic errors and cancellation rethrow exist. Fake signup Unavailable leads only to explicitly labelled demo completion, with no actual auth session. Terms bodies and ID uniqueness remain placeholders, not production complete. No new backend path was invented. Global component disabled appearance should be covered by visual review (not assumed safe for all future users).

Actual build/test/lint results and independent visual report are recorded separately. No runtime auth/security approval; UI screenshot comparison is author evidence until independently viewed.

## Actual validation and visual-review qualifications

Independent local-cache checks exit0: core-data/auth/provider unit tests, app assembleDebug and lintDebug.45 discovered,44 passed,1 opt-in backend skipped; lint0errors6warnings. See build-results.json. No app source edited by Codex.

Antigravity viewed the supplied light360x780 creator/provider comparisons and found no visual blocker. Its report does not establish full WCAG/TalkBack compliance: no live accessibility service, large font, dark mode or other viewports were tested. Done guidance rows are display-only, so the report describing them as actionable/touch-target passes is not a navigation verification. Source Hint(true) uses c.text and checkbox uses c.onPoint; report descriptions of green checks/white checkbox are not authoritative token assertions. Preserve the source and supplied captures as evidence; code-state findings1–4 remain open despite visual approval. No production signup or auth approval.

## Resolution after the bounded fix assignment

All four findings addressed by Claude in Signup.kt and SignupViewModelTest.kt (task_6b3c448a95ed / ctx_c77f4fc9f37f). Codex independently read the final state guards and five new regressions, and verified the final build. Submit requires Account/terms/current normalized verified phone/valid fields/no pending operation; Done cannot submit again; changed phone drops verification; Back requires a fresh challenge; credential fields are cleared from UI state; account edits are locked and completed identity comes from the submitted snapshot. Clearing state is not a guarantee of JVM String memory zeroization. No new blocker found within this change scope.

Final checks:50 tests discovered,49 passed,1 explicit live-backend test skipped,0 failures/errors. app assembleDebug and lintDebug exit0; lint0errors6warnings. Evidence fixed-build-results.json and .cache/signup-review-fixed-build.log. Original44-pass run is pre-fix historical evidence. No additional runtime capture after VM-only fixes; visual report uses the existing author captures, qualified above. Real SMS/signup/ID uniqueness/terms storage and post-login navigation remain unimplemented mock boundaries. No commits/merges/pushes.
