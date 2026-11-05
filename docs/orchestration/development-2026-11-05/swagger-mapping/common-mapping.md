# Common Swagger mapping: task_8b1f7f59b3ad

**Status: PR OPEN, NOT ACCEPTED. Code revision `acee6c09c7493da5905f82bb2722fa2220e9c366`. Local tests and builds pass. Argon was unavailable, so the security and code reviews below are author-side only and are not independent acceptance. No live mutation or device run.**

- Writer: Claude Opus 5.5 terminal `term_7f136fff`, lease returned by direct user instruction on 2026-11-05 at about 13:30 KST. My quota had run out at about 11:29, so a Codex chat (`term_e9c3934a`, dispatch ctx_022d59200ba3, completed) finished the work under a one-time user exception. Dispatch ctx_1a19634c21d5 is fenced and is not used. Effort "high" is UI-observed by the coordinator only.
- Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, code revision `acee6c09c7493da5905f82bb2722fa2220e9c366` on base `df59f23`. Source identity: `source-hashes.json`; Codex's earlier freeze is kept as `source-hashes-codex-freeze-1139.json`.
- Spec: frozen `live-openapi.json`, sha256 `6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b`, 78 operations and 124 schemas. All were read.
- Original writer: Claude Opus 5.5 (`claude-opus-5-5`), high observed by coordinator on UI. Successor: this Codex chat, explicitly authorized by the user “이번만” and coordinator msg_98813ae83abf; exact underlying Codex model ID/effort is not independently exposed, so none is claimed. This does not change permanent routing. Quota auto-continuation was cancelled, previous writer fenced and WIP preserved; no new agent/account/capacity was started.
- Prior writer: Sonnet released the task writes and its dispatch is fenced, per the coordinator. The preexisting WIP (`CommonPreviewActivity.kt`, `core-data/build.gradle.kts`, `CommonNavigation.kt`, `ReportEntryTest.kt`) is preserved.

## Seam handoff for provider

Read this first. It changes nothing in `feature-provider` or `RemoteProvider*.kt`.

- **New package:** common's DTOs and clients live in `com.dasisiheung.android.core.data.remote`. Names such as `ReviewResponse` or `ApplicationResponse` there cannot collide with anything provider declares in `core.data`. Provider keeps its own review reply DTO; do not import from `remote` unless you want the fuller shape.
- **Unchanged seams:** `Envelope`, `ApiResult`, `apiCall`, `PageResponse`, `PageQuery`, `AuthorizedCalls.read(origin) / mutateOnce(origin)`, `SessionSnapshot`, `backendRetrofit`, `http`.
- **Client shape:** `class RemoteX(api)`. Each method takes `authorization: String` first and returns `ApiResult<T>`. Wrap reads in `calls.read(origin) { ... }` and mutations in `calls.mutateOnce(origin) { ... }`.
- **`backendRetrofit` behaviour change:** signature unchanged. Every non-GET uses a derived client with connection retries, redirects and authenticators disabled; its 503 Retry-After trigger is suppressed. This prevents OkHttp mutation replay through the tested connection/408/503/307/308/302 paths. GET retains existing client behavior. Dropped POST connection reaches caller as `Kind.NETWORK`. These are local HTTP tests, not a proof about every possible interceptor a future caller adds.
- **Uploads, exact signatures:**
  - Public: `fun contentUriBody(resolver: ContentResolver, uri: String, allowedTypes: Set<String>, maxBytes: Long): RequestBody` in `core.data.remote`. It throws `UploadRejectedException` on a non-content URI, a wrong MIME type or a known size over the limit, streams one read at a time, aborts past `maxBytes` when the size was unknown, and turns read failures into `IOException`. Limits for provider: photos JPG/PNG/WEBP 10 MB, proofs PDF/JPG/PNG 20 MB.
  - Internal, usable only from core-data (provider's `RemoteProvider*.kt` qualifies, `feature-provider` does not): `uploadHttp` in `System.kt`, a bounded 120 s call timeout. It is provisional and has not been measured on a real upload.
  - **Cross-branch dependency:** `contentUriBody`, `uploadHttp` and the single-attempt `backendRetrofit` exist only in this uncommitted common work. Provider cannot compile against them until common lands. A combined build has not been run.
- **`phase` and `proofType`:** the spec's parameter list says query, while its description says multipart part. The backend controller uses `@RequestParam`, and common sends query.
- **`ApiError.code` values** are the backend `ErrorCode` enum names. 401 on a mutation renews the token and returns the 401; the user decides whether to repeat it.
- **Options:** existing seven constructor fields and `OptionsReader` stay compatible. Thirteen additional groups have default empty lists: proofTypes, spaceStatuses, reviewDecisions, spaceSorts, applicationStatuses, negotiationStatuses, offerSides, photoPhases, postCategories, reportTargetTypes, reportReasons, reportStatuses, reportActions. `OptionChoice(code: String, label: String)` is unchanged; codes are never inferred from labels. Full twenty-group and legacy seven-group decoding are tested.
- **Production provider composition already exists on this branch:** `MainActivity` gates on observed server role and keys the signed-in graph by identity.scope; `ProviderDataModule` constructs `providerRemote()` and `ProviderRepositories { identity -> RemoteProviderRepository(identity, session, remote) }`; `ProviderSignedInHost` uses the same provider root VM owner across tabs. The provider successor’s constructor remains `(SessionSnapshot, AuthorizedCalls, ProviderRemote)`. Its expanded ProviderRemote/writes/options factory is not merged here; common did not copy its WIP or introduce references to unavailable symbols. Combined successor-branch acceptance is pending.
- **Server-confirmed withdrawal:** additive `AuthenticatedSession.endAfterWithdrawal(expected)` closes the matching in-memory identity even on local store read/delete failure. `signOut(expected)` keeps existing retryable user-logout semantics. The failure callback runs inside the session lock, so it cannot clear a replacement account. `SessionRepository.logout` keeps its original signature. Disk deletion failure can leave old encrypted bytes for next-start verification; this is reported, not claimed erased.

## Spec conflicts and UI/API mismatches

See the Results and limitations below. The machine-readable `operation-contracts.json` preserves each operation’s request body, parameters, security and response references from the frozen source alongside source-file matches.

## Operation inventory (78)

### Common (46)

| Operation | Module/file/class | Request/response and UI wiring | Tests | Live |
| --- | --- | --- | --- | --- |
| `GET /api/v1/applications` `getMyApplications` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.mine | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/applications` `submit` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.submit | Client only, 201. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/applications/{applicationId}` `getApplication` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.detail | Client only (full DTO; provider keeps its narrow one). UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/applications/{applicationId}/activity-photos` `getPhotos` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.photos | Client only. Viewing saved photos has no common UI yet | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/applications/{applicationId}/activity-photos` `upload` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.uploadPhotos / RemotePhotoRecordRepository | COM-04 -> PhotoRecordViewModel -> multipart files + query phase. **No release screen opens COM-04 yet.** | MobileContractsTest, RemoteCommonRepositoriesTest, CommonViewModelsTest | unrun (needs an authorized test account/data plan) |
| `DELETE /api/v1/applications/{applicationId}/activity-photos/{photoId}` `delete_2` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.deletePhoto | Client only. COM-04 only edits unsent picks | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/applications/{applicationId}/cancel` `cancel` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.cancel | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/applications/{applicationId}/offers` `offer` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.offer | Client only, usable by both sides. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/applications/{applicationId}/offers/accept` `acceptOffer` | core-data/.../core/data/remote/RemoteApplications.kt RemoteApplications.acceptOffer | Client only, no body. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/applications/{applicationId}/review` `write_1` | core-data/.../core/data/remote/RemoteReviews.kt RemoteReviews.write | Client only, 201. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/auth/login` `login` | core-data/.../core/data/RemoteAccounts.kt RemoteAuthApi / ServerSession.login | Login screen -> AuthViewModels -> ServerSession (release, email+password) | ServerSessionTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/auth/logout` `logout` | core-data/.../core/data/Session.kt SessionRepository.logout / ServerSession.signOut | Settings logout -> RemoteAccountRepository.logout -> signOut(expected) | SessionTest, ServerSessionTest, RemoteCommonRepositoriesTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/auth/refresh` `refresh` | core-data/.../core/data/Session.kt SessionRepository.readWithRefresh | Internal: single refresh under refreshMutex; reads replay once, mutations never | SessionTest, ServerSessionTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/auth/signup` `signup` | core-data/.../core/data/RemoteAccounts.kt RemoteAuthApi / ServerSession.signup | Signup screen -> SignupViewModel -> ServerSession (release). No session issued. | ApiContractTest, ServerSessionTest | unrun (needs an authorized test account/data plan) |
| `DELETE /api/v1/community/comments/{commentId}` `deleteComment` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.deleteComment | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/community/posts` `getPosts` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.posts / RemoteSupportRepository.notices | SET notices use category=NOTICE, all pages (size 100, max 50; fail visibly at limit). Community board: UI: Kim Yeji-owned, not integrated | MobileContractsTest, RemoteCommonRepositoriesTest | HTTP 200 / success=true in public host GET; no authenticated/device acceptance |
| `POST /api/v1/community/posts` `write` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.write | Client only, 201. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `DELETE /api/v1/community/posts/{postId}` `delete_1` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.delete | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/community/posts/{postId}` `getPost` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.post / RemoteSupportRepository.notice | Notice detail, opened on demand (each open bumps viewCount). Community board: UI: Kim Yeji-owned, not integrated | MobileContractsTest, RemoteCommonRepositoriesTest | unrun (public, needs an existing id) |
| `PUT /api/v1/community/posts/{postId}` `edit_1` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.edit | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/community/posts/{postId}/comments` `getComments` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.comments | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (public, needs an existing id) |
| `POST /api/v1/community/posts/{postId}/comments` `writeComment` | core-data/.../core/data/remote/RemoteCommunity.kt RemoteCommunity.writeComment | Client only, 201. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/conversations` `getMyConversations` | core-data/.../core/data/remote/RemoteConversations.kt RemoteConversations.mine / RemoteChatRepository | COM-06 -> ChatListViewModel -> all pages (size 100, max 50; fail visibly at limit) | MobileContractsTest, RemoteCommonRepositoriesTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/conversations/unread-count` `getUnreadCount` | core-data/.../core/data/remote/RemoteConversations.kt RemoteConversations.unreadCount | Client only. No badge exists in common UI | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/conversations/{conversationId}/messages` `getMessages` | core-data/.../core/data/remote/RemoteConversations.kt RemoteConversations.messages | Client only. Chat room screen is outside common (host navigator) | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/conversations/{conversationId}/messages` `send` | core-data/.../core/data/remote/RemoteConversations.kt RemoteConversations.send | Client only, 201. Chat room screen is outside common | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/conversations/{conversationId}/read` `markRead` | core-data/.../core/data/remote/RemoteConversations.kt RemoteConversations.markRead | Client only. Chat room screen is outside common | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/members/me` `getMyProfile` | core-data/.../core/data/RemoteAccounts.kt RemoteMemberApi / common/RemoteCommonRepositories.kt RemoteAccountRepository | My/Settings/Account -> profile StateFlow, scoped to the identity | RemoteCommonRepositoriesTest, ServerSessionTest | unrun (needs an authorized test account/data plan) |
| `PATCH /api/v1/members/me` `updateMyProfile` | core-data/.../core/data/RemoteAccounts.kt RemoteMemberApi.update | Client only. UI MISMATCH: SET-01 edits nickname+intro (server: name+phone); SET-02 needs OTP (no API). Stays PendingBackendException | RemoteCommonRepositoriesTest (HTTP) | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/members/me/favorites` `getMyFavorites` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.myFavorites | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `PATCH /api/v1/members/me/password` `changePassword` | core-data/.../core/data/RemoteAccounts.kt RemoteMemberApi.password / RemoteAccountRepository.changePassword | Account screen -> AccountViewModel -> mutateOnce. PASSWORD_MISMATCH/INVALID_INPUT shown in the field | RemoteCommonRepositoriesTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/members/me/reviews` `getMyReviews` | core-data/.../core/data/remote/RemoteReviews.kt RemoteReviews.mine | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `POST /api/v1/members/me/withdraw` `withdraw` | core-data/.../core/data/RemoteAccounts.kt RemoteMemberApi.withdraw / RemoteAccountRepository.withdraw | Account screen password dialog -> AccountViewModel -> mutateOnce -> endAfterWithdrawal(origin) | RemoteCommonRepositoriesTest, CommonViewModelsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/options` `getOptions` | core-data/.../core/data/Options.kt OptionsApi / OptionsRepository | All 20 lists decoded. Existing consumers unchanged | OptionsTest, MobileContractsTest | HTTP 200 / success=true in public host GET; no authenticated/device acceptance |
| `POST /api/v1/reports` `report` | core-data/.../core/data/remote/RemoteReports.kt RemoteReports.report / RemoteSupportRepository.report | **Changed by live drift: multipart/form-data**, text parts targetType, targetId, reason, detail + optional photos (max 5). COM-07 -> ReportViewModel, sends no photos. **No release screen opens COM-07 yet.** space/post/user supported; chat has no server target and cannot submit | MobileContractsTest, RemoteCommonRepositoriesTest | unrun: mutation. Multipart binding unverified, see Live drift |
| `DELETE /api/v1/reviews/{reviewId}` `delete` | core-data/.../core/data/remote/RemoteReviews.kt RemoteReviews.delete | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `PUT /api/v1/reviews/{reviewId}` `edit` | core-data/.../core/data/remote/RemoteReviews.kt RemoteReviews.edit | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/spaces` `search` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.search | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | HTTP 200 / success=true in public host GET; no authenticated/device acceptance |
| `GET /api/v1/spaces/map` `getMarkers` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.markers | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | HTTP 200 / success=true in public host GET; no authenticated/device acceptance |
| `GET /api/v1/spaces/recommendations` `recommend` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.recommendations | Client only. UI: Kim Yeji-owned, not integrated | MobileContractsTest | HTTP 200 / success=true in public host GET; no authenticated/device acceptance |
| `GET /api/v1/spaces/{spaceId}` `getSpace` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.detail | Client only, optional token. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (public, needs an existing id) |
| `POST /api/v1/spaces/{spaceId}/conversations` `open` | core-data/.../core/data/remote/RemoteConversations.kt RemoteConversations.open | Client only. Entry is on the user space detail. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `DELETE /api/v1/spaces/{spaceId}/favorite` `remove` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.removeFavorite | Client only. Idempotent on server. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `PUT /api/v1/spaces/{spaceId}/favorite` `add` | core-data/.../core/data/remote/RemoteSpaces.kt RemoteSpaces.addFavorite | Client only. Idempotent on server. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (needs an authorized test account/data plan) |
| `GET /api/v1/spaces/{spaceId}/reviews` `getSpaceReviews` | core-data/.../core/data/remote/RemoteReviews.kt RemoteReviews.forSpace | Client only, public. UI: Kim Yeji-owned, not integrated | MobileContractsTest | unrun (public, needs an existing id) |
| `GET /api/v1/system/ping` `ping` | core-data/.../core/data/System.kt SystemApi / SystemRepository | Debug ServerCheckActivity only (by design, guide section 5) | SystemRepositoryTest | HTTP 200 / success=true in public host GET; no authenticated/device acceptance |

### Provider (18)

| Operation | Owner | Status |
| --- | --- | --- |
| `GET /api/v1/provider/applications` `getReceivedApplications` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/applications/{applicationId}/approve` `approve` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/applications/{applicationId}/reject` `reject` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `GET /api/v1/provider/spaces` `getMySpaces` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/spaces` `register` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `GET /api/v1/provider/spaces/{spaceId}` `getMySpace` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `PUT /api/v1/provider/spaces/{spaceId}` `update` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `PUT /api/v1/provider/spaces/{spaceId}/available-dates` `changeAvailableDates` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/spaces/{spaceId}/pause` `pause` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/spaces/{spaceId}/photos` `addPhotos` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `PUT /api/v1/provider/spaces/{spaceId}/photos/order` `reorderPhotos` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `DELETE /api/v1/provider/spaces/{spaceId}/photos/{photoId}` `deletePhoto` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `GET /api/v1/provider/spaces/{spaceId}/proofs` `getProofs` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/spaces/{spaceId}/proofs` `addProof` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `DELETE /api/v1/provider/spaces/{spaceId}/proofs/{proofId}` `deleteProof` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/spaces/{spaceId}/resubmit` `resubmit` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/provider/spaces/{spaceId}/resume` `resume` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |
| `POST /api/v1/reviews/{reviewId}/reply` `reply` | provider worker, feature-provider + RemoteProvider*.kt in its own worktree | see provider report |

### Admin web (14)

| Operation | Exclusion |
| --- | --- |
| `GET /api/v1/admin/dashboard` `getDashboard` | excluded: admin web only; Android gains no admin client, role or screen |
| `POST /api/v1/admin/members/{memberId}/suspend` `suspend` | excluded: admin web only; Android gains no admin client, role or screen |
| `POST /api/v1/admin/members/{memberId}/unsuspend` `unsuspend` | excluded: admin web only; Android gains no admin client, role or screen |
| `POST /api/v1/admin/privacy/purge` `purge` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/privacy/purge-logs` `getLogs` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/privacy/purge-preview` `preview` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/reports` `getReports` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/reports/{reportId}` `getReport` | excluded: admin web only; Android gains no admin client, role or screen |
| `POST /api/v1/admin/reports/{reportId}/resolve` `resolve` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/spaces` `getSpaces` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/spaces/{spaceId}` `getSpace_1` | excluded: admin web only; Android gains no admin client, role or screen |
| `POST /api/v1/admin/spaces/{spaceId}/reviews` `review` | excluded: admin web only; Android gains no admin client, role or screen |
| `PUT /api/v1/admin/spaces/{spaceId}/theme` `correctTheme` | excluded: admin web only; Android gains no admin client, role or screen |
| `GET /api/v1/admin/statistics/monthly` `getMonthlyStatistics` | excluded: admin web only; Android gains no admin client, role or screen |

## Author-side security and code review (Argon unavailable)

The user reported that Argon's session limit was reached and told this writer to do the security test, code review, fixes, commit, push and PR. Two read-only Claude subagents reviewed the diff with fresh context, and I checked each finding against the code. They share the author's model family, so **this does not meet the policy's independent Codex and Argon gates**. Both stay open unless the user waives them.

No attack or mutation was sent to production. "Security test" here means static review, local regression tests, a request-count run with replay protection off, and release APK inspection.

### Fixed, each with a regression test written first unless noted

| Severity | Issue | Fix |
| --- | --- | --- |
| Medium | A withdrawal the server committed could leave the app signed in for up to 30 minutes: reply lost, Back during the call, or restart after a failed delete. Retries got 404 `MEMBER_NOT_FOUND` and showed "try again" | `MEMBER_NOT_FOUND` on the member's own withdraw and startup check ends the session. The withdraw call survives the screen leaving |
| Medium | The withdrawal confirmation never showed in release, because the host swaps to login as soon as the session ends | New `SessionSnapshot.withdrawn` and a login banner. Banner display itself has no UI test |
| Medium | `SubmittingOverlay` did not block touches or Back, so a second action could start and be silently dropped | Overlay consumes touches and Back. **No UI test; not run on a device** |
| Medium | FAQ, my reports and blocked users showed a false "none" in release | They now refuse and show "could not load" |
| Low | Upload read the identity after the file lookup, so a login during a slow lookup could send under the new account | Identity captured first |
| Low | A conversation moved between page reads could crash the list on a duplicate key | `distinctBy` on chat and notices |
| Low | Blank notices screen when empty; report double tap; new password silently cut at 64 characters; `Conversation.toString` printed names and messages | Fixed. The notice message and password field have no UI test |
| Tests | Multipart substring check could match the boundary; a fixed sleep could miss a crash on a callback thread | Per-part assertions; waits for dispatcher threads to end |

### Reviewed with no finding

Token on redirects (non-GET never follows; GET strips Authorization on host, port or scheme change), token and password logging, session isolation and lock order, mutation replay, URI handling (picker only, content scheme only, no deep links, no FileProvider), signed URLs, release manifest (only the launcher exported, `allowBackup=false`), and secrets in the diff. A script compared 45 DTOs and all 46 assigned operations with the 13:32 spec and found no mismatch.

### Known and not fixed

- **COM-07 report and COM-04 photo screens have no entry in release.** They are wired to the server, but nothing in `app/src/main` or a feature main source opens them. Their issues below are not live until a host adds an entry.
- Reports and photos show permanent refusals (`DUPLICATE_REPORT`, a HEIC pick, `ACTIVITY_PHOTO_NOT_ALLOWED`) as a retryable connection failure.
- COM-04 never reads photos already on the server, so it shows 0/10 after a save and can hit the server's limit.
- Notification settings show defaults as if saved, and any toggle fails.
- The first mutation after the access token expires fails once with a generic message. A manual retry after a lost reply can duplicate a mutation; the spec has no idempotency key.
- Pre-existing, inferred from source and not run: `key(identity.scope)` may keep an old identity's ViewModels in memory until the Activity ends.
- `ReportEntryTest` only compares constants to literals. It is preserved WIP and I left it unchanged.

### Final check

`zsh .cache/tmp/g.sh testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`: exit 0, **453 tests, 0 failures, 1 skipped**, lint 0 errors and 14 warnings. Release dex: no fake, fixture, preview or logging-interceptor classes. Live `/v3/api-docs` still `bb877fbf...`. The figures in "What I checked myself" below are from before these fixes.

## Opus re-verification and live drift (read first)

### Live drift: `POST /api/v1/reports`

The 13:32 KST re-fetch of `/v3/api-docs` returned HTTP 200 with sha256 `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715`, not the frozen `6cfbae5a...`. It still matched at 11:40, so the server changed in between. The copy is `live-openapi-recheck-1332.json`; the frozen evidence is untouched.

- Still 78 operations and now 125 schemas. Only one operation changed: `POST /api/v1/reports` moved from required `application/json` to `multipart/form-data`, with optional evidence `photos` (max 5, JPG/PNG/WEBP, 10 MB).
- New schema `ReportPhotoResponse`, and `ReportResponse.photos`. `AdminReportResponse` also changed, which is admin-only and stays excluded.
- **The JSON client delivered at 11:40 no longer matches this operation.** It is now multipart, written test-first. COM-07 has no photo picker and sends none; the client accepts photos for later.
- **Not verified:** the local backend checkout (`e2d387c`, 2026-11-03) still has `@RequestBody`, so it predates this change. Field binding follows the live spec's description only, and no production POST was sent. Whether JSON is still accepted is unknown.
- `operations.json` and the frozen snapshot now differ from production on this one operation. The coordinator should decide whether to re-freeze.

### Actual auth flow (no change in this task; `git diff feature-auth` is empty)

Release: role choice (COM-00, a UI preference only) -> `Routes.EMAIL` -> `EmailLoginRoute` -> `ServerSession.login(email, password)`. This was already on the branch (commit `dc5ef91`) and code comments cite the decision of 2026-10-28 to use email + password and defer OTP. That decision is the user's, recorded in project memory, not in a reviewed policy document, so please confirm it if a document is required.

`PhoneLoginRoute` and `PasswordRecovery` have no caller in any host, so they are unreachable. Phone OTP returns `AuthResult.Unavailable`. `PasswordRecoveryViewModel` generates a random demo code, which is harmless only while it stays unreachable. Nothing maps a phone number or ID to email.

### UI/API mismatches needing a decision

- **Withdrawal copy states a rule the server does not have.** `WITHDRAW_ROW_SUBTITLE` and `WITHDRAW_CONFIRM_MESSAGE` say confirmed reservations block withdrawal, but `MemberService.withdraw` (backend `e2d387c`) only checks the password. The screen also says "신청 접수" while the server deletes personal data immediately. On an irreversible action this can mislead. I left the copy because `withdrawalCopyMakesNoRetentionPromise` asserts "the real rule stays": changing it needs a product decision, not a weakened test.
- SET-01 edits nickname and intro, and the server has name and phone. SET-02 needs OTP, and no endpoint exists. Both stay `PendingBackendException`.
- FAQ, inquiry, my reports, blocking and notification settings have no endpoint and stay pending. Their lists read as empty in release, which looks like "nothing yet", not "unavailable".
- Chat reports have no server target type, so the form cannot submit.
- After a password change the server revokes every refresh token. This device keeps working until the 30-minute access token ends, then shows the session as expired.

### What I checked myself

- `testDebugUnitTest --rerun-tasks` before my edits: 439 tests, 0 failures, 1 skipped.
- Final `zsh .cache/tmp/g.sh testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`: exit 0, **442 tests, 0 failures, 1 skipped** (app 34, core-data 173, core-ui 2, feature-auth 36, feature-common 57, feature-provider 140). Lint: 0 errors, 14 warnings.
- **Replay protection, run with it switched off:** with `oneAttempt = client`, 3 of 19 `MobileContractsTest` tests failed (dropped connection, 503 Retry-After: 0, redirects/408). Source was restored and its hash confirmed. Request counts: a 401 mutation sends one PATCH and then only token renewal; a 401 read replays once.
- Read Codex's session, withdrawal, paging and upload changes. One defect found and fixed: `RemotePhotoRecordRepository.upload` ran resolver queries on the main thread, now on `Dispatchers.IO`. No test pins the dispatcher.
- Two known withdrawal edges remain. If another identity takes over during a successful withdrawal, the old account is gone but the screen shows "처리 결과를 받지 못했어요". If credential deletion fails, the login screen can say the session expired. Neither touches the newer account. This is author-side review and does not replace the independent gates.
- **Not rerun by me:** the release DEX inspection, and seven of Codex's eight live GETs (I re-fetched only api-docs and ping).
- **Unrun:** every production mutation, any device or UI run, real content URI and Keystore paths, and a build combined with provider.

## Results (Codex run, 11:40, before the drift)


The inherited implementation was completed in the assigned common worktree. No provider/user source, external repository, Notion/Figma/Google Docs, device, Git commit/push/PR/merge or production mutation was changed/executed. Older narrative statements that no server session exists are historical; current source already contained ServerSession and encrypted storage before this task.

### Implementation and corrections

- Six reusable remote client files cover spaces/favorites, applications/activity photos/offers, reviews, conversations/messages/read state, community/comments and reports. Existing auth/member/options/ping adapters cover the remaining assigned operations. Full inventory: 46 common, 18 provider-owned, 14 admin-web excluded; no missing common method/path annotation. This static inventory does not replace HTTP assertions.
- Release DI now binds remote account, chat, supported notices/reports and activity-photo repositories. Profile refresh shows the server name/email and masked phone; password changes map server field errors; withdrawal now asks for the current password. Notices fetch their body only when opened. Report UI submits server codes and refuses unsupported chat targets. Before/after photo batches upload once per phase; successful phases are removed before a manual retry.
- Corrected two inherited failing tests: Kotlin’s `List<? extends Facility>` query signature was rejected by Retrofit before a request, fixed with `@JvmSuppressWildcards`; the dropped-connection retry control was consuming the mutation’s queued fallback, fixed using isolated read servers and a completed 503 control. Both failures were observed before the fix.
- Completed chat/notice page traversal instead of silently retaining the first 100 rows. Inconsistent page numbers, page limit and failed later pages fail visibly. Profile results are checked against their origin before publication.
- Account mutation and photo upload actions reject duplicate in-flight calls. Photo picks cannot change during upload, duplicate URIs are deduplicated, and an empty batch cannot claim save success. Passwords remain only in remember/in-flight memory, never SavedState/Bundle.
- Uploads stream content URIs, validate MIME/known size, bound unknown-length streams, close streams on failure/cancellation, refuse non-content URI schemes and mark bodies one-shot. Synthetic part filenames avoid exposing original file names. Timeout settings are provisional, not live upload benchmarks.
- Server member/profile DTO stringification now redacts personal text. A successful withdrawal no longer retains an authenticated in-memory role when credential deletion/read fails; stale withdrawal cannot clear a newer account. Existing user logout failure behavior is preserved.

### Actual checks

1. Initial command `zsh .cache/tmp/g.sh :core-data:testDebugUnitTest :feature-common:testDebugUnitTest :feature-auth:testDebugUnitTest :app:compileDebugKotlin`: exit 1, core-data 165 cases with the two inherited failures above. Log `.cache/tmp/common-takeover-initial.log`; not reported as success.
2. Focused HTTP correction command `zsh .cache/tmp/g.sh :core-data:testDebugUnitTest --tests '*MobileContractsTest'`: exit 0, BUILD SUCCESSFUL. Log `.cache/tmp/common-takeover-contracts.log`.
3. First all-module validation after page/duplicate guards: `zsh .cache/tmp/g.sh testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`: exit 0, BUILD SUCCESSFUL in 49s, 527 tasks (338 executed). Log `.cache/tmp/common-takeover-validation.log`.
4. Final same all-module command after withdrawal/privacy/upload changes: exit 0, BUILD SUCCESSFUL in 35s, 527 tasks (127 executed, 400 up-to-date). Log `.cache/tmp/common-takeover-final.log`. XML totals 439 cases, 0 failures, 0 errors, 1 skipped: app34, core-data170, core-ui2, feature-auth36, feature-common57, feature-provider140. Counts include incremental results. The source belongs to common’s version of feature-provider, not the successor’s unmerged work.
5. Final options coverage recheck: `zsh .cache/tmp/g.sh :core-data:testDebugUnitTest` (exit 0, BUILD SUCCESSFUL in 10s; see verification.json). Strengthened all twenty groups with distinct nonempty code/label values and explicit legacy seven-group empty-default checks. No implementation source changed after the final all-module command.
6. Debug lint: 0 errors/fatal, 14 warnings. Debug and unsigned release APK assembly and release Hilt compilation passed. Release DEX markers show ServerSession and all four Remote repositories present; checked fake/fixture repositories and ProviderPreviewActivity absent (string inspection, not runtime acceptance). `git diff --check` passed. Exact artifact/source hashes and protected-file checks are recorded in `verification.json` and `source-hashes.json`.

Contract tests use local MockWebServer and synthetic values only. They assert method/path/query/header/body, JSON/multipart shape, success/201/data-less envelopes, unknown response codes and precise raw decimals, missing/invalid responses, 400 fields, 401/403/409/5xx, optional auth omission, paging and replay/cancellation behavior. Repository/UI tests cover identity isolation, password/withdrawal errors, partial upload retry and duplicate-call guards. JVM tests do not instantiate Android Keystore, URI providers or Compose navigation.

### Live read-only checks and source differences

`live-checks.json` records eight low-volume unauthenticated GETs. `/v3/api-docs` returned HTTP200 with the exact frozen SHA256 `6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b`: 78 operations, 124 schemas, no detected drift. Public ping, options, spaces(size1), recommendations(limit1), map bounds and NOTICE list(size1) returned HTTP200/success=true. Spaces/recommendations/notices were empty: this checks public connectivity/envelopes, not populated record rendering or Android network execution. Detail routes with view-count side effects were not called. No bearer token or account data was sent.

REST Docs `/docs/openapi3.yaml` returned HTTP200 but still contains only ping, operationId `system-ping`, OpenAPI3.0.1 and stricter success/data required annotations; live springdoc is OpenAPI3.1.0 with `ping` and 78 operations and sparse response-required annotations. Do not infer that 77 missing REST Docs operations were exercised by backend tests. Both supplementary and rechecked specs are saved separately; the frozen source was not overwritten.

The activity `phase`/provider `proofType` description says multipart text while the live parameter list specifies query; the client follows the actual query declaration and the read-only backend controller’s @RequestParam. Signed proof/activity-photo links expire after ten minutes; DTOs do not log them. Date-only values stay YYYY-MM-DD, raw timestamps are preserved, money is KRW integers, area/rating numeric precision is retained as text; no client conversion changes the source meaning.

### Explicit remaining limits

- Independent NON-AUTHOR Codex review and Argon security review of this exact source set are required and pending. This author’s inspection is not independent acceptance. No successor model or security reviewer was launched.
- Actual authenticated login/signup/refresh/logout/withdrawal, password changes, reports, conversation mutations, uploads and provider decisions remain LIVE UNRUN. No production account/data plan was supplied; no test credentials were guessed. Signed release install/device flow, real Keystore/file-provider grants, device cancellation and performance remain unrun.
- GET/PATCH member contracts offer `name`/`phone`; existing profile UI edits nickname/intro and phone UI requires an absent OTP API. Those writes remain explicit PendingBackendException, not misleading field remaps. OTP login/recovery, FAQ, inquiry, blocking, notification settings and my-reports have no matching operation in this snapshot and remain unsupported. Common displays server name in the existing nickname slot for viewing only, never writes it back as a fabricated nickname.
- Existing email-auth MVP is preserved; see "Actual auth flow" above. No new phone/ID-to-email rewrite was done in this task.
- User applications/search/map/detail/favorites/reviews/community/chat-room UI remains Kim Yeji-owned. Clients are ready for that integration; no user screen was edited. Provider’s later expanded endpoints and coordinate form remain in its own worktree, and a combined integration test has not been run.
- Chat/notice lists currently fetch up to 50 pages of 100; reaching that cap is an error rather than silent omission. There are no new paging controls or unread polling/chat-room screen. Notice detail GET increases server view count by contract and is intentionally not prefetched.
- Failed credential deletion after confirmed withdrawal closes memory for the current process; encrypted disk bytes may remain and the next run follows the existing restore/verification policy. The file is not claimed erased. This edge and all auth/file/network changes need the independent security gate.
- A transport failure can leave a mutation’s server result unknown; there is no automatic mutation replay. User-requested manual retry can still encounter a server-side duplicate or an already accepted upload; no idempotency key absent from the spec was invented.

### Evidence and ownership

The initial takeover checkpoint is `docs/orchestration/checkpoints/common-swagger-takeover-2026-11-05.md`; it preserves all inherited WIP hashes, including ReportEntry/CommonPreview/CommonNavigation/build WIP. `source-hashes.json` lists changed source/tests/build files and whether inherited hashes changed; `verification.json` lists exact commands, results, artifacts and live checks. All generated evidence is inside common. The lease is held by the Opus terminal until the coordinator starts independent review of the current `source-hashes.json`.

