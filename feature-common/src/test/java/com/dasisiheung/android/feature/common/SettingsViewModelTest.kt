package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeStore
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AppCacheCleaner
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.IMAGE_CACHE_DIR
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingAuthenticatedSession
import com.dasisiheung.android.core.data.common.PendingNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.clearDiskCacheSafely
import com.dasisiheung.android.core.data.common.directorySizeBytes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** 설정 ViewModel: Coil 3 안전 캐시 정리(image_cache 보존·메모리/디스크 캐시 초기화) 및 번호 변경 노출 차단 검증. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeThemeModeStore : ThemeModeStore {
        private val flow = MutableStateFlow(ThemeMode.SYSTEM)
        override val themeMode: Flow<ThemeMode> = flow
        override suspend fun setThemeMode(mode: ThemeMode) { flow.value = mode }
    }

    @Test fun `캐시 삭제는 메모리와 디스크 캐시를 비우고 image_cache 폴더를 보존한다`() = runTest(dispatcher) {
        val cacheDir = folder.newFolder("cache")
        val coilDir = cacheDir.resolve(IMAGE_CACHE_DIR).apply { mkdirs() }
        val coilJournal = coilDir.resolve("journal").apply { writeText("coil-journal") }
        val coilEntry = coilDir.resolve("entry.0").apply { writeText("cached-image-bytes") }
        val mapDir = cacheDir.resolve("map_tiles").apply { mkdirs() }
        val mapTile = mapDir.resolve("tile.bin").apply { writeText("tile-payload") }
        val tempFile = cacheDir.resolve("upload.tmp").apply { writeText("temp-payload") }

        var memoryClears = 0
        var diskClears = 0
        val cleaner = object : AppCacheCleaner {
            override suspend fun measureBytes(): Long = directorySizeBytes(cacheDir)
            override fun clearMemoryCache() { memoryClears++ }
            override suspend fun clearDiskCache() = clearDiskCacheSafely(
                cacheDir = cacheDir,
                clearImageDiskCache = {
                    diskClears++
                    // Coil DiskCache.clear()는 캐시 항목만 지우고 저널과 폴더 구조는 유지한다.
                    coilEntry.delete()
                },
                ioDispatcher = dispatcher,
            )
        }

        val initialSize = directorySizeBytes(cacheDir)
        assertTrue(initialSize > 0L)

        val vm = SettingsViewModel(
            account = PendingAccountRepository(PendingAuthenticatedSession()),
            notifications = PendingNotificationSettingsRepository(),
            themeModes = FakeThemeModeStore(),
            cacheCleaner = cleaner,
        )
        advanceUntilIdle()
        assertEquals(initialSize, vm.cacheBytes.value)

        var doneCount = 0
        vm.clearCache { doneCount++ }
        advanceUntilIdle()

        assertEquals(1, memoryClears)
        assertEquals(1, diskClears)
        assertEquals(1, doneCount)
        assertTrue("활성 Coil image_cache 폴더는 직접 삭제하면 안 된다", coilDir.isDirectory)
        assertTrue("Coil 저널 파일은 보존되어야 한다", coilJournal.exists())
        assertFalse("Coil diskCache.clear()가 항목을 비워야 한다", coilEntry.exists())
        assertFalse("임시 지도 캐시 폴더는 삭제되어야 한다", mapDir.exists())
        assertFalse(mapTile.exists())
        assertFalse("기타 임시 파일은 삭제되어야 한다", tempFile.exists())
        assertEquals(coilJournal.length(), vm.cacheBytes.value)
    }

    @Test fun `디스크 캐시 API 오류가 나도 나머지 임시 파일 정리와 완료 콜백이 동작한다`() = runTest(dispatcher) {
        val cacheDir = folder.newFolder("cache-fault")
        val coilDir = cacheDir.resolve(IMAGE_CACHE_DIR).apply { mkdirs() }
        val coilJournal = coilDir.resolve("journal").apply { writeText("journal") }
        val tempFile = cacheDir.resolve("stale.tmp").apply { writeText("123456") }

        var memoryClears = 0
        val cleaner = object : AppCacheCleaner {
            override suspend fun measureBytes(): Long = directorySizeBytes(cacheDir)
            override fun clearMemoryCache() { memoryClears++ }
            override suspend fun clearDiskCache() = clearDiskCacheSafely(
                cacheDir = cacheDir,
                clearImageDiskCache = { error("disk cache unavailable") },
                ioDispatcher = dispatcher,
            )
        }

        val vm = SettingsViewModel(
            account = PendingAccountRepository(PendingAuthenticatedSession()),
            notifications = PendingNotificationSettingsRepository(),
            themeModes = FakeThemeModeStore(),
            cacheCleaner = cleaner,
        )
        advanceUntilIdle()

        var doneCount = 0
        vm.clearCache { doneCount++ }
        advanceUntilIdle()

        assertEquals(1, memoryClears)
        assertEquals(1, doneCount)
        assertTrue(coilDir.isDirectory)
        assertTrue(coilJournal.exists())
        assertFalse(tempFile.exists())
        assertEquals(coilJournal.length(), vm.cacheBytes.value)
    }

    @Test fun `캐시 삭제 진행 중 연타해도 한 번만 실행된다`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var memoryClears = 0
        var diskClears = 0
        val cleaner = object : AppCacheCleaner {
            override suspend fun measureBytes(): Long = 0L
            override fun clearMemoryCache() { memoryClears++ }
            override suspend fun clearDiskCache() {
                diskClears++
                gate.await()
            }
        }
        val vm = SettingsViewModel(
            account = PendingAccountRepository(PendingAuthenticatedSession()),
            notifications = PendingNotificationSettingsRepository(),
            themeModes = FakeThemeModeStore(),
            cacheCleaner = cleaner,
        )
        advanceUntilIdle()

        var doneCount = 0
        vm.clearCache { doneCount++ }
        vm.clearCache { doneCount++ }
        runCurrent()
        assertEquals(1, memoryClears)
        assertEquals(1, diskClears)
        assertEquals(0, doneCount)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, doneCount)
    }

    @Test fun `번호 변경 미지원 저장소와 비활성 내비게이션에서는 설정 행이 비활성화된다`() = runTest(dispatcher) {
        val dummyCleaner = object : AppCacheCleaner {
            override suspend fun measureBytes(): Long = 0L
            override fun clearMemoryCache() = Unit
            override suspend fun clearDiskCache() = Unit
        }
        val pendingVm = SettingsViewModel(
            account = PendingAccountRepository(PendingAuthenticatedSession()),
            notifications = PendingNotificationSettingsRepository(),
            themeModes = FakeThemeModeStore(),
            cacheCleaner = dummyCleaner,
        )
        assertFalse(pendingVm.phoneChangeAvailable)
        assertFalse(isPhoneChangeEnabled(pendingVm.phoneChangeAvailable) {})

        val fakeVm = SettingsViewModel(
            account = FakeAccountRepository(FixtureAuthenticatedSession(AccountRole.CREATOR)),
            notifications = PendingNotificationSettingsRepository(),
            themeModes = FakeThemeModeStore(),
            cacheCleaner = dummyCleaner,
        )
        assertTrue(fakeVm.phoneChangeAvailable)
        assertFalse(isPhoneChangeEnabled(fakeVm.phoneChangeAvailable, null))
        assertTrue(isPhoneChangeEnabled(fakeVm.phoneChangeAvailable) {})
        assertTrue(PHONE_CHANGE_UNAVAILABLE_SUBTITLE.isNotBlank())
    }
}
