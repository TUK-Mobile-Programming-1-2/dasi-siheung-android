# Sol common code review — 2026-11-16

Review completed; changes and additional verification are required before feature acceptance. The narrow WIP additions implement the specified read threshold and single-conversation request correctly on inspection; I did not establish a new defect in those additions themselves. The findings below are existing defects in the explicitly requested mark-read and push paths, with provenance identified so they are not attributed to the paused common writer.

## Identity, revision and boundaries

- Reviewer session: `76f9219b-69c5-4803-b48b-ce858d62932e`; task `task_79aa9a81ea1a`, dispatch `ctx_3042d45befb3`.
- Model: `gpt-6.1-sol`, reported by Orca's current dispatch projection and original launch. Effort: **high, user-confirmed existing session setting**, relayed by the coordinator in `msg_78c1081990ba`. Requested/effective launch effort metadata is still null; this is not independently verified inference telemetry. The earlier preliminary effort limitation was resolved by that explicit confirmation. No configuration change or model substitution was made.
- Reviewed HEAD: `595ee5b2bc0fffc2ef06090707dd5732c5120b30`.
- Combined WIP SHA256: `98e46ba0d5df56984be1125f6842363478476e3566357e2dce6cc7a1a44bd710`.
- Both saved `common-wip.patch` and a fresh `git diff HEAD -- <eight manifest files>` matched that digest. All eight current file contents matched `common-wip-manifest.json`. Final verification is recorded below.
- Contract: local `docs/openapi3.yaml`, SHA256 `5c15add8938b05b55bd723b9cedb320a427c688088a26dc3509c8b364630d703`. Read creator code in this same checkout for comparison, without edits.
- Only this report was written. Source/test/index state, other worktrees, provider session, external repositories, devices and remote services were not modified. Original Claude writer retains its source lease.

## Findings, ranked by severity

### F1 — P1: A delayed push can expose a previous account's message after logout/account change

**Location:** `app/src/main/java/com/dasisiheung/android/DasiMessagingService.kt:93` through `:98`; cached-thread bypass at `:89`; notification output at `ChatNotificationCenter.kt:33` and `:72`.

**Provenance:** inherited from Kim Yeji's `1980325`, not introduced by this WIP.

**Scenario:** a data-only chat push for account A arrives after A signs out or B signs in, while the app is in the background. The current account's conversation/messages requests fail or return null, but both failures are swallowed. `unread` becomes empty and the original payload's sender/content are still passed to `center.replace`. The notification center checks notification permission, not identity or conversation authorization. `AccountStateCleaner.kt:51` clears existing notifications on a transition; it cannot prevent a later delivery from adding A's content again. A cached thread also bypasses the conversation check entirely.

**Impact:** previous-account chat text can appear in notifications/lock-screen presentation despite the current session having no access to that conversation. This is a concrete client control-flow gap under delayed delivery, not a claim that a backend authorization check was bypassed or that it was reproduced on a device.

**Suggested fix:** require a current authenticated identity, authorize/resolve the conversation for that identity, and verify the same identity scope immediately before publishing. Discard on 401/403/404 or failed authorization; do not fall back to sensitive payload text. Scope cached threads to identity as well. If recipient identity is needed in the push contract, request that separately; do not invent an API field in Android.

**Missing test:** deliver an A payload after logout and after switching to B; return null/403/401 from conversation reads, including an existing cached-thread case, and assert no notification or cached sensitive line is created. Formal Argon security disposition remains required.

### F2 — P2: Mark-read is issued for fetched messages before visibility and can continue off-screen

**Location:** `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:175`–`:178`, `:260`–`:264`; lifecycle boundary in `ChatRoomScreen.kt:98`–`:104`.

**Provenance:** inherited from `08e98aa8`; retained by the #100 WIP. Creator's repository also marks on fetch (`RemoteExploreRepositories.kt:369`, `:411`), so creator parity does not establish contract compliance.

**Scenario:** open the room and immediately background the app or push another destination while its initial GET is outstanding. The back-stack ViewModel's load continues and calls `markReadIfPossible` before returning the list to the UI. That helper starts a separate `viewModelScope` job, independent of the screen's RESUMED polling scope. The peer can receive a read receipt although the fetched final message was never shown. The code also reports the fetched final ID rather than an actually visible list item.

**Contract:** `docs/openapi3.yaml:4352` requires the last message ID shown on screen. Restricting polling to RESUMED does not restrict the initial load or the detached mark-read job.

**Suggested fix:** let the resumed room report its latest displayed/visible message ID and bind the read operation to that visibility lifecycle. Keep loading data separate from declaring it read. Avoid spawning a detached read mutation from a cancelled/hidden screen's data load.

**Missing test:** delay initial GET, leave RESUMED before completing it, and assert no read mutation; then resume/display and assert the correct visible watermark. Include cancellation and a long list where the newest message has not yet been displayed.

### F3 — P2: One failed mark-read is never retried while the conversation is quiet

**Location:** `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:189`–`:196`, `:260`–`:267`.

**Provenance:** inherited from `08e98aa8`; still affects #100's end-to-end receipt behavior.

**Scenario:** GET messages succeeds, but POST read fails once, for example during a brief network loss or a mutation's 401. The exception is discarded. Subsequent successful polls return no new messages, so the only branch that calls `markReadIfPossible` is never entered. The WIP metadata refresh reads the counterpart's watermark, not an acknowledgement of our pending read. The counterpart keeps seeing the message as unread, and our unread badge can stay stale until another message arrives, a send occurs, or the room is reopened.

**Suggested fix:** retain the latest visible watermark and the last successfully acknowledged watermark; retry an outstanding read on a later resumed poll/reconnection. The server's monotonic read operation supports retry without moving the cursor backwards. Preserve cancellation and avoid an immediate retry loop.

**Missing test:** first POST read fails, following message polls are empty, next read succeeds; assert eventual acknowledgement without a new message and no repeated mutation once acknowledged.

### F4 — P2: Notification navigation is replayed from stale Activity intent extras after recreation

**Location:** `app/src/main/java/com/dasisiheung/android/MainActivity.kt:84`–`:87`, `:99`; consumer `ProviderSignedInHost.kt:96`–`:100`.

**Provenance:** existing push routing (`b7a1b6bc` / provider consumer `52e31733`), not WIP and not newly introduced by `1980325`.

**Scenario:** cold-open notification A, consume `pendingConversation`, then navigate elsewhere and rotate/recreate the Activity. Only the Compose pending value was cleared; the original intent still contains A, so `onCreate` queues and navigates to A again. If notification B was handled through `onNewIntent`, the Activity's stored intent was not updated with `setIntent`, so recreation can reopen A rather than B. This can also trigger the mark-read behavior in F2 without a new notification tap.

**Suggested fix:** consume/remove the stored navigation extras and account for saved-state recreation; update the stored Activity intent when handling a new intent, with navigation consumption performed exactly once. Retain the existing URI encoding and server-side membership checks.

**Missing test:** cold notification, warm notification, consume, navigate away, recreate; assert no old conversation is reopened. Validate malformed/nonpositive IDs at the intent boundary as hardening; no navigation-injection or server authorization bypass was established here.

## #94 and #100 assessment

- `CommonModels.kt:74` correctly limits read receipts to my numeric message IDs at or below `counterpartLastReadMessageId`; null server watermark maps to zero. `ChatRoomScreen.kt:294`/`:316` adds both a visible label and the accessibility description. This matches the creator's threshold at `feature-explore/.../ChatRoomScreen.kt:264`.
- WIP `RemoteConversations.kt:44` and `RemoteCommonRepositories.kt:289` use GET by conversation ID with the existing authorized read wrapper. 403/404 return null; other errors remain failures. This avoids depending on list membership/pagination for a direct notification route.
- WIP polling refreshes metadata even when there are no new messages, which is necessary for receipts. Exceptions preserve prior metadata and cancellation is rethrown. The compare-and-set protects a concurrent local block from that particular metadata request overwriting it. Full coroutine interleavings were not executed.
- The common screen polls only while RESUMED; its existing interval is 4 seconds, versus the spec's 5-second polling guidance. This is not classified as a correctness defect here. Polling and mark-read visibility remain separate concerns (F2).
- Existing common composer and `send()` guard disable input for **my** `blockedByMe` state; WIP refresh can pick up remote block/unblock changes. It does not label the other party as having blocked me. WIP `blockedMemberMessage` only selects `BLOCKED_MEMBER` text; other codes use the generic error. Under the documented neutral server message this preserves block-direction privacy. No local inference of the other party's block state was found in these additions.
- Server block list, calls, DI and response fields are inherited from `1980325`; they are not completed work of this WIP. The WIP does not modify `feature-explore`, creator/user screens or Kim Yeji-owned files. Shared DTO/network patterns already have parallel creator/common stacks; this patch extends the existing common adapter rather than adding another block store or a third stack. No extraction into user-owned code is authorized by this review.

## Exact unfinished #89 work

No inquiry remote implementation is present in the inspected production source, and none is included in the eight-file WIP.

- `RemoteSupportRepository` delegates to `PendingSupportRepository`; `PendingCommonRepositories.kt:73` still throws for `sendInquiry`. `CommonViewModels.kt:575`–`:585` therefore reports the inquiry as unavailable, not sent.
- `CommonRepositories.kt:57` carries only `photoCount`; `SupportScreens.kt:271` discards selected URI values at the ViewModel boundary. Implementing upload requires passing actual selected URIs and preserving the created inquiry ID/result, not merely overriding the existing count-only call.
- Missing transport/DTO/binding work: authenticated JSON POST `/api/v1/inquiries` with category codes `APPLICATION|PAYMENT|ACCOUNT|SPACE|ETC` and nonblank content up to 1000 characters; then multipart POST `/api/v1/inquiries/{inquiryId}/photos` with repeated `files` parts. Map the existing Korean labels to server codes.
- Upload must enforce JPG/PNG/WEBP, 10MB per file and three total photos using bounded content-URI streaming and appropriate grant lifetime. Handle 400 type/count, 413 size, 409 answered, 403 ownership and 404 missing errors. No upload is currently wired, so upload permission/type/size safety is not certified.
- Preserve the created ID on upload failure so retrying photos does not duplicate the inquiry. Do not report complete submission or erase the draft/photos before the required stages finish. This is a required implementation decision because creation and upload are separate requests.
- The specified own-inquiry list/detail operations, answer/status/photo response models, pagination and 10-minute signed-photo-URL refresh are also absent from the inspected support API. Any #89 history/detail UI scope needs explicit file assignment; this report does not authorize new screens or edits to creator routes.

## Tests and verification limits

Read the coordinator's `validation.log`, `validation-summary.json` and existing XML results; did not rerun any build or test. XML totals independently agree with the report: core-data 268 tests (one skipped), feature-common 77 tests, zero failures/errors — 345 declared, 344 non-skipped. Log records exit 0, debug assembly and app release Kotlin compilation success. Debug DI uses fake common chat/support; release DI uses the remote repositories, so debug assembly is not evidence of live API behavior.

WIP tests exercise the GET-by-ID route/403/404/500 and ordinary block-state refresh/error selection. They do **not** exercise a nonzero read watermark through decoding/mapping/polling to display, threshold equality/zero/not-mine cases, metadata failure with continued message polling, delayed block/refresh interleavings, lifecycle visibility, read retry, notification identity isolation or Activity recreation. Existing tests' success does not settle F1–F4.

Not performed: new executable tests, device/emulator/UI/TalkBack runs, live backend or FCM delivery, end-to-end creator/provider receipts, network fault injection, full security audit of auth/storage/URI uploads, release packaging/signing, provider worktree review/validation, remote GitHub operations or external design/planning edits. No claim of observed production leakage or runtime reproduction is made. Requested Opus review and formal Argon security acceptance remain pending; this review replaces neither.

## Final integrity check

PASS after report creation: exact HEAD, manifest identity, saved patch SHA256, freshly computed current patch SHA256, all eight manifest source/test file hashes and the local spec SHA256 remained unchanged. No build/test was executed by this reviewer. Any subsequent source/spec change requires a new exact-revision review; the recorded hashes do not accept future WIP.
