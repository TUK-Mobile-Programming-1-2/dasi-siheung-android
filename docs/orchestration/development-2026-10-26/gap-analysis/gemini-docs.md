# Lee Woojin Android Scope Gap Analysis & Blocker Review

- **Reviewer**: Antigravity (Gemini 3.8 Flash), Docs-vs-Android Gap and Blocker Reviewer
- **Target Scope**: Lee Woojin's Android development responsibilities: `01 Auth/Onboarding`, `06 Provider` (including provider chat `HST-06/07` and `NOTI-02`). *(Note: 08 Admin Web is managed in a separate repository).*
- **Primary References**:
  - `docs/orchestration/development-2026-10-26/frontend-definition.txt` (Google Docs snapshot modified 2026-10-25)
  - `docs/orchestration/requests.md` & `docs/orchestration/development-2026-10-26/work-plan.md`
  - `.references/backend/.../openapi3.yaml` & `docs/integration/evidence/`
  - Current Android codebase in `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android` (`app/`, `core-ui/`, `core-data/`, `feature-auth/`, `feature-provider/`)

---

## Part A. Requirements, Rules, and Screens Breakdown

### 1. Scope: 01 Auth & Onboarding (`COM-00`, `COM-01`, `AUTH-*`, `PERM-*`, `SYS-*`)

| Screen / Requirement / Rule | Description & Policy | Current Implementation Status | Code Evidence & Gap Details |
|---|---|---|---|
| **COM-00 Splash Screen** | App startup icon (`v3/AppIcon`), branding display, automatic transition after 1.5~2s. | **Missing** | `MainActivity.kt` routes define `ROLE`, `PHONE`, `ID`, `SIGNUP`. No splash route or animation exists. |
| **COM-00 First-Run Role Selection** | Initial selection of Creator vs Space Provider (`COM-00 첫 실행`). Saves choice once. Account type is immutable post-selection. | **Done (Fake/Local Store)** | Implemented in `feature-auth/.../AuthScreens.kt:RoleSelectionScreen`. Role persisted via `OnboardingRepository` in DataStore. UI includes custom selection cards and dynamic start CTA. |
| **COM-01-A Phone OTP Login** | Phone number input with 010 formatting, SMS OTP request (3-min countdown timer, resend button), 6-digit OTP verification. | **Done (Fake Auth)** | Implemented in `PhoneLoginScreen`. Formats phone via `PhoneHyphens`, runs timer in `PhoneLoginViewModel`. Uses `FakeAuthRepository` with clear notice that no actual SMS is dispatched. |
| **COM-01-B ID/Password Login** | ID and password login, segmented switch between Phone and ID tabs, forgot password link. | **Done (Fake Auth)** | Implemented in `IdLoginScreen`. Password masked via `PasswordVisualTransformation`. `DsSegmented` enables tab switching. Returns `AuthResult.Unavailable` via `FakeAuthRepository`. |
| **COM-01-C~F Signup 3 Steps (Creator)** | Step 1 (terms agreement), Step 2 (phone verification & account info), Step 3 (profile setup). | **Missing** | `SignupEntryScreen` is currently an entry placeholder stating "가입 3단계 화면은 Figma 확인 후 구현 예정". |
| **COM-01-C-Host ~ F-Host Signup (Provider)** | Provider-specific signup steps. Carried out with provider role fixed from initial COM-00 selection. | **Missing** | Only the role title is dynamically adjusted in `SignupEntryScreen`. Multi-step signup form and business info fields are not implemented. |
| **AUTH-* Errors & Password Reset** | Specific error screens (e.g., "AUTH 인증번호 불일치"), password reset flow. | **Missing** | `MainActivity.kt:82` sets `onForgotPassword = {}`. Dedicated error screens and password reset routes/viewmodels are absent. |
| **PERM-01/02 First-Run Permission Guide** | Notification permission followed by Location permission guidance after signup. Provider asks only for Notification. | **Missing** | Not implemented in `feature-auth` or `app`. |
| **SYS-OtherDevice (Single Device Policy)** | Account allows only 1 device logged in at a time. Server invalidates older session when a new device logs in; old device displays logout notice. | **Missing** | Requires backend session management and token invalidation receiver; no client handling exists yet. |
| **Pre-login Navigation Rules** | Pre-login screens have NO bottom tab bar. Back button navigates between login methods. Signup entry provides "유형 바꾸기" to return to COM-00 role selection. | **Done** | Pre-login graph in `MainActivity.kt` has no bottom bar. `onChangeRole` pops to COM-00 (`Routes.ROLE`). |
| **Post-login Navigation Rule** | Upon login success: Creator navigates to Home (`USR-01`), Provider navigates to My Space (`HST-00`). | **Missing** | `PhoneLoginViewModel` and `IdLoginViewModel` only trigger local simulated states (`AuthResult.Unavailable`). No post-login navigation graph or routing to `HST-00` / `USR-01` exists in `MainActivity.kt`. Provider UI is only reachable via debug `ProviderPreviewActivity`. |
| **Account Rules** | Password policy (8~20 chars, letters+numbers+special chars, distinct from ID). No guest browsing (둘러보기 없음, no close button on login). Required terms (14+, Service, Privacy, Location). | **Partly Implemented** | Password policy regex and terms validation are partially covered in `AuthValidationTest.kt`, but UI validation and terms checkboxes (`v3/AgreeTerms`) are missing in login/signup screens. |

---

### 2. Scope: 06 Provider Core (`HST-00` ~ `HST-04`, `REG-01` ~ `REG-05`)

| Screen / Requirement / Rule | Description & Policy | Current Implementation Status | Code Evidence & Gap Details |
|---|---|---|---|
| **HST-00 My Spaces (내 공간)** | Provider home screen. Summary stats (Public / Reviewing / Pending requests), registered spaces list, status badges, fix reason banner, empty state, "새 공간 등록하기" dashed CTA card. | **Done (Mock Data)** | Implemented in `feature-provider/.../ProviderScreens.kt:HomeScreen`. UI fidelity matches v3 design (stats container, dashed border, space card). Uses `FakeProviderRepository`. |
| **HST-01 / REG-01~05 Space Registration (5 Steps)** | 5-step registration wizard: <br>1. 기본 정보 (Name ≤50, Address, Area ㎡, Capacity 명)<br>2. 비품 (Included, Extra, Bring, Unknown inline rows)<br>3. 일정·요금 (Daily rate, period, price negotiation switch)<br>4. 증빙 (Lease contract PDF, site photos, upload CTA)<br>5. 제출 (Draft summary check, submit CTA). | **Done (Local Simulation)** | Implemented in `RegisterScreen`. Includes step progress bar, field validations (`SpaceDraft.stepError`), formatted units (`NumberUnitTransformation`), and draft review. Local simulation only; no backend upload. |
| **Registration In-Memory Save Rule** | "임시저장하고 나가기" button on Step 1. | **Partly Implemented** | `ProviderViewModel.saveDraftAndExit()` clears the register screen and warns via toast that draft is lost if app process terminates. No durable DataStore/Room draft storage. |
| **HST-02 Edit Space & Visibility Control** | Edit space details, toggle public/hidden status, and resubmit after fix request (`보완 요청 사유 확인 후 재제출`). | **Missing** | Buttons in `SpaceCard` ("공간 수정", "보완 내용 확인 후 재제출") are explicitly rendered with `enabled = false` (`ProviderScreens.kt:258, 269`). |
| **HST-03 Received Requests (받은 신청)** | List of received creator requests with 3 status tabs: "검토 전" (Pending), "예약 확정" (Confirmed), "자동 취소" (AutoCancelled) with badge counts and filter selection. | **Partly Implemented (Provisional)** | Implemented in `RequestsScreen`. Code is functional with local tab filtering, but source header explicitly marks it as **UNVERIFIED provisional layout** because no confirmed Figma v3 node was observed. |
| **HST-04 Review / Approve / Reject Request** | Request inspection (applicant, activity, dates, agreed price, expandable activity plan). "승인 전 확인" conflict logic: checks against confirmed bookings (blocks approval) and pending overlapping requests (warns of auto-cancellation). Approve/Reject confirmation dialogs. | **Done (Mock Logic)** | Implemented in `ReviewScreen`. Conflict computation functions `conflictsOf()` and `confirmedOverlap()` faithfully enforce the business contract. Confirmation dialogs use M3 scrim and guarded VM actions. |

---

### 3. Scope: 06 Provider Extensions & Secondary Screens (`HST-05` ~ `HST-11`, `NOTI-02`)

| Screen / Requirement / Rule | Description & Policy | Current Implementation Status | Code Evidence & Gap Details |
|---|---|---|---|
| **HST-05 Provider My Page** | Provider profile overview, space count, operating info, account management navigation. | **Missing** | In the Docs, 02 Common screens were reassigned to Kim Yeji, but provider My (`HST-05`) is listed under 06 Provider. Not implemented in `feature-provider`. |
| **HST-06 Provider Chat List** | 1:1 conversation list from creators regarding space inquiries/applications. | **Missing** | Not implemented in `feature-provider`. |
| **HST-07 Provider Chat Room & CHAT-Offer** | 1:1 chat room with creator, space context bar at top, price proposal card/action (`CHAT-Offer`). | **Missing** | Only an external callback contract `onOpenChat: (requestId: String) -> Unit` exists in `ProviderRoute` (`ProviderScreens.kt:75, 324`). |
| **HST-08 Confirmed Booking Detail & Usage Completion** | Detail view for confirmed bookings. Inspection of site restoration photos submitted by creator. "이용 완료" confirmation button which triggers the creator review request (14-day limit). | **Missing** | Not implemented in `feature-provider`. |
| **HST-09 Auto-Cancelled Request Detail** | Dedicated view explaining why an application was auto-cancelled (e.g. date overlapped with an approved reservation). | **Missing** | Displayed only as an item in the `HST-03` AutoCancelled list tab; dedicated detail screen is absent. |
| **HST-10 Available Dates Management** | Calendar-based management of bookable vs blocked dates for a space. | **Missing** | `RegisterScreen` currently uses free-text input ("이용 가능 기간", `ProviderScreens.kt:465`). No calendar picker or date range manager exists. |
| **NOTI-02 Provider Notification Inbox** | Notification box accessible via the bell icon on HST-00 top bar. Displays alerts for new applications, cancellations, review approvals, etc. | **Missing** | Bell icon is rendered in `HomeScreen` top bar (`ProviderScreens.kt:183`), but has no click handler or notification screen. |
| **HST-11 Provider Settings & Account Switch** | Provider settings page and account switch confirmation modal ("계정 전환"). | **Missing (Owned by Kim Yeji)** | Document §개요·담당 reassigns settings and account switch to Kim Yeji (02 Common). |

---

### 4. Cross-Cutting Design & Architectural Rules

| Rule / Requirement | Docs Specification | Current Implementation Status | Code Evidence & Gap Details |
|---|---|---|---|
| **Provider 4-Tab Bar Structure** | Opaque bottom navigation bar: 내 공간 \| 받은 신청 \| 채팅 \| 마이. 56×32 point-tint pill indicator for selected tab. Height 64dp. | **Partly Implemented (Seam Only)** | Per Docs line 567, Kim Yeji builds the shared component. `feature-provider` defines `ProviderTab` enum and exposes `onTabSelected` callback, but draws no bottom bar itself. |
| **Loading Policy: Skeleton & 300ms Rule** | If data loads in <300ms, draw immediately without skeleton. If >300ms, display `v3/Skeleton` (Line, Box, Circle, SpaceCard, ListRow) with 1.2s shine sweep. Spinner used ONLY for submit actions. | **Missing** | `ProviderScreens.kt:162` uses a `CircularProgressIndicator` spinner for screen loading (`StateBox`). `core-ui` has no Compose implementation for `v3/Skeleton`, and no 300ms delay gate is implemented. |
| **List Lazy Loading & Paging 20/3 Rule** | Fetch 20 items per page; prefetch next page when 3 items remain from bottom. Show 1 skeleton card at list end during prefetch (`Paging 3 + LazyColumn`). | **Missing** | `LazyColumn` in `HomeScreen` and `RequestsScreen` uses hardcoded in-memory mock lists. No `androidx.paging:paging-compose` integration or prefetch logic. |
| **Error Code Branching (`error.code`)** | Backend returns `{success:false, error:{code, message, fieldErrors}}`. Client must branch on `error.code` (`INVALID_INPUT`, `UNAUTHORIZED`, `FORBIDDEN`, `RESOURCE_NOT_FOUND`, etc.). | **Missing** | Current data layer uses local mock exceptions and `AuthResult.Unavailable`. No Retrofit network adapter or `error.code` parser is connected. |
| **COM-404 / Missing Screen Handling** | Display `COM-404` error screen with "홈으로 가기" and "이전 화면으로" buttons when encountering deleted spaces, invalid deep links, or missing routes. | **Missing** | No `COM-404` composable exists in `feature-auth`, `feature-provider`, or `core-ui`. |
| **Light & Dark Mode Support** | All screens support system, light, and dark modes using `v3 · 야놀자형` token pairs. | **Done (Implemented Screens)** | `Theme.kt` implements `LightDsColors` and `DarkDsColors` mapped into `MaterialTheme` and `LocalDsColors`. Implemented screens in auth and provider render correctly across both themes. |
| **Scrim Rule (45% Black & Tap to Dismiss)** | Bottom sheets and confirmation dialogs must have a 45% black scrim (`color/scrim`) and close when tapping outside. | **Done (Dialogs)** | `HST-04` approval/rejection dialogs use M3 `AlertDialog`, which provides the standard dim scrim and tap-outside dismiss behavior. |
| **Touch Targets & Typography Standards** | Minimum touch target 48dp (icon buttons ≥44dp), main CTA button height 52dp (radius 14dp), text styles following `v3/*` (minimum 12px, Noto Sans KR), WCAG AA contrast. | **Done** | `Components.kt` and `ProviderScreens.kt` adhere to 48dp minimum click targets (e.g. `heightIn(min = 48.dp)`), 52dp CTA buttons, and Noto Sans typography. |

---

## Part B. Dependencies and Blockers: What We Must Wait For

The table below identifies every critical dependency outside Lee Woojin's single-writer boundary, detailing what is needed and who owns it.

| Blocker / Dependency | Specific Deliverable or Contract Needed | Dependency Owner | Impact on Lee Woojin's Android Scope |
|---|---|---|---|
| **Backend Base URL & Deployment** | Restored deployment URL and working health/ping endpoint. (Current Cloudtype URL returns HTTP 404 for `/api/v1/system/ping` and `/v3/api-docs`). | **Backend / DevOps (원종우)** | Blocks all live remote network integration tests; keeps Android on mock repositories. |
| **Authentication & Session Contract** | Tested OpenAPI specs for: <br>1. SMS OTP request & verification (TTL, resend timeout, max attempts, format)<br>2. ID/Password login & session tokens (JWT: Access 30m, Refresh 14d)<br>3. 1-device enforcement & session termination (`SYS-OtherDevice`)<br>4. Password reset endpoint (`AUTH-*`). | **Backend (원종우)** | Blocks implementation of real login/signup flows, session interceptors, and `SYS-OtherDevice` handler. |
| **Space Management Contracts (`HST-00~02`, `REG`)** | OpenAPI specs for: <br>1. Provider space list & detail (`GET /api/v1/provider/spaces`)<br>2. 5-step registration submission (`POST /api/v1/provider/spaces`)<br>3. Space modification & visibility toggle (공개/숨김)<br>4. Resubmission after fix request. | **Backend (원종우)** | Blocks real space CRUD, persistent draft saving, and enabling the disabled buttons in `SpaceCard`. |
| **File & Photo Upload Pipeline** | Upload mechanism for space photos and ownership proof documents (PDF/images): presigned URL vs multipart upload, size/type constraints, and access permissions. | **Backend (원종우)** | Blocks actual file/image transmission in `REG-04` (currently local mock simulation). |
| **Application & Approval Contracts (`HST-03, 04, 08`)** | OpenAPI specs for: <br>1. Received application list with status filtering & paging (`GET /api/v1/provider/applications`)<br>2. Application review detail (`GET /.../{id}`)<br>3. Atomic approval endpoint with automatic cancellation of overlapping requests<br>4. Rejection endpoint (`POST /.../reject`)<br>5. Usage completion confirmation (`POST /.../complete`). | **Backend (원종우)** | Blocks live application handling; currently running on local `FakeProviderRepository` simulation. |
| **Chat & Price Negotiation API (`HST-06, 07`)** | Protocol and schemas for 1:1 chat (WebSocket/STOMP vs REST polling) and the price negotiation contract (`CHAT-Offer`). | **Backend (원종우)** | Blocks implementation of provider chat screens (`HST-06/07`); currently only an empty callback seam exists. |
| **Provider Notifications (`NOTI-02`)** | FCM push integration specification and notification history API (`GET /api/v1/notifications`). | **Backend (원종우)** | Blocks the provider notification inbox (`NOTI-02`). |
| **Shared Bottom Navigation Bar** | Common `M3 NavigationBar` component supporting creator 5-tab and provider 4-tab configurations with the point-tint pill indicator. | **Frontend Partner (김예지 - 02 Common)** | Required for hosting the provider flow inside the production app shell rather than standalone `ProviderPreviewActivity`. |
| **Account Switch & Common Settings (`HST-11`)** | Settings page with screen mode switch, account management, and the "계정 전환" modal dialog to switch between Creator and Provider accounts. | **Frontend Partner (김예지 - 02 Common)** | Required for users to navigate between Creator and Provider modes. |
| **Post-Login Coordinator / Navigation Shell** | Main app graph routing users to `USR-01` (Creator) or `HST-00` (Provider) upon authenticated session establishment. | **Frontend Partner (김예지 - 02 Common)** | `MainActivity.kt` currently only hosts pre-login; full app container navigation must be assembled. |
| **Figma Node: `HST-03` Received Requests** | Verified Figma v3 frame for the received requests list across the 3 status tabs. | **UI/UX Designer** | Current `RequestsScreen` is an unverified provisional layout based on text specs. |
| **Figma Nodes: `HST-06/07`, `HST-08`, `NOTI-02`** | High-fidelity v3 frames for Provider Chat with `CHAT-Offer`, Confirmed Booking Detail with site completion photos, and Provider Notification Inbox. | **UI/UX Designer** | Required before implementing these secondary provider screens to prevent rework. |
| **Icon & Asset Vector Production** | Monochrome vector drawable assets (`.xml` / clean vector `.svg`) for dark/light tinting. | **UI/UX Designer** | Existing provider icons are customized SVGs; official production vector drawables are needed. |
| **Figma Ambiguity Resolution: TextField Label** | Formal decision on `v3/TextField` label typography (12sp Caption vs 13sp Label). | **UI/UX Designer** | Inconsistency between design specs and component implementation. |
| **Production Key & Keystore Config** | 1. Verified backend base URL<br>2. Kakao Map SDK Native App Key & Release Keystore Keyhash<br>3. `google-services.json` for Firebase Analytics & FCM. | **Project Lead / DevOps (이우진 / 원종우)** | Required for production builds, Maps SDK authorization, and analytics/push integration. |
| **Public Legal URLs** | Publicly accessible HTTPS URLs for Terms of Service and Privacy Policy (`SET-10`). | **Project Lead / Product Owner** | Required for clickable legal links on login and signup screens. |

---

## Part C. Summary of Implementation Health

1. **Architecture & Foundation**:
   - The modular architecture (`core-ui`, `core-data`, `feature-auth`, `feature-provider`) cleanly separates concerns and adheres to the single-writer boundary.
   - Design tokens (`LightDsColors`, `DarkDsColors`, `DsType`, `DsRadius`) accurately reflect Figma v3 specifications.
2. **Current Strengths**:
   - High-fidelity UI implementation for the critical entry paths (`COM-00` role selection, `COM-01-A/B` login, `HST-00` provider home, `HST-01` 5-step registration wizard, and `HST-04` request review).
   - Solid local domain logic (e.g. `conflictsOf`, `confirmedOverlap`, `stepError`, `formatPhone`).
   - Strict adherence to truth in UI reporting: clearly marked fake data banners (`DsFakeDataBanner`) preventing false claims of live backend integration.
3. **Primary Action Items (Once Dependencies Clear)**:
   - Implement `v3/Skeleton` in `core-ui` and replace spinners to fulfill the 300ms loading / Paging 20/3 rules.
   - Wire backend API models once the backend deploys authenticated endpoints beyond `ping`.
   - Integrate with Kim Yeji's shared bottom navigation bar upon receipt.
