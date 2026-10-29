# Code review — provider bottom-nav shell (uncommitted vs 88d96dc)

Reviewer: Claude Opus 5.5 (claude-opus-5-5), effort low. Static review only.
**No code was changed. Gradle was not run.** Only this report file was created.

## Findings

### opus-1 (Medium) — ProviderTabBar duplicates the common core-ui bar
`feature-provider/.../ProviderTabBar.kt:30-55` is a near line-for-line copy of
`common/core-ui/.../ProviderBottomNavigation.kt` (uncommitted in the common worktree): same colors, divider,
ShortNavigationBar, Bold selected label, null icon description. The four `provider_ic_nav_*.xml` files are also copies of `ds_nav_*`.
- Failure: the assignment said not to duplicate it. A future token or Figma change made in core-ui will not reach the provider default bar, so the two bars drift apart. The common version also has `disabled` support, which this copy lacks.
- Minimal fix: once common lands, delete `ProviderTabBar.kt` and the four drawables. Make `DefaultProviderBottomBar` map `ProviderTab` ↔ `ProviderNavItem` (same order, `entries[ordinal]`) and call `ProviderBottomNavigation`. Until then, keep the copy and add a `ponytail:`/TODO naming the common file.
- Unit test: no (structural). Removing the duplicate also removes a test-free surface.

### opus-2 (Medium) — Registration scroll position resets on rotation / recreation
`ProviderScreens.kt:476-477`: `val scroll = rememberScrollState(); LaunchedEffect(step) { scroll.scrollTo(0) }`.
- Failure: `rememberScrollState` is saveable, but `LaunchedEffect` runs again on every new composition, including after rotation or activity recreation. A user scrolled halfway down step 2 rotates the device and jumps back to the top. The `compact` layout switch on rotation makes this happen on every portrait↔landscape change.
- Minimal fix: tie the state itself to the step: `val scroll = key(step) { rememberScrollState() }`. This gives a fresh offset per step and restores the offset on recreation, and the `LaunchedEffect` can be dropped. (Or remember the last step with `rememberSaveable` and only scroll when it changes.)
- Unit test: no. It needs a Compose UI test using `StateRestorationTester`.

### opus-3 (Low) — `selectTab` is public and bypasses the single gate for Chat/My
`ProviderViewModel.kt:151-157`: the Chat/My branch returns `hostUnavailable` before the `submitting`/`showsTabBar` check, and the function never consults a host.
- Failure: any caller of `selectTab(ProviderTab.Chat)`, including the existing test `hostOwnedTabsWithoutHostReportUnavailableAndStay`, gets a "not connected" toast even when the host does provide Chat. This also contradicts the stated contract that `onBottomTab` is the one tap-time gate.
- Minimal fix: make `selectTab` `private` (or `internal`), restricted to MySpace/Requests. Route the tests through `onBottomTab(tab, null)`.
- Unit test: yes. Assert that `onBottomTab(Chat, host)` calls the host and that `selectTab` is no longer reachable for Chat/My.

### opus-4 (Low) — Weak test: the "no host" path of `onBottomTab` is never exercised
`ProviderNavigationTest.kt:77-87` calls `hostUnavailable(...)` and `selectTab(My)` directly. `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot` always passes a non-null host.
- Failure: if `onBottomTab`'s `?: hostUnavailable(tab)` were deleted, or if a null host fell through to `selectTab`, every test would still pass.
- Minimal fix: in that test, replace the direct calls with `vm.onBottomTab(ProviderTab.Chat, null)` and `vm.onBottomTab(ProviderTab.My, null)` on a root. Also add one call made off-root that asserts no toast.
- Unit test: yes (this is the test).

### opus-5 (Low) — Requests filter is not restored after process death
`ProviderViewModel.kt:53,60`: `KEY_ROOT` restores `ProviderScreen.Requests()`, which always uses the Pending filter. `requestsFilter` is a plain field.
- Failure: the user is on 받은 신청 → 확정 when the process dies. They come back to the Pending filter, while the rest of the contract says the filter is "kept across tab switches".
- Minimal fix: save `requestsFilter.name` under a key and use it both for the restored root and to seed the field. Or explicitly document that the filter is not restored. This is a product call; it is acceptable if that is intended.
- Unit test: yes, as an extension of `rootTabSurvivesSavedStateRecreation`.

### opus-6 (Low, a11y) — Status chips are `selectable` but the row has no `selectableGroup`
`ProviderScreens.kt:322-326`: the Row of `Role.Tab` chips lacks `Modifier.selectableGroup()`.
- Failure: TalkBack does not announce the chips as a tab group ("tab 2 of 4"), so the per-chip selected state lacks context.
- Minimal fix: `Row(Modifier.selectableGroup().horizontalScroll(...)...)`.
- Unit test: no (Compose semantics test only).

## Checked — no change needed
- Inset handling: the Box consumes navigation-bar insets only while the bar is shown, and ShortNavigationBar pads itself. The Home/Requests trailing `windowInsetsBottomHeight` spacers collapse to 0 under the bar and give full height without it. The snackbar sits above the bar. Review and Register pad for themselves when the bar is hidden. No double padding found.
- Bar visibility `showsTabBar = stack.size == 1`: hidden on Register, Review and the confirm dialogs (dialogs live on Review). Correct.
- `onBottomTab` reads `_state.value` at tap time, so a retained callback cannot leave registration, review or an in-flight submit. Covered well by `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot`.
- Back order: Review/Register → root, then Requests root → MySpace, then exit (`false`). Also blocked while submitting. Covered by tests.
- Per-dataset load revisions: a stale load keeps the mutated dataset and still applies the other one. Approval removes the decided Review wherever it sits in the stack.
- `open()` dedup by screen class: prevents a double tap from stacking Review or Register twice. Every caller opens from a different screen class, so no legitimate navigation is blocked.
- `replaceTop` clearing `draftError`, the `draftError` polite live region, and the pinned/compact `RegisterActions` split.
- `KEY_ROOT` restore: unknown or mistyped values fall back to Home (tested). Register is only reachable from Home, so a Requests root plus a restored step cannot occur.
- Bar a11y: the icon `contentDescription = null` plus a text label avoids double reading. `ShortNavigationBarItem` exposes the selected state and a ≥48dp target.
- Root Requests TopBar without a back arrow, with the start padding adjusted.

## Phase 2 fixes

Fixer: Claude Opus 5.5 (claude-opus-5-5), low — task_cf506aebb6a0 / ctx_8b4e7390efb5. Second in order (argon → opus → sol). opus-1 out of scope (ProviderTabBar/icons/default untouched).

| Finding | Status | Change | Test | Mutation |
| --- | --- | --- | --- | --- |
| opus-2 | ALREADY FIXED by argon (argon-3) | `ProviderScreens.kt:476` `key(step) { rememberScrollState() }` | not JVM-testable | — |
| opus-3 | FIXED | `ProviderViewModel.kt:150-158`: `selectTab` now `internal`, provider roots only (Chat/My are a silent no-op; the unavailable toast comes only from `onBottomTab`, which knows the host). Argon had already moved the guard order and made `hostUnavailable` private. | `ProviderNavigationTest.hostOwnedTabsWithoutHostReportUnavailableAndStay` (new on-root `selectTab(Chat)` → no toast, line 101) | restoring `selectTab`'s Chat/My → `hostUnavailable` branch: 1 failed / 11 |
| opus-4 | ALREADY FIXED by argon (argon-5) | tests drive `onBottomTab(tab, null)` on/off root | `hostOwnedTabsWithoutHostReportUnavailableAndStay` | argon's argon5b mutation |
| opus-5 | FIXED | `ProviderViewModel.kt:49,54,75,410`: `requestsFilter` saved under `provider_requests_filter`, restored (unknown → Pending) and used for the restored Requests root | `ProviderNavigationTest.requestsFilterSurvivesSavedStateRecreation` (line 134; restored root and later MySpace→Requests switch both keep 확정) | deleting the `saved[KEY_FILTER] = …` line: 1 failed / 11 |
| opus-6 | FIXED | `ProviderScreens.kt:324` `Modifier.selectableGroup()` on the status-chip Row (+import) | not JVM-testable (Compose semantics) | — |

Mutations ran against a working copy with the backup at `.cache/codereview-2026-10-29/opus/fixed.kt`. After each mutation the file was restored, and `cmp` confirmed it was byte-identical (`restored-identical`). The pre-fix originals are in `.cache/codereview-2026-10-29/opus/original/`.

### Commands
- Recipe from brief (opus cache dirs), `:feature-provider:testDebugUnitTest --rerun :app:assembleDebug`: **BUILD SUCCESSFUL** (final run after restore: 130 actionable tasks, 4 executed).
- XML totals: NumberUnitTransformation 2, ProviderAttachmentState 11, ProviderAttachments 7, ProviderChoiceState 3, ProviderNavigation 11, ProviderPresentation 7, ProviderViewModel 23 → **64 tests, 0 failures, 0 errors, 0 skipped**.
- Mutations: same recipe with `:feature-provider:testDebugUnitTest --tests '*ProviderNavigationTest'` (results above).
- `git diff --check`: clean. `git diff --stat`: ProviderScreens.kt 101, ProviderViewModel.kt 102, ProviderViewModelTest.kt 68; 3 files, +222/−49 (plus untracked ProviderNavigationTest.kt, ProviderTabBar.kt, drawables, reports).

### Not run
Compose UI/semantics or StateRestorationTester tests, Robolectric, instrumentation, ADB/emulator/device, TalkBack, lint, release build, network. No Git mutations.
