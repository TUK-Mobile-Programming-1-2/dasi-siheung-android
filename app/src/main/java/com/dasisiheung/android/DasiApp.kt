package com.dasisiheung.android

import android.app.Application
import android.content.Context
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.FakeNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.FakePhotoRecordRepository
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.remote.ApiClient
import com.dasisiheung.android.core.data.remote.DasiApi
import com.dasisiheung.android.core.data.remote.RemoteAccountRepository
import com.dasisiheung.android.core.data.remote.RemoteApplicationRepository
import com.dasisiheung.android.core.data.remote.RemoteChatRepository
import com.dasisiheung.android.core.data.remote.RemoteChatRoomRepository
import com.dasisiheung.android.core.data.remote.RemoteCommunityRepository
import com.dasisiheung.android.core.data.remote.RemoteInboxRepository
import com.dasisiheung.android.core.data.remote.RemoteReviewRepository
import com.dasisiheung.android.core.data.remote.RemoteSpaceRepository
import com.dasisiheung.android.core.data.remote.RemoteSupportRepository
import com.dasisiheung.android.core.data.remote.UnreadBadge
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

    override fun onCreate() {
        super.onCreate()
        chatNotifier.start(this)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun themeModeRepository(@ApplicationContext context: Context) = ThemeModeRepository(context)

    // ───── 백엔드 연결 ─────
    @Provides @Singleton fun tokenStore(@ApplicationContext context: Context) = TokenStore(context)
    @Provides @Singleton fun dasiApi(tokenStore: TokenStore): DasiApi = ApiClient.create(BuildConfig.API_BASE_URL, tokenStore)
    @Provides @Singleton fun authRepository(api: DasiApi, tokenStore: TokenStore) = AuthRepository(api, tokenStore)

    // 02 공통. 서버에 없는 알림 설정·전후 사진 기록은 모의 구현을 그대로 쓴다.
    @Provides @Singleton fun accountRepository(api: DasiApi, auth: AuthRepository, @ApplicationContext context: Context): AccountRepository =
        RemoteAccountRepository(api, auth, context)
    @Provides @Singleton fun notificationSettingsRepository(): NotificationSettingsRepository = FakeNotificationSettingsRepository()
    @Provides @Singleton fun unreadBadge(api: DasiApi) = UnreadBadge(api)
    @Provides @Singleton fun chatRepository(api: DasiApi, badge: UnreadBadge): ChatRepository = RemoteChatRepository(api, badge)
    @Provides @Singleton fun supportRepository(api: DasiApi, auth: AuthRepository, @ApplicationContext context: Context): SupportRepository =
        RemoteSupportRepository(api, auth, context)
    @Provides @Singleton fun photoRecordRepository(): PhotoRecordRepository = FakePhotoRecordRepository()

    // 03 탐색·신청
    @Provides @Singleton fun spaceRepository(api: DasiApi, auth: AuthRepository): SpaceRepository = RemoteSpaceRepository(api, auth)
    @Provides @Singleton fun applicationRepository(api: DasiApi): ApplicationRepository = RemoteApplicationRepository(api)
    @Provides @Singleton fun inboxRepository(): InboxRepository = RemoteInboxRepository()
    @Provides @Singleton fun chatRoomRepository(api: DasiApi, badge: UnreadBadge): ChatRoomRepository = RemoteChatRoomRepository(api, badge)

    // 05 내 활동(후기). 신청 내역·찜한 공간은 03 저장소를 같이 쓴다.
    @Provides @Singleton fun reviewRepository(api: DasiApi, auth: AuthRepository): ReviewRepository = RemoteReviewRepository(api, auth)

    // 04 커뮤니티
    @Provides @Singleton fun communityRepository(api: DasiApi, auth: AuthRepository): CommunityRepository = RemoteCommunityRepository(api, auth)
}
