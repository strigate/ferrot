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
class Migration2To3Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 2)
    }

    @Test
    fun renamedViewPreservesValuesAndAddsTimestamps() = runTest {
        MIGRATION_2_3.migrate(connection)

        connection.prepare(
            sql = """
                SELECT id, resolvedTitle, progressPercent, etaSeconds, bytesDownloaded,
                       expectedBytes, enqueuedAtMillis, startedAtMillis, completedAtMillis
                FROM downloads_with_metadata_view ORDER BY id
            """.trimIndent(),
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
            assertEquals("Existing title", statement.getText(1))
            assertEquals(100F, statement.getFloat(2))
            assertEquals(0L, statement.getLong(3))
            assertEquals(4096L, statement.getLong(4))
            assertEquals(4096L, statement.getLong(5))
            assertEquals(10L, statement.getLong(6))
            assertEquals(20L, statement.getLong(7))
            assertEquals(30L, statement.getLong(8))
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertEquals("https://example.com/pending", statement.getText(1))
            assertEquals(0F, statement.getFloat(2))
            assertTrue(statement.isNull(3))
            assertTrue(statement.isNull(4))
            assertTrue(statement.isNull(5))
            assertEquals(40L, statement.getLong(6))
            assertEquals(50L, statement.getLong(7))
            assertTrue(statement.isNull(8))
            assertFalse(statement.step())
        }
        connection.prepare("SELECT name FROM sqlite_master WHERE name = 'DownloadWithMetadataView'")
            .use { statement ->
                assertFalse(statement.step())
            }
    }

    @Test
    fun matchesVersion3Schema() = runTest {
        MIGRATION_2_3.migrate(connection)

        assertMigrationSchema(connection = connection, version = 3)
    }

    @Test
    fun upgradesVersion2ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 2, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
