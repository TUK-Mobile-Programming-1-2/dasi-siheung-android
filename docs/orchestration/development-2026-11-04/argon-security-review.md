# Security Review Report — `common-user-integration-security-review-2026-11-04`

## 1. Metadata, Observed Model & Scope

- **Task ID**: `common-user-integration-security-review-2026-11-04`
- **Assigned Worktree (Write Target for Report Only)**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, base HEAD `652a90d` + uncommitted WIP
- **Read-Only Reference Worktree Inspected**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android` (`test` combined debug host worktree)
- **Observed Model & Effort**: **Gemini 4 Argon (High)**, system effort `1.00` (matches the `security-critical` profile in `docs/orchestration/model-routing.json` and `docs/orchestration/session-policy.md` for authentication/authorization, credentials, PII, and URI/file handling).
- **Boundaries Enforced**: Report-only write to `docs/orchestration/development-2026-11-04/argon-security-review.md` inside `common`. No source edits, no builds/tests executed, no Git mutations/commit/push, no ADB/device actions, no secrets, and no network calls.

---

## 2. Executive Verdict

**`accept-with-fixes`**

- **What is verified and accepted**:
  - **Auth/Session Seam & DI Separation (Area A)**: `SessionSnapshot(role, scope)` (`CommonSession.kt:23`) and `FixtureAuthenticatedSession.signOut(expected)` (`CommonSession.kt:61-67`) provide a single coherent identity emission and atomic compare-and-clear sign-out (`SignOutOutcome.Done` vs `Stale` vs `Unavailable`). Release DI (`app/src/release/java/com/dasisiheung/android/CommonDataModule.kt:25-34`) binds exclusively `PendingAuthenticatedSession` and `Pending*Repository`; `MainActivity.kt` (`lines 97-143`) mounts only `AuthNavHost` and never mounts `commonGraph` or fixture state in release.
  - **Test Debug Combined Host Account Isolation & Exported Components (Area B)**: Both the reported Revision 2 hashes (`host-hashes-rev2.txt`) and the frozen Revision 3 hashes (`host-hashes-rev3.txt`, resolving Codex H3/H4) were verified. `PreviewOwnership` + `ProcessEpoch` (H1), `Origin` + `OriginGuard` + `renderable` cover (H2), rendered-snapshot-keyed gate guards (H3), and `SignOutReceipts` / `ReceiptingSession` for post-sign-out `toLogin` completion (H4) isolate fixture accounts across activity finishes, role mismatches, and account switches. Debug preview activities (`ProviderPreviewActivity`, `CommonPreviewActivity`) exist only in `app/src/debug/AndroidManifest.xml` and are absent from `app/src/main/AndroidManifest.xml`.
  - **Photo Picker URI & `BitmapFactory` Decoding Safety (Area D)**: `ThumbnailSizing.kt` (`lines 4-26`) enforces ceiling-rounded `Long` arithmetic against `THUMB_MAX_PIXELS = 400_000`, `THUMB_MAX_EDGE = 2_048`, and `THUMB_MAX_SOURCE_EDGE = 100_000`. `decodeThumbnail` (`ReportAndSystemScreens.kt:416-444`) bounds concurrency with `Semaphore(2)`, closes streams via `.use`, checks `ensureActive()` between steps, rethrows `CancellationException`, and verifies actual decoded bitmap dimensions via `decodedWithinBudget` (`line 434`), recycling and dropping any over-budget bitmap. Pickers use `PickVisualMedia.ImageOnly` without broad storage permissions or persistent URI grants.
  - **Consent/Legal & Withdrawal Copy Safety (Area E)**: `MainActivity.kt:134-141` passes no `onViewTerm` callback, keeping `SignupRoute` (`Signup.kt:180, 308-316`) on the built-in "not available yet" dialog. `CommonDoc` (`SupportScreens.kt:399-424`) carries no unapproved policy clauses or effective dates (`sections = emptyList()`) and renders `DOCUMENT_UNAVAILABLE_NOTICE`. Withdrawal copy (`AccountScreens.kt:118-119, 174, 184, 214-215`) makes no unapproved retention promises, and `PendingAccountRepository.withdraw()` returns `WithdrawResult.Unavailable`.
- **Required fix before final security sign-off**:
  - **[AF-1] (Medium)** — `AccountInfoContent` (`AccountScreens.kt:95-96`) stores plaintext `current` and `new` password inputs in `rememberSaveable`, serializing user passwords into the Android saved-instance-state `Bundle` across IPC on backgrounding/configuration change. Change `rememberSaveable` to `remember` (and apply the recommended `toString()` redactions in **[AF-2]**).

---

## 3. Verified SHA-256 Hashes

### 3.1 `common` Worktree — Round-2 Changed Files (9 files)

All 9 files match `docs/orchestration/development-2026-11-04/common-user-integration.md` (`lines 141-151`) and `common-codex-review.md` (`lines 352-362`) byte-for-byte:

| File (relative to `common` worktree) | Verified SHA-256 | Match |
| --- | --- | :---: |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonSession.kt` | `e0f66d43695f5ff8ebf6bfebc6658143467d54b0c7243535452d203d0c0b9068` | Exact |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt` | `720f43216f6ae4c78b2d528a73d0127212c9e0eaf3cae8b1f8f38986eebf973c` | Exact |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/SessionSnapshotTest.kt` | `36ab2e44f045292379ade509f8055cdac2ed1be4ae0bdd8cdd8f8375bc631078` | Exact |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/FixtureScopeTest.kt` | `d0597fbaa115336cc4ca9db586564ac49bee8ff5ea439feb727ffd44d0938edf` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/ThumbnailSizing.kt` | `bb73746abaf51fbfeaf9df1e66fb11f4de86d84ab90508f941f2198e6c8f8bf8` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/ReportAndSystemScreens.kt` | `b86dd63b634e84fe1311ddefa5423f23184cbdf3f4c0a317ae7afe2d9e922796` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `1904db130e3e8e66e5efc155e65021921153776a863ff6cc331bd30cdd0910ff` | Exact |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/PhotoSizingTest.kt` | `ad647a3b74cf73d572a6e0cf22d6f3b5631df50db33af61cb6c31970aaf99316` | Exact |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/CommonSessionLogicTest.kt` | `6c61936964b424809fcfef0541f9dc79f56a0b4beef4e66c7ea1d7366f305367` | Exact |

### 3.2 `common` Worktree — Additional Audited Files in Scope

| File (relative to `common` worktree) | Verified SHA-256 | Match (`common-codex-review.md`) |
| --- | --- | :---: |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/PendingCommonRepositories.kt` | `ac34f405fb235f0b0d3fcd68e09162d4e5d773df83a9c759c01813817227053d` | Exact |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt` | `035b50748ebc14246aeebb31d8e2f38ae0fa604c274efe8e17961482b64979b1` | Exact |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonRepositories.kt` | `883c833c02f27e88a2aa6c35d4f212c6086a4aa444e8a8f529a843d5e591c7c1` | Exact |
| `core-data/src/main/java/com/dasisiheung/android/core/data/ThemeModeRepository.kt` | `e2215b034e9ceb99c5e7e2c64a661fbad1844d1a15bb52241e99d2891243259b` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonSessionLogic.kt` | `ea93f541210ff8047f207b29365b628a1eb09f4f47b41cc57186d2ea714db922` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt` | `4200bcd4b03ce0cf4fdcb7433a6e00f8c9e756d8292a6a732aa97e148f494be3` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/SettingsScreen.kt` | `615d46e7905c384e0bdf28bf7fe80f8dfbc58c6fa58765f905f290beb9c3d9fc` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt` | `bf616548eca9fda748cabc2534f8e984401c465cfc1e445064e82599ce4f1076` | Exact |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonNavigation.kt` | `4707bb072d2a68811373ab916a3e3e1fbf338273773e592f88bdafa9fdd67213` | Exact |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/ReviewFixesTest.kt` | `a4534b622a2498c0619616d60530aa71af63c5f342a3ac134863f3041be858c9` | Exact |
| `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt` | `7063f1a356fcb10ae47c6b76e4c77274ce2acc26aeb3c006a2cf12d551a16fe5` | Exact |
| `app/src/main/java/com/dasisiheung/android/MainActivity.kt` | `a4d6ee1b819a842e0585479f991baaa9ae745084570b747700a9fed476095ee0` | Exact |
| `app/src/main/java/com/dasisiheung/android/AuthHostLogic.kt` | `50637854e6101f6df11202281d71cb01f15839e392aa897943f373019effb825` | Exact |
| `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt` | `6a3da7e2e3bfbde46aa2d1c8111244680f9ddbf3cf7c9a41d9baeb00ecf40a13` | Exact |
| `app/src/release/java/com/dasisiheung/android/CommonDataModule.kt` | `f036bd4bf28e7d067b7f166ce59e8139e923c926f9bde36fe71d56e1ef0c1567` | Exact |
| `app/src/debug/java/com/dasisiheung/android/CommonPreviewActivity.kt` | `77da7adf7eb43a5f41bf71aa47067007a3e183ed82c0ed1f10669b2ef120083e` | Exact |
| `app/src/main/AndroidManifest.xml` | `4948ecc1e0e5690491149b967d1f926fcdc34a34bac765ddd46105bd365a649e` | Exact |
| `app/src/debug/AndroidManifest.xml` | `7042b5c248aac358579d8e05740e2cd1631d0b4904b3d1c629f510bcafed4747` | Exact |

### 3.3 `test` Worktree (`/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android`) — Rev 2 & Frozen Rev 3 Hashes

During inspection, the `test` worktree advanced from Revision 2 (`host-hashes-rev2.txt`) to frozen Revision 3 (`host-hashes-rev3.txt`, recorded in `test-host-integration.md:52-65` to resolve Codex H3/H4). Both sets were verified:

| File (relative to `test` worktree `app/src/`) | Rev 2 SHA-256 (`.cache/host-integration/host-hashes-rev2.txt`) | Live / Frozen Rev 3 SHA-256 (`.cache/host-integration/host-hashes-rev3.txt`) |
| --- | --- | --- |
| `debug/java/com/dasisiheung/android/ProviderCombinedHost.kt` | `89dabb7b1ca9204326d24f79b2236e57bb080609241ad6c4342f7aac9684dc9c` | `e027e5e77dc2f0d07351b0ffd6ba7afa9d677b35ec8ac734d2f0aeed5aa15804` |
| `debug/java/com/dasisiheung/android/ProviderHostLogic.kt` | `03f5c48477b7d2a13aff797b2af467f3a00f98d8555bcc90204e12a47bccbe42` | `e8421c26e77120a389675f2b131e92c0a4c327f80b11d7930a2e1c362fa2f155` |
| `debug/java/com/dasisiheung/android/ProviderPreviewActivity.kt` | `e73f8228cc55095d51577ea201bea9fa2a4ed14a0e6534ff37e41261a6cd074d` | `44c637fd1ec64e357ccd438d11d81396f33c01b5876cf0a43d08e2a5bd614d99` |
| `debug/java/com/dasisiheung/android/SignOutReceipts.kt` | *(added in Rev 3)* | `aaeb5c1fd360c15cb2717260623d6f9503bf3f8642a9abbc52255b989f79606d` |
| `debug/java/com/dasisiheung/android/CommonDataModule.kt` | `6a3da7e2e3bfbde46aa2d1c8111244680f9ddbf3cf7c9a41d9baeb00ecf40a13` | `fe4df0559068cf86487143321b266503bfc9dbc7cc79c619ff555c4b042fa23e` |
| `testDebug/java/com/dasisiheung/android/ProviderHostLogicTest.kt` | `16d3eead9a21954fa319a14b3af774835ef06186dea9392143d00acc5884df98` | `b93c25ec016af12b24fb323c333a008fd848bc40b12e6bf1bff408f7d0e47582` |
| `release/java/com/dasisiheung/android/CommonDataModule.kt` | `f036bd4bf28e7d067b7f166ce59e8139e923c926f9bde36fe71d56e1ef0c1567` | `f036bd4bf28e7d067b7f166ce59e8139e923c926f9bde36fe71d56e1ef0c1567` |
| `main/AndroidManifest.xml` | `4948ecc1e0e5690491149b967d1f926fcdc34a34bac765ddd46105bd365a649e` | `4948ecc1e0e5690491149b967d1f926fcdc34a34bac765ddd46105bd365a649e` |
| `debug/AndroidManifest.xml` | `836d07b610cf72d90db707851294753db1d535fdec7d1598f416130548021184` | `836d07b610cf72d90db707851294753db1d535fdec7d1598f416130548021184` |

---

## 4. Security Findings

### [AF-1] Medium — Plaintext current and new passwords persisted in saved-instance-state `Bundle` via `rememberSaveable`

- **Severity**: Medium
- **Location**: `feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt:95-96`
- **Failure Scenario**:
  `AccountInfoContent` stores the user's current password (`현재 비밀번호`) and new password (`새 비밀번호`) using `rememberSaveable`:
  ```kotlin
  var current by rememberSaveable { mutableStateOf("") }
  var new by rememberSaveable { mutableStateOf("") }
  ```
  When the user backgrounds the app, locks the screen, or rotates the device while on `AccountInfoScreen` (or while `AccountInfoScreen` remains on the navigation back stack), Compose's `SaveableStateRegistry` serializes `current` and `new` in cleartext into the Activity/Navigation `Bundle` and transmits them over Binder IPC to `system_server` (`ActivityTaskManagerService`). By contrast, `SignupViewModel` (`feature-auth/.../Signup.kt:130-134, 143`) explicitly omits `password` and `confirm` from `SavedStateHandle` so credentials never leave process memory.
- **Recommended Fix**:
  Replace `rememberSaveable` with `remember` for `current` and `new` in `AccountScreens.kt:95-96` (`var current by remember { mutableStateOf("") }` and `var new by remember { mutableStateOf("") }`), keeping `confirmWithdraw` on `rememberSaveable` if desired. Add a unit/source check confirming password fields are not saved in `SavedStateHandle`/`rememberSaveable`.

### [AF-2] Low — `MyProfile` and `PhoneChangeState` `data class` `toString()` methods do not redact PII or OTP codes

- **Severity**: Low
- **Location**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt:6-18` (`MyProfile`)
  - `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:231-239` (`PhoneChangeState`)
- **Failure Scenario**:
  `MyProfile` (containing `name`, `nickname`, `intro`, `loginId`, `maskedPhone`) and `PhoneChangeState` (containing the unmasked 11-digit `phone` and 6-digit verification `code`) are Kotlin `data class`es with synthesized `toString()` implementations. Any exception message, debug state logger, or test failure printing `MyProfile` or `PhoneChangeState` will output user PII and active 6-digit OTP codes in cleartext. Other auth/provider models in this repository (`SignupState` at `Signup.kt:106` and the DTOs in `RemoteProviderSpaces.kt:33, 38, 47, 63`) explicitly override `toString()` to redact credentials and PII.
- **Recommended Fix**:
  Override `toString()` on `MyProfile` (e.g., `override fun toString() = "MyProfile(role=$role, hasConfirmedReservation=$hasConfirmedReservation)"`) and `PhoneChangeState` (e.g., `override fun toString() = "PhoneChangeState(codeSent=$codeSent, busy=$busy, hasError=${error != null})"`).

### [AF-3] Low — `ChatListViewModel`, `MyReportsViewModel`, `BlockedUsersViewModel` and non-account debug fixtures do not observe `SessionSnapshot` for scope invalidation

- **Severity**: Low
- **Location**:
  - `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:82-93, 311-327`
  - `core-data/src/main/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt:91-97, 117-180`
  - `app/src/debug/java/com/dasisiheung/android/CommonPreviewActivity.kt:65-121`
- **Failure Scenario**:
  1. `ChatListViewModel` (`line 89`), `MyReportsViewModel` (`line 314`), and `BlockedUsersViewModel` (`line 321`) fetch data once in `init` and do not observe `AuthenticatedSession.snapshot`. In `ProviderCombinedHost` (`ProviderCombinedHost.kt:81-87`), this is mitigated because any change in `SessionSnapshot` causes `destinationFor` to `popUpTo(0) { inclusive = true }`, destroying all back-stack entries and ViewModels. However, in `CommonPreviewActivity` (or in a future production host if back-stack entries are ever retained across an identity change), changing `FixtureAuthenticatedSession` externally leaves an already-created `ChatListViewModel` holding the previous identity's `LoadState.Loaded` list.
  2. In debug preview, `FakeNotificationSettingsRepository` (`FakeCommonRepositories.kt:91-97`) and `FakeSupportRepository.blocked` (`FakeCommonRepositories.kt:118`) are process-wide singletons in debug `CommonDataModule` that are not keyed by `SessionSnapshot.scope`.
- **Recommended Fix**:
  When wiring real repositories or mounting `commonGraph` in a production host, require the host to clear/recreate the `commonGraph` back stack on every `SessionSnapshot` change (as `ProviderCombinedHost` does), or have `ChatListViewModel`, `MyReportsViewModel`, and `BlockedUsersViewModel` collect `session.snapshot` (via `flatMapLatest` / `collectLatest`) so any change in `SessionSnapshot` cancels in-flight loads and resets state when `role == null`.

### [AF-4] Low / Informational — `ReceiptingSession` in `test` host Rev 3 reads `delegate.snapshot.value` in a second step after CAS (`SignOutReceipts.kt:29-30`), and debug fixture classes live in `core-data/src/main`

- **Severity**: Low / Informational
- **Location**:
  - `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/app/src/debug/java/com/dasisiheung/android/SignOutReceipts.kt:29-30` (read-only `test` worktree)
  - `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonSession.kt:54-67` & `FakeCommonRepositories.kt:22-184`
- **Failure Scenario**:
  1. In `SignOutReceipts.kt:29-30` (`test` worktree Rev 3), `ReceiptingSession.signOut(expected)` runs:
     ```kotlin
     delegate.signOut(expected).also { if (it is SignOutOutcome.Done) receipts.record(expected, delegate.snapshot.value) }
     ```
     While `delegate.signOut(expected)` performs an atomic compare-and-set from `expected` to `SessionSnapshot(null, expected.scope + 1)`, reading `delegate.snapshot.value` afterward is a second non-atomic read that relies on single-threaded (main-thread) callers. If a concurrent thread called `setRole` between the CAS and `delegate.snapshot.value`, `receipts.record` would pair `expected` with the concurrent identity's snapshot.
  2. In `common`, `FixtureAuthenticatedSession` and `Fake*Repository` live in `core-data/src/main` rather than a debug/test source set. Although `app/src/release/java/com/dasisiheung/android/CommonDataModule.kt` binds only `Pending*` classes, keeping fixture classes on the `main` compilation classpath of `:core-data` means any future release module depending on `:core-data` could accidentally reference them unless caught by review or lint.
- **Recommended Fix**:
  1. In `SignOutReceipts.kt` (or when designing the real `AuthenticatedSession` adapter), either compute the deterministic post-sign-out snapshot `SessionSnapshot(null, expected.scope + 1)` directly (or carry the resulting `SessionSnapshot` inside `SignOutOutcome.Done(after)` returned by the atomic CAS) rather than re-reading `delegate.snapshot.value`.
  2. Consider moving `FixtureAuthenticatedSession` and `Fake*Repository` out of `core-data/src/main` (or marking them with an explicit `@VisibleForTesting` / debug-only opt-in annotation) in a future cleanup task.

---

## 5. Detailed Audit by Requested Area

### (A) Auth/Session Seam & DI Separation
- **`CommonSession.kt` (`e0f66d43...`)**:
  - `SessionSnapshot(val role: AccountRole?, val scope: Long)` (`line 23`) guarantees that `role` and `scope` update atomically in a single `StateFlow` emission.
  - `FixtureAuthenticatedSession.setRole` (`line 59`) increments `scope` on every call (`state.update { SessionSnapshot(role, it.scope + 1) }`), distinguishing two consecutive sessions even when they share the same `AccountRole`.
  - `FixtureAuthenticatedSession.signOut(expected)` (`lines 61-67`) uses a CAS loop (`state.compareAndSet(current, SessionSnapshot(null, current.scope + 1))`) and returns `SignOutOutcome.Stale` whenever `current != expected || current.role == null`.
  - `PendingAuthenticatedSession` (`lines 47-51`) holds `SessionSnapshot(null, 0L)` and returns `SignOutOutcome.Unavailable`.
- **`PendingCommonRepositories.kt` (`ac34f405...`) & Release vs. Debug `CommonDataModule.kt`**:
  - `app/src/release/java/com/dasisiheung/android/CommonDataModule.kt` (`f036bd4b...`) binds only `PendingAuthenticatedSession` and the five `Pending*Repository` classes. Every write throws `PendingBackendException`, `withdraw()` returns `WithdrawResult.Unavailable`, and `logout()` delegates to `PendingAuthenticatedSession.signOut()` (`Unavailable`).
  - `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt` (`6a3da7e2...` in `common`, `fe4df055...` in `test`) is confined to the `debug` source set.
- **`FakeCommonRepositories.kt` (`720f4321...`) & `CommonSessionLogic.kt` (`ea93f541...`)**:
  - `FakeAccountRepository.profile` (`lines 28-33`) combines `session.snapshot` and `edits`, returning `blankProfile(null)` when signed out and applying `edits` only when `it.scope == snap.scope`.
  - `FakeAccountRepository.scoped`, `withdraw`, and `logout` (`lines 51-88`) capture `val snap = session.snapshot.value` before `delay(FAKE_LATENCY)` and verify/CAS against `snap` after latency, preventing delayed mutations or logouts from affecting a newer identity.
  - `signOutThen` (`CommonSessionLogic.kt:22-32`) invokes `then()` only when `outcome == SignOutOutcome.Done`, and `SettingsViewModel.logout` (`CommonViewModels.kt:147-152`) invokes `onUnavailable()` only when `outcome is SignOutOutcome.Unavailable` (treating `Stale` as a silent no-op).
- **`AuthHostLogic.kt` (`50637854...`) & `MainActivity.kt` (`a4d6ee1b...`)**:
  - `MainActivity` mounts only `AuthNavHost` (`Routes.ROLE`, `Routes.EMAIL`, `Routes.SIGNUP`) after `StartupRole.Known`. `authRole(null)` returns `null` (never defaulting to a role), and `SignupRoute` redirects to `Routes.ROLE` if `role == null` (`MainActivity.kt:130-133`).

### (B) Test Debug Combined Host Account Isolation & Exported Component Safety
- **Manifest & Exported Component Boundary (`app/src/main/AndroidManifest.xml`, `app/src/debug/AndroidManifest.xml`)**:
  - `app/src/main/AndroidManifest.xml` (`4948ecc1...`) exports only `.MainActivity` and uses default HTTPS network security.
  - `app/src/debug/AndroidManifest.xml` (`836d07b6...` in `test`, `7042b5c2...` in `common`) declares `ProviderPreviewActivity`, `ProviderTestLauncher` (in `test`), `CommonPreviewActivity`, `ServerCheckActivity`, and `MapCheckActivity` strictly in the `debug` source set. None of these activities parse untrusted `Intent` extras or external URIs.
- **Host Account Isolation (`ProviderPreviewActivity.kt`, `ProviderCombinedHost.kt`, `ProviderHostLogic.kt`, `SignOutReceipts.kt`)**:
  - **H1 (`PreviewOwnership` & `ProcessEpoch`, `ProviderHostLogic.kt:181-207`, `ProviderPreviewActivity.kt:37-67`)**: Each `ProviderPreviewActivity` instance records the exact `SessionSnapshot` it acquired, tags saved state with `ProcessEpoch.id` (`System.nanoTime()`) so tokens from a dead process are ignored on restore, and on `isFinishing` calls `session.signOut(token)` via atomic CAS so finishing an older activity never signs out a newer identity.
  - **H2 (`Origin`, `OriginGuard`, `renderable`, `ProviderHostLogic.kt:54-98`, `ProviderCombinedHost.kt:84-109`)**: Provider-bound callbacks are bound to `Origin(SessionSnapshot(PROVIDER, providerScope), providerEntry.id)` and checked at delivery time against `currentSession()` and `nav.getBackStackEntry(HostRoutes.PROVIDER).id`. While `gate` and stack disagree (`!renderable(gate, route, providerScope)`), the host renders an empty `Box` until `LaunchedEffect` `popUpTo(0) { inclusive = true }` completes.
  - **H3 & H4 (`SessionPort.guardFor(rendered, null)`, `SignOutReceipts`, `ReceiptingSession`, `ProviderCombinedHost.kt:141-163`, `ProviderHostLogic.kt:88-107`, `SignOutReceipts.kt:14-31`)**: In frozen Revision 3, `SIGNED_OUT` and `MISMATCH` gate screens key `remember(entry.id, rendered)` on `rendered = session.value` (fixing H3), and `providerNavigator.toLogin` validates completion via `guard.runAfterSignOut(role, receipts, toLogin)` against `ReceiptingSession` (fixing H4; see **[AF-4]** for the single-thread read note).

### (C) PII / Credentials Handling in Profile, Phone, and Password Flows
- **Password Change (`AccountScreens.kt:95-170`, `CommonViewModels.kt:184-197`)**:
  - UI masks password inputs with `PasswordVisualTransformation()` and `KeyboardType.Password`, and clears `current` and `new` on `PasswordChanged` (`AccountScreens.kt:108-109`).
  - **Defect found**: `current` and `new` use `rememberSaveable` at `AccountScreens.kt:95-96` (see **[AF-1] Medium**).
- **Phone Change (`AccountScreens.kt:269-336`, `CommonViewModels.kt:231-278`)**:
  - `onPhone` and `onCode` filter to digits and cap length at 11 and 6 characters (`CommonViewModels.kt:247-248`).
  - `requestCode` sets `codeSent = true` and invokes `onSent(resend)` only when `attempt { account.requestPhoneCode(...) }.isSuccess` is true, and always clears `busy` in `finally` (Codex F3 verified).
  - `PhoneChangeState` and `MyProfile` lack custom `toString()` redaction (see **[AF-2] Low**).
- **Cache Clearing (`CommonViewModels.kt:135-144`)**:
  - `refreshCache()` and `clearCache()` operate strictly within `context.cacheDir` on `Dispatchers.IO`.

### (D) Photo Picker URI & `BitmapFactory` Decoding Safety
- **URI Scope (`ReportAndSystemScreens.kt:162-172`, `SupportScreens.kt:244-256`)**:
  - Uses `ActivityResultContracts.PickMultipleVisualMedia` with `ImageOnly`, capped at `PHOTO_MAX = 10` per tab (`PhotoRecordViewModel.add`, `CommonViewModels.kt:425-428`) and `INQUIRY_PHOTO_MAX = 3` (`SupportScreens.kt:246`).
  - No `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` permissions, no `takePersistableUriPermission`, and no URI logging or persistence.
- **Bounded Decode (`ThumbnailSizing.kt:1-26`, `ReportAndSystemScreens.kt:416-458`)**:
  - `thumbnailSampleSize` rejects non-positive dimensions/targets and source edges `> 100,000`, and doubles `sample` using ceiling-rounded `Long` arithmetic (`scaled(n, sample)`) until both pixel count (`<= 400,000`) and long edge (`<= 2,048`) are within budget.
  - `decodeThumbnail` guards concurrent decodes with `Semaphore(2)`, closes both streams with `.use`, checks `ensureActive()`, rethrows `CancellationException`, and enforces `decodedWithinBudget(bitmap.width, bitmap.height)` on the returned `Bitmap` (`line 434`), calling `bitmap.recycle()` and returning `null` if a codec ever exceeds budget.

### (E) Consent / Legal & Withdrawal Copy Safety
- **Signup Consent (`Signup.kt:176-191, 308-316`, `MainActivity.kt:134-141`, `AuthHostLogic.kt:1-17`)**:
  - `MainActivity` does not pass `onViewTerm`, and `AuthHostLogic` contains no legal document route mapping. Tapping "보기" in `SignupRoute` shows the built-in unavailable dialog (`"약관 본문은 운영 문서가 확정되면 이곳에 보여 드려요."`).
- **Settings Legal Viewer & Licenses (`SupportScreens.kt:399-468`)**:
  - `CommonDoc` (`Terms`, `Privacy`, `Location`) has `sections = emptyList()` and renders `DOCUMENT_UNAVAILABLE_NOTICE` (`line 415`).
  - `LicenseDetailScreen` launches `Intent.ACTION_VIEW` only for static HTTPS constants in `LicenseKind` (`https://www.apache.org/licenses/LICENSE-2.0`, `https://developers.kakao.com`).
- **Withdrawal Copy & Flow (`AccountScreens.kt:113-125, 172-215`, `CommonViewModels.kt:199-204`, `CommonSessionLogic.kt:51-55`)**:
  - `WITHDRAW_ROW_SUBTITLE`, `WITHDRAW_CONFIRM_MESSAGE`, and the `Withdrawn` status screen make no retention-period claims.
  - `withdrawEvent` maps `WithdrawResult.Unavailable` and `null` (thrown exceptions) to `AccountUiEvent.WithdrawUnavailable`, displaying `"아직 서버와 연결되지 않았어요. 탈퇴 신청은 접수되지 않았어요."` without navigating to login.

---

## 6. Implementation Handoff (User Explicit Directive: GPT/Codex Direct Fix)

- **User Directive (2026-11-04T11:39+09:00)**: `"수정할거있으면 gpt시켜 이번만 클로드아껴야한다"` — To conserve Claude quota for this round, the user explicitly authorized **GPT / Codex** to apply the small, bounded security fixes directly in `/Users/woojin/orca/workspaces/dasi-siheung-android/common` rather than spawning/resuming a Claude implementation session.
- **Required Fix Scope for `accept` in `common` worktree**:
  1. **[AF-1] (Medium — Blocking for `accept`)**: In `feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt:95-96`, replace `rememberSaveable` with `remember` for `current` and `new` password state variables inside `AccountInfoContent` (and clean up any unused `rememberSaveable` import if applicable).
  2. **[AF-2] (Low — Recommended alongside AF-1)**:
     - In `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt:6-18`, override `MyProfile.toString()` to redact PII (`"MyProfile(role=$role, redacted=true)"`).
     - In `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:231-239`, override `PhoneChangeState.toString()` to redact `phone` and `code` (`"PhoneChangeState(codeSent=$codeSent, verified=$verified, busy=$busy)"`).
  3. After GPT/Codex applies the edit and records the new SHA-256 hashes, return to this **Gemini 4 Argon (High)** session for a quick `## Recheck` append.

---

## 7. Recheck — AF-1 / AF-2 Verification (2026-11-04)

- **Observed Model & Effort**: **Gemini 4 Argon (High)** (`EFFORT LEVEL: 1.00`, `security-critical` routing profile).
- **Worktree & Revision**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `common`, base `HEAD` `652a90d` + uncommitted WIP (AF-1/AF-2 correction applied by GPT/Codex per explicit user directive).
- **Recheck Verdict**: **`accept`**

### 7.1 Verified SHA-256 Digests (AF-1 / AF-2 Correction)

All 5 SHA-256 digests recorded in `docs/orchestration/development-2026-11-04/common-user-integration.md` (§ "New SHA-256 (AF correction, full digests)") were independently recomputed via `shasum -a 256` against the live files in `/Users/woojin/orca/workspaces/dasi-siheung-android/common` and match 100%:

| File | Recorded SHA-256 (`common-user-integration.md`) | Observed SHA-256 (Live File) | Match |
| --- | --- | --- | --- |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/AccountScreens.kt` | `7806e694dce33c48cf359a41828455a2954bcd52e20fe0f704f8582bfdd3decb` | `7806e694dce33c48cf359a41828455a2954bcd52e20fe0f704f8582bfdd3decb` | PASS |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt` | `d378c073c39db918c18063cd0140c1f5392476cf3c5c7c3b79a2a1c62993043b` | `d378c073c39db918c18063cd0140c1f5392476cf3c5c7c3b79a2a1c62993043b` | PASS |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `0b699669f3938927a0554e207cb57f70f1c1801b4add6abe337aec5926ced083` | `0b699669f3938927a0554e207cb57f70f1c1801b4add6abe337aec5926ced083` | PASS |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/MyProfileRedactionTest.kt` | `477d235194e75c6dc176c89d9361f5ada820e0adfd2ea119a2a662c0766e37ab` | `477d235194e75c6dc176c89d9361f5ada820e0adfd2ea119a2a662c0766e37ab` | PASS |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/PhoneChangeStateRedactionTest.kt` | `05cc5c004648696e71126e07fcf8f50d513db786cc50a13eab65cb3bf888b75c` | `05cc5c004648696e71126e07fcf8f50d513db786cc50a13eab65cb3bf888b75c` | PASS |

### 7.2 Per-Finding Resolution Status

| Finding | Initial Severity | Recheck Status | Evidence & Assessment |
| --- | --- | --- | --- |
| **[AF-1]** Plaintext `current` and `new` passwords in `rememberSaveable` | Medium | **RESOLVED** | In `AccountScreens.kt:96-97`, `AccountInfoContent` now declares `var current by remember { mutableStateOf("") }` and `var new by remember { mutableStateOf("") }`. Neither password field uses `rememberSaveable` or `SavedStateHandle`, preventing Binder IPC `Bundle` serialization on backgrounding/rotation. `remember` (`line 20`) and `rememberSaveable` (`line 21`) imports are both clean and used appropriately (`rememberSaveable` is retained only for non-password UI state: `confirmWithdraw` at `line 98`, `nickname`/`intro` at `lines 241-242`, and `picking`/`selected` in `DndContent` at `lines 360, 379`). |
| **[AF-2]** Unredacted `toString()` on `MyProfile` and `PhoneChangeState` | Low | **RESOLVED** | `CommonModels.kt:19` overrides `MyProfile.toString()` as `"MyProfile(role=$role, redacted=true)"`, excluding all PII (`name`, `nickname`, `intro`, `loginId`, `region`, `joinedAt`, `maskedPhone`). `CommonViewModels.kt:240` overrides `PhoneChangeState.toString()` as `"PhoneChangeState(codeSent=$codeSent, busy=$busy)"`, excluding `phone`, `code` (6-digit OTP), and `error` strings. Dedicated JUnit tests (`MyProfileRedactionTest.kt:7-23`, `PhoneChangeStateRedactionTest.kt:7-21`) verify redaction across all roles, boolean state combinations, and `.copy(...)` mutations. |
| **[AF-3]** `init`-only fetch in list ViewModels & unscoped non-account debug fakes | Low | **OPEN (Non-blocking follow-up)** | Unchanged, out of scope for this fix round. Mitigated in the `test` combined host (`ProviderCombinedHost.kt:81-87`) by `popUpTo(0) { inclusive = true }` on every `SessionSnapshot` transition; remains a tracked requirement when mounting `commonGraph` in a production host or wiring real repositories. |
| **[AF-4]** Two-step `delegate.snapshot.value` read in `ReceiptingSession.signOut` & `Fake*`/`Fixture*` in `core-data/src/main` | Low / Info | **OPEN (Non-blocking follow-up)** | Unchanged, out of scope for this fix round. Mitigated by main-thread serialization in `ProviderCombinedHost` and `Pending*`-only bindings in release `CommonDataModule.kt`. |

### 7.3 Explicit Evaluation of `verified` Exclusion in `PhoneChangeState.toString()`

- **Context**: Section 6 (`argon-security-review.md:210`) casually wrote `"PhoneChangeState(codeSent=$codeSent, verified=$verified, busy=$busy)"` by analogy with `SignupState`, whereas Section 4 (`argon-security-review.md:111`) referenced the actual fields of `PhoneChangeState(phone, code, codeSent, busy, error)` (`CommonViewModels.kt:231-237`).
- **Assessment**: `PhoneChangeState` does not have a `verified` property because phone verification and change submission occur in a single `account.changePhone(phone, code)` call (`CommonViewModels.kt:272`). Excluding `verified` and outputting `"PhoneChangeState(codeSent=$codeSent, busy=$busy)"` is **correct and approved**:
  1. It avoids fabricating an unused `verified` state property or altering `PhoneChangeViewModel`'s state machine without a product/API requirement.
  2. It completely strips `phone`, `code` (OTP), and `error` (which could echo server-returned input details) from `toString()` output.

### 7.4 Verification Evidence & Residual Risks

- **Checks Reviewed (Read-Only)**:
  - Inspected `.cache/argon-fixes-gradle.log` and JUnit XML reports (`TEST-com.dasisiheung.android.core.data.common.MyProfileRedactionTest.xml` and `TEST-com.dasisiheung.android.feature.common.PhoneChangeStateRedactionTest.xml`).
  - Confirmed `:core-data:testDebugUnitTest` (72 cases, 0 failures, 1 opt-in skip), `:feature-common:testDebugUnitTest` (50 cases, 0 failures), `:feature-common:lintDebug` (0 errors, 1 warning), and `:feature-common:compileReleaseKotlin` succeeded (`BUILD SUCCESSFUL in 25s`).
- **Residual Risks & Unverified Limits**:
  1. **No Runtime Device/Emulator Verification**: Process-death and configuration-change behavior of `AccountInfoContent` was verified statically in source and compilation, not on a live device/emulator (`ADB` / runtime UI tests were not run).
  2. **No Real Backend / Auth Wiring**: Release DI remains fail-closed (`Pending*` bindings). Availability of a Swagger documentation URL (HTTP 200) is not API contract or authentication acceptance evidence.
  3. **Follow-Up Items (`AF-3`, `AF-4`)**: When real backend repositories and the production navigation host are wired, ensure `commonGraph` back-stack entries/ViewModels are invalidated on `SessionSnapshot` transitions (`AF-3`) and keep `Fake*`/`Fixture*` classes out of release bindings (`AF-4`).

### 7.5 Final Recheck Verdict

**`accept`** — **[AF-1]** (Medium) and **[AF-2]** (Low) are cleanly resolved with regression test coverage and zero new security defects introduced.

### 7.6 User-Authorized Live Backend Connectivity & Contract Check (2026-11-04)

Following the user's explicit request (`"연결할수있으면 해서 테스트"`), a read-only live connectivity and OpenAPI schema verification was executed against the documented Cloudtype origin (`https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/`, no write/mutation calls):

1. **Opt-In JUnit Live Ping Test (`SystemRepositoryTest.liveLocalBackend`)**:
   - Executed `:core-data:testDebugUnitTest --tests "com.dasisiheung.android.core.data.SystemRepositoryTest"` with `DASI_LIVE_BACKEND=https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/`.
   - Result: **4 tests run, 0 skipped, 0 failures, 0 errors** (`liveLocalBackend` passed in `0.282s`; JUnit report `.cache/build/core-data/test-results/testDebugUnitTest/TEST-com.dasisiheung.android.core.data.SystemRepositoryTest.xml`).
2. **Read-Only Endpoint & Unauthenticated Guard Verification**:
   - `GET /api/v1/system/ping` → HTTP 200 `{"success":true,"data":{"status":"OK","serverTime":"2026-11-04T11:52:18.408065837+09:00"}}`.
   - `GET /api/v1/options` → HTTP 200 `{"success":true,"data":{...}}` containing all 7 option arrays required by `Options.kt` (`signupRoles`, `regions`, `activityTypes`, `facilities`, `buildingUses`, `commercialThemes`, `usePurposes`) plus additional server option lists ignored safely by `Json { ignoreUnknownKeys = true }`.
   - `GET /api/v1/members/me` (unauthenticated) → HTTP 401 `{"success":false,"error":{"code":"UNAUTHORIZED","message":"인증이 필요합니다."}}`.
   - `GET /api/v1/provider/spaces` (unauthenticated) → HTTP 401 `{"success":false,"error":{"code":"UNAUTHORIZED","message":"인증이 필요합니다."}}`.
3. **Live `/v3/api-docs` Schema Alignment**:
   - Live OpenAPI 3.1.0 specification confirms deployed schemas for `SignupRequest`, `LoginRequest`, `TokenResponse`, `MyProfileResponse`, `UpdateProfileRequest`, `ChangePasswordRequest`, `WithdrawRequest`, and `ProviderSpaceSummaryResponse`, matching the DTO contracts in `RemoteAccounts.kt` and `RemoteProviderSpaces.kt`.
4. **Emulator Note**:
   - Per `docs/orchestration/development-2026-11-04/user-common-provider/plan.md` and `latest-apk-terra-qa.md`, `emulator-5556` is exclusively leased to the `test` worktree Terra QA session; no ADB/emulator commands were run from this `common` session to preserve the single-controller device lease.
