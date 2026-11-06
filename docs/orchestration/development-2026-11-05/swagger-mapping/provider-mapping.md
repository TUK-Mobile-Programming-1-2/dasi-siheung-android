# 제공자 Swagger 매핑 (2026-11-05)

제공자 18개 HTTP/Repository 매핑과 기존 등록·수정·공개·신청 UI 연결을 구현했습니다. 로컬 검증 결과는 아래에 기록하며, 독립 리뷰/보안 승인/실서버 업무 연결 통과와 구분합니다.

- 작성자 이력: Claude(11:27까지, 사용량 제한으로 중단) → 사용자 1회 Codex 직접 인계(ctx_ce1a91692568, 11:48 worker_done) → **13:30 사용자 직접 지시로 이 Claude 세션이 다시 소유**(코디네이터 통지 msg_6fcd0ed4fb7a). 관측 모델 `claude-opus-5-5`, effort high는 사용자 설정값이며 세션이 독립 확인하지 못합니다.
- 재인수 때 Codex 탭은 프롬프트 대기 상태이고 쓰기 lease 해제 기록이 있었으며, 마지막 소스 수정은 11:46, provider Gradle 자식 프로세스는 없었습니다.
- provider HEAD df59f231c43a62dadf6162a6c1ceb03cd3ec5087, 소스 미커밋. 인계 체크포인트 provider-swagger-takeover-2026-11-05.md.
- frozen live-openapi SHA256 6cfbae5a8256d3f6ef193c470eb055676d81cf40a579d1d1cc0990248fd7a93b, 78 operations / 124 schemas.
- 수정 lease: feature-provider/**, RemoteProvider*.kt 및 대응 테스트, 이 보고서. 다른 worktree·원본 자료는 읽기 전용. 운영 변경/API 계정/기기/Git publication 없음.

## common 조립 계약

```kotlin
val remote = providerRemote(baseUrl) // ProviderRemote(spaces, applications, writes, reviews, options)
val repo = RemoteProviderRepository(origin: SessionSnapshot, calls: AuthorizedCalls, remote: ProviderRemote)
ProviderRoute(
    viewModel = providerViewModel(owner) { repo }, // same identity-scoped owner
    proofTypes = ProviderChoicePresentation(commonProofTypesState, retryOptions), // optional; default is the spec's six ProofType codes
)
```

common이 app의 production 조립을 소유하며 이 작업은 app/을 편집하지 않았습니다. 기존 `app/src/release/.../ProviderDataModule.kt`는 이미 `providerRemote()`와 `RemoteProviderRepository(identity, session, remote)`를 조립하고 `ProviderSignedInHost`가 `ProviderRoute`로 전달합니다. 따라서 해당 기존 release 경로에서 이 매핑을 사용합니다. debug는 명시적인 `FakeProviderRepository`를 유지합니다. 초기에 app 조립이 전부 미연결이라고 추정한 것은 소스를 확인한 뒤 이 내용으로 정정했습니다. 이 provider branch의 공통 Options에는 7개 그룹만 있어서 proofTypes의 동적 소비는 common의 20그룹 계약 결합 대기입니다. 기존 4개 그룹은 ProviderRepository.options로 읽어 코드/라벨을 표시합니다. proofTypes는 명세의 ProofType 6종을 앱에 둔 값으로 항상 고를 수 있고, 코드와 라벨은 14:00 KST 공개 `GET /api/v1/options`의 proofTypes 6개와 일치함을 확인했습니다.

## 구현·검증 상태

제공자 18개 전부에 HTTP/Repository 어댑터가 있습니다. 초기 매핑 시 후기 목록 진입점이 없어 repository까지만 연결했던 `POST /api/v1/reviews/{reviewId}/reply`는 후속 커밋(b0da8d4)에서 제공자 후기 목록 및 답글 UI(`ProviderReviewsUi.kt`, `ProviderScreen.Reviews/Reply`)로 연결되었습니다. 단위·계약 검사는 로컬 MockWebServer이며 운영 연동 통과가 아닙니다.

### 재인수 후 고친 결함 (Codex 인계본의 테스트는 통과하던 상태)

| 결함 | 실제 결과 | 수정 |
| --- | --- | --- |
| 공간 수정에서 뒤로 나와도 초안에 그 공간의 값과 `spaceId`가 남음 | 이어서 "새 공간 등록"을 하면 POST 없이 **기존 공간에 파일만 올리고 저장했다고 표시** | 수정 종료 시 폼을 닫음. 실패 테스트로 먼저 재현 |
| 공간 수정을 열면 작성 중이던 새 공간 초안을 덮어씀 | 입력 유실 | 수정 동안 보관했다가 복원. 프로세스 복원 포함 |
| `outcomeUnknown` 해제 경로 없음 | 결과 불명 뒤 등록 화면을 앱 작업이 끝날 때까지 쓸 수 없음 | 사용자가 목록을 확인하고 "다시 보내기" 또는 "입력 지우기"를 고름. 자동 재전송은 여전히 없음 |
| 결과 불명 뒤 목록을 다시 읽지 않음 | 확인하라는 목록이 오래된 값일 수 있음 | 결과 불명이면 목록을 다시 읽음 |
| 사진을 한 요청에 모두 전송 | 10장 × 10MB는 서버 `max-request-size` 100MB를 넘길 수 있음(읽기 전용 backend `application.yml`) | 파일당 한 요청. 끝난 파일은 다시 보내지 않음 |
| 저장된 사진 순서·삭제, 증빙 삭제 UI 없음 | 3개 operation이 호출되지 않음 | 공간 수정의 첨부 단계에 행 동작을 추가(새 화면 없음) |
| 사유 없는 REVISION_REQUESTED/ON_HOLD | `reviewComment`는 nullable인데 재검수 버튼이 사유 유무에 묶여 **재검수 요청 불가** | 상태로 판단 |
| HIDDEN 공간의 수정 버튼 활성 | 저장 때에야 거절 | 버튼 비활성 |
| 새 공간의 이용 가능 날짜 필수 조건 삭제됨 | 신청받을 수 없는 공간 등록 가능 | 새 등록은 필수로 복원. 수정은 비울 수 있음 |
| 증빙 종류 선택이 options 조회 성공에 묶임 | 무관한 조회 실패로 선택 불가 | 항상 선택 가능 |
| 쓰이지 않는 `period` 필드와 테스트 fixture | 죽은 코드 | 삭제하고 fixture는 실제 날짜로 교체 |

## 전체 operation 소유권 (78)

| Method/path | operationId | 소유자/제외 |
| --- | --- | --- |
| `PUT /api/v1/spaces/{spaceId}/favorite` | `add` | common 담당, provider는 미수정 |
| `DELETE /api/v1/spaces/{spaceId}/favorite` | `remove` | common 담당, provider는 미수정 |
| `PUT /api/v1/reviews/{reviewId}` | `edit` | common 담당, provider는 미수정 |
| `DELETE /api/v1/reviews/{reviewId}` | `delete` | common 담당, provider는 미수정 |
| `GET /api/v1/provider/spaces/{spaceId}` | `getMySpace` | provider (상세 결과 아래) |
| `PUT /api/v1/provider/spaces/{spaceId}` | `update` | provider (상세 결과 아래) |
| `PUT /api/v1/provider/spaces/{spaceId}/photos/order` | `reorderPhotos` | provider (상세 결과 아래) |
| `PUT /api/v1/provider/spaces/{spaceId}/available-dates` | `changeAvailableDates` | provider (상세 결과 아래) |
| `GET /api/v1/community/posts/{postId}` | `getPost` | common 담당, provider는 미수정 |
| `PUT /api/v1/community/posts/{postId}` | `edit_1` | common 담당, provider는 미수정 |
| `DELETE /api/v1/community/posts/{postId}` | `delete_1` | common 담당, provider는 미수정 |
| `PUT /api/v1/admin/spaces/{spaceId}/theme` | `correctTheme` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `POST /api/v1/spaces/{spaceId}/conversations` | `open` | common 담당, provider는 미수정 |
| `POST /api/v1/reviews/{reviewId}/reply` | `reply` | provider (상세 결과 아래) |
| `POST /api/v1/reports` | `report` | common 담당, provider는 미수정 |
| `GET /api/v1/provider/spaces` | `getMySpaces` | provider (상세 결과 아래) |
| `POST /api/v1/provider/spaces` | `register` | provider (상세 결과 아래) |
| `POST /api/v1/provider/spaces/{spaceId}/resume` | `resume` | provider (상세 결과 아래) |
| `POST /api/v1/provider/spaces/{spaceId}/resubmit` | `resubmit` | provider (상세 결과 아래) |
| `GET /api/v1/provider/spaces/{spaceId}/proofs` | `getProofs` | provider (상세 결과 아래) |
| `POST /api/v1/provider/spaces/{spaceId}/proofs` | `addProof` | provider (상세 결과 아래) |
| `POST /api/v1/provider/spaces/{spaceId}/photos` | `addPhotos` | provider (상세 결과 아래) |
| `POST /api/v1/provider/spaces/{spaceId}/pause` | `pause` | provider (상세 결과 아래) |
| `POST /api/v1/provider/applications/{applicationId}/reject` | `reject` | provider (상세 결과 아래) |
| `POST /api/v1/provider/applications/{applicationId}/approve` | `approve` | provider (상세 결과 아래) |
| `POST /api/v1/members/me/withdraw` | `withdraw` | common 담당, provider는 미수정 |
| `POST /api/v1/conversations/{conversationId}/read` | `markRead` | common 담당, provider는 미수정 |
| `GET /api/v1/conversations/{conversationId}/messages` | `getMessages` | common 담당, provider는 미수정 |
| `POST /api/v1/conversations/{conversationId}/messages` | `send` | common 담당, provider는 미수정 |
| `GET /api/v1/community/posts` | `getPosts` | common 담당, provider는 미수정 |
| `POST /api/v1/community/posts` | `write` | common 담당, provider는 미수정 |
| `GET /api/v1/community/posts/{postId}/comments` | `getComments` | common 담당, provider는 미수정 |
| `POST /api/v1/community/posts/{postId}/comments` | `writeComment` | common 담당, provider는 미수정 |
| `POST /api/v1/auth/signup` | `signup` | common 담당, provider는 미수정 |
| `POST /api/v1/auth/refresh` | `refresh` | common 담당, provider는 미수정 |
| `POST /api/v1/auth/logout` | `logout` | common 담당, provider는 미수정 |
| `POST /api/v1/auth/login` | `login` | common 담당, provider는 미수정 |
| `GET /api/v1/applications` | `getMyApplications` | common 담당, provider는 미수정 |
| `POST /api/v1/applications` | `submit` | common 담당, provider는 미수정 |
| `POST /api/v1/applications/{applicationId}/review` | `write_1` | common 담당, provider는 미수정 |
| `POST /api/v1/applications/{applicationId}/offers` | `offer` | common 담당, provider는 미수정 |
| `POST /api/v1/applications/{applicationId}/offers/accept` | `acceptOffer` | common 담당, provider는 미수정 |
| `POST /api/v1/applications/{applicationId}/cancel` | `cancel` | common 담당, provider는 미수정 |
| `GET /api/v1/applications/{applicationId}/activity-photos` | `getPhotos` | common 담당, provider는 미수정 |
| `POST /api/v1/applications/{applicationId}/activity-photos` | `upload` | common 담당, provider는 미수정 |
| `POST /api/v1/admin/spaces/{spaceId}/reviews` | `review` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `POST /api/v1/admin/reports/{reportId}/resolve` | `resolve` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `POST /api/v1/admin/privacy/purge` | `purge` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `POST /api/v1/admin/members/{memberId}/unsuspend` | `unsuspend` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `POST /api/v1/admin/members/{memberId}/suspend` | `suspend` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/members/me` | `getMyProfile` | common 담당, provider는 미수정 |
| `PATCH /api/v1/members/me` | `updateMyProfile` | common 담당, provider는 미수정 |
| `PATCH /api/v1/members/me/password` | `changePassword` | common 담당, provider는 미수정 |
| `GET /api/v1/system/ping` | `ping` | common 담당, provider는 미수정 |
| `GET /api/v1/spaces` | `search` | common 담당, provider는 미수정 |
| `GET /api/v1/spaces/{spaceId}` | `getSpace` | common 담당, provider는 미수정 |
| `GET /api/v1/spaces/{spaceId}/reviews` | `getSpaceReviews` | common 담당, provider는 미수정 |
| `GET /api/v1/spaces/recommendations` | `recommend` | common 담당, provider는 미수정 |
| `GET /api/v1/spaces/map` | `getMarkers` | common 담당, provider는 미수정 |
| `GET /api/v1/provider/applications` | `getReceivedApplications` | provider (상세 결과 아래) |
| `GET /api/v1/options` | `getOptions` | common 담당, provider는 미수정 |
| `GET /api/v1/members/me/reviews` | `getMyReviews` | common 담당, provider는 미수정 |
| `GET /api/v1/members/me/favorites` | `getMyFavorites` | common 담당, provider는 미수정 |
| `GET /api/v1/conversations` | `getMyConversations` | common 담당, provider는 미수정 |
| `GET /api/v1/conversations/unread-count` | `getUnreadCount` | common 담당, provider는 미수정 |
| `GET /api/v1/applications/{applicationId}` | `getApplication` | common 담당, provider는 미수정 |
| `GET /api/v1/admin/statistics/monthly` | `getMonthlyStatistics` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/spaces` | `getSpaces` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/spaces/{spaceId}` | `getSpace_1` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/reports` | `getReports` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/reports/{reportId}` | `getReport` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/privacy/purge-preview` | `preview` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/privacy/purge-logs` | `getLogs` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `GET /api/v1/admin/dashboard` | `getDashboard` | 관리자 웹 전용, Android 클라이언트/역할/화면 제외 |
| `DELETE /api/v1/provider/spaces/{spaceId}/proofs/{proofId}` | `deleteProof` | provider (상세 결과 아래) |
| `DELETE /api/v1/provider/spaces/{spaceId}/photos/{photoId}` | `deletePhoto` | provider (상세 결과 아래) |
| `DELETE /api/v1/community/comments/{commentId}` | `deleteComment` | common 담당, provider는 미수정 |
| `DELETE /api/v1/applications/{applicationId}/activity-photos/{photoId}` | `delete_2` | common 담당, provider는 미수정 |

## 제공자 operation별 계약·UI·테스트

모든 제공자 operation은 Authorization Bearer 헤더를 전달합니다. 변경은 `AuthorizedCalls.mutateOnce(origin)`로 한 번만 보내고, 조회만 `read(origin)`에서 401 후 최대 한 번 재조회합니다. DTO의 enum은 문자열을 유지합니다. 빈/잘못된 응답·HTTP 오류·fieldErrors는 공통 ApiResult를 거쳐 변환하며, mutation의 응답을 잃으면 성공이나 안전한 재시도로 간주하지 않습니다. 아래 Live 값은 모두 **미실행: 승인된 합성 계정/데이터 계획 없음**입니다. 공공 Swagger GET200은 인증된 업무 성공 증거가 아닙니다.

파일 접두: `D=core-data/src/main/java/com/dasisiheung/android/core/data`, `P=feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider`. `W=RemoteProviderWritesTest`, `R=RemoteProviderRepositoryTest`, `S=ProviderSpaceWritesStateTest`, `C=RemoteProviderSpacesTest`입니다.

| Method/path · operationId | 모듈·class.method | 요청 / 응답 | UI→VM→repository 및 검사 |
| --- | --- | --- | --- |
| GET /api/v1/provider/spaces · getMySpaces | D/RemoteProviderSpaces.kt · RemoteProviderSpaces.list → P/RemoteProviderRepository.spaces | status 선택, page0+, size1..100 / PageResponse ProviderSpaceSummaryResponse | Home→load→spaces. 100개씩 최대50페이지, 잘못된 page/빈 다음페이지/중복ID는 실패. C/R paging·상태·401·403 |
| POST /api/v1/provider/spaces · register | D/RemoteProviderSpaceWrites.kt · register → P/RemoteProviderRepository.submit | SpaceWriteRequest(=SpaceRequest) JSON / 201 ProviderSpaceResponse | 등록 wizard→nextStep→submit. ID 확인 뒤 증빙/사진을 별도 업로드. W JSON/201/면적정밀도, R 실제 요청, S 중복·부분실패·결과불명 |
| GET /api/v1/provider/spaces/{spaceId} · getMySpace | D/RemoteProviderSpaces.kt · detail → repository.space | int64 spaceId / ProviderSpaceResponse | 공간 수정→editSpace→space. 전체 편집필드·불연속날짜 유지. C/R 상세/민감링크 제외, S 늦은 상세조회 취소 |
| PUT /api/v1/provider/spaces/{spaceId} · update | D/RemoteProviderSpaceWrites.kt · update → repository.update | SpaceWriteRequest JSON, availableDates 미전송은 기존 유지 / ProviderSpaceResponse | 같은 wizard 편집 확인→nextStep. W optional omission, R 빈성공 불명, S 기존ID 수정/날짜보존 |
| PUT /api/v1/provider/spaces/{spaceId}/available-dates · changeAvailableDates | D/RemoteProviderSpaceWrites.kt · changeAvailableDates → repository.changeAvailableDates | dates: yyyy-MM-dd 전체 집합, [] 허용 / ProviderSpaceResponse | 편집에서 날짜만 바꾸면 전용 endpoint. 날짜 picker 취소시 원래 집합 유지. W dates[], S 전용호출/전체해제 |
| POST /api/v1/provider/spaces/{spaceId}/pause · pause | D/RemoteProviderSpaceWrites.kt · pause → repository.pause | 본문없음 / ProviderSpaceResponse | 공개중 카드→확인→confirmSpaceAction. 응답뒤 목록조회, mutation 재전송 없음. W paths/오류, S 중복탭·상태가드 |
| POST /api/v1/provider/spaces/{spaceId}/resume · resume | D/RemoteProviderSpaceWrites.kt · resume → repository.resume | 본문없음 / ProviderSpaceResponse | 공개중단 카드→확인→confirmSpaceAction. W paths/HTTP/HTML, 기존 Fake는 debug모의 |
| POST /api/v1/provider/spaces/{spaceId}/resubmit · resubmit | D/RemoteProviderSpaceWrites.kt · resubmit → repository.resubmit | 본문없음 / ProviderSpaceResponse | 보완요청/보류 카드에서 내용수정 후 명시적 재검수 확인. W paths/HTTP, 서버가 최종 상태검증 |
| POST /api/v1/provider/spaces/{spaceId}/photos · addPhotos | D/RemoteProviderSpaceWrites.kt · addPhotos → repository.addPhotos | multipart files 반복, JPG/PNG/WEBP 각10MiB, 공간당10장 / 201 SpacePhotoResponse[] (서버 전체목록) | wizard 최종확인→nextStep→파일당 한 요청 addPhotos(API는 여러 장 지원). W MIME/bytes/parts/streamclose, R 빈응답불명·전체 흐름, S 파일당 요청·일부실패후 남은 파일만 |
| PUT /api/v1/provider/spaces/{spaceId}/photos/order · reorderPhotos | D/RemoteProviderSpaceWrites.kt · reorderPhotos → repository.reorderPhotos | photoIds 모든 int64 ID 순서 / SpacePhotoResponse[] | 공간 수정 4단계 사진 행 "위로/아래로"→movePhoto→reorderPhotos. 전체 순서 전송, 가장자리는 전송 없음. W HTTP/body, R 정렬, S 순서·재조회·직렬화 |
| DELETE /api/v1/provider/spaces/{spaceId}/photos/{photoId} · deletePhoto | D/RemoteProviderSpaceWrites.kt · deletePhoto → repository.deletePhoto | int64 IDs / 200 success envelope, data없음 허용 | 공간 수정 4단계 사진 행 "삭제"→확인 대화상자→deletePhoto. W/R data없는 성공/정확 경로, S 확인 1회·취소·직렬화 |
| GET /api/v1/provider/spaces/{spaceId}/proofs · getProofs | D/RemoteProviderSpaces.kt · proofs → repository.proofs | int64 spaceId / SpaceProofResponse[] | 증빙 삭제 직후 목록 재조회에 사용(실패하면 삭제된 행만 뺌). 임시 URL은 어느 경로에서도 화면상태로 매핑하지 않음. C/R 메타데이터·redaction, S 재조회 |
| POST /api/v1/provider/spaces/{spaceId}/proofs · addProof | D/RemoteProviderSpaceWrites.kt · addProof → repository.addProof | query proofType + multipart file, PDF/JPG/PNG20MiB, 공간당5개 / 201 SpaceProofResponse | wizard 증빙종류 명시선택→최종확인→업로드. W 실제 query/part/bytes, S 공간생성후 증빙 먼저/중복방지 |
| DELETE /api/v1/provider/spaces/{spaceId}/proofs/{proofId} · deleteProof | D/RemoteProviderSpaceWrites.kt · deleteProof → repository.deleteProof | int64 IDs / success envelope data없음 | 공간 수정 4단계 증빙 행 "삭제"→확인 대화상자(재검수 경고)→deleteProof. W HTTP/body없는 성공, S 확인 1회·재조회 실패에도 삭제 유지 |
| GET /api/v1/provider/applications · getReceivedApplications | D/RemoteProviderApplications.kt · list → repository.requests | status/spaceId 선택, page/size / ApplicationSummaryResponse page | Requests→load/refresh. unknown status는 조작할 탭이 없어 제외, unknown negotiation은 승인금지. W 필터/nullable, R 페이지·토큰/오류 |
| POST /api/v1/provider/applications/{applicationId}/approve · approve | D/RemoteProviderApplications.kt · approve → repository.approve | 본문없음 / ApplicationResponse | Review→askApprove/confirmApprove→approve. pending/협의가드, 반환ID·APPROVED 검증후 목록 재조회. W/R 401 한번·충돌/빈성공·잘못된상태, 기존 VM 회귀 |
| POST /api/v1/provider/applications/{applicationId}/reject · reject | D/RemoteProviderApplications.kt · reject → repository.reject | reason 필수,trim1..500 / ApplicationResponse | Review→거절사유/확인→reject. 반환ID·REJECTED 검증. R HTTP/body/동시탭·이미처리됨, 기존 VM 회귀 |
| POST /api/v1/reviews/{reviewId}/reply · reply | D/RemoteProviderReviews.kt · reply → repository.replyToReview | content trim1..500 / ReviewResponse | **UI 연결됨(b0da8d4)**: `ProviderReviewsUi.kt`, `ProviderScreen.Reply`. 500자 제한, 확인 대화상자, 비공개 본문 정리. W JSON/PII-redaction, R 사전검증·확정reply |

신청 검토 계획서는 공통 소유 `GET /api/v1/applications/{applicationId}`를 provider의 좁은 DTO 어댑터로 읽는 기존 경로를 유지했습니다. provider의 18개 소유권 집계에는 중복 포함하지 않았습니다.

## 실패·중복·수명주기 처리

- 생성/업로드/수정 전 SavedStateHandle에 결과불명 마커를 동기 기록합니다. 확인된 ID와 완료된 증빙/사진을 각각 반영하므로, 사진만 명시적으로 거절됐을 때 공간·증빙을 다시 생성하지 않습니다.
- 네트워크·5xx·파싱실패·취소로 결과가 불명확하면 자동 재전송과 확인 버튼을 막고 목록을 다시 읽습니다. 마커는 프로세스 복원에도 유지됩니다. 사용자가 목록을 보고 "다시 보내기" 또는 "입력 지우기"를 직접 고릅니다. 다시 보내면 중복될 수 있음을 화면에 알립니다. 서버에 멱등키와 원자적 등록+첨부 계약이 없어 이 이상은 앱에서 막을 수 없습니다.
- 공간 수정은 작성 중인 새 공간 초안을 건드리지 않습니다. 수정이 끝나면 폼을 닫고 초안을 복원하며, 서버 공간을 가리키는 폼은 새 등록으로 넘어가지 않습니다.
- 저장된 파일 변경은 다른 제출과 같은 잠금으로 한 번에 하나만 보내며, 재전송 없이 실패 시 서버 상태를 다시 읽습니다. 변경이 있었으면 수정을 닫을 때 목록을 다시 읽습니다.
- 이 부수효과들은 서버 트랜잭션 하나가 아닙니다. 이미 저장된 공간/업로드를 되돌리거나 취소했다고 표시하지 않습니다.
- 등록 상세/옵션 조회는 Loading/Error/재시도를 분리합니다. 상세를 기다리다 뒤로 이동한 경우 오래된 결과가 화면을 다시 열지 않습니다. 세션 종료 시 기존 VM·저장상태를 비우고 새 identity에 변경을 보낼 수 없습니다.
- mutation 전용 OkHttp client는 retryOnConnectionFailure=false, upload는 one-shot stream, 60초 읽기/쓰기·5분 call timeout입니다. 파일 크기가 확인 뒤 바뀌어도 선언한 바이트를 넘겨 전송하지 않으며 스트림을 닫습니다. 파일 provider의 unchecked 예외는 URL/파일명 없이 IOException으로 전환합니다. 이런 설정은 provider factory에만 있고 공통 HTTP/Auth 파일은 수정하지 않았습니다.
- toString은 주소/좌표/증빙 URL·개인 텍스트를 출력하지 않습니다. signed proof URL은 DTO→UI 변환에서 버리고 저장하지 않습니다.

## 명세 상충·남은 제품/검증 한계

- proofType: Swagger의 parameter는 query, 설명은 multipart part입니다. 읽기 전용 backend `ProviderSpaceController.addProof`의 @RequestParam ProofType + @RequestPart("file")를 확인해 query+file로 보냈습니다. 실제 운영 업로드는 미실행입니다.
- `SpaceRequest.areaSqm`의 Swagger 최소값만으로는 소수/정수 자리 제한이 드러나지 않습니다. 기존 read-only backend 소스의 @Digits(integer=6,fraction=2), 최소1을 유지합니다. BigDecimal 텍스트는 JSON number로 보내고 Double로 바꾸지 않습니다.
- 좌표는 코디네이터 msg_7e266799bbc8에서 승인한 수동 십진수 입력입니다. 좌표기반 지역 판정은 서버 책임이며 주소 지오코딩·주소/좌표 일치 검증 완료를 주장하지 않습니다. 기기 현재위치나 예시좌표를 자동 채우지 않습니다.
- **UI/API 불일치, 제품 결정 필요:** 수용 인원, 비품 4분류(REG-02), 가격 협의 스위치는 SpaceRequest에 필드가 없어 폼에서 뺐습니다. 저장되지 않는 값을 필수로 받지 않기 위한 조치이며, Figma와 다릅니다. 살리려면 backend 필드가 필요합니다.
- 공간 소개·이용 수칙은 2000자까지 받지만 입력란은 core-ui `DsTextField`(common 소유) 그대로라 여러 줄 편집 경험은 확인하지 않았습니다.
- 이미지 로더 의존성이 없어 카드와 저장 사진 행은 사진을 그리지 못합니다(사진 행은 번호 표시, `thumbnailUrl` 미사용). 증빙 열람 화면도 없어 signed URL을 쓰지 않습니다. 후기 답글은 후속 b0da8d4에서 진입 화면(`ProviderReviewsUi.kt`)이 추가되었습니다.
- common의 20그룹 Options를 결합할 때 `ProviderRoute(proofTypes = ProviderChoicePresentation(...))`에 서버 라벨을 넣을 수 있습니다. 이 branch의 `Options` DTO는 7그룹만 읽습니다(다른 그룹은 무시되어 복호화는 정상). common 원본은 편집/복사하지 않았습니다.
- 좌표 입력의 한계: 입력한 좌표와 주소가 일치하는지 앱도 서버도 확인하지 않습니다. 서비스 지역 밖이면 서버가 `SPACE_OUT_OF_SERVICE_AREA`로 거절하고 그 메시지를 보여 줍니다.
- common 머지 시 확인할 점: common은 `backendRetrofit`의 non-GET 재시도 차단과 `uploadHttp`(호출 120초)를 추가 중입니다. 이 작업은 그것에 의존하지 않고 `providerWriteHttp`, `providerUploadHttp`(호출 5분)를 자체로 둡니다. 합치더라도 파일 하나를 120초 안에 올릴 수 있는지 판단 후 정리해야 합니다.
- Figma 새 확인·Compose UI/기기 테스트·실제 계정 로그인/공간생성/업로드/승인/삭제/답글은 미실행입니다. 독립 non-author Codex와 Argon 보안 승인, 승인된 PR/test 재검증이 별도로 필요합니다.

## 실제 검사 결과 (최종 소스)

모든 Gradle 명령은 `.cache/swagger-2026-11-05/g.sh`로 provider 루트에서 실행했습니다. GRADLE_USER_HOME/ANDROID_USER_HOME/TMPDIR/project-cache-dir는 provider 내부입니다.

1. 수정 전 재현: `:feature-provider:testDebugUnitTest --tests '*ProviderSpaceWritesStateTest*'` → **exit 1**, 수정 초안 유출과 초안 덮어쓰기 테스트 2개 실패(`red.log`).
2. 첫 변이 실행은 **무효 처리**: baseline 테스트 1개가 실패한 채 돌아 그 테스트 때문에 잡힌 것처럼 보였습니다. 테스트 경합을 고치고 baseline exit 0을 확인한 뒤 다시 실행했습니다.
3. 변이 22개: 21개 실패 유도, 1개(결과 불명 뒤 목록 재조회) 생존 → 테스트 `aLostAnswerReadsTheListAgainAndARefusalDoesNot` 추가 후 실패 유도 확인. **최종 22/22**. 각 변이 후 원본 복원을 SHA256으로 확인했습니다(`mut.log`, `m.log`). `write client replays` 변이는 구성값 검사로만 잡히고, 소켓을 끊는 동작 테스트는 이 변이를 구별하지 못합니다.
4. `test lint assembleDebug assembleRelease --continue`: **exit 0, BUILD SUCCESSFUL**(`full.log`).

| 모듈 | 테스트 수 | 실패/오류 | skip |
| --- | ---: | --- | ---: |
| app | 34 | 0/0 | 0 |
| core-data | 149 | 0/0 | 1 |
| core-ui | 2 | 0/0 | 0 |
| feature-auth | 36 | 0/0 | 0 |
| feature-common | 50 | 0/0 | 0 |
| feature-provider | 186 | 0/0 | 0 |

총 **457개, 통과 456개, skip 1개**, 실패/오류 0. skip은 core-data `SystemRepositoryTest.liveLocalBackend`의 opt-in 미설정입니다. 수치는 debug 단위검사이며, release 변형의 단위 테스트 결과 파일에는 실행된 테스트가 없습니다. lint: core-data 0건, feature-provider 경고 8, app 경고 14, 오류 0.

## Live drift / 미실행 검사

- **스키마 변동 있음.** 14:00 KST 무렵 공개 `GET /v3/api-docs` HTTP 200, SHA256 `bb877fbf25f1fe1b5168f02e2fa271926c6c8668fa9bb93d3ef6b2f4bcb02715`, frozen `6cfbae5a…`와 다릅니다(11:41 KST에는 일치). operation 78개 그대로, 스키마 125개(`ReportPhotoResponse` 추가).
  - 유일한 operation 변경: `POST /api/v1/reports`가 `application/json`에서 `multipart/form-data`로 변경(common 소유). `ReportRequest`, `ReportResponse`, `AdminReportResponse`에 사진 필드 추가.
  - **제공자 18개와 그 스키마는 변경 없음.** 코디네이터에 알렸습니다(msg_6281d08b86af). frozen 파일은 바꾸지 않았습니다. 수신본은 `.cache/swagger-2026-11-05/live.json`, 영수증은 `provider-drift-receipt.json`.
- 공개 읽기 전용 확인: `GET /api/v1/system/ping` 200, `GET /api/v1/options` 200(activityTypes 5, facilities 11, buildingUses 6, commercialThemes 7, proofTypes 6), 토큰 없는 `GET /api/v1/provider/spaces` 401. REST Docs `/docs/openapi3.yaml`은 ping만 담고 있어 제공자 계약의 근거가 되지 않습니다.
- **실서버 미실행:** 인증된 제공자 18개 호출 전부(합성 계정과 데이터 계획 없음). 로그인, 등록, 업로드, 승인, 거절, 삭제, 답글을 운영에 보내지 않았습니다. 18개 모두 Live 상태는 미검증입니다.
- **미실행:** 기기·에뮬레이터, Compose UI 테스트, 스크린샷, 접근성, 새 Figma 대조. 추가한 UI(저장 파일 행, 결과 불명 동작, 날짜 선택기)는 컴파일과 상태 테스트만 통과했고 화면으로 확인하지 않았습니다.
- 자체 검사는 non-author Codex 리뷰와 Argon 보안 리뷰를 대체하지 않습니다. commit/push/PR/merge를 하지 않았습니다.

## 최종 변경 파일 및 고정 증거

Claude WIP와 Codex 인계본 위에 이어서 작업했습니다. 아래 총 20개 source/test 파일의 SHA256은 `provider-source-hashes.json`에 고정했습니다. HEAD는 변하지 않았으며 소스는 미커밋입니다.

- `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderApplications.kt`
- `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderReviews.kt`
- `core-data/src/main/java/com/dasisiheung/android/core/data/RemoteProviderSpaceWrites.kt`
- `core-data/src/test/java/com/dasisiheung/android/core/data/RemoteProviderWritesTest.kt`
- `feature-provider/src/debug/kotlin/com/dasisiheung/android/feature/provider/FakeProviderRepository.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/AndroidProviderAttachments.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentUi.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachments.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderChoiceUi.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderData.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceFilesUi.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt`
- `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepository.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderAttachmentStateTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderChoiceStateTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderPresentationTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderSpaceWritesStateTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModelTest.kt`
- `feature-provider/src/test/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepositoryTest.kt`

빌드 산출물은 unsigned release를 포함합니다. 설치/실행 검증은 하지 않았습니다. SHA256:

- `app/build/outputs/apk/debug/app-debug.apk`: `83e9356bfad98f45d3eecc29c9166516ad80812f40ca3eb895a962ec190ba7e6`
- `app/build/outputs/apk/release/app-release-unsigned.apk`: `6ae2338522d414fe011d66e8de2e3a975b7d2d0a8a4e39609674c0648c81b8d5`

후속 검토자는 이 manifest의 정확한 파일 해시를 검토해야 합니다. 이전 FR-4/5·backend alignment 리뷰는 이번 소스의 승인으로 재사용하지 않습니다.
