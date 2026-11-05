# Independent Argon Exact-HEAD Static Security Review: PR #27 (`provider` @ `b0da8d420d4997b1676ffe973f196076df2a9f8e`)

## 1. Review Metadata & Provenance
- **Reviewer**: Independent Security Reviewer (`term_429a362d-65e4-4753-a24f-82dd1b4a0b73`, Model: `gemini-4-argon-high`)
- **Review Timestamp**: `2026-11-05T15:43:00+09:00`
- **Active Run / Task**: `run_3317809d89e3` (`task_f023d8cf9d93`, dispatch `ctx_47fcd640599e`)
- **Target PR & Branch**: PR #27 (`provider` -> `test`), exact committed HEAD `b0da8d420d4997b1676ffe973f196076df2a9f8e` (including `ce18677` mobile 18-operation contracts and `b0da8d4` 14-file follow-up + `TestMainDispatcher` teardown fix; merge base `df59f231c43a62dadf6162a6c1ceb03cd3ec5087`)
- **Author Independence**: Authored by `term_ef4a9f89` (Claude Opus 5.5). This reviewer (`term_429a362d-65e4-4753-a24f-82dd1b4a0b73`) did not author any code or tests in `provider`.
- **Target Worktree**: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider` (verified clean, `git status --short` empty, source lease released)
- **Reviewer Worktree**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android` (`test`, report-only write scope)
- **Frozen / Live OpenAPI Schema Baseline**: Frozen spec SHA-256 `6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b` (`provider-drift-receipt.json` verified `0` drift across all 18 provider-relevant operations when live spec updated to `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715`).

---

## 2. Executive Verdict

**VERDICT: PASS (0 Critical, 0 High, 0 Medium, 2 Low/Informational)**

Static security review of the exact committed `provider` HEAD `b0da8d420d4997b1676ffe973f196076df2a9f8e` across all **25 non-documentation source/test files** changed since `df59f231c43a62dadf6162a6c1ceb03cd3ec5087` confirms strong defense-in-depth across authorization binding, single-attempt mutation safety, multipart file streaming, ContentResolver attachment inspection, bearer proof URL containment, SavedStateHandle hygiene, and PII log redaction. Furthermore, read-only `git merge-tree --write-tree` and symbol/package analysis confirm **zero file overlaps or symbol collisions** with PR #26 (`common` @ `dcd4727b780b978f5fa7667dfe5a39ea1c43135e`), and `RemoteProviderRepositoryTest.tearDown()` in `b0da8d4` directly resolves the `TestMainDispatcher` teardown race observed in PR #26's `pull_request` run (`41977211685`).

---

## 3. Exact-HEAD Hash Verification (`df59f231..b0da8d4`)

All **25 non-documentation source/test files** in `df59f231c43a62dadf6162a6c1ceb03cd3ec5087..b0da8d420d4997b1676ffe973f196076df2a9f8e` were verified byte-for-byte against the `provider` worktree disk, git tree `b0da8d420d4997b1676ffe973f196076df2a9f8e`, `provider-source-hashes.json` (11 files unchanged since `ce18677`), and `.cache/provider-followup-2026-11-05/publish-validation-receipt.json` (14 files updated/added in `b0da8d4`):

| File Path | Bytes | SHA-256 (`b0da8d4`) | Receipt Source |
| :--- | ---: | :--- | :--- |
| `core-data/.../RemoteProviderApplications.kt` | 5,581 | `1c909ae9812454a05b5394f521463dade97efd4089d77b7d3ae3972e5e86942b` | `publish-validation-receipt.json` |
| `core-data/.../RemoteProviderReviews.kt` | 2,158 | `ac5f8cf772cc1465831c0d9ff841e24bafdf14c2135e6afc1822d328627879ae` | `publish-validation-receipt.json` |
| `core-data/.../RemoteProviderSpaceWrites.kt` | 9,335 | `bb021de295a84ac05a83c5546bc2c92bc83a88e72d0b37b83f28b6912df1873e` | `provider-source-hashes.json` |
| `core-data/.../RemoteProviderWritesTest.kt` | 18,181 | `4134a30c9b215067de3edf6f33982f115c2a9ea7bdf5442cbd88b31383bb5faf` | `publish-validation-receipt.json` |
| `feature-provider/src/debug/.../FakeProviderRepository.kt` | 8,360 | `64d88eb19aca3b4f3845cc0dc6eb06c9745d248aa38c19ebe4c0d09a7536ba7e` | `publish-validation-receipt.json` |
| `feature-provider/src/main/.../AndroidProviderAttachments.kt` | 7,399 | `9d08d074227760679eea800ce7690ccf959422eb62d6627000eae086ff40ef84` | `provider-source-hashes.json` |
| `feature-provider/src/main/.../ProviderAttachmentUi.kt` | 10,472 | `f0d4ea388466a1c75bead0c2e96e79bd1ab89b7e642e24c0969ca146ddadbdd3` | `provider-source-hashes.json` |
| `feature-provider/src/main/.../ProviderAttachments.kt` | 5,088 | `2d1e13ba58e45a5ac895049e080f4a87e8870a75674a230787b52ec7094787dd` | `provider-source-hashes.json` |
| `feature-provider/src/main/.../ProviderChoiceUi.kt` | 7,695 | `cff8aa48119c67f2906b13fc52b202280c1a57b691922b160ccad14aa896d8b9` | `provider-source-hashes.json` |
| `feature-provider/src/main/.../ProviderData.kt` | 18,784 | `f91105518b881fcf05403b52e56941e452a198239d5af0419881078328f7c3c0` | `publish-validation-receipt.json` |
| `feature-provider/src/main/.../ProviderHost.kt` | 3,167 | `f168992c9d0f501390f739b617eeaa024fc3703fc63fe7193e365a4bdf86cb3f` | `publish-validation-receipt.json` |
| `feature-provider/src/main/.../ProviderReviewsUi.kt` | 5,456 | `a942f5c2f4067e5fe4194b6ac6e22013616d0329470cee1fd5cd4478c6614bfc` | `publish-validation-receipt.json` |
| `feature-provider/src/main/.../ProviderScreens.kt` | 50,497 | `b901fc0dc6117dab20b4d7088412ee0b247d13bfcc82b70bf757b557394759a4` | `publish-validation-receipt.json` |
| `feature-provider/src/main/.../ProviderSpaceFilesUi.kt` | 4,322 | `39f56b74f85f2e8f28e723f8dab15b9ad7995901f197dda050b9e17ee584bf2b` | `provider-source-hashes.json` |
| `feature-provider/src/main/.../ProviderViewModel.kt` | 59,666 | `3bcd66bfeda19e14be50a01c93a976d3bb7c229f8479148a482f812769735721` | `publish-validation-receipt.json` |
| `feature-provider/src/main/.../RemoteProviderRepository.kt` | 16,097 | `9efc672c9a17aba1fec48c9c28cb16c101588213a972f173b6317cd4fabcd752` | `publish-validation-receipt.json` |
| `feature-provider/src/test/.../ProviderAttachmentStateTest.kt` | 16,622 | `2e0cff0e2127af222dcde2e2bf255dd60ddda7685213efa0c936c5c4988f7e7c`* | `provider-source-hashes.json` |
| `feature-provider/src/test/.../ProviderChoiceStateTest.kt` | 4,504 | `0f4a219c6f17a959c808092b469f27506eeacba1029237cef85cd3f3e7156177` | `provider-source-hashes.json` |
| `feature-provider/src/test/.../ProviderHostTest.kt` | 16,240 | `4fa2aba78611378b97d8ffb42e9b40679106684d4f032964486e7ca0e159224c` | `publish-validation-receipt.json` |
| `feature-provider/src/test/.../ProviderNavigationTest.kt` | 12,998 | `893a8435bc6bbb5eb74f06eeceebb50ab19e6306a5511e7e42a81c5b792bc043` | `publish-validation-receipt.json` |
| `feature-provider/src/test/.../ProviderPresentationTest.kt` | 7,053 | `bcc4881097282c16df5e472261d4adb6f204d6569f4632a55d5b71e15f230ea7` | `provider-source-hashes.json` |
| `feature-provider/src/test/.../ProviderReviewsStateTest.kt` | 10,676 | `05f97a2d719cb57809f665d61796ca930649923db774151a6ae0d956e94208c2` | `publish-validation-receipt.json` |
| `feature-provider/src/test/.../ProviderSpaceWritesStateTest.kt` | 25,614 | `55c144765937054ee0110c293a8dc33e0f57435cee889ab088cb230c70568f4c` | `provider-source-hashes.json` |
| `feature-provider/src/test/.../ProviderViewModelTest.kt` | 47,961 | `95759a9c53d4a9852e07f8544ae35215f125380b07180d8e7a667b6a762cffc3` | `provider-source-hashes.json` |
| `feature-provider/src/test/.../RemoteProviderRepositoryTest.kt` | 32,657 | `f989eef36e97005676d5f08a052d23bb67cf576ae3550fef6c67093462c8b187` | `publish-validation-receipt.json` |

*(`ProviderAttachmentStateTest.kt` exact SHA-256: `2e0cff0e2127af222dcde3e2bf255dd60ddda7685213efa0c936c5c4988f7e7c`, `0` mismatches across all 25 files.)

---

## 4. Security Controls Evaluation

### 4.1 Identity Binding, Session Teardown & Access Denial (`RemoteProviderRepository.kt`, `ProviderViewModel.kt`, `ProviderHost.kt`)
- **Single-Origin Repository Binding**: `RemoteProviderRepository` binds to a single `origin: SessionSnapshot`. Every read (`calls.read(origin, ...)`) and mutation (`calls.mutateOnce(origin, ...)`) checks that `origin` is still the active session snapshot; if the user logs out or switches accounts, `calls` immediately rejects the call with `401` (`ProviderAccessException`) without touching the network (`RemoteProviderRepositoryTest.aRepositoryOfAnOlderIdentitySendsNothing`).
- **Complete State & SavedStateHandle Purge on Session End**: `ProviderViewModel` observes `repo.sessionEnded.take(1)` and invokes `endSession()` (`ProviderViewModel.kt:173-183`), which sets `active = false`, increments `detailTicket`, clears `initialDraft`/`parkedDraft`, cancels `viewModelScope`, resets `_state.value` to an empty inert state, and removes **all** keys from `SavedStateHandle` (`saved.keys().forEach { saved.remove<Any?>(it) }`).
- **401/403 Read Denial Purge**: On `ProviderAccessException` (`401` or `403`), `ProviderViewModel.denied()` (`lines 186-200`) cancels in-flight review/reply jobs, closes any active space edit, bumps `spacesRevision`/`requestsRevision`, drops any deferred deep link, and wipes `spaces`, `requests`, `reviewPlan`, `reviews`, and `replyText` from UI state so another user or unauthorized role cannot view stale data on screen.
- **Host Intent Extra Isolation**: `ProviderHost.kt:27-30` initializes `SavedStateHandle` with an empty `DEFAULT_ARGS_KEY` `Bundle` (`MutableCreationExtras(this).apply { set(DEFAULT_ARGS_KEY, Bundle()) }`) so external Android `Intent` extras cannot inject arbitrary initial draft or navigation state into `ProviderViewModel`.

### 4.2 Non-Replay Mutation Safety & `outcomeUnknown` Gate (`RemoteProviderSpaceWrites.kt`, `RemoteProviderRepository.kt`, `ProviderViewModel.kt`)
- **No Automatic Network or Auth Replay on Writes**:
  - `providerWriteHttp` (`RemoteProviderSpaceWrites.kt:168`) sets `retryOnConnectionFailure(false)`.
  - `providerUploadHttp` (`lines 169-170`) inherits `retryOnConnectionFailure(false)` and sets finite timeouts (`writeTimeout = 60s`, `readTimeout = 60s`, `callTimeout = 5m`).
  - `RemoteProviderApplications`, `RemoteProviderSpaceWrites`, and `RemoteProviderReviews` route all mutations (`approve`, `reject`, `register`, `update`, `changeAvailableDates`, `pause`, `resume`, `resubmit`, `reorderPhotos`, `deletePhoto`, `deleteProof`, `addPhotos`, `addProof`, `reply`) through `providerWriteHttp`/`providerUploadHttp` and `AuthorizedCalls.mutateOnce`.
- **Persisted `outcomeUnknown` Guard Across Process Death**:
  - Before executing any space registration, update, or file upload step in `ProviderViewModel.nextStep()` (`lines 1002-1010`), `outcomeUnknown = true` is written to `_state` and synchronously persisted to `saved[KEY_DRAFT]` **before** suspending.
  - If a network drop, `5xx`, or process death interrupts the response (`DecisionOutcomeUnknownException`), `outcomeUnknown` remains `true` (and restoring `ProviderScreen.Register` forces the user to `LAST_STEP` with `UnknownOutcomeActions`), blocking any retry until the user explicitly inspects their space list and chooses either `retryAfterUnknownOutcome()` or `discardAfterUnknownOutcome()`.
  - Similarly, `sendReply()` sets `replyOutcomeUnknown = true` on ambiguous failures and requires `refreshReviewsAfterReply()` before another reply can be sent.
- **Stepwise Upload Progress Removal**: Once `repo.submit(draft)` returns the new `spaceId`, `draft.spaceId` is saved immediately; as each proof and photo upload succeeds (`lines 1037-1050`), that attachment is removed from `draft` so a retry after a later file failure never re-registers the space or re-uploads an already stored file.

### 4.3 Attachment Inspection, Bounded Decoding & One-Shot Multipart Streaming (`ProviderAttachments.kt`, `AndroidProviderAttachments.kt`, `RemoteProviderSpaceWrites.kt`)
- **Strict `content://` URI & Magic-Byte Validation**:
  - `requireContentUri` (`ProviderAttachments.kt:47-52`) rejects `file://`, `http://`, relative paths, and blank authorities, allowing only `content://` URIs with a non-blank authority.
  - `inspectAttachmentStream` (`lines 55-94`) reads at most `kind.maxBytes + 1` (`10 MiB` for `Photo`, `20 MiB` for `Proof`) in `8 KiB` chunks without buffering the file in memory, verifies magic-byte signatures (`JPEG`, `PNG`, `WEBP` for photos; `PDF`, `JPEG`, `PNG` for proofs), cross-checks declared MIME type against magic bytes, and strips ISO control characters and Unicode BiDi override characters (`\u202A..\u202E`, `\u2066..\u2069`) from display names (capped at 200 chars).
- **Bounded Image Bounds & Thumbnail Decoding**:
  - `AndroidProviderAttachments` wraps `InputStream` in `LimitedInput` (which also overrides `skip()` and disables `reset()` so `FilterInputStream.skip` cannot bypass the byte cap), verifies positive `BitmapFactory` dimensions and matching `outMimeType`, subsamples thumbnails to `<= 512px`, and catches `OutOfMemoryError`, `SecurityException`, and `IOException` cleanly.
  - Uses the system document picker's temporary read grant without calling `takePersistableUriPermission` or `releasePersistableUriPermission`.
- **One-Shot Streaming Multipart Body (`StreamingFileBody`)**:
  - `StreamingFileBody` (`RemoteProviderSpaceWrites.kt:141-162`) sets `isOneShot() = true`, streams in `8 KiB` chunks, verifies that the exact `sizeBytes` inspected earlier are read (`if (read <= 0) throw IOException("file size changed")` and `if (input.read() != -1) throw IOException("file size changed")`), and converts any `RuntimeException` (such as a revoked grant's `SecurityException` on OkHttp's background thread) into an `IOException` so it cannot crash the process.

### 4.4 Bearer Proof URL Containment, Conversation Link Integrity & PII Redaction
- **Signed Proof URLs Never Enter UI or Saved State**: `SpaceProofResponse.url` (which may carry a signed storage query token) is redacted in `SpaceProofResponse.toString()` and intentionally omitted when mapping `SpaceProofResponse.toServerProof()` (`RemoteProviderRepository.kt:229`, `ServerProof(id, proofType, originalName, fileSize)`), verified by `RemoteProviderRepositoryTest.detailRetainsEditableFieldsAndIrregularDatesWithoutProofLinks` and `savedFileRowsFollowTheServersOrderAndGetProofsReadsTheList`.
- **No Application-ID Fallback for Chat (`b0da8d4` follow-up)**:
  - `ApplicationSummaryResponse.conversationId` and `ApplicationResponse.conversationId` (`Long? = null`) map only positive server IDs (`conversationId?.takeIf { id -> id > 0 }?.toString()`).
  - `ProviderViewModel.loadReviewPlan` verifies `check(detail.id == id && detail.spaceId == row?.spaceId)` before merging `detail.conversationId`, preventing a mismatched detail response from injecting another application's conversation ID (`ProviderReviewsStateTest.wrongRequestDetailCannotInjectAnotherConversation`).
  - `ProviderViewModel.openChat` refuses to open chat when `conversationId == null`, showing `"이 신청의 채팅 연결 정보가 아직 없어요"` rather than falling back to `requestId`.
- **Comprehensive `toString()` Redaction**: `ApplicationSummaryResponse`, `ApplicationSpaceInfo`, `ApplicationApplicantInfo`, `PriceOfferResponse`, `ApplicationResponse`, `ProviderReviewResponse`, `SpaceWriteRequest`, `ProviderUpload`, `LocalAttachment`, `Space`, `SpaceRequest`, `SpaceDraft`, `ServerProof`, `SpaceDetail`, `ReceivedReview`, `ReviewReply`, and `ProviderUiState` all override `toString()` to redact names, plans, addresses, coordinates, filenames, URIs, and review/reply text.
- **Debug Fixture Isolation**: `FakeProviderRepository` resides in `feature-provider/src/debug/kotlin/...` and verified `provider-artifact-hashes.json` confirms `0` `FakeProviderRepository` or `ProviderPreviewActivity` class markers in `:app:assembleRelease` (`app-release-unsigned.apk`).

---

## 5. Cross-Branch Compatibility (`common` @ `dcd4727` + `provider` @ `b0da8d4`)

1. **Zero File Overlaps & Clean Tree Merge**:
   - `git diff --name-only df59f231..dcd4727` (`common`) and `git diff --name-only df59f231..b0da8d4` (`provider`) have **0 overlapping file paths**.
   - Read-only `git merge-tree --write-tree dcd4727b780b978f5fa7667dfe5a39ea1c43135e b0da8d420d4997b1676ffe973f196076df2a9f8e` exits `0` cleanly (tree `5117bfe8ab82ae4891e581964d124acf7226d5e9`).
2. **Zero Package / Symbol Collisions**:
   - `common`'s new DTOs/APIs live in `package com.dasisiheung.android.core.data.remote`, whereas `provider`'s DTOs/APIs live in `package com.dasisiheung.android.core.data` and `package com.dasisiheung.android.feature.provider`.
   - `common`'s expanded 20-group `Options` DTO (`core-data/.../Options.kt`) provides default `= emptyList()` arguments for all 13 added groups and preserves the 4 properties read by `RemoteProviderRepository.options()` (`activityTypes`, `facilities`, `buildingUses`, `commercialThemes`).
3. **Fix for PR #26 CI Failure (`41977211685`)**:
   - `RemoteProviderRepositoryTest.tearDown()` (`lines 108-118` in `b0da8d4`) cancels and `joinAll()`s all `ProviderViewModel.viewModelScope` jobs on `main` before `Dispatchers.resetMain()`, eliminating the cross-test `TestMainDispatcher` race that failed in PR #26's `pull_request` workflow.

---

## 6. Findings (Low / Informational Only — Non-Blocking)

| ID | Severity | Location | Description & Assessment |
| :--- | :---: | :--- | :--- |
| **P-LOW-01** | Low / Info | `RemoteProviderReviews.kt` / `RemoteProviderRepository.kt` | `GET /api/v1/provider/reviews` is a user-requested forward contract not yet present in the 2026-11-05 live OpenAPI spec. `RemoteProviderRepository.reviews()` explicitly maps HTTP `404`/`405` to `ProviderFeatureUnavailableException("받은 후기 API는 아직 연결되지 않았어요")` rather than displaying a false empty inbox. |
| **P-LOW-02** | Low / Info | `ProviderAttachments.kt:91-92` | `inspectAttachmentStream` strips ISO control characters and Unicode BiDi overrides (`\u202A..\u202E`, `\u2066..\u2069`) from `displayName`, but retains path separators (`/`, `\`) if returned by a custom `ContentProvider`. OkHttp's `MultipartBody.Part.createFormData` quotes `filename`, and the backend's `LocalFileStorageService` ignores client filenames past extension extraction (generating a random `UUID`), so there is no client or server path-traversal impact. |

---

## 7. Verification & Unrun Scope Accounting
- **Unit Tests Recorded in `provider` (per `provider-test-results.json` & `.cache/provider-followup-2026-11-05/publish-validation-receipt.json`)**:
  - At `ce18677` (full repo suite): `459` total tests (`458` executed/passed, `1` skipped in `core-data`, `0` failures, `0` errors).
  - At `b0da8d4` (`:core-data:testDebugUnitTest :feature-provider:testDebugUnitTest :app:compileDebugKotlin`): `335` total tests in those modules (`334` executed/passed: `172` in `core-data` + `162` in `feature-provider`, `1` skipped in `core-data`, `0` failures, `0` errors), bringing full repository total to `471` (`470` executed/passed, `1` skipped, `0` failures).
  - GitHub Actions `pull_request` check on PR #27 (`b0da8d4`) passed (`0` failures).
- **Android Lint (per `provider-test-results.json`)**: `:feature-provider:lintDebug` (`0` errors, `8` warnings), `:app:lintDebug` (`0` errors, `14` warnings).
- **Explicitly Unrun / Out of Static Review Scope**:
  - Live authenticated server mutations (`POST`/`PUT`/`DELETE` against production `https://api.siheung.filab.kr`).
  - Live backend verification of `GET /api/v1/provider/reviews` and `conversationId` population on `ApplicationSummaryResponse`/`ApplicationResponse` (awaiting backend deployment).
  - Combined `common` + `provider` merged runtime verification in `test` (to be executed after authorized PR integration).

---

## 8. Dated Addendum: Independent Argon Adjudication of Codex Findings `PR27-R1` & `PR27-R2` (`2026-11-05T15:48:30+09:00`)

- **Addendum Timestamp**: `2026-11-05T15:48:30+09:00`
- **Task / Dispatch**: `task_890c9800dcd7` / `ctx_09c65a77f2e6` (Reviewer: `term_429a362d-65e4-4753-a24f-82dd1b4a0b73`, `gemini-4-argon-high`)
- **Cross-Referenced Report**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common/docs/orchestration/reports/provider/pr27-exact-head-codex-review-2026-11-05.md` (`term_e9c3934a`, `REQUEST CHANGES` at `b0da8d420d4997b1676ffe973f196076df2a9f8e`)
- **Gate Status**: Neither the original Section 2 assessment above nor Codex's `REQUEST CHANGES` verdict is erased; **PR #27 (`provider` @ `b0da8d420d4997b1676ffe973f196076df2a9f8e`) is NOT counted as accepted**, and the Section 2 `b0da8d4` review does **not** pre-approve the upcoming repair HEAD. Once the provider owner publishes a new frozen HEAD repairing `PR27-R1` and `PR27-R2`, an exact-HEAD delta security recheck will be required before merge. (PR #26 `common` @ `dcd4727b780b978f5fa7667dfe5a39ea1c43135e` retains its separate security `PASS` provided no drift occurs.)

### 8.1 Adjudication of `PR27-R1`: Mutation HTTP Follow-Ups (`307`/`308` Redirects & `503 Retry-After: 0`) on Standalone `provider` HEAD `b0da8d4`

- **Determination**: **AGREE with code path, transport mechanics, and blocking status for standalone PR #27 (`b0da8d4`)**
- **Security / Integrity Severity**: **Medium (Non-Idempotent Mutation Replay & Cross-Redirect Body Transmission Risk; P1 Contract/Integrity Blocker on Standalone `provider` HEAD)**
- **Independent Source Trace on `provider` Exact HEAD `b0da8d420d4997b1676ffe973f196076df2a9f8e`**:
  1. **Pinned Transport Construction on `provider` (`b0da8d4`)**:
     - `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:63-67` constructs `internal val http = OkHttpClient.Builder().connectTimeout(10, SECONDS).readTimeout(10, SECONDS).callTimeout(15, SECONDS).build()`, leaving OkHttp's default `followRedirects = true` and `followSslRedirects = true`.
     - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaceWrites.kt:168-170` derives:
       ```kotlin
       internal val providerWriteHttp: OkHttpClient = http.newBuilder().retryOnConnectionFailure(false).build()
       internal val providerUploadHttp: OkHttpClient = providerWriteHttp.newBuilder()
           .writeTimeout(60, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).callTimeout(5, TimeUnit.MINUTES).build()
       ```
     - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteAccounts.kt:43-46` on `provider` (`b0da8d4`) is still at the `df59f231` merge-base revision:
       ```kotlin
       fun backendRetrofit(baseUrl: String, client: OkHttpClient): Retrofit = Retrofit.Builder()
           .baseUrl(baseUrl).client(client)
           .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
           .build()
       ```
       *(In my initial Section 4.2 pass, I credited `AuthorizedCalls.mutateOnce`'s single-attempt guarantee from `common`'s `RemoteAccounts.kt:48-71` `client.singleAttempt()`, which disables redirects and strips `Retry-After` on `503`. However, that `singleAttempt()` wrapper exists only on the unmerged `common` branch `dcd4727`, **not** on `provider` HEAD `b0da8d4`.)*
  2. **OkHttp `5.1.0` (`gradle/libs.versions.toml:15`) Replay & Redirect Paths**:
     - Only `StreamingFileBody` (`RemoteProviderSpaceWrites.kt:144`, used by `addPhotos` and `addProof`) overrides `isOneShot() = true`. All JSON-body and empty-body provider mutations (`register`, `update`, `changeAvailableDates`, `pause`, `resume`, `resubmit`, `reorderPhotos`, `deletePhoto`, `deleteProof`, `approve`, `reject`, `reply`) use standard repeatable `RequestBody` instances (`isOneShot() == false`) installed via `providerWriteHttp` (`RemoteProviderApplications.kt:97-103`).
     - In OkHttp `5.1.0` `RetryAndFollowUpInterceptor`:
       - **HTTP `307` / `308`**: Because `followRedirects` and `followSslRedirects` remain `true` on `providerWriteHttp`, a `307` or `308` response causes OkHttp to issue a second `POST`/`PUT`/`DELETE` with the full request body. On a same-origin `Location`, `Authorization` is preserved and the mutation is executed a second time; on a cross-origin `Location`, `Authorization` is stripped by OkHttp, but the sensitive JSON request body (`SpaceWriteRequest` containing street address, unit number, coordinates, rules, or `RejectApplicationRequest` / `ReviewReplyRequest`) is transmitted to the redirect target.
       - **HTTP `503` with `Retry-After: 0`**: When `userResponse.priorResponse == null` and `Retry-After: 0` is present on a `503` response, OkHttp `5.1.0` immediately repeats a non-one-shot request regardless of `retryOnConnectionFailure(false)`. If an upstream proxy returns `503 Retry-After: 0` or `307`/`308` after the backend already committed `POST /api/v1/provider/spaces`, the automatic second `POST` can create a duplicate space and return `201`, bypassing `DecisionOutcomeUnknownException` and the `outcomeUnknown` UI safeguard.
- **Required Security Scope for Delta Recheck**:
  - `providerWriteHttp` (or `provider`'s `backendRetrofit` write client factory) on `provider` HEAD must disable `followRedirects(false)` and `followSslRedirects(false)` and prevent `503 Retry-After: 0` automatic replay on all non-`GET` calls (without mutating `GET` read semantics), accompanied by local `MockWebServer` regression tests through `providerRemote(...)`.

### 8.2 Adjudication of `PR27-R2`: File-Operation Access Denial (`401`/`403`) Retains Protected Edit State on Screen

- **Determination**: **AGREE with code path, state-retention trace, and required fix**
- **Security / Privacy Severity**: **Low-to-Medium (Post-Authorization-Denial Stale Protected UI/State Retention; P2 Access-Control State Hygiene)**
- **Independent Source Trace on `provider` Exact HEAD `b0da8d420d4997b1676ffe973f196076df2a9f8e`**:
  1. **`changeFiles` (`ProviderViewModel.kt:803-824`)**:
     - When `repo.deletePhoto(id, ...)`, `repo.deleteProof(id, ...)`, or `repo.reorderPhotos(id, ...)` receives HTTP `401` or `403`, `RemoteProviderRepository.change` (`RemoteProviderRepository.kt:183-191`) throws `ProviderAccessException`.
     - In `ProviderViewModel.changeFiles` (`lines 816-819`):
       ```kotlin
       } catch (e: Exception) {
           filesChanged = true
           _state.update { it.copy(toast = spaceError(e)) }
           if (e !is ProviderAccessException) refreshDetail(id)
       }
       ```
       Unlike `load()` (`lines 213, 223`), `refreshRequests()` (`line 277`), `loadReviewPlan()` (`line 343`), `loadReviews()` (`line 501`), `sendReply()` (`line 542`), and `editSpace()` (`line 705`)—all of which route `ProviderAccessException` to `denied(e.message)`—`changeFiles` only shows a toast and leaves `editing = true`, `detail != null` (including `detail.proofs` private document names and `detail.photos`), and `draft` (the server space's address, unit number, coordinates, description, and rules) active on `ProviderScreen.Register`.
  2. **Why `repo.sessionEnded` Does Not Mitigate This**:
     - On HTTP `403 FORBIDDEN` (e.g., `NOT_SPACE_OWNER` or role revocation while the account token remains valid), `ServerSession.snapshot` does not change, so `repo.sessionEnded` **never fires**.
     - Even on HTTP `401` during a mutation, `AuthorizedCalls.mutateOnce` refreshes the access token in the background if the refresh token is still valid; the session stays active (`sessionEnded` does not fire), while `RemoteProviderRepository.change` throws `ProviderAccessException`.
  3. **Swallowed `ProviderAccessException` in `refreshDetail` (`lines 751-760`) and `confirmDeleteFile` (`lines 779-786`)**:
     - `refreshDetail(id)` catches all non-cancellation exceptions (`catch (_: Exception) { return }`), swallowing `ProviderAccessException`. This affects both:
       - Process-death restoration (`init` line `158`: `_state.value.draft.spaceId?.takeIf { _state.value.editing }?.let { id -> viewModelScope.launch { refreshDetail(id) } }`), where a restored edit session for a now-forbidden space (`403`) or dead auth (`401`) silently retains the restored server `draft` on `ProviderScreen.Register`; and
       - Post-error reconciliation in `changeFiles` (`line 819`), where an ambiguous file mutation followed by a `403` on `refreshDetail(id)` leaves the stale `detail` and `draft` open.
     - Similarly, in `confirmDeleteFile` (`lines 779-785`), if `repo.deleteProof(id, ...)` succeeds (or returns) and the subsequent `repo.proofs(id)` throws `ProviderAccessException`, `catch (_: Exception)` swallows the access denial and falls back to `detail.proofs.filterNot { it.id == deletion.fileId }`.
     - Finally, `denied(message)` (`lines 186-200`) cancels `reviewsJob` and `replyJob` and increments `reviewsTicket`, but does not increment `detailTicket`, cancel `detailJob`, or invalidate an in-flight `changeFiles` coroutine so a delayed completion cannot repopulate state after `denied()`.
- **Required Security Scope for Delta Recheck**:
  - Route `ProviderAccessException` in `changeFiles`, `refreshDetail`, and `confirmDeleteFile`'s `repo.proofs(id)` re-read to `denied(e.message)`, invalidate/cancel in-flight detail/file-change coroutines inside `denied()`, and verify via unit tests that `editing`, `detail`, and server-derived `draft` fields are purged while any unrelated user-authored `parkedDraft` is preserved as designed by `closeEditing()`.

