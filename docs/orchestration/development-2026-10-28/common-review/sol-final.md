# Sol final adjudication — common core-data snapshot

**Verdict: request changes before accepting or wiring the session foundation.** Three runtime findings and one acceptance-test gap remain. Source DTO/endpoint mapping is accurate. No current UI privacy incident or live integration success is claimed.

## Review identity, ownership and checks

- Reviewer runtime: **GPT-6.1-Sol high**, Codex v0.164.0, confirmed from current Orca terminal metadata and rendered screen for `term_10e59df5-e258-449c-be9d-e177bf7b6ff5`, matched to `sol-launch.json`. No model substitution.
- Independent initial published before any peer review was read: [sol-initial.md](sol-initial.md). Opus initial was found within the five-minute wait window, using polls separated by at most 30-second sleeps. [sol-rebuttal.md](sol-rebuttal.md) challenges every F1–F7 claim and the integration notes. `opus-rebuttal.md` was already available at the first check after my rebuttal, within the three-minute allowance, and was read before this final.
- Review-only writes: my three `sol-*.md` files in this directory. No implementation writes, new sessions/agents, branches, Git mutations, shared-worktree builds/tests, installs, generators or services.
- Read required project/model-role guidance (AGENTS.md), orchestration README, skill inventory, code-review-excellence and both references, current assignment/source plan, common's report, all eleven manifested source/test snapshot files, the snapshot module build file, and cached backend source contracts. All eleven snapshot hashes and all 26 cached reference hashes matched their respective manifests. This is **static review**, including hand-traced schedules; none of the proposed regressions below was executed.
- Common's reported 16 passing fixture tests and one skipped live test were not rerun or independently certified. App build/lint, actual unit tests, devices/Keystore, network interruption fixtures and live APIs were not run. An official Retrofit source file was read to resolve a peer claim; that is source research, not an API integration call.

All finding locations refer to the original common root:
`/Users/woojin/orca/workspaces/dasi-siheung-android/common/`.
Sources were inspected at the immutable local `snapshot/` copies, whose line numbers are preserved. Main source package: `core-data/src/main/java/com/dasisiheung/android/core/data/`; tests: the corresponding `core-data/src/test/java/` package.

## Required findings

### 1. SOL-1 / peer F4 — P1: a pending login can replay account A's read as account B

**Location:** [Session.kt:27](/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt:27), related lines 25, 38, 43–45, 69–70.

**Reproduction:** A's tokens are stored. Begin a B login, making generation `g`. Before its response, start a read that snapshots `(g,A)` and pause its first call. Accept B's login using its ticket: line 27 stores B without changing `g`. Resume A's call with 401. The epoch guards pass; line 45 treats B's different refresh token as another caller's rotation. Line 70 executes A's original closure with B's Authorization.

**Impact:** the helper crosses an authenticated account boundary. A read can carry A-specific identifiers/context and return B-authorized results to that consumer. There are no connected consumers now; this is a reproducible repository defect that must be fixed before connection, not evidence of current screen exposure.

**Smallest fix:** increment the session generation on successful token installation under the existing ticket check. Keep ordinary refresh in the same account epoch. Test specifically the window after beginLogin and before replacement, asserting no B-authorized replay of A's read.

**Evidence:** line 27 does not advance generation; lines 43/69 compare the unchanged snapshot epoch, and line 45 only compares refresh-token strings. Cached `AuthService.java:60-65` logs in the requested member, while `:72-81` rotates the existing member's session; those transitions cannot share the same identity-change test. Both independent reviews found this exact schedule.

**Adjudication:** defect agreed. Opus raises its initial severity to P2 and notes the absence of a current login-with-existing-session UI. I retain P1 before wiring because of the account boundary. This priority difference is unresolved; neither reviewer claims current UI exploitation.

### 2. SOL-2 — P2: cancellation during the refresh commit retains the consumed token pair

**Location:** [Session.kt:57](/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt:57), cancellation catch limited to lines 46–52; suspend-store contract at 9–13.

**Reproduction:** supply a store that atomically assigns only after a cancellable gate in `replace(nonNull)`; its clear operation can complete immediately. Return a successful rotated pair from refresh, wait until line 57 enters the store gate, then cancel the read job. Cancellation bypasses the earlier catch. Old tokens and generation remain. The next expired-token read sends the consumed refresh token.

**Impact:** avoidable valid-token loss, an invalid-token request and forced sign-in. The pinned backend does not show token-family reuse revocation, so this is an availability/transaction defect, not a claim of a reuse-detection security event. Atomic pair replacement does not imply noncancellable replacement.

**Smallest fix:** protect the whole rotation/outcome/commit boundary, not only the HTTP call. On cancellation after possible consumption, either finish the bounded rotation and new-pair commit noncancellably, or noncancellably clear/invalidate the unusable old pair, then propagate cancellation. A storage-error outcome also needs an explicit contract. Use a suspending store fixture; the current immediate MemoryStore cannot expose the issue.

**Evidence:** the catch ends before `when(result)`; `store.replace(tokens)` is outside it. Backend `AuthService.java:72-81` deletes the old refresh token before issuing its successor. Existing `cancelledRefreshClearsPossiblyRotatedCredentials` cancels inside auth.refresh, not during the commit.

**Adjudication:** Opus explicitly accepts this previously missed defect and P2 availability impact. Opus prefers bounded NonCancellable refresh+commit; I accept that option but do not claim agreement that it is the only permitted cancellation policy. A NonCancellable network block alone is insufficient.

### 3. SOL-3 / peer F2–F3 — P2: state locking blocks logout and replay composition; local clear is cancellable

**Location:** [Session.kt:30](/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt:30), related lines 31–34, 42–64, 68–70.

**Reproductions:**

1. Hold a refresh response at line 47, then invoke logout independently. It cannot increment generation or clear storage until the network operation releases the mutex. The same happens while a replay is pending at line 70.
2. Make the read closure return 401 on invocation 1. On invocation 2 after refresh, have it perform another `readWithRefresh`. The outer replay owns the mutex at 68; the inner call waits on it at 38. No documented read-only precondition forbids nested reads, and the mutex is non-reentrant. This deadlocks until cancellation, independently of a slow server.
3. In logout, let a conforming suspending `store.read()` or `store.replace(null)` pause after generation is incremented, then cancel. Tokens remain stored. A subsequent read snapshots the new generation and can use them. Separately, a slow revoke call at line 34 holds the mutex after local clear and blocks a new login.

**Impact:** local logout is delayed by unrelated remote work or interrupted before clearing; composed reads can deadlock, and authentication operations block each other. No resurrection after a successfully completed logout is alleged: current mutex ordering prevents that sequence.

**Smallest fix:** make local epoch invalidation and clearing a short cancellation-safe transaction, and perform revoke/replay outside the state mutex. Keep refresh single-flight with separate coordination and validate the epoch before any late commit. Define admission/cancellation behavior for a replay racing local invalidation rather than assuming an unlocked pre-call check is atomic with invocation. Add independently gated refresh/replay/logout/store schedules.

**Evidence:** remote suspensions are lexically inside the same state lock; logout's generation increment follows acquisition; store methods are suspend functions without a noncancellable guarantee. The existing race test only suspends the first read, which runs outside the mutex, and returns 401. It does not cover these schedules.

**Adjudication:** both reviews accept replay/revoke lock liveness and unsafe local-clear cancellation. Opus considers nested session use a misuse pattern and would minimally allow refresh HTTP to remain under the lock with bounded timeouts; I do not infer a no-reentry contract and retain the refresh-versus-local-logout issue at P2. They agree separate coordination plus epoch validation is a correct broader fix. Holding the lock does provide a local ordering guarantee; the peer's initial absolute “no security gain” wording is not adopted.

### 4. Peer F7 — P2 acceptance gap: the refresh-once test does not create two stale-token 401s

**Location:** [SessionTest.kt:21](/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/test/java/com/dasisiheung/android/core/data/SessionTest.kt:21), especially 29–32.

**Reproduction/trace:** with runTest's standard scheduler, A reads the old tokens and its immediate closure returns 401. It acquires the state mutex and switches to IO for refresh while holding it. B cannot even snapshot its tokens at Session.kt:38 until A installs the new pair. B then performs a successful first call with the new token. The test can pass without exercising the “another caller already refreshed” branch at Session.kt:45.

**Impact:** one refresh request and two successes do not prove the specified concurrent-expiry/single-flight behavior. This is a missing acceptance proof, not evidence that the current branch itself performs two refreshes.

**Smallest fix:** gate both first-call closures until both have observed the old Authorization; release their 401s and hold refresh long enough for a waiter. Assert one refresh, both old-token first attempts, both new-token replays and success for each caller. Add separate schedules for findings 1–3, rather than duplicating implementation details.

**Evidence/adjudication:** the fixture closure never suspends before returning 401; the second read's snapshot needs the already-held mutex. Opus identified this; I accept it. It qualifies common's reported test coverage, without disputing that its reported command may have passed.

## Retractions, policy differences and nonblocking observations

| Item | Final Sol position | Peer position / unresolved part |
|---|---|---|
| Initial SOL-4: late successful first response after logout | **Retracted as mandatory P2.** Trace is real, but no connected consumer or invalidate-all-results contract establishes the claimed current privacy impact. Define session-epoch result delivery during integration; a post-call guard alone also has a check/delivery window. | Opus treats it as P3 improvement and favors consumer session scoping. Agreement that the mechanism exists; no required blocker retained here. |
| F1: clear on every refresh failure/cancellation | Availability tradeoff requiring a policy decision. Reject blanket source-contract-violation rationale and automatic retention of every NETWORK/5xx token. Catch/commit correctness remains required as finding 2. | Opus keeps P2 and prefers retaining old tokens on transient failure plus bounded NonCancellable refresh+commit. It retracts “all 5xx mean not consumed.” No agreement on required availability policy. |
| F5: expired options plus network failure should return cached Success | Reject as a demonstrated defect. One-hour expiry/error/retry is consistent with the assignment. No UI exists that proves lost form options; stale-success semantics need an explicit flag/policy. | Opus retains Low/P3 under its reading of the OptionsReader KDoc. “Without a network dependency” describes interface coupling in my reading, not indefinite offline success. |
| F6: unbounded error bodies | Nonblocking transport-hardening observation. A parser cap alone cannot cap Retrofit's prior buffering. | Opus retains P3; no transport limit was validated. |
| F6: catch error-body IOException at line 34 to preserve truncated-network 401 | Reject that diagnosis/fix for standard Retrofit calls: buffering can fail inside call() before apiCall receives the Response/status. A custom synthetic ResponseBody is a different seam. | Opus retains Low/P3 in its rebuttal, which had not addressed my later Retrofit-source evidence. Unresolved; do not label agreement. |

The Retrofit distinction follows its version-pinned [official parseResponse implementation](https://github.com/square/retrofit/blob/3.0.0/retrofit/src/main/java/retrofit2/OkHttpCall.java#L203-L219): non-2xx bodies are buffered before Response delivery. A limit before that buffering is needed to bound hostile-body memory; a new transport failure type would be needed to retain headers from failed buffering. These are source-level conclusions, not executed network experiments.

For F1, the server transaction can commit while a gateway/client loses the response. Atomic server rotation does not guarantee client receipt. Conversely, this source has no demonstrated reuse-family revocation, so conservative token clearing should not be presented as a backend mandate. My finding 2 is specifically about the unprotected local commit under the implementation's stated policy; it does not rest on inventing a server security penalty for reuse.

## Confirmed contracts and scoped remaining work

Auth/member methods and paths match the cached controllers and DTOs. Signup is 201/member-only; logout/password/withdraw accept success-only 200 envelopes. Nullable data is intentional for those operations; OptionsRepository requires non-null data before caching. Seven option groups, code/label strings, unknown error codes/member roles/status strings, page Long totals and query bounds match source. apiCall propagates cancellation and does not itself log credentials or bodies. Existing Auth.kt Fake/OTP/ID rules and System.kt wiring coexist without a new binding or type-name collision.

Unconnected encrypted SessionStore, UI/DI, CREATOR-to-USER boundary mapping, UI/email/password policy alignment, bounded production HTTP client, single repository ownership per store, expiry/device restore policy and detailed member-endpoint fixtures remain explicit integration work. Reactive 401 refresh is valid without inventing hard-coded TTLs. Caller-provided closures must remain read-only; no current mutation retry is established. Deployment remains unverified, and this review performed no live API check.

**Acceptance condition:** resolve findings 1–3 and demonstrate finding 4's real concurrent schedule plus the targeted cancellation/account/logout regressions. Confirm the explicit failure/cancellation policy when connecting the seam. This report records my adjudication after reading both peer documents, not fabricated consensus or permission to implement/merge.
