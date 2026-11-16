# #87 / #91 제공자 변경 교차 리뷰 — Codex, 2026-11-14

판정: 수정 요청. Critical/High 발견 없음. Medium 1건, Low PLAUSIBLE 1건. 이 리뷰에서는 다른 세션의 소스·테스트·요청 문서를 수정하지 않았다.

## 범위와 근거

- 현재 provider 공유 worktree의 git diff 중 #86을 제외한 ProviderScreens.kt의 RequestsScreen/ReviewScreen, ProviderViewModel.kt의 신청 상세·목록 병합·호스트 진입점, ProviderData.kt의 신청 필드/OfferEntry, RemoteProviderRepository.kt의 신청 매핑, ProviderReviewsUi.kt, ProviderViewModelTest.kt/ProviderRedactionTest.kt, docs/orchestration/requests.md 추가분.
- #88 ProviderHost.kt/채팅·common 변경은 리뷰 대상에서 제외했다. 타 세션의 작성자를 Git만으로 증명할 수 없으므로 발견은 함수와 diff로 귀속한다.
- `gh issue view 87`, `gh issue view 91`, docs/openapi3.yaml의 신청 목록/상세·협상 상태·offers 계약을 읽었다. `docs/openapi3 (1).yaml`은 현재 worktree에 없다.
- 리뷰 시 HEAD: ea4f9e3e360fd0b4ddb50ca96f52647c182a7222. 미커밋 공유 작업이므로 HEAD만으로 전체 검토 소스를 식별할 수 없다. 인접 verification.json의 소스 해시도 참고한다.

## 발견 — 심각도순

### Medium — 협상 차례가 바뀐 뒤 이전 상대의 금액을 ‘보낸 제안 금액’으로 표시할 수 있음

- 위치: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:409` (`withRequests`의 pendingOfferAmount fallback), `ProviderViewModel.kt:416` (차례가 바뀌면 reviewOffer만 제거), `ProviderViewModel.kt:366` (WaitingForProvider일 때만 상세 자동 갱신), `ProviderScreens.kt:509` (r.pendingOfferAmount를 우선 표시).
- 확신: **정적 데이터 흐름으로 확인**. 실서버/기기 재현은 미실행. 현재 단위 검사는 이 표시값을 검증하지 않는다.
- 실패 시나리오: 상세에서 WAITING_PROVIDER, 신청자 제안 90,000원을 읽은 상태에서 다른 제공자 기기가 95,000원으로 역제안한다. 이 기기가 목록을 재조회하면 목록은 WAITING_APPLICANT만 주고 pendingOfferAmount는 주지 않는다. 새 fallback은 이전 90,000원을 보존한다. reviewOffer는 삭제되고 WaitingForApplicant 자동 상세 조회는 없어서 UI가 90,000원을 **제공자가 보낸 제안**으로 표시한다. 이 기기에서 역제안 응답을 잃고 후속 상세 조회도 실패하는 경우에도 같은 이전 금액이 남을 수 있다.
- 영향: 협상 금액과 제안 주체를 잘못 전달한다. 승인/수락의 기존 차례·상세 응답 게이트는 남아 있어 이 발견만으로 잘못된 금액의 서버 수락까지 확인된 것은 아니다.
- 수정 제안: negotiation이 바뀔 때 이전 pendingOfferAmount/상세 제안 스냅샷을 함께 무효화하고, WaitingForApplicant에도 최신 상세를 조회한다. ‘보낸 제안 금액’은 현재 차례와 일치하는 성공한 상세 응답에서만 표시하고 로딩/실패 시 이전 값으로 fallback하지 않는다. 90,000 → 차례 변경 → 95,000 상세 지연/실패 및 역제안 응답 유실 회귀 검사를 추가한다.

### Low — PLAUSIBLE: 읽기 전용 신청 상세의 마지막 내용이 시스템 내비게이션에 가려질 수 있음

- 위치: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:437` (스크롤 본문), `ProviderScreens.kt:539` (처리 상태의 bottom 28dp), `ProviderScreens.kt:554` (Pending에서만 navigationBarsPadding을 가진 하단 행을 그림). 상위 ProviderRoute는 statusBarsPadding만 적용하며 이 화면에 탭 바를 표시하지 않는다.
- 실패 시나리오: 3버튼 시스템 내비게이션처럼 하단 인셋이 큰 기기에서 Approved/Closed 상세의 맨 아래 처리일/사유를 읽는다. Pending 전용 버튼 행이 사라진 뒤 본문에는 시스템 하단 인셋이 없어 마지막 줄 일부가 가려질 가능성이 있다.
- 수정 제안: 읽기 전용 분기의 스크롤 본문에 navigationBarsPadding 또는 동등한 하단 inset spacer를 적용한다. 3버튼/제스처 환경에서 스크롤 끝을 기기로 확인한다.
- 미확인 사항: 이번 리뷰는 기기/스크린샷 검사를 수행하지 않아 실제 가림 여부는 PLAUSIBLE이다.

## ProviderHostTest 두 실패 원인과 최신 상태

이전 #86 검증 로그(`docs/orchestration/development-2026-11-14/issue-86-final-gradle.log`)에는 261개 중 아래 두 실패가 있다.

1. `openRequestForAGoneOrDecidedRequestSaysSo` (`ProviderHostTest.kt:97`): 이미 처리된 r1에 `openRequest`가 false를 반환하고 Requests 루트와 안내를 유지하기를 기대한다.
2. `aLinkBeforeTheFirstLoadStillReportsATrulyMissingOrDecidedRequest` (`ProviderHostTest.kt:163`): 최초 목록 로딩 전에 보류한 처리 완료 신청 링크도 동일하게 거절하기를 기대한다. 과거 실패에는 기대한 안내 대신 null이 기록돼 있다.

원인은 #87이 목록의 Approved/Closed 상세를 허용하기 위해 **공용 `open(Review)`에서 isPending 조건을 제거**했지만, 당시 호스트 openRequest와 보류 링크 처리가 같은 open을 이용했다는 점이다. 처리 완료 링크가 상세로 진입하므로 기존 호스트 계약을 검증하는 두 검사가 실패했다. #86의 내 공간 필터·SpaceInfo 코드는 이 경로를 변경하지 않았다.

**현재 diff에는 후속 수정이 있다:** `ProviderViewModel.kt:599`에서 openRequest에 pending-only 검사를 두고, `ProviderViewModel.kt:322`의 settleDeferredLink가 openRequest를 호출한다. 목록 카드(`ProviderScreens.kt:395`)는 계속 `open(Review)`를 호출하므로 Approved/Closed 읽기 전용 진입과 호스트의 기존 pending-only 계약을 분리한다. 이번 실제 모듈 검사에서 두 테스트 모두 통과했다. 오래된 테스트를 지우거나 기대값을 느슨하게 만들 필요는 없다. 처리 완료 알림의 상세 진입까지 확장할 제품 결정이 생기면 호스트 계약/테스트를 별도로 합의해야 한다.

## 항목별 확인

- 예약 확정·자동 마감 목록: 클릭을 모든 알려진 상태에 열었고, 비대기 상태에서는 승인/거절 행을 숨긴다. 새 `approvedAndClosedRequestsCanBeOpenedAndStayOpenOnReload` 검사 통과. ViewModel의 실제 변경 API 게이트도 isPending을 유지한다.
- 활동 계획서: 상세 plan을 row에 병합하며 전체 보기에서 maxLines를 해제한다. 빈 문자열은 ‘작성된 활동 계획서가 없어요’로 표시한다. 실제 장문 접기/펼치기 및 접근성 레이아웃은 기기 미검증이다.
- 신청 필드: headcount, activityType, listDailyPrice, listTotalPrice, createdAt/decidedAt, statusReason의 매핑과 표시를 확인했다. OfferEntry는 매핑되지만 제공자 제안 내역 UI를 만들었다고 보지는 않는다.
- 후기 빈 화면: 비어 있는 경우 남은 공간의 중앙 Box 안에서 안내문과 새로고침 버튼을 수직 배치한다. 오류·로딩·필터 결과 없음과 구분한다. 스크린샷 미검증이다.
- #91 제공자 상태: 정상 역제안 성공 응답 뒤 WaitingForApplicant 배지/문구가 있다. 위 Medium의 상태 전환 시 금액 출처 문제는 남아 있다.
- requests.md: `docs/orchestration/requests.md:50`부터 기존 offers 경로에 대한 상대방 푸시·알림함·채팅 시스템 메시지 동작 확인을 **제안**으로만 기록한다. 외부 이슈를 만들거나 서버 구현 완료를 주장하지 않아 최신 경계를 준수한다. 푸시 전달/창작자 수락·거절·재제안은 이번 provider 리뷰로 검증된 것이 아니며 #91 전체 완료로 처리하면 안 된다.

## 실행 검증과 한계

- 사용자 허용대로 모듈 테스트 **1회**: `./gradlew :feature-provider:testDebugUnitTest`.
- 결과: **263/263 통과**, 실패/오류/건너뜀 0. ProviderHostTest 17/17(문제의 두 검사 포함), ProviderNegotiationTest 24/24, ProviderReviewsStateTest 17/17, 새 #86 보안 검사도 포함.
- 로그: `docs/orchestration/reviews/provider-issue87-issue86-verification-2026-11-14.log`.
- 앱 전체 빌드·대규모 검사·실서버 변경·기기 조작·integration CI·독립 보안 수락·Git publication은 미실행. 다른 세션 소스는 수정하지 않았다. 위 Medium/Low를 담당 세션에 인계한다.
