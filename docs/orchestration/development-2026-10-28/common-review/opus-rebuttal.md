# Common core-data review — opus rebuttal

Reviewer: Claude, runtime **Opus 5.5 (`claude-opus-5-5`)**. Written after `opus-initial.md` was complete,
then reading `sol-initial.md` (peer runtime self-reported as GPT-6.1-Sol high; I did not verify it).
Static analysis only; no builds/tests/live calls by me. Line refs = original common paths (hash-identical).

## Peer claims

### SOL-1 (P1) login does not invalidate reads captured during login — ACCEPT defect, QUALIFY severity to P2
- Independently the same as my F4 (`Session.kt:25-27`, `:43-45`). Their extra point is correct:
  `:69` also passes because generation is unchanged and the store holds B's refresh token, so the replay
  really executes with B's Authorization.
- Severity: both reviews agree on mechanism. I raise my F4 from Low/Medium to **Medium/P2**, not P1:
  it needs (a) a login started while a previous session's tokens are still stored (no logout first),
  (b) a read snapshotted inside the `beginLogin`→`replaceAfterLogin` window, (c) that read getting 401.
  There is no current UI path to (a). It must be fixed before wiring, which is what P2 means in their scale.
- Their proposed fix ("check the ticket under the lock") is already done at `:27`; the only needed change
  is the generation bump on successful install. Agreed on a gated regression test.

### SOL-2 (P2) cancellation during `store.replace(tokens)` after a successful refresh — ACCEPT, with qualification on impact
- Correct and **missed by me**: the `try/catch` at `:46-52` ends before `:57`; a cancellable
  `replace(nonNull)` that throws `CancellationException` leaves the old pair and generation unchanged.
- Impact qualification: "reuses a token it intends never to reuse" is not a security event. Backend
  `AuthService.java:72-81` has no reuse detection; presenting the consumed token returns
  `INVALID_REFRESH_TOKEN` (401), then `:59-62` clears. Net effect = one wasted request + forced re-login.
  Availability P2, same class as my F1.
- Fix disagreement (partial): of their two options, "noncancellably clear the old pair" is strictly
  dominated by retaining it (both end in re-login if the new pair is lost; clearing also logs out when the
  refresh did not consume). Prefer the other option: run refresh **and** commit (`:47-57`) under
  `withContext(NonCancellable)` with a bounded client, then `ensureActive()`. That single change also fixes
  my F1 cancel path and its peer-collateral schedule.

### SOL-3 (P2) remote work holds the state mutex; logout cannot start promptly — ACCEPT (replay + logout network), QUALIFY (refresh)
- Replay under lock (`:68-71`): same as my F2; accept. My F2 adds the non-reentrant-`Mutex` deadlock and
  the "no server-side benefit" argument (`AuthService.java:84-88` revokes only the refresh token).
- Logout network under lock (`:30-34`) and cancellation of a waiting/in-progress logout leaving tokens
  installed: same as my F3; accept.
- Refresh under lock (`:42-64`) blocking logout: accept as real, but lower priority. Holding the lock is
  what currently makes single-flight and no-resurrection trivially correct; the wait is bounded by the
  client timeouts once a bounded client is used (N2). Moving refresh out of the lock requires an
  epoch check before installing the late result — their fix states that, and I agree it is correct, but
  for this foundation I'd accept "refresh under lock, replay + logout network outside" as the minimal fix.

### SOL-4 (P2) successful first responses escape after invalidation — QUALIFY: real inconsistency, P3/Low
- Mechanism is correct: `:41` returns any non-401 result without an epoch check, while the 401 path is
  epoch-guarded.
- Why lower: a post-call check is a TOCTOU narrowing, not a guarantee — logout can begin right after the
  check and the result is still delivered. Logout does not (and cannot from here) cancel in-flight reads,
  and server logout does not revoke the access JWT, so the response was legitimately authorized when
  produced. The robust control is consumer-side: scope reads to a session epoch (expose epoch/`Flow` and
  cancel or drop on change). A cheap repository check is still reasonable for consistency; I'd accept it
  as a P3 improvement, not a P2 defect. Note: after my F2 fix the replay has the same property, so the
  policy must be applied to both or documented for both.

## Peer silence on my findings (I keep them; peer has not yet responded)
- F1 (clear on every non-401 refresh failure / cancellation): SOL-2 relies on the premise that a consumed
  token must never be reused; the source shows reuse is harmless, which is the basis of F1. Kept, Medium.
- F7 (the "refresh once" test never exercises the two-401 race; `Session.kt:45` never executes): not
  addressed by peer. Kept — it directly undercuts the common report's acceptance claim for single-flight.
- F5 (Options returns `Failure` after TTL despite cache, contrary to its KDoc): peer judged no contract
  violation. Agreed it is not a contract violation; it is a behaviour-vs-own-KDoc defect. Kept, Low.
- F6 (unbounded error body; IOException during error-body read drops the 401 status): peer flagged the
  size issue as non-blocking — agreed, Low. The status-loss part was not addressed; kept, Low.

## My retractions / corrections
- F1 wording: "5xx means not consumed" is too strong. A 504 from a gateway after the backend committed,
  or a failure while writing the response after commit, can consume the token. The finding stands because
  the argument does not depend on it: with no reuse detection, retaining the old token is never worse than
  clearing. Corrected rationale: "5xx is *usually* non-consuming; in every case retaining is no worse".
- F2 deadlock trigger requires a `call` that re-enters the session (nested read or logout). Realistic but
  a misuse pattern; the head-of-line blocking half of F2 stands without it.
- F4 severity raised to Medium/P2 (see SOL-1).
- Omission: SOL-2's unprotected commit at `:57` — missed in my initial.

## Positions after rebuttal
| ID | Item | Opus position |
|---|---|---|
| SOL-1 / F4 | login install doesn't bump epoch → cross-account replay | Defect, P2 |
| SOL-2 | cancelled commit after rotation | Defect, P2 (availability); fix via NonCancellable refresh+commit |
| F1 | clears session on every non-401 refresh failure/cancel | Defect, P2 (availability) |
| SOL-3 / F2 / F3 | network + replay under state mutex; logout not cancel-safe | Defect, P2 (refresh-under-lock part P3) |
| SOL-4 | late first-call success after invalidation | P3 improvement |
| F7 | single-flight test doesn't exercise the race | Test gap, P2 for acceptance |
| F5, F6 | stale options; error-body bounds/status loss | P3 |
