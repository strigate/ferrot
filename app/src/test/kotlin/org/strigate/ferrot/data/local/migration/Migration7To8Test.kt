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
class Migration7To8Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 7)
    }

    @Test
    fun preservesMetadataAndDefaultsSourceAndVideoIdToNull() = runTest {
        MIGRATION_7_8.migrate(connection)

        connection.prepare(
            sql = "SELECT title, thumbnailFilePath, durationSeconds, videoId, source FROM download_metadata",
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals("Existing title", statement.getText(0))
            assertEquals("/thumbnail.jpg", statement.getText(1))
            assertEquals(120L, statement.getLong(2))
            assertTrue(statement.isNull(3))
            assertTrue(statement.isNull(4))
            assertFalse(statement.step())
        }
    }

    @Test
    fun sameVideoIdCanBelongToDifferentSources() = runTest {
        MIGRATION_7_8.migrate(connection)
        connection.executeSQL(
            sql = "UPDATE download_metadata SET source = 'first', videoId = 'shared-id' WHERE downloadId = 1",
        )
        connection.executeSQL(
            sql = """
                INSERT INTO download_metadata (downloadId, source, videoId)
                VALUES (2, 'second', 'shared-id')
            """.trimIndent(),
        )

        connection.prepare(
            sql = "SELECT downloadId FROM download_metadata WHERE source = 'second' AND videoId = 'shared-id'",
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertFalse(statement.step())
        }
    }

    @Test
    fun removesLegacyIndexesAndRebuildsCompositeIndex() = runTest {
        connection.executeSQL("CREATE INDEX index_download_metadata_videoId ON download_metadata(title)")
        connection.executeSQL(
            sql = "CREATE INDEX index_download_metadata_source_videoId ON download_metadata(thumbnailFilePath)",
        )

        MIGRATION_7_8.migrate(connection)

        assertMigrationSchema(connection = connection, version = 8)
    }

    @Test
    fun matchesVersion8Schema() = runTest {
        MIGRATION_7_8.migrate(connection)

        assertMigrationSchema(connection = connection, version = 8)
    }

    @Test
    fun upgradesVersion7ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 7, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
