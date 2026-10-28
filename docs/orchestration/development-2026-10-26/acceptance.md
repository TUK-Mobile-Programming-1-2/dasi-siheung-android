# Initial implementation acceptance

This is the coordinator's review checklist, not a pass report. Source: current Google Docs and observed Figma v3 node contexts/screenshots in this directory.

| Area | Source nodes | Required first-slice behavior | Evidence required |
| --- | --- | --- | --- |
| Auth | 812:2488, 802:12824, 802:12829 | First-use role choice, phone/ID mode switching, phone/OTP and ID/password validation, provider registration navigation, no user-feature implementation | Actual Kotlin build/tests and device screenshots when runnable; otherwise unverified visual status |
| Provider | 802:13076, 802:13082, 802:13078 | Scrollable spaces, navigation into registration and request review, name/address/area/capacity validation, overlaps visible before approval, explicit approve/reject confirmation, no duplicated shared bottom bar | Focused state tests and assembled Android build; actual device evidence separately |
| Admin web | 802:13168–13171, 812:7072 | Login demo separated from real auth, dashboard, queue/search, review flow, reason/confirmation for risky actions, 240px sidebar and <=1280 72px collapsed state, visible keyboard focus | Actual production build/typecheck/tests and browser interaction/screenshots; inspect independent report |
| Data boundaries | Today API-read-check.json | Existing backend docs/ping 404; fixtures stay explicit and remote auth/approval remains unverified | No invented endpoints or hardcoded admin secrets; no real writes to API |
| Ownership | Latest Google Docs changed 2026-10-25 | 02 common/bottom bar and 03–05 untouched; only auth/provider/admin and necessary new foundations | Changed file inventory and sole writer record |

Visual rules: use the actual local source assets, never full-screen design exports as app assets. Light/dark semantic colors and Noto Sans KR; 48dp Android touch targets; support scrolling, IME/insets and large fonts. System status bar is system UI, not hardcoded 9:41. Form values in Figma are sample content, not production credentials. Do not persist passwords/OTP or include sensitive data in logs/analytics. Canceling risky confirmation must leave state unchanged; multiple taps must not double-submit; missing server contract must never result in a real-success claim.

Published acceptance is separate from self-check: no reviewer may independently approve their own implementation. Missing tools, screenshots, API or build prerequisites are recorded as unrun/blocked. Main/shared integration remain unchanged.
