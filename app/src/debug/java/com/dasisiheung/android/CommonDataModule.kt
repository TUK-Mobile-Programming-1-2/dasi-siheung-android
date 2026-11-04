package com.dasisiheung.android

import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.FakeAccountRepository
import com.dasisiheung.android.core.data.common.FakeChatRepository
import com.dasisiheung.android.core.data.common.FakeNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.FakePhotoRecordRepository
import com.dasisiheung.android.core.data.common.FakeSupportRepository
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PhotoRecordRepository
import com.dasisiheung.android.core.data.common.SupportRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import javax.inject.Singleton

/** FAKE (debug source set only): no network, account creation, tokens or successful authentication. */
class FakeAuthRepository : AuthRepository {
    override val isDemo get() = true
    override suspend fun login(email: String, password: String): AuthResult { delay(800); return AuthResult.Unavailable }
    override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String): AuthResult { delay(800); return AuthResult.Unavailable }
}

/**
 * DEBUG PREVIEW ONLY: labelled fixtures for the common screens (no server, no real login). The role is whatever the
 * preview chooser sets on [FixtureAuthenticatedSession]; it starts with no role, so no account is ever fixed.
 */
@Module
@InstallIn(SingletonComponent::class)
object CommonDataModule {
    @Provides @Singleton fun authRepository(): AuthRepository = FakeAuthRepository()
    @Provides @Singleton fun fixtureSession() = FixtureAuthenticatedSession(null)
    @Provides @Singleton fun receipts() = SignOutReceipts()
    @Provides @Singleton fun session(fixture: FixtureAuthenticatedSession, receipts: SignOutReceipts): AuthenticatedSession =
        ReceiptingSession(fixture, receipts) // records a receipt per completed sign-out for the provider host's toLogin
    @Provides @Singleton fun account(session: AuthenticatedSession): AccountRepository = FakeAccountRepository(session)
    @Provides @Singleton fun notifications(): NotificationSettingsRepository = FakeNotificationSettingsRepository()
    @Provides @Singleton fun chat(): ChatRepository = FakeChatRepository()
    @Provides @Singleton fun support(): SupportRepository = FakeSupportRepository()
    @Provides @Singleton fun photoRecord(): PhotoRecordRepository = FakePhotoRecordRepository()
}
