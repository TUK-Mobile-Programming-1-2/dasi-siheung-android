# PR #32 (integration → main) 병합 준비 QA 리포트

- 작성일: 2026-11-07 (최초 기준 head `9e95822`, 갱신 기준 head `ff6db4a`, 13:24 UTC)
- 대상: PR #32, base main
- 현재 판정: **병합 보류 (잔여 Blocker 1건, 절차 미충족 1건)**
- 범위: CI 결과와 lint 아티팩트 분석, 브랜치 간 커밋 포함 여부 확인. 애플리케이션 코드는 수정하지 않음.
- 독립 리뷰: PR #39에 Codex(GPT)와 Argon이 각각 "수정 후 승인" 판정. 이번 갱신에 두 리뷰의 지적 사항을 반영함.

## 현재 상태 (head `ff6db4a`)

| 항목 | 상태 |
|---|---|
| B1 채팅 알림 권한 | **미해결** (Issue #38, 김예지) |
| B2 release 시연 자격증명 제거 | **해소**: #36이 `b6356cb`로 병합되어 `8c15587`이 integration에 포함됨 |
| integration CI 트리거 | #40(test `d528e32`), #41(integration `ff6db4a`)로 추가됨 |
| Android CI `ff6db4a` | push 42375659770, PR 42375664340 모두 FAILURE. 실패 단계는 lint뿐이고, 오류는 `ChatNotifier.kt:155` 3건(B1)뿐. 단위 테스트는 통과했고, debug·release 빌드는 lint 실패로 건너뜀 |
| PR #32 절차 | Draft 상태, 리뷰 승인 없음 |

## Blocker

### B1. 채팅 알림 `POST_NOTIFICATIONS` 권한 누락 (심각도: High, 미해결)
- 근거: Android CI run `42370986692`, `lint-reports` 아티팩트.
  - app 모듈: 오류 3건, 경고 22건. 전체 모듈 합계는 경고 25건(core-data, core-ui, feature-common 각 1건 추가).
  - 오류 3건은 모두 `app/src/main/java/com/dasisiheung/android/ChatNotifier.kt:155`에 있음.
  - `MissingPermission`: `notify()` 호출 경로에서 권한 확인을 인식하지 못함
  - `MissingPermission`: `POST_NOTIFICATIONS`가 매니페스트에 선언되지 않음
  - `NotificationPermission`: targetSdk 33 이상에서 권한을 보유하지 않음
- 코드 확인:
  - `app/src/main/AndroidManifest.xml`의 `uses-permission`은 `INTERNET`뿐임.
  - 런타임 권한 요청 코드가 없음.
  - `targetSdk = 36`.
  - 파일과 매니페스트는 `9e95822..ff6db4a` 사이에 바뀌지 않음.
- 기대 동작: API 33 이상에서 권한을 허용하면 채팅 알림이 표시됨.
- 실제 동작: 정적 분석으로 추정함. API 33 이상에서는 `canPost()`가 항상 false가 되어 알림이 표시되지 않을 것으로 봄. 런타임 재현은 하지 않음.
- 검증 공백: 기존 실기기 기록(`docs/orchestration/reports/provider/device-followup-2026-11-05.md`)은 Galaxy S10 5G, Android 12/API 31 환경임. 이 기록은 API 33 이상의 권한 동작을 증명하지 않음. 채팅 알림 경로(`canPost()` 분기)를 실제로 실행했다는 기록도 없음.
- 소유: 김예지(user 브랜치, `16cb0df`). common·provider·test 브랜치에는 해당 파일이 없음.
- 조치: Issue #38.

### B2. release 시연 자격증명 제거(#33)가 integration에 없었음 (심각도: High, 보안, **해소됨**)
- 최초 판정(`9e95822` 기준):
  - `git merge-base --is-ancestor 8c15587 origin/integration`의 결과, `8c15587`이 integration에 포함되지 않음.
  - `9e95822..68339f8` 사이 15개 커밋(PR #31·#33·#34·#35)이 integration에 없었음.
- 경과:
  - 시험 병합으로 충돌 없음을 확인함. 로컬 검증 결과 단위 테스트, debug·release 빌드는 통과했고, lint는 B1의 3건만 실패함.
  - 이후 PR #36을 병합함(`b6356cb`).
  - #36에 표시된 녹색 CI는 test head `68339f8`의 push run(42357896308)임. 당시 workflow에는 integration 트리거가 없어 병합 결과는 CI로 검증되지 않았음.
- 현재: `8c15587`이 `ff6db4a`에 포함되어 있음.

## 절차 미충족
- PR #32가 Draft 상태이며 리뷰 승인이 없음(공동 승인 필요).
- 정정: 최초 리포트는 user 브랜치 커밋 `b4cf25f`, `1dcf5f0`을 integration 미반영으로 적었으나 사실이 아님. 두 커밋은 PR #30(`5827661`)으로 이미 integration에 포함되어 있었음. `git log origin/integration..origin/user`의 결과는 비어 있음.

## 통과 항목
- `9e95822`: 크로스 플랫폼 QA 품질 게이트, 백엔드 API 계약 검증, 안드로이드 단위 테스트(8개 모듈) SUCCESS
- 작성 시점 브랜치별 Android CI: test `68339f8`, common `7d6e29b`, provider `a4ed0cb` 모두 SUCCESS

## 참고: 백엔드 CD
- 백엔드 담당자가 알려 온 실패 run을 확인함: `dasi-siheung-backend` run 42156445132, 2026-11-06, main `776462f`.
  - 결과는 **cancelled**.
  - 빌드·테스트는 성공했고, HTTP 시나리오 테스트는 취소됨. 그래서 Cloudtype 배포가 건너뛰어짐.
- 이 실패는 Android CI 실패(lint)와 무관함.
- 다만 해당 커밋이 배포되지 않았을 수 있음. 백엔드 수정 후 재배포되면 API 계약·E2E를 다시 확인해야 함.

## 권장 순서
1. ~~#36 리뷰 후 병합 → integration~~ (완료, `b6356cb`)
2. Issue #38 수정: user → integration PR, API 33 이상 기기나 에뮬레이터 검증 포함
3. integration Android CI에서 lint 오류 0건, debug·release 빌드 통과 확인
4. API 33 이상 환경에서 채팅 알림 기능 재테스트 (test 세션 재검증)
5. 백엔드 재배포 후 API 계약·E2E 재확인
6. #32 Draft 해제 → 공동 승인 → 승인된 병합

## 수행하지 않은 검사
- API 33 이상 기기와 에뮬레이터 런타임 재현 (정적 분석과 코드 확인만 함)
- 채팅 알림 경로의 실기기 실행
- 백엔드 재배포 이후의 API 계약·E2E
- `ff6db4a` 기준 debug·release CI 빌드 (lint 실패로 건너뜀. B2 경과의 로컬 시험 병합 빌드로 대신함)
