# #86 교차 리뷰 (Claude → Codex 변경분) — 2026-11-14

대상: ProviderViewModel(MySpaceFilter, SpaceInfo, loadMySpaceRequestDetails, openSpaceDetail), ProviderScreens(HomeScreen/Stat/SpaceCard), ProviderMySpaceUi.kt, ProviderData(Space.thumbnailUrl, ServerPhoto.url), RemoteProviderRepository 매핑.
읽기 전용 리뷰, 수정 없음.

## 결과: Critical/High 없음

| 심각도 | 위치 | 내용 | 제안 |
| --- | --- | --- | --- |
| Medium | ProviderScreens.kt HomeScreen `LaunchedEffect(state.requests)` | 대기신청 필터가 켜진 동안 신청 목록이 새로고침될 때마다 대기 신청 전부를 하나씩 상세 조회(N회). 목록이 커지면 요청이 몰린다 | 이미 받은 상세는 다시 읽지 않기(id→detail 캐시 유지), 또는 바뀐 id만 조회 |
| Low | ProviderViewModel.openSpaceDetail | `screen == Home`일 때만 열린다. 채팅 배너(#88)에서 `showRoot(MySpace)`가 true여도 위에 다른 화면이 쌓여 있으면 아무 일 없이 끝난다 | 호출 측(#88, ProviderHost.openSpace)에서 처리 — 후속 과제로 기록 |
| Low | SpaceCard 전체 clickable | 카드 안 버튼(수정, 받은 신청 검토, 공개 전환)과 겹친 클릭 영역. Compose에서는 안쪽 버튼이 먼저 받으므로 동작은 정상, TalkBack에서는 카드 동작이 '공간 상세 보기' 하나로 합쳐진다 | 기기 TalkBack 확인 |

## 보안 관점
- ServerPhoto/Space/OfferEntry의 toString에서 URL과 개인 텍스트를 숨김 ✅
- 증빙 서명 링크는 계속 매핑하지 않음(ServerProof) ✅
- 상세 응답의 id·spaceId 일치 확인(`check(...)`) ✅, 401/403이면 `denied()`가 새 상태(mySpaceRequestDetails, spaceInfo)까지 비움 ✅
- 이미지 URL은 기존 `ImageUrls.resolve`를 거침 ✅

## 검증
- 리뷰어가 따로 빌드를 돌리지는 않음. 통합 빌드는 커밋 전 Claude가 한 번에 돌린다.
