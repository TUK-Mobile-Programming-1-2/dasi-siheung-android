package com.dasisiheung.android

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.ThemeModeStore
import com.dasisiheung.android.core.data.common.AppCacheCleaner
import com.dasisiheung.android.core.data.common.IMAGE_CACHE_DIR
import com.dasisiheung.android.feature.explore.KakaoMapStartup
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import okio.Path.Companion.toOkioPath

@HiltAndroidApp
class DasiApp : Application(), SingletonImageLoader.Factory {
    @Inject lateinit var chatNotifier: ChatNotifier
    @Inject lateinit var pushTokens: PushTokenRegistrar
    @Inject lateinit var accountCleaner: AccountStateCleaner

    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .memoryCache {
            MemoryCache.Builder().maxSizePercent(context, 0.20).build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve(IMAGE_CACHE_DIR).toOkioPath())
                .maxSizeBytes(50L * 1024 * 1024)
                .build()
        }
        .crossfade(150)
        .build()

    override fun onCreate() {
        super.onCreate()
        // Never let the map SDK crash app start (it has no x86/x86_64 native library); the map screen falls back instead.
        KakaoMapStartup.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        accountCleaner.start()
        chatNotifier.start(this)
        pushTokens.start()
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun themeModeRepository(@ApplicationContext context: Context) = ThemeModeRepository(context)

    @Provides
    fun themeModeStore(repository: ThemeModeRepository): ThemeModeStore = repository

    @Provides
    @Singleton
    fun appCacheCleaner(@ApplicationContext context: Context): AppCacheCleaner = AndroidAppCacheCleaner(context)
}
