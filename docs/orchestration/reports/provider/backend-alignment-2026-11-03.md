# 제공자 백엔드 정렬, 1차 범위 — 2026-11-03

상태: Codex 3차 재검토 ACCEPT_WITH_NOTES (diff sha256 `a8e8371ec5a21d1047ab0e2a93669ed9c83fa6365c766148cf47a70c2449edc3`, 막는 지적 없음. 남은 노트는 문구·탭의 제품 확인, 기기·실서버 미검증). 커밋하지 않음. 근거: `backend-pr-analysis-2026-11-03.md` (backend main `e2d387c642b58670274c67454d6b9ee619a93d69`, 읽기 전용 참고). 구현 중 모델: Claude Opus 5.5(세션 보고 기준). 이 범위는 Sonnet 5.5에서 읽기만 하며 시작했다.

## 파일 사용권 (수정 전에 기록)

작성자: Claude(provider 워크트리 세션), 이 범위의 유일한 작성자. 루트 `/Users/woojin/orca/workspaces/dasi-siheung-android/provider`, 브랜치 `provider`, HEAD `b7f1b89`. 시작 시 다른 provider 작성자는 없었고, 코드 트리는 깨끗했다(앞선 문서 동기화 변경만 미커밋).

| 경로 | 계획한 변경 |
| --- | --- |
| `feature-provider/src/main/kotlin/.../ProviderData.kt` | 서버와 맞춘 공간·신청 상태, 거절 사유 규칙, 단건 결정 계약 |
| `feature-provider/src/main/kotlin/.../ProviderViewModel.kt` | 거절 사유 흐름, 결정 후 재조회 |
| `feature-provider/src/main/kotlin/.../ProviderScreens.kt` | 상태 표시 이름, 신청 탭, 거절 사유 입력 |
| `feature-provider/src/test/kotlin/.../ProviderViewModelTest.kt`, `ProviderNavigationTest.kt` | 새 계약 반영, 새 회귀 테스트 |
| 이 보고서 | 신규 |

## 범위: 열린 결정이 필요 없고 feature-provider 안에서 끝나는 것만

포함: 서버 enum과 맞춘 상태(`SpaceStatus` 6개, `ApplicationStatus` PENDING/APPROVED/REJECTED/CANCELLED/CLOSED)와 명시적 매핑, 모르는 코드 처리. 겹치는 대기 신청은 취소가 아니라 CLOSED(마감)가 된다. 거절은 사유가 필수(공백 아님, 최대 500자)이고, 거절한 신청은 지우지 않고 REJECTED로 남긴다. 승인·거절은 처리한 한 건만 돌려주고, 목록을 다시 읽어 마감된 신청과 숫자를 갱신한다.

제외(열린 결정 또는 다른 소유자): 등록 DTO 필드(설명, 좌표, 소수 면적, 활동 유형, 구조화된 날짜), 업로드와 재개, 네트워크·세션·기본 URL 계층(`core-data`는 공통 소유), 옵션 코드, 가격 협의 UI, 채팅 호스트 연결, 시간대 정책. 실서버 호출을 주장하지 않으며, 저장소는 로컬 모의로 남는다.

커밋, 푸시, 병합, 기기 조작, 다른 워크트리 작업 없음.

## 바뀐 내용 (1차)

- `ProviderData.kt`: `SpaceStatus`가 서버의 6개 상태를 `serverCode`, `fromServer`(모르는 코드 → null), `inReview`와 함께 갖는다. `RequestStatus`는 서버의 5개 상태, `fromServer`, 화면 탭 `tabs` = 검토 전/예약 확정/자동 마감을 갖는다. `SpaceRequest.statusReason` 추가, `agreedPrice`는 일 단가가 아니라 기간 총액임을 문서화. 승인 시 겹치는 대기 신청을 마감(CLOSED)한다. `MAX_REJECT_REASON = 500`과 `rejectReasonError`(공백 제외 기준, 공백 아님·500자 이하) 신규. `ProviderRepository.approve/reject`는 처리한 한 건을 반환하고 `reject(id, reason)`이 된다. 모의 저장소는 거절한 신청을 지우지 않고 공백을 뺀 사유와 함께 REJECTED로 남긴다. "API 계약 없음"이라는 오래된 머리 주석을 교체.
- `ProviderViewModel.kt`: 거절 사유 상태(`rejectReason`, `rejectError`), `editRejectReason`(거절 확인 창 안에서만, 한도 초과 증가는 거부), `confirmReject`는 검증 후 공백을 뺀 사유를 보낸다. 사유가 잘못되면 창이 유지되고 서버를 호출하지 않는다. 서버 응답이 오면 결정을 바로 보여 주고 목록을 다시 읽는다. 거절이 실패하면 사유가 남고, 다른 신청의 검토를 열면 비워진다. 다른 곳에서 처리된 신청의 검토 화면은 새로고침 때 닫힌다("이미 처리된 신청이에요"). 저장된 필터는 보이는 탭만 복원한다(예전 이름 `Confirmed`/`AutoCancelled`는 검토 전으로).
- `ProviderScreens.kt`: 홈 숫자는 `Published`/`inReview` 기준(공개 중단·비공개 공간은 어느 쪽에도 넣지 않음), 신청 탭은 `RequestStatus.tabs`, 겹침 안내 문구는 취소 대신 마감, 거절 창에 사유 입력(`DsTextField`, 오류와 `n / 500` 표시).
- 테스트: `ProviderViewModelTest`/`ProviderNavigationTest`의 상태 이름 변경, 거절 흐름에 사유 입력 추가, 신규 테스트 13개(상태 매핑과 모르는 코드, 겹침 시 CLOSED, 사유 규칙, 잘못된 사유는 서버 미호출, 창 밖 입력 무시, 실패한 거절의 사유 유지, 새 검토는 빈 사유로 시작, 승인 후 재조회, 재조회 실패, 늦은 재조회가 나중 결정을 덮지 않음, 다른 곳에서 처리된 검토 정리, 예전 저장 필터, 보이는 탭만 선택 가능).

## 실제로 실행한 검사 (provider 워크트리에서만)

`./gradlew --no-daemon :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug`: 테스트 89개, 실패 0. 린트 오류 0(경고: ConfigurationScreenWidthHeight, UseKtx, VectorPath, VisibleForTests). 변형 검사: 재조회 리비전 보호를 빼면 `aSlowRefreshAfterOneDecisionCannotOverwriteALaterDecision`이 실패함을 확인했고 원본 복구 후 재실행. 미실행: 기기·에뮬레이터(기기 QA는 Terra 담당), 서버 호출(저장소는 로컬 모의).

## 총괄·사용자에게 남긴 항목

1. 새 화면 문구는 제품 확인이 필요하다: 탭 "자동 마감", 공간 상태 "검수 보류"(ON_HOLD), "공개 중단"(PAUSED), "비공개"(HIDDEN), 신청 상태 "거절", "신청 취소", 거절 창 안내 "사유는 신청자도 볼 수 있어요"(신청자가 신청 상세를 조회할 수 있다는 근거. 알림 동작은 주장하지 않음).
2. 거절·신청 취소 상태에는 아직 탭이 없다(HST-03의 Figma 프레임 없음).
3. 여전히 범위 밖: 등록 DTO 정렬, 업로드·재개, 네트워크·세션 계층(공통 소유 `core-data`), 옵션 코드, 가격 협의, 채팅 연결, 시간대.
4. 수락 전에 이 diff에 대한 Codex 독립 리뷰가 필요하다. 이 범위는 인증·토큰·URI 권한·네트워크를 건드리지 않아 보안 리뷰 대상이 아니다.

## 2차: Codex 리뷰(CHANGES_REQUIRED, `backend-alignment-review-codex-2026-11-03.md`) 지적 수정

리뷰받은 diff sha256 `1c3acb9f3832557e3ccc87cc8c90cc296c738f71a711c7dd67c6bac99fbc4c38` → 수정 diff sha256 `8889c4e7c37af520c65eb4ecd9e34e9b2d00254758eb45327a1c380ea962c91c` (같은 다섯 파일, HEAD `b7f1b89`).

| 지적 | 수정 | 회귀 테스트(변형 검사 완료) |
| --- | --- | --- |
| 1 재조회 실패 시 낡은 행이 남고 복구 수단 없음 | `requestsStale` 상태 추가. `StateBox`가 "신청 목록이 최신이 아닐 수 있어요"와 "다시 불러오기"를 보여 주고 `retryRequests()`를 호출(읽기만 하며 결정은 다시 보내지 않음). 읽기가 반영되면 해제 | `whenTheRefetchFails…`: 낡음 표시, 재시도 후 낡은 형제 검토 닫힘, 형제 CLOSED, 숫자 0, 승인 호출 1회 |
| 2 취소된 재조회가 다음 결정의 잠금을 풂 | 결정의 정리(잠금 해제, 토스트, 검토 닫기)를 `refreshRequests()`보다 먼저 끝내고, 재조회는 그 try 밖에서 실행해 취소가 공용 상태를 건드리지 않음 | `aCancelledRefreshOfOneDecisionCannotUnlockALaterDecision` |
| 3 같은 리비전에서 로드와 재조회의 순서가 없음 | 모든 신청 목록 읽기에 번호표를 붙임. `claimRead`는 시작 후 로컬 변경이 없고 더 늦게 시작한 읽기가 반영되지 않았을 때만 적용. 낡은 실패는 낡음 표시도 토스트 교체도 하지 않음 | `anOlderDecisionRefreshCannotOverwriteANewerLoad`, `anOlderLoadCannotOverwriteANewerRetry`, `anOutdatedRefreshFailureDoesNotMarkANewerListStale` |
| 참고: 원문 길이와 공백 제외 길이 | 공백을 뺀 길이가 500을 넘거나 원문이 1000을 넘을 때 증가를 거부 | `aReasonWithSurroundingSpacesIsAcceptedUpToTheTrimmedLimit` |
| 참고: 모의 저장소가 공백 제거를 가림 | `Spy`가 실제로 받은 사유와 목록 읽기 횟수를 기록 | `rejectNeedsConfirmation`이 공백을 뺀 인자와 읽기 1회 추가를 검사 |

추가: 서버가 거부한 결정(`ApprovalBlockedException`)이면 목록을 다시 읽어, 다른 곳에서 처리·마감된 행을 바로잡는다(`aRefusedDecisionReadsTheListAgain`).

검사: `./gradlew --no-daemon :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug` → 테스트 95개, 실패 0, 린트 오류 0, 빌드 성공. 수정 하나씩 되돌린 변형으로 해당 테스트 실행: 7/7 실패 확인(취소된 재조회의 잠금 해제, 두 경로의 읽기 순서, 낡음 표시, 낡은 실패 보호, 공백 미제거 사유, 거부 시 재조회). 원본은 바이트 단위로 복구 후 재실행. 미실행: 기기·에뮬레이터, 서버 호출(로컬 모의만).

## 3차: Codex 2차 재검토(CHANGES_REQUIRED) 지적 수정

diff sha256 `8889c4e7c37af520c65eb4ecd9e34e9b2d00254758eb45327a1c380ea962c91c` → `a8e8371ec5a21d1047ab0e2a93669ed9c83fa6365c766148cf47a70c2449edc3`.

| 재검토 지적 | 수정 | 회귀 테스트 |
| --- | --- | --- |
| 1 P2 오래된 전체 로드의 신청 읽기 실패가 새로 성공한 읽기를 가림 | `load()`가 공간 실패와 신청 실패를 따로 처리. 신청 실패는 더 새로운 읽기나 변경이 그 읽기를 대체하지 않았을 때만 전체 화면 오류를 띄움(공간 실패는 항상 보고) | `anOlderLoadFailureCannotHideANewerSuccessfulRead`. 현재 시점의 실패는 계속 보이도록 `aCurrentLoadFailureStillShowsTheError` |
| 2 P2 다음 결정 없이 재조회만 취소되면 다시 불러오기 안내 없이 낡은 행이 남음 | `refreshRequests()`가 취소될 때도(아직 최신 읽기일 때만, 토스트 없이) 목록을 낡음으로 표시하고 다시 던짐. 잠금은 건드리지 않음 | `aCancelledRefreshWithNoLaterDecisionStillOffersTheRetry`(낡음 표시, 성공 토스트 유지, 읽기 한 번으로 복구, 승인 1회) |
| 3 P3 원문 길이가 같은 편집으로 공백 제외 길이가 500을 넘음 | 원문 길이와 공백 제외 길이의 증가를 각각 판단 | `replacingPaddingWithTextCannotGrowPastTheTrimmedLimit` |

검사: `:feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug` → 테스트 99개, 실패 0, 린트 오류 0, 빌드 성공. 이어서 `--rerun-tasks`로 테스트·린트를 새로 실행. 변형 검사: 11/11 실패 확인(새 수정 4개와, 구조가 바뀐 코드에 대해 2차 변형 7개 재실행). 원본은 바이트 단위로 복구. 미실행: 기기·에뮬레이터, 서버 호출.

## 4차(2026-11-04): common Codex 전체 재검토 FR-4·FR-5 수정

인계: common writer → provider Claude 구현 담당. 관측 모델 Opus 5.5(`claude-opus-5-5`), effort high(사용자가 `/model`로 설정·확인). 근거 문서(읽기 전용): `common/docs/orchestration/development-2026-11-03/codex-full-recheck.md`의 FR-4, FR-5, provider 판정, Part C. 백엔드 기준은 재검토와 같은 고정 소스 `57ebad8a`의 `dto/space/SpaceRequest.java`, `service/UploadPolicy.java`(common 캐시, 읽기만).

단독 작성 lease: `ProviderData.kt`, `ProviderAttachments.kt`, `ProviderScreens.kt`(등록 입력칸 3곳과 `Field`), `ProviderViewModelTest.kt`, 이 보고서. 기준 HEAD `a192c3f`, 수정 diff sha256 `9371092d0e63736b7a9a477f77b24e481dbc61b325bc611b1d3971527ef717b0`(4파일 +46/−13, 보고서 제외). 커밋하지 않았다.

| 지적 | 수정 |
| --- | --- |
| FR-4 공간명 50자 ≠ title 60자 | `MAX_SPACE_TITLE = 60`. 검사, 입력칸 라벨과 글자 수 표시, 입력 자르기 모두 같은 상수 사용 |
| FR-4 면적이 양의 정수만 받아 33.06을 거절 | `areaSqm` 규칙(`@DecimalMin("1.00") @Digits(6,2)`)대로 정수 6자리·소수 2자리, 1 이상. 입력칸은 숫자와 점을 받고 소수 키패드(`KeyboardType.Decimal`)를 띄움. 빈 값과 규칙 위반은 문구를 나눔 |
| FR-4 요금이 0을 거절하고 1,000만 원 초과를 허용 | `dailyPrice` 규칙(`@PositiveOrZero @Max(10_000_000)`)대로 0~10,000,000 |
| FR-4 폼에 없는 필수 필드 | 화면 추가는 제품 결정이 필요해 코드로 만들지 않았다. `SpaceDraft` KDoc에 원격 매핑 불가 이유를 적었다. description·위도/경도·activityTypes는 폼에 없고, buildingUse는 서버 필수인데 여기선 선택이며, 자유 문자열 기간은 availableDates가 아니다. capacity·비품·협의 여부는 보내지 않고, region은 서버가 좌표로 판정한다 |
| FR-5 "no upload or submit contract exists" | "백엔드에는 등록·사진/증빙 업로드 엔드포인트가 있지만 Android 원격 제출/업로드는 미구현"으로 정정 |
| FR-5 "deployed Swagger" | "pinned backend source UploadPolicy(57ebad8a), 배포 미검증"으로 정정. 사진 10장 주석도 고정 소스 근거로 바꿈. 상수 값(10MB/20MB, MIME)은 그대로 |

TDD: `nameAreaAndPriceFollowTheServerSpaceRequestBounds`를 먼저 추가해 실패를 확인한 뒤 구현했다. 기존 테스트는 고치지 않았다.

검사: `./gradlew --no-daemon :feature-provider:testDebugUnitTest :feature-provider:lintDebug :app:assembleDebug` → 테스트 100개, 실패 0, 린트 오류 0(경고 7, 기존과 같음), 빌드 성공. 변형 검사 5/5 실패 확인(제목 50자 복귀, 면적 정수 검사 복귀, 면적 최소값 제거, 요금 0 거절 복귀, 요금 상한 제거). 원본은 sha256로 바이트 동일 복구를 확인하고 테스트를 다시 통과시켰다.

미실행·한계:
- 기기·에뮬레이터·화면 확인은 하지 않았다. 소수 키패드와 "33.06㎡" 표시는 기기에서 보지 않았다.
- `bounded()`의 복원 자르기는 아직 정수 기준이라, 10자를 넘는 소수 면적이 복원되면 지워진다. 정상 입력 최대가 9자라 입력 경로로는 생기지 않는다.
- `SpaceRequest` DTO, POST 클라이언트, 원격 Repository, multipart 업로드, 쓰기 API, host 연결은 만들지 않았다. 총괄의 별도 작업과 lease가 필요하다. 소개·좌표·활동·날짜 입력의 화면 위치와 문구, 용도 필수 전환은 제품 결정이 필요하다.
- 이 checkout에는 common의 auth/app/core-ui 수정(StartupRoleState, 입력 상한, OnboardingRepository 처리)과 `RemoteProviderSpaces` 읽기 계약이 없다. 이번 검사 통과를 그 수정이 포함됐다는 증거로 쓰면 안 된다.
- 이 diff의 독립 리뷰는 아직 받지 않았다.
