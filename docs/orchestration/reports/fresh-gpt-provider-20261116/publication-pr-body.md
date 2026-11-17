Adds the #96 per-space received-application flow and pending-row detail action, #97 availability ranges and full-screen photo viewer, and #99 per-space received reviews while keeping the overall summary entry.

Applications and reviews send `spaceId` on every scoped page, read beyond the old 50-page cap, and fence late scope responses. Review resets remain available for empty/error states; scoped results preserve account choices/badges. Photo requests reuse provider URL policy and bound decoded dimensions to 1024–4096 pixels; date summaries include the year across year boundaries.

Normally merged `origin/test` at `c6d7df5` (PR #102) into provider; the only conflict was an append in `docs/orchestration/requests.md`, resolved by retaining both proposals. Common/creator/debug-host source is unchanged against test. Independent source reviews: coordinator reviewed provider `245daff`; provider reviewer rechecked common `be17a08` C1/C2/R1–R7. Coordinator will review the combined PR head before merge.

Validation on combined source merge `57f2b455cd2e3820254cfec6bc23b48dfbf7a858`:
- Existing JBR offline `testDebugUnitTest :app:assembleDebug :app:compileReleaseKotlin :feature-provider:lintDebug :core-data:lintDebug :app:lintDebug`: exit 0; 784 declared, 783 passed, one intentional live-backend skip; zero failures/errors.
- Lint has 9/1/9 inherited warnings, no errors/fatals; inherited common Kotlin/Java constructor-reference warning remains.
- Existing `node --test tests/api/contract_verification.test.mjs`: 6/6 passed; public/read-only API and admin access-boundary checks.
- `git diff --check` passed; unrelated WIP preserved. Evidence: `docs/orchestration/reports/fresh-gpt-provider-20261116/publication.md` and `publication-validation.json`.

Coordinator's earlier S10 fixture checks cover scoped requests/reset/pending detail, review/reset and availability rendering on the prior provider APK; the combined APK has not been run on device. Physical viewer gestures/large-image memory, production account/process/URI restoration and authenticated feature-API/real FCM behavior remain unverified. No auto-merge; coordinator owns further review, merge and retest.

Refs #96, #97, #99.
