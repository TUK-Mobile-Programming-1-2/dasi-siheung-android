# Frontend security/robustness fixes: Claude implementation notes

- Task `task_351eab992fb7`, dispatch `ctx_54ee441678b8`. Worker: test Claude (claude-opus-5-5).
- Basis: `fix-plan.md` (Claude lease), `synthesis.md` R1/R2/R4/R5/R6, and `claude.md` findings CL-01..CL-10.
- **Not run by Claude:** Gradle, unit tests, lint, emulator. Codex owns all builds and checks, so none of the claims below are verified until Codex runs them.
- No commits. Only leased files were written. The UI and design-QA changes made earlier today are preserved.

## Changed files (exact lease)

| File | Change | Finding |
|---|---|---|
| `core-data/src/main/java/.../Auth.kt` | Added `AuthRepository` interface; `FakeAuthRepository` implements it. Added a minimal `RoleStore` interface; `OnboardingRepository` implements it, with storage unchanged. Hilt `AuthModule` binds both. Fake behaviour is unchanged: no real endpoints, every login is `Unavailable`. | R1 testability |
| `core-data/src/main/java/.../System.kt` | Failures are now a typed `PingFailure(reason)` with `NETWORK`, `HTTP` or `UNEXPECTED_RESPONSE`. The message is only the reason name, never the response envelope or exception text. CancellationException is still rethrown. OkHttp client has finite timeouts: connect 10s, read 10s, call 15s. `systemApi(baseUrl, client)` accepts a client for tests. | CL-09, AG-05, R5 |
| `core-data/src/test/java/.../SystemRepositoryTest.kt` | OpenAPI example parse; typed failures with a payload-leak check for 500 bodies and bad status; malformed JSON; a hung body ending as NETWORK via a short read/call timeout. The live backend test is now explicit opt-in through env `DASI_LIVE_BACKEND=<base url>` and is skipped otherwise; it no longer auto-probes localhost. | R5 |
| `feature-auth/src/main/java/.../AuthViewModels.kt` | See the auth section below. | CL-01/02/03/10, R1 |
| `feature-auth/src/main/java/.../AuthScreens.kt` | A persistent `DEMO_AUTH_NOTICE` fake-auth banner on the phone and ID login screens. Truthful OTP helper "인증번호를 요청했어요 · 개발용이라 실제 문자는 발송되지 않아요", with the SMS auto-fill promise removed. Role screen shows the save error. Preview updated. Layout and design-QA spacing are otherwise untouched. | R2 |
| `feature-auth/build.gradle.kts` | `testImplementation(libs.coroutines.test)`, an existing catalog entry. | tests |
| `feature-auth/src/test/java/.../AuthViewModelsTest.kt` | New: 14 tests, listed below. | CL-13 |
| `feature-provider/src/main/kotlin/.../ProviderViewModel.kt` | See the provider section below. | CL-04/07, R6 |
| `feature-provider/src/test/kotlin/.../ProviderViewModelTest.kt` | 4 new tests; the 11 existing tests are unchanged. | CL-13 |
| `app/src/main/java/.../MainActivity.kt` | Role → phone navigation adds `launchSingleTop = true`. Nothing else in the file was changed. | CL-10 |
| `app/src/debug/java/.../MapCheckActivity.kt` | `onDestroy` calls `mapView.finish()`, which is in the Kakao v2 lifecycle; I confirmed `public synchronized void finish()` in SDK 2.15.2 with javap. | AG-03, R4 |

Not touched (Codex lease):
- debug `AndroidManifest.xml`, network security config
- `app/build.gradle.kts`, `core-data/build.gradle.kts`

Not touched (other):
- assets
- core-ui
- `ServerCheckActivity.kt`, which still prints `it.message`; that is now the reason name only

## Auth behaviour

**Re-entrancy guards**
- `sendCode` returns if `sending || submitting`.
- Phone `submit` returns if `submitting || sending`.
- ID `submit` returns if `submitting`.
- `RoleViewModel.confirm` keeps an in-flight flag. It saves once and calls `then` once. After success it stays closed; after a failure it reopens and shows an error.

**Errors and cancellation**
- Every repository call is wrapped.
- CancellationException resets the flag and is rethrown, with no message.
- Any other exception resets the flag and shows the generic `GENERIC_ERROR`. Exception text is never displayed.

**OTP challenge (client-side only)**
- `challengePhone` records which digits a code was requested for. `codeSent` is now derived from it.
- Editing the phone to different digits clears the challenge, code and countdown, and cancels the countdown job.
- A `CodeSent` that returns after the number was edited mid-flight is ignored.
- Submit is rejected locally when there is no challenge for this phone, or when the demo countdown reached 0.
- Comments state that the server must still verify the code, its lifetime and attempt limits.

**Countdown**
- `OTP_SECONDS = 180` remains and is labelled DEMO-ONLY / provisional.
- No resend cooldown or server TTL policy was invented.

**Passwords**
- Kept exactly as typed: no trim and no truncation. A test asserts this.
- No length limits were added, because none are agreed.

## Provider behaviour

**Step bounds**
- `goToStep` clamps to `0..LAST_STEP`.

**Final validation**
- At the last step, `nextStep` re-checks steps `0 until LAST_STEP`.
- On the first invalid step it returns to that step with its error message and does not submit.

**Editing during submit**
- `editDraft` is ignored while `submitting`. The submitted snapshot was already final.

**Stale load**
- `load()` keeps a `loadJob` and cancels a previous in-flight load.
- A `mutations` counter is incremented after a successful approve, reject or submit.
- A load whose start predates a completed mutation discards its snapshot and only clears `loading`.

**Deliberately not done**, per synthesis: no new Rejected status or enum (CL-06 is a contract question), and no speculative input caps (CL-08).

## New tests (expected to pass; not run by Claude)

`AuthViewModelsTest`:
- `repeatedSendWhileInFlightRequestsOnce`
- `sendFailureResetsAndShowsGenericError`
- `sendCancellationResetsWithoutErrorMessage`
- `changingThePhoneInvalidatesTheChallenge`
- `codeForAnOldNumberIsNotAChallengeForTheNewOne`
- `submitRequiresAChallengeForThisPhone`
- `submitAfterTheDemoCountdownExpiresIsRejectedOnTheClient`
- `repeatedSubmitLogsInOnceAndReportsUnavailable`
- `submitFailureResetsAndShowsGenericError`
- `submitCancellationResetsWithoutErrorMessage`
- `idLoginRunsOnceKeepsPasswordVerbatimAndRecoversFromFailure`
- `idLoginCancellationResets`
- `roleConfirmSavesAndNavigatesOnce`
- `roleSaveFailureShowsErrorAndAllowsRetry`

`ProviderViewModelTest`:
- `goToStepIsClampedToTheWizard`
- `finalSubmitRevalidatesAllStepsAndReturnsToTheFirstInvalidOne`
- `draftCannotBeEditedWhileSubmitting`
- `aLoadThatStartedBeforeAnApprovalCannotOverwriteIt`

`SystemRepositoryTest`:
- `failuresAreTypedAndCarryNoPayload`
- `hungServerTimesOutAsNetworkFailure`
- `liveLocalBackend` is now opt-in only.

## Checks for Codex

1. Run `testDebugUnitTest` for core-data, feature-auth and feature-provider, then `:app:assembleDebug` and `lintDebug`.
   - **Compile risks to look at first:** the Hilt `@Binds` module in `Auth.kt` (the injected VMs now use the interfaces), and the default-argument `systemApi(baseUrl, client = http)`.
   - **Timing-sensitive test:** `hungServerTimesOutAsNetworkFailure` uses a 200ms read timeout and a 1s call timeout against `bodyDelay(5s)`.
2. Emulator smoke checks:
   - The banner is visible on both login screens.
   - The OTP helper copy has changed.
   - Changing the phone clears the code and timer.
   - The role double tap goes to a single login screen.
   - Opening and closing `MapCheckActivity` shows no lifecycle error.
3. Independent review: Claude authored every change listed here.

## Post-completion corrections (coordinator follow-ups that arrived with the completion check)

- **`AuthScreens.kt`:** `RoleSelectionScreen(error: String? = null, onStart)` now keeps the lambda last, so `RolePreview`'s `RoleSelectionScreen {}` binds to `onStart` again. Without this, the trailing lambda bound to `error` and would not compile. The route call uses named arguments.
- **`MapCheckActivity.kt`:** `onMapError` shows a generic message ("지도를 불러오지 못했어요. 키·키 해시·카카오맵 사용 설정을 확인해 주세요."). It no longer shows `error.message`, and nothing new is logged.
- Follow-up task `task_082192955868`: `RolePreview` now calls `RoleSelectionScreen(onStart = {})` with a named argument, independent of parameter order. MapCheckActivity's generic `onMapError` text is confirmed; there is no `error.message` in the UI. No map screen, navigation, search or tabs were added: USR-02 is user scope, and the debug map stays diagnostic only.
