package org.strigate.ferrot.data.local.dao

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.data.local.Database
import org.strigate.ferrot.data.local.entity.DownloadEntity
import org.strigate.ferrot.data.local.entity.DownloadStatus
import org.strigate.ferrot.data.repository.DownloadRepositoryImpl
import org.strigate.ferrot.domain.usecase.download.UpdateDownloadStatusUseCase
import org.strigate.ferrot.domain.model.DownloadStatus as DomainStatus

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadWithMetadataViewDaoTest {
    private lateinit var database: Database

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<Database>(RuntimeEnvironment.getApplication())
            .setDriver(AndroidSQLiteDriver())
            .build()
    }

    @Test
    fun activeDownloadsKeepEnqueueOrderUntilCompletion() = runTest {
        insert(1, DownloadStatus.QUEUED, 10)
        insert(2, DownloadStatus.DOWNLOADING, 20)
        insert(3, DownloadStatus.WAITING_FOR_WIFI, 20)
        insert(4, DownloadStatus.FAILED, 30)
        val updateStatus =
            UpdateDownloadStatusUseCase(DownloadRepositoryImpl(database.downloadDao()))

        for (status in listOf(
            DomainStatus.WAITING_FOR_NETWORK,
            DomainStatus.METADATA,
            DomainStatus.DOWNLOADING
        )) {
            updateStatus(3, status)
            assertEquals(listOf(3L, 2L, 1L, 4L), ids())
        }

        updateStatus(3, DomainStatus.COMPLETED)
        assertNotNull(database.downloadDao().getById(3)?.completedAtMillis)
        assertEquals(listOf(2L, 1L, 3L, 4L), ids())

        updateStatus(3, DomainStatus.QUEUED)
        assertNull(database.downloadDao().getById(3)?.completedAtMillis)
        assertEquals(listOf(3L, 2L, 1L, 4L), ids())
    }

    @Test
    fun bothListsOrderActiveThenCompletedThenFailedThenStopped() = runTest {
        insert(1, DownloadStatus.COMPLETED, 10, 50)
        insert(2, DownloadStatus.FAILED, 40)
        insert(3, DownloadStatus.COMPLETED, 30)
        insert(4, DownloadStatus.STOPPED, 40)
        insert(5, DownloadStatus.DOWNLOADING, 5)
        insert(6, DownloadStatus.FAILED, 60)
        insert(7, DownloadStatus.STOPPED, 70)
        val expected = listOf(5L, 1L, 3L, 6L, 2L, 7L, 4L)

        assertEquals(expected, ids())
        database.downloadDao().updateArchivedByIds(expected, true)
        val archived = database.downloadWithMetadataViewDao().getArchivedDownloadsAsFlow().first()
        assertEquals(expected, archived.map { it.id })
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun ids() = database
        .downloadWithMetadataViewDao()
        .getDownloadsAsFlow()
        .first()
        .map { it.id }

    private suspend fun insert(
        id: Long,
        status: DownloadStatus,
        enqueued: Long,
        completed: Long? = null
    ) {
        database.downloadDao().insert(
            DownloadEntity(
                id = id,
                uid = id.toString(),
                url = "https://example.com/$id",
                status = status,
                enqueuedAtMillis = enqueued,
                completedAtMillis = completed,
            ),
        )
    }
}
