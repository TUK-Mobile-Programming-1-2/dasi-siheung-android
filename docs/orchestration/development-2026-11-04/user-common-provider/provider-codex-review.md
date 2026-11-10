> Current status: **APPROVE provider revision after P2 fix**; see the recheck addendum below. The initial verdict and finding remain as historical evidence.

# Independent provider common-host review — 2026-11-04

Verdict: **REQUEST CHANGES** for one P2 correctness issue in the new request-link entry point. The provider callback seam is otherwise compatible with the pinned shared source; shared host composition and runtime acceptance remain pending.

Reviewer: dispatched Codex task `task_4b40ead7063a`, dispatch `ctx_1ca82b1c22ae`. Sole report owner for this task: Codex. Source was read-only in `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`; writes were limited to this report and test-root `.cache/user-provider-review/`. No source fixes, Git operations, builds, test execution, installations, services, ADB, external application writes or delegation were performed.

## Required change

### P2 — Do not discard a valid request link while the initial dataset is loading

- **Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:274–277` (`openRequest`), calling the loaded-list check at lines 185–187 and 330. Host entry: `ProviderHost.kt:54`.
- **Trigger:** a newly created/restored provider VM receives `commonExits(...).openApplicationDetail("r1")` before its initial `load()` has completed. This can occur when the host restores a common detail destination and the user immediately follows its application link. The public seam has no documented loaded-data prerequisite, and the supplied host recipe does not defer the callback.
- **Source evidence:** `ProviderUiState.requests` starts empty (line 27); `init` starts an asynchronous `load` (lines 84–85). `load` awaits `repo.spaces()` before obtaining requests (lines 103–111). Even the current default fake delays that spaces read by 400 ms (`ProviderData.kt:197,212–215`), so this is not contingent on a future remote repository.
- **Behavior and impact:** `openRequest` switches to the Requests root, then `open(Review(id))` checks the still-empty list and emits `신청을 찾을 수 없어요`. It returns false, the common callback has already navigated away, and the target ID is not retained. Successful load later fills the list without opening the requested review. A valid link therefore gives a false missing-request message and loses the user's intended destination. Initial-load failure has the same misleading absence classification.
- **Minimal fix:** retain a pending host request ID until a successful request-list load, then validate its existence/status and open its review; handle load failure through the existing error/retry state. Alternatively make this a typed deferred host command with a readiness/result contract and update the actual adapter to honor it. Merely returning false while loading still loses this callback because `ProviderCommonExits` exposes a Unit-returning action.
- **Required regression:** hold the initial spaces/request read using a `CompletableDeferred`, deliver an existing request ID through `commonExits` before completion, release the read and assert the matching review opens without a missing-request toast; separately retain the genuine missing/decided-ID behavior after a successful load. Current link tests (`ProviderHostTest.kt:88–107,111–123`) all call `advanceUntilIdle()` before delivering links.
- **Evidence level:** deterministic source control-flow analysis; this new failing scenario was not executed in this read-only review. Existing passing tests do not cover it.

## Reviewed behavior without additional defects

| Area | Assessment |
| --- | --- |
| Root switching | `showRoot` preserves an existing same-root stack and delegates other roots through the existing root-only `selectTab` gate. Chat/My return false. A same-root call can return true during submission because the requested root already owns the stack; this is a no-op, not a dropped-flow race. |
| Back and draft retention | Existing `back()` closes confirmations, steps registration backward, pops detail, then returns Requests to MySpace. Host callbacks preserve the draft. Returning from common screens must reuse the exact VM owner; the report recipe explicitly supplies the activity VM. Activity-scoped state must be cleared/scoped at authenticated account changes by the future host. |
| Submission guards | Submission lock is set synchronously before launching work. `selectTab`, `open`, bottom-tab taps and back refuse disruptive navigation. `openRequest` also requires the root-only state; a review/registration cannot be replaced by another host link. No new submit race found. |
| Loaded unknown/decided requests | After data loads, IDs absent from the pending list remain at Requests with an explicit unavailable message; no blank review or fabricated request is produced. This assessment excludes the cold-load defect above. |
| Default VM supplier | The initializer preserves empty `DEFAULT_ARGS_KEY`, `createSavedStateHandle`, and the application-resolver attachment reader. The old private supplier in test was compared directly with the new public supplier. `ProviderRoute` parameters/default behavior remain source-compatible. The explicit owner is passed to Compose `viewModel`; callers must use a SavedState-capable Android owner. |
| Tab contract | Provider tab names and labels match the actual pinned `core-ui/…/DsBottomNavigation.kt:29–33`. The new name test alone asserts literals rather than importing that enum; this review independently compared the sources. |
| Role boundary | New provider code imports no common account role, auth/session, Hilt common binding, remote API or creator implementation. Creator favorites/reviews remain null exits, with explicit host instructions to hide or report unavailable. UI role labels are not authorization. |
| Request vs conversation ID | `ProviderRoute.onOpenChat` and the review callback pass a request ID only; `ProviderCommonExits.openConversation` is separately documented as conversation ID and stays null. No conversion, synthetic conversation or successful navigation is invented. |

## Pending host composition and runtime acceptance

These are **integration obligations**, not additional defects in this provider-only revision:

- Common imports/app graph/shared bar wiring are owned by the parallel common work and later test assembly. Provider added callbacks plus a recipe, not a visible combined host. No app source caller of the new `showRoot`/`openRequest` seam was found in provider. The old provider preview build cannot prove common/provider composition.
- My/settings/account/profile/phone/DND/blocked/notices/FAQ/inquiry/reports/legal/licenses/permission/system destinations must be composed through the actual common graph. The pinned graph exposes them, but this provider revision does not prove their host reachability.
- Apply provider labels and hide or explicitly disable creator-only My tiles. The pinned My screen still displays creator-oriented application/favorites/reviews tiles. Empty-chat browse wording is also common-owned.
- Connect real request-to-conversation lookup and the conversation destination only when a confirmed contract and screen exist. Until then leave the provider review callback unavailable and show an explicit message for common conversation/search actions. Null exits must not be adapted into silent no-ops.
- The report recipe is illustrative: supply `ProviderRoute.onExit` to the actual host exit/back action (its existing default consumes root Back with an empty callback), reconcile host restore/back behavior, and preserve one provider VM across common tabs. Avoid retaining account data across logout/account switching merely because the recipe uses an activity owner.
- Authentication/logout/withdrawal/account switching, role/session gating, options adapters, backend/provider repository and uploads need their owning contracts and integration reviews. This seam establishes no server authorization or live API success.
- Provider report's request-report/notification/help entry points remain unresolved product/host callbacks. Do not infer a completed entry from the existence of a common destination.
- Still unrun: combined common/provider compile and lint, Compose navigation/UI tests, actual shared-bar selection/insets, cold-load link runtime regression, configuration/process restoration with the chosen owner, My/settings/chat round trips, Android system Back, picker result delivery after navigation, device/emulator/screenshot/accessibility review, account/session clearing and live backend integration. No Figma comparison or live success is claimed.

## Verification and revision evidence

Actual checks performed here: read the requested AGENTS/skills and their review references, inspected provider implementation/tests and pinned shared navigation/My/tab sources, compared the VM initializer and enum names/labels using Python assertions, parsed existing author JUnit XML, and computed/rechecked SHA-256 hashes. The historical `docs/orchestration/development-2026-10-26/work-plan.md` referenced by AGENTS is absent in test; current dispatch and November 4 task plan supplied the applicable narrow ownership.

Existing author artifacts contain **108 tests, 0 failures, 0 errors, 0 skipped**, including 8 host tests. This corroborates the author's recorded results; it is not an independent test rerun or proof that artifacts correspond cryptographically to every source byte. Lint (0 errors/7 warnings) and app debug build success are author-reported, not independently rerun. No provider build/test was run, and no suite was repeated.

The source is author-uncommitted WIP. Author reports HEAD `a192c3f`; no Git command was used to independently verify it. Review identity is the bytes below, not that commit alone. All four task-file hashes match the author's current report exactly. Earlier FR-4/FR-5 review approval does not cover the changed Screens/ViewModel revision or the new Host files.

| File (under provider) | Reviewed SHA-256 |
| --- | --- |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderHost.kt` | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt` | `8194e4bc310e5cc4df3795876d41fdf2d7470e97ca2da5ce0df86c0f1ed3b2a9` |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt` | `940fb1ebbeff52c35b214614b0db7d869ba58c12ef2ba921f442afbf2235c1ad` |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderHostTest.kt` | `942a751ff077936bcb85d634b6afb366b529d7ac58730629082adfa7a67ec07b` |

Pinned shared source: `.cache/user-reference/42683857a1010b6cbbcd4231a7cce95fde331a1c/source`. Evidence in test `.cache/user-provider-review/`: `source-initial.json`/`source-final.json` record 42 provider source/resource/report hashes, `reference-hashes.json` records four consumed reference hashes, and `existing-test-results.json` records the existing XML counts and hashes. The end check found **no content drift** for the recorded provider files; all four principal files also matched the author report. Any subsequent source modification invalidates this revision-specific verdict and requires rechecking the affected findings. Concurrent common implementation is outside this provider verdict.


## P2 fix recheck addendum — 2026-11-04

**Current verdict: APPROVE the reviewed provider callback/VM revision, with the existing host and device integration notes.** The original P2 is resolved; no additional blocking defect was found in the fix. This supersedes the initial REQUEST CHANGES verdict for the old `8194e4bc…` ViewModel revision only. It does not accept a composed common/provider application or certify runtime/server behavior.

Independent reviewer: Codex, task `task_24b3664f5e5c`, dispatch `ctx_07dcd127b1ee`. Reused the original code-review-excellence, Android coroutine and architecture review context. Source remained read-only; only this report and `.cache/user-provider-review/` evidence were written. No builds/tests/mutations/Git commands/device actions or additional workers were run.

### Finding disposition and control-flow review

- **Original P2: accepted as fixed.** `ProviderViewModel.kt:299–306` now retains the newest request ID while loading or after a load error, without calling the pending-membership check on an empty dataset. `load()` settles it after success (`:128–145`), clearing the pending command before opening the review. The normal pending-request validation still runs through `open` (`:199–203`). Its Boolean result means “review visible now,” so false while deferred is consistent with the unchanged Unit-returning common host action.
- **Cold load / retry:** the new gated host test (`ProviderHostTest.kt:149–160`) exercises the actual `commonExits.openApplicationDetail` callback before load completion. Failures of either spaces or requests retain the ID and the error/retry state; the regression at `:186–201` also replaces it with a newer link while in error and checks that successful retry opens the newer request. Loading itself does not erase the command.
- **Latest request read / supersession:** `claimRead` still rejects responses superseded by an applied newer read or mutation. Deferred resolution uses the current accepted state rather than the older local response. In the older-load-failure branch (`ViewModel.kt:119–126`), a superseded failure cannot introduce a new error, so the already-applied newer list can resolve the command. The dedicated test at `HostTest.kt:278–287` covers that path. Reload testing (`:263–274`) confirms a target absent from the old list is checked against the completed reload.
- **Cancellation:** the replacement `load()` cancels the previous load job; both repository-read cancellation catches rethrow without settling the ID (`ViewModel.kt:110–111,117–118`). The command survives for the replacement job, which resolves it once. The two-gate regression (`HostTest.kt:248–259`) releases the old gate before the new one and checks that no early navigation occurs. The fix leaves existing structured ViewModel lifetime and cancellation behavior intact.
- **Later navigation wins:** accepted screen opens, request filter changes, real provider tab switches, wired host tab exits and explicit `showRoot` clear the pending command (`ViewModel.kt:205,236,261,277,287`). Back from the waiting Requests root goes through the real root switch, so it clears the command too. The seven-action regression at `HostTest.kt:205–223` covers these routes. A tap on an unavailable host tab does not navigate and deliberately retains the command (`:227–232`). Re-selecting the already active provider bottom tab remains the existing no-op.
- **Open-flow / submission guards:** a command can only be deferred at a provider root. Entering registration or another screen clears it; a refused host link cannot replace an open review or registration. The synchronous submit lock and existing open/root gates remain in place, so load settlement cannot inherit a pending ID from a newly opened submission flow. Existing guard tests (`HostTest.kt:57–85`) are unchanged; the new latest-link/open-review test is at `:235–244`. No new draft loss or submit race was found.
- **Genuine missing / decided IDs:** after successful loading, absent or non-pending targets still produce the existing explicit message at the Requests root. A consumed invalid command is cleared before validation, so a subsequent load does not repeat its message (`HostTest.kt:163–182`). Valid commands are also cleared before opening; later loads do not replay them.

### Revision and compatibility

Only ViewModel, HostTest and the author's report changed among the 42 files recorded in the original review. Host, Screens, FR-4/FR-5 data/attachment sources and the existing ViewModel tests match their previous review hashes. A text comparison against `.cache/user-common-2026-11-04/VM.orig` was accepted as an original-revision comparison only after its full SHA-256 matched the previously reviewed `8194e4bc…` bytes. Public ViewModel member declarations were compared and remain unchanged; the unchanged Host/Screens hashes preserve their supplier/callback interfaces and request-ID/conversation-ID separation.

| File (under provider feature source) | Current SHA-256 |
| --- | --- |
| `ProviderViewModel.kt` | `bd4948ecea4f33214ddb4500c5130a4e1f6035bb849a9c25e2c32800de4d5222` |
| `ProviderHostTest.kt` | `dc677f292c9887f8346261be17973ae21c28480ccd12ed67fcc0375af89e1899` |
| `ProviderHost.kt` | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` |
| `ProviderScreens.kt` | `940fb1ebbeff52c35b214614b0db7d869ba58c12ef2ba921f442afbf2235c1ad` |
| `ProviderData.kt` | `0be6ef1d6bc95819bf7fa148fc86eda1b0bb4cead4db3bd813ae64630a6a2ebc` |
| `ProviderAttachments.kt` | `17555162ec51e79d62d7617b61820d9284c8c56584a0868ada625883888d0dd7` |
| `ProviderViewModelTest.kt` | `6f4ddf2dbda757874576beea9ae2dda91516b0e0669e9973f6c78114608c1fc7` |

The four task-file hashes match the updated author report, including ViewModel `bd4948ec…` and HostTest `dc677f29…`. End-of-recheck hashing found no content drift in the 42 recorded files. Evidence is in `recheck-source-initial.json` and `recheck-source-final.json` under test `.cache/user-provider-review/`; original evidence files are preserved. The source remains author-uncommitted, and the reported HEAD was not independently checked using Git.

### Test artifacts and remaining acceptance work

Read-only parsing of existing author JUnit XML corroborates **117 tests, 0 failures, 0 errors, 0 skipped**, including **17 host tests** and all nine new regression method names. The host XML timestamp is `2026-11-04T01:23:51.865Z`. Read-only parsing of `feature-provider/build/reports/lint-results-debug.xml` corroborates **7 warnings and no error/fatal issues**. Cache evidence: `recheck-existing-test-results.json` and `recheck-lint.json`, including artifact hashes. These are existing author executions, not independent reruns or proof of a combined shared-host build.

The author reports `assembleDebug` success, restoration of the original bug failing nine tests, and 13/13 killed mutations with byte-identical restoration. The inspected mutation helper and original/restored source snapshots do not contain a durable per-mutation result log; those negative-run counts remain author-reported. No test/build rerun was needed to assess this source fix, and none was performed.

The deferred command is intentionally **not persisted**. VM recreation after process death requires host redelivery; this is documented in code and the updated author report. Actual host redelivery and restoration remain unverified acceptance work, alongside the original combined-host compile/lint, Compose navigation and shared-bar/inset checks, system Back/exit wiring, My/settings/chat round trips, account/session state clearing, picker lifecycle behavior, device/emulator screenshots/accessibility and live backend integration. Options, conversation lookup/screen, unavailable common actions and unresolved product callbacks retain their previous owner/contract gaps. Approval here closes the provider P2; it does not remove those integration obligations or claim Figma/live success.
