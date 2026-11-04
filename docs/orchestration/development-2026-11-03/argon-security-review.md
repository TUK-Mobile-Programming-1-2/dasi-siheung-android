# Security Review Report — `common-provider-read-contracts-2026-11-03`

## Metadata & Observed Model

- **Task ID**: `common-provider-read-contracts-2026-11-03`
- **Worktree / Branch / Base HEAD**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d` (uncommitted working-tree additions reviewed read-only)
- **Pinned Backend Snapshot**: `57ebad8ac3c32a526aad30ef27cd7625db0e3c23` (`.cache/backend-pr-analysis-2026-11-03/manifest.json`)
- **Reviewed Files (Read-Only)**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt`
  - `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt`
  - `docs/orchestration/development-2026-11-03/claude-provider-read-contracts.md`
  - Reuse context: `core-data/src/main/java/com/dasisiheung/android/core/data/ApiContract.kt`, `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteAccounts.kt`
- **Observed Model**: **Gemini 4 Argon (Medium)**
  - **Routing & Governance Note**: Per `docs/orchestration/model-routing.json` (`lines 36-40`, `73-77`, `95-102`) and `docs/orchestration/session-policy.md` (`line 12`), authentication/authorization headers, personal/location data, and signed private proof URLs trigger the `security-critical` profile (**Gemini 4 Argon (High)**). Because this session is running on **Gemini 4 Argon (Medium)** and `noSilentModelSubstitution` is enforced (`model-routing.json:117`, `127`), this report records the technical review findings plainly while leaving final qualification of security-critical acceptance to the coordinator (or a recheck under Gemini 4 Argon (High)).

---

## Verdict

**`accept-with-fixes`** (technical verdict; subject to coordinator decision on `Gemini 4 Argon (Medium)` vs `Gemini 4 Argon (High)` routing requirement).

- **Blocking for clean contract hardening (1 Medium finding)**: `RawNumberSerializer` (`RemoteProviderSpaces.kt:68-79`) accepts non-numeric JSON primitives (`true`/`false`) on `deserialize` and emits raw unvalidated strings via `JsonUnquotedLiteral(value)` on `serialize` (JSON injection hazard if `ProviderSpaceResponse` is ever serialized to JSON).
- **Non-blocking advisories (2 Low findings)**: Uncaught `IllegalArgumentException` when caller passes an `Authorization` header containing CR/LF or non-ASCII characters (`RemoteProviderSpaces.kt:85, 90, 93, 98-101` / `ApiContract.kt:30-51`), and downstream cache/intent handling constraints for 10-minute signed proof URLs (`RemoteProviderSpaces.kt:42-48`).

---

## Findings

### [AF-1] Medium — `RawNumberSerializer` lacks JSON number syntax validation in `deserialize` and `serialize`

- **Severity**: Medium
- **Location**: `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt:68-79`
- **Failure Scenario**:
  1. **Deserialization accepts JSON booleans (`lines 70-75`)**: `deserialize` checks only `if (primitive == null || primitive.isString) throw SerializationException("expected a JSON number")`. In `kotlinx.serialization.json`, unquoted JSON booleans (`true`, `false`) decode into `JsonPrimitive` instances with `isString == false`. Consequently, a malformed payload `"areaSqm": true` or `"areaSqm": false` bypasses the check and succeeds with `detail.areaSqm == "true"` instead of failing with `ApiResult.Kind.PROTOCOL`.
  2. **Serialization allows raw JSON injection via `JsonUnquotedLiteral` (`lines 76-78`)**: `ProviderSpaceResponse` is a `public @Serializable data class`. Its `serialize` path calls `encodeJsonElement(JsonUnquotedLiteral(value))` without verifying that `value` is a valid JSON number token. `JsonUnquotedLiteral` writes its string verbatim and unquoted into the JSON output stream. If any caller or future state-persistence layer serializes a `ProviderSpaceResponse` whose `areaSqm` was constructed or copied with non-numeric text (e.g., `"0, \"status\":\"PUBLISHED\""`), arbitrary JSON tokens are injected directly into the serialized output.
- **Recommended Fix**:
  Validate `primitive.content` (in `deserialize`) and `value` (in `serialize`) against the RFC 8259 JSON number grammar (`private val JSON_NUMBER = Regex("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?")`) and throw `SerializationException("expected a JSON number")` when it does not match. Add a unit test in `RemoteProviderSpacesTest.kt` verifying that `"areaSqm": true` produces `ApiResult.Kind.PROTOCOL` and that serializing a non-numeric `areaSqm` throws `SerializationException`.

### [AF-2] Low — Malformed `Authorization` header characters throw uncaught `IllegalArgumentException`

- **Severity**: Low
- **Location**: `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt:85, 90, 93, 98-101` (with `core-data/src/main/java/com/dasisiheung/android/core/data/ApiContract.kt:30-51`)
- **Failure Scenario**:
  OkHttp's `Headers.Builder.checkValue` validates every `@Header("Authorization")` argument and throws `IllegalArgumentException` if the string contains `\r`, `\n`, or disallowed control/non-ASCII characters. Because `apiCall` (`ApiContract.kt:45-51`) only catches `CancellationException`, `IOException`, and `SerializationException`, a corrupted token or caller bug passing a newline/blank control character will crash the calling coroutine with an uncaught `IllegalArgumentException` rather than returning a structured `ApiResult.Failure` (or failing fast with a clear precondition contract). Note: OkHttp 4.9+ marks `"Authorization"` as a sensitive header and redacts its value from the `IllegalArgumentException` message, so the token value itself is not echoed in the exception message.
- **Recommended Fix**:
  Because `ApiContract.kt` is shared read-only context and `RemoteMemberApi` exhibits the same behavior, this does not block acceptance if treated as an explicit caller precondition. Optionally, either validate `authorization` in `RemoteProviderSpaces` (e.g. rejecting blank or CR/LF characters with a clear error/result) or document the precondition in `RemoteProviderSpaces` KDoc alongside a unit test verifying that `IllegalArgumentException` from a malformed `Authorization` header never contains the secret token text.

### [AF-3] Low / Informational — `SpaceProofResponse.url` (10-minute signed capability URL) requires strict non-caching by consumers

- **Severity**: Low (Informational / Boundary Contract)
- **Location**: `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt:42-48, 59`
- **Failure Scenario**:
  `SpaceProofResponse.url` is a pre-signed private-bucket URL valid for 10 minutes (`PRIVACY_POLICY.md:15`, `ProviderSpaceController.java:149`). Anyone possessing the URL within its 10-minute window can read the provider's ownership/lease proof document without sending an `Authorization` header. While `SpaceProofResponse.toString()` (`line 47`) properly redacts `url` and `originalName`, downstream UI/image-loader code could inadvertently cache the response on unencrypted disk (e.g., default HTTP/Coil disk cache keyed by URL), write `SpaceProofResponse` into `SavedStateHandle`/Room, or leak the signed query string via Referer headers or implicit `Intent`s.
- **Recommended Fix**:
  Keeping `val url: String? = null` on the DTO is appropriate for this contract task (further wrapper types would complicate serialization without preventing caller misuse). Add a brief KDoc note on `SpaceProofResponse.url` (or `SpaceProofResponse`) stating that callers must treat `url` as an ephemeral bearer capability (HTTPS only, no disk caching, no persistence across sessions, re-fetch on screen open).

---

## Answers to the 6 Review Questions

1. **`Authorization` header storage, caching, logging, or echoing (`RemoteProviderSpaces.kt:82-102`, `ApiContract.kt:30-55`, `RemoteAccounts.kt:43-46`)**
   - `RemoteProviderSpaces` and `RemoteProviderSpacesApi` pass `authorization: String` per request via `@Header("Authorization")` and never store it in fields, singletons, or caches.
   - `apiCall` (`ApiContract.kt:30-51`) discards caught `IOException` and `SerializationException` instances without logging or embedding exception messages in `ApiResult.Failure`.
   - `backendRetrofit` (`RemoteAccounts.kt:43-46`) attaches no logging interceptor or HTTP cache. (When future DI/app wiring constructs the production `OkHttpClient`, it must either disable `HttpLoggingInterceptor` in release builds or call `redactHeader("Authorization")`, and must not configure an unencrypted disk cache for authenticated `/api/v1/provider/**` responses.)
   - OkHttp redacts `"Authorization"` values if `Headers.Builder.checkValue` throws `IllegalArgumentException` on invalid header characters (see **[AF-2]**).

2. **`SpaceProofResponse.url` and `originalName` exposure and wrapping (`RemoteProviderSpaces.kt:41-48`, `RemoteProviderSpacesTest.kt:116-125`)**
   - `SpaceProofResponse.toString()` (`line 47`) prints only `"SpaceProofResponse(id=$id, proofType=$proofType)"`. Both `url` and `originalName` are omitted, and `RemoteProviderSpacesTest.toStringNeverShowsProofUrlNamesAddressOrCoordinates` (`lines 116-125`) verifies that `"SECRET"`, `"files.invalid/private"`, and `"계약서"` do not appear in `toString()` output of the detail, proof, or photo list.
   - `SerializationException` messages are swallowed in `apiCall` (`ApiContract.kt:49-51`), preventing malformed response snippets from leaking via `ApiResult.Failure`.
   - Nothing in `core-data` persists `SpaceProofResponse`. Wrapping `url` in an additional value class is not required at this layer, provided downstream consumers honor the non-caching rules noted in **[AF-3]**.

3. **Personal and location data (`address`, `latitude`, `longitude`, `unitNumber`, `reviewComment`, `title`, `thumbnailUrl`) in DTOs (`RemoteProviderSpaces.kt:26-64`)**
   - Keeping these fields on `ProviderSpaceSummaryResponse` and `ProviderSpaceResponse` is necessary and acceptable because the authenticated provider needs them to view and manage their own registered space and admin review feedback.
   - `ProviderSpaceSummaryResponse.toString()` (`line 33`), `SpacePhotoResponse.toString()` (`line 38`), `SpaceProofResponse.toString()` (`line 47`), and `ProviderSpaceResponse.toString()` (`line 63`) redact all PII, location coordinates, addresses, review comments, and URLs. Because `PageResponse<T>` and `ApiResult.Success<T>` delegate element formatting to each element's `toString()`, composite `toString()` calls also stay redacted.

4. **Error handling (`ApiError` retention and uncaught `IllegalArgumentException` on header newline) (`ApiContract.kt:15-55`)**
   - `apiCall` parses `ApiError(code, message, fieldErrors)` on non-2xx responses and `success == false` envelopes (`ApiContract.kt:34-35, 41, 53-55`). For these three `GET` endpoints (`spaces`, `space`, `proofs`), the client sends no PII in request bodies, so server validation errors will not echo client-submitted PII. Callers should still branch on `error.code` and avoid shipping raw `error.message` to third-party analytics/crash logs.
   - A header value containing a newline throws `IllegalArgumentException` from OkHttp, which `apiCall` does not catch. This matches `RemoteMemberApi` and does not leak the `Authorization` value in OkHttp 4.9+, though documenting the precondition or guarding against control characters is noted in **[AF-2]**.

5. **`RawNumberSerializer` (`areaSqm`) injection or parse risk (`RemoteProviderSpaces.kt:67-79`)**
   - **Yes — see [AF-1] (Medium).** `deserialize` currently allows JSON booleans (`true`/`false`) because `JsonPrimitive.isString` is `false` for booleans, and `serialize` passes `value` directly into `JsonUnquotedLiteral(value)` without verifying that `value` is a syntactically valid JSON number, creating a JSON injection sink if `ProviderSpaceResponse` is ever serialized. Restricting both `deserialize` and `serialize` with a strict JSON number regex resolves this completely.

6. **Provider-only GET contract assumptions (IDOR via `spaceId`, role enforcement) (`ProviderSpaceController.java:42, 64-75, 150-154`, `FRONTEND_GUIDE.md:128, 144, 164, 167, 360`)**
   - Server-side role (`PROVIDER` on `/api/v1/provider/**`) and ownership (`loginMember.id()` check returning 403 `NOT_SPACE_OWNER` or 404 `SPACE_NOT_FOUND`) are enforced by the backend, not the client.
   - The client **must not assume**:
     1. That knowing a `spaceId` or having loaded a space under one session permits displaying cached data after an account switch, logout, or role change — any in-memory state held by future ViewModels/repositories must be scoped to the active member session and cleared on logout or `401`/`403`.
     2. That `403 FORBIDDEN` / `403 NOT_SPACE_OWNER` should trigger token refresh — token refresh applies only to `401 EXPIRED_TOKEN` (`FRONTEND_GUIDE.md:144, 353`).
     3. That `SpaceProofResponse.url` is protected by `Authorization` headers once issued — it is a bearer signed URL valid for 10 minutes and must be fetched fresh when opening the screen (`ProviderSpaceController.java:149`).


---

## Recheck

### Metadata & Observed Model

- **Task ID**: `common-provider-read-contracts-2026-11-03`
- **Worktree / Branch / Base HEAD**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d` (uncommitted)
- **Verified Revision Hashes (`shasum -a 256`)**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt`: `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f` (matches request)
  - `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt`: `5e2730fee2e15f40ec6df8b9a4f1e793159553ab66891a325803fe2d074907f5` (matches request)
- **Observed Model & Effort**: **Gemini 4 Argon (High)** (active model selection confirmed as Gemini 4 Argon (High), system effort level `1.00`; satisfies the `security-critical` routing profile in `docs/orchestration/model-routing.json`).

### Per-Finding Verification

- **[AF-1] Medium — `RawNumberSerializer` JSON number grammar validation (`RemoteProviderSpaces.kt:70-86`, `RemoteProviderSpacesTest.kt:149-174`)**: **Resolved**
  - `private val jsonNumber = Regex("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?")` (`line 70`) is now enforced via full-string `jsonNumber.matches(...)` in both `deserialize` (`line 79`) and `serialize` (`line 83`).
  - On decode, JSON booleans (`true`, `false`), quoted strings, leading zeros (`01`), bare decimals (`1.`, `.5`), leading plus (`+1`), and `NaN` are rejected with `SerializationException` (mapped to `ApiResult.Kind.PROTOCOL` by `apiCall`).
  - On encode, non-numeric strings throw `SerializationException` before `JsonUnquotedLiteral(value)` is reached, eliminating the unquoted JSON injection sink.
  - The regex uses deterministic, non-overlapping sections (`.`, `[eE]`) with ASCII `\d` on the JVM, introducing no catastrophic backtracking (ReDoS) or Unicode digit ambiguity.
  - Unit tests `nonNumericAreaPrimitivesAreProtocolFailures` (`RemoteProviderSpacesTest.kt:150-163`) and `encodingRejectsNonNumericAreaAndKeepsValidTextVerbatim` (`RemoteProviderSpacesTest.kt:166-174`) cover both paths.
- **[AF-2] Low — Malformed `Authorization` header precondition (`RemoteProviderSpaces.kt:88-93`)**: **Resolved (Documented)**
  - `RemoteProviderSpacesApi` KDoc (`lines 90-91`) explicitly documents the well-formed header precondition (no CR/LF or control characters) and notes that OkHttp's `IllegalArgumentException` is not converted by `apiCall` (consistent with `RemoteMemberApi`).
- **[AF-3] Low / Informational — `SpaceProofResponse.url` bearer-secret & session-scoping rules (`RemoteProviderSpaces.kt:41-44, 92`)**: **Resolved (Documented)**
  - `SpaceProofResponse` KDoc (`lines 41-44`) documents that `url` is a 10-minute signed link working without `Authorization` and must be treated as a bearer secret (HTTPS only, no disk/image-loader caching, no `SavedState`/DB persistence, no logging, re-fetched when the screen opens).
  - `RemoteProviderSpacesApi` KDoc (`line 92`) documents that client state built from these reads must be scoped to the signed-in member and dropped on logout, `401`, or `403`.
- **New Issues Check**: None introduced.

### Recheck Verdict

**`accept`**
