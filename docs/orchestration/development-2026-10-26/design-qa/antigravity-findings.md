# Antigravity Independent Design-QA Findings (Step 1)

- **Reviewer**: `test` Antigravity (`term_48a82d48-03df-4ca5-8f10-9924db9a14a3`)
- **Task / Dispatch**: `task_dfc19b93fb85` / `ctx_2c5c78229f68`
- **Date**: 2026-10-26
- **Independence Attestation**: Written **before** reading `docs/orchestration/development-2026-10-26/design-qa/claude-findings.md`.
- **Evidence Inspected**:
  - Refreshed side-by-side / 50% overlay / pixel-diff strips (`docs/orchestration/development-2026-10-26/design-qa/compare/*-compare.png` and `diff-summary.json`, captured at `1080×2340 @ 480dpi = 360×780dp` with soft keyboard closed).
  - Figma node context snapshots (`docs/orchestration/development-2026-10-26/figma-*-context.txt`) and reference PNGs (`figma-*-reference.png`).
  - Android Compose source files (`core-ui/.../Theme.kt`, `core-ui/.../Components.kt`, `feature-auth/.../AuthScreens.kt`, `feature-provider/.../ProviderScreens.kt`).

---

## Executive Summary of Findings

| Category | High | Medium | Low | Total |
| --- | ---: | ---: | ---: | ---: |
| **Real Defects** (Code vs Figma Spec) | 0 | 8 | 12 | **20** |
| **Expected / Device Chrome / Mock / Scope** | 0 | 0 | 9 | **9** |
| **Total Logged Items** | **0** | **8** | **21** | **29** |

### Top Real Defects (Medium Severity)
1. **`AU-01` & `AI-01` (`auth`, `auth-id`)**: `AuthScaffold` default `topPadding = 48.dp` places `DsAppIcon` and the entire upper login form **`16dp` higher** than Figma (`pt-[24px] + spacer(24px) + gap-[16px] = 64dp` below the status bar).
2. **`AU-03` (`auth` `COM-01-A`)**: The `"인증번호 6자리"` field in the active OTP state is missing the trailing countdown timer **`"02:45"`** (`12sp Bold`, `#A35000`) and active surface styling (`#F3F4F6` fill + `1.5dp` `#111418` border in Figma `703:2803` vs `#FFFFFF` fill + `1dp` `#858C99` border in app).
3. **`AU-04` (`auth` `COM-01-A`)**: Missing the green helper row below the OTP field (`14dp` green check icon + `"인증번호를 보냈어요 · 문자가 오면 자동 입력돼요"`, `12sp Medium`, `#1E7A45` in Figma `703:2796`).
4. **`RG1-01` (`provider-registration` `REG-01` & `REG-03`)**: `Field()` uses Material 3 `OutlinedTextField` (`MinHeight = 56.dp`), so `Modifier.heightIn(min = 52.dp)` still renders each field at **`56dp` instead of Figma's `52dp` (`+4dp` per field row)**, shifting lower content down by `12–16dp`.
5. **`RG2-01` (`provider-reg2` `REG-02`)**: `EquipRow` uses `padding(16.dp, 6.dp, 0.dp, 6.dp)` (`6dp` vertical padding) instead of Figma's `py-[14px]` (`14dp` vertical padding), making each equipment card **`~8–10dp` shorter** (`~58–60dp` vs `68dp`) and causing a **`~24dp` cumulative upward shift** by the 4th card.
6. **`RG3-01` (`provider-reg3` `REG-03`)**: In `"이용 가능 기간"`, the `20dp` calendar icon is wired to `leadingIcon` (**left side**, `x=28dp`) instead of `trailingIcon` (**right side**, `x=312dp`) as in Figma (`760:3873`).
7. **`RV-01` (`provider-review` `HST-04`)**: The `"활동 계획서"` section header omits the right-aligned **`"전체 보기 >"`** action (`12sp Medium` `#5B6270` + `14dp` right chevron in Figma `707:3597`).
8. **`RV-02` (`provider-review` `HST-04`)**: The `"활동 계획서"` body text uses `13sp/18sp` in `c.text` (`#111418`) with `24dp` section vertical padding (`ProviderScreens.kt:337-339`) instead of Figma's `v3/Body` (`14sp/22sp`) in `color/text-sub` (`#5B6270`) with `20dp` vertical padding (`707:3594`, `707:3601`).

---

## 0. Global / Cross-Screen Findings

| ID | Screens | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- | --- |
| **G-01** | All 10 screens | System status bar & bottom navigation bar inset | `24dp` iOS/Galaxy mock status bar (`9:41`); `0dp` bottom navigation inset (pinned bottom CTAs end at `y=780dp`). | `24dp` Android 15 status bar + `24dp` (`72px`) gesture navigation bar inset (`safeDrawingPadding()` / `navigationBarsPadding()`), shifting pinned bottom CTA bars up by **`24dp`** (`y=756dp`). | Low | **Expected** (Device chrome / Android edge-to-edge inset compliance) |
| **G-02** | All 10 screens | Font family & local `TextStyle` letter-spacing | `Noto Sans KR` (`700` / `500` / `400`), `tracking-[-0.01em]`. | System `sans-serif` (Roboto / Noto Sans CJK KR). `DsType` (`Theme.kt:54`) sets `letterSpacing = (-0.01).em`, but local helper `t(...)` in `ProviderScreens.kt:91-96` (`Subhead`, `LabelBold`, `CaptionBold`, `BodyBold`) omits `letterSpacing = (-0.01).em`. | Low | **Real Defect (Low)** for missing `-0.01em` in `ProviderScreens.kt:91`; **Expected** for platform font metrics |
| **G-03** | `provider-registration`, `reg2..5`, `provider-review` | `TopBar` title horizontal start position | `px-[16px]` + `24dp` back icon + `gap-[8px]` → title starts at **`x = 48dp`**. | `padding(start = 4.dp)` + `48×48dp` back icon touch box → title starts at **`x = 52dp`** (`+4dp` right shift vs Figma). | Low | **Real Defect** (Minor `4dp` offset caused by `48dp` a11y touch box) |

---

## 1. `auth-role` (`COM-00` 첫 실행 · 역할 선택)
- **Compare Artifact**: `compare/auth-role-provider-compare.png` (`diffRatio: 0.1213`)
- **Figma Node**: `802:12876` / `812:2488`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **AR-01** | Initial default role selection (`RoleSelectionScreen`) | Frame `812:2488` shows `공간 제공자` selected (`#FFF1E8` bg, `2dp` `#FF8C09` border, CTA `"공간 제공자로 시작하기"`). | Defaults to `UserRole.CREATOR` (`AuthScreens.kt:99`); `auth-role-provider.png` captures the state after tapping `공간 제공자`, matching Figma. | Low | **Expected** (Interactive state; `auth-role-provider.png` matches Figma) |
| **AR-02** | `RoleOption` card height & vertical position of 2nd card (`공간 제공자`) | Card padding `18dp`, border `1dp`/`2dp`, 3-line text column (`26 + 4 + 22 + 4 + 16 = 72dp`) → total card height **`108dp`**, Card 2 starts `16dp` below Card 1. | Compose single-line `Text` heights are `~3dp` shorter (`~105dp` total card height), so Card 2 starts **`~3dp` higher** and ends **`~6dp` higher** than Figma. | Low | **Expected / Low** (Platform line-box height difference; optional `heightIn(min = 108.dp)`) |

---

## 2. `auth` (`COM-01-A` 휴대폰 로그인)
- **Compare Artifact**: `compare/auth-compare.png` (`diffRatio: 0.1488`)
- **Figma Node**: `802:12824` / `857:40790`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **AU-01** | Top offset above `DsAppIcon` (`AuthScaffold`) | `body` (`857:40790`) has `pt-[24px]` + `spacer` (`857:40791`, `h-[24px]`) + `gap-[16px]` = **`64dp`** below status bar (`y = 88dp`). | `AuthScaffold` (`AuthScreens.kt:64, 178`) uses `topPadding = 48` = **`48dp`** below status bar (`y = 72dp`), shifting `DsAppIcon`, headline, segmented tabs, and fields **`16dp` upward**. | **Medium** | **Real Defect** (`topPadding` should be `64` on `COM-01-A`) |
| **AU-02** | Field labels (`"휴대폰 번호"`, `"인증번호 6자리"`) typography, color & gap | `v3/Caption Strong` (`12sp Medium`, `16sp` line-height), color `color/text-sub` (`#5B6270`), label-to-input gap **`8dp`** (`703:2791`, `703:2802`). | `DsTextField` (`Components.kt:106-107`) uses `DsType.label` (`13sp Medium`, `18sp` line-height), color `Ds.colors.text` (`#111418`), gap **`6dp`** (matches `COM-01-B` `v3/TextField` token). | Low | **Real Defect** (Figma `COM-01-A` uses `12sp #5B6270` / `8dp` gap while `COM-01-B` uses `13sp #111418` / `6dp` gap) |
| **AU-03** | `"인증번호 6자리"` input box active state & countdown timer (`703:2803`) | Background `color/surface` (`#F3F4F6`), border **`1.5dp` `#111418`** (`color/text`), and trailing countdown timer **`"02:45"`** (`12sp Bold`, `#A35000` `color/point-text`). | Background `c.surfaceRaised` (`#FFFFFF`), border **`1dp` `#858C99`** (`c.lineStrong`), and **no trailing `"02:45"` timer** (`AuthScreens.kt:189-194`). | **Medium** | **Real Defect** (Missing inline `"02:45"` timer and active field surface/border styling) |
| **AU-04** | OTP sent helper line below `"인증번호 6자리"` (`703:2796` / `703:2797`) | `14×14dp` green check icon + `"인증번호를 보냈어요 · 문자가 오면 자동 입력돼요"` (`12sp Medium`, `#1E7A45` `color/success`, `gap-[6px]`). | Not rendered in `PhoneLoginScreen` (when `sendCode()` runs, shows orange `DsFakeDataBanner("개발용: 실제 문자는 발송되지 않았어요")` instead; in `app/auth.png`, neither is visible). | **Medium** | **Real Defect** (Green `#1E7A45` helper line + check icon from Figma `703:2796` is not implemented) |

---

## 3. `auth-id` (`COM-01-B` 아이디 로그인)
- **Compare Artifact**: `compare/auth-id-compare.png` (`diffRatio: 0.1368`)
- **Figma Node**: `802:12828` / `743:2956`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **AI-01** | Top offset above `DsAppIcon` (`AuthScaffold`) | `body` (`743:2956`) has `pt-[24px]` + `spacer` (`743:2957`, `h-[24px]`) + `gap-[16px]` = **`64dp`** below status bar (`y = 88dp`). | `AuthScaffold` (`AuthScreens.kt:217`) uses `topPadding = 48` (**`48dp`** below status bar), shifting `DsAppIcon`, headline, segmented tabs, and fields **`16dp` upward**. | **Medium** | **Real Defect** (Same root cause as `AU-01`) |
| **AI-02** | Input field values (`"아이디"`, `"비밀번호"`) | Filled sample values `"baegot_avenue"` and `"••••••••••••"`. | Captured with empty fields in `app/auth-id.png`. | Low | **Expected** (Capture state difference) |
| **AI-03** | `"비밀번호를 잊으셨나요?"` link container height | `20dp` height (`py-[2px]`, `743:2976`), sitting `16dp` below password box. | `Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd)` (`AuthScreens.kt:227`) for `48dp` accessibility touch target. | Low | **Expected** (Intentional `48dp` a11y touch target) |

---

## 4. `provider` (`HST-00` 내 공간 관리)
- **Compare Artifact**: `compare/provider-compare.png` (`diffRatio: 0.0754`)
- **Figma Node**: `802:13076` / `839:9984`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **PR-01** | Space card thumbnail central icon (`703:13861`, `703:13881`) | `61sp` `🏬` and `🖼️` rendered as translucent white (`rgba(255,255,255,0.75)`) monochrome outline art. | `Text(emoji, fontSize = 61.sp, color = Color.White.copy(alpha = .75f))` (`ProviderScreens.kt:224`), which Android Noto Color Emoji renders as **full-color bitmap emojis**. | Low | **Real Defect / Platform Difference** (Color emoji ignores white RGB tint; requires vector drawable to match Figma monochrome art) |
| **PR-02** | Card 1 `"공간 수정"` button state & card button height (`703:13875`) | Enabled (`1.0f` alpha, `#111418` text), button height **`44dp`**. | Intentionally disabled (`enabled = false`, `alpha = 0.45f`) per `M-01` (`HST-02` backlog), and button height raised to **`48dp`** (`heightIn(min = maxOf(height, 48).dp)`) for touch target compliance. | Low | **Expected** (Intentional backlog disable + `48dp` a11y touch target) |
| **PR-03** | Card 2 `"보완 내용 확인 후 재제출"` button background color (`703:13897`, below fold) | `btn-dark` uses `bg-[var(--color/text,#111418)]` (**`#111418` dark fill**) with `#FFFFFF` text (`color/on-danger`). | `ProviderScreens.kt:246` uses `c.danger` (**`#C8281C` red fill**, disabled at `0.45f` alpha) based on `frontend-definition.txt`. | Low | **Real Defect / Doc Discrepancy** (Figma node `703:13897` is `#111418`, whereas `frontend-definition.txt` mapped it to `danger`) |
| **PR-04** | `"새 공간 등록하기"` card border style (`703:13899`, below fold) | `1.5dp` **dashed** border in `#C4C9D0` (`color/inactive`). | `1.5dp` **solid** `BorderStroke(1.5.dp, c.inactive)` (`ProviderScreens.kt:198`, previously logged as `L-02`). | Low | **Real Defect** (Known `L-02`: solid instead of dashed border) |
| **PR-05** | Bottom 4-tab navigation bar (`839:9984` `내 공간 / 받은 신청 / 채팅 / 마이`) | `64dp` bottom navigation bar at `y=716..780dp`. | Omitted in `ProviderRoute` (`ProviderScreens.kt:51-57`) because `02` shared bottom navigation belongs to Kim Yeji's `common`/`user` scope per `AGENTS.md`. | Low | **Expected** (Authorized module/worktree ownership boundary) |

---

## 5. `provider-registration` (`HST-01` / `REG-01` 공간 등록 1단계 · 기본 정보)
- **Compare Artifact**: `compare/provider-registration-compare.png` (`diffRatio: 0.1430`)
- **Figma Node**: `802:13082` / `760:3716`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **RG1-01** | `Field()` input container height & vertical rhythm (`740:921`) | `v3/TextField` input box height is **`52dp`** (`h-[52px]`), unfocused border `1dp` `#858C99`. | `ProviderScreens.kt:546` uses M3 `OutlinedTextField` with `heightIn(min = 52.dp)`, which defaults to M3 `MinHeight = 56.dp` (**`56dp` height, `+4dp` per field row**), plus `2dp` `#FF8C09` focused border on `"최대 수용 인원"`, pushing lower elements down by **`~12–16dp`**. | **Medium** | **Real Defect** (`OutlinedTextField` is `56dp` tall instead of `52dp`) |
| **RG1-02** | Area field label copy & numeric unit suffixes (`I760:3728;740:920`, `I760:3729;740:920`) | Label is **`"전용 면적"`**, area value is **`"80㎡"`**, capacity value is **`"20명"`**. | Label is **`"전용 면적 (㎡)"`** (`ProviderScreens.kt:427`), and field values are plain digits **`"80"`** and **`"20"`** without unit suffixes. | Low | **Real Defect** (Label adds ` (㎡)` and values omit `"㎡"` / `"명"` suffixes) |
| **RG1-03** | Text field values (`"공간명"`, `"도로명 주소"`) | Korean sample text `"배곧 아브뉴프랑 팝업스토어 1층"` (`16 / 50`), `"경기도 시흥시 배곧4로 32-27"`. | ASCII text `"Baegot Popup Store 1F"` (`21 / 50`), `"Baegot-4ro 32-27"`. | Low | **Expected** (ADB `input text` ASCII limitation) |

---

## 6. `provider-reg2` (`REG-02` 공간 등록 2단계 · 비품)
- **Compare Artifact**: `compare/provider-reg2-compare.png` (`diffRatio: 0.1113`)
- **Figma Node**: `802:13083` / `760:3772`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **RG2-01** | `EquipRow` card height, internal vertical padding & card-to-card spacing (`760:3790`..`3808`) | Each card has `px-[16px] py-[14px]` (`14dp` top/bottom padding) + `40dp` text block (`16dp` caption + `2dp` gap + `22dp` value) = **`68dp` card height**, with **`12dp` gap** (`gap-[12px]`) between cards. | `EquipRow` (`ProviderScreens.kt:508`) uses `padding(16.dp, 6.dp, 0.dp, 6.dp)` (`6dp` vertical padding) and `0dp` label-to-input gap, making each card **`~58–60dp` tall (`-8 to -10dp` per card)** with `16dp` spacing (`417`), resulting in a **`~24dp` cumulative upward shift** by the 4th card. | **Medium** | **Real Defect** (`EquipRow` vertical padding is `6dp` instead of `14dp`, shrinking cards by `~8–10dp` each) |
| **RG2-02** | Equipment values & 4th card (`"정보 없음"`) placeholder text | Korean values; 4th card (`760:3811`) shows `"음향 스피커 구비 여부"` (`14sp Regular`, `#5B6270`). | Rows 1–3 have ASCII values; 4th card is empty and displays generic placeholder `"입력해 주세요"` (`14sp Medium`, `#5B6270`). | Low | **Expected / Low** (ASCII test input + generic empty placeholder) |

---

## 7. `provider-reg3` (`REG-03` 공간 등록 3단계 · 일정·요금)
- **Compare Artifact**: `compare/provider-reg3-compare.png` (`diffRatio: 0.1175`)
- **Figma Node**: `802:13084` / `760:3852`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **RG3-01** | `"이용 가능 기간"` calendar icon position (`760:3873` / `760:3875`) | Date text `"2026.11.01 ~ 11.30"` is on the **left** (`x=32dp`); `20dp` calendar icon is on the **right (trailing)** (`x=312dp`). | `ProviderScreens.kt:440, 548` passes calendar icon as `leadingIcon`, placing the icon on the **left** (`x=28dp`) and shifting the date text right (`x=64dp`). | **Medium** | **Real Defect** (Calendar icon wired to `leadingIcon` instead of `trailingIcon`) |
| **RG3-02** | `"기본 요금"` label copy & value formatting (`I760:3867;740:920`) | Label is **`"기본 요금 (1일)"`**, value is **`"30,000원"`**. | Label is **`"기본 요금 (1일, 원)"`** (`ProviderScreens.kt:438`), value is unformatted **`"50000"`**. | Low | **Real Defect** (Label adds `, 원` and input value lacks comma/unit formatting) |
| **RG3-03** | Field height (`56dp` vs `52dp`) & `"가격 협의 받기"` card vertical position (`760:3879`) | Two `52dp` fields; `"가격 협의 받기"` card has `py-[14px]`. | Two `56dp` M3 `OutlinedTextField`s (`+8dp` cumulative shift) and `padding(16.dp, 12.dp)` on `"가격 협의 받기"`. | Low | **Real Defect** (Same `56dp` `OutlinedTextField` height issue as `RG1-01`) |

---

## 8. `provider-reg4` (`REG-04` 공간 등록 4단계 · 증빙)
- **Compare Artifact**: `compare/provider-reg4-compare.png` (`diffRatio: 0.1201`)
- **Figma Node**: `802:13085` / `760:3939`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **RG4-01** | `FileRow` subtitle copy, trailing `"삭제"` button & 2-line wrapping (`760:3954`, `760:3963`) | 1-line subtitle `"✓ 업로드 완료 · 제공 권한 증빙"` / `"✓ 업로드 완료 · 입구·내부"`, **no `"삭제"` button**, card height **`68dp`**. | Subtitle is `"모의 첨부 · 실제 업로드 없음 · 제공 권한 증빙"` + trailing `TextButton("삭제")` (`ProviderScreens.kt:455-456, 531`), forcing the subtitle onto **2 lines**, increasing each card height to **`~84dp` (`+16dp` each)** and pushing `"파일 추가"` & `"검수 방식"` down by **`~32dp`**. | **Medium** | **Real Defect (Layout Wrapping & Extra `"삭제"` Button)** / **Expected (Mock Disclaimer Requirement)** |
| **RG4-02** | `"파일 추가"` button border style & copy (`760:3970`) | `1.5dp` **dashed** border in `#858C99` (`color/line-strong`), label **`"파일 추가"`**. | `1dp` **solid** border in `#E6E8EC` (`c.line`, `ProviderScreens.kt:458`), label **`"파일 추가 (모의)"`**. | Low | **Real Defect** (`1dp` solid `c.line` instead of `1.5dp` dashed `c.lineStrong`; `" (모의)"` suffix is intentional mock label) |
| **RG4-03** | 2nd file card title (`"현장 사진 1장"` vs `"현장 사진 2장"`) | `"현장 사진 2장"` (`760:3967`). | `"현장 사진 1장"` (`photoCount = 1` in capture). | Low | **Expected** (Capture state difference) |

---

## 9. `provider-reg5` (`REG-05` 공간 등록 5단계 · 제출 확인)
- **Compare Artifact**: `compare/provider-reg5-compare.png` (`diffRatio: 0.1110`)
- **Figma Node**: `802:13086` / `760:4030`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **RG5-01** | Summary card Row 2 (`"기본 요금 · 비품"`) copy suffix (`760:4052`) | `"30,000원/일 · 비품 4분류 입력 완료"` (ends with **`"입력 완료"`**). | `"50,000원/일 · 비품 3분류 입력"` (`ProviderScreens.kt:468` ends with **`"입력"`**, omitting `" 완료"`). | Low | **Real Defect** (Missing `" 완료"` suffix in `ProviderScreens.kt:468`) |
| **RG5-02** | Summary dynamic values & mock submission disclaimer (`ProviderScreens.kt:467-471`) | Static sample summary (`"배곧 아브뉴프랑 팝업A"`, `"30,000원/일"`, `"4분류"`, `"2장"`), no disclaimer below card. | Reflects wizard inputs from Steps 1–4 (`"Baegot Popup Store 1F"`, `"50,000원/일"`, `"3분류"`, `"1장 (모의)"`) + mock notice `"서버 연동 전이라 검수 요청은 이 기기 안에서만 모의로 처리돼요."` | Low | **Expected** (Dynamic wizard state + mandatory mock notice per `AGENTS.md`) |

---

## 10. `provider-review` (`HST-04` 받은 신청 검토)
- **Compare Artifact**: `compare/provider-review-compare.png` (`diffRatio: 0.1068`)
- **Figma Node**: `802:13078` / `707:3563`

| ID | Element | Figma Value | App Value | Severity | Verdict |
| --- | --- | --- | --- | --- | --- |
| **RV-01** | `"활동 계획서"` header trailing action (`707:3595` / `707:3597`) | Right-aligned **`"전체 보기"`** (`12sp Medium`, `#5B6270`) + `14×14dp` right chevron icon (`707:3599`). | **Completely omitted** (`ProviderScreens.kt:338` renders only `Text("활동 계획서")`). | **Medium** | **Real Defect** (Missing `"전체 보기 >"` action on `"활동 계획서"` header) |
| **RV-02** | `"활동 계획서"` body text typography/color & section vertical padding (`707:3594`, `707:3601`) | Section padding `px-[16px] py-[20px]` (`20dp` vertical); body text is `v3/Body` (**`14sp Regular`, line-height `22sp`**, color `color/text-sub` **`#5B6270`**). | Section padding `padding(16.dp, 24.dp)` (`24dp` vertical); body text is `t(13, 18)` (**`13sp Regular`, line-height `18sp`**, color `c.text` **`#111418`**, `ProviderScreens.kt:339`), shifting `"승인 전 확인"` up by `~10dp`. | **Medium** | **Real Defect** (Wrong font size/line-height `13/18sp` vs `14/22sp`, wrong color `#111418` vs `#5B6270`, and `24dp` vs `20dp` padding) |
| **RV-03** | Bottom CTA bar top divider border (`707:3637`) | `border-t border-[#e6e8ec]` (**`1dp` top border** in `color/line` `#E6E8EC`), `pt-[12px] pb-[20px]`. | `Row(Modifier.fillMaxWidth().background(c.surfaceRaised)...)` (`ProviderScreens.kt:367`) has **no top border**. | Low | **Real Defect** (Missing `1dp` `#E6E8EC` top divider on bottom CTA bar) |
| **RV-04** | Summary card (`card · 신청 요약`) key/value font size & weight (`707:3582`..`3588`) | Keys (`"공간"`, `"희망 기간"`) are **`13sp Regular`** (`#5B6270`); values are **`13sp Bold`** (`#111418`); `"최종 합의 금액"` label is **`13sp Bold`**. | `KV()` (`ProviderScreens.kt:395-398`) uses `DsType.caption` (**`12sp Regular`**) for keys, `DsType.captionMedium` (**`12sp Medium`**) for values, and `CaptionBold` (**`12sp Bold`**) for `"최종 합의 금액"`. | Low | **Real Defect** (`12sp` / `Medium` instead of Figma's `13sp` / `Bold`) |
