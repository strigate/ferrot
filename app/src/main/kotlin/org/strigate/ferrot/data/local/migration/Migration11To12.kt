package org.strigate.ferrot.data.local.migration

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL

val MIGRATION_11_12 = object : Migration(11, 12) {
    override suspend fun migrate(connection: SQLiteConnection) {
        val conflictingDownloads = """
            SELECT id FROM download
            WHERE uid IN (SELECT uid FROM download GROUP BY uid HAVING COUNT(*) > 1)
        """.trimIndent()
        for (table in listOf(
            "download_video",
            "download_audio",
            "download_metadata",
            "download_progress"
        )) {
            connection.executeSQL("DELETE FROM $table WHERE downloadId IN ($conflictingDownloads)")
        }
        connection.executeSQL("DELETE FROM download WHERE id IN ($conflictingDownloads)")
        connection.executeSQL("DROP INDEX IF EXISTS index_download_uid")
        connection.executeSQL("CREATE UNIQUE INDEX index_download_uid ON download(uid)")
    }
}
