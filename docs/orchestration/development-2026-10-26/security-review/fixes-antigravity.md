# Antigravity independent review: Codex configuration remediation

- **Reviewer:** test Antigravity (Gemini), task `task_77668319c4a2` / dispatch `ctx_a517241a4611`. Report only; all application source is frozen read-only.
- **Scope:** Stable Codex-owned configuration remediation files only (`app/src/debug/AndroidManifest.xml`, `app/src/debug/res/xml/network_security_config.xml`, `app/build.gradle.kts`, `core-data/build.gradle.kts`, `fix-config-checks.json`, and `fixes-codex.md`).
- **Method:** Static source inspection and configuration review. Unstable Claude-authored source files were excluded as instructed. No builds or dynamic runtime executions performed directly (GPT/Codex owns builds). `.env` contents were not read or inspected.

---

## Findings & Remediation Evaluation

### 1. Debug Cleartext Narrowing (`app/src/debug/AndroidManifest.xml` & `network_security_config.xml`)
- **Review:**
  - `app/src/debug/AndroidManifest.xml:4` successfully replaces `android:usesCleartextTraffic="true"` with `android:networkSecurityConfig="@xml/network_security_config"`.
  - `app/src/debug/res/xml/network_security_config.xml` defines `<base-config cleartextTrafficPermitted="false" />` to block cleartext by default.
  - The only cleartext exception is scoped strictly to `<domain includeSubdomains="false">10.0.2.2</domain>`, which is the standard Android emulator loopback host address for local backend testing (`http://10.0.2.2:8080/`).
- **Assessment:** **No blocker / Resolved.** Cleartext traffic is no longer globally permitted across arbitrary origins in debug builds. In release builds, `app/src/main/AndroidManifest.xml` defines no network security config override, and targetSdk 36 enforces the platform default denying all cleartext.

---

### 2. Kakao Native SDK Key Validation (`app/build.gradle.kts`)
- **Review:**
  - `app/build.gradle.kts:24-26` adds a strict format check:
    `require(kakaoKey.isEmpty() || kakaoKey.matches(Regex("[0-9a-fA-F]{32}")))`
  - Validates that the property loaded from `.env` is either empty or exactly a 32-character hexadecimal string.
  - Sanitized error message: The failure message `"KAKAO_NATIVE_APP_KEY must be empty or a 32-character hexadecimal native app key (plain KEY=value)."` does not echo the input value, preventing accidental leakage of malformed credentials or sensitive tokens into build logs.
  - Prevents build-script string interpolation attacks or Java compilation breakage (e.g. quotes or escape sequences in `buildConfigField`).
- **Exact Limits & Notes:**
  - This check enforces syntax and format safety during build configuration; it is not a cryptographic secret validator.
  - As a public client SDK key compiled into `BuildConfig`, the key is extractable from APK binaries by design. Protection against key abuse relies entirely on provider-side package name (`com.dasisiheung.android`) and signing certificate keyhash restrictions in the Kakao Developers Console, which remains an external release gate.
- **Assessment:** **No blocker / Resolved.**

---

### 3. Release Base URL Validation (`core-data/build.gradle.kts`)
- **Review:**
  - `core-data/build.gradle.kts:12-19` validates `dasiApiBaseUrl` before assigning it to `BuildConfig.API_BASE_URL`:
    - Validates HTTPS scheme: `releaseApiUri.scheme == "https"`. Plaintext HTTP is rejected.
    - Rejects credentials: `releaseApiUri.rawUserInfo == null`. Rejects URLs with embedded userinfo (e.g. `https://user:pass@host/`).
    - Rejects query parameters and URL fragments: `releaseApiUri.rawQuery == null && releaseApiUri.rawFragment == null`.
    - Enforces trailing slash: `releaseApiBaseUrl.endsWith("/")`, satisfying Retrofit's baseUrl contract.
    - Enforces character safety: `none { it == '\"' || it == '\\' || it.isISOControl() }`, preventing Java string literal escaping issues.
  - Sanitized error message: The error message does not echo the input string, avoiding credential leaks in CI or terminal logs.
  - Safe default preserved: `getOrElse("https://api.invalid/")` prevents unconfigured release builds from defaulting to insecure HTTP or unverified production hosts.
  - Verified by `fix-config-checks.json`: HTTPS input passed (exit code 0); HTTP scheme and credential-bearing inputs failed with exit code 1 as expected.
- **Exact Limits & Notes:**
  - This validation enforces syntactic correctness, protocol security, and Retrofit format rules; it does not verify network reachability or whether the production server is deployed. Production API readiness remains pending.
- **Assessment:** **No blocker / Resolved.**

---

### 4. Release Isolation Verification
- **Review:**
  - The debug Network Security Config (`network_security_config.xml`) is located exclusively under `app/src/debug/res/xml/` and referenced only in `app/src/debug/AndroidManifest.xml`.
  - The debug activities (`ProviderPreviewActivity`, `ServerCheckActivity`, `MapCheckActivity`) remain isolated to `src/debug`.
  - `app/build.gradle.kts:36` declares `debugImplementation(project(":feature-provider"))`, ensuring provider UI code is omitted from release builds.
- **Assessment:** **No blocker / Verified.** Release builds remain completely isolated from debug configurations and activities.

---

## Conclusion & Readiness

The configuration fixes implemented by Codex directly resolve the identified configuration risks (C-01 cleartext narrowing, build string injection, and release URL validation) safely without introducing regressions or credential leaks.

- **Status:** **All Codex configuration changes verified — No blockers found.**
- **Next Steps:** Awaiting stabilization and testing of Claude's source code remediation (Auth/Provider state and lifecycle fixes).
