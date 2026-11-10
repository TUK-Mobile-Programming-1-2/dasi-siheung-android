# Common fixes — fourth, narrow independent review

- Reviewer: common GPT/Codex, independent reviewer; not the change author.
- Date: 2026-11-01. Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`; branch `dldnwls07/common`; HEAD `5ba2b06254a8933c879e1a536deeba3b95452b82`.
- Read AGENTS.md, the prior review's T1 trace and Fix result 4. Scope is the requested T1 correction, sibling paths, tests and preservation of previously reviewed changes. Sole write is this report; code/tests/prior reports remain unchanged and uncommitted.

## Decision

**GO for proposing common to integration. T1 is closed for the current MainActivity usage.** No further production defect requiring another fix round was found in this narrow review. This approves the proposal, not an unperformed device or live-auth acceptance run.

| Requested item | Verdict | Result |
| --- | --- | --- |
| (a) Exact T1 cancellation/recollection sequence | **ACCEPT** | Re-ran my own in-memory probe against the new compiled holder. Both PROVIDER and Known(null) are replayed correctly. |
| (b) Sibling paths and MainActivity usage | **ACCEPT WITH NOTE** | Correct for the current single host, sequential lifecycle collections and synchronous state write. It is not a holder for independent concurrent consumers or an arbitrary suspending downstream collector. Neither exists in production. |
| (c) Retry retains the error screen | **ACCEPT** | Accurate correction to the report and acceptable current UX; subscription restarts and a successful read replaces the error. A fresh blank Loading frame is not required. |
| (d) Original five tests and three additions | **ACCEPT WITH NOTE** | Original five are unchanged. Two additions fail without the replay fix; the third already passes the old implementation and is correctly described as a regression guard. |
| (e) Lease and earlier fixes | **ACCEPT** | Only the holder/import and three appended tests changed from the reviewed round-3 source snapshot; earlier fixes remain intact. |

## T1 — CONFIRMED resolved by execution and source trace

Locations: `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:73`, `:75`, `:77`–`:80`.

The original probe emitted a successful role, cancelled collection before its channel event reached the host, then recollected the same holder with silent later reads. With the new implementation:

1. The producer saves the authoritative `Known` object in `last`, even if its send/delivery is cancelled.
2. Cancellation before downstream onEach leaves `delivered` unchanged.
3. Recollection sends `last` first when it differs from `delivered`, rather than suppressing the timer with no usable value.
4. Receipt executes onEach in the host's collecting coroutine, then the current host performs its synchronous state write. Subsequent lifecycle collections can retain that host state without a new timeout.

My independent probe used the existing compiled StartupRoleState, coroutines 1.10.2 and StandardTestDispatcher/TestCoroutineScheduler, with cancellation issued immediately after the upstream emit returned. Results:

```text
cancel-before-delivery PROVIDER: last=Known(role=PROVIDER), delivered=null, received=[]
recollect +10000 ms PROVIDER: received=[Known(role=PROVIDER)], delivered=Known(role=PROVIDER), subscriptions=2
cancel-before-delivery null: last=Known(role=null), delivered=null, received=[]
recollect +10000 ms null: received=[Known(role=null)], delivered=Known(role=null), subscriptions=2
```

After cancelling and recollecting again following delivered Known, both cases emitted no replacement/error event for another 10 seconds, consistent with retaining the existing host state. The probe exited successfully and cancelled its jobs. It used an inline in-memory JVM script, existing artifacts in this worktree, `-XX:-UsePerfData` and this worktree's `.cache/tmp` as the JVM temporary location. No probe source file, production/test mutation or module rebuild was created.

## Sibling-path checks

| Path | Source-based conclusion |
| --- | --- |
| Cancellation before onEach | `delivered` is unchanged, so an undelivered `last` remains eligible for replay on every recollection until receipt. |
| onEach → host state write | Current `MainActivity.kt:59`–`:60` collects directly with collectAsStateWithLifecycle; no downstream buffer/flowOn/suspending transform exists. The onEach assignment and host state assignment run in the same main-thread collecting coroutine without a suspension between them. Lifecycle stop on that thread cannot interleave between those synchronous operations. The original buffered cancellation gap was upstream of onEach and is now covered. |
| Future suspending/cancelling downstream collector | The `delivered` marker would no longer prove a host write if such a collector suspended or cancelled before assigning its state. That is a usage boundary, not a traced current production defect; no such caller was found. |
| Independent concurrent collections of one holder | Not supported: `last`/`delivered` are shared, so one consumer could mark a value delivered while a second independent consumer still has no state. There is exactly one production consumer in MainActivity. Its lifecycle recollections are sequential and retain the same Compose State. This limitation does not block the current patch. |
| `last != delivered`, but host already holds an equal Known | Replaying an equal immutable value is harmless. onEach updates `delivered`; Compose may suppress an equal state change, while the valid existing host state remains. No false timeout or graph reset is introduced. |
| Known(null) | The cached wrapper is non-null although its role is null. It replays as Known(null), remains distinct from Loading/Unavailable and routes to COM-00. Verified in the independent probe. |
| Timer only when `last == null` | If no read succeeded, a timer is armed. If a read succeeded but was not delivered, it is replayed. If it was delivered, this same host already has Known. These cover the current host's Loading/value/error cases; the former Boolean-only hole is gone. |
| Retry/new holder | `attempt++` creates a holder with both fields null and a fresh timer/subscription. The previous collection's children are cancelled; no detached holder job was added. |
| Normal recomposition/lifecycle restart | `remember(attempt)` keeps the holder/Flow stable during recomposition. Lifecycle cancellation/recollection retains the host state; an undelivered cached value is now replayed. No timer-reset loop from ordinary recomposition was found. |

These conclusions apply to actual current usage, not a claim that the cold Flow is a general replay/multicast state store. The producer's source reads and collector's synchronous assignment are ordered through the channel; no additional concurrent production use was found.

`MainActivity.kt:68`–`:71` still maps Loading to the themed frame, Unavailable to the visible retry screen, and Known to AuthNavHost. New activity/process instances create a new holder and can time out again. Delayed graph composition and the existing saveable confirmed role/NavController wiring were not changed in this round. The earlier source assessment still applies: unconsumed restored state can await graph composition, but actual Android restoration remains a manual check.

## Retry presentation

The fixer's correction is accurate: changing the Flow key restarts collection without resetting the remembered Compose State to its initial Loading value. The holder does not emit Loading, so after **다시 시도** the error remains visible until Known arrives.

This is acceptable here. The message still describes an unresolved read, the retry action really resubscribes, continued failure leaves an actionable screen, and success automatically replaces it. Keeping that screen avoids a new unexplained blank interval. No source trace requires changing this UX to resolve T1; adding progress feedback would be a separate refinement, not an acceptance blocker.

## Test and lease verification

Locations: `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/StartupRoleStateTest.kt:91`, `:107`, `:122`.

- **Original five unchanged:** removing only the three appended tests and their two new imports from the current source reproduced the exact recorded round-3 file SHA-256 `44f44dfb10596f049b03a0537313dec1264069d62c9d6ceeb8f59af64dee2509`. This verifies the earlier bodies/helper/comments, not merely test names or the fixer's prose.
- `roleReadButNotDeliveredIsReplayedOnRecollection`: the first-list-empty assertion establishes cancellation before delivery; the final Known(PROVIDER) assertion fails on the old Boolean holder. My own probe independently confirms the repaired sequence.
- `knownNullReadButNotDeliveredIsReplayedAsKnownNull`: likewise fails on the old holder; the non-null Known wrapper is essential, and the final assertion distinguishes it from Unavailable/default CREATOR.
- `cancelledBeforeAnyReadStillTimesOutOnRecollection`: **does not fail on the pre-fix implementation**. With no prior read, the old Boolean also remains false and arms the next timer. This is a legitimate guard for the no-cache branch, not evidence that all three additions are mutation-sensitive to T1. The fixer correctly reports two red failures out of eight.

I also reconstructed the recorded round-3 AuthViewModels source in memory by replacing only the new holder block with the former one and removing the new onEach import. Its SHA-256 exactly matched `315797049e04a5b57e283e2c1b49550feff11dfde7a69c1aa5c468e3251ecf9d`. Thus other contents of that file were not quietly changed.

Eleven earlier production/test files outside those two narrow files match their recorded round-3 hashes, including MainActivity, Auth.kt, Components.kt, AuthScreens.kt, Signup.kt, PasswordRecoveryViewModel.kt and the earlier tests. This preserves F1/R1/R3's corruption/role safeguards, all F2 overrides, F5/R2's caps and verbatim login, and F12/S3's linear algorithm/deterministic counts. The documented signup phone-format expectation is still the only removed existing test line; no new weakening occurred. Legacy saved-state migration and host UI automation limitations remain the previously accepted notes.

Round 4's source changes are confined to the leased AuthViewModels.kt holder/import and StartupRoleStateTest.kt additions. The cumulative diff still consists of the previously reviewed leased files; there is no new staged or unrelated tracked edit. Fix result 4 documents the authorized report update. The previous reviews were not edited.

Existing artifacts corroborate **the fixer's runs, not reviewer module reruns**: StartupRoleStateTest XML has 8 tests, 0 failures/errors at `2026-11-01T14:22:31.990Z`; feature-auth totals 32 tests, core-data 33 (one opt-in skip), feature-provider 23 and core-ui 2, all with zero failures/errors. The existing red log names only the two replay tests; the green log ends BUILD SUCCESSFUL. Reviewer `git diff --check` passed. No full module test/build rerun was needed after the targeted compiled-holder probe and narrow source/hash checks.

## Device-only manual checks remaining in this review

These were not performed here; they can be automated later in an Android UI harness:

1. Real lifecycle stop/start around first successful delivery, then continuing read failure: no indefinite blank frame, no lost known role and no phantom error after a delivered role.
2. Persistent first-read failure → visible error after about 3 s; retry keeps error visible, truly retries, and transitions automatically after recovery; repeated taps remain usable.
3. Configuration/process restoration on signup with a delayed read/error before graph composition: restore the destination, confirmed role and nonsecret fields, including another recreation before reading succeeds.
4. PROVIDER confirmation while the stored role lags, signup role change and Back navigation: no silent CREATOR substitution or resurrected old form.
5. Real Context-backed corruption recovery and COM-00 write-failure/retry presentation; error-screen large text/TalkBack/insets and previously noted input/cursor behavior.

No ADB/device, server integration, global settings, secrets, external temp directory, other-worktree write, extra session/agent/branch, commit/push/PR/merge or remote document write was used. All reviewed code and reports remain uncommitted.

## worker_done

- Status: REVIEW_COMPLETE / ACCEPTED_WITH_NOTES.
- Integration proposal: **GO**. T1 closed by source trace and an independent replay of the prior compiled-holder probe.
- Items (a), (c), (e): ACCEPT. Items (b), (d): ACCEPT WITH NOTE for the current single synchronous host contract and the third test's regression-guard role.
- No remaining blocking finding in this narrow scope; device checks above remain unexecuted.
- Sole deliverable: `docs/orchestration/development-2026-11-01/common-fix-review-gpt-4.md`. Production/tests/prior reviews unchanged; no module rerun; everything left uncommitted.
