# Parallel Claude runtime verification: map memory growth

Executor: Claude Code, model `claude-opus-5-5` (Opus 5.5), task `task_16a42475bb2e`,
dispatch `ctx_2a43fe4383ac`. Exclusive emulator-5556 lease was acknowledged by heartbeat
before any adb use. The coordinator confirmed that the other test session (installDebug at
06:10:35Z) explains the earlier PID 4497→7060 change and that it stopped using the device.

## Preflight (before measurement)

- Serial `emulator-5556`, API 35, SwiftShader. Only one device was attached.
- Installed base.apk SHA-256 on the device was
  `11a7b9f3d1a68ff3b334b38a51d9639ae02292bfe5d914c09c5e7a798d25151f`. It matches
  `app/build/outputs/apk/debug/app-debug.apk`. Nothing was rebuilt or reinstalled.
- Pre-run PID was 7060 and the stack was a single `MapCheckActivity` (task 11).
  Rotation settings were `accelerometer_rotation=1` and `user_rotation=0`.
- Source under test: `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt:29-46`.
  It creates a `MapView` in onCreate, calls `map.start(...)` and `resume()`/`pause()`, and
  calls `mapView?.finish()` in onDestroy. Kakao SDK version is 2.15.2.

## Method

Script: `.cache/lifecycle-audit/parallel-claude/run.py` (ignored), run as
`python3 -I .cache/lifecycle-audit/parallel-claude/run.py`.

- Each phase starts from `am force-stop` followed by a fresh `MainActivity` (no map), then a 10 s warmup.
- Every settle wait was a fixed 6 s, covering open, Back and each rotation. Recovery was 60 s
  idle, then a forced ART GC (`run-as <pkg> kill -10 <pid>`, 3 s), then another sample.
- Rotation was driven by `settings put system user_rotation 1/0` with the accelerometer off.
  The original values were restored in `finally`. Final values were `accelerometer_rotation=1`
  and `user_rotation=0`.
- Each sample recorded `dumpsys meminfo` (Total PSS, Java Heap PSS, Native Heap PSS, Native
  **Heap Alloc** = live malloc bytes, heap size, Activities/Views/ViewRootImpl counts),
  `/proc/<pid>/status` Threads, and the number of app layers in `dumpsys SurfaceFlinger --list`.
- Render check: after every open and every rotation pair, a uiautomator dump confirmed that the
  status text was cleared. That text is cleared only by `onMapReady`, and the dump also had no
  loading, error or missing-key message. **21/21 checks passed.** Screenshots are in `shots/`.
- Stack check: each phase had exactly `MainActivity` (+ one `MapCheckActivity` while open).
  After every Back the top Activity was `MainActivity`. The PID stayed the same within each phase.

## Results (KiB)

| Phase / PID | Sample | Total PSS | Native PSS | Native Heap Alloc | Java PSS | Activities | Threads | App SF layers |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| A no-map control / 7640 | idle00 | 102048 | 13564 | 20155 | 15676 | 1 | 24 | 23* |
| A | idle10 (+120 s) | 103854 | 12257 | 20064 | 14284 | 1 | 24 | 23* |
| A | after GC | 104002 | 12493 | 20064 | 14184 | 1 | 24 | 23* |
| B open/close only / 7849 | base (GC) | 97430 | 12277 | 20050 | 12744 | 1 | 22 | 9 |
| B | cycle 1 | 140609 | 38465 | 32881 | 14788 | 2† | 24 | 11 |
| B | cycle 5 | 183698 | 80525 | 75122 | 14800 | 2† | 27 | 19 |
| B | cycle 10 | 236238 | 132777 | 127739 | 14720 | 2† | 27 | 29 |
| B | +60 s, then GC | 232747 | 129409 | 127580 | 14624 | **1** | 27 | 29 |
| C rotation only / 8683 | base, map open (GC) | 152759 | 58037 | 73359 | 13232 | 2 | 38 | 39 |
| C | rotation pair 1 | 185726 | 83189 | 97279 | 15452 | 4† | 39 | 39 |
| C | rotation pair 5 | 280783 | 177761 | 190662 | 15616 | 4† | 40 | 33 |
| C | rotation pair 10 | 392301 | 290053 | 306232 | 14840 | 2 | 41 | 33 |
| C | +60 s, then GC | 391869 | 289777 | 305935 | 14688 | 2 | 41 | 33 |
| C | map closed, then GC | 368031 | 265325 | 265576 | 14712 | **1** | 27 | 28 |

\* Phase A's layer count includes leftovers from the earlier session, so it is not comparable.
B and C started clean.
† These counts were taken without a GC, so destroyed instances not yet collected are included.
After GC each count returns to the expected live number.

Full series: `.cache/lifecycle-audit/parallel-claude/samples.json`; raw meminfo is in
`meminfo/`, and stack and render checks are in `checks.json`.

## Interpretation

- **Control is flat.** Heap Alloc moved 20155→20064 over 2 min idle plus GC.
- **Open/close-only grows linearly.** Live native allocations (Heap Alloc) rose by
  +105.2 MiB over 10 cycles, **about 10.5 MiB per MapView create/finish**, with cycle 1 at +12.5 MiB (first-use init)
  and cycles 2–10 at +10.1 to +10.4 MiB each. 60 s idle plus GC recovered only 0.16 MiB.
  This is live malloc, not allocator page residue: Heap Alloc tracks Native PSS.
- **Rotation-only grows at the same per-instance rate.** Heap Alloc rose by +227.4 MiB over
  10 pairs (20 recreations), **about 11.4 MiB per recreation**, with no recovery after idle
  and GC. Closing the final map freed about 40 MiB, roughly one live map instance plus its
  renderer state. Everything leaked by the instances that were already destroyed stayed.
- **No Java retention.** After GC the Activities count returns to 1 and Views to 8, and Java
  PSS is flat at about 14–15 MiB. Destroyed `MapCheckActivity`/`MapView` Java objects are
  collected, so the growth is **native-side**.
- Threads grow slightly (+5 in B), and so do SurfaceFlinger layers: +2 per open/close cycle in
  B, never reclaimed. The leftover layers are named after destroyed `MapCheckActivity` records
  (`surfaces-after-C.txt`). This points to renderer surface/GL state surviving
  `MapView.finish()`, but it is not proven.
- **Original 329 MiB result.** Each original cycle created 3 map instances (open plus two
  rotation recreations). 329 MiB / 30 is about 11 MiB per instance, which matches B and C.
  **The original figure survives the controlled comparison.** Its cause is per-MapView-instance
  native allocation that is never freed, not the mixed stack or the short waits.

## Native allocation profiling (heapprofd)

- Feasible: the debug APK is debuggable. A 60 s `android.heapprofd` Perfetto session
  (64 KiB sampling, `process_cmdline` = package) ran during 3 extra open/close cycles on PID 8683.
- The trace (187137 bytes) is at `.cache/lifecycle-audit/parallel-claude/claude-native.pftrace`.
  It is ignored and may be sensitive, and the copy on the device was deleted.
- **Not analyzed**: `trace_processor_shell` is not installed locally, and no global install or
  download was done. Callsite attribution to the Kakao native library is therefore **unverified**.
  Next step: `heapprofd_reports.sh` from the android-performance skill, once an approved
  trace_processor is available.
- HPROF was not taken. The ART Activities/Views counts after GC are enough to rule out Java
  Activity retention. No GC-root path was traced, because the retained memory is not on the Java heap.

## Verdict

- **CONFIRMED (runtime, this emulator):** each MapCheckActivity/MapView instance leaves about
  10.5–11.5 MiB of live native heap after `finish()` and destroy. It persists through 60 s idle
  and forced GC, and grows linearly in both the open/close-only and rotation-only phases. The
  same holds with a single map instance on a clean stack.
- **CONFIRMED:** no retention of Java Activity or View objects.
- **SUSPECTED:** the leak is inside the Kakao Vector Map 2.15.2 native renderer, or is specific to
  SwiftShader GL teardown. SurfaceFlinger layers and threads that are never reclaimed support this.
- **UNVERIFIED:** native callsite (heapprofd trace not analyzed), hardware GPU or physical device
  behaviour, behaviour after more than 10 cycles or under memory pressure (trim/LMK), and whether
  calling some other SDK API would release the memory.
- No production or source fix was made. As already noted, adding `finish()` is not a fix: it is
  present and the leak still occurs.

## Post-run state

PID 8683, stack `MainActivity` only, rotation restored (1/0), APK unchanged, no pm clear,
uninstall or settings change beyond the rotation values that were restored.
