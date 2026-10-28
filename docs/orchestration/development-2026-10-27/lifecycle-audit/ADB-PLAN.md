# Device verification plan — initial runbook

Follow-up: selected emulator cases were executed; see RUNTIME.md and
runtime-evidence.json for exact results. Unlisted cases remain unverified.

No target was connected during the initial audit. These steps are a runbook, not results.
All host artifacts must remain under this Android root's .cache/lifecycle-audit.
Do not write to /tmp or global tool settings, clear application data, uninstall an
existing signed app, run a backend, or change another repository.

1. Run adb devices -l and choose one exact serial for every command. Resolve the
   target app/activity. Confirm APK source revision, package identity, version,
   signing compatibility, SDK/API/GPU and Kakao package/keyhash registration.
   If update signing is incompatible, preserve the existing app and stop that
   installation; a differently named QA package also needs its own Kakao setup.
   Never emit or archive the native key, SDK auth headers, phone/OTP/password.
2. Capture only relevant PID/event logs and process metadata. Avoid clearing a
   device-wide log buffer or taking unrestricted SDK/network log dumps. Lifecycle
   event tag names vary by Android version: verify available am_/wm_ lifecycle
   events before relying on them. No custom lifecycle trace was added here.
3. Verify MainActivity role/save flow, phone/ID, signup, recovery and provider:
   idle rotation, rotation with delayed work, Home/resume, lock/unlock. Verify
   navigation reaches the current screen once, input/draft behavior matches the
   chosen policy, timers reflect actual elapsed time and operations do not double.
   Preserve the original accelerometer_rotation/user_rotation values before a
   device setting change and restore both in a finally block. Do not globally
   enable always-finish-activities or change OS process limits as a shortcut.
4. Launch MapCheckActivity normally with working SDK credentials. Verify ready,
   Home/resume, rotation while ready and while auth is pending, immediate back
   while loading, repeated enter/exit and SDK error paths. Observe resume/pause/
   destroy and return without blank renderer/crash. A missing-key fallback is not
   a successful MapView native lifecycle test.
5. For pinch/rotation, a single adb input swipe is NOT multi-touch. Use an already
   inspected, device-compatible multi-pointer instrumentation/helper, or manual
   device gestures with captured evidence. pengdev's helper requires android-cli/
   uiautomator2 setup; none was installed here. Any host venv/output must stay in
   this Android .cache, and helper device dependencies must be identified first.
   Verify camera-change completion/state, not just an injected command exit code.
6. Warm up the SDK, repeat at least 10 matched open/rotate/close cycles and compare
   dumpsys meminfo, process/thread/surface counts and Java/native allocations.
   Memory growth alone is not a leak verdict. A retained Activity needs a heap/GC
   root path or equivalent native evidence. LeakCanary/profiler was not run here.
7. Test true process death separately from rotation. Preserve user work and do not
   use pm clear/uninstall. Verify non-sensitive draft policy and safe re-entry;
   do not persist passwords, OTPs or map/Activity objects merely to pass restore.

Minimum evidence: device/variant/revision, exact action sequence, screenshots,
redacted logs, before/after values, restored device settings, pass/fail/unrun per
case. Do not label a JVM ViewModelStore.clear() test as an Android onDestroy test.
