# PR27 exact-head independent Codex review — 2026-11-05

## Verdict

**REQUEST CHANGES at `b0da8d420d4997b1676ffe973f196076df2a9f8e`.** Two source findings below block my code approval. CI is green for this head; green CI does not exercise these two paths. This report does not approve PR26, a combined branch, production/device behavior or the separate Argon security gate.

- Reviewer: existing Codex terminal `term_e9c3934a-e416-41ba-8aa9-c32d0da76e6a`, task `task_d5d412a65f9a`, dispatch `ctx_99da1f33e6d4`.
- Model/capacity: own rendered terminal screen reads **GPT-6.1-Sol xhigh**; it also showed 5h allowance 26% remaining, reset 7:56 PM. Inference/tools worked during review; no quota evasion or session/model change.
- Authorship checked FIRST: my earlier common mapping manifest has **zero path overlap** with the PR’s 34 changed files, including the 14 follow-up source/test paths. I did not author their provider implementation, fixes or tests. I did author common networking/contracts and analogous concepts in separate `core.data.remote` files; that is disclosed and is not independent approval of my common code.
- Scope: complete `df59f231c43a62dadf6162a6c1ceb03cd3ec5087..b0da8d420d4997b1676ffe973f196076df2a9f8e` provider diff: 34 files, 3073 insertions / 202 deletions, including initial ce18677 and the b0 follow-up. Follow-up Git diff has 17 paths when its three reports are included; the publish receipt freezes the 14 source/test paths.
- Sole write lease: this report in common. Provider HEAD was exact and worktree clean at start and end. All 34 before/after SHA256 values match; table below. No source/test edits, builds, tests, installation, device/ADB, live API mutation, Git mutation, review publication or helper agent was performed.

## Required findings

### PR27-R1 · P1 · Mutation HTTP follow-ups still bypass the one-send guarantee

**Location:** `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaceWrites.kt:168`; factory use in `RemoteProviderApplications.kt:94` and `RemoteProviderApplications.kt:95`.

The exact provider head derives `providerWriteHttp` using only `retryOnConnectionFailure(false)`. Its unchanged `backendRetrofit` in `RemoteAccounts.kt:43` directly installs that client. Redirect following remains enabled, and normal JSON bodies are repeatable. Thus one `AuthorizedCalls.mutateOnce` can still produce more than one HTTP mutation inside OkHttp: a same-host **307/308** follows the Location with its method/body, or a **503 with Retry-After: 0** repeats the original request. Registration and state/decision/reply JSON operations all use this write factory; one-shot upload bodies do not protect these JSON operations.

**Static reproduction:** queue a valid registration response after (a) a 307/308 Location response, or (b) a 503 with Retry-After: 0; call the existing `providerRemote(localUrl).writes.register` once. The current factory allows a second POST before returning. Expected: one wire mutation and the first refusal/unknown outcome surfaced to the caller. Actual inferred from the pinned transport: a follow-up is sent without the user choosing to retry, and a second success can bypass the draft’s unknown-outcome UI. A gateway may already have applied the first request, so this can duplicate a space. This was **not executed** in this read-only review.

The pinned catalog is OkHttp 5.1.0. Its source gates connection recovery and 408 on retryOnConnectionFailure, but the 503 follow-up and redirect branches are separate; the interceptor’s one-shot check is applied only when the request body actually is one-shot. See [OkHttp 5.1.0 RetryAndFollowUpInterceptor](https://github.com/square/okhttp/blob/parent-5.1.0/okhttp/src/commonJvmAndroid/kotlin/okhttp3/internal/http/RetryAndFollowUpInterceptor.kt#L236) (503 branch, plus redirect builder and isOneShot check in the same file). This is a source-derived finding, not an observed production duplicate.

**Minimal correction:** make the provider write construction enforce one wire attempt for every mutation, including HTTP follow-ups, without changing GET behavior. Either fix the owner’s provider-local factory or explicitly depend on a separately reviewed common transport correction and review/test the combined exact revision before merge. Do not silently count the unmerged common implementation as part of PR27’s provider-first acceptance. Since I authored that common correction, its independent approval belongs to the other common reviewer.

**Required regression:** local MockWebServer requests through the *production providerRemote factory*, asserting exactly one request for JSON register/decision under same-host 307/308 and 503 Retry-After: 0, and verifying no unexpected success/automatic retry. Keep the existing lost-connection and one-shot upload checks. Current `RemoteProviderWritesTest:178` covers a dropped connection and `:190` inspects retry configuration; neither covers these follow-ups. Do not reproduce against production.

### PR27-R2 · P2 · File-operation access denial leaves protected edit state visible

**Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:816`–819. Related swallowing paths: `:751`–759 and proof re-read `:779`–785.

When a saved photo/proof delete or photo reorder throws `ProviderAccessException` (the repository’s 401/403 mapping), `changeFiles` writes a toast, deliberately skips refreshDetail, and finally releases submitting. It never calls the existing `denied` cleanup. Consequently `editing`, `detail`, the server-derived draft, photo/proof rows and file actions remain on the registration screen. The error is not equivalent to a harmless offline refresh: 403 can mean the account no longer owns the resource while its overall login remains valid, so `sessionEnded` need not fire. Moreover refreshDetail swallows access denial under the generic Exception catch; an answered proof delete followed by a forbidden proof list also falls back to retained detail.

**Static reproduction:** load a space for editing, go to its stored-files step, then have `deletePhoto`/`deleteProof`/`reorderPhotos` throw `ProviderAccessException("denied")`. Confirm the action. Current control flow keeps a non-null detail, editing=true and the private file names/old space fields, with submitting=false and only a toast. A second case is a lost reorder response followed by a forbidden detail refresh. Expected: the same fail-closed root/error behavior used by `denied` for list/detail/review access denial, preserving unrelated user-authored parked draft only as appropriate. No server-side authorization bypass is claimed; the defect is stale protected UI/state after an explicit denial. This is a deterministic source trace, **not an executed new test/device reproduction**.

**Minimal correction:** route ProviderAccessException separately to the existing denied/clear-edit path in file operations and their read-back helpers, including the proof re-read; do not downgrade it to an offline fallback. Cancel or invalidate any related in-flight detail/file work so a later reply cannot repopulate the denied edit.

**Required regression:** add state tests for each file mutation returning access denial, and for success/unknown outcome followed by forbidden read-back. Assert root/error, no private detail or server edit draft/file rows, no renewed file action, no automatic resend, and no resurrection by a delayed result. Existing `ProviderSpaceWritesStateTest` checks offline proof read fallback and lost-result reconciliation, while `ProviderReviewsStateTest` correctly checks denial cleanup for the inbox/reply; these do not cover the file-edit path.

## Contract and flow review

The frozen 78-operation/124-schema snapshot and stored drift snapshot (78/125, SHA256 `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715`) have identical structured definitions for all 18 provider operations. Stored drift is common-owned reports multipart/photo support, not a provider schema change. No new deployment probe was performed here.

| Provider operation group | Exact routes reviewed | Assessment |
| --- | --- | --- |
| Space reads (3) | GET provider/spaces; GET provider/spaces/{spaceId}; GET provider/spaces/{spaceId}/proofs | Existing read clients retained; bearer and page query seams reviewed, detail maps raw decimal area and drops signed proof URLs |
| Space creation/update/calendar (3) | POST provider/spaces; PUT provider/spaces/{spaceId}; PUT provider/spaces/{spaceId}/available-dates | Schema names/fields and numeric/date semantics agree; update omits calendar only when unchanged; irregular dates preserved; subject to R1 |
| Publication/review state (3) | POST …/pause; POST …/resume; POST …/resubmit | Named commands and allowed status UI gates; resubmit does not require optional review comment; subject to R1 |
| Photo management (3) | POST …/photos; PUT …/photos/order; DELETE …/photos/{photoId} | Repeated files parts, complete ID order, data-less delete; one file per UI upload request; R1 for repeatable writes and R2 for denial cleanup |
| Proof management (2) | POST …/proofs; DELETE …/proofs/{proofId} | proofType query + file part reconciles structured spec and @RequestParam; MIME/size/count locally gated; R2 for denial/read-back |
| Received applications/decisions (3) | GET provider/applications; POST …/{applicationId}/approve; POST …/{applicationId}/reject | Optional status/spaceId filters, current ID/status response checks, single auth refresh without application replay; transport-level R1 remains |
| Review reply (1) | POST reviews/{reviewId}/reply | Deployed response/500-char request mapping, refusal vs unknown result, duplicate guard and response-ID check; subject to R1 |

Route prefixes above are `/api/v1/`. Shared `GET /api/v1/applications/{applicationId}` is common-owned with a provider-specific consumer, not a nineteenth provider assignment. HTTP/status/DTO assertions in the inspected tests match these supported routes. Unknown server statuses do not silently become an actionable known state; unsupported negotiation values conservatively block approval.

The **extra future GET /api/v1/provider/reviews is absent** from the stored deployed spec. Source/report explicitly mark its page/size and PageResponse shape provisional. Repository maps 404/405 to unavailable, 401/403 to access failure, real successful empty pages to empty. I do not certify that endpoint or its eventual contract. Its loading/error/retry/true-empty handling, 500-character reply boundary, busy guard, explicit unknown-result read-back, back navigation, ticket/cancellation checks and session/private-text cleanup were inspected. Unlike the new file path in R2, reviews use denied and cancel the reply job.

`conversationId` is also absent from deployed application schemas: readiness is optional only. List/detail DTOs use nullable Long; mapping drops nonpositive values and converts directly to String without Double, preserving `9007199254740993`. loadReviewPlan checks requested application and space IDs before installing a detail link. openChat supplies only the conversation link, never the application ID; missing link and absent host have distinct messages. No actual host conversation screen is connected/accepted by this PR.

Space capacity, four-category equipment and negotiable fields are absent from SpaceRequest/ProviderSpaceResponse and remain unmapped. Manual coordinates are explicitly labelled, finite/range-checked, without fabricated GPS/geocoding/region IDs. This remains different from an accepted address-to-coordinate UX or verified service-area placement.

Comparison with current common `core.data.remote` DTOs found compatible deployed field meanings: application and review IDs are Long, KRW amounts Int, dates/time strings preserve source semantics, raw decimal handling avoids Double for area, and enum-like response strings allow forward compatibility. Different nullability/required-response choices fail malformed provider responses rather than inventing IDs. The provider’s future conversation link is additive; current common DTOs may ignore it. The semantic dependency needing action is transport R1; this review is not independent acceptance of my common code or a combined-build result.

Registration separates creating the server resource from attaching files, saves an unknown-outcome marker before suspension, removes confirmed files from remaining work, preserves unsubmitted new-space draft while editing, and requires explicit user choice after unknown outcomes. Uploaded content streams are one-shot and closed; MIME/byte limits are re-inspected and changed file sizes fail. Existing tests address partial completion, cancellation, restoration and parked-draft boundaries. These useful application-level protections do not prevent OkHttp’s JSON follow-ups.

## Evidence independently inspected (not rerun)

- Start/end provider clean exact HEAD b0da8d4; all 34 file hashes unchanged and equal to that checkout. The old provider-source-hashes.json matches **20/20 at ce18677**, not current b0 wholesale. Current publish receipt matches **14/14 follow-up source/test hashes**.
- Publish validation log hash independently recomputed as `08e01ad36cfc7d47aaa73e2578384532b3e798b746e8f6fb368366875614201f`, matching receipt. It records **BUILD SUCCESSFUL in 34s, 570 tasks, 90 executed / 480 up-to-date**. Author command: `test lint assembleDebug assembleRelease --continue` with the documented provider-local offline wrapper/caches.
- Read current debug JUnit XML: app34, core-data151, core-ui2, feature-auth36, feature-common50, feature-provider198 = **471 cases / 470 pass / 1 skip / 0 failures / 0 errors**. The existing opt-in live backend case is skipped; release test files are not counted as executed. These artifacts include incremental results and are author-run evidence, not a clean independent rerun or source-reproducible build proof.
- Read lint XML: provider 0 error/fatal, 8 warnings; app 0 error/fatal, 14 warnings. Build log records debug and unsigned release assembly; not release installation/signature acceptance.
- Read-only GitHub PR27 query returned exact b0da8d4 with both current checks SUCCESS: [pull_request CI 41980905744](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/actions/runs/41980905744) and [push CI 41980899113](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/actions/runs/41980899113).
- PR26 [run 41977211685](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/actions/runs/41977211685) remains FAILURE for dcd4727. It is a separate gate and was not silently treated as fixed by PR27’s green status.
- CI cleanup diff: RemoteProviderRepositoryTest tracks all three ViewModel construction sites, releases mock latches, cancels and joins VM scope Jobs on its existing executor **before resetMain/main.close/server.close**. No assertion weakening, success-on-exception or removed failing testcase was used for the race correction. This addresses the concrete leaked-executor Main teardown route; it is not a proof against every scheduler interleaving or an independently repeated CI run.
- Read the handoff, delivery and physical-device reports plus device receipt. Four selected screenshot/XML hashes matched; inspected reply-boundary-error.png actually shows **501 / 500**, the 500-character rejection and the explicit mock/no-server banner. Author S10 Android12 QA used a separate .providerqa package, not migration/replacement of the user’s package. Limited fixture UI evidence supports only those scenarios. No new device interaction was performed.

## Remaining gates / handoff

1. Provider owner fixes R1/R2, adds focused regressions and republishes; independent review must cover the **new exact head**, with changed hashes and actual checks. No source correction is made by this reviewer.
2. Exact-head Argon security approval remains separately required for auth/session/PII/location/file/network changes; this report cannot substitute for that capacity.
3. Reconcile PR26’s failing check through an authorized, reviewed owner change/dependency order; do not blindly rerun until green. Provider-first is not accepted by this report while R1 relies on absent common behavior.
4. Revalidate combined common/provider exact revisions, actual test branch and later integration through authorized PR operations. No combined build/device/API compatibility is inferred from filename-disjoint diffs or separate CI.
5. Authenticated provider operations, production reviews GET, real reply/upload/decision writes, actual conversation-host ID consumption, release device/signature, upload URI grants/cancellation, rotation/process death and full accessibility/performance remain unrun/unaccepted here.
6. provider-mapping.md still describes reply as lacking an entry screen; handoff-followup correctly supersedes it with the new inbox/reply UI. This stale narrative is nonblocking documentation follow-up, not proof of a missing current screen.

Source/report lease: this reviewer wrote only this assigned report; common implementation was not resumed. No pending device lease, child build/test, remote mutation or external review publication.

## Before / after SHA256 inventory

All values below match both review snapshots, with provider HEAD unchanged. Paths are relative to the read-only provider worktree.

| File | SHA256 after (also before) | Comparison |
| --- | --- | --- |
| `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderApplications.kt` | `1c909ae9812454a05b5394f521463dade97efd4089d77b7d3ae3972e5e86942b` | same |
| `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderReviews.kt` | `ac5f8cf772cc1465831c0d9ff841e24bafdf14c2135e6afc1822d328627879ae` | same |
| `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaceWrites.kt` | `bb021de295a84ac05a83c5546bc2c92bc83a88e72d0b37b83f28b6912df1873e` | same |
| `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderWritesTest.kt` | `4134a30c9b215067de3edf6f33982f115c2a9ea7bdf5442cbd88b31383bb5faf` | same |
| `docs/orchestration/checkpoints/provider-swagger-takeover-2026-11-05.md` | `93dcf1b3fc76a4fe43fa0e2ad3d75a4fcd79b38fda0501ccd63ad6e2aa11917d` | same |
| `docs/orchestration/development-2026-11-05/swagger-mapping/provider-artifact-hashes.json` | `7512863bd3a135c412fca1323dead1772973461d14d36096f257fbda029a0901` | same |
| `docs/orchestration/development-2026-11-05/swagger-mapping/provider-drift-receipt.json` | `a8d6f0bb1495f861e8cd5e1a4f7e5028f24ed2c5d660a8f035a2eebebaa8b5c4` | same |
| `docs/orchestration/development-2026-11-05/swagger-mapping/provider-mapping.md` | `1c7d97be9debf50316a5129a79f050107d0b294e543605ab861c2463664e3df3` | same |
| `docs/orchestration/development-2026-11-05/swagger-mapping/provider-source-hashes.json` | `5b45c4af05a648fd67ebd432eb71f5a1949709db1af55f041e72b8d2abc311eb` | same |
| `docs/orchestration/development-2026-11-05/swagger-mapping/provider-test-results.json` | `9c3e307c0b0a09176a2b918132fb656f4c4e1e21f880e01958ec6c40c44d48dc` | same |
| `docs/orchestration/reports/provider/delivery-2026-11-05.md` | `7d8ea14f6d8d3d3949230663b535ffe4c5f401c19f880c6daa90cb6ddd2c4e07` | same |
| `docs/orchestration/reports/provider/device-followup-2026-11-05.md` | `a504eb4f49d9394fa3824fc25ed61427fb2fd6dfc0a21194bf8f25f731559d6b` | same |
| `docs/orchestration/reports/provider/handoff-followup-2026-11-05.md` | `aa5055b2a5daca04584c32fb51317e0e3570ec70d8193416eff988133dbe88cd` | same |
| `feature-provider/src/debug/kotlin/com/dasisiheung/android/feature/provider/FakeProviderRepository.kt` | `64d88eb19aca3b4f3845cc0dc6eb06c9745d248aa38c19ebe4c0d09a7536ba7e` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/AndroidProviderAttachments.kt` | `9d08d074227760679eea800ce7690ccf959422eb62d6627000eae086ff40ef84` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentUi.kt` | `f0d4ea388466a1c75bead0c2e96e79bd1ab89b7e642e24c0969ca146ddadbdd3` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachments.kt` | `2d1e13ba58e45a5ac895049e080f4a87e8870a75674a230787b52ec7094787dd` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderChoiceUi.kt` | `cff8aa48119c67f2906b13fc52b202280c1a57b691922b160ccad14aa896d8b9` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt` | `f91105518b881fcf05403b52e56941e452a198239d5af0419881078328f7c3c0` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderHost.kt` | `f168992c9d0f501390f739b617eeaa024fc3703fc63fe7193e365a4bdf86cb3f` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderReviewsUi.kt` | `a942f5c2f4067e5fe4194b6ac6e22013616d0329470cee1fd5cd4478c6614bfc` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt` | `b901fc0dc6117dab20b4d7088412ee0b247d13bfcc82b70bf757b557394759a4` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceFilesUi.kt` | `39f56b74f85f2e8f28e723f8dab15b9ad7995901f197dda050b9e17ee584bf2b` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt` | `3bcd66bfeda19e14be50a01c93a976d3bb7c229f8479148a482f812769735721` | same |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepository.kt` | `9efc672c9a17aba1fec48c9c28cb16c101588213a972f173b6317cd4fabcd752` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentStateTest.kt` | `2e0cff0e2127af222dcde3e2bf255dd60ddda7685213efa0c936c5c4988f7e7c` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderChoiceStateTest.kt` | `0f4a219c6f17a959c808092b469f27506eeacba1029237cef85cd3f3e7156177` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderHostTest.kt` | `4fa2aba78611378b97d8ffb42e9b40679106684d4f032964486e7ca0e159224c` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderNavigationTest.kt` | `893a8435bc6bbb5eb74f06eeceebb50ab19e6306a5511e7e42a81c5b792bc043` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderPresentationTest.kt` | `bcc4881097282c16df5e472261d4adb6f204d6569f4632a55d5b71e15f230ea7` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderReviewsStateTest.kt` | `05f97a2d719cb57809f665d61796ca930649923db774151a6ae0d956e94208c2` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceWritesStateTest.kt` | `55c144765937054ee0110c293a8dc33e0f57435cee889ab088cb230c70568f4c` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt` | `95759a9c53d4a9852e07f8544ae35215f125380b07180d8e7a667b6a762cffc3` | same |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepositoryTest.kt` | `f989eef36e97005676d5f08a052d23bb67cf576ae3550fef6c67093462c8b187` | same |

