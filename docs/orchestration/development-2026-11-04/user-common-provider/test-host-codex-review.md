> Latest verdict: **APPROVE WITH NOTES for Revision 3 debug host source**. H1–H4 source findings are closed; see the final addendum for exact scope and pending acceptance gates.

> Current status: **REQUEST CHANGES after Revision 2 recheck**; H1/provider-bound H2 fixes accepted, H3/H4 remain. See the addendum below.

# Combined debug provider host — independent Codex review

Verdict: **REQUEST CHANGES** for two P2 host account-isolation defects. The mappings and debug/release source-set wiring look consistent, but the pure logic tests do not establish activity lifetime or stale callback isolation. No release authentication bypass was found in the reviewed wiring.

Task `task_fb5a56ce6c91`, dispatch `ctx_755ff1ba5ce7`; reviewer and sole report owner: dispatched Codex. Reviewed current uncommitted test-root WIP after the source writer was reported stopped. Scope: the four assigned host/test files plus relevant manifest/dependency/DI wiring. Reused the original code-review-excellence, Android architecture and coroutine review context. No source writes, builds, test execution, Git commands, ADB/device actions, installs, services, additional workers or external writes were performed. Only this report and `.cache/host-review/` were written.

## Required changes

### H1 — P2: a finishing old preview signs out a newer fixture session

**Location:** `app/src/debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt:49–50`; fixture acquisition at `:35,44`.

**Trigger:** launch preview A, then launch another instance B or otherwise replace the singleton with a new PROVIDER fixture scope, then finish A. The debug DI module provides one process-wide fixture; the exported preview activity has standard launch mode. A checks only `isFinishing` and `role == PROVIDER`, so it clears B's newer identity. Another preview choosing PROVIDER before A finishes is the same case. The configuration-change guard does not prove ownership of the current account scope.

**Impact:** destroying an obsolete activity signs out the active fixture, removes its provider/common entries and loses its current draft/attachment workflow. This is a debug fixture lifecycle defect, not a production sign-out path.

**Minimal fix:** retain the identity/scope token acquired by each activity, including later fixtures it starts; preserve that owned token across configuration recreation; and clear only if the singleton still matches it. Use an atomic compare-and-clear on the coherent session snapshot when the separate common fix is available. A role-only check remains insufficient even after moving from two flows to one snapshot. If a single-instance preview is intended, enforce/test that invariant too, including interaction with the other fixture entry.

**Missing regression:** A owns scope 1; B replaces it with provider scope 2; A finishes; scope 2 must remain. Also verify normal owned finish clears, rotation preserves the identity, and a new fixture started by A updates A's ownership token. Existing pure tests never create/destroy an activity.

### H2 — P2: old-account callbacks are rebound to a new account's ViewModel

**Location:** `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt:77–85` and `:103–107`; dispatch wrappers at `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt:89–99`.

**Trigger:** retain A's common-screen `openApplicationDetail` callback, replace A with provider account B, and deliver that old callback after B's provider entry is current. The navigator is remembered only by `nav`; its exits supplier dereferences `rememberUpdatedState(providerVm)` at delivery time. A's callback therefore invokes B's VM and forwards A's request ID. A retained `openChatTab` also navigates without checking its originating account. Queued UI events/outgoing navigation content must not gain the new account's authority simply because their old destination was removed.

**Source-level proof:** construct `providerNavigator` with `exits = { currentExits }`; retain `openApplicationDetail`; change `currentExits` from A to B; invoke the retained callback. The wrapper necessarily calls B's action. The real host has exactly that mutable-supplier structure, with no captured account token to reject stale delivery. This trace was not executed as a test.

**Impact:** removing A's back-stack entries does not make its callbacks account-safe. A stale action can navigate B or open B's request review under a coincidentally matching fixture ID. During signed-out/role-mismatched transitions there is no immediate callback guard either: the gate redirects asynchronously via `LaunchedEffect` (`CombinedHost.kt:70–73`), while VM lookup, the common bar and graph remain composed (`:76,90–118`). Stack cleanup alone is not an identity check at action delivery.

**Minimal fix:** build callbacks for an immutable originating account scope/provider entry and verify both current coherent session and live entry still match it before navigation or VM access. Old callbacks must become inert, rather than redirecting into a newer VM. Guard common-tab actions as well, and suppress provider/common rendering/actions when the gate no longer matches the entry while cleanup is pending. Use the upcoming session snapshot adapter without duplicating/re-reviewing the separately tracked common fixes.

**Missing regression:** retain A's navigator/bar callbacks; transition to signed-out, CREATOR and a different PROVIDER scope; old callbacks must neither invoke B's exits nor push common routes, while newly created B callbacks still work. `exitsWithoutAProviderViewModelAreInert` only covers a permanently null supplier. The scope route-string test cannot detect callbacks observing a newly non-null account VM.

## Other source assessments

| Area | Assessment and limit |
| --- | --- |
| VM owner and drafts | The provider entry explicitly owns the VM both at host lookup and inside ProviderRoute. Common tabs pop above that entry without removing it, so round trips should preserve VM draft/attachment state. This was not exercised with a real NavHost. |
| Tabs and bars | Host bar selection matches exact MY/CHAT_LIST roots; provider uses its rootTab/showsTabBar. Common settings/children and provider registration/review hide the bar. Enum mappings agree. Account-transition guarding needs H2. |
| Back and exit | backToProvider intentionally does nothing if provider is already on top, after which the VM exit still executes. Provider root onExit is explicitly wired to finish(), removing the earlier empty callback gap. Common child back remains graph-owned; actual Android Back/animation ordering is unrun. |
| Request links | commonExits returns to the same provider entry and forwards request IDs to the previously reviewed cold-load deferred-link implementation. No incoming-link source exists here, so process-death host redelivery is still absent/unverified. Stale-account forwarding needs H2. |
| Unavailable actions | Provider onOpenChat is null; common conversation/search are null and become explicit unavailable toasts in commonGraph. Favorites/reviews are null for provider. No request-to-conversation ID conversion is fabricated. |
| Scope/restoration | Another scope requests a fresh provider route; signed-out/mismatch use whole-stack replacement. Process death resets the fixture to null and should redirect restored navigation to signed-out. Actual restoration/disposal behavior is untested; H1/H2 block account-isolation acceptance. |
| Release boundary | feature-provider is debugImplementation; host/activity/fixture bindings live in debug. Main manifest omits previews; release DI uses Pending session/repositories. Existing merged release manifest lists only MainActivity, while debug lists the preview entries/test launcher. No release role-based bypass found; this is not release build certification. |

## Evidence and acceptance gates

Existing JUnit XML totals **257 cases, 1 skipped, 256 executed, 0 failures/errors** across app/core-ui/core-data/feature-auth/feature-common/feature-provider. Host logic has **9 passing pure tests**, timestamp `2026-11-04T02:11:42.538Z`. They exercise mappings/session values/fake closures, not Compose navigation, activity destruction, process restoration or stale callbacks crossing accounts. XML counts/hashes are in `.cache/host-review/existing-test-results.json`.

**Build evidence updated during review:** the integration report originally documented only temporary AGP 9.4.1 assemble/lint. It was then updated by the author with an AGP **9.5.0** verification section. Read-only inspection of `.cache/host-integration/verify-agp950.log` corroborates `:app:assembleDebug`, `:app:lintDebug` and `BUILD SUCCESSFUL`; current lint XML contains **13 warnings, no error/fatal issues**. The catalog remains 9.5.0 with an unchanged hash, and the reviewed host source also stayed unchanged. Accordingly the original missing 9.5.0 assemble/lint gate is now satisfied by existing author evidence for this snapshot, not left pending or independently rerun. Temporary 9.4.1 success (6 warnings) remains historical evidence only. Build log/lint hashes are in `build-evidence.json`.

Separate common F4/F5 session/thumbnail/ViewModel work is **outside this review**. The pre-recheck common copies are neither approved here nor new findings attributed to the host. Final acceptance requires frozen imports, the coherent identity adapter update and fresh verification of the resulting revision. Argon security review remains pending/unavailable, not passed.

Still unrun/pending: H1/H2 regressions; actual combined NavHost tabs/back/child-bar/VM-scope checks; configuration/process restoration and fixture redelivery; logout/switch/withdraw/destroy races; draft/SAF attachment retention through common screens and lifecycle; device/emulator, TalkBack, dark-mode/inset screenshots and actual backend/conversation contracts. Report/photo/session-event/help/notification entry points remain deliberately unconnected per the implementation report. No Figma, runtime/device, live authentication or server success is claimed.

## Revision identity

Four host/test hashes match the author's host-hashes.txt prefixes:

| File | SHA-256 |
| --- | --- |
| `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` | `1e7655d19054ce7ef73a7caae8be7900c16c4332dde8c65bfb2b134b96acf3ba` |
| `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `71d7d030e1570d9eb70411880c0f815755341990252729304aee5851c38e7b6d` |
| `app/src/debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt` | `69e30335bcc7d67a81ecf7139da6afab8133fd4158acc6bafb576ba0a4dbd558` |
| `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `b30e336d67511c58a6f0dbe93b7acef0089fbe3ebd6f10c70d3c284bd7f8d12a` |

Full hashes for these files, manifests, settings/catalog, app dependencies, debug/release DI and the integration report are in `source-initial.json`/`source-final.json` (12 recorded files). **No reviewed source/configuration content drift occurred.** The integration report alone changed during review to add the 9.5.0 verification update; both document hashes are preserved and the updated evidence was read. Any subsequent source change, including the pending session adapter migration, requires a new revision-specific check.


## Revision 2 recheck — H1/H2 fixes and coherent session import

**Current verdict: REQUEST CHANGES.** H1 is resolved, and H2's provider-bound callback rebinding is resolved. Two remaining host wiring defects (H3/H4 below) prevent accepting this revision. The 285-case result and pure helper tests do not execute the affected Compose retention/sign-out completion paths.

Independent reviewer: Codex, task `task_b9cd4bcb0aca`, dispatch `ctx_0f1d47c63732`. This addendum concerns the exact latest frozen test source. Source remained read-only; only this report and `.cache/host-review/` evidence were written. No build/test rerun, source fixes, Git, ADB, external writes or additional workers were used.

### H3 — P2: current gate buttons remain permanently stale after the gate's identity changes without a route change

**Location:** `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt:140,152`, combined with `ProviderHostLogic.kt:45–46`.

**Trigger/reproduction:** A is displaying the signed-out route for snapshot `(null, 2)`. While A is stopped, another preview sharing the singleton starts provider scope 3 and finishes/signs it out to `(null, 4)`. A's lifecycle-aware snapshot collector resumes with the latest `(null, 4)`; it need not observe intermediate scope 3. Its top route is still SIGNED_OUT, so `destinationFor` returns null and keeps the same entry. The actual gate guard is remembered only by `entry.id`, retaining origin `(null, 2)`. Every current Start/Close button now fails `isLive()` against `(null, 4)` and silently does nothing. An identity replacement from CREATOR scope X to CREATOR scope Y while already showing MISMATCH has the same issue even without intermediate provider state.

**Impact:** the visible current screen is unusable after a legitimate shared-fixture identity change. Old callbacks must be inert, but the current screen must receive new working callbacks. `anOldSignedOutScreenCannotRestartTheFixtureAfterANewAccountExists` constructs a fresh `g2` manually; the production `remember(entry.id)` never constructs it for this same-entry case.

**Minimal fix:** key each gate's guard by both entry identity and the coherent snapshot it represents, or create a new gate entry for each scope. Capture the rendered snapshot as its immutable origin rather than reading an unrelated latest identity during guard creation; retain the delivery-time live snapshot check. Do not relax old guards. Add a same-entry gate regression where null scope 2 becomes null scope 4 (and CREATOR X becomes CREATOR Y): old actions inert, newly rendered current actions usable. A lifecycle stop/resume integration test must cover conflated intermediate snapshots.

### H4 — P2: the provider-origin guard rejects every successful sign-out completion, losing account-switch intent

**Location:** `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt:152` (`toLogin = { role -> guard.run(role, toLogin) }`); host consumer `ProviderCombinedHost.kt:101,145`.

**Trigger/reproduction:** in provider settings choose “창작자 계정으로 전환” and confirm. The existing common contract deliberately calls its completion only after sign-out returns Done (`CommonSessionLogic.kt:22–31`, `SettingsScreen.kt:205–210`). Fixture sign-out atomically changes `(PROVIDER, n)` to `(null, n+1)` before invoking that completion. `providerNavigator.toLogin(CREATOR)` then checks the old provider-origin snapshot and necessarily rejects it, even though this operation successfully signed out the correct identity. The actual host's requestedRole is therefore never assigned; its explicit “creator switch is unavailable in this preview” message cannot appear. The automatic gate still takes the user to generic signed-out, so this is lost completion/intent, not a failed logout or release authorization bypass.

**Impact:** a successful account switch is treated like a stale callback and silently loses the requested target/explanation. `aLiveOriginDeliversEveryCallback` invokes toLogin while the original provider session is still live; it does not test the real post-Done ordering.

**Minimal fix:** distinguish a validated sign-out completion from an arbitrary old provider action. Carry/validate a receipt or snapshot for the completed identity transition (and reject it if a newer identity has since replaced that result), or make the preview explicitly report unsupported switching before signing out. Do not broadly remove the stale-callback guard or allow any current null role to authorize an old completion. Add a test using the actual Done-after-compare-and-clear order: correct successful switch retains its target/explanation, Stale does nothing, and a later B identity cannot be navigated by A's late completion.

### Earlier findings and other wiring

- **H1 resolved at source level:** `PreviewOwnership.acquire` records the fixture snapshot created on the main thread. Activity initializes ownership after super.onCreate and before composition; fresh launches acquire, rotation restores scope only with the matching process epoch, onSave saves the owned token, and only finishing onDestroy releases it before super.onDestroy. The exact fixture compare-and-clear is non-suspending and returns Stale for A after B replaced it. A newly started fixture updates the owned token. Process-death tokens are rejected rather than matched to recycled scope values. The main-thread acquisition assumption matches the actual activity/button callers. Helper tests cover these values; they are not actual Android lifecycle execution.
- **H2 provider callback rebinding resolved:** `BoundEntry` is remembered by provider entry ID, captures that entry's immutable commonExits/VM, and builds guarded navigator, host bar, provider-tab and exit callbacks. Delivery compares the coherent live snapshot and looks up the provider entry on the actual NavController, rather than retaining a mutable VM supplier. Old A callbacks do not redirect into B; new B helpers work. H3/H4 are additional guard integration errors, not a claim that the old mutable supplier remains.
- **Mismatch cover:** renderable rejects old provider/common stacks under a different gate before creating the provider VM/bars/routes, and the null/ENTRY case remains renderable so a fresh NavHost graph can initialize. The cleanup effect remains above the cover return. Actual NavHost removal/recomposition/transition timing remains untested.
- **Restoration/back/drafts:** the explicit provider-entry VM owner and common-tab pop-above-provider model remain. Provider root exit still calls guarded finish; bottom-bar/root/child selection and hidden-bar rules are unchanged. Process death intentionally returns the in-memory fixture to signed-out; no incoming-link producer/redelivery is installed. Real Compose restoration, cleared-entry access, retained old lambdas across configuration recreation, system Back, draft/attachment preservation and gate cover behavior still need runtime tests.
- **Release/null callbacks:** no new production login/auth binding was introduced. Debug-only host/fixture dependency wiring and release Pending bindings remain. Conversation/search remain unavailable, creator tiles null, and request IDs are not conversation IDs. No real authorization/server success is established.

### Exact revision and existing artifacts

The following full hashes match the latest Revision 2 section of the author report:

| File | SHA-256 |
| --- | --- |
| `ProviderCombinedHost.kt` | `89dabb7b1ca9204326d24f79b2236e57bb080609241ad6c4342f7aac9684dc9c` |
| `ProviderHostLogic.kt` | `03f5c48477b7d2a13aff797b2af467f3a00f98d8555bcc90204e12a47bccbe42` |
| `ProviderPreviewActivity.kt` | `e73f8228cc55095d51577ea201bea9fa2a4ed14a0e6534ff37e41261a6cd074d` |
| `ProviderHostLogicTest.kt` | `16d3eead9a21954fa319a14b3af774835ef06186dea9392143d00acc5884df98` |

All **nine** approved common round-2 import files match `.cache/host-integration/round2-pins.txt` byte-for-byte (`rev2-import-pin-check.json`). This checks the import identity; it does not re-review or supersede the independent common acceptance. The coherent SessionSnapshot/signOut(expected)/Stale contract was read only to assess the host adapter and completion ordering.

Existing author JUnit XML corroborates **285 cases, 1 skipped, 284 executed, 0 failures/errors**. Detail correction: **ProviderHostLogicTest contains 21 tests**, while the app module total is 23 including two AuthHostLogic tests. They are pure JVM/helper tests, not 23 new host Compose/lifecycle tests. Host XML timestamp: `2026-11-04T02:23:20.044Z`. Evidence: `rev2-test-evidence.json`.

Existing `.cache/host-integration/verify-rev2.log` contains assembleDebug, lintDebug, release Hilt and BUILD SUCCESSFUL. Current app lint XML corroborates **0 errors / 13 warnings**; catalog remains AGP **9.5.0**. These are author-run checks, not independent reruns; the author's diff check and mutation-negative-run counts remain reported evidence. Log/lint/catalog hashes: `rev2-build-evidence.json`.

`rev2-source-initial.json` and `rev2-source-final.json` record the four host/test files, report, session contract and relevant manifest/configuration/DI hashes; **no content drift was observed during recheck**. These current hashes supersede the original-review byte identity, while original findings/evidence remain historical.

**Pending acceptance:** H3/H4 fixes with appropriate regressions; independent Argon security review; actual NavHost/activity/lifecycle/process-death testing and device/emulator evidence; account-switch/withdraw/logout/destroy concurrency, stale callbacks and new identity usability; restored VM scope/draft/SAF state; accessibility/dark-mode/insets; a real snapshot-aware secure authentication adapter and production authenticated host; backend/conversation contracts. No Figma comparison, device/runtime pass or real-auth success is claimed. Recheck any subsequent source revision before acceptance.


## Revision 3 focused recheck — H3/H4 correction

**Current verdict: APPROVE WITH NOTES for this exact debug host source revision.** H1–H4 are closed at the source-review level; no remaining blocking defect was established in this focused recheck. This accepts the scoped debug callback/ownership code, not runtime/account-isolation certification, production authentication or backend behavior. Independent Argon and actual Compose/activity/device acceptance remain pending.

Reviewer: Codex, task `task_75a781ae64e0`, dispatch `ctx_9ad603b1bb27`. Read all six changed debug/test files, the latest integration report, frozen manifests and existing artifacts. No source changes, builds, test execution, Git commands, ADB, external writes or additional workers were performed. Only this report and `.cache/host-review/` evidence changed.

### Finding disposition and actual wiring

- **H3 resolved:** both SIGNED_OUT and MISMATCH destinations now capture `rendered = session.value` and use `remember(entry.id, rendered) { port.guardFor(rendered, null) }` (`ProviderCombinedHost.kt:141–156`). The guard is built from the snapshot the current UI represents, not a fresh mutable read during construction. An unchanged route with a newer null/CREATOR scope therefore produces new usable callbacks while the previous snapshot's retained callbacks remain inert. SessionPort preserves that immutable origin and checks the direct live session at delivery. The lifecycle-resume/StateFlow-conflation scenario is addressed by these actual remember keys; executing that Compose/lifecycle path is still unrun.
- **H4 resolved for the real Done-after-clear ordering:** debug DI binds `AuthenticatedSession` to `ReceiptingSession(fixture, receipts)` using the same singleton receipt object injected into the preview activity. Thus the common FakeAccountRepository's successful logout/withdraw records the expected identity and resulting snapshot before common invokes its completion. `providerNavigator.toLogin` now uses the dedicated `runAfterSignOut`, and the host's callback preserves the requestedRole. This no longer incorrectly demands that the already-signed-out provider snapshot remain live.
- **Receipt isolation:** `ReceiptingSession` records only Done, never Stale/Unavailable. `runAfterSignOut` requires the recorded source snapshot to equal the callback's own origin and the current live snapshot to equal that receipt's result (`SignOutReceipts.kt:14–30`, `ProviderHostLogic.kt:88–89,171`). A fresh B identity, B's later sign-out, or a direct fixture sign-out without the wrapper cannot satisfy A's old source/result pair. There is no “any null role” authorization. Scope increments prevent a later fixture identity from reusing the pair in this process. The completion intentionally does not require A's entry to remain mounted after successful sign-out; it changes the signed-out presentation rather than acting on B's VM or pushing B's routes.
- **H1 preserved:** ownership still captures the main-thread acquired snapshot, saves/restores its scope only for the current process epoch, updates the token on a new fixture start and releases only on finishing destruction using the atomic expected-snapshot compare-and-clear. Activity initialization precedes composition; configuration destruction does not release; an old A release cannot clear newer B. PreviewOwnership uses the direct fixture rather than the wrapper, so activity cleanup does not mint a common completion receipt. Actual Android rotation/process-death/finish ordering remains unrun.
- **H2 preserved:** ordinary navigator, bar, provider-tab and exit actions still use immutable entry/session origins, the bound entry retains its own VM/exits, and the delivery check directly reads the coherent current identity and current provider entry. The special receipt path is limited to sign-out completion. The mismatch cover and initial ENTRY allowance remain. New B ordinary callbacks work; removed A ordinary callbacks are not rebound.
- **Navigation compatibility unchanged:** selected tabs/root-vs-child bars, explicit root finish, stable provider-entry VM scope across common tabs, cold-request forwarding and unavailable conversation/search handling remain as previously assessed. This source review does not establish NavHost transitions, draft/SAF restoration or process-death link redelivery at runtime.

### Nonblocking receipt limitation

The receipt store is a single last **identity-transition pair**, not an operation-unique consumable token. `confirms` reads without consuming, so repeated toLogin calls for the same source/result pair remain accepted while that exact signed-out result is current; a callback with another requested target can update the preview's requestedRole again. The existing producer contract calls this only after Done, and the current host effect only updates the signed-out target/explanation. No newer identity is authorized and no repeated sign-out is performed, so this is not a blocker for this debug-only revision. Do not describe it as exactly-once delivery or reuse it as a real-auth transition receipt without defining operation identity, consumption/idempotency and replay tests.

The wrapper's post-Done result read and PreviewOwnership's set-then-read acquisition also rely on the documented main-thread fixture use. The concrete bound fixture does not suspend in compare-and-clear, and the current UI callers execute on main. A future suspending/cross-dispatcher real adapter must return the resulting snapshot atomically rather than reading it later. These production contracts remain pending.

### Hashes, scope and existing verification

| Changed file | Current SHA-256 |
| --- | --- |
| `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` |
| `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `e8421c26e77120a389675f2b131e92c0a4c327f80b11d7930a2e1c362fa2f155` |
| `app/src/debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt` | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` |
| `app/src/debug/java/com/dasisiheung/android/SignOutReceipts.kt` | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` |
| `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt` | `fe4df0559068cf86487143321b266503bfc9dbc7cc79c619ff555c4b042fa23e` |
| `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `b93c25ec016af12b24fb323c333a008fd848bc40b12e6bf1bff408f7d0e47582` |

All six hashes match the author's Revision 3 report. Independently hashed immutable manifest files:

- Rev2: `9926ae4ac4c18b855d5c4ae9bd7ff3ef21173400bcdcbec6e5dcbd13a4930878` (198 source entries).
- Rev3: `46b50be6d5ce584a07c6cc4734806fc0e86cbb8876874bd91fe58d9ad1de57a4` (199 source entries).

Comparing their source-hash entries yields exactly the six files above, including the new SignOutReceipts source; common/provider source and catalog/build configuration entries are unchanged. Every one of the 199 current source entries matches the frozen rev3 manifest. This parses existing recorded Git-status text; no Git command was run. `rev3-manifest-check.json` stores the comparison. `rev3-source-initial.json`/`rev3-source-final.json` show no content drift during this recheck.

Existing XML corroborates **291 cases, 1 skipped, 290 executed, 0 failures/errors**. ProviderHostLogicTest has **27 pure tests** (six more than rev2), and the app total is 29 including two auth tests. Host suite timestamp: `2026-11-04T02:32:32.613Z`; hash/count evidence is in `rev3-test-evidence.json`. The added gate tests construct current guards manually and the receipt tests use real fixture/FakeAccountRepository paths: neither is a Compose remember/lifecycle test.

Existing `.cache/host-integration/verify-rev3.log` contains successful all-module unit-test tasks, debug assemble/lint, release Hilt and BUILD SUCCESSFUL. Current lint XML has **0 errors / 13 warnings**; the catalog remains AGP **9.5.0**. `rev3-build-evidence.json` records log/lint/catalog hashes. These checks were run by the author and read here, not independently rerun. The clean diff check and negative mutation results remain author-reported.

**Still pending:** independent Argon security acceptance; real Compose/NavHost/activity/lifecycle/process-death execution, same-route resume and delayed-lambda checks; stale-entry disposal and restoration/back behavior; account switching/logout/withdrawal/destruction races; draft/SAF attachment retention; device/emulator/accessibility/dark-mode/inset evidence; real snapshot-aware secure auth and production authenticated host; actual decoder/backend/conversation contracts. No runtime, Figma or live-auth/server success is claimed. Any later source revision requires a new scoped check.
