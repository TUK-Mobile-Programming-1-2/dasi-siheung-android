# Provider review-driven corrections — 2026-10-28

Status: **FIXES APPLIED. Independent acceptance is still pending.**

This replaces the earlier `BLOCKED — independent review input unavailable` note (last modified 01:37:48Z). That note was written before the review existed and changed nothing.

## Ownership

- Writer: Claude Opus 5.5 (`claude-opus-5-5[1m]`), the test-worktree reviewer session.
  - The user directed this cross-worktree write. The provider Codex session has no remaining tokens.
  - Fallback event: `docs/orchestration/fallback-events/2026-10-28-provider-review-fixes-claude.json`.
- Stop evidence for the previous writer:
  - The Codex processes have only persistent node/REPL helpers as children.
  - `lsof` shows no open handles in `feature-provider`.
  - All 14 leased files were byte-identical to the review snapshot manifest before any edit.
- Review input: test worktree `docs/orchestration/development-2026-10-28/provider-review/claude-review.md` (`READY_FOR_FIX`).
- Pre-fix originals are preserved in that directory's `snapshot/` (SHA-256 in `manifest.json`).
- Because the fix author is also the review author, **the fixes need a reviewer who did not write them**.

## Changed files (7 source/test files plus this report and the fallback event)

| Finding | File:line (current) | Change |
| --- | --- | --- |
| M1 | `ProviderViewModel.kt` `nextStep` | `if (s.submitting \|\| (s.attachmentBusy && step >= ATTACHMENT_STEP)) return`. New `const val ATTACHMENT_STEP = 3`. |
| M1 | `ProviderScreens.kt` primary button | `enabled = !(state.attachmentBusy && step >= ProviderViewModel.ATTACHMENT_STEP)`. Step 4 shows the caption "선택한 파일을 확인하고 있어요" while busy. |
| M2 | `ProviderViewModel.kt` `recheckAttachments(onlyIfNeeded: Boolean = false)` | With `onlyIfNeeded`, it returns before any read unless the proof or a photo is `NeedsCheck`. Explicit retry (default `false`) still re-reads everything. |
| M2 | `ProviderScreens.kt` resume effect | `LifecycleEventEffect(ON_RESUME) { viewModel.recheckAttachments(onlyIfNeeded = true) }`. |
| L1 | `AndroidProviderAttachments.kt` `inspect` and `preview` IOException catches | `context.ensureActive()` runs first, so an interrupted read propagates as cancellation. |
| L2 | `AndroidProviderAttachments.kt` `LimitedInput.skip` | Skips with buffered bounded `read(ByteArray)` calls (8 KiB scratch). Returns the bytes actually skipped; returns 0 for a negative count. |
| L3 | `ProviderAttachmentUi.kt` `AttachmentMetadata` | Removed the container `semantics { stateDescription }` that duplicated the visible status text, and the unused import. |
| N1 | `ProviderScreens.kt` `ProviderRoute` KDoc | A custom `viewModel` must pass `AndroidProviderAttachments(applicationContext.contentResolver)`. |
| N2 | `ProviderPresentation.kt` `forDisplay` | The malformed-payload error no longer promises a retry ("선택 목록 정보를 확인하지 못했어요"). |
| N3 | `ProviderChoiceUi.kt` | The stale-code warning is shown only when a loaded `Content` list proves the code is missing. |
| N4 | `ProviderScreens.kt` step 1 | The facilities field moved below the step headline and Equip rows. The Equip enum and rows are unchanged. |
| G4 tests | `ProviderAttachmentStateTest.kt` | Added `backgroundFileCheckDoesNotBlockStepsThatDoNotUseAttachments` and `resumeRecheckReadsFilesOnlyWhenSomethingNeedsCheck`. |

M2 design choice:
- I dropped the resume-time revocation check for already-validated (`LocalSelected`) files.
- Revocation is still caught before the local submission: `nextStep` final branch → `checkedAttachments(snapshot)` → step 3 with `Unavailable`.
- The manual "선택한 파일 다시 확인" button remains.
- Restored drafts (`NeedsCheck`) are still re-validated on resume.

Not changed:
- N5: no change needed.
- G1, G2, G5: scoped gaps, documented in the review.
- No requiredness or count rules, Equip semantics, endpoints/DTOs, Gradle, app, core or other-worktree files.

## Checks actually run

All tool output went to the session scratchpad outside the provider worktree. Provider files were only read by the compiler. The jars came from the existing provider `.cache/verify-harness` Gradle cache (read-only); the tools were Android Studio JBR/kotlinc and SDK `android-37.0/android.jar`.

1. **PASS: JVM unit tests, 45/45** (`JUnitCore`):
   - `ProviderAttachmentStateTest` (10, including the 2 new tests)
   - `ProviderChoiceStateTest` (3)
   - `ProviderViewModelTest`
   - `ProviderPresentationTest` (7)
   - `ProviderAttachmentsTest` (7)
   - Classpath: lifecycle-viewmodel 2.11.0, lifecycle-viewmodel-savedstate 2.11.0, savedstate 1.4.0, coroutines-core/test 1.10.2, android.jar stubs.
   - This is the first actual execution of the ViewModel test files, which the earlier reports listed as unrun.
2. **PASS: mutation check.** With the old gate (`s.submitting || s.attachmentBusy`) restored in a scratch copy, `backgroundFileCheckDoesNotBlockStepsThatDoNotUseAttachments` fails (1 failure of 10). The new test detects M1.
3. **PASS: kotlinc compile** of `ProviderAttachments.kt` + `AndroidProviderAttachments.kt` against android-37.0 (L1/L2). No errors or warnings.
4. **PASS: Compose compile of all 8 provider main files**, using the Compose compiler plugin and cached Compose 1.12.1 / material3 1.4.0 / activity-compose 1.13.0 / lifecycle-runtime-compose 2.11.0.
   - core-ui `Components.kt`/`Theme.kt` were read from the test worktree.
   - Compile-only `R` stubs were used for drawables.
   - No errors.
   - This is not a Gradle/AGP build. Resource merging, lint, the real R class and the exact BOM-resolved versions were not used.
5. **PASS:** `git diff --check`. Only the 7 leased source/test files differ from the snapshot. HEAD is still `0521bbc`, nothing is staged, and there is no commit or push.

## Not run / unverified

- Gradle module/app build, lint, Robolectric/instrumentation and Compose UI tests.
- Device behavior: picker, rotation/process death, revoked or cloud providers, decode bounds, TalkBack, large fonts.
- L1/L2 have no unit test, because they need a real `ContentResolver`/`BitmapFactory`.
- No live API, upload or options integration. Final submit is still the `FakeProviderRepository` local simulation.
- **Independent acceptance of these fixes: pending.** A reviewer who did not author them must recheck.

## Design alignment follow-up — 2026-10-28 (user-approved)

Approved by the user after an emulator and Figma comparison. The API reference is the deployed Swagger (`/swagger-ui/index.html`, Cloudtype).

Changes:
- REG-05 (Figma 802:13085): restored the Figma file-row structure. Each row has a 40dp icon, or a thumbnail for photos, plus name, type, size, status and 삭제. Two dashed add buttons replace the outlined buttons, the large preview carousel and the 2 caption lines. Status copy is "✓ 선택됨 · 업로드 전", because nothing is uploaded.
- Photo limit: `MAX_PHOTOS = 10`, from Swagger `POST /provider/spaces/{id}/photos` (공간당 최대 10장). It is enforced in `selectAttachments` before any file read. Reselecting a photo that is already chosen does not count against the limit. Size messages now say MB, matching Swagger.
- REG-03 (Figma 802:13083): restored the headline "비품과 시설을 구분해 주세요".
- Choice fields are select boxes in the v3/TextField shape: label, 52dp, `DsRadius.sm`, ▾ chevron. Users see labels only. A code appears only when a loaded list proves it stale. When a list is not loaded, the field shows "선택됨 · 목록을 불러오면 이름이 보여요" instead of "미확인 코드".
- Removed the region field (`ProviderRoute.regions`, `SpaceDraft.regionCode`, `selectRegion`). Swagger `SpaceRequest` has no region, so the server derives it.
- Emulator finding fixed: stacking clip + drawBehind + alpha on one node dropped the dashed border after state changes. The border is now drawn before the clip, and alpha only wraps the content.

Checks:
- Gradle (offline, provider worktree): `:feature-provider:testDebugUnitTest --rerun` 48/48 passed, including the new photo-limit test. `:app:assembleDebug` succeeded.
- Emulator (Pixel 3a API 35), using a scratchpad host that maps live `/api/v1/options` (not committed):
  - Building-use error → retry → select (label only), then 선택 해제.
  - Facilities multi-select.
  - Proof plus 2 photo rows with thumbnails.
  - Dashed borders survive file adds and rotation.
  - Summary has no region row.
  - Local mock submit works. No crashes.

Not run: lint, Compose UI tests, live upload/register API. Submit is still the local `FakeProviderRepository`.
