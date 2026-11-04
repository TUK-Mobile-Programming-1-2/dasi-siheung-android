# Independent combined provider review — 2026-10-29

**Verdict: ACCEPT_WITH_NOTES. Navigation M1: RESOLVED. Navigation L1: PARTIAL.** No blocking correctness regression was found in the current Route's reachable flows. The combined code passes 62 freshly executed unit tests and debug app assembly. The real Compose slot wiring, visibility, insets and accessibility remain unexecuted; this accepts the provider shell and state changes, not a visible integrated bottom bar.

## Scope, ownership and evidence

- Independent Codex verifier; task `task_dae3a5d6aa8b`, dispatch `ctx_8f420142e2c1`. The reviewer authored none of the implementation.
- Worktree `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`, branch `dldnwls07/provider`, HEAD `88d96dc923700e5227e4081ce47e57178f60839f`.
- Reviewed the **combined uncommitted tree**, including both Claude sessions' changes in `ProviderViewModel.kt`, `ProviderScreens.kt`, `ProviderViewModelTest.kt`, and untracked `ProviderNavigationTest.kt`.
- Read `navigation-design.md` (including follow-up/concurrent-writer notes), `navigation-design-review.md`, `.cache/review/gpt-6.1-sol-review.md`, `review-fixes.md`, related provider attachment/choice/data sources and tests, and preview call sites.
- Read the required README, developer brief, shared-skills/project-skills instructions, frontend implementation guide and read-only product-scope/pending-decisions/branching references. Applied the orchestration and code-review-excellence skills.
- Design evidence: read-only test-worktree `docs/orchestration/development-2026-10-26/figma-provider-context.txt` and `frontend-definition.txt`. These are **snapshots**, not latest Figma. They describe four provider tabs, HST-00 `802:13076`, bottom-nav `839:9984`, M3 NavigationBar and no bar over sub-screens/bottom-CTA flows. HST-03 remains provisional.
- Sole new nonignored file/leased report: this document. No source, feature test, Gradle, existing report or other-worktree file was changed. Compiler experiments and copies exist only under ignored `.cache/nav-combined-2026-10-29/`; the supplied recipe also uses its prescribed existing `.cache/pr-gradle` and `.cache/android` paths. No extra agent/session was created.

## Previous navigation findings

### M1 — RESOLVED: every bottom-tab dispatch reads current state before dispatch

**Locations:** `ProviderViewModel.kt:160`–163; `ProviderScreens.kt:106`–118; HST-04 `ProviderScreens.kt:113`, `:364`, `ProviderViewModel.kt:167`.

The Route passes only `{ viewModel.onBottomTab(it, onTabSelected) }` to the bar slot. That method reads `_state.value` at invocation time and returns for `submitting || !showsTabBar` **before** either host dispatch or provider tab selection. The callback captures the ViewModel and host function, not a stale Compose `state`. A retained/deferred callback cannot invoke Chat/My or switch provider tabs after entering registration, attachment work in registration, review/confirmation, or submitting. `selectTab` retains its additional provider-root guard.

HST-04 Chat is separately wired through `openChat(requestId, onOpenChat)`; a null host publishes the unavailable message and preserves the review. It is intentionally a review action, not a bottom-tab action. This review does not claim that `openChat` has the bottom-tab off-root guard: it must work on Review.

**Independent mutation evidence:** compiled a cached copy of the current ViewModel and ran the existing Navigation suite against it. Baseline: 10/10 pass. Removing the entire `onBottomTab` guard: 1/10 fails, specifically `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot` at `ProviderNavigationTest.kt:138`, expected `[Chat]`, actual `[Chat, Chat, My]`. Production sources were never mutated.

### L1 — PARTIAL: meaningful gate coverage added; Route boundary remains untested

**Locations:** `ProviderNavigationTest.kt:115`–160, `:163`–172; Route `ProviderScreens.kt:106`–118.

The new retained callback test calls the **actual production ViewModel dispatch method**, through an equivalent lambda created in the test. It records a non-null host, opens registration with a facility selection and suspended proof read, verifies the in-flight attachment survives, then checks a reject dialog and suspended approval. Host calls, stack, draft and choice/proof state are asserted. `reviewChatGoesToHostOrSaysUnavailable` exercises actual `openChat` with and without a host. Wrongly typed saved roots now have coverage, and the navigation recreation test copies saved values into a fresh handle.

The comment calling this the “exact callback” is stronger than the evidence: the test **does not capture a callback from a composed ProviderRoute**. All 62 tests could stay green if Route stopped calling the slot, passed an unguarded/no-op callback, wired HST-04 directly to the host, or removed inset consumption. Existing root-switch tests call `selectTab` directly; the retained callback test does not establish successful MySpace/Requests root switching through `onBottomTab`. Null-host bottom-tab fallback is likewise not driven through this gate in the suite.

**Further mutation evidence:** removing only the `submitting` part of the gate (`if (!s.showsTabBar) return`) still passes all 10 Navigation tests. Their submitting case is also off-root, so the off-root condition masks loss of the submitting condition. This is a coverage limit, not an observed production bypass: current mutations submit only from sub-screens, and the production code contains both checks.

**Low severity / nonblocking follow-up:** when Compose test infrastructure is owned/available, use a recording slot to capture the real callback, assert visibility/active tab, dispatch provider and host tabs with/without hosts, and verify review Chat and inset behavior. Add a focused state test if root-plus-submitting becomes reachable or a supported injected state. Compose dependencies/configuration were explicitly out of scope here; no Gradle change was made.

## A+B interaction review

All locations in this section are relative to `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/`, unless a test path is named.

| Interaction | Result and evidence |
| --- | --- |
| `open()` submitting and same-class guard | `ProviderViewModel.kt:103`–107 refuses new screens while submitting and consecutive screens of the same class. `open(Requests(Confirmed))` on a Requests root stays on that root without a duplicate. Reopening Register while already on Register preserves its current step/draft. Review(r2) while Review(r1) is on top is also ignored: this is broader than destination equality and makes the first queued row tap win. Current UI has no “switch to another review” action inside Review; no current flow requires this replacement. Future callers needing it should explicitly replace/back first or refine the contract to destination identity. Scratch probes confirmed these behaviors. |
| Register exit/reopen and restore | `saveDraftAndExit` still preserves the draft; a subsequent Register entry starts at the requested/default step. Root restoration at `:49`–55 plus KEY_ROOT persistence at `:70`–74 preserves a Requests-owned Register stack as well as Home-owned registration. Independent fresh-handle probe: `[Requests, Register(2)]` restores, bar stays hidden, back decrements steps, reaches Requests, then Home, then exit. Existing saved-state unit tests are not an Android SavedStateRegistry/Bundle process-death test. |
| Home shortcut vs remembered filter | `ProviderScreens.kt:111` calls `showPendingRequests`; `ProviderViewModel.kt:135`–137 sets Pending before selecting Requests. From Home it correctly overrides a remembered Confirmed filter; ordinary bottom-tab switching keeps the remembered filter (`:129`–150). New regression test `ProviderViewModelTest.kt:210`–215 covers the actual Home scenario. See the low-severity method-contract edge below. |
| Decision cleanup vs root/bar | `act` at `:191`–203 removes every Review of the decided id, preserving other stack entries. Reachable UI stacks retain Home/Requests first, so `rootTab` and `showsTabBar` (`:39`–40) remain valid, and ordinary approval/rejection returns to the owning root. `ProviderNavigationTest.kt:85`–91 and `ProviderViewModelTest.kt:185`–191 cover normal paths. A defensive scratch probe constructed two nonconsecutive Reviews of r1 around Register: rejecting removed both Reviews, retained `[Requests, Register]` with the bar hidden, and exiting Register exposed the Requests root/bar. No stack can become empty via the current Route's decision path. Arbitrary public `open()` sequences are not fully normalized; this change is not a general-purpose navigation graph. |
| Step errors vs in-place navigation | `replaceTop` at `:388`–389 now clears step-local `draftError` on back/goToStep/valid forward movement; request-filter changes also clear it. `nextStep`'s first-invalid gate at `:345`–347 and failed attachment recheck at `:355`–357 write the destination step **and its error together**, so the clearing helper does not erase those errors. `ProviderViewModelTest.kt:218`–228 and `:238`–247 cover error clearing and final-gate error preservation. The error is now pinned above the CTA and marked as a polite live region (`ProviderScreens.kt:546`–551); actual large-font/TalkBack layout is unverified. |
| Dataset revisions vs approval/submit | Load captures both revisions at `:83`–84 and applies each dataset independently (`:89`–92). Successful decision increments only requests (`:199`); successful submit increments only spaces (`:361`). Slow pre-mutation responses cannot overwrite the mutated dataset, while the untouched one is retained/applied. There are no suspension points between revision increment and state publication. New `ProviderViewModelTest.kt:194`–207 starts with empty state and proves requests still load after submit while submitted spaces survive; existing `:260`–276 proves a slow load cannot undo approval. Failure/cancellation does not increment revisions. Cooperative load cancellation is retained. Failed-read partial-data policy is unchanged (the load still waits for both reads before applying). |
| Submit cancellation test | `ProviderViewModelTest.kt:170`–182 now observes the action Job and asserts `isCancelled`, in addition to retained draft/no failure toast. The production catch at `ProviderViewModel.kt:366`–368 still rethrows. This is stronger evidence than the previous assertions; actual ViewModel disposal during a suspended action was not tested. |

### N1 — Low, nonblocking: `showPendingRequests()` has a Home-only effective contract

**Location:** `ProviderViewModel.kt:135`–137 and `:148`.

**Failure scenario:** on an existing `Requests(Confirmed)` singleton root, call `showPendingRequests()`. It changes `requestsFilter` to Pending, then `selectTab(Requests)` returns because that root is already selected. The visible list remains Confirmed; leaving/re-entering Requests later shows Pending. An independent scratch probe reproduced this exact mismatch.

**Impact:** the sole production caller is Home (`ProviderScreens.kt:111`), so the current Home shortcut works and this edge does not block the combined changes. It matters if this public helper is later reused as a universal “open Pending” action or a deferred Home callback is invoked while Requests is active.

**Suggested fix:** either explicitly constrain/document the helper as a Home-only action and avoid changing remembered state when navigation is refused, or, on a Requests root, replace the current filter with Pending after the same safety checks. Add the current-root Confirmed scenario when making that contract broader. No fix was made by this review.

No additional high/medium severity finding or new confirmed accessibility regression was identified within the changed, currently reachable flow. Selected-tab semantics and the polite error live region improve static semantics; they are not a device accessibility acceptance.

## Requirement table

PASS means scoped source/state/build evidence, with runtime limits stated.

| Requirement | Result | Evidence / limits |
| --- | --- | --- |
| Optional bottomBar; source compatibility | PASS | `ProviderScreens.kt:78`, `:88`–95 appends nullable `bottomBar = null`; prior positional parameter order remains. Existing lambda host callbacks remain accepted by nullable function types. Local `ProviderPreviewActivity.kt:15` compiled; common/test preview call sites were read-only and use the same `ProviderRoute(onExit = …)` form. Callback behavior now delivers Chat/My only; provider root selection is communicated by `active`. Binary compatibility/function-reference arity compatibility is not claimed. |
| Only MySpace/Requests roots show bar | PASS, static/state | `ProviderViewModel.kt:39`–40 and `ProviderScreens.kt:106`, `:118`. Current Route/restore invariants keep Home or Requests first; Register/Review/dialogs are nested. `showsTabBar` itself checks singleton stack size rather than explicit screen type; arbitrary malformed externally constructed UiState is outside the ViewModel's emitted stacks. Actual Compose slot invocation count was not tested. |
| One tap-time gate, no duplicates/protected-flow loss | PASS; L1 partial coverage | Route invokes `onBottomTab`; both host/provider dispatches follow current-state checks. `selectTab` replaces rather than pushes roots, repeated taps are no-ops. Gate mutation fails the retained callback test. No production source was mutated. |
| Back Requests → MySpace → exit | PASS | `ProviderViewModel.kt:110`–126; Route BackHandler `ProviderScreens.kt:102`. Tests cover Review → Requests → Home → false, dialogs, registration steps and submission blocking. Requests root has no visible arrow (`ProviderScreens.kt:320`). Predictive-back animation/device dispatch untested. |
| Chat/My host-owned; visible unavailable fallback | PASS, static/state | No destination implementation added. Gate at `ProviderViewModel.kt:160` and `openChat` at `:167` invoke a provided host or publish `hostUnavailable` at `:154`. SnackbarHost/effect at `ProviderScreens.kt:103`–116 display that state. Host/fallback state paths are tested; actual snackbar rendering is not. HST-04's Chat action remains usable on Review; no claim of a submission guard on that separate action. |
| No double nav-bar inset | PASS, static contract; runtime open | `ProviderScreens.kt:109` consumes navigation-bar insets only for content above an actually supplied/visible slot; slot contract at `:77` requires renderer-owned nav insets. Descendant spacers at `:254`, `:350` and snackbar padding `:116` see remaining insets. Without a bar, padding remains; Review CTA `:430` and Register IME/navigation union `:471` retain their own handling. No real NavigationBar/gesture/three-button/landscape measurement was run. |
| Prior review-fixes M1/M2 intact | PASS | Attachment busy blocks only attachment/final steps (`ProviderViewModel.kt:340`, `ProviderScreens.kt:551`), not steps 0–2. Resume rechecks only NeedsCheck (`ProviderViewModel.kt:285`–300, Route `ProviderScreens.kt:100`); final submit still re-reads attachments. Both dedicated AttachmentState tests pass. These M1/M2 identifiers belong to `review-fixes.md`, not navigation M1. |
| Prior review-fixes L1–L3 intact | PASS, static plus existing unit regressions | `AndroidProviderAttachments.kt:61`–63, `:95`–97 retain cancellation checks in IOException catches; bounded buffered `skip` at `:134`–143 remains. Attachment row status is plain visible text without the removed duplicate stateDescription (`ProviderAttachmentUi.kt:140`–155). Android resolver/decoder and TalkBack behavior not executed. |
| Prior review-fixes N1–N4 intact | PASS | Custom reader KDoc `ProviderScreens.kt:84`–85; malformed choices error `ProviderPresentation.kt:29`; loaded-only stale-code warning `ProviderChoiceUi.kt:95`; facilities after headline/equipment `ProviderScreens.kt:500`–507. |
| Photo limit/options UI intact | PASS | `MAX_PHOTOS = 10` in `ProviderAttachments.kt:15`; pre-read selection cap `ProviderViewModel.kt:231`–235; limit regression passes. File rows/thumbnails/dashed buttons remain in ProviderAttachmentUi. Label-only choice display and stale/clear behavior remain in ProviderPresentation/ChoiceUi; optional building-use/facilities fields and no region field remain. No live options fetch or upload ran. |
| No fake bar/endpoints/auth bypass; fixture data only | PASS | No bar renderer was invented or installed; preview still passes no slot. Diff changes only the scoped provider sources/tests. Repository default remains `FakeProviderRepository`, with explicit local submit copy (`ProviderScreens.kt:539`–550, `ProviderViewModel.kt:364`). No endpoint/DTO/auth/config/dependency change, network call, or server integration assertion was introduced. |
| Restore/error/a11y regressions | No blocker found; limitations open | Unknown/wrong-type KEY_ROOT falls back to Home; draft/step clamping and NeedsCheck metadata remain. Requests-owned registration restore was probed. Filter persistence across process death is not promised. Real process-kill/Bundle restoration, scroll preservation, large fonts, focus and accessibility announcements remain unverified. |

## Commands and results

All development commands ran with the provider worktree as cwd. References in other worktrees/repositories were only read/searched. Read-only inspection used `cat`, `nl -ba`, `sed`, `rg` and `rg --files` on the named sources/evidence. Orca discovery used `orca skills get orchestration`; inbox deliveries were checked/acknowledged at checkpoints.

### Git and concurrency checks

```sh
git status --short
git rev-parse --abbrev-ref HEAD
git rev-parse HEAD
git diff --stat
git diff --numstat
git diff --check
git diff -- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt
git diff -- feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt
git check-ignore .cache/nav-combined-2026-10-29/home
shasum -a 256 feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/{ProviderViewModel.kt,ProviderScreens.kt} feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/{ProviderViewModelTest.kt,ProviderNavigationTest.kt}
pgrep -af gradle-9.8.0
ps -p 8288,9216 -o pid=,etime=,command=
pgrep -af '[g]radle-9.8.0'
```

Tracked diff at start/end: **3 files, 166 insertions, 35 deletions**. Numstat: Screens 37/22; ViewModel 76/12; ViewModelTest 53/1. The untracked NavigationTest is additionally included in review/tests. `git diff --check` passed; scratch home is ignored.

Initially waited rather than starting Gradle because PIDs 8288/9216 were existing daemons. The coordinator explicitly instructed: these are idle daemons in other Gradle homes, ignore those two, do not kill them, wait only for a new active Gradle process. That delivery (`msg_7843b6dc635a`, acknowledged `delivery_85cdca24537e`) was processed before launching the recipe. Additional pgrep match 82672 was inspected and was this worker's Orca ask process containing the search string, not a Gradle build. No process was killed.

### Exact supplied offline recipe executed

```sh
G=$(ls -d ~/.gradle/wrapper/dists/gradle-9.8.0-bin/*/gradle-9.8.0/bin/gradle | head -1); mkdir -p .cache/nav-combined-2026-10-29/{home,tmp}; export GRADLE_USER_HOME=$PWD/.cache/nav-combined-2026-10-29/home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ANDROID_USER_HOME=$PWD/.cache/android JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=$PWD/.cache/nav-combined-2026-10-29/tmp"; [ -z "$JAVA_HOME" ] && export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; "$G" --offline --no-daemon --project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle -Pkotlin.compiler.execution.strategy=in-process :feature-provider:testDebugUnitTest --rerun :app:assembleDebug
```

**Exit 0, BUILD SUCCESSFUL in 43s. 130 actionable tasks: 11 executed, 119 up-to-date.** Provider main/test compilation and unit test execution ran; debug app assembled. This was not a clean rebuild. Gradle reported incubating read-only cache and deprecated-feature notices; those did not fail the run.

Exact XML inspection:

```sh
python3 -B - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
p=Path('.cache/pr-gradle/build/feature-provider/test-results/testDebugUnitTest')
totals=[0,0,0,0]
for f in sorted(p.glob('TEST-*.xml')):
 r=E.parse(f).getroot(); n=[int(r.get(k,'0')) for k in ('tests','failures','errors','skipped')]; totals=[a+b for a,b in zip(totals,n)]
 print(f.name,dict(zip(('tests','failures','errors','skipped'),n)),'timestamp='+r.get('timestamp',''))
print('TOTAL',totals)
PY
```

**62 tests, 0 failures, 0 errors, 0 skipped**, fresh timestamps `2026-10-29T03:12:48.296Z`–`03:12:48.423Z`.

| Suite | Tests |
| --- | ---: |
| NumberUnitTransformation | 2 |
| ProviderAttachmentState | 11 |
| ProviderAttachments | 7 |
| ProviderChoiceState | 3 |
| ProviderNavigation | 10 |
| ProviderPresentation | 7 |
| ProviderViewModel | 22 |

### Isolated mutation and interaction probes

Used cached Kotlin compiler 2.3.21 with the freshly generated Gradle test-worker classpath; compiled **copies** of ProviderViewModel, and ran existing JUnit classes with the copied classes first on the classpath. The helper fully records compiler/JVM argv construction; no installation/network/Gradle configuration change was needed.

```sh
python3 -B .cache/nav-combined-2026-10-29/check_gate.py
python3 -B .cache/nav-combined-2026-10-29/check_gate.py > .cache/nav-combined-2026-10-29/check-gate.log 2>&1
tail -16 .cache/nav-combined-2026-10-29/check-gate.log
for name in ProviderViewModel.kt ProviderScreens.kt; do cmp feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/$name .cache/nav-combined-2026-10-29/original/$name || exit 1; done
for name in ProviderViewModelTest.kt ProviderNavigationTest.kt; do cmp feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/$name .cache/nav-combined-2026-10-29/original/$name || exit 1; done
```

Results: baseline 10/10; no-gate mutant 1 expected failure of 10; no-submitting-condition mutant 10/10 (coverage survivor). Supplemental `InteractionProbe.kt` compiled/exited 0 and checked same-class opens, Requests-owned registration restore/back, draft reopen, already-selected-root shortcut behavior and all-same-id review filtering. These probes are separate from the **62 XML-counted Gradle tests**. Logs/copies remain under the ignored scratch directory. Initial exploratory compiler invocation lacked kotlin-reflect and failed before executing any test; added the compiler's already-cached POM-declared runtime dependencies to the scratch launcher, then both full launcher runs passed with the expected mutation outcome. One exploratory search named a nonexistent local `common` directory; explicit common/test preview paths were subsequently read successfully.

### Source-integrity proof

The following SHA-256 values were captured at the start, rechecked after Gradle and scratch compilation, and checked again at completion. All were unchanged; `cmp` against the cached originals exited 0 for all four files. No restoration was necessary because production files were never changed.

| Target | Start = end SHA-256 |
| --- | --- |
| ProviderViewModel.kt | `d44a2f8cfc8aa9a388f44ed3f34f8e732bd3675cf884fcfa7e909d91ad1d1498` |
| ProviderScreens.kt | `8e002b9c8e8474fca58c451fe7fd9e394c6e40bfef290821f19d348ef5a07e1c` |
| ProviderViewModelTest.kt | `616bcb97f9fe3addf81f9a6d33299430ed59316319064fbbada9a6683a29c3f7` |
| ProviderNavigationTest.kt | `a45d1dc9b117d5af72d10573341aa23d221deb3d47d63bebbda0630237f324df` |

## Not run / remaining decisions

- No code fix, clean rebuild, lint/release build, coverage collection, instrumentation, Robolectric or Compose UI test. No mutation of Route composition or the strengthened cancellation test was run.
- No ADB/emulator/device, screenshot comparison, real picker/cloud provider/permission-revocation/decoder test, system process kill, rotation, predictive-back animation, TalkBack/large-font/focus test or physical inset measurement.
- No network, live API/options/auth/upload/submit verification, latest Figma/Notion access or write, external message channel, other-worktree build/write, dependency install, Git add/stash/checkout/commit/fetch/push/merge or extra agent/session.
- Final common/host bottom-bar composition, renderer semantics/insets, Chat/My destinations and visual acceptance remain with their owners. HST-03 design, transition/feedback timing and real process/scroll restoration are not settled by this review.
- L1's Route-level gap and its submission-condition mutation survivor remain explicit follow-ups. The already-selected Requests-root helper edge is low severity and currently unreachable from its sole Home caller. No new endpoint or product policy was inferred from historical snapshot documents.

## Final git status

Verified after report creation: the same six pre-existing modified/untracked paths plus this one new report. Branch/HEAD and tracked diff statistics remain unchanged.

```text
 M feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt
 M feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt
 M feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt
?? docs/orchestration/reports/provider/navigation-combined-review.md
?? docs/orchestration/reports/provider/navigation-design-review.md
?? docs/orchestration/reports/provider/navigation-design.md
?? feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderNavigationTest.kt
```
