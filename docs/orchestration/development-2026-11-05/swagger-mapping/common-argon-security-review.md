# Independent Argon Security Review — Common Swagger Mapping (2026-11-05)

- **Reviewer Terminal**: `term_429a362d-65e4-4753-a24f-82dd1b4a0b73`
- **Coordinator Terminal**: `term_a8b8042f-2ca8-42f4-a42d-1483566c3cea`
- **Task / Dispatch ID**: `task_96b1fab095b1` / `ctx_b437ac82f436`
- **Model & Effort**: Gemini 4 Argon (`gemini-4-argon-high`, High effort; active session capacity verified)
- **Reviewed Worktree**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (READ-ONLY)
- **Base Commit (`HEAD`)**: `df59f231c43a62dadf6162a6c1ceb03cd3ec5087` + 38-file uncommitted WIP manifest (`source-hashes.json`)
- **Frozen OpenAPI Baseline**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/docs/orchestration/development-2026-11-05/swagger-mapping/live-openapi.json` (`sha256: 6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b`, 78 operations, 124 schemas)
- **Static Security Verdict**: **APPROVED FOR STATIC COMMON SWAGGER MAPPING SCOPE** (`0` P0, `0` P1, `0` P2, `0` P3 defects)

---

## 1. Reviewer Independence & Scope Boundary Attestation

1. **Non-Author Independence**: Confirmed. This reviewer (`term_429a362d-65e4-4753-a24f-82dd1b4a0b73`, Gemini 4 Argon High) did not author any file in the reviewed `common` worktree changeset. The changeset was authored in `/Users/woojin/orca/workspaces/dasi-siheung-android/common` by the prior Claude writer (`term_7f136fff-9ba8-4132-9290-ff86c9e46715`, fenced after quota stop) and completed by the user-authorized one-time Codex takeover writer (`term_e9c3934a-e416-41ba-8aa9-c32d0da76e6a`, `task_8b1f7f59b3ad` / `ctx_022d59200ba3`).
2. **Worktree & Repository Boundaries**: All inspection of `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, sibling reference repositories, and `.references/backend/` was strictly read-only. No build, test, Git mutation, or file modification was executed in `common` or any other external worktree. This report in the `test` worktree (`docs/orchestration/development-2026-11-05/swagger-mapping/common-argon-security-review.md`) is the sole file written.
3. **Verdict Scope Limitation**: This approval covers **static code, contract, and unit-test verification** of the 38-file `common` Swagger mapping changeset against the frozen OpenAPI specification. It does **not** claim live authenticated server mutation acceptance, physical device/emulator runtime acceptance, Android Keystore hardware-backed runtime execution, live `ContentResolver` URI-grant revocation on a device, or combined `common` + `provider` + `user` branch merge acceptance.

---

## 2. Manifest Hash, Inherited WIP & Protected Path Verification

### 2.1 Pre- and Post-Review Manifest Verification (`source-hashes.json`)
- **Manifest Path**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common/docs/orchestration/development-2026-11-05/swagger-mapping/source-hashes.json`
- **File Count**: `38` files (`28` modified tracked files vs `HEAD` `df59f231c43a62dadf6162a6c1ceb03cd3ec5087` + `10` untracked new source/test files).
- **Pre-Review Hash Check**: `38 / 38` SHA-256 hashes and byte lengths matched `source-hashes.json` (`0` mismatches).
- **Post-Review Hash Check**: Re-verified immediately after writing this report (`0` mismatches, zero drift during review).
- **Frozen Spec Hash Check**: `live-openapi.json` verified at `6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b` (`78` operations, `124` component schemas), matching `receipt.json` and `common/docs/orchestration/development-2026-11-05/swagger-mapping/verification.json`.

### 2.2 Inherited WIP & Protected Path Preservation
- **Inherited WIP (`quota-checkpoint.json`)**: Compared against the 33 source/test files captured at quota stop (`2026-11-05T11:28:58+09:00`):
  - `25` source/test files were preserved byte-for-byte from `quota-checkpoint.json`.
  - `8` source/test files (`RemoteAccounts.kt`, `RemoteCommonRepositories.kt`, `RemoteApplications.kt`, `RemoteSpaces.kt`, `RemoteCommonRepositoriesTest.kt`, `MobileContractsTest.kt`, `CommonViewModels.kt`, `CommonViewModelsTest.kt`) were extended in-place to complete contract hardening and unit tests.
  - `5` tracked files (`ServerSession.kt`, `Session.kt`, `CommonSession.kt`, `OptionsTest.kt`, `ServerSessionTest.kt`) and `1` untracked test file (`CommonSessionLogicTest.kt`) were added to complete withdrawal fail-closed handling and 20-group `Options` test coverage.
- **Protected Paths Untouched**: Comparing all tracked blobs in `HEAD` (`df59f231c43a62dadf6162a6c1ceb03cd3ec5087`) against disk confirmed that **zero** tracked files outside the 28 tracked manifest entries were modified. Specifically, `feature-provider/**`, `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt`, `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderApplications.kt`, and all user feature files remain untouched at `HEAD`.

---

## 3. Stored Build, Unit Test & Lint Evidence Verification

Inspection of stored Gradle logs (`.cache/tmp/common-takeover-validation.log`, `.cache/tmp/common-takeover-final.log`), JUnit XML reports (`.cache/build/*/test-results/testDebugUnitTest/*.xml`), and Android Lint XML (`.cache/build/app/reports/lint-results-debug.xml`) confirmed:

| Module | JUnit XML Suites | Total Cases | Executed | Skipped | Failures / Errors | Notes |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| `:app` | 3 | 34 | 34 | 0 | 0 | Includes `ProviderHostLogicTest`, `AuthHostLogicTest`, `FakeAuthRepositoryTest` |
| `:core-data` | 16 | 170 | 169 | 1 | 0 | 1 skipped opt-in live test (`SystemRepositoryTest.liveLocalBackend`); includes `ServerSessionTest`, `MobileContractsTest`, `RemoteCommonRepositoriesTest`, `OptionsTest`, `FixtureScopeTest`, `SessionSnapshotTest` |
| `:core-ui` | 1 | 2 | 2 | 0 | 0 | `ProviderNavItemTest` |
| `:feature-auth` | 5 | 36 | 36 | 0 | 0 | Auth ViewModels & input validation |
| `:feature-common` | 7 | 57 | 57 | 0 | 0 | Includes `CommonViewModelsTest`, `CommonSessionLogicTest`, `ReportEntryTest`, redaction & sizing tests |
| `:feature-provider` | 10 | 140 | 140 | 0 | 0 | Existing provider suite passes unchanged |
| **Total** | **42** | **439** | **438** | **1** | **0** | **Never counted as 439 executed (`438 executed, 1 skipped`)** |

- **Compile & Package Tasks**: `:app:assembleDebug`, `:app:assembleRelease`, and module compile/unit-test tasks succeeded in `.cache/tmp/common-takeover-final.log`.
- **Android Lint (`.cache/build/app/reports/lint-results-debug.xml`)**: `0` fatal/error issues, `14` warnings (gradle/sdk/resource baseline warnings; no security lint errors).
- **Recorded Public GET Smoke Evidence (`live-checks.json`)**: 6 unauthenticated GET endpoints (`/v3/api-docs`, `/api/v1/system/ping`, `/api/v1/options`, `/api/v1/spaces?page=0&size=1`, `/api/v1/spaces/recommendations?limit=1`, `/api/v1/community/posts?category=NOTICE&page=0&size=1`) recorded HTTP `200` at `2026-11-05T11:37:44+09:00` without repeating live traffic during this review. All authenticated and mutating endpoints remain **unrun** against the live server.

---

## 4. 78-Operation Partition & 46-Operation Common Security Audit

### 4.1 Full 78-Operation Partition (`operations.json` vs `live-openapi.json`)
- **Common Mobile Scope (`46` operations)**: All 46 operations are mapped with concrete Retrofit/client contracts in `core-data` and wired to existing `common` screens where UI surfaces exist, or explicitly documented as `core-data` contracts for Kim Yeji's user screens (`03`–`05`) / unbuilt sub-screens (e.g., conversation message thread, community board/comments).
- **Provider Scope (`18` operations)**: 17 `/api/v1/provider/**` operations plus `POST /api/v1/reviews/{reviewId}/reply` remain assigned to the `provider` worktree and were not modified or claimed in `common`.
- **Admin Web Scope (`14` operations)**: All 14 `/api/v1/admin/**` operations are inventoried as `outside-android-admin-web` and excluded from Android. `ServerSession` (`core-data/src/main/java/com/dasisiheung/android/core/data/ServerSession.kt:71-75`, `134-143`, `178-193`) refuses `ADMIN` or unknown roles on login, restore, and token refresh (`toAccountRole() == null`), revoking the refresh token via `POST /api/v1/auth/logout` and never establishing an Android session.

### 4.2 Detailed Security Audit by Risk Domain

#### A. Method, Path, Query, Header, Body, Response & Sparse OpenAPI Nullability
- **Evidence**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:15-24` (`GET /api/v1/system/ping`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/Options.kt:23-56` (`GET /api/v1/options`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteAccounts.kt:72-134` (`/api/v1/auth/*`, `/api/v1/members/me*`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteSpaces.kt:19-160` (`/api/v1/spaces*`, `/api/v1/members/me/favorites`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteApplications.kt:27-197` (`/api/v1/applications*`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReviews.kt:13-72` (`/api/v1/applications/{applicationId}/review`, `/api/v1/reviews/{reviewId}`, `/api/v1/spaces/{spaceId}/reviews`, `/api/v1/members/me/reviews`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteConversations.kt:13-96` (`/api/v1/spaces/{spaceId}/conversations`, `/api/v1/conversations*`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteCommunity.kt:13-120` (`/api/v1/community/**`)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReports.kt:12-45` (`POST /api/v1/reports`)
- **Analysis**:
  - Every HTTP method, path template, path parameter type (`Long` for `int64` IDs), query parameter name, request body field, and response envelope matches `live-openapi.json`.
  - Because the springdoc OpenAPI specification marks almost no response properties as `required`, response DTO properties across `RemoteSpaces.kt`, `RemoteApplications.kt`, `RemoteReviews.kt`, `RemoteConversations.kt`, `RemoteCommunity.kt`, and `RemoteReports.kt` are nullable or carry safe empty defaults (`emptyList()`), preventing `MissingFieldException` (`ApiResult.Kind.PROTOCOL`) when optional fields (`thumbnailUrl`, `statusReason`, `pendingOfferAmount`, `decidedAt`, `acceptedAt`, `reply`, `repliedAt`, `updatedAt`, `ratingAverage`, `favorited`, `lastMessagePreview`, `lastMessageAt`) are `null` or omitted.
  - All inbound enum-like fields (`region`, `status`, `buildingUse`, `commercialTheme`, `activityType`, `negotiationStatus`, `proposerSide`, `phase`, `uploaderSide`, `category`, `role`, `targetType`, `reason`) are decoded as `String?` so future server enum additions do not break deserialization, while outbound request DTOs use typed enums (`Region`, `ActivityType`, `UsePurpose`, `Facility`, `SpaceSort`, `ApplicationStatus`, `ActivityPhotoPhase`, `PostCategory`, `ReportTargetType`, `ReportReasonCode`) restricted to the spec's allowed values.
  - Optional `Authorization` headers on `GET /api/v1/spaces/{spaceId}` (`RemoteSpaces.kt:101-106`, `145-146`) and `GET /api/v1/community/posts/{postId}` (`RemoteCommunity.kt:58-62`, `109-110`) pass `null` when unauthenticated (`auth?.also(::checkBearer)`), which Retrofit omits cleanly rather than sending `"Authorization: null"`. All bearer tokens passed to `Remote*` wrappers are checked with `checkBearer` (`value.startsWith("Bearer ") && value.length > 7 && value.none { it == '\r' || it == '\n' || it.isISOControl() }`) to prevent header injection.

#### B. Decimal Precision & Date/Time Handling
- **Evidence**: `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt:70-86` (`RawNumberSerializer`), `RemoteSpaces.kt:23`, `62`, `RemoteCommonRepositories.kt:35-48`, `MobileContractsTest.kt:145-156`.
- **Analysis**:
  - `SpaceSummaryResponse.areaSqm` and `SpaceDetailResponse.areaSqm` use `@Serializable(with = RawNumberSerializer::class) val areaSqm: String? = null`, preserving exact decimal scale (e.g., `"33.060"`) without binary floating-point drift and validating against the strict RFC 8259 JSON number grammar (`-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?`) on both deserialization and serialization.
  - Outbound `LocalDate` query parameters (`startDate`, `endDate` in `RemoteSpaces.kt:139-140`, `152-153`) serialize as ISO-8601 `yyyy-MM-dd` via `LocalDate.toString()`, and `SpaceSearch` validates `!(startDate != null && endDate != null && endDate.isBefore(startDate))` (`RemoteSpaces.kt:49-51`).
  - Server `date-time` strings are kept verbatim on DTOs; UI date/time formatting in `RemoteCommonRepositories.kt:35-48` (`shortDate`, `shortTime`) safely parses both `OffsetDateTime` and offset-less `LocalDateTime` and falls back to `""` on malformed text without throwing.

#### C. `Options` 20-Group Decoding & Legacy 7-Group Compatibility
- **Evidence**: `core-data/src/main/java/com/dasisiheung/android/core/data/Options.kt:23-97`, `OptionsTest.kt:18-99`, `RemoteCommonRepositoriesTest.kt:299-322`.
- **Analysis**:
  - `Options` decodes all 20 OpenAPI `OptionsResponse` groups (`signupRoles`, `regions`, `activityTypes`, `facilities`, `buildingUses`, `commercialThemes`, `usePurposes`, `proofTypes`, `spaceStatuses`, `reviewDecisions`, `spaceSorts`, `applicationStatuses`, `negotiationStatuses`, `offerSides`, `photoPhases`, `postCategories`, `reportTargetTypes`, `reportReasons`, `reportStatuses`, `reportActions`), with default `emptyList()` on every property so legacy 7-group fixtures and partial responses remain binary/source compatible.
  - `OptionsRepository.get` serializes fetches under a `Mutex`, caches valid responses for `TTL_MILLIS = 3_600_000L`, invalidates the cache on monotonic clock rollback (`age < 0L || age >= TTL_MILLIS`), preserves a fresh cache if `forceRefresh = true` fails transiently, and treats `200 OK` with `data: null` as `ApiResult.Kind.PROTOCOL` without caching (`Options.kt:85-86`).

#### D. Paging Totals, Termination & Cap (`completeList`)
- **Evidence**: `core-data/src/main/java/com/dasisiheung/android/core/data/ApiContract.kt:58-61`, `RemoteCommonRepositories.kt:50-65`, `RemoteCommonRepositoriesTest.kt:208-230`.
- **Analysis**:
  - `PageResponse.totalElements` is `Long` (`int64`, tested at `3_000_000_000L` in `MobileContractsTest.kt:159-161`).
  - `PageQuery` enforces `require(page >= 0 && size in 1..100)`.
  - `completeList` (`RemoteCommonRepositories.kt:50-65`) reads pages sequentially using the same captured `origin` (`SessionSnapshot`), enforces `maxPages: Int = 50` (`PAGE_SIZE = 100`, max 5,000 items), verifies `body.page == page` on every page to prevent infinite loops on broken server pagination, and throws `RemoteCallException` if any page fails, returns `null`, mismatches `page`, or still reports `hasNext == true` at `maxPages`. It never silently returns a truncated or failed list as a complete/empty list.

#### E. Per-Origin Session Locks, Cancellation & Late Responses
- **Evidence**: `core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt:71-145`, `ServerSession.kt:39-176`, `RemoteCommonRepositories.kt:77-105`, `ServerSessionTest.kt:420-490`.
- **Analysis**:
  - `SessionRepository.readWithRefresh` and `SessionRepository.mutateOnce` verify `origin()` **inside** `mutex.withLock` (`Session.kt:72`, `89`, `102`) before reading stored tokens or refreshing, preventing a request queued behind a concurrent `login()` from executing with the newly signed-in account's bearer token (`ServerSessionTest.aReadQueuedBehindALoginDoesNotRunWithTheNewAccountsToken` and `aMutationFollowUpQueuedBehindALoginDoesNotRunWithTheNewAccountsToken`).
  - `ServerSession.read` and `ServerSession.mutateOnce` also verify `state.value == origin` after network completion (`ServerSession.kt:160`, `167`, `174`), dropping late responses if the user signed out or switched accounts in flight.
  - `RemoteAccountRepository` (`RemoteCommonRepositories.kt:79-105`) tags every fetched profile with `origin.scope` (`Loaded(origin.scope, ...)`) and combines `session.snapshot` with `loaded` (`if (l?.scope == snap.scope) l.profile else blankProfile(snap.role)`), guaranteeing that signing out or switching between two accounts of the same role immediately emits a blank profile and never pairs the new identity with the previous account's `MyProfile`.
  - `CancellationException` is explicitly rethrown in `apiCall` (`ApiContract.kt:45-46`), `ServerSession.login` (`ServerSession.kt:91`), `OptionsRepository` (`Options.kt:79-85`), and `signOutThen` (`CommonSessionLogic.kt:38`).

#### F. 401/403, Withdrawal & Credential-Clear Failure Modes
- **Evidence**: `Session.kt:35-44`, `112-135`, `ServerSession.kt:44-57`, `145-156`, `RemoteCommonRepositories.kt:126-133`, `ServerSessionTest.kt:281-410`.
- **Analysis**:
  - **User-Initiated Sign-Out (`signOut(expected)`)**: Sets `signingOut = true` inside `ServerSession`. If `store.replace(null)` or `store.read()` throws an `IOException`/Keystore error, `ServerSession` catches the exception, keeps the in-memory `SessionSnapshot` unchanged (`publish` is not called), and returns `SignOutOutcome.Unavailable`. `signOutThen` (`CommonSessionLogic.kt:34-43`) refuses to navigate to login on `Unavailable`, preventing a false "logged out" UI state while valid tokens remain on disk.
  - **Server-Confirmed Withdrawal (`endAfterWithdrawal(origin)`)**: Once `POST /api/v1/members/me/withdraw` succeeds on the server, the account is permanently withdrawn on the backend. `ServerSession.endAfterWithdrawal(origin)` invokes `sessions.clearAndRevoke(precondition = { state.value == origin }, onClearFailure = { publish(null) })` (`ServerSession.kt:150-156`). Inside `SessionRepository.clearAndRevoke`'s `mutex.withLock` (`Session.kt:119-125`), if `store.read()` or `store.replace(null)` fails, `onClearFailure()` executes while the precondition still holds, immediately clearing the in-memory session (`state.value = SessionSnapshot(null, scope + 1, expired = false)`) so the withdrawn identity can never issue further in-memory calls, while leaving any replacement account untouched if the withdrawal was stale (`ServerSessionTest.kt:287-316`).
  - **Server-Driven Session Expiry (`401 INVALID_REFRESH_TOKEN`, `SUSPENDED`, or `id`/`role` mismatch)**: Because `signingOut` is `false`, `observed.replace(null)` runs `if (!signingOut) publish(null, expired = !refusedByClient)` in `finally` (`ServerSession.kt:49-56`), failing closed in memory even if disk deletion throws (`ServerSessionTest.kt:371-396`).

#### G. Mutation Replay Prevention (Redirects, Retries, `Retry-After`, 401 Follow-up)
- **Evidence**: `RemoteAccounts.kt:48-70`, `Session.kt:66-69`, `ServerSession.kt:163-176`, `MobileContractsTest.kt:195-254`.
- **Analysis**:
  - `backendRetrofit` inspects `request.method != "GET"` and routes all non-`GET` calls (`POST`, `PUT`, `PATCH`, `DELETE`) through `client.singleAttempt()`, which configures `retryOnConnectionFailure(false)`, `followRedirects(false)`, `followSslRedirects(false)`, `authenticator(Authenticator.NONE)`, and strips `Retry-After` from HTTP `503` responses so OkHttp's `RetryAndFollowUpInterceptor` never automatically resends a mutation on a dropped socket, multi-route DNS failover, HTTP `302`/`307`/`308` redirect, HTTP `408`, or `503 Retry-After: 0`.
  - On HTTP `401`, `ServerSession.mutateOnce` never replays the mutation; instead, it triggers a single `GET /api/v1/members/me` via `sessions.readWithRefresh({ state.value == origin })` (`ServerSession.kt:168-173`) to either refresh the token pair for a subsequent user-initiated retry or expire the session if the refresh token is dead (`RemoteCommonRepositoriesTest.anExpiredTokenRenewsButTheMutationIsNotReplayed`).
  - On `GET` requests, cross-origin redirects drop the `Authorization` header (`MobileContractsTest.aGetRedirectToAnotherHostDropsTheToken`).

#### H. Multipart Upload Safety (`content://`, MIME, Size, Stream, Partial Batch)
- **Evidence**: `RemoteApplications.kt:49-51`, `118-175`, `RemoteCommonRepositories.kt:187-196`, `CommonViewModels.kt:432-473`, `MobileContractsTest.kt:258-321`, `CommonViewModelsTest.kt:43-62`, `176-194`.
- **Analysis**:
  - `contentUriBody` (`RemoteApplications.kt:139-151`) requires `parsed.scheme == "content"` (rejecting `file://`, `http://`, or bare paths before opening any stream), validates `ContentResolver.getType(parsed)` against `ACTIVITY_PHOTO_TYPES` (`image/jpeg`, `image/png`, `image/webp`), queries `OpenableColumns.SIZE` and rejects negative or `> 10 MiB` (`10_485_760L`) sizes before transmission, and uses synthetic part filenames (`photo-0`, `photo-1`, ...) so local device display names are never leaked to the server.
  - `StreamBody` (`RemoteApplications.kt:160-175`) marks `isOneShot() = true`, streams in `8 KiB` chunks with `use { ... }` (guaranteeing `InputStream.close()` on normal completion, exception, or coroutine cancellation), enforces `maxBytes` dynamically during streaming in case `OpenableColumns.SIZE` was unknown or inaccurate, and catches all non-`IOException` throwables (such as `SecurityException` if a `content://` grant is revoked between selection and upload) and rethrows `IOException("unreadable file")` without including the URI in the exception message or crashing OkHttp's dispatcher thread.
  - `PhotoRecordViewModel.save()` (`CommonViewModels.kt:458-472`) blocks concurrent submissions and edits while `PhotoPhase.Sending`, uploads `BEFORE` and `AFTER` batches sequentially, and clears `before = emptyList()` as soon as `BEFORE` succeeds so retrying after a failed `AFTER` upload does not re-upload `BEFORE` photos.

#### I. DTO / Log Redaction & Unconnected Contract Refusals
- **Evidence**: `Session.kt:14-16`, `RemoteAccounts.kt:21-46`, `72-95`, `CommonModels.kt:14-29`, `RemoteSpaces.kt:29`, `58`, `68`, `74`, `RemoteApplications.kt:31`, `36`, `43`, `56`, `67`, `73`, `RemoteCommunity.kt:21`, `28`, `37`, `43`, `RemoteConversations.kt:18`, `25`, `32`, `RemoteReports.kt:30`, `RemoteReviews.kt:29`, `CommonViewModels.kt:225-232`, `MobileContractsTest.kt:165-175`.
- **Analysis**:
  - Every response DTO that holds tokens, personal identifiers, phone numbers, email addresses, street addresses/coordinates, user-written text, or 10-minute signed file URLs overrides `toString()` to print only non-sensitive IDs/statuses/counts.
  - Request DTOs carrying credentials or personal data (`SignupRequest`, `LoginRequest`, `RefreshTokenRequest`, `UpdateProfileRequest`, `ChangePasswordRequest`, `WithdrawRequest`) are regular classes (not `data class`), so their `toString()` never prints passwords, tokens, emails, or phone numbers (`ServerSessionTest.kt:512-517`).
  - Features in `feature-common` that have **no** matching endpoint in the frozen 78-operation OpenAPI spec—nickname/intro profile update (`PATCH /api/v1/members/me` only accepts `name` and `phone`), SMS phone verification/change, FAQ list, 1:1 inquiry submission, my reports list, blocked users list/unblock, and `chat` report target (`ReportTargetType` only supports `SPACE`, `POST`, `COMMENT`, `MEMBER`)—explicitly fail closed with `PendingBackendException` or empty state (`RemoteCommonRepositories.kt:107-110`, `160-161`, `172-185`) and display clear Korean unavailable notices in `AccountScreens.kt`, `SupportScreens.kt`, and `ReportAndSystemScreens.kt` rather than faking local success or silently corrupting member `name`/`phone`.

---

## 5. Findings & Non-Blocking Security Observations

### 5.1 Blocking / Actionable Defects (`P0` / `P1` / `P2` / `P3`)
- **None (`0` P0, `0` P1, `0` P2, `0` P3).**

### 5.2 Non-Blocking Security & Integration Observations
1. **Backend Refresh-Token Revocation on Password Change (`PATCH /api/v1/members/me/password`)**:
   - **Observation**: In the backend reference (`MemberService.changePassword`), changing a password deletes all refresh tokens for `memberId` (`refreshTokenRepository.deleteAllByMemberId(memberId)`) and returns `ApiResult<Void>` without issuing a new token pair. On Android (`RemoteCommonRepositories.kt:112-124`, `CommonViewModels.kt:190-200`), the session retains its current 30-minute JWT `accessToken` after `AccountUiEvent.PasswordChanged`. When that access token expires (up to 30 minutes later), the next authenticated call or `restore()` triggers `POST /api/v1/auth/refresh`, receives `401 INVALID_REFRESH_TOKEN`, and cleanly expires the local session (`expired = true`), routing the user to sign in with the new password.
   - **Impact**: Safe fail-closed behavior; no credential leak or replay risk. Documented here so QA/product expect re-authentication once the 30-minute access token expires after a password change.
2. **Cross-Branch `Options` Arity & Unmerged `provider` Successor Work**:
   - **Observation**: `common` expands `Options` (`core-data/src/main/java/com/dasisiheung/android/core/data/Options.kt:23-49`) from 7 to 20 groups with `emptyList()` defaults so existing 7-argument call sites in `common` continue to compile and pass tests (`438 executed, 1 skipped`). Full combined compilation and runtime verification with the `provider` worktree's ongoing 18-operation Swagger mapping remains a separate integration-branch gate after both worktrees complete their respective reviews.
