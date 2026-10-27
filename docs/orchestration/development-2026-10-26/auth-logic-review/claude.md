# Auth / signup logic and lifecycle audit (Claude, read-only)

- **Date:** 2026-10-27.
- **Scope:** the screen layout is not in question; this audit covers logic only.
- **Files (as on disk):**
  - `app/.../MainActivity.kt`, which has uncommitted edits adding `Routes.RECOVERY`
  - `feature-auth/.../AuthViewModels.kt`
  - `AuthScreens.kt`
  - `Signup.kt`
  - `core-data/.../Auth.kt`
- **Not audited:** `PasswordRecovery*.kt`. These files are untracked and appear to be another writer's work in progress.
- **Method:** reading the code only. No build, test or emulator run.

Severity: **H** = wrong navigation or data loss a user can hit; **M** = wrong under rotation, process death or fast taps; **L** = hygiene.

## Findings

| # | Sev | Where | Problem and failure scenario | Minimal fix |
|---|---|---|---|---|
| 1 | H | `MainActivity.kt:93` `onChangeRole = { nav.navigate(Routes.ROLE) { popUpTo(0) } }` | `0` is not a destination id on the back stack, so Navigation ignores the `popUpTo`. **Repro:** PHONE → SIGNUP → "유형 바꾸기" leaves the stack as `PHONE, SIGNUP, ROLE`. Confirming then runs `navigate(PHONE){popUpTo(ROLE) inclusive; singleTop}`, which gives `PHONE, SIGNUP, PHONE`, so pressing Back reopens signup and then a second login. | `popUpTo(nav.graph.id) { inclusive = true }` |
| 2 | M | `MainActivity.kt:76,77,82,83` (tab switch and `onSignup`) | These calls have no `launchSingleTop`, and nothing de-bounces taps. A double tap on "회원가입" stacks two SIGNUP entries, each with its own `SignupViewModel`. A double tap on the 아이디 segment runs the second `navigate(ID)` after PHONE is already popped, so its `popUpTo(PHONE)` is ignored and ID is pushed twice. | Add `launchSingleTop = true` to all four calls. Optionally guard with `if (nav.currentBackStackEntry?.lifecycle?.currentState == RESUMED)`. |
| 3 | M | `AuthScreens.kt:99` + `AuthViewModels.kt:28-44` (`vm.confirm(role) { onConfirmed(role) }`) | The VM keeps a composable lambda, which holds the old `NavController`, inside a coroutine. **Repro:** rotate the device (or the activity is recreated) while DataStore writes. `then()` then calls `navigate` on the dead controller, the new screen never moves, and `inFlight` stays `true`, so every later tap is ignored. The user is stuck on COM-00 until they reopen the app. | The VM exposes `confirmed: StateFlow<UserRole?>`. The Route uses `LaunchedEffect(confirmed) { confirmed?.let(onConfirmed) }`, so no UI lambda lives in the VM. |
| 4 | M | `MainActivity.kt:46` `onboarding.role ... collectAsState(initial = null)` + `Auth.kt:31` | (a) `collectAsState` is not lifecycle-aware; the module already uses `collectAsStateWithLifecycle`. (b) A DataStore `IOException` (a corrupt file) propagates out of the flow and crashes the activity at launch, with no recovery path. (c) While `saved == null` the screen draws nothing, so a blank frame with no splash is shown. | `collectAsStateWithLifecycle`; `context.onboarding.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }`; let COM-00 splash own the null state when it is built. |
| 5 | M | `AuthViewModels.kt:115-120`, `Signup.kt:182-184` (OTP countdown) | The countdown counts ticks with `delay(1000)` and keeps no deadline. It runs inside `viewModelScope` while the app is in the background, and `delay` can stretch under Doze or a slow main thread, so the client shows more time than really remains. On process death the timer is lost, along with `challengePhone`. The same loop is copied twice. | Store `deadline = SystemClock.elapsedRealtime() + OTP_SECONDS*1000` and derive `remainingSec` from it in one shared helper. The server stays authoritative. |
| 6 | M | All auth VMs: `MutableStateFlow(...)` only, no `SavedStateHandle` | After process death (the app is backgrounded during SMS lookup, which is common in OTP flows), Navigation restores the `SIGNUP` route but the VM starts fresh. The user is dropped back to step 1/4 with terms, phone and ID cleared, so the UI and the restored route no longer match. | Keep `step`, `agreed`, `phone` and `id` in a `SavedStateHandle`. Never persist `password`, `confirm`, `code` or `verifiedPhone`. On restore, if the step is past Phone and no verification exists, go back to Phone. |
| 7 | M | `MainActivity.kt:76,82` tab switch uses `popUpTo(self) inclusive` | Switching between the 휴대폰 and 아이디 tabs destroys the other screen's VM. **Repro:** request a code, open the 아이디 tab, come back. The typed number, the active challenge and the timer are gone, so a resend is needed and the server counts another OTP request. | Treat the tabs as one route with one state (the Figma segmented control), or keep both entries with `saveState`/`restoreState`. |
| 8 | L | `Signup.kt:136` back from Phone → Terms | An in-flight `requestOtp` and the countdown keep running; the challenge then gets set while the user is on Terms. This is harmless now but should be stated deliberately. | Either clear the challenge (as Account → Phone does) or document that it is kept. |
| 9 | L | `Signup.kt:237-238` | `BackHandler` and the top-bar back button share the logic, but `back` is a new lambda on every recomposition. This is harmless. During `Done`, Back returns to the screen *below signup* while the CTA calls `onFinished`, so the two exits differ. | Route Back on Done to `onFinished`. |
| 10 | L | `AuthViewModels.kt:122-149` login success | There is no success path; it only shows a message. When a real login lands, navigation must be a state-driven one-shot (see #3), not a callback from the VM. | — |

## What is already correct

- Re-entrancy guards (`sending`, `submitting`) are in place.
- `CancellationException` is rethrown.
- A late `requestOtp` result is ignored when the number was edited in the meantime.
- Account edits are locked while submitting.
- Passwords are cleared on Done.
- Route screens use `collectAsStateWithLifecycle`.
- Each VM is scoped to its back-stack entry via `hiltViewModel()`.

## Suggested order

Fix #1 (stack corruption), then #3 (a stuck screen), then #2. These three are small diffs in `MainActivity.kt` and `RoleViewModel`. Next do #5 and #6 together with a shared OTP-challenge holder, then #4.
