# Provider development report — 2026-10-26

Correction: the first task (task_4a67ced3c715) reported this file as written, but it was not. A failed earlier command in the same `&&` chain stopped the write. This file was first created in the follow-up task.

## Changed files
- `feature-provider/build.gradle.kts`: module `:feature-provider`, namespace `com.dasisiheung.android.feature.provider`, uses the common version catalog, depends on `:core-ui`
- `feature-provider/src/main/kotlin/.../ProviderData.kt`: models, overlap, approve and confirmed-block rules, step validation, the `ProviderRepository` interface and `FakeProviderRepository` (fake data only)
- `feature-provider/src/main/kotlin/.../ProviderViewModel.kt`: StateFlow state, back stack, confirmation guards, snapshot submit
- `feature-provider/src/main/kotlin/.../ProviderScreens.kt`: `ProviderRoute(onExit, onTabSelected, onOpenChat)` plus the `ProviderTab` contract (no bottom bar) and these screens:
  - HST-00 (802:13076)
  - HST-03, UNVERIFIED provisional layout, backlog
  - HST-04 (802:13078) with approve and reject confirmation dialogs
  - HST-01 and REG-02..05 (802:13082..13086)
- `feature-provider/src/main/res/drawable/provider_ic_*.xml`: 14 icons converted path-for-path from Figma context SVGs; the sources are in `feature-provider/design-assets/`
- `feature-provider/src/test/kotlin/.../ProviderViewModelTest.kt`: 11 tests
- `.gitignore` in the provider root (added under the coordinator's lease) and this report

## Follow-up fixes (task_0e7d4b945b41)
### State
- `load`, `act` and submit catch `CancellationException` separately and rethrow it.
- Submit works from a snapshot of the draft. On failure it clears `submitting`, keeps the draft and step, and shows an error toast. Duplicate submit calls are ignored and back is blocked while submitting.
- Reject now needs a confirmation step, the same as approve.
- `confirmApprove` and `confirmReject` run only when the matching confirmation is open, the request is still Pending, and nothing else is in flight. The UI calls them directly, without calling `back()` first.
- Fake approval throws `ApprovalBlockedException` when the request overlaps an already Confirmed booking, and nothing changes in that case. Otherwise it confirms the request and cancels only the overlapping pending rows, in one list assignment. The review screen shows the block and disables approval.

### UI
- Custom buttons, tabs and actions have at least 48dp touch targets.
- Navigation-bar insets are applied to the review CTA and the snackbar. Registration pads for the union of the IME and navigation-bar insets.
- Colors come from core-ui `Ds.colors` / `DsColors` and `DsType`, and the local token copy is removed. core-ui does not expose success, warning or inactive, so these three are private `DsColors` extensions with the v3 light and dark values.
- The draft exit toast says the draft is lost when the app closes ("임시저장 미지원"). It does not imply persistent saving.

### Fidelity
- REG-02..05 follow the saved contexts:
  - REG-02: four equipment categories
  - REG-03: base price, availability period and a negotiation switch
  - REG-04: proof and photo rows, add-file and the review-method note
  - REG-05: a three-row summary, "검수 요청" and "첨부 자료 수정"
- Ghost buttons follow Figma: "이전" on steps 2–4, "첨부 자료 수정" on step 5 (returns to step 4).
- Known deviations:
  - The period is free text, not a date picker.
  - Dashed borders are drawn solid.
  - The equipment pencil icon is decorative and values are edited inline.
  - Upload and submit are local simulations, labeled "모의 · 실제 업로드 없음", and nothing is actually uploaded.

## Checks
- Harness: `provider/.cache/verify-harness`, a copy of the read-only common root files, core-ui and version catalog plus this module. Its Gradle cache is in `.gu` inside it, and runs use `--no-daemon`.
- `./gradlew :feature-provider:testDebugUnitTest :feature-provider:lintDebug`: exit 0, with 11 tests and 0 failures; lint reported "No issues found".
- Not run: emulator, screenshot comparison, instrumented UI tests, app assembly.

## Incident
The first task created a harness and Gradle cache of about 739MB in the session scratchpad under /private/tmp, outside the provider root. It is left untouched as instructed, and no daemon is running there.

## Backlog
HST-02 edit/resubmit (buttons are disabled), the HST-03 Figma node, HST-05..10, NOTI-02, chat, a date-range picker, a dashed-border component, persistent drafts and real API/upload contracts (ping and api-docs currently return 404).

## Dark asset correction (task_f949b1d98dad)
- Problem: the light vectors hardcode light-mode stroke colors (#111418, #5B6270, #8A5A00, #A35000) and `Icon()` draws them untinted with `Image`, so on the dark background (#0E0F12) they had wrong or very low contrast.
- Source: I retrieved the dark Figma frames with screenshots under figma-design-to-code: HST-00 802:13079, HST-04 802:13081, HST-01 802:13125, REG-02 802:13126, REG-03 802:13127 and REG-04 802:13128. The original dark SVGs are saved in `feature-provider/design-assets/dark/`.
- Added 12 overrides in `src/main/res/drawable-night/`, using the same `provider_ic_*` basenames as the light set. Each was converted 1:1 from its dark SVG. I checked that the path data, stroke widths and sizes are identical to the light versions; only the stroke color differs.

| Icon | Dark stroke |
|---|---|
| back, bell, help, file, camera | #F5F6F8 |
| calendar, edit, info, upload | #A0A7B4 |
| alert | #F2C94C |
| bell_small, chat | #FF8C09 |

- Not overridden:
  - `plus`: same #FF8C09 stroke in dark and light.
  - `right`: unused in the code.
  - Building/photo placeholders: emoji text, already correct.
- No Kotlin or other source was changed.
- Check: in `.cache/verify-harness` (`--no-daemon`), `:feature-provider:compileDebugKotlin :feature-provider:lintDebug` exited 0 and lint reported "No issues found". The `drawable-night` resources appear in the packaged resources.
- Unverified: no runtime dark-mode screenshot or emulator check was done.
