# Self Security Review: Issues #87 / #91 Provider Changes (by Antigravity)

- **Reviewer**: Antigravity (Self-Review)
- **Date**: 2026-11-14
- **Scope**: `ProviderData.kt`, `RemoteProviderRepository.kt`, `ProviderViewModel.kt`, `ProviderScreens.kt`, `ProviderReviewsUi.kt`, `ProviderViewModelTest.kt`, `ProviderRedactionTest.kt` (#87 / #91 변경분)

---

## Findings (Ordered by Severity)

### [Medium] 1. 상세 재조회 캐시 조건으로 인한 오래된(stale) 상세 상태 표시 가능성 (수정 완료)
- **Location**: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderViewModel.kt:447, 459-460`
- **Failure Scenario**:
  - `loadReviewPlan(id)`에서 상세 응답의 `plan`을 `state.requests` 항목에 복사하도록 변경하면서, 기존 early-return 조건 `if (row?.plan != null && !row.negotiating && (row.conversationId != null || !_state.value.serverBacked)) return`이 실서버(`serverBacked == true`)에서도 참이 되는 경우가 발생함.
  - 한 번 열었던 신청을 닫았다가 다시 열면 서버에서 신청 상태나 가격 협상 상태가 변경되었더라도 `repo.request(id)` 재조회를 건너뛰어 구 데이터를 표시할 수 있음.
- **Resolution (Fixed)**:
  - `ProviderViewModel.kt:447` 조건을 `if (row?.plan != null && !row.negotiating && !_state.value.serverBacked) return`으로 수정해, 실서버 연결(`serverBacked == true`) 시에는 상세 화면 진입마다 항상 최신 상세를 재조회하도록 보완함.

### [Low] 2. ISO 날짜 문자열 단순 `take(10)` 표시에 대한 형식 방어 미흡
- **Location**: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/ProviderScreens.kt:445, 502`
- **Failure Scenario**:
  - `r.createdAt?.take(10)` 및 `r.decidedAt?.take(10)`는 서버가 `YYYY-MM-DDTHH:mm:ss` 형태를 반환한다는 가정에 의존함. 비표준/짧은 문자열이 오면 잘린 텍스트가 그대로 노출될 수 있음(보안 취약점은 아니며 표시 정합성 수준).
- **Suggested Fix**:
  - 필요 시 `YYYY-MM-DD` 패턴 검증 또는 `LocalDate.parse` / 포맷 헬퍼 적용 검토.

---

## Security Checklist Summary (Verified Clean)

1. **로그 / `toString()` 개인정보 노출**:
   - `OfferEntry` (`ProviderData.kt:66-76`)의 `toString()`은 `OfferEntry(id=$id, side=$proposerSide)`만 반환하며 `proposerName`, `message`를 제외함.
   - `SpaceRequest` (`ProviderData.kt:109`)의 `toString()`도 `id`, `spaceId`, `status`만 반환하며 `headcount`, `activityType`, `plan`, `statusReason`, `offers`를 노출하지 않음.
   - `ProviderRedactionTest`로 검증 완료.
2. **인증·권한 (남의 신청/공간 접근)**:
   - `ProviderViewModel.open(ProviderScreen.Review(id))`는 현재 계정의 `state.requests`에 존재하는 ID만 허용.
   - `loadReviewPlan(id)`는 `check(detail.id == id && detail.spaceId == row?.spaceId)`로 신청/공간 매칭을 검증하며, 401/403 응답 시 `denied()`로 전체 상태를 초기화함.
   - `Approved`/`Closed` 등 이미 처리된 신청은 상세 조회만 허용되며, `ProviderViewModel`(`ask`, `act`, `negotiate`), `ProviderData.approve`, `ReviewScreen`(하단 액션 바 숨김) 모두에서 상태 변경 액션을 차단함.
3. **입력 검증**:
   - #87/#91 변경분에서 신규 사용자 입력 필드는 추가되지 않았으며, 기존 `MAX_REJECT_REASON`, `MAX_OFFER_MESSAGE`, `offerAmountError` 검증이 그대로 유지됨.
4. **URL / 이미지 로딩**:
   - #87/#91 변경분에는 신규 이미지 URL 로딩이 추가되지 않음.
5. **에러 메시지 정보 누출**:
   - 고정된 한국어 안내 문구만 표시하며 서버 예외 스택이나 내부 오류 메시지를 UI에 노출하지 않음.
6. **계정 전환 / 세션 종료 후 상태 유출**:
   - `denied()` 및 `sessionEnded` 수집 시 `requests`, `reviewPlan`, `reviewOffer`, `stack`이 초기화되어 이전 계정의 신청/상세 데이터가 남지 않음.
