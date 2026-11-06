# Joint Figma-vs-App Design-QA Comparison — Round 2 (Step 2)

- **Reviewers**:
  - `test` Claude (`term_b41ccaeb-81ed-49be-b9b0-19f9aeab1bb3`) — Independent Round 2 report: `design-qa/claude-round2.md`
  - `test` Antigravity (`term_48a82d48-03df-4ca5-8f10-9924db9a14a3`) — Independent Round 2 report: `design-qa/antigravity-round2.md`
- **Date**: 2026-10-26
- **Diff Ratio Summary (Round 1 → Round 2)**:
  - `auth`: `14.9% → 12.0%` | `auth-id`: `13.7% → 10.4%` | `provider`: `7.5% → 6.5%` | `provider-registration`: `14.3% → 13.7%` | `provider-reg2`: `11.1% → 10.9%` | `provider-reg3`: `11.8% → 10.6%` | `provider-reg4`: `12.0% → 12.0%` | `provider-reg5`: `11.1% → 11.1%` | `provider-review`: `10.7% → 11.0%` | `auth-role-provider`: `12.1% → 12.1%`

---

## 1. Agreed Results on the Round 1 Fix List (18 Items)

Both reviewers independently verified that **15 of the 18 fix-list items pass completely**, and both identified the same remaining vertical spacing issue on `REG-04` (`C-13/RG4-01` / `R2-02`) and the `HST-04` vertical overshoot (`C-15/RV-02`, `RV-04` / `R2-01`, `R2-03`, `R2-NEW-01`).

| Fix Item | Screen(s) | Claude R2 | Antigravity R2 | Joint Round 2 Verdict |
| --- | --- | --- | --- | --- |
| **C-01 / AU-03** (OTP active style + live countdown) | `auth` (`COM-01-A`) | PASS | PASS | **PASS** — Focused field has `#F3F4F6` fill, `1.5dp` `#111418` border, and live `#A35000` `mm:ss` countdown (`02:53`). |
| **C-02 / AU-04** (Green OTP sent helper) | `auth` (`COM-01-A`) | PASS | PASS | **PASS** — `"✓ 인증번호를 보냈어요 · 문자가 오면 자동 입력돼요"` in `#1E7A45` (`c.success`). |
| **C-03 / AU-01 / AI-01** (`topPadding = 64`) | `auth`, `auth-id` (`COM-01-A/B`) | PASS | PASS | **PASS** — Logo, headline, segmented control, and text fields align with Figma within `~1dp`. |
| **C-07** (`HST-00` first card offset `+4dp`) | `provider` (`HST-00`) | PASS | PASS | **PASS** — `stats` bottom padding increased to `12.dp` (`20dp` total gap); Card 1 overlays Figma within `~2dp`. |
| **C-08 / RG1-01 / RG3-03** (`52dp` `DsTextField`) | `provider-registration`, `reg3` | PASS | PASS | **PASS** — `Field()` uses `52dp` `DsTextField`; fields and lower elements align with Figma. |
| **C-09 / RG1-02** (Area/capacity labels & units) | `provider-registration` (`REG-01`) | PASS | PASS | **PASS** — Labels `"전용 면적"`, `"최대 수용 인원"` and formatted values `"80㎡"`, `"20명"`. |
| **C-10 / RG2-01** (`EquipRow` height & `12dp` gap) | `provider-reg2` (`REG-02`) | PASS | Partial (Low icon x-offset) | **PASS (vertical layout)** — All 4 rows match Figma vertically (`14dp` v-padding, `2dp` inner gap, `12dp` row gap). *(See Section 2 for `8dp` right offset on the trailing edit icon.)* |
| **C-11 / RG3-02** (Price label & `NumberUnitTransformation`) | `provider-reg3` (`REG-03`) | PASS | PASS | **PASS** — Label `"기본 요금 (1일)"`, formatted value `"50,000원"`. |
| **C-12 / RG3-01** (Trailing calendar icon) | `provider-reg3` (`REG-03`) | PASS | PASS | **PASS** — Calendar icon is on the right (`trailing`) and aligns with Figma. |
| **C-13 / RG4-01** (`FileRow` 1-line subtitle; `삭제` kept) | `provider-reg4` (`REG-04`) | PASS for wrap; Partial height (`R2-02`) | Partial (`+24dp` shift) | **PARTIAL (`R2-02`)** — Subtitle is now 1 line, but each `FileRow` is `76dp` vs `66–68dp` due to the `48dp` `"삭제"` target inside `14dp` padding (`+8–10dp` × 2), and row gap is `16dp` vs `12dp` (`+4dp` × 2). |
| **C-14 / RG4-02** (`"파일 추가"` `1.5dp` dashed `line-strong`) | `provider-reg4` (`REG-04`) | PASS | PASS | **PASS** — `.dashedBorder(c.lineStrong, 14.dp)` renders `1.5dp` dashed `#858C99` border. |
| **C-15 / RV-02** (Plan body style & section spacing) | `provider-review` (`HST-04`) | PASS style; `+11dp` lower (`R2-01`, `R2-03`) | Partial (`R2-NEW-01`) | **PARTIAL / OVERSHOT** — See Section 3 root-cause reconciliation (`figma-provider-review-context.txt:33-78`). |
| **C-16 / RV-01** (`"전체 보기 >"` toggle link) | `provider-review` (`HST-04`) | PASS | PASS | **PASS** — Present and toggles 3-line truncation (`전체 보기` / `접기`). |
| **C-16 / RV-03** (Bottom CTA `1dp` top border) | `provider-review` (`HST-04`) | PASS | PASS | **PASS** — `1dp` `c.line` (`#E6E8EC`) top line drawn via `drawBehind`. |
| **RG5-01** (`"입력 완료"` suffix on `REG-05`) | `provider-reg5` (`REG-05`) | PASS | PASS | **PASS** — Renders `"50,000원/일 · 비품 3분류 입력 완료"`. |
| **RV-04** (`KV` `13sp` & `Bold` values) | `provider-review` (`HST-04`) | Partial (`R2-01` `18sp` vs `16sp` line-height) | PASS | **REVERT NEEDED (`R2-01`)** — See Section 3 (`figma-provider-review-context.txt:33-57` specifies `12sp/16sp`). |
| **PR-03** (`재제출` dark fill `c.text`/`c.bg`) | `provider` (`HST-00`, below fold) | PASS by code | PASS | **PASS** — `Btn("보완 내용 확인 후 재제출", c.text, c.bg, ..., enabled = false)`. |
| **PR-04** (`새 공간 등록하기` dashed border) | `provider` (`HST-00`, below fold) | PASS by code | PASS | **PASS** — `.dashedBorder(c.inactive, 18.dp)`. |
| **G-02** (`-0.01em` letter-spacing on `t(...)`) | `provider` screens | PASS by code | PASS | **PASS** — `ProviderScreens.kt:104` includes `letterSpacing = (-0.01).em`. |

---

## 2. Single-Reviewer Items & Re-Check Verdicts

| ID | Found By | Screen | Finding | Joint Re-Check Verdict |
| --- | --- | --- | --- | --- |
| **R2-01** & **R2-03** | Claude | `provider-review` (`HST-04`) | `KV` row pitch is `~2dp` taller per row (`18sp` vs `16sp`), and `14sp` plan body wraps `"전\n시"` onto a 3rd line, pushing `"승인 전 확인"` down `~11dp`. | **Confirmed & Reconciled with `R2-NEW-01`** (see Section 3 below: `figma-provider-review-context.txt` confirms `KV` is `12sp/16sp` and plan body is `13sp/18sp #111418`, which stays on 2 lines!). |
| **R2-NEW-01** | Antigravity | `provider-review` (`HST-04`) | Adding `Row(Modifier.heightIn(min = 48.dp))` for `"전체 보기 >"` increased the header `Row` height from `24dp` (Round 1) to `48dp` (vs `42dp` in Figma `707:3597` `py-[13px]`). | **Confirmed & Reconciled with `R2-01`/`R2-03`** (see Section 3 below). |
| **R2-NEW-02** | Antigravity | `auth-id` (`COM-01-B`) | With `topPadding = 64` fixed, `"비밀번호를 잊으셨나요?"` sits `~13dp` lower than Figma because `Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd)` (`AuthScreens.kt:232`) vertically centers the `18dp` link inside a `48dp` touch box (`+15dp` top offset) instead of top-aligning it. | **Confirmed (`Low`)** — Intentional `48dp` a11y touch target; changing `contentAlignment` to `Alignment.TopEnd` preserves the `48dp` target without pushing the label down. |
| **C-10 icon x-offset** | Antigravity | `provider-reg2` (`REG-02`) | Trailing edit pencil icon (`18dp`) in `EquipRow` (`ProviderScreens.kt:530, 541`) is centered inside a `48dp` box with `0dp` right padding (`24dp` from right edge, `x=320dp`), whereas Figma (`760:3790`, `px-[16px]` + `32dp` button) centers it `32dp` from the right edge (`x=312dp`, `8dp` left). | **Confirmed (`Low`)** — Side effect of the `48dp` touch box with `end = 0.dp` padding (same class as `G-03`). |
| **R2-NOTE-01** | Antigravity | `provider-reg4` (`REG-04`) | `"검수 방식"` `Note` body (`ProviderScreens.kt:484`) omits spaces around middle dots (`"주소·호실·면적·용도"`), so it stays on 1 line whereas Figma (`760:3977` `"주소 · 호실 · 면적 · 용도"`) wraps to 2 lines. | **Confirmed (`Low`)** — Minor copy punctuation spacing difference. |

---

## 3. Disagreements & Root-Cause Reconciliation on `HST-04` (`provider-review`)

In Round 1, `"활동 계획서"` and `"승인 전 확인"` on `HST-04` sat `~14dp` **higher** than Figma, and in Round 2 they sit `~11–14dp` **lower** than Figma (`diffRatio: 10.7% → 11.0%`). Re-checking `figma-provider-review-context.txt` lines 33–78 resolves the exact mechanism and reconciles `C-15/RV-02`, `RV-04`, `R2-01`, `R2-03`, and `R2-NEW-01`:

1. **Why Round 1 Was `~14dp` Higher**:
   - In `figma-provider-review-context.txt:66` (`707:3597`), the `"전체 보기 >"` button inside the `"활동 계획서"` header has `py-[13px]` around `16px`-line-height text, making the Figma header row **`42dp` tall (`13 + 16 + 13 = 42dp`)** inside a `py-[24px]` section (`707:3594`).
   - Because Round 1 omitted `"전체 보기 >"`, the Round 1 header row was only **`24dp` tall** (`18dp` shorter than Figma's `42dp`), which shifted `"활동 계획서"` title up by `9dp` and everything below it up by `18dp`!
2. **Why Round 1's `KV` (`12sp/16sp`) and Plan Body (`13sp/18sp #111418`, `padding(16.dp, 24.dp)`) Were Actually Exact**:
   - `figma-provider-review-context.txt:33-57` (`707:3583`..`707:3591`) explicitly specifies `text-[12px] leading-[16px]` (`Regular` `#5b6270` for keys, `Medium` `#111418` for values, `Bold` `#111418` for `"최종 합의 금액"`). Round 1's `DsType.caption` / `DsType.captionMedium` / `CaptionBold` matched Figma `100%` (Antigravity's Round 1 `RV-04` reading of `13sp` was mistaken).
   - `figma-provider-review-context.txt:61, 75` (`707:3594`, `707:3601`) explicitly specifies `py-[24px]` on the section and `text-[13px] leading-[18px] text-[#111418]` on the plan body text (`"시흥 로컬 청년 창작자들과 함께 자체 제작 수공예품을 전시 및 판매합니다."`). At `13sp`, it fits on **2 lines** in both Figma and Android (eliminating Claude's `R2-03` 3-line `"전\n시"` wrap!).
3. **Why Round 2 Overshot Downward by `~11–14dp`**:
   - Once `"전체 보기 >"` was added in Round 2 with a `48dp` touch box (`+6dp` over Figma's `42dp` `707:3597`), the missing `18dp` header height from Round 1 was already restored (`+24dp` total, `-8dp` from `py 24→20dp` = `+16dp`), AND changing `KV` to `13sp/18sp` (`+4dp`) + plan body to `14sp/22sp` (wrapping to 3 lines = `+26dp`) pushed the lower screen down past Figma.

---

## 4. Final Remaining-Defect List (Post-Round 2)

| ID | Screen(s) | Severity | Remaining Defect & Exact Fix | Status |
| --- | --- | --- | --- | --- |
| **R2-01 + R2-03 + R2-NEW-01** | `provider-review` (`HST-04`) | **Low–Medium** | **Overshoot on `HST-04` summary card & plan section (`ProviderScreens.kt:344, 349, 353, 358, 415-418`)**:<br>1. Revert `KV()` (`415-418`) to `DsType.caption` (`12sp/16sp Regular`) for keys and `DsType.captionMedium` (`12sp/16sp Medium`) for values, and `"최종 합의 금액"` (`344`) to `CaptionBold` (`12sp/16sp Bold`) per `707:3583`..`3591`.<br>2. Revert plan body (`358`) to `t(13, 18)` + `c.text` (`#111418`) per `707:3601` (keeps 2-line wrap matching Figma) and section padding (`349`) to `padding(16.dp, 24.dp)` (or `padding(16.dp, 21.dp)` to offset the `48dp` vs `42dp` `"전체 보기 >"` touch target). | Open (Trivial revert in `ProviderScreens.kt`) |
| **R2-02 (`C-13/RG4-01`)** | `provider-reg4` (`REG-04`) | **Low** | **`FileRow` height (`76dp` vs `68dp`) and step-3 row gap (`16dp` vs `12dp`) (`ProviderScreens.kt:476-484, 547, 554`)**:<br>1. Wrap Step 3 items (`477-484`) in `Column(verticalArrangement = Arrangement.spacedBy(12.dp))` (just like Step 1 `REG-02` at line `454`) to match Figma `760:3950` `gap-[12px]`.<br>2. In `FileRow` (`547`), use `padding(horizontal = 14.dp, vertical = 10.dp)` so the `48dp` `"삭제"` `TextButton` yields `10 + 48 + 10 = 68dp` total card height matching Figma `760:3954`. | Open |
| **R2-NEW-02** | `auth-id` (`COM-01-B`) | **Low** | **`"비밀번호를 잊으셨나요?"` sits `~13dp` low (`AuthScreens.kt:232`)**: Change `contentAlignment = Alignment.CenterEnd` to `Alignment.TopEnd` on the `48dp` touch box so the text stays `16dp` below the password field while keeping a `48dp` touch target. | Open (Optional polish) |
| **C-10 icon x-offset** | `provider-reg2` (`REG-02`) | **Low** | **Edit pencil icon in `EquipRow` shifted `8dp` right (`ProviderScreens.kt:530`)**: Change `padding(16.dp, 14.dp, 0.dp, 14.dp)` to `padding(16.dp, 14.dp, 8.dp, 14.dp)` so the `48dp` icon box centers at `32dp` from the right edge (`760:3790`). | Open (Optional polish) |
| **R2-NOTE-01** | `provider-reg4` (`REG-04`) | **Low** | **`"검수 방식"` `Note` middle-dot spacing (`ProviderScreens.kt:484`)**: `"주소·호실·면적·용도"` → `"주소 · 호실 · 면적 · 용도"` (`760:3977`). | Open (Optional polish) |
| **Deferred from Round 1** | `auth`, `auth-role`, `provider` | **Low** | Previously documented non-fix items (`joint-comparison.md` Section 5): `C-04/AU-02` (Figma internal inconsistency `12sp` vs `13sp` field labels), `C-05/AR-02` (platform font metrics), `G-03` (`48dp` `TopBar` back button touch target `+4dp` title offset), `C-06/PR-01` (needs monochrome vector assets from design to replace color emojis `🏬` / `🖼️`). | Deferred / Design Decision |
