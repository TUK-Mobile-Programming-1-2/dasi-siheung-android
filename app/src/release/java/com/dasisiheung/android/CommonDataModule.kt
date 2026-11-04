package com.dasisiheung.android

import android.content.Context
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingChatRepository
import com.dasisiheung.android.core.data.common.PendingNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PendingPhotoRecordRepository
import com.dasisiheung.android.core.data.common.PendingSupportRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import com.dasisiheung.android.core.data.serverSession
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Release bindings: real login and session against the server. The 02 common repositories stay PENDING until their
 * backend contracts are wired: no fake account, nothing claimed as saved.
 */
@Module
@InstallIn(SingletonComponent::class)
object CommonDataModule {
    @Provides @Singleton fun serverSessionInstance(@ApplicationContext context: Context): ServerSession = serverSession(context)
    @Provides fun auth(session: ServerSession): AuthRepository = session
    @Provides fun session(session: ServerSession): AuthenticatedSession = session
    @Provides @Singleton fun account(session: AuthenticatedSession): AccountRepository = PendingAccountRepository(session)
    @Provides @Singleton fun notifications(): NotificationSettingsRepository = PendingNotificationSettingsRepository()
    @Provides @Singleton fun chat(): ChatRepository = PendingChatRepository()
    @Provides @Singleton fun support(): SupportRepository = PendingSupportRepository()
    @Provides @Singleton fun photoRecord(): PhotoRecordRepository = PendingPhotoRecordRepository()
}
