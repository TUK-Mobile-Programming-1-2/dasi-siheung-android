package com.dasisiheung.android.core.data

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SignOutOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import retrofit2.create
import java.util.concurrent.TimeUnit

/** All against a local MockWebServer with synthetic values: this proves client behaviour, not the live server. */
class ServerSessionTest {
    private class MemoryStore(@Volatile var value: SessionTokens? = null) : SessionStore {
        var failWrites = false
        var failReads = false
        var beforeWrite: suspend () -> Unit = {}
        override suspend fun read(): SessionTokens? { if (failReads) throw java.io.IOException("disk"); return value }
        override suspend fun replace(tokens: SessionTokens?) { beforeWrite(); if (failWrites) throw java.io.IOException("disk"); value = tokens }
    }
    private val server = MockWebServer().apply { start() }
    private val store = MemoryStore()
    private val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
    private val session = ServerSession(store, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
    @After fun tearDown() = server.close()

    private fun tokenJson(role: String = "USER", id: Long = 7, access: String = "a1", refresh: String = "r1") =
        """{"success":true,"data":{"tokenType":"Bearer","accessToken":"$access","accessTokenExpiresIn":1800,"refreshToken":"$refresh","refreshTokenExpiresIn":1209600,"member":{"id":$id,"email":"x@example.com","name":"n","role":"$role"},"future":1}}"""
    private fun profileJson(role: String = "USER", id: Long = 7, status: String = "ACTIVE") =
        """{"success":true,"data":{"id":$id,"email":"x@example.com","name":"n","phone":"01012345678","role":"$role","status":"$status","createdAt":"2026-10-20T21:00:00"}}"""
    private fun respond(code: Int, body: String) = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun error(code: String, fields: String = "null") = """{"success":false,"error":{"code":"$code","message":"m","fieldErrors":$fields}}"""
    private fun stored(role: String = "USER") = SessionTokens("Bearer", "old-access", "old-refresh", 7, role)
    private fun next() = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }

    // ---- login ----

    @Test fun loginStoresTokensAndTakesTheRoleFromTheServer() = runTest {
        respond(200, tokenJson(role = "PROVIDER"))
        assertEquals(AuthResult.Success, session.login("x@example.com", "hello123"))
        val request = next()
        assertEquals("POST", request.method); assertEquals("/api/v1/auth/login", request.url.encodedPath)
        assertEquals("""{"email":"x@example.com","password":"hello123"}""", request.body?.utf8())
        assertEquals("r1", store.value?.refreshToken); assertEquals("PROVIDER", store.value?.role)
        assertEquals(SessionSnapshot(AccountRole.PROVIDER, 1, memberId = 7), session.snapshot.value)
    }
    @Test fun serverUserIsCreatorOnlyInsideTheApp() = runTest {
        respond(200, tokenJson(role = "USER"))
        session.login("x@example.com", "hello123")
        assertEquals(AccountRole.CREATOR, session.role.value); assertEquals("USER", store.value?.role)
    }
    @Test fun adminGetsNoSessionAndItsTokenIsRevoked() = runTest {
        respond(200, tokenJson(role = "ADMIN")); respond(200, """{"success":true}""")
        assertEquals(AuthResult.Failed(AuthFailure.UNSUPPORTED_ACCOUNT), session.login("x@example.com", "hello123"))
        next(); val revoke = next()
        assertEquals("/api/v1/auth/logout", revoke.url.encodedPath); assertEquals("""{"refreshToken":"r1"}""", revoke.body?.utf8())
        assertNull(store.value); assertNull(session.role.value)
    }
    @Test fun loginFailuresMapToKindsAndStoreNothing() = runTest {
        val cases = listOf(
            Triple(401, error("INVALID_CREDENTIALS"), AuthFailure.INVALID_CREDENTIALS),
            Triple(403, error("ACCOUNT_SUSPENDED"), AuthFailure.SUSPENDED),
            Triple(500, error("INTERNAL_SERVER_ERROR"), AuthFailure.UNKNOWN),
            Triple(429, "not json", AuthFailure.UNKNOWN),
            Triple(200, """{"success":true}""", AuthFailure.UNKNOWN), // no data
            Triple(200, """{"success":true,"data":{"tokenType":"Bearer"}}""", AuthFailure.UNKNOWN), // missing fields
            Triple(200, "not json", AuthFailure.UNKNOWN),
        )
        for ((code, body, expected) in cases) {
            respond(code, body)
            assertEquals("$code $body", expected, (session.login("x@example.com", "p") as AuthResult.Failed).failure)
            assertNull(store.value); assertNull(session.role.value)
        }
    }
    @Test fun unreachableServerIsANetworkFailure() = runTest {
        server.close()
        assertEquals(AuthResult.Failed(AuthFailure.NETWORK), session.login("x@example.com", "p"))
    }
    @Test fun storageFailureIsNotASignInAndRevokes() = runTest {
        respond(200, tokenJson()); respond(200, """{"success":true}""")
        store.failWrites = true
        assertEquals(AuthResult.Failed(AuthFailure.UNKNOWN), session.login("x@example.com", "p"))
        next(); assertEquals("/api/v1/auth/logout", next().url.encodedPath)
        assertNull(session.role.value)
    }
    @Test fun aNewerLoginWinsAndTheOlderTokenIsRevoked() = runTest {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); val revoked = mutableListOf<String>()
        val delegate = retrofit.create<RemoteAuthApi>()
        val api = object : RemoteAuthApi by delegate {
            override suspend fun login(request: LoginRequest): Response<Envelope<TokenResponse>> {
                if (request.email != "first@example.com") return Response.success(Envelope(true, token("second")))
                entered.complete(Unit); release.await(); return Response.success(Envelope(true, token("first")))
            }
            override suspend fun logout(request: RefreshTokenRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>> {
                revoked.add(request.refreshToken); return Response.success(Envelope(true))
            }
        }
        val raced = ServerSession(store, api, retrofit.create())
        val first = async { raced.login("first@example.com", "p") }
        entered.await()
        assertEquals(AuthResult.Success, raced.login("second@example.com", "p"))
        release.complete(Unit)
        assertEquals(AuthResult.Failed(AuthFailure.UNKNOWN), first.await())
        assertEquals("second", store.value?.refreshToken); assertEquals(listOf("first"), revoked)
    }
    @Test fun cancellationIsNotSwallowedAndStoresNothing() = runTest {
        val entered = CompletableDeferred<Unit>()
        val delegate = retrofit.create<RemoteAuthApi>()
        val api = object : RemoteAuthApi by delegate {
            override suspend fun login(request: LoginRequest): Response<Envelope<TokenResponse>> { entered.complete(Unit); awaitCancellation() }
        }
        val login = async { ServerSession(store, api, retrofit.create()).login("x@example.com", "p") }
        entered.await(); login.cancel()
        try { login.await(); fail() } catch (_: CancellationException) { }
        assertNull(store.value)
        val thrown = async {
            runCatching { ServerSession(store, object : RemoteAuthApi by delegate {
                override suspend fun login(request: LoginRequest): Response<Envelope<TokenResponse>> = throw CancellationException()
            }, retrofit.create()).login("x@example.com", "p") }
        }
        assertTrue(thrown.await().exceptionOrNull() is CancellationException)
    }
    private fun token(refresh: String) = TokenResponse("Bearer", "a", 1, refresh, 1, MemberSummary(1, "x@example.com", "n", "USER"))

    // ---- signup ----

    @Test fun signupSendsTheBoundaryRoleAndDoesNotSignIn() = runTest {
        respond(201, """{"success":true,"data":{"id":1,"email":"x@example.com","name":"n","role":"USER"}}""")
        assertEquals(AuthResult.Success, session.signup(UserRole.CREATOR, "x@example.com", "hello123", "n", "01012345678", "tok"))
        val request = next()
        assertEquals("/api/v1/auth/signup", request.url.encodedPath)
        assertEquals("""{"email":"x@example.com","password":"hello123","name":"n","phone":"01012345678","phoneVerificationToken":"tok","role":"USER"}""", request.body?.utf8())
        assertNull(store.value); assertNull(session.role.value)
    }
    @Test fun phoneCodeIsSentVerifiedAndFailuresAreMapped() = runTest {
        respond(200, """{"success":true,"data":{"phone":"01012345678","expiresIn":180}}""")
        assertEquals(AuthResult.Success, session.sendPhoneCode("01012345678"))
        assertEquals("/api/v1/auth/phone/otp", next().url.encodedPath)
        respond(200, """{"success":true,"data":{"phoneVerificationToken":"tok","expiresIn":600}}""")
        assertEquals(AuthResult.Verified("tok"), session.verifyPhoneCode("01012345678", "123456"))
        val verify = next()
        assertEquals("/api/v1/auth/phone/otp/verify", verify.url.encodedPath)
        assertEquals("""{"phone":"01012345678","code":"123456"}""", verify.body?.utf8())
        respond(400, """{"success":false,"error":{"code":"INVALID_OTP_CODE","message":"x"}}""")
        assertEquals(AuthResult.Failed(AuthFailure.INVALID_OTP), session.verifyPhoneCode("01012345678", "000000")); next()
        respond(400, """{"success":false,"error":{"code":"PHONE_VERIFICATION_MISMATCH","message":"x"}}""")
        assertEquals(AuthResult.Failed(AuthFailure.PHONE_NOT_VERIFIED), session.signup(UserRole.CREATOR, "x@example.com", "hello123", "n", "01012345678", "tok")); next()
        respond(400, """{"success":false,"error":{"code":"INVALID_PHONE_VERIFICATION","message":"x"}}""")
        assertEquals(AuthResult.Failed(AuthFailure.PHONE_NOT_VERIFIED), session.signup(UserRole.CREATOR, "x@example.com", "hello123", "n", "01012345678", "tok"))
    }
    @Test fun signupFailuresKeepTheFieldReason() = runTest {
        respond(409, error("DUPLICATE_EMAIL"))
        assertEquals(AuthResult.Failed(AuthFailure.DUPLICATE_EMAIL), session.signup(UserRole.PROVIDER, "x@example.com", "hello123", "n", "01012345678", "tok"))
        respond(400, error("INVALID_INPUT", """[{"field":"phone","reason":"형식 오류"}]"""))
        assertEquals(AuthResult.Failed(AuthFailure.INVALID_INPUT, "형식 오류"), session.signup(UserRole.PROVIDER, "x@example.com", "hello123", "n", "x", "tok"))
        respond(201, """{"success":true}""")
        assertEquals(AuthResult.Failed(AuthFailure.UNKNOWN), session.signup(UserRole.PROVIDER, "x@example.com", "hello123", "n", "01012345678", "tok"))
    }

    // ---- restore and expiry ----

    private suspend fun restoreAndVerify() { session.restore(); session.verification?.join() }

    @Test fun nothingStoredRestoresSignedOutWithoutACall() = runTest {
        restoreAndVerify()
        assertEquals(SessionSnapshot(null, 0), session.snapshot.value); assertEquals(0, server.requestCount)
    }
    @Test fun restartRestoresTheRoleAndTheServerConfirmsIt() = runTest {
        store.value = stored("PROVIDER"); respond(200, profileJson("PROVIDER"))
        restoreAndVerify()
        val request = next()
        assertEquals("/api/v1/members/me", request.url.encodedPath); assertEquals("Bearer old-access", request.headers["Authorization"])
        assertEquals(AccountRole.PROVIDER, session.role.value); assertEquals("old-refresh", store.value?.refreshToken)
    }
    @Test fun restoreIsIdempotent() = runTest {
        store.value = stored(); respond(200, profileJson())
        restoreAndVerify(); val scope = session.snapshot.value.scope
        restoreAndVerify()
        assertEquals(1, server.requestCount); assertEquals(scope, session.snapshot.value.scope)
    }
    @Test fun expiredAccessRefreshesOnceAndKeepsTheSameIdentity() = runTest {
        store.value = stored()
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokenJson(access = "a2", refresh = "r2")); respond(200, profileJson())
        session.restore(); val before = session.snapshot.value; session.verification?.join()
        next(); assertEquals("""{"refreshToken":"old-refresh"}""", next().body?.utf8()); assertEquals("Bearer a2", next().headers["Authorization"])
        assertEquals("r2", store.value?.refreshToken); assertEquals(before, session.snapshot.value) // a refresh is not a new identity
    }
    @Test fun deadRefreshTokenExpiresTheSession() = runTest {
        store.value = stored()
        respond(401, error("EXPIRED_TOKEN")); respond(401, error("INVALID_REFRESH_TOKEN"))
        restoreAndVerify()
        assertNull(store.value); assertNull(session.role.value); assertTrue(session.snapshot.value.expired)
    }
    @Test fun offlineRestoreKeepsTheSession() = runTest {
        store.value = stored("PROVIDER"); server.close()
        restoreAndVerify()
        assertEquals(AccountRole.PROVIDER, session.role.value); assertEquals("old-refresh", store.value?.refreshToken); assertFalse(session.snapshot.value.expired)
    }
    @Test fun serverOutageDoesNotEndTheSession() = runTest {
        store.value = stored(); respond(503, "down")
        restoreAndVerify()
        assertEquals(AccountRole.CREATOR, session.role.value); assertEquals("old-refresh", store.value?.refreshToken)
    }
    @Test fun suspendedOrChangedAccountEndsTheRestoredSession() = runTest {
        for (profile in listOf(profileJson(status = "SUSPENDED"), profileJson(role = "PROVIDER"), profileJson(id = 8))) {
            val memory = MemoryStore(stored())
            val restored = ServerSession(memory, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
            respond(200, profile); respond(200, """{"success":true}""")
            restored.restore(); restored.verification?.join()
            assertNull(profile, memory.value); assertNull(profile, restored.role.value); assertTrue(profile, restored.snapshot.value.expired)
            next(); assertEquals("/api/v1/auth/logout", next().url.encodedPath)
        }
    }
    /** The refused response's refresh token is revoked and its access token is never used. */
    private suspend fun assertRefreshRefused(tokens: SessionTokens, response: String, expired: Boolean = true) {
        val memory = MemoryStore(tokens)
        val restored = ServerSession(memory, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
        respond(401, error("EXPIRED_TOKEN")); respond(200, response); respond(200, """{"success":true}""")
        restored.restore(); restored.verification?.join()
        next(); assertEquals("/api/v1/auth/refresh", next().url.encodedPath)
        val revoke = next()
        assertEquals("/api/v1/auth/logout", revoke.url.encodedPath); assertEquals("""{"refreshToken":"r1"}""", revoke.body?.utf8())
        assertNull(memory.value); assertNull(restored.role.value); assertEquals(expired, restored.snapshot.value.expired)
    }
    @Test fun roleChangedOnRefreshEndsTheSession() = runTest { assertRefreshRefused(stored(), tokenJson(role = "PROVIDER")) }
    @Test fun memberChangedOnRefreshEndsTheSession() = runTest { assertRefreshRefused(stored(), tokenJson(id = 8)) }
    @Test fun unsupportedRoleOnRefreshEndsTheSession() = runTest {
        assertRefreshRefused(stored(), tokenJson(role = "ADMIN"))
        assertRefreshRefused(stored(), tokenJson(role = "SOMETHING_NEW"))
        assertRefreshRefused(stored("ADMIN"), tokenJson(role = "ADMIN"), expired = false) // it matches, but has no mobile host
    }
    @Test fun storedTokensWithoutAnIdentityCannotRefreshIntoASession() = runTest {
        assertRefreshRefused(SessionTokens("Bearer", "old-access", "old-refresh"), tokenJson(), expired = false)
        assertRefreshRefused(SessionTokens("Bearer", "old-access", "old-refresh", null, "USER"), tokenJson())
        assertRefreshRefused(SessionTokens("Bearer", "old-access", "old-refresh", 7, null), tokenJson(), expired = false)
    }
    @Test fun twoMissingMemberIdsAreNotTheSameMember() = runTest {
        store.value = SessionTokens("Bearer", "old-access", "old-refresh")
        respond(200, profileJson()); respond(200, """{"success":true}""")
        restoreAndVerify()
        assertEquals(SessionSnapshot(null, 1), session.snapshot.value)
        assertNull(store.value); next(); assertEquals("""{"refreshToken":"old-refresh"}""", next().body?.utf8())
    }
    @Test fun lateVerificationCannotEndANewerIdentity() = runTest {
        store.value = stored()
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val delegate = retrofit.create<RemoteMemberApi>()
        val members = object : RemoteMemberApi by delegate {
            override suspend fun me(authorization: String): Response<Envelope<MyProfile>> {
                entered.complete(Unit); release.await()
                return Response.success(Envelope(true, MyProfile(7, "x@example.com", "n", "p", "USER", "SUSPENDED", "t")))
            }
        }
        val raced = ServerSession(store, retrofit.create(), members, CoroutineScope(Dispatchers.Default))
        raced.restore(); entered.await()
        respond(200, """{"success":true}"""); assertEquals(SignOutOutcome.Done, raced.signOut())
        respond(200, tokenJson(id = 9, refresh = "newer")); assertEquals(AuthResult.Success, raced.login("y@example.com", "p"))
        release.complete(Unit); raced.verification?.join()
        assertEquals("newer", store.value?.refreshToken); assertEquals(AccountRole.CREATOR, raced.role.value)
    }

    // ---- sign-out ----

    private suspend fun signedIn() { respond(200, tokenJson()); session.login("x@example.com", "p"); next() }

    @Test fun signOutClearsRevokesAndIsNotAnExpiry() = runTest {
        signedIn(); val before = session.snapshot.value
        respond(200, """{"success":true}""")
        assertEquals(SignOutOutcome.Done, session.signOut())
        assertEquals("""{"refreshToken":"r1"}""", next().body?.utf8())
        assertNull(store.value); assertEquals(SessionSnapshot(null, before.scope + 1), session.snapshot.value)
    }
    @Test fun signOutClearsLocallyEvenIfTheServerFails() = runTest {
        signedIn(); respond(500, "down")
        assertEquals(SignOutOutcome.Done, session.signOut()); assertNull(store.value)
    }
    @Test fun staleSignOutLeavesTheNewerIdentityAlone() = runTest {
        signedIn(); val stale = SessionSnapshot(AccountRole.CREATOR, 99)
        assertEquals(SignOutOutcome.Stale, session.signOut(stale))
        assertEquals("r1", store.value?.refreshToken); assertEquals(AccountRole.CREATOR, session.role.value); assertEquals(1, server.requestCount)
    }
    @Test fun signOutWithNobodySignedInIsStale() = runTest { assertEquals(SignOutOutcome.Stale, session.signOut()) }
    @Test fun storageFailureIsReportedAndDoesNotClaimSignOut() = runTest {
        signedIn(); store.failWrites = true
        assertTrue(session.signOut() is SignOutOutcome.Unavailable); assertEquals(AccountRole.CREATOR, session.role.value)
        assertFalse(session.snapshot.value.expired); assertEquals("r1", store.value?.refreshToken)
    }

    @Test fun serverConfirmedWithdrawalFailsClosedWhenCredentialDeletionFails() = runTest {
        signedIn()
        val origin = session.snapshot.value
        store.failWrites = true
        assertTrue(session.endAfterWithdrawal(origin) is SignOutOutcome.Unavailable)
        assertNull(session.role.value)
        assertEquals(origin.scope + 1, session.snapshot.value.scope)
        // Disk deletion failed: do not claim the file disappeared or another app start was tested.
        assertNotNull(store.value)
        var sent = false
        assertEquals(401, (session.mutateOnce<Unit>(origin) { sent = true; ApiResult.Success(null, 200) } as ApiResult.Failure).status)
        assertFalse(sent)
    }

    @Test fun serverConfirmedWithdrawalAlsoClosesMemoryWhenReadingTheStoreFails() = runTest {
        signedIn(); val origin = session.snapshot.value
        store.failReads = true
        assertTrue(session.endAfterWithdrawal(origin) is SignOutOutcome.Unavailable)
        assertNull(session.role.value)
    }

    @Test fun aWithdrawalIsNotReportedAsAnExpiredSession() = runTest {
        signedIn(); val origin = session.snapshot.value
        respond(200, """{"success":true}""")
        assertEquals(SignOutOutcome.Done, session.endAfterWithdrawal(origin))
        assertTrue(session.snapshot.value.withdrawn); assertFalse(session.snapshot.value.expired)
    }
    @Test fun aFailedDeletionAfterWithdrawalStillSaysWithdrawn() = runTest {
        signedIn(); val origin = session.snapshot.value
        store.failWrites = true
        session.endAfterWithdrawal(origin)
        assertTrue(session.snapshot.value.withdrawn); assertFalse(session.snapshot.value.expired)
    }
    @Test fun aRestartAfterAWithdrawalClearsTheLeftoverSession() = runTest {
        store.value = stored()
        respond(404, error("MEMBER_NOT_FOUND")); respond(200, """{"success":true}""")
        session.restore(); session.verification?.join()
        assertNull(store.value); assertNull(session.role.value)
    }
    @Test fun anotherFailureAtRestartKeepsTheSession() = runTest {
        store.value = stored()
        respond(404, error("RESOURCE_NOT_FOUND"))
        session.restore(); session.verification?.join()
        assertNotNull(store.value); assertEquals(AccountRole.CREATOR, session.role.value)
    }
    @Test fun staleWithdrawalCannotClearAReplacementAccount() = runTest {
        signedIn(); val old = session.snapshot.value
        respond(200, tokenJson(id = 8, refresh = "new-account"))
        assertEquals(AuthResult.Success, session.login("next@example.com", "p"))
        store.failWrites = true
        assertEquals(SignOutOutcome.Stale, session.endAfterWithdrawal(old))
        assertEquals("new-account", store.value?.refreshToken)
        assertEquals(AccountRole.CREATOR, session.role.value)
    }
    @Test fun cancelledSignOutStillRevokes() = runTest {
        signedIn()
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>(); val revoked = mutableListOf<String>()
        val delegate = retrofit.create<RemoteAuthApi>()
        val api = object : RemoteAuthApi by delegate {
            override suspend fun logout(request: RefreshTokenRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>> {
                entered.complete(Unit); release.await(); revoked.add(request.refreshToken); return Response.success(Envelope(true))
            }
        }
        val other = ServerSession(MemoryStore(stored()), api, retrofit.create())
        other.restore(); other.verification?.cancel()
        val job = launch { other.signOut() }
        entered.await(); job.cancel(); release.complete(Unit); job.join()
        assertEquals(listOf("old-refresh"), revoked); assertNull(other.role.value)
    }

    @Test fun expiryWhileASignOutIsOnTheWireIsStillAnExpiry() = runTest {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val delegate = retrofit.create<RemoteAuthApi>()
        val api = object : RemoteAuthApi by delegate {
            override suspend fun logout(request: RefreshTokenRequest): Response<Envelope<kotlinx.serialization.json.JsonElement>> {
                entered.complete(Unit); release.await(); return Response.success(Envelope(true))
            }
        }
        val raced = ServerSession(store, api, retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
        respond(200, tokenJson()); raced.login("x@example.com", "p")
        val signOut = launch { raced.signOut() }; entered.await()
        respond(200, tokenJson(id = 9, refresh = "r2")); assertEquals(AuthResult.Success, raced.login("y@example.com", "p"))
        respond(401, error("EXPIRED_TOKEN")); respond(401, error("INVALID_REFRESH_TOKEN"))
        raced.restore(); raced.verification?.join()
        val expired = raced.snapshot.value.expired
        release.complete(Unit); signOut.join() // before asserting: a failure must not leave the sign-out suspended forever
        assertNull(store.value); assertTrue(expired)
    }
    @Test fun expiryAfterAFailedSignOutIsStillAnExpiry() = runTest {
        signedIn(); store.failWrites = true
        assertTrue(session.signOut() is SignOutOutcome.Unavailable)
        store.failWrites = false
        respond(401, error("EXPIRED_TOKEN")); respond(401, error("INVALID_REFRESH_TOKEN"))
        restoreAndVerify()
        assertNull(store.value); assertTrue(session.snapshot.value.expired)
    }

    // ---- a server-driven clear the disk refused ----

    /** Memory fails closed for this run; the old tokens stay on disk, so the next run restores and verifies them again. */
    private suspend fun assertFailedClosedThenNextRunRestores() {
        assertNull(session.role.value); assertTrue(session.snapshot.value.expired); assertEquals("old-refresh", store.value?.refreshToken)
        store.failWrites = false
        respond(200, profileJson())
        val nextRun = ServerSession(store, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
        nextRun.restore(); nextRun.verification?.join()
        assertEquals(AccountRole.CREATOR, nextRun.role.value)
    }
    @Test fun deadRefreshTokenWithAFailedClearFailsClosedInMemory() = runTest {
        store.value = stored(); store.failWrites = true
        respond(401, error("EXPIRED_TOKEN")); respond(401, error("INVALID_REFRESH_TOKEN"))
        restoreAndVerify() // the store failure stays inside verify
        assertFailedClosedThenNextRunRestores()
    }
    @Test fun refusedAccountWithAFailedClearFailsClosedInMemory() = runTest {
        store.value = stored(); store.failWrites = true
        respond(200, profileJson(status = "SUSPENDED"))
        restoreAndVerify()
        assertFailedClosedThenNextRunRestores()
    }
    @Test fun identityChangeOnRefreshWithAFailedClearFailsClosedAndStillRevokes() = runTest {
        store.value = stored(); store.failWrites = true
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokenJson(role = "PROVIDER")); respond(200, """{"success":true}""")
        restoreAndVerify()
        next(); next(); assertEquals("""{"refreshToken":"r1"}""", next().body?.utf8())
        assertFailedClosedThenNextRunRestores()
    }
    @Test fun aReadWhoseClearFailsReportsTheStoreErrorAndTheIdentityIsGone() = runTest {
        val origin = signedInProvider(); store.failWrites = true
        respond(401, error("INVALID_REFRESH_TOKEN"))
        val thrown = runCatching { session.read<Unit>(origin) { ApiResult.Failure(ApiResult.Kind.SERVER, 401) } }
        assertTrue(thrown.exceptionOrNull() is java.io.IOException) // the provider ViewModels catch it and sessionEnded fires
        assertNull(session.role.value); assertTrue(session.snapshot.value.expired)
    }

    @Test fun aFailedSignOutDoesNotDisarmALaterFailClosed() = runTest {
        for (failure in listOf<(MemoryStore) -> Unit>({ it.failWrites = true }, { it.failReads = true })) {
            val memory = MemoryStore()
            val other = ServerSession(memory, retrofit.create(), retrofit.create(), CoroutineScope(Dispatchers.Unconfined))
            respond(200, tokenJson()); other.login("x@example.com", "p"); next()
            failure(memory)
            assertTrue(other.signOut() is SignOutOutcome.Unavailable); assertEquals(AccountRole.CREATOR, other.role.value)
            memory.failReads = false; memory.failWrites = true
            respond(401, error("EXPIRED_TOKEN")); respond(401, error("INVALID_REFRESH_TOKEN"))
            other.restore(); other.verification?.join(); next(); next()
            assertNull(other.role.value); assertTrue(other.snapshot.value.expired)
        }
    }

    // ---- identity checked inside the store's lock ----

    /** Pauses another account's login inside the lock, before it publishes: the stale call queues behind it. */
    private fun pauseNextWrite(): Pair<CompletableDeferred<Unit>, CompletableDeferred<Unit>> {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        store.beforeWrite = { entered.complete(Unit); release.await() }
        return entered to release
    }
    @Test fun aReadQueuedBehindALoginDoesNotRunWithTheNewAccountsToken() = runTest {
        val origin = signedInProvider(); val (entered, release) = pauseNextWrite()
        respond(200, tokenJson(id = 9, refresh = "r2"))
        val login = async { session.login("y@example.com", "p") }
        entered.await()
        val tokens = mutableListOf<String>()
        val read = async { session.read<Unit>(origin) { tokens += it; ApiResult.Success(Unit, 200) } }
        runCurrent(); release.complete(Unit)
        assertEquals(401, (read.await() as ApiResult.Failure).status); assertEquals(AuthResult.Success, login.await())
        assertEquals(emptyList<String>(), tokens)
    }
    @Test fun aMutationFollowUpQueuedBehindALoginDoesNotRunWithTheNewAccountsToken() = runTest {
        val origin = signedInProvider(); val (entered, release) = pauseNextWrite()
        respond(200, tokenJson(id = 9, refresh = "r2"))
        val login = async(start = CoroutineStart.LAZY) { session.login("y@example.com", "p") }
        val mutation = async { session.mutateOnce<Unit>(origin) { login.start(); entered.await(); ApiResult.Failure(ApiResult.Kind.SERVER, 401) } }
        entered.await(); runCurrent(); release.complete(Unit) // the 401's follow-up now waits behind the login
        assertEquals(401, (mutation.await() as ApiResult.Failure).status); assertEquals(AuthResult.Success, login.await())
        assertEquals(2, server.requestCount) // the two logins: no /members/me with the new account's token
    }

    // ---- authenticated calls ----

    private suspend fun signedInProvider(): SessionSnapshot {
        respond(200, tokenJson(role = "PROVIDER")); session.login("x@example.com", "p"); next()
        return session.snapshot.value
    }
    @Test fun mutateOnceNeverReplaysA401AndOnlyRenewsTheToken() = runTest {
        val origin = signedInProvider()
        respond(401, error("EXPIRED_TOKEN")); respond(200, tokenJson(role = "PROVIDER", access = "a2", refresh = "r2")); respond(200, profileJson(role = "PROVIDER"))
        val sent = mutableListOf<String>()
        val result = session.mutateOnce<Unit>(origin) { sent += it; ApiResult.Failure(ApiResult.Kind.SERVER, 401) }
        assertEquals(listOf("Bearer a1"), sent)
        assertEquals(401, (result as ApiResult.Failure).status) // the caller decides; nothing was sent twice
        assertEquals("a2", store.value?.accessToken); assertEquals(origin, session.snapshot.value)
        val again = session.mutateOnce(origin) { sent += it; ApiResult.Success(Unit, 200) }
        assertEquals(listOf("Bearer a1", "Bearer a2"), sent); assertTrue(again is ApiResult.Success)
    }
    @Test fun mutateOnceWithADeadRefreshTokenEndsTheSessionWithoutReplay() = runTest {
        val origin = signedInProvider()
        respond(401, error("EXPIRED_TOKEN")); respond(401, error("INVALID_REFRESH_TOKEN"))
        var sent = 0
        session.mutateOnce<Unit>(origin) { sent++; ApiResult.Failure(ApiResult.Kind.SERVER, 401) }
        assertEquals(1, sent); assertNull(store.value)
        assertNull(session.role.value); assertTrue(session.snapshot.value.expired)
    }
    @Test fun aStaleIdentityNeverSends() = runTest {
        val origin = signedInProvider()
        val stale = origin.copy(scope = origin.scope - 1)
        var sent = 0
        assertEquals(401, (session.mutateOnce<Unit>(stale) { sent++; ApiResult.Success(Unit, 200) } as ApiResult.Failure).status)
        assertEquals(401, (session.read<Unit>(stale) { sent++; ApiResult.Success(Unit, 200) } as ApiResult.Failure).status)
        assertEquals(0, sent); assertEquals(1L, server.requestCount.toLong())
    }
    @Test fun aReadIsDiscardedWhenTheIdentityChangesInFlight() = runTest {
        val origin = signedInProvider()
        respond(200, """{"success":true}""") // logout
        val result = session.read(origin) { session.signOut(); ApiResult.Success("old account", 200) }
        assertEquals(401, (result as ApiResult.Failure).status)
    }
    @Test fun aMutationReplyIsDiscardedWhenTheIdentityChangesInFlightAndNothingIsRefreshed() = runTest {
        val origin = signedInProvider()
        respond(200, """{"success":true}""") // logout
        var sent = 0
        val result = session.mutateOnce(origin) { sent++; session.signOut(); ApiResult.Failure(ApiResult.Kind.SERVER, 401) }
        assertEquals(401, (result as ApiResult.Failure).status)
        assertEquals(1, sent); assertEquals(2, server.requestCount) // login + logout only: no token refresh, no replay
        val second = signedInProvider(); respond(200, """{"success":true}""")
        val ok = session.mutateOnce(second) { session.signOut(); ApiResult.Success("old account", 200) }
        assertEquals(401, (ok as ApiResult.Failure).status) // a success for a gone identity is dropped too
    }

    /** [followUp]: a mutation's 401 is only reported, so the refresh comes from the /members/me call that follows it. */
    private suspend fun assertRefreshRefusedDuring(followUp: Boolean = false, call: suspend (SessionSnapshot, suspend (String) -> ApiResult<Unit>) -> ApiResult<Unit>) {
        val origin = signedInProvider()
        if (followUp) respond(401, error("EXPIRED_TOKEN"))
        respond(200, tokenJson(role = "USER", access = "a2", refresh = "r2")); respond(200, """{"success":true}""")
        var sent = 0
        assertEquals(401, (call(origin) { sent++; ApiResult.Failure(ApiResult.Kind.SERVER, 401) } as ApiResult.Failure).status)
        if (followUp) next()
        assertEquals("/api/v1/auth/refresh", next().url.encodedPath); assertEquals("""{"refreshToken":"r2"}""", next().body?.utf8())
        assertEquals(1, sent); assertNull(store.value); assertNull(session.role.value); assertTrue(session.snapshot.value.expired)
    }
    @Test fun aReadWhoseRefreshChangesTheRoleEndsTheSessionWithoutReplay() = runTest {
        assertRefreshRefusedDuring { origin, call -> session.read(origin, call) }
    }
    @Test fun aMutationWhoseRefreshChangesTheRoleEndsTheSessionWithoutReplay() = runTest {
        assertRefreshRefusedDuring(followUp = true) { origin, call -> session.mutateOnce(origin, call) }
    }

    // ---- secrets ----

    @Test fun requestsAndTokensDoNotPrintSecrets() {
        assertFalse(LoginRequest("x@example.com", "hunter2").toString().contains("hunter2"))
        assertFalse(SignupRequest("x@example.com", "hunter2", "n", "p", "tok", SignupRole.USER).toString().contains("hunter2"))
        assertFalse(RefreshTokenRequest("secret").toString().contains("secret"))
        assertEquals("SessionTokens(redacted)", stored().toString())
    }
}
