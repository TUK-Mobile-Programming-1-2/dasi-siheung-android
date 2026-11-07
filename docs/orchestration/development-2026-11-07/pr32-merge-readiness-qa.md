# PR #32 (integration → main) 병합 준비 QA 리포트

- 작성일: 2026-11-07
- 대상: PR #32 head `9e95822` (integration), base main
- 판정: **병합 보류 (Blocker 2건, 절차 미충족 2건)**
- 범위: CI 결과와 lint 아티팩트 분석, 브랜치 간 커밋 포함 여부 확인. 애플리케이션 코드 수정 없음.

## Blocker

### B1. 채팅 알림 `POST_NOTIFICATIONS` 권한 누락 (심각도: High)
- 근거: Android CI run `42370986692`, `lint-reports` 아티팩트. Lint 오류 3건, 경고 22건이며 오류는 모두 `app/src/main/java/com/dasisiheung/android/ChatNotifier.kt:155`에 있음.
  - `MissingPermission`: `notify()` 호출 경로에서 권한 확인을 인식하지 못함
  - `MissingPermission`: `POST_NOTIFICATIONS`가 매니페스트에 선언되지 않음
  - `NotificationPermission`: targetSdk 33 이상에서 권한 미보유
- 코드 확인: `app/src/main/AndroidManifest.xml`의 `uses-permission`은 `INTERNET`뿐이고, 런타임 권한 요청 코드가 없음. `targetSdk = 36`.
- 기대 동작: API 33 이상에서 권한을 허용하면 채팅 알림이 표시됨.
- 실제 동작(정적 분석 추정): API 33 이상에서는 `canPost()`가 항상 false가 되어 알림이 아무 오류 없이 표시되지 않음.
- 검증 공백: 실기기 Galaxy S10 5G는 Android 12까지 지원되므로 `SDK_INT < 33` 분기만 확인됨.
- 소유: 김예지 (user 브랜치, `16cb0df`). common·provider·test 브랜치에는 해당 파일이 없음.
- 조치: Issue #38.

### B2. release 시연 자격증명 제거(#33)가 integration에 없음 (심각도: High, 보안)
- 근거: `git merge-base --is-ancestor 8c15587 origin/integration` 결과 미포함. PR #33·#34·#35, 즉 `origin/integration..origin/test` 사이 15개 커밋이 integration에 아직 없음.
- 영향: 지금 #32를 병합하면 main 기준 release 산출물에 시연 계정 선택기와 자격증명이 남은 상태가 됨.
- 조치: PR #36(test → integration)을 독립 리뷰한 뒤 승인된 병합 조작으로 먼저 반영. #36의 Android CI는 SUCCESS, mergeable 상태.

## 절차 미충족
- PR #32가 Draft 상태이며 `reviewDecision`이 비어 있음 (공동 승인 없음).
- user 브랜치에 integration 미반영 커밋이 있음 (`b4cf25f`, `1dcf5f0`). MVP v1 범위에 넣을지 결정 필요.

## 통과 항목 (head `9e95822`)
- 크로스 플랫폼 QA 품질 게이트, 백엔드 API 계약 검증, 안드로이드 단위 테스트(8개 모듈): SUCCESS
- 브랜치별 최신 Android CI: test `68339f8`, common `7d6e29b`, provider `a4ed0cb` 모두 SUCCESS

## 권장 순서
1. #36 리뷰 후 병합 → integration
2. Issue #38 수정 (user → integration PR, API 33 이상 실기기나 에뮬레이터 검증 포함)
3. integration Android CI 재실행으로 lint 오류 0건 확인
4. API 33 이상 환경에서 채팅 알림 기능 재테스트 (test 세션 재검증)
5. #32 Draft 해제 → 공동 승인 → 승인된 병합

## 수행하지 않은 검사
- API 33 이상 기기와 에뮬레이터 런타임 재현 (정적 분석과 코드 확인만 함)
- 로컬 `lintDebug` 재실행 (CI 아티팩트로 대체)
- #36 병합 후 integration 상태의 lint와 테스트
