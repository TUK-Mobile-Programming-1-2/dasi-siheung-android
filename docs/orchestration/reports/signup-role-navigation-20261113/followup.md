# Unexpected login exit follow-up

User-authorized direct Codex repair in existing common only. Existing 5-file WIP and all previous evidence preserved.
Exclusive writer: this Codex tab (Orca inventory: only working common agent). Additional lease: feature-auth Signup.kt for active-entry back handling and explicit signup-exit confirmation. Existing MainActivity/AuthScreens/AuthHostLogic/Test scopes retained. No new dependency/infrastructure/session/agent/branch/worktree/publication. Base HEAD 43a413039bb283cead514a5cf3f6b8abc8fffed9.

Evidence first: first-attempt.mp4 decoded locally with system AVFoundation (temporary script/cache/output inside .gradle/signup-investigation). Frames 0,0.5,1,2,3,4,5 seconds show LOGIN already at recording start, before recorded automated taps. Thus old report cannot establish that change-role caused the first exit. Existing XML confirms login then launcher, not the preceding cause. USB disruption is not attributed as cause.

Source hazards: SignupRoute BackHandler enabled throughout STARTED outgoing transitions; back closure can mutate VM without entry check, while host guarded only final exit. Role result LaunchedEffect also runs without RESUMED check. NavHost graph builder captured changing role value; library recreates graph when builder changes and NavController.setGraph clears stack when graph differs. That is a risk path, not proof graph actually differed here. Focused repair: stable role State capture, RESUMED/current-entry gating for callbacks, and explicit confirmed signup exit (Terms back requests confirmation, cancel keeps entry/draft). No blanket back suppression.


## Investigation outcome and qualification

The first hardening attempt's S25 debug check failed: Terms Back went to login instead of
showing confirmation (`followup-s25/exit-dialog.xml`). The release diagnostic reproduced the
same problem (`release-s25/diagnostic-back.xml`). Both installed hashes were checked.
This is an introduced gating defect, not proof of the cause of the original first-attempt video.

Release diagnostic `trace.log` records identical current/signup entry IDs, initially STARTED,
then ON_RESUME. The enabled expression was `canInteract() && lifecycleState == RESUMED`.
Because canInteract itself required RESUMED and returned false at initial composition, Kotlin
short-circuited the observable lifecycle State read. Compose had no composition observation
of that State, so ON_RESUME did not recompose/re-enable the feature handler; the NavHost default
handler could pop signup. Temporary lifecycle/event logging established this sequence and was
removed before the final release build. Final code reads `val resumed = lifecycleState == RESUMED`
in composition first, then combines it with the current-entry guard. Final device checks now
show the confirmation and retain signup. This explains the reproduced hardening defect only.

The original video's preceding cause remains unconfirmed: frames t0/t2 already show login.
USB reconnect was observed but is NOT assigned causality. No exception suppression, blanket
back blocking, or debug/release-root-cause assumption was introduced. The 280ms transitions and
insets remain unchanged. Graph State capture is preventive; no evidence proves a prior graph
inequality/reset in the original attempt. Initial chooser cancel may still return to login;
inside signup Terms back requests confirmation, Account back goes to Terms, role cancel pops
only its chooser, and explicit `가입 종료` discards the signup entry. Completing signup retains
the pre-existing return-to-login policy, but real signup was not performed.

## Final source and ownership

This follow-up changed MainActivity.kt (stable role State, RESUMED/current-entry guards),
AuthScreens.kt (unconditional BackHandler, lifecycle gating, deferred role result with updated
callback), Signup.kt (VM back decisions, observed lifecycle ordering, exit confirmation), and
SignupViewModelTest.kt (three focused regressions). Original AuthHostLogic.kt and
AuthHostLogicTest.kt WIP remains unchanged from the prior task. Total source/test WIP: 6 files.
All earlier WIP, reports, recordings and UI XML remain preserved; new evidence uses separate
followup-s25/release-s25 paths. No dependency/build config or executable test infrastructure added.
Single writer stopped at completion; source lease released for coordinator-owned independent review.

## Final checks actually run

`JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline
:feature-auth:testDebugUnitTest --tests '*SignupViewModelTest' :app:assembleRelease
:feature-auth:lintRelease :app:lintRelease`

Exit 0, BUILD SUCCESSFUL in 13s. Focused SignupViewModelTest: 14 tests, 0 failed/error/skipped,
including inactive/outgoing Back does not mutate draft, active Terms Back only requests
confirmation without discarding draft, and submitting Back cannot request exit. Prior 84-test
suite was not repeated. Release lint: app 0 errors/9 warnings; feature-auth 0 issues.
Final log `.gradle/signup-investigation/final-release-check.log`; `git diff --check` passes.
JVM tests do not execute Compose dispatcher registration/reactive observation: final S25 UI
checks below provide the direct evidence for those behaviors. No new infrastructure/dependencies.

## Release install and S25 checks (msg_7453c520d6a2)

- Build variant: actual app:assembleRelease, package com.dasisiheung.android, versionCode 1,
  versionName 0.1.0-dev. Existing release config uses signingConfigs.debug; not modified.
- Actual certificate SHA256 for debug and release:
  9001d8ede49a6d0daf55859766d5e0bd645aeaf34c57d2b547adbdf5738db91a.
  Installed debug initially matched local debug APK SHA256 before replacement; final release
  signature verified with SDK apksigner. Same app ID/version; install -r Success, no downgrade
  or signature mismatch. No delete/clear/key/config changes.
- Final installed APK hash matches local release artifact (listed below). Device package flags
  omit DEBUGGABLE; lastUpdateTime 2026-11-13 14:05:17, version 1 / 0.1.0-dev.
  Evidence `release-s25/final-installed.txt`. Release screenshot has no debug fixture controls.
- Release CommonDataModule uses ServerSession/remote bindings; debug uses FakeAuthRepository.
  Navigation source is shared. No login/signup submit or real account/server mutation performed.
- S25 SM-S931N serial R3CY30BGP3D, Android 16, dark theme, three-button navigation.
  Read-only connection/foreground checks before replacement; app stayed foreground and no
  competing controller/manual interaction was observed. USB transport IDs re-enumerated;
  no connection failure was bypassed during release installation. No device settings changed.
- Final release scenario PASS: login -> initial role -> signup Terms; all six checked rows;
  role-change system Back retains terms and six checks; Terms Back opens exit confirmation;
  continue/cancel retains six checks; three system Back events do not reach login;
  Provider confirm retains signup and consents; explicit `가입 종료` returns to login.
  See final-back/exit-dialog/exit-cancelled/repeated-back/provider-return/explicit-exit-after XML.
- Final release safe-draft scenario PASS: synthetic navigation.qa@example.invalid, IME close,
  Account toolbar Back -> Terms -> role chooser toolbar cancel -> Account restores email.
  `final-draft-return.xml/png`. No password entered or saved, no signup submission.
- Inspected final screenshots show intact content/top/bottom bars; no settled visual corruption.
  `final-repeated-back.png` and `final-draft-return.png`. The original screen-distortion symptom
  is not claimed fully cured; no frame-by-frame analysis of the final fade was performed.

Device handoff: final release remains installed on Account step with synthetic email and empty
password/name/phone, keyboard closed. This follow-up's device temporary UI XML removed.
Single-device lease released to user at completion, no running capture/controller left.

## Pending / not run

Independent Codex and Argon security review remain with the coordinator; author validation is
not independent acceptance. No new agent/session requested. Unrun: predictive edge gesture
(three-button mode preserved), rotation/process-death live restore, original preceding-cause
reproduction, frame-level S25 visual analysis, real signup/login/server flow, full suite and
release JVM suite. No quota/model/permission failure encountered. No commit/push/PR/merge/deploy.

## Exact final SHA256 (HEAD unchanged 43a413039bb283cead514a5cf3f6b8abc8fffed9)

- `app/src/main/java/com/dasisiheung/android/MainActivity.kt`: `8221d6b9d564aada3d99d93d139ce38d6920ec8bcc0536d0e4cb3f26f4cdaa48`
- `app/src/main/java/com/dasisiheung/android/AuthHostLogic.kt`: `9d99d171835841ef7f53848fec9659dd4438fb05c8612a2bc0b7bbee7247b6bf`
- `app/src/test/java/com/dasisiheung/android/AuthHostLogicTest.kt`: `27e9a1b9d5202e22ba8a1e705032c17d4af7428fd3beca688e42755dd5194f36`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt`: `5ed6b4a176b8b0dd484b4f171a5832ed63bc3589beff21ea740ed5b0b55dbb11`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt`: `ddddcf334626ff3d0924c4536cc003c2ffdd69c6fcf08c6c4337e1243956b8f6`
- `feature-auth/src/test/java/com/dasisiheung/android/feature/auth/SignupViewModelTest.kt`: `2cff74938d25ee32820d82a4636597ad6dbebb342cf3a10be554e3a3f2342504`
- `app/build/outputs/apk/release/app-release.apk`: `96083b1fa97181645169c5549dd9b7af08bee1c6ebf01f467e0d669bcbc9c570`
