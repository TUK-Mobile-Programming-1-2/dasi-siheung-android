<!-- qa-only-branch-policy:start -->
## Latest branch rule (2026-11-04)

This user-directed rule supersedes older test implementation permissions and old prefixed branch names below. Read docs/orchestration/branch-policy.md before work.
- test: functional test execution and evidence-based reports only; no application fixes, feature implementation, build/dependency changes or new executable test infrastructure.
- common/provider: implement assigned work and repair test findings in the assigned team worktree, validate, commit and push that branch, then open an independently reviewed PR targeting test. Merge only through an authorized PR operation; retest in test afterward.
- common owns assigned auth/shared foundations; provider owns provider pages. Kim Yeji retains user feature ownership. Reviewed personal results go to integration; jointly verified integration goes to main.
- No direct main/test/integration push or automatic merge. No new session, branch switch or publication is authorized by this policy update itself.
- Preserve existing WIP. Each worker writes only its assigned Android worktree; all external reference repositories and design/planning sources remain read-only. Propagate these boundaries to delegates.
- Explicitly requested policy/report maintenance in test is a narrow administrative exception. Current model routing remains effective. Claude may be paused temporarily when its usage quota is exhausted; that does not change its role.
<!-- qa-only-branch-policy:end -->

> Current precedence (2026-11-03): model-routing.json and session-policy.md supersede older role/model assignments and automatic cross-family implementation fallbacks. Historical task records remain evidence only.

# 다시시흥 Android 전용 오케스트라

## 실제 팀 배치

| 팀 | 실제 브랜치 | 팀원 |
| --- | --- | --- |
| common 개발팀 | common | GPT 설계·리뷰 / Claude 구현 / Antigravity UI 검수 |
| provider 개발팀 | provider | GPT 계약·리뷰 / Claude 구현 / Antigravity UI 검수 |
| test QA·총괄팀 | test | 이우진 기능 테스트·리포트 / 총괄 (앱 코드 수정 없음) |
| Figma 확인팀 | test | Antigravity 디자인 확인 / GPT 디자인↔Android 코드 대응 |
| 문서 확인팀 | test | GPT 요구사항 추적 / Claude 상충·누락 확인 |
| Notion 확인팀 | test | GPT 기획·결정 확인 / Antigravity 화면 요구사항 대조 |

현재 배치 명부와 실제 터미널 핸들은 `teams.json`에 기록한다. 세션은 Orca 재시작 후 다시 열거해야 한다.
common/provider는 기존 Android worktree를 유지하며 브랜치를 새로 만들거나 전환하지 않았다.
확인팀은 test 작업 공간의 별도 에이전트 탭으로 구분한다. 검수팀 때문에 새 코드 브랜치를 만들지 않는다.
user 화면은 다른 개발자 담당으로 수정하지 않는다. main 릴리스 변경은 이번 배치 대상이 아니다.

## 절대 작업 경계

Android 저장소의 배정 worktree에서만 쓴다. 전체 목록과 파일 소유권은 `AGENTS.md`를 따른다.
backend/web/infra/docs는 읽기 전용 참고 저장소다. 생성·수정·삭제·Git 변경·빌드·설치·서비스 실행 금지다.
Figma·Notion 원본은 읽기 전용이며 편집·댓글·상태 변경을 하지 않는다.
모든 위임 프롬프트에 같은 경계를 전달한다. 공통 규칙은 지침이며 OS 샌드박스로 강제된 상태를 뜻하지 않는다.

## 역할 지침

Codex는 `AGENTS.md`, Claude는 `CLAUDE.md`를 읽는다. Antigravity에는 `AGENTS.md`, `ANTIGRAVITY.md`를 명시적으로 전달한다.
작업 전 대상 파일과 담당자를 지정하며 같은 파일을 동시에 수정하지 않는다.
참고 저장소 변경이 필요하면 Android `docs/orchestration/requests.md`에 제안만 남긴다.
팀별 보고서 위치는 `docs/orchestration/reports/<team>/<agent>.md`다.

## 확인 자료

- Figma: https://www.figma.com/design/twRqxJHU5E51kuZMdH6xjD/
- 제품·정책·디자인·QA 문서: 조직의 dasi-siheung-docs 저장소를 읽기만 한다.
- Notion: https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec (2026-10-22 읽기 전용 확인 완료).
- [Android 프론트 구현·API 연결 지침](../integration/android-frontend-implementation-guide.md): 전체 팀 공통 필독.

Figma 도구 호출 전 관련 Figma 스킬을 읽는다. 연결·권한·페이지가 없거나 실행 증거가 없으면 미확인으로 보고한다.
현재는 팀 배치와 역할 인지만 지시했다. 앱 구현·빌드·디자인/문서/Notion 검토 완료를 주장하지 않는다.
개발 작업이 구체적으로 배정되면 필요한 Orca supervised Run/Task를 만들어 진행한다.

## Exception recovery

Read [fallback-policy.md](fallback-policy.md) for quota exhaustion, context limits, outages, authentication failures, session loss, conflicting writes and safe role transfer. [fallback-policy.json](fallback-policy.json) records supervised routing constraints; it is not an automatic failover service. Record ownership transfers using [handoff-template.json](handoff-template.json).

## Branch and Orca workspace policy

[branch-policy.md](branch-policy.md) defines branch ownership and integration rules. [branch-policy.json](branch-policy.json) maps the five observed Android Orca workspaces, including the main release-reference workspace. Actual team branches are common and provider. This documents agent policy; it does not configure GitHub branch protection.

Shared integration: both developers propose work to `integration`, then the jointly verified result goes to `main`. `test` is Lee Woojin's QA branch: functional tests and reports only. Read [shared-integration-policy.md](shared-integration-policy.md).
