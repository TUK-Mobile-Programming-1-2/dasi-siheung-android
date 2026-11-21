# [백엔드 요청] 채팅 푸시 data-only 전환 · 상대 읽음 위치 내려주기

> **상태 (2026-11-21): 반영됨.** 서버 스펙(`docs/openapi3.yaml`, fe9ad87)에 `counterpartLastReadMessageId`·`senderName`이 들어왔고, 앱은 1980325에서 data-only 채팅 푸시와 읽음 표시를 처리합니다. 푸시 본문은 스펙에 없으니 실제 data-only 전송 여부는 배포 서버에서 알림 쌓임·답장 버튼으로 확인합니다(앱은 `notification` 블록이 와도 동작).

> 라벨 제안: `backend` `chat` `push`
> 앱 PR: `feat/fcm-push` · 작성일 2026-11-13

## 배경
푸시 PR #56 덕분에 토큰 등록과 채팅 푸시가 잘 붙었습니다. 이번에 채팅 알림을 카톡처럼 만들었습니다.
- 알림에 메시지를 **쌓아서** 보여주고, 알림에서 **읽음 · 답장** 버튼을 쓸 수 있습니다.
- 대화방에서 내가 보낸 메시지에 상대가 읽으면 **"읽음"** 을 표시합니다.

앱 쪽은 완료됐고, 아래 2가지가 서버에서 바뀌어야 실제로 동작합니다. 알림 버튼은 기존 API(`POST /conversations/{id}/read`, `POST /conversations/{id}/messages`)를 그대로 써서 서버 작업이 없습니다.

## 요청 요약
| # | 요청 | 우선순위 | 앱 상태 |
|---|---|---|---|
| 1 | 채팅 푸시를 **data-only**로 보내기 | 높음 | 완료 |
| 2 | `ConversationResponse`에 `counterpartLastReadMessageId` 추가 | 중간 | 완료 (필드가 없으면 아무 표시도 안 함) |

---

## 1. 채팅 푸시를 data-only로 보내기

### 문제
지금 푸시에는 `notification` 블록이 있어서, 앱이 꺼져 있거나 백그라운드일 때 **안드로이드 시스템이 알림을 직접** 그립니다. 앱이 끼어들 수 없어 다음이 안 됩니다.
- 같은 `tag`라서 메시지가 **쌓이지 않고 마지막 것으로 교체**됨
- 알림에 **읽음 · 답장 버튼**을 달 수 없음

### 요청
`notification` 블록을 빼고 `data`만 보내 주세요. 앱이 `onMessageReceived`로 받아 직접 알림을 그립니다.

```json
{
  "data": {
    "type": "CHAT_MESSAGE",
    "conversationId": "5",
    "messageId": "40",
    "senderName": "보낸 사람 이름",
    "content": "메시지 내용",
    "createdAt": "2026-11-13T11:30:00"
  },
  "android": { "priority": "HIGH" }
}
```

| 필드 | 설명 |
|---|---|
| `type` · `conversationId` · `messageId` | 지금과 같음 (모두 문자열) |
| `senderName` | **신규** 보낸 사람 이름 |
| `content` | **신규** 메시지 내용. 지금은 앞 100자인데 500자 정도까지 보내 주세요 (앱이 알림에서 줄여 보여 줌) |
| `createdAt` | **신규(선택)** 보낸 시각 |

### 참고
- `android.priority: HIGH`는 꼭 유지해 주세요. (잠든 기기도 바로 깨움)
- 채널 `chat` · `tag`는 앱이 정하니 보내지 않아도 됩니다.
- 푸시 수신 설정 · 방해금지 확인은 **지금처럼 서버에서** 해 주세요.
- `notification` 블록을 빼면 **옛 앱 버전은 알림이 뜨지 않습니다.** 앱 배포 뒤에 서버를 바꿔 주세요.

## 2. 상대가 읽은 위치 내려주기 (읽음 표시)

### 문제
`ConversationResponse`에는 **내가** 읽은 위치(`myLastReadMessageId`)만 있고 **상대가** 읽은 위치가 없습니다. 2026-11-13 배포 서버 Swagger(`/v3/api-docs`)에서 확인했습니다.

### 요청
```json
{
  "id": 1,
  "unreadCount": 2,
  "myLastReadMessageId": 40,
  "counterpartLastReadMessageId": 38
}
```

| 필드 | 타입 | 설명 |
|---|---|---|
| `counterpartLastReadMessageId` | number, nullable | 상대가 `POST /conversations/{id}/read`로 보낸 **마지막 메시지 ID**. 한 번도 안 읽었으면 `null` |

- 적용 위치: `GET /conversations` 목록과, `POST /conversations/{id}/read` · `POST /spaces/{id}/conversations`가 돌려주는 대화 객체
- 앱은 대화방에서 5초마다 이 값을 다시 읽어, 내 메시지 중 `id <= counterpartLastReadMessageId`에 "읽음"을 붙입니다.
- 필드를 나중에 추가해도 **앱 수정은 필요 없습니다.**
- (선택) 5초 폴링마다 대화 목록 전체를 받는 건 낭비라서, `GET /conversations/{id}/messages` 응답에 같이 주거나 `GET /conversations/{id}` 단건 조회를 추가해 주시면 더 좋습니다.

## 적용 순서 제안
1. 서버: 2번 필드 추가 (하위 호환, 바로 배포 가능)
2. 앱 배포
3. 서버: 1번 data-only 전환

## 확인 부탁드립니다
- [ ] data-only 전환 시기와 옛 앱 버전 처리 방법
- [ ] `content` 최대 길이
- [ ] `counterpartLastReadMessageId`를 넣을 응답 위치 (목록 / 메시지 조회 / 단건)
- [ ] 방해금지 시간에는 푸시를 보내지 않는 것으로 유지하는지

## 완료 조건
- [ ] 앱이 꺼진 상태에서 채팅 푸시가 와도 메시지가 쌓이고 읽음 · 답장 버튼이 보인다
- [ ] 상대가 읽으면 내 메시지에 "읽음"이 표시된다
