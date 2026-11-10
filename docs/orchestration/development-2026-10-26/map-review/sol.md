# Service-map readiness review

Date: 2026-10-27. Reviewer: dispatched test Codex, task `task_350f61078cb3`, dispatch `ctx_3981a3cce732`.

## Scope, ownership and verdict

This is a read-only review of `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt`, with related initialization and manifest evidence. The only authorized output is this report, owned by this reviewer. No application changes, builds, tests, commits, credential inspection, SDK execution or service requests were performed. Other worktrees, repositories, global settings, Figma and Notion were not modified.

USR-02 belongs to Kim Yeji. Recommendations below concern a reusable map wrapper and a contract to agree with that owner; they do not authorize implementation of the user feature or shared navigation. The debug map is useful setup evidence, but its exception handling and lifecycle need hardening before adoption as a service map.

The three priorities are: isolate synchronous SDK failures including application initialization; classify failures and emit only allowlisted diagnostics; give each map instance one lifecycle/release owner with stale-callback protection.

## Evidence and SDK constraints

Local evidence:

| Location | Observation |
| --- | --- |
| `MapCheckActivity.kt:24–27` | Empty-key branch shows developer setup instructions and skips map creation. |
| `MapCheckActivity.kt:29–40` | Constructor, attachment and `start` have no exception boundary; readiness/error callbacks write directly to a TextView. |
| `MapCheckActivity.kt:34–38` | Destroy callback is empty; errors have one configuration-oriented message; readiness always clears the message. |
| `MapCheckActivity.kt:43–46` | Nullable reference is the sole lifecycle guard; `finish` precedes reference clearing and `super.onDestroy`. |
| `app/src/main/java/com/dasisiheung/android/MainActivity.kt:29–35` | `DasiApp.onCreate` calls `KakaoMapSdk.init` when the key is nonempty, without handling failure. Initialization is not inside MapCheckActivity. |
| `app/src/main/AndroidManifest.xml:4–5` | `.DasiApp` is the configured Application. Direct launches of the debug Activity also pass through application startup. |
| `app/src/debug/AndroidManifest.xml` | MapCheckActivity is debug-only and exported for explicit developer launch. This is not a production route contract. |
| `gradle/libs.versions.toml:17,39` | Declared map dependency is `com.kakao.maps.open:android:2.15.2`. Resolved binary behavior was not inspected. |

Official documentation checked during this review:

- Kakao recommends initialization in Application; its quickstart explains the map-specific codes `401`, `403`, `400`, `429`, `499`, and negative communication codes. These are SDK authentication outcomes, not the application's backend session contract. [Kakao quickstart](https://apis.map.kakao.com/android_v2/docs/getting-started/quickstart/)
- `MapAuthException` exposes `getErrorCode()` and includes connection, timeout, initialization and render-related constants. Its class alone does not mean bad credentials. [Exception reference](https://apis.map.kakao.com/android_v2/reference/com/kakao/vectormap/MapAuthException.html)
- `resume` and `pause` are documented for use after `start`; `finish` terminates the map. The API reference also describes automatic termination with the host Activity. [MapView reference](https://apis.map.kakao.com/android_v2/reference/com/kakao/vectormap/MapView.html)
- Kakao requires host resume/pause forwarding and explains explicit/manual finishing. [Lifecycle precautions](https://apis.map.kakao.com/android_v2/docs/getting-started/precautions/)
- Normal destruction and abnormal termination have distinct callbacks. [Lifecycle callback reference](https://apis.map.kakao.com/android_v2/reference/com/kakao/vectormap/MapLifeCycleCallback.html)
- Release notes describe detach-related automatic finishing since 2.13.5 and an abnormal-termination ANR fix in 2.15.2. They also describe MapLogger controls added earlier. [Release notes](https://apis.map.kakao.com/android_v2/releasenotes/)

These public documents support the review, but do not prove callback thread guarantees, repeated-finish safety, restartability of a finished view, or actual release-log contents for this binary/device combination. Treat those as verification requirements, without upgrading dependencies as part of this review.

## 1. High priority: initialization, creation and start failure boundaries

An Activity-local try/catch cannot catch an earlier failure in `DasiApp.onCreate`. A synchronous failure at `MainActivity.kt:33` can prevent the whole application from opening, including unrelated authentication screens. Application is an appropriate initialization location; the problem is the missing failure contract, not its placement in that file.

Propose a small application-scoped initialization result such as `Unconfigured`, `Initialized` or `InitializationFailed`, with sanitized diagnostics. Invoke initialization once per process using application context; keep MapView and Activity references out of that holder. A successful init invocation is not proof that asynchronous authentication or rendering will succeed. Do not retry global initialization on every recomposition or every network Retry tap. Review supported reinitialization semantics before allowing any later reattempt.

Separate the following boundaries instead of wrapping all of onCreate or the composable body:

| Boundary | Recovery contract |
| --- | --- |
| SDK initialization | Record unavailable configuration/initialization state; keep unrelated app features usable. Never expose the key or raw exception. |
| `MapView(context)` | Publish map-unavailable state if construction fails. No assignment exists when a constructor fails; cleanup must tolerate that. |
| View attachment and `start` invocation | Keep ownership of an allocated view even if attachment/start fails; detach/release it through the same best-effort cleanup path. Show an actionable failure instead of leaving Loading forever. |
| Asynchronous `onMapError` | Classify and stop the current attempt. A try/catch around `start` does not catch later callback failures. |
| `resume`, `pause`, `finish` | Record the failing stage, stop further invalid operations, and ensure reference cleanup/observer removal still happens. A cleanup exception must not prevent superclass lifecycle completion. |

Catch concrete supported recoverable exception types where established. At an SDK isolation boundary, a narrowly scoped `Exception` fallback can turn an otherwise unclassified SDK runtime failure into a safe unavailable state; do not surround unrelated application logic with it. If suspend adapters are introduced, rethrow `CancellationException`. Do not use blanket `Throwable` suppression or claim this can recover native crashes, ANRs, out-of-memory conditions or arbitrary linkage failures. A separately handled known native-library capability failure would need explicit evidence and a narrowly named policy.

Make failure cleanup reentrancy-safe: invalidate the active attempt before calling SDK cleanup, preserve the original failure category, and clear references/remove observers in finally paths. Do not call `finish` recursively from a destroy callback. Keep all view/lifecycle mutations serialized on the UI thread; callback delivery threading was not established here, so normalize delivery before touching views or UI state.

## 2. High priority: classify errors, provide recovery and protect diagnostics

At `MapCheckActivity.kt:36`, a connection failure, quota issue and renderer failure all become a key/key-hash/settings instruction. End users cannot repair developer credentials. There is no Retry action and no app-owned structured diagnostic event. The current code does not print the key or exception payload itself; that is a useful property to retain.

Proposed classification and copy are wrapper policy suggestions, with English wording for later localization:

| Evidence | Category | User message and recovery |
| --- | --- | --- |
| Missing configuration or recorded init failure | Configuration / initialization | "The map is currently unavailable." Keep Back/other agreed screen actions available. Do not display `.env`, keys or rebuild instructions in service UI. |
| `MapAuthException.errorCode` is 401 or 403, or a confirmed invalid-key constant | SDK authentication / authorization | "The map is currently unavailable. Please try again later." No immediate repeated Retry loop, app logout, OTP flow or backend token refresh. Exact key/hash/settings cause remains unproven without private operator investigation. |
| Documented timeout/connect codes (including -2/-3/-4 and 499), or an established transport cause | Network / timeout | "Unable to connect to the map. Check your connection and try again." Explicit Retry, one attempt in flight. Connectivity status is only a hint, not proof the vendor is reachable. |
| SDK code 429 | Capacity / quota | "The map is busy. Please try again later." Delay/disable rapid retry; do not invent a Retry-After value. |
| SDK code 400 or confirmed initialization-parameter error | Request / configuration | Safe unavailable message; operator diagnosis. Do not promise that tapping Retry repairs configuration. |
| Confirmed renderer failure | Rendering / capability | "The map could not be displayed." Offer exit and, if agreed, one explicit fresh-instance retry; repeated failure stays unavailable. No claim of authentication failure. |
| Unknown exception or code | Unknown | Generic unavailable message with a non-sensitive support reference. Preserve an allowlisted code if present; never infer a successful map or exact cause from message text. |

Use typed code access rather than parsing `error.message` or matching "401" in `toString`. Map-specific negative codes must not be mixed with the separate Kakao REST API error-code namespace. The numeric mappings above follow the [map quickstart](https://apis.map.kakao.com/android_v2/docs/getting-started/quickstart/); code-level constant availability still needs verification against the selected artifact before implementation.

Retry must retire the failed attempt and construct a fresh map generation, unless this SDK version explicitly supports another recovery strategy. Do not call `start` repeatedly on a failed/finished instance based on an assumption. Disable duplicate submissions while starting; cancel any wrapper loading watchdog when its generation ends. A watchdog may offer exit/retry but cannot prove authentication failure or interrupt a native hang. Do not start retry from `onMapDestroy`, every lifecycle event, or recomposition. If retries ever become automatic, agree a bounded policy separately.

Allowlisted diagnostic event proposal: stage (`sdk_init`, `create`, `start`, `callback`, `resume`, `pause`, `release`), normalized category, optional integer SDK code, fixed known exception-type label, SDK/app version, build type, lifecycle state, monotonic elapsed time and a random attempt/support ID. Deduplicate repeated events. Keep exception instances outside persistent UI state and telemetry payloads.

Never log native keys, key hashes, tokens, authorization headers, request/response bodies, full URLs, arbitrary SDK exception messages/causes, coordinates or user identifiers. Do not send raw throwable objects to loggers/crash reporters that serialize messages and cause chains. Class names must be mapped to a fixed allowlist rather than accepting arbitrary diagnostic strings.

The `k3f` comment at line 35 is not proof that vendor logs are safe. App logger redaction cannot sanitize logs emitted internally by the SDK. Verify vendor logging controls and release output using synthetic fixtures, including failures before `onMapReady`; a switch applied only after readiness cannot protect earlier authentication logs. Do not attach raw Logcat captures or manufacture a log-safety pass. No credentials or device logs were read for this review.

## 3. High priority: lifecycle ownership and Compose transition

The present successful Activity path is `onCreate/start` then `onResume/resume`; it does **not** currently call resume before start. `onPause` calls `super` before `pause`, which matches the official quickstart; that superclass ordering alone is not a demonstrated defect. The missing guards matter when start throws, authentication terminates asynchronously, or the view has already been destroyed.

A nullable MapView proves allocation, not successful start or a live engine. After `onMapError` or `onMapDestroy`, the field remains non-null; later lifecycle callbacks can target a stopped instance. If `finish` throws at line 46, clearing the field and calling `super.onDestroy` are skipped. The empty destroy callback also cannot distinguish expected disposal from an unexpected map loss, which can otherwise leave a blank UI labelled ready.

Propose a small UI-owned controller per map generation. Keep `startInvoked`, desired foreground state, terminal/error state, release-requested state and generation identity distinct; `Ready` is a rendering capability, not the host lifecycle. These are wrapper state concepts, not claims about SDK engine internals.

| Event | Required wrapper behavior |
| --- | --- |
| Host already resumed before view/start exists | Record desired resumed state; do not call `resume` before start. |
| Successful `start` invocation | Reconcile desired foreground state once start has been invoked; do not wait solely for readiness to forward host lifecycle. The SDK reference permits resume/pause after start. |
| Pause/background during startup | Record paused state and forward the supported pause operation after start. A later ready callback must not resume a background map. |
| `onMapReady` | Accept only the active, nonterminal generation; enable map commands and restore agreed camera state. Do not resurrect disposed/error state. |
| `onMapError` | Mark the attempt terminal, clear usable KakaoMap references and expose classified failure. Ignore a subsequent stale Ready. |
| `onMapDestroy` | Mark the engine unavailable and clear map references. Expected release does not show an error; unexpected destruction shows a recoverable unavailable state. Do not restart or finish recursively. |
| Dispose / destroy / explicit retry | Mark release requested before SDK calls, invalidate callbacks, pause if appropriate, then finish at most once from the app-owned path; remove observers and clear references even on failure. No later resume. |

This controller must coexist with SDK automatic finishing. Do not assume the SDK's `finish` is idempotent. Default detach behavior must be exercised; choose manual finishing only if the agreed wrapper actually requires preservation and guarantees every release path. Avoid enabling preserve/manual flags merely to hide duplicate-release bugs. The [release notes](https://apis.map.kakao.com/android_v2/releasenotes/) make detach behavior particularly relevant to navigation and Compose view removal.

### Proposed AndroidView + DisposableEffect + LifecycleEventObserver arrangement

1. The USR-02 owner hosts a proposed `MapHost` interface with map state, retry capability and events; business results, markers, bottom navigation and screen policy remain theirs. The wrapper owns SDK/view mechanics only. Keep the Activity for debug checks unless a separate implementation assignment changes it.
2. Construct the actual MapView inside `AndroidView.factory`, using its UI context. If construction can fail, a stable ordinary container can host either the map or a fallback instead of returning a partially constructed SDK view. Keep `AndroidView.update` limited to idempotent changes after readiness; never initialize/start there. Android recommends creating embedded views in the factory and documents release callbacks. [Views in Compose](https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/views-in-compose)
3. Remember only the lightweight controller/attempt state in composition; do not put a MapView, KakaoMap or Activity context in a ViewModel, singleton or saved-state bundle. Key the host generation by retry identity and lifecycle owner so an owner change cannot reattach a view already finished by the previous effect.
4. `DisposableEffect(controller, lifecycleOwner)` registers a `LifecycleEventObserver` for resume/pause and removes it in `onDispose`. Reconcile the owner's current state too: the effect may be installed after ON_RESUME, and observer catch-up may occur before factory creation. Both paths feed one guarded controller so duplicate signals are harmless. `rememberUpdatedState` can keep event lambdas current without restarting the map. These effect mechanisms follow the [Compose effects guide](https://developer.android.com/develop/ui/compose/side-effects); the controller ordering is a proposal requiring tests.
5. Dispose must release even when navigation removes the map while the Activity remains alive. Do not depend only on Activity ON_DESTROY. If `AndroidView.onRelease` is also used, route it and effect cleanup to the same release-once function; do not give both independent finish ownership. Disable view pooling/reuse initially. Recomposition alone must not create another SDK engine.
6. Use the destination's lifecycle/visibility contract, not only the Activity's, when tabs or back stacks retain compositions. Agree when an offscreen map is paused versus disposed. Never create multiple active engines merely because an old destination remains retained.

### Configuration change and process recreation

The present Activity ignores saved map state and always starts at the fixed Baegot coordinate (`MapCheckActivity.kt:39`). A service wrapper should save only agreed primitive camera values and screen inputs, recreate the SDK view with the new Activity, and restore after readiness. Retain data through ViewModel where appropriate; use `SavedStateHandle` or saveable UI state for the minimal recreation payload. ViewModel alone does not survive process death. [Android saved-state guidance](https://developer.android.com/topic/libraries/architecture/saving-states)

Process recreation reruns application initialization and starts a new generation; never restore a previous `Ready` flag as evidence of a live engine. Do not rely on `onDestroy` being called for a killed process. Preserve camera state from a documented camera-completion event rather than immediately reading after a move request, because Kakao documents asynchronous camera updates. [SDK precautions](https://apis.map.kakao.com/android_v2/docs/getting-started/precautions/)

## 4. Test seams and acceptance evidence to request

Keep the test seam small: injectable SDK initializer, map-engine factory/adapter (`start/resume/pause/finish` plus callbacks), pure error classifier and sanitized event sink. A fake adapter should record calls and deliver callbacks in controlled orders; it cannot prove vendor rendering or network behavior. UI state can be a read-only StateFlow if already needed by the screen; do not introduce coroutine machinery solely for synchronous lifecycle forwarding.

| Verification | Required observation |
| --- | --- |
| Init/constructor/attachment/start throw separately | Correct failure stage, safe fallback, unrelated app still usable; partially allocated map released where possible. |
| Error classification | 401/403, timeout/connect, 429, invalid parameter, renderer and unknown produce different retry policy; no backend logout/token refresh. |
| Lifecycle permutations | Resume-before-create, delayed ready after pause, error-before-ready, destroy-before-ready, repeated pause/dispose and finish callback reentrancy never resume a terminal generation. |
| Cleanup throws | Observer removal/reference invalidation and superclass completion still occur; original diagnostic is preserved without payload leakage. |
| Retry concurrency | Repeated taps start one replacement; callbacks from the old generation cannot clear its error or mutate the new map. |
| Compose navigation | Recomposition preserves one generation; leaving route releases it; retained/offscreen destination pauses according to the agreed contract; owner replacement cannot reuse a finished view. |
| Recreation | Rotation restores chosen camera/input values with a new engine; background process recreation independently verifies process-death restoration. Activity recreation alone is not a process-death test. |
| Real SDK/device evidence | Cold direct launch, home/resume, rapid back/reentry, rotation during startup, offline/timeout, auth-denied synthetic configuration, renderer/capability failure where reproducible, and repeated enter/leave cycles. Check blank surfaces, ANRs and retained Activity references. |
| Diagnostics | Synthetic key/hash/token markers in exception/cause payloads never reach app telemetry; separately inspect controlled SDK release logs for initialization/auth failures. Report inability to suppress SDK logs as unresolved. |

No tests were added or executed under this read-only assignment. No map-auth success, emulator behavior, leak/ANR absence, logging safety or live integration is claimed. These scenarios are acceptance requirements for an authorized implementation, not completed checks.

## Handoff decisions

Before implementation, the coordinator and USR-02 owner should agree the wrapper location/API, screen-visible fallback and retry policy, camera restoration fields, retained-tab visibility semantics, and exact manual/automatic release strategy for SDK 2.15.2. Confirm actual SDK callback threading and vendor logging controls before a service-readiness claim. No new endpoint, user-feature code, dependency, branch, commit or external artifact is requested by this report.
