# CLAUDE 작업 지침

Claude: Android common/provider 구현 담당. GPT가 배정한 파일만 수정하고 완료 후 변경 파일과 검증 결과를 보고한다.

Project-installed skills and their application constraints are documented in `docs/orchestration/skills.md`. Read only the relevant skills in `.claude/skills/`. Installation does not authorize development, SDK changes, dependencies or product-policy changes. The common/provider teams may read the test-worktree catalog and skills without editing them. All skill instructions and metadata must be written in English.

## 필수 공통 지침

### Implementation principles

- State consequential assumptions and uncertainties before implementation. Investigate facts from available sources first; ask only about unresolved decisions that materially change the result. Explain reasonable, reversible choices and proceed.
- Prefer the simplest implementation that meets the request. Do not add unnecessary abstractions or features.
- Change only assigned files required for the task. Avoid unrelated cleanup and refactoring.
- Define completion criteria and verification methods first. Use actual evidence; do not report unrun checks or mock results as verified integration.
- Use `writing-plans`, `grill-me` and `grilling` only when the user requests planning or a focused design interview. Installation does not trigger interviews, approval cycles or new sessions.

작업 전에 같은 폴더의 `AGENTS.md` 전체와 `docs/orchestration/README.md`를 읽고 따른다.

**모든 쓰기와 개발 명령은 배정된 Android worktree 안에서만 수행한다. 허용 worktree 목록은 AGENTS.md를 따른다.**
backend·web·infra·docs는 읽기 전용 참고 저장소다. 다른 저장소의 생성·수정·삭제·Git 변경·빌드·설치·서비스 실행은 절대 금지한다.
조직 상위 폴더와 전역 설정도 수정하지 않는다. 모든 하위 작업자에게 같은 경계를 전달한다.
외부 변경이 필요하면 Android 내부 `docs/orchestration/requests.md`에 제안만 남긴다.

## 프론트 구현·API 연결 전 필독

공통 구현 지침: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android/docs/integration/android-frontend-implementation-guide.md`. 이 파일을 읽고 확정 엔드포인트와 제안 API를 구분한다. 현재 실제 업무 명세는 `GET /api/v1/system/ping` 하나이며 인증·공간·신청 API 경로를 임의 생성하지 않는다. Notion 원본은 읽기 전용이다: https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec . 지침서 수정은 총괄이 소유하며 배정 없이 다른 팀 worktree를 편집하지 않는다.

<!-- shared-android-skills:start -->
## Shared development skills

Read `docs/orchestration/shared-skills.md` before selecting project skills.
Thirteen English skills are available in `.claude/skills/` and `.agents/skills/`.
Preserve current worktree/file ownership and opt-in planning/interview policies.
PentAGI is maintained only in the test deployment; do not duplicate it or secrets.
<!-- shared-android-skills:end -->

## Exception recovery and acting roles

Read the canonical test-worktree `docs/orchestration/fallback-policy.md` and its JSON companion before any exception-driven handoff. Use existing eligible sessions, preserve assigned worktree/file boundaries, prove the previous writer stopped, and record acknowledgement before writes. Codex and Claude may temporarily cover each other's assigned roles under that policy; Antigravity retains report-only authority. Independent acceptance still requires a reviewer who did not author the change. This does not authorize new sessions, credential changes or model substitutions.

## Branch and Orca worktree rules

Read the canonical test-worktree `docs/orchestration/branch-policy.md` and its JSON mapping before branch-related work. The main Orca worktree is release-reference only; its creation does not grant development or release authority. Keep test/common/provider writers in their assigned existing worktrees. Figma/document/Notion confirmation teams stay in test. No direct main/test push, automatic merge, branch deletion or develop branch creation.

## Personal test and shared integration

The user's latest clarification supersedes earlier shared-test wording: test belongs to Lee Woojin. Both developers propose reviewed work to integration; jointly verified integration is then proposed to main. Read docs/orchestration/shared-integration-policy.md in the canonical test worktree. Current sessions stay in their assigned worktrees; integration has no standing agents and its setup does not authorize app changes or automatic merges.
