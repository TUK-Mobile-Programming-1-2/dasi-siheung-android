# Emulator test session — 2026-11-04

Owner: current dedicated Codex QA session, `gpt-6.1-terra` / `xhigh`; actual process arguments and Orca terminal status agree. No dispatch or historical task IDs used.

Device lease: exclusive controller for the isolated AVD being started on ports 5554/5555, expected serial `emulator-5554`. This session owns interaction until handed to the user; physical devices excluded. Preflight: adb reported no devices, host process inventory showed no emulator/qemu or other adb command controller, and neither port was listening. Coordinator's handoff reported no other worker will issue adb commands. This is not a guarantee against human activity.

APK: `app/build/outputs/apk/debug/app-debug.apk`, SHA-256 `8fdf332b9289d8694c7df313edf3e335911c03fb2c2a70962cdb4626a1b79920`; size 52,579,216 bytes; modification time 2026-11-02 01:18:13 local. Current Git HEAD `dbe7b75700e8fa19c36ba75390d1456d04b40394`, branch test, substantial pre-existing WIP; APK build-to-source identity is not established. This differs from historical October SHA-256 `11a7b9f3d1a68ff3b334b38a51d9639ae02292bfe5d914c09c5e7a798d25151f`; do not combine measurements.

Status: starting emulator; no app interaction yet. No build, source changes, uninstall, data clear, real account or server submission authorized. Runtime files outside the workspace are limited to the previously approved emulator/adb process-created exception.

## Device readiness and lease

- PASS: `emulator-5554`, API 35, `sdk_gphone64_arm64`; `sys.boot_completed=1`. Host emulator PID 46217, emulator version 37.2.12.0. The visible process reports a window titled `Android Emulator - Lifecycle_Audit_API_35:5554`; no `-no-window` flag. One initial background attempt exited before starting and had no live device; the successful process is held in the current execution session.
- Renderer reported gfxstream, ANGLE on Vulkan SwiftShader (LLVM 10.0.0), OpenGL ES 3.0. Emulator startup reported display-surface context errors; on-screen app rendering requires separate verification.
- Exclusive controller lease established before package/app interaction. AVD used `-read-only -no-snapshot-save`, without AVD config edits or wipe.

## APK and app checks

- BLOCKED: the already installed package's base APK SHA-256 is `40a0d2b6a2fe8708f44e627c2d7e3959718058e7af92f7afa273708878179e43`, different from the requested local APK. `adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk` failed with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`: existing and new signatures differ. Post-check confirmed the installed hash remained unchanged. No uninstall or data clear was performed. Current source HEAD identifies the checkout only; no proof links this APK to that exact revision or dirty worktree.
- UNRUN: target APK launch, app screenshot/UI tree, app PID, MainActivity return/top checks, MapCheckActivity resolution/rendering and open/Back cycles, native Alloc/PSS snapshots, rotation, and app-specific crash/ANR result. The installed different APK was not launched as a substitute. No runtime evidence supports a leak conclusion. Historical heapprofd observations are a separate APK and run; no physical-device validation occurred.
- PASS: guest home screen rendered in `boot.png`; home UI tree saved as `boot-ui.xml` in `.cache/emulator-test-2026-11-04/terra/`. The foreground activity was Nexus Launcher. Host process reports a visible emulator window. Startup logged display-surface context errors despite the guest screenshot rendering, so the app's rendering is unverified.

## Handoff

Emulator stays running and visible for the user, on the launcher because the target app is blocked by signing incompatibility. This testing chat stays open. Device control is handed to the user after reporting; subsequent automation must coordinate a new exclusive lease. A matching-signed APK or a separately authorized clean isolated test device is needed to test the requested APK without changing existing app data. No build, source/test/config edits, branch/Git mutation, real authentication, submission, fault injection, or external message was performed.

Read-only next checks (replace paths only if necessary):

```sh
/Users/woojin/Library/Android/sdk/platform-tools/adb devices -l
/Users/woojin/Library/Android/sdk/platform-tools/adb -s emulator-5554 shell getprop sys.boot_completed
/Users/woojin/Library/Android/sdk/platform-tools/adb -s emulator-5554 shell pm path com.dasisiheung.android
```

Do not uninstall, clear data, or install an incompatible APK to resolve this blocker.

## Fresh isolated restart requested by user

The user requested a new setup after the signature conflict. The original `emulator-5554` remains running and its data is untouched. A second instance will use the same AVD definition, independent new userdata under the assigned cache, `-read-only -no-snapshot`, no wipe, and ports 5556/5557. Preflight: those ports are not listening; only the previously owned emulator is listed. Exclusive QA lease is established for expected serial `emulator-5556` before app interaction. The user explicitly requested this fresh setup; it does not authorize uninstall or clearing existing data.

Fresh device lease confirmed: `emulator-5556`, API 35, model `sdk_gphone64_arm64`, boot completed, host emulator PID 57780, visible window `Android Emulator - Lifecycle_Audit_API_35:5556`. Renderer is gfxstream / ANGLE Vulkan SwiftShader. `pm path` found no existing app package. New emulator userdata lives in the assigned `terra/fresh/data` directory. Original instance remains intact.

### Result on fresh device

- PASS: installed the existing APK on fresh `emulator-5556`; installed base APK SHA-256 matches `8fdf332b9289d8694c7df313edf3e335911c03fb2c2a70962cdb4626a1b79920`. No build was run. Current HEAD and WIP still do not establish its source-build identity.
- PASS: explicit MainActivity launch displayed the role selection screen; PID 3897. `app.png`, `app-ui.xml`, and `final.png` are in the assigned `terra/fresh/` cache. MainActivity was again top after Back and PID stayed 3897.
- PARTIAL: MapCheckActivity resolved and opened once; after six seconds the screenshot showed an empty pale map surface with Kakao branding but no visible map tiles or map labels. UI tree provided no positive map-ready label. One Back returned to MainActivity after six seconds. Further map cycles and rotation were not run because map rendering was not established. The cause of the empty surface is undetermined; do not infer an auth or source defect.
- Memory snapshots for this single open/Back are exploratory only, both PID 3897: native heap row Alloc 19,460 → 32,094 KiB; native heap row PSS 11,428 → 39,594 KiB. Raw dumps are `mem-baseline.txt` and `mem-after-return.txt` in ignored cache. Alloc and PSS are distinct metrics; two samples do not establish a leak and are not comparable with the historical APK series.
- Limited available crash-buffer and `am_anr` event-buffer checks found zero package-name mentions during the fresh-device observation window. This is not a full crash/ANR or production acceptance test.
- Current foreground: role selection in MainActivity. `emulator-5556` remains visible and running; the initial `emulator-5554` remains available separately. Fresh instance is `-read-only -no-snapshot`, so do not assume guest changes persist after shutdown. No physical device, account creation, login, submission, data clearing, source modification or external message was used.

For the user's next interaction choose the window ending in `:5556`. Read-only status command: `/Users/woojin/Library/Android/sdk/platform-tools/adb -s emulator-5556 shell dumpsys activity activities`. On report, device interaction control is handed to the user; coordinate before another controller acts.
