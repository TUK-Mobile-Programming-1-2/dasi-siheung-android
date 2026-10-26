# Claude code and security review: auth/provider state, validation, concurrency, repository, tests

- Reviewer: test Claude (claude-opus-5-5), task `task_6378bc1aaf03` / dispatch `ctx_d63d33dac4dd`. Report-only; no source was changed.
- Scope: the uncommitted Android source in the test worktree as of 2026-10-26: `feature-auth`, `feature-provider`, `core-data`, `core-ui`, `app`.
- Method: static reading only. I ran no builds, tests, emulator or dynamic checks for this review; GPT owns builds. Any earlier test run is not cited as evidence here.
- Rubric: the ECC security-review rubric summarised in `plan.md`, mapped to Android. Items with nothing to review are marked N/A.

## Authorship disclosure (self-review)

Claude authored or modified these files today, so findings on them are self-review and need a non-author cross-check:
- `core-data/.../System.kt` and `SystemRepositoryTest.kt`
- `Auth.kt`: the UserRole parse, `@param:` annotation
- `feature-auth/.../AuthScreens.kt` and `AuthViewModels.kt`: phone digits-only state, OTP countdown, helper, `PhoneHyphensTest`
- `feature-provider/.../ProviderScreens.kt`: UI/design-QA fixes only; the VM and data were not changed
- `core-ui/.../Components.kt`, `Theme.kt`
- `app/src/debug/*`: ServerCheckActivity, manifests
- Kakao wiring via a Claude fork: `app/build.gradle.kts`, `MainActivity.kt` DasiApp, `MapCheckActivity.kt`, `settings.gradle.kts`, `libs.versions.toml`
- `.env.example`

Independently reviewed (authored by the common/provider Claude workers and Codex): `ProviderViewModel.kt`, `ProviderData.kt`, `ProviderViewModelTest.kt`, `FakeAuthRepository`, `AuthValidation`, `RoleViewModel`, `MainActivity` navigation.

## Findings

Severity reflects the current fake-data build. Several items become higher once real APIs replace the fakes; this is noted per item.

### CL-01 Medium: Auth VMs have no re-entrancy guard; double tap sends two OTP or login requests
- **File:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:53-62` (`sendCode`), `:73-89` (`submit`), `:109-125` (`IdLoginViewModel.submit`). Self-review (sendCode countdown).
- **Trigger:** Two `sendCode()` / `submit()` calls arrive before recomposition disables the button. The UI disables it (`DsOutlineButton(enabled = !s.sending)` at `AuthScreens.kt:188`; `DsPrimaryButton(loading = submitting)` blocks clicks). The VMs never check `sending`/`submitting` themselves, so a fast double tap, an accessibility action or any second caller re-enters.
- **Impact:** With a real backend this sends duplicate SMS (cost, provider rate-limit lockout) and duplicate login attempts. The countdown restarts, and the second response can overwrite the first.
- **Evidence:** `sendCode` sets `sending = true` without checking it first (lines 56-57). `submit` sets `submitting = true` without checking it (line 84). Compare `ProviderViewModel.act` (lines 95-97), which does guard and is tested by `approveRunsOnceEvenWithRepeatedTaps`.
- **Fix:** Start each function with `if (_state.value.sending) return` (or `submitting`). Add a VM test that taps twice and asserts one repository call.

### CL-02 Medium (High once real auth exists): Unhandled repository exceptions in auth leave state stuck and crash the app
- **File:** `AuthViewModels.kt:57-61`, `:85-88`, `:121-124`.
- **Trigger:** `auth.requestOtp/loginWithOtp/loginWithId` throws, for example IOException or HTTP 4xx/5xx once a Retrofit implementation replaces `FakeAuthRepository`.
- **Impact:** The exception propagates out of `viewModelScope.launch`, and with no handler that is an app crash. Even with a handler, `sending`/`submitting` stay `true` forever, so the login button spins and is locked.
- **Evidence:** No try/catch around these calls. The provider VM does it correctly (`ProviderViewModel.kt:43-51`, `99-110`, `128-141`), including CancellationException rethrow.
- **Fix:** Mirror the provider pattern: catch, rethrow CancellationException, reset the flag and show a generic message. Never surface the server error body to the user (see CL-09).

### CL-03 Medium (client-side only; the server must enforce): No OTP resend cooldown and no expiry or attempt limit on the client
- **File:** `AuthViewModels.kt:53-62` (resend allowed at any time), `:73-89` (`submit` ignores `codeSent` and `remainingSec`). Self-review: the countdown is Claude's.
- **Trigger:** The user taps `재전송` repeatedly, or submits a code before requesting one or after the countdown reaches 0.
- **Impact:** UX allows SMS flooding and expired-code submissions. Real protection must be server-side (rate limit per phone/IP, OTP TTL, attempt lockout). The client countdown is cosmetic, and the 180s TTL is an unconfirmed assumption (comment at line 36).
- **Evidence:** No check of `remainingSec`/`codeSent` anywhere. `OTP_SECONDS = 180` is hard-coded.
- **Fix:**
  - Client: disable `재전송` for N seconds; block submit when `!codeSent || remainingSec == 0` and show "인증번호가 만료됐어요".
  - Record a request in `docs/orchestration/requests.md` for the backend contract: OTP TTL, resend interval, attempt limit, and the lockout error codes.

### CL-04 Low: Approve and load race; a stale load can overwrite a newer approve or reject result
- **File:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:41-52` and `94-111`.
- **Trigger:** The user taps "다시 시도" (`load()`) while an approve/reject is in flight. Or two `load()` calls overlap, since no Job is kept and nothing is cancelled.
- **Impact:** Whichever coroutine finishes last wins. An older `requests()` snapshot can overwrite the post-approve list, so the UI shows a confirmed request as pending again. A second approve would then be rejected by the repository (`이미 처리된 신청이에요`). That is safe but confusing.
- **Evidence:** Neither function cancels the other or checks a version.
- **Fix:** Keep `loadJob` and cancel it on new load or on act. Or ignore load results while `submitting`, and refresh after a blocked approve (see CL-05).

### CL-05 Low: After a blocked approve or reject, the local list is not refreshed
- **File:** `ProviderViewModel.kt:106-109`.
- **Trigger:** `ApprovalBlockedException` because the server state changed (someone else approved, or the request was withdrawn).
- **Impact:** The stale row stays `Pending` locally. The user can reopen confirmation and retry indefinitely, each attempt failing.
- **Fix:** On `ApprovalBlockedException`, reload `requests()`. Add a test.

### CL-06 Low: Reject deletes the request instead of recording a rejected status
- **File:** `ProviderData.kt:133-138` (`requests.filterNot { it.id == id }`), `RequestStatus` at `:19`.
- **Trigger:** Any reject.
- **Impact:** No audit trail and no "거절" tab. If the backend keeps a REJECTED status, the fake diverges from the contract, and the real implementation may surprise the UI, because `RequestsScreen` filters only the three known statuses.
- **Fix:** Add `Rejected` to `RequestStatus` and copy the row with that status, once the backend contract confirms it. Otherwise mark this as an open contract question in requests.md.

### CL-07 Low: `goToStep` has no bounds check, and final submit does not re-validate earlier steps
- **File:** `ProviderViewModel.kt:115-117`, `119-142`. `ProviderData.kt:81-98` (`stepError(else -> null)`).
- **Trigger:** `goToStep(n)` with n outside 0..4. Today the only caller passes 3 (`ProviderScreens.kt`), but the API is public.
- **Impact:** For example, `goToStep(4)` from step 0 reaches the last step without validating steps 0-3, and `nextStep()` then submits an invalid draft (blank name, no proof). The forward path validates only the current step, so the guarantee depends on navigation discipline.
- **Fix:** Clamp the step with `step.coerceIn(0, LAST_STEP)`. Before `repo.submit`, run `(0 until LAST_STEP).firstNotNullOfOrNull { draft.stepError(it) }`. Add a test.

### CL-08 Low: Registration input is unbounded or unvalidated in several fields
- **File:** `ProviderScreens.kt` field handlers: address, equipment, period are unbounded; area/capacity/price are digits-only but have no upper bound. `ProviderData.kt:81-98`.
- **Trigger:**
  - Very long text: address and the equipment values have no `take(n)`.
  - Numbers beyond a plausible range: `capacity=99999`, price over Int range. Overflow returns null, which shows "숫자로 입력".
  - A free-text `period` with no date parsing or start ≤ end check (marked `ponytail` in code).
- **Impact:** The server must validate anyway (trust boundary). The client shows nonsense values, and a long string can break layout. Not a security hole on a client-only fake.
- **Fix:**
  - Add length caps that mirror the server (address ~200, equipment ~100).
  - Add sane numeric ranges with clear messages.
  - Replace the free-text period with a date-range picker (HST-10).
  - Record the server-side validation limits as a contract question.

### CL-09 Low, debug-only: Raw response and exception text is shown in debug screens
- **File:** `core-data/.../System.kt:36` (`"서버 상태 이상: $r"`, self-review); `app/src/debug/.../ServerCheckActivity.kt` and `MapCheckActivity.kt` (`error.message`).
- **Trigger:** An unexpected ping response or a map auth error.
- **Impact:** Debug-only exported activities show raw server or SDK messages. That is fine for diagnostics, but the `System.kt` message lives in **main** code and could reach a release UI if reused.
- **Fix:** Keep raw detail out of `Result` messages in main code (use a typed error) and format it only in debug UI.

### CL-10 Low: RoleViewModel.confirm is not idempotent, so a double tap navigates twice
- **File:** `AuthViewModels.kt:21-23`; `AuthScreens.kt:94-95, 104`.
- **Trigger:** A double tap on "…로 시작하기".
- **Impact:** Two `then()` calls run `nav.navigate(PHONE) { popUpTo(ROLE) inclusive }` twice. The second runs after ROLE is gone, which can leave a duplicate PHONE entry on the back stack. Functional, not security.
- **Fix:** Guard with an in-flight flag, or use `launchSingleTop = true`.

### CL-11 Info: Local role selection is not authorization (confirmed, no finding)
- `OnboardingRepository` stores `role` in plaintext DataStore (`Auth.kt:16-24`). It only chooses the start route (`MainActivity.kt`).
- The provider UI is reachable only through the debug `ProviderPreviewActivity`, because `feature-provider` is `debugImplementation`.
- Unknown stored values fall back to the role screen (self-review fix).
- Once real auth exists, the provider role must come from server claims/tokens, never from this DataStore value. Note this in the integration guide.

### CL-12 Info: Kakao native app key is client configuration, not a secret
- **Location:** `app/build.gradle.kts:20-23`, `DasiApp` in `MainActivity.kt:27-33`.
- The key is compiled into `BuildConfig` and is extractable from any APK. Moving it to `.env` only keeps it out of Git, as plan.md says.
- Real protection is the Kakao console restriction to package `com.dasisiheung.android` plus registered key hashes. A release keyhash is still unregistered.
- `.env` is gitignored and `.env.example` holds no value. Both were verified by `git check-ignore` earlier today; that was not re-run now.
- Minor: the value is interpolated into `buildConfigField` unescaped, so a `"` or `\` in `.env` would break or alter generated Java. Low, developer-controlled. Escape it, or validate `^[0-9a-f]{32}$`.

### CL-13 Test adequacy (Medium as a gap)
- **Covered:**
  - Provider VM/data: 11 tests on overlap, atomic approve, confirmed-overlap block, repeated taps, reject confirmation, step validation, submit failure and cancellation.
  - `AuthValidation`: 2 tests.
  - `PhoneHyphens` and `NumberUnitTransformation` mapping: 2 each.
  - `SystemRepository` parsing and failure: 3, one of them live and skipped when no local backend runs.
- **Missing:**
  - PhoneLoginViewModel and IdLoginViewModel: validation messages, double submit (CL-01), exception path (CL-02), countdown/expiry (CL-03).
  - RoleViewModel idempotence (CL-10).
  - OnboardingRepository unknown-value fallback: self-review, untested.
  - ProviderViewModel: load/act race (CL-04), blocked-approve refresh (CL-05), `goToStep` bounds and final full validation (CL-07).
  - No UI or instrumentation tests at all; the screen checks were manual emulator reviews.
- **Fix:** Add the VM tests above using the existing `runTest` + `StandardTestDispatcher` pattern from `ProviderViewModelTest`.

## Rubric mapping

| Rubric item | Status |
|---|---|
| Secrets / history / ignore | `.env`, `local.properties` and keystores are ignored; the Kakao key is public client config (CL-12). Git history scan: GPT's scope |
| Input validation | CL-03, CL-07, CL-08; digits-only filtering on phone, OTP and numbers is in place |
| Injection (SQL / command) | N/A: no SQL, shell or WebView in the app. Build-script interpolation is noted in CL-12 |
| AuthN / AuthZ / session | Fake only; no tokens or sessions exist yet. CL-11 (local role ≠ authz), CL-03 (OTP policy is a server responsibility) |
| XSS / CSRF / cookies / CSP | N/A: no WebView, cookies or browser surface |
| Rate limiting | Client has none (CL-01, CL-03); server enforcement required |
| Sensitive logs / errors / storage / transport | No logging of password or OTP found. Password uses PasswordVisualTransformation and is held only in memory. CL-09 raw errors. Cleartext is debug-only. Backup and storage: Antigravity's scope |
| Third-party / dependencies | Retrofit 3.0.0, OkHttp 5.1.0, kotlinx.serialization 1.9.0, Kakao Map 2.15.2: versions pinned. Vulnerability lookup not performed (no network scan in this task) |
| Concurrency | CL-01, CL-04, CL-10; provider act/submit guards are correct and tested |
| Supabase / blockchain | N/A |

## Not performed

- No build, unit, lint or instrumentation run; no emulator.
- No dependency CVE lookup and no git-history secret scan.
- No dynamic or exploit testing.
- The admin-web reference was not reviewed.
