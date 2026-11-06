# Common core-data review — opus initial (independent)

Reviewer: Claude, runtime model **Opus 5.5 (`claude-opus-5-5`)**, as requested. Review only; no code written.
Written before reading `sol-initial.md`.

## Scope and evidence basis

- Snapshot reviewed: `docs/orchestration/development-2026-10-28/common-review/snapshot/core-data/...`.
  SHA-256 of all 11 snapshot files matches `manifest.json`; the six main sources in the live common
  worktree (`/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/main/java/com/dasisiheung/android/core/data/`)
  hash-identical at review time, so **line numbers below apply verbatim to the original common paths**
  (abbreviated `core-data/.../Session.kt:NN`).
- Source contract: `.cache/backend-contracts/2026-10-28/main/...` (backend `ec8b4a7`), read only.
- Method: static reading plus hand-traced coroutine schedules. **No Gradle, no tests and no live API
  were run by me.** The common report's "16/17 passed" is its own claim, not re-verified here.

## Contract conformance (no defect)

Paths/methods, request bodies, `TokenResponse`, `MemberSummary`, `MyProfile`, `PageResponse`
(`totalElements: Long`), `PageQuery` bounds (0.., 1..100, default 20), and the seven `Options` groups
match the cached DTOs/controllers. The nullable `Envelope`/`ApiError` fits `ApiResult` `@JsonInclude(NON_NULL)`
and `ErrorResponse` `@JsonInclude(NON_EMPTY)` (empty `fieldErrors` omitted). Logout as a 200
success-only envelope matches `AuthController.java:49-54`. Good: no body/credential logging,
`SessionTokens.toString()` redacted, `TokenResponse`/request DTOs are non-`data` classes so default
`toString` does not leak, cancellation is rethrown in `apiCall`.

## Findings

### F1 — Medium: any non-401 refresh failure, or caller cancellation, forcibly logs the user out; the stated rationale is contradicted by the source contract
- Where: `core-data/.../Session.kt:46-51` (cancel → `store.replace(null)`), `:59-62` (every `Failure` → clear).
- Evidence: `AuthService.java:71-82` — refresh is one `@Transactional` unit (delete old + issue new); any
  exception rolls it back, so 5xx means **not consumed**. There is **no reuse detection**: re-presenting a
  consumed token just yields `INVALID_REFRESH_TOKEN` (401), nothing is revoked. So keeping the old token
  after an ambiguous outcome costs at most one extra failed refresh, while clearing turns a non-consuming
  failure into a forced re-login. The comments "may have consumed… do not reuse it" don't hold: when a
  token *was* consumed and the response lost, the outcome (re-login) is the same either way.
- Triggers: (a) gateway 502/503 or app 500 during refresh; (b) connect failure / DNS failure after the
  401 (request never sent); (c) user leaves the screen → `viewModelScope` cancelled mid-refresh.
- Peer collateral: refresh runs in the *caller's* coroutine. Schedule: A and B both get 401; A holds the
  mutex refreshing; B waits at `:42`. A is cancelled → `generation++`, store cleared. B acquires,
  `generation != snapshot.first` → B gets synthetic 401 although B was never cancelled.
- Smallest fix: clear only on 2xx-PROTOCOL and on 401/403 from refresh (`INVALID_REFRESH_TOKEN`,
  `ACCOUNT_SUSPENDED`); for NETWORK/5xx/HTTP keep tokens and return the failure. Run the refresh call itself
  under `withContext(NonCancellable)` so a rotated pair is always stored, then `ensureActive()`. This
  requires a client with `callTimeout` (see N2).

### F2 — Medium: the replay runs while holding the session mutex (deadlock / head-of-line blocking) without any security gain
- Where: `core-data/.../Session.kt:68-71`.
- Trigger A (deadlock, kotlinx `Mutex` is non-reentrant): any `call` that touches the session, e.g.
  ```kotlin
  session.readWithRefresh { auth -> val me = api.me(auth); /* needs another authed read */ session.readWithRefresh { a2 -> api.me(a2) }; ... }
  ```
  First attempt returns 401 → refresh → replay enters `mutex.withLock` → nested `readWithRefresh` hits
  `mutex.withLock` at `:38` → suspends forever. Same for a `call` that invokes `logout()`.
- Trigger B: while one replay is in flight (up to client timeouts), `logout()`, `beginLogin()` and every
  other `readWithRefresh` snapshot are blocked; N concurrent 401s replay strictly serially.
- No benefit: server logout only deletes the refresh token (`AuthService.java:84-88`); the replay's access
  JWT stays valid server-side until expiry, and since logout is blocked until the replay finishes, the
  caller still receives the data. The lock only prevents a check-then-act race that has no server effect.
- Smallest fix: perform the generation/token check under the lock, release, then `call(...)` outside it.

### F3 — Medium: `logout()` holds the mutex across the network revoke and its local clear is not cancellation-safe
- Where: `core-data/.../Session.kt:30-35`.
- Trigger A: offline logout → `apiCall` waits for connect/read timeouts (default `OkHttpClient` has no call
  timeout, 10 s per phase) while holding the mutex; an immediate re-login `beginLogin()` blocks for that time.
- Trigger B: cancellation between `generation++` and `store.replace(null)` — `store.read()` is a suspend
  point and a real DataStore/Keystore store will be cancellable. Result: generation bumped but tokens remain;
  the next `readWithRefresh` snapshots them and the session is fully alive although the user tapped logout
  (classic `viewModelScope.launch { logout(); navigate() }` + back press).
- Smallest fix: `val previous = withContext(NonCancellable) { mutex.withLock { generation++; store.read().also { store.replace(null) } } }`
  then call `auth.logout` outside the lock (ideally best-effort in an app scope).

### F4 — Low/Medium: login while tokens still exist can replay an old-account request with the new account's tokens
- Where: `core-data/.../Session.kt:25-27` (no generation bump on `replaceAfterLogin`), `:43-45`.
- Schedule: account A stored; `beginLogin()` → gen g+1. Read R snapshots `(g+1, T_A)` before login
  completes. `replaceAfterLogin` stores `T_B`, gen stays g+1. R's first call gets 401 → `:43` passes,
  `current(T_B).refreshToken != T_A` → returns `Success(T_B)` → replay with account B's credentials;
  B's profile/data is delivered to a caller of A's session. The KDoc on `:24` promises a newer login
  invalidates older responses; it only does so for snapshots taken *before* `beginLogin`.
- Smallest fix: `++generation` inside `replaceAfterLogin` after the successful replace.

### F5 — Low: Options returns `Failure` after TTL even though cached data exists
- Where: `core-data/.../Options.kt:18` vs `:28-32`.
- Trigger: app open > 1 h, then offline or 503 → `get()` returns `Failure`; forms lose labels/codes. The
  KDoc says callers work "without a network dependency"; the backend advises fetching once at app start
  (`OptionController.java:26`), codes never change (`OptionsResponse.java` KDoc).
- Smallest fix: on `Failure`, `cached?.let { ApiResult.Success(it, 200) } ?: result` (optionally a stale flag).
  Minor: failures are not single-flight; each queued waiter retries the network serially.

### F6 — Low: `apiCall` hostile/odd-response handling
- `core-data/.../ApiContract.kt:54`: `body.string()` reads an unbounded error body into memory (e.g. a large
  proxy HTML page). Fix: `body.source().peek()`/`peekBody(64 KiB)`-style bound.
- `:34` + `:47-48`: an `IOException` while reading the error body is reported as `NETWORK` with **no
  status**, so a 401 whose body read fails is not refreshed by `Session.kt:41`. Fix: capture `status` before
  parsing and return `Failure(HTTP, status)` if the body read fails.
- Unlike `System.kt:55`, other runtime exceptions escape `apiCall`; acceptable if documented.

### F7 — Medium (acceptance evidence): the "refresh once" test never exercises the two-401 race
- Where: `core-data/src/test/.../SessionTest.kt:21-34`.
- Trace under `runTest` (StandardTestDispatcher): `a` runs first; `request` never suspends, uncontended
  `withLock` doesn't suspend, so `a` reaches `apiCall`'s `withContext(Dispatchers.IO)` holding the mutex.
  Only then does `b` start and block at `Session.kt:38`. When `a` releases, `b` snapshots the **already
  rotated** token, its first call succeeds. So `b` never sees 401 and the peer-refreshed branch
  (`Session.kt:45`) is never executed; `requestCount == 1` would hold even without single-flight logic.
- Fix: gate `request` (`CompletableDeferred`) so both coroutines receive the 401 with `old` before releasing
  the refresh; assert both succeed, one refresh, `b` replayed with `new`.
- Also `SessionTest.kt:74-90` codifies the F1 behaviour; it should change with F1.

## Integration notes / scoped gaps (not defects of this change)
- N1: `SessionRepository` must be a single instance. Two instances over one store → two refreshes; the
  second presents a consumed token → 401 → `store.replace(null)` wipes the first's fresh pair. Document
  `@Singleton` when wired (not wired now — correctly scoped).
- N2: `backendRetrofit` (`RemoteAccounts.kt:43-46`) takes any client; tests use `OkHttpClient()` (no call
  timeout) while `System.kt:63-67` defines bounded timeouts. Integration must pass a bounded client.
- Scoped, correctly flagged by common: no `SessionStore` implementation (intentional seam); no UI/DI wiring;
  `UserRole.CREATOR` ↔ `SignupRole.USER` mapping absent; ID/password policy (Auth.kt `AuthValidation`
  8–20+symbol vs backend 8–64 letters+digits, email login) unresolved; no OTP endpoints; no proactive
  expiry use of `accessTokenExpiresIn` (reactive 401 refresh is acceptable).
- Not a defect: no authenticated-mutation helper. Note that the "mutations never retried" rule is
  conservative — a 401 is produced by the security filter before the controller, so the mutation did not
  execute — but keeping it is safe.
- Compatibility: `System.kt` `ApiResponse` (non-null `success`) and new `Envelope` coexist without name
  clashes; `Options.kt` `System::currentTimeMillis` resolves to `java.lang.System` (no `System` class in the
  package). No consumers of the new types exist outside `core-data` in the common worktree (grep).

## Initial verdict
Request changes before wiring: F1–F3 (session availability/concurrency) and F7 (test does not prove the
claimed race property). F4–F6 are smaller. Contract mapping itself is accurate.
