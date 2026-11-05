# COMMON swagger mapping — handoff to the user-designated Opus terminal (2026-11-05)

From: Claude Sonnet 5.5 (term_6a3dfa29-204c-45c0-abd6-07736995de95), at the user's direct request.
To: term_7f136fff-9ba8-4132-9290-ff86c9e46715 (tab 260d0439-278f-433a-91ec-c5890f243611).
Task: task_8b1f7f59b3ad, dispatch ctx_cf60e3ec6ffc, coordinator term_a8b8042f-2ca8-42f4-a42d-1483566c3cea.
Nothing of the mapping has been implemented yet. Only the gate below was done. Observe and report your own model/effort honestly; do not claim what you cannot read.

## Ownership gate (recorded by the previous owner)
- Worktree /Users/woojin/orca/workspaces/dasi-siheung-android/common, branch common, HEAD df59f231c43a62dadf6162a6c1ceb03cd3ec5087.
- Preexisting uncommitted WIP to PRESERVE (user-directed, earlier today): `app/src/debug/.../CommonPreviewActivity.kt` (debug "open report" button),
  `core-data/build.gradle.kts` (-PdasiDebugApiBaseUrl debug base URL property), `feature-common/.../CommonNavigation.kt` (NavController.openReport, ReportKinds),
  `feature-common/src/test/.../ReportEntryTest.kt`.
- Lease: core-data (NOT RemoteProvider*.kt / their tests), feature-auth, feature-common auth/common integration, app composition,
  and `docs/orchestration/development-2026-11-05/swagger-mapping/common-mapping.md`. No feature-provider, no user screens (Kim Yeji owns), no other worktree.
- Idle screens do not prove other writers stopped: confirm no concurrent writer before source writes; ask the coordinator about concrete conflicts.

## Coordinator authorization (msg_cb6864a91454), applies to whoever executes
Standard milestone: read all 78 operations, map the assigned 46 (owner=common in operations.json), implement ordinary missing adapters
(DTOs, Retrofit endpoints, mappers, focused tests) in small file-leased batches on existing network/session/repository seams.
If you are verified Opus 5.5 high you may also take the complex items (auth/session storage, refresh locking/replay, cross-module composition,
identity guards, product auth policy). Otherwise mark those as complex handoff items. Publish common-mapping.md with reusable seam details EARLY so provider can read it.
Completion must separate "standard delivered" from "complex pending".

## Original brief (condensed, binding)
- Read: AGENTS.md, CLAUDE.md, docs/orchestration/README.md in this worktree; canonical `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/docs/orchestration/`
  session-policy.md, model-routing.json, branch-policy.md, fallback-policy.md/json, shared-skills.md, and docs/integration/android-frontend-implementation-guide.md.
- Frozen evidence (read-only): `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/docs/orchestration/development-2026-11-05/swagger-mapping/`
  live-openapi.json (sha256 6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b, HTTP 200, 78 operations, 124 schemas), operations.json, swagger-config.json, receipt.json, common-task.txt, provider-task.txt, plan.md.
  Read the WHOLE spec (operations, referenced schemas, enums/required/nullability, multipart/binary, auth, paging, errors, date/time units). REST Docs is supplementary; flag conflicts. Re-fetch the live schema read-only at the end to detect drift; do not replace frozen evidence.
- Implement method/path/params/headers/content-type/DTO/envelope/error/status mapping exactly. Connect supported existing UI -> VM -> repository -> remote so production never silently uses fixtures; debug fixtures stay debug-only.
  Never fabricate success/tokens/IDs/inputs/capabilities. Handle unknown enums, page boundaries, nullable/error responses, expired auth, duplicate mutations. NO automatic mutation replay on refresh. Redact tokens/PII; never log bodies/secrets.
  Do not translate ID/phone UI into email auth without a confirmed policy; report UI/API mismatches specifically.
- Tests: serialization + HTTP request/response tests (success/error/empty/401/403/validation/paging). Run the module tests/compilation available here. Nonzero build/test = failure to fix or blocker. Only public read-only GETs against production, low volume.
  No signup/login with guessed credentials, no OTP, upload, submit/approve/reject/delete/report/withdraw, no load/security attacks. Production mutations stay "unrun". Mock pass != live integration.
- Strict boundaries: write only in this worktree and assigned files; other worktrees/backend/web/infra/docs/pinned backend read-only; Google Docs/Figma/Notion read-only (no comments); no device control, no uninstall/clear data;
  no commit/push/PR/merge; no new sessions/agents/branches/worktrees; never push main/test/integration; admin-only 14 ops are inventory-only (no admin clients/roles/screens).
- Delivery: per operation method/path/id -> owning module/file/class -> request/response + UI wiring status -> tests -> live verified/unverified/blocker; changed files, hashes/revision, exact commands/results/unrun checks.
  Every operation of the 78 listed with one owner or exclusion reason. Full acceptance later needs independent Codex + security Argon reviews of the exact revision.
- Report path: docs/orchestration/development-2026-11-05/swagger-mapping/common-mapping.md. Finish with `orca orchestration send --type worker_done` using YOUR terminal handle as --from
  (the coordinator was told of the handoff; if it rejects the dispatch id, ask it for a fresh one).

## Facts worth knowing
- Live API (public /v3/api-docs, read earlier): 65 paths including auth (login/logout/refresh/signup), members/me (+password, withdraw, favorites, reviews), conversations (+messages/read/unread-count),
  reports (POST /reports), community posts/comments, spaces, applications, reviews, favorite, options, system/ping, provider/*, admin/*. The frozen 78-operation file is authoritative.
- The common repositories are Pending in release (writes throw PendingBackendException; logout/withdraw Unavailable). debug uses fixtures. `AuthenticatedSession`/`SessionSnapshot`/atomic `signOut(expected)` seams exist; a real auth adapter and secure session store do NOT.
- RemoteProviderSpaces.kt / RemoteProviderSpacesTest.kt are accepted and protected. `-PdasiDebugApiBaseUrl=<https base URL ending in />` builds a debug APK against the real server.
- Gradle: `.cache/tmp/g.sh` (offline, worktree caches; AGP 9.5.0 and aapt2 are cached now). All builds/tests stay inside this worktree.
