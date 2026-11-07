package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.ApiError
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.RemoteCallException
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePhotoViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun failingWith(e: Exception) = object : AccountRepository by PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)) {
        override suspend fun changeProfilePhoto(uri: String) = throw e
    }
    private fun serverCode(code: String, kind: ApiResult.Kind = ApiResult.Kind.SERVER, status: Int? = 400) =
        failingWith(RemoteCallException(ApiResult.Failure(kind, status, ApiError(code))))
    private fun messageFor(repo: AccountRepository): String? {
        var shown: String? = null
        ProfileViewModel(repo).changePhoto("content://picked/1") { shown = it }
        dispatcher.scheduler.advanceUntilIdle()
        return shown
    }

    @Test fun `사진을 바꾸고 지우면 프로필에 반영하고 알린다`() = runTest(dispatcher) {
        val vm = ProfileViewModel(FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)))
        val shown = mutableListOf<String>()
        vm.changePhoto("content://picked/1") { shown += it }
        advanceUntilIdle()
        assertEquals("content://picked/1", vm.profile.value.photoUrl)
        vm.removePhoto { shown += it }
        advanceUntilIdle()
        assertNull(vm.profile.value.photoUrl)
        assertEquals(listOf(PHOTO_CHANGED, PHOTO_REMOVED), shown)
        assertFalse(vm.busy.value)
    }

    @Test fun `형식·크기 위반은 제한을, 그 밖의 실패는 다시 시도를 안내한다`() {
        assertEquals(PHOTO_LIMITS, messageFor(failingWith(UploadRejectedException("invalid file size"))))
        assertEquals(PHOTO_LIMITS, messageFor(failingWith(RemoteCallException(ApiResult.Failure(ApiResult.Kind.HTTP, 413)))))
        assertEquals(PHOTO_LIMITS, messageFor(serverCode("UNSUPPORTED_FILE_TYPE")))
        assertEquals(PHOTO_LIMITS, messageFor(serverCode("FILE_TOO_LARGE", status = 413)))
        assertEquals(PHOTO_LIMITS, messageFor(serverCode("FILE_REQUIRED")))
        // Over the limit while streaming (size unknown up front): core-data reports NETWORK with the server's code.
        assertEquals(PHOTO_LIMITS, messageFor(serverCode("FILE_TOO_LARGE", ApiResult.Kind.NETWORK, null)))
        assertEquals(PHOTO_CHANGE_FAILED, messageFor(failingWith(RemoteCallException(ApiResult.Failure(ApiResult.Kind.NETWORK)))))
    }

    @Test fun `삭제 실패는 삭제 실패를 안내하고 busy를 푼다`() = runTest(dispatcher) {
        val vm = ProfileViewModel(PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR))) // refuses every write
        var shown: String? = null
        vm.removePhoto { shown = it }
        advanceUntilIdle()
        assertEquals(PHOTO_REMOVE_FAILED, shown); assertFalse(vm.busy.value)
    }

    @Test fun `처리 중에는 저장도 사진 동작도 시작하지 않는다`() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        var saves = 0; var photos = 0
        val slow = object : AccountRepository by PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)) {
            override suspend fun updateProfile(nickname: String, intro: String) { saves++; release.await() }
            override suspend fun changeProfilePhoto(uri: String) { photos++ }
        }
        val vm = ProfileViewModel(slow)
        vm.save("닉", "소개", {}, {})
        assertNull(vm.save("닉", "소개", {}, {})) // same frame, before the first save even started
        vm.changePhoto("a") {}
        runCurrent()
        assertEquals(1, saves); assertEquals(0, photos); assertTrue(vm.busy.value)
        release.complete(Unit); advanceUntilIdle()
        assertFalse(vm.busy.value)
    }

    @Test fun `전송 중 두 번째 요청은 무시한다`() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val slow = object : AccountRepository by PendingAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)) {
            override suspend fun changeProfilePhoto(uri: String) { calls++; release.await() }
        }
        val vm = ProfileViewModel(slow)
        vm.changePhoto("a") {}
        vm.changePhoto("b") {}
        runCurrent()
        assertTrue(vm.busy.value); assertEquals(1, calls)
        release.complete(Unit); advanceUntilIdle()
        assertFalse(vm.busy.value)
    }
}
