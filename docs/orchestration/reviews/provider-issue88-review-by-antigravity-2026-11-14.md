# Cross Review: Issue #88 Chat Changes (by Antigravity)

- **Reviewer**: Antigravity
- **Date**: 2026-11-14
- **Scope**: `feature-common/ChatRoomScreen.kt`, `CommonViewModels.kt` (`ChatRoomViewModel.block/send`), `CommonNavigation.kt` (`openSpace`), `core-data/common` (`Conversation`, `ChatRepository.block`, `RemoteChatRepository`, `LocalBlockList`), `core-data/debug` (`FakeChatRepository`), `app/ProviderSignedInHost.kt`, `app/release/CommonDataModule.kt`, `feature-provider/ProviderHost.kt` (`openSpace`), and comparison with `feature-explore/ChatRoomScreen.kt`.

---

## Findings (Ordered by Severity)

### [High] 1. 채팅방 공간 배너 클릭 시 홈 화면이 아니면 공간 상세가 열리지 않음
- **Location**:
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderHost.kt:71`
  - `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:984-986`
- **Failure Scenario**:
  - `ProviderHost.kt:71`에서 `openSpace = { id -> toProvider(); if (showRoot(ProviderTab.MySpace)) openSpaceDetail(id) }`로 연결되어 있음.
  - 제공자가 `내 공간` 하위의 `SpaceInfo` 또는 `Register` 화면이 스택에 남아 있는 상태에서 채팅 탭으로 이동한 뒤 대화방 상단 공간 배너를 누르면, `showRoot(ProviderTab.MySpace)`가 `true`를 반환하더라도 `s.screen != ProviderScreen.Home` 조건(`ProviderViewModel.kt:986`)에 걸려 `openSpaceDetail(id)`가 조용히 무시됨.
  - `submitting` 또는 `detailLoading` 중 `showRoot(ProviderTab.MySpace)`가 `false`를 반환할 때도 사용자 안내 없이 무반응.
- **Suggested Fix**:
  - `openSpace` 진입 시 `ProviderTab.MySpace`의 루트(`ProviderScreen.Home`)까지 스택을 정리한 뒤 `openSpaceDetail(id)`를 호출하거나, `openSpaceDetail`에서 홈이 아닐 때 루트로 pop 후 진입하도록 보완.

### [High] 2. 창작자 대화방(`feature-explore`)과 공간 배너·메뉴 노출·전송 가드 동작 차이
- **Location**:
  - `feature-common/src/main/java/com/dasisiheung/android/feature/common/ChatRoomScreen.kt:154-175, 224-235, 362`
  - `feature-explore/src/main/java/com/dasisiheung/android/feature/explore/ChatRoomScreen.kt:164-170, 194-204, 325`
- **Failure Scenario**:
  1. **공간 배너 조건 차이**: `feature-explore:170`은 `data.spaceId != null`이면 배너를 표시하고 클릭 가능하게 하지만, `feature-common:165`는 `spaceId != null && !contextDesc.isNullOrBlank()`일 때만 배너를 표시함. 서버 응답에서 `spaceId`가 있고 `spaceTitle`이 비어 있으면 배너와 공간 이동 경로가 모두 사라짐.
  2. **메뉴 버튼 및 시트 타이틀 차이**: `feature-explore:164`는 `r != null`일 때만 `⋯` 메뉴 버튼을 노출하고 바텀시트 `title = null`을 사용하나, `feature-common:155, 224`는 `conversation == null`일 때도 메뉴 버튼을 노출하고 `title = "대화 메뉴"`를 사용함.
  3. **전송 중 중복 전송 가드 차이**: `feature-common:362`는 `!sending`을 확인하지만 `feature-explore:325`는 `sending` 가드가 없음(공통화 시 참고).
- **Suggested Fix**:
  - 공간 배너 조건을 `spaceId != null` 기준으로 맞추고(`contextDesc.orEmpty()`), 메뉴 버튼 노출/시트 타이틀을 `feature-explore`와 통일할지 UX 기준을 확정.

### [Medium] 3. `openForApplication` / `openForSpace` 반환 객체에 `withBlocked()` 누락 (PLAUSIBLE)
- **Location**: `core-data/src/main/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositories.kt:313-323`
- **Failure Scenario**:
  - `conversations()` (`279줄`)는 `.withBlocked()`를 호출해 `LocalBlockList`의 차단 여부를 채우지만, `openForApplication` (`316줄`)과 `openForSpace` (`322줄`)는 `res.toConversation(today())`만 반환함.
  - 현재 `ChatRoomViewModel.loadConversation()`은 `conversations()`를 다시 조회하므로 화면에서는 가려지지만, `openForApplication`/`openForSpace` 반환값을 직접 참조하는 호출부가 생기면 차단 상태가 `false`로 내려올 수 있음.
- **Suggested Fix**:
  - `openForApplication`과 `openForSpace` 반환에도 `.withBlocked()` 적용.

### [Medium] 4. `conversation` 로드 완료 전/실패 시 차단된 상대에게 입력줄이 노출됨
- **Location**:
  - `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt:161-170, 203-205`
  - `feature-common/src/main/java/com/dasisiheung/android/feature/common/ChatRoomScreen.kt:191, 201`
- **Failure Scenario**:
  - `loadConversation()`과 `loadMessages()`가 병렬 실행되며 `loadConversation()` 실패 시 예외를 무시하고 `_conversation`이 `null`로 남음.
  - 이 상태에서 `conversation?.blocked == true`가 `false`가 되므로, 차단한 상대의 대화방에서도 입력창이 활성화되어 메시지를 보낼 수 있음.
- **Suggested Fix**:
  - `conversation`이 로드되기 전(`conversation == null`)에는 `Composer` 입력/전송을 비활성화하거나, 메시지 목록 로드 완료 후에도 `conversation == null`이면 차단 여부를 확인하지 못했음을 안내.

### [Medium] 5. Debug `FakeChatRepository` 차단 목록이 `FakeSupportRepository`와 분리됨
- **Location**: `core-data/src/debug/java/com/dasisiheung/android/core/data/common/FakeCommonRepositories.kt:108-135`
- **Failure Scenario**:
  - `FakeChatRepository`는 내부 `blockedIds` 세트만 사용하여 `FakeSupportRepository`의 `blockedUsers()` / `unblock()`과 연동되지 않음.
  - Debug 빌드에서 채팅방에서 차단해도 `설정 > 차단한 사용자` 목록에 보이지 않고, 설정에서 차단 해제해도 채팅방에 반영되지 않음.
- **Suggested Fix**:
  - Debug 모듈에서도 공유 fake block store 또는 `LocalBlockList`를 공유하도록 연결.

### [Low] 6. 차단 다이얼로그·안내 문구 비교 및 `LocalBlockList`의 `memberId == 0L` 경계 (PLAUSIBLE)
- **Location**:
  - `feature-common/src/main/java/com/dasisiheung/android/feature/common/ChatRoomScreen.kt:229, 240-245, 343-348, 371`
  - `feature-explore/src/main/java/com/dasisiheung/android/feature/explore/ChatRoomScreen.kt:198, 216-221, 313-317, 334`
  - `core-data/src/main/java/com/dasisiheung/android/core/data/common/LocalBlockList.kt:15`
- **Observations**:
  - 차단 확인 다이얼로그 제목/본문(`"이 사용자를 차단할까요?"`, `"서로 메시지를 보낼 수 없고 상대의 게시글이 보이지 않아요. 설정 > 차단한 사용자에서 풀 수 있어요."`), 차단 완료 토스트(`"차단했어요. 이제 메시지를 받지 않아요"`), 차단 입력줄 문구(`"차단하여 메시지를 주고받을 수 없어요"`), 공간 배너 문구(`"이 공간에 대한 대화"`, `"공간 보기"`)는 `feature-explore`와 완전히 일치함.
  - `LocalBlockList.kt:15`는 `member_${memberId()}`로 계정별 분리를 수행하나, 만약 세션 초기화 직전 등 `memberId() == 0L`인 순간 호출되면 `"member_0"` 키에 기록될 여지가 있음(PLAUSIBLE). `memberId() <= 0L`일 때 쓰기를 거부하는 가드 추가를 권장.
