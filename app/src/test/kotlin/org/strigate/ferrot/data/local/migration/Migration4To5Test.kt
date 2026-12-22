package org.strigate.ferrot.data.local.migration

import android.app.Application
import androidx.sqlite.SQLiteConnection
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
class Migration4To5Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 4)
    }

    @Test
    fun exposesThumbnailsWithoutLosingDownloadsOrProgress() = runTest {
        MIGRATION_4_5.migrate(connection)

        connection.prepare(
            sql = """
                SELECT id, resolvedTitle, thumbnailFilePath, progressPercent, bytesDownloaded, completedAtMillis
                FROM downloads_with_metadata_view ORDER BY id
            """.trimIndent(),
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
            assertEquals("Existing title", statement.getText(1))
            assertEquals("/thumbnail.jpg", statement.getText(2))
            assertEquals(100F, statement.getFloat(3))
            assertEquals(4096L, statement.getLong(4))
            assertEquals(30L, statement.getLong(5))
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertEquals("https://example.com/pending", statement.getText(1))
            assertTrue(statement.isNull(2))
            assertEquals(0F, statement.getFloat(3))
            assertTrue(statement.isNull(4))
            assertTrue(statement.isNull(5))
            assertFalse(statement.step())
        }
    }

    @Test
    fun matchesVersion5Schema() = runTest {
        MIGRATION_4_5.migrate(connection)

        assertMigrationSchema(connection = connection, version = 5)
    }

    @Test
    fun upgradesVersion4ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 4, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
