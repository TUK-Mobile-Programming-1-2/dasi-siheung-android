# Common Claude task: polish, review and fix the auth MVP (2026-10-28)

Assigned by the user to the **common Claude** session `term_43433bcb…` in `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (branch `dldnwls07/common`).

## Ownership transfer
- The auth MVP files listed below are uncommitted work by common Codex (`term_8970fce4…`), which is idle and told to stay read-only on them.
- You are now their **sole writer**.
- First, append a short lease line to `docs/orchestration/development-2026-10-28/common-codex-report.md`: owner, files, time. Then start editing.

## Context (read only)
- Spec: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/docs/orchestration/development-2026-10-28/auth-mvp-email-login-spec.md`
- Opus review and P3 notes: `…/development-2026-10-28/common-review/opus-auth-mvp-review.md` (same folder root)
- Backend contract: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/.cache/backend-contracts/2026-10-28/main/src/main/java/com/dasisiheung/dto/` (`auth/SignupRequest.java`, `auth/LoginRequest.java`, `common/ValidationPatterns.java`)
- User decisions:
  - MVP login is email + password;
  - OTP is deferred (its code stays, unrouted);
  - signup validation follows the backend exactly;
  - `FakeAuthRepository` stays bound.

## 1. Fix the P3 notes
1. `core-data/.../Auth.kt` `AuthValidation.isEmail`: replace the ~45-line Hibernate-imitation parser with a short, readable check.
   - Keep blank → false and length ≤ 254.
   - It must accept every normal address, e.g. `a.b+c@sub.example.co.kr`.
   - Being more permissive than the server is fine; the server is authoritative.
   - Fix the KDoc so it states exactly what is checked.
   - Update `AuthValidationTest` accordingly.
2. Trim surrounding whitespace from email input on change, in both `EmailLoginViewModel` and `SignupViewModel`. Do not trim passwords.
3. The signup email error must not show from the first typed character. Show it only after the user leaves the field or tries to submit, using the simplest approach that fits the existing code.
4. Leave the deferred OTP and recovery ViewModels as they are (user decision).

## 2. Independent code review, then fix
Review the whole uncommitted auth MVP diff (`git diff HEAD` for the files below) against the spec and the backend contract. Look for:
- correctness and state bugs;
- double submit;
- cancellation;
- SavedStateHandle restore;
- password leakage;
- accessibility basics;
- backend rule mismatches.

Fix the real defects you find, within the allowed files. Leave stylistic preferences alone. Record each finding in your report section with:
- severity;
- file:line;
- what you changed, or why you did not.

## Allowed files
- `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt`
- `core-data/src/test/java/com/dasisiheung/android/core/data/AuthValidationTest.kt`
- `feature-auth/src/**`
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt`
- your section of `docs/orchestration/development-2026-10-28/common-codex-report.md`

**Forbidden:**
- Do not modify:
  - `Session.kt`, `ApiContract.kt`, `Options.kt` and `RemoteAccounts.kt`, or their tests;
  - `OptionsTest.kt` or `space-options-common.md`, which belong to a separate assignment;
  - Gradle files or dependencies.
- Do not write outside the common worktree. This includes the global `~/.gradle`, other worktrees and other repos.
- No commit, push, PR or merge.
- No new sessions.

## Verify
Run exactly this in the common worktree. All caches must stay inside `.cache`.

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" :core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :app:assembleDebug
```

Report:
- the real pass/fail/skip counts;
- the build result;
- the sha256 of each changed file;
- that there was no device or screenshot check.

Then stop. Opus will review the result.
