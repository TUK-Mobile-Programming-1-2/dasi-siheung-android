package com.dasisiheung.android

import android.content.Context
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.BuildConfig as CoreDataBuildConfig
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.auth.AuthRepository as TabAuthRepository
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ApplicationDraftCleanup
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.remote.ApiClient
import com.dasisiheung.android.core.data.remote.DasiApi
import com.dasisiheung.android.core.data.remote.ImageUrlResolver
import com.dasisiheung.android.core.data.remote.PreferencesApplicationDraftStore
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
    @Provides @Singleton fun dasiApi(calls: AuthorizedCalls): DasiApi = ApiClient.create(CoreDataBuildConfig.API_BASE_URL.trimEnd('/'), calls)
    @Provides @Singleton fun imageUrlResolver() = ImageUrlResolver(CoreDataBuildConfig.API_BASE_URL)
    @Provides @Singleton fun tabAuth(tokenStore: TokenStore) = TabAuthRepository(tokenStore)
    @Provides @Singleton fun unreadBadge(api: DasiApi) = UnreadBadge(api)

    // 03 탐색·신청
    @Provides @Singleton fun remoteSpaces(api: DasiApi, auth: TabAuthRepository, imageUrls: ImageUrlResolver) =
        RemoteSpaceRepository(api, auth, imageUrls)
    @Provides fun spaceRepository(repository: RemoteSpaceRepository): SpaceRepository = repository
    @Provides @Singleton
    fun remoteApplications(
        @ApplicationContext context: Context,
        api: DasiApi,
        auth: TabAuthRepository,
        imageUrls: ImageUrlResolver,
    ) = RemoteApplicationRepository(
        api, imageUrls, auth,
        PreferencesApplicationDraftStore(context.getSharedPreferences("application_drafts", Context.MODE_PRIVATE)),
    )
    @Provides fun applicationRepository(repository: RemoteApplicationRepository): ApplicationRepository = repository
    @Provides fun applicationDraftCleanup(repository: RemoteApplicationRepository): ApplicationDraftCleanup = repository
    @Provides @Singleton fun inboxRepository(api: DasiApi): InboxRepository = RemoteInboxRepository(api)
    @Provides @Singleton
    fun blockList(api: DasiApi, calls: AuthorizedCalls) =
        ServerBlockList(api, sessionScope = { calls.snapshot.value.scope })
    @Provides @Singleton
    fun remoteChatRooms(api: DasiApi, badge: UnreadBadge, blocks: ServerBlockList, imageUrls: ImageUrlResolver) =
        RemoteChatRoomRepository(api, badge, imageUrls, blocks)
    @Provides fun chatRoomRepository(repository: RemoteChatRoomRepository): ChatRoomRepository = repository

    @Provides @Singleton
    fun accountScopedRepositories(
        spaces: RemoteSpaceRepository,
        applications: RemoteApplicationRepository,
        rooms: RemoteChatRoomRepository,
        blocks: ServerBlockList,
    ): List<AccountScoped> = listOf(spaces, applications, rooms, blocks)

    // 05 내 활동(후기). 신청 내역·찜한 공간은 03 저장소를 같이 쓴다.
    @Provides @Singleton
    fun reviewRepository(api: DasiApi, auth: TabAuthRepository, imageUrls: ImageUrlResolver): ReviewRepository =
        RemoteReviewRepository(api, auth, imageUrls)

    // 04 커뮤니티
    @Provides @Singleton
    fun communityRepository(
        @ApplicationContext context: Context,
        api: DasiApi,
        auth: TabAuthRepository,
        blocks: ServerBlockList,
        imageUrls: ImageUrlResolver,
    ): CommunityRepository = RemoteCommunityRepository(api, auth, imageUrls, context.contentResolver, blocks)
}
