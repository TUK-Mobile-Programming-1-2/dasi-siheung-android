# Map Screen Review — MapCheckActivity → service map (Claude Opus, read-only)

Scope: `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt` (47 lines), with
`DasiApp`/`MainActivity.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml` (Kakao Map `2.15.2`).
Premise: the real map screen is USR-02 (owner: 김예지). We propose a shared wrapper only; no USR-02 code.
No code changed, built, or run. SDK behaviour marked **[verify]** must be checked against the 2.15.2
API docs/sources before implementation.

## Top 3 recommendations

1. **One shared `KakaoMapHost` composable** (`AndroidView` + `LifecycleEventObserver` in a
   `DisposableEffect`) owns create → start → resume/pause → finish. Screens never call MapView lifecycle.
2. **Typed error state, not a single string.** Map `onMapError` to
   `MapError.{MissingKey, Auth, Network, Unknown}`; only `Network`/`Unknown` get a retry button.
3. **Redacted diagnostics + guarded init.** Never log key/key hash; log only error class + code.
   Record whether `KakaoMapSdk.init` ran, and render `MissingKey` if not, instead of starting a MapView.

## 1. Creation, start, SDK init — exception paths

| Point | Current | Risk | Proposal |
| --- | --- | --- | --- |
| `KakaoMapSdk.init` | `DasiApp.onCreate`, only when key non-empty (`MainActivity.kt:33`) | Correct place (process-wide, runs before any Activity incl. the exported debug one). Not wrapped; a throw crashes app start. | Keep in `Application`. Wrap in `runCatching`, store result in a tiny `MapSdkState` (`Ready`/`MissingKey`/`InitFailed`). Wrapper reads it. |
| Key check | Activity re-checks `BuildConfig` (`:24`) | Duplicates init condition; diverges if init fails for another reason. | Single source: `MapSdkState`. |
| `MapView(this)` | Unguarded (`:29`) | Native lib load / GL failure throws in `onCreate` → crash. **[verify]** which exceptions. | Create inside `AndroidView(factory)`; catch `Throwable`-narrowed to `Exception`/`UnsatisfiedLinkError` → `MapError.Unknown`. |
| `map.start(...)` | Unguarded (`:33`) | Synchronous throw (e.g. not initialised) crashes; async errors arrive via `onMapError`. | Same try/catch as creation; both routes feed one `onError`. |
| try/catch scope | none | — | Keep it narrow: only around create+start. Do not wrap `resume/pause/finish` broadly; swallow-and-log there only (`finish` after error must not crash). |

## 2. `onMapError` classification and copy

Current: every error → one string mentioning key/key hash (`:36`). Users cannot fix a key hash; that
copy belongs to developers.

| Class | Detection | User copy (KR, proposal) | Retry |
| --- | --- | --- | --- |
| `MissingKey` | `MapSdkState.MissingKey` (no MapView created) | Debug: current `.env` hint. Release: "지도를 표시할 수 없어요." | No |
| `Auth` | `error is MapAuthException` **[verify class + `errorCode` 401/403]** | "지도 서비스에 연결할 수 없어요. 잠시 후 다시 시도해 주세요." (no key wording in release) | No (config issue; retry loops waste quota) |
| `Network` | `IOException`/`UnknownHostException` in cause chain, or SDK network code **[verify]** | "인터넷 연결을 확인해 주세요." | Yes — recreate MapView (`key(retryCount)` in Compose) |
| `Unknown` | everything else | "지도를 불러오지 못했어요." | Yes, once visible button |

- Keep the classifier a pure `fun classify(e: Throwable): MapError` — the main unit-test target.
- Debug builds may show `MapError` name + code on screen; never the raw message (can echo request data).
- Accessibility: status text should be a live region / `semantics { liveRegion }` so TalkBack announces errors.

## 3. Logging and secrets

- Current code logs nothing itself; comment points to SDK logcat tag `k3f`. SDK logs are outside our control —
  release builds should not rely on them, and reviewers must not paste them into reports unredacted.
- Allowed fields: error class, auth code (401/403), retry count, lifecycle phase, `MapSdkState`.
- Forbidden: `KAKAO_NATIVE_APP_KEY`, key hash / signing cert digest, `.env` contents, full exception
  messages from auth errors. Add a one-line `require(!msg.contains(BuildConfig.KAKAO_NATIVE_APP_KEY))`-style
  check in the logger test, not at runtime.
- Use a single `MapLog` tag, gated by `BuildConfig.DEBUG` for anything beyond class+code.
- `build.gradle.kts` already validates key format and reads `.env` locally — good; ensure `.env` stays in `.gitignore`.

## 4. Lifecycle

Current order: `onResume→resume`, `onPause→pause`, `onDestroy→finish` then `mapView=null`. Matches the v2
pattern, but:

| Issue | Detail | Proposal |
| --- | --- | --- |
| resume before ready | `start()` is async; `onResume` calls `resume()` before `onMapReady`. **[verify]** SDK tolerates this (sample apps do the same). | Wrapper calls resume only if started; idempotent flags `started/resumed`. |
| `onMapDestroy {}` empty | Engine-side destroy is ignored; later `resume()` may hit a dead view. | Set `destroyed=true`, null the `KakaoMap` reference, move state to `Unknown`/retryable. |
| `finish` after error/missing key | `mapView` null in missing-key path — fine; after `onMapError`, `finish()` still called. | Guard with `runCatching`, log class only. |
| Configuration change | Activity recreated → MapView destroyed and rebuilt; camera position lost (fixed `LatLng` today). | Hoist camera (lat/lng/zoom) into ViewModel/`rememberSaveable`; restore in `getPosition()`/`getZoomLevel()`. Do **not** add `configChanges` to manifest. |
| Process death | Same as above via `SavedStateHandle`; SDK re-init happens in `Application`. | Covered by saving camera + selected marker id only. |
| Leaks | Callbacks are anonymous inner classes holding the Activity; fine while `finish()` is called. | In Compose, `onDispose` must call `finish()` and remove the observer. |

Compose wrapper sketch (proposal, not committed):

```kotlin
@Composable
fun KakaoMapHost(camera: MapCamera, onReady: (KakaoMap) -> Unit, onError: (MapError) -> Unit) {
    val owner = LocalLifecycleOwner.current
    var view by remember { mutableStateOf<MapView?>(null) }
    AndroidView(factory = { ctx ->
        MapView(ctx).also { v -> view = v; v.start(lifecycleCb(onError), readyCb(camera, onReady)) }
    })
    DisposableEffect(owner, view) {
        val v = view ?: return@DisposableEffect onDispose {}
        val obs = LifecycleEventObserver { _, e ->
            when (e) { Lifecycle.Event.ON_RESUME -> v.resume(); Lifecycle.Event.ON_PAUSE -> v.pause(); else -> Unit }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); runCatching { v.finish() } }
    }
}
```

Notes: if the host is added while already RESUMED the observer replays `ON_RESUME` (desired). Wrap create/start
in try/catch per §1. `finish()` in `onDispose` also covers navigation away without Activity destroy, which the
Activity version cannot.

## 5. Testable points

| Target | Type | Runs without key/device? |
| --- | --- | --- |
| `classify(Throwable)` (auth 401/403, IOException chain, unknown) | JVM unit | Yes |
| `MapSdkState` from (key empty / init throws / ok) | JVM unit (inject init lambda) | Yes |
| Log redaction (no key / hash in output) | JVM unit | Yes |
| Error UI per `MapError` + retry visibility | Compose UI test with a fake host slot | Yes (emulator, no key) |
| Lifecycle order (resume/pause/finish counts, dispose on nav) | Instrumented, fake `MapController` interface **only if** testing needs it | Emulator |
| Real map render, 401 with wrong key, airplane mode | Manual on device | Needs key — report as manual, not automated |

## Ownership / open points

- USR-02 screen code belongs to 김예지; the wrapper would live in common. Placement needs coordinator decision.
- **[verify]** items: `MapAuthException` name/`getErrorCode`, network error representation, resume-before-start
  tolerance in 2.15.2.
- Mock/unit results are not live map integration evidence.
