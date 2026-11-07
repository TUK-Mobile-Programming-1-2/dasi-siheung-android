package com.dasisiheung.android.core.data

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException

/**
 * Lets an OkHttp client that is not written against [AuthorizedCalls] still take its token from the session, so no
 * second token store exists. Any Authorization the request already carries is replaced or removed: the session is the
 * only source. GET and HEAD go through [AuthorizedCalls.read]: a 401 refreshes and replays once. Every other method
 * goes through [AuthorizedCalls.mutateOnce]: this layer never replays it.
 * That promise covers the session only. OkHttp's own follow-ups run below this interceptor (a 408 or a
 * 503 with Retry-After: 0 is resent, a 307/308 is followed), so a client that must not repeat a mutation also sets
 * retryOnConnectionFailure(false) and followRedirects(false), and the server must not answer 503 Retry-After: 0.
 * Signed out, or calling /api/v1/auth/ (login, signup, refresh, logout carry their own credentials), the request goes
 * without a token: a public endpoint still works and the rest gets the server's own 401.
 * A reply that arrives for an identity that is no longer current is dropped for a 401, as in [ServerSession.read].
 * Install with addInterceptor, not addNetworkInterceptor: a replay calls proceed a second time. Never install it on
 * the client that [ServerSession] itself uses for login and refresh.
 */
class SessionAuthInterceptor(private val calls: AuthorizedCalls) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val origin = calls.snapshot.value
        if (origin.role == null || request.url.encodedPath.startsWith(AUTH_PATH)) {
            return chain.proceed(request.newBuilder().removeHeader("Authorization").build())
        }

        var response: Response? = null
        val send: suspend (String) -> ApiResult<Unit> = { authorization ->
            response?.close() // the 401 that is being replayed
            response = null
            val sent = chain.proceed(request.newBuilder().header("Authorization", authorization).build())
            response = sent
            if (sent.code == 401) ApiResult.Failure(ApiResult.Kind.HTTP, 401) else ApiResult.Success(Unit, sent.code)
        }
        val result = try {
            runBlocking {
                if (request.method == "GET" || request.method == "HEAD") calls.read(origin, send) else calls.mutateOnce(origin, send)
            }
        } catch (e: Throwable) {
            response?.close() // a refresh or store failure after a reply: the caller never sees that reply, so it is closed here
            // OkHttp reports only an IOException to the caller; anything else (a Keystore error) is rethrown on its worker thread.
            throw if (e is IOException) e else IOException("Session store failure", e)
        }
        val last = response
        if (last != null && (result !is ApiResult.Failure || last.code == 401)) return last
        last?.close()
        return unauthorized(request)
    }

    private companion object {
        const val AUTH_PATH = "/api/v1/auth/"
    }

    private fun unauthorized(request: Request) = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(401).message("No session for this request")
        .body("".toResponseBody(null))
        .build()
}
