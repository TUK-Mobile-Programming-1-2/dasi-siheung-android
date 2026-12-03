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


## 2026-10-28 — Auth policy alignment and missing deployment/upload contracts

Owner: test GPT/Codex. Backend PR12/13/16 source inspection now enables client
DTO/session/options work. Before wiring the current auth UI, confirm general ID
(max12) versus email login, signup name, password8..20+symbols versus backend
8..64+letters/digits, phone/OTP policies, and logged-out recovery contracts. Need
the current HTTPS base URL and refreshed tested/runtime OpenAPI (old origin GETs
returned404). The actual logout controller is200 success-only while PR12 says204.
Storage branch c60df286 is unmerged and has no upload endpoint: need exact method,
path, multipart part names, response shape, ownership and file-count policy.
Provider Facility codes are not its existing Included/Extra/Bring/Unknown categories.
These are local proposals only; no message/comment/issue sent to backend or
Figma/Notion/Docs originals. No production mutation or credential test performed.

## 2026-10-28 — USR-02 Creator Space Map & Discovery API Request

Owner: test GPT/Codex. Per GitHub Issue #10 assigned to Kim Yeji (@yeji798), the creator space map view (USR-02, Figma node 802:12987) and preview popup (USR-02-POPUP, Figma node 802:12988) require a public/creator space discovery API.
Current deployed backend only provides provider self-space list (`GET /api/v1/provider/spaces`) and admin inspection list (`GET /api/v1/admin/spaces`).
Required contracts for USR-02:
1. Public Space Map/List Endpoint (e.g., `GET /api/v1/spaces` or `GET /api/v1/spaces/map`):
   - Query params: region filter (`JEONGWANG`, `GEOBUKSEOM`, `BAEGOT`, etc. matching `GET /api/v1/options`), keyword, price range, coordinates bounding box.
   - Response items for map markers: spaceId, name, latitude, longitude, rental fee, region, main thumbnail URL.
2. Space Preview BottomSheet Details (or embedded in list item):
   - spaceId, name, photo URLs (up to 5), activity tags, rating, review count, address, area, capacity, rental fee, verified status.
Local client implementation will proceed with explicit fake/mock fixtures until endpoints are published in Swagger.

## 2026-11-14 — Counter-offer notification & chat delivery (Issue #91)

Owner: provider session. Per GitHub Issue #91, when a space provider (or applicant) submits a counter-offer via `POST /api/v1/applications/{applicationId}/offers`:
1. Confirm whether the backend sends a push notification and in-app notification inbox entry to the counterpart (`APPLICANT` or `PROVIDER`) with the `applicationId` deep-link target.
2. Confirm whether the backend posts a system/offer message to the corresponding 1:1 conversation (`conversationId`), if one exists.
These are local proposals only; no backend repo modification or GitHub issue was created.

## 2026-11-14 — 1:1 inquiry API (Issue #89)

Owner: provider session (Claude). Checked docs/openapi3.yaml and backend default branch (5b3b234, 2026-11-13): no inquiry endpoint exists. The app's
inquiry send goes to `PendingSupportRepository` and now tells the user the feature is not ready instead of "try again".
Requested contract (creator and provider share one screen and one repository):
1. Create inquiry: title/body, category (`InquiryTypes` in the app), up to 3 image attachments; returns id and createdAt.
2. My inquiries: paged list with status (waiting/answered), answer text and answeredAt.
Local proposal only; no backend repository change or GitHub issue was created (policy: external repositories are read-only).

## 2026-11-16 — Shared photo viewer and offer history (Issues #96, #97)

Owner: provider session (Claude). Creator code (feature-explore) is Kim Yeji's, so it was not edited.
1. `PhotoViewerDialog` is `internal` to feature-explore and `DsOfferHistory` lives only on origin/integration (859394e), so the provider
   has its own `ProviderPhotoViewer` and `OfferHistory`/`historyRows`. Proposal for the owner: move the viewer and the offer-history
   list into core-ui (public) and let both sides use them; the provider copies can then be deleted.
2. Corrected against the new 2026-11-16 OpenAPI: both `GET /api/v1/provider/applications` and
   `GET /api/v1/provider/reviews` already accept optional `spaceId`. Provider now passes it on every scoped page,
   including review chip selection and pinned card/detail entry; local filtering is only a defensive check.
   Explicit all-spaces reset omits `spaceId`; no new backend API is requested.
Local proposals only; no external repository or GitHub issue was changed.

## 2026-11-16 — #91 creator side wired; push payload the app expects
Owner: user session. Live spec (`/v3/api-docs`, 80 paths) still has only `POST /applications/{id}/offers` and `POST /applications/{id}/offers/accept` for negotiation: there is **no reject-offer endpoint** (the creator can accept or counter-offer) and no inquiry (#89) or notification-inbox endpoint.
The creator application detail now shows `offers` + `negotiationStatus`, accept, and counter-offer. For the push on a provider counter-offer the app opens the application when the FCM `data` carries `applicationId` (notification tap or foreground). Please confirm the backend sends `data.applicationId` (and `type`, e.g. `APPLICATION_OFFER`) on that push; otherwise the tap only opens the app.


### 2026-11-19 — #91 deployed contract follow-up

Production ping returned HTTP 200 and OpenAPI published only the offer and accept actions for price negotiation. The published notification endpoints cover settings and push-token registration. The Android inbox has no remote items source. For #91 acceptance, confirm offer-triggered delivery to the creator via an FCM data-only payload with the application ID, publish the inbox contract, and define the reject action and resulting negotiation state. Provide a demo application and two authorized demo accounts for the provider-to-creator verification.

Backend tracking: [dasi-siheung-backend #68](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/issues/68). Backend main `14c7b6d` saves offers and returns the application response; the push listeners cover chat messages, application submissions and inquiry answers. Android routes data containing a conversation ID through chat first, so the application notification should carry its application ID and type separately from any chat event. The four focused Android test suites passed 45 tests against the same source tree as main `85a8633`. Offer-triggered delivery, inbox and rejection remain pending backend implementation and live validation.

## 2026-11-16 — Delayed chat push account isolation (Sol F1, P1)

Owner: common coordinator proposal; affected data-only push code was inherited from Kim Yeji commit 1980325 and is not modified here. Static review of `app/src/main/java/com/dasisiheung/android/DasiMessagingService.kt:89-98` found that a cached thread skips conversation authorization, and failed conversation/message reads still fall back to push sender/content when publishing. A delayed account A push after logout or sign-in as B can therefore publish A text without current-account access. This is a code-path finding, not a device reproduction or backend authorization bypass.

Please coordinate ownership for an Android repair requiring current authenticated identity, successful conversation access and unchanged identity immediately before publication, including identity-scoped cached threads. Drop unauthorized/unresolvable pushes without sensitive payload fallback. Add delayed-push/logout/account-switch and cached-thread regression coverage; obtain Argon security acceptance. Prior instruction prohibits common rewriting this inherited implementation, so no source edits were made. No recipient field or new server endpoint is assumed. Evidence: `reports/common-openapi-20261116/sol-review.md` F1; no external message, issue, repository or session modification performed.


### 2026-11-16 follow-up — single-GPT common repair completed locally

The user subsequently requested a single GPT to handle the work. After guarded-stopping the old common writer, GPT repaired the shared app delayed-push authorization/cache path and F2-F4 in common; no creator/user screen or ServerBlockList change. The earlier F1 ownership-blocked proposal is superseded by this task-specific assignment. #89 now uses the new checked-in OpenAPI create/list/detail/photo contracts (old “no inquiry endpoint” records above are historical, not current contract status). Final JVM/build/lint evidence: `reports/common-openapi-20261116/completion.md`. Live backend/FCM/device behavior is still unverified. No backend change, new API assumption or remote comment/publication was made.


## 2026-11-16 — Data-only FCM for account-specific notifications

For chat, application and inquiry notifications, please deliver data-only messages with a type and the existing entity ID, without a notification title/body block. Android can then check the current signed-in account and authorize the referenced entity before presenting a neutral notification. Background notification blocks may be rendered by the operating system without invoking the Android service, so client-side checks alone cannot protect those payloads after an account switch. The client does not assume a new field or endpoint. Local proposal only; no backend or external message was changed.

## 2026-11-20 — 공간 등록 건축물 용도 '기타(ETC)' 직접 입력 전용 필드 요청 (Issue #112)

Owner: common session (Option C implementation for Android Issue #112).

현재 체크인된 OpenAPI 명세(`SpaceRequest`, `ProviderSpaceResponse`, `SpaceDetailResponse`)에는 `buildingUse`가 `"ETC"`일 때 공급자가 직접 입력한 건축물 용도를 저장할 전용 필드가 없습니다.
임시로 Android 클라이언트는 `SpaceDraft.buildingUseEtc`(최대 50자)를 받아 등록/수정 시 `description` 앞에 `[건축물 용도(기타): <직접입력>]\n` 형태로 정규화해 포함하고, 상세 조회 시 해당 접두사를 파싱해 복원하고 있습니다.

향후 `description` 문자열 우회를 제거할 수 있도록 백엔드에 다음 계약 추가를 제안합니다:
1. 요청(`POST /api/v1/provider/spaces`, `PUT /api/v1/provider/spaces/{spaceId}`의 `SpaceRequest`):
   - `buildingUseEtc: String?` (선택, 최대 50자; `buildingUse == "ETC"`일 때 필수/공백 불가, 그 외 용도에서는 null 또는 무시).
2. 응답(`ProviderSpaceResponse`, `SpaceDetailResponse` 등 공간 상세/공개 조회 DTO):
   - `buildingUseEtc: String?` 반환.
3. 백엔드 반영 후 Android는 `description` 접두사 우회를 제거할 수 있으며, 우선 즉시 호환되도록 Android `common`은 요청(`SpaceWriteRequest`)·응답(`ProviderSpaceResponse`, `SpaceDetailResponse`, `SpaceDetailDto`)·`fieldErrors` 라벨에 `buildingUseEtc: String?`를 함께 지원하고 조회 시 서버 `buildingUseEtc`를 우선 사용합니다(배포 전 서버 호환을 위해 `description` 접두사 병행 유지).

Backend tracking (opened with explicit user approval): [dasi-siheung-backend #69](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-backend/issues/69). No backend repository files or OpenAPI artifacts were modified.

## 2026-11-20 — Google Play 출시 외부 URL 및 운영 확정 요청

Owner: common session (Google Play 출시 요건 프론트엔드 반영 후 남은 외부/운영 항목).

Android 프론트엔드는 Gradle 속성(`dasiPrivacyPolicyUrl`, `dasiTermsUrl`, `dasiLocationTermsUrl`, `dasiAccountDeletionUrl`, `dasiSupportEmail`)과 업로드 서명(`keystore.properties` 또는 `DASI_UPLOAD_*`)을 받을 수 있게 준비되었으나, 아래 항목은 웹/운영/Play Console 측 확정이 필요합니다:

1. **공개 HTTPS URL 및 지원 연락처 (웹/운영)**
   - 개인정보처리방침 공개 HTTPS URL (`-PdasiPrivacyPolicyUrl`)
   - 서비스 이용약관 공개 HTTPS URL (`-PdasiTermsUrl`)
   - 위치기반서비스 이용약관 공개 HTTPS URL (`-PdasiLocationTermsUrl`)
   - 앱 밖에서 접근 가능한 웹 계정 삭제 요청 URL (`-PdasiAccountDeletionUrl`, 로그인 없이도 삭제 요청 절차 안내·접수 가능해야 함)
   - Google Play 스토어 등록 및 설정 표시용 고객 지원 이메일 (`-PdasiSupportEmail`)
2. **Play Console / 배포 운영 확정**
   - 최종 `applicationId`(`-PdasiApplicationId`), 초기 `versionCode`/`versionName`
   - Play App Signing 업로드 키스토어(`keystore.properties`, Git 외부 보관)
   - 운영 Firebase `app/google-services.json` 및 운영 `KAKAO_NATIVE_APP_KEY`
   - Google Play 심사자용 재사용 가능 테스트 계정(창작자·공간 제공자 각 1개, OTP 차단 없음)
   - 스토어 그래픽(512×512 아이콘, 1024×500 Feature Graphic, 실기기 스크린샷 2장 이상) 및 Play Console Data safety·콘텐츠 등급·건강 앱 선언·비공개 테스트(개인 계정 해당 시 12명/14일)



## 2026-12-02 — Signup phone verification (backend PR #74) for iOS

Owner: common. Backend now requires a phone check before signup (read-only source inspection of dasi-siheung-backend, merge 99cf66c). Android implements it in the common worktree; iOS is a read-only repository for this team, so this is a proposal for the iOS owner only.

1. `POST /api/v1/auth/phone/otp` body `{phone}` returns `{phone, expiresIn}` (180 s). The SMS is currently only logged by the backend.
2. `POST /api/v1/auth/phone/otp/verify` body `{phone, code}` (6 digits) returns `{phoneVerificationToken, expiresIn}` (600 s). Fixed demo code is `123456`.
3. `POST /api/v1/auth/signup` now requires `phoneVerificationToken`, issued for the same phone number.
4. Errors (400): `INVALID_OTP_CODE`, `INVALID_PHONE_VERIFICATION` (expired or forged token), `PHONE_VERIFICATION_MISMATCH` (token was for another number). On the last two the user must request a new code.
5. Android behaviour to mirror: editing the phone number clears the code and the verification; signup stays disabled until the number is verified.

No iOS file was changed.
