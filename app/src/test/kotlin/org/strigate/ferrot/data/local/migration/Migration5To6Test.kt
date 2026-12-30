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
class Migration5To6Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 5)
    }

    @Test
    fun existingAndNewDownloadsDefaultToSeen() = runTest {
        MIGRATION_5_6.migrate(connection)

        connection.prepare("SELECT seen FROM download ORDER BY id").use { statement ->
            repeat(2) {
                assertTrue(statement.step())
                assertEquals(1L, statement.getLong(0))
            }
            assertFalse(statement.step())
        }
        connection.executeSQL(
            sql = """
                INSERT INTO download (uid, url, status, enqueuedAtMillis)
                VALUES ('new', 'https://example.com/new', 'QUEUED', 60)
            """.trimIndent(),
        )
        connection.prepare("SELECT seen FROM download WHERE uid = 'new'").use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
        }
    }

    @Test
    fun rebuiltViewReflectsSeenChangesAndPreservesMetadata() = runTest {
        MIGRATION_5_6.migrate(connection)
        connection.executeSQL("UPDATE download SET seen = 0 WHERE id = 1")

        connection.prepare(
            sql = """
                SELECT id, seen, resolvedTitle, thumbnailFilePath, progressPercent
                FROM downloads_with_metadata_view ORDER BY id
            """.trimIndent(),
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
            assertEquals(0L, statement.getLong(1))
            assertEquals("Existing title", statement.getText(2))
            assertEquals("/thumbnail.jpg", statement.getText(3))
            assertEquals(100F, statement.getFloat(4))
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertEquals(1L, statement.getLong(1))
            assertEquals("https://example.com/pending", statement.getText(2))
            assertTrue(statement.isNull(3))
            assertEquals(0F, statement.getFloat(4))
            assertFalse(statement.step())
        }
    }

    @Test
    fun matchesVersion6Schema() = runTest {
        MIGRATION_5_6.migrate(connection)

        assertMigrationSchema(connection = connection, version = 6)
    }

    @Test
    fun upgradesVersion5ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 5, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
