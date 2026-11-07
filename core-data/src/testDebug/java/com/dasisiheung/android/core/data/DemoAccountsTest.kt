package com.dasisiheung.android.core.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import retrofit2.create
import java.io.File
import java.util.concurrent.TimeUnit

class DemoAccountsTest {

    /** Demo credentials live in debug source sets only. Back in a main source set, they would ship in the release APK. */
    @Test
    fun demoAccountsStayOutOfMainSources() {
        val roots = listOf(File("src/main"), File("../feature-auth/src/main"))
        roots.forEach { assertTrue("run from the core-data module: ${it.path}", it.isDirectory) }
        val leaks = roots.flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" && it.readText().contains("DemoAccounts") }.toList() }
        assertEquals(emptyList<File>(), leaks)
    }

    @Test
    fun allPredefinedAccountsHaveValidFormat() {
        assertEquals(7, DemoAccounts.ALL.size)
        assertEquals(3, DemoAccounts.PROVIDERS.size)
        assertEquals(4, DemoAccounts.USERS.size)
        assertEquals("demo1234!", DemoAccounts.DEFAULT_PASSWORD)

        for (acc in DemoAccounts.ALL) {
            assertTrue(acc.email.endsWith("@demo.dasisiheung.com"))
            assertTrue(acc.name.isNotBlank())
            assertTrue(acc.description.isNotBlank())
        }
    }

    @Test
    fun findByEmailWorksCaseInsensitively() {
        val found = DemoAccounts.findByEmail("USER1@DEMO.DASISIHEUNG.COM")
        assertNotNull(found)
        assertEquals("최팝업", found?.name)
        assertEquals(UserRole.CREATOR, found?.role)

        val provider = DemoAccounts.findByEmail("  provider1@demo.dasisiheung.com  ")
        assertNotNull(provider)
        assertEquals("김정왕", provider?.name)
        assertEquals(UserRole.PROVIDER, provider?.role)

        assertNull(DemoAccounts.findByEmail("unknown@example.com"))
    }

    @Test
    fun optInLiveBackendPingAndLoginCheck() {
        if (System.getProperty("test.live") != "true") {
            // Skipped by default; enabled with -Dtest.live=true
            return
        }

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        val retrofit = backendRetrofit(DemoAccounts.BACKEND_URL + "/", okHttp)
        val systemApi = retrofit.create<SystemApi>()
        val authApi = retrofit.create<RemoteAuthApi>()

        runBlocking {
            // 1. Verify system ping on live server
            val ping = systemApi.ping()
            assertTrue(ping.success)
            assertEquals("OK", ping.data?.status)

            // 2. Verify login with demo account on live server
            val loginResponse = authApi.login(LoginRequest(DemoAccounts.USER1.email, DemoAccounts.DEFAULT_PASSWORD))
            assertTrue("Live login response should be successful: ${loginResponse.code()}", loginResponse.isSuccessful)
            val body = loginResponse.body()
            assertNotNull(body)
            assertEquals(true, body!!.success)
            val tokens = body.data
            assertNotNull(tokens)
            assertEquals("최팝업", tokens!!.member.name)
            assertEquals("USER", tokens.member.role)
        }
    }
}
