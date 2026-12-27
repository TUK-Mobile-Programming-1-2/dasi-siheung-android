# 다시, 시흥 Android (`dasi-siheung-android`)

시흥 빈 상가와 창작자(이용자)·공간 제공자를 연결하는 **다시, 시흥** Android 앱입니다. 운영 서버(Cloudtype Spring Boot API)와 HTTPS로 통신하며 DB에 직접 접속하지 않습니다.

- **기술 스택**: Kotlin 2.3.21 · AGP 9.5.0 · Jetpack Compose(Material 3) · Navigation Compose · Hilt · Coroutines · Retrofit 3 · OkHttp 5 · kotlinx.serialization · DataStore · Coil 3 · Kakao Map SDK · Firebase(FCM·Analytics) · JUnit · MockWebServer
- **SDK/JDK**: `compileSdk=37`, `minSdk=26`, `targetSdk=36`, Gradle 데몬 JDK 25 (`gradle/gradle-daemon-jvm.properties`)

## 구조와 의존 방향

9개 Gradle 모듈(`settings.gradle.kts`)로 구성되며 의존 방향은 단방향입니다.

```text
app                 앱 조립, 내비게이션, 푸시/알림 수신, 딥링크
feature-*           화면(Compose) + ViewModel (기능 모듈 간 상호 의존 금지)
  ├─ feature-auth       역할 선택·로그인·회원가입·계정 복구
  ├─ feature-common     마이·설정·채팅 목록·제공자 채팅·알림·신고·문의·FAQ
  ├─ feature-provider   공간 제공자 화면 (유일하게 src/main/kotlin + 수동 팩토리 사용)
  ├─ feature-explore    창작자 탐색·지도·공간 상세·이용 신청·창작자 채팅
  ├─ feature-community  동네생활 커뮤니티
  └─ feature-activity   내 활동(신청 내역·찜·후기)
core-data           도메인 모델, 저장소 인터페이스/구현, 세션, remote(API·DTO·매퍼)
core-ui             디자인 시스템(테마, Ds* 공통 컴포넌트)
```

- 의존 방향: `app → feature-* → core-data, core-ui`. 모든 `*/build.gradle.kts`와 `graphify update .` 지식그래프(339파일·5,878노드·15,495엣지)에서 기능 모듈 간 교차 의존 없음을 확인했습니다.
- 담당 구분: `feature-explore`·`feature-community`·`feature-activity`는 창작자 영역(`yeji798` 담당 주석), `app`·`core-*`·`feature-auth`·`feature-common`·`feature-provider`는 공통/제공자 영역(`dldnwls07` 주도)입니다.
- iOS 대응: `dasi-siheung-ios`가 같은 화면·도메인 규칙을 공유하므로(`docs/code-principles.md` 5장) 규칙·문구 변경 시 PR에 iOS 영향 여부를 적습니다.

## 설치·실행·테스트·린트

### 환경 설정 (모두 gitignore, 선택)
- 루트 `.env` (`.env.example` 참고): `KAKAO_NATIVE_APP_KEY=<32자 hex>`(평문 `KEY=value`, 비면 지도 미초기화).
- `app/google-services.json`: 없어도 빌드되며 푸시만 비활성화됩니다.
- `keystore.properties` (`keystore.properties.example` 참고) 또는 `DASI_UPLOAD_*` 속성/환경변수: Play 서명 릴리스용.
- API 주소 재정의: `-PdasiApiBaseUrl=https://.../`(릴리스, HTTPS 필수), `-PdasiDebugApiBaseUrl=http://10.0.2.2:8080/`(디버그).

### 실행해 확인한 명령 (이 워크트리에서 통과)
```sh
./gradlew testDebugUnitTest lintDebug :app:assembleDebug :app:compileReleaseKotlin --offline --continue
graphify update .   # 유료 API·LLM 없이 AST 지식그래프 갱신
```
- 단위 테스트 105개 스위트·1,042건 통과(1건 opt-in 스킵, 실패·오류 0건), `lintDebug` 오류 0건, 디버그 APK 조립 및 릴리스 Kotlin 컴파일 통과 확인.

### 아직 실행하지 않은 명령 (환경·네트워크·기기 필요)
```sh
./gradlew :app:assembleRelease :app:bundleRelease                # 온라인 미실행(오프라인 시도 시 compose-group-mapping:2.3.21 캐시 부재로 실패)
./gradlew :app:assembleRelease -Pdasi.debugSignRelease=true      # 로컬 휴대폰 QA 전용(배포 금지)
node --test tests/api/contract_verification.test.mjs             # 배포 서버 호출(미실행)
./gradlew :core-data:testDebugUnitTest -Dtest.live=true          # 실서버 opt-in 테스트(미실행)
```
- 에뮬레이터·실기기 설치 실행과 Compose UI 계측 테스트(`androidTest` 미구현)는 실행하지 않았습니다.

## 도메인·코드 규칙

- 상세 기준은 `docs/code-principles.md`와 `docs/orchestration/branch-policy.md`를 따릅니다.
- 화면/ViewModel은 Retrofit·OkHttp를 직접 쓰지 않고 `core-data` 저장소 인터페이스를 거칩니다.
- 화면 상태는 불변 `data class` + 비공개 `MutableStateFlow` + 공개 `StateFlow`(UDF)로 관리합니다.
- 비즈니스 로직에서 `LocalDate.now()`/`LocalDateTime.now()`를 직접 호출하지 않고 `today`/`now`를 주입받습니다.
- 새 코드에서는 `!!`를 금지하고, 새 ID는 `@JvmInline value class`로 감쌉니다. 서버 응답은 Fail-Fast 대신 기본값/`LoadState.Failed`로 방어합니다.
- **보안 점검 규칙**: 인증·세션·권한·입력 검증·파일 업로드·외부 URL 처리·딥링크/알림 출처 격리를 변경할 때는 반드시 보안 점검을 거칩니다.
- **릴리스 위생**: `DemoAccounts`는 `debug` 소스셋에만 두고(`DemoAccountsTest` 강제), `allowBackup="false"`·광고 ID 제거·광범위 저장소 권한 금지·ProGuard 규칙을 유지합니다(`PlayReleaseComplianceTest` 강제).

## 건드리면 안 되는 것

- `main`·`integration`·`test` 브랜치 직접 push·강제 push·기록 재작성 금지(PR 병합만 허용).
- 비밀값·키스토어·`.env`·`keystore.properties`·`app/google-services.json` 커밋 금지.
- `feature-*` 모듈 간 새 Gradle 의존 추가 금지; 백엔드/웹/iOS/docs 타 저장소 수정 금지.
- `-Pdasi.debugSignRelease=true`로 서명한 릴리스 APK 외부 배포 금지.
- 담당 범위를 넘는 `yeji798` 창작자 모듈 변경은 사전 조율 없이 진행하지 않습니다.

## 알려진 문제 (기능·빌드·구조)

- **릴리스 미구현 번호 변경 화면 노출**: `SettingsScreen`에서 `PhoneChangeScreen`으로 이동할 수 있으나 `RemoteAccountRepository.requestPhoneCode()`/`changePhone()`이 항상 `PendingBackendException`을 던집니다.
- **창작자·제공자 1:1 채팅 이중 스택 및 창작자 채팅 결함**: `RemoteChatRoomRepository.resolve()`가 단건 API 대신 `api.conversations(size=100)`을 조회하고 비동기 `HashMap`을 쓰며, `feature-explore` 채팅방에 `before` 페이지네이션·`RESUMED` 가시성 `markRead`·전송 중 잠금이 없고 제안 시트 문구가 제공자 관점으로 오기돼 있습니다.
- **알림함 `CHAT_MESSAGE` 라우팅 불일치**: `Mappers.kt`의 `NotificationDto.toInboxItem()`이 `CHAT_MESSAGE`의 `targetId`에 `applicationId`를 넣어 채팅방 이동 시 어긋납니다.
- **이용 신청 연타·오버플로**: `ApplyViewModel.submit()`에 `SubmitPhase.Sending` 중복 전송 가드가 없고, `validateForm()`의 합계 계산이 `Int` 곱셈입니다.
- **캐시 삭제·알림 수신기**: `SettingsViewModel.clearCache()`가 Coil 3 캐시 API 대신 `cacheDir`을 직접 삭제하고(`AccountStateCleaner`와 불일치), `ChatActionReceiver.goAsync()`에 10초 ANR 방지 타임아웃 상한이 없습니다.
- **죽은 코드·중복 호출·CI 불일치**: `core-data/src/main`에 `Fake*Repositories`와 미사용 API 메서드가 남아 있고, 공간 상세/신청·찜·필터에 중복/N+1/미디바운스 호출이 있습니다. `.github/workflows/android-ci.yml`은 JDK 21을 설정하지만 `gradle/gradle-daemon-jvm.properties`는 JDK 25를 요구하며, `androidTest`가 없습니다.

## 작업 규칙

1. 구현, 개선, 수정 등 작업 진행은 로컬과 원격에 브랜치/워크트리(반드시 프로젝트 폴더 `.worktrees` 밑에 만들 것) 개설 후 진행.
2. 모든 코드는 '클린아키텍처'와 'SOLID' 원칙을 절대 준수할 것. (아키텍처는 일류적 구성이어야 함.)
3. 설계상 필요한(타당한) 경우를 제외하고 중복구현을 절대 금지함.
4. advisor 및 code-review를 적극 활용해 2번 원칙과 코드 품질을 유지할 것. 리뷰는 변경 전체를 한 번에 하고, 지적 사항을 모두 고친 뒤 고친 부분만 다시 확인할 것. (600줄이 넘어가는 파일은 미준수 의심해볼 것.)
5. 작업 범위를 축소하거나 미루지 말 것. 발견한 결함은 모두 근본 수정. 새 기능은 추가하지 말고 보고.
6. 규칙은 메모리가 아닌 구조(테스트·훅·검사)로 강제할 것.
7. 해당 브랜치를 각 단계별로 커밋(커밋은 항상 원격도 함께)/푸시. (원격 레포가 없는 경우 private 레포 생성)
8. 끝나면, 전체 CI를 통과시킨 뒤 PR로 묶어 메인으로 머지 후 배포·검증. (배포 설정이 되어 있지 않으면 무시) 테스트 합격 여부를 시간·속도나 재실행에 기대지 말 것.
9. 마무리로 해당 브랜치와 워크트리를 로컬·원격 모두 제거(로컬 브랜치 폴더 포함). graphify 지식그래프 갱신.
10. 작업은 의존관계를 파악해 워크플로우 및 다중 에이전트를 활용할 것. (의미없는 대기 시간 최소화)
11. 스킬을 적절하게 활용할 것. (필수: graphify[`graphify-out`은 `.gitignore`에 추가] / 선택: hallmark, Impeccable, unslop, cloudflare/security-audit-skill)
12. 깃허브 CI 사용 금지. (배포를 위한 Caddy 정도만 허용)
13. Paseo Advisor(/paseo-advisor, [Advisor])는 사용자가 별도로 지정하지 않으면 Advisor(Claude)를 우선 사용한다. Claude 사용 불가·한도 초과·서비스 오류일 때만 동일한 요청으로 Advisor Fallback(GPT)을 한 번 호출하고 전환 사실을 알린다. 거절·취소·권한 대기 시에는 전환하지 않는다.

## 이 프로젝트에 적용할 때

- **클린 아키텍처 계층(규칙 2)**: Presentation=`feature-*`(Compose+ViewModel), Domain+Data=`core-data`(도메인 모델·저장소 인터페이스와 `remote` 구현을 패키지로 분리; `docs/code-principles.md` 4장대로 기능별 domain/data 모듈 분리·전면 유스케이스 래핑은 지양), 조립·DI·푸시=`app`, 디자인 시스템=`core-ui`. `feature-provider`의 수동 팩토리·`src/main/kotlin` 이질성은 손볼 때 일관성을 검토합니다.
- **600줄 초과 파일(규칙 4, `docs/code-principles.md`는 500줄 상한)**:
  - `src/main`(4개): `feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt`(883), `feature-explore/src/main/java/com/dasisiheung/android/feature/explore/ApplicationStatusScreens.kt`(771), `feature-activity/src/main/java/com/dasisiheung/android/feature/activity/ActivityScreen.kt`(723), `feature-explore/src/main/java/com/dasisiheung/android/feature/explore/ExploreSearchScreen.kt`(705).
  - `src/test`(3개): `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt`(856), `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepositoryTest.kt`(826), `core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositoriesTest.kt`(681).
- **구조적 강제 현황(규칙 6)**:
  - 있음: `DirectClockUsageTest`, `PlayReleaseComplianceTest`, `DemoAccountsTest`, Android `lintDebug`.
  - 없음(추가 권장): detekt/ktlint(파일 길이·`!!`·포맷), 모듈/계층 의존 검증 테스트(`feature-*` 교차 의존·ViewModel의 Retrofit 직접 참조 차단), Git pre-commit/pre-push 훅(비밀값·테스트·린트), `DirectClockUsageTest` 미포괄 파일(`CreatorApp.kt`·`ChatNotifier.kt` 등) 확장, Compose UI `androidTest`.
- **로컬 전체 CI와 협업 병합(규칙 7·8·12)**:
  - 로컬 전체 검증: `./gradlew testDebugUnitTest lintDebug :app:assembleDebug :app:assembleRelease :app:bundleRelease --continue`(백엔드 계약 확인 시 `node --test tests/api/contract_verification.test.mjs` 별도).
  - 자동 배포 없음(APK 수동 배포). 여러 사람이 쓰는 저장소이므로 `main`·`integration`·`test` 직접 푸시나 무단 자동 머지 대신 PR 리뷰 후 병합합니다.
  - 기존 `.github/workflows/android-ci.yml`, `.github/workflows/cross-platform-qa.yml`이 남아 있으나 새 GitHub Actions 워크플로는 추가하지 않고 로컬 검증을 기준으로 합니다.
- **스킬 적용(규칙 11)**: Android Compose UI 앱이므로 화면 작업에 `hallmark`·`Impeccable`·`unslop` 적용 가능, 인증·업로드·보안 경계 검토 시 `cloudflare/security-audit-skill` 참고, 코드 변경 후 `graphify update .`로 지식그래프를 갱신합니다.
