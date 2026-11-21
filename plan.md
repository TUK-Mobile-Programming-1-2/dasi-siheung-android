# 다시시흥 Android 프론트엔드 고도화 계획

작업 브랜치는 `feat/frontend-enhancement`입니다. 2026-11-20 인수인계서 §5의 필수 항목을 적용합니다.

## 변경 파일 및 작업

- `RemoteCommonRepositories.kt`, `CommonViewModels.kt`, `RemoteAccounts.kt`에서 동기화된 프로필 갱신의 블록 본문 전환, 첨부 URI 저장 타입 명시, Retrofit JSON 인스턴스 재사용을 적용합니다.
- `HomeScreen.kt`, `ThemeModeRepository.kt`, `AccountStateCleaner.kt`, `ChatNotificationCenter.kt`, `ChatNotifier.kt`, `PushTokenRegistrar.kt`에서 어노테이션 위치를 명시하고 중복 숫자 변환을 제거합니다.
- `gradle.properties`에 빌드 캐시와 병렬 실행을 적용합니다. 디버그와 릴리스 검증 명령에서 구성 캐시 저장 및 재사용이 확인되면 기본 활성화합니다.
- `ServerBlockList.kt`에서 ID를 마지막 전체 조회 성공 시점부터 60초간 재사용합니다. 동시 조회와 쓰기를 직렬화하고, 차단·해제는 성공 즉시 반영합니다. `ExploreDataModule.kt`에서 기존 세션 식별자를 연결해 계정 전환 시 캐시를 비우고 이전 요청의 응답을 폐기합니다. `ServerBlockListTest.kt`로 만료, 동시 요청, 실패 복구와 계정 전환을 검증합니다.
- `DasiApp.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `AccountStateCleaner.kt`에 Coil 전역 설정과 계정 전환 시 캐시 초기화를 적용합니다. 메모리는 기기 메모리의 20%, 디스크는 50 MiB, crossfade는 150ms로 설정합니다. `AccountStateCleanerTest.kt`에서 활성 Coil 디렉터리가 파일 직접 삭제 대상에서 제외되는지 확인합니다.

## 검증

- `testDebugUnitTest lintDebug :app:assembleDebug`를 실행합니다.
- `:app:assembleRelease -Pdasi.debugSignRelease=true`를 실행합니다.
- 같은 태스크 묶음을 다시 실행해 구성 캐시 재사용을 확인합니다.
- `dasi_api36`에서 디버그 앱 시작과 제공자 프리뷰를 확인합니다.
- 변경과 검증 결과를 작업 브랜치의 리뷰용 PR로 제안합니다.

## 검증 결과

- 디버그 린트와 APK 빌드, 로컬 디버그 키로 서명한 릴리스 APK 빌드가 통과했습니다. 디버그·릴리스 검증에서 Gradle 구성 캐시 재사용을 확인했습니다.
- 단위 테스트 865건에서 862건 통과, 1건 건너뜀, 2건 실패를 확인했습니다. 새 회귀 테스트 6건과 릴리스 준수 검사 3건은 통과했습니다.
- 기존 `EncryptedFileSessionStoreTest.failedDeleteWhileDiscardingStillReadsAsNoSession`과 `OnboardingRepositoryTest.corruptFileReadsAsNoRoleThenSavedRoleArrives`는 이 Windows 환경에서 실패했습니다. 기준 커밋 `9a7dd1a`에서도 동일하게 재현했습니다.
- `dasi_api36`에 디버그 APK를 설치하고 로그인 화면과 제공자 프리뷰가 표시되는 것을 확인했습니다.
