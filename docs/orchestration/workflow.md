# Android 단일화 워크플로 가이드 (Branch & Worktree Workflow)

본 문서는 일치화된 브랜치 구조와 워크트리 운영 표준 절차를 정의합니다.

---

## 1. 정돈된 브랜치 및 워크트리 구조

모든 브랜치명은 불필요한 접두사를 제거하고 원격 저장소와 **1:1로 일치**합니다.

| 브랜치명 | 로컬 워크트리 경로 | 담당 영역 | 주 작업 모델 |
| :--- | :--- | :--- | :--- |
| **`common`** | `~/orca/workspaces/dasi-siheung-android/common` | 인증/온보딩과 배정된 최소 공통 기반 | Claude (구현), Codex (리뷰) |
| **`provider`** | `~/orca/workspaces/dasi-siheung-android/provider` | 공간 제공자(호스트) 등록 및 관리 | Claude (구현), Codex (리뷰) |
| **`test`** | `~/orca/projects/Dasi Siheung Org/dasi-siheung-android` | 이우진 QA: 기능 테스트·리포트 (앱 코드 수정 없음) | Codex (총괄), Gemini Flash (Git/PR) |
| **`integration`** | `~/orca/workspaces/dasi-siheung-android/integration` | 전체 팀원(김예지 user + 이우진 test) 공동 통합 | Gemini Argon (보안검수), Codex (통합 검증) |
| **`main`** | `~/orca/workspaces/dasi-siheung-android/main` | 프로덕션 릴리즈 기준선 (읽기 전용) | 최종 배포용 |

---

## 2. 기능 개발부터 배포까지의 4단계 라이프사이클

```mermaid
sequenceDiagram
    autonumber
    actor Dev as 개발자 / 에이전트
    participant Feature as common / provider
    participant Test as test (QA)
    participant CI as GitHub Actions CI
    participant Integ as integration (공동 통합)

    Note over Feature: 1. 기능 구현 & 분석
    Dev->>Feature: [Claude] 코드 및 단위 테스트 작성
    Feature->>Feature: [Codex] 코드 분석 & 아키텍처 리뷰
    Feature->>Feature: [Gemini Flash] 커밋 & 푸시 (origin/common or provider)

    Note over Test: 2. PR 머지 후 QA
    Feature->>CI: test 대상 PR 생성 (common/provider -> test)
    CI-->>Feature: CI 통과 확인 (Unit Test + Lint + APK Build)
    Feature->>Test: 독립 리뷰와 별도 명시 승인 후 PR 머지
    Test->>Test: 머지된 버전 재테스트 & 리포트 작성

    Note over Integ: 3. 팀 공동 통합 (필요 시)
    Dev->>Integ: PR 생성 (test -> integration)
    Integ->>Integ: [Gemini Argon] 보안 & 데이터 무결성 감사
    Integ->>Integ: 공동 검증과 별도 명시 승인 후 병합

    Note over Integ: 4. 최종 배포 (main)
    Integ->>Dev: main 승인 및 릴리즈 PR
```

---

## 3. 작업 시 체크리스트

### 커밋 및 푸시 전 (Tier 1 ~ 2)
1. 해당 워크트리 디렉터리 확인 (`pwd` 확인)
2. 로컬 단위 테스트 통과 확인:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. `Gemini 3.8 Flash`로 명확한 커밋 메시지 작성:
   ```bash
   git commit -m "feat(<scope>): <description>"
   git push origin <branch>  # 추가 refspec 없이 브랜치명 직접 푸시
   ```

### test 반영 시 (Tier 3)
1. `common` 또는 `provider`에서 검증·푸시 후 `test` 대상 PR 생성 (`test` 직접 푸시·병합 금지)
2. 작성자가 아닌 리뷰어의 독립 리뷰와 CI 통과 확인
3. 별도 명시 승인이 있을 때만 PR 머지
4. `test` 워크트리에서 머지된 버전을 재테스트하고 리포트 작성. 버그는 `test`에서 고치지 않고 담당 팀에 배정
5. 리포트·정책 문서는 문서 전용 PR로 `test`에 반영

### integration 브랜치 통합 시 (Tier 4)
1. 사용자의 명시적 지시 확인 (개인 작업 시 "test까지만" 원칙 준수)
2. `Gemini 4 Argon`을 통한 보안 점검 (토큰/키/스토리지) 통과 여부 확인
3. PR 생성 및 CI 녹색 체크 확인 후, 별도 명시 승인이 있을 때만 병합
