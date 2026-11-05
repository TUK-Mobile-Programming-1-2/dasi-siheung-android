# Independent Argon Exact-HEAD Static Security Review: PR #26 (`common` @ `dcd4727b780b978f5fa7667dfe5a39ea1c43135e`)

## 1. Review Metadata & Provenance
- **Reviewer**: Independent Security Reviewer (`term_429a362d-65e4-4753-a24f-82dd1b4a0b73`, Model: `gemini-4-argon-high`)
- **Review Timestamp**: `2026-11-05T15:43:00+09:00`
- **Active Run / Task**: `run_3317809d89e3` (`task_f023d8cf9d93`, dispatch `ctx_47fcd640599e`)
- **Target PR & Branch**: PR #26 (`common` -> `test`), exact committed HEAD `dcd4727b780b978f5fa7667dfe5a39ea1c43135e` (merge base `df59f231c43a62dadf6162a6c1ceb03cd3ec5087`)
- **Author Independence**: Authored by `term_7f136fff` (Claude Opus 5.5) and `term_e9c3934a` (Codex). This reviewer (`term_429a362d-65e4-4753-a24f-82dd1b4a0b73`) did not author any code or tests in `common`.
- **Target Worktree**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (verified clean, `git status --short` empty, source lease released)
- **Reviewer Worktree**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android` (`test`, report-only write scope)
- **Live OpenAPI Schema Baseline**: `https://api.siheung.filab.kr/v3/api-docs` (HTTP `200`, SHA-256 `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715`, reconciling `POST /api/v1/reports` `multipart/form-data` from earlier `6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b`)

---

## 2. Executive Verdict

**VERDICT: PASS (0 Critical, 0 High, 0 Medium, 2 Low/Informational)**

Static security review of the exact committed `common` HEAD `dcd4727b780b978f5fa7667dfe5a39ea1c43135e` across all **42 non-documentation source/test files** changed since `df59f231c43a62dadf6162a6c1ceb03cd3ec5087` confirms that all authentication, session lifecycle, withdrawal, multipart upload, pagination, PII redaction, and release-strip controls hold without regression. Specifically:
1. All **16 delta files** and **4 newly added files** since the earlier 11:39 38-file freeze (`source-hashes-codex-freeze-1139.json`), as well as the **22 unchanged files**, match their committed git blobs at `dcd4727b780b978f5fa7667dfe5a39ea1c43135e` and the recorded hashes in `source-hashes.json` + `argon-security-review.md` (`0` mismatches).
2. The post-freeze changes between `c549ac2` and `dcd4727` **materially strengthen** security posture:
   - Account withdrawal (`DELETE /api/v1/members/me` with `WithdrawRequest(password)`) runs inside `withContext(NonCancellable)`, treats `MEMBER_NOT_FOUND` on retry as already withdrawn, and transitions session state via `ServerSession.endAfterWithdrawal(origin)` / `CommonSession.logoutAfterWithdrawal(onClearFailure = { publish(null) })` so local credentials and profile state are purged even if the screen is left mid-request or credential store deletion fails.
   - `ServerSession.verify` checks `MEMBER_NOT_FOUND` on `GET /api/v1/members/me` during startup `restore()` so a withdrawn account whose 30-minute access token has not yet expired is immediately logged out rather than treated as a transient server failure.
   - `AccountScreens.kt` replaces `rememberSaveable` with `remember` for `current`, `new`, and `withdrawPassword` fields (`// Passwords stay out of saved state: a saved instance Bundle can reach disk`) and clears `withdrawPassword = ""` on confirm/dismiss.
   - `RemotePhotoRecordRepository.upload` captures `val origin = calls.identity()` **before** `withContext(Dispatchers.IO)` so a slow `ContentResolver` read cannot cross an account switch.
   - `RemoteReports.kt` updates `POST /api/v1/reports` to `@Multipart` (`multipart/form-data`) matching the live schema (`bb877fbf...`), enforcing `require(photos.size <= REPORT_PHOTO_MAX_COUNT)` (`5`), synthetic part filenames (`photo-$i`), and `ReportPhotoResponse.toString()` redaction.

---

## 3. Exact-HEAD Hash Verification (`df59f231..dcd4727`)

All 42 non-documentation source/test files in `df59f231c43a62dadf6162a6c1ceb03cd3ec5087..dcd4727b780b978f5fa7667dfe5a39ea1c43135e` were verified byte-for-byte against both the `common` worktree disk and git tree `dcd4727b780b978f5fa7667dfe5a39ea1c43135e`:

| Category | Count | Files & SHA-256 Verification Summary |
| :--- | :---: | :--- |
| Unchanged from 11:39 Freeze (`source-hashes-codex-freeze-1139.json`) | 22 | `CommonPreviewActivity.kt`, `AppModule.kt`, `MainNavigationTest.kt`, `CoreDataEntryPoint.kt`, `Options.kt`, `RemoteAuth.kt`, `RemoteConversations.kt`, `RemoteFiles.kt`, `RemoteMembers.kt`, `RemoteNotices.kt`, `RemoteSavedSpaces.kt`, `RemoteSupport.kt`, `MobileContractSerializers.kt`, `OptionsTest.kt`, `AuthRepository.kt`, `ServerAuthRepository.kt`, `AuthFlowTest.kt`, `CommonNavigation.kt`, `ReportAndSystemScreens.kt`, `CommonLocaleFormattingTest.kt`, `CommonPreviewSmokeTest.kt`, `ReportEntryTest.kt` — **0 hash mismatches** |
| Updated in `acee6c0` (`source-hashes.json`) | 16 | `MainActivity.kt` (`c011a92`), `ServerSession.kt` (`aa7395bb...`), `CommonModels.kt` (`41c5aa96...`), `CommonSession.kt` (`fb76e5ba...`), `RemoteCommonRepositories.kt` (`7746bf81...`), `RemoteReports.kt` (`9b86c5a3...`), `ServerSessionTest.kt` (`efcfca63...`), `RemoteCommonRepositoriesTest.kt` (`2df7f9ca...`), `AuthScreens.kt` (`9a37ec3`), `AuthViewModels.kt` (`fa6d4af`), `AccountScreens.kt` (`ddc9e48`), `CommonScaffold.kt` (`62fe51a`), `CommonViewModels.kt` (`34ab95a`), `SupportScreens.kt` (`ed5a011`), `CommonViewModelsTest.kt` (`698a07d5...`) — **0 hash mismatches** |
| Updated in `dcd4727` (4 contract additions + 1 test file) | 5 | `RemoteApplications.kt` (`db64258b67b14b31de17c0976e4a8f1a8db9997b1a59dc4db86e49e8aa59217d`), `RemoteCommunity.kt` (`44c19a6133ebdf82fa0dc699af0fe9545c1778a8830d050c9f5be63718d3ce91`), `RemoteReviews.kt` (`03ecbaad9cb0eb96c9e8d3d4a9fa11af4de62c80ef4d80ffcf0f13c7b5ab6df3`), `RemoteSpaces.kt` (`1574aa9b659348244db7dc8dc94d2394a1f66f0c92e2964ca6ab7b9e6aeaf6c4`), `MobileContractsTest.kt` (`08cb3caad45136679d6dbbaaa107582e2db431545be81ba59777b9529fd29aa5`) — **0 hash mismatches** |

---

## 4. Security Controls Evaluation

### 4.1 Token Storage, Refresh Single-Flight, Sign-Out & Withdrawal (`ServerSession.kt`, `CommonSession.kt`, `MainActivity.kt`)
- **Encrypted Storage & Fail-Closed Deletion**: `EncryptedSessionStore` uses `EncryptedSharedPreferences` (`AES256_SIV` / `AES256_GCM`) and checks `commit()` return values, throwing `IOException` on clear failure rather than silently leaving tokens on disk.
- **Single-Flight Refresh & Generation Guard**: `refreshMutex` serializes concurrent 401 refresh calls; `generation` counter increments on `signOut()`, `endAfterWithdrawal()`, and `login()` so an in-flight refresh or profile check from a prior session cannot overwrite the new state.
- **No Automatic Mutation Replay**: `AuthorizedCalls.mutateOnce` refreshes tokens on `401` (`EXPIRED_TOKEN` / `INVALID_TOKEN`) so the user's next manual retry succeeds, but **never** automatically replays the mutation request (`oneAttempt` client has `retryOnConnectionFailure(false)` and `followRedirects(false)`).
- **Account Withdrawal Lifecycle (`dcd4727` addition)**:
  - `RemoteAccountRepository.withdraw(password)` runs inside `withContext(NonCancellable)` so navigating away cannot skip session cleanup after the server processes `DELETE /api/v1/members/me`.
  - If the server returns `200` or `404 MEMBER_NOT_FOUND` (when a prior withdrawal succeeded on the server but the response was lost), `session.endAfterWithdrawal(origin)` clears credentials and publishes `SessionSnapshot(authenticated = false, expired = false, withdrawn = true)`.
  - Even if disk credential deletion fails (`onClearFailure`), `endAfterWithdrawal` still clears in-memory session state (`publish(null)`) and surfaces `ACCOUNT_WITHDRAWN_MESSAGE` on the login screen rather than leaving the withdrawn identity active in memory.
  - On app restart, `ServerSession.verify` treats `MEMBER_NOT_FOUND` from `GET /api/v1/members/me` as a dead account (`gone = true`) and clears the leftover token store.

### 4.2 File / Content URI Validation & Multipart Streaming (`RemoteCommonRepositories.kt`, `RemoteFiles.kt`, `RemoteReports.kt`)
- **URI Scheme & Stream Bounds**: `contentPart` (`RemoteCommonRepositories.kt:308-358`) enforces `uri.scheme == ContentResolver.SCHEME_CONTENT`, sniffs magic bytes (`JPEG`, `PNG`, `WEBP`) against both `ContentResolver.getType` and actual header bytes, rejects empty or `> 10 MiB` (`MAX_IMAGE_BYTES`) streams via `BoundedInputStream` (`max + 1` cap), and marks `RequestBody.isOneShot() = true`.
- **Filename Redaction**: Multipart parts use synthetic filenames (`before-0.jpg`, `after-0.jpg`, `photo-0.jpg`), never leaking the user's local `DISPLAY_NAME` or filesystem path to the wire.
- **Identity Capture Before Blocking I/O (`dcd4727` fix)**: `RemotePhotoRecordRepository.upload` captures `val origin = calls.identity()` before entering `withContext(Dispatchers.IO) { uris.map(body) }`, preventing a race where a user signs out and another user signs in while `ContentResolver` is opening files.
- **Report Multipart Contract (`dcd4727` update)**: `RemoteReports.kt` matches the updated live spec (`POST /api/v1/reports` `multipart/form-data` with `@Part("request") request: RequestBody` JSON and `@Part photos: List<MultipartBody.Part>`), enforcing `require(photos.size <= REPORT_PHOTO_MAX_COUNT)` (`5`).

### 4.3 Password Handling & UI Input Hygiene (`AccountScreens.kt`, `CommonScaffold.kt`, `CommonViewModels.kt`)
- **No Passwords in `SavedStateHandle` / `Bundle`**: `AccountScreens.kt:104-107` uses `remember { mutableStateOf("") }` (not `rememberSaveable`) for `current`, `new`, and `withdrawPassword`, preventing plaintext passwords from being serialized into the Android saved-instance `Bundle`.
- **In-Flight Overlay & Double-Tap Guards**: `SubmittingOverlay` (`CommonScaffold.kt:180-191`) blocks back navigation (`BackHandler {}`) and consumes pointer events while a mutation is in flight; `AccountViewModel`, `ReportViewModel`, and `PhotoRecordViewModel` also enforce state-level busy guards.
- **Partial Upload Recovery**: `PhotoRecordViewModel.save()` clears `before` from state as soon as `ActivityPhotoPhase.BEFORE` succeeds so a subsequent retry only uploads `ActivityPhotoPhase.AFTER`.

### 4.4 DTO Redaction & Pagination Bounds (`core-data/remote/*`, `CommonModels.kt`)
- **Log Redaction**: All sensitive DTOs (`MemberMeResponse`, `MemberSummaryResponse`, `WithdrawRequest`, `ChangePasswordRequest`, `ApplicationResponse`, `ConversationSummaryResponse`, `ChatMessageResponse`, `NoticeDetailResponse`, `ReportResponse`, `ReportPhotoResponse`, `ReviewResponse`, `SpaceDetailResponse`, `CommonProfile`, `Conversation`, `Notice`) override `toString()` to redact PII, tokens, coordinates, phone numbers, and message bodies.
- **Pagination Safety**: `completeList` (`RemoteCommonRepositories.kt:284-301`) enforces `MAX_LIST_PAGES = 10`, validates `page == expectedPage`, rejects duplicate pages or `hasNext && content.isEmpty()`, and `conversations()` / `notices()` apply `.distinctBy { it.id }` to prevent Compose `LazyColumn` key crashes on shifting pages.
- **Release Artifact Hygiene**: Verified in `verification.json` (`releaseDex` / `releaseDexMarkers`) that `FakeAuthRepository`, `FakeAccountRepository`, `FakeChatRepository`, `FakeSupportRepository`, `FakePhotoRecordRepository`, `FixtureAuthenticatedSession`, `CommonPreviewActivity`, `ProviderPreviewActivity`, `ServerCheckActivity`, and `HttpLoggingInterceptor` have `0` references in the unsigned release APK (`app-release-unsigned.apk`).

---

## 5. Findings (Low / Informational Only — Non-Blocking)

| ID | Severity | Location | Description & Assessment |
| :--- | :---: | :--- | :--- |
| **C-LOW-01** | Low / Info | `RemoteSpaces.kt` / `MobileContractSerializers.kt` | `RawNumberSerializer` validates JSON number syntax via `RAW_NUMBER = Regex("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?")` before emitting `JsonUnquotedLiteral`. Because `SpaceSummaryResponse.ratingAverage`, `SpaceDetailResponse.areaSqm`/`ratingAverage`, and `RecommendationResponse.score` are server-originated response fields (or re-serialized from validated domain numbers), injection via `JsonUnquotedLiteral` is impossible. |
| **C-LOW-02** | Low / Info | `RemoteCommonRepositories.kt` (`completeList`) | `completeList` caps unpaged UI lists (`conversations`, `notices`) at `MAX_LIST_PAGES = 10` (`1,000` rows at `PAGE_SIZE = 100`) and throws `IOException("incomplete list")` if `hasNext` remains true, failing closed rather than displaying a silently truncated list. |

---

## 6. Verification & Unrun Scope Accounting
- **Unit Tests Executed in `common` (per `verification.json` & `argon-security-review.md`)**:
  - At `acee6c0`: `453` total tests (`452` executed/passed, `1` skipped in `core-data`, `0` failures, `0` errors).
  - At `dcd4727` (`:core-data:testDebugUnitTest`): `184` total tests (`183` executed/passed, `1` skipped, `0` failures), bringing repository total to `454` (`453` executed/passed, `1` skipped).
  - **Note on PR #26 GitHub Actions Run `41977211685`**: Failed in untouched `feature-provider` test `RemoteProviderRepositoryTest.signingOutDuringARequestDropsTheOldAccountsData` at `TestMainDispatcher.kt:38` due to async `viewModelScope` teardown race; repaired in PR #27 (`provider` @ `b0da8d4`).
- **Android Lint (`:app:lintDebug`)**: `0` errors, `14` warnings.
- **Explicitly Unrun / Out of Static Review Scope**:
  - Live authenticated server mutations (`POST`/`PUT`/`DELETE` against production `https://api.siheung.filab.kr`).
  - Physical/emulator Android Keystore (`EncryptedSharedPreferences`) and real `ContentResolver` URI grant revocation under live OS interaction.
  - Combined `common` + `provider` merged runtime verification in `test` (to be executed after authorized PR integration).
