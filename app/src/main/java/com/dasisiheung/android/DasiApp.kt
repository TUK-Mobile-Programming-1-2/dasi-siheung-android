package com.dasisiheung.android

import android.app.Application
import android.content.Context
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FakeChatRepository
import com.dasisiheung.android.core.data.common.FakeNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.FakePhotoRecordRepository
import com.dasisiheung.android.core.data.common.FakeSupportRepository
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeChatRoomRepository
import com.dasisiheung.android.core.data.explore.FakeInboxRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.SpaceRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@HiltAndroidApp
class DasiApp : Application()

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun themeModeRepository(@ApplicationContext context: Context) = ThemeModeRepository(context)

    // FAKE: 02 공통 모의 저장소. 서버 API가 연결되면 실제 구현으로 바꾼다.
    @Provides @Singleton fun accountRepository(): AccountRepository = FakeAccountRepository()
    @Provides @Singleton fun notificationSettingsRepository(): NotificationSettingsRepository = FakeNotificationSettingsRepository()
    @Provides @Singleton fun chatRepository(): ChatRepository = FakeChatRepository()
    @Provides @Singleton fun supportRepository(): SupportRepository = FakeSupportRepository()
    @Provides @Singleton fun photoRecordRepository(): PhotoRecordRepository = FakePhotoRecordRepository()

    // FAKE: 03 탐색·신청 모의 저장소. 서버 API가 연결되면 실제 구현으로 바꾼다.
    @Provides @Singleton fun spaceRepository(): SpaceRepository = FakeSpaceRepository()
    @Provides @Singleton fun applicationRepository(): ApplicationRepository = FakeApplicationRepository()
    @Provides @Singleton fun inboxRepository(): InboxRepository = FakeInboxRepository()
    @Provides @Singleton fun chatRoomRepository(): ChatRoomRepository = FakeChatRoomRepository()
}
