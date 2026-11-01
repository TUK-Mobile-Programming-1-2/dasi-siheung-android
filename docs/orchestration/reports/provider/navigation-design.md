# Provider navigation shell — 2026-10-29

Status: **SLOT API COMPLETE, VISIBLE BAR NOT COMPOSED.** The provider side is done and unit-tested. No bottom bar is drawn yet: the common `ProviderBottomNavigation` renderer is not in this branch, and the common report `common/docs/orchestration/development-2026-10-29/provider-navigation-common.md` did not exist when this work was done (checked read-only). The test coordinator must do the final composition.

## File lease (recorded before edits)

Writer: Claude Opus 5.5, provider worktree session, sole writer. Root `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`, branch `dldnwls07/provider`, HEAD `88d96dc`. The tree was clean at start.

| Path | Result |
| --- | --- |
| `feature-provider/src/main/kotlin/.../ProviderViewModel.kt` | modified |
| `feature-provider/src/main/kotlin/.../ProviderScreens.kt` | modified |
| `feature-provider/src/test/kotlin/.../ProviderNavigationTest.kt` | new |
| `app/src/debug/java/.../ProviderPreviewActivity.kt` | **unchanged**: there is no host renderer to wire, and a stand-in bar would fake the common component |
| this report | new |

Not touched: core-ui, core-data, feature-auth, Gradle files, attachment/choice IO/UI and their tests, other worktrees, Figma, Notion. Nothing was committed, staged or pushed.

## Evidence used (snapshot only; the latest Figma was not fetched)

- Test worktree `docs/orchestration/development-2026-10-26/figma-provider-context.txt`:
  - HST-00 `802:13076` has `bottom-nav` `839:9984` with tabs 내 공간 | 받은 신청 | 채팅 | 마이.
  - It is 64dp high, with a `color/bg` background and a `color/line` top border.
  - The selected tab has a 56×32 `point-tint` pill with a Bold 12 `color/text` label. Unselected tabs use Medium 12 `text-sub`.
- The registration (`802:13082..86`) and HST-04 review (`802:13078`, BottomCTA) snapshots have no bottom nav.
- `frontend-definition.txt`:
  - The provider has 4 tabs.
  - Screens with a bottom CTA and sub-screens hide the tab bar.
  - "General Android behavior" applies to per-tab stacks and back.
  - The bar is an M3 NavigationBar with a `point-tint` indicator.
- HST-03 (받은 신청 list) still has no Figma frame. Its layout stays provisional.
- The HST-00 body text and layer names match the current `HomeScreen`. The only missing element was the bottom nav.

## Behavior implemented

- **Roots.** Provider owns two roots: `Home` (내 공간) and `Requests` (받은 신청).
  - `ProviderUiState.rootTab` is derived from `stack.first()`.
  - `ProviderUiState.showsTabBar` is `stack.size == 1`.
- **Bar visibility.** The bar shows only on a root. It is hidden on registration (all 5 steps), review, and review confirmation dialogs.
- **`selectTab(tab)`** replaces the stack with the chosen root, so tabs never stack on each other. It is ignored in four cases:
  - re-selecting the active tab (repeated or double taps);
  - while `submitting`;
  - when not on a root, so a registration draft, attachment work or an open approve/reject dialog cannot be dropped;
  - for Chat/My without a host. These show the snackbar "채팅/마이 화면은 아직 연결되지 않았어요" and stay on the current screen.
- **Requests filter.** The 받은 신청 filter (Pending/Confirmed/AutoCancelled) is remembered across tab switches.
- **Android back.**
  - Pending dialogs and registration steps unwind as before.
  - The Requests root returns to the 내 공간 root.
  - The 내 공간 root returns `false`, so `onExit()` runs.
- **Visible back.**
  - The Requests root has no back arrow, because it is a tab root.
  - A Requests screen pushed via `open()` keeps its arrow.
- **Home button.** "받은 신청 검토" on a Home card now switches to the Requests tab. It used to push a second screen and call `onTabSelected(Requests)`.
- **Approval.** After approval, the review pops back to the Requests root, and the bar shows again.
- **Process death.** The root tab is saved in `SavedStateHandle` (`provider_root_tab`). The existing draft and step restore is unchanged.
- **Insets.** While the bar is shown, the content `consumeWindowInsets(navigationBars)`. The Home and Requests lists end with a `windowInsetsBottomHeight(navigationBars)` spacer, so they get nav padding only when no bar is present. The snackbar sits above the bar.
- **Accessibility.** The 받은 신청 filter chips changed from `clickable(role = Tab)` to `selectable(selected, role = Tab)`, so TalkBack announces the selected filter.
- **Unchanged.** The review fixes M1/M2/L1–L3/N1–N4, attachment/options behavior, confirmation dialogs and the local-only `FakeProviderRepository` data. Ripple was not disabled, because the white-flash report is still unconfirmed and was not investigated.

## Host adapter contract (package `com.dasisiheung.android.feature.provider`)

```kotlin
enum class ProviderTab(val label: String) { MySpace("내 공간"), Requests("받은 신청"), Chat("채팅"), My("마이") }

typealias ProviderBottomBar = @Composable (active: ProviderTab, onSelect: (ProviderTab) -> Unit) -> Unit

@Composable
fun ProviderRoute(
    onExit: () -> Unit = {},
    onTabSelected: ((ProviderTab) -> Unit)? = null,       // receives Chat/My only
    onOpenChat: ((requestId: String) -> Unit)? = null,    // HST-04 "채팅" button
    viewModel: ProviderViewModel = defaultProviderViewModel(),
    facilities: ProviderChoicePresentation = ProviderChoicePresentation(),
    buildingUses: ProviderChoicePresentation = ProviderChoicePresentation(),
    bottomBar: ProviderBottomBar? = null,
)
```

- `bottomBar` is called only while a root is shown. It receives the current `active` tab and an `onSelect` that the renderer calls for every tab tap.
- The renderer must not keep its own selected state, and it must apply navigation-bar insets itself (M3 `NavigationBar` does this by default).
- `null` means no bar; content then keeps its own nav-bar padding.
- **Mapping to the common enum (to be agreed).** The common component's enum maps to `ProviderTab` one-to-one in Figma order:
  - MySpace ↔ 내 공간
  - Requests ↔ 받은 신청
  - Chat ↔ 채팅
  - My ↔ 마이

  The host converts by order or name in both directions. Provider does not import the common class.
- **Chat/My.**
  - When `onTabSelected` is non-null, Chat/My taps go to the host, and provider state is not changed.
  - When it is null, the user sees the "아직 연결되지 않았어요" snackbar instead of a silent no-op.
  - `onOpenChat == null` behaves the same way on the review screen.
  - Chat/My screens are owned by Kim Yeji. No feature screens were created here.
- **Source compatibility.**
  - The new parameter is last and optional.
  - Lambdas still compile for the now-nullable `onTabSelected`/`onOpenChat`.
  - All three existing call sites (provider, common and test `ProviderPreviewActivity`) pass only `onExit`.
  - **Behavior change:** `onTabSelected` no longer fires for the in-flow jump to Requests. The provider now reports that through `active`.
  - No binary compatibility is claimed.

Example host wiring (for the coordinator, **not applied**):

```kotlin
ProviderRoute(
    onExit = ::finish,
    onTabSelected = { tab -> /* host navigates to provider chat list / provider My */ },
    onOpenChat = { requestId -> /* host opens HST-07 for requestId */ },
    bottomBar = { active, onSelect -> ProviderBottomNavigation(active.toCommon(), { onSelect(it.toProvider()) }) },
)
```

## Checks actually run

All of these ran in this worktree.

**Setup:**
- Cached Gradle 9.8.0 binary.
- `--offline --no-daemon`.
- `GRADLE_USER_HOME`, `java.io.tmpdir` and `ANDROID_USER_HOME` under ignored `.cache/` (`.cache/nav-2026-10-29`, `.cache/android`).
- `~/.gradle/caches` used only as `GRADLE_RO_DEP_CACHE` (read-only).
- Existing `.cache/pr-gradle` init script and project cache dir.

**Results:**
1. **PASS:** `:feature-provider:testDebugUnitTest --rerun`, 55/55 tests, 0 failures, fresh result XML timestamps. It includes 7 new `ProviderNavigationTest` cases:
   - root switch and repeated taps;
   - Review → back → Requests root → back → Home → exit;
   - the filter is kept across tabs;
   - an off-root tap keeps the registration draft and the open approve dialog;
   - Chat/My without a host report unavailable and stay put;
   - approval returns to the root with the bar;
   - the root tab and registration step survive `SavedStateHandle` recreation.

   All 48 earlier tests still pass.
2. **PASS mutation check:** with the "Requests root back → MySpace" branch removed, `backFromRequestsRootReturnsToMySpaceThenExits` fails (1 of 7). The original file was restored and re-tested.
3. **PASS:** `:app:assembleDebug`. The existing `ProviderPreviewActivity` call site compiles against the new signature.
4. **PASS:** `git diff --check`.

**Failure along the way:** the first compile failed with a syntax error from my own edit (an extra `)` in the stack restore). It was fixed before the runs above.

**Warning:** the only compiler warning is the existing `ProviderChoiceUi.kt:102` unnecessary `!!`. That file is outside this lease and was left as is.

## Not run / open

- **No visible bar on device.** No emulator, device or screenshot check was done. No ADB was used; device verification belongs to Terra.
- **Not run:**
  - Compose UI tests;
  - TalkBack and large-font checks;
  - an inset/overlap check with a real `NavigationBar`;
  - lint;
  - predictive-back animation.
- **Final composition is missing.** It needs the common renderer and the test coordinator's host wiring (above). Chat/My destinations and `onOpenChat` need Kim Yeji's screens.
- **Undecided:**
  - tab transition animation timings (220/280ms in the definition);
  - whether re-selecting a tab should scroll to the top (the design says no; this is a no-op now);
  - HST-03 visual design;
  - the NOTI-02 bell, which stays decorative.
- **Data:** provider data is still the explicit local fixture. No endpoints or auth changes.

## Follow-up after the independent review — 2026-10-29

Review input: `navigation-design-review.md`, Codex `gpt-6.1-sol` high, verdict CHANGES_REQUIRED. The user approved fixing it. Same writer, same leased files.

**M1 fix.** Every bottom-bar tap now goes through one gate, `ProviderViewModel.onBottomTab(tab, host)`, host-owned tabs included.
- The gate reads the current state at tap time: `submitting || !showsTabBar` means the tap is ignored.
- A callback that the renderer retained or deferred can no longer reach the host, or switch tabs, from registration, review, a dialog or an in-flight submit.
- The route now passes `{ viewModel.onBottomTab(it, onTabSelected) }` to the slot.
- The HST-04 chat button goes through `ProviderViewModel.openChat(requestId, host)`.
- The public `ProviderRoute` signature is unchanged.

**L1 tests.** `ProviderNavigationTest` now has 10 cases, 3 more than before.
- `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot` drives the exact slot callback with a recording host through these states:
  - root;
  - registration with choices and a gated attachment read in flight;
  - the reject dialog;
  - an approval in flight;
  - back on the root.

  The host is called only from the roots, and the draft, attachment, choice and dialog state are unchanged.
- `reviewChatGoesToHostOrSaysUnavailable` covers both the host and the no-host paths.
- `unknownOrMistypedSavedRootFallsBackToMySpace` covers saved values `"Chat"`, `"bogus"`, `42` and null.
- The restore test now reads from a copied `SavedStateHandle` snapshot instead of the live handle. This is still not a real SavedStateRegistry/Bundle process-death test.
- Still uncovered: the Compose-level slot visibility and inset consumption. A Compose UI test dependency would be a Gradle change, which is outside this lease.

**Checks actually run** (same offline recipe):
- **PASS:** `:feature-provider:testDebugUnitTest --rerun`, 58/58 tests, 0 failures, 0 errors.
- **PASS mutation check:** with the `onBottomTab` guard removed, `retainedBarCallbackCannotReachHostOrSwitchTabsOffRoot` fails (1 of 10). The file was restored and verified byte-identical with `cmp`.
- **PASS:** `:app:assembleDebug`.
- **PASS:** `git diff --check`.

Everything under "Not run / open" above still applies.

## Concurrent writer note — 2026-10-29

While the first re-review was running, another Claude session (`provider-1c`, a different session) edited three of the files above: `ProviderViewModel.kt`, `ProviderScreens.kt` and `ProviderViewModelTest.kt`.
- Its fixes came from its own gpt-6.1-sol review (`.cache/review/gpt-6.1-sol-review.md`):
  - per-dataset load revisions;
  - `open()` ignores a duplicate screen and any tap while submitting;
  - a decided request's Review screens are removed from the stack;
  - `showPendingRequests()` (the Home shortcut always opens the Pending filter);
  - `replaceTop` clears `draftError`;
  - 4 new tests and 1 strengthened test.
- That session reports that it did not touch this report's navigation additions. It made no commit, stash or checkout.
- Its `./gradlew` run used the default Gradle home, which this worktree's cache recipe would have kept inside the worktree. That is recorded here and was not verified.
- Because of this, the re-review was stopped with `failed` and no verdict. The combined tree is re-verified below.

## Combined review result and N1 fix — 2026-10-29

**Combined review:** `navigation-combined-review.md`, Codex `gpt-6.1-sol` high, verdict **ACCEPT_WITH_NOTES**. Navigation M1 is RESOLVED. L1 is PARTIAL: the Compose-level slot, visibility and inset checks are not covered.

**N1 fix** (user-approved). The reviewer found that `showPendingRequests()`, added by provider-1c, misbehaved on a `Requests(Confirmed)` root: it changed the remembered filter, but the visible list stayed Confirmed. It now works like this:
- It is root-only (`submitting || !showsTabBar` means the call is ignored), like the bar.
- On a Requests root it switches the visible list to Pending in place.
- From Home it selects Requests with Pending.
- A refused call leaves the remembered filter unchanged.
- New test: `ProviderViewModelTest.pendingShortcutSwitchesTheVisibleFilterOnRequestsRootAndIsRefusedOffRoot`.

**Checks actually run** (same offline recipe):
- **PASS mutation check:** with the Requests-root branch removed, the new test fails (1 of 23). The file was restored and verified byte-identical with `cmp`.
- **PASS:** `:feature-provider:testDebugUnitTest --rerun` and `:app:assembleDebug`, 63/63 tests, 0 failures, 0 errors.
- **PASS:** `git diff --check`.
- **Not run:** an independent re-review of this N1 fix.

## Status update: provider-owned default bar added by provider-1c — 2026-10-29

This section supersedes the top-of-report status "visible bar not composed".

What `provider-1c` (a different Claude session) added, by its own account at the user's request. This writer has not verified that request.
- `ProviderTabBar.kt` (new): an M3 `ShortNavigationBar` with a top divider, `point-tint` indicator and Bold selected label.
- `provider_ic_nav_{my_space,requests,chat,my}.xml` (new): byte-identical copies of common `core-ui` `ds_nav_*.xml`, verified with `cmp`.
- `ProviderRoute` now defaults to `bottomBar: ProviderBottomBar? = DefaultProviderBottomBar`.
  - `null` still hides the bar.
  - A host can still pass common's `ProviderBottomNavigation`.
- Its own report: SM-G977N device check and `lintDebug`.

This writer's check: `:feature-provider:testDebugUnitTest --rerun` and `:app:assembleDebug` pass with the bar in place. This writer ran no device or visual check of the bar.

Open points for the coordinator:
- **Conflict with the original assignment.** The assignment was: the common owner builds the bar, provider must not duplicate it, and provider must not fake a completed bar. `ProviderTabBar` plus the copied icons duplicate the common component, which is still uncommitted in the common worktree. Once common's bar lands, decide whether to remove `ProviderTabBar`/the icons, or to keep them as the provider fallback.
- **Behavior change for hosts.** Callers that pass nothing (all three `ProviderPreviewActivity` call sites) now show the provider bar.
- **Not independently reviewed:** the default bar, the per-step scroll reset (`LaunchedEffect(step)`) and the N1 fix.
  - Unconfirmed note: `LaunchedEffect(step)` may also reset scroll after rotation within a step.

## 3-model code review, fixes and final verification — 2026-10-29 (user-ordered)

`provider-1c` froze edits and Gradle use for the duration of this round.
- **Review** (static, in parallel): Gemini 4 Argon (`antigravity`), Claude Opus 5.5 low and gpt-6.1-sol low. Reports: `codereview-{argon,opus,sol}.md`.
- **Fixes** (one writer at a time, argon → opus → sol). Each fixer's appendix is in its own report.
  - argon fixed argon-1/2/3/5/6: the `selectRequestTab` and `openChat` guards, `key(step) { rememberScrollState() }`, the `selectTab` guard order, `hostUnavailable` made private, and chip ripple clip plus list spacing.
  - opus fixed opus-3/5/6: internal, provider-roots-only `selectTab`; requests filter saved in `provider_requests_filter`; `selectableGroup`.
  - sol-1 was already fixed by argon.
  - Excluded, pending a user decision: the duplicate-of-common default bar (argon-4/opus-1/sol-2).
- **Final verification:** `final-verification.md`, gpt-6.1-sol high, verdict **ACCEPT_WITH_NOTES**.
  - All Phase-2 claims were confirmed.
  - 64/64 tests pass, `:app:assembleDebug` succeeds, and `lintDebug` has 0 errors and 7 warnings.
  - Low findings: L1 (bar geometry 65dp vs 64dp, label gap, tracking), L2 (no Compose-level tests), L3 (no committed test for a malformed saved filter).
- Nothing was committed.
