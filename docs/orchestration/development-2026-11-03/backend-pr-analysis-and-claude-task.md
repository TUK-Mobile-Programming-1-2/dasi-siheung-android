# Backend PR 분석 및 common Claude 배정 — 2026-11-03

작성: common Codex. 사용자는 backend PR을 분석하여 기존 Claude에게 Android 작업 배정을 지시했다. backend 원본/Git는 변경하지 않고 GitHub gh 읽기 전용 API로 조회했다. 현재 GitHub 인증 조회는 성공했다. 고정 backend main: `57ebad8ac3c32a526aad30ef27cd7625db0e3c23`.

## 분석 결론

- #11~16: 인증/JWT·내 정보·페이지/옵션은 Android `RemoteAccounts.kt`, `ApiContract.kt`, `Options.kt`, `Session.kt`에 기반이 있다. 운영 세션 저장소/실제 인증 바인딩까지 완료되었다는 뜻은 아니다. 이번 새 작업에서 기존 인증 UI 및 미결정 보안 저장을 다시 변경하지 않는다.
- #17~20: 저장소 기반, 공간 등록, 사진/권한 증빙, 수정/달력/공개 관리가 병합됐다. 과거 '업로드 API 없음'은 #17 단독 당시 설명이다. 현재 ProviderSpaceController에는 사진(files)·증빙(file와 proofType) API가 존재한다. Android 제공자 UI/Repository는 아직 Fake이므로 직접 운영 연결 대신 common 읽기 계약부터 확보한다.
- #21~22: 관리자 검수/대시보드는 관리자 웹 업무. Android 관리자 기능을 새로 만들지 않는다.
- #23~25: 공개 상세/검색/지도, #26~29: 이용 신청/가격협의/제공자 받은 신청/승인. provider 또는 user 화면 소유권에 따라 후속 조립이 필요하며 이번 common 작업에 user 화면이나 provider 소스 권한을 포함하지 않는다.
- #30, #33~35: 찜/후기/활동 사진/커뮤니티. USER 전용 변경을 common에서 임의 구현하지 않는다. 제공자에 필요한 공통 타입은 별도 파일 배정 후 진행한다.
- #36~38: 폴링 방식 대화·신고/관리자 조치·추천이 추가됐다. 이전 MVP 기능 채택과 별개로 서버 소스 계약이 생긴 것이다. 이번 배정에서 채팅 화면·추천 정책을 임의 추가하지 않는다.
- #39~43: 백업, 개인정보 보관/파기와 통계, demo data/scenario, 최종 문서. 서버 운영/demo 기록을 앱 실연동 통과 증거로 쓰지 않는다. 보관 일수는 환경 조정 가능하여 앱에 확정 보장 문구로 하드코딩하지 않는다.
- 열린 #9/#10/#31/#32는 backend 의존성 업데이트이며 미병합이다. Android 라이브러리 버전 변경 근거가 아니다. 닫힌 dependency PR도 구현된 업무로 취급하지 않는다.

현재 소스/문서 불일치: FRONTEND_GUIDE의 일부 옛 시각 설명은 offset 포함이나 공간 DTO는 LocalDateTime으로 offset이 없다. 날짜/시각은 원문 문자열로 보존하고 UTC/서울 시각을 임의 변환하지 않는다. 현재 증빙 UploadPolicy와 안내는 PDF/JPG/PNG로 일치한다. #17의 과거 PR 본문에는 WEBP도 기재되어 있으므로 최신 고정 소스가 우선한다. 이번 읽기 계약은 MIME/보관 정책을 새로 확정하지 않는다. region은 SpaceRequest 입력이 아니라 서버 좌표 판정 결과다.

## 근거와 제한

현재 main의 ProviderSpaceController 및 7개 관련 DTO, UploadPolicy, FRONTEND_GUIDE/PRIVACY_POLICY를 조회했다. 파일별 SHA-256과 고정 ref는 `.cache/backend-pr-analysis-2026-11-03/manifest.json`, PR 43건 원본 목록은 같은 디렉터리 `prs.json`에 있다. backend 파일 실행/빌드·fetch·서비스·POST는 하지 않았다. 운영 배포·계정·실제 저장은 미검증이다.

## PR 목록 (GitHub 조회 시점)

| PR | 상태 | 제목 |
| --- | --- | --- |
| [#1](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/1) | CLOSED | build(deps): bump actions/setup-java from 4 to 6 |
| [#2](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/2) | CLOSED | build(deps): bump actions/download-artifact from 4 to 8 |
| [#3](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/3) | CLOSED | build(deps): bump actions/upload-artifact from 4 to 7 |
| [#4](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/4) | CLOSED | build(deps): bump actions/checkout from 4 to 7 |
| [#5](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/5) | CLOSED | build(deps): bump the test group with 2 updates |
| [#6](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/6) | CLOSED | build(deps): bump gradle-wrapper from 8.14.3 to 9.8.1 |
| [#7](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/7) | CLOSED | build(deps): bump org.springdoc:springdoc-openapi-starter-webmvc-ui from 2.9.1 to 3.1.1 |
| [#8](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/8) | CLOSED | build(deps): bump gradle/actions from 4 to 6 |
| [#9](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/9) | OPEN | build(deps): bump com.epages.restdocs-api-spec from 0.19.4 to 0.19.5 in the test group across 1 directory |
| [#10](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/10) | OPEN | build(deps): bump gradle-wrapper from 8.14.3 to 8.14.6 |
| [#11](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/11) | MERGED | Docs/frontend guide |
| [#12](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/12) | MERGED | Feat/auth jwt |
| [#13](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/13) | MERGED | Feat/member me |
| [#14](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/14) | MERGED | ci: PostGIS 설치가 멈추면 시간 제한 후 재시도 |
| [#15](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/15) | MERGED | Docs/admin promotion |
| [#16](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/16) | MERGED | Feat/common paging options |
| [#17](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/17) | MERGED | Feat/file storage |
| [#18](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/18) | MERGED | Feat/space register |
| [#19](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/19) | MERGED | Feat/space photos proofs |
| [#20](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/20) | MERGED | Feat/space edit |
| [#21](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/21) | MERGED | Feat/admin space review |
| [#22](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/22) | MERGED | Feat/admin dashboard |
| [#23](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/23) | MERGED | Feat/space detail |
| [#24](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/24) | MERGED | Feat/space search |
| [#25](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/25) | MERGED | Feat/space map |
| [#26](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/26) | MERGED | Feat/application submit |
| [#27](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/27) | MERGED | Feat/price negotiation |
| [#28](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/28) | MERGED | Feat/provider applications |
| [#29](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/29) | MERGED | Feat/application approval |
| [#30](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/30) | MERGED | Feat/favorite |
| [#31](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/31) | OPEN | build(deps): bump jjwtVersion from 0.12.6 to 0.13.0 |
| [#32](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/32) | OPEN | build(deps): bump org.springdoc:springdoc-openapi-starter-webmvc-ui from 2.9.1 to 2.10.0 |
| [#33](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/33) | MERGED | Feat/usage review |
| [#34](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/34) | MERGED | Feat/activity photos |
| [#35](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/35) | MERGED | Feat/community |
| [#36](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/36) | MERGED | Feat/conversation |
| [#37](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/37) | MERGED | Feat/report moderation |
| [#38](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/38) | MERGED | Feat/theme recommendation |
| [#39](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/39) | MERGED | Ci/db backup |
| [#40](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/40) | MERGED | Feat/privacy retention |
| [#41](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/41) | MERGED | Feat/demo data |
| [#42](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/42) | MERGED | Test/demo scenario |
| [#43](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/43) | MERGED | Docs/final |

## 단독 작성 배정: common-provider-read-contracts-2026-11-03

- 작성자: 기존 common Claude `term_6a3dfa29-204c-45c0-abd6-07736995de95`. Codex는 분석/독립 리뷰만 수행한다.
- root: `/Users/woojin/orca/workspaces/dasi-siheung-android/common`. 현재 실제 브랜치는 `common`; 브랜치 변경 금지. Android HEAD: `652a90d6a5f506c86255c6ab0dd8662a1bde2c7f`.
- 소스/test 쓰기: 신규 `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaces.kt`, 신규 `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderSpacesTest.kt`만. 보고서: `docs/orchestration/development-2026-11-03/claude-provider-read-contracts.md`.
- 기존 스테이징된 orchestration 정책/명부 변경은 다른 작업자의 WIP이며 건드리지 않는다. 기존 auth 파일 소유권을 재배정하지 않으며 Session/ApiContract/Options/RemoteAccounts·Gradle·app/core-ui/feature-auth/provider는 이번 작업에서 읽기 전용이다.
- 모델: Sonnet 5.5 medium (단일 모듈의 기계적인 DTO/클라이언트·fixture 작업). 실제 모델/추론과 단독 쓰기 가능 상태를 먼저 확인/보고한다. 지원하지 않거나 불일치면 쓰기 전 중단하여 알린다. 새 세션이나 quota 우회 금지. 범위가 다중 모듈/복잡한 보안 상태로 커지면 기존 세션에서 Opus high 승인을 받고 재배정할 때까지 확장하지 않는다.
- 구현: 기존 `backendRetrofit`, `Envelope`, `PageResponse`, `ApiResult`를 재사용하고 PROVIDER용 GET 세 개만 정의한다: `/api/v1/provider/spaces` (optional status + page/size), `/api/v1/provider/spaces/{spaceId}`, `/api/v1/provider/spaces/{spaceId}/proofs`. Authorization을 명시적 인자로 받되 자동 token 획득/refresh·DI·UI wiring을 추가하지 않는다.
- 응답 DTO: ProviderSpaceSummaryResponse/ProviderSpaceResponse/SpacePhotoResponse/SpaceProofResponse와 정확하게 매핑한다. id/크기 Long, nullable 검수/사진 필드, unknown status/enum 문자열, 날짜/시각 원문을 보존한다. areaSqm은 부동소수점 반올림 없이 서버 JSON decimal을 보존하는 표현을 쓰고 테스트한다. 존재하지 않는 응답 필드를 생성하지 않는다. 증빙 URL/원본 이름/Authorization은 로그·저장 상태·캐시에 쓰지 않는다. DTO의 민감 필드 자동 toString 노출도 피한다.
- 완료 기준: MockWebServer로 method/path/query/Authorization 및 nullable/unknown code·시각·큰 id/decimal·오류/취소를 검증하고 기존 공통 데이터 검사 통과. 실제 GET도 운영에 호출하지 말고 로컬 fixture만 사용한다. 새 DTO가 Fake/UI/실제 업로드를 연결한 것으로 보고하지 않는다.
- 검사: 기존 worktree `.cache` 환경/초기화 스크립트로 `:core-data:testDebugUnitTest`를 실행, 결과의 pass/fail/skip 수를 보고. 실패나 누락을 숨기지 않는다. 신규 dependency/SDK 설치 금지.
- 독립 수용: Codex 코드 리뷰 및 보안 트리거(인증/개인정보/증빙 URL)에 따른 Gemini4 Argon 리뷰가 필요하다. 이번 구현 완료가 보안 승인이나 운영 배포 승인을 대체하지 않는다. 보안 작업자 용량 부족이면 acceptance는 미완료로 남긴다.
- 모든 쓰기·개발 명령은 이 worktree만. 다른 팀·backend/web/infra/docs와 pinned snapshots는 읽기/검색만: 파일 생성·수정·삭제·이동, Git 변경/fetch/checkout/commit/push, 빌드/테스트/설치/생성/서비스 금지. 조직 상위·전역 설정 및 심볼릭 링크 우회 금지. Figma/Notion/Google Docs 편집/댓글/상태 변경 금지. user 기능 수정 금지. 커밋/푸시/PR/병합/배포·브랜치 전환·새 세션/agent/worktree 금지. 기존 WIP/비밀 보존, 자격증명/HTTP body 로그 금지, .agents/.claude/모델 지침은 로컬 ignore 유지. 하위 작업 위임 금지.
