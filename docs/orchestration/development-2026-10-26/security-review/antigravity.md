# Antigravity independent review: sensitive UI, permissions, debug entry points, storage, backups, and mock/security boundaries

- **Reviewer:** test Antigravity (Gemini), task `task_0e9d1f441586` / dispatch `ctx_44a2d43a5999`. Report only; all application source is frozen read-only.
- **Scope:** Current uncommitted Android test worktree source (`app`, `feature-auth`, `feature-provider`, `core-data`, `core-ui`).
- **Method:** Static source inspection of current source files. No builds, tests, or emulator runs were performed directly (GPT owns builds). No active network exploitation or production backend testing performed.
- **Authorship Disclosure:** 100% independent non-author review. Prior Antigravity work consisted of UI/UX design checklists and review reports. Code and manifests were authored by Codex (build, scaffolding, manifest, network/preview wiring) and Claude (Compose UI, ViewModels, repository fakes, state logic).

---

## Findings

### AG-01 (Medium UX Integrity / Mock Boundary): Transient mock banner clears on typing while false OTP delivery and auto-input promises persist
- **File:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt:198-200` and `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:48-52, 59`. Cross-check of Codex C-03 & Claude CL-03.
- **Trigger:** User taps "인증요청" (`sendCode()`), then types any digit into the phone field or OTP code field.
- **Impact:** Misleads the user into expecting real cellular SMS reception and automatic SMS detection. When `sendCode()` is called, `s.message` displays `"개발용: 실제 문자는 발송되지 않았어요"` in `DsFakeDataBanner`. However, typing in `onCode()` or `onPhone()` resets `message = null`, removing the disclaimer banner completely. Meanwhile, `s.codeSent` remains `true`, so `helper` permanently displays `"인증번호를 보냈어요 · 문자가 오면 자동 입력돼요"`, and the countdown timer keeps ticking down. Neither SMS dispatch nor SMS Retriever / User Consent API exists in the codebase.
- **Evidence:**
  - `AuthViewModels.kt:48`: `fun onPhone(v: String) = _state.update { it.copy(..., message = null) }`
  - `AuthViewModels.kt:51`: `fun onCode(v: String) = _state.update { it.copy(..., message = null) }`
  - `AuthScreens.kt:198`: `helper = if (s.codeSent) "인증번호를 보냈어요 · 문자가 오면 자동 입력돼요" else null`
  - No SMS BroadcastReceiver or Google Play Services SMS Retriever API is registered in `AndroidManifest.xml` or dependencies.
- **Fix:** Keep a permanent development indicator banner while running on `FakeAuthRepository` that is not cleared on user input. Remove the unsupported `"문자가 오면 자동 입력돼요"` claim until SMS Retriever API is integrated and verified with backend SMS gateways.

---

### AG-02 (Medium Debug Defense-in-Depth): Global cleartext permitted for all network traffic in debug manifest
- **File:** `app/src/debug/AndroidManifest.xml:4`. Cross-check of Codex C-01.
- **Trigger:** Any network request dispatched during debug execution (future HTTP SDK calls, logging, or third-party libraries).
- **Impact:** `android:usesCleartextTraffic="true"` is applied globally to the entire debug `<application>` tag without origin constraints. While intended only for `10.0.2.2` local backend development, it permits unencrypted HTTP traffic to any remote domain in debug builds, exposing requests to interception on untrusted local Wi-Fi networks.
- **Evidence:** `app/src/debug/AndroidManifest.xml:4`: `<application android:usesCleartextTraffic="true">`. No `android:networkSecurityConfig` XML is declared. (Note: In release builds, `app/src/main/AndroidManifest.xml` omits cleartext overrides, and platform targetSdk 36 strictly denies cleartext by default).
- **Fix:** Remove `android:usesCleartextTraffic="true"` from `app/src/debug/AndroidManifest.xml`. Provide a debug-only Network Security Config (`res/xml/network_security_config.xml`) that enforces `cleartextTrafficPermitted="false"` by default and adds a `<domain-config>` whitelist strictly for `10.0.2.2`.

---

### AG-03 (Medium Correctness / Native Resource Leak): Debug MapCheckActivity omits onDestroy and fails to terminate native MapView
- **File:** `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt:43-45`. Cross-check of Codex C-02.
- **Trigger:** Developer opens `MapCheckActivity`, rotates the device, or exits via back navigation.
- **Impact:** Native C++ graphics memory, rendering threads, and vector map engine contexts allocated by Kakao Maps SDK v2 are not freed upon Activity destruction. Repeated launches or configuration changes leak native process memory.
- **Evidence:**
  - `MapCheckActivity.kt:43-44` overrides `onResume()` and `onPause()` calling `mapView?.resume()` and `mapView?.pause()`, but does not override `onDestroy()`.
  - Kakao Maps SDK v2 official lifecycle contract specifies `mapView.finish()` must be invoked within `onDestroy()`.
- **Fix:** Implement `override fun onDestroy()` in `MapCheckActivity.kt`, invoke `mapView?.finish()`, and null out `mapView`.

---

### AG-04 (Low Sensitive UI Exposure / Defense-in-Depth): Sensitive auth screens omit FLAG_SECURE against Task Switcher previews and screenshot leaks
- **File:** `app/src/main/java/com/dasisiheung/android/MainActivity.kt:40-49` and `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt:170-239`.
- **Trigger:** User enters phone number, user ID, or password and switches to another application (recent apps / task switcher), or a background process captures screen contents.
- **Impact:** Android OS captures a snapshot of the current window for the system Recents carousel. Without `FLAG_SECURE`, sensitive credentials and phone numbers displayed on the screen can be persisted to OS task snapshots or exposed via screen capture.
- **Evidence:** Neither `MainActivity.onCreate()` nor authentication Composables configure `window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)`.
- **Fix:** Conditionally apply `FLAG_SECURE` to the Activity window while navigating auth routes (`Routes.PHONE`, `Routes.ID`), or apply an `AndroidView` lifecycle effect clearing the flag once non-sensitive home destinations are reached.

---

### AG-05 (Low Information Disclosure): Production SystemRepository embeds raw server response object into exception message
- **File:** `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:36`. Cross-check of Claude CL-09.
- **Trigger:** `api.ping()` returns an unexpected status code or response format.
- **Impact:** Internal response structures, headers, or server error payloads are embedded into `IllegalStateException("서버 상태 이상: $r")`. While currently displayed only in debug `ServerCheckActivity.kt:46`, `SystemRepository` is in the production `core-data` library. If a release UI surfaces `result.exceptionOrNull()?.message`, internal server metadata is leaked to end users.
- **Evidence:** `System.kt:36`: `Result.failure(IllegalStateException("서버 상태 이상: $r"))`.
- **Fix:** Use a sealed, typed domain error (e.g. `SystemError.UnhealthyServer`) with localized user-friendly messages, keeping raw HTTP and deserialized payloads in debug log sinks only.

---

### AG-06 (Low Input Hardening): Unbounded text lengths for ID/password and registration fields
- **File:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:106-107`, `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt`. Cross-check of Claude CL-08.
- **Trigger:** User enters excessively long strings (e.g. pasted multi-megabyte payloads) in ID, password, address, or equipment fields.
- **Impact:** Causes UI rendering lag, excessive memory allocation in Compose State, and potential layout breakage.
- **Evidence:**
  - `AuthViewModels.kt:106-107`: `onId(v)` and `onPassword(v)` perform only `v.trim()` and raw assignment without `.take(MAX_LEN)`.
  - In contrast, `onPhone` correctly caps input with `.take(11)` and `onCode` with `.take(6)`.
- **Fix:** Enforce explicit length caps (`.take(50)` for ID, `.take(128)` for password, `.take(200)` for address) in ViewModel state updates.

---

## Cross-Check & Verification of Codex / Claude Candidates

1. **Debug Activities Absent from Release (Verified):**
   - Codex noted debug activities (`ProviderPreviewActivity`, `ServerCheckActivity`, `MapCheckActivity`) are defined in `app/src/debug/AndroidManifest.xml`.
   - Independent verification confirms they are located under `app/src/debug/` and excluded from `app/src/main/AndroidManifest.xml`.
   - Furthermore, `app/build.gradle.kts:33` uses `debugImplementation(project(":feature-provider"))`, ensuring provider code and preview activities are physically omitted from release APKs.
2. **Kakao Native SDK Key is Public Client Config, Not a Backend Secret (Verified):**
   - `KAKAO_NATIVE_APP_KEY` is loaded from root `.env` into `BuildConfig` (`app/build.gradle.kts:22-24`).
   - Moving the key to `.env` prevents accidental git history commits, but client-side APK extraction is trivially possible for any compiled binary.
   - The security boundary for Native SDK keys rests entirely on Kakao Developers console registration (enforcing Android package name `com.dasisiheung.android` and Keystore SHA-1 signing key hash). Production release signing keyhash registration remains unverified.
3. **Backup Omission & DataStore Leak Assessment (Verified):**
   - `app/src/main/AndroidManifest.xml` omits `android:allowBackup="false"` and `android:dataExtractionRules`.
   - However, the current DataStore (`OnboardingRepository` in `Auth.kt:16-24`) stores exclusively a single `UserRole` preference (`"CREATOR"` / `"PROVIDER"`).
   - No authentication tokens, passwords, sessions, or personal identifiable information (PII) are stored. Therefore, there is **no demonstrated token or credential leak** in the current build.
   - Hardening requirement: Explicit `data_extraction_rules.xml` and `full_backup_content.xml` excluding auth storage must be configured before persistent tokens are integrated.
4. **Local Role Selection vs. Server Authorization (Verified):**
   - The role stored in DataStore is solely an onboarding navigation preference (`MainActivity.kt:45-48`).
   - It does not represent or confer server authorization.
   - `FakeAuthRepository` always returns `AuthResult.Unavailable`, and all production network authentication remains unimplemented pending backend contract delivery.

---

## ECC Security-Review Rubric Mapping (Android Native)

| Rubric Area | Applicability / Status | Assessment |
|:---|:---|:---|
| **Secrets / Git History / Ignore** | Applied | Verified `.env` and `local.properties` ignored. Kakao app key is public client config (see above). No credentials found in source. |
| **Validated Inputs & Files** | Applied | Phone (11 digits) and OTP (6 digits) validated. AG-06 highlights missing length caps on ID, password, and space registration fields. |
| **Injection (SQL, Command, Shell)** | **N/A** | No SQLite/Room databases, raw SQL, shell execution, or WebViews exist in the Android codebase. |
| **Authentication & Authorization** | Applied (Mock) | Local role is not server authorization. FakeAuthRepository strictly returns `Unavailable`. No bypass paths exist in release. |
| **XSS / CSRF / Cookies / CSP** | **N/A** | No WebViews, browser sessions, HTTP cookies, or web rendering surfaces exist in the app. |
| **Rate Limiting & Anti-Automation** | Client Partial | No client-side resend cooldown or attempt limiting (CL-01, CL-03). Server-side enforcement required upon backend integration. |
| **Sensitive Logs, Errors, Storage, Transport** | Applied | Passwords masked in UI via `PasswordVisualTransformation()`. No passwords logged. AG-02 cleartext finding and AG-04 `FLAG_SECURE` noted. AG-05 raw error disclosure. Backup rules safe currently (no tokens). |
| **Third-Party APIs & Dependencies** | Applied | Dependencies pinned in `libs.versions.toml`. MapView cleanup lifecycle issue identified (AG-03). Release keyhash verification pending. |
| **Supabase / Blockchain** | **N/A** | No Supabase, Web3, or blockchain technologies used. |

---

## Limitations & Tasks Not Performed

- No Gradle builds, lint runs, or unit tests executed directly (reserved exclusively for GPT/Codex).
- No runtime dynamic analysis, memory heap inspection, or live Android emulator instrumentation performed.
- No network vulnerability scans or penetration testing conducted against remote servers.
- Backend, admin-web, and sibling repositories were treated strictly as read-only references and not audited.
