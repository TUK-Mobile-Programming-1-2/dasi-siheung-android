# Joint code and security review

Reviewed current Android personal test source. GPT, Claude and Antigravity source-review reports received; coordinator cross-check completed. Both worker_done messages matched the dispatched Task/Dispatch IDs and were accepted; worker-release returned retained/external_terminal without stopping user-owned sessions. All deliveries acknowledged. No source fixes/commits/merges/pushes. Review reports and evidence only.

## Cross-check of Claude report by Codex

- CL-01 confirmed statically: no in-flight guards in all three auth methods. Current fake only delays, so medium robustness/concurrency fix, not demonstrated SMS flooding or auth bypass.
- CL-02 confirmed as future integration risk, not a current reproducible network crash: injected concrete FakeAuthRepository cannot throw network failures today. Catch/reset/cancellation tests required when abstraction and real auth are added; do not report an existing High vulnerability.
- CL-03 confirmed cosmetic TTL and unrestricted resend. No real SMS or OTP validation exists. Server policy unresolved; client cooldown cannot substitute for server rate limiting. Pre-integration gate, not present SMS abuse.
- CL-04 load/version race possible at public VM API; claimed UI retry during action not independently reproduced. Current fake returns current mutable repository requests after delay, so stale network response scenario is primarily future integration risk.
- CL-05 future real-server concurrency behavior; fake state has no independent external actor. Refresh strategy should be designed with API errors.
- CL-06 rejected rows disappear, confirmed. Rejected status/history contract is unconfirmed, so do not invent enum/state as a mandatory security fix.
- CL-07 confirmed guard gap at public VM API: arbitrary step or final submit bypass can send invalid fake draft. Current UI only calls goToStep(3), so no normal user bypass demonstrated. Low defensive validation.
- CL-08 confirmed client limits/date validation gaps. Currently only in-memory fixtures, no upload or persistence, so low robustness + future server validation contract.
- CL-09 confirmed raw System error envelope/exception messages; debug-only displays today, no actual credential exposure proved. Low; keep production errors typed/generic.
- CL-10 double callback possible after queued DataStore edits, confirmed statically; no navigation UI reproduction. Low idempotence fix.
- CL-11/12 agree: local role is not authz; native SDK key needs app restrictions. External release keyhash registration remains unverified, not claimed absent from direct console inspection.
- CL-13 missing auth VM/role/cancellation tests confirmed by source listing. Counts corrected to current actual results: core-data5 (one skip), auth2, provider13 = 20 discovered,19 passed,1 skipped.

## Completed validation

Offline local checks exit0: core-data/auth/provider testDebugUnitTest, app assembleDebug, lintDebug, processReleaseMainManifest. Lint0errors7warnings. No debug preview/check Activities in processed release manifest. No device/exploit checks in this review. Working and reachable local history heuristic secret scan0matches (348files,136blobs); not exhaustive. Resolved debug runtime report148coordinates queried against OSV0matches; no promise of complete coverage or vulnerability-free dependencies. See JSON evidence and codex.md.

## Cross-check of Antigravity report by Codex

- AG-01/02 confirmed as C-03/C-01 (static paths); both independent reviewers agree. Cleartext flag permits HTTP for HTTP-stack callers honoring platform policy; it does not turn HTTPS requests into HTTP. Current implemented first-party ping has no credentials.
- AG-03 missing finish confirmed against Kakao official lifecycle, but report asserts a native leak more strongly than evidence supports. No heap/leak reproduction was run; classify as missing lifecycle cleanup with potential retained resources, not a measured leak.
- AG-04 FLAG_SECURE absent, confirmed. Treat as low product/security-policy hardening. Phone/ID and masked password can appear in screenshots/Recents; masked password is not shown as plaintext. No evidence of arbitrary background-app capture; capture requires relevant OS permission/user-mediated capability. Do not claim password disclosure was reproduced.
- AG-05 raw mapped ping envelope in exception confirmed; correction: ApiResponse contains success plus typed Ping(status/serverTime), ignoreUnknownKeys drops other body fields. It does NOT contain HTTP headers or arbitrary response error body via the interpolation. Other caught exceptions remain raw Result failures, displayed only in debug today. Low exposure/production error design item.
- AG-06 lack of text caps confirmed. Suggested 50/128/200 limits are proposals, not established server policy. Do not silently truncate passwords: reject with explicit agreed maximum and preserve intended authentication input. No memory DoS experiment performed.
- Source-set isolation is confirmed; Codex additionally inspected processed release manifest. No release APK assembled or inspected in this review, so avoid Antigravity wording implying direct binary verification.
- Backup conclusions and native client key distinction agree. No provider-console inspection or full SDK internal storage inspection was done, so persistent-data conclusion is limited to first-party repositories inspected.

## Consolidated outcome

No confirmed Critical/High exploit in inspected current fake-data Android scope. This is not security certification or release approval. Request changes on medium robustness/UX/defense-in-depth items before expanding integration:

| ID | Priority | Concrete change | Suggested next owner |
| --- | --- | --- | --- |
| R1 | Medium | Guard duplicate OTP/login/role operations; add auth VM behavior tests | Claude, after exact source assignment; Codex independent review |
| R2 | Medium | Persistent fake-auth indicator; remove unsupported SMS auto-input/delivery promise | Claude; Antigravity verify resulting UI |
| R3 | Medium | Limit debug HTTP exception to emulator host using Network Security Config | Codex configuration owner; Claude independent review |
| R4 | Medium | Pair MapView lifecycle with finish at destruction | Claude; Codex independent lifecycle review |
| R5 | Low | Opt-in live backend test; finite probe read timeout and response validation | Claude; Codex tests review |
| R6 | Low | Bounds/final draft validation; explicit agreed input limits; typed generic errors; role single navigation | Claude after contract clarification where necessary |

Before real auth/uploads/release: confirmed HTTPS origin and fail-fast release config; server authz/OTP TTL/attempt and resend limits; upload MIME/size/content validation; token storage/backup/extraction policy; native SDK release restrictions; dependency verification/checksums and CI advisory monitoring. None are claimed implemented. Browser CSRF/CSP/cookie controls, SQL/RLS and blockchain examples N/A in inspected native scope. Admin-web/backend were not audited by this three-agent round.

Source unchanged across 43 hashed code/config files during review snapshot check. Report/evidence paths: plan.md, codex.md, claude.md, antigravity.md, secret-scan.json, dependency-scan.json, dependency-runtime-scan.json, source-hashes.json. No source fixes, commits, merges or pushes in this review.
