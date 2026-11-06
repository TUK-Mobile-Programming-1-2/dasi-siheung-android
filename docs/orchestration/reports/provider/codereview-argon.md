# Independent Provider Code Review (Argon) — 2026-10-29

- **Reviewer / Model:** Gemini 4 Argon (Antigravity), independent read-only review (`task_a7039375fd74`, `ctx_a4467b5ad60e`).
- **Target:** `/Users/woojin/orca/workspaces/dasi-siheung-android/provider` (branch `dldnwls07/provider`, HEAD `88d96dc`).
- **Phase 1 Statement:** **No source or test code was changed, and Gradle was not run during this phase.** This is a static review only; the only file created or modified is this report (`docs/orchestration/reports/provider/codereview-argon.md`).

---

## Findings (Ranked by Severity)

### `argon-1` [Medium] — `selectRequestTab` lacks current-screen and `submitting` guards, allowing off-screen or queued filter taps to overwrite the top of `stack`

- **Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:129-132` (and `replaceTop` at `:394-395`).
- **Concrete failure scenario:** Every other screen-specific or state-mutating action in `ProviderViewModel` (`open`, `back`, `showPendingRequests`, `selectTab`, `onBottomTab`, `ask`, `cancelConfirm`, `goToStep`, `nextStep`, `saveDraftAndExit`, `editDraft`) checks `_state.value.submitting` and/or verifies the active top screen type. `selectRequestTab(tab: RequestStatus)` checks neither: it unconditionally writes `requestsFilter = tab` and calls `replaceTop(ProviderScreen.Requests(tab))`.
  - If a user on `RequestsScreen` rapidly taps a pending request row (`vm.open(ProviderScreen.Review(r.id))`, making `stack = [Requests(Pending), Review(r.id)]`) and a filter chip (`vm.selectRequestTab(RequestStatus.Confirmed)`) in the same frame before recomposition, `replaceTop` overwrites `Review(r.id)` with `Requests(Confirmed)`, leaving `stack = [Requests(Pending), Requests(Confirmed)]` (`stack.size == 2`). In that state, `showsTabBar` becomes `false` (hiding the bottom tab bar on `RequestsScreen`), `onBottomTab` / `selectTab` refuse all tab switches (`!showsTabBar`), and `RequestsScreen` renders a top-bar back button (`isRoot == false`) that pops back to another `RequestsScreen`.
  - If `selectRequestTab` is invoked while on `Home`, `Register`, or `Review` (including while `submitting = true`), it replaces the active registration or review screen in place with `ProviderScreen.Requests(tab)` without cancelling in-flight attachment work.
- **Suggested minimal fix:** Guard `selectRequestTab` against `submitting` and non-`Requests` top screens before mutating `requestsFilter` or `stack`:
  ```kotlin
  fun selectRequestTab(tab: RequestStatus) {
      val s = _state.value
      if (s.submitting || s.screen !is ProviderScreen.Requests) return
      requestsFilter = tab
      replaceTop(ProviderScreen.Requests(tab))
  }
  ```
- **Can a unit test cover it?** **Yes.** A JVM unit test in `ProviderNavigationTest` or `ProviderViewModelTest` can invoke `selectRequestTab(RequestStatus.Confirmed)` while on `Home`, `Register(0)`, `Review("r1")`, and while `submitting = true`, asserting that `stack` and the remembered `requestsFilter` remain unchanged.

---

### `argon-2` [Medium] — `openChat` and `ReviewScreen`'s "채팅" button bypass `submitting` and active-screen guards

- **Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:173`; `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:115, 366`.
- **Concrete failure scenario:** While `onBottomTab` (`ProviderViewModel.kt:166-170`) checks `if (s.submitting || !s.showsTabBar) return` before invoking the host callback, `openChat(requestId, host)` at `:173` has no state check (`host?.invoke(requestId) ?: hostUnavailable(ProviderTab.Chat)`), and the `"채팅"` button in `ReviewScreen`'s `TopBar` (`ProviderScreens.kt:366`) uses `.clickable(role = Role.Button) { onOpenChat(r.id) }` without `enabled = !state.submitting`.
  - When a user confirms Approve or Reject on `ReviewScreen` and `repo.approve`/`repo.reject` is in flight (`submitting == true`, system back and bottom CTA buttons are disabled), the `"채팅"` button in the top bar remains active. Tapping it (or a queued tap alongside `"뒤로 가기"` or while a `ReviewConfirm` dialog is open) immediately invokes `onOpenChat(r.id)` on the host, allowing the host to navigate away while the approval/rejection mutation is still in flight.
- **Suggested minimal fix:**
  1. In `ProviderViewModel.kt:173`, require an active unconfirmed `Review` for `requestId` and `!s.submitting`:
     ```kotlin
     fun openChat(requestId: String, host: ((String) -> Unit)?) {
         val s = _state.value
         val review = s.screen as? ProviderScreen.Review ?: return
         if (s.submitting || review.confirm != null || review.requestId != requestId) return
         host?.invoke(requestId) ?: hostUnavailable(ProviderTab.Chat)
     }
     ```
  2. In `ProviderScreens.kt:366`, pass `enabled = !state.submitting` to `.clickable(...)`.
- **Can a unit test cover it?** **Yes.** A JVM unit test in `ProviderNavigationTest.reviewChatGoesToHostOrSaysUnavailable` can verify that `openChat` does not invoke `host` or set `toast` when a confirmation dialog is open (`confirm != null`), when `confirmApprove()` is in flight (`submitting == true`), or after popping back to `Requests`.

---

### `argon-3` [Medium] — `LaunchedEffect(step) { scroll.scrollTo(0) }` in `RegisterScreen` wipes out restored scroll position on every screen rotation

- **Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:476-477`.
- **Concrete failure scenario:** `RegisterScreen` creates a single `val scroll = rememberScrollState()` across all steps and adds `LaunchedEffect(step) { scroll.scrollTo(0) }` so advancing to the next step starts at the top. However:
  1. **Rotation / configuration change:** `rememberScrollState()` uses `rememberSaveable` to restore the user's scroll position after Activity recreation (e.g., rotating between portrait and landscape, which `RegisterScreen` explicitly supports via `val compact = LocalConfiguration.current.screenHeightDp < 480` on line 478). On recreation, `LaunchedEffect(step)` enters the new composition for the first time and immediately runs `scroll.scrollTo(0)`, discarding the restored scroll position and snapping the user back to the top of the form.
  2. **First-frame scroll jump on step change:** Because `LaunchedEffect(step)` runs *after* composition and layout, the newly entered step composes and lays out its first frame at the previous step's scroll offset before jumping to `0`.
- **Suggested minimal fix:** Key the `ScrollState` by `step` and delete `LaunchedEffect(step)`:
  ```kotlin
  val scroll = key(step) { rememberScrollState() }
  ```
  When `step` changes during wizard navigation, the new `key(step)` slot starts synchronously at offset `0` on the first frame; when the device rotates on the same `step`, `rememberSaveable` restores the saved scroll offset without an effect resetting it.
- **Can a unit test cover it?** **No (not with plain JVM JUnit).** `feature-provider` does not have Compose UI test (`StateRestorationTester`) or Robolectric dependencies in scope; verifying scroll restoration across configuration changes requires a Compose UI test or device/emulator rotation check.

---

### `argon-4` [Medium] — `ProviderTabBar` and `provider_ic_nav_*.xml` duplicate common `core-ui` `ProviderBottomNavigation` and change `ProviderRoute`'s default behavior

- **Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderTabBar.kt:1-55`; `feature-provider/src/main/res/drawable/provider_ic_nav_{my_space,requests,chat,my}.xml`; `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:83-85, 97`; `docs/orchestration/reports/provider/navigation-design.md:3, 75, 223-240`.
- **Concrete failure scenario:** Per `frontend-definition.txt:566-567` and the original slice assignment, the bottom navigation component is owned by common `core-ui` (`ProviderBottomNavigation.kt` and `ds_nav_*.xml` in `/Users/woojin/orca/workspaces/dasi-siheung-android/common/core-ui/`) and `feature-provider` was instructed not to duplicate it. Adding a public `ProviderTabBar` composable and four copied vector drawables in `feature-provider`, and changing `ProviderRoute`'s default parameter from `bottomBar: ProviderBottomBar? = null` to `bottomBar: ProviderBottomBar? = DefaultProviderBottomBar` (`ProviderScreens.kt:97`), causes two concrete problems:
  1. **Duplicate bottom bar hazard for hosts:** A host screen that places common's `ProviderBottomNavigation` in its outer `Scaffold(bottomBar = ...)` and calls `ProviderRoute(onExit = ..., onTabSelected = ...)` without explicitly passing `bottomBar = null` (following the original contract still shown in `navigation-design.md:75`) will render **two bottom navigation bars stacked on top of each other**.
  2. **Internal report inconsistency:** `navigation-design.md` still states at line 3 (`SLOT API COMPLETE, VISIBLE BAR NOT COMPOSED`) and lines 75–81 (`bottomBar: ProviderBottomBar? = null`) that no bar is drawn by default, which is contradicted by lines 223–240.
- **Suggested minimal fix:** Align on one of two options before integration:
  - **Option A (Strict adherence to assignment):** Remove `ProviderTabBar.kt` and `provider_ic_nav_*.xml`, restore `bottomBar: ProviderBottomBar? = null` in `ProviderRoute`, and wire common's `ProviderBottomNavigation` in the integration worktree once common lands.
  - **Option B (If standalone preview bar is explicitly desired by the user):** Keep `bottomBar: ProviderBottomBar? = null` as the safe default on `ProviderRoute` (so hosts never get an accidental double bar), mark `ProviderTabBar` `internal`, and pass `bottomBar = DefaultProviderBottomBar` only at standalone preview call sites (`ProviderPreviewActivity`) until common's `ProviderBottomNavigation` is integrated. Update `navigation-design.md` top sections so the document is self-consistent.
- **Can a unit test cover it?** **No (architecture / module ownership / Compose slot default).**

---

### `argon-5` [Low] — Weak tests in `ProviderNavigationTest`: `onBottomTab` is never tested for root switching (`MySpace` ↔ `Requests`) or null-host fallback, and `selectTab(Chat/My)` bypasses off-root/`submitting` guards

- **Location:** `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderNavigationTest.kt:28-37, 74-84, 116-161`; `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:151-157, 166-170`.
- **Concrete failure scenario:**
  1. **Untested `else selectTab(tab)` branch in `onBottomTab`:** `ProviderRoute` (`ProviderScreens.kt:120`) dispatches all bottom-bar clicks through `viewModel.onBottomTab(it, onTabSelected)`. However, in `ProviderNavigationTest`, `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot` (`:116-161`) only invokes `onSelect(ProviderTab.Chat)` (`:129`) and `onSelect(ProviderTab.My)` (`:158`) when on a root, and calls `vm.selectTab(ProviderTab.Requests)` directly (`:147`) to switch roots. If the `else selectTab(tab)` branch in `onBottomTab` (`ProviderViewModel.kt:169`) were deleted, **all 63 unit tests would still pass**, even though tapping `내 공간` or `받은 신청` on the bottom bar would do nothing in production.
  2. **Untested `?: hostUnavailable(tab)` branch in `onBottomTab`:** `hostOwnedTabsWithoutHostReportUnavailableAndStay` (`:74-84`) calls `vm.hostUnavailable(ProviderTab.Chat)` and `vm.selectTab(ProviderTab.My)` directly instead of `vm.onBottomTab(tab, host = null)`. If `?: hostUnavailable(tab)` in `onBottomTab` (`:169`) were removed, **all 63 unit tests would still pass**, even though tapping `채팅` or `마이` without a host callback would silently do nothing.
  3. **`selectTab(Chat/My)` order of guards (`ProviderViewModel.kt:153-154`):** In `selectTab`, `if (tab == ProviderTab.Chat || tab == ProviderTab.My) return hostUnavailable(tab)` runs *before* `if (s.submitting || !s.showsTabBar || tab == s.rootTab) return`. Calling `vm.selectTab(ProviderTab.Chat)` directly while off-root or while `submitting == true` mutates `toast` instead of being ignored as documented in `ProviderViewModel.kt:147-150`.
- **Suggested minimal fix:**
  1. In `ProviderViewModel.selectTab` (`:152-154`), check `if (s.submitting || !s.showsTabBar) return` before the `Chat`/`My` check (and make `hostUnavailable` `private`).
  2. In `ProviderNavigationTest`, test root-to-root switching (`MySpace` ↔ `Requests`) and null-host fallback (`onBottomTab(ProviderTab.Chat, null)` and `onBottomTab(ProviderTab.My, null)`) directly through `vm.onBottomTab`.
- **Can a unit test cover it?** **Yes.** Directly in `ProviderNavigationTest.kt`.

---

### `argon-6` [Low] — Unclipped touch ripple on filter chips and unconditional trailing spacer item in `RequestsScreen`

- **Location:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:326-332, 338, 352`.
- **Concrete failure scenario:**
  1. **Unclipped rectangular ripple:** On `RequestsScreen` (`:326-332`), `.selectable(sel, role = Role.Tab)` is attached to the outer unclipped `48.dp`-min-height `Box`, while `.clip(PillShape).background(...)` is attached to the inner `Text`. Pressing a filter chip renders an unclipped 48dp rectangular ripple extending outside the pill chip (unlike `DsSegmented` in `core-ui/Components.kt:93-95`, which clips before `selectable`).
  2. **Extra `spacedBy(10.dp)` gap before `0.dp` spacer item:** On `RequestsScreen` (`:338, 352`), the `LazyColumn` uses `verticalArrangement = Arrangement.spacedBy(10.dp)` and unconditionally appends `item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }`. Even when the bottom bar is visible and `WindowInsets.navigationBars` is consumed (`0.dp` height), `Arrangement.spacedBy(10.dp)` still adds 10dp of spacing before that empty trailing item (on top of `contentPadding = PaddingValues(16.dp)`) and adds an extra item to the list semantics count.
- **Suggested minimal fix:** Apply `.clip(PillShape)` before `.selectable(...)` (or use an inner clipped pill box for the ripple), and avoid adding a separate `LazyColumn` item inside a `spacedBy` arrangement when insets are already consumed or combine bottom inset padding with `contentPadding`.
- **Can a unit test cover it?** **No (visual/Compose layout detail).**

---

## Checked and Found Fine (No Change Needed)

- **Root tab & bar visibility derivations (`ProviderViewModel.kt:39-40`, `ProviderScreens.kt:108, 120`):** `rootTab` (`stack.first() is ProviderScreen.Requests`) and `showsTabBar` (`stack.size == 1`) accurately hide the bottom bar on all 5 registration steps, request review, and approve/reject confirmation dialogs.
- **System back and visible back behavior (`ProviderViewModel.kt:111-127`, `ProviderScreens.kt:104, 188-195, 322`):** Pending review confirmation dialogs dismiss first, registration steps decrement down to `0` before exiting registration (and cancelling attachment work), `Requests` root returns to `Home` (`MySpace`), and `Home` root returns `false` to invoke `onExit()`. The `Requests` root omits the top-bar back arrow (`isRoot = state.stack.size == 1`), while a pushed `Requests` screen retains it.
- **`showPendingRequests` N1 fix (`ProviderViewModel.kt:138-144`, `ProviderViewModelTest.kt:210-230`):** Properly guarded by `s.submitting || !s.showsTabBar`, updates `Requests` in place when already on the `Requests` root, switches from `Home` to `Requests(Pending)` overriding any remembered filter, and leaves `requestsFilter` untouched when refused off-root.
- **Per-dataset load revisions (`ProviderViewModel.kt:65-66, 83-93, 205, 367`, `ProviderViewModelTest.kt:194-208, 274-291`):** Independent `spacesRevision` and `requestsRevision` counters prevent a slow pre-mutation `load()` from overwriting the mutated dataset while still applying the unmutated dataset.
- **`open()` duplicate-class and `submitting` guard (`ProviderViewModel.kt:103-108`, `ProviderViewModelTest.kt:185-192`):** Prevents double-tapping a request row or registration card from pushing duplicate `Review` or `Register` screens, and blocks navigation while `submitting`.
- **Decision stack cleanup (`ProviderViewModel.kt:207-210`):** Filtering out `Review` entries matching the decided `requestId` returns cleanly to the owning root and restores bottom-bar visibility (`ProviderNavigationTest.kt:86-92`).
- **Step-local `draftError` clearing and final-gate preservation (`ProviderViewModel.kt:347-364, 394-395`, `ProviderViewModelTest.kt:232-243, 252-262`):** `replaceTop` clears `draftError` on step/filter transitions, while `nextStep`'s invalid-step and attachment-recheck jumps set the target step and `draftError` atomically in a single `_state.update`.
- **`SavedStateHandle` root and registration restoration (`ProviderViewModel.kt:49-57, 70-76`, `ProviderNavigationTest.kt:97-113`):** Saves and restores `provider_root_tab` (`MySpace`/`Requests`), `provider_draft` (converting attachments to `NeedsCheck`), and `provider_register_step` (clamped to `0..LAST_STEP`), falling back safely to `Home` and `SpaceDraft()` on unknown or mistyped values.
- **Window insets consumption above visible bottom bar (`ProviderScreens.kt:108-120`):** Consuming `WindowInsets.navigationBars` on the content `Box` only when `bar != null` prevents double navigation-bar padding above `ShortNavigationBar` while preserving navigation-bar/IME insets on `RegisterScreen` and `ReviewScreen` when the bar is hidden.
- **Accessibility improvements (`ProviderScreens.kt:326, 563`, `ProviderTabBar.kt:41-50`):** `RequestsScreen` filter chips use `selectable(sel, role = Role.Tab)` so TalkBack announces selected state; `RegisterActions` marks `draftError` with `liveRegion = LiveRegionMode.Polite`; `ShortNavigationBarItem` sets `contentDescription = null` on icons so tab labels are not read twice.
- **Figma v3 tokens & icons in `ProviderTabBar` (`ProviderTabBar.kt:32-52`, `provider_ic_nav_*.xml`):** Colors (`c.bg`, `c.line`, `c.pointTint`, `c.text`, `c.textSub`), 64dp `ShortNavigationBar` height, 56×32dp indicator pill, Bold/Medium 12sp labels, and the 4 vector paths match Figma HST-00 `839:9984` and common's `ds_nav_*.xml`.

---

## Phase 2 fixes

- **Fixer / Model:** Gemini 4 Argon (Antigravity), Phase 2 fix pass (`task_9a8e1aa57593`, `ctx_91a5ee49ae05`), first in fixer order (`argon -> opus -> sol`).
- **Scope:** `argon-1`, `argon-2`, `argon-3`, `argon-5`, `argon-6` (`argon-4` explicitly excluded per coordinator instructions).

### Per-Finding Status

| Finding | Status | File:Line Changed | Test Coverage | Mutation Result |
| --- | --- | --- | --- | --- |
| `argon-1` | **FIXED** | `ProviderViewModel.kt:129-134` | `ProviderNavigationTest.requestsFilterIsKeptAcrossTabSwitches` (`ProviderNavigationTest.kt:52-76`) | Removing `val s = _state.value; if (s.submitting \|\| s.screen !is ProviderScreen.Requests) return` (`argon1_no_request_tab_guard`) fails `requestsFilterIsKeptAcrossTabSwitches` (1 failure of 10). |
| `argon-2` | **FIXED** | `ProviderViewModel.kt:176-181`, `ProviderScreens.kt:366` | `ProviderNavigationTest.reviewChatGoesToHostOrSaysUnavailable` (`ProviderNavigationTest.kt:188-222`) | Reverting `openChat` to unguarded `host?.invoke(requestId) ?: hostUnavailable(ProviderTab.Chat)` (`argon2_no_open_chat_guard`) fails `reviewChatGoesToHostOrSaysUnavailable` (1 failure of 10). |
| `argon-3` | **FIXED** | `ProviderScreens.kt:475-476` | Not JVM-unit-testable (Compose `rememberScrollState` restoration across Activity recreation). |Replaced `val scroll = rememberScrollState(); LaunchedEffect(step) { scroll.scrollTo(0) }` with `val scroll = key(step) { rememberScrollState() }`. Verified via `:feature-provider:compileDebugKotlin` and `:app:assembleDebug`. |
| `argon-4` | **NOT FIXED (Out of Scope)** | — | — | Excluded by dispatch instructions: `ProviderTabBar.kt`, `provider_ic_nav_*.xml`, and `DefaultProviderBottomBar` are left intact pending coordinator/user integration decision. |
| `argon-5` | **FIXED** | `ProviderViewModel.kt:153-163`, `ProviderNavigationTest.kt:32-36, 78-108, 171` | `tabsSwitchRootsWithoutStackingAndRepeatedTapsAreNoOps`, `hostOwnedTabsWithoutHostReportUnavailableAndStay`, `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot` | Three isolated mutations checked: (a) removing `else selectTab(tab)` in `onBottomTab` (`argon5a`) fails 2 of 10 tests; (b) removing `?: hostUnavailable(tab)` in `onBottomTab` (`argon5b`) fails 1 of 10 tests; (c) restoring `Chat`/`My` before `s.submitting \|\| !s.showsTabBar` in `selectTab` (`argon5c`) fails 1 of 10 tests. |
| `argon-6` | **FIXED** | `ProviderScreens.kt:326, 338-341` | Not JVM-unit-testable (Compose ripple clipping and `LazyColumn` item padding). | Added `.clip(PillShape)` before `.selectable` on filter tabs and moved `10.dp` row spacing from `LazyColumn` `spacedBy(10.dp)` to item `.padding(bottom = 10.dp)` with `PaddingValues(16.dp, 16.dp, 16.dp, 6.dp)` so the trailing `windowInsetsBottomHeight` spacer adds 0dp gap when collapsed. Verified via `:app:assembleDebug`. |

### Exact Commands Executed and Results

1. **Supplied offline Gradle build & unit test recipe:**
   ```sh
   G=$(ls -d ~/.gradle/wrapper/dists/gradle-9.8.0-bin/*/gradle-9.8.0/bin/gradle | head -1); mkdir -p .cache/codereview-2026-10-29/argon/{home,tmp}; export GRADLE_USER_HOME=$PWD/.cache/codereview-2026-10-29/argon/home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ANDROID_USER_HOME=$PWD/.cache/android JAVA_TOOL_OPTIONS="-Djava.io.tmpdir=$PWD/.cache/codereview-2026-10-29/argon/tmp"; [ -z "$JAVA_HOME" ] && export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"; "$G" --offline --no-daemon --project-cache-dir .cache/pr-gradle/project -I .cache/pr-gradle/init.gradle -Pkotlin.compiler.execution.strategy=in-process :feature-provider:testDebugUnitTest --rerun :app:assembleDebug
   ```
   - **Result:** `BUILD SUCCESSFUL in 54s` (`130 actionable tasks: 11 executed, 119 up-to-date`, exit code `0`).

2. **Test XML result totals (`.cache/pr-gradle/build/feature-provider/test-results/testDebugUnitTest`):**
   - `TEST-com.dasisiheung.android.feature.provider.NumberUnitTransformationTest.xml`: 2 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.104Z`)
   - `TEST-com.dasisiheung.android.feature.provider.ProviderAttachmentStateTest.xml`: 11 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.128Z`)
   - `TEST-com.dasisiheung.android.feature.provider.ProviderAttachmentsTest.xml`: 7 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.205Z`)
   - `TEST-com.dasisiheung.android.feature.provider.ProviderChoiceStateTest.xml`: 3 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.214Z`)
   - `TEST-com.dasisiheung.android.feature.provider.ProviderNavigationTest.xml`: 10 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.222Z`)
   - `TEST-com.dasisiheung.android.feature.provider.ProviderPresentationTest.xml`: 7 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.236Z`)
   - `TEST-com.dasisiheung.android.feature.provider.ProviderViewModelTest.xml`: 23 tests, 0 failures, 0 errors, 0 skipped (`timestamp=2026-10-29T05:23:28.243Z`)
   - **TOTAL:** **63 tests, 0 failures, 0 errors, 0 skipped.**

3. **Mutation verification and byte-identical restoration check (`cmp`):**
   - Backed up `ProviderViewModel.kt`, `ProviderScreens.kt`, and `ProviderNavigationTest.kt` to `.cache/codereview-2026-10-29/argon/original/`, compiled mutated copies of `ProviderViewModel.kt` with cached `kotlin-compiler-embeddable-2.3.21` against the Gradle test-worker classpath, and ran `JUnitCore com.dasisiheung.android.feature.provider.ProviderNavigationTest`:
     - `baseline`: `exit=0 OK (10 tests)`
     - `argon1_no_request_tab_guard`: `exit=1 Tests run: 10, Failures: 1`
     - `argon2_no_open_chat_guard`: `exit=1 Tests run: 10, Failures: 1`
     - `argon5a_no_on_bottom_tab_select_tab`: `exit=1 Tests run: 10, Failures: 2`
     - `argon5b_no_on_bottom_tab_null_fallback`: `exit=1 Tests run: 10, Failures: 1`
     - `argon5c_unreordered_select_tab_chat_guard`: `exit=1 Tests run: 10, Failures: 1`
   - Verified byte-identical restoration against `.cache/codereview-2026-10-29/argon/original/` with `cmp` (exit code `0` for all three files).

4. **`git diff --stat` and `git diff --check`:**
   ```text
    .../android/feature/provider/ProviderScreens.kt    |  98 +++++++++++++-------
    .../android/feature/provider/ProviderViewModel.kt  | 102 ++++++++++++++++++---
    .../feature/provider/ProviderViewModelTest.kt      |  68 +++++++++++++-
    3 files changed, 220 insertions(+), 48 deletions(-)
   ```
   (Plus untracked `ProviderNavigationTest.kt`, `ProviderTabBar.kt`, 4 vector drawables, and orchestration reports; `git diff --check` exited `0`.)

### Not Run

- No Compose UI tests (`StateRestorationTester`), Robolectric tests, or instrumentation tests (dependencies out of scope).
- No ADB, emulator, or physical device execution, rotation/screenshot capture, TalkBack traversal, or live network/API calls.
- No `lint` or release build tasks beyond `:feature-provider:testDebugUnitTest --rerun :app:assembleDebug`.
- No Git staging, commits, branches, or writes outside the allowed provider files and this report.
