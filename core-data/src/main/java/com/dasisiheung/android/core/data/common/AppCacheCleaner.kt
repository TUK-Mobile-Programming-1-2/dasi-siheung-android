package com.dasisiheung.android.core.data.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Coil 3 디스크 캐시 디렉터리 이름. 활성 저널 보호를 위해 직접 삭제에서 제외한다. */
const val IMAGE_CACHE_DIR = "image_cache"

/** 앱 캐시(이미지 메모리·디스크 캐시 및 임시 파일) 크기 조회와 안전한 삭제 계약. */
interface AppCacheCleaner {
    suspend fun measureBytes(): Long
    fun clearMemoryCache()
    suspend fun clearDiskCache()

    suspend fun clearAll() {
        clearMemoryCache()
        clearDiskCache()
    }
}

/** [dir] 내부 파일·하위 폴더를 삭제하되 [dir] 자체와 [except] 이름의 항목은 유지한다. */
fun clearDirectoryContents(dir: File?, except: String? = null) {
    if (dir == null || !dir.isDirectory) return
    dir.listFiles()?.filterNot { it.name == except }?.forEach { it.deleteRecursively() }
}

/** [dir] 내부 모든 파일의 총 바이트 크기를 계산한다. */
fun directorySizeBytes(dir: File?): Long {
    if (dir == null || !dir.isDirectory) return 0L
    return dir.walkBottomUp().filter(File::isFile).sumOf(File::length)
}

/**
 * Coil 3 디스크 캐시를 API로 비우고, 활성 [IMAGE_CACHE_DIR] 폴더를 제외한 나머지 임시 파일만 삭제한다.
 * 두 정리 단계는 독립적으로 실패를 격리해 한쪽 오류가 다른 정리를 막지 않도록 한다.
 */
suspend fun clearDiskCacheSafely(
    cacheDir: File?,
    clearImageDiskCache: () -> Unit,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    withContext(ioDispatcher) {
        runCatching(clearImageDiskCache)
        runCatching { clearDirectoryContents(cacheDir, except = IMAGE_CACHE_DIR) }
    }
}
