# Shared foundation handoff — Claude technical review

Author: documents-team Claude (Sonnet 5.5). Date: 2026-10-27. Scope: technical review only.
Base inspected: `test` @ `3edac46` (HEAD), `origin/user` @ `f4f53d8`, `origin/integration` @ `e734e0a`.
I ran no build, commit or move; only this file was written. Revision 2 (2026-10-27) corrects the first version after the coordinator's review: JDK claim, conflict prediction, and Kim's-work inference. It also adds the independent preflight evidence. Password-recovery WIP
(`MainActivity.kt` modified; `PasswordRecovery*.kt`, `recovery_ic_check.xml`, `PasswordRecoveryViewModelTest.kt` untracked) was read-only and is untouched.

Legend: **Verified** = read in this tree or a prior artifact on disk. **Inferred** = static reasoning. **Unverified** = needs a build or information I do not have.

## 1. Recommendation

**Prepare a minimal, byte-identical core-only bundle (`core-ui` + `core-data` + Gradle scaffold). Do not hand over a full `test` merge.**

Why not the full merge (Verified):
- `origin/integration..origin/test` is 423 files / +31,569 lines (PR5). It carries `feature-auth`, `feature-provider`, the `app` module, `tools/` (PentAGI), Graphify tooling, skills and orchestration records.
- `app/.../MainActivity.kt` owns the pre-login `AuthNavHost`. Per `frontend-ownership.md` (2026-10-26 supersession) the shared bottom bar and 02 common screens now belong to Kim Yeji, so importing Lee's `app` hands her a navigation owner she did not choose.
- Current `test` has uncommitted recovery work. A merge/checkout in this tree risks it. A bundle sourced from a committed SHA avoids that.

Why core-only is feasible (Verified statically):
- `core-ui` has **zero** project dependencies. `core-data` has **zero** project dependencies.
- Neither references any `feature.*` or `app` class (grep over both source trees: no hit). `core-data` uses only its own generated `BuildConfig`.
- The core set is clean against HEAD (`git diff --quiet HEAD -- core-ui core-data gradle ...` passed), so it equals commit `3edac46` and carries none of the recovery WIP.

## 2. Exact safe file set (17 reused tracked files + generated settings; the coordinator manifest adds `.gitignore` as an extra identical file)

Take from commit `3edac46` by exact path, never by directory glob of the repo root:

| Path | Notes |
| --- | --- |
| `core-ui/build.gradle.kts`, `core-ui/src/main/java/.../core/ui/{Components,Theme}.kt`, `core-ui/src/main/res/drawable-nodpi/app_logo.png` | No tests exist in `core-ui`. |
| `core-data/build.gradle.kts`, `core-data/src/main/java/.../core/data/{Auth,System}.kt`, `core-data/src/test/java/.../core/data/{AuthValidationTest,SystemRepositoryTest}.kt` | |
| `build.gradle.kts`, `gradle.properties` | Byte-identical. |
| `gradle/libs.versions.toml`, `gradle/gradle-daemon-jvm.properties`, `gradle/wrapper/gradle-wrapper.{jar,properties}`, `gradlew`, `gradlew.bat` | Byte-identical. |
| `settings.gradle.kts` | **Generated, differs** (see §3). |

Never include: `.env` (untracked, gitignored; holds the Kakao key, used only by `:app`), `local.properties` (machine `sdk.dir`), `.env.example` (Kakao-only, irrelevant), `app/`, `feature-*`, `tools/`, `graphify-out/`, `node_modules/`, `build/` outputs, `.claude/` `.agents/` skills, `docs/orchestration/` (terminal handles and receipts). `.gitignore` already excludes the sensitive ones; the bundle must still be assembled from an explicit allow-list, not "everything minus ignores".

## 3. Generated differences from `test`

Only `settings.gradle.kts` must change. Keep every other file byte-identical so a later PR5 merge sees identical content and does not conflict.

```kotlin
// settings.gradle.kts (bundle)
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }          // Kakao Maven repo removed: only :app needs it
}
rootProject.name = "dasi-siheung-android"              // unchanged root name is harmless
include(":core-ui", ":core-data")
```

- Removed: `maven("https://devrepo.kakao.com/...")` and `include(":app", ":feature-auth", ":feature-provider")`.
- `build.gradle.kts` still aliases `android.application` with `apply false`. That resolves the same AGP artifact, so leave it. Pruning it would add a needless diff.
- `libs.versions.toml` keeps unused entries (navigation, kakao, activity, hiltNavigation). Catalog entries resolve lazily, so they are harmless. Pruning would cause drift.
- Merge conflicts at PR5 time: **the list is unknown.** The recipient may add her own app, modules and settings, so I do not predict an exact conflict set and I do not prescribe taking either settings file wholesale. Any `settings.gradle.kts` overlap must be reconciled by hand so her includes and repositories are preserved (the coordinator's `HANDOFF.md` already says "do not replace settings.gradle.kts wholesale").

## 4. Coupling and seam findings

**core-ui → core-data: none.** Pure Compose (BOM `2026.09.00`, Material3), `DasiTheme`, `Ds*` components, `DsFakeDataBanner`. One resource (`app_logo.png`), so consumers see `com.dasisiheung.android.core.ui.R`.

**core-data is not purely data** (Verified). `Auth.kt` mixes four concerns:
1. `OnboardingRepository` (DataStore, needs `@ApplicationContext`, so requires a Hilt app).
2. `UserRole { CREATOR, PROVIDER }` and `RoleStore`.
3. `AuthRepository` seam plus `FakeAuthRepository`.
4. `AuthValidation` (pure JVM, safe for anyone).

**Hilt fake bindings (highest merge risk).** `AuthModule` binds `AuthRepository → FakeAuthRepository` and `RoleStore → OnboardingRepository` in `SingletonComponent`. Consequences:
- Every login/signup call returns `Unavailable`; only `requestOtp` returns `CodeSent`. There is no real auth contract (only `GET /api/v1/system/ping` is confirmed).
- If Kim's code declares its own `AuthRepository`/`RoleStore` binding, Dagger fails with a duplicate-binding error at her app's compile time.
- When real auth lands, the one-line `@Binds` swap is in Lee-owned `core-data`. Kim's features must depend on the interfaces only and never on `FakeAuthRepository`.

**API seam.** `NetworkModule` provides `SystemApi` from `BuildConfig.API_BASE_URL`: debug = `http://10.0.2.2:8080/` (cleartext, needs `app/src/debug/res/xml/network_security_config.xml` in the *consuming app*), release = `-PdasiApiBaseUrl` or the placeholder `https://api.invalid/` (validated at configuration time; production URL is deliberately unconfirmed). The bundle does not include the cleartext config; the recipient app must supply it. Do not hardcode a production URL while this is open.

**Possible compile leak (Unverified).** `core-data` declares retrofit/okhttp/serialization as `implementation`, but `systemApi(baseUrl, client: OkHttpClient)` and `ApiResponse`/`Flow` appear in public signatures. A consumer calling those may need those libraries on its own classpath. A consumer using only the injected `SystemRepository` is unaffected. Not changed here; confirm in the verification build.

**MainActivity dependencies (Verified).** `MainActivity` injects `OnboardingRepository`, calls `KakaoMapSdk.init`, and hosts the auth NavHost. It cannot be reused as a shell. Kim needs her own `@HiltAndroidApp` application, which means `app/` is a **path collision** with PR5's `app/` (add/add). Decision for the coordinator (§7).

**Shared navigation ownership.** The bundle contains no navigation code, so it adds no ownership claim. Routes live in `MainActivity` (`role`, `login/phone`, `login/id`, `signup`, plus the uncommitted `password-recovery`); the bottom bar does not exist yet and is Kim's.

## 5. Build acceptance (evidence from Codex preflight; I ran nothing)

Question: can a standalone `core-ui`/`core-data` bundle build with current versions and no feature/app?

- **Answer: yes, now backed by an actual build.** Codex's preflight (read by me, not run by me): `.cache/shared-foundation-preflight.log` shows `BUILD SUCCESSFUL in 13s`, 45 tasks, for `:core-ui:assembleDebug` and `:core-data:testDebugUnitTest` in an isolated library-only copy (only `:core-ui`/`:core-data`, no Kakao repo, no `local.properties`), offline. `shared-foundation/validation.json` records source `3edac46f...`, 7 tests / 0 failures / 0 errors / 1 skipped, live backend disabled, Android SDK 37, Gradle 9.8.0, JDK = Android Studio JBR 25.0.3. (`decision.md` says "six tests passed, one skipped", which equals 7 total, consistent.)
- Toolchain: Gradle 9.8.0, AGP 9.4.1, Kotlin 2.3.21, KSP 2.3.12, Hilt 2.60.1, `compileSdk 37`, `minSdk 26`.
- Older in-tree evidence (Verified, weaker): `core-data/build/test-results` from 2026-10-26 shows the same 3 + 4 tests (1 skipped) passing inside the full multi-module build.

Acceptance status:
1. `:core-ui:assembleDebug` succeeds standalone. **Done (Codex preflight).**
2. `:core-data:testDebugUnitTest`: 7 tests, 0 failures, 1 skipped (live test stays opt-in via `DASI_LIVE_BACKEND`). **Done (Codex preflight).**
3. `:core-data:assembleDebug`, `:core-ui:lintDebug`, `:core-data:lintDebug`: **not run** (the preflight ran only the two commands above).
4. Byte-identity: `manifest.json` carries SHA-256 per file; I did not re-hash. I confirmed that the working tree for the core set is clean against HEAD.
5. No `.env`, `local.properties`, keys or receipts in the bundle. The manifest/`bundle.json` state this (`contains_secrets_or_builds: false`). I checked the file list in `manifest.json` only, not the zip contents.

What this cannot prove: the Hilt graph (no `@HiltAndroidApp` in the bundle, so duplicate or missing bindings only surface in a consuming app), consumer classpath behaviour, device runtime, visual or accessibility correctness of `core-ui`, or recipient-branch integration. `validation.json` lists the same `not_tested` items.

## 6. Steps to preserve Kim Yeji's work (for her side or the coordinator; I performed none)

1. First inspect her actual state: current branch, local and untracked files, unpublished commits, existing Gradle setup. `origin/user` (`f4f53d8`) has only README/docs/manifest, and that tells us nothing about her local state. She may have unpublished code or may not have started, and I make no inference either way (Unverified).
2. If she has uncommitted work, she commits or stashes first. Never import onto a dirty tree.
3. Import on a new branch cut from her current head, not directly onto her working branch.
4. Collision pre-check: if any of `settings.gradle.kts`, `build.gradle.kts`, `gradle/`, `gradlew*`, `gradle.properties`, `core-ui/`, `core-data/` already exist on her side, stop and reconcile by hand (matching plugin/library versions and module names). If nothing exists (a fresh start), the starter can be used as-is.
5. Import by exact path from the pinned SHA or the staged bundle, with the generated settings only when she has no settings of her own; otherwise add the two `include(...)` lines to hers.
6. Build the two modules on her machine (JDK 25 required, see §7), commit on the import branch, then merge into her branch with a normal merge (no rebase, no force).
7. Do not touch `integration` or `user` from `test`. Delivery of the bundle to her is by her pulling, not by us writing to her branch.

## 7. Blockers and open decisions

1. **JDK: not a blocker here (corrected).** My first version inferred a blocker from `/Library/Java/JavaVirtualMachines` alone, which was wrong. `gradle-daemon-jvm.properties` pins `toolchainVersion=25`; this machine's Android Studio bundled JBR is **OpenJDK 25.0.3** (I ran `"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" -version`, a read-only call) and `~/.gradle/jdks` contains `eclipse_adoptium-25-aarch64-os_x.2`. That matches the preflight's JDK. Remaining limitation is for the recipient's machine: it needs JDK 25 (Studio's JBR or a provisioned toolchain). JDK 21 must not be assumed to work; I did not test it.
2. **`app/` collision with PR5.** Options: (a) Kim's shell lives under a different path/module name, no collision (recommended); (b) she waits for PR5 and uses `app/` from integration; (c) she creates `app/` and the conflict is resolved at merge. Coordinator decision.
3. **`core-data` scope.** Recommendation: ship it whole and unedited (identical files merge cleanly), with the "FAKE auth, role is a UI preference, not authorization" caveat in the handoff note. Splitting out `Auth.kt` would cause permanent divergence. Decide if Kim needs `UserRole`/`OnboardingRepository`.
4. **Production API URL** is unconfirmed (stays `api.invalid`). Does not block the core build, but blocks any release-type verification.
5. **State of Kim's checkout** is unknown (§6.1); it decides whether this is a fresh start or an import into existing work.

## 8. Not verified (explicit)

- Any build, test or lint that I ran myself. I ran no Gradle command. Build results above are Codex's, read from the log and `validation.json`. Lint and `:core-data:assembleDebug` were not run by anyone.
- Hilt graph validity with a real app, `core-data` public-API classpath leakage, runtime behavior and visuals of `core-ui`.
- Which files a PR5 merge will conflict on; no trial merge was done and the recipient's tree is unknown.
- Anything about Kim Yeji's current code, the live backend, Figma, Notion or Google Docs, and the screen/tab ownership mappings in `HANDOFF.md` (taken from the ownership records, not re-derived by me).

## 9. Verdict on `HANDOFF.md` and remaining limitations

Technical verdict: **ship the core-only library starter; the claims in `HANDOFF.md` that I could check against source are accurate.**

Confirmed against source: library-only, not runnable; settings include only `:core-ui`/`:core-data` with no Kakao repo; `AuthModule` binds `FakeAuthRepository` (duplicate-binding warning is correct); `UserRole` is a UI preference; `OkHttpClient`/`Flow` appear in `core-data` public signatures while dependencies are `implementation`; debug URL `10.0.2.2:8080`, release default `api.invalid`; `DsType` has 8 styles; no `FontFamily`/Noto binding exists in `core-ui` (0 matches); no skeleton, tab bar or card primitives in `core-ui`.

Actual remaining limitations (the starter is **not** these things):
- Not a verified consumer: no app, no Hilt graph check, no classpath check for consumers using `OkHttpClient`/`Flow`.
- Not real auth: all logins return `Unavailable` (only `requestOtp` returns `CodeSent`); `ApiResponse` models only `success`/`data`, not `error.code`/`fieldErrors`; only `ping` is confirmed.
- Design system is a partial starter: 8 of 17 documented text styles, no Noto Sans KR binding, no shared tab bar. The creator 5-tab and provider 4-tab bars are not here and belong to Kim's shared-navigation work.
- No lint, device, screenshot or TalkBack evidence.
- Recipient integration is untested and unscheduled.
