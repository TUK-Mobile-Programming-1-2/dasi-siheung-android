# Common OpenAPI implementation — single GPT

The user explicitly requested one GPT to complete this work. The coordinator guarded-stopped the old common Claude writer, took the existing common file lease, implemented and self-reviewed these changes without other model calls. No independent new-revision approval is claimed. Other worktrees, especially the previous provider session, remain untouched. No branch switch, remote publication or external repository/design edit occurred.

## Completed behavior

- #94: keep Kim Yeji's inherited ServerBlockList implementation; common room refreshes its own blocked state and disables the composer/send for blockedByMe. BLOCKED_MEMBER uses the neutral server text. Refresh and initial metadata loads use compare-and-set to preserve a completed local block.
- #100: map counterpartLastReadMessageId, show read markers only for my positive numeric IDs at/below its watermark, refresh the single conversation every five seconds. Reading is driven by visible viewport IDs while the room is RESUMED, not by data fetch/send; read requests run in that lifecycle coroutine. Pending visible watermarks retry on later resumed polls even with empty message results, and acknowledged watermarks are not resent.
- F1 delayed-push privacy: chat payload is only a lookup hint. ChatPushLoader restores/requires the current identity, resolves the authorized conversation and reads its messages; null/denied/error/stale results never fall back to payload content or a cached-thread bypass. Notification threads are scoped to the identity and publication rechecks it. Existing poll/reply callers carry their captured identity into the center.
- F4 stale notification navigation: validate positive numeric IDs and drain extras when queued, update the stored warm intent, save only outstanding pending targets on recreation. Consumed old extras cannot enqueue another navigation.
- #89: replace the count-only inquiry seam with actual selected content URIs and a retained receipt. Map all five category codes; authenticated create, own paged list, fresh detail and repeated multipart files parts use only checked-in OpenAPI paths. Reuse bounded streaming JPG/PNG/WEBP bodies (10MB/file, three files) and one-shot mutation handling. Production DI uses the remote API; debug remains explicitly fake.
- #89 partial failure: persist the created ID/scope/draft/URIs before uploading, reconcile server photoCount before an explicit retry, and avoid duplicate inquiry creation or attachment resends after a lost upload response. Preserve the draft on failure/cancellation; picker grants are retained for restoration and released on removal/completion. Lock accepted text/photos during retry and allow the user to finish the already accepted inquiry without claiming photo upload success. Existing FAQ API stays in use. No new inquiry history screen or creator route was added.

## Verification

Final command and exact XML/lint totals: verification-summary.json. Final log: verification.log. All Android module testDebugUnitTest tasks were included; debug APK assembly, release Kotlin compilation, and core-data/feature-common/app debug lint succeeded. 749 tests declared, 748 passed, one skipped; zero failures/errors. Lint has no fatal/error findings; remaining warnings are pre-existing SDK/resource/KTX suggestions. git diff --check passed.

Focused regression evidence: ChatPushLoaderTest (logout/changed identity/denied access, no cache bypass, restore/read failure and cancellation); NotificationTargetsTest (cold/warm consumption/replay and malformed IDs); ChatReadVisibilityTest (delayed hidden fetch, visible IDs, empty-poll retry, cancellation, receipt boundaries and block-refresh race); InquirySubmissionTest (double tap, cancellation, saved receipt retry, explicit completion); RemoteCommonRepositoriesTest (nonzero watermark decode, inquiry JSON/auth/multipart, upload reconciliation and explicit retry, validation/scope rejection, detail ownership and own pagination). Existing stream limit/grant-loss tests remain exercised by the full suite.

Build iterations exposed a callback Unit mismatch, an app RequestBody classpath boundary, and a private thumbnail helper use. They were fixed without dependencies/build changes; earlier failure logs are local diagnostic history, not final passing evidence. New lint warnings were also removed before the final run.

## Verification limits

No emulator/device/visual/TalkBack test, live backend inquiry or creator/provider exchange, actual FCM/lock-screen delivery or platform Activity recreation was executed. Navigation consumption and lifecycle behavior have extracted/JVM regression coverage; platform integration is not certified. The new source has self-review only under the user's one-GPT instruction; the earlier Sol report covers the old WIP only. A create response lost before its ID reaches Android remains ambiguous because the API supplies no creation idempotency key; no automatic mutation replay or invented key/API was introduced. Separate history/detail UI is outside this existing form repair.

## Changed source/test files

- app/src/main/java/com/dasisiheung/android/ChatActionReceiver.kt
- app/src/main/java/com/dasisiheung/android/ChatNotificationCenter.kt
- app/src/main/java/com/dasisiheung/android/ChatNotifier.kt
- app/src/main/java/com/dasisiheung/android/ChatPushLoader.kt
- app/src/main/java/com/dasisiheung/android/DasiMessagingService.kt
- app/src/main/java/com/dasisiheung/android/MainActivity.kt
- app/src/main/java/com/dasisiheung/android/NotificationTargets.kt
- app/src/release/java/com/dasisiheung/android/CommonDataModule.kt
- app/src/test/java/com/dasisiheung/android/ChatPushLoaderTest.kt
- app/src/test/java/com/dasisiheung/android/NotificationTargetsTest.kt
- core-data/src/debug/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonRepositories.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/common/PendingCommonRepositories.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositories.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteConversations.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteInquiries.kt
- core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReports.kt
- core-data/src/test/java/com/dasisiheung/android/core/data/common/CommonSessionTest.kt
- core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositoriesTest.kt
- feature-common/src/main/java/com/dasisiheung/android/feature/common/ChatRoomScreen.kt
- feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt
- feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt
- feature-common/src/test/java/com/dasisiheung/android/feature/common/ChatReadVisibilityTest.kt
- feature-common/src/test/java/com/dasisiheung/android/feature/common/CommonViewModelsTest.kt
- feature-common/src/test/java/com/dasisiheung/android/feature/common/InquirySubmissionTest.kt
- feature-common/src/test/java/com/dasisiheung/android/feature/common/ReviewFixesTest.kt
