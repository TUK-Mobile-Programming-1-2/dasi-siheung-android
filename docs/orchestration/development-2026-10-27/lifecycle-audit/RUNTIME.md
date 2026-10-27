# Emulator lifecycle follow-up — 2026-10-27

Owner: GPT/Codex test coordinator. Scope: isolated emulator, QA helpers/cache and
this audit report only. No production source fixes, branch operations, commits or
pushes. Other worktrees/repositories and global settings are not write targets.
The pre-existing user AVD was not booted or copied with its data/credentials.

## Environment and evidence

- Android 15 / API 35, Google APIs arm64, SwiftShader, serial `emulator-5556`.
- Fresh AVD created under `.cache/lifecycle-audit/emulator/avd`; SDK binaries and
  existing system image reused read-only. Runtime directories remain in Android.
- Actual `:app:assembleDebug` succeeded; `com.dasisiheung.android` installed and
  MainActivity cold launch succeeded. Build log: `.cache/lifecycle-audit/device-build.log`.
- APK identity/source hashes: `.cache/lifecycle-audit/runtime/build-identity.json`.
  Includes existing uncommitted recovery work and Claude's separately authorized
  MainActivity `popUpTo(nav.graph.id)` change, written before this APK build.
- Synthetic text only: `audit_user` and `LifecycleAuditSpace`; no real credentials.
- Screenshot/XML evidence: `.cache/lifecycle-audit/runtime/`.
- Device rotation settings are captured and restored in `finally` blocks.

## Observed results

- First-use creator selection reached phone login. Switched to ID login and typed
  synthetic ID; after landscape then portrait it was retained. Home then bring
  MainActivity task to front also retained the ID (HOT launch).
- Landscape dumps initially lacked the ID/provider field because it was outside
  the visible viewport. Helper output `landscape retained: False` is **not a
  demonstrated data-loss failure**; portrait after rotation shows retained text.
- Provider registration draft name survived landscape/portrait recreation.
  An initial Home/resume attempt used ordinary `am start` and launched a new
  ProviderPreviewActivity; its empty draft is not evidence that the old instance
  lost data. The corrected provider task-resume script did not complete (target
  screen/field was unavailable); provider Home/resume remains **unverified**.
- Kakao MapCheckActivity actually rendered Baegot map tiles/labels; this was not
  a missing-key fallback. The successful map screenshot is `map-initial.png`.
- Single-finger drag visibly changed map center (`map-panned.png`). Rotating to
  landscape and back reset to initial Baegot framing (`map-after-rotation.png`).
  This reproduces LC-04 visually; exact coordinate/zoom values were not instrumented.
- Pinch zoom and two-finger rotation were **not executed**. A single ADB swipe is
  not a multi-touch test. MapLifeCycleCallback internals were not instrumented.

## Limits

No physical-device run, delayed role-save rotation, deep sleep/Doze, process-death
restoration or heap/GC-root/native allocation investigation. A crash-free smoke
run and memory samples cannot certify absence of leaks or race conditions.
Auth/provider use explicit mock repositories; this is not real backend acceptance.

## Repeated map recreation and memory observation

Ten cycles: open MapCheckActivity → landscape → portrait → Back, sampled after
Back; same app PID 4497 throughout. Each cycle recreated the Activity twice and
returned to the pre-existing task stack. Event log confirms real Activity
create/start/resume/pause/stop/destroy events; these are **not** SDK internal
callback instrumentation. The initial stack already contained debug Activities;
this was not a clean-process/single-Activity experiment.

| Sample | Total PSS KiB | Native heap PSS KiB |
|---|---:|---:|
| Warm baseline, before ten cycles | 259247 | 156848 |
| Cycle 1 | 300491 | 191944 |
| Cycle 5 | 435135 | 326176 |
| Cycle 10 | 595689 | 485816 |
| After waiting and forced managed GC | 620516 | 518444 |

PSS rose about 329 MiB over ten cycles,
dominated by native heap. A forced managed GC did not reduce that native figure.
The heap dump was created only inside this isolated emulator, not pulled to the
host, and deleted immediately. `/dev/null` was rejected before the successful
isolated-device dump; no host heap file was retained.

**Investigation priority: P2.** Suspected location is MapCheckActivity.kt:29–46 /
Kakao 2.15.2 renderer recreation; root cause is **unconfirmed**. Next: compare
open/close-only against rotation-only with one Activity on the stack, wait for
SDK teardown, compare SwiftShader against hardware GPU/physical device, and
inspect native allocation/retention paths before changing lifecycle calls.
`finish()` is already present; do not claim that adding it fixes this observation.
No arbitrary SDK upgrade or application source change was made for this audit.
The sampled crash buffer contained no package crash; absence of a crash-buffer
entry does not certify no ANR or native leak.

## Final map task-resume and screen-wake check

Retried with `am start -f 0x20020000` (single-top/reorder-to-front) after Home.
Result was HOT with no new Activity creation. Event identity 143996572 remained
unchanged across pause/stop/start/resume. Map rendered again after Home and after
screen off/on plus dismiss-keyguard (`map-true-resumed.png`,
`map-after-screen-wake.png`). This is **not** a deep-sleep/Doze test.

Before this final check the app PID changed from 4497 to 7060; the cause was not
captured. Do not treat that unexplained restart as a controlled process-death
experiment or combine its memory figures with the ten-cycle series. The final
installed APK was hashed directly and matches the built APK above. The crash
buffer again contained no package entry. Final rotation settings were restored
to accelerometer_rotation=1 and user_rotation=0. Emulator remains running.

Changed audit artifacts: REPORT.md, ADB-PLAN.md, evidence.json, RUNTIME.md and
runtime-evidence.json. QA helpers, AVD and raw screenshots/logs remain ignored in
`.cache/lifecycle-audit/`. JSON parsing and `git diff --check` completed.
