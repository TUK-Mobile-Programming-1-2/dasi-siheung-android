# Signup review fixes (task_6b3c448a95ed)

- **Scope:** `feature-auth/.../Signup.kt` (`SignupViewModel` only; no UI layout, copy or asset changes) and `SignupViewModelTest.kt`.
- **Basis:** `code-review.md` findings 1–4.
- **Checks:** Claude did not run Gradle; Codex runs the checks.

| Finding | Change | Regression test |
|---|---|---|
| 1 Submit gate | `submit` now returns unless all of these hold: step is `Account`, not submitting, required terms still agreed, account fields valid (`canSubmit`), and `verifiedPhone == normalizePhone(current phone)`. After `Done` the step is no longer `Account`, so a repeat submit is rejected. `onPhone` drops `verifiedPhone` whenever the digits differ from it, even with no challenge left. Typing the old number back does not restore it. | `submitAfterDoneIsRejected`, `changedPhoneDropsVerificationAndBlocksSubmit`, `revokedRequiredTermBlocksSubmit` |
| 2 Frozen challenge | `back()` from `Account` cancels the countdown and clears `challengePhone`, `code`, `remainingSec` and `verifiedPhone`, so the number must be verified again. `sendCode` and `verify` now run only on the `Phone` step, and `verify` also refuses while a send is in flight. | `backToPhoneRequiresReverification` |
| 3 Credentials after Done | On completion, `password` and `confirm` are cleared. The repository still receives the password exactly as typed (no trim or truncation). | `inFlightIdentityEditsAreIgnoredAndDoneClearsCredentials` (asserts the verbatim password at the call and empty fields after) |
| 4 Edits while submitting | `onId`, `onPassword` and `onConfirm` are ignored while `submitting`. The submitted ID is captured once; `Done` shows that captured ID. | Same test as finding 3 (ID edit mid-flight is ignored; `Done` shows `creator_siheung`) |

**Not changed:**
- The demo countdown length and the fake `Unavailable` completion: no server policy was invented.
- UI copy and layout.
- Every file other than the two listed.

The existing 5 tests remain; `toAccount` still reaches the `Phone` step before `sendCode`.
