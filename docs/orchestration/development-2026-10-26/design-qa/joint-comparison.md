# Joint Figma-vs-App Design-QA Comparison (Step 2)

- **Reviewers**:
  - `test` Claude (`term_b41ccaeb-81ed-49be-b9b0-19f9aeab1bb3`) — Independent report: `design-qa/claude-findings.md` (`C-01`..`C-17`)
  - `test` Antigravity (`term_48a82d48-03df-4ca5-8f10-9924db9a14a3`) — Independent report: `design-qa/antigravity-findings.md` (`G-01`..`G-03`, `AR-01`..`RV-04`)
- **Date**: 2026-10-26
- **Scope**: 10 screens (`auth-role-provider`, `auth`, `auth-id`, `provider`, `provider-registration`, `provider-reg2`, `provider-reg3`, `provider-reg4`, `provider-reg5`, `provider-review`) captured at `1080×2340 @ 480dpi = 360×780dp`.

---

## 1. Agreed Items (Found Independently by Both Reviewers)

Both reviewers independently identified the same core visual and structural differences across the 10 screens, as well as the same set of expected/non-defect differences (ASCII text input, status bar & `~24dp` bottom gesture-nav inset `G-01`, intentional fake-data notices, `HST-00` shared bottom bar ownership `PR-05`, and intentionally disabled `"공간 수정"` button `PR-02`).

| Claude ID | Antigravity ID | Screen(s) | Agreed Finding (Figma vs App) | Claude Sev. | Antigravity Sev. | Joint Verdict |
| --- | --- | --- | --- | --- | --- | --- |
| **C-01** | **AU-03** | `auth` (`COM-01-A`) | **Active OTP field styling & countdown timer**: Figma (`703:2803`) has `#F3F4F6` fill, `1.5dp` `#111418` border, and trailing `"02:45"` (`12sp Bold`, `#A35000`); App has plain `#FFFFFF` fill, `1dp` `#858C99` border, and no countdown timer. | High | Medium | **Confirmed Real Defect** (`High` / `Medium-High`) |
| **C-02** | **AU-04** | `auth` (`COM-01-A`) | **OTP sent helper row**: Figma (`703:2796`) shows green `14dp` check icon + `"인증번호를 보냈어요 · 문자가 오면 자동 입력돼요"` (`12sp Medium`, `#1E7A45`); missing in App. | Medium | Medium | **Confirmed Real Defect** (`Medium`) |
| **C-03** | **AU-01**, **AI-01** | `auth`, `auth-id` (`COM-01-A/B`) | **Login header/form top padding (`~16dp` higher in App)**: Figma (`857:40790`, `743:2956`) has `pt-[24px] + spacer(24px) + gap-[16px] = 64dp` below status bar; `AuthScaffold` (`AuthScreens.kt:64`) uses `topPadding = 48` (`48dp`), shifting logo, headline, tabs, and fields up by `16dp`. | Medium | Medium | **Confirmed Real Defect** (`Medium`) |
| **C-04** | **AU-02** | `auth` (`COM-01-A`) | **Field label typography & color**: Figma `COM-01-A` (`703:2791`) uses `12sp Medium` `#5B6270` (`8dp` gap); App `DsTextField` (`Components.kt:107`) uses `13sp Medium` `#111418` (`6dp` gap, matching `COM-01-B` `v3/TextField`). | Low | Low | **Confirmed Real Defect** (`Low`, known `L-01`) |
| **C-05** | **AR-02** | `auth-role-provider` (`COM-00`) | **Role card height**: App `RoleOption` cards are `~3–4dp` shorter than Figma (`~105–108dp` vs `~108–112dp`) due to single-line `Text` line-box metrics. | Low | Low | **Confirmed Minor / Platform Metric** (`Low`) |
| **C-06** | **PR-01** | `provider` (`HST-00`) | **Space card thumbnail illustration**: Figma (`703:13861`, `703:13881`) renders translucent white monochrome line-art (`rgba(255,255,255,0.75)`); App renders full-color Android Noto Color Emoji (`🏬`, `🖼️`). | Low | Low | **Confirmed Real Defect** (`Low`, known `L-02`) |
| **C-08** | **RG1-01**, **RG3-03** | `provider-registration` (`REG-01`), `reg3` | **Text field height (`56dp` vs `52dp`)**: `Field()` (`ProviderScreens.kt:546`) uses M3 `OutlinedTextField` (`MinHeight = 56.dp`), adding `+4dp` per field row and pushing lower elements down by `8–16dp`. | Medium | Medium | **Confirmed Real Defect** (`Medium`) |
| **C-09** | **RG1-02** | `provider-registration` (`REG-01`) | **Area/capacity label copy & unit suffixes**: Figma has labels `"전용 면적"`, `"최대 수용 인원"` and values `"80㎡"`, `"20명"`; App (`ProviderScreens.kt:427-428`) uses label `"전용 면적 (㎡)"` and raw values `"80"`, `"20"`. | Medium | Low | **Confirmed Real Defect** (`Medium` / `Low`) |
| **C-10** | **RG2-01** | `provider-reg2` (`REG-02`) | **`EquipRow` height & vertical padding**: Figma (`760:3790`) has `py-[14px]` (`~68–76dp` card height, `12dp` gap); App (`ProviderScreens.kt:508`) uses `padding(16.dp, 6.dp, 0.dp, 6.dp)` (`~58–60dp` card height, `16dp` gap), causing a `~24dp` cumulative upward shift by row 4. | Medium | Medium | **Confirmed Real Defect** (`Medium`) |
| **C-11** | **RG3-02** | `provider-reg3` (`REG-03`) | **Fee field label & number formatting**: Figma (`I760:3867;740:920`) has label `"기본 요금 (1일)"` and formatted value `"30,000원"`; App (`ProviderScreens.kt:438`) has label `"기본 요금 (1일, 원)"` and raw digits `"50000"`. | Medium | Low | **Confirmed Real Defect** (`Medium`) |
| **C-12** | **RG3-01** | `provider-reg3` (`REG-03`) | **Calendar icon placement in `"이용 가능 기간"`**: Figma (`760:3873`) places the `20dp` calendar icon on the **right (trailing)**; App (`ProviderScreens.kt:440, 548`) places it on the **left (`leadingIcon`)**. | Low | Medium | **Confirmed Real Defect** (`Low–Medium`, known `L-03`) |
| **C-13** | **RG4-01** | `provider-reg4` (`REG-04`) | **`FileRow` 2-line subtitle wrapping & extra `"삭제"` button**: Figma (`760:3954`) has a 1-line subtitle (`"✓ 업로드 완료 · …"`) and no delete button (`68dp` height); App adds `"삭제"` `TextButton` + longer mock subtitle, wrapping to 2 lines (`~84dp` height) and shifting lower content down by `~32dp`. | Low | Medium | **Confirmed Real Defect** for extra `"삭제"` button & 2-line wrap; **Expected** for mock disclosure text |
| **C-14** | **RG4-02** | `provider-reg4` (`REG-04`) | **`"파일 추가"` button border style**: Figma (`760:3970`) uses a **dashed** border; App (`ProviderScreens.kt:458`) uses a **solid** border. | Low | Low | **Confirmed Real Defect** (`Low`, known `L-04`) |
| **C-15** | **RV-02** | `provider-review` (`HST-04`) | **`"활동 계획서"` body typography & section spacing**: Figma (`707:3594`, `707:3601`) uses `14sp/22sp` `#5B6270` (`v3/Body`, `text-sub`) with `20dp` vertical section padding; App (`ProviderScreens.kt:337-339`) uses `13sp/18sp` `#111418` (`c.text`) with `24dp` vertical padding, shifting `"승인 전 확인"` up by `~10–14dp`. | Medium | Medium | **Confirmed Real Defect** (`Medium`) |
| **C-16** | **RV-01**, **RV-03** | `provider-review` (`HST-04`) | **Missing `"전체 보기 >"` link & missing bottom CTA top border**: Figma (`707:3597`, `707:3637`) has `"전체 보기 >"` on the `"활동 계획서"` header and a `1dp` `#E6E8EC` top border on the bottom CTA bar; both are missing in App (`ProviderScreens.kt:338, 367`). | Low | Medium (`RV-01`) / Low (`RV-03`) | **Confirmed Real Defects** (`Low–Medium`, known `L-05`) |

---

## 2. Items Found Only by Claude (Re-Checked by Antigravity)

| Claude ID | Screen | Claude Finding | Antigravity Re-Check & Root-Cause Verdict |
| --- | --- | --- | --- |
| **C-07** | `provider` (`HST-00`) | **Card text block vertical position**: Title sits at `≈371dp` in App vs `≈378dp` in Figma (`~7dp` higher; Claude noted `"thumbnail ~6dp shorter"`). | **Confirmed Visual Offset (`Low` Real Defect), Clarified Root Cause**: Re-checking `provider-compare.png`, `figma-provider-context.txt:60`, and `ProviderScreens.kt:174, 220, 223` shows that the thumbnail height itself is `150dp` in both Figma (`h-[150px]`) and App (`Modifier.height(150.dp)`). Instead, the entire Card 1 starts **`~7dp` higher** in the App because: (1) Figma `my-spaces` (`703:13859`) has `pt-[12px]` after `stats` (`pb-[8px]`) = **`20dp` gap**, whereas App `SpaceCard` (`ProviderScreens.kt:220`) uses `padding(vertical = 8.dp)` = **`16dp` gap** (`-4dp`), and (2) the `stats` row text column is `~3dp` shorter in Compose than CSS line-height (`-3dp`). **Verdict: Confirmed `Low` defect (`4dp` missing top padding before first `SpaceCard` + `~3dp` font metric diff).** |

---

## 3. Items Found Only by Antigravity (For Coordinator Verification)

| Antigravity ID | Screen(s) | Antigravity Finding (Figma vs App) | Severity | Antigravity Verdict |
| --- | --- | --- | --- | --- |
| **RG5-01** | `provider-reg5` (`REG-05`) | **Summary card Row 2 missing `" 완료"` suffix**: Figma (`760:4052`) reads `"30,000원/일 · 비품 4분류 입력 완료"`, whereas `ProviderScreens.kt:468` formats the string as `"${...}원/일 · 비품 ${...}분류 입력"` (omitting `" 완료"`). Visible in `provider-reg5-compare.png`. | Low | **Real Defect** (`Low` copy omission in `ProviderScreens.kt:468`) |
| **RV-04** | `provider-review` (`HST-04`) | **Summary card (`card · 신청 요약`) key/value font size & weight**: Figma (`707:3582`..`3592`) uses `13sp Regular` (`#5B6270`) for keys (`"공간"`, `"희망 기간"`) and `13sp Bold` (`#111418`) for values and `"최종 합의 금액"`; App `KV()` (`ProviderScreens.kt:332, 395-398`) uses `12sp Regular` (`DsType.caption`), `12sp Medium` (`DsType.captionMedium`), and `12sp Bold` (`CaptionBold`). | Low | **Real Defect** (`Low` typography token mismatch: `12sp` vs `13sp`, `Medium` vs `Bold`) |
| **G-03** | `provider-registration`, `reg2..5`, `provider-review` | **`TopBar` title horizontal start position (`+4dp` right shift)**: Figma (`707:3565`, `760:3718`) has `px-[16px]` + `24dp` icon + `8dp` gap = title at **`x = 48dp`**; App `TopBar` (`ProviderScreens.kt:140-144`) has `padding(start = 4.dp)` + `48dp` touch box = title at **`x = 52dp`**. Visible as horizontal ghosting on `"공간 등록"` and `"받은 신청 검토"` in all 6 compare overlays. | Low | **Real Defect** (`Low`, side effect of `48dp` back-button touch target box) |
| **RG4-02 (border token)** | `provider-reg4` (`REG-04`) | **`"파일 추가"` border width & color token (in addition to solid vs dashed `C-14`)**: Figma (`760:3970`) specifies `1.5dp` `color/line-strong` (`#858C99`); App (`ProviderScreens.kt:458`) uses `1dp` `c.line` (`#E6E8EC`). | Low | **Real Defect** (`Low`, border is `1dp #E6E8EC` instead of `1.5dp #858C99`) |
| **PR-03** | `provider` (`HST-00`, below fold) | **Card 2 `"보완 내용 확인 후 재제출"` button fill color**: Figma node `703:13897` (`btn-dark`) uses `bg-[var(--color/text,#111418)]` (`#111418` dark fill), whereas `ProviderScreens.kt:246` uses `c.danger` (`#C8281C` red fill) following `frontend-definition.txt`. | Low | **Real Defect / Doc-vs-Figma Discrepancy** (`Low`, scrolled off-screen in `provider-compare.png`) |
| **PR-04** | `provider` (`HST-00`, below fold) | **`"새 공간 등록하기"` card border style**: Figma (`703:13899`) uses `1.5dp` **dashed** `#C4C9D0`; App (`ProviderScreens.kt:198`) uses `1.5dp` **solid** `#C4C9D0` (same solid-vs-dashed limitation as `C-14` on `REG-04`). | Low | **Real Defect** (`Low`, scrolled off-screen in `provider-compare.png`) |
| **G-02** | `provider` screens | **Missing `-0.01em` letter-spacing on local `t(...)` styles**: `Theme.kt:54` sets `letterSpacing = (-0.01).em` on `DsType`, but `ProviderScreens.kt:91-96` (`Subhead`, `LabelBold`, `CaptionBold`, `BodyBold`) omits `letterSpacing = (-0.01).em`. | Low | **Real Defect** (`Low`) |

---

## 4. Disagreements & Reconciliation

1. **`provider-reg5` Summary Card (`C-17` vs `RG5-01`)**:
   - **Claude (`C-17`)**: Marked `provider-reg5` Summary Card as `OK` (`"Matches (only data differs)"`).
   - **Antigravity (`RG5-01`)**: Identified a minor copy defect in Row 2 (`ProviderScreens.kt:468`), where the string template ends with `"분류 입력"` instead of Figma's `"분류 입력 완료"` (`760:4052`).
   - **Resolution**: `RG5-01` is a verifiable `Low` copy omission in `ProviderScreens.kt:468`; layout, colors, and typography of the `REG-05` summary card otherwise match Figma.
2. **Cause of `HST-00` Card 1 Vertical Shift (`C-07`)**:
   - **Claude (`C-07`)**: Attributed the `~7dp` upward shift of Card 1's title (`371dp` vs `378dp`) to the thumbnail being `~6dp` shorter.
   - **Antigravity Re-Check**: Both Figma (`703:13861`) and App (`ProviderScreens.kt:223`) set the thumbnail height to `150dp`; the `~7dp` upward shift comes from `SpaceCard`'s top padding (`8dp` in App vs `12dp` on `my-spaces` in Figma = `-4dp`) plus `~3dp` shorter `stats` text height.
   - **Resolution**: Both agree on the `~7dp` visual offset (`Low`).
3. **Severity Ratings on Agreed Defects (`C-01`/`AU-03`, `C-09`/`RG1-02`, `C-11`/`RG3-02`, `C-12`/`RG3-01`, `C-16`/`RV-01`)**:
   - Differences are limited to adjacent severity tiers (`High` vs `Medium`, or `Medium` vs `Low` on previously logged `L-03`/`L-05` items). There is **zero disagreement** on whether those 15 shared items exist or how they differ from Figma.

---

## 5. Claude verdicts on Antigravity-only items (step 2, coordinator side)

Re-checked against the same compare images and the `figma-*-context.txt` sources.

| Item | Claude verdict | Action |
| --- | --- | --- |
| RG5-01 `입력 완료` suffix | Agree; this was a miss in C-17 | Fix |
| RV-04 KV 13sp, values Bold | Agree | Fix |
| G-03 TopBar title +4dp | Agree on the offset. Keep the 48dp back-button touch target (accessibility outranks a 4dp offset) | Won't fix, documented |
| RG4-02 upload border 1.5dp line-strong, dashed | Agree | Fix (dashed border helper) |
| PR-03 재제출 fill | Agree. `figma-provider-context.txt:136` is `btn-dark` `#111418` with white text. The earlier M-01 recommendation (danger red) was wrong and Claude applied it | Revert to dark fill |
| PR-04 새 공간 등록하기 dashed | Agree | Fix with the same dashed helper |
| G-02 −0.01em letter-spacing on local styles | Agree | Fix |
| C-07 root cause (stats→card gap 16 vs 20dp) | Accept Antigravity's root cause over Claude's thumbnail guess | Fix (+4dp) |

Final agreed fix list: C-01/AU-03, C-02/AU-04, C-03/AU-01/AI-01, C-07, C-08/RG1-01/RG3-03, C-09/RG1-02,
C-10/RG2-01, C-11/RG3-02, C-12/RG3-01, C-13/RG4-01 (one-line subtext; `삭제` kept because users need a way to undo an attachment, flagged for design),
C-14/RG4-02, C-15/RV-02, C-16/RV-01+RV-03, RG5-01, RV-04, PR-03, PR-04, G-02.
Not fixed, awaiting a decision: C-04/AU-02 (Figma itself differs between COM-01-A 12sp/textSub and COM-01-B 13sp/text), C-05/AR-02 (platform font metrics),
G-03 (accessibility), C-06/PR-01 (needs monochrome vector assets from design).
