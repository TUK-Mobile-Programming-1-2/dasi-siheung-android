# Common repair queue — 2026-11-16

Coordinator: Codex. Source/test lease remains with existing common Claude Opus high worker ctx_8a1cfd3836c0, quota-paused; this document does not trigger it or transfer ownership. Only common worktree writes are allowed. Provider session and all other worktrees/reference repositories remain read-only. No publication or branch operation authorized.

Source baseline: HEAD 595ee5b2bc0fffc2ef06090707dd5732c5120b30 + patch SHA256 98e46ba0d5df56984be1125f6842363478476e3566357e2dce6cc7a1a44bd710. Original eight-file WIP remains unchanged. Independent review: sol-review.md, Sol high (effort user-confirmed).

## Ordered work after eligible Claude capacity returns

1. P1 F1 delayed-push previous-account content: DasiMessagingService.kt:89-98 and ChatNotificationCenter identity/cache/publication path. This is inherited Kim Yeji work and the prior explicit instruction prohibits rewriting her files. Proposal only in requests.md; resolve ownership/coordination before edits. Require current authenticated identity, successful conversation authorization and unchanged identity before publication, including cached-thread path. Never fall back to sensitive payload after failed authorization. Regression: delayed A push after logout/B sign-in and cached thread, denied/missing conversation, account change during request. Argon security acceptance required. No backend defect or observed live leak is claimed.
2. P2 F2 + F3, #100: CommonViewModels.kt and ChatRoomScreen.kt, plus focused common tests. Separate fetch from visible-message acknowledgement; mark only the latest actually displayed ID while room is RESUMED, cancel on hidden screen. Keep visible versus acknowledged watermarks and retry pending reads on later resumed poll without immediate retry loops. Tests: delayed GET with background/navigation, actual visible ID, first read failure followed by empty message polls, eventual success and no repeated acknowledged mutation. Preserve existing WIP.
3. P2 F4: MainActivity.kt stored intent and ProviderSignedInHost.kt consumption (read exact call sites before claiming a lease extension). Consume/remove extras exactly once, retain warm-intent state correctly and avoid old navigation on recreation. Tests: cold A, warm B, consumption/navigation away/recreate, malformed IDs. Do not edit feature-explore or creator routes.
4. #100 meaningful tests missing: nonzero watermark decoding/mapping/polling/display; threshold equality/zero/not-mine; metadata failure with continued message polling; delayed block/refresh race. No definite defect in the narrow WIP was established, but acceptance is incomplete.
5. #89: remote inquiry DTO/API/binding and actual URI handoff, category mapping, separate creation/photo upload with created-ID preservation on upload retry; bounded URI/type/count/size handling; targeted failure/cancellation tests. Existing support send remains pending. No new history/detail UI without an explicit file assignment. Do not invent APIs; use checked-in OpenAPI.

## Required verification

Independent Sol recheck of exact changed revision, requested Opus review once eligible capacity returns, Argon security review. Rerun meaningful focused regressions and appropriate build checks after source changes. Runtime/FCM/live backend receipts are still unverified; past 344 passing tests plus one skipped do not cover F1-F4. No device lease held and no remote side effect pending.

## Superseding completion

The user authorized a single GPT to implement. Old common writer was guarded-stopped; GPT completed F1-F4 and #94/#100/#89 in assigned common shared files. The earlier protected-source proposal/routing gate is superseded for this task by that explicit ownership instruction; creator screens and ServerBlockList were not edited. See completion.md and the final implementation manifest/verification. Runtime/live/FCM checks remain unverified. Do not restart the old writers/reviewers or treat the old Sol hashes as accepting the new code.
