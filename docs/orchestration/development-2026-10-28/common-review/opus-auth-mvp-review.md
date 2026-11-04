# Opus review: auth MVP (email login, backend signup validation)

Reviewer: Claude Opus 5.5. I did not write this code.
Author: common Codex `term_8970fce4…`, writing in the common worktree. The change is uncommitted.
Spec: [auth-mvp-email-login-spec.md](../auth-mvp-email-login-spec.md).

**Evidence**
- I read the source diff and the author's JUnit XML from the 10:18–10:19 KST run. I did not run Gradle myself.
- Totals: 45 tests ran. 44 passed, none failed, and 1 was skipped (the existing opt-in `liveLocalBackend`).
  - feature-auth: 16/16 passed.
  - core-data: 28/29 passed, plus the 1 skip.
- An APK was assembled at `.cache/build/app/outputs/apk/debug/app-debug.apk`.
- There was no emulator, screenshot or live server check.

**Not reviewed here:** the `OptionsTest.kt` additions and `space-options-common.md`. They came from a separate assignment that I did not send.

## Spec conformance
| Item | Result |
|---|---|
| Login | Single `EmailLoginRoute`. The phone/OTP and recovery routes are removed from the `MainActivity` graph. Login only checks for non-blank input, as in `LoginRequest` |
| Signup | Terms → Account (email, password, confirm, name, phone) → Done. No OTP step |
| Validation | Password uses `^(?=.*[A-Za-z])(?=.*\d).{8,64}$`. Phone uses `^01[016789]-?\d{3,4}-?\d{4}$` and has hyphens stripped. Name must be non-blank and ≤30. Email has ≤254 plus a syntax check. The old ID, symbol and differs-from-ID rules are gone |
| Role | `UserRole.toSignupRole()` maps CREATOR→USER at the boundary only |
| Data seam | `AuthRepository.login(email,pw)` and `signup(role,email,pw,name,phone)`. `FakeAuthRepository` stays bound and returns `Unavailable`. The Done step is labelled as a preview, not a real signup |
| Deferred OTP | Its files are kept, unrouted, and carry the deferred comment |
| Secrets | Passwords are never written to `SavedStateHandle`. They are cleared on back and on Done |

## Non-blocking notes (P3)
1. **`isEmail` is complex, and its KDoc is wrong.**
   - The function is about 45 lines. Its KDoc says it "mirrors Hibernate".
   - In fact the domain labels accept `atom` symbols such as `a@ex!ample.com`, which Hibernate rejects.
   - This is safe, because the client is *more* permissive and the server will answer 400 with `fieldErrors`.
   - Suggestion: a short regex plus the ≤254 check, and correct the KDoc. The IPv6 / `InetAddress` branch exists only for addresses no real user types.
2. **Email is not trimmed.**
   - A trailing space added by the keyboard makes the signup email field show an error.
   - Login sends the raw string.
   - Fix: trim email input on change.
3. **The email error appears too early.** It shows from the first typed character. Showing it after focus is lost would be gentler.
4. **Deferred ViewModels are still Hilt-registered.** `PhoneLoginViewModel` and `PasswordRecoveryViewModel` remain `@HiltViewModel`, which is harmless dead code. This follows the user's decision to keep OTP code for later.

## Verdict
**Approve.** The change matches the user decisions and the backend contract. The notes above are optional polish. Committing still needs the user's instruction.

## Follow-up: common Claude polish and review (term_43433bcb…, 10:34 KST)
Fresh JUnit XML from 10:31 KST shows 45 tests: 44 passed, 0 failed and 1 skipped (`liveLocalBackend`). The APK was assembled.
No new files under `~/.gradle` are newer than the run, so caches stayed in `.cache`.

- P3-1 resolved. `isEmail` is now `≤254 && ^[^\s@]+@[^\s@.]+(\.[^\s@.]+)*$`, and its KDoc describes exactly that.
  It is more permissive than the server in the safe direction. The one exception is quoted local parts that contain spaces: the server accepts them, but the client now rejects them. Real users don't use these, so I accept it.
- P3-2 resolved. Email input is trimmed in both ViewModels. Passwords are not trimmed. Tests cover both.
- P3-3 resolved. The email error appears only after the field loses focus, tracked with a `rememberSaveable` flag. Submit is disabled while the email is invalid, so no other error path exists.
- Two items stay recorded but unchanged, and I agree they are non-blocking:
  - the password sits in the state data classes' default `toString`, but nothing logs it;
  - the phone field accepts more than 11 digits and shows a format error.

**Verdict: approve.** Write ownership currently sits with common Claude. A commit needs the user's instruction.
