# Notion 백엔드 연동 가이드 확인본

원본: https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec?pvs=204
페이지 최종 수정: 2026-10-22T04:43:34.019Z
수집: 2026-10-22. 읽기 전용 근거이며 원본을 수정하지 않음.

Here is the result of "fetch" for the Page with URL https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec as of 2026-10-22T04:43:34.019Z:
<page url="https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec">
<ancestor-path>
<parent-page url="https://app.notion.com/p/3e453450c35a812b9196ff6d42e5ce41" title="mobile-team-workspace-template"/>
<ancestor-2-page url="https://app.notion.com/p/3e453450c35a81338a42fc19850b045c" title="모바일 팀 프로젝트 협업 워크스페이스 · 빈 템플릿"/>
<ancestor-3-page url="https://app.notion.com/p/3e453450c35a8173b55beec4a7472bee" title="모바일프로그래밍 이관본"/>
</ancestor-path>
<properties>
{"title":"다시, 시흥 · 백엔드 연동 가이드"}
</properties>
<iconMetadata>null</iconMetadata>
<content>
<quote>
앱(Kotlin) · 관리자 웹(React) 담당자를 위한 문서입니다.<br />서버 주소, 연결 방법, API 확인 방법, 변경 사항을 주고받는 방법을 정리했습니다.

작성자: 원종우

작성일 2026-10-22
</quote>

---

## 목차

1. [한눈에 보기](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#1-%ED%95%9C%EB%88%88%EC%97%90-%EB%B3%B4%EA%B8%B0)
2. [서버 운영 정보](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#2-%EC%84%9C%EB%B2%84-%EC%9A%B4%EC%98%81-%EC%A0%95%EB%B3%B4)
3. [공통 규칙](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#3-%EA%B3%B5%ED%86%B5-%EA%B7%9C%EC%B9%99)
4. [앱(Kotlin) 연결하기](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#4-%EC%95%B1kotlin-%EC%97%B0%EA%B2%B0%ED%95%98%EA%B8%B0)
5. [관리자 웹(React) 연결하기](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#5-%EA%B4%80%EB%A6%AC%EC%9E%90-%EC%9B%B9react-%EC%97%B0%EA%B2%B0%ED%95%98%EA%B8%B0)
6. [API 확인하는 방법](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#6-api-%ED%99%95%EC%9D%B8%ED%95%98%EB%8A%94-%EB%B0%A9%EB%B2%95)
7. [API 변경 사항 주고받기](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#7-api-%EB%B3%80%EA%B2%BD-%EC%82%AC%ED%95%AD-%EC%A3%BC%EA%B3%A0%EB%B0%9B%EA%B8%B0)
8. [문제 해결](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#8-%EB%AC%B8%EC%A0%9C-%ED%95%B4%EA%B2%B0)

---

## 1. 한눈에 보기

### 주소

| 용도 | 주소 |
| --- | --- |
| <b>API 기본 주소</b> | <code>https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app</code> |
| Swagger UI (API 문서 · 직접 호출) | [/swagger-ui.html](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/swagger-ui.html) |
| 연결 확인 | [/api/v1/system/ping](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/api/v1/system/ping) |
| 서버 상태 | [/actuator/health](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/actuator/health) |
| 실시간 명세 (JSON · YAML) | [/v3/api-docs](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/v3/api-docs) · [/v3/api-docs.yaml](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/v3/api-docs.yaml) |
| 테스트로 검증된 명세 | [/docs/openapi3.yaml](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/docs/openapi3.yaml) |
| 백엔드 저장소 | <code>TUK-Mobile-Programming-1-2/dasi-siheung-backend</code> |

<b>브라우저로 </b>[<b>연결 확인</b>](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/api/v1/system/ping)<b> 주소를 열어보세요.</b> 아래처럼 나오면 서버가 정상입니다.

```json
{ "success": true, "data": { "status": "OK", "serverTime": "2026-10-22T00:30:00.123+09:00" } }
```

### 구성

```mermaid
flowchart LR
    App["모바일 앱<br/>Kotlin"] -- "HTTPS · JSON" --> API
    Admin["관리자 웹<br/>React"] -- "HTTPS · JSON" --> API
    subgraph Cloudtype ["Cloudtype (서울)"]
        API["백엔드 API<br/>Spring Boot"]
    end
    subgraph Supabase ["Supabase (서울)"]
        DB[("PostgreSQL<br/>+ PostGIS")]
    end
    API --> DB
```

- 앱과 관리자 웹은 <b>백엔드 API만 호출합니다.</b> DB(Supabase)에 직접 접속하지 않습니다.<br />Supabase의 자체 API 기능도 꺼져 있어서 Supabase 키는 필요 없습니다.
- 개발 서버를 따로 띄우지 않고 <b>위 운영 주소 하나로 개발·테스트합니다.</b> 백엔드를 로컬에서 실행할 필요가 없습니다.

---

## 2. 서버 운영 정보

| 상황 | 내용 | 대응 |
| --- | --- | --- |
| <b>하루 한 번 서버 중지</b> | Cloudtype 무료 플랜이라 매일 1회 서버가 멈춥니다 | 응답이 없으면 백엔드 담당에게 알려주세요. 다시 켜면 2\~3분 뒤 정상 |
| <b>새 버전 배포 중</b> | 백엔드 <code>main</code> 브랜치에 변경이 들어가면 자동 재배포되며, 약 3분간 응답이 없습니다 | 배포 전후로 팀 채널에 공지합니다 |
| <b>첫 요청이 느림</b> | 서버가 막 켜진 직후에는 응답이 몇 초 걸릴 수 있습니다 | 요청 제한 시간(timeout)을 넉넉히 (아래 예시 60초) |

---

## 3. 공통 규칙

### 3-1. 요청

| 항목 | 규칙 |
| --- | --- |
| 프로토콜 | HTTPS |
| 경로 | 모든 API는 <code>/api/v1/...</code> 로 시작 |
| 본문 형식 | JSON (<code>Content-Type: application/json</code>), UTF-8 |
| 시각 | ISO-8601 문자열, 서울 시간 (<code>2026-10-22T00:30:00+09:00</code>) |
| 인증 | <code>Authorization: Bearer <토큰></code> 헤더 (로그인 기능 개발 후 적용, 아래 3-4 참고) |

### 3-2. 응답 형식

모든 API가 같은 모양으로 응답합니다. <b><code>success</code></b><b> 로 성공 여부를 먼저 확인하세요.</b>

<b>성공</b>

```json
{
  "success": true,
  "data": { "...": "API마다 다른 실제 데이터" }
}
```

<b>실패</b>

```json
{
  "success": false,
  "error": {
    "code": "INVALID_INPUT",
    "message": "요청 값이 올바르지 않습니다.",
    "fieldErrors": [
      { "field": "name", "reason": "공백일 수 없습니다" }
    ]
  }
}
```

- 값이 없는 항목은 <b>아예 빠집니다.</b> 성공이면 <code>error</code> 가 없고, 실패면 <code>data</code> 가 없습니다. 반환할 데이터가 없는 성공 응답은 <code>{ "success": true }</code> 만 옵니다.
- <code>fieldErrors</code> 는 입력값 검증에 실패했을 때만 옵니다.
- 앱·웹 모델에서는 <code>data</code>, <code>error</code>, <code>fieldErrors</code> 를 <b>없을 수 있는 값(nullable)</b> 으로 선언하세요.
- 나중에 응답에 항목이 <b>추가될 수 있습니다.</b> 모르는 항목은 무시하도록 설정해 두세요. (Gson은 기본으로 무시, kotlinx.serialization은 <code>ignoreUnknownKeys = true</code>)

### 3-3. 오류 코드

화면 분기는 <b><code>error.code</code></b> 로, 사용자에게 보여줄 문구는 <b><code>error.message</code></b> 를 쓰면 됩니다.

| <code>error.code</code> | HTTP 상태 | 언제 | 화면 처리 예시 |
| --- | --- | --- | --- |
| <code>INVALID_INPUT</code> | 400 | 필수값 누락, 형식 오류, 숫자 자리에 문자 등 | <code>fieldErrors</code> 로 해당 입력칸 아래에 사유 표시 |
| <code>UNAUTHORIZED</code> | 401 | 로그인하지 않았거나 토큰 만료 | 로그인 화면으로 이동 |
| <code>FORBIDDEN</code> | 403 | 로그인했지만 권한 없음 (예: 이용자가 관리자 기능 호출) | "권한이 없습니다" 안내 |
| <code>RESOURCE_NOT_FOUND</code> | 404 | 없는 데이터·주소 | "찾을 수 없습니다" 안내 |
| <code>METHOD_NOT_ALLOWED</code> | 405 | GET/POST 등을 잘못 씀 | 개발 중 실수 → 백엔드 담당에게 문의 |
| <code>UNSUPPORTED_MEDIA_TYPE</code> | 415 | JSON이 아닌 본문 전송 | <code>Content-Type: application/json</code> 확인 |
| <code>INTERNAL_SERVER_ERROR</code> | 500 | 서버 오류 | "잠시 후 다시 시도" 안내 + 백엔드 담당에게 제보 |

예약 기간 중복처럼 <b>기능별 오류 코드는 해당 API를 만들 때 이 표에 추가</b>하고 공지합니다.

### 3-4. 인증 (예정)

- 로그인 기능이 생기면 로그인 API가 토큰을 돌려줍니다. 이후 요청에는 <code>Authorization: Bearer <토큰></code> 헤더를 붙입니다.
- 지금 인증 없이 호출할 수 있는 API는 <b>연결 확인(</b><b><code>/api/v1/system/**</code></b><b>)</b> 뿐입니다. 그 외 주소는 401을 응답합니다.
- 역할은 <b>이용자 / 공간 제공자 / 관리자</b> 로 나뉘고, 역할에 맞지 않는 API는 403을 응답합니다.

---

## 4. 앱(Kotlin) 연결하기

Retrofit + Gson 기준 예시입니다. 다른 라이브러리를 써도 [3. 공통 규칙](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#3-%EA%B3%B5%ED%86%B5-%EA%B7%9C%EC%B9%99)만 지키면 됩니다.

### 4-1. 준비

<b><code>AndroidManifest.xml</code></b> — 인터넷 권한

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

<b><code>app/build.gradle.kts</code></b> — 의존성

```kotlin
dependencies {
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0") // 개발 중 요청·응답 로그
}
```

### 4-2. 공통 응답 모델

```kotlin
data class ApiResult<T>(
    val success: Boolean,
    val data: T? = null,
    val error: ErrorResponse? = null,
)

data class ErrorResponse(
    val code: String,
    val message: String,
    val fieldErrors: List<FieldError>? = null,
)

data class FieldError(
    val field: String,
    val reason: String,
)
```

### 4-3. API 클라이언트

```kotlin
object ApiClient {

    // 끝의 / 를 빼면 Retrofit 이 오류를 냅니다
    private const val BASE_URL =
        "<https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/>"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)   // 서버가 막 켜진 직후를 고려
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .build()

    val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
}
```

> 앱을 출시용으로 만들 때는 로그 레벨을 <code>NONE</code> 으로 바꿔 주세요. (토큰이 로그에 남지 않도록)

### 4-4. API 정의와 호출 — 연결 확인 예시

```kotlin
data class PingResponse(
    val status: String,      // "OK"
    val serverTime: String,  // "2026-10-22T00:30:00+09:00"
)

interface SystemApi {
    @GET("api/v1/system/ping")
    suspend fun ping(): Response<ApiResult<PingResponse>>
}

val systemApi: SystemApi = ApiClient.retrofit.create(SystemApi::class.java)
```

실패 응답(4xx·5xx)은 Retrofit이 <code>body()</code> 대신 <code>errorBody()</code> 에 담습니다. 아래 함수 하나로 성공·실패·네트워크 오류를 모두 <code>ApiResult</code> 로 받을 수 있습니다.

```kotlin
private val gson = Gson()
private data class ErrorBody(val error: ErrorResponse?)

private val SERVER_UNAVAILABLE =
    ErrorResponse("SERVER_UNAVAILABLE", "서버가 응답하지 않습니다. 잠시 후 다시 시도해 주세요.")
private val NETWORK_ERROR =
    ErrorResponse("NETWORK_ERROR", "인터넷 연결을 확인해 주세요.")

suspend fun <T> apiCall(request: suspend () -> Response<ApiResult<T>>): ApiResult<T> =
    try {
        val response = request()
        response.body() ?: ApiResult(success = false, error = parseError(response))
    } catch (e: IOException) {
        ApiResult(success = false, error = NETWORK_ERROR)
    }

// 서버가 중지·배포 중이면 JSON 이 아닌 오류 페이지가 올 수 있어 파싱 실패도 처리한다
private fun parseError(response: Response<*>): ErrorResponse =
    runCatching {
        gson.fromJson(response.errorBody()?.charStream(), ErrorBody::class.java)?.error
    }.getOrNull() ?: SERVER_UNAVAILABLE
```

```kotlin
// ViewModel 등에서
viewModelScope.launch {
    val result = apiCall { systemApi.ping() }
    if (result.success) {
        val ping = result.data!!
        // 성공 처리
    } else {
        when (result.error?.code) {
            "UNAUTHORIZED" -> { /* 로그인 화면으로 */ }
            "NETWORK_ERROR", "SERVER_UNAVAILABLE" -> { /* 연결 상태 안내 + 다시 시도 버튼 */ }
            else -> { /* result.error?.message 표시 */ }
        }
    }
}
```

<code>NETWORK_ERROR</code>, <code>SERVER_UNAVAILABLE</code> 은 서버가 보내는 코드가 아니라 <b>앱에서 만든 코드</b>입니다.

---

## 5. 관리자 웹(React) 연결하기

### 5-1. 주소 설정

<b><code>.env.development</code></b> (Vite 기준)

```bash
VITE_API_BASE_URL=https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app
```

### 5-2. 공통 요청 함수

```javascript
// src/api/client.js
const BASE_URL = import.meta.env.VITE_API_BASE_URL;

export class ApiError extends Error {
  constructor(error, status) {
    super(error.message);
    this.code = error.code;
    this.fieldErrors = error.fieldErrors ?? [];
    this.status = status;
  }
}

const NETWORK_ERROR = { code: 'NETWORK_ERROR', message: '인터넷 연결을 확인해 주세요.' };
const SERVER_UNAVAILABLE = {
  code: 'SERVER_UNAVAILABLE',
  message: '서버가 응답하지 않습니다. 잠시 후 다시 시도해 주세요.',
};

export async function api(path, { method = 'GET', body, token } = {}) {
  let response;
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(token && { Authorization: `Bearer ${token}` }),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(NETWORK_ERROR, 0); // 인터넷 끊김, CORS 차단 등
  }

  // 서버가 중지·배포 중이면 JSON 이 아닌 오류 페이지가 올 수 있다
  const result = await response.json().catch(() => null);
  if (!result) {
    throw new ApiError(SERVER_UNAVAILABLE, response.status);
  }
  if (!result.success) {
    throw new ApiError(result.error, response.status);
  }
  return result.data;
}
```

```javascript
// 사용 예시
import { api, ApiError } from './api/client';

try {
  const ping = await api('/api/v1/system/ping');
  console.log(ping.status); // "OK"
} catch (e) {
  if (e instanceof ApiError && e.code === 'UNAUTHORIZED') {
    // 로그인 페이지로 이동
  }
}
```

### 5-3. CORS (브라우저 접근 허용)

브라우저는 허용된 주소에서만 다른 서버의 API를 호출할 수 있습니다. 현재 허용된 주소는 아래와 같습니다.

| 허용 주소 | 용도 |
| --- | --- |
| <code>http://localhost:5173</code> | Vite 개발 서버 기본 포트 |
| <code>http://localhost:3000</code> | CRA · Next.js 개발 서버 기본 포트 |

- 다른 포트를 쓰거나 <b>관리자 웹을 배포해서 주소가 생기면 백엔드 담당에게 알려주세요.</b> 허용 목록에 추가합니다.
- 브라우저 콘솔에 <code>CORS policy</code> 오류가 보이면 거의 이 문제입니다.
- 허용되는 메서드는 <code>GET POST PUT PATCH DELETE</code>, 헤더 제한은 없습니다. 쿠키는 쓰지 않습니다. 인증은 헤더의 토큰으로 합니다.

---

## 6. API 확인하는 방법

### 6-1. Swagger UI — 가장 먼저 보는 곳

[Swagger UI](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/swagger-ui.html) 에서 모든 API의 주소, 요청 값, 응답 모양을 보고 <b>바로 호출해 볼 수 있습니다.</b>

1. 오른쪽 위 <b>명세 선택 상자</b>에서 보고 싶은 명세를 고릅니다. (아래 6-2 참고)
2. API를 펼치고 <b>Try it out</b> → 값 입력 → <b>Execute</b>
3. 아래에 실제 응답과 상태 코드가 나옵니다.
4. 로그인이 필요한 API는 오른쪽 위 <b>Authorize</b> 에 토큰을 넣고 호출합니다. (로그인 기능 개발 후)

### 6-2. 명세가 두 가지인 이유

|  | 실시간 명세 | 테스트로 검증된 명세 |
| --- | --- | --- |
| 주소 | <code>/v3/api-docs</code> | <code>/docs/openapi3.yaml</code> |
| 만들어지는 방식 | 서버 코드에서 자동 생성 | 백엔드 테스트가 <b>실제 응답을 검사</b>한 뒤 생성 |
| 들어 있는 API | 개발된 모든 API | 테스트까지 끝난 API |
| 믿을 수 있는 정도 | 코드와 같음 | 실제 응답과 같다는 것이 보장됨 |
| 추천 용도 | 전체 목록 보기, 코드 자동 생성 | 응답 예시 확인, 화면 개발 기준 |

두 명세에 같은 API가 있으면 내용도 같아야 합니다. 다르면 백엔드 버그이니 알려주세요.

### 6-3. 명세 파일(openapi3.yaml) 활용

명세 파일은 OpenAPI 3 표준 형식이라 여러 도구에서 그대로 쓸 수 있습니다.

| 하고 싶은 것 | 방법 |
| --- | --- |
| <b>Postman 으로 테스트</b> | Postman → Import → Link 에 <code>.../v3/api-docs</code> 주소 붙여넣기 → 모든 API가 요청 목록으로 생성 |
| <b>React 타입 자동 생성 (TypeScript)</b> | <code>npx openapi-typescript <https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/v3/api-docs> -o src/api/schema.d.ts</code> |
| <b>Kotlin 모델 자동 생성</b> | [OpenAPI Generator](https://openapi-generator.tech/) 의 <code>kotlin</code> 생성기에 <code>.../v3/api-docs</code> 지정 (선택 사항, 직접 data class 를 써도 충분) |
| <b>변경 내용 확인</b> | 백엔드 저장소의 <code>src/main/resources/static/docs/openapi3.yaml</code> 변경 이력 (PR 화면) |

### 6-4. 요청 예시 파일 (<code>.http</code>)

백엔드 저장소의 <code>http/</code> 폴더에 API별 <b>요청 예시와 기대 응답</b>이 있습니다.

- IntelliJ / Android Studio 에서 파일을 열고 실행 환경을 <code>prod</code> 로 고르면 운영 서버에 바로 요청할 수 있습니다.
- 각 요청 위 주석에 <b>기대 응답</b>이 적혀 있어 응답 모양을 확인하기 좋습니다.
- 같은 파일을 백엔드 CI 가 매번 실행해서, 적힌 기대값이 실제와 다르면 배포되지 않습니다.

---

## 7. API 변경 사항 주고받기

### 7-1. 백엔드 → 프론트 (새 API · 변경 공지)

새 API가 배포되면 팀 채널에 아래 형식으로 공지합니다.

```txt
[API 추가] 공간 목록 조회
- 경로: GET /api/v1/spaces
- 인증: 필요 없음
- Swagger: (Swagger UI 에서 'Space' 항목)
- 변경 내역: (백엔드 PR 링크)
- 배포: 완료 (2026-10-29 21:00)
```

- 공지가 올라온 시점에는 <b>Swagger, 명세 파일, </b><b><code>.http</code></b><b> 예시가 모두 갱신된 상태</b>입니다.
- PR 링크를 열면 <code>openapi3.yaml</code> 에서 무엇이 추가·변경됐는지 줄 단위로 볼 수 있습니다.

### 7-2. 프론트 → 백엔드 (API 요청)

필요한 API가 있으면 아래 내용을 채워서 백엔드 담당에게 보내주세요. (GitHub 이슈 또는 팀 채널)

```txt
[API 요청] 화면 이름
- 화면: 어떤 화면에서 쓰나요? (Figma 링크 있으면 첨부)
- 필요한 데이터: 화면에 보여줄 항목
- 사용자 동작: 버튼을 누르면 무엇이 저장·변경되나요?
- 필터·정렬·페이지: 필요한 경우
- 응답 예시(선택): 이런 모양이면 좋겠다
- 필요한 날짜:
```

### 7-3. 호환성 약속

- 응답에 <b>항목을 추가</b>하는 것은 공지 없이 할 수 있습니다. 모르는 항목은 무시하도록 설정해 주세요. ([3-2](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#3-2-%EC%9D%91%EB%8B%B5-%ED%98%95%EC%8B%9D) 참고)
- 항목 이름 변경·삭제, 타입 변경처럼 <b>앱·웹이 깨지는 변경은 미리 공지</b>하고, 함께 일정을 맞춘 뒤 반영합니다.
- 큰 구조 변경이 필요하면 기존 <code>/api/v1</code> 은 유지하고 새 경로로 추가합니다.

---

## 8. 문제 해결

| 증상 | 원인 | 해결 |
| --- | --- | --- |
| 아무 응답이 없음 / 시간 초과 | 서버 중지 또는 배포 중 | [연결 확인](https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/api/v1/system/ping) 주소로 확인 → 안 열리면 백엔드 담당에게 연락 |
| 앱에서 <code>UnknownHostException</code> | 기기 인터넷 연결 없음, 또는 <code>INTERNET</code> 권한 누락 | 기기 네트워크와 [4-1](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#4-1-%EC%A4%80%EB%B9%84) 권한 확인 |
| 브라우저 콘솔에 <code>CORS policy</code> | 허용되지 않은 주소에서 호출 | [5-3](https://app.notion.com/p/40053450c35a80feb61fef1bc03642ec#5-3-cors-%EB%B8%8C%EB%9D%BC%EC%9A%B0%EC%A0%80-%EC%A0%91%EA%B7%BC-%ED%97%88%EC%9A%A9) — 쓰는 주소를 백엔드 담당에게 전달 |
| 401 <code>UNAUTHORIZED</code> | 토큰 없음·만료, 또는 아직 인증이 필요한 API | <code>Authorization</code> 헤더 확인, 다시 로그인 |
| 400 <code>INVALID_INPUT</code> | 요청 값 오류 | <code>fieldErrors</code> 의 <code>field</code>·<code>reason</code> 확인, Swagger 의 요청 형식과 비교 |
| 415 <code>UNSUPPORTED_MEDIA_TYPE</code> | <code>Content-Type</code> 누락 | <code>Content-Type: application/json</code> 헤더 추가 |
| 한글이 깨짐 | 응답을 UTF-8이 아닌 방식으로 읽음 | 응답은 항상 UTF-8 입니다. 문자열 변환 설정 확인 |
| 시간이 9시간 차이 남 | 서버 시각을 UTC로 해석 | 시각 문자열 끝의 <code>+09:00</code> 을 포함해 해석 (<code>OffsetDateTime</code> · <code>new Date()</code> 는 자동 처리) |
| 500 <code>INTERNAL_SERVER_ERROR</code> | 백엔드 오류 | <b>요청 주소, 보낸 값, 시각</b>을 함께 백엔드 담당에게 전달 |

---

<b>문의 · 요청 · 장애 제보: 원종우(갠톡 주세요)</b>
</content>
</page>
