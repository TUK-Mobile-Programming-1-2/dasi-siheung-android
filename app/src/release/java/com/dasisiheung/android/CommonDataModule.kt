package com.dasisiheung.android

import android.content.Context
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.auth.StoredSession
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.RemoteAccountRepository
import com.dasisiheung.android.core.data.common.RemoteChatRepository
import com.dasisiheung.android.core.data.common.RemoteNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.RemotePhotoRecordRepository
import com.dasisiheung.android.core.data.common.RemoteSupportRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.remote.MobileRemote
import com.dasisiheung.android.core.data.remote.mobileRemote
import com.dasisiheung.android.core.data.serverSession
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Release bindings: real login, session and common repositories against the server. What the server has no endpoint
 * for stays PENDING inside them: no fake account, nothing claimed as saved.
 */
@Module
@InstallIn(SingletonComponent::class)
object CommonDataModule {
    @Provides @Singleton fun serverSessionInstance(
        @ApplicationContext context: Context,
        tokenStore: TokenStore,
        pushTokens: com.dasisiheung.android.PushTokenRegistrar,
    ): ServerSession = serverSession(context, beforeSignOut = { pushTokens.unregisterNow() }, onTokensChanged = { tokens ->
        if (tokens != null) { // 토큰은 넘기지 않는다: 화면용 계정 정보만 복사
            tokenStore.save(
                StoredSession(
                    memberId = tokens.memberId ?: 0L,
                    name = tokens.name.orEmpty(),
                    email = tokens.email.orEmpty(),
                    role = tokens.role ?: "USER",
                )
            )
        } else {
            tokenStore.clear()
        }
    })
    @Provides fun auth(session: ServerSession): AuthRepository = session
    @Provides fun session(session: ServerSession): AuthenticatedSession = session
    @Provides fun authorizedCalls(session: ServerSession): AuthorizedCalls = session // for SessionAuthInterceptor
    @Provides @Singleton fun remote(): MobileRemote = mobileRemote()
    @Provides @Singleton fun account(@ApplicationContext context: Context, session: ServerSession, remote: MobileRemote): AccountRepository =
        RemoteAccountRepository(session, session, remote.members, remote.profileImages, context.contentResolver)
    @Provides @Singleton fun notifications(session: ServerSession, remote: MobileRemote): NotificationSettingsRepository =
        RemoteNotificationSettingsRepository(session, remote.members)
    @Provides @Singleton fun chat(session: ServerSession, remote: MobileRemote, badge: com.dasisiheung.android.core.data.remote.UnreadBadge, blocks: com.dasisiheung.android.core.data.remote.ServerBlockList): ChatRepository =
        RemoteChatRepository(session, remote.conversations, badge = badge, blocks = blocks)
    @Provides @Singleton fun support(@ApplicationContext context: Context, session: ServerSession, remote: MobileRemote, blocks: com.dasisiheung.android.core.data.remote.ServerBlockList): SupportRepository = RemoteSupportRepository(session, remote.reports, remote.community, remote.faqs, blocks, remote.inquiries, context.contentResolver)
    @Provides @Singleton fun photoRecord(@ApplicationContext context: Context, session: ServerSession, remote: MobileRemote): PhotoRecordRepository =
        RemotePhotoRecordRepository(session, remote.applications, context.contentResolver)
}
