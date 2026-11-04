package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingAuthenticatedSession
import com.dasisiheung.android.core.data.common.PendingChatRepository
import com.dasisiheung.android.core.data.common.PendingNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PendingPhotoRecordRepository
import com.dasisiheung.android.core.data.common.PendingSupportRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Release bindings for the 02 common screens: PENDING implementations only. No fake account, no fake logout; the
 * auth host replaces [AuthenticatedSession] with an adapter over the secure session store when it exists.
 */
@Module
@InstallIn(SingletonComponent::class)
object CommonDataModule {
    @Provides @Singleton fun session(): AuthenticatedSession = PendingAuthenticatedSession()
    @Provides @Singleton fun account(session: AuthenticatedSession): AccountRepository = PendingAccountRepository(session)
    @Provides @Singleton fun notifications(): NotificationSettingsRepository = PendingNotificationSettingsRepository()
    @Provides @Singleton fun chat(): ChatRepository = PendingChatRepository()
    @Provides @Singleton fun support(): SupportRepository = PendingSupportRepository()
    @Provides @Singleton fun photoRecord(): PhotoRecordRepository = PendingPhotoRecordRepository()
}
