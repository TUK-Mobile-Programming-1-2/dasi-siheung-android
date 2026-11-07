package com.dasisiheung.android.core.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import retrofit2.create
import java.io.File
import java.util.concurrent.TimeUnit

class DemoAccountsTest {

    /** Demo credentials live in debug source sets only. In any source set a release build compiles, they would ship in the APK. */
    @Test
    fun demoDataStaysOutOfReleaseSources() {
        // Gradle runs tests from the module directory, an IDE may run them from the repository root.
        val repoRoot = if (File("settings.gradle.kts").isFile) File(".") else File("..")
        val modules = repoRoot.listFiles().orEmpty().filter { File(it, "src/main").isDirectory }
        assertTrue("no modules found from ${repoRoot.absolutePath}", modules.any { it.name == "core-data" } && modules.any { it.name == "feature-auth" })
        val roots = modules.flatMap { listOf(File(it, "src/main"), File(it, "src/release")) }
        // The release stub's DemoAccountSelector and DemoAccountSummary are empty functions and match none of these.
        // Member names are left out: ordinary UI text can contain them, and the other values already catch the data moving back.
        val forbidden = listOf("DemoAccounts", "DemoAccount(", "DEFAULT_PASSWORD", "demo.dasisiheung.com", DemoAccounts.DEFAULT_PASSWORD)
        val leaks = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java", "xml") }
                .filter { file -> file.readText().let { text -> forbidden.any(text::contains) } }.toList()
        }
        assertEquals(emptyList<File>(), leaks) // paths only: never print the matched value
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
