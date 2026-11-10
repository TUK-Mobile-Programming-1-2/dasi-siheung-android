# Sol cross-review rebuttal

Runtime: **GPT-6.1-Sol high**, independently confirmed as recorded in `sol-initial.md`. Read `opus-initial.md` only after publishing my independent initial. Peer initial first observed at 2026-10-28 09:56 KST, within the five-minute wait window (polls no longer than 30 seconds). All locations below refer to the original common `core-data` paths at the manifest snapshot, not newly edited source. This is static adjudication; no code or tests were executed.

## Every peer finding challenged

### F1 — QUALIFY; reject the claimed source contradiction and blanket required fix

The availability cost is real: cancellation by A clears the store and invalidates waiting B, and a transient failed refresh signs the user out. But `@Transactional` does **not** prove every HTTP 5xx means the refresh token was unconsumed. A gateway can emit 502 after an upstream commit/response loss; response serialization can also fail after the service transaction returns. Source `AuthService.java:72-81` proves atomic server rotation, not atomic receipt by the client. NETWORK includes both pre-send and post-commit ambiguity, which `apiCall` does not distinguish.

The no-reuse-detection observation is correct for this source: an old token produces INVALID_REFRESH_TOKEN, without evidence of family revocation. Therefore retaining an ambiguous old token could be an availability policy; conservative clearing is also a defensible policy for the explicitly documented rotation seam. I do not call that choice a source-contract violation or require retaining all NETWORK/5xx tokens. An error that is *proven* pre-commit need not destroy a session, but that requires a distinguishable outcome/policy, not a blanket status rule. The user assignment requires safe rotation/cancellation; it does not specify this availability tradeoff.

Moving only the HTTP call into NonCancellable is insufficient for my SOL-2: cancellation can still interrupt `store.replace(tokens)` after that block. Any chosen solution must protect/clean up the **whole rotation commit** and bound network duration. N2 is relevant. Leader cancellation invalidating healthy waiters remains a policy concern to discuss, not a newly agreed runtime blocker.

### F2 — ACCEPT the liveness defect; qualify the security claim and proposed fix

This overlaps SOL-3's replay lock. A fully precise nested-read schedule is: closure invocation 1 immediately returns 401; after a successful refresh, invocation 2 calls another `session.readWithRefresh`. The outer replay holds the mutex at `Session.kt:68`; the inner read waits for the same non-reentrant mutex at line 38. This is a deterministic deadlock even though both closures are read-only. Session callbacks have no documented no-reentry precondition. Slow non-nested replays also block logout/login/snapshots.

However, "without any security gain" is too absolute: the current lock does prevent local logout from linearizing between line 69's epoch check and invocation of the replay. Server access-token validity is a separate issue. Simply releasing the lock and calling outside it creates that local check/invoke window. Fix with short state critical sections plus explicit epoch/admission/cancellation handling; do not keep the lock across the remote operation. Retain single-flight refresh separately.

### F3 — ACCEPT, expand SOL-3

Two distinct schedules are valid: the revoke HTTP call blocks subsequent login while holding the mutex even after local clearing; and cancellation in `store.read()` or `store.replace(null)` leaves credentials installed. A conforming store can suspend without violating atomic replacement. A new read can snapshot the newly incremented generation and still use the retained pair. This strengthens SOL-3 beyond its initial pending-refresh example.

The proposed short NonCancellable local transaction followed by revoke outside the state lock is directionally correct. It must also be able to acquire the state lock without waiting for F2's replay or the refresh HTTP call. Ordinary storage errors still need a defined contract; NonCancellable is not a promise that I/O cannot fail. Do not claim a successfully completed logout currently resurrects tokens.

### F4 — ACCEPT, duplicate of SOL-1; severity disagreement

The peer and I independently found the identical `beginLogin → A snapshot → B installation → A 401 → B replay` schedule. Ordinary refresh and new login are wrongly treated as the same token mismatch at line 45 because accepted login does not advance the epoch at line 27. I retain **P1 before wiring** because credentials cross an account boundary; absence of current consumers limits current exposure, not the repository's behavior. Peer's Low/Medium assessment is a severity difference, not agreement on priority. Advance the epoch on successful installation and preserve ticket invalidation semantics.

### F5 — REJECT as a current defect; optional stale-data policy

`Options.kt:18` describes a dependency-free consumer interface (OptionsReader exposes domain values rather than Retrofit types). It does not promise offline success indefinitely. The source sends a one-hour max-age, and the assignment explicitly calls for cache expiry/error/retry. Returning a failure once stale is consistent with that. Backend advice to fetch at startup and stable codes do not guarantee labels/options never need revalidation.

Returning cached data as an ordinary fresh `Success(...,200)` also hides a failed forced refresh and erases staleness. A stale flag or a consumer preserving its last displayed state could be a valid product decision; no current UI binding exists that proves "forms lose labels/codes." Queued retry-after-failure is observable but not a separate defect without a failure-coalescing/backoff requirement. Current retries are explicitly required to remain possible.

### F6 — QUALIFY the memory concern; reject the specific real-network status-loss fix

An unbounded `body.string()` is visible and creates another full representation of a large error. But the proposed peek/bound **at this location** does not bound actual network allocation in this dependency. Retrofit 3.0.0 buffers the entire non-2xx body before delivering a Response; see [official OkHttpCall.java, parseResponse, lines 203-219](https://github.com/square/retrofit/blob/3.0.0/retrofit/src/main/java/retrofit2/OkHttpCall.java#L203-L219). Thus a real hostile-body memory budget needs a limit before Retrofit buffering (plus a bounded parser). Treat as transport hardening, not a proven application-specific blocker with the proposed local fix.

For the same reason, a network IOException while reading a truncated error body occurs inside `call()` before `apiCall` has a Response/status at line 31. Wrapping line 34 cannot recover that status. A manually manufactured Response with an I/O-throwing ResponseBody can exercise the suggested branch, but that is not the standard RemoteAuthApi path. If preserving received headers on transport failures is a new requirement, it needs transport-level evidence/type plumbing. Reject the claim that the proposed parse catch fixes real truncated-401 refresh behavior.

Runtime/programmer exceptions escaping apiCall are not independently established as an actual failure for this source contract; swallowing all exceptions would mask defects. Agree this can be documented without a blocker.

### F7 — ACCEPT as a P2 acceptance-test gap

The current `SessionTest.kt:21-34` does not suspend its old-token request closure. Under runTest's standard scheduler, A reaches the IO context switch at Session.kt:47 while already holding the mutex; B starts but cannot snapshot at line 38. Even if IO finishes unusually quickly, B can only get the new token after A installs it. Both reads need not receive old-token 401s, so requestCount=1 does not prove reuse of another caller's refresh. This does not prove the single-flight implementation is broken; it proves the test does not cover that required branch.

Gate both first-call closures outside the mutex until both have captured the old token. Release their 401s, then gate refresh to keep the second waiter pending. Assert one refresh and two successful new-token replays, plus direct old/new invocation counts. Separately test SOL-1, SOL-2 and F2/F3 schedules. Keep current cancellation expectations only if the conservative invalidation policy is retained; F1 alone does not justify changing them.

## Peer integration notes and positive claims

- N1: agree a single repository instance must own a store when wired. No current singleton/DI wiring exists; multiple independently constructed owners are a future assembly risk, not evidence that current production code runs two refresh owners.
- N2: agree a bounded client is an integration prerequisite. backendRetrofit intentionally accepts a caller-provided client; System.kt's private bounded client is not automatically shared. Lack of a default at this seam alone is not a current connected-app failure.
- Agree source path/method/DTO mapping, nullable envelopes, success-only 200, enum/code forward compatibility, redacted SessionTokens, no direct credential logging, and coexistence with Auth.kt/System.kt. "No consumers" is consistent with the bounded report/assignment; I did not perform peer's live-worktree search myself.
- Agree storage/UI/DI, CREATOR mapping, UI policy alignment, OTP absence and proactive expiry are explicitly scoped gaps. A claim that every business mutation 401 must come from the pre-controller security filter is broader than these cached files establish; regardless, retaining the read-only replay contract is safe and no change is requested.

## My retractions and qualifications

1. **SOL-4 is withdrawn as a mandatory P2 defect.** Its late-success schedule is real, but I overstated the current contract: readWithRefresh explicitly specifies bounded read replay, not suppression of every response after logout. With no UI/cache consumer wired, stale data publication is conditional on future caller behavior. Retain an explicit epoch/response-delivery policy as an integration requirement or optional strengthening, not an independently proven current privacy exposure. If the team adopts invalidate-all-results semantics, the initial schedule is its regression case.
2. **SOL-3 is retained but made more precise.** Mutex ordering prevents resurrection after a *completed* logout; the required issue is availability/local-clear cancellation safety. F2/F3 add concrete nested-read and suspend-store evidence. No claim of an infinite production timeout is needed.
3. **SOL-1 and SOL-2 remain required.** SOL-1 concerns account identity, not token refresh alone. SOL-2 concerns the rotation commit outside the existing cancellation catch, independently of whether the product later chooses conservative clear or bounded completion on cancellation.

## Provisional adjudication

Request changes: SOL-1 (P1 account-boundary replay), SOL-2 (P2 cancelled rotation commit), expanded SOL-3 / peer F2-F3 (P2 lock liveness and cancellation-safe local logout), and peer F7 (P2 evidence gap). F1 policy, F5 stale-cache preference and F6 transport hardening are not accepted as additional mandatory defects. Peer rebuttal is pending; these are my evidence-based decisions, **not mutual agreement**.
