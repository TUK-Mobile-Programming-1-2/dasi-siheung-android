package com.dasisiheung.android

import android.app.Application
import android.content.Context
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.kakao.vectormap.KakaoMapSdk
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

@HiltAndroidApp
class DasiApp : Application() {
    @Inject lateinit var chatNotifier: ChatNotifier
    @Inject lateinit var pushTokens: PushTokenRegistrar
    @Inject lateinit var accountCleaner: AccountStateCleaner

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotEmpty()) KakaoMapSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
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
}
