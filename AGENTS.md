# Android 오케스트라 공통 규칙

Project skill inventory and constraints: `docs/orchestration/skills.md`. `.agents/skills/` and `.claude/skills/` share skills inside the current test Android worktree. User instructions, the boundaries below, and confirmed contracts take precedence over upstream examples and installation defaults. Write all skill instructions and metadata in English.

State consequential assumptions, make the smallest necessary changes, and verify completion with actual checks. Investigate facts before asking about important unresolved decisions. Planning/interview skills are opt-in and preserve the existing team and worktrees. Skill installation does not authorize new agents, branches, commits or pushes.

## Latest authorized development scope (2026-10-26)

The user explicitly started Lee Woojin development from the current Google Docs/Figma and authorized a separate admin-web orchestra in dasi-siheung-web. Android workers still write only their assigned Android worktree. Only assigned web workers may write/build/install/run admin-web inside dasi-siheung-web; they may not modify Android, backend, infra, docs, organization-parent/global settings, Figma, Notion or Google Docs. This narrow web exception supersedes the older all-web-read-only rule below for assigned web workers only. Propagate these boundaries to every delegate.

The current Google Docs (modified 2026-10-25) assigns Lee Woojin 01 auth/onboarding, 06 provider and 08 admin web; Kim Yeji owns 02 common screens/shared bottom navigation and 03–05 user features. The common worktree is assigned auth and minimal build foundations, not 02 common screens. Current Kotlin/Compose/M3/MVVM/Flow/Hilt/Retrofit/OkHttp/kotlinx.serialization/Coil/DataStore/minSdk26 decisions supersede the historical proposal-only wording below; specific compatible tool versions still require verification. Read docs/orchestration/development-2026-10-26/work-plan.md for exact single-writer assignments and source evidence. test remains personal; integration remains the joint acceptance branch. No automatic merge/push/deploy is authorized.

## 최우선 작업 경계

사용자의 명시적 지시: 우리 오케스트라는 Android에서만 작업한다. 다른 저장소는 절대 건드리지 않으며 참고용이다.

- 쓰기 허용 대상은 Android 저장소의 명시적으로 배정된 작업 공간뿐이다. 브랜치별 팀 배치 요청으로 아래 기존 Android worktree를 포함한다.
  - test 및 확인팀: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android`
  - common팀: `/Users/woojin/orca/workspaces/dasi-siheung-android/common` (실제 브랜치 `dldnwls07/common`)
  - provider팀: `/Users/woojin/orca/workspaces/dasi-siheung-android/provider` (실제 브랜치 `dldnwls07/provider`)
- 각 팀은 자신의 배정 worktree 안에서만 쓴다. 다른 팀 worktree는 읽기만 한다. 다른 저장소에 대한 금지는 그대로 유지한다.
- 형제 저장소 `dasi-siheung-backend`, `dasi-siheung-web`, `dasi-siheung-infra`, `dasi-siheung-docs`는 **읽기 전용 참고 저장소**다.
- 참고 저장소에서는 파일 읽기와 검색만 허용한다. 파일 생성·수정·삭제·이동, Git 상태 변경·fetch·checkout·commit·push, 빌드·테스트·설치·생성 스크립트·서비스 실행을 금지한다.
- 조직 상위 폴더와 전역 도구 설정도 수정하지 않는다. Android 내부 심볼릭 링크나 스크립트를 통해 외부 저장소를 변경하지 않는다.
- 셸 작업 디렉터리는 배정된 Android worktree 루트 또는 그 하위로 고정한다. 참고 자료는 절대 경로나 `../dasi-siheung-docs/...`를 읽기만 한다.
- API·디자인·인프라 변경이 필요하면 Android의 `docs/orchestration/requests.md`에 제안만 기록한다. 다른 저장소에 직접 반영하지 않는다.
- GPT, Claude, Antigravity 및 이들이 위임하는 모든 작업자에 동일하게 적용한다. 모든 위임 프롬프트에 이 경계를 그대로 포함한다.
- 이 규칙은 에이전트 지침이며 OS 수준의 쓰기 차단이 아니다. 허용 범위를 넓히려면 사용자의 새로운 명시적 지시가 필요하다.

## 역할과 파일 소유권

| 에이전트 | 역할 | 편집 범위 |
| --- | --- | --- |
| GPT / Codex | 총괄, 요구사항 분해, 상태·이벤트 계약, 리뷰, 빌드·테스트, 통합 | Android 공통 기반·설정·검증 및 명시적으로 배정된 파일 |
| Claude | Compose 화면·컴포넌트·ViewModel·내비게이션 구현 | GPT가 배정한 Android common/provider 파일 |
| Antigravity | 디자인·UX 검토, 스크린샷 비교, 접근성·상태 누락 점검 | 기본 읽기 전용; Android 내부 검수 보고서만 작성 |

- 같은 파일은 한 번에 한 작업자만 수정한다. 작업 시작 전에 대상 파일과 소유자를 기록한다.
- GPT가 Claude의 변경을 리뷰하며, Antigravity는 화면 증거를 별도로 검토한다.
- 작업 범위는 common/provider다. user 화면은 다른 개발자 담당이므로 별도 지시 없이 수정하지 않는다.
- main/test 직접 push, 자동 merge, 임의 브랜치 삭제를 하지 않는다. Android 브랜치는 main/integration/test/common/user/provider 기준이며 develop을 만들지 않는다.

## 기준 자료와 구현 조건

먼저 Android `README.md`, `docs/developer-brief.md`와 참고 저장소의 `docs/product-scope.md`, `docs/pending-decisions.md`, `docs/branching.md`를 읽는다.
디자인·토큰·QA는 `../dasi-siheung-docs/`에서 참고만 한다. 과거 reference의 기능 전체를 구현 범위로 해석하지 않는다.
Kotlin/Compose는 제안 단계다. SDK·JDK·AGP·라이브러리 버전과 미정 제품 정책을 확정된 사실처럼 설정하지 않는다.
API가 없으면 모의 데이터 사용을 표시하고 실제 서버 연동 통과로 보고하지 않는다.

## 협업 절차

1. GPT가 요구사항, 대상 파일, 금지 범위, 완료 조건을 Android 내부 작업 기록에 남긴다.
2. Claude가 배정된 파일을 구현한다. Antigravity는 참고 자료로 검수 기준을 작성한다.
3. GPT가 실제 프로젝트에 존재하는 빌드·린트·단위 검사 명령을 확인해 수행한다.
4. 실행 가능한 앱이 있으면 에뮬레이터/기기의 스크린샷과 동작으로 Antigravity가 검수한다. 실행 증거가 없으면 미검증으로 표기한다.
5. Claude가 지적 사항을 수정하고 GPT가 최종 검증·통합한다.

완료 보고에는 변경 파일, 수행한 검사와 결과, 미실행 검사, 남은 결정 사항을 포함한다.
현재 앱 코드와 Gradle Wrapper가 없으므로 빌드·실행 완료를 주장하지 않는다.

## 실제 팀 구성

`docs/orchestration/teams.json`이 현재 팀 배치 명부다.
- common팀: GPT 설계·리뷰, Claude 공통 화면 구현, Antigravity UI 검수.
- provider팀: GPT 상태·계약 리뷰, Claude 제공자 화면 구현, Antigravity UI 검수.
- test 개인 개발·총괄팀: GPT 개인 작업 총괄, Claude 배정 오류 수정, Antigravity 검수. 두 개발자의 공용 통합은 integration에서 수행한다.
- Figma 확인팀: Antigravity 디자인 확인, GPT 디자인↔Android 코드 대응 검토.
- 문서 확인팀: GPT 요구사항 추적, Claude 문서 상충·누락 확인.
- Notion 확인팀: GPT 기획·결정 확인, Antigravity 화면 요구사항 대조.
확인팀은 자료 원본을 읽기만 하며 결과는 배정된 Android 내부 보고서에만 쓴다. Figma·Notion에 쓰기·댓글·상태 변경을 하지 않는다.
Figma 도구를 사용한다면 해당 Figma 스킬의 필수 사전 절차를 따른다. 연결/권한/링크가 없으면 확인 완료로 보고하지 않는다.
현재 지시는 팀 구성과 배치다. 구체적인 개발 작업 배정 전 앱 구현·브랜치 변경·추가 에이전트 생성은 하지 않는다.

## 프론트 구현·API 연결 전 필독

공통 구현 지침: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/docs/integration/android-frontend-implementation-guide.md`. 이 파일을 읽고 확정 엔드포인트와 제안 API를 구분한다. 현재 실제 업무 명세는 `GET /api/v1/system/ping` 하나이며 인증·공간·신청 API 경로를 임의 생성하지 않는다. Notion 원본은 읽기 전용이다: https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec . 지침서 수정은 총괄이 소유하며 배정 없이 다른 팀 worktree를 편집하지 않는다.

<!-- shared-android-skills:start -->
## Shared development skills

Read `docs/orchestration/shared-skills.md` before selecting project skills.
Thirteen English skills are available in `.claude/skills/` and `.agents/skills/`.
Preserve current worktree/file ownership and opt-in planning/interview policies.
PentAGI is maintained only in the test deployment; do not duplicate it or secrets.
<!-- shared-android-skills:end -->

## Current read-only backend reference

Read `docs/integration/backend-reference.md` in the test Android worktree. The pinned snapshot under `.references/backend/` is reference-only: read/search only, no modification, Git operations, builds, tests, installation, generators or service execution. Other teams read it by absolute path; do not copy it or treat it as an implementation worktree.

## Exception recovery and acting roles

Read the canonical test-worktree `docs/orchestration/fallback-policy.md` and its JSON companion before any exception-driven handoff. Use existing eligible sessions, preserve assigned worktree/file boundaries, prove the previous writer stopped, and record acknowledgement before writes. Codex and Claude may temporarily cover each other's assigned roles under that policy; Antigravity retains report-only authority. Independent acceptance still requires a reviewer who did not author the change. This does not authorize new sessions, credential changes or model substitutions.

## Branch and Orca worktree rules

Read the canonical test-worktree `docs/orchestration/branch-policy.md` and its JSON mapping before branch-related work. The main Orca worktree is release-reference only; its creation does not grant development or release authority. Keep test/common/provider writers in their assigned existing worktrees. Figma/document/Notion confirmation teams stay in test. No direct main/test push, automatic merge, branch deletion or develop branch creation.

## Personal test and shared integration

The user's latest clarification supersedes earlier shared-test wording: test belongs to Lee Woojin. Both developers propose reviewed work to integration; jointly verified integration is then proposed to main. Read docs/orchestration/shared-integration-policy.md in the canonical test worktree. Current sessions stay in their assigned worktrees; integration has no standing agents and its setup does not authorize app changes or automatic merges.
