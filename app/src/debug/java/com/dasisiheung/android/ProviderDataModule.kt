package com.dasisiheung.android

import com.dasisiheung.android.feature.provider.FakeProviderRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Debug: only satisfies MainActivity's binding. Its host never opens here (FakeAuthRepository.isDemo); the preview uses fixtures. */
@Module
@InstallIn(SingletonComponent::class)
object ProviderDataModule {
    @Provides fun providerRepositories(): ProviderRepositories = ProviderRepositories { FakeProviderRepository() }
}
