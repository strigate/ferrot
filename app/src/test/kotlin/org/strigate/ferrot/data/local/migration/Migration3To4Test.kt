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
class Migration3To4Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 3)
    }

    @Test
    fun preservesMediaPathsAndDefaultsExtensionsToEmptyStrings() = runTest {
        MIGRATION_3_4.migrate(connection)

        for ((table, path) in mapOf(
            "download_video" to "/video.mp4",
            "download_audio" to "/audio.m4a"
        )) {
            connection.prepare("SELECT filePath, fileExtension FROM $table WHERE downloadId = 1")
                .use { statement ->
                    assertTrue(statement.step())
                    assertEquals(path, statement.getText(0))
                    assertEquals("", statement.getText(1))
                    assertFalse(statement.step())
                }
            connection.executeSQL("INSERT INTO $table (downloadId, filePath) VALUES (2, '/new.media')")
            connection.prepare("SELECT fileExtension FROM $table WHERE downloadId = 2")
                .use { statement ->
                    assertTrue(statement.step())
                    assertEquals("", statement.getText(0))
                }
        }
    }

    @Test
    fun preservesMetadataAndAddsNullableDuration() = runTest {
        MIGRATION_3_4.migrate(connection)

        connection.prepare("SELECT title, thumbnailFilePath, durationSeconds FROM download_metadata")
            .use { statement ->
                assertTrue(statement.step())
                assertEquals("Existing title", statement.getText(0))
                assertEquals("/thumbnail.jpg", statement.getText(1))
                assertTrue(statement.isNull(2))
                assertFalse(statement.step())
            }
        connection.executeSQL("UPDATE download_metadata SET durationSeconds = 120 WHERE downloadId = 1")
        connection.prepare("SELECT durationSeconds FROM download_metadata WHERE downloadId = 1")
            .use { statement ->
                assertTrue(statement.step())
                assertEquals(120L, statement.getLong(0))
            }
    }

    @Test
    fun matchesVersion4Schema() = runTest {
        MIGRATION_3_4.migrate(connection)

        assertMigrationSchema(connection = connection, version = 4)
    }

    @Test
    fun upgradesVersion3ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 3, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
