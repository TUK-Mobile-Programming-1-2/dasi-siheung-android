# Map Screen Review — MapCheckActivity → Production Service Map (Antigravity UI/UX & Resiliency Review)

**Scope**: `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt` (47 lines), along with `DasiApp`/`MainActivity.kt`, `app/build.gradle.kts`, and Kakao Map SDK `2.15.2`.  
**Context**: Screen ownership of USR-02 belongs to Kim Yeji. This review evaluates transitioning debug map code into a robust, accessible, shared Compose wrapper (`KakaoMapHost`) without modifying USR-02 business logic.  
**Mode**: Read-only architecture and UI/UX verification. No production code modified, built, or committed.

---

## Top 3 Executive Recommendations

1. **Decouple Map Lifecycle into a Resilient Shared Compose Wrapper (`KakaoMapHost`)**:  
   Encapsulate `MapView` instantiation, asynchronous `map.start()`, and strict lifecycle transitions (`resume`, `pause`, `finish`) within `AndroidView` and `DisposableEffect(LifecycleEventObserver)`. Guarantee that navigation exits and recompositions reliably release native resources via `finish()`.
2. **Implement User-Centric, Typed Error States with Accessibility Semantics**:  
   Replace raw developer-centric error strings ("check key hash") with typed UI states (`MapUiState.Error`: `Auth`, `Network`, `Engine`, `MissingKey`). Provide actionable recovery (retry buttons for transient network faults; graceful fallback copy without retry loops for permanent 401/403 errors), instrumented with TalkBack `liveRegion` announcements.
3. **Enforce Zero-Secret Diagnostics and Decoupled Pre-flight Verification**:  
   Audit and sanitize all diagnostic outputs to prevent native app keys, signing hashes, and coordinates from leaking into Logcat or UI layers. Guard `KakaoMapSdk.init` in `Application.onCreate` with state tracking (`MapSdkState`) so missing keys fail early at the UI presentation layer rather than crashing the native process.

---

## 1. Creation, Start, and SDK Init — Exception Paths & Guards

### 1.1 Current Implementation Deficiencies
- **Unguarded `KakaoMapSdk.init` (`MainActivity.kt:33`)**: Called inside `DasiApp.onCreate()`. If native libraries fail to load (e.g., 32/64-bit ABI mismatch, missing dependencies) or invalid arguments trigger runtime assertions, the entire application crashes before rendering any UI.
- **Redundant Key Checks**: `MapCheckActivity:24` duplicates key presence verification. In a production multi-screen setup, each screen repeating `BuildConfig` inspection leads to divergence.
- **Direct `MapView(this)` Instantiation (`:29`)**: Instantiating `MapView` triggers OpenGL ES context acquisition and native library loading. Unsupported emulators, GPU driver crashes, or low-memory conditions throw unhandled `Throwable`/`UnsatisfiedLinkError` directly inside `onCreate`.
- **Asynchronous vs. Synchronous `map.start(...)` Failure (`:33`)**: While asynchronous runtime failures flow through `onMapError`, synchronous failures (e.g., calling start when SDK init was skipped) throw immediate unchecked exceptions.

### 1.2 Proposed Guard Strategy & Try/Catch Boundaries
```
[DasiApp.onCreate]
       │
       ▼
runCatching { KakaoMapSdk.init(...) } ──► Updates MapSdkState (Ready | MissingKey | Failed)
                                                │
[Compose Screen / KakaoMapHost] ◄───────────────┘
       │
       ├─► If MissingKey/Failed ──► Render Accessible Fallback UI (No MapView instantiated)
       │
       └─► If Ready ──► AndroidView factory {
                           runCatching { MapView(context).also { it.start(...) } }
                               .onFailure { emit MapUiState.Error(it) }
                        }
```

- **Try/Catch Scope**:
  - **Narrow & Targeted**: Only wrap the allocation of `MapView` and invocation of `map.start()` in the Compose factory.
  - **Swallow & Log Only for Cleanup**: Do not wrap standard UI rendering in broad catch blocks. Guard `mapView.finish()` inside `onDispose` with `runCatching` to prevent secondary crashes when tearing down an already broken native engine.

---

## 2. `onMapError` Classification, Accessible Copy, and Retry Policies

### 2.1 Error Classification Matrix
The debug activity displays a single developer-oriented message: `"지도를 불러오지 못했어요. 키·키 해시·카카오맵 사용 설정을 확인해 주세요."` In production, end-users cannot resolve key hashes or console permissions; such copy erodes trust and fails UX standards.

| Error Category | Identification / Cause Chain | Production User Copy (KR) | Recovery / Action | A11y & TalkBack Support |
| :--- | :--- | :--- | :--- | :--- |
| **Missing Key / Misconfiguration** | `MapSdkState.MissingKey` or pre-init check | "지도를 표시할 수 없습니다." | None (Contact support). Avoid dead-end retry loops. | `accessibilityHeading`, read out fallback prompt. |
| **Authentication & Quota** | `MapAuthException` (HTTP 401 Unauthorized / 403 Forbidden / Daily Quota exceeded) | "지도 서비스를 일시적으로 이용할 수 없습니다. 잠시 후 다시 확인해 주세요." | No retry button (retries burn quota and repeatedly fail). Provide navigation back. | `liveRegion = Assertive`, focus shifted to primary back button. |
| **Network & Connectivity** | `IOException`, `SocketTimeoutException`, `UnknownHostException` in cause chain | "네트워크 연결이 불안정합니다. 연결 상태를 확인하고 다시 시도해 주세요." | Explicit **"다시 시도" (Retry)** button. Recreates or re-triggers `map.start()`. | Announce retry status dynamically upon button click. |
| **Engine / OpenGL / Render Error** | `OpenGLException`, `OutOfMemoryError`, GL context loss | "화면을 불러오는 중 문제가 발생했습니다." | Single retry button or reset camera view. | Announce error banner clearly without technical jargon. |

### 2.2 UX State Transitions
- **Loading State**: Display a subtle, non-blocking skeleton or branded loader overlay (`status.text = "지도 불러오는 중…"` replaced with Compose shimmer/circular progress).
- **Error Overlay**: Layered cleanly on top of the map container with full touch isolation so broken map surfaces do not receive erratic gestures.
- **Retry Mechanism**: Implemented in Compose using a hoisted key (e.g., `key(retryTrigger)`), enabling clean reconstruction of the view hierarchy without activity recreation.

---

## 3. Diagnostic Logging and Secret Sanitization

### 3.1 Security & Redaction Boundaries
- **Debug Artifact Leaks**: The existing codebase notes: `For 401/403 causes see logcat "k3f"`. SDK internal tags are outside application code control, but internal wrapper logs must enforce strict privacy boundaries.
- **Strictly Prohibited in Logs & Telemetry**:
  1. `BuildConfig.KAKAO_NATIVE_APP_KEY` (or any portion thereof).
  2. Signing certificate SHA-1/SHA-256 digests ("Key Hashes").
  3. Raw HTTP response bodies containing authorization headers.
  4. Precise user coordinates in crash traces without explicit user consent.
- **Permitted Diagnostic Telemetry**:
  - Normalized error classes: e.g., `MapError.Auth(code = 401)`.
  - Lifecycle state machine events: `INIT_REQUESTED`, `ATTACHED`, `READY`, `DESTROYED`.
  - Retry attempt counters: `attempt = 1, 2`.

### 3.2 Diagnostic Logger Design
All diagnostic logs should pass through an isolated logger that asserts sanitization during unit tests:
```kotlin
// Conceptual design for safe logging
fun logMapDiagnostic(event: String, error: Throwable? = null) {
    if (!BuildConfig.DEBUG) return
    val sanitizedMessage = error?.let { "${it::class.java.simpleName}: ${it.message?.take(64)}" }
    Log.d("DasiMapHost", "[$event] $sanitizedMessage")
}
```

---

## 4. Lifecycle Management, Engine Destruction, and Compose Architecture

### 4.1 Defects in Current Activity Lifecycle
1. **Resume Before Ready Race**: `map.start()` is asynchronous. When an activity launches, `onResume()` calls `mapView?.resume()` before `onMapReady()` fires. While Kakao SDK v2 generally queues this internally, rapid backgrounding during startup can cause race conditions or uninitialized surface attachments.
2. **Empty `onMapDestroy()`**: `onMapDestroy()` currently has an empty body. If the native map engine drops its surface or gets killed by memory trimming, the wrapper retains stale references to `KakaoMap`, causing crashes on subsequent user interactions.
3. **Configuration Changes & Process Re-creation**: Rotating the device or changing dark mode triggers Activity recreation. Hardcoded coordinates (`LatLng.from(37.3786, 126.7307)`) reset the camera every time, discarding user pan/zoom context.

### 4.2 Modern Compose Architecture (`KakaoMapHost`)
By encapsulating the map inside a Compose wrapper, lifecycle handling binds to both the UI composition and the parent `LifecycleOwner`:

```kotlin
@Composable
fun KakaoMapHost(
    modifier: Modifier = Modifier,
    cameraPosition: LatLng,
    onMapReady: (KakaoMap) -> Unit,
    onMapError: (MapUiError) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapViewInstance by remember { mutableStateOf<MapView?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            MapView(ctx).also { view ->
                mapViewInstance = view
                runCatching {
                    view.start(
                        object : MapLifeCycleCallback() {
                            override fun onMapDestroy() {
                                // Clear reference and notify state holder
                            }
                            override fun onMapError(e: Exception) {
                                onMapError(classifyMapError(e))
                            }
                        },
                        object : KakaoMapReadyCallback() {
                            override fun onMapReady(kakaoMap: KakaoMap) {
                                onMapReady(kakaoMap)
                            }
                            override fun getPosition(): LatLng = cameraPosition
                        }
                    )
                }.onFailure { throwable ->
                    onMapError(classifyMapError(throwable))
                }
            }
        }
    )

    DisposableEffect(lifecycleOwner, mapViewInstance) {
        val view = mapViewInstance ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.resume()
                Lifecycle.Event.ON_PAUSE -> view.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { view.finish() }
            mapViewInstance = null
        }
    }
}
```

### 4.3 Key Architectural Benefits
- **Scoped Teardown (`finish()`)**: When the user navigates away from the map tab in Jetpack Navigation, Compose triggers `onDispose`, releasing native OpenGL textures and threads immediately, rather than waiting for Activity destruction.
- **State Hoisting**: Camera coordinates and zoom levels can be hoisted to a `ViewModel` backed by `SavedStateHandle`, ensuring seamless recovery across configuration changes and system-initiated process termination.

---

## 5. Testability and Verification Matrix

Because map SDKs rely heavily on native binaries and live authentication, the architecture must separate testable pure logic from platform-bound components:

| Verification Target | Test Strategy | Execution Environment | Device / Key Required? |
| :--- | :--- | :--- | :--- |
| **Error Classifier (`classifyMapError`)** | JVM Unit Test | Local JVM / CI | **No** (Mock exceptions & check `MapUiError` type) |
| **Log Sanitizer** | JVM Unit Test | Local JVM / CI | **No** (Assert output does not contain mock keys/hashes) |
| **UI State Rendering** | Compose Preview & Robolectric Tests | Local JVM | **No** (Render Loading, Error, and Fallback states directly) |
| **Lifecycle Transitions** | AndroidX Compose UI Test (`createComposeRule`) | Android Emulator | No (Mock `MapView` or check observer callbacks) |
| **Native Map Rendering** | End-to-end Smoke Test | Physical Device | **Yes** (Valid Kakao Native App Key + registered Key Hash) |

---

## Summary Checklist for USR-02 Integration

- [ ] Wrap `KakaoMapSdk.init` in `DasiApp` with `runCatching` to produce an immutable `MapSdkState`.
- [ ] Implement `classifyMapError(Throwable): MapUiError` with localized, non-technical Korean user copy.
- [ ] Provide explicit retry triggers for network failures, while disabling retries for authentication failures.
- [ ] Provide TalkBack announcements via `liveRegion` for dynamic status and error alerts.
- [ ] Build the shared `KakaoMapHost` component with lifecycle-bound `AndroidView` and `DisposableEffect`.
- [ ] Ensure all native release logic (`view.finish()`) is safely guarded against double-destruction.
