# provider 워크트리 정리 기록, 2026-11-03

범위: provider 워크트리(`/Users/woojin/orca/workspaces/dasi-siheung-android/provider`)의 문서·설정만. 앱 코드, 빌드 설정, 테스트, 커밋, 기기 작업, 다른 워크트리는 건드리지 않았다. 이 작업의 관찰된 모델: Sonnet 5.5(`claude-sonnet-5-5`). effort는 세션에서 확인할 수 없다. 이는 관찰 결과이며 실제 모델을 인증하는 것이 아니고, 전역 설정은 바꾸지 않았다.

## 동기화 (가장 먼저 수행)

정본 test `docs/orchestration`에서 절대 경로로 읽어 바이트 그대로 복사했다. 체크섬은 `provider-sync.json`에 있다(8개 모두 일치).

| 파일 | 결과 |
| --- | --- |
| `model-routing.json` | 신규 |
| `model-matrix.md` | 신규 |
| `session-policy.md` | 교체 |
| `teams.json` | 교체(정본이 모든 워크트리를 기술하므로 로컬 명부를 따로 두지 않음) |
| `fallback-policy.md` | 교체 |
| `fallback-policy.json` | 교체 |
| `README.md` | 교체 |
| `rebalancing-2026-11-03/model-inventory.json` | 신규, 출처 기록용 |

정본에서 `model-matrix.md`와 `session-policy.md`는 바이트까지 같으므로, 정본이 배포한 그대로 둘 다 유지했다. 로컬 `AGENTS.md`에는 `model-rebalance-2026-11-03` 블록 하나만 덧붙였다. 내용은 Sonnet 5.5 medium / Opus 5.5 high / Codex 리뷰 / Argon 보안 / Flash GitHub 배치, 컨텍스트 정리 전 체크포인트 규칙, 할당량 우회 금지 규칙이다. 기존 소유권과 경계 섹션은 수정하지 않았다.

## 삭제한 파일

**0건.** 해당하는 파일이 없었다.

| 검토한 후보 | 판단과 이유 |
| --- | --- |
| `development-2026-10-27/lifecycle-audit/parallel-launches.json` (터미널 ID가 든 Orca 실행 응답 원본) | 보존. 참조 없는 파일이 아니다. `PARALLEL-PLAN.md`가 그 감사의 실행 기록으로 인용한다("See parallel-launches.json"). |
| `fallback-events/2026-10-28-provider-review-fixes-claude.json` | 보존. `fallback-policy.md`와 `reports/provider/review-fixes.md`가 참조하는 인계·소유권 증거. |
| `docs/integration/evidence/*.receipt.json` | 보존. 세션 영수증이 아니라 API 실행 증거. |
| `development-2026-10-27/{shared-foundation,team-port}/HANDOFF.md`, `handoff-template.json` | 보존. 인계·체크포인트 자료. |
| 동일 파일(`docs/` 전체 sha256 비교) | 한 쌍뿐: `model-matrix.md` = `session-policy.md`. 정본이 의도적으로 배포한 것이므로 보존. |

삭제한 파일이 없어 고칠 참조도 없다.

## 보존한 범주

제품 요구사항과 `developer-brief.md`. 브랜치·API·파일 소유권(`AGENTS.md`, `CLAUDE.md`, `branch-policy.*`, `frontend-ownership.md`, `shared-integration-policy.md`). 스킬 지침과 잠금 파일. 열린 결정과 요청. `development-*`, `reports/provider`, `docs/integration/evidence`의 모든 리뷰·QA·디자인 QA·보안·런타임·테스트 증거. 체크포인트와 인계 자료. fallback 이벤트 기록.

## 검사 (빌드 없음)

JSON 파싱: `model-routing.json`, `teams.json`, `fallback-policy.json`, `model-inventory.json`, `provider-sync.json` 모두 통과. 로컬 링크·경로 검사(`AGENTS.md`, `README.md`, `model-matrix.md`, `session-policy.md`, `fallback-policy.md`): 14개 검사, 미해결 0.

## 경계 예외 기록

총괄은 common 워크트리 화면에 `/tmp/x` 삭제가 보였다고 알렸다. 이 작업 동안 나는 `/tmp` 임시 파일을 만들거나 읽거나 지우지 않았고, 정본 test 워크트리로 디렉터리를 옮기지 않았으며, 정본 파일은 셸을 내 워크트리에 둔 채 절대 경로로만 읽었다. `/tmp/x` 삭제의 원인은 단정할 수 없고, 지시대로 외부 정리나 롤백은 하지 않았다. `/private/tmp/claude-501/` 아래의 하네스 관리 스크래치 폴더에는 이 세션의 도구 출력이 있으며, 여기서 실행한 어떤 명령도 그 폴더를 건드리지 않았다.

## 남은 간극

1. 정본 `teams.json`이 `docs/orchestration/restart-2026-10-23/*-launch.json`을 인용하지만, 이 파일들은 이 워크트리에 없다(정본 최상위에도 없음). 정본 바이트는 바꾸지 않았다. 정본 소유자가 참조를 고치거나 보관 처리할 수 있다.
2. `model-routing.json`이 `docs/orchestration/checkpoints/`를 언급하지만, 체크포인트를 쓰기 전까지 이 폴더는 없다.
3. `AGENTS.md`의 예전 한글 섹션(역할 표, 팀 목록, "앱 코드·Gradle Wrapper 없음")은 대체된 역할과 오래된 프로젝트 상태를 그대로 적고 있다. 지시대로 보존했으며, 모델·역할 배정은 덧붙인 블록이 우선한다.
4. `README.md`(정본 바이트)는 브랜치를 `dldnwls07/provider`로 적지만, 이 워크트리의 현재 브랜치는 `provider`다.
