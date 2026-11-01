# 다시시흥 Android 프론트 구현·백엔드 연결 지침

> Current source-contract update (2026-10-28): merged backend main now contains auth/member/options contracts. See [the bounded Android assignments](../orchestration/development-2026-10-28/backend-contracts-and-assignments.md) before implementation. The old ping-only source statements below are historical; deployed contracts remain unverified (documented origin returned 404), and existing ID/OTP/password UI policies must not be silently replaced by email auth. Storage is still an unmerged proposal without an upload endpoint.

> Current update (2026-10-26): read ../orchestration/development-2026-10-26/work-plan.md and its current Google Docs snapshot before implementation. The source now confirms the Compose/M3 stack and assigns 02 common screens to Kim Yeji. test is personal and integration is joint. Old Cloudtype OpenAPI and ping URLs below both returned HTTP404 on 2026-10-26; historical connectivity is not current live availability. Admin-web writes are now allowed only for separately assigned web workers in dasi-siheung-web. All other original repository/source boundaries remain in force.

작성·확인: 2026-10-22. 대상: common/provider 개발팀과 test 통합팀.

## 1. 먼저 적용할 결론

Android는 Cloudtype의 HTTPS 백엔드만 호출한다. 현재 실제 연동 가능한 업무 API는 `GET /api/v1/system/ping` 하나다. 공통 네트워크 계층과 연결 진단을 먼저 완성하고, 로그인·공간 등록·신청 처리는 화면 상태와 Repository 인터페이스를 분리해서 준비한다. 업무 API는 배포된 계약이 나온 뒤 Remote 구현으로 연결한다.

이 문서는 **구현 지침**이다. 앱 코드·Gradle 설정·에뮬레이터 구현 완료를 뜻하지 않는다. 현재 확인한 세 Android worktree에는 앱 코드와 Gradle Wrapper가 없다.

### 작업 경계

- 수정은 Android의 배정 worktree 안에서만 한다. common=`dldnwls07/common`, provider=`dldnwls07/provider`, 통합=`test`다. 위치는 [팀 명부](../orchestration/teams.json)를 따른다.
- backend/web/infra/docs 저장소는 읽기 전용 참고다. 해당 저장소의 수정·생성·삭제·Git 변경·빌드·설치·서버 실행을 하지 않는다.
- Notion·Figma 원본도 읽기만 한다. 변경 요청은 Android의 [요청 기록](../orchestration/requests.md)에 남긴다. 자동으로 팀 채널·이슈·댓글을 보내지 않는다.
- user 화면은 다른 개발자 담당이다. user 영역 구현과 main 릴리스 변경은 별도 배정 전 수행하지 않는다.

### 근거와 효력

| 근거 | 용도 | 해석 |
| --- | --- | --- |
| [N1: Notion 백엔드 연동 가이드](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec) §1~4, §6~8 | 주소·응답·오류·운영·연동 절차 | 2026-10-22 내용 확인. 인증은 예정으로 표시됨 |
| [S1: 운영 실시간 명세](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/v3/api-docs) | 현재 배포된 API 목록과 DTO | 2026-10-22 14:08 KST GET 200, paths는 ping 하나 |
| [S2: 테스트 기반 명세](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/docs/openapi3.yaml) | 테스트된 응답 예시 | 같은 시각 GET 200, ping 하나 |
| [S3: 운영 ping](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/api/v1/system/ping) | 실제 연결 증거 | HTTP 200, success=true, status=OK |
| `dasi-siheung-docs/docs/product-scope.md`, `docs/pending-decisions.md` | 채택 범위·보류 정책 | 화면 참고 문서의 기능 전체를 MVP 확정으로 해석하지 않음 |
| `dasi-siheung-docs/design/README.md`, `design/screens/screen-list.md` | Figma 화면군·데이터 요구 참고 | API 경로는 제안/계약 대기 표기가 있음. 이 문서에서 실제 Figma 프레임을 직접 검수하지 않음 |

로컬 근거는 [evidence/](evidence/)에 보존했다. 운영 GET 응답·명세별 수집 시각·HTTP 상태·SHA-256은 `*.receipt.json`에 있다. 확인 시점 이후 계약이 바뀌면 다시 확인한다. 노션 예시와 운영 명세가 다르면 실제 응답 및 백엔드 확인으로 해소하고, 임의로 계약을 바꾸지 않는다.

## 2. 서버 주소와 엔드포인트 연결표

Base URL은 아래 문자열이다. **끝의 `/`는 유지하고 `<`·`>`는 넣지 않는다.** N1 §4-3의 꺾쇠 표기는 코드에 복사하지 않는다.

```text
https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/
```

| 용도 | Method·상대 경로 | 인증 | 앱 연결 방법·현재 상태 |
| --- | --- | --- | --- |
| 연결 진단 | `GET api/v1/system/ping` | 불필요 | `SystemApi.ping()` → `SystemRepository` → 진단 ViewModel. 실제 200 확인 |
| 운영 상태 확인 | `GET actuator/health` | 이번 GET에 토큰 없이 200 | 개발 진단용. `{"status":"UP",...}`로 응답하므로 `ApiEnvelope`로 파싱하지 않음 |
| 전체 API 계약 | `GET v3/api-docs` | 이번 GET에 토큰 없이 200 | 개발자가 명세 확인. 앱 정상 화면에서 반복 호출하지 않음 |
| 테스트된 계약 | `GET docs/openapi3.yaml` | 이번 GET에 토큰 없이 200 | 개발자가 응답 예시와 필수값 확인 |
| Swagger 화면 | `swagger-ui.html` | N1의 문서 주소 | 개발자가 브라우저로 열기. 앱 업무 API로 연결하지 않음. 이번 HTTP 검증 대상은 위 네 URL |

연결 결과는 `base URL + 상대 경로 = https://…cloudtype.app/api/v1/system/ping`이다. Base URL에 `/api/v1/`를 추가하면서 `@GET`에도 `api/v1/`를 쓰면 경로가 중복된다. 공통 원칙은 **Base URL은 호스트 루트, 인터페이스 경로에 `api/v1/…`**다.

### 아직 연결하면 안 되는 영역

| 화면/동작 | 필요한 계약 | 현재 구현 방법 |
| --- | --- | --- |
| OTP 발송·검증 | method/path, 전화번호 형식, TTL·재전송·실패 제한, 검증 토큰 | 폼·상태·Repository 인터페이스만 준비, 실제 발송 미연결 |
| 가입·ID/PW 로그인·OTP 로그인 | 요청/응답·access token·역할·세션 정책 | 모의 SessionRepository. 가짜 토큰으로 운영 API 호출하지 않음 |
| 토큰 갱신·로그아웃·내 정보 | refresh 방식·만료·폐기·사용자 모델 | 경로와 자동 갱신 로직을 추측하지 않음 |
| 내 공간 목록·상세 | 필터·페이지·정렬·소유권·응답 DTO | FakeProviderRepository로 Content/Empty/Error 상태 확인 |
| 공간 등록·수정·검수 제출 | 초안 저장·revision·제출 방식·검증 규칙 | 로컬 폼과 편집 상태. 서버 저장 성공으로 표시하지 않음 |
| 사진·비공개 증빙 업로드 | 업로드 경로/방식·파일 제한·접근권한·완료 확인 | 파일 선택 UI까지. presigned URL·multipart 방식을 임의 확정하지 않음 |
| 받은 신청·승인·거절 | 상태 전이·결정 요청·중복·충돌 코드 | Fake로 상태 검수. 운영 변경 요청 미연결 |
| 공개·숨김·보완 재제출 | 검수/공개 상태 관계·명령·버전 | 실제 확정 계약까지 버튼의 서버 연동 보류 |

**N1 §7-1의 `GET /api/v1/spaces`와 2026-10-29 배포 문구는 공지 양식 예시다.** 이번 명세에 없으므로 구현·배포 완료된 API로 등록하지 않는다. 화면 목록의 `/provider/spaces`, `/media/presigned-url`, `/applications/{id}/decision` 등도 제안이다. 401이 반환된다는 사실만으로 경로의 존재가 증명되지 않는다.

## 3. Android 구조와 브랜치별 책임

아래는 신규 앱에 적용할 **권장 패키지 구조**다. 먼저 단일 app 모듈 안에서 책임을 나누고, 불필요한 Gradle 모듈 분할은 하지 않는다. SDK/JDK/AGP/Kotlin/Compose 및 의존성 버전은 앱 기반을 만들 때 호환성을 확인해 고정한다.

```text
app/src/main/java/<확정할-package>/
  core/network/        ApiEnvelope, ErrorDto, RequestResult, NetworkClient, executeApi
  core/session/        SessionRepository 인터페이스·인증 상태
  core/designsystem/   공용 컴포넌트·테마·토큰
  data/system/         SystemApi, SystemRepository
  feature/common/      인증 화면·공통 진입·진단
  feature/provider/    등록·수정·내 공간·받은 신청·검수 상태
  navigation/          역할별 진입·목적지·세션 만료 처리
```

```mermaid
flowchart LR
  UI[Compose 화면] -->|사용자 이벤트| VM[ViewModel]
  VM --> R[Repository 인터페이스]
  R --> F[Fake 구현: 미배포 기능]
  R --> D[Remote 구현: 계약 확인된 API]
  D --> HTTP[Retrofit / OkHttp]
  HTTP --> API[Cloudtype HTTPS API]
  VM -->|불변 UiState| UI
```

Compose는 HTTP·DTO를 직접 알지 않는다. ViewModel이 Repository를 호출하고 `StateFlow<UiState>`를 노출한다. UI는 수명주기에 맞춰 상태를 구독하고 이벤트를 보낸다. Remote/Fake는 조립 지점에서 교체하며 Compose 안에 가짜 응답 분기를 넣지 않는다. [Android UI 계층 가이드](https://developer.android.com/topic/architecture/ui-layer)를 기준으로 상태와 이벤트를 분리한다.

| 팀 | 소유 작업 | 인계 조건 |
| --- | --- | --- |
| common 개발팀 | 앱 기반·통신 계층·공용 DTO·세션 인터페이스·공용 UI·인증 화면 | ping 실제 연결, 오류 처리 규칙, provider가 쓸 타입/메서드 계약 정리 |
| provider 개발팀 | 제공자 화면·폼·상태·ProviderRepository 및 Fake | 공통 통신 파일을 복제하지 않음. 계약 확정 후 자신의 Remote 구현 연결 |
| test 통합팀 | 공통 기반 동기화·통합 검증·충돌 해결 | 임의 push/merge 없이 PR 통합. Mock 결과와 실제 서버 결과를 구분 |
| Figma 확인팀 | 프레임↔컴포넌트↔상태↔데이터 대응 | frame/node 근거 없는 수치·색상·간격을 확정하지 않음 |
| 문서 확인팀 | 요구사항·정책·API 근거 추적 | 확정/제안/미정, 문서 상충·누락 기록 |
| Notion 확인팀 | N1 변경·신규 API 공지·연동 지침 확인 | 현재 계약·변경 영향 정리, Notion 원본 수정 금지 |

같은 파일은 한 명만 편집한다. common의 통신·DTO·토큰·내비게이션·빌드 파일 변경을 먼저 리뷰하고 provider에 전달한다. DTO를 양쪽 브랜치에서 서로 다르게 만들지 않는다.

## 4. 네트워크 연결 구현 예시

이 절은 N1의 Retrofit+Gson 예시를 앱에서 사용하기 위한 **설계 예시**다. 아직 컴파일·빌드한 코드가 아니다. package/import, DI, Gradle 호환 버전 등 실제 프로젝트 구성은 별도로 필요하다.

### 4-1. 환경·권한

1. Manifest의 manifest 요소 안에 `android.permission.INTERNET`을 선언한다. 런타임 권한 대화상자 대상은 아니다.
2. Base URL은 화면마다 하드코딩하지 않고 BuildConfig/환경 설정 한 군데에서 주입한다. 현재는 N1의 운영 주소 한 곳을 사용한다. `localhost`, `10.0.2.2`, 임의 테스트 도메인으로 바꾸지 않는다.
3. HTTPS 기본 인증서 검증을 유지한다. cleartext 허용·인증서 무시·trust-all 설정을 추가하지 않는다.
4. N1의 `Retrofit 2.11.0`, `converter-gson 2.11.0`, `OkHttp logging 4.12.0`은 문서 예시 버전이다. 최신/최종 채택 버전으로 간주하지 말고 신규 Gradle 구성과 확인한다.
5. N1의 기준 timeout은 connect 30초/read 60초다. 앱은 로딩 중 취소·뒤로 가기·명시적 재시도를 제공한다. 타임아웃을 이유로 변경 요청을 자동 반복하지 않는다.

### 4-2. 공통 응답 모델·HTTP 인터페이스

외부 JSON을 받는 DTO에서는 누락을 안전하게 검출하기 위해 필드를 nullable로 받고, Repository 경계에서 필수값을 검증한다. `data`, `error`, `fieldErrors`는 실제로 생략될 수 있다. Gson은 알 수 없는 추가 필드를 무시한다. 다른 직렬화기를 고르면 같은 동작을 설정한다. N1 §3-2 기준이다.

```kotlin
data class ApiEnvelope<T>(
    val success: Boolean? = null,
    val data: T? = null,
    val error: ApiErrorDto? = null,
)
data class ApiErrorDto(
    val code: String? = null,
    val message: String? = null,
    val fieldErrors: List<FieldErrorDto>? = null,
)
data class FieldErrorDto(val field: String? = null, val reason: String? = null)
data class PingDto(val status: String? = null, val serverTime: String? = null)

interface SystemApi {
    @GET("api/v1/system/ping")
    suspend fun ping(): Response<ApiEnvelope<PingDto>>
}
```

호스트 루트 Base URL로 Retrofit을 한 번 구성하고 `create(SystemApi::class.java)`로 주입한다. GET에는 본문이 없으므로 불필요한 JSON body를 만들지 않는다. JSON body가 있는 API는 계약이 나온 뒤 `@Body` DTO를 사용한다. multipart가 채택되면 converter에 맞겨 boundary를 생성하고 공통 interceptor로 모든 Content-Type을 JSON으로 덮어쓰지 않는다.

### 4-3. 오류·취소·빈 성공 처리

서버 응답 코드와 앱 내부 실패 종류를 구분한다. `NETWORK_ERROR`, `SERVER_UNAVAILABLE`, 아래 `ProtocolFailure`는 서버 업무 오류 코드가 아니다.

```kotlin
sealed interface RequestResult<out T> {
    data class Success<T>(val data: T?) : RequestResult<T>
    data class ServerFailure(
        val httpStatus: Int,
        val code: String?,
        val message: String,
        val fields: List<FieldErrorDto>,
    ) : RequestResult<Nothing>
    data class HttpFailure(val httpStatus: Int) : RequestResult<Nothing>
    data object NetworkFailure : RequestResult<Nothing>
    data object ProtocolFailure : RequestResult<Nothing>
}

private data class ErrorEnvelope(val error: ApiErrorDto? = null)

suspend fun <T> executeApi(
    gson: Gson,
    request: suspend () -> Response<ApiEnvelope<T>>,
): RequestResult<T> = try {
    val response = request()
    if (!response.isSuccessful) {
        // Retrofit의 4xx/5xx JSON은 body()가 아니라 errorBody()에 있다.
        val raw = response.errorBody()?.use { it.string() }
        val error = try {
            gson.fromJson(raw, ErrorEnvelope::class.java)?.error
        } catch (_: JsonParseException) {
            null // 배포 중 HTML/잘못된 JSON도 실패 화면으로 처리
        }
        if (error == null) {
            RequestResult.HttpFailure(response.code())
        } else {
            RequestResult.ServerFailure(
                httpStatus = response.code(),
                code = error.code,
                message = error.message ?: "요청을 처리하지 못했어요.",
                fields = error.fieldErrors.orEmpty(),
            )
        }
    } else {
        val envelope = response.body()
        when {
            envelope?.success == true && envelope.error == null ->
                RequestResult.Success(envelope.data)
            envelope?.success == false && envelope.error != null ->
                RequestResult.ServerFailure(
                    response.code(), envelope.error.code,
                    envelope.error.message ?: "요청을 처리하지 못했어요.",
                    envelope.error.fieldErrors.orEmpty(),
                )
            else -> RequestResult.ProtocolFailure
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (_: JsonParseException) {
    RequestResult.ProtocolFailure
} catch (_: IOException) {
    RequestResult.NetworkFailure
}
```

필요 import: Gson/JsonParseException은 `com.google.gson`, IOException은 `java.io`, CancellationException은 `kotlinx.coroutines`, Response는 `retrofit2`, GET은 `retrofit2.http`다. `data object`는 실제 선택한 Kotlin 버전이 지원해야 한다.

핵심 규칙은 HTTP 성공과 `success`를 모두 확인하고, 취소는 실패 화면으로 바꾸지 않고 다시 던지며, DTO 필수값을 Repository에서 검사하는 것이다. 알 수 없는 프로그래밍 오류까지 `catch (Exception)`으로 숨기지 않는다. [Kotlin 취소 가이드](https://kotlinlang.org/docs/cancellation-and-timeouts.html)를 따른다.

- `{"success":true}`는 데이터 없는 성공으로 허용한다. 모든 API의 성공에 `data!!`를 쓰지 않는다.
- ping은 데이터가 필요한 API이므로 `Success`라도 `data`, `status`, `serverTime`을 검사한다. status가 `OK`이고 offset을 포함한 시각이 파싱될 때 연결 확인 완료로 처리한다. 불완전 응답은 ProtocolFailure다.
- 빈 HTTP 204는 현재 계약에 없다. N1의 데이터 없는 성공은 JSON envelope다. 추후 204가 채택되면 해당 엔드포인트에서만 명시적으로 허용한다.
- HTTP/HTML 실패는 상태를 보존한다. HTTP 상태만 있고 서버 error.code가 없으면 그 코드가 있었다고 꾸미지 않는다.
- N1 예시의 `runCatching`은 파싱 fallback 의도를 설명한다. 네트워크 전체나 suspend 호출을 넓게 감싸 coroutine 취소까지 먹지 않는다.

### 4-4. 인증 연결 준비

N1 §3-4에서 로그인·토큰 발급은 예정이다. 지금 로그인/refresh 경로, 토큰 필드명, 만료 시간, 자동가입 동작을 만들어 운영 서버에 연결하지 않는다.

계약 확정 뒤 SessionRepository가 제공하는 access token이 있는 **보호 API 요청**에만 `Authorization: Bearer <token>`을 붙인다. 토큰이 없으면 헤더 자체를 생략하고 `Bearer null`이나 고정 가짜 토큰을 보내지 않는다. ping 요청에는 토큰이 필요 없다. 세션 저장·복구·폐기는 common팀이 소유한다.

401은 공통 세션 처리 지점에 전달하고 중복 로그인 화면 이동을 방지한다. 로그인 요청의 실패와 보호 요청의 세션 만료는 요청 종류를 구분한다. refresh 계약이 없으므로 401→갱신→재시도 루프를 만들지 않는다. 갱신이 도입되면 단일 갱신과 최대 1회 재시도 정책을 따로 검증한다.

### 4-5. 로그·시간

- N1의 BODY 로그 예시를 그대로 운영에 넣지 않는다. debug는 기본 BASIC 수준 또는 허용된 진단 값만 기록하고 Authorization/Cookie를 가린다. 비밀번호·OTP·증빙·토큰을 body로 남기지 않는다. release는 NONE이다.
- 시각은 `2026-10-22T14:08:07.956470749+09:00`처럼 offset·소수초를 포함할 수 있다. 문자열 끝을 자르거나 9시간을 다시 더하지 않는다. `OffsetDateTime`으로 해석하고 표시할 때 Asia/Seoul로 변환한다. 낮은 minSdk 지원 시 java.time desugaring 여부를 확인한다.
- 앞으로 날짜 전용 필드가 오면 `LocalDate` 의미와 포함/제외 경계를 계약으로 확인한다. 예약 날짜·요금 단위를 프론트에서 임의 확정하지 않는다.

## 5. 화면을 구현하는 방식

### 공통 상태

조회는 `Idle / Loading / Content / Empty / Error`를 구분한다. 쓰기 동작은 기존 폼/목록 상태를 유지하면서 `isSubmitting`을 별도로 둔다. 누르는 동안 중복 제출을 막고 실패해도 작성값을 보존한다. 네트워크 요청은 Compose 본문이 아니라 ViewModel 이벤트 또는 명확한 최초 진입 효과로 시작한다. 재구성마다 요청하지 않는다.

서버 연결 오류는 사용자에게 재시도 동작을 제공한다. N1의 서버 중지·재배포 가능성을 설명하는 문구는 쓸 수 있지만 오류 원인을 확정하지 않는다. 첫 메인 본문은 제품 범위 문서상 빈 화면이므로 ping 결과를 홈의 필수 데이터나 전체 앱 진입 차단 조건으로 만들지 않는다. ping 진단은 개발 기능에 둔다.

| 입력/응답 | 화면 처리 |
| --- | --- |
| HTTP 400 / `INVALID_INPUT` | `fieldErrors.field`를 폼 필드 매핑표로 연결. 해당 칸 아래 reason 표시. 알 수 없는 필드는 공통 오류로 표시 |
| HTTP 401 / `UNAUTHORIZED` | 보호 요청이면 공통 세션 만료 처리. 현재 인증 API 부재와 구분 |
| HTTP 403 / `FORBIDDEN` | 권한 부족 안내. 로그인 무한 반복 금지 |
| HTTP 404 / `RESOURCE_NOT_FOUND` | 대상 없음 안내·목록 복귀. 자동으로 빈 목록 성공으로 바꾸지 않음 |
| HTTP 405 / `METHOD_NOT_ALLOWED` | 경로·HTTP method 개발 오류 확인. 사용자에게 재로그인 요구하지 않음 |
| HTTP 415 / `UNSUPPORTED_MEDIA_TYPE` | 요청 converter/Content-Type 확인. 업로드 프로토콜과 구분 |
| HTTP 500 / `INTERNAL_SERVER_ERROR` | 작성값 유지, 명시적 재시도, 민감정보를 제거한 진단 기록 |
| 네트워크 단절·timeout·HTML 오류 | 연결/서버 응답 오류 UI, 취소·재시도. 업무 성공으로 이동하지 않음 |
| 알 수 없는 error.code/상태 문자열 | 안전한 기본 메시지·원본 코드 보존. 알려진 성공 상태로 자동 변환하지 않음 |

분기는 서버 `error.code`를 우선 사용하되 HTTP 상태도 보존한다. message는 일반 텍스트로 보여주며 명령이나 화면 이동 지시로 해석하지 않는다. 오류 매핑의 기준은 N1 §3-3이다.

### common 화면

인증 화면은 가입·OTP 로그인·ID/PW 로그인 모드를 구분하고 입력값·검증 오류·전송 상태를 분리한다. OTP 길이·만료·재전송 제한을 임의 상수로 확정하지 않는다. 약관·역할·가입 완료·세션 생성은 계약을 확인한 뒤 연결한다. 익명 진입·최초 로그인 강제도 미정이다. 관리자 가입 화면을 추가하지 않는다.

### provider 화면

화면군은 docs의 참고 목록에 따라 준비하되 세부 정책/API는 아래처럼 대기시킨다.

| 화면군 | UI·상태 구현 지침 | Remote 연결 시 필요한 확인 |
| --- | --- | --- |
| 공간 등록 5단계 | 기본정보→시설/비품→일정/요금→자료→검토. 이전/다음 이동과 작성값 유지. 공개 사진/비공개 증빙 구분 | 생성/초안/검수 제출이 하나의 요청인지 별도인지, 필수 필드·파일·실패 재개 방식 |
| 공간 수정·공개 | 편집 초안과 서버 데이터 분리. 공개 토글은 응답 성공 후 확정 | revision/version, 공개 조건, 경합 오류 코드 |
| 내 공간 관리 | 목록·필터·상세 이동·Empty/재시도 | 페이지/정렬/필터 스키마·실제 상태값 |
| 받은 신청 목록·상세 | 요청 내용과 서버 상태 표시. 승인/거절 확인 단계·제출 중 버튼 잠금 | 결정 endpoint·요청 DTO·권한·일정 충돌·중복 제출 처리 |
| 검수 현황·보완 | 검수 상태와 공개 상태를 별도로 표시. 보완 사유와 편집 이동 | 서버 상태 코드·보완 가능 시점·재제출 계약 |

역할 PROVIDER 자체를 공간 제공 권한 증명으로 보지 않는다. 관리자 공간 검수와 제공자의 이용 신청 승인은 다른 상태다. 신청 제출을 예약 확정으로 표시하지 않는다. 서버의 일정 중복 검증을 클라이언트 버튼 잠금으로 대체하지 않는다. 참고 화면의 `409`, `APPROVED`, `PUBLISHED` 등은 이번 운영 명세의 확정 업무 계약이 아니므로 정확한 HTTP/code/enum이 나오기 전에는 UI 초안에만 사용한다.

## 6. API가 추가될 때 연결하는 순서

1. 배포 공지와 Swagger의 **정확한 method/path/operationId**를 확인한다. S1 목록과 S2 테스트 예시를 비교한다. S2에 없는 API는 테스트 기반 명세 확인 대기라고 기록한다.
2. 요청 path/query/body, nullable/required, enum, 날짜·금액·페이지, 인증·역할, 성공·실패 상태, 업로드 방식을 계약표에 기록한다.
3. Figma 화면의 어떤 값이 어떤 DTO 필드인지 매핑한다. 부족한 데이터는 Android requests.md에 API 요청 초안을 쓴다.
4. common팀이 공용 DTO/오류/인증 영향을 리뷰한다. 기능팀은 `Remote…Repository`에 실제 호출·DTO→화면 모델 변환을 구현한다.
5. Fake와 같은 Repository 인터페이스를 지키고 환경 조립에서 Remote로 교체한다. 릴리스에 Fake가 연결되지 않게 확인한다.
6. 허용된 합성 계정/데이터로 단일 화면 여정을 확인한다. 등록·승인 같은 변경 API는 계약·대상 데이터가 준비되기 전 운영에 시험 호출하지 않는다.
7. 실패·취소·느린 응답·세션 만료·뒤로 가기·중복 탭을 확인하고 결과를 남긴다. 모의 성공과 실서버 성공은 다른 검증 결과로 기록한다.

업무 계약표 템플릿:

```text
화면/Figma node:
동작·Repository 메서드:
Method·정확한 path:
인증·허용 역할:
Path/query/body 및 필수/nullable:
성공 HTTP·envelope·필수 data:
실패 HTTP·error.code·fieldErrors:
페이지/정렬·시간·금액 단위:
중복 제출·version·재시도 정책:
명세 URL·확인일·배포/PR 근거:
현재 상태: 제안 / 배포명세 확인 / 테스트명세 확인 / 실서버 연결 확인
```

현재 OpenAPI 둘은 버전(3.1.0/3.0.1), operationId(`ping`/`system-ping`), 필수값 표기·스키마 이름이 다르다. HTTP 경로와 주요 성공 payload는 일치한다. 문서 형식 차이만으로 계약이 완전히 동일하다고 주장하거나 업무 API를 자동 생성하지 않는다. 실시간 명세의 security scheme 존재도 로그인 API 구현의 증거가 아니다.

## 7. 구현 순서와 완료 조건

| 순서 | 작업 | 완료 증거 |
| --- | --- | --- |
| 1 | Android 앱 기반과 호환 SDK/JDK/AGP/Gradle/Compose 결정 | 실제 프로젝트 파일·고정 버전·실행 가능한 검사 명령 |
| 2 | common 네트워크 모델·오류 분류·SystemApi·Repository | 정상/오류/취소/데이터 없는 성공의 검증 결과 |
| 3 | 기기/에뮬레이터에서 연결 진단 | 실제 앱에서 ping 200·OK·offset 시각 표시, 민감정보 없는 증거 |
| 4 | common/provider 화면 상태와 Fake | Loading/Content/Empty/Error/Submitting 스크린샷·입력 유지 |
| 5 | 인증/업무 API 계약 확보 후 Remote 전환 | endpoint 계약표와 실제 요청·응답에 따른 상태 변화 |
| 6 | test 통합·회귀 확인 | common/provider 공유 파일 충돌 해소, 실제 Gradle 검사와 화면 여정 |

최소 통신 검증 항목: ping 성공, 누락 data, `{"success":true}` 빈 성공, 400 fieldErrors, 401/403 분리, errorBody 없는 HTTP 오류, HTML 5xx, 추가 JSON 필드, 잘못된 JSON, 오프라인·timeout, coroutine 취소, 중복 탭 억제. 현재 업무 API가 없으므로 테스트 서버를 대신 만들어 통과했다고 보고하지 않는다.

지금 수행한 검증은 **개발 머신에서 네 URL의 읽기 전용 GET과 문서/명세 비교**다. Android 앱 빌드·에뮬레이터 호출·로그인·파일 업로드·공간 등록·승인 연결은 아직 수행하지 않았다.

## 8. 지금 남은 결정·요청

1. 신규 Android 빌드 환경·패키지명·DI/직렬화기 확정.
2. 인증 전체 method/path와 세션 계약, OTP/ID/PW/가입 정책.
3. provider 데이터·초안·검수·공개·신청 결정·업로드 계약 및 상태/충돌/중복 정책.
4. 참고 문서 간 디자인 선택 충돌 해소. design/README는 v2 다크·3탭을 제시하지만 product-scope/pending-decisions는 디자인·탭 선택을 미정으로 둔다. 최종 화면 구현 시 승인된 Figma frame과 범위를 확인하고 정책으로 임의 승격하지 않는다.
5. 날짜 경계·요금 단위·필터·페이지·사진/증빙 권한, 합성 테스트 계정/데이터.

이 요청들은 Android 내부 기록만 생성한다. 백엔드·문서 저장소나 Notion/Figma를 수정하지 않는다.

## Current backend source reference (2026-10-23)

Read `backend-reference.md` and `backend-reference.json` for the pinned, read-only GitHub main snapshot. Source inspection still finds only GET /api/v1/system/ping; this does not replace a live deployment check. Do not execute backend build/test/service commands.
