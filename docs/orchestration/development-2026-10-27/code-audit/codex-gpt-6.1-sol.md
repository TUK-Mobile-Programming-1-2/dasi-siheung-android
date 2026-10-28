# Android 생명주기·보안 읽기 전용 감사

- 작성일: 2026-10-27 KST. 대상: `test`, HEAD `08523487cd76cd9a28c3b306be4c59c3afc03a41`.
- 작업자/소유 파일: dispatched Codex, 이 보고서만 편집. 앱 소스·빌드 설정·Git 상태를 변경하지 않았고 다른 저장소에서 명령을 실행하지 않았다.
- 범위: app main/debug의 Activity·Application·manifest·network security·Gradle, core-data Auth/System/Gradle, core-ui Components/Theme, feature-auth 전체 요청 화면·ViewModel·OtpCountdown, feature-provider Screens/ViewModel/Data.
- 방법: `code-review-excellence`, `android-coroutines` 지침에 따른 행 단위 정적 검토. 같은 HEAD의 `graphify-out/GRAPH_REPORT.md`와 로컬 `tools/graphify/run explain SignupViewModel`을 탐색 보조로 사용하고 실제 소스로 대조했다. 그래프 추론 간선을 정확성 증거로 사용하지 않았다.
- 판정: High 발견 없음, Medium 2건, Low 5건. 아래 실패 시나리오는 코드에서 도출한 것으로 **기기 재현은 모두 미검증(unverified)**이다. 현재 인증/제공자는 명시된 모의 구현이며 실제 계정 탈취·서버 권한 우회를 확인한 것이 아니다.

## 발견 사항

### F01 · Medium · 가입 인증 완료가 오래된 잔여 시간 상태를 신뢰함

**근거:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:109`, `Signup.kt:154–163`, `Signup.kt:245–249`. `canVerify`는 마지막 ticker가 쓴 `remainingSec`만 확인하며, `verify()`는 마감 시각을 다시 계산하지 않고 countdown을 제거한 뒤 Account로 이동한다. 비교 대상인 `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:174`의 전화 로그인은 제출 직전에 실제 deadline을 확인한다.

**실패 시나리오:** 유효한 형식의 코드를 입력하고 잔여 시간이 양수인 상태에서 앱/메인 스레드가 정지하거나 Doze로 ticker가 지연된다. 실제 180초가 지난 뒤 다음 ticker 갱신보다 먼저 `verify()`가 호출되면 만료한 challenge로 Account 단계에 들어간다. 모의 인증 흐름의 만료 경계 오류이며 실제 서버 검증 우회를 뜻하지 않는다.

**권고:** `verify()`에서 보관된 deadline으로 `OtpCountdown.remainingSec()`를 즉시 계산하고 0이면 challenge를 무효화한다. `SignupViewModelTest.kt:219–230`의 기존 clock-jump 검사는 ticker를 먼저 실행한 후 판정하므로 이 호출 순서를 검증하지 않는다. ticker 실행 없이 clock만 만료 이후로 옮긴 경우를 후속 회귀 검사로 추가할 수 있다.

### F02 · Medium · 비밀번호 복구의 만료 시간이 실행된 tick 수에 따라 늘어남

**근거:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/PasswordRecoveryViewModel.kt:35–39`, `PasswordRecoveryViewModel.kt:73–89`, `PasswordRecoveryViewModel.kt:94–104`, `PasswordRecoveryViewModel.kt:116–124`. 복구 timer는 `delay(1000)`마다 1을 빼며, 검증/저장은 이 카운터만 신뢰한다. `OtpCountdown.kt:10–15`의 단조 시각 계산을 사용하지 않는다.

**실패 시나리오:** 인증 또는 새 비밀번호 입력 상태에서 기기가 잠들어 timer 실행이 수 분 지연된다. 복귀 후 실제로는 시간이 지났어도 카운터는 지연된 tick 한 번만 차감하므로 검증 또는 저장이 계속 허용된다. `verifiedPhone`과 입력한 비밀번호를 만료 시 지우는 동작도 그만큼 늦어진다. 현재 저장은 로컬 체험이므로 실제 비밀번호 변경의 취약점으로 분류하지 않았다.

**권고:** 복구도 단조 시각 deadline을 사용하고 verify/save에서 직접 만료를 검사한다. 서버 연결 시 TTL·재시도 제한·검증 grant는 서버가 강제해야 한다. 기존 `PasswordRecoveryViewModelTest.kt:49–56`은 scheduler가 모든 tick을 실행하는 정상 시간 경과만 검사한다.

### F03 · Low · 가입 challenge 복원에 재부팅 전 단조 시각을 배제하는 방어가 없음

**근거:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:121–139`는 SavedStateHandle의 deadline을 그대로 복원한다. `OtpCountdown.kt:10`의 기준은 부팅 후 경과 시간이다. 전화 로그인에는 `AuthViewModels.kt:89–93`에서 `left > OTP_SECONDS`인 deadline을 버리는 방어가 있다.

**실패 시나리오:** 부팅 후 오랜 시간이 지난 기기에서 가입 OTP를 요청한 뒤, 재부팅을 거친 task의 saved state가 복원되면 새 부팅 기준보다 훨씬 큰 deadline으로 수 시간 이상을 표시할 수 있다. 재부팅 후 해당 saved state가 실제 복원되는지는 OS/task 정책에 따라 달라지므로 **미검증**이다. 일반적인 동일 부팅 내 프로세스 종료 복원에는 이 문제가 없다.

**권고:** 최소한 전화 로그인과 동일한 최대 수명 검사로 비정상 deadline을 폐기한다. 부팅 경계를 확실하게 구분하려면 부팅 식별 또는 서버 challenge 재확인이 필요하다.

### F04 · Low · 제공자 화면의 상태·스낵바 처리가 STOPPED 생명주기에 묶이지 않음

**근거:** `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:78`은 `collectAsState()`를 사용한다. `ProviderScreens.kt:82`의 `LaunchedEffect(state.toast)`는 스낵바 표시가 끝나면 `toastShown()`을 호출한다. 모의 작업은 `ProviderViewModel.kt:109–120`, `ProviderViewModel.kt:148–160`의 viewModelScope에서 계속되고, `ProviderViewModel.kt:174`가 toast를 제거한다.

**실패 시나리오:** 승인/제출 직후 Home 버튼으로 Activity를 STOPPED 상태로 보낸다. composition이 유지된 동안 완료 상태가 계속 수집되고 스낵바 effect가 실행되어, 화면을 다시 보기 전에 안내가 소비될 수 있다. 현재 StateFlow 규모가 작아 심각한 자원 누수나 영구 Activity 누수를 확인한 것은 아니다. 스낵바의 실제 백그라운드 종료 시점은 **기기 미검증**이다.

**권고:** 상태 수집을 `collectAsStateWithLifecycle()`로 통일하고 스낵바 표시/소비도 STARTED 이상에서 수행한다. 회전 중 effect 취소 시 toast가 남아 다시 표시되는 현재 성질은 중요한 결과를 잃지 않는 방향이므로 유지한다.

### F05 · Low · 아이디 입력에 크기 제한이 없어 saved-state Bundle이 커질 수 있음

**근거:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/AuthViewModels.kt:210–213`은 크기 제한 없는 ID를 SavedStateHandle에 저장한다. 가입도 `Signup.kt:254`에서 무제한 ID를 받아 `Signup.kt:149`에 저장한다. `core-ui/src/main/java/com/dasisiheung/android/core/ui/Components.kt:138–148`의 공용 BasicTextField는 별도 길이 제한을 적용하지 않는다.

**실패 시나리오:** 사용자가 수십만 자 이상의 문자열을 ID 필드에 붙여 넣은 뒤 앱을 백그라운드로 보내거나 화면을 재생성한다. ID가 Activity saved-state Bundle에 들어가면서 Binder 전송 한도를 넘겨 `TransactionTooLargeException` 또는 상태 저장 실패를 유발할 수 있다. 실제 허용 크기·발생 임계값·붙여 넣기 경로는 **미검증**이고, 원격 공격이나 다른 앱의 데이터 접근을 확인하지 않았다.

**권고:** ID 계약을 확인해 입력/저장 크기를 제한한다. 제품상 최대 길이가 미정이어도 saved state에 비정상적으로 큰 문자열을 넣지 않는 방어 한도를 둘 수 있다. 비밀번호를 임의로 자르거나 saved state로 옮기지는 않는다.

### F06 · Low · 가입의 뒤로 가기가 비밀번호·확인 입력을 메모리에 남김

**근거:** `feature-auth/src/main/java/com/dasisiheung/android/feature/auth/Signup.kt:193–196`의 Account → Phone 전이는 challenge/code/verifiedPhone을 지우지만 password/confirm은 유지한다. Phone → Terms도 `Signup.kt:188–191`에서 해당 필드를 제거하지 않는다. 모의 완료에서는 `Signup.kt:280`에서 두 필드를 명시적으로 지운다.

**실패 시나리오:** Account에서 비밀번호를 입력하고 이전 단계로 돌아간 뒤 다른 번호로 재인증하면 이전 비밀번호와 확인값이 새 Account 화면에도 남아 있다. 사용자는 인증을 취소/변경했지만 credential의 메모리 수명은 ViewModel이 제거될 때까지 이어진다. SavedStateHandle/디스크 저장이나 외부 유출을 발견한 것은 아니며 실제 외부 메모리 읽기는 **미검증**이다.

**권고:** 인증을 무효화하거나 Account를 떠날 때 password/confirm을 지운다. 코드도 인증 성공 직후 더 필요하지 않으면 지운다. 회전 시 동일 입력 유지와 인증 취소 시 삭제를 별도 정책으로 구분한다.

### F07 · Low · 아이디 로그인에서 가입을 마치면 로그인 root가 두 개 남음

**근거:** `app/src/main/java/com/dasisiheung/android/MainActivity.kt:84`는 ID 위에 Signup을 push한다. 완료 처리인 `MainActivity.kt:97`은 Signup만 제거하고 PHONE을 추가하며, 그 아래 ID는 제거하지 않는다. `launchSingleTop`은 목적지가 현재 top일 때만 중복을 막는다.

**실패 시나리오:** ID 로그인 → 회원가입 → 모의 완료 → 시작하기 순서로 이동하면 스택은 `ID → PHONE`이 된다. PHONE에서 시스템 Back을 누르면 이전 ID 로그인으로 돌아가며, 보존된 ID ViewModel의 이전 입력도 나타날 수 있다. PHONE에서 가입을 시작한 경우와 완료 뒤 Back 동작이 달라진다. NavController 기기 실행은 **미검증**, 판정은 명시된 pop 범위에 근거한다.

**권고:** 가입 완료 후 의도한 로그인 root 하나만 남도록 공통 root/pop 전략을 사용하고, PHONE/ID 양쪽 진입 경로의 완료 뒤 Back을 확인한다. 성공 세션은 아직 없으므로 인증 후 화면 역진입 취약점으로 확대하지 않는다.

## 보안 관찰 및 알려진 한계

다음 항목은 위 7건과 분리한 **Info** 관찰이다. 위험이 현실화되는 조건과 미검증 범위를 함께 적었다.

| 항목 | 파일·행 근거 | 판정·구체적 시나리오 및 남은 확인 |
| --- | --- | --- |
| Info · 자격증명 저장·로그 | `AuthViewModels.kt:76–95`, `AuthViewModels.kt:199–207`, `Signup.kt:125–150`, `PasswordRecoveryViewModel.kt:44–46`, `core-data/.../Auth.kt:28–38` | phone/ID/challenge deadline만 saved state, DataStore에는 role만 기록한다. 비밀번호·OTP를 저장하거나 출력하는 앱 소스의 로그 호출은 찾지 못했다. 프로세스 종료 뒤 ID/전화는 돌아오지만 비밀번호/OTP는 비워지는 설계다. 실제 OS saved state/SDK 로그·키보드 캐시·heap dump 검사는 미검증이다. |
| Info · 모의 인증과 client-only 권한 | `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:23`, `Auth.kt:60–71`, `Signup.kt:244–249`, `PasswordRecoveryViewModel.kt:15–17`, `PasswordRecoveryViewModel.kt:98–104`, `MainActivity.kt:65–67` | role은 UI 선호값이며 서버 인증 토큰을 발급하지 않는다. 가입은 형식상 맞는 코드로 다음 단계에 가고 복구에는 공개된 고정 모의 코드가 있으나 실제 서버 계정/비밀번호가 바뀌지 않는다. 이 로직을 그대로 실제 API에 연결하면 공격자가 임의 코드/role로 권한을 주장할 수 있으므로 서버 검증 grant·소유권 검사로 교체해야 한다. 현재 서버 권한 우회는 확인되지 않았다. |
| Info · exported 진단 Activity | `app/src/debug/AndroidManifest.xml:6–8`, `app/src/main/AndroidManifest.xml:9`, `app/build.gradle.kts:36` | 다른 로컬 앱이 명시적 Intent로 debug Map/ServerCheck/ProviderPreview를 실행할 수 있다. map/ping 요청 유발이나 모의 provider 진입은 가능하지만 사용자 입력 Intent를 소비하거나 실제 제공자 API를 호출하지 않는다. debug artifact를 배포할 때는 진단 진입 제한을 검토한다. release 소스에는 이 Activity가 없으며 기존 release merged manifest에도 없었다. launcher의 exported=true 자체는 결함이 아니다. |
| Info · cleartext 경계 | `app/src/debug/res/xml/network_security_config.xml:3–6`, `app/src/debug/AndroidManifest.xml:4`, `core-data/build.gradle.kts:12–18`, `core-data/build.gradle.kts:28–30` | debug만 `10.0.2.2`의 HTTP를 허용하고 다른 호스트는 거부한다. release URL은 HTTPS·userinfo/query/fragment 금지를 검증한다. 향후 실제 자격증명을 debug HTTP에 보내면 로컬 host 구간에서 평문에 노출되지만 현재 전송되는 업무 요청은 ping뿐이다. TLS 패킷·네트워크 공격 검증은 미실행이다. |
| Info · BuildConfig 지도 키 | `app/build.gradle.kts:22–27`, `app/src/main/java/com/dasisiheung/android/MainActivity.kt:33` | native app key는 로컬 .env에서 읽어 모든 변형의 BuildConfig에 포함된다. APK 역공학으로 추출 가능하므로 서버 비밀로 간주할 수 없다. 패키지·서명 key-hash 제한이 없으면 외부에서 키를 재사용할 수 있으나 카카오 콘솔 제한 설정은 미검증이다. .env 값·생성된 키 상수는 읽거나 보고서에 복사하지 않았다. |
| Info · backup/data extraction 정책 미지정 | `app/src/main/AndroidManifest.xml:4–8`, `core-data/src/main/java/com/dasisiheung/android/core/data/Auth.kt:28–38` | allowBackup/fullBackupContent/dataExtractionRules의 명시 설정이 없다. 백업/기기 이전 설정이 허용하는 환경에서는 role 선호값도 함께 복원되어 새 기기에서 유형 선택을 건너뛸 수 있다. 현재 DataStore에 credential이 없으므로 비밀번호 백업 유출로 보고하지 않는다. 향후 session 저장 전 백업 포함/제외 정책을 확정해야 하며 실제 backup/restore 및 OEM 동작은 미검증이다. |
| Info · release R8 미설정 | `app/build.gradle.kts:10–30` | release minify/shrink/ProGuard 설정이 없다. 현 설정으로 릴리스하면 앱 코드·모의 상수의 역분석이 쉬운 상태로 남는다. R8은 키 보호나 서버 인가를 대신하지 않으며, 현재 모의 상수 노출을 실제 인증 비밀 유출로 분류하지 않았다. 서명된 release APK·DEX·R8 산출물은 이번에 생성/검증하지 않았다. |
| Info · 오류 메시지 | `core-data/src/main/java/com/dasisiheung/android/core/data/System.kt:35–56`, `AuthViewModels.kt:42–43`, `AuthViewModels.kt:123–125`, `Signup.kt:273–275`, `ProviderViewModel.kt:118–119`, `ProviderData.kt:51–53`, `app/src/debug/java/com/dasisiheung/android/MapCheckActivity.kt:35–36` | ping/auth/map의 UI 오류는 payload 대신 고정 문구/이유 코드다. Provider의 ApprovalBlockedException 메시지는 현재 앱이 직접 만든 모의 문자열로 신청자명을 포함한다. 실제 서버 예외를 이 타입으로 감싸면 민감한 서버 오류가 그대로 노출될 수 있으므로 향후 remote 구현에서 허용된 업무 오류만 매핑해야 한다. 현재 서버 스택/토큰 노출은 찾지 못했다. |

## 기능별 생명주기·보안 점검 범위

| 기능 | 생명주기 확인 | 보안 확인 |
| --- | --- | --- |
| MainActivity / DasiApp | `MainActivity.kt:46`의 lifecycle-aware 구독, `MainActivity.kt:63–65`의 NavController/시작점 보존. F07의 완료 스택은 수정 후보. Application에는 coroutine/Activity 참조가 없다. | role로 로그인 성공을 만들지 않는다. 키 초기화만 수행하며 key restriction은 미검증. |
| RoleSelection | `AuthViewModels.kt:29–45`는 쓰기 전 inFlight를 동기 설정하고 cancellation을 다시 던진다. `AuthScreens.kt:98–108`은 확인 상태 기반 effect와 rememberSaveable을 사용한다. 회전 뒤 VM 확인 상태로 navigation을 재시도할 수 있다. | DataStore role 저장만 수행. 선택값은 권한 증명이 아니다. |
| PhoneLogin | `AuthViewModels.kt:111–137`, `AuthViewModels.kt:160–185`는 발송/제출을 상호 차단하고 이전 번호의 응답을 거부한다. ticker Job을 교체/취소하며 viewModelScope에 묶는다. phone/challenge/deadline 복원, code 복원 제외. `AuthScreens.kt:174` lifecycle-aware. | client TTL 검사는 submit에서도 수행. OTP·password 로그/영속 저장 없음. 실제 OTP 실패 제한은 서버 미연결로 미검증. |
| IdLogin | `AuthViewModels.kt:218–241`에서 즉시 submitting을 설정하고 cancellation을 다시 던진다. ID만 복원한다. navigation saveState에 의해 tab 전환 시 VM/메모리 입력이 남을 수 있는 것은 현재 코드의 의도다. | password는 마스킹(`AuthScreens.kt:240–241`)하고 정확한 문자열을 유지한다. 길이 없는 saved ID는 F05. |
| Signup | `Signup.kt:225–240`, `Signup.kt:267–282`는 viewModelScope·취소 재전파·중복 제출 guard를 적용한다. process-death 시 Account/Done을 Phone으로 내리고 검증 grant/비밀번호를 복원하지 않는다. F01/F03/F06 참고. | 코드 검증은 모의, 필수 약관/현재 전화/비밀번호 규칙은 VM에서도 확인. 최종 서버 인증·중복 ID 확인은 미연결. |
| PasswordRecovery | `PasswordRecovery.kt:32–37`은 lifecycle-aware 구독과 단계별 BackHandler. busy를 지연 전에 설정해 send/save 중복을 막고 finally로 해제한다. SavedStateHandle이 없어 프로세스 재생성 시 Phone 초기값부터 다시 시작한다. F02 참고. | 고정 코드/모의 ID를 화면에 명시. 완료/만료/back 시 grant·비밀번호를 지운다. 비밀번호를 복원하지 않는 것은 안전한 쪽의 동작이며 nonsecret 입력 복원 미지원은 현 한계다. |
| OtpCountdown | `OtpCountdown.kt:10–15`은 elapsedRealtime 기반으로 wall clock 변경 영향을 피한다. Phone/Signup ticker는 VM scope에서 취소된다. 재부팅 epoch는 별도 문제로 F03에 기록했다. | 계산값은 UI 보조이며 서버 TTL을 대신할 수 없다. |
| ProviderPreview / Provider | `ProviderScreens.kt:76`의 기본 viewModel은 현재 PreviewActivity 소유이므로 회전 시 유지된다. `ProviderViewModel.kt:37`은 SavedStateHandle 없이 stack/draft를 보관하므로 프로세스 종료 뒤 Home과 초기 fake 데이터로 돌아간다. `ProviderViewModel.kt:165–170`은 임시저장 미지원 안내를 명시한다. 승인/거절/제출 guard·취소 전파·오래된 load 결과 방지(`ProviderViewModel.kt:40–59`)는 확인했다. F04 참고. | ProviderData는 네트워크·파일·실제 증빙 저장을 하지 않는다. 숫자는 toIntOrNull/양수, 최종 모든 단계 검사를 수행한다. 기간은 비어 있지 않은 문자열만 확인(`ProviderData.kt:93`)하는 모의 한계이며 실제 날짜·업로드·소유권 검증은 미검증이다. |
| ServerCheck | `ServerCheckActivity.kt:41–49`의 composition scope/effect는 composition 제거 시 취소된다. 회전하면 결과/요청을 복원하지 않고 이전 ping 취소 후 새 GET을 한다. STOPPED만으로 작업이 취소되지는 않지만 제한된 진단 GET이다. | `System.kt:47–48`은 취소를 보존하고 timeout이 유한하다. 실패 payload는 고정 이유로 매핑한다. `ServerCheckActivity.kt:46`은 그 이유만 표시한다. |
| MapCheck | `MapCheckActivity.kt:43–46`에서 resume/pause/finish를 전달하고 destroy 시 mapView 참조를 제거한다. 빈 키 경로는 nullable mapView로 안전하게 지나간다. 비동기 callback이 Activity/status를 캡처하지만 SDK가 finish 이후 callback을 언제 해제하는지 소스만으로 확인 불가. 실제 누수로 단정하지 않았다. | 오류 화면에 SDK exception/key를 출력하지 않는다. SDK 자체 logcat, 비동기 파괴/재생성·renderer 정리·회전 중 start 취소는 미검증이다. |
| core-data System/Auth | suspend Retrofit·delay는 scope 호출자가 취소한다. 전역 CoroutineScope·Activity context 보유 없음. Onboarding은 ApplicationContext와 singleton을 사용한다. | HTTP timeout/고정 오류/HTTPS release 구성 확인. FakeAuth는 세션을 발급하지 않는다. |
| core-ui Components/Theme | `Components.kt:119–121`의 interaction 수집은 composition 범위, 버튼은 loading 동안 비활성화(`Components.kt:71`). Theme에는 effect/coroutine/Context 보유가 없다. | 공용 필드가 자체 영속 저장을 하지 않으며 비밀번호 변환은 호출 화면에서 준다. UI 비활성화 외에 중요한 제출 동작에는 VM guard도 있다. |

## 실제 검사와 제한

1. 시작 시 `git status --short`는 비어 있었으며 HEAD와 그래프의 기준 commit이 일치했다. 정적 검토 후에도 `git diff --stat`는 비어 있었다. 소스 행 근거는 현재 파일에서 직접 읽었다.
2. 로컬 Graphify explain 명령은 exit 0. 설치·그래프 재생성·외부 호출을 하지 않았다.
3. 다음 허용된 검사 명령을 한 번 실행했다. 기존 JBR/프로젝트 내부 Gradle·Android·TMP 캐시를 사용하고 live backend opt-in을 제거했다.

   ```sh
   env -u DASI_LIVE_BACKEND \
     JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' \
     GRADLE_USER_HOME="$PWD/.cache/gradle" \
     ANDROID_USER_HOME="$PWD/.cache/android" TMPDIR="$PWD/.cache/tmp" \
     ./gradlew --offline --no-daemon -Pandroid.builder.sdkDownload=false test
   ```

4. 결과는 **exit 1, BUILD FAILED**. `:feature-auth:kspDebugKotlin`에서 `feature-auth/build/generated/ksp/debug/java/com/dasisiheung/android/feature/auth/SignupViewModel_HiltModules.java`의 `FileNotFoundException`으로 9초 후 중단됐다. 이번 실행에서 core-data/provider 테스트는 UP-TO-DATE였으며 신규 실행 성공으로 계산하지 않는다. coordinator는 같은 worktree의 동시 Gradle 작업 충돌로 보인다고 회신했고 재시도하지 말고 정적 감사로 마무리하도록 지시했다. 충돌 원인은 독립 확인하지 않았다. 캐시 삭제/수정이나 재실행은 하지 않았다.
5. 기존 debug test XML은 core-data 7건(1 skipped), auth 44건, provider 17건이며 기록상 실패/오류는 0이다. 이것은 기존 산출물 확인일 뿐 이번 감사에서 68건을 새로 통과시킨 증거가 아니다. 기존 테스트가 화면 재생성·실제 OS Bundle 직렬화·Doze를 통과했다는 뜻도 아니다.
6. 기존 `app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml:23–39`와 `:48–71`을 읽었다. debug 진단 Activity 부재, launcher만 앱 Activity로 exported, InitializationProvider non-exported, ProfileInstallReceiver의 DUMP permission을 확인했다. 이번 작업에서 release manifest를 새로 생성하지 않았으므로 현재 소스에 대한 독립적인 새 release 빌드 증거로 삼지 않는다.
7. 미실행: emulator/device UI, 실제 process kill/rotation/Doze/reboot, navigation instrumentation, backup/restore, signed release/R8/DEX 검사, Kakao 콘솔·SDK 로그·heap leak 검사, live backend 요청. 새로운 API·권한·OTP 정책을 가정하거나 설치/커밋/브랜치 작업을 하지 않았다.

## 후속 우선순위

먼저 F01/F02의 만료 판정을 동일한 deadline 기준으로 맞추고, F03의 복원 방어를 적용하는 것이 합리적이다. F04–F07은 생명주기 정리·입력 크기·자격증명 제거·Back 동작을 각각 좁게 수정할 수 있다. coordinator가 동시 빌드를 정리한 뒤 기존 검사와 해당 경계 회귀 검사를 단독 실행해야 하며, 실제 인증/제공자 서버 연결 전에는 서버 grant·소유권·TTL 계약과 백업/릴리스 정책을 별도로 확인해야 한다.
