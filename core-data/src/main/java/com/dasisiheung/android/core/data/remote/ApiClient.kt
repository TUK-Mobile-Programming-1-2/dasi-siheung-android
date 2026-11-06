package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.auth.StoredSession
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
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

/** 로그인 뒤 요청에 `Authorization: Bearer …`를 붙인다. 인증 API(`/auth/`)에는 붙이지 않는다. */
internal class AuthInterceptor(private val tokens: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = tokens.current?.accessToken
        if (token == null || request.url.encodedPath.contains("/api/v1/auth/")) return chain.proceed(request)
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
    }
}

/**
 * 401을 받으면 리프레시 토큰으로 새 토큰을 받아 한 번 다시 시도한다.
 * 리프레시도 거절되면(만료·로그아웃) 저장된 로그인 정보를 지워 앱이 로그인 화면으로 돌아가게 한다.
 * 네트워크 오류로 갱신하지 못한 경우에는 로그인 정보를 지우지 않는다.
 */
internal class TokenAuthenticator(private val baseUrl: String, private val tokens: TokenStore) : Authenticator {
    private val bare = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val sent = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
        if (response.request.url.encodedPath.contains("/api/v1/auth/")) return null
        // 한 요청당 갱신은 한 번만: 새 토큰으로도 401이면(예: 비밀번호 확인 실패) 그대로 오류로 돌려준다.
        if (response.priorResponse != null) return null
        synchronized(lock) {
            val current = tokens.current ?: return null
            // 다른 요청이 이미 갱신했으면 새 토큰으로 바로 다시 시도한다.
            if (current.accessToken != sent) return response.request.withToken(current.accessToken)
            val renewed = refresh(current) ?: return null
            return response.request.withToken(renewed.accessToken)
        }
    }

    private fun refresh(current: StoredSession): StoredSession? {
        val body = ApiJson.encodeToString(RefreshTokenRequest.serializer(), RefreshTokenRequest(current.refreshToken))
            .toRequestBody(JSON_TYPE.toMediaType())
        val request = Request.Builder().url("$baseUrl/api/v1/auth/refresh").post(body).build()
        return try {
            bare.newCall(request).execute().use { res ->
                if (!res.isSuccessful) {
                    // 4xx: 리프레시 토큰이 거절됐다 → 다시 로그인해야 한다. 5xx는 일시 오류라 그대로 둔다.
                    if (res.code in 400..499) tokens.clear()
                    return null
                }
                val token = ApiJson.decodeFromString<ApiResult<TokenDto>>(res.body.string()).data ?: return null
                val member = token.member
                val next = StoredSession(
                    accessToken = token.accessToken,
                    refreshToken = token.refreshToken,
                    memberId = member?.id ?: current.memberId,
                    name = member?.name ?: current.name,
                    email = member?.email ?: current.email,
                    role = member?.role ?: current.role,
                )
                tokens.save(next)
                next
            }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private fun Request.withToken(token: String) = newBuilder().header("Authorization", "Bearer $token").build()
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
    fun create(baseUrl: String, tokens: TokenStore): DasiApi {
        ImageUrls.baseUrl = baseUrl
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(tokens))
            .authenticator(TokenAuthenticator(baseUrl, tokens))
            .build()
        return Retrofit.Builder()
            .baseUrl("$baseUrl/")
            .client(client)
            .addConverterFactory(ApiJson.asConverterFactory(JSON_TYPE.toMediaType()))
            .build()
            .create(DasiApi::class.java)
    }
}
