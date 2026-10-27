# 다시시흥 Android — common

인증·온보딩과 Android 공통 기반을 개발하는 브랜치입니다. 이 checkout에는 `app`, `core-ui`, `core-data`, `feature-auth`가 포함됩니다. 제공자 전용 기능은 provider 브랜치에서 개발합니다.

## 모듈 구조

화살표는 Gradle에 선언된 **직접 프로젝트 의존성**을 나타냅니다.

```mermaid
flowchart TB
  subgraph entry[앱 진입점]
    app[":app"]
  end
  subgraph feature[인증 기능]
    auth[":feature-auth"]
  end
  subgraph foundation[공통 기반]
    ui[":core-ui"]
    data[":core-data"]
  end
  app -->|implementation| auth
  app -->|implementation| ui
  app -->|implementation| data
  auth -->|implementation| ui
  auth -->|implementation| data
  classDef entryNode fill:#e4efff,stroke:#5378a9,color:#172b45
  classDef featureNode fill:#e8f3ee,stroke:#5d8c76,color:#183b2e
  classDef coreNode fill:#f4effb,stroke:#8a75a4,color:#352746
  class app entryNode
  class auth featureNode
  class ui,data coreNode
```

| 모듈 | 역할과 주요 코드 |
| --- | --- |
| [`app`](app/) | 앱 진입과 인증 내비게이션: `DasiApp`, `MainActivity`, `AuthNavHost`; debug 서버·지도 확인 화면 |
| [`feature-auth`](feature-auth/) | 역할 선택·로그인·가입·비밀번호 찾기: `RoleViewModel`, `PhoneLoginViewModel`, `IdLoginViewModel`, `SignupViewModel`, `PasswordRecoveryViewModel` |
| [`core-ui`](core-ui/) | Compose 테마·공용 UI: `DasiTheme`, `DsPrimaryButton`, `DsTextField` |
| [`core-data`](core-data/) | 역할 저장·인증 인터페이스와 Fake·ping 통신: `OnboardingRepository`, `AuthRepository`, `FakeAuthRepository`, `SystemApi`, `SystemRepository` |

인증은 모의 구현이며 실제 로그인이나 회원가입 연동을 뜻하지 않습니다. 확인된 업무 API 명세는 `GET /api/v1/system/ping` 하나입니다. 현재 서버 가용성과 실기기 연동은 별도 확인이 필요합니다. debug 기본 주소는 에뮬레이터에서 호스트를 가리키는 `http://10.0.2.2:8080/`이고, release의 기본 주소는 유효한 서버가 아닌 `https://api.invalid/` 자리표시자입니다.

## 빌드와 검증

Gradle Wrapper가 포함되어 있습니다. 현재 설정은 Gradle 9.8.0, compile SDK 37, min SDK 26입니다. 호환 JDK와 Android SDK, 필요한 의존성이 준비된 환경에서 다음 명령을 사용할 수 있습니다.

```sh
./gradlew test lint assembleDebug
```

이 README 작업에서는 앱 빌드·테스트·기기 실행을 수행하지 않았습니다. 의존성 다운로드나 SDK 설치 상태에 따라 빌드 가능 여부가 달라집니다. release API 주소는 확인 후 `-PdasiApiBaseUrl=https://…/`로 전달하며, 지도 키가 비어 있으면 지도는 초기화되지 않습니다.

## 담당과 브랜치 흐름

이우진은 인증·온보딩과 제공자 전용 화면을, 김예지는 02 공통 화면·공유 하단 내비게이션과 창작자 전용 화면을 담당합니다. `COM-404`는 이우진 담당입니다. common checkout은 인증과 빌드 기반을 담으며 제공자 모듈은 포함하지 않습니다.

```mermaid
flowchart LR
  subgraph team[팀 작업]
    common["common"]
    provider["provider"]
  end
  subgraph review[개인 통합과 검증]
    test["test"]
  end
  subgraph shared[공동 검증과 릴리스]
    integration["integration"]
    main["main"]
  end
  common -->|PR| test
  provider -->|PR| test
  test -->|PR| integration
  integration -->|PR| main
  classDef teamNode fill:#e4efff,stroke:#5378a9,color:#172b45
  classDef reviewNode fill:#e8f3ee,stroke:#5d8c76,color:#183b2e
  classDef releaseNode fill:#f4effb,stroke:#8a75a4,color:#352746
  class common,provider teamNode
  class test reviewNode
  class integration,main releaseNode
```

이 작업 공간의 로컬 브랜치 `dldnwls07/common`은 `origin/common`을 추적합니다. common/provider PR을 test에 반영할 때 README 차이는 의도된 브랜치별 설명이므로 test의 README를 유지합니다. 코드와 빌드 설정 충돌은 양쪽 동작을 검토해 해결하고 test의 provider 연결을 보존합니다. test·integration·main에 직접 push하지 않습니다.

## 참고

- [개발 인계](docs/developer-brief.md)
- [제품 범위](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md) · [미정 항목](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/pending-decisions.md) · [브랜치 운영](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/branching.md)
