# Remaining work: joint result (Claude + Codex gpt-6.1-sol + Antigravity Gemini 3.8 Flash)

**Date and run:** 2026-10-26, run `run_68a7071154f8`.

**Inputs:**
- `claude.md`: code vs the Google Docs definition.
- `codex-figma.md`: live read-only Figma v3, 148 frames.
- `gemini-docs.md`: Google Docs, `requests.md` and the backend OpenAPI.

All three were written independently. **Scope:** Lee Woojin's Android work only: 01 auth/onboarding, 06 provider, provider chat HST-06/07 and NOTI-02. 02 common, 03-05, the shared tab bar (Kim Yeji) and the 08 admin web (separate repo) are excluded.

## Where we are

**Figma (Codex):**
- 148 Light/Dark frames in our scope: **6 implemented, 44 partial, 98 missing.**
- "Implemented" means local UI on fake data only. No real login, upload, approval, chat or notification works yet.

**What exists:**
- COM-00 role choice, COM-01-A/B login
- HST-00 home, the HST-01/REG 5-step registration, HST-03 request list (provisional layout) and HST-04 review
- Debug ping, debug map, design-QA fixes and security fixes

## All three reviewers agree: work we can do now (no backend needed, Figma exists)

Ranked by value. Every item uses fake data or local-only state until the APIs exist, and is labelled that way.

| # | Item | Figma / Docs | Notes |
|---|---|---|---|
| 1 | Signup journey COM-01-C~F (creator) and -C-Host~F-Host (provider), including terms agreement (`v3/AgreeTerms`) and the documented password rule (8–20 chars, letters+digits+symbols, not equal to the ID; Docs line 123) | Figma has the frames | Figma labels C/D/E as steps 1/4–3/4 plus completion F; the Docs say "3 steps". Confirm before building (see decisions) |
| 2 | AUTH-* states: wrong code, send failure, wrong ID/PW, password reset flow | Figma frames exist | The client-side UI; real verification needs the server |
| 3 | COM-00 splash plus connection-failure state | Figma frames exist | Auto-advance 1.5–2s (Docs prototype rule) |
| 4 | PERM-01/02 first-run permission guide (provider: notifications only) | Figma | Android runtime permission requests |
| 5 | v3/Skeleton component with the 300ms rule, replacing the screen-loading spinner | Docs lines 549, 531 | Shared visual; could belong in core-ui, so coordinate with Kim Yeji |
| 6 | HST-02 edit/visibility, plus resubmission after a fix request | Figma | Fake repository; enables today's disabled buttons |
| 7 | HST-08 confirmed booking / completion, HST-09 auto-cancel detail, HST-10 availability calendar (replaces the free-text period) | Figma | Fake data |
| 8 | HST-05 provider My, NOTI-02 inbox (fake list) | Figma; HST-05 is listed under 06 provider in Docs line 87 | Settings HST-11 and account switching belong to Kim Yeji |
| 9 | HST-06/07 provider chat and CHAT-Offer: UI only | Figma | Transport (WebSocket or REST) is unknown; build UI against an interface only |
| 10 | Post-login navigation (provider → HST-00) behind the shared tab bar | Docs line 61 | Needs Kim Yeji's bar and a real login; in the meantime, the debug preview remains |

## What we must wait for (owner)

| Waiting for | Owner | Blocks |
|---|---|---|
| Working backend deployment: Cloudtype `/api/v1/system/ping` and `/v3/api-docs` return 404 | Backend/DevOps (원종우) | Every real integration |
| Auth contracts: OTP request/verify (TTL, resend, attempts), ID/PW login, JWT (Docs: access 30m, refresh 14d, one device), password reset, session revocation for SYS-OtherDevice | Backend | Real login/signup, token storage, SYS-OtherDevice |
| Space contracts: list, create (5 steps), edit/visibility, resubmission | Backend | Making HST-00/01/02 real |
| Upload pipeline: presigned vs multipart, size/MIME limits | Backend | REG-04 proof/photos |
| Application contracts: list with paging, detail, atomic approve, reject (status vs delete is still open, CL-06), complete | Backend | HST-03/04/08/09 real; Paging 20/3; `error.code` branching |
| Chat protocol and CHAT-Offer; notification API and FCM (`google-services.json`) | Backend / user | HST-06/07, NOTI-02 |
| Shared tab bar, 02 common screens (My, settings, HST-11 account switch, COM-03 permissions, reporting), COM-01-G | Kim Yeji | Post-login graph and provider tabs |
| Release keystore, Kakao release keyhash, production API URL | User / lead | Release build |

## Decisions needed from you or the designer

1. **Signup length:** Figma shows 4 parts (C, D, E as 1/4–3/4, then F completion), while the Docs say 3 steps. Which is right?
2. **COM-01 field label style:** Figma differs between phone login (12sp, grey) and ID login (13sp, dark).
3. **HST-00 thumbnails:** monochrome line-art assets are needed.
4. **HST-03 received-requests layout:** there is no Figma node yet, so the current layout is provisional.
5. **Reject semantics:** keep a "rejected" status or delete the request? This is also a backend contract question.
6. **COM-404 ownership:** it is not in either developer's list.
7. **Role-switch wording:** first-run copy says the role can change, but signup says it cannot. Codex pointed out the copy conflict.

## Corrections made while merging

- **Gemini said the password policy is "partly covered in AuthValidationTest".** Not true: that test covers only phone and OTP, and no password-policy code exists. The rule is documented in the Docs (line 123) and not implemented anywhere.
- **Gemini's JWT values (30m/14d, one device).** Confirmed in the Docs (lines 52, 117, 565). This is the planned design; it is not in the OpenAPI yet.
- **Severity wording:** Codex rates screens by Figma frame (148 rows), while Claude and Gemini work by journey. The counts are not comparable; the item lists agree.

## Not done in this analysis

- No builds, tests, emulator checks or live API calls.
- Figma was read-only; Codex read the live file, and Claude and Gemini used the local extracts and snapshot.
- Gemini says it re-checked the live Google Doc; the other two used the 2026-10-25 snapshot.
