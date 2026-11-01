# Common modules — per-function audit (security · efficiency · exception handling)

> **Fix lease (2026-11-01 21:50 KST):** common Claude is the sole writer for fixing F1, F2 and F5 (user approved). Leased files:
> - `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt`;
> - `app/src/main/java/com/dasisiheung/android/MainActivity.kt` (only if F1 needs it);
> - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/{AuthViewModels,Signup,PasswordRecoveryViewModel}.kt`;
> - new or updated tests under `core-data/src/test` and `feature-auth/src/test`;
> - this file.
>
> F3, F4 and F6–F12 stay deferred until Remote auth lands.

> **Lease extension (2026-11-01 22:17 KST, rework after `common-fix-review-gpt.md`; user approved):** common Claude remains sole writer for R1, R2, R3 and F12. Leased files:
> - `core-data/.../Auth.kt`, `app/.../MainActivity.kt`;
> - `feature-auth/.../{AuthViewModels,Signup,AuthScreens}.kt` (`AuthScreens.kt` only for the role hand-off);
> - `core-ui/.../Components.kt`;
> - tests under `core-data/src/test` and `feature-auth/src/test`;
> - `feature-provider/src/test/.../NumberUnitTransformationTest.kt`.
>
> F3, F4 and F6–F11 stay untouched.

> **Lease extension 2 (2026-11-01 22:44 KST, round 3 after `common-fix-review-gpt-2.md`; user decided the S1 policy):** common Claude is sole writer for S1 and S3 (and S2 only if it falls out naturally). Leased files:
> - `core-data/.../Auth.kt`, `app/.../MainActivity.kt`;
> - `feature-auth/.../{AuthScreens,AuthViewModels}.kt` (+ at most one new small file in feature-auth or core-data);
> - `core-ui/.../Components.kt`;
> - tests under `core-data/src/test` and `feature-auth/src/test`;
> - `feature-provider/src/test/.../NumberUnitTransformationTest.kt`.
>
> F3, F4 and F6–F11 stay untouched.

- **Auditor:** common Claude. Audit only: no production code or tests were changed. This file is the only write.
- **Worktree:** `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `dldnwls07/common`, HEAD `5ba2b06`. The working tree was clean apart from the pre-existing untracked `docs/orchestration/development-2026-10-26/common-report.md`.
- **Scope:** `app/` (main and debug source sets, manifests, the debug network config), `core-data/`, `core-ui/` and `feature-auth/`. I read main sources line by line, then read tests only to judge coverage.
- **Inputs read:** `AGENTS.md`, `CLAUDE.md`, `docs/integration/android-frontend-implementation-guide.md`, `docs/orchestration/shared-skills.md`, and the test-root `graphify-out/GRAPH_REPORT.md` and `graph.json` (read only).
  - The graph was built 2026-10-29 from `d9aa32d6`. I used it only to find callers.
  - It confirms that `SessionRepository`, `OptionsRepository`/`OptionsReader`, `RemoteAuthApi`/`RemoteMemberApi`, `backendRetrofit` and `apiCall` have **no production caller**: only their own files and tests reference them.
  - `Signup.kt` had parser gaps in the graph, so I read it directly.
- **Labels:** **CONFIRMED** means I traced the path in the source at the cited line. Unless a finding says otherwise, this is a static trace, not an execution. **SUSPECTED** findings say why they could not be confirmed.

## Summary

| Severity \ Axis | Security | Efficiency | Exception handling | Total |
|---|---:|---:|---:|---:|
| High | 0 | 0 | 0 | **0** |
| Med | 0 | 0 | 1 | **1** |
| Low | 4 | 3 | 4 | **11** |
| **Total** | 4 | 3 | 5 | **12** |

There are no High findings, for two reasons:
- Auth is still a bound fake (`FakeAuthRepository`). No tokens, passwords or OTPs are persisted anywhere.
- No `Log`, `println`, `Timber` or `HttpLoggingInterceptor` calls exist in scope (`grep` returned 0 hits).

Several Low items become Med or High once the Remote auth and `SessionStore` are wired. Each finding notes this.

## Findings

### F1 — Med · Exception · CONFIRMED (static) — onboarding DataStore has no corruption handler, and `.catch` ends the role stream
- **Where:**
  - `core-data/.../Auth.kt:28` `preferencesDataStore("onboarding")` has no `corruptionHandler`.
  - `Auth.kt:34-37` `OnboardingRepository.role` has `.catch { if (it is IOException) emit(emptyPreferences()) else throw it }`.
  - `Auth.kt:38` `setRole`.
  - Consumers: `app/.../MainActivity.kt:49` (collect) and `:75` (`role = savedRole ?: UserRole.CREATOR`); `feature-auth/.../AuthViewModels.kt:36-46` `RoleViewModel.confirm`.
- **Evidence:** `catch` handles an upstream exception by cancelling the upstream. After it emits the fallback, the flow **completes**. `collectAsStateWithLifecycle` then holds `[null]` forever, so later `setRole` writes are never observed.
  - Without a `corruptionHandler`, a corrupt `onboarding.preferences_pb` makes every read throw `CorruptionException` (an `IOException`).
  - `edit {}` reads the current data first, so `setRole` throws as well.
- **Impact:**
  - (a) **Persistent corruption:** `RoleViewModel` shows "선택을 저장하지 못했어요" on every tap. The user can never pass COM-00 without clearing app data.
  - (b) **Transient read failure followed by a successful write:** the stream is already finished, so `savedRole` stays `null`. `AuthNavHost` then passes `UserRole.CREATOR` to `SignupRoute` even if the user picked 공간 제공자.
    - Signup would show 창작자 and submit `CREATOR → SignupRole.USER`.
    - The spec says an account's type cannot be changed, so this matters once Remote signup is wired.
- **Minimal fix (sketch):**
  ```kotlin
  private val Context.onboarding by preferencesDataStore(
      "onboarding",
      corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
  )
  // keep .catch only for non-corruption IOException, or replace with retryWhen { e, n -> e is IOException && n < 3 }
  ```
  Optionally, pass the confirmed role from `RoleSelectionRoute.onConfirmed(role)` into the signup route as well, so signup does not depend on the DataStore round-trip.
- **Test that would catch it:** make `OnboardingRepository` take a `DataStore<Preferences>` (constructor-injected). In a JVM test, use `PreferenceDataStoreFactory.create(produceFile = { tmp })` with garbage bytes in `tmp`. Assert that `role` emits `null`, then emits `PROVIDER` after `setRole(PROVIDER)`. There is no test of `OnboardingRepository` today.

### F2 — Low · Security · CONFIRMED — passwords and OTPs in data-class `toString()`
- **Where:**
  - `AuthViewModels.kt:202-209` `EmailLoginState(password)`;
  - `Signup.kt:88-99` `SignupState(password, confirm)`;
  - `PasswordRecoveryViewModel.kt:24-38` `RecoveryState(code, demoCode, password, confirm)`;
  - `AuthViewModels.kt:61-76` `PhoneLoginState(code)`.
- **Evidence:** generated `toString()` prints every field. No logging exists today (0 hits), so nothing leaks yet. `SessionTokens` (`Session.kt:16-18`) already shows the intended pattern of a redacted `toString`.
- **Impact:** any future `Log.d("$state")`, crash-reporter breadcrumb or test failure message would print credentials.
- **Minimal fix:** `override fun toString() = "EmailLoginState(email=$email, submitting=$submitting)"`, or wrap secrets in a value class with a redacted `toString`.
- **Test:** `assertFalse(EmailLoginState(password = "secret123").toString().contains("secret123"))`, and the same for `SignupState`.

### F3 — Low (Med once tokens are stored) · Security · CONFIRMED — no backup or data-extraction policy
- **Where:** `app/src/main/AndroidManifest.xml:4-10`. `<application>` has neither `android:allowBackup` nor `android:dataExtractionRules`/`fullBackupContent`, so the platform defaults to backup enabled.
- **Evidence:** today's on-disk app data is only the onboarding role preference (`Auth.kt:28`). The `SessionStore` KDoc (`Session.kt:10-11`) requires Keystore-backed encrypted storage. Keystore keys are not backed up, but the encrypted blobs would be. After a restore on another device they become undecryptable, or a naive implementation would restore them as-is.
- **Impact:** none now. Once `SessionStore` exists, refresh tokens can be cloud-backed up or device-transferred, which conflicts with the one-device login policy.
- **Minimal fix:** `android:allowBackup="false"`, or `dataExtractionRules` and `fullBackupContent` that exclude the session store file. Do this together with the first `SessionStore` implementation.
- **Test:** a merged-manifest check in CI (`grep allowBackup` or a lint `AllowBackup` baseline). Lint did not flag this in the current run.

### F4 — Low · Security · CONFIRMED — debug activities exported without a filter
- **Where:** `app/src/debug/AndroidManifest.xml:6-8` (`ProviderPreviewActivity`, `ServerCheckActivity`, `MapCheckActivity`, all `exported="true"`).
- **Evidence:** in debug builds, any installed app can start these with an explicit intent.
  - `ServerCheckActivity` triggers a network ping (`ServerCheckActivity.kt:49`).
  - `ProviderPreviewActivity` opens the provider fixture UI.
  - They are not in release: the debug source set only. The 2026-10-27 Sol audit recorded the same item as Info.
- **Impact:** limited to debug APKs on a device. No user data is exposed and no Intent extras are consumed.
- **Minimal fix:** make them `exported="false"` and launch them from a debug-only entry inside the app, or explicitly accept the risk while debug APKs are only side-loaded by the team. Do not distribute debug APKs.
- **Test:** a merged-manifest assertion that no exported activity other than `MainActivity` is present in release.

### F5 — Low · Exception · CONFIRMED path / SUSPECTED size threshold — unbounded text fields are written to `SavedStateHandle`
- **Where:**
  - `AuthViewModels.kt:223-227` (`onEmail` → `saved[KEY_EMAIL]`);
  - `Signup.kt:127-133` `edit()` writes `email`, `name` and `phone` on every keystroke;
  - `Signup.kt:145-147` has no length cap;
  - `Signup.kt:341` filters the phone to digits but does not cap it.
- **Evidence:** pasting a very large string stores it in the saved-state `Bundle`. A Bundle over the binder transaction limit (~1 MB, shared) throws `TransactionTooLargeException` from `onSaveInstanceState` and crashes the process (API 24+).
- **Impact:** only self-inflicted (paste), but it is a crash rather than a validation message. The exact size needed was not reproduced.
- **Minimal fix:** cap at input: `v.trim().take(254)` for email, `take(31)` for name (one over the limit so the error still shows), `take(11)` for phone, and `take(64 + 1)` for password, which stays in memory only.
- **Test:** `vm.onEmail("a".repeat(100_000)); assertTrue(handle.get<String>("email")!!.length <= 254)`.

### F6 — Low (Med when Remote auth lands) · Exception · CONFIRMED — the auth error model cannot express retryable, fatal or field errors
- **Where:**
  - `core-data/.../Auth.kt:41-44` (`AuthResult` has only `CodeSent` and `Unavailable`);
  - `AuthViewModels.kt:244-251` and `Signup.kt:156-164` (`catch (e: Exception) → GENERIC_ERROR`);
  - `AuthViewModels.kt:42` (`RoleViewModel`).
- **Evidence:** every non-cancellation failure becomes the same "잠시 후 다시 시도해 주세요" message. The guide (§5, error mapping table) requires these to be told apart:
  - 400 `fieldErrors` mapped per field;
  - 401 vs 403;
  - network/timeout (retry) vs a programming error (should not be hidden).
  
  `catch (Exception)` also hides `IllegalStateException`/`IllegalArgumentException` bugs. The guide says not to hide programming errors with `catch (Exception)`. Cancellation is correctly rethrown, and `submitting` is reset on every path (tests `loginFailureAndCancellationAllowRetry` and `networkFailureAndCancellationResetAndAllowRetry`).
- **Impact:** none with the fake. With Remote auth, a 400 "email already used" or a password-policy `fieldErrors` would show a generic retry message, and a 401 bad-credentials would read as "try later".
- **Minimal fix:** extend `AuthResult` with `Success`, `Invalid(fields: Map<String, String>)`, `Rejected(code)` and `Network`, mapped from `ApiResult` in the future Remote repository. Narrow the VM catch to `IOException`, or rely on `ApiResult`, which already converts IO to `NETWORK`.
- **Test:** a VM test with a fake returning `Invalid(mapOf("email" to "..."))` asserts that `emailError` is set and `message` is null.

### F7 — Low · Exception · CONFIRMED — `SystemRepository.ping` catches `Exception`, and `serverTime` is not validated
- **Where:** `core-data/.../System.kt:43-57`. Line 55 is `catch (e: Exception)`; line 46 checks only `success` and `status == "OK"`.
- **Evidence:**
  - The specific `IOException`, `HttpException` and `SerializationException` cases are already handled above line 55. The catch-all also turns programming errors into `UNEXPECTED_RESPONSE`.
  - Guide §4-3 says ping counts as success only if `serverTime` parses with an offset (`OffsetDateTime`). The current code accepts any string. `Ping.serverTime` is non-null, so a missing field is already a `SerializationException`.
- **Impact:** the debug diagnostic can report "정상" for a malformed time, and real bugs are masked. Debug-only consumer (`ServerCheckActivity`).
- **Minimal fix:** delete the `catch (e: Exception)` branch. Add `runCatching { OffsetDateTime.parse(data.serverTime) }.isSuccess` to the success condition (minSdk 26 has `java.time`).
- **Test:** in `SystemRepositoryTest`, use MockWebServer to return `{"success":true,"data":{"status":"OK","serverTime":"not-a-time"}}` and expect `UNEXPECTED_RESPONSE`.

### F8 — Low · Exception · CONFIRMED (static) — an error-body read failure is reported as `NETWORK` and the HTTP status is lost
- **Where:** `core-data/.../ApiContract.kt:34` (`response.errorBody()?.use { parseError(it) }`), `:53-55` (`parseError` catches only `SerializationException`) and `:47` (outer `catch (_: IOException) → Failure(NETWORK)` with no status).
- **Evidence:** `body.string()` can throw `IOException` mid-stream (connection reset or timeout while reading the error body). The outer catch then returns `Failure(NETWORK, status = null)`, even though `status` was already known.
- **Impact:** a 401 or 5xx whose body read fails becomes a network error. That bypasses session-expiry handling, which is keyed on `status == 401` in `Session.kt:47`, and the retry/fatal mapping. Not wired in production yet.
- **Minimal fix:** in `parseError`, also `catch (_: IOException) { null }`. The failure then stays `Kind.HTTP` with the status.
- **Test:** in `ApiContractTest`, have MockWebServer return 401 with `SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY` (or a throttled body plus a short timeout). Expect `Failure(HTTP, 401)`.

### F9 — Low · Security · SUSPECTED (design intent unclear; not wired) — logout's server revocation is cancellable
- **Where:** `core-data/.../Session.kt:36-41`.
- **Evidence:** local tokens are cleared under `NonCancellable` (line 37-39), but the revoke call `apiCall { auth.logout(...) }` (line 40) runs in the caller's context. If the caller's scope is cancelled (for example the screen closes right after "로그아웃"), the refresh token is never revoked on the server and stays valid until it expires (14 days per the spec).
  - The refresh path does revoke under `NonCancellable` (line 55-78).
  - Test `cancelledLogoutStillClearsGatedStore` covers local clearing only.
- **Impact:** a leaked refresh token outlives a user-initiated logout. It is SUSPECTED because whether revocation must be guaranteed is a product and backend decision, and the class has no production caller yet.
- **Minimal fix:** `return previous?.let { withContext(NonCancellable) { apiCall { auth.logout(RefreshTokenRequest(it.refreshToken)) } } }`, which is bounded by the client `callTimeout` the KDoc already requires.
- **Test:** cancel the caller while `logout` is gated, then assert the fake API's `logout` was still invoked once.

### F10 — Low · Efficiency · CONFIRMED — Kakao Map SDK ships in release and is initialised at app start
- **Where:** `app/build.gradle.kts:43` (`implementation(libs.kakao.map)`), `app/.../MainActivity.kt:36` (`DasiApp.onCreate` → `KakaoMapSdk.init`).
- **Evidence:** the only map consumer in this worktree is `app/src/debug/.../MapCheckActivity.kt`. `feature-provider` is `debugImplementation` (`app/build.gradle.kts:36`) and has no Kakao reference.
- **Impact:** release APK size (native engine libraries) and cold-start work on the main thread in `Application.onCreate` for a feature release does not use. The init is skipped only when the key is empty.
- **Minimal fix:** `debugImplementation(libs.kakao.map)`, and move `KakaoMapSdk.init` into `MapCheckActivity.onCreate` (or a debug-only `Application` subclass) until a release screen needs maps.
- **Test:** none needed. Verify with the release APK size, or `./gradlew :app:dependencies --configuration releaseRuntimeClasspath | grep kakao`.

### F11 — Low · Efficiency (redundancy) · CONFIRMED — two parallel network stacks
- **Where:**
  - Stack 1: `core-data/.../System.kt:22-33` (`ApiResponse`, `SystemApi` returning a bare body), `:60-74` (its own `Json`, `OkHttpClient`, Retrofit builder) and `:76-81` (`NetworkModule`).
  - Stack 2: `ApiContract.kt:14-51` (`Envelope`, `apiCall`) and `RemoteAccounts.kt:43-46` (`backendRetrofit` with another `Json`).
- **Evidence:** two envelope types for the same backend contract and two error-classification paths (`PingFailure` vs `ApiResult.Kind`). Only stack 1's timeouts are configured; `backendRetrofit` takes a caller-supplied client.
- **Impact:** divergent error semantics and duplicate maintenance. When auth is wired, a second `OkHttpClient` means a second connection pool. Not a runtime cost today.
- **Minimal fix:** when Remote auth is wired, express ping as `Response<Envelope<Ping>>` through `apiCall`. Provide one `OkHttpClient` and one `Retrofit` from `NetworkModule`, and delete `ApiResponse`, `PingFailure` and `systemApi()`. Do not do this before then; it would churn the debug check for no user benefit.
- **Test:** existing `SystemRepositoryTest`, ported to `ApiResult`.

### F12 — Low · Efficiency · CONFIRMED complexity / SUSPECTED impact — `NumberUnitTransformation` is quadratic on uncapped input
- **Where:** `core-ui/.../Components.kt:189-200`.
  - `commas(i)` is O(i) and is called per character in `filter` (O(n²)).
  - `transformedToOriginal` does `(0..n).last { … commas(it) … }` (O(n²)) per cursor query.
  - Callers (provider, out of scope, read only): `feature-provider/.../ProviderScreens.kt:460-461,473` apply `v.filter(Char::isDigit)` with no `take(...)`.
- **Evidence:** a pasted digit string of a few thousand characters makes every layout and cursor mapping quadratic, and the transformation runs on each recomposition of the field. Not reproduced on a device.
- **Impact:** typing jank for pathological input only. Realistic values (area, capacity, price) are under 10 digits.
- **Minimal fix:** cap the input at the call site (`take(9)` or `take(12)`; provider-owned), or compute comma positions once with `(n - i) % 3 == 0` (an O(1) test per index) inside `filter`.
- **Test:** extend provider's `NumberUnitTransformationTest` with `"9".repeat(5_000)` and assert completion within a time budget, plus round-trip offset mapping for all offsets.

## Checked and fine

| Area | What was checked | Result |
|---|---|---|
| `apiCall` (`ApiContract.kt:30-51`) | IO dispatcher, `CancellationException` rethrown, non-2xx vs `success` flag, null body → PROTOCOL, `success=true`+error → PROTOCOL, HTML error body → `SerializationException` → `HTTP` | Fine apart from F8. Covered by `ApiContractTest` (errors/empty bodies, cancellation) |
| `PageQuery` (`ApiContract.kt:59-61`) | bounds at construction | Fine (`pageUsesLongAndBounds`) |
| `SessionRepository` (`Session.kt:23-89`) | single-flight refresh (`refreshMutex`), generation fencing against logout/login races, noncancellable commit, rotated-token revoke on late refresh, 401/403/PROTOCOL clear vs 5xx/NETWORK retain, the `refreshed as Success` cast (safe after the `Failure` return), `requireNotNull` (guarded by the normalisation at :57) | Fine apart from F9. 11 `SessionTest` cases cover the races and cancellation |
| `SessionTokens.toString` | redaction | Fine |
| `OptionsRepository.get` (`Options.kt:25-40`) | mutex single-flight, TTL, clock-rollback guard, null data not cached, cancellation | Fine (5 `OptionsTest` cases). It holds the mutex across the network call by design; requires a client with `callTimeout`, as `Session.kt:20-22` already states |
| `RemoteAccounts` DTOs (`RemoteAccounts.kt:16-46`) | no logging; `UpdateProfileRequest.init` invariants; `Authorization` header passed explicitly (no global interceptor that could leak to ping) | Fine; no production caller |
| Release base URL (`core-data/build.gradle.kts:12-19,26-31`) | HTTPS only, no userinfo/query/fragment, trailing `/`, no quote/control injection into `BuildConfig` | Fine |
| Debug cleartext (`app/src/debug/res/xml/network_security_config.xml`) | base denies cleartext; only `10.0.2.2` without subdomains | Fine; release has no override |
| Kakao key (`app/build.gradle.kts:20-27`) | reads only the `KAKAO_NATIVE_APP_KEY` line; format-validated; not echoed | Fine. I did not open `.env` |
| `UserRole.toSignupRole` / `FakeAuthRepository` / `AuthModule` | mapping only at the boundary; the fake never reports success | Fine (`AuthValidationTest`) |
| `AuthValidation` (`Auth.kt:72-98`) | regexes are anchored and linear (no catastrophic backtracking: single lookaheads, no nested quantifiers); `formatPhone` safe for any length | Fine |
| `RoleViewModel.confirm` | double-tap guard, `finally` resets `inFlight`, cancellation rethrown | Fine (3 tests) |
| `EmailLoginViewModel` | email trimmed, password never saved to `SavedStateHandle`, double submit blocked, edits frozen while submitting, cancellation resets `submitting` | Fine apart from F2/F5/F6 (4 tests) |
| `SignupViewModel` | restore never yields Done, passwords never saved, cleared on back/Done, legacy OTP keys removed, submit guards (`termsOk`, `canSubmit`, step) | Fine apart from F2/F5/F6 (7 tests) |
| `SignupRoute`, `TermsStep`, `AccountStep`, `DoneStep`, `SignupScaffold`, `Hint`, `Note`, `Checkbox`, `SummaryRow`, `Icon` | lifecycle-aware collection, `BackHandler` consumes during submit, `rememberSaveable` for `emailLeft`, no work in composition beyond cheap regex getters | Fine. Getter regexes run a few times per keystroke, which is negligible |
| `RoleSelectionRoute`/`Screen`, `RoleOption`, `EmailLoginRoute`/`Screen`, `AuthScaffold`, `Headline`, `LoginBottom`, `SignupLink`, `PhoneHyphens` | `LaunchedEffect(confirmed)` navigation (the stale `onConfirmed` capture is harmless: the `NavController` is remembered and stable); `PhoneHyphens` mapping is O(n) and tested | Fine |
| `MainActivity`, `AuthNavHost` | opaque host, `remember`ed flow, `collectAsStateWithLifecycle`, `launchSingleTop`/`popUpTo` against duplicate destinations, start destination fixed at first composition | Fine apart from F1's consumer side |
| `DasiTheme`, `DsColors`, `DsType`, `DsRadius` | color scheme rebuilt only when `DasiTheme` recomposes (theme flip or the single role-load emission) | Fine |
| `DsAppIcon`, `DsPrimaryButton`, `DsSegmented`, `DsTextField`, `DsOutlineButton`, `DsFakeDataBanner`, `ProviderBottomNavigation`/`ProviderNavItem` | click disabled while loading (no double submit from UI), `interactionSource` remembered, no allocations of note | Fine (`ProviderNavItemTest` 2) |
| `ServerCheckActivity` (debug) | button disabled while loading; failure text is the `PingFailure` reason name only | Fine apart from F4/F7 |
| `MapCheckActivity` (debug) | map lifecycle resume/pause/finish; generic error text | Fine apart from F4/F10 |
| `ProviderPreviewActivity` (debug) | fixture only; labelled as not a login | Fine apart from F4 |
| Deferred OTP code: `PhoneLoginViewModel`, `PasswordRecoveryViewModel`, `OtpBootSession`, `OtpCountdown` | `SecurityException` caught for `BOOT_COUNT`; boot-scoped deadline restore; never saves the code; `finally` resets `busy`; demo code randomised per request | Fine as deferred, unrouted code (user decision 2026-10-28). Notes: they remain `@HiltViewModel`-registered, `OtpCountdown.now` is a global mutable test hook, and the states hold codes (see F2). Revisit when OTP is built |

## Not reached / limits
- **Out of scope:** `feature-provider/`. Read only to confirm callers for F10 and F12.
- **Reached at signature level only today:**
  - `PasswordRecovery.kt` composables (`PasswordRecoveryRoute`/`Screen` bodies, 120 lines, deferred and unrouted);
  - the `PhoneLoginScreen` body (it was reviewed line by line on 2026-10-28 and is unchanged since `2e1adc9`);
  - all `@Preview` functions.
- **Not audited as functions:** Gradle scripts other than the base-URL and Kakao-key blocks, the CI workflow (`f56a013`/`e5951db`), launcher icon resources, and Kakao SDK internals.
- **Not verified at runtime:** none of the findings were reproduced on a device or emulator. I used no ADB. F1, F5 and F12 are static traces of library semantics (DataStore `catch` and corruption, the Binder transaction limit, the complexity of the code).
- **Lint coverage:** `:app:lintDebug` ran. Whether library-module sources were included (`checkDependencies`) was not confirmed. Lint did not flag F3.

## Checks run (common worktree only; all caches under `.cache`)
1. `… ./gradlew --offline --no-daemon --project-cache-dir .cache/project-gradle -I .cache/common-init.gradle :core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :core-ui:testDebugUnitTest :app:lintDebug` (env `GRADLE_USER_HOME`, `ANDROID_USER_HOME`, `TMPDIR` and `XDG_CACHE_HOME` all under `.cache`, Android Studio JBR). BUILD SUCCESSFUL. The tests were UP-TO-DATE, and `lintDebug` executed: **0 errors, 5 warnings**:
   - `IconLauncherShape` ×2;
   - `ObsoleteSdkInt` (`mipmap-anydpi-v26`);
   - `SetTextI18n` (`MapCheckActivity.kt:25`);
   - `OldTargetApi` (`app/build.gradle.kts:17`).
   
   None is a security, efficiency or exception issue. Log: `.cache/function-audit-2026-11-01.log`; report: `.cache/build/app/reports/lint-results-debug.txt`.
2. The same command with `--rerun` on the three test tasks forced fresh execution (JUnit XML at 2026-11-01T12:37Z). BUILD SUCCESSFUL. Log: `.cache/function-audit-tests-2026-11-01.log`.
   - core-data: 29 tests, 0 failed, 0 errors, 1 skipped (opt-in `liveLocalBackend`).
   - feature-auth: 16 tests, 0 failed.
   - core-ui: 2 tests, 0 failed.
3. `grep` for `Log.`, `println`, `Timber` and `HttpLoggingInterceptor` in scope: 0 hits.
4. Graph caller lookups from the test-root `graph.json` (read only, in-memory Python), plus a direct `grep` of this worktree for each flagged symbol.

No code or test changes, no commit, push or PR, no device, no extra agents.

## Fix result (F1, F2, F5 — 2026-11-01 22:00 KST)

Only F1, F2 and F5 were fixed. F3, F4 and F6–F12 are untouched (deferred). Everything is uncommitted. Only the leased files were changed; `MainActivity.kt` did not need a change.

### Changes
- **F1:** `core-data/.../Auth.kt`
  - The onboarding DataStore now has `corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }` (shared as the internal `onboardingCorruptionHandler`).
  - `.catch` was replaced by `.retryWhen`: on an `IOException` it emits empty preferences (role `null`), waits 1 s and re-subscribes, so the role stream no longer completes. A `ponytail:` comment notes the uncapped fixed retry.
  - `OnboardingRepository` takes a `DataStore<Preferences>`, and its `@Inject` secondary constructor supplies `context.onboarding`. This is the test seam; Hilt wiring is unchanged.
- **F2:** `toString()` overrides that print no secrets:
  - `EmailLoginState` (`AuthViewModels.kt`) prints only `submitting`.
  - `PhoneLoginState` (`AuthViewModels.kt`) prints only `sending` and `submitting`.
  - `SignupState` (`Signup.kt`) prints only `step` and `submitting`.
  - `RecoveryState` (`PasswordRecoveryViewModel.kt`) prints only `step` and `busy`.
  - Email, name and phone are omitted too.
- **F5:** input caps applied at the ViewModel entry points:
  - Login email `trim().take(254)`; login password `take(65)`.
  - Signup email `trim().take(254)`; name `take(31)`; phone `filter(Char::isDigit).take(11)`; password and confirm `take(65)`.
  - Recovery password and confirm `take(65)`. Recovery phone and code were already capped.
  - Name and password keep max+1 so the "30자 이내" error and the "8~64자" ✗ hint still show.
  - Email is capped at the maximum (254), as the assignment required.
  - Signup phone is now digits-only in the ViewModel (the UI already filtered digits). A restored phone is therefore `0111234567` rather than `011-123-4567`.

### Tests
- **New `core-data/src/test/.../OnboardingRepositoryTest.kt`:**
  - `corruptFileReadsAsNoRoleThenSavedRoleArrives`: a real `PreferenceDataStoreFactory` file containing garbage bytes, using the production handler. Role emits `null`, then `PROVIDER` after `setRole(PROVIDER)`. The temp file is created in the worktree's `.cache/tmp` and deleted afterwards.
  - `transientReadErrorDoesNotEndTheRoleStream`: a fake store whose first read throws `IOException`. Role emits `null`, and a later `setRole` is still observed.
- **New `feature-auth/src/test/.../InputSafetyTest.kt`:**
  - `stateToStringNeverContainsSecrets`;
  - `loginCapsEmailAndPasswordSoSavedStateStaysBounded`;
  - `signupCapsKeepOneOverLimitSoValidationErrorsStillShow`;
  - `signupPhoneKeepsDigitsOnlyAndStillValidates`;
  - `recoveryPasswordIsCapped`.
- **Updated existing tests:**
  - `SignupViewModelTest.restoreRetainsOnlyNonsecretFieldsAndNeverCompletesSignup` now expects the digits-only phone `"0111234567"`.
  - `AuthViewModelsTest.loginSubmitsOnceTrimsEmailAndKeepsPasswordVerbatim`: its test password went from 105 to 55 chars. It still has leading spaces, so it still proves passwords are not trimmed, and it now fits the 65-char cap.
- **Red → green:**
  - **Red:** the 7 new tests failed for the intended reasons:
    - `CorruptionException`;
    - `expected PROVIDER but was null`;
    - the secret was found in `toString`;
    - `254 vs 100000`;
    - `01012345678 vs 010-1234-5678`;
    - `65 vs 100000`.
    
    Log: `.cache/fix-red-2026-11-01.log`.
  - **Green:** after the fix, the first green run caught the existing login test above, which used an over-cap password. After updating it, everything passed.

### Commands and results (common worktree; caches under `.cache`)
- **Base:** `GRADLE_USER_HOME=$PWD/.cache/gradle ANDROID_USER_HOME=$PWD/.cache/android TMPDIR=$PWD/.cache/tmp XDG_CACHE_HOME=$PWD/.cache/xdg JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --continue --project-cache-dir $PWD/.cache/project-gradle -I $PWD/.cache/common-init.gradle …`
- **Red:** `:core-data:testDebugUnitTest :feature-auth:testDebugUnitTest` gave BUILD FAILED, as expected:
  - core-data: 31 tests, 2 failed, 1 skipped;
  - feature-auth: 21 tests, 5 failed.
- **Final:** `:core-data:testDebugUnitTest --rerun :feature-auth:testDebugUnitTest --rerun :core-ui:testDebugUnitTest --rerun :app:assembleDebug :app:lintDebug` gave **BUILD SUCCESSFUL** (JUnit XML 2026-11-01T12:58Z):

  | Module | Tests | Failed | Skipped | Includes |
  |---|---:|---:|---:|---|
  | core-data | 31 | 0 | 1 (opt-in `liveLocalBackend`) | `OnboardingRepositoryTest` 2/2 |
  | feature-auth | 21 | 0 | 0 | `InputSafetyTest` 5/5 |
  | core-ui | 2 | 0 | 0 | |

  - `:app:lintDebug` ran: **0 errors, 5 warnings**, the same set as the audit (`IconLauncherShape` ×2, `ObsoleteSdkInt`, `OldTargetApi`, `SetTextI18n`).
  - `:app:assembleDebug` compiled in the first green run, including the Hilt/KSP processing of the new secondary `@Inject` constructor. It was UP-TO-DATE in the final run because no main source changed after that.
  - Log: `.cache/fix-green-2026-11-01.log`.
- `git diff --check`: clean.

### Boundary note
- The first red run's `File.createTempFile` wrote a 7-byte temp file to the macOS per-user temp directory (`/var/folders/…/T/`), because the JVM ignores `TMPDIR` on macOS. It was removed by `deleteOnExit`; a check found 0 leftover `onboarding*.preferences_pb` files there.
- The test now creates its file under the worktree's `.cache/tmp` and deletes it, with 0 left after the final run.
- Gradle's own test-worker temp usage was not audited.

### Not verified
- No device, emulator, UI or screenshot check, and no ADB.
- The real Android DataStore file path (`files/datastore/onboarding.preferences_pb`) was not corrupted on a device. Coverage is the JVM factory with the same handler, plus the fake-store retry test.
- The 1 s retry loop under a persistent non-corruption `IOException` was not exercised on a device.
- How the cut-off typing feels in the text fields (characters past a cap are silently dropped) was not checked in the UI.

### git diff --stat (tracked files)
     .../java/com/dasisiheung/android/core/data/Auth.kt | 23 +++++++++++++++-------
     .../android/feature/auth/AuthViewModels.kt         | 11 ++++++++---
     .../feature/auth/PasswordRecoveryViewModel.kt      |  5 +++--
     .../com/dasisiheung/android/feature/auth/Signup.kt | 12 ++++++-----
     .../android/feature/auth/AuthViewModelsTest.kt     |  2 +-
     .../android/feature/auth/SignupViewModelTest.kt    |  2 +-
     6 files changed, 36 insertions(+), 19 deletions(-)
- New untracked files: `core-data/src/test/.../OnboardingRepositoryTest.kt` (71 lines), `feature-auth/src/test/.../InputSafetyTest.kt` (84 lines), and this report.

## Fix result 2 (rework after `common-fix-review-gpt.md` — 2026-11-01 22:27 KST)

The review accepted F2. R1, R2, R3 and F12 are fixed below. F3, F4 and F6–F11 are untouched, the earlier F1, F2 and F5 work is kept, and everything is uncommitted.

### R1 (F1 rejected): read error ≠ "no role"; signup never defaults to CREATOR
- **Changes:**
  - `Auth.kt` `OnboardingRepository.role`: on an `IOException` it **emits nothing**. It keeps the last known role, waits 1 s and re-reads. `null` now only ever means a successful read with no saved role.
  - `MainActivity` stays on its opaque loading frame until the first successful read. A `ponytail:` comment notes the uncapped fixed retry.
  - `AuthScreens.kt` adds `fun signupRole(confirmed, saved) = confirmed ?: saved`. The COM-00 role confirmed this session wins over a stored role that may lag behind; `null` means unknown.
  - `MainActivity.AuthNavHost` stores the role from `RoleSelectionRoute.onConfirmed(role)` in `rememberSaveable`, so it survives process death, and hands `signupRole(confirmed, savedRole)` to signup.
  - The `savedRole ?: UserRole.CREATOR` default is gone. If the role is unknown, the signup destination navigates back to COM-00 instead of rendering.
- **Tests:**
  - `OnboardingRepositoryTest`:
    - `providerSavedDuringRetryDelayIsNeverReportedAsNoRole` (new): PROVIDER is saved 100 ms into the first 1 s retry delay. Nothing is emitted before a successful read, then `[PROVIDER]`.
    - `readFailureAfterProviderKeepsProvider` (new): PROVIDER is observed, then a read fails. The collector still holds `[PROVIDER]` and no `null` follows.
    - `transientReadErrorDoesNotEndTheRoleStream` (changed): it used to assert that a read error emits `null`, which is the behaviour the review rejected. It now asserts **no** emission on the error and that a later save is observed.
  - `SignupViewModelTest`:
    - `signupGetsTheConfirmedRoleWithoutASuccessfulRead` (new): `RoleViewModel.confirm(PROVIDER)`, then `signupRole(confirmed, saved = null)`, then `SignupViewModel.submit`. The repository receives `PROVIDER`.
    - `unknownRoleIsNeverDefaultedToCreator` (new).
  - Both feature-auth tests use the real ViewModels. MainActivity's wiring itself has no test, because the app module has no test source set or test dependencies, and Gradle files are outside the lease.
- **Red** (`.cache/fix2-red-2026-11-01.log`):
  - The 3 repository tests failed: `expected [] but was [null]`, and `[PROVIDER] vs [PROVIDER, null]`.
  - `signupGetsTheConfirmedRoleWithoutASuccessfulRead` failed: `expected PROVIDER but was CREATOR`.
  - `unknownRoleIsNeverDefaultedToCreator` failed: `expected null but was CREATOR`.
  - Red was measured with `signupRole` first extracted as-is from the host (`saved ?: CREATOR`), then changed.
- **Green:** all pass (see the commands below).

### R2 (F5 rejected): login password is verbatim again
- **Change:** `AuthViewModels.kt` `EmailLoginViewModel.onPassword` no longer applies `take(65)`. The comment states the password is never saved and is submitted verbatim. These caps are kept:
  - login email: `trim().take(254)`;
  - signup email, name and phone;
  - the signup and recovery 65-character password sentinels.
- **Tests:**
  - `AuthViewModelsTest.loginSubmitsOnceTrimsEmailAndKeepsPasswordVerbatim` is **restored to the original** 105-character password. `git diff HEAD` on the file now shows 0 deleted lines and only additions.
  - `AuthViewModelsTest.loginSubmitsPasswordVerbatimAtAndAboveTheSignupLimit` (new) asserts that the repository receives exactly the input at lengths 64, 65, 66, 105 and 10,000.
  - `InputSafetyTest.loginCapsEmailAndPasswordSoSavedStateStaysBounded` was renamed to `loginCapsEmailSoSavedStateStaysBounded`, and its password-length assertion was removed. Reason: that assertion encoded the login cap the review rejected. Verbatim submission is now asserted by the two tests above.
- **Red:** `loginSubmitsPasswordVerbatimAtAndAboveTheSignupLimit` failed at `length 66` (truncated). The restored original test failed because the 105-character password was truncated to 65.
- **Green:** both pass.

### R3: production corruption-handler wiring is now under test
- **Change:** the `Context.onboarding` delegate and the separate handler constant were replaced by one `internal fun onboardingStore(scope, file)`. It is `PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }, …)` with the delegate's default scope (`Dispatchers.IO + SupervisorJob()`).
  - Production calls it from the `@Inject` constructor with `context.preferencesDataStoreFile("onboarding")`, the same file the delegate used.
  - Single instance: only the `@Singleton` `OnboardingRepository` constructs it.
- **Test:** `corruptFileReadsAsNoRoleThenSavedRoleArrives` now calls `onboardingStore(scope) { file }`, the production construction. Its temp file is under the worktree's `.cache/tmp` and deleted afterwards (0 left).
- **Mutation evidence** (`.cache/fix2-r3-mutation-2026-11-01.log`): I temporarily replaced the handler with `null` in `onboardingStore`. `corruptFileReadsAsNoRoleThenSavedRoleArrives` FAILED (4 tests, 1 failed). The file was restored from a backup, core-data was rerun green, and the backup was deleted.

### F12 (= provider R-1): `NumberUnitTransformation` is now linear
- **Change** (`core-ui/.../Components.kt`):
  - `commas(i)` is a closed-form count: `first = n % 3` (3 when 0), then `(min(i, n-1) - first) / 3 + 1` when `m >= first`.
  - The body places commas with `(n - i) % 3 == 0` in one pass. That makes `filter` O(n) and `originalToTransformed` O(1).
  - `transformedToOriginal` is a binary search for the largest index whose transformed position is ≤ offset: O(log n), with exactly the same result as `(0..n).last { … }`.
  - Output text is unchanged.
- **Tests** (`feature-provider/src/test/.../NumberUnitTransformationTest.kt`, extended; the existing two tests are unchanged):
  - `matchesTheReferenceForEveryLengthAndOffset` compares against an exact copy of the old algorithm for lengths 0–13, grouped and ungrouped, with and without a unit. It checks the text, every original offset and every transformed offset.
  - `cursorBoundariesAroundCommas` covers `"1234567"` with `"1,234,567원"`. Original→transformed is `[0,2,3,4,6,7,8,9]`; transformed→original is `[0,0,1,2,3,3,4,5,6,7,7]`, so a comma maps back to its left digit and the unit maps to the end.
  - `largeInputStaysWithinBudget`: 30,000 digits, then filter, a round trip at 5 offsets and the end mapping must finish in under 500 ms.
- **Red:** `largeInputStaysWithinBudget` FAILED, `took 2440 ms`. The reference test passed on the old code, as an oracle should.
- **Green:** all pass. The budget is a wall-clock check (500 ms against ~2.4 s before), not a counted operation budget. A very slow CI machine could make it flaky.

### Commands and results (common worktree; all caches under `.cache`)
- **Base:** `GRADLE_USER_HOME=$PWD/.cache/gradle ANDROID_USER_HOME=$PWD/.cache/android TMPDIR=$PWD/.cache/tmp XDG_CACHE_HOME=$PWD/.cache/xdg JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --continue --project-cache-dir $PWD/.cache/project-gradle -I $PWD/.cache/common-init.gradle …`
- **Red:** `:core-data:testDebugUnitTest --rerun :feature-auth:testDebugUnitTest --rerun :feature-provider:testDebugUnitTest --rerun` gave BUILD FAILED, as expected:
  - core-data: 33 tests, 3 failed, 1 skipped;
  - feature-auth: 24 tests, 4 failed;
  - feature-provider: 23 tests, 1 failed.
- **Green:** `… :core-data:testDebugUnitTest --rerun :feature-auth:testDebugUnitTest --rerun :feature-provider:testDebugUnitTest --rerun :core-ui:testDebugUnitTest --rerun :app:assembleDebug :app:lintDebug` gave **BUILD SUCCESSFUL** (JUnit XML 2026-11-01T13:24Z; `.cache/fix2-green-2026-11-01.log`):

  | Module | Tests | Failed | Skipped |
  |---|---:|---:|---:|
  | core-data | 33 | 0 | 1 (opt-in `liveLocalBackend`) |
  | feature-auth | 24 | 0 | 0 |
  | feature-provider | 23 | 0 | 0 |
  | core-ui | 2 | 0 | 0 |

  - `:app:compileDebugKotlin` and `:app:assembleDebug` ran.
  - `:app:lintDebug`: **0 errors, 5 warnings**, the same set as before.
- **R3 mutation:** `… :core-data:testDebugUnitTest --rerun --tests '*OnboardingRepositoryTest'` with the handler set to `null` gave BUILD FAILED (1 of 4 failed). After restoring, `… :core-data:testDebugUnitTest --rerun :app:assembleDebug` gave BUILD SUCCESSFUL, core-data 33 tests with 0 failed and 1 skipped (2026-11-01T13:26Z).
- `git diff --check`: clean.

### Not verified
- No device, emulator, UI or ADB.
- The MainActivity role hand-off (the `rememberSaveable` confirmed role and the null guard on the signup destination) is checked only by compilation and by the feature-auth tests of `signupRole` and the ViewModels. There is no Compose or navigation test, because the app has no test source set.
- Behaviour on a real device with a persistent read failure was not observed. By design it stays on the loading frame, retrying every 1 s.
- The 500 ms budget depends on the machine.
- The review's note on legacy saved-state migration (old hyphenated or oversized values restored without re-capping) was not part of this rework and is unchanged.

### git diff --stat (tracked files; includes the earlier F1/F2/F5 changes)
     .../java/com/dasisiheung/android/MainActivity.kt   | 14 +++++++-
     .../java/com/dasisiheung/android/core/data/Auth.kt | 31 ++++++++++++-----
     .../com/dasisiheung/android/core/ui/Components.kt  | 22 +++++++++---
     .../android/feature/auth/AuthScreens.kt            |  4 +++
     .../android/feature/auth/AuthViewModels.kt         |  9 +++--
     .../feature/auth/PasswordRecoveryViewModel.kt      |  5 +--
     .../com/dasisiheung/android/feature/auth/Signup.kt | 12 ++++---
     .../android/feature/auth/AuthViewModelsTest.kt     |  9 +++++
     .../android/feature/auth/SignupViewModelTest.kt    | 19 +++++++++-
     .../provider/NumberUnitTransformationTest.kt       | 40 ++++++++++++++++++++++
     10 files changed, 142 insertions(+), 23 deletions(-)
- New untracked files (both from the first fix round, since extended): `core-data/src/test/.../OnboardingRepositoryTest.kt` and `feature-auth/src/test/.../InputSafetyTest.kt`.

## Fix result 3 (round 3 after `common-fix-review-gpt-2.md` — 2026-11-01 22:50 KST)

S1 and S3 are fixed below. S2 had no natural fit and is unchanged. F3, F4 and F6–F11 are untouched. Every earlier uncommitted fix is kept, and everything remains uncommitted.

### S1 (blocks F1): a persistent first-read failure no longer leaves a blank screen
- **Changes:**
  - `feature-auth/.../AuthViewModels.kt` adds `sealed interface StartupRole { Loading, Unavailable, Known(role) }`.
  - It also adds `class StartupRoleState(role, timeoutMs = 3_000)`, a small ViewModel-free holder. Its `events` flow emits `Known(role)` for every successful read, and `Unavailable` if no read succeeded within 3 s.
  - The holder remembers whether a role was ever known, so re-collecting the same holder after a lifecycle restart never times out.
  - `Unavailable` is strictly separate from `Known(null)`, a successful read with nothing saved. The repository still emits nothing on `IOException`. No empty or default role is created, and there is no CREATOR anywhere.
  - `feature-auth/.../AuthScreens.kt` adds `StartupErrorScreen(onRetry)`, built from the existing scaffold, headline and primary button: "저장된 정보를 불러오지 못했어요" / "잠시 후 다시 시도해 주세요" and **다시 시도**.
  - `app/.../MainActivity.kt`:
    - `var attempt` plus `remember(attempt) { StartupRoleState(onboarding.role) }.events.collectAsStateWithLifecycle(Loading)`;
    - `Loading` shows the opaque frame, `Unavailable` shows `StartupErrorScreen` (retry runs `attempt++`, which builds a fresh holder and re-subscribes the read), and `Known` shows `AuthNavHost(role)`.
    - The auth graph is therefore built only after a successful read. Signup still also requires `signupRole(confirmed, saved) != null` (round 2).
- **Every other path into this state, checked:**

  | Path | Behaviour |
  |---|---|
  | First launch, read OK | `Known(role)` (null goes to COM-00) |
  | Read failing | Loading, then Unavailable at 3 s |
  | Later success while the error shows | `Known` replaces it and the graph builds |
  | Retry | New holder, re-subscribes, Loading again for up to 3 s |
  | Lifecycle stop/start | Same holder re-collected. Once known, no timeout; the state keeps the last `Known` |
  | Activity recreation or process death | New holder, same as a fresh start. `AuthNavHost`'s `rememberSaveable` confirmed role and NavController state are consumed when the graph is composed |
  | Re-selecting the role from signup (`onChangeRole`) | Unchanged, inside the graph |
  | A failed role write on COM-00 | Unchanged; `RoleViewModel` shows its error |
- **Tests** (new `feature-auth/src/test/.../StartupRoleStateTest.kt`, virtual clock, no device):
  - `loadingForThreeSecondsThenVisibleError`: nothing at 2,999 ms, `[Unavailable]` at 3,001 ms.
  - `laterSuccessfulReadResumesAfterTheError`: `[Unavailable, Known(PROVIDER)]`.
  - `successfulEmptyReadIsKnownNullNeverUnavailableOrCreator`: only `[Known(null)]`.
  - `onceKnownARestartedCollectionNeverTimesOut`: the restarted collection emits nothing for 10 s.
  - `retryResubscribesTheRead`: a second holder subscribes again and gets `Known(PROVIDER)`.
- **Red** (`.cache/fix3-red-2026-11-01.log`): the holder was first extracted as-is from the host (`role.map { Known(it) }`, no timeout). 3 tests then failed:
  - `loadingForThreeSecondsThenVisibleError`: `expected [Unavailable] but was []`;
  - `laterSuccessfulReadResumesAfterTheError`: `expected [Unavailable, Known(PROVIDER)] but was [Known(PROVIDER)]`;
  - `retryResubscribesTheRead`: `expected [Unavailable] but was []`.
  
  The empty-read and restart tests passed on the stub too, as intended regression guards.
- **Green:** all 5 pass.
- **What stays manual:** the app module has no test source set and Gradle files are outside the lease. So the `MainActivity` `when` rendering, the retry button wiring and saved-state consumption after a delayed graph are verified only by compilation and code reading. On a device, check:
  - a forced read failure: blank for about 3 s, then the error screen;
  - tap 다시 시도: loading, then error or the role screen;
  - background and foreground after the role is known: no error screen.

### S3: `NumberUnitTransformation` budget is now deterministic
- **Change** (`core-ui/.../Components.kt`): a new optional constructor parameter `step: () -> Unit = {}`, a no-op counting seam. Existing callers are unchanged (`ProviderScreens.kt:460-461,473` pass unit and grouped only). It is called once per digit appended, per `commas()` evaluation and per binary-search iteration. The algorithm and output are unchanged from round 2.
- **Test** (`NumberUnitTransformationTest.largeInputStaysWithinBudget`, same name):
  - The 500 ms wall-clock assertion is replaced by a step count. 30,000 digits must cost ≤ 3 × 30,000 steps, and 30,000 digits must cost ≤ 12× the 3,000-digit run (linear), not about 100× (quadratic).
  - Its correctness assertions are kept. The length is written as `n + (n-1)/3 + 1`, which is identical to the old `30_000 + 9_999 + 1` at n = 30,000, and it asserts it for both runs. The 5 round trips and the end-of-unit mapping are kept.
  - `matchesTheReferenceForEveryLengthAndOffset` and `cursorBoundariesAroundCommas` are unchanged.
- **Red:** I temporarily restored the pre-F12 algorithm with the same seam. `largeInputStaysWithinBudget` FAILED: `30,000 digits took 3600315000 steps`.
- **Green:** after restoring the linear code (from a backup in `.cache/tmp`, then deleted) and adding the seam calls, it passes.

### S2
Not addressed. The extraction does not naturally cover `MainActivity`'s `confirmed`/`rememberSaveable` hand-off, and the app module has no tests. It remains a nonblocking manual item.

### Commands and results (common worktree; all caches under `.cache`)
- **Base:** `GRADLE_USER_HOME=$PWD/.cache/gradle ANDROID_USER_HOME=$PWD/.cache/android TMPDIR=$PWD/.cache/tmp XDG_CACHE_HOME=$PWD/.cache/xdg JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --continue --project-cache-dir $PWD/.cache/project-gradle -I $PWD/.cache/common-init.gradle …`
- **Red:** `:feature-auth:testDebugUnitTest --rerun :feature-provider:testDebugUnitTest --rerun` gave BUILD FAILED, as expected:
  - feature-auth: 29 tests, 3 failed;
  - feature-provider: 23 tests, 1 failed.
- **Green:** `:core-data:testDebugUnitTest --rerun :feature-auth:testDebugUnitTest --rerun :feature-provider:testDebugUnitTest --rerun :core-ui:testDebugUnitTest --rerun :app:assembleDebug :app:lintDebug` gave **BUILD SUCCESSFUL** (JUnit XML 2026-11-01T13:49Z; `.cache/fix3-green-2026-11-01.log`):

  | Module | Tests | Failed | Skipped |
  |---|---:|---:|---:|
  | core-data | 33 | 0 | 1 (opt-in `liveLocalBackend`) |
  | feature-auth | 29 | 0 | 0 |
  | feature-provider | 23 | 0 | 0 |
  | core-ui | 2 | 0 | 0 |

  - `:app:compileDebugKotlin` and `:app:assembleDebug` ran.
  - `:app:lintDebug`: **0 errors, 5 warnings**, the same set.
- **Existing tests against HEAD:** `AuthViewModelsTest` has 0 removed lines, and `NumberUnitTransformationTest` has 0 removed lines. `SignupViewModelTest` has 1 removed line: round 1's documented phone-format expectation (`011-123-4567` → `0111234567`). No other test was weakened, renamed away or shortened in this round.
- `git diff --check`: clean.

### Not verified
- No device, emulator, UI or ADB. The S1 screens and timings, retry, lifecycle restart and process death were not exercised on a device; the holder logic is JVM-tested only.
- The `known` flag in `StartupRoleState` is per holder and in memory. After process death a new holder starts unknown, which is intended: it shows the error again only if reads keep failing.
- `StartupErrorScreen` copy and layout were not checked against Figma (no frame was given for this state).

### git diff --stat (tracked files; includes rounds 1–3)
     .../java/com/dasisiheung/android/MainActivity.kt   | 33 +++++++++++++---
     .../java/com/dasisiheung/android/core/data/Auth.kt | 31 +++++++++++----
     .../com/dasisiheung/android/core/ui/Components.kt  | 28 +++++++++++---
     .../android/feature/auth/AuthScreens.kt            | 12 ++++++
     .../android/feature/auth/AuthViewModels.kt         | 35 ++++++++++++++++-
     .../feature/auth/PasswordRecoveryViewModel.kt      |  5 ++-
     .../com/dasisiheung/android/feature/auth/Signup.kt | 12 +++---
     .../android/feature/auth/AuthViewModelsTest.kt     |  9 +++++
     .../android/feature/auth/SignupViewModelTest.kt    | 19 +++++++++-
     .../provider/NumberUnitTransformationTest.kt       | 44 ++++++++++++++++++++++
     10 files changed, 199 insertions(+), 29 deletions(-)
- New untracked test files: `core-data/src/test/.../OnboardingRepositoryTest.kt`, `feature-auth/src/test/.../InputSafetyTest.kt` and `feature-auth/src/test/.../StartupRoleStateTest.kt` (new this round).

## Fix result 4 (T1 from `common-fix-review-gpt-3.md` — 2026-11-01 23:23 KST)

T1 is fixed below; nothing else changed. Everything is uncommitted and all earlier fixes are kept. Lease: `feature-auth/.../AuthViewModels.kt` and `StartupRoleStateTest.kt`. `MainActivity.kt` was not changed.

### Change
`StartupRoleState` (`AuthViewModels.kt`) replaces the `known` Boolean with two values:
- `last: Known?`: the last successful read. It is set in the producer, so it is remembered even if its delivery is cancelled.
- `delivered: Known?`: set by `.onEach` in the collector's own coroutine, immediately before the value reaches the host. There is no suspension point between them, so this marks what the host actually received.

On each collection:
- `last` is replayed first when `last != delivered`, meaning the host never got it.
- The 3 s timer is armed only while `last == null`, that is, while nothing has been read.
- After a successful read the timer is never armed again. Any undelivered value is replayed instead, so the host can no longer stay on Loading without either a value or a timeout.

`Known(null)` is replayed as `Known(null)` and stays distinct from `Loading` and `Unavailable`. No empty role or CREATOR is created. I deliberately avoided just moving the Boolean after `send`, per the review: a buffered send can complete before the host consumes it.

### Sibling paths (`MainActivity.kt:56-69`, the only user of the holder)

| Path | Holder used | Result |
|---|---|---|
| Recomposition | same holder (`remember(attempt)`) | no new collection |
| Lifecycle restart | same holder re-collected | replay if the host never received the value, otherwise nothing and no timeout (existing test unchanged) |
| Retry (`attempt++`) | new holder, `last == null` | timer armed, read re-subscribed |
| Recreation or process death | new holder | same as a fresh start |

**Correction to Fix result 3:** after "다시 시도" the host keeps showing the error screen until a read succeeds. It does **not** show a fresh Loading frame. `collectAsStateWithLifecycle` keeps its value when the flow key changes, and the holder never emits Loading. This is the review's nonblocking note; I left it unchanged because it is outside T1, and recorded it here for accuracy.

### Tests (`StartupRoleStateTest`; the existing 5 are unchanged — a `diff` of their bodies against the pre-round copy was empty)
- **`roleReadButNotDeliveredIsReplayedOnRecollection`** (new): the T1 sequence.
  - The upstream emits PROVIDER and then cancels the collector from inside the upstream, right after `emit` returns. The collector runs on a `StandardTestDispatcher`, so its resume is still queued.
  - The test first asserts that the first collection received nothing and was cancelled, which proves the cancel landed before delivery.
  - The same holder is then re-collected with a silent upstream for 10 s. Expected: `[Known(PROVIDER)]`.
- **`knownNullReadButNotDeliveredIsReplayedAsKnownNull`** (new): the same sequence with `null`. Expected: `[Known(null)]`, not `Unavailable`.
- **`cancelledBeforeAnyReadStillTimesOutOnRecollection`** (new): nothing was ever read. The first collection is cancelled at 1 s, and the re-collection gets `[]` at 2,999 ms and `[Unavailable]` at 3,001 ms.
- **Red** (`.cache/fix4-red-2026-11-01.log`): 8 tests, 2 failed.
  - `roleReadButNotDeliveredIsReplayedOnRecollection`: `expected [Known(PROVIDER)] but was []`.
  - `knownNullReadButNotDeliveredIsReplayedAsKnownNull`: `expected [Known(null)] but was []`.
  - Their "not delivered" setup assertions passed, so T1 was reproduced.
  - `cancelledBeforeAnyReadStillTimesOutOnRecollection` passed on the old code. It is a guard for the "nothing remembered" branch.
- **Green:** 8 of 8.

### Commands and results (common worktree; all caches and temp files under `.cache`)
- **Base:** `GRADLE_USER_HOME=$PWD/.cache/gradle ANDROID_USER_HOME=$PWD/.cache/android TMPDIR=$PWD/.cache/tmp XDG_CACHE_HOME=$PWD/.cache/xdg JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --continue --project-cache-dir $PWD/.cache/project-gradle -I $PWD/.cache/common-init.gradle …`
- **Red:** `:feature-auth:testDebugUnitTest --rerun --tests '*StartupRoleStateTest'` gave BUILD FAILED, as expected (8 tests, 2 failed).
- **Green:** `:feature-auth:testDebugUnitTest --rerun :core-data:testDebugUnitTest --rerun :feature-provider:testDebugUnitTest --rerun :core-ui:testDebugUnitTest --rerun :app:assembleDebug :app:lintDebug` gave **BUILD SUCCESSFUL** (JUnit XML 2026-11-01T14:22Z; `.cache/fix4-green-2026-11-01.log`):

  | Module | Tests | Failed | Skipped |
  |---|---:|---:|---:|
  | feature-auth | 32 | 0 | 0 (`StartupRoleStateTest` 8/8) |
  | core-data | 33 | 0 | 1 (opt-in `liveLocalBackend`) |
  | feature-provider | 23 | 0 | 0 |
  | core-ui | 2 | 0 | 0 |

  - `:app:compileDebugKotlin` and `:app:assembleDebug` ran.
  - `:app:lintDebug`: 0 errors, 5 warnings, the same set.
- `git diff --check`: clean.

### Not verified
- No device, emulator, UI or ADB. The real Android lifecycle timing of cancel-before-delivery was modelled with coroutine test dispatchers, not observed.
- `delivered` assumes the host collector's `onEach`-to-state step does not suspend. That holds for `collectAsStateWithLifecycle`, whose state write does not suspend; a future suspending collector would need a re-check.
- The holder is used by a single collector (`MainActivity`), as before. Concurrent collectors were not designed for.

### git diff --stat (tracked files; includes rounds 1–4)
     .../java/com/dasisiheung/android/MainActivity.kt   | 33 +++++++++++++---
     .../java/com/dasisiheung/android/core/data/Auth.kt | 31 +++++++++++----
     .../com/dasisiheung/android/core/ui/Components.kt  | 28 +++++++++++---
     .../android/feature/auth/AuthScreens.kt            | 12 ++++++
     .../android/feature/auth/AuthViewModels.kt         | 41 +++++++++++++++++++-
     .../feature/auth/PasswordRecoveryViewModel.kt      |  5 ++-
     .../com/dasisiheung/android/feature/auth/Signup.kt | 12 +++---
     .../android/feature/auth/AuthViewModelsTest.kt     |  9 +++++
     .../android/feature/auth/SignupViewModelTest.kt    | 19 +++++++++-
     .../provider/NumberUnitTransformationTest.kt       | 44 ++++++++++++++++++++++
     10 files changed, 205 insertions(+), 29 deletions(-)
- Untracked test files: `OnboardingRepositoryTest.kt`, `InputSafetyTest.kt` and `StartupRoleStateTest.kt` (extended this round).
