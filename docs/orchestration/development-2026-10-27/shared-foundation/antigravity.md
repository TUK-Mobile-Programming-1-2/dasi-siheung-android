# Independent Foundation Adoption and UX Review for Kim Yeji User Development

- **Reviewer:** test Antigravity (Gemini), task `task_170f325196fa` / dispatch `ctx_d13644d8b9e0`.
- **Scope:** Technical adoption review of `core-ui` and `core-data` reusable foundations, evaluation of Codex's proposed core-only local handoff bundle, and UX/accessibility gap analysis for Kim Yeji's upcoming user-side development.
- **Review Boundary & Limitations:** This document is an independent static source and adoption review. It does not constitute live Figma synchronization, runtime emulator execution, or official measured accessibility certification.
- **Branch & Workspace Integrity:** The `test` worktree uncommitted password recovery work is preserved separately. Branches `origin/user` (`f4f53d8`) and `integration` (`e734e0a`) remain untouched. Full committed auth, provider, and developer tooling in `test` are outside the core-only scope. PR5 (`test` -> `integration`) represents Lee Woojin's full feature proposal and is not a core-only baseline; it must not be merged into `user` today, though future full integration in `integration` remains possible after reviewed assignment and joint verification.

---

## 1. Executive Summary & Ownership Boundaries

The latest authoritative assignment (modified in Google Docs on 2026-10-25 and recorded in `frontend-ownership.md`) divides frontend responsibilities as follows:

| Developer | Scope & Features Owned | Key Responsibilities |
|:---|:---|:---|
| **Kim Yeji** | **02 Common Screens**<br>**Shared Bottom Navigation Bar**<br>**03–05 User Screens** | My Page (`COM-05`), Settings, Common Chat List, Report Screen, System/Permission Dialogs, Shared Bottom Navigation Bar, Space Exploration & Usage Application (`03` incl. USR-02 Map Search), Local Community (`04`), and Creator My Activities (`05`). |
| **Lee Woojin** | **01 Auth & Onboarding**<br>**06 Provider Screens**<br>**08 Admin Web**<br>**COM-404** | Login (Phone / ID), Signup (C~F), Password Recovery, Provider Management (Space Registration, Host Dashboard, Booking Review / Auto-cancellation), Admin Web, and COM-404 Not Found screen. |
| **Shared Foundation** | **`core-ui`** & **`core-data`** | Shared design tokens, primitive UI components, networking envelope, and base data store interfaces. |

**Current Dilemma:** `origin/user` lacks the multi-module Gradle scaffold. Merging `test` cannot bring uncommitted working files by Git definition; furthermore, merging `test` into `user` would pull in committed auth and provider feature modules, debug entry points, and developer tooling that are outside Kim Yeji's core-only needs.

**Antigravity Verdict:** Codex's proposal for a **deterministic, core-only local bundle** (containing root Gradle configuration, version catalog, wrapper, `core-ui`, and `core-data`) is the safest and cleanest handoff vehicle. It provides an immediate building foundation while preserving strict module boundaries and zero repository mutations.

---

## 2. Reusability Analysis: Baseline Primitives in `core-ui` and `core-data`

Kim Yeji can import baseline primitives from `core-ui` and `core-data` as starting reusable assets. These components provide initial structure, though they represent baseline seeds rather than an exhaustive or fully certified design system:

### A. `core-ui` Design Tokens & Primitive Components
1. **`Theme.kt` (`DasiTheme`, `DsColors`, `DsRadius`):**
   - `LightDsColors` and `DarkDsColors`: Initial semantic tokens for `bg`, `surface`, `surfaceRaised`, `text`, `textSub`, `line`, `lineStrong`, `point`, `pointTint`, `pointText`, `onPoint`, `star`, `danger`, `success`, `toastBg`, and `scrim`.
   - `DsRadius`: Baseline corner radii (`sm = 14.dp`, `card = 18.dp`, `field = 10.dp`).
   - `DasiTheme`: Composition local bridge providing `LocalDsColors` and mapping custom tokens into Material 3 `MaterialTheme.colorScheme`.
2. **`Components.kt` (Primitive Widgets):**
   - `DsPrimaryButton`: Main action button with built-in disabled state (`alpha = 0.4f`), minimum 52dp height, and circular progress loading indicator.
   - `DsOutlineButton`: Secondary action button with minimum touch target sizing.
   - `DsTextField`: Text input field with label, placeholder, error message handling, 1.5dp active focus border, red error border (`errorBorder = true`), and trailing action slot.
   - `DsSegmented`: Two- or three-way pill-shaped segmented tab toggle (`v3/Segmented`).
   - `DsFakeDataBanner`: Standardized alert banner for labeling prototype mock data.
   - `DsAppIcon`: Standard 56dp app logo container.
   - `NumberUnitTransformation`: Visual transformation formatting numbers with commas and units (e.g. `30000` -> `"30,000원"`, `80` -> `"80㎡"`).

### B. `core-data` Contracts & Utilities
1. **`Auth.kt` (Common Enums & Utilities):**
   - `UserRole` (`CREATOR`, `PROVIDER`): The unified role enum required for role-based navigation and branching.
   - `RoleStore` interface & `OnboardingRepository`: Plaintext DataStore persistence for the first-run user role preference.
   - `AuthValidation`: Utility methods for Korean mobile phone normalization (`010-XXXX-XXXX`), 6-digit OTP string format checking (`isOtp`, which checks format only, not identity verification), password complexity checking (8–20 characters mixing letters, digits, and symbols), and display formatting.
2. **`System.kt` (Networking Foundation):**
   - `ApiResponse<T>`: Standard backend envelope (`{ success: Boolean, data: T? }`).
   - `SystemRepository` & `Ping`: System health check endpoint with finite timeouts (connect 10s, read 10s, call 15s).
   - `PingFailure`: Sanitized, typed error classifications (`NETWORK`, `HTTP`, `UNEXPECTED_RESPONSE`) that exclude raw response bodies and stack traces.

---

## 3. Ownership & Anti-Duplication: What Kim Yeji Owns

To avoid architectural erosion and duplicate implementations, Kim Yeji must own and implement the following in her own module (`:feature-user` or `:feature-common`), rather than duplicating or importing from `feature-auth` or `feature-provider`:

1. **Shared Bottom Navigation Bar:**
   - **Ownership:** Kim Yeji owns the canonical bottom navigation component.
   - **Specification:**
     - **Creator bottom bar (5 tabs):** 홈 (`home`) / 동네생활 (`community`) / 대화방 (`chat`) / 내 활동 (`activity`) / 마이 (`my`).
     - **Provider bottom bar (4 tabs):** 내 공간 (`spaces`) / 받은 신청 (`requests`) / 채팅 (`chat`) / 마이 (`my`).
   - **Boundary:** Neither `feature-auth` nor `feature-provider` implements a global bottom bar (`feature-provider` currently exposes an internal callback `onTabSelected`). Kim Yeji must build the canonical bar.
2. **02 Common Screens:**
   - My Page (`COM-05`), Account Settings, Common Chat List, Report flow, and Permission guides belong to Kim Yeji.
   - She must NOT couple to `feature-provider`'s internal `ReviewScreen` or host settings.
3. **03–05 User Feature Screens:**
   - `03`: Space Exploration & Usage Application (Space Discovery list, Space Detail, Usage Application form, and USR-02 Map Search).
   - `04`: Local Community.
   - `05`: Creator My Activities.
   - **USR-02 Map Scope:** Kakao Map integration for searching and browsing rental spaces is Kim Yeji's scope. The `MapCheckActivity` in `app/src/debug` is an isolated developer diagnostic tool and must not be confused with the production user map screen.
4. **Scaffolding Anti-Pattern:**
   - In `feature-auth`, `AuthScaffold` and `SignupScaffold` are private to the auth module. Kim Yeji should create her own user-centric scaffold (`UserScaffold` supporting TopAppBar and BottomBar) or propose a generalized layout scaffold in `core-ui`.
   - Do NOT duplicate button, textfield, or color definitions in user modules; consume them directly from `core-ui`.

---

## 4. Design System, UX, and Accessibility Gaps

Antigravity identifies the following concrete gaps in the current `core-ui` foundation that Kim Yeji and the orchestra must be aware of:

1. **Missing Noto Sans KR `FontFamily` Binding:**
   - `Theme.kt` currently defines `DsType` styles using system default fonts (`TextStyle(fontSize = ..., fontWeight = ...)`).
   - **Impact:** Google Docs explicitly specifies **Noto Sans KR**. Without bundled font assets or a downloadable font configuration, typography rendering will vary across Android OEM devices. Glyph heights and letter spacing may shift layouts.
   - **Recommendation:** Do not block initial handoff on this, but track font asset integration into `core-ui/src/main/res/font/` as a release hardening requirement.
2. **Typography Scale Coverage (8 vs 17 styles):**
   - `DsType` currently provides 8 basic text styles (`display`, `title`, `heading`, `body`, `bodyMedium`, `label`, `caption`, `captionMedium`).
   - Figma v3 typography defines 17 text styles. Kim Yeji should be prepared to extend `DsType` additively if user discovery layouts require finer typographical distinctions.
3. **Missing Semantic Color Tokens in `DsColors`:**
   - `DsColors` currently lacks explicit semantic tokens for warning and inactive states, which required Claude to create private extensions in provider screens.
   - A unified update to `DsColors` in `core-ui` should add these missing semantic tokens for common use across provider and user screens.
4. **Missing UI Primitives in `core-ui`:**
   - No standardized Space Card or Community Post Card container.
   - No Status Chip / Badge component (e.g. "검수 중", "공개 중", "예약 확정").
   - No Modal Bottom Sheet or Bottom Dialog wrapper.
   - No Skeleton / Shimmer loading component for card feeds.
   - No Coil image loading configuration (`AsyncImage`) in `core-ui`.
5. **Touch Target Project Guidelines:**
   - In accordance with the Android project touch rule, all newly built user interactive elements must target a minimum size of **48×48dp**. (This is an established project engineering rule; full WCAG compliance certification requires formal audit post-integration).

---

## 5. Mock Boundaries, Security & Configuration Hygiene

1. **Local Role Preference != Server Authorization:**
   - `OnboardingRepository` persists `UserRole` in plaintext `PreferencesDataStore`.
   - **Contract Rule:** This stored role is purely an onboarding navigation preference. It does NOT confer server authorization, session tokens, or API privileges. Any protected backend calls must rely on server-issued JWTs/claims once real auth is connected.
2. **Fake Data Transparency:**
   - All user feature prototypes running on mock repositories must display `DsFakeDataBanner` or clear prototype badges. Never present mock data as live backend responses.
3. **Safe Network & Base URL Defaults:**
   - `core-data/build.gradle.kts` defaults `API_BASE_URL` to `https://api.invalid/` for release and `http://10.0.2.2:8080/` for debug.
   - Consuming user modules must NOT introduce hardcoded production URLs or broad cleartext overrides (`android:usesCleartextTraffic="true"`). Any local testing must use debug-only Network Security Config scoped to `10.0.2.2`.
4. **No Sample Credentials:**
   - The handoff bundle must NOT contain `.env`, debug keystores, native API keys, or user credentials.

---

## 6. Review of Codex's Proposed Core-Only Local Bundle

Codex proposes creating a deterministic local handoff bundle inside `.cache/` (test worktree), structured as follows:
- Root Gradle files: `build.gradle.kts`, `gradle.properties`, `settings.gradle.kts` (including only `:core-ui` and `:core-data`).
- Version catalog: `gradle/libs.versions.toml`.
- Gradle wrapper: `gradle/wrapper/*`, `gradlew`, `gradlew.bat`.
- Module sources: `core-ui/` and `core-data/`.
- Strict exclusion: `:app`, `:feature-auth`, `:feature-provider`, tools, `.env`, `local.properties`, build caches, and Git history.
- Verification: Standalone build check verifying that `:core-ui` and `:core-data` compile and pass unit tests in isolation.

**Antigravity Assessment:**
- **Feasibility:** **Excellent.** It isolates Kim Yeji from full committed auth/provider tooling and preserves uncommitted test recovery work.
- **Safety:** It avoids touching `origin/user` or `integration` directly, leaving the recipient in full control of when and how to import the foundation into her workspace.

---

## 7. Concrete Handoff Checklist & Objections

### Recipient Checklist for Kim Yeji
1. [ ] **Pre-import Verification:** Ensure the user working tree is clean or backup any in-progress experimental commits.
2. [ ] **Foundation Import:** Unpack the root Gradle files, version catalog, wrapper, `core-ui`, and `core-data`.
3. [ ] **Standalone Build Test:** Execute `./gradlew :core-ui:assembleDebug :core-data:testDebugUnitTest` to confirm the core foundation builds cleanly.
4. [ ] **Module Creation:** Create the user module (e.g. `:feature-user`) and register it in `settings.gradle.kts`.
5. [ ] **Theme Adoption:** Wrap top-level user screens in `DasiTheme`. Consume `Ds.colors`, `DsRadius`, `DsType`, and `Ds*` widgets; do not redeclare base colors or buttons.
6. [ ] **Implement Shared Navigation:** Author the shared bottom navigation bar (5 tabs for creator, 4 tabs for provider) and wire the 02 Common / 03–05 User screens.
7. [ ] **Accessibility Rule Adherence:** Ensure all interactive icons, search filters, and list items adhere to the project 48×48dp minimum touch target rule and provide appropriate content descriptions.

### Explicit Objections & Red Lines
- **Objection 1 (No App Module Import):** Do NOT import `app/` from the test branch. `app/` in test is coupled to `feature-auth` and `feature-provider`. Kim Yeji should maintain her own application shell or preview runner.
- **Objection 2 (No Premature PR5 Merge into User):** Do NOT merge PR5 (`test` -> `integration`) into `user` as a core baseline. PR5 contains full auth and provider implementations; full integration belongs in `integration` after separate reviewed assignment.
- **Objection 3 (No Certified Design System Assumption):** Do NOT assume `core-ui` is a frozen, complete design system. It lacks card containers, bottom sheets, and Noto Sans KR font bindings. Additive evolution in coordination with Lee Woojin is required.
- **Objection 4 (No Fake Auth as Security):** Do NOT rely on `FakeAuthRepository` for security or authorization logic.
