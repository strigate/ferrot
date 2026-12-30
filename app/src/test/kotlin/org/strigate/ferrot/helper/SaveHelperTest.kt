package org.strigate.ferrot.helper

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.strigate.ferrot.test.MainDispatcherRule
import java.io.File
import java.io.FileNotFoundException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SaveHelperTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context: Application = RuntimeEnvironment.getApplication()

    private lateinit var provider: DownloadsProvider

    private lateinit var source: File

    @Before
    fun setUp() {
        source = temporaryFolder.newFile("video.mp4").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        provider = DownloadsProvider(temporaryFolder.newFile("export.mp4"))
        provider.attachInfo(context, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
    }

    @Test
    fun savesBytesAndPublishesPendingEntry() {
        assertTrue(SaveHelper.saveToDownloads(context, source.absolutePath))

        assertArrayEquals(source.readBytes(), provider.output.readBytes())
        val values = provider.insertedValues!!
        assertEquals("video.mp4", values.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("video/*", values.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals("Download/Ferrot/", values.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals(1, values.getAsInteger(MediaStore.Downloads.IS_PENDING))
        assertEquals(0, provider.updatedValues!!.getAsInteger(MediaStore.Downloads.IS_PENDING))
        assertEquals(listOf("query", "insert", "open", "update"), provider.calls)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), source.readBytes())
    }

    @Test
    fun rejectsInvalidSourceWithoutAccessingMediaStore() {
        for (path in listOf(
            null,
            "",
            " ",
            File(temporaryFolder.root, "missing.mp4").absolutePath
        )) {
            assertFalse(SaveHelper.saveToDownloads(context, path))
        }
        assertFalse(
            SaveHelper.saveToDownloads(
                context,
                temporaryFolder.newFile("empty.mp4").absolutePath
            )
        )
        assertTrue(provider.calls.isEmpty())
    }

    @Test
    fun detectsDuplicatesWithAndWithoutTrailingSlash() {
        for (path in listOf("Download/Ferrot/", "Download/Ferrot")) {
            provider.existingRelativePath = path
            provider.calls.clear()

            assertFalse(SaveHelper.saveToDownloads(context, source.absolutePath))

            assertEquals(listOf("query"), provider.calls)
        }
    }

    @Test
    fun nullInsertReturnsFalseWithoutOpeningOutput() {
        provider.rejectInsert = true

        assertFalse(SaveHelper.saveToDownloads(context, source.absolutePath))

        assertEquals(listOf("query", "insert"), provider.calls)
    }

    @Test
    fun saveAllToDownloads_continuesAfterFailureAndCountsOnlyNewCopies() = runTest {
        val paths = List(3) { source.absolutePath }
        val progress = mutableListOf<SaveHelper.SaveCounts>()
        val result = SaveHelper.saveAllToDownloads(context, paths) { counts ->
            progress += counts
            provider.queryFailure = if (counts.completed == 0) SecurityException() else null
            provider.existingRelativePath = if (counts.completed == 2) "Download/Ferrot/" else null
        }

        assertEquals(listOf(0, 1, 2), progress.map { it.completed })
        assertEquals(listOf(0, 0, 1), progress.map { it.saved })
        assertEquals(SaveHelper.SaveCounts(saved = 1, alreadySaved = 1, failed = 1), result)
        assertArrayEquals(source.readBytes(), provider.output.readBytes())
    }

    @Test
    fun cancellationRemovesPendingEntryAndPropagates() {
        assertThrows(CancellationException::class.java) {
            SaveHelper.copyToDownloads(context, source.absolutePath) {
                throw CancellationException()
            }
        }

        assertEquals(listOf("query", "insert", "open", "delete"), provider.calls)
        assertEquals(provider.itemUri, provider.deletedUri)
    }

    @Test
    fun outputFailureRemovesPendingEntry() {
        provider.failOpen = true

        assertFalse(SaveHelper.saveToDownloads(context, source.absolutePath))

        assertEquals(listOf("query", "insert", "open", "delete"), provider.calls)
        assertEquals(provider.itemUri, provider.deletedUri)
        assertTrue(source.exists())
    }

    @Test
    fun copyFailureRemovesPendingEntry() {
        provider.beforeOpen = { source.delete() }

        assertFalse(SaveHelper.saveToDownloads(context, source.absolutePath))

        assertEquals(listOf("query", "insert", "open", "delete"), provider.calls)
        assertEquals(provider.itemUri, provider.deletedUri)
        assertEquals(0L, provider.output.length())
    }

    @Test
    fun publishFailureRemovesPendingEntry() {
        provider.failUpdate = true

        assertFalse(SaveHelper.saveToDownloads(context, source.absolutePath))

        assertEquals(listOf("query", "insert", "open", "update", "delete"), provider.calls)
        assertEquals(provider.itemUri, provider.deletedUri)
    }

    @Test
    fun cleanupFailureStillReturnsFalse() {
        provider.failOpen = true
        provider.failDelete = true

        assertFalse(SaveHelper.saveToDownloads(context, source.absolutePath))

        assertEquals(provider.itemUri, provider.deletedUri)
    }

    @Test
    fun queryFailurePropagatesWithoutCreatingAnEntry() {
        val failure = SecurityException("query denied")
        provider.queryFailure = failure

        val thrown = assertThrows(SecurityException::class.java) {
            SaveHelper.saveToDownloads(context, source.absolutePath)
        }

        assertSame(failure, thrown)
        assertEquals(listOf("query"), provider.calls)
    }

    @Test
    fun insertFailurePropagatesWithoutAttemptingCleanup() {
        val failure = SecurityException("insert denied")
        provider.insertFailure = failure

        val thrown = assertThrows(SecurityException::class.java) {
            SaveHelper.saveToDownloads(context, source.absolutePath)
        }

        assertSame(failure, thrown)
        assertEquals(listOf("query", "insert"), provider.calls)
    }

    private class DownloadsProvider(val output: File) : ContentProvider() {
        val itemUri: Uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "1")

        val calls = mutableListOf<String>()

        var existingRelativePath: String? = null

        var rejectInsert = false

        var failOpen = false

        var failUpdate = false

        var failDelete = false

        var queryFailure: SecurityException? = null

        var insertFailure: SecurityException? = null

        var beforeOpen: () -> Unit = {}

        var insertedValues: ContentValues? = null

        var updatedValues: ContentValues? = null

        var deletedUri: Uri? = null

        override fun onCreate(): Boolean = true

        override fun getType(uri: Uri): String = "video/mp4"

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            calls += "query"
            queryFailure?.let { throw it }
            assertEquals(MediaStore.Downloads.EXTERNAL_CONTENT_URI, uri)
            assertEquals(
                "(relative_path = ? OR relative_path = ?) AND _display_name = ? AND is_pending = 0",
                selection
            )
            assertArrayEquals(
                arrayOf("Download/Ferrot/", "Download/Ferrot", "video.mp4"),
                selectionArgs
            )
            return MatrixCursor(arrayOf(MediaStore.MediaColumns._ID)).apply {
                if (existingRelativePath != null && selectionArgs!!.take(2)
                        .contains(existingRelativePath)
                ) {
                    addRow(arrayOf(1L))
                }
            }
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            calls += "insert"
            insertFailure?.let { throw it }
            insertedValues = ContentValues(values)
            return if (rejectInsert) null else itemUri
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            calls += "open"
            assertEquals(itemUri, uri)
            if (failOpen) throw FileNotFoundException("output unavailable")
            beforeOpen()
            return ParcelFileDescriptor.open(
                output,
                ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE,
            )
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            calls += "update"
            assertEquals(itemUri, uri)
            assertArrayEquals(byteArrayOf(1, 2, 3, 4), output.readBytes())
            if (failUpdate) throw SecurityException("publish denied")
            updatedValues = ContentValues(values)
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            calls += "delete"
            deletedUri = uri
            if (failDelete) throw SecurityException("cleanup denied")
            return 1
        }
    }
}
