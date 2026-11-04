# Independent code review — common-provider-read-contracts-2026-11-03

Reviewer: common Codex, independent of Claude's implementation. Sole review write: this report; source, tests, existing reports, index and branch are unchanged. Review-only assignment: static inspection and reading existing evidence; no builds, tests, mutations, or real backend requests were run. Applied code-review-excellence and its review-techniques/review-patterns references.

## Revision and evidence

- Worktree `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d6a5f506c86255c6ab0dd8662a1bde2c7f`.
- Reviewed `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt`: SHA-256 `96790e9d765565c400de274a4b0a0c574a8b1071468bead6169a39b9e414806f`.
- Reviewed `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt`: SHA-256 `5e2730fee2e15f40ec6df8b9a4f1e793159553ab66891a325803fe2d074907f5`.
- Both hashes matched the requested revision before and after inspection. All 11 source-cache hashes matched `.cache/backend-pr-analysis-2026-11-03/manifest.json`, backend ref `57ebad8ac3c32a526aad30ef27cd7625db0e3c23`.
- Read the assignment brief, Claude report including Fix result 1, Argon initial/recheck report, pinned controller/DTOs, and existing ApiContract/Options/Session/RemoteAccounts context. Existing staged policy/roster WIP was preserved.

## Finding — nonblocking

### CR-1 · P3 / low: cancellation test proves caller cancellation, not cancellation of the HTTP call

Location: `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt:190-197` (test starts at line 182).

Failure scenario: suppose a regression allows the HTTP operation to finish in the background or delays cancellation until its response arrives. Cancelling the coroutine still makes `job.isCancelled` true; cancellation at the dispatcher return boundary can prevent `finished = true`. Both assertions can therefore pass even when the underlying HTTP operation was not cancelled promptly. There is no assertion on the underlying Call's cancellation/termination, nor a bounded completion gate for `job.join()`. The 30-second fixture delay is not an assertion of prompt cancellation. This is a missing regression proof, not a demonstrated runtime cancellation defect in the present implementation (which uses Retrofit suspend calls through the existing cancellation-propagating apiCall).

Suggestion: retain the useful throwing-API propagation assertion, and either name/report the second half as cancellation of result delivery only, or observe an injected OkHttp Call/EventListener cancellation/termination signal with a bounded gate. A non-cancelling transport mutation should fail that strengthened test. No new transport implementation or dependency is requested.

No P0/P1/P2 source defect was identified in this bounded, unbound read-contract change.

## Contract and implementation checks

- **Methods/paths/queries:** source lines 94-105 match the three pinned controller GETs. List uses optional `status` (null omitted) and `page`/`size`; detail/proofs use the Long `spaceId` path. All three expose an explicit Authorization parameter. There are no new mutations or guessed endpoints.
- **Shared foundations:** source lines 109-113 reuse apiCall, Envelope, PageResponse and PageQuery. backendRetrofit remains the existing factory, exercised by the tests. No duplicate Retrofit builder, token acquisition, refresh, DI, UI/Fake binding, or provider-source change is introduced.
- **DTO fields:** all fields of ProviderSpaceSummaryResponse, ProviderSpaceResponse, SpacePhotoResponse and SpaceProofResponse are represented without extra wire fields. IDs and fileSize are Long; price/count/order fields are Int; latitude/longitude match Java double. Required status/collection fields are deliberately strict while nullable textual, review, thumbnail/photo and optional reference values remain nullable. The Java response records do not declare a universal nullability guarantee; strict IDs/status/lists are coherent with their successful response factories, not a claim that every future malformed payload must decode. Missing required data yields the shared protocol-failure path.
- **Decimals:** areaSqm decodes from a JSON numeric primitive into its raw text, avoiding Double and preserving trailing zeros/high precision. The nullable wrapper preserves null without invoking the non-null numeric serializer. Full-string number grammar checks reject quoted/non-number primitives and prevent raw JSON injection on encode. No domain price/area validation or unsupported decimal arithmetic was added to these response DTOs.
- **Unknown values and times:** status/region/use/theme/facility/activity/proof codes remain strings. Calendar/date-time text is not parsed or assigned an invented offset. Nullable strings tolerate absent reference values and the existing Json configuration ignores unknown response fields.
- **Redaction:** all four DTOs override toString. The detail omits address, coordinates, titles/comments and nested URLs; photo omits URL; proof omits signed URL, originalName/contentType; summary omits title/comment/thumbnail. No logging, persistence or caching code was introduced. KDoc records proof URL bearer-secret treatment and caller session-scoping/header prerequisites. These are integration obligations, not implemented secure URL loading or session storage.
- **Scope:** only the two leased implementation/test files and Claude's report were added for this task. Existing staged orchestration changes predate this task and are not treated as part of its source diff. No Gradle/dependency/app/auth/provider implementation change was found for this slice. Existing security review recheck explicitly accepts these same hashes; this code review does not substitute for that review or expand it into runtime approval.

## Test quality and claimed results

The tests exercise the actual Retrofit JSON converter and local MockWebServer requests rather than mirroring only annotations. Changed GET methods/path/query/Authorization would break the corresponding request assertions. Long-to-Int/Double loss, decimal conversion/quoting, unknown-enum rejection, datetime conversion, malformed-number acceptance, and proof URL/original-name/location inclusion in toString would break their concrete payload/assertion cases. Non-JSON HTTP and unknown code tests assert the shared failure classification/status/code. Empty proof lists are asserted as success. Cancellation propagation is tested; wire-level cancellation evidence has the CR-1 limitation above. Not every individual DTO field has a mutation-catching assertion (for example all counts/nullable optional text combinations), but direct source comparison found no mapping defect. Test method names mentioning body leakage or Authorization redaction should not be read as proof of logging behavior beyond what is actually constructed/asserted.

Read existing `.cache/build/core-data/test-results/testDebugUnitTest/TEST-*.xml`:

| Suite | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| ApiContractTest | 4 | 0 | 0 | 0 |
| AuthValidationTest | 5 | 0 | 0 | 0 |
| OnboardingRepositoryTest | 4 | 0 | 0 | 0 |
| OptionsTest | 5 | 0 | 0 | 0 |
| RemoteProviderSpacesTest | 12 | 0 | 0 | 0 |
| SessionTest | 11 | 0 | 0 | 0 |
| SystemRepositoryTest | 4 | 0 | 0 | 1 |
| **Total** | **45** | **0** | **0** | **1** |

The XML timestamps are 2026-11-03T06:32:32–33Z. Thus the claimed 45 tests/0 failures/1 skip and new suite 12/12 agree with the existing artifacts: 44 tests passed, one was skipped. This is artifact corroboration, not an independent test rerun or cryptographic proof that those artifacts were built from these exact bytes. Claude's claimed temporary mutation experiment was read but not repeated or independently verified.

## Verdict

**accept** for the exact reviewed hashes as a common, unbound, read-only contract foundation. CR-1 is a low-priority test-evidence improvement and does not block this scope. No source fixes were made or required for this acceptance.

No build/test rerun, real API request, device/emulator/screenshot, production authentication, URL loading, provider UI wiring or storage submission was performed by this review. Integrating callers must still enforce bounded transport, valid headers, session-scoped state and signed-link handling. Acceptance here does not authorize commit/push/PR/merge/deploy or claim live deployment verification.
