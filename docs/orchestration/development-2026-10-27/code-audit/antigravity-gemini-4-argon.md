# 다시, 시흥 Android 코드 감사 보고서 (Lifecycle & Security)

- **감사 모델**: Antigravity (Gemini 4 Argon High)
- **감사 일시**: 2026-10-27
- **대상 워크트리**: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android`
- **대상 브랜치 / 커밋**: `test` (`08523487cd76cd9a28c3b306be4c59c3afc03a41`)
- **감사 범위**:
  - `app` (`app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/debug/AndroidManifest.xml`, `app/src/debug/res/xml/network_security_config.xml`, `MainActivity.kt`, `DasiApp`, `ServerCheckActivity.kt`, `MapCheckActivity.kt`, `ProviderPreviewActivity.kt`)
  - `core-data` (`core-data/build.gradle.kts`, `Auth.kt`, `System.kt`)
  - `core-ui` (`core-ui/build.gradle.kts`, `Components.kt`, `Theme.kt`)
  - `feature-auth` (`AuthScreens.kt`, `AuthViewModels.kt`, `OtpCountdown.kt`, `PasswordRecovery.kt`, `PasswordRecoveryViewModel.kt`, `Signup.kt`)
  - `feature-provider` (`ProviderData.kt`, `ProviderViewModel.kt`, `ProviderScreens.kt`, `feature-provider/build.gradle.kts`)
- **수행한 검증**:
  - 전체 대상 소스 파일 및 병합 매니페스트(`app/build/intermediates/merged_manifest/{debug,release}/.../AndroidManifest.xml`) 정적 분석
  - `./gradlew test` 단위 테스트 실행 검증 (`BUILD SUCCESSFUL`, 4개 모듈 테스트 통과)
  - 로컬 코드 그래프(`graphify-out/GRAPH_REPORT.md`, `tools/graphify/run explain|affected`) 기반 의존성 및 호출 경로 교차 검증

---

## 1. 핵심 요약 및 심각도별 발견 사항 일람

전반적으로 비밀번호·OTP 인증번호의 `SavedStateHandle` 미저장 원칙, `CancellationException` 재전파, `SystemRepository`의 페이로드 비노출 오류 래핑(`PingFailure`), 디버그 전용 컴포넌트 분리 등 핵심 보안·수명주기 방어선이 잘 설계되어 있습니다. 다만 **프로세스 종료(Process Death) 및 화면 회전 시의 상태·내비게이션 복원 불일치**, **비밀번호 찾기(`PasswordRecoveryViewModel`)와 제공자(`ProviderViewModel`/`ProviderRoute`)의 수명주기 처리 누락**, **릴리스 빌드 보안 강화(R8·백업 제한) 미설정**, **입력값 길이 제한 누락** 등에서 아래와 같은 결함이 확인되었습니다.

| ID | 구분 | 심각도 | 모듈 | 위치 (`file:line`) | 요약 |
| --- | --- | --- | --- | --- | --- |
| **LC-01** | Lifecycle | **Medium** | `feature-provider` | `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:78` | `collectAsStateWithLifecycle()` 대신 `collectAsState()` 사용으로 백그라운드 상태 구독 유지 |
| **LC-02** | Lifecycle | **Medium** | `feature-provider` | `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:36-38` | `SavedStateHandle` 미사용으로 프로세스 종료 시 화면 스택(`stack`) 및 5단계 공간 등록 초안(`SpaceDraft`) 전량 유실 |
| **LC-03** | Lifecycle | **Medium** | `feature-auth` | `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:44-47, 81-92` | `SavedStateHandle` 미적용 및 단조 시계(`OtpCountdown`) 대신 `delay(1000)` 틱 차감 사용으로 백그라운드/프로세스 종료 시 타이머 왜곡·유실 |
| **LC-04** | Lifecycle | **Medium** | `feature-auth` | `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:121-141` | `SignupViewModel.restore()`에서 재부팅 전 저장된 `KEY_DEADLINE`(`left > OTP_SECONDS`) 검증 누락으로 비정상 장기 카운트다운 발생 가능 |
| **LC-05** | Lifecycle | **Medium** | `app` | `app/src/main/java/com/dasisiheung/android/MainActivity.kt:46-47, 65, 89, 94-95` | (1) 최초 역할 선택 후 회전/프로세스 복원 시 `NavHost` `startDestination` 변경 불일치, (2) 가입 화면 `유형 바꾸기` 시 백스택 전체 소거, (3) `onExit = { nav.popBackStack() }` 연타 시 하위 로그인 화면까지 팝되는 언더플로 |
| **LC-06** | Lifecycle | **Low** | `feature-auth` | `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:98-109, 210-216` / `AuthScreens.kt:191-209, 236-242` | `PhoneLoginViewModel`·`IdLoginViewModel`에서 `submitting`/`sending` 중 입력 변경 가드 및 입력창 비활성화 누락 |
| **LC-07** | Lifecycle | **Low** | `feature-provider` | `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:58-60` / `ProviderScreens.kt:82, 321` | (1) `load()` 실패 시 `startedAt != mutations` 미확인으로 성공한 변경 결과 위에 에러 덮어쓰기, (2) `ReviewScreen` 대상 부재 시 상단바 없는 빈 화면, (3) 동일 문구 연속 토스트 소실 |
| **LC-08** | Lifecycle | **Low** | `app` | `app/src/debug/java/com/dasisiheung/android/ServerCheckActivity.kt:42-49` / `MapCheckActivity.kt:29-46` | `ServerCheckActivity` 회전 시 상태 유실·재호출, `MapCheckActivity` 비동기 콜백의 Activity 참조 보유 및 회전 시 지도 엔진 재생성 |
| **LC-09** | Lifecycle | **Info** | `core-ui` / `feature-provider` | `core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt:189` / `ProviderScreens.kt:452-453, 465` | `NumberUnitTransformation`이 `equals`/`hashCode` 미구현 및 리컴포지션마다 신규 인스턴스 생성 |
| **SEC-01** | Security | **Medium** | `app` | `app/src/main/AndroidManifest.xml:4-8` | `android:allowBackup="false"` 및 `android:dataExtractionRules` 미설정으로 내부 저장소(DataStore 등) 백업 추출 허용 |
| **SEC-02** | Security | **Medium** | `app` | `app/build.gradle.kts:10-30` | `release` 빌드 타입에 R8 코드 축소·난독화(`isMinifyEnabled = true`) 및 리소스 축소 미설정 |
| **SEC-03** | Security | **Medium** | `feature-auth` / `feature-provider` | `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:210-214` / `Signup.kt:149, 254` / `ProviderScreens.kt:450-467` / `ProviderData.kt:81-98` | 아이디(`id`)·주소·비품·기간 입력 길이 무제한(`SavedStateHandle` `TransactionTooLargeException` 위험) 및 면적·인원·요금 `toIntOrNull()` 오버플로 처리 미흡 |
| **SEC-04** | Security | **Low** | `feature-auth` | `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:16-17, 37, 98` / `PasswordRecovery.kt:89, 99` | `main` 소스셋에 하드코딩된 데모 인증번호(`582914`) 및 데모 아이디(`demo_siheung`)가 릴리스 빌드에 포함됨 |
| **SEC-05** | Security | **Low** | `app` | `app/src/debug/AndroidManifest.xml:6-8` | 디버그 전용 액티비티 3종이 권한 보호 없이 `android:exported="true"`로 노출됨 |
| **SEC-06** | Security | **Low** | `core-data` / `app` | `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:28-39` / `MainActivity.kt:65-66, 92-98` | 평문 DataStore의 `UserRole`을 가입 요청(`submit(role)`)의 역할 인자로 전달 — 실서버 연동 시 서버 측 권한 검증 필수 |
| **SEC-07** | Security | **Info** | `app` / `core-data` | `app/build.gradle.kts:22-27` / `core-data/build.gradle.kts:12-31` / `System.kt:35-58` | `BuildConfig` 키 형식 검증, `network_security_config` 분리, `PingFailure` 에러 메시지 비노출 설계 양호 (카카오 콘솔 키 해시 제한은 외부 미검증) |

---

## 2. 모듈별 상세 감사 결과

---

### 2.1 `app` 모듈 (`MainActivity`, `DasiApp`, `ServerCheckActivity`, `MapCheckActivity`, `ProviderPreviewActivity`, Manifests, `network_security_config`, `app/build.gradle.kts`)

#### (1) LIFECYCLE 감사

##### [LC-05] `MainActivity` / `AuthNavHost` 내비게이션 수명주기 및 백스택 결함 (심각도: **Medium**)
- **근거**:
  - `app/src/main/java/com/dasisiheung/android/MainActivity.kt:46-47`
  - `app/src/main/java/com/dasisiheung/android/MainActivity.kt:62-67`
  - `app/src/main/java/com/dasisiheung/android/MainActivity.kt:89, 94-95`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt:108`
- **상세 분석 및 구체적 장애 시나리오**:
  1. **최초 실행 후 화면 회전/프로세스 복원 시 `startDestination` 변경 불일치 (`MainActivity.kt:46-47, 65`)**:
     - 앱 최초 실행 시 DataStore에 저장된 역할이 없으므로 `savedRole == null`이며, `val start = remember { if (savedRole == null) Routes.ROLE else Routes.PHONE }`에 의해 `NavHost`의 `startDestination`이 `"role"`로 고정됩니다.
     - 사용자가 역할을 선택하여 DataStore에 역할이 저장된 뒤 `Routes.PHONE` → `Routes.SIGNUP`으로 이동한 상태에서 **화면을 회전하거나 프로세스 종료 후 복원**되면, 새 Activity에서는 첫 프레임에 `initialValue = null`로 빈 화면을 그린 직후 DataStore에서 `savedRole != null`을 읽어 `AuthNavHost`를 처음 컴포즈합니다.
     - 이때 새 컴포지션의 `start`는 `"login/phone"`(`Routes.PHONE`)으로 계산되어, 기존 `NavController`가 저장했던 그래프의 `startDestination`(`"role"`)과 복원 시점의 `startDestination`(`"login/phone"`)이 달라집니다.
  2. **가입 화면에서 `유형 바꾸기` 클릭 시 백스택 전체 소거 및 선택값 초기화 (`MainActivity.kt:94`, `AuthScreens.kt:108`)**:
     - `SignupRoute`의 `onChangeRole`이 `nav.navigate(Routes.ROLE) { popUpTo(nav.graph.id) { inclusive = true }; launchSingleTop = true }`를 호출하여 `Routes.PHONE`과 `Routes.SIGNUP`을 모두 백스택에서 제거합니다.
     - **장애 시나리오**: 사용자가 회원가입 약관 화면에서 실수로 `유형 바꾸기`를 누른 뒤 시스템 뒤로가기를 누르면 이전 회원가입 화면이나 로그인 화면으로 돌아가지 못하고 **앱이 즉시 종료**됩니다. 또한 `RoleSelectionScreen`(`AuthScreens.kt:108`)은 `var role by rememberSaveable { mutableStateOf(UserRole.CREATOR) }`로 하드코딩되어 있어, 기존에 `PROVIDER`였던 사용자도 다시 `CREATOR`가 선택된 상태로 표시됩니다.
  3. **`onExit = { nav.popBackStack() }` 연타 시 백스택 언더플로 (`MainActivity.kt:89, 95`)**:
     - `PasswordRecoveryRoute`와 `SignupRoute`의 상단 뒤로가기 버튼 및 `"로그인으로 돌아가기"` / `"로그인"` 버튼(`PasswordRecovery.kt:49, 108, 113`, `Signup.kt:325`)은 클릭 시 `onExit()`(`nav.popBackStack()`)를 호출합니다.
     - **장애 시나리오**: 화면 전환 애니메이션(~300ms) 도중 사용자가 뒤로가기 또는 `"로그인으로 돌아가기"` 버튼을 빠르게 두 번 탭하면 `nav.popBackStack()`이 2회 실행되어 `Routes.RECOVERY`/`Routes.SIGNUP`뿐만 아니라 그 아래의 `Routes.ID`/`Routes.PHONE`까지 팝되면서 빈 화면이 되거나 앱이 종료됩니다.

##### [LC-08] 디버그 액티비티(`ServerCheckActivity`, `MapCheckActivity`) 수명주기 처리 미흡 (심각도: **Low**)
- **근거**:
  - `app/src/debug/java/com/dasisiheung/android/ServerCheckActivity.kt:41-56`
  - `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt:16-46`
- **상세 분석 및 구체적 장애 시나리오**:
  1. **`ServerCheckActivity` 구성 변경(화면 회전) 시 상태 소실 및 중복 네트워크 호출 (`ServerCheckActivity.kt:42-49`)**:
     - `loading`과 `result`를 `remember`(비-saveable)로 선언하고 `LaunchedEffect(Unit) { check() }`로 호출합니다.
     - **장애 시나리오**: 디버그 진단 중 화면을 회전하면 기존 응답 결과 텍스트가 사라지고 `GET /api/v1/system/ping` 요청이 매번 재실행됩니다.
  2. **`MapCheckActivity`의 Kakao `MapView` 수명주기 및 비동기 콜백 참조 (`MapCheckActivity.kt:29-46`)**:
     - `onResume()` → `mapView?.resume()`, `onPause()` → `mapView?.pause()`, `onDestroy()` → `mapView?.finish(); mapView = null` 호출 순서는 Kakao Map SDK v2 수명주기 규약을 준수하고 있습니다.
     - 다만 `map.start(...)`(`MapCheckActivity.kt:33-40`)에 전달된 익명 `MapLifeCycleCallback` 및 `KakaoMapReadyCallback` 객체가 `this@MapCheckActivity`(`status` `TextView`)를 암묵적으로 캡처합니다. 지도 인증/초기화 완료 전에 Activity가 회전·종료될 경우, SDK 내부 스레드가 콜백 완료 시까지 파괴된 Activity 인스턴스 참조를 일시 보유할 수 있습니다.

---

#### (2) SECURITY 감사

##### [SEC-01] `AndroidManifest.xml` 내 백업 및 데이터 추출 허용 (심각도: **Medium**)
- **근거**:
  - `app/src/main/AndroidManifest.xml:4-8`
  - `app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml:23-29`
- **상세 분석 및 구체적 장애 시나리오**:
  - `<application>` 태그에 `android:allowBackup="false"` 또는 `android:dataExtractionRules` / `android:fullBackupContent`가 선언되어 있지 않아 Android 기본값(`allowBackup="true"`)이 적용됩니다.
  - **공격/장애 시나리오**: 클라우드 자동 백업(Auto Backup) 또는 기기 간 전송(D2D)을 통해 앱 내부 저장소의 DataStore 파일(`onboarding.preferences_pb` 및 향후 실서버 연동 시 추가될 세션·토큰 저장소)이 외부로 추출되거나 타 기기에 복원될 수 있습니다.

##### [SEC-02] `release` 빌드 R8 코드 난독화·축소 미설정 (심각도: **Medium**)
- **근거**:
  - `app/build.gradle.kts:10-30`
- **상세 분석 및 구체적 장애 시나리오**:
  - `app/build.gradle.kts`에 `buildTypes { release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(...) } }` 설정이 존재하지 않습니다.
  - **공격/장애 시나리오**: 릴리스 APK/AAB 배포 시 모든 클래스·메서드·필드 심볼과 `BuildConfig` 상수, 내부 비즈니스 로직(`AuthValidation`, `approve` 충돌 판정 등)이 원본 이름 그대로 노출되어 역공학(Decompile) 및 변조에 취약합니다.

##### [SEC-05] 디버그 전용 액티비티의 무인증 `android:exported="true"` 노출 (심각도: **Low**)
- **근거**:
  - `app/src/debug/AndroidManifest.xml:6-8`
  - `app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml:30-39` (릴리스 미포함 확인 완료)
- **상세 분석 및 구체적 장애 시나리오**:
  - 병합된 릴리스 매니페스트 대조 결과 `ProviderPreviewActivity`, `ServerCheckActivity`, `MapCheckActivity`는 `release` 빌드에 포함되지 않음을 확인했습니다.
  - 그러나 `debug` 빌드가 설치된 개발자 단말/공용 테스트 기기에서는 세 Activity 모두 별도 `android:permission` 없이 `android:exported="true"`로 열려 있어, 동일 기기 내 임의의 서드파티 앱이 명시적 `Intent`로 `MapCheckActivity`(카카오맵 SDK 쿼터 소모)나 `ServerCheckActivity`(로컬 백엔드 핑 호출)를 실행할 수 있습니다.

##### [SEC-07] `BuildConfig.KAKAO_NATIVE_APP_KEY` 및 네트워크 보안 구성 점검 (심각도: **Info**)
- **근거**:
  - `app/build.gradle.kts:22-27`
  - `app/src/main/java/com/dasisiheung/android/MainActivity.kt:33`
  - `app/src/debug/res/xml/network_security_config.xml:1-8`
- **상세 분석**:
  - `.env`는 `.gitignore`(`:2`)에 등록되어 있고, `app/build.gradle.kts:24-26`에서 32자리 16진수 정규식(`[0-9a-fA-F]{32}`)을 검증하며 실패 시 키 원문을 에러 메시지에 출력하지 않도록 안전하게 작성되어 있습니다.
  - `network_security_config.xml`은 `src/debug`에만 위치하며 `base-config cleartextTrafficPermitted="false"`를 기본으로 하고 에뮬레이터 호스트 루프백인 `10.0.2.2`(`includeSubdomains="false"`)에만 평문 HTTP를 허용합니다. `release` 빌드는 `minSdk = 26`, `targetSdk = 36`이므로 플랫폼 기본 정책에 의해 모든 평문 HTTP가 차단됩니다.
  - **미검증(Unverified)**: `BuildConfig.KAKAO_NATIVE_APP_KEY`는 APK 내부에 문자열 상수로 포함되므로, 타 앱의 키 도용을 막기 위한 **카카오 디벨로퍼스 콘솔의 Android 플랫폼 패키지명(`com.dasisiheung.android`) 및 서명 키 해시 등록 여부**는 외부 콘솔 설정이므로 로컬 코드만으로 검증할 수 없습니다(미검증).

---

### 2.2 `core-data` 모듈 (`Auth.kt`, `System.kt`, `core-data/build.gradle.kts`)

#### (1) LIFECYCLE 감사
- **근거**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:33-39`
  - `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:41-67`
- **상세 분석 (양호)**:
  - `OnboardingRepository`(`Auth.kt:33`)는 `@ApplicationContext`를 주입받아 Activity Context 누수가 없습니다.
  - `SystemRepository.ping()`(`System.kt:43-57`)은 `CancellationException`을 명시적으로 먼저 catch하여 재던지기(`throw e`)하므로 코루틴 구조적 동시성(Structured Concurrency)을 해치지 않습니다.
  - `OkHttpClient`(`System.kt:63-67`)는 모듈 단일 인스턴스로 생성되며 유한 타임아웃(`connectTimeout = 10s`, `readTimeout = 10s`, `callTimeout = 15s`)이 설정되어 무한 대기 코루틴 누수를 방지합니다.

#### (2) SECURITY 감사

##### [SEC-06] 클라이언트 저장소(`OnboardingRepository`)의 `UserRole` 신뢰 경계 (심각도: **Low**)
- **근거**:
  - `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:23-39, 52`
  - `app/src/main/java/com/dasisiheung/android/MainActivity.kt:65-66, 92-98`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:259-270`
- **상세 분석 및 구체적 장애 시나리오**:
  - `Auth.kt:23` 주석에 명시된 대로 `OnboardingRepository`의 `ROLE` 값은 암호화되지 않은 일반 Preferences DataStore(`onboarding`)에 저장되는 UI 선호도 값입니다.
  - 현재 코드에서는 로그인 이후의 역할별 권한 인가 화면 전환이 아직 연결되지 않았으나, `MainActivity.kt:66`에서 `val role = savedRole ?: UserRole.CREATOR`로 폴백한 값을 `SignupRoute(role = role)` → `SignupViewModel.submit(role)`(`Signup.kt:259`)로 전달합니다.
  - **장애/보안 시나리오**: (1) DataStore 읽기 중 `IOException`이 발생하여 `emptyPreferences()`로 폴백(`Auth.kt:36`)되면 `savedRole`이 `null`이 되어 사용자가 `PROVIDER`를 선택했더라도 기본값인 `UserRole.CREATOR`로 가입이 시도될 수 있습니다. (2) 향후 실서버 연동 시 루팅 단말 또는 백업 변조를 통해 `onboarding.preferences_pb`의 `role` 값을 `PROVIDER`로 수정하더라도 클라이언트 값을 권한 인가의 근거로 삼지 않고 반드시 서버 세션/토큰의 역할 클레임을 검증해야 합니다.

##### `SystemRepository` 에러 메시지 비노출 및 `dasiApiBaseUrl` 검증 (양호)
- **근거**:
  - `core-data/build.gradle.kts:12-19`
  - `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:35-57`
- **상세 분석**:
  - `core-data/build.gradle.kts:12-19`는 `dasiApiBaseUrl`에 대해 `https` 스킴, 호스트 존재, 자격증명(`rawUserInfo`)·쿼리·프래그먼트 부재, `/` 종료, 따옴표·백슬래시·제어문자 미포함을 검증하여 Gradle 빌드 스크립트 코드 인젝션 및 비보안 URL 주입을 차단합니다.
  - `SystemRepository.ping()`은 모든 예외를 페이로드가 제거된 `PingFailure(Reason.NETWORK | HTTP | UNEXPECTED_RESPONSE)`로 변환하여 서버 내부 스택 트레이스나 응답 본문이 UI·로그로 유출되지 않음을 `SystemRepositoryTest.kt:37-50`으로 검증했습니다.

---

### 2.3 `core-ui` 모듈 (`Components.kt`, `Theme.kt`)

#### (1) LIFECYCLE & (2) SECURITY 감사

##### [LC-09] `NumberUnitTransformation` 인스턴스 재생성 및 `equals`/`hashCode` 미구현 (심각도: **Info**)
- **근거**:
  - `core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt:189-200`
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:452-453, 465`
- **상세 분석 및 구체적 장애 시나리오**:
  - `NumberUnitTransformation`이 일반 클래스로 정의되어 `equals`/`hashCode`를 구현하지 않으며, `RegisterScreen`(`ProviderScreens.kt:452, 453, 465`)에서 매 리컴포지션마다 `NumberUnitTransformation("㎡")` 등을 새로 생성하여 전달합니다.
  - **장애 시나리오**: 사용자가 공간 등록 화면에서 글자를 입력할 때마다 `BasicTextField`가 `visualTransformation` 파라미터가 변경된 것으로 판단하여 불필요한 텍스트 변환·레이아웃 재계산을 수행합니다. `data class`로 선언하거나 `remember`로 고정하는 것이 바람직합니다.

---

### 2.4 `feature-auth` 모듈 (`RoleSelection`, `PhoneLogin`, `IdLogin`, `Signup`, `PasswordRecovery`, `OtpCountdown`, `ViewModels`)

#### (1) LIFECYCLE 감사

##### [LC-03] `PasswordRecoveryViewModel`의 `SavedStateHandle` 미사용 및 비단조(`delay`) 타이머 드리프트 (심각도: **Medium**)
- **근거**:
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:44-47, 81-92`
  - 대조군: `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/OtpCountdown.kt:9-16`, `AuthViewModels.kt:75-96, 147-158`
- **상세 분석 및 구체적 장애 시나리오**:
  1. **프로세스 종료(Process Death) 시 복구 상태 전량 소실 (`PasswordRecoveryViewModel.kt:44`)**:
     - `PhoneLoginViewModel`, `IdLoginViewModel`, `SignupViewModel`과 달리 `PasswordRecoveryViewModel`은 `SavedStateHandle`을 주입받지 않고 메모리 내 `MutableStateFlow(RecoveryState())`만 유지합니다.
     - **장애 시나리오**: 사용자가 비밀번호 찾기 화면에서 휴대폰 번호를 입력하고 인증번호를 요청한 뒤 문자 메시지 앱으로 전환했을 때 OS가 백그라운드 프로세스를 종료하면, 앱 복귀 시 입력한 전화번호와 인증 요청 상태(`challengePhone`, 남은 시간)가 모두 초기화되어 처음부터 다시 진행해야 합니다.
  2. **백그라운드/Doze 시 `delay(1000)` 틱 차감 방식의 만료 시간 왜곡 (`PasswordRecoveryViewModel.kt:81-92`)**:
     - `PhoneLoginViewModel`과 `SignupViewModel`은 `OtpCountdown.deadline()`(`SystemClock.elapsedRealtime()` 기반 단조 시계)으로 남은 시간을 계산하는 반면, `PasswordRecoveryViewModel.startTimer()`는 `while (mutable.value.remainingSec > 0) { delay(1000); mutable.update { it.copy(remainingSec = (it.remainingSec - 1).coerceAtLeast(0)) } }`로 구현되어 있습니다.
     - **장애 시나리오**: 앱이 백그라운드로 전환되거나 기기가 Doze/캐시 앱 동결 상태에 들어가 코루틴 디스패치가 지연되면 실제 경과 시간보다 `remainingSec`가 훨씬 느리게 감소합니다. 그 결과 실제 3분(`OTP_SECONDS = 180`)이 훌쩍 지난 후에도 클라이언트에서는 `remainingSec > 0`으로 남아 만료된 인증 세션에서 비밀번호 입력 단계(`canVerify`/`canSave`)가 계속 활성화됩니다.

##### [LC-04] `SignupViewModel.restore()`에서 재부팅 이전 `KEY_DEADLINE` 검증 누락 (심각도: **Medium**)
- **근거**:
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:121-141`
  - 대조군: `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:87-94`
- **상세 분석 및 구체적 장애 시나리오**:
  - `PhoneLoginViewModel.restore()`(`AuthViewModels.kt:89-93`)는 단조 시계(`elapsedRealtime`)가 재부팅 등으로 리셋되어 `left > OTP_SECONDS`인 경우 `KEY_CHALLENGE`와 `KEY_DEADLINE`을 폐기합니다.
  - 반면 `SignupViewModel.restore()`(`Signup.kt:129-141`)는 `left > OTP_SECONDS`인지 검사하지 않고 `remainingSec = deadline?.let(OtpCountdown::remainingSec) ?: 0`을 그대로 수용하며, `init`(`Signup.kt:122`)에서 `handle.get<Long>(KEY_DEADLINE)?.let(::startCountdown)`을 무조건 실행합니다.
  - **장애 시나리오**: 복원된 `KEY_DEADLINE`이 현재 `elapsedRealtime()`보다 비정상적으로 큰 값(예: 재부팅 전 높은 부트 타임에서 저장된 값)일 경우, 회원가입 휴대폰 인증 화면에서 수십~수백 분짜리 카운트다운 코루틴이 돌아가며 비정상적인 만료 시간이 표시됩니다. 또한 이미 `remainingSec == 0`으로 만료된 상태에서도 `handle`에 `KEY_DEADLINE`이 남아 있어 불필요하게 `challengePhone`이 복원됩니다.

##### [LC-06] `PhoneLoginViewModel`·`IdLoginViewModel`의 제출(`submitting`) 중 입력 변경 가드 누락 (심각도: **Low**)
- **근거**:
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:98-109, 210-216`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthScreens.kt:191-209, 236-242`
- **상세 분석 및 구체적 장애 시나리오**:
  - `SignupViewModel`(`Signup.kt:254-257`)과 `PasswordRecoveryViewModel`(`PasswordRecoveryViewModel.kt:51, 59, 108, 112`)은 요청 처리 중(`submitting`/`busy`) 입력 변경을 차단하지만, `PhoneLoginViewModel.onPhone`/`onCode`와 `IdLoginViewModel.onId`/`onPassword`에는 `if (_state.value.submitting) return` 가드가 없고 UI의 `DsTextField`에도 `enabled = !s.submitting`이 지정되지 않았습니다.
  - **장애 시나리오**: 사용자가 로그인 버튼을 누른 직후(`submitting = true`, 800ms 대기 중) 아이디나 휴대폰 번호 입력창을 수정하면, 진행 중인 로그인 요청과 화면 상태 및 `SavedStateHandle`(`KEY_ID`, `KEY_PHONE`)에 저장되는 값이 서로 불일치하게 됩니다.

---

#### (2) SECURITY 감사

##### [SEC-03] 아이디(`id`) 입력 길이·문자열 검증 부재로 인한 `SavedStateHandle` 번들 과부하 위험 (심각도: **Medium**)
- **근거**:
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:210-214`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:112, 149, 254`
- **상세 분석 및 구체적 장애 시나리오**:
  - `PhoneLoginViewModel.onPhone`은 `.take(11)`, `onCode`는 `.take(6)`으로 길이를 제한하지만, `IdLoginViewModel.onId`(`AuthViewModels.kt:211-212`)와 `SignupViewModel.onId`(`Signup.kt:254`)는 `v.trim()`만 수행하고 최대 길이 제한이나 허용 문자셋(공백·개행·제어문자 제외 등)을 검증하지 않은 채 즉시 `SavedStateHandle`(`saved[KEY_ID] = id`, `handle[KEY_ID] = it.id`)에 저장합니다.
  - 또한 `AuthValidation.checkPassword`(`core-data/.../Auth.kt:86-92`)는 비밀번호 내 공백 문자 포함을 금지하지 않아 앞뒤/중간 공백이나 제어문자가 포함된 비밀번호도 통과합니다.
  - **공격/장애 시나리오**: 사용자가 아이디 입력란에 대용량 클립보드 텍스트(수백 KB 이상)를 붙여넣은 뒤 홈 버튼을 눌러 백그라운드로 전환하면, `SavedStateHandle`이 Activity `onSaveInstanceState` Bundle로 직렬화되면서 Android Binder 한계(1MB)를 초과해 `TransactionTooLargeException`으로 앱이 강제 종료됩니다. 또한 `SignupState.canSubmit`(`Signup.kt:112`)이 `id.isNotBlank()`만 확인하므로 공백이나 개행이 섞인 비정상 아이디로 가입 제출이 가능합니다.

##### [SEC-04] `main` 소스셋 내 데모 인증번호(`582914`) 및 데모 계정(`demo_siheung`) 상수 포함 (심각도: **Low**)
- **근거**:
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:16-17, 37, 98`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecovery.kt:89, 99`
- **상세 분석 및 구체적 장애 시나리오**:
  - `RECOVERY_DEMO_CODE = "582914"`와 `RECOVERY_DEMO_ID = "demo_siheung"`가 `src/debug`가 아닌 `feature-auth/src/main`에 `public const val`로 선언되어 있으며, `PasswordRecoveryViewModel`은 `AuthRepository`를 거치지 않고 클라이언트 내부에서 `s.code != RECOVERY_DEMO_CODE`로 직접 비교합니다.
  - 화면 상단에 `DsFakeDataBanner`로 모의 화면임을 명시하고 실제 서버 상태를 변경하지 않으므로 즉각적인 인증 우회는 아니나, 향후 실서버 API 연동 시 이 하드코딩된 검증 분기가 제거되지 않고 남을 경우 모든 사용자의 비밀번호 찾기 인증이 고정 코드 `"582914"`로 통과하는 치명적 취약점이 될 수 있습니다.

##### 민감 정보(`password`, `code`) 미저장 검증 (양호)
- **근거**:
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:76, 84-96, 206-216`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:125-151, 280`
  - `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:88, 124, 136`
- **상세 분석**:
  - `PhoneLoginViewModel`, `IdLoginViewModel`, `SignupViewModel` 모두 비밀번호(`password`, `confirm`)와 OTP 인증번호(`code`), 인증 완료 여부(`verifiedPhone`)를 `SavedStateHandle`이나 DataStore, Logcat에 절대 기록하지 않으며, 가입/재설정 완료 또는 단계 이탈 시 메모리에서도 즉시 빈 문자열(`""`)로 소거함을 코드와 단위 테스트(`AuthViewModelsTest.kt:180-196, 246-254`, `SignupViewModelTest.kt:176-190, 244-260`)로 확인했습니다.

---

### 2.5 `feature-provider` 모듈 (`ProviderScreens.kt`, `ProviderViewModel.kt`, `ProviderData.kt`, `feature-provider/build.gradle.kts`)

#### (1) LIFECYCLE 감사

##### [LC-01] `ProviderRoute`에서 `collectAsStateWithLifecycle()` 대신 `collectAsState()` 사용 (심각도: **Medium**)
- **근거**:
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:78`
  - `feature-provider/build.gradle.kts:14-20`
- **상세 분석 및 구체적 장애 시나리오**:
  - `app` 및 `feature-auth`의 모든 라우트는 `collectAsStateWithLifecycle()`을 사용하지만, `ProviderRoute`(`ProviderScreens.kt:78`)는 `val state by viewModel.state.collectAsState()`를 사용하며 `feature-provider/build.gradle.kts`에 `libs.lifecycle.runtime.compose` 의존성도 누락되어 있습니다.
  - **장애 시나리오**: 앱이 백그라운드(`ON_STOP`)로 내려간 상태에서도 `ProviderRoute`의 Flow 구독이 중단되지 않고 유지됩니다. 향후 `ProviderRepository`가 실시간 신청 알림이나 주기적 폴링/Flow 스트림과 연결될 경우 백그라운드에서도 불필요한 UI 상태 갱신 및 리소스 소모가 발생합니다.

##### [LC-02] `ProviderViewModel`의 `SavedStateHandle` 미사용으로 프로세스 종료 시 내비게이션 스택 및 5단계 등록 초안 유실 (심각도: **Medium**)
- **근거**:
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:21-38`
- **상세 분석 및 구체적 장애 시나리오**:
  - `ProviderViewModel`은 자체 화면 스택(`stack: List<ProviderScreen>`)과 5단계 공간 등록 폼(`draft: SpaceDraft`)을 `MutableStateFlow(ProviderUiState())` 메모리에만 보관하며 `SavedStateHandle`을 전혀 사용하지 않습니다.
  - 또한 `val state: StateFlow<ProviderUiState> = _state`(`ProviderViewModel.kt:38`)에서 `.asStateFlow()`로 읽기 전용 래핑을 하지 않아 외부에서 `MutableStateFlow`로 다운캐스팅이 가능합니다.
  - **장애 시나리오**: 공간 제공자가 공간 등록 0~2단계(공간명, 도로명 주소, 면적, 수용 인원, 비품 4종, 일일 요금, 이용 기간)를 모두 입력한 뒤 3단계(증빙 서류 첨부)에서 임대차계약서 PDF나 현장 사진을 선택하기 위해 외부 파일/갤러리 앱으로 이동했을 때 OS가 백그라운드 프로세스를 정리하면, 복귀 시 `ProviderScreen.Home`으로 리셋되며 **작성 중이던 5단계 입력 데이터가 전부 소실**됩니다.

##### [LC-07] `ProviderViewModel` / `ProviderScreens`의 비동기 경합 및 화면/토스트 엣지 케이스 (심각도: **Low**)
- **근거**:
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:46-62`
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:81-82, 320-321`
- **상세 분석 및 구체적 장애 시나리오**:
  1. **오래된 `load()` 실패 시 최신 변경 상태 덮어쓰기 (`ProviderViewModel.kt:58-60`)**:
     - `load()` 성공 시에는 `if (startedAt != mutations) return@launch`로 구버전 스냅샷을 버리지만, `catch (e: Exception)` 블록에서는 `startedAt != mutations`를 확인하지 않고 무조건 `_state.update { it.copy(loading = false, error = "내 공간을 불러오지 못했어요") }`를 설정합니다.
     - **장애 시나리오**: 초기 `load()`가 지연되는 동안 승인/등록 변경(`mutations++`)이 먼저 성공했더라도, 뒤늦게 이전 `load()`가 타임아웃/예외로 실패하면 `state.error`가 설정되어 `StateBox`(`ProviderScreens.kt:163`)가 정상 목록 대신 에러 화면으로 덮어버립니다.
  2. **`ReviewScreen`에서 대상 신청 건 부재 시 상단바 없는 빈 화면 렌더링 (`ProviderScreens.kt:321`)**:
     - `val r = state.requests.firstOrNull { it.id == s.requestId } ?: return`으로 조기 반환하므로, `state.requests`가 재로드 중이거나 해당 신청이 목록에서 제거된 상태일 때 `TopBar`조차 없는 완전히 빈 화면이 표시되며 화면 내 뒤로가기 버튼이 사라집니다.
  3. **동일 에러 토스트 연속 발생 시 두 번째 토스트 무시 (`ProviderScreens.kt:82`, `ProviderViewModel.kt:160, 174`)**:
     - `LaunchedEffect(state.toast)`는 `snackbar.showSnackbar(it)`가 끝난 뒤(~4초 후)에야 `viewModel.toastShown()`으로 `toast = null`을 초기화합니다.
     - **장애 시나리오**: 제출 실패 토스트(`"제출하지 못했어요. 입력한 내용은 그대로 있어요"`)가 떠 있는 4초 동안 사용자가 즉시 `"검수 요청"`을 다시 눌러 또 실패하면, `state.toast` 문자열 값이 이전과 동일하여 `StateFlow`가 새 이벤트를 방출하지 않고, 첫 번째 `showSnackbar`가 끝나는 순간 `toastShown()`이 호출되어 두 번째 실패 알림이 증발합니다.

---

#### (2) SECURITY & INPUT VALIDATION 감사

##### [SEC-03] `SpaceDraft` 입력 필드의 길이 무제한 및 `toIntOrNull()` 정수 오버플로 처리 미흡 (심각도: **Medium**)
- **근거**:
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:447-467, 487`
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt:81-98, 140-143`
- **상세 분석 및 구체적 장애 시나리오**:
  1. **숫자 필드(`area`, `capacity`, `pricePerDay`) 글자 수 무제한 및 `Int` 오버플로 (`ProviderScreens.kt:452-453, 465`, `ProviderData.kt:86-87, 92`)**:
     - `Field`에서 `v.filter(Char::isDigit)`만 수행하고 최대 자릿수 제한(`.take(...)`)을 두지 않았습니다.
     - **장애 시나리오**: 사용자가 요금이나 면적에 10자리 이상의 숫자(예: `3000000000`, `Int.MAX_VALUE` 초과)를 입력하면 화면에는 `NumberUnitTransformation`에 의해 `3,000,000,000원`으로 정상 표시되지만, `"다음"`을 누르면 `pricePerDay.toIntOrNull()`이 `null`을 반환하여 숫자를 입력했음에도 `"기본 요금을 숫자로 입력해 주세요"`라는 오해 소지가 있는 에러가 발생합니다. 반대로 `"00080"`처럼 선행 0이 붙은 문자열은 정규화되지 않아 최종 제출 요약 및 카드에 `"00080㎡ · 0030000원 / 일"` 형태로 그대로 노출됩니다.
  2. **텍스트 필드(`address`, `equipment`, `period`) 최대 길이 제한 및 `photoCount` 상한 부재 (`ProviderScreens.kt:450, 460, 467, 487`)**:
     - `name`(50자 제한)을 제외한 `address`, `equipment` 각 항목, `period`에 길이 제한이 전혀 없으며, `파일 추가 (모의)` 버튼(`ProviderScreens.kt:487`)도 클릭할 때마다 `photoCount`가 상한 없이 무한 증가합니다.

---

## 3. 감사 체크리스트 종합 대조표

| 점검 범주 | 세부 항목 | 상태 | 근거 및 비고 |
| --- | --- | --- | --- |
| **LIFECYCLE** | ViewModel / Coroutine Scope & 취소 | **양호 (일부 보완)** | 모든 ViewModel이 `viewModelScope`를 사용하며 `CancellationException`을 삼키지 않고 재던짐(`System.kt:47`, `AuthViewModels.kt:40, 120, 179, 235`, `Signup.kt:228, 270`, `ProviderViewModel.kt:56, 114, 156`). 단 `ProviderViewModel.load()` 에러 블록의 stale 체크 보완 필요([LC-07]). |
| **LIFECYCLE** | `SavedStateHandle` / 프로세스 종료 복원 | **미흡 (Medium)** | `PhoneLoginViewModel`, `IdLoginViewModel`, `SignupViewModel`은 적용됨(단 `SignupViewModel`은 재부팅 전 `deadline` 검증 누락 [LC-04]). **`PasswordRecoveryViewModel`([LC-03])과 `ProviderViewModel`([LC-02])은 `SavedStateHandle` 미적용.** |
| **LIFECYCLE** | 구성 변경 (Config Change) | **미흡 (Medium)** | `MainActivity` 최초 역할 선택 후 회전 시 `startDestination` 변동([LC-05]), `ServerCheckActivity` 회전 시 상태 유실 및 재요청([LC-08]). |
| **LIFECYCLE** | `collectAsStateWithLifecycle` vs `collectAsState` | **미흡 (Medium)** | `MainActivity`, `AuthScreens`, `PasswordRecovery`, `Signup`은 `collectAsStateWithLifecycle()` 사용. **`ProviderScreens.kt:78`만 `collectAsState()` 사용([LC-01]).** |
| **LIFECYCLE** | `LaunchedEffect` / `DisposableEffect` 키 및 누수 (Kakao `MapView` 포함) | **주의 (Low)** | `MapCheckActivity.kt:43-46`에서 `resume()`/`pause()`/`finish()` 호출은 정상이나 비동기 콜백이 Activity를 캡처함([LC-08]). `ProviderScreens.kt:82`의 `LaunchedEffect(state.toast)`는 동일 문자열 연속 토스트를 누락할 수 있음([LC-07]). |
| **LIFECYCLE** | 내비게이션 백스택 (Navigation Back Stack) | **미흡 (Medium)** | `MainActivity.kt:94` 가입 중 `유형 바꾸기` 시 `popUpTo(nav.graph.id) { inclusive = true }`로 백스택 전체 삭제, `MainActivity.kt:89, 95` `nav.popBackStack()` 연타 시 언더플로([LC-05]). |
| **LIFECYCLE** | 중복 제출 경합 (Double-submit Races) | **양호 (일부 보완)** | `RoleViewModel`(`inFlight`), `PhoneLoginViewModel`(`sending`/`submitting`), `IdLoginViewModel`(`submitting`), `SignupViewModel`(`sending`/`submitting`), `PasswordRecoveryViewModel`(`busy`), `ProviderViewModel`(`submitting` + `mutations` 카운터) 모두 중복 탭 차단 확인. 단 `PhoneLogin`/`IdLogin`은 제출 중 텍스트 수정 가드 추가 권장([LC-06]). |
| **SECURITY** | 민감 정보 저장·로깅 (비밀번호, OTP 코드) | **양호** | 비밀번호·OTP 코드·인증 완료 상태는 `SavedStateHandle`, DataStore, Logcat 어디에도 저장·출력되지 않으며 완료/이탈 시 메모리에서 즉시 소거됨. |
| **SECURITY** | Exported 컴포넌트 | **주의 (Low)** | `release` 매니페스트에는 `MainActivity`만 `exported="true"`로 노출됨. `debug` 매니페스트의 진단용 액티비티 3종은 무권한 `exported="true"`([SEC-05]). |
| **SECURITY** | Cleartext / Network Security Config | **양호** | `debug`에서만 `10.0.2.2`에 한정해 HTTP 허용(`network_security_config.xml`), `release`는 HTTPS 전용(`core-data/build.gradle.kts:14`). |
| **SECURITY** | `BuildConfig` 키 관리 | **양호 (외부 미검증)** | `.env` gitignore 처리 및 32자리 hex 검증 적용(`app/build.gradle.kts:22-27`). 카카오 콘솔의 패키지명·키 해시 제한 설정 여부는 **미검증(Unverified)**. |
| **SECURITY** | `allowBackup` / 데이터 추출 방어 | **미흡 (Medium)** | `app/src/main/AndroidManifest.xml`에 `allowBackup="false"` 및 `dataExtractionRules` 미설정([SEC-01]). |
| **SECURITY** | 릴리스 빌드 하드닝 (R8 / Minify) | **미흡 (Medium)** | `app/build.gradle.kts`에 `release` `isMinifyEnabled = true` 미설정([SEC-02]). |
| **SECURITY** | 입력값 검증 (Input Validation) | **미흡 (Medium)** | `id`, `address`, `equipment`, `period` 길이 제한 부재 및 `area`, `capacity`, `pricePerDay` 자릿수 무제한으로 인한 `toIntOrNull()` 오버플로([SEC-03]). |
| **SECURITY** | 클라이언트 전용 신뢰 (`UserRole` 인가 오용) | **주의 (Low)** | 평문 DataStore의 `UserRole`은 UI 선호도용으로 명시되어 있으나 `SignupViewModel.submit(role)`에 전달됨([SEC-06]). 실서버 연동 시 서버 측 역할·권한 검증 필수. |
| **SECURITY** | 에러 메시지 정보 노출 (Error Leakage) | **양호** | `SystemRepository`의 `PingFailure` 및 모든 인증/제공자 ViewModel이 고정된 일반 안내 문구만 노출하고 예외 원문/응답 본문을 숨김(`MapCheckActivity.kt:36` 포함). |

---

## 4. 미검증 항목 (Unverified)

1. **실기기/에뮬레이터 런타임 렌더링 및 Kakao Map 타일 로드**: 본 감사는 정적 코드·매니페스트 분석과 JVM 단위 테스트(`./gradlew test`) 범위에서 수행되었으며, 실제 에뮬레이터/단말에서의 Kakao Map SDK 네이티브 엔진(`MapView`) GL 렌더링 및 메모리 프로파일링은 실행하지 않았습니다(**미검증**).
2. **카카오 디벨로퍼스 콘솔 키 제한 정책**: `BuildConfig.KAKAO_NATIVE_APP_KEY`에 대해 카카오 콘솔 측에서 앱 패키지명 및 서명 키 해시(Debug/Release Key Hash) 검증이 활성화되어 있는지는 외부 서비스 설정이므로 확인할 수 없습니다(**미검증**).
3. **실제 운영 백엔드 API 연동 및 세션/인가 계약**: 현재 백엔드에서 확인된 엔드포인트는 `GET /api/v1/system/ping` 하나뿐이며(`core-data/build.gradle.kts:12` 기본값 `https://api.invalid/`), 인증·공간·신청 API는 모두 로컬 Fake(`FakeAuthRepository`, `FakeProviderRepository`)로 동작하므로 실서버 연동 시의 토큰 저장소 암호화 및 서버 인가 처리는 향후 API 계약 확정 후 재검증이 필요합니다(**미검증**).
