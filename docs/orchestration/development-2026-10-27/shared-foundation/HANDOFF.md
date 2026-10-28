# Shared Android foundation for Kim Yeji

This is a library-only starter prepared in Lee Woojin's test worktree. It is not
a runnable application, a merge into user, or a release-approved design system.
The exact committed source revision and SHA-256 hashes are in manifest.json.
Do not copy the full test app/settings as a shortcut: they depend on auth and
provider features. PR5 is a full test integration proposal, not a core-only PR.

## Contents and reuse

- Gradle root plugin declarations, wrapper and version catalog.
- core-ui: DasiTheme, Ds colors/type/radius, app logo, primary/outline buttons,
  segmented selector, text field, fake-data banner and number formatting utility.
- core-data: first-run role preference, auth validation/contracts and FAKE auth
  binding, and the confirmed GET /api/v1/system/ping client/repository.
- Generated settings include only :core-ui and :core-data, with Google/Maven
  Central/plugin repositories. No app, feature-auth/provider, Kakao repository,
  secrets, local.properties, signing files, agent settings or developer tools.

## Import safely (recipient-owned action, not performed by this orchestra)

1. Inspect the recipient's current branch, local/untracked files, Gradle setup
   and unpublished commits. Preserve their work. Do not overwrite their app,
   settings, version catalog or module directories with the starter.
2. Review the manifest and compare each file. If an existing project is present,
   reconcile matching plugin/library versions and module names; do not replace
   settings.gradle.kts wholesale. SDK/plugin compatibility must be tested on the
   recipient's machine. The verified stack uses AGP 9.4.1, Gradle 9.8.0, Kotlin
   Compose 2.3.21, compile SDK 37, min SDK 26 and Android Studio's bundled JBR
   25.0.3. The committed daemon criteria require JDK 25; do not assume JDK 21
   works or auto-install globally.
3. Include the two core modules in the recipient's settings. In a future user
   feature module, declare implementation(project(":core-ui")) and, only where
   required, implementation(project(":core-data")). No user feature is generated
   here. Its name and decomposition remain a developer decision.
4. Wrap Compose content in DasiTheme; use DsType and Ds.colors with shared
   widgets. Example: DsPrimaryButton(label = "다음", onClick = onNext).
   Keep navigation callbacks at feature boundaries; do not depend on private
   auth/provider scaffolds or create a second set of core buttons/colors.
5. An application using Hilt must configure its application/activity, plugins
   and compiler itself. AuthModule currently binds FakeAuthRepository. Adding a
   real auth binding must replace it deliberately, not create duplicate bindings.
   UserRole in DataStore is a UI preference, never proof of authorization.
6. Build the modules, then integrate screens in a separately assigned reviewed
   change. Both developers propose work to integration; jointly verified work
   goes to main through review. No user/integration/main write occurs here.

## Ownership

Lee Woojin owns 01 auth/onboarding, 06 provider, COM-404 and separate admin web.
Kim Yeji owns 02 common screens (COM-05 My, account/settings/common chat list,
reporting), the shared bottom bar and 03 exploration/application, 04 community,
05 activity. The creator bar has five tabs: home, community, chat, activity, my;
provider has four: spaces, requests, chat, my. First-run PERM-01/02 is part of
01 onboarding, while general COM-03 permission guidance belongs to 02 common.
Coordinate shared core/app file ownership before editing the same file.

## Known limits

- core-data exposes types such as OkHttpClient and Flow through some public
  signatures while declaring dependencies as implementation. If a user module
  references those types directly, declare its required library dependencies
  explicitly and verify the consuming app/Hilt graph; the library-only build
  cannot prove consumer classpath or Hilt binding correctness.
- No production auth, token store, role authorization or reset grant exists.
  Only ping has a confirmed network contract. ApiResponse currently models
  success/data, not all future error.code/fieldErrors responses.
- Debug uses emulator host 10.0.2.2:8080; release defaults to api.invalid.
  A consuming app owns its manifest and narrowly scoped debug network config.
  Do not add broad cleartext permission or invent production endpoints.
- FontFamily is not explicitly bound to bundled Noto Sans KR. DsType currently
  has eight of the documented 17 styles; the token set is incomplete. Skeleton,
  shared tab bar and generalized cards/dialogs are not included.
- No live screenshot, TalkBack or complete visual/accessibility approval of the
  recipient's future screens follows from compiling these libraries.
- Keep mock behavior labelled. Do not copy keys, local preferences, SDK paths,
  keystores, build outputs or caches. .gitignore is included for local hygiene,
  and does not remove files already tracked in a recipient repository.

## Verification

Codex compiled core-ui and ran core-data unit tests in an isolated folder inside
this Android test worktree. See validation.json for exact results and scope.
This does not build a recipient app or certify integration with user screens.
