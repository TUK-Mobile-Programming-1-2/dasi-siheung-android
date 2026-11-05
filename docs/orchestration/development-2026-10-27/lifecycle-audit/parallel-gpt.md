# Independent map memory investigation

Completed: 2026-11-04, continuing the 2026-10-27 review at the user's request.
Reviewer: Codex. The preserved original launch receipt records requested and
effective model `gpt-6.1-sol`, with effort `null` (unspecified). No replacement
model or additional agent was launched by this reviewer. That receipt does not
independently attest the resumed session's effort setting.

## Verdict

**P2 investigation: sustained native allocation growth is corroborated on the
tested API 35 emulator; an application lifecycle omission is not established.**
The independent offline analysis of Claude's previously unanalyzed heapprofd
trace now attributes **98.3% of its positive net sampled bytes to call stacks
through the emulator guest's gfxstream GL buffer machinery**. Kakao render and
buffer-creation functions are upstream callers. This substantially narrows the
investigation, but does not prove which component failed to release resources,
whether a bounded cache would eventually plateau, or physical-device behavior.

Do not report either "Kakao definitely leaks" or "Java leaks are impossible."
No causal source fix is justified by the evidence yet; adding `finish()` would
duplicate an existing lifecycle call.

## Authority, scope and artifact identity

- This reviewer performed **no adb commands, device operations, emulator starts,
  app builds, installs, source fixes, dependency changes or Git mutations**.
  Runtime measurements below belong to Claude, not an independent runtime run.
- Writes are confined to `.cache/lifecycle-audit/parallel-gpt/` and this originally
  assigned report path. The earlier reports were subsequently archived; their
  current read-only location is
  `docs/orchestration/archive/development-2026-10-27/lifecycle-audit/`.
- On resumption, Orca reported the old dispatch as failed/process_exited and
  fenced its consumer. The consuming check was not retried and no completion
  signal was sent against those settled IDs. Work continued under the user's
  direct instruction, without taking over the old Run.
- Historical APK SHA-256:
  `11a7b9f3d1a68ff3b334b38a51d9639ae02292bfe5d914c09c5e7a798d25151f`.
  The initial independent hash matched it. Claude's archived preflight records
  the installed APK matching it as well.
- On 2026-11-04 the current local APK hashes to
  `8fdf332b9289d8694c7df313edf3e335911c03fb2c2a70962cdb4626a1b79920`.
  Current `MapCheckActivity.kt` also differs from the historical source. The
  October results **do not validate the current APK**.
- Exact SDK AAR: `com.kakao.maps.open:android:2.15.2`, SHA-256
  `a399e828f9c4c3c9aff06d5893c006d8b47776d113ffba3cc692d15cf49da34a`.
  Its arm64 `libK3fAndroid.so` build ID
  `166832d557f4d14fa5d8a38fae0909e99a5a3f1b` matches the trace mapping.
  ELF metadata identifies a stripped library with dynamic symbols/unwind data,
  but no `.symtab` or DWARF debug sections. Useful exported native names still
  appear in the trace; full native source ownership cannot be reconstructed.

## Function ownership and teardown

The historical `MapCheckActivity.kt:29-40` constructs an Activity-owned native
`MapView` and two anonymous callbacks. Historical lines 43-46 forward
resume/pause and call `finish()`, clear the field, then call `super.onDestroy()`.
The corresponding current lifecycle calls are at lines 54-57. The official
[Kakao lifecycle contract](https://apis.map.kakao.com/android_v2/docs/getting-started/precautions/)
requires resume/pause and documents automatic Activity-associated finishing;
the explicit finish path is consistent with that contract. Its
[quickstart sample](https://apis.map.kakao.com/android_v2/docs/getting-started/quickstart/)
uses the same super/resume and super/pause order. Their order is not a supported
finding here.

**Investigation location, not a confirmed source defect:** historical
`app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt:33-40`
(current lines 38-45). The callbacks access `status`, capturing their Activity.
An SDK or queued callback that outlives teardown can therefore retain the old
screen temporarily. A self-contained Activity/View/callback cycle is collectible;
an external GC root must be established before calling it a Java leak. No such
root was obtained. A late-callback guard would be defensive hardening, not a
demonstrated fix for the observed native growth.

MapCheckActivity does not use Compose `AndroidView` or a ViewModel. The reviewed
application's map references were local to this debug Activity; its map is not
stored in an application singleton or long-lived ViewModel. The historical
`DasiApp` initializes the SDK with an Application, and SDK bytecode additionally
uses `getApplicationContext()`. Auth's separate callback/navigation concern and
Main/Provider's `collectAsState()` observations in the earlier audit do not
establish a causal path to this native growth. Adding `DisposableEffect` to this
native Activity is not justified.

Independent `javap -c -p` inspection of the exact AAR establishes the GL path:

```text
Activity.onDestroy
  -> MapView.finish
  -> KGLSurfaceView.finish
  -> GLSurfaceView.requestExit: queue a GL-thread Runnable
       -> GLMapRenderer.onEngineStop
       -> EngineHandler.stop -> native stop(handle), then zero handle
       -> post a main-thread Runnable
            -> GLThread.requestExitAndWait(timeout)
            -> removeVsyncCallback
```

`MapView.finish()` also removes its surface child; it does not null its internal
surface field. Neither that field nor retained callback fields alone prove an
external root. SDK `MapViewHolder` retains its lifecycle callback and ready
callbacks during operation, clears render-view entries on engine stop, and posts
callback work to the main queue. `RenderCallback.OnVsync` holds the surface and
reposts itself; teardown has an explicit removal path. That is a specific HPROF
root candidate if cleanup fails, not evidence that removal actually failed.

Crucially, `finish()` returns after enqueueing work. Also,
`EngineHandler.stop()` calls `callEngineStopped()` **before** invoking native
`stop(handle)`: even receiving `onMapDestroy()` is not a demonstrated barrier for
all native/driver memory reclamation. Framework Activity destroy events measure
neither native completion nor Vsync removal. SDK auth work and posted callbacks
can also extend short-lived references during startup/teardown. No permanent
auth-thread or callback leak was measured by this reviewer.

## Graphify use and limits

At the user's request, the installed Graphify 0.9.96 wrapper was adapted only
inside the assigned cache to redirect all graph, temporary and XDG output there.
Its backend remains `none`, extraction `--code-only`, and project ignore rules
exclude credentials, generated builds, references and documentation. No shared
wrapper/configuration or global installation was changed.

The current-source build indexed 58 code files into 1,136 nodes and 2,798 edges.
`explain MapCheckActivity`, `query MapView`, `path MapCheckActivity MapView` and
`affected MapCheckActivity` were run. The graph locates Activity lifecycle
methods, the Activity's MapView field and the two callbacks, supporting focused
source inspection. It does not resolve external SDK implementation calls. It
also represents some `super.on...()` calls as self edges; these are not evidence
of runtime recursion. Three other Kotlin files produced parser warnings, so
the graph is an exploration aid rather than a full program proof. In particular,
"No affected nodes" is not proof of no dependency. The graph reflects the
November source, not the frozen October APK.

Artifacts: `.cache/lifecycle-audit/parallel-gpt/graphify-out/`, `map-explain.txt`,
`map-query.txt`, `map-path.txt`, `map-affected.txt` and `graphify-build.log`.

## Experimental flaws and controlled cross-check

The original `.cache/lifecycle-audit/map_cycles.py:13-20` starts from an existing
task, presses Back without asserting the destination, and combines open, two
rotation recreations and Back per cycle. Rotation waits are 0.7 s and post-Back
wait is 1 s. It does not assert SDK readiness, task contents or a constant PID;
the PID is sampled separately from meminfo. Its final lifecycle event collection
is not bounded to each individual cycle. Thus 10 cycles mean approximately 30
map constructions, not 10 equivalent single-instance tests.

The original PID 4497 raw samples nevertheless contain an important signal:
Native Heap **Alloc** rises from 172,836 to 503,382 KiB while Free stays near
20 MiB. Pure residency of already-freed malloc pages cannot fully explain that
Alloc increase; live SDK/driver caches or unreleased allocations still can.
The later GC sample has Alloc 502,074 KiB despite higher PSS, illustrating their
different meanings. Some earlier JSON "native_heap_pss" values were actually
App Summary Native Heap/private-dirty values; the corresponding native-row PSS
is close but different. The [Android dumpsys reference](https://developer.android.com/tools/dumpsys#meminfo)
distinguishes allocator bookkeeping, PSS and live object counts.

Claude's controlled run substantially addresses the mixed-stack/short-wait
confounds. Independent parsing verified all 39 saved meminfo samples, one PID
per phase, 6 s waits in the script, and the saved task checks. It used separate
fresh processes, MainActivity as a stable return screen, 10 open/close-only
cycles and 10 rotation pairs. This is one map atop MainActivity, not one total
Activity in the entire task.

| Phase / PID | Native Heap Alloc, initial → after idle/GC (KiB) | Interpretation |
| --- | ---: | --- |
| A no-map idle / 7640 | 20,155 → 20,064 | Essentially flat over about two minutes |
| B 10 open/close cycles / 7849 | 20,050 → 127,580 | +105.0 MiB; about 10.5 MiB per creation |
| C 10 rotation pairs, map open / 8683 | 73,359 → 305,935 | +227.1 MiB over 20 recreations |
| C final Back and GC / 8683 | 305,935 → 265,576 | About 39.4 MiB released; much of accumulated growth remains |

After B recovery and C closure, Activities/Views/ViewRootImpl return to 1/8/1.
That is strong evidence against accumulating whole old Activity/View trees at
those endpoints. It is not a GC-root analysis and does not rule out all Java
objects, wrappers or JNI roots. HPROF was not captured. The archived Claude
report's blanket "no Java retention" claim is therefore too broad.

The script's readiness predicate only rejects three status strings and can
return true for empty/invalid XML or an unrelated screen; it does not positively
assert a parsed map hierarchy. All 21 saved readiness flags are true, but are
weaker than 21 independently verified renderings. Stack checks and saved
screenshots are separate supporting evidence. Rotation task-record identity
alone does not prove a particular Java Activity instance was recreated.

SurfaceFlinger layer counts include leftovers across phases; force-stopping the
app is not an emulator/graphics-service reset. In B the count increases from 9
to 29. This is an additional lead, not proof that those layer names account for
the app's malloc bytes. Threads plateau or drop, rather than increasing by one
per historical instance. The unexplained earlier 4497→7060 transition is never
combined with a within-phase series; the coordinator reported external install
activity, but this reviewer did not independently reconstruct its timing.

## New offline native allocation attribution

Input: `.cache/lifecycle-audit/parallel-claude/claude-native.pftrace`, 187,137 bytes,
SHA-256 `85bfdd43b1386dc9faee5f354e74e0b330c500e35a12b1080056618a58747f84`.
Claude reports recording three extra open/close cycles on PID 8683. This review
analyzed that existing file without a new capture.

An official Perfetto v59.1 mac-arm64 trace processor was downloaded into the
assigned cache and verified against its official loader's SHA-256
`8488edbefadfc4be152cda1d42d9bfcede8b47638295eb85eb3bad8cd148fdf4`.
The loader itself was not executed, avoiding its default global cache.
The Android Performance skill's `heapprofd_reports.sh` completed successfully,
followed by explicit SQL queries for all positive-callsite ancestors, PID/dump
points and nonzero error/data-loss stats.

- PID 8683; heap `libc.malloc`; 1,125 allocation rows; one allocation dump point.
- Net sampled allocation estimate: **31,047,680 bytes (29.6 MiB)**.
- Six positive callsites traversing gfxstream total **30,523,392 bytes (29.1 MiB),
  98.3% of positive net bytes**. The largest is 23,609,344 bytes (22.5 MiB).
- The dominant allocation path includes
  `EngineHandler.render` → Kakao `GraphicsDevice::createVertexBuffer` /
  `RenderingContextGLES2::makeBufferObject` →
  `GL2Encoder::s_glBufferData` (`libGLESv2_enc.so`) →
  `gfxstream::guest::GLSharedGroup::updateBufferData` →
  `gfxstream::guest::BufferData` (`libOpenglCodecCommon.so`) → malloc.
  Other sizable samples originate in Kakao initialization and enter the same
  guest buffer path.
- Queried nonzero error/data-loss stats: none. Missing/non-finalized profiles,
  overwritten trace bytes and packet-loss counters are zero. These health
  checks improve confidence without making sampling exhaustive.

[Perfetto documents](https://perfetto.dev/docs/data-sources/native-heap-profiler)
that heapprofd tracks sampled allocation/free call stacks. These are estimated
outstanding bytes from the capture, not all pre-existing process memory or a
native reachability proof. With a single dump point and no cycle/teardown
markers, the trace cannot by itself assign lifetimes to specific dead maps or
establish the reported 60 s recording duration from `trace_bounds` (its bounds
are degenerate). Its roughly 30 MiB signal is consistent with three additional
creations; that correspondence is inference.

The guest driver is now implicated more specifically than "SwiftShader".
The trace does not show a dominant SwiftShader allocation frame or prove host
renderer behavior. It also does not establish whether Kakao omitted a GL
release, the guest driver retained buffers, a shared context still owned them,
or another lifetime rule applies. A caller's presence on an allocation stack
does not decide who violated the release contract.

Sanitized attribution and raw local SQL outputs are under
`.cache/lifecycle-audit/parallel-gpt/heapprofd/`. Raw trace remains in Claude's
ignored cache. No credentials, auth payloads, unrestricted logcat or heap data
are copied into this report.

## Falsifiable next experiment and fix threshold

The smallest next runtime experiment is **three open/close-only cycles with
periodic native heap snapshots and explicit teardown markers**, performed by
the authorized exclusive device controller, not this reviewer. Preserve the
exact frozen APK (the current debug output has been overwritten), renderer,
camera, warmup and waits. Capture a pre-map point, a point after each verified
Back/settle and a final +60 s point in one process; record native Alloc/PSS and
engine/GL-thread teardown completion without SDK auth payloads. Analyze the
gfxstream buffer callsites at each point rather than summing cumulative dumps.

Then repeat the same bounded experiment on a physical GPU device or a separately
authorized graphics backend, retaining build and flow identity. This is needed
to distinguish an emulator-specific graphics path from a general SDK problem;
no device or renderer change was performed here.

| Hypothesis | Evidence that would support it | Evidence that would weaken it |
| --- | --- | --- |
| Destroyed Activity retained by callback/root | Post-GC HPROF root through Vsync/queued SDK callback to a destroyed screen | No old screens after cleanup; only native buffer growth |
| Freed allocator pages remain resident | Alloc returns near warm baseline while PSS stays high | Alloc remains proportional to dead maps, as observed so far |
| Bounded warm cache / delayed cleanup | Fixed-workload live allocation plateaus or releases after verified teardown | Similar per-cycle outstanding growth persists after warmup and longer waits |
| Emulator guest GL retention | Outstanding gfxstream buffers reproduce only on emulator backend | Equivalent unexplained accumulation on physical hardware |
| SDK release misuse/bug | Paired GL allocation/release or native ownership evidence shows a specific missed release | Proper releases with accumulation confined to emulator driver |

Until one path is demonstrated, do not disable Activity recreation, hoist the
MapView into a ViewModel, reuse an Activity indefinitely, add arbitrary delays
as a fix, or call undocumented native cleanup. If a missing release is proven,
fix its actual owner and repeat the same controlled experiment on the exact
candidate APK. Application source remains unchanged by this review.

## Checks completed and still unrun

Completed: exact AAR/JAR bytecode and ELF metadata inspection; historical APK
hash verification; original script review; independent parsing of 39 Claude
samples and saved checks; native trace attribution and health queries;
Graphify build/query/explain/path/impact; source checks against graph findings;
official SDK/Android/Perfetto documentation review. Local evidence JSON/CSV and
report validation are recorded in the assigned cache.

Unrun by this reviewer: every runtime/device case, builds/tests, HPROF/GC-root
analysis, native reachability, GL object deletion tracking, periodic native
snapshots, physical-device/alternate-backend comparisons, memory-pressure/trim
or long-run plateau checks, sensitive startup/auth delay races, and validation
of the current November APK. No leak-free or production acceptance is claimed.
