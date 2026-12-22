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
class Migration6To7Test {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var connection: SQLiteConnection

    @Before
    fun setUp() = runTest {
        connection = AndroidSQLiteDriver().open(":memory:")
        loadMigrationFixture(connection = connection, version = 6)
    }

    @Test
    fun preservesVideoPathsAndDefaultsDigestToNull() = runTest {
        MIGRATION_6_7.migrate(connection)

        connection.prepare("SELECT filePath, fileExtension, sha256 FROM download_video")
            .use { statement ->
                assertTrue(statement.step())
                assertEquals("/video.mp4", statement.getText(0))
                assertEquals("mp4", statement.getText(1))
                assertTrue(statement.isNull(2))
                assertFalse(statement.step())
            }
    }

    @Test
    fun digestLookupAllowsMultipleMatchingDownloads() = runTest {
        MIGRATION_6_7.migrate(connection)
        connection.executeSQL("UPDATE download_video SET sha256 = 'same-digest' WHERE downloadId = 1")
        connection.executeSQL(
            sql = """
                INSERT INTO download_video (downloadId, filePath, fileExtension, sha256)
                VALUES (2, '/duplicate.mp4', 'mp4', 'same-digest')
            """.trimIndent(),
        )

        connection.prepare(
            sql = "SELECT downloadId FROM download_video WHERE sha256 = 'same-digest' ORDER BY downloadId",
        ).use { statement ->
            assertTrue(statement.step())
            assertEquals(1L, statement.getLong(0))
            assertTrue(statement.step())
            assertEquals(2L, statement.getLong(0))
            assertFalse(statement.step())
        }
    }

    @Test
    fun matchesVersion7Schema() = runTest {
        MIGRATION_6_7.migrate(connection)

        assertMigrationSchema(connection = connection, version = 7)
    }

    @Test
    fun upgradesVersion6ToLatestSchema() = runTest {
        assertUpgradeToLatest(version = 6, directory = temporaryFolder.root)
    }

    @After
    fun tearDown() {
        if (::connection.isInitialized) {
            connection.close()
        }
    }
}
