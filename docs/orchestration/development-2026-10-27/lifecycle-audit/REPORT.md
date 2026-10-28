# Android 생명주기 감사 — 2026-10-27

대상: Android test 작업 트리의 **현재 미커밋 변경까지 포함한** Kotlin 앱 코드 16개,
Activity 4개, ViewModel 6개, Manifest 2개. 기준 HEAD는 evidence.json에 기록했다.
다른 worktree·backend/web/infra/docs는 수정하거나 실행하지 않았다. 앱 소스 수정,
스킬 설치, 브랜치 전환, 커밋·푸시는 하지 않았다. 감사 보조 소스와 보고서만 추가했다.

## 결론

정적 문제/개선점 4건: P1 1건, P2 2건, P3 1건. 후속 에뮬레이터에서 LC-04를 재현했고, 반복 지도 생성 시 native 메모리 증가가 관측돼 원인 조사가 필요하다. 상세 실측은 [RUNTIME.md](RUNTIME.md) 및 runtime-evidence.json을 따른다.
**MapCheckActivity에 resume/pause/finish가 없다는 지적은 현재 코드에는 해당하지 않는다.**
확정된 메모리 누수·회전 크래시 증거는 없다. 초기 감사에는 연결 기기가 없었으나, 사용자 후속 지시 후 격리된 API 35 에뮬레이터를 실행해 아래 일부 항목을 검증했다. **아래 미실행 표기는 초기 감사 시점이며 최신 실행 범위는 RUNTIME.md에 구분했다.**

감사 보조 JVM 6건과 기존 auth/provider 테스트 49건, 총 55건이 통과했다.
`ViewModelStore.clear()` 검사는 실제 Activity 회전·프로세스 종료·힙 누수 검사가 아니다.

## 발견 사항과 수정 방법

### LC-01 — P1 높음: 회전 후 이전 화면으로 비동기 완료를 전달할 수 있음

위치:
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:28–43`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt:97–99`
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt:69–71`

`RoleViewModel.confirm(role, then)`은 `viewModelScope` 작업에서 화면의 콜백을 보관한다.
현재 콜백은 NavController를 캡처한다. 저장 대기 중 구성 변경으로 UI/내비게이션 소비자는
교체돼도 ViewModel 작업은 살아 있으므로 이전 소비자로 완료가 전달될 수 있다.
성공 후 `inFlight=true`가 유지돼 새 화면에서 재시도해도 새 콜백이 등록되지 않는다.
이는 오래된 UI 참조를 보유하는 구조이며, **영구 메모리 누수가 측정됐다는 뜻은 아니다.**

증거: AuthLifecycleProbeTest.pendingRoleSaveDeliversOnlyToOldConsumer에서 저장을
지연시키고 소비자를 교체하면 이전 콜백 1회/현재 콜백 0회, 이후 재시도 0회를 확인했다.
이 테스트는 실제 Activity 재생성을 수행하지 않으므로 회전 크래시는 미검증이다.

수정: ViewModel에 UI/NavController 콜백을 전달하지 말고 `Saving/Saved(role)/Error`
상태를 노출한다. 현재 화면이 lifecycle-aware하게 상태를 수집하고, 현재 Role route에서
`LaunchedEffect`로 단 한 번 로그인으로 이동하도록 조정한다. 회전 직전/저장 직후/백그라운드
저장 완료의 세 시점에서 ActivityScenario 및 NavController를 함께 검증한다.
콜백만 WeakReference로 바꾸거나 `inFlight=false`만 적용하는 것은 완료 전달 문제의 해결이 아니다.

### LC-02 — P2 중간: OTP 유효시간이 실제 경과 시간을 따르지 않음

위치:
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:115–118,135–136`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:182–183,194`
- `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:81–89,38–39`

모두 `delay(1000)` 이후 숫자 하나를 빼며, 절대 만료 시각을 기록하지 않는다. CPU 지연이나
화면 잠금 후 deep sleep처럼 실행이 멈추는 동안의 경과 시간은 복귀 시 정산되지 않는다.
예컨대 타이머 실행이 긴 시간 멈춰도 한 번 깨어난 뒤 한 tick만 차감한다.
단순히 Home을 눌렀다는 이유만으로 타이머가 반드시 멈춘다고 주장하지 않는다.

검증: 소스 확인. 실제 잠금/deep sleep/Doze 재현은 **미실행**.
현재는 명시적인 모의 인증이므로 실서버 OTP를 우회했다고 판단하지 않는다.

수정: 테스트 가능한 monotonic clock을 주입하고 `expiresAt = elapsedRealtime() + TTL`로
기록한다. 표시·verify·save 시마다 현재 시각과 비교해 남은 시간을 계산한다. OTP/재설정
권한의 최종 만료·시도 제한은 서버가 검증해야 한다. 비밀번호·OTP·권한 토큰을
SavedStateHandle에 저장해서 복구하려 하지 않는다.
회귀: fake clock만 5분 전진시키고 tick을 실행하지 않은 상태에서 verify/save 거절 확인.

### LC-03 — P2 중간: Main/Provider의 Flow 수집이 STOPPED 상태와 분리되지 않음

위치:
- `app/src/main/java/com/dasisiheung/android/MainActivity.kt:46`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:78`

`collectAsState()`는 composition 범위를 따르므로 Activity가 STOPPED여도 composition이
유지되면 계속 수집한다. 다른 인증 route는 `collectAsStateWithLifecycle()`을 사용한다.
백그라운드에서 불필요한 구독/상태 전달이 가능하나 현재 Flow가 저빈도이므로
배터리 소모량·재구성 횟수가 실제 측정됐다는 주장은 하지 않는다.

수정: 두 지점을 `collectAsStateWithLifecycle()`로 교체하고 provider에
`androidx.lifecycle:lifecycle-runtime-compose`를 명시한다. 기본 LifecycleOwner는
현재 composition에서 가져오므로 현재 구조에 불필요한 수동 observer를 추가하지 않는다.
STOPPED에서 수집 중지, STARTED에서 최신 값 수신을 lifecycle 테스트로 확인한다.

### LC-04 — P3 낮음: 지도 회전 후 카메라 상태가 초기 위치로 돌아감

위치: `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt:19,29–40`.

매번 새 MapView를 만들고 `getPosition()`은 배곧의 고정 좌표를 반환한다.
`savedInstanceState`에서 중심/줌/회전/기울기를 복구하거나 카메라를 저장하는 코드가 없다.
구성 변경 후 사용자가 조작한 카메라 상태를 재현할 경로가 없다는 정적 판단이다.
현재는 debug SDK 확인 화면이므로 낮은 우선순위다. 후속 에뮬레이터에서 지도 드래그 후 회전 시 초기 위치 복귀를 스크린샷으로 재현했다(RUNTIME.md).

수정: 카메라 이동 완료 콜백에서 중심·줌·방향·기울기의 **값**을 추적하고
savedInstanceState 또는 상태 보관자에 저장한다. 새 MapView가 ready가 된 뒤 복원한다.
MapView/Activity/KakaoMap 객체 자체를 장수 ViewModel에 보관하지 않는다.
신규 listener를 도입한다면 해당 SDK 계약에 따라 해제하고, teardown된 인스턴스의
늦은 콜백을 무시하는 가드를 함께 둔다. 지도 변경 API는 비동기이므로 moveCamera 직후
getter만 읽어 복원 성공으로 판정하지 말고 이동 완료 콜백으로 확인한다.

## MapCheckActivity 상세 판정

| 항목 | 현재 코드 | 판정/범위 |
|---|---|---|
| SDK 초기화 | MainActivity.kt:30–33, Application context로 초기화 | 정적 확인; Activity를 Singleton에 넣는 코드 아님 |
| onCreate | :19–40, 키 없으면 MapView 생성 전 안내 후 return | 정적 확인 |
| onStart/onStop | 별도 override 없음 | Kakao v2 필수 resume/pause를 대체하지 않으며, 단순 누락으로 결함 판정하지 않음 |
| onResume | :43 `super.onResume(); mapView?.resume()` | 공식 계약과 일치, 장치 이벤트 순서는 미검증 |
| onPause | :44 `super.onPause(); mapView?.pause()` | 공식 계약과 일치; super 호출 순서만으로 결함 판정하지 않음 |
| onDestroy | :46 `finish(); mapView=null; super.onDestroy()` | 명시적인 native 리소스 종료 경로 있음; 실제 엔진 종료/회수 미검증 |
| listener | :33–40 SDK start 콜백 2개, onMapDestroy 비어 있음 | 추가 카메라/위치/센서 listener 등록 없음. 없는 listener의 해제를 요구하지 않음 |
| 늦은 callback | :36,:38 status 직접 접근 | 파괴된 인스턴스를 무시하는 가드 없음. 방어 보강 후보이나 종료 후 callback/크래시를 실제 재현하지 못했으므로 확정 누수로 집계하지 않음 |
| DisposableEffect/LifecycleOwner | MapView는 Compose AndroidView가 아닌 native Activity View | DisposableEffect 부재는 현재 구조의 버그가 아님 |
| 회전/백그라운드 | 기본 Activity 재생성, resume/pause 연결 | 카메라 복구 문제는 LC-04; 실행 검증 없음 |
| 메모리 | Activity 필드이고 전역/VM에 MapView 저장 없음 | 힙/GC root/native 메모리 증거 없음; 누수 없음 판정도 하지 않음 |

SDK 2.15.2 실제 AAR의 MapView 바이트코드도 확인했다(로컬 audit cache).
이는 `finish()` 존재와 내부 surface 종료 호출을 보강할 뿐, SDK 버그·동시성·메모리
회수를 증명하는 실행 검사가 아니다. SDK는 Activity 종료 시 자동 finish도 문서화하므로
명시 finish를 곧바로 중복 해제 크래시라고 판단하지 않았다.

향후 Compose wrapper로 옮길 때만 AndroidView의 인스턴스 소유권을 명확히 하고,
`DisposableEffect(lifecycleOwner, mapView)`에서 observer 등록/해제를 대칭으로 관리한다.
이미 RESUMED인 owner에 나중에 View를 붙이는 경우 초기 상태도 반영하고,
onDispose에서 한 소유자가 finish를 책임져야 한다. 이 감사에서 wrapper를 구현하지 않았다.

## 전체 범위 체크

- MainActivity: onCreate/setContent 확인, Flow 수집은 LC-03, role 완료 전달은 LC-01.
- ProviderPreviewActivity: onCreate/setContent, ProviderRoute의 ViewModel은 `viewModel()`으로
  현재 ViewModelStoreOwner 범위에 생성된다. 화면 함수에서 ViewModel을 매 재구성마다
  직접 생성하지 않는다. 장치 회전 보존은 미검증.
- ServerCheckActivity: LaunchedEffect(Unit) 자동 조회는 composition 이탈 시 취소되고
  rememberCoroutineScope 재시도도 같은 범위다. STOPPED만으로 중지되지는 않으며,
  유한 ping을 백그라운드까지 완료시키는 것이 현재 기능상 확정 결함은 아니다.
  회전하면 UI remember 상태가 초기화되고 조회를 다시 시작하는 debug 동작이다.
- Compose: Role의 rememberSaveable, 각 화면 rememberScrollState 확인. 자동 관리되는
  BackHandler/collectAsStateWithLifecycle에 수동 listener 해제를 추가할 필요 없음.
  Snackbar LaunchedEffect는 composition 이탈 때 취소되나 STOPPED와 동일하지 않다.
- Role/Phone/ID/Signup/Recovery/Provider ViewModel: 모두 viewModelScope 사용.
  `ViewModelStore.clear()`에 따른 실제 coroutine 취소는 아래 JVM 범위에서 확인했다.
  onCleared override가 없다는 사실만으로 leak이라 하지 않는다.
- Core/data: OnboardingRepository는 @ApplicationContext를 받는다. 전역 Activity/View
  저장이나 GlobalScope/수동 장수 CoroutineScope는 앱 소스에서 찾지 못했다.
- 현재 소스에 앱이 정의한 Fragment/Service/BroadcastReceiver/센서/GPS callback 등록은
  없다. 이 항목은 "구현 없음/해당 없음"이며 실행 검증 통과가 아니다.
- 프로세스 사망: ViewModel 상태만으로 복구되지 않는다. provider draft는 현재 메모리 전용임을
  명시한다. 민감한 OTP/비밀번호를 무조건 saved state로 옮기는 것은 권장하지 않는다.
  비민감 초안 복구와 실제 로그인 복원 정책은 별도 설계/기기 검증이 필요하다.

## 실제 수행한 검사와 미실행 항목

### JVM/소스 검사

- 최초 init script는 Java sourceSet에 Kotlin 보조 소스를 추가했으나 실제 Kotlin 테스트에
  포함되지 않았다. 그 실행을 감사 테스트 통과로 계산하지 않았다.
- 두 번째 script는 compileDebugUnitTestKotlin 입력에 소스를 추가했고, 생성된 XML에서
  `AuthLifecycleProbeTest` 5건과 `ProviderLifecycleProbeTest` 1건의 실행/통과를 확인했다.
- 기존 auth/provider 49건 포함 총 55건, 실패/오류/skip 0. 이 선택 실행에는 core-data
  opt-in 실서버 검사가 포함되지 않으며, 서버를 실행/호출하지 않았다.
- 검사 내용: 이전 role 콜백 전달 1건; Role 저장 취소, Phone/Signup/Recovery 타이머 취소,
  Provider 로딩 취소 5건. 후자 5건은 JVM owner clear이고 Android onDestroy 검사가 아니다.
- 로그: `.cache/lifecycle-audit/probes-build.log`, 결과: evidence.json.

### ADB — 초기 감사 시점 (최신 결과는 RUNTIME.md)

초기 반복한 `adb devices -l` 및 검토한 pengdev `device_info.sh list` 모두 연결 대상 0개.
다음 항목은 **모두 미실행/미검증**:

- onCreate/onStart/onResume/onPause/onStop/onDestroy 실제 callback 순서와 crash/ANR
- 90°/180° 회전 중 role 저장/가입 제출/지도 인증 대기 및 복귀
- Home → 앱 복귀, 화면 잠금/deep sleep/Doze 복귀, 프로세스 사망 복원
- Kakao 지도 렌더링, 핀치 줌, 회전 gesture, 카메라 상태, 종료 후 늦은 콜백
- View/Activity 회수, Java/native heap, GL surface/thread 정리, 반복 진입 메모리 추이

연결 후 절차와 제한은 ADB-PLAN.md에 있다. 지금 ADB E2E 통과나 메모리 누수 없음이라고
보고하지 않는다. 스킬 설치와 테스트 장비 연결은 별개의 문제다.

## 사용한 기준 자료/스킬

- 요청한 [android-app-components / android-debugger](https://github.com/arslan-hazel/ClaudeSkills):
  고정 commit은 evidence.json. 감사 관점 참고, 플러그인/전역 설치하지 않음.
- [pengdev/claude-adb-skill](https://github.com/pengdev/claude-adb-skill): 고정 commit 기록.
  최신 문서는 android-cli 선행 설치, /tmp 출력, 별도 uiautomator2 환경을 요구한다.
  현재 프로젝트의 전역/외부 쓰기 제한이 우선하므로 그 설치·출력 기본값은 실행하지 않았다.
  읽어 검토한 device_info의 비파괴 list 명령만 기존 ADB로 실행했다.
- 프로젝트 debugging-strategies, android-coroutines, android-emulator-qa 지침.
- [Kakao lifecycle 주의사항](https://apis.map.kakao.com/android_v2/docs/getting-started/precautions/)
- [Kakao MapView reference](https://apis.map.kakao.com/android_v2/reference/com/kakao/vectormap/MapView.html)
- [Android ViewModel](https://developer.android.com/topic/libraries/architecture/viewmodel)
- [Compose lifecycle](https://developer.android.com/topic/libraries/architecture/lifecycle)
- [SystemClock](https://developer.android.com/reference/android/os/SystemClock)

스킬의 일반 조언은 근거 수집을 대신하지 않는다. 위 판정은 현재 코드/SDK 계약/표시한
범위의 실측에 한정하며, 과거 검수 보고서의 추정·승인을 새 실행 증거로 재사용하지 않았다.
