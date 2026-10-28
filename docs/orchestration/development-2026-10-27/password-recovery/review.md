# Backend check and Android recovery implementation

## Backend findings

Read-only GitHub checks on 2026-10-27 found two open backend PRs:
[#9](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/9)
changes build.gradle (REST Docs dependency), and
[#10](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/10)
changes Gradle Wrapper files. Neither adds an API. Main is still
`e7d90be67a62c8dfff39aab7a0a0017a1d609e75`, matching the pinned reference.
No backend files, refs, services, dependencies or tests were changed/run.
These observations do not prove deployment health.

Live Google Docs confirms auth/recovery as Lee Woojin scope. High-fidelity
Figma contexts and screenshots are saved alongside this report. Reference
system bars are handled by Android insets, not drawn as fake status indicators.
The existing back asset is reused; completion check geometry is preserved in
recovery_ic_check.xml at 36dp inside the 80dp token-colored circle.

## Changes and source review

MainActivity now opens PasswordRecoveryRoute from ID login and pops back to that
login on exit. PasswordRecovery.kt implements phone/code, new password/confirm,
and completion using existing tokens, shared fields/buttons, scroll and IME/
system insets. Visible demo copy is intentional: the Figma success claim is
replaced with a truthful statement that no password was changed.

PasswordRecoveryViewModel.kt is an explicitly local demo, not a new network
interface. Code 582914, account demo_siheung, 180-second window and five attempts
are fixtures, not confirmed backend policies. The server will need to return a
purpose-bound reset grant and account identity and enforce all policies itself.
No real phone ownership, account existence, account password mutation or session
revocation is implemented. No credential is persisted, logged or sent.

The source review checked that phone edits invalidate the challenge (even when
changed back), repeated sends/saves and in-flight edits are guarded, reset needs
verification plus password policy and matching confirmation, wrong/expired codes
cannot advance, back invalidates verification, and completion clears the phone,
code, password and grant from visible state. String clearing is not a claim of
JVM memory zeroization. Secrets are not saved through SavedStateHandle.
This is an author review, not independent acceptance.

## Validation and limits

Normal debug build and lint succeeded. Across core-data/auth/provider: 56 tests
found, 55 passed, one explicit live-backend test skipped, zero failures/errors.
Six new recovery regression tests passed. Lint: zero errors, six warnings.
Logs are local .cache/password-recovery-build.log and recovery-final-build.log.

The emulator's existing package had a different signing identity, so it was
preserved. A local init script built the isolated application ID
com.dasisiheung.android.recoveryqa, installed successfully, and launched to the
role screen. Before the recovery navigation test, the emulator disappeared;
adb devices and process inspection confirmed no target. No recovery screenshots,
light/dark/font-size checks, TalkBack or end-to-end flow pass is claimed.
The normal package APK was rebuilt afterward. No production Gradle setting was
changed for the QA identity. No emulator or device was cleared or uninstalled.

Pending: independent code/visual review, real runtime flow verification, reset
API (request/resend/verify/TTL/attempts/grant/reset/session revocation), production
copy and real account ID verification. Existing Google Docs/Figma sources remain
read-only. No commit, push, PR modification, merge or deployment in this task.
