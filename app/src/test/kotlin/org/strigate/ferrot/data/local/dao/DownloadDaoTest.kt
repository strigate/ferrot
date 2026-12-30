package org.strigate.ferrot.data.local.dao

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.data.local.Database
import org.strigate.ferrot.data.local.entity.DownloadAudioEntity
import org.strigate.ferrot.data.local.entity.DownloadEntity
import org.strigate.ferrot.data.local.entity.DownloadStatus
import org.strigate.ferrot.data.local.entity.DownloadVideoEntity
import org.strigate.ferrot.data.repository.DownloadRepositoryImpl
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadDaoTest {
    private lateinit var database: Database

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<Database>(RuntimeEnvironment.getApplication())
            .setDriver(AndroidSQLiteDriver())
            .build()
    }

    @Test
    fun getCompletedMediaFilePaths_returnsOnlyRequestedFilesAcrossBatches() = runTest {
        val repository = DownloadRepositoryImpl(database.downloadDao())
        for (id in listOf(1L, 2L, 3L, 1200L, 1201L)) {
            database.downloadDao().insert(
                DownloadEntity(
                    id = id,
                    uid = id.toString(),
                    url = "https://example.com/$id",
                    status = if (id == 2L) DownloadStatus.FAILED else DownloadStatus.COMPLETED,
                    pendingDelete = id == 3L,
                ),
            )
            database.downloadVideoDao().insertReplace(
                DownloadVideoEntity(
                    downloadId = id,
                    filePath = "$id.mp4",
                    fileExtension = "mp4",
                    sha256 = null,
                ),
            )
            if (id != 1200L) {
                database.downloadAudioDao().insertReplace(
                    DownloadAudioEntity(
                        downloadId = id,
                        filePath = "$id.m4a",
                        fileExtension = "m4a",
                    ),
                )
            }
        }
        val ids = (1L..1200L).toList()

        assertEquals(
            listOf("1.mp4", "1200.mp4"),
            repository.getCompletedMediaFilePaths(ids, SaveDownloadsMediaType.VIDEO),
        )
        assertEquals(
            listOf("1.m4a"),
            repository.getCompletedMediaFilePaths(ids, SaveDownloadsMediaType.AUDIO),
        )
        assertEquals(
            listOf("1.mp4", "1.m4a", "1200.mp4"),
            repository.getCompletedMediaFilePaths(ids, SaveDownloadsMediaType.BOTH),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }
}
