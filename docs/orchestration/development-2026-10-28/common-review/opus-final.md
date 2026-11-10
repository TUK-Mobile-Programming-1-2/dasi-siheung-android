# Common core-data review — opus final adjudication

Reviewer: Claude, runtime **Opus 5.5 (`claude-opus-5-5`)**, matching the requested Opus reviewer; no substitution.
Inputs: `opus-initial.md`, `sol-initial.md`, `opus-rebuttal.md`, `sol-rebuttal.md` (found on the first poll of
the 3-minute wait). `sol-rebuttal.md` responds to my **initial**; it does not answer `opus-rebuttal.md`, which
was written at about the same time. Where positions differ, I record a dispute and do not claim agreement.
Static review only: I ran no builds, no tests and no live API calls. The common report's 16/17 fixture result
has not been re-verified. Line refs are original common paths
(`/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-data/src/{main,test}/java/com/dasisiheung/android/core/data/`),
which were hash-identical to the snapshot at review time.

## Adjudicated findings: both reviewers say fix before wiring the session foundation

| # | Finding | Location | Severity | Status |
|---|---|---|---|---|
| A1 | Successful login install does not advance the epoch, so a read captured between `beginLogin` and `replaceAfterLogin` gets a 401 and is replayed with the **new account's** token (SOL-1 = F4) | `Session.kt:25-27, 43-45, 69-70` | Must fix. **Label dispute:** Sol P1, Opus P2. We agree it blocks wiring. | Agreed defect |
| A2 | A cancelled `store.replace(tokens)` after a successful rotation leaves the consumed pair installed. The `try/catch` ends at `:52` (SOL-2, which I missed) | `Session.kt:46-57` | P2 (availability). Backend has no reuse detection, so the result is a forced re-login, not a security event | Agreed defect |
| A3 | Network and replay run while holding the non-reentrant state mutex. A nested `readWithRefresh` inside a replayed closure deadlocks. Logout, login and snapshots wait on remote I/O (F2 + SOL-3) | `Session.kt:30-34, 68-71` (refresh `:42-64` lower priority) | P2 (liveness) | Agreed defect |
| A4 | Logout's local clear is not cancellation-safe. Cancelling at `store.read()`/`replace(null)`, or while waiting for the mutex, leaves tokens installed after `generation++` (F3 + SOL-3) | `Session.kt:30-33` | P2. Both agree a **completed** logout does not resurrect tokens | Agreed defect |
| A5 | The "refresh once" test never puts two callers into the old-token 401 race. The peer-refresh branch `Session.kt:45` never runs under `runTest` scheduling (F7) | `SessionTest.kt:21-34` | P2 acceptance-evidence gap. It does not prove the implementation is broken | Agreed |

Smallest combined fix (direction agreed, details are the implementer's):
- Keep the mutex only around snapshot, epoch check and local store transitions.
- Bump the epoch on login install.
- Run refresh **and** its commit (`:47-57`) under a bounded `NonCancellable` block, or clean up the whole commit, then `ensureActive()`.
- Make logout's local clear a short `NonCancellable` transaction and revoke on the server outside the lock.
- Re-check the epoch before invoking the replay. Releasing the lock without that check opens a local window, as Sol correctly noted.
- Add gated regression tests for A1–A5.
- A bounded OkHttp client (N2) is a prerequisite for any `NonCancellable` network section.

## Unresolved dispute
- **F1: clearing the session on every non-401 refresh failure or on caller cancellation** (`Session.kt:46-51, 59-62`).
  - Opus: P2 availability defect. With no reuse detection in the backend (`AuthService.java:72-81`), keeping an ambiguous old token is never worse than clearing it; at most it costs one extra 401.
  - Cancellation by caller A also fails a healthy waiting caller B.
  - Sol: this is a defensible conservative policy, not a contract violation, and should not be mandatory.
  - Both agree on three points: the cost is real; "5xx ⇒ not consumed" was too strong (I corrected this in my rebuttal); and A2's fix must cover the whole commit.
  - **Product/owner decision needed:** conservative clear vs. retain-on-ambiguous. Whichever is chosen, `cancelledRefreshClearsPossiblyRotatedCredentials` (`SessionTest.kt:74-90`) should state it explicitly.

## Downgraded or withdrawn (no longer blockers)
- **SOL-4** (a successful first response returned after logout or account change, `Session.kt:41`). Sol withdrew it as a mandatory fix and I had rated it P3. **Agreed:** treat it as an integration requirement, not a defect. Consumers should scope reads to a session epoch. A check in the repository only narrows the window.
- **F5** (Options returns `Failure` after the 1-hour TTL despite a cached value). **I withdraw it as a defect.** Sol's reading holds: `Options.kt:18` is about not depending on Retrofit types, and expiring with the server's `max-age=3600` matches the assignment. Serving stale data with a flag is optional product policy.
- **F6** (error-body handling in `apiCall`). **I retract both proposed local fixes.** Retrofit buffers the whole non-2xx body inside `call()` before `apiCall` sees a `Response` (Sol cites `OkHttpCall.parseResponse`; this matches my knowledge of Retrofit, though I did not re-fetch it). So bounding the read at `ApiContract.kt:54` does not bound memory, and a truncated 401 body fails before a status exists at `:31`. What remains is transport hardening outside this change.
- **My claim that a mutation getting 401 never ran on the server.** **Retracted as unestablished.** The cached files do not include the `ec8b4a7` security filter. No change is requested either way.
- **F2 "no security gain" wording.** **Corrected:** the lock gives a local ordering guarantee, but no server-side one.

## Agreed integration notes and scoped gaps
- N1: `SessionRepository` must be a single instance per store when wired.
- N2: a bounded client must be passed to `backendRetrofit`, since `System.kt`'s private client is not shared.
- These are intentionally out of scope and are not defects:
  - no `SessionStore` implementation;
  - no UI or DI wiring;
  - no `CREATOR`↔`USER` mapping;
  - ID, password and OTP policy not yet aligned with the backend (email login, 8–64 letters+digits, no OTP endpoints);
  - no proactive token expiry.
- Contract mapping is accurate. Both reviewers checked:
  - endpoint paths, methods and DTOs;
  - nullable envelope and error fields;
  - success-only 200 for logout, password change and withdraw;
  - `PageResponse` with `Long` total and `PageQuery` bounds;
  - the seven option groups.
- Also correct: `SessionTokens` is redacted, nothing logs bodies or credentials, and there are no name clashes with `Auth.kt`/`System.kt`.

## Verdict
**Request changes before connecting the session foundation:** fix A1–A4 and add the A5 tests.
- `ApiContract.kt`, `Options.kt` and `RemoteAccounts.kt` are acceptable as-is for this bounded scope.
- F1 remains an open policy dispute for the owner.
- No live integration, build or device/Keystore result is claimed by this review.
