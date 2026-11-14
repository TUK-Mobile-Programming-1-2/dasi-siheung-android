# Issue #86 — Codex assigned implementation

- User assignment: provider 내 공간 status lists, public photo URL mapping, provider-owned space detail, existing-photo preview/delete/add.
- Worktree: /Users/woojin/orca/workspaces/dasi-siheung-android/provider; branch provider; starting HEAD b314c57752cd56aafbefce00af246153c4f702bd.
- Owner: this Codex session, explicitly assigned implementation by the latest user request. No delegation/model dispatch. Other sessions share the worktree; reread exact functions immediately before edits.
- Scoped files: ProviderScreens.kt HomeScreen/Stat/SpaceCard/space-detail route only; ProviderViewModel.kt my-space filter/detail state/events and edit entry only; ProviderData.kt Space/ServerPhoto/SpaceDetail and optional request headcount; RemoteProviderRepository.kt corresponding mappings; ProviderSpaceFilesUi.kt stored photo preview. A dedicated ProviderMySpaceUi.kt and focused issue-specific tests may be added to isolate work.
- Forbidden: received-request/review screens (#87), chat, creator-owned feature-explore, outside-worktree writes; git commit/push/stash/reset/checkout/merge; GitHub issue/comment/PR writes. Integration belongs to the existing Claude session.
- API source: docs/openapi3.yaml and docs/openapi3 (1).yaml. Reuse existing provider spaces detail/list and application detail, photo upload/delete/order endpoints. No endpoint invention or dependency/build changes.
- Acceptance: clickable published/review/pending cards; matching empty/content states; grouped pending applicants/dates/headcount; thumbnails; card -> read-only provider space detail; stored photo previews and retained file mutations; targeted unit tests and :app:assembleDebug.
- Validation command authorized: ./gradlew :feature-provider:testDebugUnitTest :app:assembleDebug. Runtime/live backend and integration CI remain unverified unless actually executed.
- Initial WIP: four untracked existing orchestration reports/checkpoints, left untouched; initial tracked worktree clean.

## Final implementation and verification (2026-11-14 KST)

| #86 checklist | Changes | Confirmation |
| --- | --- | --- |
| Published / in-review / pending cards show matching lists | HomeScreen/Stat use MySpaceFilter; all reset; separate empty messages; review reasons/status text; pending requests grouped by space with applicant, full dates, activity, period total and headcount | ProviderMySpaceStateTest: status enum coverage, all reset, pending details, partial read failure/retry and filter cancellation |
| Representative photo in space cards | Space.thumbnailUrl + ProviderSpaceSummaryResponse mapping through existing ImageUrls; DsImage renders image/fallback | ProviderMySpaceRepositoryTest: list thumbnail/blank mapping |
| Card opens space detail | ProviderScreen.SpaceInfo and dedicated read-only ProviderSpaceDetailScreen; provider detail endpoint supports unpublished spaces; public photo pager, address, description, status/reason, area/capacity, price/dates, activities, facilities/equipment/rules | State tests: draft preservation, duplicate tap guard, late response after back, error/retry; repository test: ordered public URLs + review reason |
| Existing photo preview, delete/add | ServerPhoto.url retained through detail/upload/reorder; stored photos preview in ServerFilesSection with existing move/delete actions; files step retains new selection/upload; final summary distinguishes stored from additional files | Repository tests: detail/upload/order URL preservation; existing ProviderSpaceWritesStateTest covers delete confirmation, order, uploads, failures and count bounds (38 passed). Device photo display/picker still unverified |

Changed by this session:
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt: HomeScreen/Stat/SpaceCard, SpaceInfo route, registration attachment summary only.
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt: MySpaceFilter, SpaceInfo state/events, pending-details reads, protected-data cleanup, SpaceInfo back cleanup only.
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt: Space.thumbnailUrl, ServerPhoto.url/redacted toString, SpaceDetail.reviewComment only.
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepository.kt: list/photo/detail URL and reviewComment mappings only.
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceFilesUi.kt: saved public photo previews only.
- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderMySpaceUi.kt: new isolated pending-group/detail rendering.
- feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderMySpaceStateTest.kt (5 tests).
- feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderMySpaceRepositoryTest.kt (3 tests).
- This report and issue-86-*.log in this directory.

Concurrent-session boundaries:
- Another session independently added SpaceRequest.headcount and its mapper alongside #87 fields; this session reuses it. A brief duplicate from overlapping edits was immediately removed, retaining the other session's field/mapper.
- ProviderReviewsUi.kt, requests.md, ProviderHostTest.kt, ProviderViewModelTest.kt, ProviderRedactionTest.kt and all received-request/review/chat implementation changes in the shared diff are not this session's work. Do not attribute/revert them as #86 edits.
- No external repository, creator feature, app/common source, dependency or build configuration was changed by this session. No Git publication/mutation operation, external issue/comment, delegation or device control was performed.
- Only docs/openapi3.yaml exists locally; docs/openapi3 (1).yaml was absent. No new API route was introduced.

Actual checks:
1. `./gradlew :feature-provider:testDebugUnitTest :app:assembleDebug` initially failed in app KSP resolving LocalBlockList; feature-provider compiled. Evidence: issue-86-gradle.log. No app/common fix was attempted here.
2. `./gradlew :feature-provider:testDebugUnitTest` compiled and ran 261 tests: 259 passed, 2 failed. Evidence: issue-86-unit-tests.log.
3. Final after the last source edits: `./gradlew :feature-provider:testDebugUnitTest :app:assembleDebug --continue` ran the same two allowed tasks and completed app:assembleDebug/APK creation. Overall exit 1 due to the same 2 unit failures; 261 tests, 259 passed, 0 skipped. Evidence: issue-86-final-gradle.log.
4. New #86 tests: ProviderMySpaceStateTest 5/5, ProviderMySpaceRepositoryTest 3/3; existing ProviderSpaceWritesStateTest 38/38.
5. `git diff --check`: passed.

Unresolved integration findings (outside #86 assignment; leave for #87/integrating Claude):
- ProviderHostTest.aLinkBeforeTheFirstLoadStillReportsATrulyMissingOrDecidedRequest: expected missing-request toast, actual null.
- ProviderHostTest.openRequestForAGoneOrDecidedRequestSaysSo: decided request navigation expectation mismatch.
- Received-request code is concurrently evolving; the observed full-suite failures are reported without claiming a clean baseline or exclusive ownership of this shared snapshot.

Artifact: app/build/outputs/apk/debug/app-debug.apk (created by final assemble). No device install/interaction, actual network photo loading, live backend mutations, independent UI/security acceptance, integration CI or remote publication was performed. Existing Claude session owns final integration/commit/push/PR; no actions queued by this session. #86 implementation is ready for that review, with the full-suite failures and runtime acceptance still pending.

## #88 caller coordination

Latest user-relayed Claude note: preserve `ProviderViewModel.openSpaceDetail(id: String)` name/signature. Claude owns ProviderHost.kt integration from the chat space banner using `toProvider(); showRoot(MySpace); openSpaceDetail(id)`. This session retains the method unchanged and does not edit ProviderHost.kt.

## 2026-11-14 — Follow-up after the two requested reviews

User relayed Claude review at reviews/provider-issue86-review-by-claude-2026-11-14.md and explicitly assigned its Medium finding: preserve fetched pending-request details, query only missing/new IDs, verify ProviderMySpaceStateTest. Owner is this Codex session; writes limited to its loadMySpaceRequestDetails/cache state logic and ProviderMySpaceStateTest plus this report. Other reviewer Low items/ProviderHost.kt remain outside this follow-up. Both requested cross/security review reports were completed first; the review-phase provider unit run passed 263/263. A later focused test run is for this newly requested cache change.

### Cache follow-up completed

- ProviderViewModel.kt::loadMySpaceRequestDetails now retains successful details for current pending IDs (with matching spaceId), prunes IDs no longer pending, and only reads missing IDs. Returning to the pending filter reuses successful cached results.
- An active read loop is no longer cancelled/restarted by repeated list callbacks. It reads newly arriving IDs once in the same loop, ignores rows removed/decided while a response is in flight, and attempts a failed ID at most once per loop. An explicit retry requests only uncached failures.
- Other #87 request-detail/inbox functions and ProviderHost.kt were not modified. `openSpaceDetail(id: String)` is unchanged. No separate global cache, persistence, dependency, or endpoint was added; existing sessionEnded/denied clearing remains in force.
- ProviderMySpaceStateTest now asserts: refreshing/repricing known a plus new b reads [a,b] only; filter return does not reread; a decided ID is pruned; repeated callback during an in-flight read does not restart it; new IDs join the same loop; partial failure retries [a,b,b], not [a,b,a,b]. Existing cancellation/access-denial/account-end tests remain passing.
- Validation for this later user-assigned fix: `./gradlew :feature-provider:testDebugUnitTest --tests 'com.dasisiheung.android.feature.provider.ProviderMySpaceStateTest'` ran once, **8/8 passed**, 0 failure/error/skipped. Evidence: issue-86-cache-tests.log. `git diff --check` passed.
- Distinguish phases: full provider unit suite **263/263** passed during the completed review phase, before the cache change; after the cache change only the requested focused state class was rerun. Final full suite/build/device/CI is left to integrating Claude, without claiming it passed on this later snapshot.
- Requested review outputs are reviews/provider-issue87-review-by-codex-2026-11-14.md (Medium wrong pending-offer display + Low PLAUSIBLE navigation inset) and reviews/provider-issue86-security-codex-2026-11-14.md (Low PLAUSIBLE local-path image input hardening completed).
