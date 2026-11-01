# Session fix spec — adjudicated by Opus + Sol, decisions by user (2026-10-28)

Writer: **common Codex** (term_8970fce4…) in its own worktree only. Reviewers: Opus (test Claude) and Sol; neither writes code.
Inputs: `opus-final.md`, `sol-final.md` in this folder (read-only for you).

## User decisions
1. Fix is implemented by the existing common Codex session (owner of these files).
2. F1 policy: **retain the old tokens** on ambiguous refresh failures. Clear only when refresh returns HTTP 401/403, or `Kind.PROTOCOL` (2xx with unusable body: rotation likely consumed it).

## Boundaries
- Edit only `core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt` and `core-data/src/test/java/com/dasisiheung/android/core/data/SessionTest.kt`, plus your own report `docs/orchestration/development-2026-10-28/common-codex-report.md`.
- `ApiContract.kt`, `Options.kt`, `RemoteAccounts.kt`, `Auth.kt`, `System.kt` stay unchanged (F5/F6 withdrawn; SOL-4 is an integration requirement, not part of this fix).
- Before editing, confirm `Session.kt` sha256 still starts with `a54a3985a31d4478`. If it doesn't, stop and report.
- No other worktree/repo writes, no commit/push/PR/merge, no new sessions, no dependency/Gradle changes. Run Gradle only in the common worktree.

## Required behaviour (Session.kt)
Two locks: `mutex` guards only `generation` + store transitions and is **never held across network or `call`**. A separate `refreshMutex` makes refresh single-flight.

1. **A1 / SOL-1 — login epoch.** `replaceAfterLogin`: under `mutex`, inside `NonCancellable`, if `ticket == generation` then `generation++` and `store.replace(tokens)`, return true. A read captured before install must never replay with the new account's token.
2. **A2 + F1 — refresh.** Under `refreshMutex`:
   - read the epoch and the current tokens under `mutex`. If the epoch changed, return 401. If the refresh token differs from the stale snapshot (a peer already refreshed), use the current tokens.
   - otherwise run the refresh HTTP call **and** its commit together in `withContext(NonCancellable)`, then call `ensureActive()` afterwards.
   - commit under `mutex`:
     - if `generation` changed meanwhile (logout or login), do not install. If rotation succeeded, best-effort revoke the new refresh token with `auth.logout`. Return 401.
     - Success with null data → treat as PROTOCOL.
     - clear (`generation++; store.replace(null)`) only for status 401/403 or `Kind.PROTOCOL`. NETWORK, 5xx and other failures keep the old tokens and return the failure.
3. **A3 / F2 — replay outside locks.** Before the replay, re-check the epoch and refresh token under `mutex`, then release and invoke `call(...)` with no lock held. A nested `readWithRefresh` inside `call` must not deadlock.
4. **A4 / F3 — logout.**
   - local part: `withContext(NonCancellable) { mutex.withLock { generation++; store.read().also { store.replace(null) } } }`.
   - then the remote revoke runs outside any lock. Logout must not wait on a pending refresh HTTP call.
5. Document in KDoc:
   - the instance must be a single owner per store;
   - the Retrofit client must have a bounded `callTimeout`, because refresh runs `NonCancellable`;
   - the closure must be read-only.

## Required tests (SessionTest.kt), deterministic gates, no sleeps
Use a suspending store fixture where needed. Replace the current single-flight test and the cancel test, which hangs under the new design.

1. **F7:** both readers get a 401 with `old` before the refresh is released. Assert:
   - exactly 1 refresh request;
   - both replays use `new`;
   - both results are Success.
2. **SOL-1:**
   - A is stored; `ticket = beginLogin()`;
   - a read snapshots A and is gated;
   - `replaceAfterLogin(ticket, B)` succeeds;
   - the read is released with a 401.
   
   Assert the result is 401 and the closure never received B's header.
3. **SOL-2:** a store whose `replace(nonNull)` is gated. Cancel the reader during the commit, then release the gate. The rotated pair is stored.
4. **Cancel during the refresh HTTP call:** cancel the reader, then release the refresh. The rotated pair is stored, and a waiting second reader succeeds.
5. **SOL-3:**
   - with the refresh pending, `logout()` completes and the store is null before the refresh is released;
   - after release the store stays null;
   - the server receives a logout carrying the rotated token.
6. **F2:** a nested `readWithRefresh` inside a replayed closure completes.
7. **F3:** cancel `logout()` while `store.read()` is gated, then release. The store ends up null.
8. **F1:**
   - a 503 refresh keeps the old tokens and returns the failure;
   - a 401 refresh clears the store.

Keep the existing tests for logout on server failure, logout during the first request, and a late login after logout. They must pass.

## Done
- Run `:core-data:testDebugUnitTest` in the common worktree. Report the actual pass/fail/skip counts.
- Update your report with: changed files, new sha256 of Session.kt/SessionTest.kt, exact commands, and results. Fixture tests are not live integration.
- Then stop and wait. Opus and Sol will review the diff.
