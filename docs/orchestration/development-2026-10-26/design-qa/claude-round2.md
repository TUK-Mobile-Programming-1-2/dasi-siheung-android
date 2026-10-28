# Design QA round 2 — Claude independent check

Written before reading `antigravity-round2.md`. Evidence: `compare/*-compare.png` (round 2), round 1 in `round1/`.
Diff ratio change, round 1 → round 2: auth 14.9→12.0%, auth-id 13.7→10.4%, provider 7.5→6.5%, registration 14.3→13.7%,
reg2 11.1→10.9%, reg3 11.8→10.6%, reg4 12.0→12.0%, reg5 11.1→11.1%, review 10.7→11.0%, role 12.1→12.1%.

| Fix item | Result | Evidence |
|---|---|---|
| C-01/AU-03 OTP active style + countdown | PASS: focused field has a grey fill, dark 1.5dp border and an orange `mm:ss` countdown (02:53 at capture) at the Figma position | auth-compare |
| C-02/AU-04 green sent-helper | PASS: `✓ 인증번호를 보냈어요 · 문자가 오면 자동 입력돼요` in success green, same position | auth-compare |
| C-03/AU-01/AI-01 login top padding | PASS: logo, title, tabs and fields now overlay Figma within about 1dp | auth, auth-id compare |
| C-07 HST-00 first card offset | PASS: card top ≈201dp vs Figma 203dp | provider-compare |
| C-08/RG1-01/RG3-03 52dp fields | PASS: fields overlay Figma on REG-01/REG-03; focused field uses the v3 active style | registration, reg3 |
| C-09/RG1-02 area/capacity copy and units | PASS: label `전용 면적`; values `80㎡`, `20명` | registration |
| C-10/RG2-01 equipment rows | PASS: four rows overlay Figma rows (68dp height, 12dp gap) | reg2 |
| C-11/RG3-02 price label and format | PASS: `기본 요금 (1일)`, `50,000원` (Figma sample 30,000원) | reg3 |
| C-12/RG3-01 calendar icon trailing | PASS | reg3 |
| C-13/RG4-01 file subtext one line | PASS for the wrap. Rows remain ≈10dp taller than Figma because `삭제` keeps a 48dp touch target, and the gap between rows is 16dp (Figma 12dp) | reg4 → R2-02 |
| C-14/RG4-02 upload dashed 1.5dp line-strong | PASS | reg4 |
| PR-04 새 공간 등록하기 dashed | PASS by code; below the fold in the capture, so not visible in the image | — |
| PR-03 재제출 btn-dark | PASS by code (`c.text`/`c.bg`); below the fold in the capture | — |
| C-15/RV-02 plan body 14/22 textSub, 20dp padding | PASS for the style. The section ends ≈11dp lower than Figma because of R2-01 below and one extra wrapped line (platform line-breaking `전\n시`) | review |
| C-16/RV-01 `전체 보기 >` | PASS: present, toggles 3-line collapse | review |
| RV-03 CTA top divider | PASS (1dp line) | review |
| RV-04 KV 13sp, values Bold | Partial: size and weight correct, but line height is 18sp; Figma rows are 16dp apart + 10dp gap (≈26dp pitch) vs app ≈28dp, so the card is ≈6dp taller | review → R2-01 |
| RG5-01 `입력 완료` | PASS | reg5 |
| G-02 letter-spacing | PASS by code | — |

New/remaining (round 2):

| ID | Screen | Issue | Severity |
|---|---|---|---|
| R2-01 | HST-04 | KV line height 18sp → should be 16sp to match the Figma row pitch | Low |
| R2-02 | REG-04 | File rows ≈76dp vs 66dp (48dp `삭제` target) and 16dp vs 12dp row gap | Low |
| R2-03 | HST-04 | Plan body wraps one line later than Figma (font metrics at the same width) | Low, platform |

No regressions found on auth-role, REG-01/02/03/05 or HST-00.
