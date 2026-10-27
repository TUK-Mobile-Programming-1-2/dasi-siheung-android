# 다시시흥 Android — test 브랜치

test는 이우진 개인 개발·통합 브랜치입니다. common·provider에서 리뷰를 거친 변경을 PR로 받아 앱 전체를 모아 빌드·검증하고, 검증된 결과를 integration으로 제안합니다.

## 브랜치 흐름

```mermaid
flowchart LR
    C["common<br/>인증·공통 기반"] -->|PR · 리뷰| T["test<br/>이우진 통합·검증"]
    P["provider<br/>제공자 기능"] -->|PR · 리뷰| T
    T -->|PR · 공동 검증| I["integration<br/>두 개발자의 공용 통합"]
    U["user<br/>김예지 이용자 기능"] -->|PR · 리뷰| I
    I -->|릴리스 검토| M["main<br/>릴리스 기준"]
    classDef team fill:#172554,stroke:#60a5fa,color:#eff6ff,stroke-width:1.5px
    classDef test fill:#431407,stroke:#fb923c,color:#fff7ed,stroke-width:2px
    classDef shared fill:#052e16,stroke:#4ade80,color:#f0fdf4,stroke-width:1.5px
    classDef release fill:#2e1065,stroke:#c084fc,color:#faf5ff,stroke-width:1.5px
    class C,P,U team
    class T test
    class I shared
    class M release
```

- test에서 버그를 찾으면 해당 팀 브랜치(common: app·core·feature-auth / provider: feature-provider)에서 고친 뒤 다시 PR로 올립니다.
- test·integration·main에는 직접 push하지 않습니다(정책: `docs/orchestration/branch-policy.md`).
- 팀 worktree의 로컬 브랜치는 `dldnwls07/common`·`dldnwls07/provider`이며 원격 `common`·`provider`를 추적합니다.
- 팀별 README는 해당 브랜치의 구조를 설명합니다. 팀 PR을 test에 통합할 때 `README.md`가 충돌하면 test 문서를 유지합니다.
- 코드·빌드 설정 충돌은 양쪽 변경 의도를 검토해 해결합니다. `settings.gradle.kts`, `app/build.gradle.kts`, debug Manifest의 test 전용 provider 연결을 보존하며, 한쪽 파일 전체를 무조건 덮어쓰지 않습니다.

## 시스템 구성

실선은 현재 코드의 호출·저장 관계, 점선은 모의 동작입니다. Android는 Spring Boot API를 통해 서버와 통신하며 DB에 직접 연결하지 않습니다. 아래 서버 노드는 확정된 ping 계약을 나타내며 운영 배포 상태를 뜻하지 않습니다.

```mermaid
flowchart LR
    subgraph APP["Android · Kotlin / Jetpack Compose"]
        direction TB
        AUTH["인증·온보딩<br/>feature-auth"]
        HOST["제공자 미리보기 · debug<br/>feature-provider"]
        DATA["데이터 접근<br/>core-data · Retrofit / DataStore"]
    end
    API["Spring Boot API<br/>GET /api/v1/system/ping"]
    LOCAL[("기기 내부<br/>역할 · DataStore")]
    MOCK["모의 데이터<br/>인증 · 제공자"]
    MAP["Kakao Map SDK<br/>debug · MapCheckActivity"]
    AUTH --> DATA
    DATA -->|유일한 확정 API| API
    DATA -->|역할 저장| LOCAL
    DATA -.->|실제 인증 연동 전| MOCK
    HOST -.->|FakeProviderRepository| MOCK
    APP -->|지도 SDK 확인| MAP
    classDef feature fill:#172554,stroke:#60a5fa,color:#eff6ff,stroke-width:1.5px
    classDef data fill:#083344,stroke:#22d3ee,color:#ecfeff,stroke-width:1.5px
    classDef external fill:#052e16,stroke:#4ade80,color:#f0fdf4,stroke-width:1.5px
    classDef mock fill:#292524,stroke:#a8a29e,color:#fafaf9,stroke-dasharray:5 5
    class AUTH,HOST feature
    class DATA,LOCAL data
    class API,MAP external
    class MOCK mock
```

## 모듈 구조

화살표는 Gradle에 선언된 직접 모듈 의존성입니다. `feature-provider`는 현재 `debugImplementation`으로만 연결돼 release 앱에는 포함되지 않습니다.

```mermaid
flowchart TB
    subgraph ENTRY["앱 조립 · 내비게이션"]
        A["app<br/>MainActivity · 내비게이션"]
    end
    subgraph FEATURES["기능 모듈"]
        F["feature-auth<br/>로그인 · 가입 · 계정 복구"]
        P["feature-provider<br/>공간 · 신청 · 등록"]
    end
    subgraph CORE["공통 기반"]
        U["core-ui<br/>테마 · 공통 컴포넌트"]
        D["core-data<br/>ping · 역할 저장 · 인증 계약"]
    end
    A --> F
    A -.->|debugImplementation| P
    A --> U
    A --> D
    F --> U
    F --> D
    P --> U
    classDef entry fill:#431407,stroke:#fb923c,color:#fff7ed,stroke-width:2px
    classDef feature fill:#172554,stroke:#60a5fa,color:#eff6ff,stroke-width:1.5px
    classDef core fill:#083344,stroke:#22d3ee,color:#ecfeff,stroke-width:1.5px
    class A entry
    class F,P feature
    class U,D core
```

Graphify의 코드 관계 그래프와 각 모듈의 `build.gradle.kts`를 함께 대조했습니다.

| 모듈 | 내용 | 주요 심볼 |
| --- | --- | --- |
| `app` | `MainActivity` 인증 내비게이션, debug 전용 `ServerCheckActivity`·`MapCheckActivity`·`ProviderPreviewActivity` | `AuthNavHost` |
| `core-ui` | 디자인 토큰·테마·공통 컴포넌트 | `DasiTheme`, `DsTextField`, `DsPrimaryButton` |
| `core-data` | ping API(유일한 실제 API), 역할 저장(DataStore), 인증 저장소(가짜), 입력 검증 | `SystemRepository`, `OnboardingRepository`, `FakeAuthRepository`, `AuthValidation` |
| `feature-auth` | 역할 선택, 휴대폰·아이디 로그인, 회원가입 4단계, 비밀번호 찾기(모의) | `SignupViewModel`, `PhoneLoginViewModel`, `PasswordRecoveryViewModel`, `OtpCountdown`, `OtpBootSession` |
| `feature-provider` | 제공자 홈, 받은 신청·검토(승인 시 겹침 자동 취소), 공간 등록 5단계 | `ProviderViewModel`, `ProviderRoute`, `FakeProviderRepository` |

코드 관계 탐색: `tools/graphify/run build`로 갱신한 뒤 `query "질문"`, `explain <Symbol>`, `affected <Symbol>`을 실행합니다. 결과는 Git에서 제외된 `graphify-out/`에 생성됩니다.

## 빌드·검증

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' \
  ./gradlew --offline test lint assembleDebug assembleRelease
```

- 지도 키는 루트 `.env`의 `KAKAO_NATIVE_APP_KEY`(템플릿 `.env.example`), 비어 있으면 지도 미초기화.
- debug는 `10.0.2.2:8080`만 평문 허용, release API 주소는 `-PdasiApiBaseUrl=https://…/` (HTTPS 필수).

## 현재 상태 (2026-10-27)

- 확정 업무 API는 `GET /api/v1/system/ping` 하나입니다. 인증·제공자 화면은 가짜 데이터로 동작하며 실제 서버 로그인·공간 저장은 연결되지 않았습니다. 역할은 DataStore에 로컬 저장되며 모의 동작과 구분합니다.
- 계정 규칙: 아이디 12자까지, 비밀번호 8~20자 영문·숫자·특수문자 조합(프런트엔드 정의서 「계정·정책 규칙」).
- 감사·리뷰 기록: `docs/orchestration/development-2026-10-27/`.

## 참고

- [Android 프론트 구현·엔드포인트 연결 지침](docs/integration/android-frontend-implementation-guide.md) · [백엔드 참조 스냅샷](docs/integration/backend-reference.md) · [개발 인계](docs/developer-brief.md)
- [제품 범위](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md) · [미정 항목](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/pending-decisions.md) · [브랜치 운영](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/branching.md)
- 관련 저장소: [backend](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend) · [web](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-web) · [infra](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-infra) · [docs](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs)
