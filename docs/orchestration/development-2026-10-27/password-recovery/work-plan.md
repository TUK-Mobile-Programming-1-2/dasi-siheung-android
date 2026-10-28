# Password recovery implementation

Owner and sole writer: test GPT/Codex. Scope: app MainActivity navigation; new
feature-auth PasswordRecovery.kt, PasswordRecoveryViewModel.kt and unit tests;
new Figma-derived recovery check asset; this Android report directory.

Read-only GitHub check on 2026-10-27: backend main remains e7d90be67a62c8dfff39aab7a0a0017a1d609e75.
Open PR #9 updates REST Docs and #10 updates Gradle Wrapper. Neither supplies
an auth contract. No backend checkout, fetch, build or mutation is authorized.

Google Docs fetched live, modified 2026-10-26T08:21:24.135Z: Lee Woojin owns
01 auth/onboarding and password recovery. Figma read-only session
57bb2dbf-6d89-49b1-9c1e-5fed1dd93089, high-fidelity context and screenshots:
802:12844 recovery, 802:12845 reset, 802:12846 completion.

Acceptance: reachable from ID login, return to login, request/resend and wrong/
expired code handling, challenge bound to unchanged phone, verified reset gate,
shared password rule and confirmation, duplicate-submit guard, password clearing,
truthful demo completion. Existing components/theme and system insets are reused.
No real identity verification or password mutation; no invented endpoint. Demo
OTP, account ID, lifetime and attempt limits are explicitly local placeholders.
App build, focused regression tests and emulator checks if available.

Writes stay in this assigned Android test root. Other Android worktrees and
backend/web/infra/docs are read-only; no external build/test/install/services or
Git changes. Figma/Docs/Notion read-only. No user-feature edits, global settings,
new sessions, automatic commits/push/merge or deployment.
