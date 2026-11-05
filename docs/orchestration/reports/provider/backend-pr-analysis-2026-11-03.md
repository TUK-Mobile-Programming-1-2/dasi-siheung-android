# Backend PR analysis → provider Claude — 2026-11-03

Status: CLAUDE_ACKNOWLEDGED — existing provider Claude read the analysis and returned a provider gap/implementation-plan summary. No implementation or publication approval is implied.

## Lease and boundaries

Codex owns this report and `.cache/backend-pr-analysis/2026-11-03/` receipts only. Existing provider Claude `term_92369da8-80b7-4d85-92b0-06d4b0e15f80` remains implementation writer; runtime terminal inventory/read confirmed an existing live idle Claude session. No source files are changed here. Baseline WIP hashes are recorded in the ignored cache.

User asked to retrieve/analyze backend PRs and deliver the findings to Claude. Backend/web/infra/docs/pinned references and other Android worktrees are read/search only: no file/Git mutation, fetch/checkout/build/test/install/generator/service. Cwd/writes remain provider-only. No org-parent/global settings, symlink escape, user-feature edits, Figma/Notion/Docs changes, secrets, new sessions/agents/worktrees/branches, commit/push/PR/merge/deploy. Any downstream recipient inherits these boundaries. Delivery is analysis context only, not authorization for automatic implementation/publication.

GitHub connector search returned permission error422; existing gh read-only access works. No credentials or Git configuration were changed. PR status and pinned code are source evidence; deployment/live integration remains unverified.

## 결론 — Claude가 먼저 알아야 할 변화

1. 전체 PR **41건**을 확인했다: **OPEN 4 / MERGED 29 / CLOSED 미병합 8**. 미병합 종료는 모두 의존성/Actions 변경이며 업무 API 구현으로 채택하지 않는다. 파일 목록까지 확인했지만 모든 PR의 보안/정합성을 승인한 전면 코드 감사는 아니다.
2. 과거 Android 지침의 “ping만 존재 / storage는 미병합 제안 / 공간·신청 API 없음”은 현재 소스 기준으로 오래된 정보다. #17~29의 storage·공간·신청 기능이 병합됐다. **소스 계약 확인 ≠ 배포/실서버 연결 통과**이며, 이 작업에서는 앱/서버 실행이나 업무 요청을 하지 않았다.
3. provider의 Fake 모델을 그대로 DTO로 보내면 안 된다: 등록 필수 입력·기간·면적·금액, 상태 enum, 거절 사유, 파일 업로드 순서/개수와 가격 협의 상태가 다르다. 아래 차이를 반영할 별도 파일 배정·테스트·독립 리뷰가 필요하다.

확인 시각: 2026-11-03T01:27:06.226624+00:00. 고정 backend main: `e2d387c642b58670274c67454d6b9ee619a93d69`.

## 사용자 추가 지시와 backend 참고 공간 처리

- backend 저장소와 Orca 등록은 원래 존재했다: `/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-backend`.
- 사용자가 backend 레포지토리 기준 최신 참고 브랜치를 요청해 origin/main만 fetch하고 새 `backend` worktree/branch를 생성했다. setup hook과 agent는 실행하지 않았다.
- Orca 생성 응답의 `localBaseRefRefresh`가 기존의 깨끗한 main도 최신 main으로 fast-forward했다. 원래 main은 `e7d90be67a62c8dfff39aab7a0a0017a1d609e75`, 기존 origin/main은 `531b545fd146b37cdd200b1d87c63800e0186138`이었다. 결과 main은 위 고정 SHA다. 기존 미커밋 변경은 없었다.
- 사용자가 새로 만든 것이라면 제거하라고 후속 지시하여 **새 worktree와 local backend branch만 제거**했다. 현재 원래 저장소의 main/develop은 유지되고 main은 최신·clean이다. 새 backend branch/worktree는 남아 있지 않다.
- 이후 backend는 읽기·검색 전용 참고로 사용한다. OS 권한/글로벌 Git 설정은 바꾸지 않았다. 설치·빌드·서비스·코드 수정·커밋·푸시를 하지 않았다. setup/removal 영수증 요약은 ignored cache `backend-reference-setup.json`에 있다.

## 열린 PR 4건

| PR | 변화 | GitHub가 보고한 검사 | Android 영향 |
| --- | --- | --- | --- |
| [#9](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/9) | restdocs-api-spec 0.19.4→0.19.5, build.gradle | 빌드/테스트 FAILURE, HTTP 검사 SKIPPED | 문서 생성 의존성. 실패 원인/수정 확인 전 채택 판단 보류 |
| [#10](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/10) | backend Gradle Wrapper 8.14.3→8.14.6 | 두 검사 SUCCESS | backend 도구 변경. Android Wrapper/버전을 따라 바꿀 근거 아님 |
| [#31](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/31) | JJWT 0.12.6→0.13.0 | 두 검사 SUCCESS | 서버 JWT 라이브러리. DTO/토큰 계약 변경은 별도 검증 필요 |
| [#32](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/32) | springdoc 2.9.1→2.10.0 | 두 검사 SUCCESS | OpenAPI 생성기. 배포된 명세 존재/정합성을 별도로 확인 |

위 검사는 GitHub 상태를 읽은 것이며, 이 세션에서 실행한 테스트가 아니다. 열려 있는 PR은 main의 적용 버전으로 간주하지 않는다.

## 현재 소스에서 확인한 provider API

모두 `ApiResult` envelope, `/api/v1/provider/**`는 SecurityConfig의 PROVIDER 역할 검사 + 서비스의 소유권 검사가 있다. 목록 page는 기본0, size 기본20·범위1..100, `PageResponse.content/page/size/totalElements/totalPages/hasNext`를 사용한다.

| 동작 | 정확한 method/path | 입력·응답 요점 |
| --- | --- | --- |
| 공간 등록 | POST `/api/v1/provider/spaces` | JSON SpaceRequest → 201 ProviderSpaceResponse; PENDING_REVIEW로 등록 후 파일은 별도 요청 |
| 내 공간 목록·상세 | GET `/api/v1/provider/spaces`, `/{spaceId}` | 목록 status 필터·page/size; 상세 검수 사유와 사진/증빙 포함 |
| 수정 | PUT `/api/v1/provider/spaces/{spaceId}` | SpaceRequest; availableDates=null은 기존 캘린더 유지 |
| 날짜 교체 | PUT `.../{spaceId}/available-dates` | `{dates:Set<LocalDate>}` 전체 교체, 빈 목록은 모두 닫기 |
| 공개 중단·재개·재검수 | POST `.../{spaceId}/pause`, `/resume`, `/resubmit` | 허용 상태를 서버가 검증; 검수 항목/증빙 변경 시 재검수 전이 가능 |
| 사진 업로드 | POST `.../{spaceId}/photos` | multipart **files**(여러 파일), 201 사진 목록; 서버 보유분 포함 최대10장 |
| 사진 정렬·삭제 | PUT `.../{spaceId}/photos/order`, DELETE `.../{spaceId}/photos/{photoId}` | `{photoIds:[모든 사진 ID를 원하는 순서로]}`; 첫 사진 대표, 삭제는 success-only |
| 증빙 업로드 | POST `.../{spaceId}/proofs` | multipart 파일 **file**, 텍스트 request param **proofType**; 201 SpaceProofResponse, 공간당 최대5개 |
| 증빙 목록·삭제 | GET `.../{spaceId}/proofs`, DELETE `.../{spaceId}/proofs/{proofId}` | 임시 URL 계약10분, 열 때 재조회. URI/URL/본문 로그 금지 |
| 받은 신청 목록 | GET `/api/v1/provider/applications` | status·spaceId·page/size → PageResponse<ApplicationSummaryResponse> |
| 승인 | POST `/api/v1/provider/applications/{applicationId}/approve` | ApplicationResponse 단건. 협의 중 차단, 겹친 PENDING은 서버가 CLOSED 처리 |
| 거절 | POST `/api/v1/provider/applications/{applicationId}/reject` | JSON `{reason}` 필수·최대500자, ApplicationResponse 단건 |
| 신청 상세 | GET `/api/v1/applications/{applicationId}` | 신청자/해당 제공자만. 금액·협의 상태·이력·사유 포함 |
| 가격 제안·수락 | POST `/api/v1/applications/{applicationId}/offers`, `/offers/accept` | 제안 `{amount,message?}`, 금액은 전체 기간 합계1원~정가합계; message 최대300자 |

근거: [ProviderSpaceController](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/controller/ProviderSpaceController.java#L46), [ProviderApplicationController](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/controller/ProviderApplicationController.java#L32), [ApplicationController](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/controller/ApplicationController.java), [PageQuery](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/dto/common/PageQuery.java).

## 현재 Android와의 차이 — 구현 우선순위

### P0: 등록/파일 계약 정렬

- [SpaceRequest](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/dto/space/SpaceRequest.java#L29): title 필수≤60, description 필수≤2000, address 필수≤200, latitude/longitude 필수, areaSqm BigDecimal≥1.00·소수2자리, buildingUse 필수, activityTypes 비어 있으면 안 됨. dailyPrice는 **0 허용**, 최대10,000,000. facilities는 최대20개. availableDates는 LocalDate 집합≤366, 오늘~1년 범위.
- 서버 region은 **좌표로 판정**하며 등록 요청에 regionCode를 보내지 않는다. 현재 provider 초안에서 region 입력이 제거된 점은 일치한다. 주소→좌표 입력/오류와 description/activityTypes 등 현재 빠진 필수값은 별도 UX·host 계약이 필요하다.
- 현재 UI 이름≤50/면적 정수/요금>0은 서버 입력 범위와 다르다. 이를 서버 버그로 판단하거나 제품 정책을 자동 변경하지 말고 정렬할 항목으로 다룬다. capacity, negotiable 및 Equip 텍스트에는 대응 SpaceRequest 필드가 없다. 임의 필드를 DTO에 추가하거나 시설 코드로 변환하지 않는다.
- 현재 period 자유문자열은 날짜 집합으로 직접 전송할 수 없다. 구조화된 LocalDate 선택과 null(수정 시 유지)/empty(모두 닫기)를 구분해야 한다.
- 파일 MIME/크기 정책은 이제 merged source: 사진 JPEG/PNG/WEBP≤10*1024*1024, 증빙 PDF/JPEG/PNG≤20*1024*1024. 서버 개수10/5는 기존 업로드분을 포함한다. proofType 코드는 REGISTRY_CERTIFICATE, LEASE_CONTRACT, SUBLEASE_CONSENT, POWER_OF_ATTORNEY, BUSINESS_REGISTRATION, OTHER이며 파일명으로 추측하면 안 된다.
- 등록과 파일 업로드는 여러 요청이다. 등록 성공 뒤 일부 첨부 실패 시 생성된 spaceId를 보존해 재개해야 한다. 재시도로 공간 POST를 반복 생성하거나 네트워크 실패를 업로드 성공으로 표시하면 안 된다. Content URI를 재검사하고 스트리밍 전송하며 Supabase 키/직접 클라이언트를 추가하지 않는다.

근거: [UploadPolicy](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/service/UploadPolicy.java), [Space.MAX_PHOTOS/MAX_PROOFS](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/entity/space/Space.java#L47), [ProofType](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/entity/space/ProofType.java), [SpaceFileService](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/service/SpaceFileService.java).

### P0: 상태/거절/승인 반환값

- 서버 공간 상태: PENDING_REVIEW / REVISION_REQUESTED / ON_HOLD / PUBLISHED / PAUSED / HIDDEN. 현재 Public/Reviewing/NeedsFix 세 모델로 의미를 합치지 말고 명시 매핑·알 수 없는 상태 처리 필요.
- 서버 신청 상태: PENDING / APPROVED / REJECTED / CANCELLED / **CLOSED**. 현재 AutoCancelled를 그대로 전송/표시하지 말 것. 겹친 신청의 마감은 신청자 취소(CANCELLED)와 다르다.
- 서버 거절은 REJECTED와 statusReason을 유지한다. 현재 Fake의 리스트 제거를 실제 API 성공의 데이터 손실 동작으로 옮기지 말 것. 거절 사유 입력·길이 검증·실패 시 보존이 필요하다.
- 승인/거절 응답은 현재 ProviderRepository가 기대하는 “전체 갱신 리스트”가 아니라 단건 상세다. 승인 후 다른 신청 CLOSED와 대기 수/페이지도 갱신해야 하므로 refetch/invalidation 계약을 설계해야 한다.
- 서버는 공간 행 잠금 + DB exclusion constraint로 겹치는 APPROVED를 막는다. 클라이언트 button lock은 서버 검증을 대신하지 않는다. 기간은 시작·끝 모두 포함하며 신청은 최대30일. 승인 시 공간 PUBLISHED/PAUSED, 날짜 가능 여부·지난 시작일·협의 대기를 다시 검증한다.
- negotiationStatuses: NONE / WAITING_PROVIDER / WAITING_APPLICANT / AGREED. 대기 중 승인409 PRICE_NEGOTIATION_IN_PROGRESS. 제안 총액/일단가 혼동, 내 제안 재전송, 신청 상태와 협의 상태 혼합을 피한다.

근거: [SpaceStatus](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/entity/space/SpaceStatus.java), [ApplicationStatus](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/entity/application/ApplicationStatus.java), [Application.approve/reject](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/entity/application/Application.java#L235), [ProviderApplicationService](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/service/ProviderApplicationService.java), [V9 constraint](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/resources/db/migration/V9__prevent_double_booking.sql).

### P1: 옵션·오류·시간·이웃 기능

- OptionsResponse는 기존7개 외에 proofTypes, spaceStatuses, reviewDecisions, spaceSorts, applicationStatuses, negotiationStatuses, offerSides, photoPhases, postCategories, reportTargetTypes, reportReasons, reportStatuses, reportActions를 제공한다. common 소유 OptionsReader/DTO를 조정하고 provider에는 필요한 code/label presentation만 주입한다. Equip와 facilities는 계속 별개다.
- 상세 ID는 Long, 날짜는 LocalDate, createdAt/reviewedAt 등은 LocalDateTime이다. “모든 시각은 offset 포함”으로 단정하거나 임의 Z를 붙이지 말고 이들 필드의 표시 시간대 정책을 확인한다.
- 업무 오류는 HTTP와 error.code를 함께 유지: FILE_TOO_LARGE=413, STORAGE_UNAVAILABLE=503, SPACE_OUT_OF_SERVICE_AREA=400, NOT_SPACE_OWNER/NOT_APPLICATION_PARTICIPANT=403, INVALID_SPACE_STATUS/INVALID_APPLICATION_STATUS/PERIOD_ALREADY_BOOKED/PRICE_NEGOTIATION_IN_PROGRESS=409. 취소를 실패로 바꾸거나 상태 충돌 POST를 자동 반복하지 않는다.
- #36 대화는 **폴링**이며 WebSocket 계약이 아니다. GET `/api/v1/conversations`, `/{id}/messages?after|before&size`, POST `/{id}/messages`, `/{id}/read`, GET `/api/v1/conversations/unread-count`가 있다. 대화 열기 POST `/api/v1/spaces/{spaceId}/conversations`는 **USER 전용**이므로 제공자 callback에서 호출하면 안 된다. 제공자는 기존 참여 대화 ID를 목록/host로 연결한다. user/공유 내비게이션 소유권은 그대로다.
- #38 GET `/api/v1/spaces/recommendations`는 source에 존재하고 `{space,score,reasons}`를 반환한다. 따라서 과거 “추천 API 자체 없음”은 오래됐지만 provider에 임의 추천 규칙/화면을 추가할 근거는 아니다.
- #40 보관 기본값은 신청 글365일/비활성 대화365일/활동사진90일이며 설정 가능, scheduler 04:30 Asia/Seoul. 오래된 이력/대화의 부재·비식별 상태를 안전하게 처리해야 한다. 이 수치는 현재 환경의 실효 정책/법적 준수/실행 완료 증거가 아니다.
- #41은 `@Profile("demo")` initializer이며 계정/예제 데이터·demo 설정이 추가됐다. demo 활성화나 테스트 계정 사용은 하지 않았고, 계정·비밀번호 내용을 분석문서/메시지에 복사하지 않았다. #39 backup은 서버 운영 변경으로 Android 구현 범위가 아니다.

근거: [OptionsResponse](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/dto/option/OptionsResponse.java), [ErrorCode](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/exception/ErrorCode.java), [ConversationController](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/controller/ConversationController.java), [SpaceController](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/controller/SpaceController.java#L59), [PrivacyProperties](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/blob/e2d387c642b58670274c67454d6b9ee619a93d69/src/main/java/com/dasisiheung/service/PrivacyProperties.java).

## Claude에게 전달할 다음 단계

1. 이 고정 소스를 기준으로 현재 provider 모의 모델과 계약 차이를 검토하고, 등록/첨부 → 신청 상태/거절/협의 → 페이지·대화 host 연결 순서로 파일별 구현 계획을 정리한다.
2. 실제 코드 변경은 기존 single-writer/lease와 승인 범위를 따른다. 이 분석 전달은 branch merge, app/core/user 수정이나 대규모 자동 구현을 승인하지 않는다. 코드 작성자는 Claude, Codex는 독립 분석·리뷰 담당이다.
3. host/session/API base URL·배포 명세와 합성 검증 데이터가 준비되기 전 로컬 fixture를 실서버 통과로 표시하지 않는다. URI/auth 관련 구현은 독립 보안 리뷰가 필요하며 분석 보고서가 이를 대체하지 않는다.
4. 참고 저장소와 원본은 읽기만, Android provider 배정 범위만 쓴다. backend 신규 브랜치는 제거됐으므로 기존 원본 main 또는 이 분석 cache의 고정 source를 읽는다. backend fetch/checkout/build/service/커밋/푸시를 다시 하지 않는다.

## 전체 PR 상태 목록 (closed 포함)

| PR | 상태 | 제목 | 변경 파일 |
| --- | --- | --- | --- |
| [#1](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/1) | CLOSED 미병합 | build(deps): bump actions/setup-java from 4 to 6 | 1 |
| [#2](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/2) | CLOSED 미병합 | build(deps): bump actions/download-artifact from 4 to 8 | 1 |
| [#3](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/3) | CLOSED 미병합 | build(deps): bump actions/upload-artifact from 4 to 7 | 1 |
| [#4](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/4) | CLOSED 미병합 | build(deps): bump actions/checkout from 4 to 7 | 2 |
| [#5](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/5) | CLOSED 미병합 | build(deps): bump the test group with 2 updates | 1 |
| [#6](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/6) | CLOSED 미병합 | build(deps): bump gradle-wrapper from 8.14.3 to 9.8.1 | 4 |
| [#7](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/7) | CLOSED 미병합 | build(deps): bump org.springdoc:springdoc-openapi-starter-webmvc-ui from 2.9.1 to 3.1.1 | 1 |
| [#8](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/8) | CLOSED 미병합 | build(deps): bump gradle/actions from 4 to 6 | 1 |
| [#9](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/9) | OPEN | build(deps): bump com.epages.restdocs-api-spec from 0.19.4 to 0.19.5 in the test group across 1 directory | 1 |
| [#10](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/10) | OPEN | build(deps): bump gradle-wrapper from 8.14.3 to 8.14.6 | 2 |
| [#11](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/11) | MERGED | Docs/frontend guide | 2 |
| [#12](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/12) | MERGED | Feat/auth jwt | 54 |
| [#13](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/13) | MERGED | Feat/member me | 16 |
| [#14](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/14) | MERGED | ci: PostGIS 설치가 멈추면 시간 제한 후 재시도 | 1 |
| [#15](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/15) | MERGED | Docs/admin promotion | 3 |
| [#16](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/16) | MERGED | Feat/common paging options | 23 |
| [#17](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/17) | MERGED | Feat/file storage | 27 |
| [#18](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/18) | MERGED | Feat/space register | 22 |
| [#19](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/19) | MERGED | Feat/space photos proofs | 31 |
| [#20](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/20) | MERGED | Feat/space edit | 13 |
| [#21](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/21) | MERGED | Feat/admin space review | 26 |
| [#22](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/22) | MERGED | Feat/admin dashboard | 11 |
| [#23](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/23) | MERGED | Feat/space detail | 12 |
| [#24](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/24) | MERGED | Feat/space search | 19 |
| [#25](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/25) | MERGED | Feat/space map | 11 |
| [#26](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/26) | MERGED | Feat/application submit | 27 |
| [#27](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/27) | MERGED | Feat/price negotiation | 25 |
| [#28](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/28) | MERGED | Feat/provider applications | 10 |
| [#29](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/29) | MERGED | Feat/application approval | 25 |
| [#30](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/30) | MERGED | Feat/favorite | 22 |
| [#31](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/31) | OPEN | build(deps): bump jjwtVersion from 0.12.6 to 0.13.0 | 1 |
| [#32](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/32) | OPEN | build(deps): bump org.springdoc:springdoc-openapi-starter-webmvc-ui from 2.9.1 to 2.10.0 | 1 |
| [#33](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/33) | MERGED | Feat/usage review | 24 |
| [#34](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/34) | MERGED | Feat/activity photos | 16 |
| [#35](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/35) | MERGED | Feat/community | 28 |
| [#36](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/36) | MERGED | Feat/conversation | 19 |
| [#37](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/37) | MERGED | Feat/report moderation | 33 |
| [#38](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/38) | MERGED | Feat/theme recommendation | 15 |
| [#39](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/39) | MERGED | Ci/db backup | 3 |
| [#40](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/40) | MERGED | Feat/privacy retention | 20 |
| [#41](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/pull/41) | MERGED | Feat/demo data | 4 |

미병합 CLOSED #1~8의 Actions/Gradle/springdoc/테스트 라이브러리 major 변경은 main 반영 증거가 없다. 닫힌 이유를 제목/상태만으로 추정하지 않았다. 최근 주요 기능뿐 아니라 기존 #11~16 문서·auth·member·options와 모든 closed 파일 목록도 확인했다.

## 검사·한계·변경 파일

- GitHub API/gh 읽기: 전체41 PR 상태·머지 여부·head SHA·모든 파일 목록 페이지 완전성 확인. 업무 구현 소스는 고정 main의 provider 중심 controller/DTO/service/enum와 관련 SQL을 읽고 SHA-256 manifest를 저장했다.
- 캐시: provider `.cache/backend-pr-analysis/2026-11-03/`의 inventory.json, closed-inventory.json, prs.json, ci-status.json, source-manifest.json, source/ 및 setup/baseline 영수증. 원본 backend는 실행하지 않았다.
- 앱/백엔드 빌드·테스트·실서버 GET/POST·로그인·업로드·DB·demo·backup·purge는 **미실행**. GitHub가 보고한 CI 상태와 이 세션의 실행 결과를 구분한다.
- Android 소스와 기존 문서 WIP는 변경하지 않았다. 이 분석 보고서와 ignored cache만 작성한다. backend 참고공간의 생성/제거와 기존 main 갱신은 위 사용자 추가 지시 처리 내역에 한정한다. 원격 쓰기·새 commit은 없다.
- 분석 전달 수신 대상은 runtime에서 확인한 기존 provider Claude 세션이다. 아래 전달 영수증이 추가되기 전에는 전달 완료로 표시하지 않는다.

## 전달 상태

기존 provider Claude `term_92369da8-80b7-4d85-92b0-06d4b0e15f80`로 전달했다. Orca receipt `accepted: true`, requestId `fcc4fbf7-084c-4afd-974d-a201dfbc2818`, stage `input_accepted`. 10초 관찰에서 `turn_started`는 확인되지 않았으므로 응답/완독/구현 시작을 주장하지 않는다. 중복 프롬프트나 새 세션은 만들지 않았다. 영수증: provider ignored cache `claude-handoff-receipt.json`.

전체 PR 상태·source-manifest 해시·기존 WIP 보존·새 보고서 공백 검사 통과. 기존 문서 WIP 해시는 baseline과 전부 같고 feature-provider 소스 변경 없음. 새 backend worktree 경로 부재와 backend local branch 부재를 재확인했다.

## 후속 수신 확인

2026-11-03 기존 provider Claude 터미널 화면을 읽어 보고서 내용에 대응한 답변 완료를 확인했다(화면: `done 10:30 AM`). 답변에는 등록 필수값·10/20MiB 첨부·CLOSED/거절 사유·단건 응답 재조회·USER 전용 대화 열기 및 구현 순서가 포함된다. 초기 입력 영수증은 turn start를 관찰하지 못했지만, 이번 실제 답변 관찰로 수신·검토가 확인됐다. 같은 자료를 중복 전송하지 않았다. Claude는 파일 lease/구현 배정 전 코드 변경 없이 대기 중이다.
