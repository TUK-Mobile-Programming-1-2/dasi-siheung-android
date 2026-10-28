# 참고 저장소 변경 제안

Android 외 저장소와 Notion/Figma는 읽기 전용이다. 이 문서는 요청 초안이며 자동 전송하거나 외부에 반영하지 않는다.

## 2026-10-22 API 계약 대기

근거: [프론트 구현 지침](../integration/android-frontend-implementation-guide.md), [Notion 백엔드 연동 가이드](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec).

| 화면/영역 | 백엔드·기획에 확인할 계약 | 현재 프론트 처리 |
| --- | --- | --- |
| 가입·로그인 | OTP 발송/검증, 가입·로그인 method/path/DTO, 인증 입력 정책, 세션 발급·갱신·폐기 | 화면과 Fake만 준비 |
| 제공자 공간 | 목록·상세·초안 저장·수정·검수 제출·공개·보완, revision/state 및 오류 | ProviderRepository/Fake로 분리 |
| 사진·비공개 증빙 | 업로드 방식·제한·접근권한·완료 확인 | 파일 선택 UI, 실제 전송 보류 |
| 받은 신청·승인/거절 | 목록·상세·결정 계약, 날짜/금액 단위·충돌/중복 처리 | 모의 상태 확인, 운영 변경 요청 보류 |
| 디자인·내비게이션 | Figma v2 다크·3탭과 제품 범위/미정 문서의 최종 채택 관계 | 근거별 차이 기록, 임의 확정 금지 |

각 요청은 화면/Figma node, 필요한 데이터, 사용자 동작, 필터·페이지, 필요한 날짜, 요청·응답 예시를 채운 뒤 담당자에게 전달할 수 있는 상태로 정리한다. 현재 담당자 메시지·이슈·원본 수정은 수행하지 않았다.

## 2026-10-26 — Current backend URL and first business contracts

Owner: test GPT/Codex. Read-only GET to the previously verified Cloudtype /v3/api-docs and /api/v1/system/ping both returned HTTP404 today. Please provide the current deployment/base URL and tested OpenAPI artifact before remote wiring. Android auth/provider and admin web development may continue using explicit fixtures; do not infer auth, registration, provider approval or administrator endpoints from prose. Need exact method/path, request/response/error schemas, session/role authorization and upload/review contracts. Evidence: development-2026-10-26/api-read-check.json. No backend/infra/docs/Notion/Figma originals were changed or external messages sent.
