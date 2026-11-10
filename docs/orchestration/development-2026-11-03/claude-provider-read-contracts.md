# common-provider-read-contracts-2026-11-03 — Claude report

## Assignment and model (checked before any source write)

- Task: `common-provider-read-contracts-2026-11-03`, sole writer, worktree `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common` (unchanged), HEAD `652a90d`.
- Assigned model: Sonnet 5.5 medium. Observed on this session after the user switched it with `/model`: `claude-sonnet-5-5` (Sonnet 5.5), `medium` effort as printed by `/model`. An earlier part of this session ran on `claude-opus-5-5[1m]`; it stopped before writing any source for this task and waited for the switch. Observed model is not a certification.
- Pinned backend: `57ebad8ac3c32a526aad30ef27cd7625db0e3c23`. The 11 source snapshot hashes in `.cache/backend-pr-analysis-2026-11-03/manifest.json` all match the files on disk.

## File ownership

| File | Access |
| --- | --- |
| `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt` | new, write |
| `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt` | new, write |
| this report | write |
| `ApiContract.kt`, `RemoteAccounts.kt`, `Options.kt`, `Session.kt`, Gradle, app, core-ui, feature-auth, feature-provider | read only |
| staged orchestration policy/roster WIP | untouched |

## Completion criteria

1. Three GET endpoints only: `api/v1/provider/spaces` (optional `status`, `page`, `size`), `api/v1/provider/spaces/{spaceId}`, `api/v1/provider/spaces/{spaceId}/proofs`.
2. `Authorization` is an explicit argument. No token acquisition, refresh, DI or UI wiring.
3. Reuses `backendRetrofit`, `Envelope`, `PageResponse`, `PageQuery`, `apiCall`/`ApiResult`.
4. DTOs match `ProviderSpaceSummaryResponse`, `ProviderSpaceResponse`, `SpacePhotoResponse`, `SpaceProofResponse`; no invented fields. Long ids and sizes, nullable fields, unknown status/enum strings, datetimes as raw strings and `areaSqm` as raw decimal text are preserved.
5. `toString` of DTOs does not expose proof URL, original file name, address or coordinates; Authorization is never stored or logged.
6. MockWebServer fixtures check method, path, query, Authorization, nullables, unknown codes, big ids, decimal, errors and cancellation. No production call.
7. `:core-data:testDebugUnitTest` result counts reported honestly. Acceptance waits for Codex review and Gemini Argon security review.

(Results are appended below after the checks run.)

## Result (2026-11-03, uncommitted)

Files written: the two new Kotlin files and this report only. No existing file was changed; staged policy WIP untouched; branch still `common`.

**What exists**
- `RemoteProviderSpacesApi` (Retrofit, 3 GET) and `RemoteProviderSpaces` (`list`, `detail`, `proofs`, all through the existing `apiCall`, `PageQuery`, `PageResponse`, `Envelope`; built with the existing `backendRetrofit`). `Authorization` is a required argument of every call; no token logic, DI, UI or Fake wiring.
- DTOs `ProviderSpaceSummaryResponse`, `ProviderSpaceResponse`, `SpacePhotoResponse`, `SpaceProofResponse` with exactly the backend record fields.
- Status, region, building use, theme, facilities, activity types and proof type are `String`s (unknown codes survive). Times are raw strings with no offset assumed (backend DTOs use `LocalDateTime`). Ids and `fileSize` are `Long`. `areaSqm` is the raw JSON number text via `RawNumberSerializer` (a quoted string is a PROTOCOL failure). `latitude`/`longitude` are `Double` and `dailyPrice` and counts are `Int`, as in the backend records.
- Required (non-null) fields: ids, `status` (detail/summary), `dailyPrice`, counts, lat/long, `fileSize`, `sortOrder`, the four lists of the detail. A response missing any of these is reported as a PROTOCOL failure rather than defaulted.
- `toString` of all four DTOs omits proof URL, original file name, address, coordinates, review comment, title and photo URLs.

**Tests (red then green)**
- Red: before the implementation existed, `:core-data:testDebugUnitTest --tests '*RemoteProviderSpacesTest'` failed to compile (unresolved `RemoteProviderSpaces`/`RemoteProviderSpacesApi`).
- Green: `RemoteProviderSpacesTest` 10 tests, 0 failed, 0 skipped (local MockWebServer only; no production call).
- Mutation check (temporary, restored byte-identically): converting the decimal through `Double` and printing the proof URL in `toString` made exactly 3 tests fail (`areaKeepsDigitsDoubleCannotHold`, `detailKeepsNullableFieldsDecimalLongsAndUnknownEnums`, `toStringNeverShowsProofUrlNamesAddressOrCoordinates`).
- Forced full `:core-data:testDebugUnitTest` (JUnit XML 2026-11-03T06:16Z): 43 tests, 0 failed, 1 skipped (the existing opt-in `SystemRepositoryTest`). `git diff --check` clean.
- Coverage: method/path/query/Authorization for all three endpoints; `status` omitted when null; paging query; nullables; unknown codes; ids and sizes above Int and 2^53; decimal trailing zero and 34-digit decimal; empty proofs list; 403 with unknown error code, 404 non-JSON, malformed success body, unreachable server; cancellation both of a throwing API and of an in-flight call (request reached the server, job cancelled, no result delivered).

**Command**: standard worktree-local Gradle command (`GRADLE_USER_HOME`, `ANDROID_USER_HOME`, `TMPDIR`, `XDG_CACHE_HOME` and project cache under `.cache`, `--offline --no-daemon`, `-I .cache/common-init.gradle`), `:core-data:testDebugUnitTest`. No new dependency.

**Not verified / limits**
- No real backend, device, emulator or ADB was used; the server behaviour comes only from the pinned source snapshot and local fixtures.
- Field optionality was derived from the Java records (Java `String`/boxed types become nullable, primitives required). If the server can ever omit a primitive field, decoding will report a PROTOCOL failure.
- A malformed `Authorization` value (for example containing a newline) makes OkHttp throw `IllegalArgumentException`, which `apiCall` does not catch (same as the existing member API). Callers must pass a well-formed header.
- The signed proof URL is kept in the DTO so a screen can open it; it expires in 10 minutes and must not be cached or logged by callers. This file does not store it anywhere.
- Upload/POST/PUT/DELETE endpoints, the existing Fake repository, the UI and the MIME/retention policy are not touched. These DTOs do not mean provider screens are connected to the backend.
- Acceptance is pending an independent Codex code review and a Gemini Argon security review (authentication header, personal location data and proof URLs are security triggers). This implementation is not a security approval.

## Fix result 1 — Argon review (AF-1..AF-3), 2026-11-03, uncommitted

Source of findings: `argon-security-review.md` (observed reviewer model there: Gemini 4 Argon Medium; the user says the session was then changed to High, so a High recheck of this exact revision is still needed).

- **AF-1 (Medium) fixed.** `RawNumberSerializer` now accepts only text matching the RFC 8259 number grammar, on decode (booleans, empty/quoted strings, `01`, `1.`, `.5`, `+1`, `NaN` become PROTOCOL failures) and on encode (non-numeric text throws `SerializationException`, nothing is written unquoted). Valid numbers (`0`, `-12.50`, `33.060`, `1e3`, `2.5E-2`) are kept verbatim.
- **AF-2 (Low) documented, no code change.** KDoc on `RemoteProviderSpacesApi` states the well-formed `Authorization` precondition and that OkHttp's `IllegalArgumentException` is not converted by `apiCall` (same as `RemoteMemberApi`). Whether OkHttp redacts the token in that message was reported by the reviewer and not verified here.
- **AF-3 (Low) documented.** KDoc on `SpaceProofResponse` marks `url` as a bearer secret: HTTPS only, no caching, no persistence, no logging, re-fetch per screen. The KDoc also records the session-scoping rule (drop state on logout, 401, 403).
- **Tests (red then green).** Added `nonNumericAreaPrimitivesAreProtocolFailures` and `encodingRejectsNonNumericAreaAndKeepsValidTextVerbatim`. Red before the fix: 12 run, 2 failed. Green after: `RemoteProviderSpacesTest` 12/12; forced full `:core-data:testDebugUnitTest` (JUnit XML 2026-11-03T06:32Z) 45 tests, 0 failed, 1 skipped (existing opt-in). `git diff --check` clean. No existing test was changed.
- Still pending: independent Codex review, Argon recheck of the exact updated revision under the High profile.

## Fix result 2 — Codex review CR-1 (P3), 2026-11-03, uncommitted

- **CR-1 fixed (test only).** `cancellationPropagatesAndInFlightCallIsCancelled` now injects an OkHttp `EventListener` and requires `canceled(call)` within 5 s of `job.cancel()` (the server delays the response 30 s), plus a bounded `withTimeout(5s)` on `job.join()`. The first half (a throwing API propagates `CancellationException`) is unchanged. `RemoteProviderSpaces.kt` is byte-identical to the Argon- and Codex-reviewed revision.
- **Mutation proof (temporary, restored byte-identically):** wrapping `proofs` in `withContext(NonCancellable)` made exactly this test fail (12 run, 1 failed); the prior version of the test could not detect that.
- **Green:** `RemoteProviderSpacesTest` 12/12; forced full `:core-data:testDebugUnitTest` (JUnit XML 2026-11-03T06:42Z) 45 tests, 0 failed, 1 skipped (existing opt-in). `git diff --check` clean.
- **Revision hashes now:** `RemoteProviderSpaces.kt` `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f` (unchanged); `RemoteProviderSpacesTest.kt` `7d2597355640e21c22a558da6e52fe2876434ab3d16fc2449b6df380ce3026c0` (was `5e2730fe…`). The Codex accept covers the old test hash; the Argon accept covers the unchanged source hash. The test-only delta is not security relevant, but a Codex recheck of the exact new test hash is the policy path.
