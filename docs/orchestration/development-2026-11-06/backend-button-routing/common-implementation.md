# 내 신고 내역 서버 연결 (common) — 2026-11-06

Task `task_5ac0374b4b4e`. 기준 HEAD `1276156f7e2fd5ba7b3770bc7c54b160050bd636`, 브랜치 `common`, 시작 시 작업 트리 깨끗함. 커밋·푸시 없음.

## 버튼 경로는 이미 연결돼 있었음
설정 → "내 신고 내역" → `CommonRoutes.MY_REPORTS` → `MyReportsScreen` → `MyReportsViewModel` → `SupportRepository.myReports()`는 이미 이어져 있었다.
끊겨 있던 곳은 릴리스 `RemoteSupportRepository.myReports()`가 `PendingBackendException`을 던지던 한 줄뿐이다. 릴리스 DI(`app/src/release/.../CommonDataModule.kt`)는 이미 `RemoteSupportRepository`를 바인딩한다.

## 서버 계약 (소스 확인, 배포 확인 아님)
백엔드 PR 50, merge `05670bc2ae525ce311cef240489183f813bdb6c3`. GitHub 읽기 API로 `ReportController`, `MyReportResponse`, `ReportService.getMyReports`를 읽음(백엔드 체크아웃은 건드리지 않음).
- `GET /api/v1/members/me/reports?status=&page=&size=`, 로그인한 본인의 신고만, 최신순(createdAt, id 내림차순), `ApiResult<PageResponse<MyReportResponse>>`.
- 필드: id, targetType, targetId, targetSummary(대상이 지워지면 null), reason, detail, status(PENDING/RESOLVED/DISMISSED), photoCount, createdAt, resolvedAt(처리 전 null). 관리자 메모·처리 내용·사진 주소는 오지 않는다.
- 라이브 `/v3/api-docs`는 이번 작업에서 읽지 않았다. 소스 확인이지 배포 통과가 아니다.

## 구현
- `RemoteReports.kt`: `MyReportResponse`(열거형은 문자열로 받아 새 값에도 파싱이 깨지지 않음, `toString`은 id·status·photoCount만), `RemoteReportsApi.mine(...)`, `RemoteReports.mine(...)`.
- `RemoteCommonRepositories.kt`: `myReports()` = 현재 신원 확인 → `completeList`(기존 페이지 읽기: 100개씩, 최대 50쪽, 페이지 번호 불일치·실패 시 전체 실패) → `calls.read`(401이면 토큰 갱신 후 한 번 재전송, 읽기 전용) → 읽는 동안 신원이 바뀌면 `StaleSessionException` → id 중복 제거 → 화면 모델로 변환. 로컬 캐시·픽스처·fallback 없음.
- 변환: PENDING→검토 중, RESOLVED→처리 완료, DISMISSED→기각(서버 라벨), 그 밖의 값은 `UNKNOWN`(배지 없음). 제목은 "대상 종류 · 대상 요약"(요약이 null이면 "삭제된 대상"), 아래 줄은 "사유 · 상태 문장"으로 서버가 준 것만 쓴다(조치 내용을 만들어 내지 않음).
- `CommonModels.kt`: `ReportStatus`에 `DISMISSED`, `UNKNOWN` 추가(기존 두 값과 라벨은 그대로), `MyReport.toString`은 제목(사람 이름 가능)을 싣지 않는다.
- `CommonViewModels.kt`: `MyReportsViewModel.reload()` 추가(생성 시 호출).
- `SupportScreens.kt`: 실패 화면에 "다시 시도" 버튼(내 신고 내역만), 라벨이 빈 상태는 배지를 그리지 않음. 다른 화면은 그대로.
- 상태 필터는 현재 UI에 없어 쓰지 않는다(`status` 쿼리는 API에만 있음).

## 테스트 (이 worktree, 로컬 캐시)
- 새 `RemoteMyReportsTest`(MockWebServer, 실제 `ServerSession`): 메서드·경로·쿼리·Bearer 정확히 확인, 전체 상태 매핑, null 대상, 알 수 없는 값, 실제 빈 목록, 여러 쪽+중복 제거, 뒤쪽 페이지 실패, 페이지 번호 불일치, 401→갱신→재전송, 400/403/404/500, 로그아웃 상태에서 요청 없음, 읽는 도중 로그아웃 시 폐기, 개인 텍스트가 `toString`에 없음.
- 새 `MyReportsViewModelTest`: 목록, 실제 빈 목록(=Loaded), 실패 후 재시도, 취소는 실패가 아님, 상태 라벨.
- 기존 `RemoteCommonRepositoriesTest` 한 줄 변경: `myReports()`가 `PendingBackendException`을 던진다는 단언 한 줄을 주석으로 바꿨다. 이 동작을 바꾸는 것이 이번 작업이다. 나머지 단언은 그대로.
- 전체 실행(`test assembleDebug lintDebug hiltJavaCompileRelease --rerun-tasks`): BUILD SUCCESSFUL. 케이스 수: feature-common 64, app 40, core-ui 2, feature-auth 36, core-data 224(skip 1), feature-provider 205, 실패 0. lint 오류 0, 경고 14. `git diff --check` 깨끗.

## 변경 파일과 해시 (sha256)
| 파일 | sha256 |
| --- | --- |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/CommonModels.kt` | `92ca145e65cc2b66fb5bcab16c3b1adc541418af166ae6fc1108443d44a31637` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositories.kt` | `0b24915f29ea184045c90d2c9a8797ace5bfea9c7517a0320c4be3f8143d9ffb` |
| `core-data/src/main/java/com/dasisiheung/android/core/data/remote/RemoteReports.kt` | `b4b57c00278eef20cffe4b8de75964f5af7c852ad185d4405855385d26e51824` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteCommonRepositoriesTest.kt` | `46600b52bbdd364bf812efac0d82c8b477f7e7a85f17b0801f351401e1fd020c` |
| `core-data/src/test/java/com/dasisiheung/android/core/data/common/RemoteMyReportsTest.kt` | `e5819f3786d01986fef841ae6b2474e37c0e8e5fda73680d8b7d390689543bb1` |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/CommonViewModels.kt` | `b755e3def75bb77b3d89827b0b1bd511effabd97394711d54e7519c0667c2715` |
| `feature-common/src/main/java/com/dasisiheung/android/feature/common/SupportScreens.kt` | `59cbc6267acee5f1f5b755ae4d47db4efb609979a23ef1144a68ad28ee3a1095` |
| `feature-common/src/test/java/com/dasisiheung/android/feature/common/MyReportsViewModelTest.kt` | `c9cf2ce100d027587ced4c215092f6edd2b8d722c76181e898bda87b3aa14b58` |

## 확인하지 않은 것
- 실서버·실계정 통합, 라이브 `/v3/api-docs`, 기기·에뮬레이터, 변이(mutation) 확인. 이 테스트는 모의 서버이며 라이브 통과가 아니다.
- 상태 필터 UI, 신고 내역 상세 화면은 없다(서버가 상세를 주지 않음).

## 남은 의존성·후속
- PR 50의 탈퇴 409 `WITHDRAWAL_BLOCKED_BY_APPLICATION`, 커뮤니티 `contentPreview`, 사진 API는 이번 범위가 아니다. 탈퇴 409는 `RemoteAccountRepository.withdraw`가 지금은 `Unavailable`로 처리한다.
- 사용자(김예지) 화면, 설정·채팅·캐시 구현은 건드리지 않았다.
