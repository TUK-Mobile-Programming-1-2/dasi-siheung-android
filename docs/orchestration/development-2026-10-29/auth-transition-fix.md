# Auth transition grey veil — investigation and fix (common Claude)

## Lease
- 2026-10-29 11:34 KST: common Claude is the sole writer of `app/src/main/java/com/dasisiheung/android/MainActivity.kt` and this file. Feature-auth files were read only, and none needed changes. core-ui and its report were not touched.
- Pre-existing worktree state: HEAD `ea71b3a`. The only untracked file was `docs/orchestration/development-2026-10-26/common-report.md`; it was preserved.

## Symptom (Terra, installed Oct-28 APK, not mapped to current source)
- During phone→ID tab navigation and ID→signup, a screen-wide grey veil appears for a moment. It covers the status-bar region too, and both screens' content shows through at once.
- Evidence: `terra-phone-qa.md`, and `.cache/phone-qa-2026-10-29/terra/auth-video/lit-7.6/7.8/8.0.png` and `transition-17.8/18.0/18.2.png` under the test root. Severity is medium.

## Evidence: what is established
1. **NavHost default transition (dependency bytecode).** I inspected Navigation Compose 2.10.2's `androidx/navigation/compose/DefaultNavTransitions` with `javap`, from the AAR in the local `.cache/gradle`. It defines `enterTransition = fadeIn(tween(700))` and `exitTransition = fadeOut(tween(700))`.
   - The old graph and the current `AuthNavHost` set no transitions, so they use these defaults.
   - The outgoing and incoming screens are therefore both translucent during the same 700 ms.
2. **Window background behind the host.** The merged manifest (`.cache/build/app/.../merged_manifest`) uses `@android:style/Theme.Material.Light.NoActionBar`.
   - In SDK 37 `themes_material.xml`, `windowBackground = ?attr/colorBackground`, which resolves to `background_material_light` = `material_grey_50` = `#FAFAFA`.
   - Before this fix, `setContent` drew nothing opaque between the window and the NavHost, and returned nothing while DataStore was loading.
3. **Pixel check on Terra's frames.** This is qualitative support, not a calibrated measurement (corrected after the Sol review).
   - **Method:** the PNGs carry an embedded Rec.709 ICC profile. The values below are after conversion to sRGB (macOS `sips` → BMP; Sol reproduced them with CoreGraphics into an sRGB bitmap). The raw PNG samples are lower, e.g. 7.8 = (68,68,70).
   - **Coordinates** are zero-based in the 1440×3040 original. The values below come from the blank app background at (700,150), (300,1900) and (20,2700), and Sol's (720,180) and (10,1500).

   | Frame | sRGB | Note |
   |---|---|---|
   | 7.6 | (24,28,29) | already mid-transition: the incoming link is faintly visible |
   | 7.8 | (77,77,80) | peak |
   | 8.0 | (28,30,33) | still settling: 8.1 = (14,18,20), 8.2 = (10,11,14) |
   | 17.8 | (10,11,14) | before the signup transition |
   | 18.0 | (75,79,80) | peak |
   | 18.2 | (50,54,55) | fading back |

   - The real stable dark `bg` is about `#0E0F12` = (14,15,18) (`terra/signup.png` reads (14,15,18)). The 7.6 and 8.0 frames are **not** stable endpoints.
   - **Model:** two opaque screens crossfading over a window `W` leak about f·(1−f)·W, at most 0.25 at the opacity midpoint. With `W` = #FAFAFA (250) and `bg` ≈ 14, the ideal peak is ≈ 0.25 × 250 + 0.75 × 14 ≈ 73. The observed 75–80 is the same order of magnitude.
     - The capture/ICC/compression pipeline, the real alpha curve (FastOutSlowIn) and frame timing are unknown, so this is a fit in scale, not a match.
     - The peak is at the opacity midpoint (≈245 ms into an uninterrupted 700 ms pair), not at 350 ms. The frames do not measure the duration.
   - The brightening is broadly uniform across empty **app** areas. The system navigation bar region differs (e.g. 7.8 at (720,2990) = (46,49,51)), and signup frames have small spatial differences. This fits a backdrop behind the app content, not a ripple or a per-component effect. It does not by itself identify which compositor layer is behind.

## What remains hypothesis
- The exact binary of the installed APK is unknown. The conclusion that the same NavHost default and window theme were in that build is inferred from git history: the manifest theme and the unanimated NavHost have not changed since the scaffold.
- A system-level (window or activity) animation cannot be fully excluded without a device run, but no activity change happens in these flows: one Activity, Compose-only navigation.
- The phone's framework/OEM resources may differ from SDK 37's `#FAFAFA`. The capture pipeline's contribution is unknown. A fade applied to the whole window from outside Compose would not be fixed by this layer.

## Fix (minimum)
- `MainActivity.kt`: `DasiTheme { Box(Modifier.fillMaxSize().background(Ds.colors.bg)) { saved?.let { AuthNavHost(...) } } }`.
  - An opaque themed layer now sits continuously under every NavHost destination, so the crossfade blends dark over dark.
  - The same layer covers the DataStore-loading frame, which previously showed the light window.
  - No transitions, ripples or system animations were disabled.
- Tab transitions: the email MVP graph has no phone/ID tab routes (role → email login → signup), so I added no tab-specific transitions.
  - The login→signup push keeps the standard Navigation crossfade. Brief overlapping content is the intended look of a crossfade; the defect was the bright veil.
  - Signup steps switch inside one destination (`when (s.step)`) with no animation, and every screen has an opaque `Ds.colors.bg` root. No feature-auth change was needed.

## Not fixed here (outside lease; proposal)
- `app/src/main/AndroidManifest.xml` still uses a light-only window theme. Before Compose's first frame (cold start, preview window), dark-mode users will still see a `#FAFAFA` window.
- Suggested owner change: a DayNight window theme, or a theme with a dark `windowBackground` under `values-night`. Record this in `requests.md` and leave it to the coordinator.

## Checks (common worktree, all caches in `.cache`; log `.cache/auth-transition-verification.log`)
- Command: the standard verify line (`GRADLE_USER_HOME=$PWD/.cache/gradle … ./gradlew --offline --no-daemon --project-cache-dir … -I .cache/common-init.gradle :core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :app:assembleDebug`). Exit 0, BUILD SUCCESSFUL.
- feature-auth: 16 tests, 0 failed, 0 skipped. These reran (XML at 2026-10-29T02:35Z).
- core-data: UP-TO-DATE, because its inputs did not change. The last XML is 29 tests, 0 failed, 1 skipped (opt-in `liveLocalBackend`).
- `:app:compileDebugKotlin` and `:app:assembleDebug` ran and produced `.cache/build/app/outputs/apk/debug/app-debug.apk` (2026-10-29 11:35 KST).
- `git diff --check` is clean.
- Not run: device, emulator, screenshot, screen recording or Compose UI test. No ADB was used; Terra is the sole phone owner. **The fix is not confirmed on a device.**

## Changed paths
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt`: sha256 `7695dbde2a001d8719fc7150f4402fd7cb41ce8011b2c3ce396797ec1cba1bb8`
- `docs/orchestration/development-2026-10-29/auth-transition-fix.md` (this file)

## How Terra should rerun
1. Install the APK built from this source, `.cache/build/app/outputs/apk/debug/app-debug.apk` in the common worktree.
   - The installed build has a different signature, so `adb install -r` fails. Replacing it needs the user's or coordinator's approval to uninstall or clear app data; this report does not authorize that.
   - Alternatively, use an emulator or test device where a clean install is allowed.
2. **Main check (dark mode):** record the screen through role select → email login → 회원가입. Return with both system back and the top-bar back, then 유형 바꾸기 → role select.
3. **Also cover:**
   - **Loading frame:** cold launch after the role is saved. The first Compose frame should be dark, not light.
   - **Light mode:** the same flow. There should be no darker or grey veil.
   - **Theme switch:** change the system theme while the app is open. Activity recreation may show a pre-Compose window frame (the known manifest issue).
   - **Keyboard visible:** open signup while the login field has focus and the keyboard is up, then go back.
   - **Rapid or interrupted navigation:** tap 회원가입 and immediately go back, then repeat.
   - **Predictive back:** a slow back swipe on signup, released for both cancel and complete. Its library defaults (incoming fade with a spring, outgoing scale to 0.7) differ from the 700 ms fade pair.
4. **Sampling:** sample at ≤0.1 s (denser if possible) in blank app areas. Convert to sRGB the same way for every frame, and record the coordinates.
   - Expected: the blank background stays near the stable `bg` (dark ≈ (14,15,18), light ≈ (255,255,255)). There should be no rise toward ~75 in dark mode, and only the content crossfades.
   - Treat frames next to a transition as in-transition, not as stable endpoints.
5. **Cold start in dark mode:** record it separately. A light flash before the first frame is the known manifest issue above, not this fix.

Review: Sol (gpt-6.1-sol high) approved the source change in `auth-transition-fix-sol-review.md`. Its P3 report notes (pixel overstatement, narrow retest scope) are corrected above. Its P2 (manifest cold-start flash) remains with the manifest owner.

Uncommitted. Stopped for review.

## Follow-up: manifest window theme (2026-10-29 11:59 KST, user direct instruction)
- Owner: `app/` is common Claude's per `development-2026-10-26/work-plan.md`; the test coordinator owns only `app/src/debug/AndroidManifest.xml`. The user directly told me to fix this, which extends my lease to `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/themes.xml` and `app/src/main/res/values-night/themes.xml`.
- **Change:** the app theme is now `@style/Theme.Dasi` instead of `@android:style/Theme.Material.Light.NoActionBar`.
  - `values/themes.xml`: parent Material Light NoActionBar, `windowBackground` = #FFFFFFFF (Ds light `bg`).
  - `values-night/themes.xml`: parent Material NoActionBar (dark), `windowBackground` = #FF0E0F12 (Ds dark `bg`).
  - This covers the frames before Compose draws: cold start, the preview/starting window on API 31+ (which uses `windowBackground`), and activity recreation on a theme change. The debug activities inherit the same application theme.
- **Verified in the build:** the standard verify command exited 0, BUILD SUCCESSFUL (log `.cache/manifest-theme-verification.log`).
  - mergeDebugResources, processDebugMainManifest, processDebugResources and assembleDebug ran.
  - Both unit-test tasks were UP-TO-DATE; the last results are unchanged (45 tests, 44 passed, 1 opt-in skip).
  - The merged manifest has `android:theme="@style/Theme.Dasi"`.
  - `aapt2 dump resources` on the new APK shows `color/dasi_window_bg` () #ffffffff / (night) #ff0e0f12, and `style/Theme.Dasi` has a separate (night) entry with a different parent, with `android:windowBackground` set in both.
- **Not verified:** how the device actually renders the launch, the system splash icon/background on a Samsung device, and status-bar icon contrast before Compose's `enableEdgeToEdge` applies. Device check is still Terra's: run step 5 above (dark-mode cold start), plus the loading-frame and theme-switch items.
- sha256:
  - 57994c58740c297bd4a1a25cb86d45fee7a2c39ae07696ae4ff5bd05bca98bf8  app/src/main/AndroidManifest.xml
  - 5aa078883874a3dfc08b9055c059d2bf93b03d493377d241af691356e02e6582  app/src/main/res/values/themes.xml
  - ebff8c9e8defa882cf9927e32a78caf6aea2660a30b20d17453e8d115ead4e55  app/src/main/res/values-night/themes.xml
