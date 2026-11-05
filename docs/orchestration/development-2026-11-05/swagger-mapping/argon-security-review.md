# Argon Security Review — Common Swagger Mapping (`task_8b1f7f59b3ad`)

- **Date**: 2026-11-05
- **Worktree**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (branch `common`)
- **Base Commit**: `e139237532a75fb4ea7a6d0ae234049146928dd3` (code commit `acee6c09c7493da5905f82bb2722fa2220e9c366`) + backward-compatible contract extensions for the 4 incoming backend items
- **Observed Model / Effort**: Gemini 4 Argon (`EFFORT LEVEL: 1.00` / High)
- **Verdict**: **`accept`** (`0` P0 / `0` P1 / `0` P2 / `0` P3 defects)

---

## 1. Security Audit Summary

1. **Multipart Report Upload & Content URI Streaming (`RemoteReports.kt`, `RemoteApplications.kt`)**:
   - `POST /api/v1/reports` uses `multipart/form-data` matching live `/v3/api-docs` (`sha256: bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715`).
   - Enforces `require(photos.size <= REPORT_PHOTO_MAX_COUNT)` (`5`) before network transmission and uses synthetic filenames (`photo-$index`) so local filesystem/provider names are never leaked.
   - `ReportPhotoResponse.toString()` and `ReportResponse.toString()` redact signed `url`s and user-submitted `detail`.
   - `contentUriBody` enforces `content://` scheme, MIME allowlist (`JPG/PNG/WEBP`), size cap (`10 MiB`), one-shot streaming (`isOneShot() = true`), and catches `RuntimeException` / `SecurityException` on OkHttp's dispatcher thread as `IOException`.
2. **Session Lifecycle, Withdrawal & Account Isolation (`ServerSession.kt`, `CommonSession.kt`, `RemoteCommonRepositories.kt`, `MainActivity.kt`)**:
   - `RemoteAccountRepository.withdraw` runs inside `withContext(NonCancellable)` and calls `session.endAfterWithdrawal(origin)` after server confirmation (`200` or `MEMBER_NOT_FOUND`), clearing the matching in-memory identity even if local disk deletion fails, without ever clearing a newer replacement identity.
   - `RemotePhotoRecordRepository.upload` captures `val origin = calls.identity()` before suspending on `Dispatchers.IO` for `ContentResolver` queries, preventing TOCTOU identity cross-over.
   - `MainActivity` gates `SignedInHost` on `identity.role != null && !auth.isDemo` and keys the composition by `key(identity.scope)`.
3. **Credential & PII Handling (`AccountScreens.kt`, `AuthScreens.kt`, `CommonModels.kt`, `RemoteAccounts.kt`)**:
   - Passwords in `AccountInfoScreen` and `WithdrawPasswordDialog` use `remember` (never `rememberSaveable`), are capped at `MAX_PASSWORD_LENGTH = 64`, and are cleared on dismiss.
   - `MemberSummary`, `MyProfile`, `Conversation`, `SpaceDetailResponse`, `SpaceSummaryResponse`, `ApplicationResponse`, `ApplicationSummaryResponse`, `ReviewResponse`, `PostDetailResponse`, and `ReportResponse` redact all PII, locations, equipment text, and signed links in `toString()`.
4. **Backward-Compatible Contract Extensions (4 Backend Items + Community Categories)**:
   - `RemoteApplications.kt`: added `val conversationId: Long? = null` to `ApplicationResponse` and `ApplicationSummaryResponse`.
   - `RemoteReviews.kt`: added `received` (`GET /api/v1/provider/reviews`) alongside existing `forSpace` (`GET /api/v1/spaces/{spaceId}/reviews`).
   - `RemoteSpaces.kt`: added nullable `maxCapacity` (`@JsonNames("capacity", "maxHeadcount")`), `priceNegotiable` (`@JsonNames("negotiable")`), and `equipment` / 4-category equipment fields (`equipmentIncluded`, `equipmentExtraCost`, `equipmentSelfPrepare`, `equipmentUnavailable`) to `SpaceSummaryResponse` and `SpaceDetailResponse`, preserving `toString()` redaction.
   - `RemoteCommunity.kt`: added `TRADE, NETWORKING, LOCAL_INFO, QUOTE` to `PostCategory` alongside `NOTICE, LOCAL_NEWS, SPACE_STORY, RECRUIT, QUESTION`.

---

## 2. Updated File Hashes (5 Modified Files over `acee6c0`)

All other 37 files in `docs/orchestration/development-2026-11-05/swagger-mapping/source-hashes.json` are unchanged from `acee6c09c7493da5905f82bb2722fa2220e9c366`.

| File | SHA-256 |
| --- | --- |
| `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteApplications.kt` | `06888882773df51e483fd816d48396b4ce643487b66b45b694d0a01f89c30dfe` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteCommunity.kt` | `22f19a2b28c90f080f5aafd50bc9b2a069d306371e1de2b5046cf703f33d5121` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReviews.kt` | `ca5c81c4d10928c954f8cf19f8a756958d02ad9b962dd5d451a129165417d599` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteSpaces.kt` | `fd6662be86c4f2c89bc4a22b753462ee0fcc2ef2cf67df62f9b31eedb3d35c22` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/remote/MobileContractsTest.kt` | `3ca3e25f8f3157d933d686755a32a4728cb1d104576eb24621027f540ebba362` |

---

## 3. Verification Executed

- Command:
  ```bash
  GRADLE_USER_HOME="$PWD/.cache/gradle" \
  ANDROID_USER_HOME="$PWD/.cache/android" \
  TMPDIR="$PWD/.cache/tmp" \
  ./gradlew --no-daemon --project-cache-dir="$PWD/.cache/project-cache" \
    :core-data:testDebugUnitTest :feature-common:testDebugUnitTest :app:lintDebug
  ```
- Result: **`BUILD SUCCESSFUL in 47s` (exit code `0`)**, `0` test failures, `0` lint errors.
