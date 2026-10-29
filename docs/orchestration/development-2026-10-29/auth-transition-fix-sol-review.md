# Independent review: auth transition background

**Verdict: Approve** the scoped `MainActivity.kt` change. No blocking defect found in the changed code. This approves an opaque Compose backdrop for the demonstrated compositing mechanism; it does **not** confirm that the installed APK's defect is fixed on a device.

Reviewer: independent Codex verifier, 2026-10-29. I did not author the change. Read the author's report fully before investigating. Review/file ownership: this review document only; source, tests, configuration, manifests, other documentation and other worktrees were read-only. Required Gradle operations updated this worktree's `.cache`.

Workspace throughout: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`, branch `dldnwls07/common`, HEAD `ea71b3a`. Reviewed source SHA-256, checked twice:

```text
7695dbde2a001d8719fc7150f4402fd7cb41ce8011b2c3ce396797ec1cba1bb8
```

Other pre-existing WIP included `core-ui/build.gradle.kts`, `ProviderBottomNavigation.kt`, drawables/tests and reports. None was edited. Build verification used that existing combined worktree state, without isolating or reverting anyone's work.

## Findings

1. **P2 — existing residual startup issue, non-blocking for this diff:** `app/src/main/AndroidManifest.xml:8`. The light framework window theme remains. The new Box exists only once Compose draws, so it cannot cover a starting/preview window or the interval before the first Compose frame, including activity recreation. The author correctly discloses this scope gap at `auth-transition-fix.md:45`. A separate owner must address launch/window resources, including platform splash behavior where applicable; adding this Box does not establish flash-free cold starts. SDK resource resolution proves the light background configuration, not the exact appearance/duration on Terra's Samsung device.

2. **P3 — report overstates the pixel proof:** `docs/orchestration/development-2026-10-29/auth-transition-fix.md:18`, `:26`, `:28`, `:29`. The quoted RGB values are reproducible **after converting the embedded Rec.709 ICC profile to sRGB**, not as raw PNG samples. Coordinates/color conversion are omitted. The “stable” 7.6/8.0 labels are unsafe: 7.6 already shows a faint incoming password-recovery link, and the same empty background continues falling from `(28,30,33)` at 8.0 to `(14,18,20)` at 8.1 and `(10,11,14)` at 8.2. The background is broadly uniform across empty app areas, not literally identical across the whole screen: the system navigation area has different values, and signup frames have small spatial differences. Keep the numerical fit qualitative; these frames do not measure a window color, alpha curve or exact transition duration.

3. **P3 — retest scope needs expansion:** `docs/orchestration/development-2026-10-29/auth-transition-fix.md:64`. The proposed dark-mode push/back recording is useful, but does not cover the newly painted DataStore-loading frame, light mode, theme changes/recreation, IME-visible navigation, rapid/interrupted navigation, or predictive-back completion/cancellation. Predictive back in the actual library also has distinct defaults rather than the ordinary 700 ms fade pair. These remain acceptance checks, not observed regressions or reasons to reject this small source fix.

No finding requires a source change in this diff. The report's installation instructions were not executed.

## Proven independently

### Dependency and transition chain

- `:app:dependencyInsight` resolves both `androidx.navigation:navigation-compose` and `navigation-compose-android` to **2.10.2** for `debugRuntimeClasspath`; this was checked rather than inferred only from the version catalog.
- Inspected this cached artifact:

  ```text
  .cache/gradle/caches/modules-2/files-2.1/androidx.navigation/navigation-compose-android/2.10.2/8b95bbcf8beef9ceffe1e322f853c690fa096e91/navigation-compose.aar
  ```

  Its embedded `classes.jar` SHA-256 is `8e1816e1a18545614ff07113d222512f55228b16edc202c0f8f61645f564cefd`. It is byte-identical to the transformed jar used for `javap` below.
- `DefaultNavTransitions` bytecode explicitly supplies `fadeIn(tween(700))` and `fadeOut(tween(700))`. The tween default mask selects **zero delay** and **FastOutSlowInEasing**. `NavHostKt` selects those defaults when omitted, constructs a `ContentTransform` with both enter and exit, and renders through `AnimatedContent`. This is simultaneous fading, not a sequential fade through an opaque screen.
- Ordinary pop defaults reuse the enter/exit functions. Predictive defaults are separately `fadeIn(spring(dampingRatio=1, stiffness=1600))` for incoming content and `scaleOut(targetScale=0.7)` for outgoing content. The new parent is outside all these transforms.
- Current `MainActivity.kt:76` and its destinations specify no custom transitions. Read-only historical inspection of `e36af9f` also shows phone/ID navigation through an uncustomized NavHost and the old conditional theme/host without a backdrop. This supports the historical explanation without identifying the installed APK.

### Manifest and SDK resolution

- Source manifest `app/src/main/AndroidManifest.xml:8` and debug merged manifest `.cache/build/app/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml:30` both specify `@android:style/Theme.Material.Light.NoActionBar`. The merged MainActivity at line 47 has no overriding theme; `adjustResize` is retained at line 49.
- Actual local SDK directory is `android-37.0`, not `android-37`. Read its framework resources under `/Users/woojin/Library/Android/sdk/platforms/android-37.0/data/res/`:
  - `values/themes_material.xml:993`: NoActionBar inherits the light theme, removing action bar/title only.
  - `values/themes_material.xml:423`: `colorBackground = @color/background_material_light`.
  - `values/themes_material.xml:538`: `windowBackground = ?attr/colorBackground`.
  - `values/colors_material.xml:23`, `:89`: background alias resolves to `material_grey_50 = #FFFAFAFA`.
- No matching night-resource override was found for those Material light theme/background names. No app source code was found replacing MainActivity's window background/theme during these flows.
- Before the diff, theme/host composition was inside `saved?.let`; no app backdrop was emitted while the role flow's initial value was null. During destination fades there was no non-animated opaque app layer below the host. `MaterialTheme`/`DasiTheme` itself supplies composition locals, not a window-sized painted surface.

### Frames and compositing arithmetic

Evidence was read only from the test root's `.cache/phone-qa-2026-10-29/terra/auth-video/`, alongside the full `terra-phone-qa.md`. Visually inspected `lit-7.6`, `lit-7.8`, `lit-8.0` and `transition-18.0` without interacting with a device.

Independent sampling used two methods: a Python standard-library PNG decoder (zlib plus PNG row unfiltering), and ImageIO/CoreGraphics drawing into an explicitly **sRGB** bitmap, invoked through Python `ctypes`. No image files were rewritten. Coordinates are zero-based in the original 1440×3040 images. The following top blank pixel `(720,180)` also equals the left blank pixel `(10,1500)` in all six frames:

| Frame | Raw PNG RGB | ICC-converted sRGB |
| --- | --- | --- |
| lit-7.6 | 23,26,27 | 24,28,29 |
| lit-7.8 | 68,68,70 | 77,77,80 |
| lit-8.0 | 26,28,30 | 28,30,33 |
| transition-17.8 | 12,14,16 | 10,11,14 |
| transition-18.0 | 66,69,70 | 75,79,80 |
| transition-18.2 | 44,47,48 | 50,54,55 |

Additional sRGB controls:

- At `(720,180)`, `bright-8.1 = (14,18,20)` and `bright-8.2 = (10,11,14)`. The separately captured stable `terra/signup.png` gives `(14,15,18)`; it is a screenshot, not an identically encoded video frame.
- At `(720,2990)` in the system navigation area, `lit-7.8 = (46,49,51)` and `transition-18.0 = (36,39,38)`, not the corresponding app-background values above. At `(1420,2700)`, `transition-18.0 = (77,77,82)` and `transition-18.2 = (55,51,57)`.

For two destination backgrounds with alphas `a` and `b`, source-over gives, in a common blend space and draw order, `C = a*D1 + (1-a)*b*D2 + (1-a)*(1-b)*W`. If `D1 = D2 = D` and fade progress is complementary, window contribution is `q = f*(1-f)`, at most 0.25. Thus an unpainted host over a much lighter window can brighten even though **both destination roots paint opaque backgrounds before their animation alpha is applied**.

The author's approximate calculation `0.25*250 + 0.75*26 = 82` is arithmetically correct. Using its near-endpoint colors gives a leak estimate around 0.21–0.23 for the observed 77–80 peak, consistent in scale with this mechanism. It is not a calibrated match: those endpoints are not established stable backgrounds, actual current dark `bg` is `(14,15,18)`, and with that darker baseline the ideal peak is only 73–76. The recording/profile conversion/compression pipeline and installed palette/alpha timing are not established sufficiently to resolve the difference. In particular, 17.8's darker baseline must not silently be replaced with 26 when explaining the signup peak.

Also, 0.25 occurs at the **opacity** midpoint, not necessarily 350 ms: cached easing is cubic Bezier `(0.4,0,0.2,1)`, giving eased progress about 0.7756 and `q≈0.1741` halfway through elapsed time. Maximum leakage would be near 245 ms for an uninterrupted 700 ms pair. Terra's capture report explicitly warns about frame sampling/missed frames. The pictures establish broad transient brightening plus overlapping content; they do not prove a 700 ms runtime duration or uniquely identify the compositor's backing layer.

## Correctness and regression review

- **Opaque, continuous coverage:** `MainActivity.kt:50–56` places the Box inside `DasiTheme` and outside both `saved?.let` and NavHost. It fills the activity's available Compose bounds even with no child. No clipping, alpha, scrolling, animation, padding or input handling is added to that parent. Its background draws before children, so destination transitions cannot fade the parent itself. Coverage starts at the first Compose draw, not at window creation.
- **Correct color scope:** `core-ui/.../Theme.kt:30` defines light `bg = #FFFFFFFF`; line 39 defines dark `bg = #FF0E0F12`. Both have alpha 1. `Ds.colors` at lines 69–70 reads the composition local supplied inside `DasiTheme` at lines 75–84, so this access sees the intended palette. Compiled MainActivity bytecode also contains the fill/background/Box and conditional child inside the theme.
- **Every current destination:** role/email content uses `AuthScaffold` (`feature-auth/.../AuthScreens.kt:67`), painting `bg` before `safeDrawingPadding().imePadding()`. Terms/account use `SignupScaffold` (`Signup.kt:201`); Done paints `bg` at `Signup.kt:355`. All fill available size. Signup changes steps using `when` (`Signup.kt:179`), without a step crossfade. Parent coverage also remains if a destination is temporarily absent or scaled during predictive back.
- **Insets/edge-to-edge:** `enableEdgeToEdge()` and its ordering are unchanged (`MainActivity.kt:45`). The new parent neither consumes nor applies insets. Screen safe-drawing padding remains in the destination; parent background can extend beneath transparent bars. Box's default removal of child minimum constraints does not remove finite maximum bounds; each current destination explicitly fills them. This is static reasoning, not a measured system-bar regression test. System scrims and regions outside the app's drawable bounds are not controlled by this Box.
- **IME:** manifest `adjustResize` and existing destination IME padding are unchanged. There is no extra inset consumption, padding or focus target; the parent paints whichever bounds the activity receives. Keyboard show/hide animation, OEM resize behavior and navigation with a visible IME were not exercised.
- **Back:** no controller, route, transition or handler changes. Existing `SignupRoute` has its own `BackHandler` (`Signup.kt:178`); smooth predictive behavior there was not established before or after this change. The backdrop does not intercept back or gestures. It can cover gaps exposed by library scale transitions; cancellation/completion still require runtime validation.
- **Recomposition/theme switching:** the existing remembered role flow and remembered NavController/start destination remain. No new coroutine, state, side effect or per-frame animation state is introduced. There is one additional layout/draw node; no performance measurement was made. `bg` is read from the current palette, not remembered separately, so system theme recomposition updates backdrop and destinations together. Theme-driven activity recreation still has the pre-Compose light-window limitation.
- **Alternative source candidates inspected:** all of `AuthScreens.kt`, `Signup.kt`, `Theme.kt`, `Components.kt`, and searches across `feature-auth/src/main`, `core-ui/src/main` and app sources. No screen-wide loading/disabled-alpha layer or extra transition was found for these flows. `DsPrimaryButton` opacity is confined to its button (`Components.kt:68`); segmented controls/ripples are confined to components (`Components.kt:80` onward). Terms `AlertDialog` (`Signup.kt:303`) intentionally creates modal dimming only when `viewing` is set; the login→signup callback does not set it. The current graph has no phone/ID tab routes; this fix does not demonstrate reproduction of the old tab flow.

The change is minimal for keeping navigation fades while removing exposure to the window background. Replacing transitions or adding per-screen workarounds is unnecessary for this particular mechanism. It intentionally retains content overlap during fades and does not treat intentional dialog dimming as a defect.

## Proven versus hypothesis

**Proven for this worktree:** dependency defaults, simultaneous transition construction, manifest/theme resource chain in the local SDK, opaque palette colors, placement/continuity of the new parent, the observed frame samples, and successful cached Gradle verification below. Under the source-over mechanism described above, replacing `W` with the same opaque app `bg` removes the light-window contribution from app content during the transition.

**Still hypothesis:** the installed APK used these exact dependency bytes, palette, manifest/runtime theme and activity implementation; that the actual Samsung window behind those specific pixels was exactly `#FAFAFA`; and that this mechanism is the sole cause of Terra's observation. Source history supports it, but the installed binary is not mapped to a revision. SDK 37 framework resources are not a dump of the phone's framework/OEM resources. A whole-window/system animation, other installed-build behavior or capture-pipeline contribution is not excluded. A parent within Compose would not fix a fade applied externally to the entire window. Source review found no such trigger in the current auth graph, which is supporting evidence rather than runtime proof.

**Not claimed:** device confirmation, zero flashes everywhere, a newly executed test suite, or successful real authentication/server integration.

## Commands and actual results

The requested command was executed exactly, from the common root:

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" :core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :app:assembleDebug
```

**Exit 0; `BUILD SUCCESSFUL in 6s`; `141 actionable tasks: 141 up-to-date`.** All actionable tasks were `UP-TO-DATE`, including **both unit-test tasks**, `:app:compileDebugKotlin`, `:app:packageDebug` and `:app:assembleDebug`. Nothing was freshly compiled, packaged or tested by this invocation. Non-actionable/pre-build entries also displayed `UP-TO-DATE`.

The `NO-SOURCE` entries were `:core-data:compileDebugUnitTestJavaWithJavac`, `:core-data:hiltJavaCompileDebugUnitTest`, `:core-ui:compileDebugJavaWithJavac`, `:feature-auth:compileDebugUnitTestJavaWithJavac`, `:feature-auth:hiltJavaCompileDebugUnitTest`, `:feature-provider:compileDebugJavaWithJavac`, `:app:mergeDebugNativeDebugMetadata`, and `mergeDebugNativeLibs` in core-data/core-ui/feature-auth/feature-provider. These are not additional skipped JUnit tests. Gradle reported deprecated features incompatible with Gradle 10; there was no build failure.

Parsed every `TEST-*.xml` under `.cache/build/{core-data,feature-auth}/test-results/testDebugUnitTest/` using `python3 -B`, `glob` and `xml.etree.ElementTree`, summing tests/failures/errors/skipped and inspecting skipped cases:

| Suite | Tests | Passed | Failures | Errors | Skipped | Existing XML timestamps, UTC |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| core-data | 29 | 28 | 0 | 0 | 1 | 2026-10-28 02:04:47 |
| feature-auth | 16 | 16 | 0 | 0 | 0 | 2026-10-29 02:35:07 |
| **Total** | **45** | **44** | **0** | **0** | **1** | **Reused, not rerun** |

Per-class counts: core-data `ApiContractTest=4`, `AuthValidationTest=5`, `OptionsTest=5`, `SessionTest=11`, `SystemRepositoryTest=4` (one skip); feature-auth `AuthViewModelsTest=7`, `PhoneHyphensTest=2`, `SignupViewModelTest=7`. The skip is `SystemRepositoryTest.liveLocalBackend`, an assumption failure because live-backend testing is opt-in via `DASI_LIVE_BACKEND`. No backend was contacted for this review. These tests do not exercise NavHost compositing, theme pixels or MainActivity UI.

Additional dependency verification command:

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle" ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" XDG_CACHE_HOME="$PWD/.cache/xdg" JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew --offline --no-daemon --project-cache-dir "$PWD/.cache/project-gradle" -I "$PWD/.cache/common-init.gradle" :app:dependencyInsight --dependency androidx.navigation:navigation-compose --configuration debugRuntimeClasspath
```

Exit 0; `BUILD SUCCESSFUL in 4s`; one task executed; resolution **2.10.2** as detailed above. No build scan was requested.

Other commands/checks actually performed:

- `pwd`, `git branch --show-current`, `git rev-parse --short HEAD`, `git status --short`, `git diff HEAD -- app/src/main/java/com/dasisiheung/android/MainActivity.kt`, `shasum -a 256 .../MainActivity.kt`: correct root/branch/hash, source diff is five imports plus unconditional theme/Box wrapper around the existing conditional host.
- `git diff --check -- app/src/main/java/com/dasisiheung/android/MainActivity.kt` and `git diff --check`: exit 0, no whitespace errors.
- `git log --oneline -- <MainActivity/manifest paths>` and `git show e36af9f:app/src/main/java/com/dasisiheung/android/MainActivity.kt`: read-only historical graph/background checks; manifest has one listed introduction commit. No fetch/checkout/stash was used.
- `cat`, `nl -ba`, `sed`, `rg`, `rg --files`, `ls` on author/QA reports, project instructions, required reference documentation, build files, merged manifest, local SDK resources and auth/core-ui source: read-only context and line-level checks described above. `git diff HEAD -- core-ui/build.gradle.kts` confirmed its separate WIP adds JUnit test dependency.
- Python `zipfile`/`hashlib` compared embedded AAR classes to transformed jars: three transformed Navigation jars matched the 2.10.2 AAR. Python subprocess calls ran the equivalent of:

  ```sh
  '/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/javap' -c -p -classpath .cache/gradle/caches/9.8.0/transforms/77573a4d1fd8e678cd48d6575eca23dd/transformed/navigation-compose/jars/classes.jar androidx.navigation.compose.DefaultNavTransitions
  ```

  Also inspected `NavHostKt`, animation-core `AnimationSpecKt`/`EasingKt`, activity-compose `ComponentActivityKt`, foundation-layout `BoxMeasurePolicy`, and cached compiled app `MainActivity` with `javap`. Successful bytecode reads; no extracted artifacts were written.
- `python3 -B` in-memory PNG decoding and ImageIO/CoreGraphics sampling: results in the table above. The latter used `CGImageSourceCreateWithURL` → `CGImageSourceCreateImageAtIndex` → `CGBitmapContextCreate` with `kCGColorSpaceSRGB` → `CGContextDrawImage`; sampled `(720,180)`, `(10,1500)`, `(720,1700)`, `(1420,2700)`, `(720,2990)`. Arithmetic/easing script produced 82 for the author's example and 0.775561/0.174066 for elapsed midpoint progress/leak.
- `rg` on `.cache/auth-transition-verification.log` independently found the author's earlier result: core-data test UP-TO-DATE, feature-auth test and app compile/assemble executed; `BUILD SUCCESSFUL in 15s`, 33 executed/108 up-to-date. `stat` found the existing APK at `.cache/build/app/outputs/apk/debug/app-debug.apk` modified `2026-10-29T11:35:10+0900`. This corroborates the author's earlier build report; it is not a fresh build result from this review.
- Unsuccessful probes are not acceptance evidence: `android-37` resource directory was absent (corrected to `android-37.0`); `.cache/gradle/gradle.properties` and one guessed generated source-set-map path were absent; default `python3` had no Pillow (used standard library/CoreGraphics instead); source searches with no matches returned normal nonzero `rg` status. An incidental nonexistent skill-path read returned no content. None required installation or changes.

## Not checked / remaining acceptance

- No ADB, physical device interaction, install/uninstall, emulator, services, extra agents or sessions. **The fix is not confirmed on a device.**
- No rendering of the new APK, Compose UI/screenshot/instrumentation test, lint or release build. The requested cached unit tests/build cannot prove visual behavior, input/layout preservation, frame timing or runtime performance.
- No exact installed APK/source mapping, device framework/window-theme dump, hardware compositor trace or calibrated video color pipeline.
- Runtime acceptance remains with the phone owner: current email→signup and return/role flows, loading frame, light/dark theme changes, IME, interrupted navigation and back gestures. The old phone→ID route is absent from this graph and cannot be claimed retested. Cold-start/preview-window behavior remains a separate manifest/theme issue.

No source/test/configuration fixes were made, and no commit, push, PR, merge, deploy, branch change or stash was performed. Stop after writing this review.
