# Common × user-branch integration — task_acdc6cc7d5c1 (2026-11-04)

## Lease and checkpoint (recorded before any write)
- Writer: common Claude (term_6a3dfa29…), observed model `claude-sonnet-5-5` (Sonnet 5.5, medium); no global default changed. Coordinator: term_a8b8042f…
- Worktree `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d` (uncommitted baseline: accepted RemoteProviderSpaces*.kt, staged policy WIP, docs). The Opus common session was told to work on FR-1..3 (Session.kt, feature-provider); `git status` showed no source edits from it when this task started. Those paths are NOT touched here.
- Sole source lease: `core-ui`, new `feature-common`, `core-data/.../common/*` + `ThemeModeRepository.kt`, `settings.gradle.kts`, minimal dependency wiring, app host/theme/Hilt wiring. Forbidden: `Session.kt`, `RemoteProviderSpaces*.kt`, `feature-provider/**`, existing auth sources except what the lease names.
- Pinned read-only source: user branch commit `42683857a1010b6cbbcd4231a7cce95fde331a1c` (85 files; manifest in `.cache/user-reference`). No `.git`, `.env`, `AGENTS` imported; whole-branch merge not performed.
- Baseline hashes before writing: RemoteProviderSpaces.kt `96790e9d…`, RemoteProviderSpacesTest.kt `7d259735…`.


## Result (uncommitted; observed model for the whole task: `claude-sonnet-5-5`, medium)

Integrated the reusable 02 common functionality of the user branch into `common` without merging the branch and without replacing any auth, backend or host code. Auth stays on its existing routes (role -> email login -> signup, Fake binding); nothing in the release path creates a login, an account, or a "logged out" state.

### Copied / merged paths (from pinned `42683857…/source`)
| Area | Paths | Treatment |
| --- | --- | --- |
| core-ui | `DsBottomNavigation.kt`, `DsComponents.kt`, `DsOverlays.kt`, `DsSkeleton.kt`, 30 `ic_*.xml` drawables | copied; `DsTextField` -> `DsInputField`, `DsSegmented` -> `DsPillSegmented` (current `DsTextField(label, value, …)` / `DsSegmented(…, selected, …)` used by feature-auth/provider are untouched) |
| core-ui | `Theme.kt` | user superset (new `DsColors` fields, `DsCategoryColors`, `DsSpace`, `DsRadius.pill`, extra `DsType` names) **plus** current API kept: `DsRadius.field`, `DsType.bodyMedium/captionMedium` (aliases), `DasiTheme(darkTheme = isSystemInDarkTheme())` default |
| core-data | `ThemeModeRepository.kt` | copied; now `@Singleton @Inject constructor(@ApplicationContext)` (no app `@Provides`); `ThemeMode.isDark(systemDark)`, `ThemeMode.fromStored(name)` added |
| core-data | `common/CommonModels.kt`, `CommonRepositories.kt`, `FakeCommonRepositories.kt` | copied, then changed (below) |
| core-data | `common/CommonSession.kt`, `common/PendingCommonRepositories.kt` | new |
| feature-common | whole module: `AccountScreens`, `ChatListScreen`, `CommonNavigation`, `CommonPreviewData`, `CommonScaffold`, `CommonViewModels`, `MyScreen`, `ReportAndSystemScreens`, `SettingsScreen`, `SupportScreens`, `CommonViewModelsTest` + new `CommonSessionLogic.kt`, `RoleLabels.kt` | copied; `build.gradle.kts` rewritten without Coil; `settings.gradle.kts` includes `:feature-common` |
| app | `AuthHostLogic.kt`, `MainActivity.kt` (theme mode, system-bar style, 280 ms / 0 ms reduce-motion fades, legal route), `build.gradle.kts` (+`:feature-common`, `junit`), debug `CommonPreviewActivity` + debug manifest entry, `src/debug` and `src/release` `CommonDataModule` | new/edited |
| feature-auth | `Signup.kt` | one optional parameter `onViewTerm: ((Term) -> Unit)? = null` on `SignupRoute` (not in the named lease list; required to connect the 보기 links) |
| Not imported | user `MainActivity`/`DasiApp`/`Auth`/launcher assets/README/gradle files, `.git`, `.env`, AGENTS | creator demo graph, `PendingLogin`, fixed `DataModule` are NOT used |

Other deliberate changes: Coil removed (not in the worktree's offline cache; picked-photo thumbnails now use a bounded `BitmapFactory` decode, `PickedPhoto`); `MyProfile.role` is `AccountRole?`; `WithdrawResult.Unavailable`; `AccountRepository.logout(): SignOutOutcome`; copy fixed where it contradicted decisions (logout dialog said phone-OTP login; withdraw text hard-coded a 30-day retention).

### Public API (exact)
```kotlin
// core-data  com.dasisiheung.android.core.data.common
enum class AccountRole(val label: String) { CREATOR, PROVIDER }
sealed interface SignOutOutcome { data object Done; data class Unavailable(val reason: String) }
interface AuthenticatedSession { val role: StateFlow<AccountRole?>; suspend fun signOut(): SignOutOutcome }
class PendingAuthenticatedSession : AuthenticatedSession            // role = null, signOut = Unavailable
class FixtureAuthenticatedSession(initial: AccountRole?) : AuthenticatedSession { fun setRole(role: AccountRole?) }  // debug only
interface AccountRepository { val profile: StateFlow<MyProfile>; …; suspend fun withdraw(): WithdrawResult; suspend fun logout(): SignOutOutcome }
sealed interface WithdrawResult { Accepted; BlockedByReservation; Unavailable }
class PendingBackendException : Exception
// Pending*Repository (Account(session), NotificationSettings, Chat, Support, PhotoRecord); Fake*Repository = labelled fixtures
// core-data  com.dasisiheung.android.core.data
enum class ThemeMode { SYSTEM, LIGHT, DARK; fun isDark(systemDark: Boolean): Boolean; companion fun fromStored(String?) }
class ThemeModeRepository @Inject constructor(@ApplicationContext Context) { val themeMode: Flow<ThemeMode>; suspend fun setThemeMode(ThemeMode) }

// feature-common  com.dasisiheung.android.feature.common
object CommonRoutes { MY, CHAT_LIST, SETTINGS, ACCOUNT, PROFILE, PHONE, DND, BLOCKED, NOTICES, NOTICE, FAQ, INQUIRY, MY_REPORTS, DOC, LICENSES, LICENSE, PERMISSION, REPORT, PHOTO_RECORD, SESSION_EXPIRED, OTHER_DEVICE;
                  fun account(withdraw: Boolean = false); notice(id); doc(CommonDoc); license(LicenseKind); report(kind, id, title); photoRecord(applicationId, space, period) }
data class CommonNavigator(
    val openApplications: () -> Unit, val openChatTab: () -> Unit, val browseSpaces: () -> Unit,
    val toLogin: (role: AccountRole?) -> Unit, val appVersion: String,
    val openFavorites: (() -> Unit)? = null, val openReviews: (() -> Unit)? = null,           // creator only; null hides the tile
    val openConversation: ((String) -> Unit)? = null, val openChatSearch: (() -> Unit)? = null,  // null = "아직 연결되지 않았어요" toast
    val openApplicationDetail: ((String) -> Unit)? = null,
)
fun NavGraphBuilder.commonGraph(nav: NavController, out: CommonNavigator)
@Composable fun DocumentScreen(doc: CommonDoc, onBack: () -> Unit); enum class CommonDoc { Terms, Privacy, Location, … }
// feature-auth: SignupRoute(role, onChangeRole, onExit, onFinished, onViewTerm: ((Term) -> Unit)? = null, vm = hiltViewModel())
// core-ui additions: DsBottomNavigation(items, selected, onSelected), CreatorNavItem, ProviderTabItem { MySpace, Requests, Chat, My }, DsTopBar, DsDialog, DsToast*, DsSkeleton*, DsInputField, DsPillSegmented, DsSpace, DsCategoryColors, rememberReduceMotion(), …
```
`toLogin(role)` is called only (a) after `AuthenticatedSession.signOut()` returned `Done` (logout, account switch), (b) after a real withdraw, (c) from the session-expired / other-device screens' button. If sign-out is `Unavailable` the Settings screen shows "지금은 로그아웃할 수 없어요" and does not navigate. App-side helpers: `authRole(AccountRole?): UserRole?`, `authEntryRoute(UserRole?)` (`Routes.EMAIL` when the role is known, `Routes.ROLE` otherwise), `legalDoc(Term): CommonDoc?`.

### Dependency requirements for a host
`implementation(project(":core-ui"), ":core-data", ":feature-common")`, Hilt + KSP, `activity-compose`, `navigation-compose`; a Hilt module that binds `AuthenticatedSession`, `AccountRepository`, `NotificationSettingsRepository`, `ChatRepository`, `SupportRepository`, `PhotoRecordRepository`. `ThemeModeRepository` needs no binding. Release (`app/src/release/.../CommonDataModule.kt`) binds the Pending implementations; debug (`app/src/debug/.../CommonDataModule.kt`) binds the labelled fixtures and a `FixtureAuthenticatedSession(null)`. The auth host must later replace `PendingAuthenticatedSession` with an adapter over `SessionRepository`/`SessionStore` (role from the token's member, `signOut()` calling `SessionRepository.logout()`); that store does not exist yet.

### Provider recipe (provider worker reads this by absolute path; common does not touch `feature-provider`)
1. Bind `AuthenticatedSession` so `role` is the authenticated role (`PROVIDER`); the common screens then show provider wording: 마이 tiles are **받은 신청** and **채팅** only (favorites/reviews hidden, never creator-only dead buttons); an empty chat list says the creator will write first and offers **내 공간 보기** (`browseSpaces`). No fixed creator account exists anywhere in a release path.
2. Build `CommonNavigator` from the provider seam: `openApplications = exits.openApplications`, `openChatTab = { switchTab(CommonRoutes.CHAT_LIST) }`, `browseSpaces = exits.browseSpaces`, `openApplicationDetail = exits.openApplicationDetail`, `toLogin = <auth entry>`, leave `openFavorites`/`openReviews` null, `openConversation = null` until a conversation contract exists (a request id is NOT a conversation id).
3. Tabs: `DsBottomNavigation(ProviderTabItem.entries, …)` with `ProviderTab.valueOf(item.name)` as in the provider report; draw it on `CommonRoutes.MY` / `CHAT_LIST` in the host and let `ProviderRoute(bottomBar = …)` draw it on provider roots.
4. Process death: the provider cold-link is not in SavedState; the host must redeliver the intended link once after restore, scoped to the current account/VM (see the provider report), without duplicate navigation.
5. Account switch: `toLogin(AccountRole.CREATOR)` -> `authRole(...)` -> existing `Routes.EMAIL` with the chosen role; never log in automatically.

### Tests (all run with worktree-local caches; JUnit XML 2026-11-04)
New: `CommonSessionTest` (6, core-data), `ThemeModeTest` (2), `CommonSessionLogicTest` (7), `RoleLabelsTest` (5), `AuthHostLogicTest` (4, app). Existing tests unchanged except three constructor calls in `CommonViewModelsTest` (`FakeAccountRepository()` -> `FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR))`, same behaviour).
- Red first: `CommonSessionTest` failed to compile before the types existed; `:feature-common` tests failed to compile before the new logic existed.
- Mutation (temporary, restored byte-identically): navigating regardless of the sign-out outcome and adding favorites to the provider tiles made exactly 3 tests fail (`unavailableBridgeNeverNavigatesToLogin`, `aThrowingBridgeIsUnavailableNotLoggedOut`, `providerSeesReceivedApplicationsAndChatsOnly`).
- Forced/complete result: core-ui 2, core-data 53 (1 opt-in skip), feature-auth 32, feature-common 24, feature-provider 23, app 4 = 138 tests, 0 failed. `:app:assembleDebug` and `:app:hiltJavaCompileRelease` succeed (release graph resolves with the Pending bindings); `:app:lintDebug` 0 errors, 5 warnings; `git diff --check` clean.

### Revision and hashes
Base HEAD `652a90d` + uncommitted work. sha256 (first 12): `CommonNavigation.kt` 4707bb072d2a, `CommonSessionLogic.kt` f700215183f5, `RoleLabels.kt` a311376665f4, `CommonViewModels.kt` 0160af0812ca, `CommonSession.kt` a112378ff9c9, `PendingCommonRepositories.kt` ac34f405fb23, `AuthHostLogic.kt` b7e6c60ac351, `MainActivity.kt` 1a08945aaf60, `Theme.kt` 52b82ab1ee85. Untouched and verified: `RemoteProviderSpaces.kt` 96790e9d…, `RemoteProviderSpacesTest.kt` 7d259735…, `Session.kt`, `SessionTest.kt`, all of `feature-provider`. The earlier baseline "no longer current" note: this host adds `:feature-common`, a Theme superset and the Hilt modules, so any review of the pre-integration host or provider combined-host is stale until re-run on this revision.

### Pending / not done / not verified
- **Auth/session:** no secure `SessionStore`, so real logout, token clearing and account switch are `Unavailable` (explicit message, no navigation). Real login remains the Fake binding; OTP/recovery stay unrouted.
- **Backend contracts:** every common repository (profile/password/phone, notifications, notices/FAQ/inquiry/report/block, photo record, withdraw) is Pending (release) or a labelled fixture (debug); no endpoint was invented and no server acceptance is claimed.
- **Conversation:** no conversation contract; `openConversation` stays null (toast), a request id is never mapped to a conversation id.
- **Hosting:** `commonGraph` is not mounted in the release `AuthNavHost` (there is no authenticated post-login host yet); it is reachable only in the debug `CommonPreviewActivity`. Creator home/community/activity remain Kim Yeji's; no creator screens were copied. The auth footer texts ("개인정보 처리방침 · 서비스 이용약관" on the role and signup-done screens) are still static text; only the signup 보기 links open the documents. `Withdrawn` copy no longer states a retention period.
- **Not run:** any device/emulator/ADB, Compose UI tests, TalkBack, font-scale, dark-mode visual check, photo-picker thumbnail on a real device, real data-store persistence of the theme setting. Compose navigation of `commonGraph` is covered only by compile + pure-logic tests.
- **Independent review:** Codex code review and Argon security review (auth entry, session seam, PII profile/phone, photo URI decode) are required before acceptance; none was run for this task.

## Review fix round 1 — Codex `common-codex-review.md` (REQUEST_CHANGES), task_bc62a35e7a03

Correction to the earlier result: the original "138 tests" were 138 **cases including 1 skipped** (137 executed), not 138 executed.

| Finding | Fix | Evidence |
| --- | --- | --- |
| **F1 P1** fixture legal text shown as consent text | Production consent wiring removed: `MainActivity` no longer passes `onViewTerm`, the `legal/{doc}` route and `legalDoc()` mapping are gone, so the three signup 보기 links are back on the auth module's "document not available" dialog. `CommonDoc` now carries **no** clause text (titles only); `DocumentScreen` shows `DOCUMENT_UNAVAILABLE_NOTICE` (no 시행일, no policy). Withdraw row/dialog use `WITHDRAW_ROW_SUBTITLE` / `WITHDRAW_CONFIRM_MESSAGE` without a retention period; the completion screen says only that the request was received. The licence list no longer names Coil or Firebase Messaging (not in this build). No legal policy was written. | `ReviewFixesTest.legalDocumentsCarryNoPolicyTextAndSayTheyAreUnavailable`, `withdrawalCopyMakesNoRetentionPromise`. The two removed `AuthHostLogicTest` cases (`signupTermsOpenTheirRealDocuments`, `termsWithoutADocumentStayUnlinked`) tested the removed mapping and were deleted on purpose. |
| **F2 P2** Pending notification/DND writes uncaught | `applyNotificationUpdate()` (shared by `SettingsViewModel` and `DndViewModel`) catches ordinary failures, rethrows `CancellationException`, keeps the old settings and exposes a one-shot `message` shown as a toast (`NOTIFICATION_SAVE_FAILED`). `Pending.update` still throws (no fake success). | `pendingNotificationWriteKeepsTheOldValueAndReportsAnError`, `successfulNotificationWriteHasNoError`, `notificationWriteCancellationIsNotAnError`, `dndViewModelShowsTheErrorThenClearsItAndKeepsTheValue` |
| **F3 P2** phone code reported "sent" on failure | `requestCode` sets `codeSent` and calls `onSent(resend)` only after a real success; failure keeps the previous request state and sets `PHONE_CODE_FAILED`; busy is cleared in `finally` (also on cancellation); cancellation is rethrown. | `pendingPhoneCodeRequestIsNeverReportedAsSent`, `anOrdinaryFailureKeepsThePreviousRequestState`, `cancellationDuringTheRequestClearsBusyAndNeverCallsOnSent`, `successThenResendReportsEachOnceAndMarksResend` |
| **F4 P2** unbounded photo decode | New pure `thumbnailSampleSize(w, h, target)` (`ThumbnailSizing.kt`): usual rule, then doubles until decoded pixels <= `THUMB_MAX_PIXELS` (400k) and long edge <= `THUMB_MAX_EDGE` (2048); null for bounds <= 0, > `THUMB_MAX_SOURCE_EDGE` (100k) or target <= 0. The review's 40,000x400 case now samples at 32. Decode runs through a `Semaphore(2)` on IO, `ensureActive()` between the two stream steps, `CancellationException` rethrown, unreadable URI / invalid bounds / OOM -> no bitmap. | `PhotoSizingTest` (panorama, extreme ratios x 3 targets, ordinary photos, monotonic, invalid bounds). The decode itself (streams, `BitmapFactory`) is not unit-tested and not run on a device. |
| **F5 P2** fixture state leaked across identities | `AuthenticatedSession.accountScope: StateFlow<Long>` added (Pending: constant; Fixture: bumped on every `setRole`/`signOut`). `FakeAccountRepository` tags edits with the scope, shows a **blank profile when signed out**, drops other-scope edits, withdraw ends the fixture session, and a write in flight across a scope change (or while signed out) fails with `StaleSessionException` instead of landing. A legitimate nickname/intro edit in the same scope is kept (the generated nickname is only the default). A real adapter must bump `accountScope` per account. | `FixtureScopeTest` (7): Provider->signed-out->Creator, same-role re-pick, withdraw, delayed edit, signed-out edit, kept edit, Pending scope |
| Obs.: profile write silent | `ProfileViewModel.save(…, onSaved, onFailed)`; toast on failure; success toast only after a real save. | `profileSaveFailureCallsOnFailedAndNotOnSaved`, `profileSaveCancellationReportsNothingAndClearsBusy` |
| Obs.: empty report reasons / index 0 | `ReportState.reasonsAvailable`; `submit()` uses `reasons.getOrNull(index)` and never indexes an empty list (phase `Failed`, repository not called); cancellation returns to `Editing`. | `reportWithoutAnyReasonIsRejectedBeforeTheRepositoryIsCalled`, `reportUsesTheSelectedReasonNotIndexZero` |
| Obs.: cancellation swallowed | New `attempt {}` (rethrows `CancellationException`) replaces `runCatching` in profile save, phone code, unblock, inquiry, report and photo-record save. | `inquiryCancellationDoesNotReportFailure` (+ the cases above) |

### Checks
- Red first: `FixtureScopeTest`, `ReviewFixesTest` and `PhotoSizingTest` failed to compile (symbols absent) before the fixes. Behaviour-level red was shown with temporary mutations (restored byte-identically): phone request always "sent" (4 tests fail), sampling without the pixel/edge loop (2), notification write that never reports (2), no stale-scope check in the fixture (1) -> every fix is caught by at least one test.
- Forced run (`--rerun-tasks`, JUnit XML 2026-11-04T01:55Z): core-ui 2, core-data 60 (1 skipped), feature-auth 32, feature-common 44, feature-provider 23, app 2 = **163 cases, 0 failed, 1 skipped, 162 executed**. `:app:assembleDebug`, `:app:hiltJavaCompileRelease` (release still binds only the Pending implementations) succeed; `:app:lintDebug` 0 errors, 5 warnings; `git diff --check` clean.
- Untouched and re-verified: `Session.kt`, `SessionTest.kt`, all of `feature-provider`, `RemoteProviderSpaces.kt` 96790e9d…, `RemoteProviderSpacesTest.kt` 7d259735…; the Codex report was only read.

### Updated hashes (sha256, first 12)
`CommonViewModels.kt` f7d972a24541, `CommonSessionLogic.kt` ea93f541210f, `ThumbnailSizing.kt` 79412c39a170, `SupportScreens.kt` bf616548eca9, `AccountScreens.kt` 4200bcd4b03c, `SettingsScreen.kt` 615d46e7905c, `ReportAndSystemScreens.kt` c85aca5cca5d, `CommonSession.kt` fd0208f82236, `FakeCommonRepositories.kt` c573f4565aeb, `CommonModels.kt` 035b50748ebc, `PendingCommonRepositories.kt` ac34f405fb23, `MainActivity.kt` a4d6ee1b819a, `AuthHostLogic.kt` 50637854e610, `ReviewFixesTest.kt` a4534b622a24, `PhotoSizingTest.kt` c8ebe72b3474, `FixtureScopeTest.kt` ca03fe075fa8, `AuthHostLogicTest.kt` c6d501e81e92

### Still pending / not verified
Nothing here ran on a device, emulator or ADB; no Compose navigation, TalkBack or visual check; the photo `BitmapFactory` path and URI permissions are unverified. The signup 보기 links are unavailable again by design until approved document text with a version is supplied. Argon security review has not run (no substitution); the original Codex recheck is for the coordinator to dispatch.

## Review fix round 2 — Codex recheck round 1 (F4/F5 residuals), task_463f916d5c48

F1–F3 were accepted and are unchanged. Second focused correction; no broad refactor.

| Finding | Fix | Evidence |
| --- | --- | --- |
| **F4 residual** floor-rounded geometry | `thumbnailSampleSize` budgets against **ceil**-divided dimensions (`ceil(n / sample)`, at least 1, Long) for both the pixel budget (400,000) and the long-edge cap (2,048). 1,265x1,265/416 now samples >= 4 (JPEG sample 2 would be 633x633 = 400,689 px); 4,097x97/312 samples >= 4 (ceil 2,049 > 2,048 at sample 2). New `decodedWithinBudget(w, h)` is applied to the **actual decoded bitmap** before it is retained/displayed: an over-budget bitmap is recycled and not shown. Streams, `Semaphore(2)`, `ensureActive()` and cancellation rethrow are unchanged. | `PhotoSizingTest`: the oracle is now ceil-based (independent of the implementation's floor shortcut), `ceilRoundingNearThePixelBudgetIsRespected` (asserts the 400,689 arithmetic), `ceilRoundingNearTheEdgeBudgetIsRespected` (asserts 2,049), `everyBoundaryNeighbourhoodStaysInsideTheBudget` (10 widths x 5 heights x 4 targets), `decodedGeometryIsCheckedBeforeARetainedBitmap`. Real `BitmapFactory`/codec output is still unverified on a device. |
| **F5 residual** old delayed logout signs out a new identity | `SessionSnapshot(role, scope)` is now the single source of truth: `AuthenticatedSession.snapshot: StateFlow<SessionSnapshot>`; `role` is derived from it. `signOut(expected: SessionSnapshot)` is one atomic compare-and-clear (fixture: `MutableStateFlow.compareAndSet` loop); a mismatch or a signed-out session returns the new `SignOutOutcome.Stale` and changes nothing. `FakeAccountRepository.logout/withdraw/scoped` capture the snapshot **before** the latency and use the expected-snapshot sign-out, so an old request can neither clear nor "complete" for a newer identity (withdraw throws `StaleSessionException`, logout returns `Stale`); `signOutThen` navigates only for `Done`, and Settings shows the unavailable message only for `Unavailable` (a stale request is silent). Role and scope can no longer be observed mismatched: `FakeAccountRepository.profile` combines the one snapshot flow with the edits. | `SessionSnapshotTest` (11): Provider A logout suspended -> Provider B -> resume = `Stale`, B still signed in; different-role variant; cancelled logout leaves the session untouched; logout while signed out = `Stale` without a scope bump; atomic compare-and-clear; delayed withdraw of an old identity; withdraw then blank profile; late edit across a same-role identity change dropped; **collected-emission** test (profiles emitted during Provider A edit -> sign-out -> Creator -> Provider B never leak A's edits, signed-out emissions are blank, role/nickname stay consistent); snapshot emissions are coherent, strictly advancing pairs; Pending snapshot constant and refuses sign-out. `CommonSessionLogicTest.aStaleSignOutNeverNavigatesToLogin`. |

### API migration (for the test assembly copy and any other implementer)
- `AuthenticatedSession`: **removed** `accountScope` (added in round 1 only); **added** `val snapshot: StateFlow<SessionSnapshot>` (abstract) and `suspend fun signOut(expected: SessionSnapshot): SignOutOutcome` (abstract). `val role` is now a default getter derived from `snapshot`; `signOut()` is now a default method = `signOut(snapshot.value)`. A real adapter must advance `scope` for every identity replacement and make `signOut(expected)` an atomic compare-and-clear over the secure session store.
- `SignOutOutcome` gained `Stale` (exhaustive `when` over it must handle it; in tree only `signOutThen`/`SettingsViewModel` do).
- New public type `SessionSnapshot(role, scope)`. `FixtureAuthenticatedSession(initial)` / `setRole(role)` keep their signatures.
- Test cases migrated, not weakened: `FixtureScopeTest.pendingSessionHasAConstantScope` now reads `snapshot.value.scope`.
- Unchanged: `ProfileViewModel.save(…, onFailed)`, `CommonDoc` (no `effective`), Pending/Fixture Hilt modules, `SignupRoute`.

### Changed files this round (for the snapshot copy)
`core-data/.../common/CommonSession.kt`, `core-data/.../common/FakeCommonRepositories.kt`, `feature-common/.../ThumbnailSizing.kt`, `feature-common/.../ReportAndSystemScreens.kt` (decode geometry check), `feature-common/.../CommonViewModels.kt` (Stale handling in `logout`), tests `SessionSnapshotTest.kt` (new), `FixtureScopeTest.kt`, `PhotoSizingTest.kt`, `CommonSessionLogicTest.kt`. Nothing else changed; sources are frozen on completion of this task.

### Checks (this round)
- Red first: the new/edited tests failed to compile before the change (missing `snapshot`, `Stale`, `decodedWithinBudget`). Behaviour-level proof by temporary mutations, restored byte-identically: unconditional `signOut()` in `logout` (5 fail), sign-out without comparing the expected snapshot (also caught), floor instead of ceil (3 fail), edits not scope-filtered (leak test fails) — 8 + 3 failures in the two runs.
- Forced run (`--rerun-tasks`, JUnit XML 2026-11-04T02:11–02:12Z): core-ui 2, core-data 71 (1 skipped), feature-auth 32, feature-common 49, feature-provider 23, app 2 = **179 cases, 0 failed, 1 skipped, 178 executed**. `:app:assembleDebug`, `:app:hiltJavaCompileRelease` (release binds only the Pending implementations) succeed; `:app:lintDebug` 0 errors, 5 warnings; `git diff --check` clean.
- Untouched and re-verified: `Session.kt`, `SessionTest.kt`, all of `feature-provider`, `RemoteProviderSpaces.kt` 96790e9d…, `RemoteProviderSpacesTest.kt` 7d259735…; the Codex report and the test source were only read.

### Full sha256 of the files changed this round
| File | sha256 |
| --- | --- |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonSession.kt` | `e0f66d43695f5ff8ebf6bfebc6658143467d54b0c7243535452d203d0c0b9068` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt` | `720f43216f6ae4c78b2d528a73d0127212c9e0eaf3cae8b1f8f38986eebf973c` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/SessionSnapshotTest.kt` | `36ab2e44f045292379ade509f8055cdac2ed1be4ae0bdd8cdd8f8375bc631078` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/FixtureScopeTest.kt` | `d0597fbaa115336cc4ca9db586564ac49bee8ff5ea439feb727ffd44d0938edf` |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/ThumbnailSizing.kt` | `bb73746abaf51fbfeaf9df1e66fb11f4de86d84ab90508f941f2198e6c8f8bf8` |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/ReportAndSystemScreens.kt` | `b86dd63b634e84fe1311ddefa5423f23184cbdf3f4c0a317ae7afe2d9e922796` |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `1904db130e3e8e66e5efc155e65021921153776a863ff6cc331bd30cdd0910ff` |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/PhotoSizingTest.kt` | `ad647a3b74cf73d572a6e0cf22d6f3b5631df50db33af61cb6c31970aaf99316` |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/CommonSessionLogicTest.kt` | `6c61936964b424809fcfef0541f9dc79f56a0b4beef4e66c7ea1d7366f305367` |

### Still pending / not verified
No device, emulator, ADB or Compose navigation run; the real `BitmapFactory`/codec output geometry is only guarded in code, not observed. The real auth adapter (snapshot over `SessionStore`, per-account scope, atomic sign-out) is still pending and nothing here invents a login. Argon security review has not run; the original Codex reviewer's recheck of this exact revision is next.


## Argon AF-1 / AF-2 correction — Codex (2026-11-04)

### Lease and scope (before source writes)
- Sole writer: GPT / Codex, directly authorized for this round; no Claude invocation or delegation. Observed worktree: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, HEAD `652a90d` plus existing WIP.
- Source ownership for this round: `feature-common/.../AccountScreens.kt`, `core-data/.../common/CommonModels.kt`, `feature-common/.../CommonViewModels.kt`; focused redaction regression tests `core-data/src/test/java/com/dasisiheung/android/core/data/common/MyProfileRedactionTest.kt` and `feature-common/src/test/java/com/dasisiheung/android/feature/common/PhoneChangeStateRedactionTest.kt`; this integration record.
- Scope: AF-1 password state must stay out of saved-instance state; AF-2 diagnostic strings must exclude PII, phone and OTP. Existing WIP is preserved; no commits/pushes, branch changes, other-worktree writes, device actions, or API wiring.
- Completion: apply fixes, run relevant Gradle unit tests/compilation/lint, record exact results and SHA-256 values, prepare an Argon Recheck prompt. Argon sign-off itself is pending.
- Specification mismatch: the requested `PhoneChangeState` string mentions `$verified`, but the class has no such property. Clarification requested; no fabricated verification state will be added implicitly.

### Applied changes and specification resolution
- **AF-1:** `AccountInfoContent.current` and `.new` now use `remember { mutableStateOf("") }`, keeping passwords out of Compose saved-instance state. Added the used `remember` import; `rememberSaveable` remains required by confirmation, profile and other non-password controls in the same file.
- **AF-2:** `MyProfile.toString()` is exactly `"MyProfile(role=$role, redacted=true)"`. `PhoneChangeState.toString()` is `"PhoneChangeState(codeSent=$codeSent, busy=$busy)"`, excluding phone, OTP and free-form error text.
- **Explicit deviation:** `$verified` in the user request/report §7 refers to a nonexistent property (the report §4 recommendation uses existing fields). After requesting clarification and allowing response time, used only existing `codeSent`/`busy` rather than inventing verification state or expanding phone-change behavior. No clarification reply was received before this record; Argon should assess this precise output.
- Regression coverage: profile data is excluded for null/creator/provider roles, including copied profiles; phone/code/error values are excluded across all `codeSent`/`busy` combinations and copied states.

### Actual checks (this correction only)
All commands ran from the assigned common worktree. Gradle user/project caches, Android user home, XDG cache, temp files and redirected build outputs stayed in this worktree; the installed JDK and SDK were read as tools. No other worktree was built or modified.

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' \
GRADLE_USER_HOME="$PWD/.cache/gradle" \
ANDROID_USER_HOME="$PWD/.cache/android" \
XDG_CACHE_HOME="$PWD/.cache/xdg" TMPDIR="$PWD/.cache/tmp" \
./gradlew --offline --no-daemon \
  --project-cache-dir "$PWD/.cache/project-gradle" \
  --init-script .cache/common-init.gradle \
  -Djava.io.tmpdir="$PWD/.cache/tmp" \
  :core-data:testDebugUnitTest :feature-common:testDebugUnitTest \
  :feature-common:lintDebug :feature-common:compileReleaseKotlin
```

- **BUILD SUCCESSFUL**, 25s, 148 actionable tasks (47 executed, 101 up-to-date). Log: `.cache/argon-fixes-gradle.log`.
- JUnit XML: core-data **72 cases, 0 failures/errors, 1 skipped** (`SystemRepositoryTest.liveLocalBackend`, opt-in); feature-common **50 cases, 0 failures/errors, 0 skipped**. Combined **122 cases / 121 executed / 1 skipped**, including both new redaction regressions. XML timestamps 2026-11-04T02:45:59Z–02:46:06Z.
- `feature-common:lintDebug`: **0 errors, 1 warning** (report `.cache/build/feature-common/reports/lint-results-debug.xml`). `feature-common:compileReleaseKotlin` passed.
- AF-1 source check passed: both password variables use `remember`, neither uses `rememberSaveable`, `AccountInfoContent` has no `SavedStateHandle`, and the withdrawal confirmation remains saveable.
- `git diff --check` passed. A SHA-256 comparison against the round-start inventory confirmed only the five source/test paths below plus this integration document changed during this correction; existing unrelated WIP remains preserved.
- Not run: app packaging, full-project test/lint, instrumentation, device/emulator process-death or rotation checks, server API acceptance, or Argon Recheck. No device lease acquired. These are source/JVM/compile/lint results, not runtime security sign-off.
- User-supplied Swagger page returned HTTP 200 by read-only GET. This checks page availability only; no endpoint contract or authenticated API behavior was verified and no API wiring changed.
- Remaining decision: confirm the intentionally reduced `PhoneChangeState` diagnostic format if the nonexistent `verified` field was meant to describe a separate feature. AF-3/AF-4 remain follow-up observations from the original report, outside this assignment.

### New SHA-256 (AF correction, full digests)
Earlier hash sections describe prior revisions. This table supersedes them for the changed paths below. This document is the hash manifest and is not included in its own table.

| File | SHA-256 |
| --- | --- |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt` | `7806e694dce33c48cf359a41828455a2954bcd52e20fe0f704f8582bfdd3decb` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt` | `d378c073c39db918c18063cd0140c1f5392476cf3c5c7c3b79a2a1c62993043b` |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `0b699669f3938927a0554e207cb57f70f1c1801b4add6abe337aec5926ced083` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/MyProfileRedactionTest.kt` | `477d235194e75c6dc176c89d9361f5ada820e0adfd2ea119a2a662c0766e37ab` |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/PhoneChangeStateRedactionTest.kt` | `05cc5c004648696e71126e07fcf8f50d513db786cc50a13eab65cb3bf888b75c` |

### Argon Recheck prompt (prepared, not dispatched)

```text
Gemini 4 Argon (High): perform the AF-1/AF-2 Recheck for common-user-integration-security-review-2026-11-04.
Worktree: /Users/woojin/orca/workspaces/dasi-siheung-android/common, observed branch common, HEAD 652a90d plus preserved WIP.
Read docs/orchestration/development-2026-11-04/argon-security-review.md and the latest "Argon AF-1 / AF-2 correction — Codex" section of common-user-integration.md. Verify the five full SHA-256 digests in that correction section against live files before reviewing.
AF-1: inspect AccountInfoContent in AccountScreens.kt; current/new passwords must use remember, never rememberSaveable or SavedStateHandle. Other non-password saveable state and imports must remain valid.
AF-2: inspect MyProfile and PhoneChangeState toString redaction and the two new redaction tests. MyProfile output is MyProfile(role=$role, redacted=true). PhoneChangeState output is PhoneChangeState(codeSent=$codeSent, busy=$busy); verified does not exist, so no invented verified state was added. Explicitly assess this specification mismatch without assuming verification behavior exists.
Review recorded Gradle results (core-data 72 cases/1 opt-in skip; feature-common 50 cases; no failures), feature-common lint (0 errors/1 warning), release Kotlin compile and AF-1 source check. Runtime rotation/process-death and API acceptance are not verified.
Only the assigned common worktree may be written. Source and tests are read-only during this review; append a separately identified Recheck section only to docs/orchestration/development-2026-11-04/argon-security-review.md, preserving the original report. Other Android worktrees and backend/web/infra/docs repositories are read-only reference; do not run builds/tests/installations/services or Git mutations there. Keep shell cwd under common; no symlink/script writes outside it or global settings changes. No Claude calls, delegation, source edits, commit/push, branch changes, ADB/device operations, secrets, remote writes, or API calls. The supplied Swagger page availability is not API acceptance evidence.
Report observed model/effort, exact verified hashes, AF-1/AF-2 resolved or residual with file/line evidence, verdict (accept/accept-with-fixes/reject), checks actually performed, and unverified limits. Keep AF-3/AF-4 as separate existing follow-ups; do not expand this correction's scope.
```
