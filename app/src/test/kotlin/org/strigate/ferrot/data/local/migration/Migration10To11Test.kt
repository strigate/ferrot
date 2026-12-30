package org.strigate.ferrot.data.local.migration

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.strigate.ferrot.data.local.Database
import org.strigate.ferrot.data.local.entity.CookieSetDomainEntity
import org.strigate.ferrot.data.local.entity.CookieSetEntity
import org.strigate.ferrot.data.local.entity.DownloadStatus
import org.strigate.ferrot.test.loadMigrationFixture
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class Migration10To11Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var database: Database

    @Test
    fun version10UpgradePreservesArchivedDownloadsAndCreatesCookieTables() = runTest {
        val file = createHistoricalDatabase()

        database = openDatabase(file)
        assertPreservedData(database)
        assertTrue(database.downloadDao().getById(1)!!.archived)
        val downloads = database.downloadWithMetadataViewDao().getDownloadsAsFlow().first()
        assertEquals(listOf(2L), downloads.map { it.id })
        val archived = database.downloadWithMetadataViewDao().getArchivedDownloadsAsFlow().first()
        assertEquals(listOf(1L), archived.map { it.id })
        assertEquals("Existing title", archived.single().resolvedTitle)
        assertCookieTablesWork(database)
        database.close()

        database = openDatabase(file)
        assertTrue(database.downloadDao().getById(1)!!.archived)
        assertEquals(1, database.cookieSetDao().getAllWithDomains().size)
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
    }

    private suspend fun createHistoricalDatabase(): File {
        val file = File(temporaryFolder.root, "version10.db")
        AndroidSQLiteDriver().open(file.absolutePath).use { connection ->
            loadMigrationFixture(connection = connection, version = 10)
        }
        return file
    }

    private fun openDatabase(file: File): Database = Room.databaseBuilder<Database>(
        context = RuntimeEnvironment.getApplication(),
        name = file.absolutePath,
    )
        .setDriver(AndroidSQLiteDriver())
        .addMigrations(MIGRATION_10_11, MIGRATION_11_12)
        .build()

    private suspend fun assertPreservedData(database: Database) {
        val completed = database.downloadDao().getById(1)!!
        assertEquals("old-completed", completed.uid)
        assertEquals("https://example.com/video", completed.url)
        assertEquals(DownloadStatus.COMPLETED, completed.status)
        assertEquals(10L, completed.enqueuedAtMillis)
        assertEquals(20L, completed.startedAtMillis)
        assertEquals(30L, completed.completedAtMillis)
        val pending = database.downloadDao().getById(2)!!
        assertTrue(pending.pendingDelete)
        assertFalse(pending.seen)
        assertEquals("network failure", pending.errorMessage)
        val video = database.downloadVideoDao().getByDownloadIdAsFlow(1).first()!!
        assertEquals("/video.mp4", video.filePath)
        assertEquals("mp4", video.fileExtension)
        assertEquals("existing-digest", video.sha256)
        assertEquals(
            "/audio.m4a",
            database.downloadAudioDao().getByDownloadIdAsFlow(1).first()!!.filePath
        )
        assertEquals(
            120,
            database.downloadMetadataDao().getByDownloadIdAsFlow(1).first()!!.durationSeconds
        )
        assertEquals(
            listOf(1L),
            database.downloadMetadataDao().getDownloadIdsBySourceAndVideoId("Example", "video-id")
        )
        assertEquals(
            4096L,
            database.downloadProgressDao().getByDownloadIdAsFlow(1).first()!!.bytesDownloaded
        )
        assertEquals("/update.apk", database.availableUpdateDao().get().first()!!.localFilePath)
    }

    private suspend fun assertCookieTablesWork(database: Database) {
        val dao = database.cookieSetDao()
        assertTrue(dao.getAllWithDomains().isEmpty())
        val id = dao.insertCookieSet(
            cookieSet = CookieSetEntity(
                name = "Imported",
                source = "IMPORTED_FILE",
                cookieFilePath = "/cookies.txt",
                createdAtMillis = 1L,
                updatedAtMillis = 2L,
            ),
        )
        dao.insertDomains(
            domains = listOf(
                CookieSetDomainEntity(
                    cookieSetId = id,
                    domain = "example.com",
                    createdAtMillis = 1L,
                ),
            ),
        )
        assertEquals(listOf(id), dao.getCookieSetIdsByDomains(listOf("example.com")))
    }
}
