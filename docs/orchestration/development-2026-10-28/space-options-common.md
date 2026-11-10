# 공간 등록 선택지 — common 인계

소유자: common Codex 단독 작성. 사용자 추가 배정에 따라 `OptionsTest.kt` 및 이 보고서만 수정한다. 기존 이메일 인증 작업을 보존하고, OptionsReader/OptionsRepository의 충분한 기존 계약을 사용하여 별도 facade·클라이언트를 추가하지 않는다. core-data 외 소스, 다른 worktree 및 원본 문서는 수정하지 않는다.

## Provider/host 매핑 계약

패키지: `com.dasisiheung.android.core.data`. `OptionsReader.get(forceRefresh = false): ApiResult<Options>`를 주입받아 읽는다. `OptionsRepository`는 기존 `OptionsApi`의 public `GET /api/v1/options` 한 개를 사용한다. 앱/host 조립은 추후 담당자가 수행하며 현재 제공자 실연결은 하지 않았다.

| 등록 입력 | 읽을 목록 | 표시 | 초안에서 유지할 값 |
| --- | --- | --- | --- |
| 지역 | `Options.regions` | `OptionChoice.label` | 선택한 `OptionChoice.code` |
| 보유 시설 | `Options.facilities` | `OptionChoice.label` | 선택한 각 `OptionChoice.code` |
| 건축물 용도 | `Options.buildingUses` | `OptionChoice.label` | 선택한 `OptionChoice.code` |

시설 코드는 Equip의 비용·제공 여부 enum과 별개다. code를 enum ordinal이나 label로 바꾸지 않는다. 다른 옵션 그룹은 이 등록 슬라이스에서 사용하지 않는다. 서버 응답의 코드·라벨·순서를 그대로 사용하고 임의 지역·시설 기본값, 상권 테마 추천이나 미확정 제출 API를 만들지 않는다. 실제 선택의 필수성/개수 및 제출 DTO는 공간 API 계약 확정 전 UI 초안 규칙이다.

## 조회·재시도·빈 목록·취소

- 성공 데이터는 같은 repository 인스턴스 메모리에 저장한다. 정상 시간 경과 1시간 미만의 `get()`은 캐시를 반환하고, 정확히 1시간이 되거나 시간이 역행하면 다시 조회한다. 영속 캐시나 전역 singleton 바인딩은 추가하지 않는다.
- 사용자 명시적 재시도는 `get(forceRefresh = true)`를 사용한다. 강제 재조회 실패는 `Failure`를 반환하며 최신인 캐시를 성공처럼 덮어쓰지 않는다. 이후 일반 `get()`은 아직 유효한 이전 캐시를 쓸 수 있다. 이미 만료된 캐시는 실패 시 성공으로 제공하지 않는다.
- `Failure`는 HTTP status·error code를 보존하는 기존 ApiResult 계약이다. 등록 초안·기존 선택을 지우지 말고 읽기 실패와 재시도 UI를 표시한다. 자동 반복/제출은 하지 않는다.
- 세 그룹은 독립적이다. 빈 목록은 유효한 성공 데이터이며 해당 선택지가 없음을 표시한다. null data나 누락된 필수 그룹은 프로토콜 실패이며 캐시하지 않는다. 빈 목록을 임의 상수로 채우지 않는다.
- 취소는 CancellationException으로 전파하고 오류 배너로 변환하지 않는다. 취소된 미완료 조회는 새 데이터로 캐시하지 않으며 잠금이 해제되어 다음 조회를 재시도할 수 있다. 동시 일반 조회는 mutex로 직렬화되어 첫 성공을 캐시로 공유한다.
- 선택 코드가 나중 응답에서 사라져도 다른 코드로 자동 교체하지 않는다. 초안을 유지하고 선택 재확인을 요구한다. 이 행동의 provider UI 구현·실행은 이 작업 범위 밖이다.

## 출처와 검증 한계

옵션은 backend main `ec8b4a7619a70df70a6d57d3bfa068168c01e5ce`의 소스 계약에 근거한다. 배포 가용성, 실제 저장/제출, provider 화면 연결은 미확인이다. 독립 리뷰의 이전 스냅샷과 보고서는 변경하지 않는다.

## 실행 결과

동일 common worktree 명령 `:core-data:testDebugUnitTest :feature-auth:testDebugUnitTest :app:assembleDebug`를 worktree `.cache`에 캐시/출력을 고정하여 offline 실행했고 BUILD SUCCESSFUL이었다. core-data 29개 중28개 통과·실패0·기존 liveLocalBackend 1개 skip; OptionsTest 5개 전부 통과다. Auth 관련 작업은 별도 common-codex-report.md에 기록되어 보존된다.

옵션 fixture 검사는 TTL 경계와 실패 재시도, 강제 갱신 실패 후 아직 유효한 캐시 유지, 명시적 재조회 교체, null data 미캐시, 빈 그룹 성공, 취소 전파와 잠금 해제, 동시 요청 공유 및 시계 역행 시 재조회다. `git diff --check` 성공. APK 조립 성공은 provider host 연결이나 실제 옵션 서버 배포의 검증이 아니다. 에뮬레이터/스크린샷·실서버·등록 제출 검사는 미실행이다. 런타임 소스·독립 리뷰 증거·Gradle은 변경하지 않았다.

OptionsTest.kt SHA-256: `0ffa7b1de27e5a420e5689798fc16506ca4e2eca12f87bc227d876d01f6cf651`.
