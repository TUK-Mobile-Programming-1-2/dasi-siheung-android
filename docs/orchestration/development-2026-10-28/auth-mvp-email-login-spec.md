# Auth MVP alignment spec — email + password, backend validation (2026-10-28)

Writer: **common Codex** (term_8970fce4…) in `/Users/woojin/orca/workspaces/dasi-siheung-android/common` only.
Reviewer: Opus (test Claude); it does not write code.

## User decisions (2026-10-28)
1. MVP login uses **email + password**.
2. OTP is **deferred**: it is built only if time remains after all other features.
3. Signup validation **follows the backend contract** exactly.

Source of the rules: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/.cache/backend-contracts/2026-10-28/main/src/main/java/com/dasisiheung/dto/` (read only). See `auth/SignupRequest.java`, `auth/LoginRequest.java` and `common/ValidationPatterns.java`.

## Validation (core-data `Auth.kt` → `AuthValidation`)
| Field | Rule (backend) |
|---|---|
| email | required, valid email, ≤254 chars (login: non-blank) |
| password | `^(?=.*[A-Za-z])(?=.*\d).{8,64}$`. No symbol required; no "differs from ID" rule |
| name | required, not blank, ≤30 chars |
| phone | `^01[016789]-?\d{3,4}-?\d{4}$`. Format only; no OTP verification |
| role | `UserRole.CREATOR` → `SignupRole.USER`, `PROVIDER` → `PROVIDER`. The mapping exists only at the API boundary |

- Remove the 12-char ID rule.
- Remove the 8–20-chars + symbol rule.
- Remove the 010-only rule.
- Keep `isOtp`/OTP helpers only if the deferred OTP files still need them to compile.

## Screens and flow (feature-auth + app `MainActivity.kt`)
- **Login:**
  - after the role step, start at a single email/password login screen;
  - change the existing ID login to use an email field (email keyboard) instead of the ID;
  - remove the phone-OTP login tab/route from navigation.
- **Signup:** Terms → Account → Done.
  - Remove the OTP phone step.
  - The Account step collects email, password, password confirm, name and phone.
  - Phone is plain input with hyphen formatting.
  - Show backend-rule hints and errors inline.
- **Password recovery:** the backend has no logged-out recovery endpoint. Remove its entry point from login for the MVP.
- **Deferred OTP code:** leave `OtpBootSession.kt`, `OtpCountdown.kt`, `PasswordRecovery*.kt` and the phone login composables unrouted. Mark each with a one-line `// Deferred: OTP is post-MVP (decision 2026-10-28)` comment. Do not delete them, and do not invent new OTP UI.
- Reuse the existing core-ui components and design tokens. Do not add new visual styles beyond the field changes. Copy should be short Korean (e.g. "이메일", "이름", "영문과 숫자를 포함해 8~64자").

## Data seam
- Change `AuthRepository` to match the backend:
  - `login(email, password)`;
  - `signup(role, email, password, name, phone)`.
  
  Drop `requestOtp`/`loginWithOtp` from the interface.
- **Keep `FakeAuthRepository` bound.** No real server wiring yet: it needs `SessionStore`, an encrypted storage implementation, which is a separate pending decision. The Fake must still never pretend the server succeeded.

## Boundaries
- Write only in the common worktree:
  - `core-data/src/main/.../Auth.kt` and core-data tests;
  - `feature-auth/src/**`;
  - `app/src/main/java/com/dasisiheung/android/MainActivity.kt`;
  - the module's string or drawable resources, only if needed;
  - your own report.
- Do not touch `Session.kt`, `ApiContract.kt`, `Options.kt` or `RemoteAccounts.kt` (committed and reviewed in `51d8f55`).
- Do not change Gradle files or dependencies.
- Do not touch the provider worktree or other repos. No push, PR or merge, and no new sessions.
- First record a lease in your report. Preserve the existing uncommitted files.

## Done
- Update or replace the tests for the new rules and flow:
  - `AuthValidationTest`;
  - `SignupViewModelTest`;
  - `AuthViewModelsTest`.
  
  Remove tests that only cover routes no longer reachable, and say which ones.
- Run in the common worktree: `:core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :app:assembleDebug`. Report the real pass/fail/skip counts and build result.
- Report:
  - changed files with their sha256;
  - commands and results;
  - whether there was no emulator or screenshot evidence.
- Do **not** commit. Stop and wait for review.
