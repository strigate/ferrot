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
class Migration9To10Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 9)
    }

    @Test
    fun preservesDownloadsAndDefaultsArchivedToFalse() = runTest {
        MIGRATION_9_10.migrate(connection)

        connection.prepare(
            sql = """
            SELECT id, uid, url, status, seen, pendingDelete, errorMessage,
                   enqueuedAtMillis, startedAtMillis, completedAtMillis, archived
            FROM download ORDER BY id
            """.trimIndent(),
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
            assertEquals("old-completed", statement.getText(1))
            assertEquals("https://example.com/video", statement.getText(2))
            assertEquals("COMPLETED", statement.getText(3))
            assertEquals(1L, statement.getLong(4))
            assertEquals(0L, statement.getLong(5))
            assertTrue(statement.isNull(6))
            assertEquals(10L, statement.getLong(7))
            assertEquals(20L, statement.getLong(8))
            assertEquals(30L, statement.getLong(9))
            assertEquals(0L, statement.getLong(10))
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertEquals("old-pending", statement.getText(1))
            assertEquals("https://example.com/pending", statement.getText(2))
            assertEquals("FAILED", statement.getText(3))
            assertEquals(0L, statement.getLong(4))
            assertEquals(1L, statement.getLong(5))
            assertEquals("network failure", statement.getText(6))
            assertEquals(40L, statement.getLong(7))
            assertEquals(50L, statement.getLong(8))
            assertTrue(statement.isNull(9))
            assertEquals(0L, statement.getLong(10))
            assertFalse(statement.step())
        }
    }

    @Test
    fun rebuiltViewPreservesMetadataAndReflectsArchiveChanges() = runTest {
        MIGRATION_9_10.migrate(connection)

        connection.prepare(
            sql = """
            SELECT id, archived, resolvedTitle, progressPercent, thumbnailFilePath, bytesDownloaded
            FROM downloads_with_metadata_view ORDER BY id
            """.trimIndent(),
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
            assertEquals(0L, statement.getLong(1))
            assertEquals("Existing title", statement.getText(2))
            assertEquals(100F, statement.getFloat(3))
            assertEquals("/thumbnail.jpg", statement.getText(4))
            assertEquals(4096L, statement.getLong(5))
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertEquals(0L, statement.getLong(1))
            assertEquals("https://example.com/pending", statement.getText(2))
            assertEquals(0F, statement.getFloat(3))
            assertTrue(statement.isNull(4))
            assertTrue(statement.isNull(5))
            assertFalse(statement.step())
        }

        connection.executeSQL("UPDATE download SET archived = 1 WHERE id = 1")

        connection.prepare("SELECT id FROM downloads_with_metadata_view WHERE archived = 1")
            .use { statement ->
                assertTrue(statement.step())
                assertEquals(1L, statement.getLong(0))
                assertFalse(statement.step())
            }
    }

    @Test
    fun addsIndexForArchivedColumn() = runTest {
        MIGRATION_9_10.migrate(connection)

        connection.prepare("PRAGMA index_info('index_download_archived')").use { statement ->
            assertTrue(statement.step())
            assertEquals("archived", statement.getText(2))
            assertFalse(statement.step())
        }
    }

    @Test
    fun matchesVersion10Schema() = runTest {
        MIGRATION_9_10.migrate(connection)

        assertMigrationSchema(connection = connection, version = 10)
    }

    @Test
    fun upgradesVersion9ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 9, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
