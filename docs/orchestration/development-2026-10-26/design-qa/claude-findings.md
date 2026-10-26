# Design QA — Claude independent findings (step 1)

Written before reading `antigravity-findings.md`. Evidence: `compare/<screen>-compare.png`, `diff-summary.json`.
Device: Pixel_3a_API_35 set to 1080x2340 @480dpi = 360x780dp (Figma frame size), animations off. Captured 2026-10-26.

Expected and not counted: ASCII field values (no Korean input on emulator), system status bar, gesture-nav inset
(the app's bottom CTA sits ~24dp higher than in Figma, because Figma frames have no navigation bar), fake-data copy
("모의 첨부 …", "(모의)", the server-unavailable notice), the shared bottom tab bar on HST-00 (Kim Yeji's common module), and the
"공간 수정" button intentionally disabled (HST-02 backlog).

| # | Screen | Element | Figma | App | Severity | Verdict |
|---|---|---|---|---|---|---|
| C-01 | auth (COM-01-A) | OTP field after code sent | Filled/focused state: grey fill, dark 1.5dp border, `02:45` countdown in orange inside the field | Plain field, no countdown | High | Defect: countdown missing |
| C-02 | auth (COM-01-A) | Helper under OTP | Green `✓ 인증번호를 보냈어요 · 문자가 오면 자동 입력돼요` | Not shown | Medium | Defect |
| C-03 | auth, auth-id | Header block (logo, title, subtitle, tabs) vertical position | Logo top ≈112dp, title ≈200dp | Logo ≈96dp, title ≈185dp (~16dp higher). Role screen (COM-00) matches at 88dp | Medium | Defect: top padding on login screens is ~16dp short |
| C-04 | auth, auth-id | Field label style | 12sp Medium, textSub grey | 13sp SemiBold, near-black | Low | Known L-01, still present |
| C-05 | auth-role-provider | Selected role card height | ≈112dp | ≈108dp | Low | Minor |
| C-06 | provider (HST-00) | Space card thumbnail | Monochrome white line-art building/picture | Colour emoji 🏬 🖼️ | Low | Known L-02, still present |
| C-07 | provider (HST-00) | Card text block | Title ≈378dp | ≈371dp (thumbnail ~6dp shorter) | Low | Minor |
| C-08 | provider-registration (REG-01), reg3 | Text field height | 52dp | 56dp (M3 `OutlinedTextField` minimum), pushing every later row down 4dp per field | Medium | Defect |
| C-09 | provider-registration (REG-01) | Area/capacity labels and units | Labels `전용 면적`, `최대 수용 인원`; values show units `80㎡`, `20명` | Label `전용 면적 (㎡)`; values `80`, `20` with no unit suffix | Medium | Defect: copy and unit suffix differ |
| C-10 | provider-reg2 (REG-02) | Equipment row height | ≈76dp rows, 12dp gap | ≈60dp rows | Medium | Defect: rows shorter, vertical padding too small |
| C-11 | provider-reg3 (REG-03) | Price field | Label `기본 요금 (1일)`; value `30,000원` (thousands separator + unit) | Label `기본 요금 (1일, 원)`; value `50000` raw | Medium | Defect |
| C-12 | provider-reg3 (REG-03) | Calendar icon | Trailing (right) | Leading (left) | Low | Known L-03, still present |
| C-13 | provider-reg4 (REG-04) | File row | One-line subtext `✓ 업로드 완료 · …`, no visible delete action | Two-line subtext (fake marking) + `삭제` button, so the card is taller | Low | Partly expected (fake marking); the `삭제` action is an addition not in Figma |
| C-14 | provider-reg4 (REG-04) | Upload button | Dashed border | Solid border | Low | Known L-04, still present |
| C-15 | provider-review (HST-04) | Section spacing | `활동 계획서` ≈380dp, `승인 전 확인` ≈514dp; plan text line-height ≈22dp | ≈375dp / ≈500dp; plan text line-height ≈18dp | Medium | Defect: plan body line-height and section padding are tighter |
| C-16 | provider-review (HST-04) | `전체 보기 >` link, CTA top divider | Present | Missing | Low | Known L-05, still present |
| C-17 | provider-reg5 (REG-05) | Summary card | Matches (only data differs) | — | — | OK |

Diff ratios (body pixels differing > tolerance, status bar excluded): auth-role-provider 12.1%, auth 14.9%, auth-id 13.7%,
provider 7.5%, registration 14.3%, reg2 11.1%, reg3 11.8%, reg4 12.0%, reg5 11.1%, review 10.7%. Most of each ratio is the
expected ASCII text and the ~24dp nav-inset shift of the bottom CTA, so use the ratio only for comparing screens with each other.
It is not a pass/fail threshold.
