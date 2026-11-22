package com.dasisiheung.android

import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.providerRemote
import com.dasisiheung.android.core.data.remote.ImageUrlResolver
import com.dasisiheung.android.feature.provider.RemoteProviderRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Release: the provider screens read and decide against the server, as the signed-in identity. */
@Module
@InstallIn(SingletonComponent::class)
object ProviderDataModule {
    @Provides @Singleton fun providerRepositories(session: ServerSession, imageUrls: ImageUrlResolver): ProviderRepositories {
        val remote = providerRemote()
        return ProviderRepositories { identity -> RemoteProviderRepository(identity, session, remote, imageUrls) }
    }
}
