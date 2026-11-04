# Independent provider review — 2026-10-29

Reviewer/model: Codex, GPT-6.1-sol low (assigned reviewer role). Task `task_821ef335e759`, dispatch `ctx_824aaf17ad35`.

Static review of every supplied uncommitted source/test/resource change against HEAD `88d96dc`, including untracked ProviderTabBar, four vector drawables and ProviderNavigationTest. Read navigation-design, navigation-design-review, navigation-combined-review and review-fixes, required project references, and the read-only 2026-10-26 Figma/frontend snapshots. No latest Figma or network evidence is claimed.

## Findings

### sol-1 — Medium: step reset overwrites restored scroll on rotation

Location: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:477` (the `LaunchedEffect(step)` immediately after `rememberScrollState`).

Failure scenario: scroll down a registration step, then rotate/recreate the Activity without changing the step. `rememberScrollState()` restores its saved offset, but the newly composed `LaunchedEffect(step)` always starts and calls `scrollTo(0)`. The user is moved to the top of the same form; this also affects restored registration after process recreation. A stable effect key prevents reruns during ordinary recomposition, but does not prevent the initial effect in a new composition. The locally cached Foundation 1.12.1 `Scroll.kt` confirms that `rememberScrollState` uses `rememberSaveable` with `ScrollState.Saver`.

Minimal fix: reset only when the step actually changes, preserving the previous step through `rememberSaveable`, or key the scroll-state ownership to the step so a newly entered step begins at zero while the current step retains its restored position. Preserve the intended fresh-step reset.

Unit coverage: plain ViewModel unit tests cannot cover this Compose behavior. A Compose state-restoration test can scroll the form, restore the same step and assert the offset remains, then change steps and assert zero. Existing `ProviderViewModelTest.validationErrorStaysWithItsStepWhenNavigating` and all Navigation tests remain green with this bug because they never compose or restore RegisterScreen. Device rotation remains unverified in this review.

### sol-2 — Low: default bar duplicates the assigned common renderer and icons

Location: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderTabBar.kt:31` and `ProviderScreens.kt:96`; resource mapping at `ProviderTabBar.kt:18`.

Concrete integration scenario: common's existing uncommitted `core-ui/src/main/java/com/dasisiheung/android/core/ui/ProviderBottomNavigation.kt` is integrated, but all existing hosts that omit `bottomBar` continue rendering this separate provider implementation. Common component fixes then do not reach those hosts. The two implementations repeat the same M3 bar, colors, typography, divider, four labels and vector assets. This is an evidenced ownership/maintenance issue, not a current navigation crash. It conflicts with frontend-definition snapshot lines 566–567 (one common component) and the original assignment recorded in navigation-design's final open-points section.

Minimal fix: compose the common renderer through the existing slot at integration and remove the provider renderer/copied resources; until common is available, retain the slot-only default or explicitly resolve the documented ownership exception with the coordinator. Do not edit common from this worktree.

Unit coverage: no useful plain unit test for duplicate ownership. An integration/Compose test can verify the host actually supplies the common renderer; source review should ensure only the common assets/renderer remain. Runtime tests passing cannot resolve this assignment conflict.

## No change needed

- `onBottomTab` reads live ViewModel state before provider or host dispatch; retained callbacks cannot switch away from registration/review/dialogs. The Route calls that gate rather than capturing a stale state guard.
- MySpace/Requests root selection replaces the stack; repeated selection is a no-op. Back unwinds confirmation, registration steps and nested screens, then Requests → MySpace → exit.
- Root persistence accepts only the Requests name and otherwise falls back to Home. The isolated-handle tests improve restore evidence; they do not establish Android Bundle/process-death integration.
- `showPendingRequests` now handles an already selected Requests root and does not mutate the remembered filter when refused off-root.
- Per-dataset revisions preserve mutation results without discarding the untouched loaded dataset. There is no suspension between revision increment and publication. Submit cancellation is rethrown and the strengthened test observes cancellation.
- `open` deduplicates consecutive screen classes and blocks while submitting. The broader class comparison is compatible with current reachable UI actions; no concrete current destination-switch regression was found.
- `replaceTop` clears old step errors while final validation writes the destination step and its error together. The error uses a polite live region.
- Static bar semantics use M3 selected items with visible labels and decorative icons; request filters use selectable selected state. Vector drawables have 24dp intrinsic dimensions and no additional spoken labels.
- Static inset ownership is coherent: content consumes navigationBars only while a bar exists, M3 bar applies its own insets, and no-bar lists retain bottom inset spacers. Review CTA and registration IME/navigation union remain intact. Actual gesture/three-button/landscape measurements and TalkBack are not verified.
- Opaque bg, line divider, pointTint indicator and selected Bold caption match the supplied snapshot tokens. No independent pixel/layout acceptance is claimed; HST-03 remains provisional.

## Verification and limits

No code was changed and Gradle was not run. The only created file is this report; no existing report, test, source, resource, build configuration or other worktree was modified. No Git mutation, installation, network, ADB/device/emulator, Figma/Notion write or extra agent/session was used.

Checks were read-only Git diff/status and source/reference inspection, including cached Compose source inspection. Prior reports' build/test results were read as historical evidence and were not reproduced. Remaining work: address sol-1, resolve sol-2 with the integration owner, and perform Compose restoration/slot/inset/accessibility verification in the separately authorized phase.


## Phase 2 fixes

Fixer/model: Codex, GPT-6.1-sol low (assigned role), task `task_9134c37b45b9`, dispatch `ctx_26a6a9d446c5`. Last in the authorized argon → opus → sol sequence. Re-read current implementation and both preceding Phase 2 appendices before deciding whether further changes were needed.

### Finding disposition

- **sol-1 — ALREADY FIXED by argon (argon-3).** Current location: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:477`, `val scroll = key(step) { rememberScrollState() }`. No additional source change needed. Changing the step removes the previous keyed composition, discarding its remembered ScrollState; both advancing and returning to an earlier step create a fresh state at zero. Recreating the Activity on the same step retains the same composite saveable key, so the active offset can restore without an effect immediately resetting it. Ordinary recomposition keeps the current state. The cached Foundation source confirms rememberScrollState uses rememberSaveable; cached runtime-saveable source confirms composite-key restoration and unregistering the provider on forgetting. This is source-level verification of both transition directions and restoration, not an executed Activity-rotation test.
- **Test name / mutation result for sol-1:** not applicable to plain JVM ViewModel tests; this behavior requires Compose composition/state-restoration infrastructure. No behavior was changed in this pass, no new test was added, and no mutation or backup/cmp operation was performed. Existing JVM tests cannot prove the scroll behavior. A future StateRestorationTester test should retain offset on same-step restoration and reset it on forward/backward step changes.
- **sol-2 — NOT FIXED, explicitly excluded by this dispatch.** ProviderTabBar, copied icons and DefaultProviderBottomBar remain unchanged pending the user/coordinator decision. No unrelated code or prior WIP was rewritten.

### Exact validation commands and results

Ran the supplied recipe exactly from the provider worktree:

```sh
G=$(ls -d ~/.gradle/wrapper/dists/gradle-9.8.0-bin/*/gradle-9.8.0/bin/gradle | head -1); mkdir -p .cache/codereview-2026-10-29/sol/{home,tmp}; export GRADLE_USER_HOME=$PWD/.cache/codereview-2026-10-29/sol/home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ANDROID_USER_HOME=$PWD/.cache/android JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=$PWD/.cache/codereview-2026-10-29/sol/tmp"; [ -z "$JAVA_HOME" ] && export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; "$G" --offline --no-daemon --project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle -Pkotlin.compiler.execution.strategy=in-process :feature-provider:testDebugUnitTest --rerun :app:assembleDebug
```

Result: exit 0, **BUILD SUCCESSFUL in 59s**, 130 actionable tasks: 1 executed, 129 up-to-date. Unit tests reran; debug assembly was up-to-date, not a clean rebuild. Gradle reported its existing shared read-only cache/deprecation notices. Other Gradle daemons were left alone.

XML inspection command:

```sh
python3 -B - <<'PYXML'
from pathlib import Path
import xml.etree.ElementTree as E
t=[0,0,0,0]
for p in sorted(Path('.cache/pr-gradle/build/feature-provider/test-results/testDebugUnitTest').glob('TEST-*.xml')):
 r=E.parse(p).getroot(); v=[int(r.get(k,'0')) for k in ('tests','failures','errors','skipped')]; t=[a+b for a,b in zip(t,v)]; print(p.name,v,r.get('timestamp'))
print('TOTAL',t)
PYXML
```

Fresh XML timestamps: `2026-10-29T05:36:13.581Z` through `.702Z`. Suite counts: NumberUnitTransformation 2, ProviderAttachmentState 11, ProviderAttachments 7, ProviderChoiceState 3, ProviderNavigation 11, ProviderPresentation 7, ProviderViewModel 23. **Total 64 tests, 0 failures, 0 errors, 0 skipped.**

`git diff --check` exited 0. `git branch --show-current` returned `dldnwls07/provider`; `git rev-parse --short HEAD` returned `88d96dc`. `git diff --stat` (existing tracked WIP, unchanged by this pass):

```text
 .../android/feature/provider/ProviderScreens.kt    | 101 ++++++++++++--------
 .../android/feature/provider/ProviderViewModel.kt  | 102 ++++++++++++++++++---
 .../feature/provider/ProviderViewModelTest.kt      |  68 +++++++++++++-
 3 files changed, 222 insertions(+), 49 deletions(-)
```

Untracked NavigationTest, ProviderTabBar, four drawable resources and review reports are excluded from that stat. This pass only appended to this report, plus authorized ignored Gradle caches/build outputs; no source/test/resource/build-configuration changes.

### Not run

Compose UI/StateRestorationTester, actual Activity rotation/process recreation, Robolectric/instrumentation, ADB/emulator/device, screenshots, TalkBack, lint, release/clean builds, network/API checks, Figma/Notion operations, Git mutations, extra agents or sessions. No mutation test was applicable because no new behavior was changed and the already-fixed finding is Compose-only. The Phase 1 statement that Gradle was not run describes Phase 1; the successful Phase 2 run above supersedes it for this pass.
