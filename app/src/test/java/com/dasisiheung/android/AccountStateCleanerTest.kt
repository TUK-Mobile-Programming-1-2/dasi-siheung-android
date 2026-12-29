package com.dasisiheung.android

import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.common.IMAGE_CACHE_DIR
import com.dasisiheung.android.core.data.common.clearDirectoryContents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccountStateCleanerTest {
    @get:Rule
    val folder = TemporaryFolder()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun clearsOnLogoutAndAccountSwitchButNotInitialSignIn() = runTest {
        val session = MutableStateFlow<SessionState>(SessionState.Unknown)
        var cleared = 0
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            observeAccountChanges(session) { cleared++ }
        }
        assertEquals(0, cleared)

        // Initial sign-in does not trigger cleanup
        session.value = SessionState.LoggedIn(memberId = 10L, name = "A", email = "a@example.com", role = "USER")
        assertEquals(0, cleared)

        // Same member re-emission does not trigger cleanup
        session.value = SessionState.LoggedIn(memberId = 10L, name = "A", email = "a@example.com", role = "USER")
        assertEquals(0, cleared)

        // Logout / withdrawal clears previous account state & disk cache
        session.value = SessionState.LoggedOut
        assertEquals(1, cleared)

        // Signing in fresh after logout does not clear newly fetched data
        session.value = SessionState.LoggedIn(memberId = 20L, name = "B", email = "b@example.com", role = "PROVIDER")
        assertEquals(1, cleared)

        // Direct switch between two accounts clears previous account state
        session.value = SessionState.LoggedIn(memberId = 30L, name = "C", email = "c@example.com", role = "USER")
        assertEquals(2, cleared)

        job.cancel()
    }

    @Test
    fun coldFlowSequenceTriggersClearOnlyWhenLeavingSignedInMember() = runTest {
        val observed = mutableListOf<String>()
        val flow = flowOf(
            SessionState.Unknown,
            SessionState.LoggedIn(memberId = 1L, name = "A", email = "a@example.com", role = "USER"),
            SessionState.LoggedIn(memberId = 1L, name = "A", email = "a@example.com", role = "USER"),
            SessionState.LoggedIn(memberId = 2L, name = "B", email = "b@example.com", role = "PROVIDER"),
            SessionState.LoggedOut,
        )
        observeAccountChanges(flow) { observed += "cleared" }
        assertEquals(listOf("cleared", "cleared"), observed)

        // 지울 대상(이전 회원의 기기 저장 초안)을 알 수 있게 떠나는 회원 번호를 넘긴다.
        val left = mutableListOf<Long>()
        observeAccountChanges(flow) { previous -> left += previous }
        assertEquals(listOf(1L, 2L), left)
    }

    @Test
    fun clearDirectoryContentsDeletesFilesAndSubdirsWhileKeepingCacheDir() {
        val dir = folder.newFolder("cache")
        val nestedDir = dir.resolve("image_cache").apply { mkdirs() }
        val nestedFile = nestedDir.resolve("thumb.jpg").apply { writeText("cached") }
        val topFile = dir.resolve("map.bin").apply { writeText("tiles") }

        clearDirectoryContents(dir)

        assertTrue(dir.isDirectory)
        assertFalse(nestedDir.exists())
        assertFalse(nestedFile.exists())
        assertFalse(topFile.exists())
        assertEquals(0, dir.listFiles()?.size ?: -1)
    }

    @Test
    fun clearDirectoryContentsLeavesCoilDirectoryForCoilToClear() {
        val dir = folder.newFolder("cache")
        val coilDirectory = dir.resolve(IMAGE_CACHE_DIR).apply { mkdirs() }
        val mapFile = dir.resolve("map.bin").apply { writeText("tiles") }

        clearDirectoryContents(dir, except = IMAGE_CACHE_DIR)

        assertTrue(coilDirectory.isDirectory)
        assertFalse(mapFile.exists())
    }
}
