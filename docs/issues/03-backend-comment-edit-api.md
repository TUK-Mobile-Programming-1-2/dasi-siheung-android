# [백엔드 요청] 커뮤니티 댓글 수정 API

> **상태 (2026-11-21): 반영됨.** 서버에 `PATCH /api/v1/community/comments/{commentId}`가 생겼고(fe9ad87) 앱은 1980325에서 댓글 길게 누르기 → 수정·신고를 붙였습니다.

> 라벨 제안: `backend` `community`
> 작성일 2026-11-13 · 기준: 배포 서버 Swagger `/v3/api-docs`
> 앱 쪽 이슈: 댓글을 길게 눌러 신고하기 · 수정하기 (별도 이슈)

## 배경
앱에서 댓글을 길게 누르면 **다른 사람 댓글은 "신고하기", 내 댓글은 "수정하기"** 가 나오게 만들 예정입니다.
- 신고하기는 서버가 이미 지원합니다. (`POST /reports`, `targetType=COMMENT`)
- **수정하기는 서버 API가 없습니다.** 배포 서버의 댓글 API는 아래 3개뿐입니다.

| 지금 있는 API | 설명 |
|---|---|
| `GET /api/v1/community/posts/{postId}/comments` | 댓글 목록 |
| `POST /api/v1/community/posts/{postId}/comments` | 댓글 작성 |
| `DELETE /api/v1/community/comments/{commentId}` | 댓글 삭제 (작성자 또는 관리자) |

## 요청
### 댓글 수정 `PATCH /api/v1/community/comments/{commentId}`
```json
{ "content": "수정한 댓글 내용" }
```

| 항목 | 요청 |
|---|---|
| 응답 | `200` + 수정된 `CommentResponse` (작성 때와 같은 모양) |
| 권한 | **작성자 본인만.** 다른 사람이면 `403` (관리자도 수정은 막고 삭제만 허용하는 쪽을 추천) |
| 검증 | 댓글 작성(`CommentRequest`)과 같은 규칙 (빈 값 · 최대 길이) |
| 없는 댓글 | `404` |
| 삭제된 글의 댓글 | `404` 또는 `409` (편한 쪽으로, 알려 주세요) |

### 수정 표시를 위한 필드 (선택)
`CommentResponse`에 수정 여부를 알 수 있는 값이 있으면 앱이 "(수정됨)"을 붙일 수 있습니다.

```json
{ "id": 1, "content": "...", "createdAt": "2026-11-13T11:00:00", "updatedAt": "2026-11-13T11:30:00" }
```

- `updatedAt`이 `null`이면 수정 안 한 댓글. 수정 표시가 필요 없으면 이 항목은 빼도 됩니다.

## 이미 확인한 것
- `CommentResponse.author`(`AuthorInfo`)에 `id`가 있어서, 앱은 **내 회원 번호와 비교해 "내 댓글"을 판별**할 수 있습니다. 추가 필드는 필요 없습니다.

## 확인 부탁드립니다
- [ ] 경로 · 메서드 (`PATCH /community/comments/{commentId}`)
- [ ] 수정 시간 필드(`updatedAt`)를 줄지 여부
- [ ] 관리자 수정 권한 (앱은 본인만 가정)

## 완료 조건
- [ ] 내 댓글을 수정하면 목록에 바뀐 내용이 보인다
- [ ] 남의 댓글을 수정하려 하면 `403`이 온다
