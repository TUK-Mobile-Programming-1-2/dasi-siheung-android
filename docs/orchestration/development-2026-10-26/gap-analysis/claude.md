# Remaining work: Claude's independent pass (code vs the Google Docs definition)

- Written before reading the Codex and Gemini reports.
- Scope: Lee Woojin's Android scope only, which is 01 auth/onboarding and 06 provider including HST-06/07 chat and NOTI-02. 08 admin web is out of scope because it lives in a separate repo.
- Source: the Google Docs snapshot `frontend-definition.txt` (lines 9, 61, 67, 87, 512, 549-550, 567-569).
- Evidence: current test-worktree code.

## 01 Auth / onboarding

| Screen / rule | Status | Evidence |
|---|---|---|
| COM-00 splash | Missing | No splash route (`MainActivity.kt` routes: ROLE/PHONE/ID/SIGNUP) |
| COM-00 first-run role (incl. provider selected) | Done (fake storage) | `AuthScreens.kt` RoleSelectionScreen; DataStore role |
| COM-01-A phone OTP login | Done (fake auth) | Login always answers "server not connected" |
| COM-01-B ID/password login | Done (fake auth) | — |
| COM-01-C~F signup 3 steps, and the `-Host` variants for provider | Missing | `SignupEntryScreen` is a placeholder ("가입 3단계 화면은 Figma 확인 후 구현 예정") |
| AUTH-* errors (e.g. "AUTH 인증번호 불일치" state screen) and password reset | Missing | `onForgotPassword = {}` (`MainActivity.kt:82`); OTP mismatch has no server |
| PERM-01/02 first-run permission guidance | Missing | — |
| SYS-OtherDevice (logged out by another device) | Missing; needs a session/token contract | — |
| After login: creator → USR-01, provider → HST-00 | Missing | Login never succeeds, and there is no post-login graph. The provider UI is reachable only through the debug `ProviderPreviewActivity` |

## 06 Provider

| Screen | Status | Evidence |
|---|---|---|
| HST-00 my spaces | Done (fake data) | Design QA passed |
| HST-01 / REG-01~05 registration | Done (local simulation, no upload) | — |
| HST-03 received requests, 3 tabs | Done, provisional layout | Code comment says no Figma node was observed (`ProviderScreens.kt` HST-03 region) |
| HST-04 review / approve / reject | Done (fake) | — |
| HST-02 edit and visibility control (incl. resubmission after a fix request) | Missing | Buttons disabled (`ProviderScreens.kt:258, 269`) |
| HST-05 provider My | Missing | — |
| HST-06/07 provider chat list and conversation, CHAT-Offer price proposal | Missing | Only the `onOpenChat` callback exists (`:75, 324`) |
| HST-08 confirmed booking detail / completion check | Missing | — |
| HST-09 auto-cancelled request | Missing | Only shown as a tab in HST-03 |
| HST-10 availability dates | Missing | The period is free text (`:464`) |
| NOTI-02 notification inbox | Missing | Bell icon only (`:182`) |
| HST-11 provider settings / account switch | Owned by 02 common (Kim Yeji) | Docs line 91 |

## Cross-cutting rules from the Docs

| Rule | Status |
|---|---|
| Provider 4-tab bar | Kim Yeji builds the shared bar (line 567). We expose `ProviderTab` and `onTabSelected` only |
| Skeleton when loading takes > 300ms (v3/Skeleton) | Missing; we use a spinner |
| Paging 20, prefetch at 3 from the end (Paging 3) | Missing; fake lists |
| Branch on `error.code` from `{success:false,error:{code,...}}` | Missing; only ping is integrated |
| COM-404 | Not in our listed scope; confirm the owner |
| Light/Dark | Done for the implemented screens |
| Scrim 45% + tap outside to close | Done (M3 dialog) for the HST-04 confirm dialogs |

## Things we must wait for (owner)

- **Backend API contracts** for auth/OTP (TTL, resend, attempts), session/token (needed for SYS-OtherDevice), spaces, applications/approval, upload, chat and notifications. Owner: backend. Today only `GET /system/ping` exists, and the Cloudtype deployment returns 404.
- **Kim Yeji:** the shared tab bar, 02 common screens (My, settings, account switch HST-11, COM-03 permissions, reporting) and the post-login creator home.
- **Design decisions** (designer/user):
  - COM-01 field label style (12sp vs 13sp in Figma)
  - monochrome thumbnail assets for HST-00
  - an HST-03 Figma node for the provisional layout
- **Keys and config** (user/infra): the production API URL, and the Kakao release keyhash once a release keystore exists.
- **Review:** an independent code review of today's fixes; Codex owns the build and test checks.
