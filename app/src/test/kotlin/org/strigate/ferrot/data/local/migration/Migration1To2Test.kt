package org.strigate.ferrot.data.local.migration

import android.app.Application
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL
import androidx.sqlite.async.prepare
import androidx.sqlite.async.step
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.strigate.ferrot.test.assertMigrationSchema
import org.strigate.ferrot.test.assertUpgradeToLatest
import org.strigate.ferrot.test.loadMigrationFixture

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class Migration1To2Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 1)
    }

    @Test
    fun movesOnlyNonBlankPathsToVideoAndKeepsAudioEmpty() = runTest {
        MIGRATION_1_2.migrate(connection)

        connection.prepare("SELECT downloadId, filePath FROM download_video ORDER BY downloadId")
            .use { statement ->
                assertTrue(statement.step())
                assertEquals(1L, statement.getLong(0))
                assertEquals("/video.mp4", statement.getText(1))
                assertTrue(statement.step())
                assertEquals(5L, statement.getLong(0))
                assertEquals(" /spaced.mp4 ", statement.getText(1))
                assertFalse(statement.step())
            }
        connection.prepare("SELECT COUNT(*) FROM download_audio").use { statement ->
            assertTrue(statement.step())
            assertEquals(0L, statement.getLong(0))
        }
    }

    @Test
    fun preservesDownloadFieldsMetadataAndProgress() = runTest {
        MIGRATION_1_2.migrate(connection)

        connection.prepare(
            sql = """
                SELECT download.uid, download.url, download.status, download.enqueuedAtMillis,
                       download.startedAtMillis, download.completedAtMillis,
                       download_metadata.title, download_metadata.thumbnailFilePath,
                       download_progress.bytesDownloaded
                FROM download
                LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
                LEFT JOIN download_progress ON download_progress.downloadId = download.id
                WHERE download.id = 1
            """.trimIndent(),
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals("old-completed", statement.getText(0))
            assertEquals("https://example.com/video", statement.getText(1))
            assertEquals("COMPLETED", statement.getText(2))
            assertEquals(10L, statement.getLong(3))
            assertEquals(20L, statement.getLong(4))
            assertEquals(30L, statement.getLong(5))
            assertEquals("Existing title", statement.getText(6))
            assertEquals("/thumbnail.jpg", statement.getText(7))
            assertEquals(4096L, statement.getLong(8))
            assertFalse(statement.step())
        }
        connection.prepare("SELECT errorMessage FROM download WHERE id = 2").use { statement ->
            assertTrue(statement.step())
            assertEquals("network failure", statement.getText(0))
        }
        connection.prepare("SELECT COUNT(*) FROM download").use { statement ->
            assertTrue(statement.step())
            assertEquals(5L, statement.getLong(0))
        }
    }

    @Test
    fun enablesForeignKeysAndPreservesCascadingDeletes() = runTest {
        MIGRATION_1_2.migrate(connection)

        connection.prepare("PRAGMA foreign_keys").use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
        }
        connection.executeSQL("INSERT INTO download_audio (downloadId, filePath) VALUES (1, '/audio.m4a')")
        connection.executeSQL("DELETE FROM download WHERE id = 1")

        for (table in listOf(
            "download_video",
            "download_audio",
            "download_metadata",
            "download_progress"
        )) {
            connection.prepare("SELECT COUNT(*) FROM $table WHERE downloadId = 1")
                .use { statement ->
                    assertTrue(statement.step())
                    assertEquals(0L, statement.getLong(0))
                }
        }
        connection.prepare("PRAGMA foreign_key_check").use { statement ->
            assertFalse(statement.step())
        }
    }

    @Test
    fun matchesVersion2Schema() = runTest {
        MIGRATION_1_2.migrate(connection)

        assertMigrationSchema(connection = connection, version = 2)
    }

    @Test
    fun upgradesVersion1ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 1, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
