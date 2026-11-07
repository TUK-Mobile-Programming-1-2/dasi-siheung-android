# Independent Argon Security Review — PR #33 (`fix(auth): release 산출물에서 시연 계정 선택기와 자격증명 제거`)

- **Review Task / Dispatch**: `task_02302ef583ed` / `ctx_bc05ee9b7def`
- **Target PR**: `https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/pull/33` (`common` → `test`)
- **Base Commit (`origin/test`)**: `dfc7ccca834c33bebb351fd09c84880f153126ce` (`dfc7ccc`)
- **Reviewed Commit (`HEAD` on `common`)**: `8c1558755c4b81efa2485697a50cef5485b41aa0` (`8c15587`)
- **Worktree**: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (branch `common`)
- **Observed Model & Effort**: **Gemini 4 Argon, high** (`gemini-4-argon-high`, effort `1.00` / High), active capacity verified in the existing `common` Argon session (`term_76ec4eff-c5f6-4e54-9331-d631853d4deb`).
- **Reviewer Independence**: Reviewed independently by Antigravity (`term_76ec4eff-c5f6-4e54-9331-d631853d4deb`). I am **not** the author of PR #33 (`dldnwls07` / Claude Opus 5.5).
- **Verdict**: **ACCEPT** — The core security claim of PR #33 holds: `release` builds and the rebuilt `app-release.apk` contain **zero** demo account selector UI, **zero** demo emails/names/labels, **`0` occurrences** of the demo password, and **`0` references** to `DemoAccounts` / `DemoAccount` across all 451 files in the APK, while `debug` retains the full demo selector flow. Two non-blocking Low findings (`[LOW-1]` guard test scope and `[LOW-2]` CI release-compile coverage) and two pre-existing limits (`[MEDIUM-PRE-1]` and `[LOW-PRE-2]`) are documented below.

---

## 1. Six-Point Verification Results

### 1.1 Source Sets & Variant / Dependency / Build-Type Reachability
- **Commit `8c1558755c4b81efa2485697a50cef5485b41aa0` file delta (5 files)**:
  1. `core-data/src/main/java/com/dasisiheung/android/core/data/DemoAccounts.kt` → renamed 100% to `core-data/src/debug/java/com/dasisiheung/android/core/data/DemoAccounts.kt`
  2. `core-data/src/test/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt` → renamed to `core-data/src/testDebug/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt` (+ `demoAccountsStayOutOfMainSources` test added)
  3. `feature-auth/src/debug/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt` (added, 73 lines)
  4. `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt` (added, 10 lines, empty `= Unit` functions)
  5. `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt` (modified: removed `import com.dasisiheung.android.core.data.DemoAccounts`, `DemoAccounts.findByEmail`, and inline `DemoAccountSelector`, replacing them with calls to `DemoAccountSelector` and `DemoAccountSummary`)
- **Exhaustive scan across all 6 modules (`app`, `core-data`, `core-ui`, `feature-auth`, `feature-common`, `feature-provider`)**:
  - **`src/main` and `src/release` in all 6 modules**: **0 files** match the demo password, `DemoAccounts`, `DemoAccount(`, `DEFAULT_PASSWORD`, `demo.dasisiheung.com`, any of the 7 demo member names (`김정왕`, `박배곧`, `이거북`, `최팝업`, `정전시`, `한클래스`, `오체험`), `"시연 계정 빠른 선택"`, `"선택된 시연 계정:"`, or `"TEST_ACCOUNTS"`.
  - **`src/debug` and `src/testDebug`**: Matches exist only in `core-data/src/debug/java/com/dasisiheung/android/core/data/DemoAccounts.kt` (1 occurrence of the demo password), `feature-auth/src/debug/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt` (0 literal occurrences; references `DemoAccounts.DEFAULT_PASSWORD`), and `core-data/src/testDebug/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt` (1 occurrence of the demo password).
- **Variant matching, dependency configuration, custom build types, and test fixtures**:
  - Inspected `build.gradle.kts`, `settings.gradle.kts`, `app/build.gradle.kts`, `core-data/build.gradle.kts`, `core-ui/build.gradle.kts`, `feature-auth/build.gradle.kts`, `feature-common/build.gradle.kts`, and `feature-provider/build.gradle.kts`.
  - Only the two standard Android build types (`debug` and `release`) exist. There are **no** custom build types, **no** `matchingFallbacks`, **no** `productFlavors`, **no** `testFixtures` enabled, and **no** `debugImplementation` leakage into `release`.
  - When `:app:assembleRelease` runs, AGP variant-aware resolution selects the `release` variant of `:core-data` (`core-data/src/main` only) and the `release` variant of `:feature-auth` (`feature-auth/src/main` + `feature-auth/src/release`). `core-data/src/debug` and `feature-auth/src/debug` are completely excluded from compilation and packaging.

---

### 1.2 Release & Debug APK Artifact Inspection (Across Every ZIP Entry)
- **Provenance check & clean rebuild**:
  - The pre-existing APKs in `.cache/build/app/outputs/apk/` had `mtime = 2026-11-07T16:23:58` (`debug`, SHA-256 `2573f4a38988dfb6c2d9f1a1b3c05ab737bb72d3220bff88a4320df0145a3e8b`) and `mtime = 2026-11-07T16:24:00` (`release`, SHA-256 `8161236da6df87d79a5cdb5131ebfcc55069a2a2aa7e7da2eb3394faeea3db97`), built ~2 minutes before `git commit` (`16:25:56`).
  - To guarantee 100% provenance against exact commit `8c1558755c4b81efa2485697a50cef5485b41aa0`, I executed `zsh .cache/tmp/g.sh :app:assembleDebug :app:assembleRelease --rerun-tasks` (`BUILD SUCCESSFUL`) and scanned both the pre-existing and freshly rebuilt APKs (`release` rebuilt SHA-256: `1831f3411b49a2db8f148f92f8ef78329f3d787ada38985743dba072551d52f7`, size `48,901,691` bytes, 451 zip entries; `debug` rebuilt size `53,568,252` bytes, 464 zip entries).
- **Full-archive scan across every file in the APK (all `.dex` files, `resources.arsc`, `AndroidManifest.xml`, `res/**`, `assets/**`, `META-INF/**`, in both UTF-8 and UTF-16LE encodings)**:

| Search Target | `app-debug.apk` (464 files, positive control) | `app-release.apk` (451 files) |
| --- | --- | --- |
| The demo password value | **2 files** (`classes4.dex`: 1, `classes6.dex`: 1 — `const val` inlined into `feature-auth` + defined in `core-data`) | **0 files** |
| `DemoAccounts` class/symbol | **2 files** (`classes4.dex`: 1, `classes6.dex`: 9) | **0 files** |
| `Lcom/dasisiheung/android/core/data/DemoAccount;` | **2 files** (`classes4.dex`, `classes6.dex`) | **0 files** |
| `DEFAULT_PASSWORD` symbol | **1 file** (`classes6.dex`: 1) | **0 files** |
| `demo.dasisiheung.com` (and all 7 demo emails `provider1..3`, `user1..4`) | **1 file** (`classes6.dex`: 7 email occurrences) | **0 files** |
| Demo member names (`김정왕`, `박배곧`, `이거북`, `최팝업`, `정전시`, `한클래스`, `오체험`) | **1 file** (`classes6.dex`: 1 each) | **0 files** |
| Selector label `"시연 계정 빠른 선택"` | **1 file** (`classes4.dex`: 1) | **0 files** |
| Summary label `"선택된 시연 계정:"` | **1 file** (`classes4.dex`: 1) | **0 files** |
| `"TEST_ACCOUNTS"` string | **1 file** (`classes4.dex`: 1) | **0 files** |
| `DemoLoginSectionKt` (`DemoAccountSelector` / `DemoAccountSummary`) | **1 file** (`classes4.dex`) | **1 file** (`classes2.dex` — empty `= Unit` functions only) |

*(Note: In `app-release.apk` `classes2.dex`, the substring `"DemoAccount"` appears 8 times solely as part of the empty function names `DemoAccountSelector`, `DemoAccountSelector$lambda$0`, `DemoAccountSummary`, and `DemoAccountSummary$lambda$0`; the data class `DemoAccount` and object `DemoAccounts` have **0** occurrences.)*

---

### 1.3 Guard Test `demoAccountsStayOutOfMainSources` (`core-data/src/testDebug/.../DemoAccountsTest.kt:14-20`)
- **Can it fail for real?**
  - **Yes.** It asserts `it.isDirectory` on `File("src/main")` and `File("../feature-auth/src/main")` (preventing a false pass if run from an unexpected working directory) and fails if any `.kt` file in those two trees contains `"DemoAccounts"`.
- **Does CI run it?**
  - **Yes.** `.github/workflows/android-ci.yml:38` runs `./gradlew testDebugUnitTest --continue` on push and pull_request to `main`, `test`, `common`, and `provider`, which executes `:core-data:testDebugUnitTest` (confirmed in `.cache/build/core-data/test-results/testDebugUnitTest/TEST-com.dasisiheung.android.core.data.DemoAccountsTest.xml`: 4 tests, 0 failures).
- **What does it miss?**
  - See Finding **`[LOW-1]`** below: it does not scan `src/release` directories (such as `feature-auth/src/release` or `core-data/src/release`), does not scan the other 4 modules (`app`, `feature-common`, `feature-provider`, `core-ui`), and only checks for the identifier `"DemoAccounts"` rather than `DEFAULT_PASSWORD`, `@demo.dasisiheung.com`, the demo password value, or XML resources.

---

### 1.4 Debug vs. Release `DemoLoginSection.kt`, `SavedStateHandle`, and Logging
- **Signature parity**:
  - `feature-auth/src/debug/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt:29, 69` and `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt:7, 10` have identical package (`com.dasisiheung.android.feature.auth`), visibility (`internal`), `@Composable` annotations, function names (`DemoAccountSelector`, `DemoAccountSummary`), and parameter lists.
- **State & `SavedStateHandle` after a chip tap**:
  - Tapping a chip in debug (`DemoLoginSection.kt:52-53`) calls `onEmail(account.email)` and `onPassword(DemoAccounts.DEFAULT_PASSWORD)`, which map to `EmailLoginViewModel::onEmail` and `EmailLoginViewModel::onPassword` (`AuthScreens.kt:234`).
  - In `EmailLoginViewModel` (`AuthViewModels.kt:268-283`), `onEmail` writes `saved[KEY_EMAIL] = email` (`SavedStateHandle`), whereas `onPassword` updates **only** the in-memory `MutableStateFlow<EmailLoginState>` (`_state.update { it.copy(password = v, ...) }`). No password key exists in `SavedStateHandle`, and `password` is cleared from memory (`password = ""`) immediately on `AuthResult.Success` (`AuthViewModels.kt:304`).
- **Logging & `toString()`**:
  - `EmailLoginState.toString()` (`AuthViewModels.kt:258`) is overridden to `"EmailLoginState(submitting=$submitting)"`, redacting both `email` and `password`.
  - `DemoAccount` (`DemoAccounts.kt:7-13`) does not have a password field (`DEFAULT_PASSWORD` is a constant on `object DemoAccounts`), and there are no `Log.*` or `println` calls in `DemoAccounts.kt`, `DemoLoginSection.kt`, `AuthScreens.kt`, or `AuthViewModels.kt`.

---

### 1.5 Login Flow & Banner Regression Check
- In `EmailLoginScreen` (`AuthScreens.kt:247-260`):
  - `DemoAccountSelector(s.email, s.submitting, onEmail, onPassword)` and `DemoAccountSummary(s.email)` are no-ops (`= Unit`) in `release`, emitting zero Compose layout nodes into `AuthScaffold`'s `Column(verticalArrangement = Arrangement.spacedBy(16.dp))`, so no extra `16.dp` spacing gap is introduced in `release`.
  - Banner precedence on line 255 (`(s.message ?: ACCOUNT_WITHDRAWN_MESSAGE.takeIf { accountWithdrawn } ?: SESSION_EXPIRED_MESSAGE.takeIf { sessionExpired })?.let { DsFakeDataBanner(it) }`) and `if (s.demo) DsFakeDataBanner(DEMO_AUTH_NOTICE)` on line 257 are untouched and behave identically to before.

---

### 1.6 Accuracy & Completeness of Limits Stated in PR #33 Body
- **Accurate in PR body**:
  1. The APK occurrence table in the PR body matches our independent ZIP scan across every entry of `app-debug.apk` and `app-release.apk`.
  2. Pre-PR release APKs built after commit `b3d5a33` (and stale `app/build/outputs/apk/debug/app-debug.apk` from Nov 5 in the local workspace) still contain the demo password in `classes4.dex` and `classes6.dex`.
  3. The demo password remains in git history (introduced in commit `b3d5a33`), `docs/integration/TEST_ACCOUNTS.md` (2 occurrences), `core-data/src/debug/.../DemoAccounts.kt` (1 occurrence), and `core-data/src/testDebug/.../DemoAccountsTest.kt` (1 occurrence).
  4. `app/build.gradle.kts:30-33` still has `isMinifyEnabled = false` and `signingConfig = signingConfigs.getByName("debug")`.
- **Completeness notes to keep in mind (documented in `[LOW-2]` and `[MEDIUM-PRE-1]` below)**:
  1. The PR body does not mention that GitHub Actions CI (`.github/workflows/android-ci.yml:62-68`) uploads `app-debug.apk` (which contains the demo password) as a build artifact (`retention-days: 14`), nor that anyone with read access to the git repository still has the live credentials for the 7 seeded accounts on the deployed Cloudtype backend (`https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app`).
  2. The PR body does not mention that `.github/workflows/android-ci.yml` only builds `debug` (`:app:assembleDebug`) and does not compile `release` (`:app:assembleRelease`), so future signature drift between `src/debug/.../DemoLoginSection.kt` and `src/release/.../DemoLoginSection.kt` would not be caught by CI.

---

## 2. Prioritized Findings

### [LOW-1] Guard test `demoAccountsStayOutOfMainSources` does not scan `src/release`, other modules, or non-`DemoAccounts` credential literals
- **Status**: **New in this PR** (non-blocking test coverage gap in the newly added guard test)
- **File:Line**: `core-data/src/testDebug/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt:14-20`
- **Severity**: Low | **Confidence**: High
- **Concrete Scenario**:
  `demoAccountsStayOutOfMainSources()` only walks `.kt` files in `core-data/src/main` and `../feature-auth/src/main` looking for the substring `"DemoAccounts"`. If a future change:
  1. places `DemoAccounts` or demo credentials inside `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt` (or any `src/release` source set),
  2. references `DemoAccounts` or demo credentials from `app/src/main`, `app/src/release`, `feature-common/src/main`, or `feature-provider/src/main`, or
  3. hardcodes `DemoAccounts.DEFAULT_PASSWORD` (the demo password value) or `@demo.dasisiheung.com` directly without the class name `DemoAccounts`,
  the guard test will still pass while shipping demo credentials in `app-release.apk`.
- **Minimal Fix**:
  Expand `roots` to include `src/main` and `src/release` for all 6 modules (`app`, `core-data`, `core-ui`, `feature-auth`, `feature-common`, `feature-provider`), and assert that no `.kt`, `.java`, or `.xml` file in those roots contains `"DemoAccounts"`, `"DemoAccount("`, `"DEFAULT_PASSWORD"`, `"@demo.dasisiheung.com"`, or `DemoAccounts.DEFAULT_PASSWORD`.

### [LOW-2] GitHub Actions CI does not compile the `release` variant (`src/release/DemoLoginSection.kt`)
- **Status**: **Pre-existing CI configuration interacting with the new `debug`/`release` source-set split in this PR** (non-blocking)
- **File:Line**: `.github/workflows/android-ci.yml:37-45` and `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt:6-10`
- **Severity**: Low | **Confidence**: High
- **Concrete Scenario**:
  `.github/workflows/android-ci.yml` runs `./gradlew testDebugUnitTest --continue`, `./gradlew lintDebug`, and `./gradlew :app:assembleDebug`. Because `DemoLoginSection.kt` is now split between `feature-auth/src/debug` and `feature-auth/src/release`, if a developer modifies the parameter list of `DemoAccountSelector` or `DemoAccountSummary` in `AuthScreens.kt` and `src/debug/.../DemoLoginSection.kt` without updating `src/release/.../DemoLoginSection.kt`, CI will stay green while `:app:assembleRelease` fails to compile.
- **Minimal Fix**:
  Add `./gradlew :app:assembleRelease` (or `:feature-auth:compileReleaseKotlin :app:compileReleaseKotlin`) to `.github/workflows/android-ci.yml`.

### [MEDIUM-PRE-1] Seeded demo credentials for the live Cloudtype backend remain in git history, `docs/`, `src/debug`, and CI `app-debug.apk` artifacts
- **Status**: **Pre-existing** (introduced in `b3d5a33`; partially noted in PR #33 body)
- **File:Line**: `core-data/src/debug/java/com/dasisiheung/android/core/data/DemoAccounts.kt:16-71`, `core-data/src/testDebug/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt:27, 52-83`, `docs/integration/TEST_ACCOUNTS.md:17, 29`, `.github/workflows/android-ci.yml:62-68`
- **Severity**: Medium (Operational / Repository scope, outside release APK) | **Confidence**: High
- **Concrete Scenario**:
  While PR #33 removes the demo password from `app-release.apk`, the demo password still appears in 3 tracked files (`docs/integration/TEST_ACCOUNTS.md` [2], `core-data/src/debug/.../DemoAccounts.kt` [1], `core-data/src/testDebug/.../DemoAccountsTest.kt` [1]), in git commit `b3d5a33`, and in the `app-debug.apk` uploaded by GitHub Actions CI (`retention-days: 14`). Because those 7 accounts are active on the live backend (`DemoAccounts.BACKEND_URL`), anyone with repository or CI artifact access can log into the live server as those demo users/providers.
- **Minimal Fix**:
  Rotate the demo password or disable/remove the seeded demo accounts on the backend before production launch, and inject any local test password via an untracked `.env` / Gradle property rather than committing it in tracked source or docs.

### [LOW-PRE-2] `release` buildType uses the `debug` signing config and `isMinifyEnabled = false`
- **Status**: **Pre-existing** (explicitly noted in PR #33 body)
- **File:Line**: `app/build.gradle.kts:30-33`
- **Severity**: Low (Pre-release configuration) | **Confidence**: High
- **Concrete Scenario**:
  `app/build.gradle.kts` configures `release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") }`. Consequently, `app-release.apk` is signed with the debug key and retains the empty `DemoLoginSectionKt` stub class in `classes2.dex`.
- **Minimal Fix**:
  Configure a release signing key and enable R8 (`isMinifyEnabled = true`) before production distribution.

---

## 3. What Was Actually Run & Read vs. Not Run

### 3.1 Actually Read & Executed
- **Git & PR Verification**:
  - Verified `git rev-parse HEAD` (`8c1558755c4b81efa2485697a50cef5485b41aa0`), `origin/test` (`dfc7ccca834c33bebb351fd09c84880f153126ce`), `git show 8c1558755c4b81efa2485697a50cef5485b41aa0`, `git log --all -S <demo_password> --oneline`, and PR #33 metadata via `gh pr view 33`.
- **Source & Build Configuration Read**:
  - `core-data/src/debug/java/com/dasisiheung/android/core/data/DemoAccounts.kt`
  - `core-data/src/testDebug/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt`
  - `feature-auth/src/debug/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt`
  - `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt`
  - `app/src/debug/java/com/dasisiheung/android/CommonDataModule.kt` and `app/src/release/java/com/dasisiheung/android/CommonDataModule.kt`
  - `build.gradle.kts`, `settings.gradle.kts`, and all 6 module `build.gradle.kts` files (`app`, `core-data`, `core-ui`, `feature-auth`, `feature-common`, `feature-provider`)
  - `.github/workflows/android-ci.yml` and `.cache/tmp/g.sh`
- **Rebuild & Binary/XML Scans Executed**:
  - Scanned all `src/*` directories across all 6 modules for demo symbols, emails, names, labels, and the demo password.
  - Scanned pre-existing `.cache/build/app/outputs/apk/debug/app-debug.apk` and `.cache/build/app/outputs/apk/release/app-release.apk` across all ZIP entries (UTF-8 and UTF-16LE).
  - Executed `zsh .cache/tmp/g.sh :app:assembleDebug :app:assembleRelease --rerun-tasks` (`BUILD SUCCESSFUL`) and re-scanned all 464 entries of the rebuilt `app-debug.apk` and all 451 entries of the rebuilt `app-release.apk`.
  - Inspected `.cache/build/*/test-results/testDebugUnitTest/TEST-*.xml` (572 tests: 571 passed, 1 skipped, 0 failures, 0 errors, including `DemoAccountsTest`: 4 tests passed) and `.cache/build/*/reports/lint-results-debug.xml` (`app`: 0 errors / 14 warnings, `core-data`: 0 errors / 1 warning, `feature-auth`: 0 errors / 0 warnings).

### 3.2 Not Run
- **Device / Emulator Runtime UI**: Not run (no phone or emulator controlled).
- **Live Server Requests / Demo Account Logins**: Not run (`-Dtest.live=true` was not enabled, and no requests were sent to the production/Cloudtype server).

---

## 4. Recheck — 2026-11-07 (Commit `738a276910b675b91c799511b76b53149df1e034`)

- **Recheck Task / Dispatch**: `task_2d5f12600af9` / `ctx_97d7ba0f8ce6`
- **Reviewed Commit (`HEAD` on `common`)**: `738a276910b675b91c799511b76b53149df1e034` (`738a276`, 1 commit on top of `8c1558755c4b81efa2485697a50cef5485b41aa0`)
- **Observed Model & Effort**: **Gemini 4 Argon, high** (`gemini-4-argon-high`, effort `1.00` / High), active capacity verified in the existing `common` Argon session (`term_76ec4eff-c5f6-4e54-9331-d631853d4deb`).
- **Verdict for `738a276910b675b91c799511b76b53149df1e034`**: **ACCEPT** — Both `[LOW-1]` and `[LOW-2]` from the initial review are fully resolved, no new risks were introduced, and the APK contents are unchanged.

### 4.1 Per-Finding Resolution Verification

| Finding | Previous Status (`8c15587`) | New Status (`738a276`) | Verification Evidence |
| --- | --- | --- | --- |
| **`[LOW-1]`** Guard test coverage gap | Open (Low) | **RESOLVED** | `core-data/src/testDebug/java/com/dasisiheung/android/core/data/DemoAccountsTest.kt:15-27` (`demoDataStaysOutOfReleaseSources`) now scans `../$module/src/main` and `../$module/src/release` across all 6 modules (`app`, `core-data`, `core-ui`, `feature-auth`, `feature-common`, `feature-provider`) for `.kt`, `.java`, and `.xml` files containing `"DemoAccounts"`, `"DemoAccount("`, `"DEFAULT_PASSWORD"`, `"demo.dasisiheung.com"`, `DemoAccounts.DEFAULT_PASSWORD` (the demo password), or any of `DemoAccounts.ALL.map { it.name }`. |
| **`[LOW-2]`** Missing `release` compile in CI | Open (Low) | **RESOLVED** | `.github/workflows/android-ci.yml:44-46` adds `- name: release 빌드` (`run: ./gradlew :app:assembleRelease`) after `:app:assembleDebug`, ensuring any signature drift between `src/debug/.../DemoLoginSection.kt` and `src/release/.../DemoLoginSection.kt` breaks CI immediately. |
| **`[MEDIUM-PRE-1]`** Live demo credentials in git history, `docs/`, `src/debug`, and CI debug APK | Pre-existing | Pre-existing (Unchanged, out of PR #33 scope) | Documented in PR #33 limits; requires backend credential rotation / disabling before production launch. |
| **`[LOW-PRE-2]`** `release` signed with debug key & `isMinifyEnabled = false` | Pre-existing | Pre-existing (Unchanged, out of PR #33 scope) | Documented in PR #33 limits; requires production signing config and R8 before release distribution. |

### 4.2 Guard Test & Gradle Input Invalidation Live Verification
1. **Clean execution**: Ran `zsh .cache/tmp/g.sh :core-data:testDebugUnitTest --tests '*DemoAccountsTest'` → `BUILD SUCCESSFUL`.
2. **Planted leak + incremental Gradle input check (without `--rerun-tasks`)**:
   - Appended a temporary comment containing `demo.dasisiheung.com` to `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt` (testing both cross-module `src/release` scanning and the new `inputs.files(...)` registration in `core-data/build.gradle.kts:53-60`).
   - Ran `zsh .cache/tmp/g.sh :core-data:testDebugUnitTest --tests '*DemoAccountsTest'` **without** `--rerun-tasks`.
   - Gradle detected the input change in `feature-auth/src/release`, re-executed `:core-data:testDebugUnitTest`, and failed as expected:
     `DemoAccountsTest > demoDataStaysOutOfReleaseSources FAILED (java.lang.AssertionError at DemoAccountsTest.kt:26)`, exit code `1`.
   - Note: `assertEquals(emptyList<File>(), leaks)` prints only the offending file path, never the matched credential string.
3. **Clean restoration & re-verification**:
   - Restored `feature-auth/src/release/java/com/dasisiheung/android/feature/auth/DemoLoginSection.kt` byte-for-byte (verified SHA-256 `b8e5ae90c727bed9d44fb36f8c9afc1e4491cc9fe02b85fb845fd8cfacf4ee8d`) and re-ran `zsh .cache/tmp/g.sh :core-data:testDebugUnitTest --tests '*DemoAccountsTest'`.
   - `:core-data:testDebugUnitTest` re-executed (`1 executed, 22 up-to-date`) and passed (`BUILD SUCCESSFUL`). Confirmed `git diff` is empty and `git status --short` leaves the worktree exactly as found.

### 4.3 Evaluation of New Gradle Inputs, CI Step, and APK Impact
- **Gradle `Test` task inputs (`core-data/build.gradle.kts:53-60`)**:
  - Scopes `rootProject.fileTree(rootDir)` strictly to `<module>/src/{main,release}/**/*.{kt,java,xml}` across the 6 modules with `PathSensitivity.RELATIVE`. Does not traverse `.git`, `.cache`, `build`, or `.env`, and affects only `Test` task up-to-date checks.
- **CI step (`.github/workflows/android-ci.yml:44-46`)**:
  - Runs `./gradlew :app:assembleRelease`. Neither `-PdasiApiBaseUrl` nor `.env` (`KAKAO_NATIVE_APP_KEY`) is required for `:app:assembleRelease` to succeed in CI because `core-data/build.gradle.kts:12-13` provides a default HTTPS URL and `app/build.gradle.kts:22-27` allows an empty Kakao key when `.env` is absent. No new artifact upload was added.
- **APK impact**:
  - Commit `738a276910b675b91c799511b76b53149df1e034` modifies only `.github/workflows/android-ci.yml`, `tasks.withType<Test>` in `core-data/build.gradle.kts`, and `core-data/src/testDebug/.../DemoAccountsTest.kt`. None of these are inputs to `:app:assembleDebug` or `:app:assembleRelease`, so the APK build outputs from `8c15587` cannot change and no APK rescan is required.
