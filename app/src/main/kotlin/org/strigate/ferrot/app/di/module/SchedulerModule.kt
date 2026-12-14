package org.strigate.ferrot.app.di.module

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.strigate.ferrot.data.work.BackgroundWorkSchedulerImpl
import org.strigate.ferrot.data.work.DownloadWorkSchedulerImpl
import org.strigate.ferrot.domain.work.BackgroundWorkScheduler
import org.strigate.ferrot.domain.work.DownloadWorkScheduler

@Module
@InstallIn(SingletonComponent::class)
abstract class SchedulerModule {
    @Binds
    abstract fun bindBackgroundWorkScheduler(
        implementation: BackgroundWorkSchedulerImpl,
    ): BackgroundWorkScheduler

    @Binds
    abstract fun bindDownloadWorkScheduler(
        implementation: DownloadWorkSchedulerImpl,
    ): DownloadWorkScheduler
}
