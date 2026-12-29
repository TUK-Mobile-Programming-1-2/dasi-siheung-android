package com.dasisiheung.android

import android.content.Context
import coil3.SingletonImageLoader
import com.dasisiheung.android.core.data.common.AppCacheCleaner
import com.dasisiheung.android.core.data.common.clearDiskCacheSafely
import com.dasisiheung.android.core.data.common.directorySizeBytes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coil 3 공식 가이드에 따라 메모리·디스크 캐시를 API로 비우고,
 * 활성 `image_cache` 저널 디렉터리를 제외한 임시 파일만 삭제하는 앱 전역 캐시 정리 구현.
 */
@Singleton
class AndroidAppCacheCleaner @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AppCacheCleaner {
    override suspend fun measureBytes(): Long = withContext(Dispatchers.IO) {
        directorySizeBytes(context.cacheDir)
    }

    override fun clearMemoryCache() {
        runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
    }

    override suspend fun clearDiskCache() {
        clearDiskCacheSafely(
            cacheDir = context.cacheDir,
            clearImageDiskCache = { SingletonImageLoader.get(context).diskCache?.clear() },
        )
    }
}
