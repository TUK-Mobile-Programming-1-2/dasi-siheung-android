# 백엔드 요청 사항 — 채팅 푸시 알림 · 읽음 표시

> 안드로이드 앱 → 백엔드 · 작성일 2026-11-13
> 기준: 푸시 PR #56(FCM 토큰 등록 · 채팅 푸시), `docs/openapi3.yaml`

먼저 감사합니다. 토큰 등록과 푸시 발송이 잘 붙어서 알림이 오는 것까지 확인했습니다.
이번에는 **카톡처럼** 알림을 쓰고 싶어서 아래 2가지를 요청드립니다.

---

## 한눈에 보기

| # | 요청 | 앱 쪽 준비 | 백엔드 작업 | 우선순위 |
|---|---|---|---|---|
| 1 | 채팅 푸시를 **data-only**로 보내기 | ✅ 완료 | 푸시 형식 변경 | 🔴 높음 |
| 2 | 상대가 읽은 위치 내려주기 (**읽음 표시**) | ✅ 완료 | 응답에 필드 1개 추가 | 🟠 중간 |
| 3 | (선택) 답장·읽음 버튼 | ✅ 완료 | 없음 (기존 API 사용) | — |

---

## 1. 채팅 푸시를 data-only로 보내기 🔴

### 지금 문제
지금 푸시는 `notification` 블록이 들어 있는 형태입니다.

```json
{
  "notification": { "title": "보낸 사람 이름", "body": "메시지 앞 100자" },
  "data": { "type": "CHAT_MESSAGE", "conversationId": "5", "messageId": "40" },
  "android": { "priority": "HIGH", "notification": { "channel_id": "chat", "tag": "conversation-5" } }
}
```

앱이 **꺼져 있거나 백그라운드**일 때는 안드로이드 시스템이 이 알림을 **직접** 그립니다.
그러면 앱이 끼어들 수 없어서 다음이 불가능합니다.

- ❌ 지금까지 온 메시지를 **쌓아서 보여주기** (같은 `tag`라 마지막 메시지로 **교체**됨)
- ❌ 알림에 **읽음 · 답장 버튼** 달기

### 요청
`notification` 블록을 **빼고 `data`만** 보내 주세요. 그러면 앱이 항상 `onMessageReceived`로 받아서 직접 알림을 그립니다.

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
| `type` | 지금과 같음 (`CHAT_MESSAGE`) |
| `conversationId` · `messageId` | 지금과 같음 (모두 문자열) |
| **`senderName`** | 🆕 보낸 사람 이름 (알림 제목/말풍선 이름) |
| **`content`** | 🆕 메시지 **전체 내용** (지금은 앞 100자 → 앱이 알림에서 잘라 보여줌. 길면 500자 정도로 잘라 주셔도 됩니다) |
| `createdAt` | 🆕 (선택) 보낸 시각 |

### 참고
- `android.priority: HIGH`는 **꼭 유지**해 주세요. (잠든 기기도 바로 깨워서 알림이 늦지 않음)
- 알림 채널 `chat`, `tag` 는 이제 앱이 직접 정하니 보내지 않으셔도 됩니다.
- 푸시 수신 여부 · 방해금지 확인은 **지금처럼 서버에서** 해 주세요. (앱은 걸러내지 않음)
- 앱 버전이 섞여 있는 동안에는 `notification` 블록을 **빼면 옛 앱은 알림이 안 뜹니다.**
  → 앱 배포 후에 서버를 바꾸거나, 앱 최소 버전을 확인하는 방법을 정해 주세요.

---

## 2. 상대가 읽은 위치 내려주기 (읽음 표시) 🟠

### 지금 문제
`GET /conversations` 응답에는 **내가** 마지막으로 읽은 위치(`myLastReadMessageId`)만 있고,
**상대가** 어디까지 읽었는지는 알 수 없습니다. 그래서 "내가 보낸 메시지를 상대가 읽었는지" 표시할 수 없습니다.

### 요청
대화 응답에 상대가 마지막으로 읽은 메시지 ID 필드를 추가해 주세요.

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
| `counterpartLastReadMessageId` | number, nullable | 상대가 `POST /conversations/{id}/read` 로 보낸 **마지막 메시지 ID**. 한 번도 안 읽었으면 `null` |

- 적용할 응답: `GET /conversations` 목록과 `POST /conversations/{id}/read` · `POST /spaces/{id}/conversations` 가 돌려주는 대화 객체
- 앱은 **대화방에서 5초 폴링** 때 이 값을 다시 읽어서, 내 메시지 중 `id <= counterpartLastReadMessageId` 인 것에 **"읽음"** 을 붙입니다.
- 필드가 없거나 `null`이면 앱은 **아무 표시도 하지 않습니다** (이미 앱 배포 가능 상태. 서버가 나중에 추가해도 앱 수정 불필요).

### (선택) 더 좋은 방법
5초 폴링에서 대화 **목록 전체**를 다시 받는 건 낭비입니다. 아래 중 하나가 있으면 좋겠습니다.
- `GET /conversations/{id}/messages` 응답에 `counterpartLastReadMessageId` 를 함께 내려주기
- 또는 `GET /conversations/{id}` 단건 조회 추가 (현재 단건 조회가 없음)

---

## 3. 알림에서 답장 · 읽음 (백엔드 작업 없음)

앱에서 **이미 구현**했습니다. 기존 API를 그대로 씁니다.

| 알림 버튼 | 호출하는 API | 비고 |
|---|---|---|
| **읽음** | `POST /conversations/{id}/read` (마지막 `messageId`) | 알림을 지움 |
| **답장** | `POST /conversations/{id}/messages` | 보낸 뒤 자동으로 읽음 처리 |

- 알림 버튼은 앱이 꺼져 있어도 동작합니다. (액세스 토큰이 만료돼도 앱이 갱신 후 재시도)
- **1번(data-only)이 적용돼야** 앱이 꺼진 상태의 푸시 알림에도 이 버튼이 붙습니다.
  (그 전에는 앱이 켜져 있는 동안 15초 폴링으로 그린 알림에만 버튼이 보입니다)

---

## 적용 순서 제안

1. 백엔드: **#2 필드 추가** (하위 호환, 바로 배포 가능)
2. 앱 배포 (이번 변경 포함)
3. 백엔드: **#1 data-only 전환** (앱 배포 후)

## 확인 부탁드립니다

- [ ] data-only 전환 시기와 옛 앱 버전 처리 방법
- [ ] `content` 최대 길이 (앱은 길면 알림에서 줄여 보여줍니다)
- [ ] `counterpartLastReadMessageId` 를 넣을 응답 위치 (대화 목록 / 메시지 조회 / 단건)
- [ ] 방해금지 시간에는 푸시를 **안 보내는 것**이 맞는지 (현재 문서대로 유지)
