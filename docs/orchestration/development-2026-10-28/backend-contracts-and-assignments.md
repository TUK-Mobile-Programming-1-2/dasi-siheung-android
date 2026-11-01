# Backend-driven Android work assignments — 2026-10-28

Owner: test GPT/Codex coordinator. User requested that common/provider receive
roles and start development. This is a bounded implementation handoff to their
existing sessions, not authorization to merge/push/deploy or change product policy.
All writes/development commands stay inside the worker's own Android worktree.
Other Android worktrees and backend/web/infra/docs repositories are read-only:
no mutation, Git changes/fetch, build/test/install/generator/service execution.
Figma/Notion/Google Docs are read-only; no parent/global changes or symlink escape.
No new agents/worktrees/branches. Preserve all WIP and keep AI setup Git-ignored.

## Source authority and limitations

Backend main ec8b4a7619a70df70a6d57d3bfa068168c01e5ce includes merged PRs
#12 auth, #13 member, #16 paging/options. These exact source contracts are now
available for client implementation; earlier 'only ping in source' wording is
historical. Deployment is NOT verified: at 09:27 KST the documented HTTPS origin
returned 404 for ping, options, runtime OpenAPI and static OpenAPI. The committed
static OpenAPI still lists ping only. No production account/POST/credential test
is authorized. Do not mark live integration passed.

Sources: https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend
Read-only DTO/controller copies with hashes are in the test Android cache:
.cache/backend-contracts/2026-10-28/manifest.json. Other teams read this path by
absolute reference only; never execute/build the reference files.

Exact source-confirmed operations:

| Operation | Contract |
|---|---|
| POST /api/v1/auth/signup | email/password/name/phone/role; 201 ApiResult<MemberSummaryResponse>, no tokens |
| POST /api/v1/auth/login | email/password; 200 TokenResponse envelope |
| POST /api/v1/auth/refresh | refreshToken; 200 rotated access + refresh tokens |
| POST /api/v1/auth/logout | refreshToken; actual controller returns 200 success-only envelope (PR prose says 204) |
| GET /api/v1/members/me | authenticated profile |
| PATCH /api/v1/members/me | nonempty name and/or phone update |
| PATCH /api/v1/members/me/password | currentPassword/newPassword; success-only envelope |
| POST /api/v1/members/me/withdraw | password; success-only envelope |
| GET /api/v1/options | public; seven code/label groups, Cache-Control max-age=3600 public |

TokenResponse fields: tokenType/accessToken/accessTokenExpiresIn/refreshToken/
refreshTokenExpiresIn/member. Inspect the pinned DTOs for exact nullable/type
contracts. Access ~30min and refresh ~14days are defaults, not client hard-coded
lifetimes. Refresh rotates both tokens; concurrent expiry must use one refresh,
bounded replay and no recursive refresh or blind mutation retries.

PageResponse<T>: content/page/size/totalElements(Long)/totalPages/hasNext;
page defaults 0, size defaults 20 and range 1..100. No list business endpoint is
created by these DTOs. Options groups: signupRoles/regions/activityTypes/facilities/
buildingUses/commercialThemes/usePurposes. Requests persist code; UI displays label.
Suitable-theme links are not returned, so do not invent client recommendations.

## Product and API gaps — do not silently change screens

Current UI uses <=12-character general ID, 010 OTP, and password 8..20 with
letters/digits/symbols. Backend uses email as login ID, signup requires name,
password 8..64 with letters/digits, USER/PROVIDER roles. Keep current UI/Fake
binding until product alignment; CREATOR preference is not authorization and
maps to backend USER only at explicit boundary. Backend roles control access.
No OTP send/verify/login or logged-out password-recovery endpoint exists.
Authenticated password change is not password recovery. ADMIN signup forbidden.

Storage proposal c60df2860a4da48ab2c3bf3154f03a1e769e2340 is unmerged and has no
PR or upload controller/endpoint. It permits SPACE_PHOTO JPG/PNG/WEBP <=10MiB,
SPACE_PROOF PDF/JPG/PNG <=20MiB; client preparation may reference these as proposal,
never deployed guarantee. No multipart part names/path/URL contract is invented.
No Supabase keys or direct Supabase requests in Android. Local storage expiry
is not enforced and cannot certify production privacy.

## Single-writer assignments

| Team/session | Write root and files | Scope |
|---|---|---|
| common / term_8970fce4-096d-48d2-8a48-ec05e9641a0d | common worktree: core-data/src/main + src/test, core-data/build.gradle.kts only if essential, own report/lease | DTO/errors/OptionsRepository/paging first; backend Auth/Member clients and safe session foundation next; do not switch auth UI/DI |
| provider / term_1eed9d8b-5869-4d41-a138-1a150734442e | provider worktree: feature-provider/src/main + src/test, module build.gradle.kts only if essential, own report/lease | real local document/photo selection, bounded validation/preview/remove/state; typed host choice contract; no upload call, no shared network duplication |
| test GPT coordinator | this worktree: contracts/requests/handoff records only in this handoff | review/assembly follows separately; do not edit team worktrees |

Only Codex sessions currently exist in the two team inventories. Each is assigned
acting implementation for its own bounded files; final independent review remains
with test coordinator, who is not authoring those files. No existing Claude writer
is present in the enumerated team surfaces; before writes each team must record
its lease and confirm no concurrent writer/command.

## Acceptance and handoff

Common: DTO serialization, success-only envelope, fieldErrors, unknown fields/codes,
401 vs403, bounded single-flight refresh and cancellation/logout races, safe token
storage seam, options cache/error/retry, page bounds. Use existing tests/MockWebServer;
never claim fixture tests are live server integration. No credential/body logging.

Provider: cancellation leaves draft intact; real content URIs and metadata replace
fake attached=true; correct separate MIME/size policies; unknown size handled by
bounded IO; no raw byte arrays in SavedStateHandle; remove/restore/permission loss
and accessible status; successful local selection never says uploaded/submitted.
Existing equipment provision/cost categories are not server Facility enum values.

Provider remains library-only; cannot run its own Gradle root. Do not recreate
root scaffold or write test to obtain a build. Report standalone build unavailable;
coordinator can later assemble in test. Existing design tokens/registration layout
are preserved; any fresh Figma inspection requires its skill and read-only access.

Team completion: record changed files, actual checks and failures/unrun cases,
remaining API/product decisions in own report and hand off for review. No commit,
push, PR, branch sync or merge is authorized by this start instruction. No extra
sessions. This document records planned work, not implementation completion.

## Start evidence

Both existing team sessions accepted their bounded briefs and Orca observed
`turn_started` for each. Receipts are local ignored records in
`.cache/backend-contracts/2026-10-28/handoff/`. No new sessions, branches or
worktrees were created, no model/account substitutions, commits, pushes or merges.
This confirms work started; it does not certify code/tests or live API completion.
