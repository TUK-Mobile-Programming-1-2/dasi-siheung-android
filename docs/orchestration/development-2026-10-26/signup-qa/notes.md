# COM-01-C~F signup: implementation notes (Claude, 2026-10-26)

Figma: C 802:12830 / C-Host 802:12831, D 802:12832 / D-Host 802:12833, E 802:12834 / E-Host 802:12835, E rules-failed 802:12836, F 802:12837 / F-Host 802:12838. The Figma 4-part flow is authoritative (user decision).

## Code

- `feature-auth/.../Signup.kt` (new): `SignupViewModel` plus the Terms/Phone/Account/Done steps. `SignupRoute` replaces the old `SignupEntryScreen` placeholder in `MainActivity`.
- `core-data` `AuthValidation.checkPassword` encodes the Docs rule (8–20 chars, letters+digits+symbols, not equal to the ID). `AuthRepository.signup` is added; the fake answers `Unavailable`.
- `core-ui`:
  - `DsPrimaryButton` disabled state is the point fill at 40% opacity (Figma 802:12836). No other caller used the disabled state.
  - `DsTextField` gains `errorBorder`.
- Icons are exported from Figma: `signup_ic_back/check/chevron/party.xml`.
- Tests:
  - `SignupViewModelTest`: 5 tests.
  - `AuthValidationTest.passwordRule`.
  - All unit tests pass (1 live-backend test skipped, opt-in).

## Intentional differences from Figma

| Figma | App | Why |
|---|---|---|
| "가입 후에는 바꿀 수 없어요" | "나중에 설정 > 계정 전환에서 바꿀 수 있어요" | User decision 6 |
| "✓ 사용 가능한 아이디예요" | "아이디 중복 확인은 서버 연결 후에 할 수 있어요" | No server; never claim availability from a fake |
| "2분 59초 뒤에 다시 받을 수 있어요" | "개발용 화면이라 지금은 실제 문자가 발송되지 않아요" | No OTP resend policy yet; truthful demo copy |
| D/E/F success | Phone verification is client-only (6 digits, challenge for this phone, demo countdown). F shows a "실제 계정은 만들어지지 않았어요" banner | No signup/OTP API |
| F next-step rows navigate | Display-only | Destinations are not in this graph yet |
| F CTA opens USR-01 / HST-00 | Returns to the phone login screen | Post-login graph waits for the shared tab bar |
| Terms 보기 opens terms | Dialog saying the body will appear once operations documents are final | Terms bodies are sample text per Docs |

## Visual check

Emulator at 360×780dp; comparison sheets are in `compare/`. Layout matches within a few dp after the fixes:
- terms row pitch
- D footer and E note pinned above the CTA
- F top spacing

Remaining offsets are copy length and the gesture-nav inset. Not yet independently reviewed by Antigravity or Codex.
