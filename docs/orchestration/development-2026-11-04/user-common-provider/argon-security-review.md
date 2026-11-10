# Android Security Acceptance Review — Combined Provider/Common Debug Host, `SessionSnapshot` Boundary, Common F1–F5, Provider Deferred Link, and H1–H4 Lifecycle-Origin Guards

- **Reviewer**: Dispatched Security Reviewer (`term_429a362d-65e4-4753-a24f-82dd1b4a0b73`)
- **Model**: Gemini 4 Argon (High) — verified in runtime picker; no Flash fallback used
- **Task / Dispatch ID**: `task_1bda39d03224` (`ctx_5867a89c1b18`), `task_a5d9fd3deafd` (`ctx_953187997f22` — Frozen Rev 3), & `task_4d5bd9e4aabd` (`ctx_640581218c8a` — Post-Rev 3 Rotation Draft Null-Route Deferral Delta Recheck)
- **Worktree**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android` (`test`)
- **Review Mode**: Read-only static security analysis (`ecc-security-review` + Android security context). Zero source edits, zero build/test executions, zero Git mutations, zero ADB/device/network probes, zero extra workers.
- **Evidence Cache**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/.cache/user-common-security/`

---

## 1. Executive Verdict

**Verdict: SCOPED APPROVE (for the debug combined provider/common host, imported `SessionSnapshot` boundary, fixed common F1–F5, provider deferred request link, and H1–H4 lifecycle-origin guards within the debug-preview / release-`Pending` boundary).**

- **Blocking Security Findings (P0 / P1 / P2)**: **0** in the current frozen codebase.
- **Prior Host Findings Verification**:
  - **H1 (P2 — finishing old preview activity signing out a newer fixture identity)**: **RESOLVED** via `PreviewOwnership` + `ProcessEpoch` + atomic `session.signOut(token)` compare-and-clear (`ProviderPreviewActivity.kt:37-66`, `ProviderHostLogic.kt:181-207`).
  - **H2 (P2 — old-account callbacks rebound to a newer account's `ProviderViewModel` or active during gate/stack disagreement)**: **RESOLVED** via immutable `Origin(SessionSnapshot, entryId)`, delivery-time `OriginGuard` (`session.snapshot.value` + live `NavController` entry lookup), per-entry `BoundEntry` (`remember(providerEntry.id)`), and the pre-composition `renderable(gate, route, providerScope)` blank cover (`ProviderCombinedHost.kt:84-108, 131-140`, `ProviderHostLogic.kt:54-98, 138-178`).
  - **H3 (P2 — gate screen buttons permanently stale after same-route identity transitions such as `(null, 2) -> (null, 4)` or `(CREATOR, X) -> (CREATOR, Y)`)**: **RESOLVED** in Revision 3 via `SessionPort.guardFor(rendered, null)` keyed by `remember(entry.id, rendered)` where `rendered = session.value` (`ProviderCombinedHost.kt:141-163`, `ProviderHostLogic.kt:105-107`).
  - **H4 (P2 — provider-origin guard rejecting legitimate post-`Done` sign-out/switch completions in `toLogin`)**: **RESOLVED** in Revision 3 via `SignOutReceipts`, `ReceiptingSession`, and `OriginGuard.runAfterSignOut` (`SignOutReceipts.kt:14-31`, `ProviderHostLogic.kt:88-90, 171`, `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt:29-31`).
- **Common F1–F5 & Provider Deferred Link**: All five previously reported common security/correctness issues (F1 consent/retention copy, F2 `Pending` notification write rollback, F3 phone OTP request error/busy handling, F4 bounded thumbnail decoding and provider attachment validation, F5 atomic `SessionSnapshot` + compare-and-clear) and the provider cold-load `deferredLink` fix are verified in current source.
- **Release Boundary**: No debug preview activity, fixture session, or fixture repository leaks into `main`/`release`. Release binds `PendingAuthenticatedSession` and `Pending*Repository` (`app/src/release/java/com/dasisiheung/android/CommonDataModule.kt:23-32`), and `feature-provider` is scoped to `debugImplementation` (`app/build.gradle.kts:62`).
- **Non-Blocking Security Observations**: Three low-severity / architectural hardening observations (`S-OBS-1` through `S-OBS-3`) are documented in Section 4 for follow-up when wiring the standalone common preview or the future real `SessionStore` adapter.
- **Unrun / Real-Backend Gates**: Static approval of this debug preview host and `Pending` release boundary **does not** certify runtime Compose/NavHost lifecycle behavior, on-device `BitmapFactory` codec behavior, encrypted persistent session storage, or live backend authentication/authorization.

---

## 2. Current Source Identification (SHA-256)

The initial `test-host-codex-review.md` H1/H2 report targeted Revision 1 (`ProviderCombinedHost.kt` `1e7655d1...`), and its Revision 2 addendum reviewed the H1/H2 fix (`ProviderCombinedHost.kt` `89dabb7b...`, 285 unit tests / 1 skipped) and raised H3/H4. During task startup, the test-root writer completed and froze Revision 3 (`task_37c93001ec1f`, 291 unit tests / 1 skipped), which resolves H3 and H4 while keeping all approved Round 2 common and provider files byte-identical.

### 2.1 Host & App Wiring Files (Revision 1 vs. Revision 2 vs. Current Frozen Revision 3)

| File | Rev 1 (Pre-H1/H2) | Rev 2 (H1/H2 Fixed, 285 tests) | Current Frozen Rev 3 (H1–H4 Fixed, 291 tests) | Bytes |
| --- | --- | --- | --- | --- |
| `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` | `1e7655d19054...` | `89dabb7b1ca9...` | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` | 11,195 |
| `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `71d7d030e157...` | `03f5c48477b7...` | `e8421c26e77120a389675f2b131e92c0a4c327f80b11d7930a2e1c362fa2f155` | 10,057 |
| `app/src/debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt` | `69e30335bcc7...` | `e73f8228cc55...` | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` | 3,366 |
| `app/src/debug/java/com/dasisiheung/android/SignOutReceipts.kt` | *(absent)* | *(absent)* | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` | 1,800 |
| `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt` | `fd45a0c19d79...` | `fd45a0c19d79...` | `fe4df0559068cf86487143321b266503bfc9dbc7cc79c619ff555c4b042fa23e` | 2,229 |
| `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `b30e336d6751...` | `16d3eead9a21...` | `b93c25ec016af12b24fb323c333a008fd848bc40b12e6bf1bff408f7d0e47582` | 19,849 |

### 2.2 Imported Common, Provider, Auth, and Build/Manifest Boundary Files (Current Frozen Tree)

| File | Current SHA-256 | Bytes |
| --- | --- | --- |
| `app/src/release/java/com/dasisiheung/android/CommonDataModule.kt` | `f036bd4bf28e7d067b7f166ce59e8139e923c926f9bde36fe71d56e1ef0c1567` | 1,956 |
| `app/src/debug/java/com/dasisiheung/android/CommonPreviewActivity.kt` | `77da7adf7eb43a5f41bf71aa47067007a3e183ed82c0ed1f10669b2ef120083e` | 6,173 |
| `app/src/main/java/com/dasisiheung/android/MainActivity.kt` | `a4d6ee1b819a842e0585479f991baaa9ae745084570b747700a9fed476095ee0` | 7,352 |
| `app/src/main/java/com/dasisiheung/android/AuthHostLogic.kt` | `50637854e6101f6df11202281d71cb01f15839e392aa897943f373019effb825` | 861 |
| `app/src/debug/AndroidManifest.xml` | `836d07b610cf72d90db707851294753db1d535fdec7d1598f416130548021184` | 1,481 |
| `app/src/main/AndroidManifest.xml` | `4948ecc1e0e5690491149b967d1f926fcdc34a34bac765ddd46105bd365a649e` | 808 |
| `app/src/debug/res/xml/network_security_config.xml` | `1165048c8d4b6497f2867824239f643513a9037bd570cf2dd24c844e1253641d` | 370 |
| `app/build.gradle.kts` | `91e6b2660f3e1ae24afcd4a947797f1ddb2ec1dcf2efb707809bd2b82df449bf` | 1,922 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonSession.kt` | `e0f66d43695f5ff8ebf6bfebc6658143467d54b0c7243535452d203d0c0b9068` | 3,652 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt` | `720f43216f6ae4c78b2d528a73d0127212c9e0eaf3cae8b1f8f38986eebf973c` | 10,576 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/PendingCommonRepositories.kt` | `ac34f405fb235f0b0d3fcd68e09162d4e5d773df83a9c759c01813817227053d` | 3,995 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt` | `035b50748ebc14246aeebb31d8e2f38ae0fa604c274efe8e17961482b64979b1` | 3,303 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt` | `a410e86d3fbc5cfbadcee37645e466e82be6a9a38cbcec6f6776bad3ae04c2ba` | 4,943 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteAccounts.kt` | `56273c58a11437d9d47f262c9d62ff0a947374f4a5fab7f214d880b3b373587e` | 3,221 |
| `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt` | `8ab4131c933194a212b6ff93ba12a7e9b69e6f6c67b12c13e299a382fb351844` | 5,623 |
| `core-data/build.gradle.kts` | `7d0d68c13039769579f4a408c5c16595b223ea13dea9738cbf7fc1d03317060a` | 1,949 |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/SessionSnapshotTest.kt` | `36ab2e44f045292379ade509f8055cdac2ed1be4ae0bdd8cdd8f8375bc631078` | 7,077 |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/FixtureScopeTest.kt` | `d0597fbaa115336cc4ca9db586564ac49bee8ff5ea439feb727ffd44d0938edf` | 4,081 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonSessionLogic.kt` | `ea93f541210ff8047f207b29365b628a1eb09f4f47b41cc57186d2ea714db922` | 2,570 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `1904db130e3e8e66e5efc155e65021921153776a863ff6cc331bd30cdd0910ff` | 19,461 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/ThumbnailSizing.kt` | `bb73746abaf51fbfeaf9df1e66fb11f4de86d84ab90508f941f2198e6c8f8bf8` | 1,712 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/ReportAndSystemScreens.kt` | `b86dd63b634e84fe1311ddefa5423f23184cbdf3f4c0a317ae7afe2d9e922796` | 20,975 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt` | `4200bcd4b03ce0cf4fdcb7433a6e00f8c9e756d8292a6a732aa97e148f494be3` | 21,486 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/SettingsScreen.kt` | `615d46e7905c384e0bdf28bf7fe80f8dfbc58c6fa58765f905f290beb9c3d9fc` | 14,280 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt` | `bf616548eca9fda748cabc2534f8e984401c465cfc1e445064e82599ce4f1076` | 27,206 |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonNavigation.kt` | `4707bb072d2a68811373ab916a3e3e1fbf338273773e592f88bdafa9fdd67213` | 9,018 |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/PhotoSizingTest.kt` | `ad647a3b74cf73d572a6e0cf22d6f3b5631df50db33af61cb6c31970aaf99316` | 4,286 |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/CommonSessionLogicTest.kt` | `6c61936964b424809fcfef0541f9dc79f56a0b4beef4e66c7ea1d7366f305367` | 4,148 |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/ReviewFixesTest.kt` | `a4534b622a2498c0619616d60530aa71af63c5f342a3ac134863f3041be858c9` | 10,790 |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderHost.kt` | `e5d406edf950a84a73f4a52dd50514f8e88f43b6cf0596322029d25f890d91ee` | 3,077 |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt` | `bd4948ecea4f33214ddb4500c5130a4e1f6035bb849a9c25e2c32800de4d5222` | 32,431 |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachments.kt` | `17555162ec51e79d62d7617b61820d9284c8c56584a0868ada625883888d0dd7` | 4,758 |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/AndroidProviderAttachments.kt` | `d1fd7161b6ad61207470a34dae1bff674c493ed15c95c2a2ad1ded31ac9ee225` | 7,266 |
| `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentUi.kt` | `292578bce95b29a31e10e947fc7d3b90409fdc46acd49abfbc01619e320ac60f` | 10,467 |
| `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderHostTest.kt` | `dc677f292c9887f8346261be17973ae21c28480ccd12ed67fcc0375af89e1899` | 16,267 |
| `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt` | `7063f1a356fcb10ae47c6b76e4c77274ce2acc26aeb3c006a2cf12d551a16fe5` | 24,479 |
| `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt` | `bfe8b41c7ce0831bd222fbb089b6f0e0b6e470717f01091c264997488d608b7f` | 14,091 |

Full 191-file source/report manifest SHA-256 (`source-rev3-frozen.json`): `96f6488c01f872248c88396cd87caf092d45043b0416f90262eaae291a67d2b6`.
Author frozen manifests verified in `artifact-evidence-rev3.json`:
- `.cache/host-integration/manifest-rev2-frozen.txt`: `9926ae4ac4c18b855d5c4ae9bd7ff3ef21173400bcdcbec6e5dcbd13a4930878` (29,173 bytes)
- `.cache/host-integration/manifest-rev3-frozen.txt`: `46b50be6d5ce584a07c6cc4734806fc0e86cbb8876874bd91fe58d9ad1de57a4` (29,366 bytes; differs from Rev 2 in only the 6 host/app-debug/test files in Table 2.1, while all approved common, provider, catalog, and Gradle files remain byte-identical).

---

## 3. Security Evaluation by Required Review Domain

### 3.1 Debug vs. Release DI, Manifests, and Exported Activities

- **Release Manifest (`app/src/main/AndroidManifest.xml:1-24`)**:
  - Declares `android:allowBackup="false"` (`:6`), preventing unencrypted ADB backup extraction of application data.
  - Exports only `com.dasisiheung.android.MainActivity` (`:10-17`). No deep-link `<data>` intent filters or custom URI schemes are registered on `MainActivity`.
  - Does **not** attach `networkSecurityConfig` in `main`, so release builds enforce Android's default TLS-only policy (cleartext traffic blocked).
- **Debug Manifest (`app/src/debug/AndroidManifest.xml:1-38`)**:
  - Confined strictly to `src/debug`. Attaches `android:networkSecurityConfig="@xml/network_security_config"` (`:5`) and exports `ServerCheckActivity`, `MapCheckActivity`, `CommonPreviewActivity`, `ProviderPreviewActivity`, and the `ProviderTestLauncher` `<activity-alias>`.
- **Dependency & DI Isolation**:
  - `app/build.gradle.kts:62` scopes `:feature-provider` to `debugImplementation(project(":feature-provider"))`.
  - `app/src/release/java/com/dasisiheung/android/CommonDataModule.kt:23-32` binds `PendingAuthenticatedSession` (`snapshot = MutableStateFlow(SessionSnapshot(null, 0L))`, `signOut = Unavailable`) and `PendingAccountRepository`, `PendingNotificationSettingsRepository`, `PendingChatRepository`, `PendingSupportRepository`, and `PendingPhotoRecordRepository`.
  - `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt:28-36` binds `FixtureAuthenticatedSession(null)` wrapped in `ReceiptingSession`, `SignOutReceipts`, and `Fake*Repository`.
  - Existing compiled release Hilt component (`app/build/intermediates/javac/release/compileReleaseJavaWithJavac/classes/com/dasisiheung/android/DaggerDasiApp_HiltComponents_SingletonC.class`, SHA-256 `0aedf04085cf6bd8...`) corroborates that release DI compiles cleanly without any reference to `FixtureAuthenticatedSession`, `Fake*Repository`, or `feature-provider`.

### 3.2 Privileged Role Only Fixture, Not Server Authentication

- `FixtureAuthenticatedSession(initialRole = null)` (`core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonSession.kt:71-90`) is an in-memory UI preview fixture; it holds no tokens and performs no network requests.
- `ProviderCombinedHost` (`app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt:116-120`) renders a persistent top banner (`"개발용 미리보기 · 모의 제공자 계정 · 서버 미연결"`) on every frame.
- `OnboardingRepository` / `RoleStore` (`core-data/src/main/java/com/dasisiheung/android/core/data/Session.kt:33-57`) explicitly documents that `UserRole` is a UI onboarding preference only (`"MUST NEVER be read as proof of authentication or authorization"`); `UserRole.toSignupRole()` (`RemoteAccounts.kt:67-70`) maps only the explicit signup request DTO field.
- After login or signup in `MainActivity.kt:129-145, 165-166`, `AuthRoutes.READY` renders `AuthReadyScreen`, which explicitly informs the user that authenticated session persistence is not yet connected (`"역할 선택 값은 가입 기본값에만 사용되며 권한을 부여하지 않아요."`) and does **not** mount `ProviderCombinedHost` or `commonGraph`.

### 3.3 H1–H4 Lifecycle-Origin Guards, Stale Callbacks, and Activity Finish Races

- **H1 — Activity Ownership of Shared Process-Wide Fixture (`PreviewOwnership` + `ProcessEpoch`)**:
  - `ProviderPreviewActivity.kt:37-42, 58-66` pairs each preview activity instance with a `PreviewOwnership(session)` controller (`ProviderHostLogic.kt:188-207`).
  - Fresh launches and `"새 제공자 미리보기 시작"` taps invoke `ownership.acquire()`, which sets `AccountRole.PROVIDER` on the main thread and records the resulting `SessionSnapshot(PROVIDER, scope)` (`ProviderHostLogic.kt:193-196`).
  - Configuration changes persist `KEY_SCOPE` and `KEY_EPOCH = ProcessEpoch.id` (`System.nanoTime()`); `restore()` rejects any token whose `savedEpoch != currentEpoch` (preventing a pre-process-death saved scope from matching a recycled scope number in a new process, `ProviderHostLogic.kt:201-203`).
  - When `isFinishing` is true in `onDestroy()`, `ownership.release()` executes `session.signOut(token)` (`ProviderHostLogic.kt:206`), which performs an atomic `MutableStateFlow.compareAndSet(current, SessionSnapshot(null, current.scope + 1))` (`CommonSession.kt:80-89`). If another activity instance or chooser has already replaced the singleton identity (`current != expected`), `signOut(token)` returns `SignOutOutcome.Stale` without mutating the active session.
- **H2 — Immutable Callback Origin & Pre-Composition Mismatch Cover (`Origin`, `OriginGuard`, `BoundEntry`, `renderable`)**:
  - Every provider entry route embeds its scope (`preview/provider/{scope}`, `ProviderHostLogic.kt:18-22`). When `gate` and the current navigation stack disagree (`!renderable(gate, route, providerScope)`), `ProviderCombinedHost.kt:84-87` immediately returns an inert blank `Box` before constructing `ProviderViewModel`, `BoundEntry`, `DsBottomNavigation`, or `NavHost`, while `LaunchedEffect(gate, route, providerEntry)` (`:81-83`) navigates to `destinationFor(...)` with `popUpTo(0) { inclusive = true }`.
  - `BoundEntry` (`ProviderCombinedHost.kt:92-108`) is keyed by `remember(providerEntry.id)` and captures that entry's immutable `providerVm.commonExits(toProvider)` and an `OriginGuard(Origin(SessionSnapshot(PROVIDER, providerScope), providerEntry.id), currentSession = { session.snapshot.value }, liveEntryId)`.
  - At delivery time, `OriginGuard.isLive()` (`ProviderHostLogic.kt:79`) verifies both `currentSession() == origin.session` (reading `session.snapshot.value` directly, bypassing lifecycle collection delay) and `liveEntryId() == origin.entryId` (querying `nav.getBackStackEntry(HostRoutes.PROVIDER).id`). Any retained callback from a prior scope or popped entry is inert.
  - Inside `composable(HostRoutes.PROVIDER)` (`ProviderCombinedHost.kt:131-140`), `bound?.takeIf { it.guard.origin.entryId == entry.id }` prevents rendering `ProviderRoute` if `entry.id` does not match `bound`.
- **H3 — Same-Entry Gate Guard Refresh (`SessionPort.guardFor(rendered, null)`)**:
  - `SIGNED_OUT` (`ProviderCombinedHost.kt:141-153`) and `MISMATCH` (`:154-163`) capture `val rendered = session.value` and remember their guard by `remember(entry.id, rendered) { port.guardFor(rendered, null) }`.
  - If a stopped activity resumes after the shared fixture advanced from `(null, 2)` to `(null, 4)` or `(CREATOR, X)` to `(CREATOR, Y)` without changing the top route, old callbacks bound to `(null, 2)` or `(CREATOR, X)` fail `isLive()`, while the current screen receives a live guard bound to `rendered`.
- **H4 — Verified Sign-Out Receipt for `toLogin` Completion (`SignOutReceipts` + `ReceiptingSession`)**:
  - In `feature-common`, `runSessionExit` (`CommonSessionLogic.kt:22-31`) invokes `onDone()` only after `account.logout()` / `account.withdraw()` returns `SignOutOutcome.Done`—at which point the session has already transitioned from `(PROVIDER, n)` to `(null, n + 1)`.
  - `ReceiptingSession` (`SignOutReceipts.kt:27-31`) records `receipts.record(expected, delegate.snapshot.value)` only when `delegate.signOut(expected)` returns `SignOutOutcome.Done`.
  - `providerNavigator` wires `toLogin = { role -> guard.runAfterSignOut(role, receipts, toLogin) }` (`ProviderHostLogic.kt:171`), which checks `receipts.confirms(origin.session, currentSession())` (`last == (origin.session to currentSession())`).
  - **Receipt Forging / Stale Consumption / Replay Analysis**:
    - *Forging / Third-Party Sign-Out*: `PreviewOwnership` injects `FixtureAuthenticatedSession` directly (`ProviderPreviewActivity.kt:29, 37`), bypassing `ReceiptingSession`. Thus an activity finish or direct `fixture.signOut()` never mints a receipt in `SignOutReceipts`, and any stale `toLogin` callback is rejected (`aSignedOutSessionWithoutAReceiptDoesNotAuthorizeAnOldCompletion`).
    - *Stale / Cross-Account Consumption*: If account A's logout is in flight when account B replaces A, `delegate.signOut(expected = A)` returns `SignOutOutcome.Stale` and records no receipt (`aStaleSignOutRecordsNoReceiptSoNothingIsDelivered`). Even if A's sign-out succeeded (`(PROVIDER, 1) -> (null, 2)`) and B signs in (`(PROVIDER, 2)`) before A's `toLogin` callback fires, `currentSession()` is `(PROVIDER, 2) != (null, 2)`, so `confirms` returns `false`. Even if B later signs out directly (`(null, 3)`), the monotonic `scope` ensures `(null, 3) != (null, 2)` (`aLaterAccountBlocksAnEarlierCompletion`).
    - *Same-Result Replay (Non-Blocking)*: `SignOutReceipts.confirms` reads `last` without consuming/clearing it. While the session remains at the exact resulting signed-out snapshot `(null, n + 1)`, repeated invocations of A's `toLogin` could overwrite `requestedRole` on the signed-out gate screen. Because `requestedRole` only toggles an informational paragraph on `SIGNED_OUT` (`ProviderCombinedHost.kt:148`) and never authenticates or mutates a newer account, non-consumable read is acceptable for this debug preview, though a production adapter should use a single-use consumable token (see `S-OBS-2`).

### 3.4 Account, PII, Drafts, and ViewModels Leakage After Logout, Switch, Withdraw, and Restore

- **Coherent `SessionSnapshot` & Repository Scope Guarding (F5)**:
  - `SessionSnapshot(val role: AccountRole?, val scope: Long)` (`CommonSession.kt:22`) combines role and monotonic account scope in a single `StateFlow` emission.
  - `FakeAccountRepository` (`FakeCommonRepositories.kt:23-89`) keys in-memory `ProfileEdit` and phone overrides by `scope`, checks `session.snapshot.value` before and after simulated latency, and rejects cross-scope writes with `IllegalStateException("Account changed")`. Both `logout()` (`:77-81`) and `withdraw()` (`:83-88`) capture `val snap = session.snapshot.value` before `delay(latencyMs)` and execute `session.signOut(snap)`.
- **Common ViewModels State Reset on Snapshot Change**:
  - `MyViewModel` (`CommonViewModels.kt:21-38`), `ProfileEditViewModel` (`:166-210`), `AccountManageViewModel` (`:214-230`), and `PhoneChangeViewModel` (`:234-281`) observe `session.snapshot` via `collectLatest`, increment an internal `generation` counter, cancel in-flight loads/saves on identity change, and clear draft/PII fields (`nickname`, `bio`, `avatarUri`, `phone`, `code`, `codeSent`) before loading the new snapshot.
- **Provider Draft & `SavedStateHandle` Isolation**:
  - `ProviderViewModel` owns registration drafts and step state in the `HostRoutes.PROVIDER` back-stack entry (`ProviderCombinedHost.kt:90, 137`).
  - `providerViewModel()` (`ProviderHost.kt:20-31`) strips `DEFAULT_ARGS_KEY` (`Bundle(entry.arguments).apply { remove(DEFAULT_ARGS_KEY) }`) before constructing `createSavedStateHandle()`, ensuring host route/intent extras cannot inject draft keys (`KEY_DRAFT`, `KEY_STEP`, `KEY_ROOT`, `KEY_FILTER`) into `ProviderViewModel`.
  - Because `HostRoutes.provider(scope)` includes `scope` and `destinationFor` navigates with `popUpTo(0) { inclusive = true }` on every sign-out, role mismatch, or new `scope`, the previous `NavBackStackEntry` and its `ViewModelStore` / `SavedStateHandle` are destroyed on account transition.

### 3.5 Fixed Common F1–F5 & Current Provider Deferred Request Link

- **F1 — Unapproved Consent & Retention Copy Removed**:
  - `MainActivity.kt:153-168` does not pass `onViewTerm` to `SignupRoute` and defines no legal-document route in `MainActivity`. Tapping `"보기"` in `Signup.kt:308-316` displays an explicit unavailable `AlertDialog` (`"약관 전문이 아직 준비되지 않았어요..."`) without fabricated legal text.
  - `CommonDoc` (`SupportScreens.kt:405-409`) contains empty `sections = emptyList()`, and `DocumentScreen` (`:425-445`) renders `DOCUMENT_UNAVAILABLE_NOTICE`.
  - Withdrawal warnings (`AccountScreens.kt:214-215`) state only UI confirmation copy without unverified 30-day retention promises.
- **F2 — `Pending` Notification Toggle Rollback**:
  - `applyNotificationUpdate` (`CommonSessionLogic.kt:40-49`), used by `SettingsViewModel.update` (`CommonViewModels.kt:64-67`) and `DndViewModel.update` (`:296-299`), wraps `repo.update(next)` in cancellation-safe `attempt`, preserves `previous` when `PendingBackendException` is thrown, and emits `NOTIFICATION_SAVE_FAILED`.
- **F3 — Phone Verification Code Request Error & Busy Handling**:
  - `PhoneChangeViewModel.requestCode` (`CommonViewModels.kt:250-265`) runs `repo.requestPhoneCode(currentPhone)` inside `attempt`, resets `busy = false` in `finally`, and sets `codeSent = true` / calls `onSent()` only on success.
- **F4 — Photo URI, Byte Size, MIME Header, and Bitmap Decode Bounding**:
  - **Common (`ThumbnailSizing.kt:1-46`, `ReportAndSystemScreens.kt:416-444`)**: Rejects `srcWidth <= 0 || srcHeight <= 0 || srcWidth > 100_000 || srcHeight > 100_000`; computes power-of-two `inSampleSize` using ceiling-divided `Long` dimensions (`(srcWidth.toLong() + sample - 1) / sample`) to enforce `THUMB_MAX_PIXELS = 400_000` and `THUMB_MAX_EDGE = 2_048`; bounds concurrency with `Semaphore(2)`; checks `ensureActive()` before/after bounds and pixel decode; sets `inPreferredConfig = Bitmap.Config.RGB_565`; and verifies the returned bitmap with `decodedWithinBudget(bitmap.width, bitmap.height)` (calling `bitmap.recycle()` and returning `null` if the platform codec ignored `inSampleSize`).
  - **Provider (`ProviderAttachments.kt:1-130`, `AndroidProviderAttachments.kt:1-183`)**: Enforces `scheme == "content"` and non-blank `authority` (`requireContentUri`, `ProviderAttachments.kt:69-70`); streams at most `maxBytes + 1` (10 MB Photo / 20 MB Proof) through `LimitedInput` (`AndroidProviderAttachments.kt:148-181`, which bounds `read` and `skip` and checks `Thread.currentThread().isInterrupted`); validates magic bytes (`JPEG`, `PNG`, `WEBP`, `PDF`) against declared MIME types (`ProviderAttachments.kt:99-129`); strips ISO control characters and Unicode bidi overrides (`\u202A..\u202E`, `\u2066..\u2069`) from display names (`:84`); and recycles bitmaps on `CancellationException` or `OutOfMemoryError` (`AndroidProviderAttachments.kt:85-97`).
- **Provider Deferred Request Link (`ProviderViewModel.kt:82, 134, 299-307, 459-470`)**:
  - When `openRequest(requestId)` is called during initial cold load (`s.loading || s.error != null`), `deferredLink` stores the target in memory without mutating the screen stack prematurely (`:301-303`).
  - `settleDeferredLink()` (`:459-470`) resolves the link once after `loadInitial()` succeeds (transitioning to `RequestReview(req.id)` if found, or showing a snackbar message if absent) and clears `deferredLink` on any user navigation, tab switch, or back press (`:134`). `deferredLink` is not persisted to `SavedStateHandle`.

### 3.6 Safe Logs, Network Trust, and Secret Handling

- **Zero Sensitive Logging**: Static search across `app/src`, `core-data/src`, `core-ui/src`, `feature-auth/src`, `feature-common/src`, and `feature-provider/src` found **zero** `android.util.Log.*`, `println`, or `printStackTrace` calls.
- **Redacted `toString()` & `SavedStateHandle` Hygiene**:
  - `SignupState.toString()` (`AuthViewModels.kt:47-51`), `EmailLoginState.toString()` (`:81-82`), `PhoneLoginState.toString()` (`:103-105`), and `SessionTokens.toString()` (`Session.kt:71-73`) explicitly redact `password`, `passwordConfirm`, `code`, `accessToken`, and `refreshToken`.
  - `SignupViewModel`, `EmailLoginViewModel`, and `PhoneLoginViewModel` (`AuthViewModels.kt:111-162`) never persist passwords or OTP verification codes in `SavedStateHandle`.
- **Network Trust & Build-Time Config Validation**:
  - `core-data/build.gradle.kts:12-30` validates `dasiApiBaseUrl` (defaulting to `https://api.invalid/`), requiring `scheme == "https"`, non-blank host, `userInfo == null`, `query == null`, `fragment == null`, and no quotes, backslashes, or control characters.
  - `app/build.gradle.kts:15-22` loads `KAKAO_NATIVE_APP_KEY` from gitignored `.env` and enforces `Regex("[0-9a-fA-F]{32}")` before injecting manifest/build-config placeholders.
  - `app/src/debug/res/xml/network_security_config.xml:1-10` permits cleartext HTTP **only** in debug builds and **only** to `10.0.2.2` with `includeSubdomains="false"`.

---

## 4. Non-Blocking Security Observations (Low / Hardening)

No P0, P1, or P2 vulnerabilities remain in the reviewed scope. The following three **Low** observations are recorded for hygiene and future production-adapter work:

### S-OBS-1 (Low — Debug-Only Standalone Preview Seam): `CommonPreviewActivity` and Unscoped Debug Fixtures

- **Location**: `app/src/debug/java/com/dasisiheung/android/CommonPreviewActivity.kt:68, 115-116`; `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt:91-97, 117-180`; `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:82-92`.
- **Trigger**: In the standalone 02 common preview chooser (`CommonPreviewActivity`, separate from `ProviderCombinedHost`), selecting a role calls `session.setRole(chosen)` directly without `PreviewOwnership` and navigates with `nav.navigate(CommonRoutes.MY)` without popping prior `commonGraph` entries if the user navigates back to `PICK` and selects another role. Additionally, `FakeNotificationSettingsRepository` and `FakeSupportRepository.blocked` are unscoped in-memory singletons in debug, and `ChatListViewModel` loads `chat.conversations()` only once in `init` without re-collecting on `session.snapshot`.
- **Impact**: Debug-only preview state (toggled notification switches, unblocked fixture users, or cached fixture chat list in `CommonPreviewActivity`) can persist across role switches within the same debug process. No impact on `ProviderCombinedHost`'s `popUpTo(0)` stack cleanup or on release builds (which exclude `CommonPreviewActivity` and bind `Pending*Repository`).
- **Minimal Remediation**: When convenient, scope `FakeNotificationSettingsRepository` and `FakeSupportRepository.blocked` by `session.snapshot.value.scope`, observe `session.snapshot` in `ChatListViewModel`, and apply `popUpTo(0)` when choosing a role in `CommonPreviewActivity`.

### S-OBS-2 (Low — Production Session Adapter Contract): Atomic Post-Transition Snapshot Return & Single-Use Receipt Consumption

- **Location**: `app/src/debug/java/com/dasisiheung/android/SignOutReceipts.kt:14-20, 29-30` (`SignOutReceipts.confirms`, `ReceiptingSession.signOut`); `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt:193-196` (`PreviewOwnership.acquire`).
- **Trigger**: `ReceiptingSession.signOut(expected)` calls `delegate.signOut(expected)` and, on `SignOutOutcome.Done`, records `receipts.record(expected, delegate.snapshot.value)`. Similarly, `PreviewOwnership.acquire()` calls `session.setRole(AccountRole.PROVIDER)` and then reads `session.snapshot.value`. Additionally, `SignOutReceipts.confirms` checks `last == (origin to current)` without clearing `last`.
- **Impact**: Safe in the current debug preview because `FixtureAuthenticatedSession` is in-memory, all mutations occur on the main thread, and `toLogin` only sets `requestedRole` for informational copy on the `SIGNED_OUT` screen. However, when a real multi-dispatcher `AuthenticatedSession` / `SessionStore` adapter is implemented, reading `snapshot.value` in a separate statement after an async `signOut` or `setRole` could race with a concurrent session mutation on another dispatcher, and non-consumable receipts would allow replay while on the signed-out screen.
- **Minimal Remediation**: When implementing the real `AuthenticatedSession` adapter, return the post-transition `SessionSnapshot` directly from the atomic CAS operation (e.g., `data class Done(val result: SessionSnapshot) : SignOutOutcome` and `fun setRole(...): SessionSnapshot`) and consume (`compareAndSet` to `null`) the sign-out receipt on first `runAfterSignOut` delivery.

### S-OBS-3 (Low — Future Persistent Session Lifecycle): `ProviderViewModel` `SavedStateHandle` Draft Lifecycle

- **Location**: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:91-97, 472-477`.
- **Trigger**: `ProviderViewModel` writes `ProviderRegistrationDraft` (including space title, description, contact number, and attachment URI strings) into the `NavBackStackEntry`'s `SavedStateHandle` (`KEY_DRAFT`) so drafts survive configuration changes and process death.
- **Impact**: In the current debug host, sign-out/mismatch/scope transitions execute `popUpTo(0) { inclusive = true }` (destroying the entry and its `SavedStateHandle`), and process death resets the in-memory `FixtureAuthenticatedSession` to `SessionSnapshot(null, 0L)`, causing `renderable` to block composition and `LaunchedEffect` to clear the restored back stack before any frame renders. When a persistent production `SessionStore` is introduced, `SavedStateHandle` bundles surviving process death must remain gated by a matching persisted `SessionSnapshot.scope` and be wiped on token expiry or revocation.
- **Minimal Remediation**: Persist `scope` alongside auth tokens in the future encrypted `SessionStore` and increment/invalidate `scope` whenever tokens expire, are revoked, or fail refresh so any restored `preview/provider/{scope}` back-stack entry is immediately invalidated.

---

## 5. False Positives & Out-of-Scope Boundary Exclusions

Per `ecc-security-review` and project scope rules, the following items are **explicitly excluded as inapplicable or false positives**:

1. **No Frontend Server-Auth or Rate-Limiting Demands**: Authentication verification, role/permission enforcement, OTP rate limiting, and account-lockout policies belong to `dasi-siheung-backend` (`POST /api/v1/auth/*`). The Android client properly treats local role state (`UserRole` / `AccountRole`) as non-authoritative UI state.
2. **Inapplicable Web Security Checklists**: Browser-specific controls (CORS, CSRF tokens, `Content-Security-Policy`, `SameSite` cookies, DOM XSS) do not apply to native Jetpack Compose screens that do not mount `WebView`.
3. **Debug Fixture Hardcoded Data**: Names, phone numbers (`010-1234-5678`), and sample inquiries inside `FakeCommonRepositories.kt` and `ProviderData.kt` are static mock fixtures, not leaked PII or hardcoded credentials.
4. **Debug Cleartext to `10.0.2.2`**: `app/src/debug/res/xml/network_security_config.xml` allowing cleartext only to the Android emulator host loopback (`10.0.2.2`, `includeSubdomains="false"`) in `src/debug` is an intentional local-development configuration and is absent from `src/main` / `release`.

---

## 6. Existing Verification Evidence & Remaining Runtime / Real-Backend Gaps

### 6.1 Existing Artifact Evidence (Read-Only Inspection)

- **JUnit XML Test Suites (`*/build/test-results/testDebugUnitTest/*.xml`)**:
  - At task dispatch (Revision 2): **285 cases, 1 skipped (`SystemRepositoryTest`), 284 executed, 0 failures, 0 errors**.
  - Current frozen tree on disk (Revision 3, `ProviderHostLogicTest.xml` timestamp `2026-11-04T02:32:32.613Z`, SHA-256 `dab803e3186c730a5e8a16eebcc6ef206d0dda06a5a8c4ba8ef60e605ad0852d`): **291 cases, 1 skipped, 290 executed, 0 failures, 0 errors** across 19 suites (`core-ui` 2, `core-data` 59 incl. 1 skipped, `feature-auth` 32, `feature-common` 49, `feature-provider` 120, `app` 29 incl. 27 in `ProviderHostLogicTest`).
- **Build, Lint & Release Hilt Logs**:
  - `.cache/host-integration/verify-rev2.log` (`e5722fc6269f...`) and `.cache/host-integration/verify-rev3.log` (`94b048f01e34...`) record `BUILD SUCCESSFUL` under declared **AGP 9.5.0** for `testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`, and `:app:hiltJavaCompileRelease`.
  - `app/build/reports/lint-results-debug.xml` (SHA-256 `13faf823e1b3217146bde92c9aa8c8e675e218bfd2f4e851d9f63fc53bcf911c`): **0 errors, 0 fatal, 13 warnings** (none security-related).
  - None of these builds or tests were re-executed during this static security review.

### 6.2 Remaining Runtime & Real-Backend Security Gates (Not Certified Here)

1. **Compose / NavHost / Lifecycle Runtime Instrumentation**: `ProviderHostLogicTest` tests pure JVM logic (`OriginGuard`, `PreviewOwnership`, `SessionPort`, `ReceiptingSession`, `gateFor`, `destinationFor`, `renderable`) against `FixtureAuthenticatedSession` and `FakeAccountRepository`. Actual Compose recomposition ordering, `remember(entry.id, rendered)` across `ON_STOP`/`ON_START` lifecycle conflation, `NavHost` `popUpTo(0)` disposal of `ProviderViewModel`, and system Back handling remain unrun on an emulator/device.
2. **Platform Codec & `ContentResolver` Runtime Verification**: `ThumbnailSizing` (`feature-common`) and `ProviderAttachments` (`feature-provider`) are unit-tested on the JVM, while `ReportAndSystemScreens.loadReportThumbnail` and `AndroidProviderAttachments` (`BitmapFactory`, `PdfRenderer`, `ExifInterface`, `ContentResolver`) require on-device/emulator verification with malformed/oversized URI streams.
3. **Production `SessionStore` & Authenticated Host**: `SessionStore` has no encrypted production implementation yet, `AuthenticatedSession` in release is `PendingAuthenticatedSession`, and no production authenticated host is wired after `AuthRoutes.READY`. A separate security review is required when real token storage, refresh rotation, and authenticated API interceptors are introduced.

---

## 7. Addendum — Narrow Security Delta Recheck: Startup/Restore Null-Route Deferral (`task_4d5bd9e4aabd` / `ctx_640581218c8a`)

### 7.1 Delta Scope & Exact Hashes

Following Terra's old-APK (`7e2a20b54c35...`) rotation draft finding, a focused post-Rev 3 change (`rotation-draft-fix.md`) modified **only two files** out of the 186 non-doc source/config files in the frozen Rev 3 tree. All other 184 source, manifest, DI, common, provider, auth, and Gradle configuration files remain **byte-identical** to Table 2.1 / Table 2.2 above, and their prior Rev 3 security approval is retained by hash identity without redundant re-audit.

| File / Artifact | Rev 3 SHA-256 | Post-Rev 3 (Rotation Fix) SHA-256 | Bytes |
| --- | --- | --- | --- |
| `app/src/debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `e8421c26e77120a389675f2b131e92c0a4c327f80b11d7930a2e1c362fa2f155` | `123443d432db94f57b7f70939725f407bb7baf748276616021c197f363058de1` | 10,313 |
| `app/src/testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `b93c25ec016af12b24fb323c333a008fd848bc40b12e6bf1bff408f7d0e47582` | `6c09627d587394f0118f1549ea3af9f8fb48aa5391dbf234fbab27d6db3426fe` | 23,238 |
| `app/src/debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` *(unchanged)* | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` | 11,195 |
| `app/src/debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt` *(unchanged)* | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` | 3,366 |
| `app/src/debug/java/com/dasisiheung/android/SignOutReceipts.kt` *(unchanged)* | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` | 1,800 |
| `app/build/outputs/apk/debug/app-debug.apk` *(new local build, unrun here)* | `7e2a20b54c359273c0aef75bc551db53504204aa56fa142fb5aa8575c6639b34` | `f7c2adb9723d9c87762511e5307e0a6a368999991130374e75fe8fba8bf6fb4a` | 53,123,301 |
| `app/build/test-results/testDebugUnitTest/TEST-com.dasisiheung.android.ProviderHostLogicTest.xml` | `dab803e3186c730a5e8a16eebcc6ef206d0dda06a5a8c4ba8ef60e605ad0852d` | `4dd6951faef1a82de35aff7fcc9ee1bb4d216297054ea60be301fee3e0a81452` | 4,938 |
| `.cache/rotation-draft-fix/source-manifest.sha256` | — | `c5f2994d116b2dea558ec5b847439724dc7f8a9719986567ab78751923d166db` | 21,981 |
| `.cache/rotation-draft-fix/verify-final.log` | — | `6307b58a301d8cf828cd7b4c0b434ab184a92d7f52704e6bfd5a1c7bf80ed123` | 30,528 |

### 7.2 Security Analysis of `destinationFor` Null-Route Deferral (`ProviderHostLogic.kt:45-49`)

The single production code change is in `destinationFor`:
```kotlin
internal fun destinationFor(gate: HostGate, topRoute: String?, providerScope: Long?): String? = if (topRoute == null) null else when (gate) {
    is HostGate.Provider -> if (providerScope == gate.scope) null else HostRoutes.provider(gate.scope)
    HostGate.SignedOut -> if (topRoute == HostRoutes.SIGNED_OUT) null else HostRoutes.SIGNED_OUT
    is HostGate.Mismatch -> if (topRoute == HostRoutes.MISMATCH) null else HostRoutes.MISMATCH
}
```

We evaluated whether deferring `LaunchedEffect` navigation while `topRoute == null` (i.e., while `nav.currentBackStackEntryAsState()` emits its initial `null` before `NavHost` attaches or restores its graph) can expose stale-account UI, instantiate a stale `ProviderViewModel` / draft, or allow unauthorized callback execution:

1. **No Stale `ProviderViewModel` or `ProviderRoute` Instantiation During `topRoute == null`**:
   - In `ProviderCombinedHost.kt:73-77`, when `current == null` (`route == null`), `providerEntry` is `null` and `providerScope` is `null`.
   - At line 90 (`val providerVm: ProviderViewModel? = providerEntry?.let { providerViewModel(it) }`), `providerVm` is `null` and `bound` (`:92-108`) is `null`.
   - Inside `NavHost` (`:131-140`), `composable(HostRoutes.PROVIDER)` checks `val b = bound?.takeIf { it.guard.origin.entryId == entry.id }; if (b == null) Box(...) else ProviderRoute(..., viewModel = providerViewModel(entry), ...)`. Because `bound` is `null` while `route == null`, `composable(HostRoutes.PROVIDER)` renders only the blank `Box` and **never** calls `ProviderRoute` or `providerViewModel(entry)` during the unresolved `route == null` pass.
2. **All Host, Bar, and Navigator Callbacks Are Inert During `topRoute == null`**:
   - While `bound == null` (`route == null`), `navigator` (`ProviderCombinedHost.kt:109`) is `providerNavigator(OriginGuard.never(), NO_EXITS, {}, receipts, {}, BuildConfig.VERSION_NAME)`, which rejects all callbacks (`OriginGuard.never()`).
   - `barTab = hostBarTab(null)` (`:113`) is `null` and `bound == null`, so the bottom bar (`:126`) is not composed.
3. **Immediate Cover & Whole-Stack Cleanup Once `topRoute` Resolves (`route != null`)**:
   - **Cold Start**: `NavHost` sets the initial destination to `HostRoutes.ENTRY`. On the next recomposition (`route == HostRoutes.ENTRY`), `destinationFor(gate, HostRoutes.ENTRY, null)` returns `HostRoutes.provider(scope)`, `HostRoutes.SIGNED_OUT`, or `HostRoutes.MISMATCH`, navigating with `popUpTo(0) { inclusive = true }` (`aColdGraphStillLeavesTheBlankEntryForEverySessionGate`).
   - **Same-Process Rotation (Matching `SessionSnapshot(PROVIDER, scope)`)**: `NavHost` restores the saved back stack; `route` resolves to the restored top route and `providerScope == gate.scope`. Both `renderable` (`true`) and `destinationFor` (`null`) keep the existing `NavBackStackEntry` and its `ProviderViewModel` / `SavedStateHandle` draft (`rotationWaitsForTheRestoredProviderEntryInsteadOfReplacingItsViewModelOwner`).
   - **Replaced Account (`scope` A -> B) or Role Mismatch During Restore**: As soon as `route` resolves to the restored entry (`providerScope = oldScope`), `renderable(gate, route, oldScope)` returns `false` at line 84—rendering the blank cover `Box` *before* line 90 (`providerViewModel`) or `NavHost`—while `LaunchedEffect(gate, route, providerEntry)` re-keys on the non-null `route` and navigates to `HostRoutes.provider(newScope)` or `HostRoutes.MISMATCH` with `popUpTo(0) { inclusive = true }`, dropping the old entry (`waitingForNavigationRestoreStillClearsAnEntryFromAReplacedAccount`). Any retained callbacks from `oldScope` already fail `OriginGuard.isLive()`.
   - **Process Death Restoration**: `FixtureAuthenticatedSession` initializes to `SessionSnapshot(null, 0L)` and `PreviewOwnership.restore` rejects the pre-death `ProcessEpoch`. Once `route` resolves from `null` to the restored route, `renderable(HostGate.SignedOut, route, oldScope)` returns `false` (blank cover `Box`) and `destinationFor` returns `HostRoutes.SIGNED_OUT` with `popUpTo(0) { inclusive = true }`, clearing the restored provider/common back stack (`processDeathWaitsForNavigationThenRejectsTheRestoredProviderStack`).
4. **H1–H4 Invariants Unchanged**:
   - `PreviewOwnership` + `ProcessEpoch` (H1), `Origin` + `OriginGuard` + `BoundEntry` + `renderable` (H2), `SessionPort.guardFor(rendered, null)` (H3), and `SignOutReceipts` + `ReceiptingSession` (H4) are completely unmodified.

### 7.3 Delta Verdict & Remaining Gates

- **Delta Verdict: SCOPED APPROVE** for the post-Rev 3 startup/restore null-route deferral (`ProviderHostLogic.kt` `123443d4...` and `ProviderHostLogicTest.kt` `6c09627d...`, 295 unit test cases / 294 executed / 1 skipped / 0 failures across 31 suites). Zero new security findings (P0–P2) or regressions against H1–H4.
- **Unrun / Outside Static Acceptance**: As in Section 6.2, runtime verification of the new debug APK (`f7c2adb9723d9c87762511e5307e0a6a368999991130374e75fe8fba8bf6fb4a`) on an emulator/device (actual `NavHost` rotation draft preservation, cold start, account switch/logout/withdraw, and process-death restoration), on-device codec/URI checks, a real encrypted `SessionStore` adapter, and live backend authentication/authorization remain outside static acceptance.

