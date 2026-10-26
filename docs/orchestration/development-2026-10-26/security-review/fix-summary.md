# Frontend remediation result

## Outcome and scope

Implemented the frontend-fix authorization in personal Android test. Claude authored auth/provider/network/lifecycle changes; Codex authored configuration and independently reviewed implementation; Antigravity independently reviewed configuration and stable source. No commits, pushes, merges, deployment or branch changes. Other repositories untouched by Android work.

Google Docs fetched live again: modified 2026-10-25T07:23:22.999Z. Lee Woojin owns 01 auth/onboarding,06 provider,08 admin; Kim Yeji owns 02–05, including USR-02 map. No provider/common map feature was created or reassigned. Existing MapCheckActivity is a debug SDK diagnostic, distinct from USR-02. Signup password creation policy is confirmed (8–20 chars, English letters/numbers/special characters, different from ID); login input remains verbatim with no silent truncation. Backend endpoints beyond ping remain unconfirmed even where product policy is decided.

## Changed files and behavior

- core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt: minimal AuthRepository/RoleStore interfaces and Hilt bindings for failure and concurrency tests; role remains a preference, not authorization.
- feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt: guard duplicate OTP/login/role operations; reset on exceptions/cancellation; generic errors; invalidate challenge when phone changes and discard old-number in-flight results; reject absent or expired demo challenges. Existing180s countdown explicitly demo-only, not a server TTL or rate-limit guarantee. Login passwords preserved exactly. One comment corrected after tests from latest Docs, no behavioral change.
- feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt: unconditional fake-auth notice in both login layouts, truthful SMS helper, role-save error, compatible preview arguments. Notice stays in scrollable content; it is not pinned above the keyboard.
- app/src/main/java/com/dasisiheung/android/MainActivity.kt: role transition launchSingleTop.
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt: clamp wizard step; validate earlier steps again before final submit and show first invalid step; ignore edits while submitting; cancel old loads/discard snapshots predating successful mutations.
- core-data/src/main/java/com/dasisiheung/android/core/data/System.kt: payload-free typed PingFailure; cancellation still propagates; finite connect/read/call timeouts.
- app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt: finish map on destroy and show generic SDK failure text. No native-heap leak-freedom claim.
- app/src/debug/AndroidManifest.xml and app/src/debug/res/xml/network_security_config.xml: deny cleartext by default; exact10.0.2.2 exception only, debug source set.
- app/build.gradle.kts: optional native client key validated before Java generation without echoing values. Native key still extractable from APK; provider app/keyhash controls remain required.
- core-data/build.gradle.kts: supplied release base URL must use HTTPS, host and trailing slash, without credentials/query/fragment/control characters or unsafe Java literal delimiters. Existing api.invalid placeholder retained; production configuration unverified.
- feature-auth/build.gradle.kts and feature-auth/src/test/java/com/dasisiheung/android/feature/auth/AuthViewModelsTest.kt: existing coroutine test dependency and14 behavior tests for duplicate calls, retry/failure/cancellation, challenge binding/expiry and role idempotence.
- feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt:4 regressions for step bounds/full validation/edit lock/stale load.
- core-data/src/test/java/com/dasisiheung/android/core/data/SystemRepositoryTest.kt: typed sanitized failures, delayed-body timeout, explicit opt-in live integration via DASI_LIVE_BACKEND. No default probe to backend.

## Actual validation

Offline local-cache Gradle tasks core-data/auth/provider testDebugUnitTest, app assembleDebug, lintDebug and processReleaseMainManifest all exit0.39 tests discovered:38 passed,1 live-backend test skipped,0 failures/errors. Lint0errors6warnings. DASI_LIVE_BACKEND removed from test environment; no backend service/test run in this task. Evidence fix-build-results.json and .cache/frontend-remediation-build.log.

Configuration checks: valid HTTPS supplied origin accepted; HTTP and userinfo URLs rejected with expected sanitized message. Network XML assertions passed. Processed debug manifest references local-host-only policy, policy is packaged in debug APK, release processed manifest contains neither debug policy nor debug Activities. See fix-config-checks.json/fix-manifest-checks.json. This is manifest/debug packaging verification, not a release APK audit.

Emulator5554: installed debug APK and launched MainActivity. Verified retained mock notice after OTP typing and keyboard dismissal, truthful no-SMS helper without auto-input promise, and ID-screen mock notice. Codex viewed code-entered.png and id-login.png. Phone-edit and role-double-tap behavior passed unit tests; dynamic phone-edit attempt exited the app because of Back/IME automation and is NOT claimed passed. No emulator settings changed, no real SMS/auth attempted. See fix-ui-results.json and .cache/frontend-remediation-qa/.

Independent review: fixes-antigravity.md (configuration), fixes-source-antigravity.md (source), plus Codex source review. No source-review blocker found. Qualify broad wording in Antigravity reports: static review is not proof of no regressions, exhaustive tests or measured native resource release. Its claim of zero QA-directory files is stale/incorrect relative to actual generated artifacts; it did not review runtime captures. Runtime evidence is Codex's separate validation only.

## Open limits

Real auth/server authorization, server OTP TTL/resend/attempt policy, upload content/size/MIME validation, production API origin and release native-key restrictions remain integration gates. Product signup policy is known; signup/reset/full provider implementation is not completed by these security fixes. Arbitrary field caps/password truncation/rejection statuses were not invented. Backup/token policy and sensitive-screen capture policy remain product/release decisions; no tokens persist in inspected first-party storage. No backend/production penetration test or claim of production security approval.

## Separate background work

User separately authorized background parallel Playwright MCP E2E security QA. Ownership handed to existing web Claude term_6565771e-2d5b-49cc-9a85-1a9300e878b0; prompt accepted and turn_started observed. Official Microsoft MCP project-local setup/connection proof and bounded attacks against owned localhost admin mock only. Fresh isolated browser, synthetic data, no backend/public targets, no global config or product-source fixes. Report will be web docs/orchestration/admin-web-2026-10-26/security-e2e-background.md. Installation, connection and E2E results are pending; Android completion does not wait for background ownership work. See background-e2e-handoff.json.
