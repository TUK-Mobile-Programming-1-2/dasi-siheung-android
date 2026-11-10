# Security review request — common-provider-read-contracts-2026-11-03

To: Gemini 4 Argon (profile `security-critical`, i.e. `gemini-4-argon-high`; routing: authentication/authorization is a critical trigger). Prepared by common Claude; dispatch is the coordinator's. Not sent by Claude: `teams.json` lists no current security terminal (`shared-security-review`: `not-dispatched-capacity-check-required`).

- Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d`, changes uncommitted.
- Pinned backend source: `57ebad8ac3c32a526aad30ef27cd7625db0e3c23` (snapshots and sha256 in `.cache/backend-pr-analysis-2026-11-03/manifest.json`).
- Files to review (read-only for the reviewer):
  - `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt`
  - `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt`
  - implementer report: `docs/orchestration/development-2026-11-03/claude-provider-read-contracts.md`
- Reuse context (unchanged, read-only): `ApiContract.kt` (`apiCall`, `Envelope`), `RemoteAccounts.kt` (`backendRetrofit`).
- Evidence already produced: `:core-data:testDebugUnitTest` 43 tests, 0 failed, 1 skipped; new class 10/10; mutation check (3 expected failures). Local MockWebServer fixtures only; no device, no production call.

## Questions for the review

1. `Authorization` is a caller-supplied header on all three GETs. Any path that stores, caches, logs or echoes it (including exception text, `toString`, OkHttp logging)?
2. `SpaceProofResponse.url` is a 10-minute signed private-file link; `originalName` is user content. Are they exposed through `toString`, errors or any persisted state? Should the URL field be wrapped further?
3. Address, coordinates, unit and review comment are personal/location data. Is the `toString` redaction enough, and is keeping them in the DTO acceptable?
4. Error handling: `apiCall` keeps `ApiError` (code, message, field errors) from the server body. Any leakage risk? A header value with a newline throws `IllegalArgumentException` (uncaught, same as the existing member API): acceptable?
5. `RawNumberSerializer` (`areaSqm`): any injection or parse risk in `JsonUnquotedLiteral` use or raw-text decoding?
6. Anything in the provider-only GET contract (IDOR via `spaceId`, role enforcement) the client must not assume? Server-side enforcement is only visible in the pinned source.

## Boundaries for the reviewer

Report only, written to `docs/orchestration/development-2026-11-03/argon-security-review.md` in this worktree (or the destination the coordinator names). No source fixes, no builds/tests unless the coordinator allows, no network calls to the real backend, no secrets, no other worktrees, no commit/push. Findings go back to the common Claude for correction, then the same reviewer rechecks the exact revision.
