# Android 세션 역할·모델·운영 규칙

소유자: test GPT/Codex 팀장. 2026-10-22 세션 구성 작업.

쓰기·개발 명령은 배정된 Android worktree 내부만 허용. 다른 팀 worktree는 읽기 전용. backend/web/infra/docs는 읽기·검색만 허용하고 수정·생성·삭제·이동·Git 변경·fetch·checkout·commit·push·빌드·테스트·설치·생성 스크립트·서비스 실행 금지. 조직 상위·전역 설정 변경 금지. 외부를 변경하는 심볼릭 링크·스크립트 금지. Figma·Notion 편집·댓글·상태 변경 금지. user 영역 수정 금지. main/test 직접 push·자동 merge·임의 브랜치 삭제 금지. 하위 작업자에게 동일 경계 전달.

1. 현재는 세션 구성만 수행하며 앱 구현·브랜치 변경·추가 세션 생성은 하지 않는다.
2. 실제 개발은 총괄이 대상 파일·소유자·완료 조건을 배정한 뒤 시작한다. 같은 파일 동시 편집 금지.
3. teams.json 및 session-policy.md는 test Codex 팀장 소유. 개별 세션은 명부를 수정하지 않는다.
4. Claude는 배정된 구현·수정 파일만 편집. Antigravity는 기본 읽기 전용이며 배정된 검수 보고서만 작성. 확인팀은 배정된 보고서만 작성.
5. 보고에는 변경 파일·검사 결과·미실행 검사·남은 결정을 포함한다. 실행 증거 없는 앱/연동/검수는 미확인. 모의 데이터를 실제 API 통과로 보고하지 않는다.
6. 외부 변경 요청은 test Android docs/orchestration/requests.md에 총괄이 기록한다.
7. 모델 변경은 세션 단위만 사용. 전역 기본값·비용 설정 변경 및 임의 모델 대체 금지. 실패하면 실제 모델과 오류를 총괄에 보고한다.

| 팀 | 역할 | AI 도구 | 배정 모델 | 추론 | 상태 |
| --- | --- | --- | --- | --- | --- |
| test | 팀장·통합 | codex | gpt-6.1-sol | high | 배정; 현재 턴 유지 |
| test | 통합 오류 수정 | claude | claude-opus-5-5 | low | 적용 확인 |
| test | 인수·UI 검수 | antigravity | gemini-4-argon-medium | medium | 적용 확인 |
| common | 공통 설계·리뷰 | codex | gpt-6.1-sol | high | 적용 확인 |
| common | 공통·인증·공용 컴포넌트 구현 | claude | claude-opus-5-5 | low | 적용 확인 |
| common | 공통 UI·접근성 검수 | antigravity | gemini-4-argon-medium | medium | 적용 확인 |
| provider | 제공자 상태·계약 리뷰 | codex | gpt-6.1-sol | high | 적용 확인 |
| provider | 제공자 화면 구현 | claude | claude-opus-5-5 | low | 적용 확인 |
| provider | 제공자 UI·상태 검수 | antigravity | gemini-4-argon-medium | medium | 적용 확인 |
| figma | Figma 디자인·토큰 확인 | antigravity | gemini-4-argon-medium | medium | 적용 확인 |
| figma | Figma 디자인과 Android 코드 대응 확인 | codex | gpt-6.1-sol | high | 적용 확인 |
| documents | 문서 요구사항·결정 추적 | codex | gpt-6.1-sol | high | 적용 확인 |
| documents | 문서 상충·누락 확인 | claude | claude-sonnet-5-5 | high | 적용 확인 |
| notion | Notion 기획·결정 확인 | codex | gpt-6.1-sol | high | 적용 확인 |
| notion | Notion 화면 요구사항·디자인 대조 | antigravity | gemini-3.8-flash-medium | medium | 적용 확인 |

작업용 셸 3개에는 AI 모델을 부여하지 않는다. 총괄 자신의 실행 중인 턴은 외부 입력으로 변경하지 않았으며 지정 모델과 실제 적용 확인을 구분한다.

확인한 모델 목록: Codex 모델 선택창 GPT-6.1-Sol, GPT-6-Astra, GPT-6-Sol, GPT-6-Luna, GPT-5.6-Sol/Terra/Luna. Claude 선택창 Opus 5.5, Sonnet 5.5, Fable 5.1, Haiku 4.5, Sonnet 5, Opus 5, Fable 5, Opus 4.8/4.7 외 접힌 3개(미열람). Antigravity `agy models`: Gemini 4 Argon(low/medium/high), Gemini 3.8 Flash(low/medium/high), Claude Opus/Sonnet 5.5(low/medium/high), GPT-OSS 120B medium. 목록 노출은 모든 모델의 추론 호출 성공을 보증하지 않는다.

## Exception recovery precedence

The current member roster and assigned models are in `teams.json`; historical model observations above do not confirm the model in a restarted session. Read `fallback-policy.md` and `fallback-policy.json` before a role transfer. Their narrowly scoped acting-role rules are the exception to the normal coordinator-only roster ownership and fixed-role rules above. Only an eligible test Claude acting as test coordinator may maintain canonical test orchestration records after a confirmed handoff; all worktree and single-writer boundaries remain mandatory. No transfer is active merely because these rules were added.
