package org.strigate.ferrot.data.local.migration

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.async.executeSQL
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.data.local.Database
import org.strigate.ferrot.data.local.applyMigrations
import org.strigate.ferrot.data.local.entity.DownloadEntity
import org.strigate.ferrot.test.loadMigrationFixture
import org.strigate.ferrot.util.UidUtil
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class Migration11To12Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var database: Database

    @Test
    fun upgradeRemovesOnlyConflictingDownloadsAndTheirFileReferences() = runTest {
        val file = createHistoricalDatabase()
        AndroidSQLiteDriver().open(file.absolutePath).use { connection ->
            connection.executeSQL("UPDATE download SET uid = 'old-completed' WHERE id = 2")
            connection.executeSQL(
                """
                INSERT INTO download (id, uid, url, status, seen, pendingDelete, archived, enqueuedAtMillis)
                VALUES (3, 'unique', 'https://example.com/video', 'COMPLETED', 1, 0, 0, 60)
                """.trimIndent(),
            )
            connection.executeSQL(
                "INSERT INTO download_video VALUES (3, 3, '/unique/video.mp4', 'mp4', 'unique-digest')",
            )
        }

        database = openDatabase(file)
        val remaining = database.downloadDao().getAll().single()
        assertEquals("unique", remaining.uid)
        assertEquals(
            "/unique/video.mp4",
            database.downloadVideoDao().getByDownloadIdAsFlow(remaining.id).first()!!.filePath,
        )
        assertNull(database.downloadVideoDao().getByDownloadIdAsFlow(1).first())
        assertNull(database.downloadAudioDao().getByDownloadIdAsFlow(1).first())
        assertNull(database.downloadMetadataDao().getByDownloadIdAsFlow(1).first())
        assertNull(database.downloadProgressDao().getByDownloadIdAsFlow(1).first())
    }

    @Test
    fun repeatDeliveryIsIgnoredButAnotherShareOfTheSameUrlIsSaved() = runTest {
        val file = createHistoricalDatabase()
        val share = DownloadEntity(uid = UidUtil.generateUid(), url = "https://example.com/shared")
        database = openDatabase(file)
        val dao = database.downloadDao()
        val results = List(2) { async { dao.insert(share) } }.awaitAll()
        assertEquals(1, results.count { it == -1L })
        val firstId = results.single { it > 0 }
        database.close()

        database = openDatabase(file)
        val reopenedDao = database.downloadDao()
        assertEquals(-1L, reopenedDao.insert(share))
        assertEquals(share.uid, reopenedDao.getById(firstId)!!.uid)
        val secondId = reopenedDao.insert(share.copy(uid = UidUtil.generateUid()))
        assertTrue(secondId > 0)
        assertNotEquals(firstId, secondId)
        assertEquals(2, reopenedDao.getAll().count { it.url == share.url })
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
    }

    private suspend fun createHistoricalDatabase(): File {
        val file = File(temporaryFolder.root, "version11.db")
        AndroidSQLiteDriver().open(file.absolutePath).use { connection ->
            loadMigrationFixture(connection = connection, version = 10)
            MIGRATION_10_11.migrate(connection)
            connection.executeSQL("PRAGMA user_version = 11")
        }
        return file
    }

    private fun openDatabase(file: File): Database = Room.databaseBuilder<Database>(
        context = RuntimeEnvironment.getApplication(),
        name = file.absolutePath,
    )
        .setDriver(AndroidSQLiteDriver())
        .applyMigrations()
        .build()
}
