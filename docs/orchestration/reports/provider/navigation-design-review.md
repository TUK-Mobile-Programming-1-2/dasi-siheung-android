# Independent provider navigation review — 2026-10-29

**Verdict: CHANGES_REQUIRED.** The two provider-owned root transitions and existing regression tests pass, but the host-owned bottom-tab dispatch bypasses the navigation safety guard (M1). This is a shell/API review, not acceptance of a visible bottom navigation component.

## Scope and ownership

- Reviewer: dispatched Codex verifier, not the implementation author. Task `task_d09d426cd9c5`, dispatch `ctx_7b137d75c570`.
- Worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`, branch `dldnwls07/provider`, HEAD `88d96dc`.
- Inspected the two modified Kotlin files, new `ProviderNavigationTest.kt`, author report `navigation-design.md`, prior `review-fixes.md`, related provider attachment/choice/data code and tests, and existing preview call sites.
- Sole reviewer write: this new report. No source/test/build/existing-document edits, Git mutations, extra agents or sessions.
- Evidence is the read-only 2026-10-26 test-worktree `figma-provider-context.txt` and `frontend-definition.txt`, not latest Figma. The snapshot identifies HST-00 `802:13076`, bottom-nav `839:9984`, four provider tabs, M3 NavigationBar, and hiding tabs over bottom-CTA/sub-screen flows. HST-03 remains provisional.

## Findings, by severity

### M1 — Medium / required: host-owned tab dispatch bypasses the current-state guard

**Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:118` (callback invocation at line 119); compare `ProviderViewModel.kt:130`–135.

**Failure scenario:** A supplied renderer retains the `onSelect` it received while Home/Requests was visible, or defers its invocation. Registration/review then opens, possibly with attachment work or a confirmation dialog. Invoking that retained callback with My/Chat still calls the host's `onTabSelected` immediately, although the provider is no longer on a root. The same bypass applies while `submitting`. Hiding the bar removes its composition but does not revoke a callback already handed to a host; the slot contract does not prohibit deferred callbacks. A host that navigates away or replaces the provider destination can therefore interrupt the protected flow. Provider-owned MySpace/Requests selections correctly re-read current state in `selectTab` and are ignored in this situation.

**Evidence:** the callback at line 119 checks only the requested enum and whether a host callback exists. It never checks the current ViewModel screen or submitting state. This is a deterministic control-flow finding from source inspection; it was not reproduced in a Compose runtime/device session.

**Suggested fix:** gate every bottom-tab dispatch, including host-owned tabs, against the current ViewModel state at invocation time (`showsTabBar && !submitting`) before invoking the host. Prefer one shared dispatch gate so the provider and host branches have the same protection. Add a test that captures the real slot callback, enters registration/review/confirmation and submitting states, invokes Chat/My through the captured callback, and asserts zero host invocations and unchanged draft/attachment/choice/dialog state. Checking a previously captured Compose `state` alone would still allow a stale callback through.

### L1 — Low / test gap: the new suite does not exercise the Route contract

**Location:** `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderNavigationTest.kt:55`, `:72`, `:92`; route wiring `ProviderScreens.kt:104`–119.

**Failure scenario:** all seven new tests can remain green if the slot invocation, its visibility gate, `onOpenChat` fallback, or inset-consumption branch is deleted or wired incorrectly. The unavailable-chat test calls `vm.hostUnavailable(Chat)` directly rather than exercising the review Chat action. The off-root test checks a name and one building-use code, but no pending attachment job, facilities/photos, reject dialog, or in-flight submit. There is no test of a non-null host callback.

**Suggested fix:** add focused Route/Compose contract tests with a recording slot and recording host callbacks, and a suspended repository/attachment reader for the guarded states. The state-only tests remain useful; retain them.

**Restore limitation:** the recreation test constructs additional live ViewModels with the same `SavedStateHandle` while the original collector remains active. It proves the simple root-read/write path but is not a SavedStateRegistry/Bundle process-death test. Use an isolated saved-state snapshot/new owner for stronger evidence, cover unknown/wrongly typed `provider_root_tab`, and cover Requests-owned sub-flow restoration. Filter persistence across process death is not claimed by the implementation and was not required here.

## Requirement results

PASS below means source/unit/build evidence for the scoped shell; it does not imply device/UI execution.

| # | Result | Evidence and limits |
| --- | --- | --- |
| 1 | PASS | `ProviderScreens.kt:75`–93 defines the composable `(active, onSelect)` typealias and appends nullable `bottomBar = null`. Existing named/positional arguments retain their order; existing lambda callbacks still type-check with nullable callback types. The unchanged local preview call compiled in `assembleDebug`; common/test preview sources were read-only and use the same `ProviderRoute(onExit = …)` form. `active` derives from ViewModel state, not a separate renderer selection. Binary compatibility is not claimed. |
| 2 | PASS (static/state tests) | `ProviderUiState.showsTabBar` at `ProviderViewModel.kt:40` and `ProviderScreens.kt:104` show the slot only for singleton roots in reachable stacks. `open` appends registration/review; confirmations remain part of Review. Tests cover registration and approve-dialog off-root state. No Compose invocation-count test was run. |
| 3 | **FAIL at host dispatch boundary** | Provider-owned `selectTab` replaces the stack, ignores repeat/off-root/submitting taps, and changes neither draft nor attachment/choice state (`ProviderViewModel.kt:130`–135). The seven new tests cover repeated roots and simple off-root state. Non-null host callbacks bypass that guard: M1. Existing attachment and submission tests pass, but none exercises host-tab dispatch during that work. |
| 4 | PASS (static/state tests) | `ProviderViewModel.kt:102`–117 dismisses confirmation, decrements registration steps, pops sub-screens, then Requests root → Home → false/exit. `ProviderScreens.kt:100` connects Android back; `:188`–195, `:322`, `:365`, `:475` connect visible back. Requests root intentionally has no visible arrow; nested Requests retains one. Navigation test covers Review → Requests → Home → exit, and existing tests exercise dialog/submission guards. Predictive back was not tested. |
| 5 | PASS (static, subject to M1) | No Chat/My feature screens were added. Null host callback falls through to `selectTab`/`hostUnavailable` (`ProviderScreens.kt:119`, `ProviderViewModel.kt:132`, `:139`), which publishes Korean unavailable text without changing the stack. Review Chat uses the same explicit fallback at `ProviderScreens.kt:111`–112. `SnackbarHost`/effect render the message. Unit test asserts state/message, not actual snackbar rendering. Non-null callbacks remain host-owned. |
| 6 | PASS (static contract only; runtime unverified) | `ProviderScreens.kt:107` consumes navigation-bar insets only for content above a supplied visible bar; the renderer contract at `:75` requires the bar to apply its own insets. Descendant list spacers (`:256`, `:352`) and snackbar padding (`:116`) then use remaining insets. With no bar, navigation insets are not consumed; registration uses IME/navigation union (`:473`) and review CTA retains navigation padding (`:432`). No real M3 bar, gesture/three-button navigation, landscape or overlap measurement was executed. |
| 7 | PASS (regression inspection + 48 existing tests) | M1/M2 from **the prior review-fixes report** remain at `ProviderViewModel.kt:308`, `:253`–257 and `ProviderScreens.kt:98`, `:544`, `:551`–552. L1/L2 remain at `AndroidProviderAttachments.kt:61`–63, `:95`–97, `:134`–143; L3 remains removed (attachment row status is plain visible text). N1 remains in Route KDoc (`:82`–83); N2 in `ProviderPresentation.kt:29`; N3 in `ProviderChoiceUi.kt:95`; N4 facilities still follow headline/equipment (`ProviderScreens.kt:503`–509). `MAX_PHOTOS = 10`, pre-read limit enforcement, file rows/dashed buttons, label-only choice presentation, and no region field remain. Android IO cancellation/skip and visual presentation were inspected, not device-tested. |
| 8 | PASS | Diff touches provider navigation only; no endpoint, DTO, auth or dependency changes. No stand-in bar was added and `app/.../ProviderPreviewActivity.kt:15` supplies no bar. Default repository remains explicit `FakeProviderRepository` (`ProviderViewModel.kt:44`, `ProviderData.kt:123`–156); registration CTA and summary retain local-mock/upload-not-performed copy (`ProviderScreens.kt:541`–551). No live server success is claimed. |

## Commands and observed results

All shell commands ran with this provider worktree as cwd. Read-only inspection used `cat`, `nl -ba … | sed -n …`, `rg`, and `rg --files` on the files named above and the required README/developer brief/shared-skills/integration guide/product-scope/pending-decisions/branching references. Orca discovery used `orca skills get orchestration`; inbox checks returned no follow-ups at the recorded checkpoints.

Exact Git/check commands actually executed:

```sh
git status --short
git branch --show-current
git rev-parse --short HEAD
git diff --stat
git diff -- feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt
git diff --numstat
git diff --check
git check-ignore .cache/nav-review-2026-10-29/home
```

Results: expected branch/HEAD; tracked diff 37 additions/21 deletions in Screens and 33 additions/3 deletions in ViewModel; `git diff --check` exit 0; scratch home is ignored. Initial status contained exactly the author's four paths. Final status is recorded below.

Exact supplied build/test recipe actually executed:

```sh
G=$(ls -d ~/.gradle/wrapper/dists/gradle-9.8.0-bin/*/gradle-9.8.0/bin/gradle | head -1); mkdir -p .cache/nav-review-2026-10-29/{home,tmp}; export GRADLE_USER_HOME=$PWD/.cache/nav-review-2026-10-29/home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ANDROID_USER_HOME=$PWD/.cache/android JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=$PWD/.cache/nav-review-2026-10-29/tmp"; [ -z "$JAVA_HOME" ] && export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; "$G" --offline --no-daemon --project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle -Pkotlin.compiler.execution.strategy=in-process :feature-provider:testDebugUnitTest --rerun :app:assembleDebug
```

**Result: exit 0, BUILD SUCCESSFUL in 47s; 130 actionable tasks, 1 executed, 129 up-to-date.** `testDebugUnitTest` reran; app assembly completed using up-to-date build products (not a clean rebuild). Gradle reported incubating shared read-only cache and deprecated features. Used the recipe's existing `.cache/pr-gradle` build/project paths and `.cache/android` Android home; new Gradle home/temp were under `.cache/nav-review-2026-10-29`.

Exact XML result inspection:

```sh
python3 -B - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
p=Path('.cache/pr-gradle/build/feature-provider/test-results/testDebugUnitTest')
totals=[0,0,0,0]
for f in sorted(p.glob('TEST-*.xml')):
    r=E.parse(f).getroot()
    n=[int(r.get(k,'0')) for k in ('tests','failures','errors','skipped')]
    totals=[a+b for a,b in zip(totals,n)]
    print(f.name,dict(zip(('tests','failures','errors','skipped'),n)), 'timestamp='+r.get('timestamp',''))
print('TOTAL',totals)
PY
```

**Result: 55 tests, 0 failures, 0 errors, 0 skipped.** Fresh XML timestamps `2026-10-29T02:45:41Z`. Suites: NumberUnitTransformation 2; AttachmentState 11; Attachments 7; ChoiceState 3; Navigation 7; Presentation 7; ViewModel 18. The author's claimed 55-test count is independently confirmed; its mutation check was not repeated.

One exploratory read used nonexistent `ProviderRepository.kt` and returned exit 1; repository definitions were subsequently located and inspected in `ProviderData.kt`. This did not affect build/test execution.

## Not run and remaining work

- No source fixes, mutation check, clean rebuild, lint, release build, instrumentation/Robolectric/Compose UI tests, coverage collection or additional test harness.
- No emulator/device/ADB, screenshots, TalkBack, large-font, real picker/cloud/revocation/decode checks, system process-kill/rotation, predictive-back, or physical inset measurements.
- No network, live APIs, latest Figma/Notion access, backend/web/infra/docs execution, installation, Git add/commit/stash/checkout/fetch/push or other-worktree writes.
- Required: address M1 and cover the actual callback boundary. Final host/common renderer composition, visual/inset/accessibility acceptance, and Chat/My destination implementation remain with their owners. HST-03 visual design and transition timing are not resolved by this review.

## Final worktree status

Expected and verified with `git status --short` after writing this report: only the author's four paths plus this review file.

```text
 M feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt
 M feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt
?? docs/orchestration/reports/provider/navigation-design-review.md
?? docs/orchestration/reports/provider/navigation-design.md
?? feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderNavigationTest.kt
```
