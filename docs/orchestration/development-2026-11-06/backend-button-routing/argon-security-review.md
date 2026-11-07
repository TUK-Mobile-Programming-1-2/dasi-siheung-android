# Independent Argon Security Review — MyReports Server Connection (`common`)

- **Review Task / Dispatch**: `task_aa9beb696ba3` / `ctx_cc906fd8c5a7`
- **Reviewed Implementation Task / Dispatch**: `task_5ac0374b4b4e` / `ctx_a6f8bf5ea06e`
- **Assigned Worktree**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (branch `common`)
- **Base Commit (`HEAD`)**: `1276156f7e2fd5ba7b3770bc7c54b160050bd636`
- **Backend Reference Contract**: `TUK-Mobile-Programming-1-2/dasi-siheung-backend` PR #50, merge commit `05670bc2ae525ce311cef240489183f813bdb6c3` (`GET /api/v1/members/me/reports`)
- **Source Author**: Claude (`term_6a3dfa29-204c-45c0-abd6-07736995de95`)
- **Security Reviewer**: Antigravity (`term_76ec4eff-c5f6-4e54-9331-d631853d4deb`) — **Independent reviewer (did NOT author or edit any source/test files in this task; independent from both Claude `term_6a3dfa29` and the `test` GPT/Codex coordinator)**
- **Observed Model & Capacity**: **Gemini 4 Argon (High)** (`gemini-4-argon-high`, effort `1.00` / High), running in the existing `common` Argon session with active capacity. No silent model substitution, no account/key rotation, no quota bypass, and no new agent/session or reviving of stale pre-restart handles occurred.
- **Skill Applied**: `.agents/skills/ecc-security-review/SKILL.md` (adapted for Android / Kotlin / Jetpack Compose / Retrofit / Coroutines).
- **Verdict**: **APPROVE (Static Code & Local Test Scope for the Exact 8-File Revision)** — **0 blocking / high / medium security findings**. *(Note: Live server deployment, real authenticated account calls, and device/Keystore runtime checks remain **UNRUN** and are not claimed as passed.)*

---

## 1. Exact Revision & SHA-256 Hash Verification

Before and after conducting this review, `git rev-parse HEAD` (`1276156f7e2fd5ba7b3770bc7c54b160050bd636`), `git status --short`, and the SHA-256 digests of all 8 modified/untracked source and test files in `/Users/woojin/orca/workspaces/dasi-siheung-android/common` were independently computed and verified against `docs/orchestration/development-2026-11-06/backend-button-routing/common-implementation.md` and the read-only coordinator receipt:

| File | Status | Verified SHA-256 | Match |
| --- | --- | --- | --- |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt` | `M` | `92ca145e65cc2b66fb5bcab16c3b1adc541418af166ae6fc1108443d44a31637` | Exact |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositories.kt` | `M` | `0b24915f29ea184045c90d2c9a8797ace5bfea9c7517a0320c4be3f8143d9ffb` | Exact |
| `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReports.kt` | `M` | `b4b57c00278eef20cffe4b8de75964f5af7c852ad185d4405855385d26e51824` | Exact |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositoriesTest.kt` | `M` | `46600b52bbdd364bf812efac0d82c8b477f7e7a85f17b0801f351401e1fd020c` | Exact |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteMyReportsTest.kt` | `??` | `e5819f3786d01986fef841ae6b2474e37c0e8e5fda73680d8b7d390689543bb1` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `M` | `b755e3def75bb77b3d89827b0b1bd511effabd97394711d54e7519c0667c2715` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt` | `M` | `59cbc6267acee5f1f5b755ae4d47db4efb609979a23ef1144a68ad28ee3a1095` | Exact |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/MyReportsViewModelTest.kt` | `??` | `c9cf2ce100d027587ced4c215092f6edd2b8d722c76181e898bda87b3aa14b58` | Exact |

No user-owned files (Kim Yeji's user features, QA3 chat, QA4 cache), `SettingsScreen.kt`, chat repositories, or `feature-provider` files were touched.

---

## 2. Security Audit by Focus Area

### 2.1 Authentication, Current-Identity Token Isolation & Cross-Account Leakage Prevention
- **Up-Front Identity Capture & Unauthenticated Guard**:
  - `RemoteSupportRepository.myReports()` (`RemoteCommonRepositories.kt:250-255`) captures `val origin = calls.identity()` before any suspension.
  - `AuthorizedCalls.identity()` (`RemoteCommonRepositories.kt:58`) checks `if (it.role == null) throw StaleSessionException()`. When no user is signed in, the call fails closed immediately without issuing any HTTP request (verified by `RemoteMyReportsTest.signedOutNeverSendsARequest`, lines 137–142).
- **Per-Page Origin Binding & Read-Only Token Refresh**:
  - Each page request runs through `calls.read(origin) { auth -> reports.mine(auth, query) }` (`RemoteCommonRepositories.kt:252`).
  - `ServerSession.read` (`ServerSession.kt:162-165`) delegates to `SessionRepository.readWithRefresh({ state.value == origin }, call)` (`Session.kt:72-123`).
  - Under `SessionRepository.mutex`, the stored `SessionTokens` are read **only** if `state.value == origin`.
  - If the server responds `401`, `readWithRefresh` refreshes the token under `refreshMutex` (verifying `generation == snapshot.first` and `tokens.answersFor(current)` so a refresh can never switch `memberId` or `role`), and replays the read-only `GET /api/v1/members/me/reports` at most once.
  - If refresh fails with `401`, `403`, or `ApiResult.Kind.PROTOCOL`, `SessionRepository` clears the stored credentials (`store.replace(null)`), publishing `SessionSnapshot(role = null, scope = current.scope + 1, expired = true)` and tearing down the signed-in UI graph.
- **No Client-Injected Identity or Mutation Misuse**:
  - `RemoteReportsApi.mine` (`RemoteReports.kt:66-69`) is a pure `@GET("api/v1/members/me/reports")` endpoint. No member ID is passed in path/query parameters, and the `Authorization` header comes exclusively from `SessionRepository`.
  - Pinned backend commit `05670bc2ae525ce311cef240489183f813bdb6c3` (`ReportController.java:51-56`, `ReportService.java:77-85`, `ReportRepository.java:46-54`) confirms the server resolves `loginMember.id()` from the verified JWT and queries `where r.reporter.id = :reporterId`.
- **Late-Response & In-Flight Account Switch / Logout Rejection**:
  - If the user signs out, withdraws, or switches accounts while any page request is in flight, `SessionSnapshot.scope` increments (`ServerSession.kt:85-91`).
  - Both `ServerSession.read` (`if (state.value == origin) result else staleIdentity`, `ServerSession.kt:164`) and `RemoteSupportRepository.myReports()` (`if (calls.snapshot.value != origin) throw StaleSessionException()`, `RemoteCommonRepositories.kt:253`) reject the response so a previous account's reports are never returned after an identity change (verified by `RemoteMyReportsTest.reportsOfAnIdentityThatLeftWhileLoadingAreDiscarded`, lines 144–154).
  - At the UI host layer, `MainActivity.kt:114` wraps `SignedInHost` in `key(identity.scope)`, destroying the navigation graph and `MyReportsViewModel` immediately upon sign-out or account switch.

### 2.2 Bounded Pagination, Page Integrity, Deduplication & Error vs. Empty Separation
- **Pagination Cap & Page Number Verification**:
  - `completeList` (`RemoteCommonRepositories.kt:61-70`) bounds pagination to `maxPages = 50` (`PageQuery(page, 100)`, at most 5,000 items). If `hasNext` remains `true` after 50 pages, it throws `RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))` rather than looping infinitely or silently truncating.
  - On every page, `if (result.page != page) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))` rejects mismatched page numbers (verified by `RemoteMyReportsTest.aPageNumberThatDoesNotMatchTheRequestIsRefusedAndNeverLoopsForever`, lines 112–117).
- **All-or-Nothing Multi-Page Integrity**:
  - If page 0 succeeds with `hasNext = true` and page 1+ fails (`4xx`/`5xx`/network/protocol), `dataOrThrow()` throws `RemoteCallException` and aborts the entire `myReports()` call (verified by `RemoteMyReportsTest.aFailedLaterPageFailsTheWholeListInsteadOfShowingAPartialOne`, lines 106–110). A partial report history is never presented as complete.
- **Offset Shift Deduplication**:
  - `rows.distinctBy { it.id }` (`RemoteCommonRepositories.kt:254`) preserves the server's `createdAt DESC, id DESC` ordering while removing duplicate rows if a newly created report shifts offset boundaries between page reads (verified by `RemoteMyReportsTest.readsEveryPageAndDropsADuplicateRowCausedByANewReport`, lines 96–104).
- **Strict Separation of Real Empty vs. Failure**:
  - A valid `200 OK` empty page maps to `LoadState.Loaded(emptyList())`, displaying `"신고한 내역이 없어요."` (`SupportScreens.kt:379`).
  - Any `400`/`401` (after refresh failure)/`403`/`404`/`500` or network/protocol failure throws `RemoteCallException` and transitions `MyReportsViewModel.state` to `LoadState.Failed`, displaying `"불러오지 못했어요. 잠시 뒤 다시 시도해 주세요."` with the `"다시 시도"` button (`SupportScreens.kt:85-88`, `370`).

### 2.3 Forward Compatibility, Unknown Enum Values, Deleted Targets & Response Privacy
- **Schema Resilience**:
  - `backendRetrofit` configures `Json { ignoreUnknownKeys = true }` (`RemoteAccounts.kt:53`), so future fields added by the backend will not fail deserialization.
  - `MyReportResponse` (`RemoteReports.kt:52-58`) types `targetType`, `reason`, and `status` as nullable `String?` rather than strict `@Serializable` enums, preventing a single unrecognized enum constant from breaking the entire page decode.
- **Conservative Mapping (`MyReportResponse.toMyReport()`, `RemoteCommonRepositories.kt:258-271`)**:
  - Deleted target (`targetSummary == null`) maps to `"$kind · 삭제된 대상"`.
  - Unrecognized `targetType` maps to `"대상"`.
  - Unrecognized `reason` maps `reasonLabel` to `null` (omitted cleanly via `listOfNotNull(reasonLabel, statusText).joinToString(" · ")`).
  - `status` maps `"PENDING"` -> `ReportStatus.REVIEWING` (`"검토 중"`), `"RESOLVED"` -> `ReportStatus.DONE` (`"처리 완료"`), `"DISMISSED"` -> `ReportStatus.DISMISSED` (`"기각"`), and any other/null value -> `ReportStatus.UNKNOWN` (`label = ""`) with `statusText = null`.
  - `MyReportsContent` (`SupportScreens.kt:390`) guards badge rendering with `if (r.status.label.isNotEmpty()) DsBadge(r.status.label)`, so `ReportStatus.UNKNOWN` renders no badge rather than a misleading or blank pill.
  - No administrator memo (`adminNote`), enforcement action (`action`), or signed evidence photo URL (`photos`) is sent by the server or fabricated by the client.

### 2.4 PII & Sensitive Free-Text Protection (Logs, `toString`, Storage, SavedState)
- **Redacted `toString()` Overrides**:
  - `MyReportResponse.toString()` (`RemoteReports.kt:57`) outputs `"MyReportResponse(id=$id, status=$status, photoCount=$photoCount)"`, omitting `targetSummary` (which can be a reported member's name or comment text), `detail` (reporter's free-text description), `reason`, and `targetId`.
  - `MyReport.toString()` (`CommonModels.kt:71-73`) outputs `"MyReport(id=$id, status=$status)"`, omitting `title` and `result`.
  - `RemoteCallException` (`RemoteCommonRepositories.kt:49`) logs only `failure.kind` and `failure.status`, never raw HTTP bodies or server error strings.
- **No Unnecessary Retention or Persistence**:
  - `MyReportResponse.detail` is not copied into the UI model `MyReport` at all.
  - `MyReportsViewModel` keeps `LoadState<List<MyReport>>` only in memory (`MutableStateFlow`), never writing report items to disk, preferences, or `SavedStateHandle`.

### 2.5 Test Delta & Coverage Integrity
- In `RemoteCommonRepositoriesTest.kt:184`, removing `assertThrows(PendingBackendException::class.java) { runBlocking { support.myReports() } }` is directly required because `myReports()` is no longer a stubbed `PendingBackendException` method; all other pending assertions (`updateProfile`, `requestPhoneCode`, `changePhone`, `faqs`, `blockedUsers`, `sendInquiry`, `unblock`) remain intact.
- The removed 1-line stub assertion is replaced by **12 MockWebServer integration tests** in `RemoteMyReportsTest.kt` and **5 ViewModel/model unit tests** in `MyReportsViewModelTest.kt`, thoroughly testing auth headers, query parameters, status/null/unknown mapping, multi-page deduplication, back-page failure, page mismatch, 401 refresh replay, HTTP error codes, sign-out before/during load, retry recovery, coroutine cancellation, and `toString()` PII redaction.

---

## 3. Findings (Prioritized) & Separation of Introduced vs. Inherited Context

### 3.1 Blocking / High / Medium Findings
- **None (0 findings).**

### 3.2 Low / Informational Observations (Non-Blocking)

#### [INFO-1] `RemoteReports.mine` shares the `uploadHttp` timeout profile (`60s` read / `120s` call) via `RemoteReportsApi`
- **Classification**: Introduced minor characteristic (Non-blocking / Informational)
- **File / Line**: `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReports.kt:61-75, 94-100` and `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:63-74`
- **Trigger**: `mobileRemote()` constructs `RemoteReports(uploads.create())` where `uploads = backendRetrofit(baseUrl, uploadHttp)`. Because `mine()` (`GET /api/v1/members/me/reports`) is declared on `RemoteReportsApi` alongside multipart `report()` (`POST /api/v1/reports`), `mine()` inherits `uploadHttp`'s timeouts (`readTimeout = 60s`, `callTimeout = 120s`) instead of `http`'s (`readTimeout = 10s`, `callTimeout = 15s`).
- **Consequence**: On a silently stalled connection, a single `mine()` request can wait up to 60s (120s total call timeout) before failing with a timeout error, whereas other JSON `GET` endpoints fail after 10–15s. However, the call is still strictly bounded, and leaving `MyReportsScreen` cancels `viewModelScope` immediately.
- **Optional Future Refinement (Not required for acceptance)**: If shorter read timeouts are desired for `GET /api/v1/members/me/reports`, `RemoteReports` can take two Retrofit interfaces (or `retrofit.create()` for read calls and `uploads.create()` for multipart `POST`), just as `RemoteApplications` (`RemoteReports.kt:98`) splits `retrofit.create()` and `uploads.create()`.

#### [INFO-2] Inherited Context (Outside This Delta — Recorded for Completeness Only)
- **`CoroutineScope.loadInto` (`CommonViewModels.kt:55-70`)**: Inherited helper shared across `ChatListViewModel`, `NoticesViewModel`, `FaqViewModel`, `MyReportsViewModel`, and `BlockedUsersViewModel`. In `MyReportsScreen`, the `"다시 시도"` button is only rendered during `LoadState.Failed`, and `reload()` synchronously resets `_state.value = LoadState.Pending` on the main thread before launching, preventing normal overlapping retries.
- **Withdrawal `409 WITHDRAWAL_BLOCKED_BY_APPLICATION` (`RemoteCommonRepositories.kt:135-139`)**: Pinned backend PR #50 also added `WITHDRAWAL_BLOCKED_BY_APPLICATION` on `POST /api/v1/members/me/withdraw`, which `RemoteAccountRepository.withdraw` currently maps to `WithdrawResult.Unavailable`. As documented in `common-implementation.md`, withdrawal error-code mapping is outside the `MyReports` task scope.

---

## 4. Evidence Inspected vs. Unrun Checks

### 4.1 Verified Evidence (Read-Only Inspection)
- **Git & File Integrity**: `HEAD` `1276156f7e2fd5ba7b3770bc7c54b160050bd636` on branch `common`; all 8 file SHA-256 hashes verified before and after review with zero source drift.
- **Current Unit Test XML Reports (`.cache/build/<module>/test-results/testDebugUnitTest/TEST-*.xml`)**:
  - `app`: 40 tests, 0 failures, 0 errors, 0 skipped
  - `core-data`: 224 tests, 0 failures, 0 errors, 1 skipped (including 12 passed in `TEST-com.dasisiheung.android.core.data.common.RemoteMyReportsTest.xml`)
  - `core-ui`: 2 tests, 0 failures, 0 errors, 0 skipped
  - `feature-auth`: 36 tests, 0 failures, 0 errors, 0 skipped
  - `feature-common`: 64 tests, 0 failures, 0 errors, 0 skipped (including 5 passed in `TEST-com.dasisiheung.android.feature.common.MyReportsViewModelTest.xml`)
  - `feature-provider`: 205 tests, 0 failures, 0 errors, 0 skipped
  - **Total**: **571 test cases (570 executed/passed, 1 opt-in skipped, 0 failures, 0 errors)**. *(Older Nov 5 `<module>/build` XML artifacts were excluded.)*
- **Current Android Lint XML Report (`.cache/build/app/reports/lint-results-debug.xml`)**:
  - **0 errors**, **14 warnings**.
- **Pinned Backend Source (`05670bc2ae525ce311cef240489183f813bdb6c3`)**:
  - Read-only verification of `ReportController.java`, `MyReportResponse.java`, `ReportRepository.java`, `ReportService.java`, `ReportTargetResolver.java`, `ReportControllerTest.java`, and `ReportIntegrationTest.java`.

### 4.2 Unrun Checks (Explicitly Not Claimed as Passed)
- **Live Backend / Swagger (`/v3/api-docs`) Verification**: **UNRUN** (live `/v3/api-docs` previously timed out; contract was verified against merged backend commit `05670bc2ae525ce311cef240489183f813bdb6c3` and local MockWebServer, not live server traffic).
- **Real Authenticated Account / End-to-End Server Calls**: **UNRUN** (no live accounts, credentials, or server mutations were used).
- **Physical Device / Emulator UI & Android Keystore Runtime**: **UNRUN** (no ADB/device interaction was performed).
- **Full Release APK Signing / Publication**: **UNRUN**.
