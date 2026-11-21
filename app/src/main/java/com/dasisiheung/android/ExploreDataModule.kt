package com.dasisiheung.android

import android.content.Context
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.auth.AuthRepository as TabAuthRepository
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.remote.ApiClient
import com.dasisiheung.android.core.data.remote.DasiApi
import com.dasisiheung.android.core.data.remote.RemoteApplicationRepository
import com.dasisiheung.android.core.data.remote.RemoteChatRoomRepository
import com.dasisiheung.android.core.data.remote.RemoteCommunityRepository
import com.dasisiheung.android.core.data.remote.RemoteInboxRepository
import com.dasisiheung.android.core.data.remote.RemoteReviewRepository
import com.dasisiheung.android.core.data.remote.RemoteSpaceRepository
import com.dasisiheung.android.core.data.remote.ServerBlockList
import com.dasisiheung.android.core.data.remote.UnreadBadge
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 03 탐색·신청, 04 커뮤니티, 05 내 활동 저장소. 디버그·릴리스 공통.
 *
 * 로그인·세션·02 공통 저장소는 01 인증의 [CommonDataModule](변형별)이 제공하고, 여기서는 같은 세션 파일의 토큰으로
 * 서버(DasiApi)를 부른다. 디버그 빌드는 서버 로그인이 없는 미리보기 세션이라 토큰이 없어 이 화면들의 서버 요청은 401로 끝난다.
 */
@Module
@InstallIn(SingletonComponent::class)
object ExploreDataModule {
    @Provides @Singleton fun tokenStore() = TokenStore()
    @Provides @Singleton fun dasiApi(calls: com.dasisiheung.android.core.data.AuthorizedCalls): DasiApi = ApiClient.create(com.dasisiheung.android.core.data.BuildConfig.API_BASE_URL.trimEnd('/'), calls)
    @Provides @Singleton fun tabAuth(tokenStore: TokenStore) = TabAuthRepository(tokenStore)
    @Provides @Singleton fun unreadBadge(api: DasiApi) = UnreadBadge(api)

    // 03 탐색·신청
    @Provides @Singleton fun spaceRepository(api: DasiApi, auth: TabAuthRepository): SpaceRepository = RemoteSpaceRepository(api, auth)
    @Provides @Singleton fun applicationRepository(@ApplicationContext context: Context, api: DasiApi, auth: TabAuthRepository): ApplicationRepository =
        RemoteApplicationRepository(api, auth, com.dasisiheung.android.core.data.remote.PreferencesApplicationDraftStore(context.getSharedPreferences("application_drafts", Context.MODE_PRIVATE)))
    @Provides @Singleton fun inboxRepository(api: DasiApi): InboxRepository = RemoteInboxRepository(api)
    @Provides @Singleton
    fun blockList(api: DasiApi, calls: AuthorizedCalls) =
        ServerBlockList(api, sessionScope = { calls.snapshot.value.scope })
    @Provides @Singleton fun chatRoomRepository(api: DasiApi, badge: UnreadBadge, blocks: com.dasisiheung.android.core.data.remote.ServerBlockList): ChatRoomRepository = RemoteChatRoomRepository(api, badge, blocks)

    // 05 내 활동(후기). 신청 내역·찜한 공간은 03 저장소를 같이 쓴다.
    @Provides @Singleton fun reviewRepository(api: DasiApi, auth: TabAuthRepository): ReviewRepository = RemoteReviewRepository(api, auth)

    // 04 커뮤니티
    @Provides @Singleton fun communityRepository(@ApplicationContext context: Context, api: DasiApi, auth: TabAuthRepository, blocks: com.dasisiheung.android.core.data.remote.ServerBlockList): CommunityRepository = RemoteCommunityRepository(api, auth, context.contentResolver, blocks)
}
