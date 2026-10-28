# Antigravity Independent UI & Acceptance Review (2026-10-26)

- **Reviewer**: `test` team Antigravity (`term_48a82d48-03df-4ca5-8f10-9924db9a14a3`) — Report-only
- **Acting Coordinator**: `test` team Claude (`term_b41ccaeb-81ed-49be-b9b0-19f9aeab1bb3`, per `docs/orchestration/fallback-events/2026-10-26-test-codex-quota.json`)
- **Task / Dispatch ID**: `task_a94f3af11147` / `ctx_041d9c9bb7ba`
- **Target Device**: `Pixel_3a_API_35` (`emulator-5554`, `1080x2220`, `440dpi` / `2.75x`, Android 15 / API 35)
- **Reviewed Activities**:
  - `com.dasisiheung.android/.MainActivity` (`01` Auth/Onboarding slice: `COM-00`, `COM-01-A`, `COM-01-B`, Signup entry)
  - `com.dasisiheung.android/.ProviderPreviewActivity` (`06` Provider slice: `HST-00`, `HST-01 / REG-02..05`, `HST-03`, `HST-04`)
- **Data / API Status**: **100% Local Mock Data (`FakeAuthRepository`, `FakeProviderRepository`)**. Live backend endpoint `GET /api/v1/system/ping` and `/v3/api-docs` returned HTTP `404` during pre-check (`docs/orchestration/development-2026-10-26/api-read-check.json`). **No live server integration is claimed or passed.**

---

## 1. Executive Summary

All assigned Lee Woojin (`01` Auth/Onboarding and `06` Provider) functional flows defined in `docs/orchestration/development-2026-10-26/acceptance.md` are implemented, launch cleanly on `Pixel_3a_API_35`, and enforce mock-data honesty without fabricating backend endpoints. Role selection persists via `DataStore`, phone/ID mode switching and validation errors work as specified, the 5-step space registration wizard validates each step before advancing, and request review (`HST-04`) displays overlap warnings (`부분 겹침` / `전체 겹침`) and requires explicit confirmation dialogs (`AlertDialog`) before approving or rejecting, with cancel leaving state unchanged.

However, independent runtime inspection (`uiautomator dump`, Dark Mode, `2.0x` font scale, and IME tests) and side-by-side comparison against the Figma v3 reference PNGs (`figma-*-reference.png`) identified **2 High**, **5 Medium**, and **5 Low** issues that should be addressed in follow-up iterations:

1. **[HIGH] Dark Mode Icon Invisibility (`feature-provider` & `core-ui`)**: `ProviderScreens.kt` renders vector drawables via `Image(painterResource(id), null)` without tinting, and `provider_ic_back.xml`, `provider_ic_bell.xml`, `provider_ic_file.xml`, and `provider_ic_help.xml` hardcode `#111418` strokes. Against `DarkDsColors.bg` (`#0E0F12`), contrast is **1.03:1**, making the top bar back button, notification bell, and help icon virtually invisible in Dark Mode (`32-provider-home-dark.png`, `33-provider-review-dark.png`). Similarly, `ic_dasi_logo.xml` hardcodes `#1E2A3A` for `"다시,"` (**1.22:1** contrast on `#0E0F12`, `30-auth-role-dark.png`).
2. **[HIGH] TalkBack Screen-Reader Accessibility (`core-ui`, `feature-auth`, `feature-provider`)**:
   - All custom text fields (`DsTextField` in `Components.kt`, `Field` and `EquipRow` in `ProviderScreens.kt`) render their label as an unlinked sibling `Text` above `BasicTextField` / `OutlinedTextField`. When empty and without a placeholder (`COM-01-B` ID/Password, `HST-01` Step 1 & Step 3 fields), `uiautomator dump` flags the `EditText` nodes as `NAF="true"` (Not Accessibility Friendly) with `text=""` and `content-desc=""`.
   - `DsPrimaryButton` (`Components.kt:59`) and `DsOutlineButton` (`Components.kt:148`) use `.selectable(selected = false, ..., role = Role.Button)` instead of `.clickable(role = Role.Button)`, exposing `checkable="true" checked="false"` to accessibility services (TalkBack announces `"선택 안 됨"` on standard action buttons).
   - `TopBar` back button (`ProviderScreens.kt:121`), `HST-00` bell icon (`line 148`), `HST-01` help icon (`line 376`), and `REG-03` `Switch` (`line 421`) lack `contentDescription` / merged row semantics (`NAF="true"`).
3. **[MEDIUM] Disabled Button Visual State Missing in `ProviderScreens.kt` (`Btn`)**: `Btn` (`ProviderScreens.kt:105-116`) passes `enabled` to `.clickable(enabled = enabled)` but renders `background(bg)` and `Text(color = fg)` with full opacity even when `enabled = false` (`"공간 수정"`, `"보완 내용 확인 후 재제출"`, and blocked `"승인하기"` look 100% enabled visually).
4. **[MEDIUM] Phone Number Hyphenation Cursor Jump (`AuthViewModels.kt` + `DsTextField`)**: Formatting `phone` into `010-XXXX-XXXX` as a plain `String` inside `BasicTextField(value: String, ...)` without `VisualTransformation` or `TextFieldValue` selection adjustment causes the cursor to lag behind newly inserted hyphens during continuous typing (`05-auth-phone-ime-light.png`).
5. **[MEDIUM] Missing `adjustResize` on `ProviderPreviewActivity` & Missing Bottom Inset Padding on Lists**: `ProviderPreviewActivity` in `app/src/debug/AndroidManifest.xml` omits `android:windowSoftInputMode="adjustResize"`, and `HomeScreen` / `RequestsScreen` `LazyColumn`s do not include `WindowInsets.navigationBars` in `contentPadding`.
6. **[MEDIUM] Large Font (`2.0x`) Layout Regressions**: At `font_scale = 2.0`, `HST-03` chip `"자동 취소 0"` wraps into a 3-line vertical pill (`37-provider-requests-font200.png`), `HST-00` button `"받은 신청 검토"` splits mid-word (`검\n토`, `36-provider-home-font200.png`), `HST-04` `KV("희망 기간", ...)` key and value collide with zero horizontal spacing (`38-provider-review-font200.png`), and `REG-02` `EquipRow` uses a fixed `.height(56.dp)` container for two text lines.
7. **[MEDIUM] Missing Empty State on `HST-00` (`HomeScreen`)**: While `RequestsScreen` has an empty state (`"${s.tab.tabLabel} 신청이 없어요"`), `HomeScreen` has no empty state message if `state.spaces` is empty.

---

## 2. Per-Item Acceptance Checklist

| ID | Screen / Criterion (`acceptance.md`) | Figma Node | Status | Evidence Screenshots | Notes & Figma Differences |
| :--- | :--- | :--- | :---: | :--- | :--- |
| **A-01** | **COM-00** Role selection (`창작자` / `공간 제공자`), card radio state, bottom CTA text updates (`창작자로 시작하기` / `공간 제공자로 시작하기`), `DataStore` persistence | `802:12876` (`창작자`), `812:2488` (`공간 제공자`) | **PASS** | `01-auth-role-creator-light.png`<br>`02-auth-role-provider-light.png` | Matches Figma layout, colors, and typography. Verified `DataStore` persistence across process restarts. |
| **A-02** | **COM-01-A** Phone login: segmented mode switch (`휴대폰 번호` / `아이디`), phone formatting, empty/invalid field errors, inline `인증요청` -> `재전송`, fake SMS notice, fake login banner | `802:12824` | **PASS** | `03-auth-phone-initial-light.png`<br>`04-auth-phone-validation-error-light.png`<br>`06-auth-phone-codesent-light.png`<br>`07-auth-phone-submit-fake-banner-light.png` | Intentionally replaces Figma's live OTP timer (`02:45`) and green SMS auto-fill helper with `DsFakeDataBanner("개발용: 실제 문자는 발송되지 않았어요")`. Minor cursor jump when typing across hyphen positions (see **M-02**). |
| **A-03** | **COM-01-B** ID/Password login: segmented mode switch, empty validation errors (`아이디를 입력해 주세요`, `비밀번호를 입력해 주세요`), password masking, fake login banner | `802:12828` / `802:12829` | **PASS** | `08-auth-id-initial-light.png`<br>`09-auth-id-validation-error-light.png`<br>`10-auth-id-submit-fake-banner-light.png` | Sample credentials (`baegot_avenue`) are not hardcoded as pre-filled state; user input is validated and displays fake-server banner upon submit. |
| **A-04** | **Signup Entry** (`회원가입` link): navigates to role-aware signup placeholder screen with back navigation and fake-server notice | N/A (Slice boundary) | **PASS** | `11-auth-signup-provider-light.png` | Clearly labels `"공간 제공자로 가입"` / `"창작자로 가입"` and blocks live submission honestly. |
| **P-01** | **HST-00** Provider Home (`내 공간`): `제공자` badge, 3-column summary stats (`공개 중`, `검수 중`, `대기 신청`), `공개 중` & `보완 요청` space cards, `새 공간 등록하기` CTA card | `802:13076` | **PARTIAL** | `12-provider-home-top-light.png`<br>`13-provider-home-bottom-light.png` | Shared bottom navigation bar intentionally omitted (owned by `02` common module; `onTabSelected` callback exposed). Card photo area uses emoji (`🏬`, `🖼️`) over gradient instead of Figma vector line art. Disabled buttons (`공간 수정`, `보완 내용 확인 후 재제출`) lack visual dimming (**M-01**). |
| **P-02** | **HST-01 (Step 1)** Space Registration — Basic Info (`공간명`, `도로명 주소`, `전용 면적`, `최대 수용 인원`), `0 / 50` counter, 4-step proof callout, step validation error | `802:13082` | **PASS** | `14-provider-reg1-initial-light.png`<br>`15-provider-reg1-validation-error-light.png` | Validates blank name (`"공간명을 입력해 주세요"`), >50 chars, blank address, and non-positive numeric area/capacity before advancing. |
| **P-03** | **REG-02 (Step 2)** Space Registration — Equipment (`포함`, `추가 비용`, `직접 준비`, `정보 없음`), requires at least one non-blank entry | `802:13083` | **PASS** | `16-provider-reg2-light.png` | `포함` row highlighted with `pointTint` + `point` border; pencil icon on right. Fixed `56.dp` row height is tight for `2.0x` font scale (**M-04**). |
| **P-04** | **REG-03 (Step 3)** Space Registration — Schedule & Price (`기본 요금`, `이용 가능 기간`, `가격 협의 받기` switch) | `802:13084` | **PASS** | `17-provider-reg3-light.png` | Calendar icon in `이용 가능 기간` is placed on the **left** (`leadingIcon`) whereas Figma (`802:13084`) places it on the **right** (`trailingIcon`). Label adds unit `"기본 요금 (1일, 원)"`. |
| **P-05** | **REG-04 (Step 4)** Space Registration — Ownership Proof (`제공 권한 증빙`), mock file attachment, validation if unattached | `802:13085` | **PASS** | `18-provider-reg4-empty-light.png`<br>`19-provider-reg4-attached-light.png` | Explicitly labels `"파일 추가 (모의)"` and `"모의 첨부 · 실제 업로드 없음 · 제공 권한 증빙"`. Uses solid `1.dp` border instead of Figma dashed border, and adds a `"삭제"` button on attached file card. |
| **P-06** | **REG-05 (Step 5)** Space Registration — Summary & Mock Submit (`검수 요청`, `첨부 자료 수정` -> jumps back to Step 4) | `802:13086` | **PASS** | `20-provider-reg5-summary-light.png`<br>`21-provider-home-after-reg-submit-light.png` | Displays live summary of entered draft, explicit local-only notice, adds new space in `검수 중` status (`검수 중` count increments `1 -> 2`), and shows snackbar `"검수 요청을 기기 안에서만 모의로 처리했어요"`. |
| **P-07** | **HST-03** Request List (`받은 신청`): filter tabs (`검토 전`, `예약 확정`, `자동 취소`), empty state per tab, navigates to `HST-04` on pending item tap | Provisional (No Figma node in v3 slice) | **PASS** | `22-provider-requests-pending-light.png`<br>`27-provider-requests-after-approve-light.png`<br>`28-provider-requests-confirmed-light.png`<br>`29-provider-requests-autocancelled-light.png` | Provisional layout is clean and functional; updates counts (`검토 전 0`, `예약 확정 1`, `자동 취소 2`) immediately after approval. |
| **P-08** | **HST-04** Request Review (`받은 신청 검토`): applicant header, space/period/price summary card, activity plan, `승인 전 확인` overlap warning (`2건 자동 취소`: `부분 겹침` / `전체 겹침`), explicit Approve & Reject confirmation dialogs (`AlertDialog`) with cancel leaving state unchanged | `802:13078` | **PASS** | `23-provider-review-top-light.png`<br>`24-provider-review-overlap-light.png`<br>`25-provider-review-reject-dialog-light.png`<br>`26-provider-review-approve-dialog-light.png` | Matches Figma closely. Tapping `거절` or `승인하기` opens `AlertDialog`; tapping `취소` leaves request pending; confirming `승인하기` transitions `r1` to `Confirmed` and `r2`/`r3` to `AutoCancelled`. Minor: omits `"전체 보기 >"` link next to `"활동 계획서"` (`707:3597`). |

---

## 3. Cross-Cutting Quality & Accessibility Matrix

| Category | Status | Evidence Screenshots | Summary of Findings |
| :--- | :---: | :--- | :--- |
| **Light / Dark Mode** | **FAIL** | `30-auth-role-dark.png`<br>`31-auth-phone-dark.png`<br>`32-provider-home-dark.png`<br>`33-provider-review-dark.png` | Surface, card, text, and button semantic colors (`DarkDsColors`) adapt properly, **but** untinted vector drawables with hardcoded `#111418` strokes (`provider_ic_back`, `provider_ic_bell`, `provider_ic_help`, `provider_ic_file`) and `ic_dasi_logo.xml` (`#1E2A3A`) become invisible against `#0E0F12` dark backgrounds (**H-01**). |
| **Large Font (`2.0x`)** | **PARTIAL** | `34-auth-role-font200.png`<br>`35-auth-phone-font200.png`<br>`36-provider-home-font200.png`<br>`37-provider-requests-font200.png`<br>`38-provider-review-font200.png`<br>`39-provider-reg1-font200.png` | Scrollable containers prevent unreachable CTAs, but fixed-width/height elements cause awkward wrapping (`자동\n취소\n0`, `받은 신청 검\n토`) and key-value text collision (`희망 기간2026.11.01...`) at `font_scale = 2.0` (**M-04**). |
| **48dp Touch Targets** | **PASS** | Verified via `uiautomator dump` across all screens | All interactive controls meet or exceed `48dp` (`132px` at `440dpi`): `TopBar` back button (`132x132px` / `48x48dp`), `DsPrimaryButton` (`52dp`), `DsSegmentedToggle` (`48dp`), `DsTextField` inline action (`minHeight = 48.dp`), `Btn` (`maxOf(height, 48).dp`), and `HST-03` filter tabs (`48dp`). |
| **IME & Window Insets** | **PARTIAL** | `05-auth-phone-ime-light.png` | `MainActivity` sets `adjustResize` and pins the bottom button above the IME cleanly (`05-auth-phone-ime-light.png`). `ProviderPreviewActivity` omits `adjustResize` in debug manifest, and `HomeScreen`/`RequestsScreen` `LazyColumn`s omit bottom navigation-bar inset padding (**M-03**). |
| **TalkBack / Semantics** | **FAIL** | Verified via `uiautomator dump` (`NAF="true"` warnings) | Unlabeled `EditText` nodes (`NAF="true"`), `selectable` used on non-toggle buttons (`checkable="true"`), unlabeled `TopBar` icons and `Switch` (`NAF="true"`), and no `heading()` semantics (**H-02**). |
| **Loading / Empty / Error States** | **PARTIAL** | `04-auth-phone-validation-error-light.png`<br>`09-auth-id-validation-error-light.png`<br>`15-provider-reg1-validation-error-light.png`<br>`27-provider-requests-after-approve-light.png` | Auth & Provider have loading indicators, field validation errors, error retry (`StateBox`), and `HST-03` empty state (`"검토 전 신청이 없어요"`). `HST-00` (`HomeScreen`) lacks an explicit empty state when `spaces` is empty (**M-05**). |
| **Live Backend Integration** | **UNVERIFIED** | `docs/orchestration/development-2026-10-26/api-read-check.json` | Backend `GET /api/v1/system/ping` and `/v3/api-docs` returned HTTP `404` on 2026-10-26. All reviewed flows run against in-memory mock repositories (`FakeAuthRepository`, `FakeProviderRepository`). |

---

## 4. Detailed Findings & Recommendations

### [H-01] High — Untinted `#111418` Vector Drawables Disappear in Dark Mode
- **Location**:
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:97` (`private fun Icon(@DrawableRes id: Int, size: Int) = Image(painterResource(id), null, Modifier.size(size.dp))`)
  - `feature-provider/src/main/res/drawable/{provider_ic_back.xml, provider_ic_bell.xml, provider_ic_file.xml, provider_ic_help.xml}` (hardcoded `android:strokeColor="#111418"`)
  - `feature-provider/src/main/res/drawable/{provider_ic_alert.xml, provider_ic_bell_small.xml, provider_ic_chat.xml, provider_ic_upload.xml}` (hardcoded light-mode semantic colors `#8A5A00`, `#A35000`, `#5A616B`)
  - `core-ui/src/main/res/drawable/ic_dasi_logo.xml` (hardcoded `#1E2A3A` on transparent background inside `DsAppIcon` which uses `c.bg` `#0E0F12` in Dark Mode)
- **Evidence**: `30-auth-role-dark.png`, `31-auth-phone-dark.png`, `32-provider-home-dark.png`, `33-provider-review-dark.png` (also noted as `"nightAssetsPending": true` in `provider-assembly.json`).
- **Impact**: In Dark Mode (`DarkDsColors.bg = #0E0F12`), `#111418` has a **1.03:1** contrast ratio, rendering the `TopBar` back button (`<`), home notification bell, registration help icon (`?`), and file attachment icon invisible to sighted users.
- **Recommendation**: Pass a `tint: Color = c.text` parameter to `Icon(...)` using `ColorFilter.tint(tint)` (or M3 `Icon`), map semantic icon tints (`c.warning`, `c.pointText`, `c.textSub`), and give `DsAppIcon` a light surface container or dark-mode-aware logo vector paths.

### [H-02] High — TalkBack Accessibility Defects (`NAF="true"` Inputs, `checkable` Action Buttons, Unlabeled Controls)
- **Location**:
  1. `core-ui/src/main/kotlin/com/dasisiheung/android/core/ui/Components.kt:91-135` (`DsTextField`) and `feature-provider/.../ProviderScreens.kt:462-486, 511-520` (`EquipRow`, `Field`): The visible field label is a separate sibling `Text(label)` above the input without semantic association. When a field has no placeholder (`IdLoginScreen` ID/Password fields, `RegisterScreen` Step 1 & Step 3 fields), `uiautomator dump` marks every `android.widget.EditText` as `NAF="true"` with `text=""` and `content-desc=""`.
  2. `core-ui/src/main/kotlin/com/dasisiheung/android/core/ui/Components.kt:59, 148` (`DsPrimaryButton`, `DsOutlineButton`): Uses `.selectable(selected = false, enabled = enabled, role = Role.Button, onClick = onClick)` instead of `.clickable(...)`. Accessibility hierarchy exposes `checkable="true" checked="false"`, causing TalkBack to announce `"선택 안 됨"` (Not selected) on standard buttons (`로그인`, `창작자로 시작하기`, `이전`).
  3. `feature-provider/.../ProviderScreens.kt:121, 148, 376, 421`:
     - `TopBar` back button (`line 121`) sets `onClickLabel = "뒤로"` and `contentDescription = null` on the icon, producing `NAF="true"` (`content-desc=""`).
     - `REG-03` `가격 협의 받기` `Switch` (`line 421`) is an standalone `Switch` with no `contentDescription` (`NAF="true"`) instead of applying `.toggleable(value = d.negotiable, role = Role.Switch, onValueChange = ...)` on the parent `Row`.
- **Recommendation**:
  - Replace `.selectable(selected = false, ...)` with `.clickable(enabled = enabled, role = Role.Button, onClick = onClick)` in `DsPrimaryButton` and `DsOutlineButton`.
  - Associate field labels with `BasicTextField` / `OutlinedTextField` via `Modifier.semantics { contentDescription = label }` (or pass `label` into `OutlinedTextField`).
  - Add `Modifier.semantics { contentDescription = "뒤로 가기" }` on the `TopBar` back button and merge row semantics on the `가격 협의 받기` toggle row.

### [M-01] Medium — Disabled Buttons in `ProviderScreens.kt` (`Btn`) Appear 100% Active Visually
- **Location**: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:105-116, 178, 198, 343`
- **Evidence**: `12-provider-home-top-light.png` (`공간 수정` button), `13-provider-home-bottom-light.png` (`보완 내용 확인 후 재제출` button).
- **Impact**: `Btn` disables click handling (`enabled = false`), but does not adjust background or text alpha/color when `!enabled`. In addition, on `HST-00` (`line 198`), `"보완 내용 확인 후 재제출"` passes `c.text` (`#111418`) as background instead of Figma's `#C93B2B` (`danger`) or a disabled surface token.
- **Recommendation**: Apply `.alpha(if (enabled) 1f else 0.45f)` (or disabled token colors) inside `Btn` when `!enabled`, and align `"보완 내용 확인 후 재제출"` color with Figma `802:13076` (`danger` `#C93B2B` with `onDanger` `#FFFFFF` when enabled, or dimmed when out-of-scope disabled).

### [M-02] Medium — Phone Number Auto-Formatting Cursor Jump During Continuous Input
- **Location**: `feature-auth/src/main/kotlin/com/dasisiheung/android/feature/auth/AuthViewModels.kt:41-43`, `core-ui/.../Components.kt:106`
- **Evidence**: `05-auth-phone-ime-light.png`, `06-auth-phone-codesent-light.png`
- **Impact**: `formatPhone` inserts `-` characters into the raw `String` state passed to `BasicTextField(value: String, onValueChange: (String) -> Unit)`. Because `String`-overload `BasicTextField` preserves the previous character index when the string length increases by 1 (hyphen insertion at index 3 and 8), fast continuous typing causes the cursor to fall behind the hyphen and transpose trailing digits (`01012345678` -> `010-1234-5867`).
- **Recommendation**: Store digits-only in `PhoneLoginUiState.phone` and apply a `VisualTransformation` with `OffsetMapping` in `DsTextField` (or manage `TextFieldValue` selection at the end when formatting).

### [M-03] Medium — `ProviderPreviewActivity` Missing `adjustResize` & Bottom Inset Padding on Lists
- **Location**:
  - `app/src/debug/AndroidManifest.xml:5` (`ProviderPreviewActivity` declaration)
  - `feature-provider/.../ProviderScreens.kt:64, 143, 258`
- **Impact**: `MainActivity` declares `android:windowSoftInputMode="adjustResize"`, whereas `ProviderPreviewActivity` omits it. Furthermore, `ProviderRoute` only applies `.statusBarsPadding()` on its root `Box` (`line 64`), and `HomeScreen` / `RequestsScreen` `LazyColumn`s use fixed `PaddingValues(16.dp)` without `WindowInsets.navigationBars.asPaddingValues()`, allowing scrolled items to overlap the system gesture bar.
- **Recommendation**: Add `android:windowSoftInputMode="adjustResize"` to `ProviderPreviewActivity` (and `.imePadding()` on `RegisterScreen`), and include bottom navigation bar insets in `LazyColumn` `contentPadding`.

### [M-04] Medium — Large Font (`2.0x`) Wrapping & Fixed-Height Container Issues
- **Location**:
  - `ProviderScreens.kt:179` (`받은 신청 검토` button wraps mid-word `검\n토` at `2.0x` font — `36-provider-home-font200.png`)
  - `ProviderScreens.kt:243-254` (`HST-03` filter chip `자동 취소 0` wraps into 3 vertical lines at `2.0x` font — `37-provider-requests-font200.png`)
  - `ProviderScreens.kt:521-525` (`KV` row on `HST-04` has no spacing/weight between key and value, causing `희망 기간2026.11.01 ~ 11.03` to collide with 0px gap — `38-provider-review-font200.png`)
  - `ProviderScreens.kt:465` (`EquipRow` uses fixed `.height(56.dp)` instead of `.heightIn(min = 56.dp)` with vertical padding)
- **Recommendation**: Use `Modifier.heightIn(min = 56.dp)` on `EquipRow`, make the `HST-03` filter chip row `horizontalScroll(rememberScrollState())`, and add `horizontalArrangement = Arrangement.spacedBy(12.dp)` + `TextAlign.End` on the value `Text` in `KV`.

### [M-05] Medium — Missing Empty State in `HST-00` (`HomeScreen`)
- **Location**: `feature-provider/.../ProviderScreens.kt:142-215`
- **Impact**: If `state.spaces` is empty, `HomeScreen` renders the 3-column summary bar (`0 / 0 / 0`) followed immediately by the `"새 공간 등록하기"` card with no empty-state explanation.
- **Recommendation**: Add an explicit empty-state card or message above `"새 공간 등록하기"` when `state.spaces.isEmpty()`.

### [L-01..L-05] Low — Minor Visual Differences vs. Figma v3 References
1. **L-01 (`COM-01-A` Field Label Typography)**: In Figma `802:12824`, field labels (`휴대폰 번호`, `인증번호 6자리`) use `12sp Medium textSub` (`#5A616B`), whereas `DsTextField` uses `13sp SemiBold text` (`#111418`, matching `COM-01-B` `v3/TextField`).
2. **L-02 (`HST-00` Card Thumbnail Illustrations)**: Figma `802:13076` uses monochrome vector line art for the storefront/gallery placeholders; `ProviderScreens.kt:162` uses centered emoji (`🏬`, `🖼️`) over the matching linear gradients (`01` / `02`).
3. **L-03 (`REG-03` Calendar Icon Position)**: Figma `802:13084` places the calendar icon on the right (`trailingIcon`) of `이용 가능 기간`; `ProviderScreens.kt:412` places it on the left (`leading = R.drawable.provider_ic_calendar`).
4. **L-04 (`REG-04` Upload Button Border & Subtext Wrapping)**: Figma `802:13085` uses a dashed `1.dp` border on `파일 추가`; `ProviderScreens.kt:440` uses a solid `1.dp` border (`Compose BorderStroke`). In `FileRow` (`19-provider-reg4-attached-light.png`), `"모의 첨부 · 실제 업로드 없음 · 제공 권한 증빙"` wraps onto a second line (`증\n빙`).
5. **L-05 (`HST-04` Minor Details)**: Figma `802:13078` includes a `"전체 보기 >"` link next to the `"활동 계획서"` section title (`707:3597`), a `1.dp` top divider line (`border-t line`) above the bottom CTA bar (`707:3625`), and `#F1E3B8` (`warning-line`) divider inside the overlap list (`ProviderScreens.kt:326` uses `c.line`).

---

## 5. Screenshot Evidence Index (`docs/orchestration/development-2026-10-26/ui-review/`)

### Auth (`MainActivity` — Light Mode, `1.0x` Font)
- `01-auth-role-creator-light.png`: `COM-00` Role selection (`창작자` selected by default, Figma `802:12876`)
- `02-auth-role-provider-light.png`: `COM-00` Role selection (`공간 제공자` selected, Figma `812:2488`)
- `03-auth-phone-initial-light.png`: `COM-01-A` Phone login initial state (Figma `802:12824`)
- `04-auth-phone-validation-error-light.png`: `COM-01-A` Empty submit validation errors
- `05-auth-phone-ime-light.png`: `COM-01-A` Soft keyboard (IME) open — bottom CTA bar pinned above IME
- `06-auth-phone-codesent-light.png`: `COM-01-A` After tapping `인증요청` (`재전송` + fake SMS banner)
- `07-auth-phone-submit-fake-banner-light.png`: `COM-01-A` After tapping `로그인` with 6-digit OTP (fake auth server banner)
- `08-auth-id-initial-light.png`: `COM-01-B` ID login initial state (Figma `802:12828` / `802:12829`)
- `09-auth-id-validation-error-light.png`: `COM-01-B` Empty submit validation errors
- `10-auth-id-submit-fake-banner-light.png`: `COM-01-B` After entering `baegot_avenue` + password and tapping `로그인`
- `11-auth-signup-provider-light.png`: Signup entry placeholder screen (`공간 제공자로 가입`)

### Provider (`ProviderPreviewActivity` — Light Mode, `1.0x` Font)
- `12-provider-home-top-light.png`: `HST-00` Provider Home top (`공개 중` card, Figma `802:13076`)
- `13-provider-home-bottom-light.png`: `HST-00` Provider Home scrolled (`보완 요청` card + `새 공간 등록하기` card)
- `14-provider-reg1-initial-light.png`: `HST-01` Registration Step 1 (`기본 정보`, Figma `802:13082`)
- `15-provider-reg1-validation-error-light.png`: `HST-01` Step 1 empty submit validation error (`공간명을 입력해 주세요`)
- `16-provider-reg2-light.png`: `REG-02` Registration Step 2 (`비품`, Figma `802:13083`)
- `17-provider-reg3-light.png`: `REG-03` Registration Step 3 (`일정·요금`, Figma `802:13084`)
- `18-provider-reg4-empty-light.png`: `REG-04` Registration Step 4 empty (`증빙`, Figma `802:13085`)
- `19-provider-reg4-attached-light.png`: `REG-04` Step 4 with mock proof file attached (`임대차계약서.pdf`)
- `20-provider-reg5-summary-light.png`: `REG-05` Registration Step 5 summary (`제출`, Figma `802:13086`)
- `21-provider-home-after-reg-submit-light.png`: `HST-00` After mock registration submit (`검수 중 2` + snackbar)
- `22-provider-requests-pending-light.png`: `HST-03` Request List (`검토 전 3`, provisional screen)
- `23-provider-review-top-light.png`: `HST-04` Request Review top (`홍길동 · 창작자`, Figma `802:13078`)
- `24-provider-review-overlap-light.png`: `HST-04` Request Review scrolled (`승인 전 확인` overlap warning box)
- `25-provider-review-reject-dialog-light.png`: `HST-04` Reject confirmation `AlertDialog` (`이 신청을 거절할까요?`)
- `26-provider-review-approve-dialog-light.png`: `HST-04` Approve confirmation `AlertDialog` (`이 신청을 승인할까요?`)
- `27-provider-requests-after-approve-light.png`: `HST-03` After confirming approval (`검토 전 0` empty state + snackbar)
- `28-provider-requests-confirmed-light.png`: `HST-03` `예약 확정 1` tab (`홍길동 · 창작자`)
- `29-provider-requests-autocancelled-light.png`: `HST-03` `자동 취소 2` tab (`김OO`, `박OO` auto-cancelled)

### Dark Mode & Large Font (`2.0x`) Verification
- `30-auth-role-dark.png`: `COM-00` Role selection in Dark Mode (`ic_dasi_logo.xml` low contrast `#1E2A3A` on `#0E0F12`)
- `31-auth-phone-dark.png`: `COM-01-A` Phone login in Dark Mode
- `32-provider-home-dark.png`: `HST-00` Provider Home in Dark Mode (`provider_ic_bell` `#111418` invisible on `#0E0F12`)
- `33-provider-review-dark.png`: `HST-04` Request Review in Dark Mode (`provider_ic_back` `#111418` invisible on `#0E0F12`)
- `34-auth-role-font200.png`: `COM-00` Role selection at `font_scale = 2.0`
- `35-auth-phone-font200.png`: `COM-01-A` Phone login at `font_scale = 2.0`
- `36-provider-home-font200.png`: `HST-00` Provider Home at `font_scale = 2.0` (`받은 신청 검\n토` wrap)
- `37-provider-requests-font200.png`: `HST-03` Request List at `font_scale = 2.0` (`자동\n취소\n0` chip wrap)
- `38-provider-review-font200.png`: `HST-04` Request Review at `font_scale = 2.0` (`희망 기간` key-value collision)
- `39-provider-reg1-font200.png`: `HST-01` Registration Step 1 at `font_scale = 2.0`
