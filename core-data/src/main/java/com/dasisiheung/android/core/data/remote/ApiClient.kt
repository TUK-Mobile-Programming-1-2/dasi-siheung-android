package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.SessionAuthInterceptor
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 서버 JSON 해석 규칙: 모르는 필드는 무시하고, 비어 있는 값은 기본값으로 채운다. */
val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = true
}

private const val JSON_TYPE = "application/json; charset=UTF-8"

/** 서버가 알려 준 오류. [code]는 서버 오류 코드, [fieldErrors]는 입력칸별 이유다. */
class ApiException(
    val httpStatus: Int,
    val code: String?,
    override val message: String,
    val fieldErrors: List<FieldErrorDto> = emptyList(),
) : Exception(message)

/** 응답 포장([ApiResult])을 벗기고 오류를 [ApiException]으로 바꾼다. 네트워크 끊김은 [IOException] 그대로 던진다. */
object ApiCall {
    suspend fun <T> call(block: suspend () -> ApiResult<T>): T =
        unwrap(execute(block)) ?: throw ApiException(200, null, "서버 응답에 데이터가 없어요.")

    /** 데이터가 필요 없는 요청(삭제·로그아웃 등). */
    suspend fun callUnit(block: suspend () -> VoidResult) {
        execute(block)
    }

    private suspend fun <T> execute(block: suspend () -> ApiResult<T>): ApiResult<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        throw e.toApiException()
    } catch (e: SerializationException) {
        throw ApiException(200, null, "서버 응답을 읽지 못했어요.")
    }

    private fun <T> unwrap(result: ApiResult<T>): T? {
        if (!result.success) {
            val err = result.error
            throw ApiException(200, err?.code, err?.message ?: "요청을 처리하지 못했어요.", err?.fieldErrors.orEmpty())
        }
        return result.data
    }

    private fun HttpException.toApiException(): ApiException {
        val err = runCatching {
            ApiJson.decodeFromString<ApiResult<kotlinx.serialization.json.JsonElement>>(response()?.errorBody()?.string().orEmpty()).error
        }.getOrNull()
        return ApiException(code(), err?.code, err?.message ?: message(), err?.fieldErrors.orEmpty())
    }
}

/**
 * 서버가 주는 사진 주소를 그릴 수 있는 주소로 바꾼다.
 * `https://…`이면 그대로, `/files/a.jpg`처럼 경로만 오면 서버 주소를 앞에 붙인다.
 */
object ImageUrls {
    @Volatile
    var baseUrl: String = ""

    fun resolve(url: String?): String? {
        val u = url?.trim().orEmpty()
        return when {
            u.isEmpty() -> null
            u.startsWith("http://") || u.startsWith("https://") -> u
            else -> baseUrl.trimEnd('/') + "/" + u.trimStart('/')
        }
    }
}

object ApiClient {
    /** [baseUrl]은 `https://서버주소` 형태(끝에 `/` 없음). */
    fun create(baseUrl: String, calls: AuthorizedCalls): DasiApi {
        ImageUrls.baseUrl = baseUrl
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            // 연결·읽기가 각각 제때여도 서버가 조금씩 응답하면 끝나지 않으므로 호출 전체에도 상한을 둔다(401 갱신 포함).
            // ponytail: 체인은 호출 상한을 요청별로 못 바꿔 사진 올리기(multipart) 기준 120초로 통일. 일반 호출 상한을 줄이려면 클라이언트를 나눈다.
            .callTimeout(120, TimeUnit.SECONDS)
            // 사진 올리기(multipart)만 읽기·쓰기를 더 길게 준다. 응용 인터셉터라 SessionAuthInterceptor보다 먼저 한도를 늘린다.
            .addInterceptor { chain ->
                if (chain.request().body is MultipartBody) {
                    chain.withReadTimeout(60, TimeUnit.SECONDS).withWriteTimeout(60, TimeUnit.SECONDS).proceed(chain.request())
                } else chain.proceed(chain.request())
            }
            // 토큰은 ServerSession 한 곳에서만 받는다(첨부·401 갱신·계정 일치 검증). 변경 요청이 저절로 다시 나가지 않게 한다.
            .addInterceptor(SessionAuthInterceptor(calls))
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .build()
        return Retrofit.Builder()
            .baseUrl("$baseUrl/")
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory(JSON_TYPE.toMediaType()))
            .build()
            .create(DasiApi::class.java)
    }
}
