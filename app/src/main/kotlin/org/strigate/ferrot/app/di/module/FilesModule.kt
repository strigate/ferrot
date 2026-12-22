package org.strigate.ferrot.app.di.module

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.strigate.ferrot.app.provider.CookieSetPathProvider
import org.strigate.ferrot.app.provider.CookieSetPathProviderImpl
import org.strigate.ferrot.app.provider.DownloadPathProvider
import org.strigate.ferrot.app.provider.DownloadPathProviderImpl
import org.strigate.ferrot.app.provider.UpdatePathProvider
import org.strigate.ferrot.app.provider.UpdatePathProviderImpl
import org.strigate.ferrot.data.files.CookieFileStoreImpl
import org.strigate.ferrot.domain.files.CookieFileStore
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FilesModule {
    @Binds
    abstract fun bindCookieFileStore(
        implementation: CookieFileStoreImpl,
    ): CookieFileStore

    @Binds
    @Singleton
    abstract fun bindUpdatePathProvider(
        implementation: UpdatePathProviderImpl,
    ): UpdatePathProvider

    @Binds
    @Singleton
    abstract fun bindDownloadPathProvider(
        implementation: DownloadPathProviderImpl,
    ): DownloadPathProvider

    @Binds
    @Singleton
    abstract fun bindCookieSetPathProvider(
        implementation: CookieSetPathProviderImpl,
    ): CookieSetPathProvider
}
