> Provider publication: [PR #103](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/pull/103) is open from provider to test, with combined validation recorded in [publication.md](publication.md); no PR merge or auto-merge was performed.

> 2026-11-17 publication follow-up: the historical source-only validation below is superseded for combined publication by [publication.md](publication.md) and [publication-validation.json](publication-validation.json). Common C1/C2/R1–R7 were repaired and independently rechecked at be17a08; coordinator independently reviewed provider245daff. Provider now normally merges test c6d7df5 at 57f2b455cd2e3820254cfec6bc23b48dfbf7a858, with combined validation 784 declared / 783 passed / one skip, debug/release Kotlin and selected lint passed, API contracts 6/6. Root retains combined PR review, device control and merge ownership; historical pending findings/test counts/device limits below apply to their original revision only.

# Provider delivery and fresh common review — 2026-11-16

Source/test repair commit: `245daff7613af562e1b7001166462599d985962d` on `provider` (local only). Built APK corresponds to that source tree; the following report commit changes documentation only. Initial HEAD and supplied tracked/untracked WIP hashes were verified and all assigned WIP was finished rather than reset. The unrelated initial untracked docs remain untouched. The launch receipt confirms requested/effective GPT-6.1-Sol high; no delegates or other models were invoked.

## Result

- Both received applications and reviews now use the new contract's `spaceId` on every scoped server page. No account-wide scan substitutes for scoped reads, and the arbitrary 50-page cap is removed. Page progression, malformed empty-next pages and duplicate rows still fail honestly. Fake repository defaults implement the same scoped result semantics. All-space reads omit the filter.
- Review chip changes as well as pinned card/detail entries read the selected server scope. Account-wide chip choices and badge remain separate from scoped rows; replies decrement only the answered item when scoped. Selected spaces never silently expand to all when their response becomes empty; explicit reset remains visible during loading, errors and empty results. The overall summary entry is retained.
- Request reads carry a selection generation in addition to existing mutation/read ordering, so a late older scope or old denial cannot overwrite a new space or an all-space reset. Scoped retry stays scoped. Home pending rows use the extracted pending-only grouping and recheck status before opening the actual application detail; back returns to the same pending tab.
- Photo viewer reuses provider public-photo URL validation/resolution, rejecting local/custom schemes and URL credentials without inventing host allowlists. It requests a configuration-aware window size at 2x the long edge, clamped to 1024–4096 px with overflow-safe arithmetic, FIT and EXACT precision; `Size.ORIGINAL` is removed. Existing swipe/pinch/double-tap and 1–4x zoom/clamped pan logic remains. Requested pixel bounds are verified; actual device peak-memory/decoder behavior is not certified.
- Availability summaries accept an injected today value and include the year for dates outside the current year or across years. Deterministic tests cover same-year, next-year, cross-year, duplicate/unsorted dates and invalid input. Existing offer side/ownership behavior remains consistent with PROVIDER/APPLICANT contract labels; shared/creator code was not copied or edited.
- Corrected requests.md's obsolete claim that the reviews API lacks `spaceId`. No dependency/build changes, endpoints, backend mutations or shared host edits were required.

## Verification

Final command (existing Android Studio JBR, provider cwd):

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline testDebugUnitTest :app:assembleDebug :app:compileReleaseKotlin :feature-provider:lintDebug :core-data:lintDebug :app:lintDebug
```

Exit **0**. **742 declared tests, 741 passed, one skipped, zero failures/errors**; provider **287/287**. The skip is `SystemRepositoryTest.liveLocalBackend`; no local backend was started. Debug assembly and app release Kotlin compilation passed. Provider/core-data/app lint passed with **9 / 2 / 9 inherited warnings**, no errors/fatals. Remaining warnings concern existing SavedStateHandle usage, screen-height sizing, resources/KTX, target SDK and app diagnostics; none comes from the new photo sizing. `git diff --check` passed. Full per-module counts, warning locations, files and log hashes are in `validation-results.json`.

Initial focused execution failed one new badge assertion (the inherited fake already had a non-null account badge). The fixture now supplies the explicit account-wide count and asserts its preservation, rather than permitting any value except the scoped count. The subsequent full run passed; its new photo sizing lint warning was then fixed with LocalWindowInfo and the required command passed again. Local raw logs `focused-tests.log`, `validation.log`, `final-validation.log` remain available at this report directory and are ignored by the project's existing *.log rule; the structured summary is committed.

Meaningful coverage includes actual MockWebServer URL/auth/paging for both scopes, all 51 pages including page 50, invalid space IDs before transport, row filtering, late success/denial and all-reset races, cancellation-resistant old review completion, stable account choices/badge through empty scoped results, pending-only groups and navigation action, date boundaries, safe photo inputs, bounded request spec and zoom/pan math. These are JVM/extracted behavior tests; they do not claim rendered touch interaction.

## APK for coordinator device checks

- Path: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider/app/build/outputs/apk/debug/app-debug.apk`
- SHA256: `8538a00dbb2e018780a34ea0cce03387d1185c8cac2c3dd4170c9646ccc7a870`
- Application ID `com.dasisiheung.android`; variant `debug`; versionCode 1 / versionName `0.1.0-dev`.
- No install, launch, ADB, device data operation or manual signing was performed. Coordinator retains sole S10 5G device control. This provider revision is separate from common `d03f046`; no silent integration/merge occurred.

## Common independent review and open work

Read `common-review.md`: immutable `d03f046766e23a9cbd4fcb92dce0487feef9d405` versus `595ee5b2bc0fffc2ef06090707dd5732c5120b30`, independently derived against new OpenAPI before reading the old author/reviewer report. **Two findings**: **P1 C2**, the inherited generic non-chat push path still posts sensitive payload title/body after logout/account changes without authorization (sent as `msg_0ac0256386e6`), and **P2 C1**: a saved inquiry receipt stores a process-local identity counter, so photo retry after account switching plus OS process restoration can be permanently rejected for the same account. Suggested stable-owner/session-generation repair and missing test are detailed there; sent early to coordinator as `msg_c753bc235823`. C2 is inherited code inside the explicitly requested push-isolation review perimeter, not newly introduced by d03f046. Common was read-only and no common tests/builds were run. This report assesses that immutable hash only, not future coordinator repairs.

Provider implementation has self-review only; no independent provider acceptance is claimed. Remaining checks: coordinator S10 5G rendered pending-row/all-reset journeys, swipe/pinch/double-tap and large-image memory behavior, visual/accessibility/TalkBack, actual process/URI permission restoration, cold/warm notification Activity recreation, live backend/account mutations and real FCM/lock-screen delivery. Generic/background OS-rendered notification privacy and a lost inquiry create response without a returned ID remain limits described in the common report. No provider validation blocker remains; common C1/C2 repair/verification belongs to the coordinator. No push, PR, remote comment or integration action was performed.

## Source commit files

- `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderReviews.kt`
- `docs/orchestration/checkpoints/fresh-gpt-provider-20261116.md`
- `docs/orchestration/requests.md`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderMySpaceUi.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderPhotoViewer.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderPresentation.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderReviewsUi.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepository.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderApplicationFlowTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderReviewsStateTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderScopedReadsTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceReviewsTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepositoryTest.kt`
