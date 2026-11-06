# Provider bottom navigation — independent review (Sol)

Date: 2026-10-29. Reviewer: dispatched Codex, task `task_7c1e85a6ea96`, dispatch `ctx_01f50270656e`.

## Scope and verdict

**CHANGES REQUIRED** — correct the extra divider height to meet the explicit 64dp component requirement. No blocker or major correctness defect was found; the required correction is a minor visual defect. A separate snapshot-spacing nit is recorded below.

Reviewed the uncommitted common worktree on `dldnwls07/common`: `ProviderBottomNavigation.kt`, four vector drawables, `ProviderNavItemTest.kt`, the one-line Gradle change, and the complete implementer report. Ownership for this review is limited to this new report. No existing source/report was edited, no Git mutation was performed, and no device, emulator, new agent, or external-document write was used. The explicitly permitted Gradle command used the existing worktree-local cache/output configuration.

## Findings, ranked by severity

### 1. MINOR — the complete component is 65dp rather than 64dp

- **Location:** `core-ui/src/main/java/com/dasisiheung/android/core/ui/ProviderBottomNavigation.kt:42–44`; associated overstatement in `docs/orchestration/development-2026-10-29/provider-navigation-common.md:43`.
- **Scenario:** at ordinary font scale, in an unconstrained `Scaffold.bottomBar`, the `Column` stacks the default 1dp `HorizontalDivider` above the 64dp `ShortNavigationBar`. The complete bottom bar therefore consumes **65dp plus the bottom system inset**, whereas snapshot node `839:9984` has a 64px container with its top border inside that container. Scaffold includes the extra dp in body padding. This is a static layout deduction, not a device measurement.
- **Evidence:** published Material3 1.4.0 `ShortNavigationBar.kt:124–129` applies `defaultMinSize(minHeight = NavigationBarTokens.ContainerHeight)`; `NavigationBarTokens.kt:26` is 64dp. `Divider.kt:49–54` lays out its default thickness as actual height; its default is 1dp. The two are siblings in this implementation.
- **Suggested fix:** draw/overlay the top line inside the bar's bounds so it does not add layout height, while retaining the bar's existing inset consumption and accessibility sizing. Do not force the whole component including system padding to 64dp. Update the report to describe the final geometry accurately. This correction is required by the supplied height acceptance criterion despite its minor visual severity.

### 2. NIT — ShortNavigationBar does not reproduce the snapshot's vertical spacing exactly

- **Location:** `core-ui/src/main/java/com/dasisiheung/android/core/ui/ProviderBottomNavigation.kt:44–55`; design correspondence in `docs/orchestration/development-2026-10-29/provider-navigation-common.md:39–48`.
- **Scenario:** comparing the default 360px snapshot with the default-density/normal-font layout, Figma uses a **2px** gap after the selected indicator, and a 2px gap after each unselected 24px icon. Material3 1.4.0 uses a **4dp** indicator-to-label gap and reserves the 32dp indicator region for unselected items too. Consequently the label/icon positions differ even though the 56×32 indicator, label style, and bar token are correct. The requested principal sizes map; a claim of complete pixel equivalence would not hold.
- **Evidence:** snapshot `figma-provider-context.txt:177–210` specifies `gap-[2px]`, with a 32px selected indicator and 24px unselected icons. Published `ShortNavigationBar.kt:535` sets the gap to 4dp; `NavigationItem.kt:907–925` places labels using the indicator region regardless of selection.
- **Suggested fix:** document this M3 spacing deviation and obtain design acceptance during integration, or use a narrowly scoped layout adjustment if exact snapshot fidelity is required. This is not a blocker under the explicitly listed typography/indicator requirements. Runtime screenshot comparison remains unperformed.

## Requirement verification

| Requirement | Independent result |
| --- | --- |
| Provider-only enum and order | PASS: `MySpace`, `Requests`, `Chat`, `My`; labels 내 공간 / 받은 신청 / 채팅 / 마이. No creator/user tabs. |
| Reusable core-ui API and state ownership | PASS: selected value is supplied and events are delegated; no route, ViewModel, repository, or remembered business state. No feature-provider dependency in `core-ui/build.gradle.kts`. Existing dependencies also include Compose UI/tooling; the report's dependency phrase is shorthand, not a literal complete dependency inventory. |
| Trailing `disabled` parameter | ACCEPTABLE: optional UI availability input implements the requested disabled behavior and preserves ordinary source calls with the original three arguments. This is a new, uncommitted API, so no preexisting binary compatibility is established or required here. It changes the literal signature, but introduces no navigation business state. |
| Opaque background and top divider | PASS for colors: `Ds.colors.bg` is opaque in both current themes, and `Ds.colors.line` supplies the divider. Geometry exception is finding 1. |
| Height and equal distribution | EqualWeight is the 1.4.0 default; four items are 90dp each at 360dp usable width. The inner bar's normal minimum is 64dp; the outer component is 65dp before system padding. Larger text may legitimately increase the library's minimum intrinsic height. |
| Selected indicator | PASS statically: 24dp vectors plus M3 horizontal padding 16dp per side and vertical padding 4dp per side produce 56×32dp at rest. Color is `Ds.colors.pointTint`; shape is the library's full pill. |
| Labels and icon colors | PASS: `DsType.captionMedium` is 12sp/16sp Medium (`Theme.kt:64`), copied to Bold when selected; explicit item colors supply text/textSub and are inherited by label/icon content. |
| Selection/disabled accessibility | PASS by source inspection: M3 `NavigationItem.kt:260–273` delegates to `selectable(selected, enabled, role = Role.Tab)` and default minimum interactive size. Disabled is passed as `item !in disabled`; null icon descriptions avoid duplicate names. This is not a TalkBack/UI-test pass. |
| Touch targets | At the specified 360dp layout, selectable items are 90×64dp, exceeding 48dp. M3 also applies its interactive-size default. Unusually constrained hosts and actual accessibility bounds were not measured. |
| Insets once in Scaffold.bottomBar | PASS statically: M3 defaults use system-bar horizontal/bottom insets, apply and consume them via `windowInsetsPadding` inside its opaque Surface. This wrapper adds no second inset modifier. `Scaffold.kt:263–267` uses the measured bottom-bar height for content padding when the slot is nonempty rather than adding bottom system padding again. The documented host must use innerPadding and avoid its own repeated navigation-bar padding. |
| M3 1.4.0 API status | PASS: the local dependency cache contains Material3 Android 1.4.0, and the official published 1.4.0 sources declare `ShortNavigationBar`, `ShortNavigationBarItem`, and their used defaults without experimental API annotations. The permitted build succeeds without opt-in. Choosing ShortNavigationBar is appropriate for the 64dp/56×32 token targets; findings 1–2 qualify full visual equivalence. |

Primary library evidence: [published Material3 Android 1.4.0 source archive](https://dl.google.com/dl/android/maven2/androidx/compose/material3/material3-android/1.4.0/material3-android-1.4.0-sources.jar), inspected in memory without installing dependencies or saving source files. Also consulted the [official Material3 release notes](https://developer.android.com/jetpack/androidx/releases/compose-material3). Library internals were checked at the actual 1.4.0 release, not inferred from current main-branch code.

## Design snapshot and vector verification

Read the supplied test-worktree snapshots only: `docs/orchestration/development-2026-10-26/figma-provider-context.txt` (especially lines 7–10 and 176–215) and `frontend-definition.txt` (27–31, 192–196, 481–482, 566–567). The supplied task authorizes provider-only implementation; the older snapshot's shared creator/provider ownership wording does not expand this review's scope.

Fetched the four SVG URLs already referenced by that snapshot with read-only `curl -fsSL --max-time 20`. A Python standard-library XML/token comparison against each local vector returned **True for all four path sequences**, preserving every command and numeric value. All SVGs and vectors are 24×24 with 2-unit rounded strokes, rounded joins, and transparent fill; runtime tint intentionally replaces the source stroke colors.

| Vector / local path location | Snapshot icon node | Referenced asset ID | Path comparison |
| --- | --- | --- | --- |
| `core-ui/src/main/res/drawable/ds_nav_my_space.xml:3` | 839:9986 | 476dfd2e-9acb-4cad-a42c-aedd3c963b4a | exact token match |
| `core-ui/src/main/res/drawable/ds_nav_requests.xml:3` | 839:9991 | 24634f4f-eea8-4398-bcaf-ce8cbcabc674 | exact token match |
| `core-ui/src/main/res/drawable/ds_nav_chat.xml:3` | 839:9995 | 69205ce4-a340-463a-a80a-8bf7e2b49d85 | exact token match |
| `core-ui/src/main/res/drawable/ds_nav_my.xml:3` | 839:9999 | 662cf696-32c7-4686-837f-cfcf3aa58f27 | exact token match |

The first Python urllib fetch returned an empty response and could not be parsed; retrying with curl succeeded for all assets. These are snapshot asset checks, **not a latest-Figma review**.

## Implementer-report accuracy audit

| Report lines / claim group | Evidence and qualification |
| --- | --- |
| 3–15, 85–87: file lease, actor, prior authorization and preservation history | Current target set is consistent with the stated lease; Gradle diff is exactly one JUnit dependency line. Historical actor identity, starting git status, who wrote each existing file, and absence of earlier external writes/commits cannot be independently proved by this snapshot. They are implementer attestations, not independently verified history. No contrary evidence was found. This reviewer preserved existing files. |
| 17–35: public API, three-argument calls, selected-tab callback, statelessness and dependency direction | Supported by current code, with the trailing-parameter and dependency-inventory qualifications above. Each enabled item invokes onSelected, including an already selected item. |
| 37–50: design and icon source | Colors, labels, indicator dimensions, API status and SVG conversion are supported. Overall 64dp height needs correction (finding 1); exact vertical snapshot fidelity is qualified by finding 2. Current paths are independently verified, but the original curl invocation itself is historical testimony. The report correctly disclaims latest-Figma verification. |
| 52–56: semantics, disabled tint, touch dimensions and insets | Supported statically at the documented ordinary layout, not measured at runtime. The report expressly makes that distinction at line 77. Disabled colors use textSub with alpha 0.38. |
| 58–60: provider integration guidance | Read-only provider search finds no shared ProviderBottomNavigation/ProviderNavItem implementation and finds a bottomBar integration slot in `ProviderScreens.kt`. The paragraph is integration advice; the precise host adaptation remains provider-owned. No server endpoint or auth bypass exists in the reviewed core-ui change. Fixture behavior elsewhere was not independently executed. |
| 62–73: build, tests, lint, whitespace, compilation and API stability | Existing `.cache/provider-nav-verification-2026-10-29.log` ends BUILD SUCCESSFUL in 12s, 151 tasks/26 executed; JUnit XML has 2 tests, 0 failures/errors; lint text says No issues found. `git diff --check` passes independently. The original log and my rerun have core-ui compile UP-TO-DATE, so neither is a fresh compile invocation; nevertheless the existing ProviderBottomNavigationKt.class mtime 11:35:05 is later than source 11:33:07 and confirms a compiled artifact exists. No core-ui compiler warning is visible in the cited log, but a general Gradle deprecation warning is present. API stability is independently supported by published source; I did not reproduce the claimed historical bytecode inspection or deletion of its temporary files. |
| 75–79: unrun UI/TalkBack/screenshots/provider wiring | Accurately scoped as unrun. `app/src/main` contains no use of the shared component. Passing assembleDebug is not evidence of a rendered tab bar or working provider flow. |
| 81–83: MainActivity change | Current diff does contain the described DasiTheme/opaque Ds.colors.bg Box; its mtime is 11:34:16 and predates the 11:36:03 verification log. Current app build succeeds with this WIP present. The starting-status and other-writer attribution are not independently verifiable. MainActivity was read only and not edited in this review. |
| 89: SHA-256 | Exact match: `2adf5e552a68b207f15b7aa764de461663ff4c8468e3dbe5b391cd751939bc8e`. |

## Checks actually run

1. **Exact permitted Gradle command**, from the common worktree:

   ```sh
   GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" -Djava.io.tmpdir="$PWD/.cache/tmp" :core-ui:testDebugUnitTest :core-ui:lintDebug :app:assembleDebug
   ```

   Result: exit 0, **BUILD SUCCESSFUL in 5s**, 151 actionable tasks: 1 executed, 150 up-to-date. `testDebugUnitTest`, compilation, lint analysis/report generation, and assemble reused existing results; `lintDebug` executed. This is a successful incremental verification, not a clean build or freshly executed test suite. Existing test XML independently inspected: 2 tests, 0 failures, 0 errors, 0 skipped. Existing lint output: No issues found. Gradle emitted a deprecation warning about Gradle 10 compatibility.

2. **Read-only Git checks:** `git status --short`, `git branch --show-current`, `git diff -- core-ui/build.gradle.kts app/src/main/java/com/dasisiheung/android/MainActivity.kt`, `git diff --check`. Result: expected common branch and uncommitted targets/MainActivity WIP; whitespace check exit 0. Git diff --check does not inspect the contents of untracked files; the new source/XML/test/report were reviewed directly.
3. **Hash and timestamps:** `shasum -a 256 core-ui/src/main/java/com/dasisiheung/android/core/ui/ProviderBottomNavigation.kt` and `stat -f '%Sm %N' -t '%Y-%m-%d %H:%M:%S'` on the source, actual Kotlin class output, MainActivity, and original log. Result: hash and times recorded above. An initial stat used the Java output directory and failed to find the Kotlin class; corrected to `.cache/build/core-ui/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes/.../ProviderBottomNavigationKt.class`.
4. **Read-only source/evidence inspection:** `nl -ba`, `cat`, `sed -n`, `rg`, and `rg --files` over the assigned files, theme/catalog/build configuration, supplied snapshots, permitted provider source, original build/test/lint outputs and project guidance. Result: requirement/audit tables above.
5. **Published source inspection:** `python3 -B` with urllib + in-memory zipfile opened the official versioned source archive; inspected ShortNavigationBar, NavigationItem, navigation tokens, Divider and Scaffold. Result: stable declarations, dimensions, selectable behavior, placement and inset logic recorded above. No source archive was written to disk.
6. **SVG comparison:** `python3 -B` used subprocess curl for each snapshot asset, ElementTree for SVG/vector parsing, and regex token comparison of path commands/numbers. Result: four exact matches; no asset files were saved.

## Checks not run / remaining work

- No Compose UI tests, fresh forced unit-test execution, clean build, release build, instrumented tests, screenshots, large-font rendering, dark-mode rendering, TalkBack, actual touch-bound measurement, emulator/device manipulation, or latest Figma/Notion lookup.
- No provider host integration/build in the other worktree, navigation flow test, live API test, or fixture/server behavior execution. Other worktrees and reference repositories were read only.
- Implementer should correct finding 1 and its report wording; design/integration reviewers should decide the spacing nit and gather runtime evidence. Existing tests validate only enum labels/order and distinct resource IDs; they do not establish semantics, insets, dimensions, vector correctness, or screen integration.
- Only this review report is the new authored file. Build-generated artifacts remain under the expressly authorized common `.cache` paths. Existing MainActivity and all target implementation files were preserved.
