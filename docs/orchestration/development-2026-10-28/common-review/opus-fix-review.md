# Opus review of the Session fix (common Codex, 2026-10-28 10:05 KST)

Reviewer: Claude Opus 5.5 (`claude-opus-5-5`), not the author. Author: common Codex `term_8970fce4…`.
Reviewed files (common worktree, read only):
- `core-data/.../Session.kt` sha256 `a410e86d3fbc5cfb…`
- `core-data/src/test/.../SessionTest.kt` sha256 `01b780d621b03c3e…`

Spec: [fix-spec.md](fix-spec.md).

Evidence: I read the code and the author's JUnit XML from the 10:04 KST run, but did not run Gradle myself. The XML shows:
- 23 tests: 22 passed, 0 failed, 1 skipped (the existing opt-in `liveLocalBackend`).
- `SessionTest` passed 11/11.

These are fixture tests only; no live server, device or Keystore was involved.

## Findings resolved
| Item | Resolution | Proof test |
|---|---|---|
| A1 / SOL-1 login epoch | `replaceAfterLogin` bumps `generation` (Session.kt:30-33). The epoch is checked again at :51 and :86 | `loginInstallInvalidatesReadOfPreviousAccount` (closure only ever saw `Bearer old`) |
| A2 / SOL-2 cancelled commit | Refresh, commit and revoke run in a single `NonCancellable` block (:55-80); `ensureActive()` follows at :81 | `cancelDuringCommitStillStoresRotatedPair`, `cancelDuringRefreshStillCommitsForWaitingReader` |
| A3 / F2 lock across network/replay | `mutex` is held only for state work; `refreshMutex` gives single-flight; the replay runs with no lock (:86-87). Lock order is always refresh→state, never the reverse, so no lock-order deadlock | `nestedReadInsideReplayCompletes`, `logoutDoesNotWaitForRefreshAndRevokesRotatedToken` |
| A4 / F3 logout cancel-safety | The local clear is `NonCancellable`; the revoke happens outside the lock (:36-41) | `cancelledLogoutStillClearsGatedStore` |
| A5 / F7 race test | Both readers receive `Bearer old` 401 before refresh is released; asserts 1 refresh, 2 old and 2 new headers | `simultaneousOldReadsShareRefresh` |
| F1 (user decision: retain) | Clear only on 401/403/PROTOCOL (:71); 503 and NETWORK keep the tokens | `refreshFailurePolicyRetains503AndClears401` |
| Late rotation after logout | The new refresh token is revoked as a best effort (:59-63, :78) | asserted `revoked == ["previous","rotated"]` |

## Non-blocking notes (no change required now)
1. **Failed refresh outcome is not shared with waiters.** During a 5xx outage, each reader queued on `refreshMutex` issues its own refresh, one at a time. Each reader still makes at most one refresh, with no recursion. Waiters that are cancelled drop out of the queue, because acquiring the lock is cancellable. If this becomes noticeable under real outages, have waiters reuse the last attempt's failure.
2. **Revoke delays the next refresh.** The best-effort revoke at :78 runs while `refreshMutex` is held, so the next refresher waits one extra round-trip. This only happens on the rare logout-during-refresh path.
3. **Two refresh branches are untested.** The spec only required the 503 and 401 cases, so these were not covered:
   - `Kind.PROTOCOL` clears the session;
   - a refresh `Success` with null data clears the session.
4. **SOL-4 window remains, as accepted.** A replay can still start immediately after the :86 check passes. Integration must scope reads to the session epoch.
5. **The writer's model changed mid-task.** Common Codex's screen showed "Model changed to gpt-6.1-sol medium" during this task; its prompt footer had shown GPT-6.1 Terra low before. **Resolved:** the user confirmed on 2026-10-28 that they made this change themselves, so it is not a silent substitution.

## Verdict
**Approve for this bounded scope.**
- A1–A5 are fixed and each has a deterministic regression test.
- F1 follows the user's decision.
- Changes are uncommitted in the common worktree. No commit, merge or wiring is authorized by this review.
