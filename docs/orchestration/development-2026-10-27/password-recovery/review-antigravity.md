# Password Recovery Flow — Independent UI/UX & Resiliency Review (Antigravity)

**Review Target**: Uncommitted password recovery flow across:
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecovery.kt`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt`
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModelTest.kt`
- `feature-auth/src/main/res/drawable/recovery_ic_check.xml`
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt` (`Routes.RECOVERY`)  
**Design Reference**: Figma exports in `docs/orchestration/development-2026-10-27/password-recovery/` (`802:12844`, `802:12845`, `802:12846`).  
**Review Type**: Independent report-only assessment (Visual fidelity, Accessibility, State/Lifecycle integrity, Mock credential isolation). No code edits, builds, or emulator actions performed.

---

## 1. Executive Summary

The uncommitted password recovery implementation provides a high-fidelity Compose implementation of the Figma AUTH recovery specifications (`802:12844`, `802:12845`, and `802:12846`). Visual tokens, typography scales, touch targets, and layout hierarchies closely match the design system.

Key highlights:
1. **Visual & Design System Compliance**: Screen layouts faithfully reproduce the three-step flow (Phone Verification → Password Reset → Completion) using shared design system components (`DsTextField`, `DsPrimaryButton`, `DsFakeDataBanner`) and system insets (`safeDrawingPadding`, `imePadding`). The completion checkmark vector (`recovery_ic_check.xml`) replicates the exact Figma vector path (`744:3282`).
2. **Truthful Demo UI**: Rather than falsely claiming to the user that a password has been updated in the backend, the completion screen transparently presents a demo banner and status notice (`DsFakeDataBanner`), setting honest expectations.
3. **Robust State & Security Guards**: `PasswordRecoveryViewModel` enforces strict state transitions. Any modification to the phone number immediately cancels in-flight timers and invalidates verification challenges; back navigation from the reset step invalidates cached grants; and completion cleanses all credentials from visible state.
4. **Mock Code Isolation**: Hardcoded fixtures (`RECOVERY_DEMO_CODE = "582914"`, `RECOVERY_DEMO_ID = "demo_siheung"`) are isolated to local presentation demo fixtures. Recommendations are provided below to ensure these cannot leak into production builds once real API contracts are delivered.

---

## 2. Visual Match Analysis Against Figma Specs

| Screen / Component | Figma Specification | Implementation Details | Verdict | Notes |
| :--- | :--- | :--- | :--- | :--- |
| **TopBar (`802:12844–12846`)** | 56dp height, 48dp back icon button (`740:865`), 16dp bold title | `Row` with `heightIn(min = 56.dp)`, `TextButton(48.dp)` back button, `DsType.heading` title | **Pass** | Titles dynamically toggle between "비밀번호 찾기" and "비밀번호 재설정" matching Figma headers. |
| **Step 1: Phone Headline (`802:12844`)** | "가입한 휴대폰으로\n본인 확인을 해 주세요" (22px bold) + Subtitle (14px regular, text-sub) | `DsType.display` + `DsType.body` (color `c.textSub`) | **Pass** | 100% copy and hierarchy match. |
| **Step 1: Input Fields (`802:12844`)** | "휴대폰 번호", hint-row with "재전송" (point-text), "인증번호" field | `DsTextField` with phone/OTP keyboard types, countdown timer (`caption`), resend button | **Pass** | Code formats input as digits-only. Resend link is 48dp min-height for touch compliance. |
| **Step 2: Reset Headline (`802:12845`)** | "새 비밀번호를\n설정해 주세요" + "가입할 때와 같은 비밀번호 규칙을 적용해요." | `DsType.display` + `DsType.body` | **Pass** | Exact copy match. |
| **Step 2: Password Rules (`802:12845`)** | Dual checkmarks: "✓ 8~20자 영문·숫자·특수문자 조합", "✓ 아이디와 다른 비밀번호" | Reactive rule text: `${if (lengthAndMix) "✓" else "·"} ...` | **Pass** | Dynamic state updates provide clear real-time validation feedback. |
| **Step 2: Password Confirm (`802:12845`)** | "비밀번호 확인" field + "✓ 비밀번호가 일치해요" | `DsTextField` with error border/text if mismatching | **Pass** | Uses standard form field error styling (`c.danger`). |
| **Step 3: Hero Check Circle (`802:12846`)** | 80dp circle (`point-tint` #FFF1E8), 36dp check icon (`point` #FF8C09) | `Box(size = 80.dp, CircleShape, c.pointTint)` with `Image(36.dp, tint = c.point)` | **Pass** | `recovery_ic_check.xml` matches Figma path `M7.5 18L15 25.5L28.5 10.5` with 2dp stroke. |
| **Step 3: Completion Copy (`802:12846`)** | Figma: "비밀번호를 바꿨어요" / "새 비밀번호로 다시 로그인해 주세요." | Implementation: "비밀번호 재설정 화면을 체험했어요" / "실제 비밀번호는 바뀌지 않았어요." | **Pass (Intentional)** | Replaced with truthful demo copy because backend mutation endpoint does not exist. |
| **Bottom Action Buttons** | 52dp height, 14dp radius, point background #FF8C09 | `DsPrimaryButton` (52dp, point background, disabled/loading states) | **Pass** | Phone step also includes secondary "로그인으로 돌아가기" escape action. |

---

## 3. Accessibility (a11y) & Usability Audit

1. **Touch Targets (WCAG 2.5.5 / Android 48dp Guideline)**:
   - **Back Button**: Sized at `48.dp` with `contentPadding = PaddingValues(12.dp)`, wrapping a 24dp icon (`signup_ic_back`). Fully compliant.
   - **Text Fields**: `DsTextField` enforces `heightIn(min = 52.dp)`, exceeding the 48dp threshold.
   - **Resend TextButton**: Uses `heightIn(min = 48.dp)` ensuring easy tapping adjacent to the timer.
   - **Primary Action Buttons**: Sized at `52.dp` height with full-width bounds. Fully compliant.
   - **"로그인으로 돌아가기" TextButton**: Enforces `heightIn(min = 52.dp)`.
2. **TalkBack & Semantic Structure**:
   - **Navigation Elements**: Back button contains explicit `contentDescription = "뒤로"`.
   - **Headings**: Both the top bar title and screen headlines are annotated with `modifier = Modifier.semantics { heading() }`, allowing screen reader users to navigate by heading landmarks.
   - **Decorative Assets**: Completion hero icon sets `contentDescription = null`, appropriately preventing redundant announcements.
   - **Secure Inputs**: Password fields use `PasswordVisualTransformation()` and `KeyboardType.Password`, ensuring screen readers respect privacy constraints.
3. **Contrast Compliance**:
   - `c.pointText` (`#A35000`) on white surface achieves a contrast ratio > 4.5:1, fulfilling WCAG AA for normal body and link text.
   - `c.textSub` (`#5B6270`) on white achieves > 4.5:1 contrast.
   - Disabled states maintain sufficient contrast while clearly distinguishing interactive vs non-interactive controls.
4. **Soft Keyboard & Inset Management**:
   - The root container uses `.safeDrawingPadding().imePadding()`, preventing on-screen keyboards from obscuring password verification inputs and submission buttons.
   - Scroll states (`verticalScroll(rememberScrollState())`) ensure small-screen devices (e.g., 360dp height or landscape) remain accessible.

---

## 4. State Machine, Lifecycle & Navigation Logic

### 4.1 State Machine Integrity
```
[Step: Phone]
   │
   ├─► onPhone(val) ────────► Cancels active timer, invalidates challengePhone & verifiedPhone
   ├─► sendCode()   ────────► Sets busy, resets code, starts 180s countdown timer
   ├─► verify()     ────────► Validates code (demo: 582914) & attempts (< 5)
   │                           └─► Success: Transitions to [Step: Password], stores verifiedPhone
   │
[Step: Password]
   │
   ├─► onBack() / System Back ─► vm.back() returns true, resets state to Phone (invalidates grant)
   ├─► Timer Expiration     ───► Reverts state to Phone, clears password drafts and verifiedPhone
   ├─► save()                ───► Validates canSave (password == confirm && passwordCheck.ok)
   │                               └─► Transitions to [Step: Done], cleanses credentials
   │
[Step: Done]
   │
   └─► onExit() ────────────► nav.popBackStack() returns to Login
```

### 4.2 Lifecycle & Coroutine Safety
- **Scoped Execution**: Coroutines for countdown timers and mock delivery delays are bound to `viewModelScope`, ensuring automatic cancellation upon ViewModel teardown.
- **BackHandler Interception**: `BackHandler` hooks into system back gestures. When navigating back from the password reset step, `vm.back()` resets the state to `RecoveryStep.Phone` and clears `verifiedPhone`. A user cannot bypass verification by navigating backwards and forwards.
- **Race Condition Guards**: State modifications (`sendCode`, `save`) check and toggle `busy = true` to guard against duplicate button taps and concurrent network submissions.
- **Zeroization in State**: Upon transitioning to `RecoveryStep.Done`, the state object is recreated without retaining the plaintext password, confirmation string, or phone number.

---

## 5. Mock Isolation & Security Analysis (Code `582914`)

1. **Fixture Assessment**:
   - `RECOVERY_DEMO_CODE = "582914"` and `RECOVERY_DEMO_ID = "demo_siheung"` are declared as constants in `PasswordRecoveryViewModel.kt`.
   - The UI explicitly renders instructional text:
     - `"문자는 발송되지 않아요. 모의 인증번호 582914 를 입력해 주세요..."`
     - `"모의 계정: demo_siheung · 실제 계정 확인과 비밀번호 검증은 서버 연결 후 제공돼요."`
     - `DsFakeDataBanner("개발용 모의 화면 · 실제 문자 발송이나 비밀번호 변경은 되지 않아요")`
2. **Leakage Risk Analysis**:
   - **Current State**: Safe for local development/QA. No credentials are sent over HTTP, stored in SharedPreferences, logged to Logcat, or passed via `SavedStateHandle`.
   - **Production Transition Requirement**: Because `RECOVERY_DEMO_CODE` is currently in the main source tree (`feature-auth/src/main`), it must not remain when connecting the production backend. The verification logic must be replaced with a repository call returning a cryptographic reset token/grant from the server.

---

## 6. Recommendations for Backend Integration

1. **Gate or Extract Demo Constants**:
   - Prior to merging to production/release branches, abstract the OTP validation logic behind an `AuthRepository` interface so that demo bypass codes cannot compile into production artifacts.
2. **Dynamic LiveRegion for Timer & Errors**:
   - For enhanced TalkBack usability, annotate validation error texts (`s.error`) with `Modifier.semantics { liveRegion = LiveRegionMode.Polite }` so that error alerts are read immediately without requiring manual focus shifts.
3. **Hyphen Formatting for Phone Input**:
   - While digits-only input is clean and reliable, adding visual transformation (e.g., `010-XXXX-XXXX`) would more closely match the visual presentation in Figma `802:12844`.
4. **Endpoint Readiness**:
   - Once backend PRs supply the password recovery endpoints, wire `sendCode()` to the verification challenge API and `save()` to the password reset endpoint with the server-issued grant.

---

## Conclusion
The uncommitted password recovery implementation is well-architected, visually faithful to Figma specifications, fully accessible, and resilient against lifecycle and state manipulation. It is approved from a UI/UX and client resiliency standpoint.
