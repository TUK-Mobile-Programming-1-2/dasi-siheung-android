# 다시시흥 Android · provider

제공자의 **내 공간 → 받은 신청 검토 → 공간 등록** 흐름을 담당하는 Android 라이브러리입니다. 이우진 담당 영역이며, 현재 로컬 브랜치 `dldnwls07/provider`는 `origin/provider`를 추적합니다.

> 이 체크아웃에는 `feature-provider`만 있습니다. 실행 앱·루트 Gradle 설정·Wrapper·버전 카탈로그와 `core-ui`는 test에서 조립해야 합니다. 제공자 데이터와 등록·승인·거절은 모두 **모의 동작**입니다.

## 구조

실선은 라이브러리 내부 관계, **점선은 이 체크아웃에 없는 의존성을 test에서 해결하는 관계**입니다. 소스와 Gradle 선언을 기준으로 그렸으며, 별도 도메인·서버 모듈을 뜻하지 않습니다.

```mermaid
flowchart TB
  subgraph LOCAL["provider 체크아웃 · feature-provider"]
    direction TB
    subgraph UI["화면 계층 · Compose"]
      ROUTE["ProviderRoute<br/>화면 분기 · 이벤트"]
    end
    subgraph STATE["상태·이벤트 계층"]
      VM["ProviderViewModel"]
      MODEL["ProviderUiState<br/>화면 스택 · SpaceDraft"]
    end
    subgraph DATA["데이터 계층 · 모의 구현"]
      REPO["ProviderRepository"]
      FAKE["FakeProviderRepository<br/>메모리 데이터"]
    end
    ROUTE -->|"사용자 이벤트"| VM
    VM -->|"StateFlow 갱신"| MODEL
    MODEL -->|"수명주기에 맞춰 구독"| ROUTE
    VM -->|"조회 · 승인 · 거절 · 제출"| REPO
    REPO -->|"기본 구현"| FAKE
  end
  subgraph TEST["test에서 조립 · 현재 체크아웃에는 없음"]
    HOST["app / debug<br/>ProviderPreviewActivity"]
    CORE["core-ui<br/>DasiTheme · 공통 UI"]
  end
  HOST -.->|"debug 진입"| ROUTE
  ROUTE -.->|"implementation · UI 사용"| CORE
  HOST -.->|"테마 적용"| CORE
  classDef view fill:#EAF2FC,stroke:#7395BE,color:#203B5B
  classDef state fill:#E9F4EE,stroke:#7BA78C,color:#234D35
  classDef data fill:#FFF2E3,stroke:#C69D68,color:#674721
  classDef external fill:#F2F3F6,stroke:#969DAA,color:#424B5A,stroke-dasharray:4 3
  class ROUTE view
  class VM,MODEL state
  class REPO,FAKE data
  class HOST,CORE external
```

| 모듈·파일 | 주요 클래스·함수 | 책임 |
| --- | --- | --- |
| [feature-provider](feature-provider/build.gradle.kts) | Android library, Compose | `:core-ui` 직접 의존, 루트의 `libs` 카탈로그 사용 |
| [ProviderScreens.kt](feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt) | `ProviderRoute`, `ProviderTab` | 화면 분기, 상태 구독, 뒤로 가기·알림 및 호스트 콜백 |
| [ProviderViewModel.kt](feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt) | `ProviderViewModel`, `ProviderUiState`, `ProviderScreen` | 화면 스택, 확인 단계, 중복 처리 방지, 등록 검증·복원 |
| [ProviderData.kt](feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt) | `Space`, `SpaceRequest`, `SpaceDraft`, `ProviderRepository`, `FakeProviderRepository` | 화면 모델, 날짜 겹침 판단, 메모리 저장소 |
| [단위 테스트](feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider) | `ProviderViewModelTest`, `NumberUnitTransformationTest` | 승인 충돌·중복 탭·실패/취소·폼 복원·숫자 표시 검증 코드 |

`core-ui`와 실행 호스트는 test에서 공급합니다. `core-data`는 test 앱의 공통 데이터 계층이며 **이 라이브러리의 직접 의존성이 아닙니다**. test 앱은 provider를 `debugImplementation`으로 연결하므로 현재 release 앱에는 포함되지 않습니다.

## 화면과 상태

| 화면 | 현재 구현 | 한계 |
| --- | --- | --- |
| HST-00 · 내 공간 | 공간 카드, 공개·검수·보완 표시, 신청·등록 진입 | 공간 수정·보완 재제출 미지원 |
| HST-03 · 받은 신청 | 검토 전·예약 확정·자동 취소 탭 | 임시 레이아웃, Figma 디자인 검수 미확인 |
| HST-04 · 신청 검토 | 일정 겹침 표시, 승인·거절 확인, 채팅 콜백 | 실제 신청 처리·채팅 연결 없음 |
| HST-01 / REG-02..05 · 등록 | 기본 정보 → 비품 → 일정·요금 → 자료 → 제출의 5단계 | 기간은 자유 입력, 첨부·제출은 로컬 모의 처리 |

- 승인 모의 규칙은 같은 공간의 확정 예약과 겹치면 차단하고, 승인 성공 시 겹치는 대기 신청만 자동 취소합니다. 거절 모의 처리는 해당 신청을 목록에서 제거합니다. 서버 계약·권한·동시성 보장의 증거는 아닙니다.
- 등록 초안과 진행 단계는 `SavedStateHandle`로 같은 작업의 재생성에 대응합니다. 앱 종료 이후의 영구 임시저장이나 서버 저장은 지원하지 않습니다.
- `ProviderRoute(onExit, onTabSelected, onOpenChat)`가 호스트와 연결되는 경계입니다. 하단 바를 직접 그리지 않으며, 제공자 채팅 화면·창작자 화면은 이 구현에 포함되지 않습니다.
- 관리자 공간 검수와 제공자의 신청 승인은 별개 상태입니다. 확정 업무 API는 `GET /api/v1/system/ping` 하나이며, provider의 Remote API·업로드 연결은 아직 없습니다.

## 빌드와 검증

이 checkout에는 `settings.gradle.kts`, `gradlew`, 실행용 `app`이 없어 **단독 빌드·실행할 수 없습니다**. 리뷰된 변경을 test에 조립한 뒤, test 담당자가 루트에서 아래 명령으로 확인합니다. 이 README 작업에서는 명령을 실행하지 않았습니다.

```sh
# test 체크아웃 루트에서만 실행하는 검증 예시
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' \
  ./gradlew --offline :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug
```

`--offline`은 test 환경에 필요한 의존성이 이미 캐시되어 있어야 합니다. 화면 확인은 test의 debug 전용 `com.dasisiheung.android.ProviderPreviewActivity`에서 `DasiTheme` 안에 `ProviderRoute`를 띄워 수행합니다. 모의 화면 확인은 실제 로그인·예약·등록 연동 통과를 뜻하지 않습니다.

[2026-10-26 개발 기록](docs/orchestration/provider/development-report-2026-10-26.md)의 임시 검증 환경·검사 결과는 당시 이력입니다. 현재 checkout의 빌드 성공이나 최신 UI 검수 증거로 해석하지 않습니다. 이번 변경은 README만 대상으로 경로·클래스·의존 관계와 문서 공백 검사를 수행합니다.

## 브랜치 흐름

```mermaid
flowchart LR
  subgraph TEAM["이우진 · 담당 브랜치"]
    COMMON["dldnwls07/common<br/>인증 · 공통 기반"]
    PROVIDER["dldnwls07/provider<br/>제공자 화면 · 상태"]
  end
  PR["리뷰 PR"]
  subgraph PERSONAL["이우진 · 개인 조립·검증"]
    TEST["test"]
  end
  subgraph SHARED["두 개발자 · 공동 검증"]
    INTEGRATION["integration"]
  end
  MAIN["main<br/>검증된 릴리스 기준"]
  COMMON -->|"변경 제안"| PR
  PROVIDER -->|"변경 제안"| PR
  PR -->|"검토 후 반영"| TEST
  TEST -->|"PR · 통합 결과 제안"| INTEGRATION
  INTEGRATION -->|"PR · 공동 검증 및 명시적 승인"| MAIN
  classDef team fill:#EAF2FC,stroke:#7395BE,color:#203B5B
  classDef review fill:#FFF2E3,stroke:#C69D68,color:#674721
  classDef verified fill:#E9F4EE,stroke:#7BA78C,color:#234D35
  class COMMON,PROVIDER team
  class PR review
  class TEST,INTEGRATION,MAIN verified
```

provider 변경은 담당 브랜치에서 리뷰 후 test로 제안합니다. test·integration·main 직접 push, 자동 merge·릴리스는 하지 않습니다. 이 그림은 이우진의 변경 경로이며, 김예지의 창작자 변경은 별도 리뷰를 거쳐 integration에 제안합니다.

README는 브랜치별 목적이 다릅니다. provider PR을 test에 반영할 때 **test의 README를 유지**합니다. 코드·빌드 설정 충돌은 파일 전체의 한쪽을 일괄 채택하지 말고 동작을 대조해 해결하며, test의 provider 모듈 연결과 debug 진입 구성을 보존합니다.

## 기준 자료

- [test README](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/blob/test/README.md) · [브랜치 정책](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/blob/test/docs/orchestration/branch-policy.md)
- [Android 구현·API 연결 지침](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/blob/test/docs/integration/android-frontend-implementation-guide.md) · [현재 화면 소유권](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-android/blob/test/docs/orchestration/frontend-ownership.md)

쓰기·개발 명령은 배정된 provider worktree와 파일에 한정합니다. 다른 팀·backend/web/infra/docs·외부 기획 원본은 읽기 전용이며, user 영역은 별도 담당입니다.
