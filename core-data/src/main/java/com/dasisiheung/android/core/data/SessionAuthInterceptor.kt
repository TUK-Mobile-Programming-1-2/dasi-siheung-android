package com.dasisiheung.android.core.data

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Lets an OkHttp client that is not written against [AuthorizedCalls] still take its token from the session, so no
 * second token store exists. GET and HEAD go through [AuthorizedCalls.read]: a 401 refreshes and replays once. Every
 * other method goes through [AuthorizedCalls.mutateOnce]: it is sent at most once.
 * Signed out, the request passes untouched: a public endpoint still works and the rest gets the server's own 401.
 * A reply that arrives for an identity that is no longer current is dropped for a 401, as in [ServerSession.read].
 * Install with addInterceptor, not addNetworkInterceptor: a replay calls proceed a second time.
 */
class SessionAuthInterceptor(private val calls: AuthorizedCalls) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val origin = calls.snapshot.value
        if (origin.role == null) return chain.proceed(request)

        var response: Response? = null
        val send: suspend (String) -> ApiResult<Unit> = { authorization ->
            response?.close() // the 401 that is being replayed
            val sent = chain.proceed(request.newBuilder().header("Authorization", authorization).build())
            response = sent
            if (sent.code == 401) ApiResult.Failure(ApiResult.Kind.HTTP, 401) else ApiResult.Success(Unit, sent.code)
        }
        val result = runBlocking {
            if (request.method == "GET" || request.method == "HEAD") calls.read(origin, send) else calls.mutateOnce(origin, send)
        }
        val last = response
        if (last != null && (result !is ApiResult.Failure || last.code == 401)) return last
        last?.close()
        return unauthorized(request)
    }

    private fun unauthorized(request: Request) = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(401).message("No session for this request")
        .body("".toResponseBody(null))
        .build()
}
