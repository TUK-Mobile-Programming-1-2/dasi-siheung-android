# Antigravity Independent Design-QA Findings — Round 2 (Step 1)

- **Reviewer**: `test` Antigravity (`term_48a82d48-03df-4ca5-8f10-9924db9a14a3`)
- **Task / Dispatch**: `task_5f4daee6a6fc` / `ctx_01b7277f14f4`
- **Date**: 2026-10-26
- **Independence Attestation**: Written **before** reading `docs/orchestration/development-2026-10-26/design-qa/claude-round2.md`.
- **Evidence Inspected**:
  - Round 2 compare strips (`docs/orchestration/development-2026-10-26/design-qa/compare/*-compare.png`) and `diff-summary.json`.
  - Updated Kotlin source files (`core-ui/.../Components.kt`, `feature-auth/.../AuthScreens.kt`, `feature-auth/.../AuthViewModels.kt`, `feature-provider/.../ProviderScreens.kt`).
  - Final agreed fix list in `docs/orchestration/development-2026-10-26/design-qa/joint-comparison.md` (Section 5, 18 items).

---

## Executive Summary

- **Total Fix-List Items Verified**: **18**
  - **Pass**: **15** (`C-01/AU-03`, `C-02/AU-04`, `C-03/AU-01/AI-01`, `C-07`, `C-08/RG1-01/RG3-03`, `C-09/RG1-02`, `C-11/RG3-02`, `C-12/RG3-01`, `C-14/RG4-02`, `C-16/RV-01+RV-03`, `RG5-01`, `RV-04`, `PR-03`, `PR-04`, `G-02`)
  - **Partial**: **3** (`C-10/RG2-01`, `C-13/RG4-01`, `C-15/RV-02`)
  - **Fail**: **0**
- **New / Exposed Layout Regressions Identified**: **2** (`R2-NEW-01` on `provider-review` `HST-04` and `R2-NEW-02` exposed on `auth-id` `COM-01-B`, both caused by `Modifier.heightIn(min = 48.dp)` touch-target wrappers inflating row heights inside padded containers).

---

## 1. Item-by-Item Verification of the Agreed Fix List (18 Items)

| # | Fix-List ID | Screen(s) | Status | Verification Evidence (Compare Image & Code) |
| --- | --- | --- | --- | --- |
| 1 | **C-01 / AU-03** | `auth` (`COM-01-A`) | **Pass** | `DsTextField` (`Components.kt:116, 125-130`) applies `c.surface` (`#F3F4F6`) fill and `1.5.dp` `c.text` (`#111418`) border when focused. `PhoneLoginScreen` (`AuthScreens.kt:195-197`) renders live trailing countdown timer (`"02:53"` in `auth-compare.png`) in `12sp Bold` `c.pointText` (`#A35000`). |
| 2 | **C-02 / AU-04** | `auth` (`COM-01-A`) | **Pass** | `DsTextField` (`Components.kt:152`) and `PhoneLoginScreen` (`AuthScreens.kt:198`) render `"✓ 인증번호를 보냈어요 · 문자가 오면 자동 입력돼요"` in `DsType.captionMedium` (`12sp Medium`) and `c.success` (`#1E7A45`) below the OTP field (`auth-compare.png`). |
| 3 | **C-03 / AU-01 / AI-01** | `auth`, `auth-id` (`COM-01-A/B`) | **Pass** | `PhoneLoginScreen` (`AuthScreens.kt:179`) and `IdLoginScreen` (`AuthScreens.kt:222`) pass `topPadding = 64` to `AuthScaffold`. In `auth-compare.png` (`diffRatio: 0.1488 → 0.1196`) and `auth-id-compare.png` (`diffRatio: 0.1368 → 0.1043`), the logo, headline, segmented control, and text fields align with Figma. *(See `R2-NEW-02` below for the exposed offset on `"비밀번호를 잊으셨나요?"`.)* |
| 4 | **C-07** | `provider` (`HST-00`) | **Pass** | `HomeScreen` (`ProviderScreens.kt:186`) increased `stats` outer bottom padding from `8.dp` to `12.dp` (`12 + 8 = 20dp` gap before Card 1). In `provider-compare.png` (`diffRatio: 0.0754 → 0.0647`), Card 1 thumbnail and title align within `~2dp` of Figma. |
| 5 | **C-08 / RG1-01 / RG3-03** | `provider-registration` (`REG-01`), `reg3` | **Pass** | `Field()` (`ProviderScreens.kt:565-573`) now delegates to `DsTextField` (`52dp` height) instead of M3 `OutlinedTextField` (`56dp`). All input boxes and lower cards on `REG-01` (`diffRatio: 0.1430 → 0.1371`) and `REG-03` (`diffRatio: 0.1175 → 0.1062`) align vertically with Figma. |
| 6 | **C-09 / RG1-02** | `provider-registration` (`REG-01`) | **Pass** | Labels (`ProviderScreens.kt:447-448`) are now `"전용 면적"` and `"최대 수용 인원"`, and `NumberUnitTransformation("㎡")` / `NumberUnitTransformation("명")` (`Components.kt:184-196`) display `"80㎡"` and `"20명"` in `provider-registration-compare.png`. |
| 7 | **C-10 / RG2-01** | `provider-reg2` (`REG-02`) | **Partial** | **Vertical height & spacing pass**: `EquipRow` (`ProviderScreens.kt:530, 534`) uses `padding(16.dp, 14.dp, 0.dp, 14.dp)` + `Spacer(Modifier.height(2.dp))`, and Step 2 wraps the rows in `Column(verticalArrangement = Arrangement.spacedBy(12.dp))` (`454`), aligning all 4 cards vertically with Figma in `provider-reg2-compare.png`.<br>**Remaining minor offset (`Low`)**: Trailing `Box(Modifier.size(48.dp))` (`541`) with `end = 0.dp` padding places the `18dp` edit icon center `24dp` from the right edge (`x = 320dp`) instead of Figma's `16dp padding + 16dp half-button = 32dp` (`x = 312dp`), shifting all 4 pencil icons **`8dp` right**. |
| 8 | **C-11 / RG3-02** | `provider-reg3` (`REG-03`) | **Pass** | `ProviderScreens.kt:460` uses label `"기본 요금 (1일)"` and `NumberUnitTransformation("원", grouped = true)`, rendering `"50,000원"` in `provider-reg3-compare.png`. |
| 9 | **C-12 / RG3-01** | `provider-reg3` (`REG-03`) | **Pass** | `ProviderScreens.kt:462, 572` passes `trailing = R.drawable.provider_ic_calendar`, placing the `20dp` calendar icon on the right side of `"이용 가능 기간"` and matching Figma in `provider-reg3-compare.png`. |
| 10 | **C-13 / RG4-01** | `provider-reg4` (`REG-04`) | **Partial** | **1-line subtitle passes**: `FileRow` subtitles (`"✓ 모의 첨부 · 제공 권한 증빙"`, `"✓ 모의 첨부 · 입구·내부"`, `ProviderScreens.kt:477-478`) now fit on 1 line, and `"삭제"` is intentionally retained.<br>**Remaining vertical shift (`~24dp` downward shift in `provider-reg4-compare.png`)**: (1) `TextButton(onRemove, Modifier.heightIn(min = 48.dp))` (`554`) inside `padding(14.dp)` forces each `FileRow` height to **`76dp` (`14 + 48 + 14`) instead of Figma's `68dp` (`14 + 40 + 14`) (`+8dp` × 2 cards = `+16dp`)**; (2) Step 4 (`476-484`) still uses the outer `Column`'s `Arrangement.spacedBy(16.dp)` (`437`) instead of Figma's `gap-[12px]` (`760:3950`), adding another **`+4dp` × 2 gaps = `+8dp`**. |
| 11 | **C-14 / RG4-02** | `provider-reg4` (`REG-04`) | **Pass** | `"파일 추가 (모의)"` (`ProviderScreens.kt:480, 576-582`) uses `.dashedBorder(c.lineStrong, 14.dp)` (`1.5dp` dashed `#858C99` border), matching Figma `760:3970`. |
| 12 | **C-15 / RV-02** | `provider-review` (`HST-04`) | **Partial** | **Plan body typography & `20dp` section padding pass**: `ProviderScreens.kt:349, 358` uses `Modifier.padding(16.dp, 20.dp)` and `Text(r.plan, style = DsType.body, color = c.textSub, ...)` (`14sp/22sp` `#5B6270`).<br>**New layout regression (`R2-NEW-01`, `Medium`)**: Wrapping `"전체 보기 >"` in `Row(Modifier.heightIn(min = 48.dp)...)` (`353`) inflated the header `Row` from `24dp` to `48dp` (`+24dp`), pushing `"활동 계획서"` title down by `+12dp`, adding `+12dp` extra gap before the plan text, and pushing `"승인 전 확인"` down by `~12–14dp` in `provider-review-compare.png` (`diffRatio: 0.1068 → 0.1104`). |
| 13 | **C-16 / RV-01 + RV-03** | `provider-review` (`HST-04`) | **Pass** | `"전체 보기 >"` (`ProviderScreens.kt:353-356`) is rendered on the right of the `"활동 계획서"` header and toggles 3-line truncation (`maxLines = if (expanded) Int.MAX_VALUE else 3`), and the bottom CTA bar (`386`) draws a `1dp` `c.line` (`#E6E8EC`) top border via `drawBehind`. *(See `R2-NEW-01` for the `48dp` header height side-effect.)* |
| 14 | **RG5-01** | `provider-reg5` (`REG-05`) | **Pass** | `ProviderScreens.kt:490` appends `" 완료"`, rendering `"50,000원/일 · 비품 3분류 입력 완료"` in `provider-reg5-compare.png`. |
| 15 | **RV-04** | `provider-review` (`HST-04`) | **Pass** | `KV()` (`ProviderScreens.kt:415-418`) uses `t(13, 18)` (`13sp Regular`) for keys and `t(13, 18, FontWeight.Bold)` (`13sp Bold`) for values, and `"최종 합의 금액"` (`344`) uses `t(13, 18, FontWeight.Bold)`. |
| 16 | **PR-03** | `provider` (`HST-00`, below fold) | **Pass** | `ProviderScreens.kt:258` uses `Btn("보완 내용 확인 후 재제출", c.text, c.bg, Modifier.fillMaxWidth(), enabled = false) {}` (`#111418` fill, `#FFFFFF` text), matching Figma `703:13897`. |
| 17 | **PR-04** | `provider` (`HST-00`, below fold) | **Pass** | `ProviderScreens.kt:210` applies `.dashedBorder(c.inactive, 18.dp)` (`1.5dp` dashed `#C4C9D0` border) to the `"새 공간 등록하기"` card. |
| 18 | **G-02** | `provider` screens | **Pass** | `ProviderScreens.kt:103-104` adds `letterSpacing = (-0.01).em` to `private fun t(...)`. |

---

## 2. New or Exposed Regressions in Round 2

| ID | Screen | Element | Figma Value | App Round 2 Value | Severity | Root Cause & Fix |
| --- | --- | --- | --- | --- | --- | --- |
| **R2-NEW-01** | `provider-review` (`HST-04`) | `"활동 계획서"` header `Row` height & vertical position of `"활동 계획서"` / `"승인 전 확인"` | Header row is **`24dp` tall** (`20dp` below divider); gap to plan body is **`10dp`**; `"승인 전 확인"` title at `y ≈ 514dp`. | Header row is **`48dp` tall** due to `Row(Modifier.heightIn(min = 48.dp))` on `"전체 보기 >"` (`ProviderScreens.kt:353`), pushing `"활동 계획서"` title down **`+12dp`** (`32dp` below divider), increasing header-to-body gap to **`22dp`**, and pushing `"승인 전 확인"` down **`~12–14dp`** (`y ≈ 528dp`). | **Medium** | `Modifier.heightIn(min = 48.dp)` on `"전체 보기 >"` expands the header `Row` by `+24dp`. Keep the `24dp` visual row height (or compensate top/bottom padding by `-12dp` on the section/header) if a `48dp` touch target is used. |
| **R2-NEW-02** | `auth-id` (`COM-01-B`) | `"비밀번호를 잊으셨나요?"` vertical position | `20dp`-tall row (`py-[2px]`, `743:2976`), sitting `16dp` below password box (`text top = +18dp`). | `Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd)` (`AuthScreens.kt:232`) centers the `18dp` text inside a `48dp` box (`text top = 16 + 15 = +31dp`), sitting **`~13dp` lower** than Figma in `auth-id-compare.png` (previously masked in Round 1 by the `-16dp` `topPadding` bug). | Low | Use `contentAlignment = Alignment.TopEnd` (or reduce the preceding `Arrangement.spacedBy(16.dp)` gap) so the `48dp` touch target extends downward into empty space rather than pushing the text down by `15dp`. |
| **R2-NOTE-01** | `provider-reg4` (`REG-04`) | `"검수 방식"` `Note` body text line wrapping (`760:3977`) | `"관리자가 주소 · 호실 · 면적 · 용도와 제공 권한을 확인해요."` (spaces around middle dots ` · `) wraps to **2 lines**. | `"관리자가 주소·호실·면적·용도와 제공 권한을 확인해요."` (`ProviderScreens.kt:484`, no spaces around `·`) fits on **1 line**, making the `Note` box `~16dp` shorter than Figma. | Low | Pre-existing minor copy spacing difference (`·` vs ` · `), now more noticeable in `provider-reg4-compare.png`. |
