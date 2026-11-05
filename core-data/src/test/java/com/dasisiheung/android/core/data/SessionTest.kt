package com.dasisiheung.android.core.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class SessionTest {
    private open class MemoryStore(@Volatile var value: SessionTokens? = old()) : SessionStore {
        override suspend fun read() = value
        override suspend fun replace(tokens: SessionTokens?) { value = tokens }
    }
    private class Fixture : AutoCloseable {
        val server = MockWebServer().apply { start() }
        val delegate = backendRetrofit(server.url("/").toString(), OkHttpClient()).create(RemoteAuthApi::class.java)
        val refreshEntered = CompletableDeferred<Unit>()
        val refreshRelease = CompletableDeferred<Unit>()
        val refreshCount = AtomicInteger()
        val revoked = Collections.synchronizedList(mutableListOf<String>())
        var refreshResponse: Response<Envelope<TokenResponse>> = Response.success(Envelope(true, token("new", "rotated")))
        val api = object : RemoteAuthApi by delegate {
            override suspend fun refresh(request: RefreshTokenRequest): Response<Envelope<TokenResponse>> {
                refreshCount.incrementAndGet(); refreshEntered.complete(Unit); refreshRelease.await(); return refreshResponse
            }
            override suspend fun logout(request: RefreshTokenRequest): Response<Envelope<JsonElement>> {
                revoked.add(request.refreshToken); return Response.success(Envelope(true))
            }
        }
        override fun close() = server.close()
    }
    companion object {
        private fun old() = SessionTokens("Bearer", "old", "previous", 1, "USER")
        private fun token(access: String, refresh: String) = TokenResponse("Bearer", access, 1, refresh, 1, MemberSummary(1, "x@example.com", "n", "USER"))
        private fun failure(status: Int): Response<Envelope<TokenResponse>> = Response.error(status, "{}".toResponseBody("application/json".toMediaType()))
    }
    private fun unauthorized(): ApiResult<String> = ApiResult.Failure(ApiResult.Kind.HTTP, 401)

    @Test fun simultaneousOldReadsShareRefresh() = runTest {
        Fixture().use { f ->
            val store = MemoryStore(); val repo = SessionRepository(store, f.api)
            val both = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); val oldCalls = AtomicInteger()
            val headers = Collections.synchronizedList(mutableListOf<String>())
            suspend fun read(header: String): ApiResult<String> {
                headers.add(header)
                if (header == "Bearer old") { if (oldCalls.incrementAndGet() == 2) both.complete(Unit); release.await(); return unauthorized() }
                return ApiResult.Success("ok", 200)
            }
            val a = async { repo.readWithRefresh(call = ::read) }; val b = async { repo.readWithRefresh(call = ::read) }
            both.await(); release.complete(Unit); f.refreshEntered.await(); runCurrent(); assertEquals(1, f.refreshCount.get())
            f.refreshRelease.complete(Unit)
            assertTrue(a.await() is ApiResult.Success); assertTrue(b.await() is ApiResult.Success)
            assertEquals(2, headers.count { it == "Bearer old" }); assertEquals(2, headers.count { it == "Bearer new" }); assertEquals(1, f.refreshCount.get())
        }
    }
    @Test fun readPreconditionIsCheckedInsideTheLock() = runTest {
        Fixture().use { f ->
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            val store = object : MemoryStore() {
                override suspend fun read(): SessionTokens? { entered.complete(Unit); release.await(); return super.read() }
            }
            val repo = SessionRepository(store, f.api)
            val holder = async { repo.current() }; entered.await() // holds the lock
            var holds = true; var sent = 0
            val read = async { repo.readWithRefresh({ holds }) { sent++; ApiResult.Success("ok", 200) } }
            runCurrent(); holds = false; release.complete(Unit)
            assertEquals(401, (read.await() as ApiResult.Failure).status); assertEquals(0, sent)
            holder.await()
        }
    }
    @Test fun loginInstallInvalidatesReadOfPreviousAccount() = runTest {
        Fixture().use { f ->
            val repo = SessionRepository(MemoryStore(), f.api); val ticket = repo.beginLogin()
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); val headers = mutableListOf<String>()
            val read = async { repo.readWithRefresh<String> { headers.add(it); entered.complete(Unit); release.await(); unauthorized() } }
            entered.await(); assertTrue(repo.replaceAfterLogin(ticket, token("accountB", "b"))); release.complete(Unit)
            assertEquals(401, (read.await() as ApiResult.Failure).status); assertEquals(listOf("Bearer old"), headers)
        }
    }
    @Test fun cancelDuringCommitStillStoresRotatedPair() = runTest {
        Fixture().use { f ->
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            val store = object : MemoryStore() { override suspend fun replace(tokens: SessionTokens?) { if (tokens != null) { entered.complete(Unit); release.await() }; super.replace(tokens) } }
            val repo = SessionRepository(store, f.api); f.refreshRelease.complete(Unit)
            val job = launch { repo.readWithRefresh<String> { unauthorized() } }
            entered.await(); job.cancel(); release.complete(Unit); job.join()
            assertEquals("new", store.value?.accessToken); assertEquals("rotated", store.value?.refreshToken)
        }
    }
    @Test fun cancelDuringRefreshStillCommitsForWaitingReader() = runTest {
        Fixture().use { f ->
            val store = MemoryStore(); val repo = SessionRepository(store, f.api)
            val a = launch { repo.readWithRefresh<String> { unauthorized() } }; f.refreshEntered.await()
            val seen = CompletableDeferred<Unit>()
            val b = async { repo.readWithRefresh { header -> if (header == "Bearer old") { seen.complete(Unit); unauthorized() } else ApiResult.Success("ok", 200) } }
            seen.await(); a.cancel(); f.refreshRelease.complete(Unit); a.join()
            assertTrue(b.await() is ApiResult.Success); assertEquals(1, f.refreshCount.get()); assertEquals("rotated", store.value?.refreshToken)
        }
    }
    @Test fun logoutDoesNotWaitForRefreshAndRevokesRotatedToken() = runTest {
        Fixture().use { f ->
            val store = MemoryStore(); val repo = SessionRepository(store, f.api)
            val reader = async { repo.readWithRefresh<String> { unauthorized() } }; f.refreshEntered.await()
            assertTrue(repo.logout() is ApiResult.Success); assertNull(store.value)
            f.refreshRelease.complete(Unit); assertEquals(401, (reader.await() as ApiResult.Failure).status)
            assertNull(store.value); assertEquals(listOf("previous", "rotated"), f.revoked)
        }
    }
    @Test fun nestedReadInsideReplayCompletes() = runTest {
        Fixture().use { f ->
            val repo = SessionRepository(MemoryStore(), f.api); f.refreshRelease.complete(Unit)
            val result = repo.readWithRefresh<String> { header ->
                if (header == "Bearer old") unauthorized()
                else repo.readWithRefresh { ApiResult.Success("nested", 200) }
            }
            assertEquals("nested", (result as ApiResult.Success).data)
        }
    }
    @Test fun cancelledLogoutStillClearsGatedStore() = runTest {
        Fixture().use { f ->
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            val store = object : MemoryStore() { override suspend fun read(): SessionTokens? { entered.complete(Unit); release.await(); return super.read() } }
            val repo = SessionRepository(store, f.api)
            val job = launch { repo.logout() }; entered.await(); job.cancel(); release.complete(Unit); job.join(); assertNull(store.value)
        }
    }
    @Test fun refreshFailurePolicyRetains503AndClears401() = runTest {
        Fixture().use { f ->
            val store = MemoryStore(); val repo = SessionRepository(store, f.api); f.refreshRelease.complete(Unit)
            f.refreshResponse = failure(503)
            assertEquals  (503, (repo.readWithRefresh<String> { unauthorized() } as ApiResult.Failure).status)
            assertEquals("previous", store.value?.refreshToken)
            f.refreshResponse = failure(401)
            assertEquals(401, (repo.readWithRefresh<String> { unauthorized() } as ApiResult.Failure).status); assertNull(store.value)
        }
    }
    @Test fun logoutClearsEvenWhenServerFails() = runTest {
        Fixture().use { f ->
            val api = object : RemoteAuthApi by f.api {
                override suspend fun logout(request: RefreshTokenRequest): Response<Envelope<JsonElement>> = Response.error(500, "failure".toResponseBody())
            }
            val store = MemoryStore(); val repo = SessionRepository(store, api)
            assertTrue(repo.logout() is ApiResult.Failure); assertNull(store.value)
            assertEquals(401, (repo.readWithRefresh<String> { ApiResult.Success("bad", 200) } as ApiResult.Failure).status)
        }
    }
    @Test fun logoutDuringFirstRequestPreventsRefreshAndReplay() = runTest {
        Fixture().use { f ->
            val store = MemoryStore(); val repo = SessionRepository(store, f.api)
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); var calls = 0
            val read = async { repo.readWithRefresh<String> { calls++; entered.complete(Unit); release.await(); unauthorized() } }
            entered.await(); assertTrue(repo.logout() is ApiResult.Success); release.complete(Unit)
            assertEquals(401, (read.await() as ApiResult.Failure).status); assertEquals(1, calls); assertEquals(0, f.refreshCount.get()); assertNull(store.value)
        }
    }
    @Test fun normalReadRefreshAnsweringForAnotherIdentityClearsRevokesAndIsNotReplayed() = runTest {
        Fixture().use { f ->
            f.refreshRelease.complete(Unit)
            val cases = listOf(
                old() to MemberSummary(2, "x@example.com", "n", "USER"),
                old() to MemberSummary(1, "x@example.com", "n", "PROVIDER"),
                old() to MemberSummary(1, "x@example.com", "n", "ADMIN"),
                SessionTokens("Bearer", "old", "previous", 1, "ADMIN") to MemberSummary(1, "x@example.com", "n", "ADMIN"),
                SessionTokens("Bearer", "old", "previous") to MemberSummary(1, "x@example.com", "n", "USER"),
            )
            for ((tokens, member) in cases) {
                f.revoked.clear(); f.refreshResponse = Response.success(Envelope(true, TokenResponse("Bearer", "new", 1, "rotated", 1, member)))
                val store = MemoryStore(tokens); val repo = SessionRepository(store, f.api); var calls = 0
                assertEquals("$member", 401, (repo.readWithRefresh<String> { calls++; unauthorized() } as ApiResult.Failure).status)
                assertNull("$member", store.value); assertEquals("$member", 1, calls); assertEquals("$member", listOf("rotated"), f.revoked)
            }
        }
    }
    @Test fun failedClearStillRevokesTheRefusedToken() = runTest {
        Fixture().use { f ->
            val store = object : MemoryStore() { override suspend fun replace(tokens: SessionTokens?) { throw java.io.IOException("disk") } }
            f.refreshRelease.complete(Unit)
            f.refreshResponse = Response.success(Envelope(true, TokenResponse("Bearer", "new", 1, "rotated", 1, MemberSummary(2, "x@example.com", "n", "USER"))))
            assertTrue(runCatching { SessionRepository(store, f.api).readWithRefresh<String> { unauthorized() } }.exceptionOrNull() is java.io.IOException)
            assertEquals(listOf("rotated"), f.revoked)
        }
    }
    @Test fun lateLoginCannotRestoreAfterLogout() = runTest {
        Fixture().use { f ->
            val store = MemoryStore(); val repo = SessionRepository(store, f.api); val ticket = repo.beginLogin()
            repo.logout(); assertFalse(repo.replaceAfterLogin(ticket, token("new", "rotated"))); assertNull(store.value)
        }
    }
}
