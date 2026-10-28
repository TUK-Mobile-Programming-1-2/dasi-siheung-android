# Audit probes

These sources are outside normal app test roots. They document observed current
behavior and scope cancellation; they do not fix application code. The stale
role-consumer test intentionally passes when the problematic old callback fires.
It is not an Activity recreation or heap test.

To reproduce from the Android test root, copy this directory into the ignored
.cache/lifecycle-audit/probes directory (merge existing files; do not delete other
work), and use the sibling probes.init.gradle as an init script. It adds the
probe sources only to compileDebugUnitTestKotlin for feature-auth/provider.
Run :feature-auth:testDebugUnitTest :feature-provider:testDebugUnitTest with the
existing Android Studio JBR, Gradle 9.8.0, offline dependencies, and all Gradle,
Android and temporary caches in this Android root as in the project build guide.
The first Java-sourceSet experiment did not execute Kotlin probes; only the
compile-task source experiment with actual probe XML results is counted.

Evidence: auth 37 tests including 5 probes; provider 18 including 1 probe;
55 total, zero failures/errors/skips. No ADB or actual network request ran.
