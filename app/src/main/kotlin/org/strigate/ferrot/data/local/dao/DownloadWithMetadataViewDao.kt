package org.strigate.ferrot.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.strigate.ferrot.data.local.view.DownloadWithMetadataView

@Dao
interface DownloadWithMetadataViewDao {
    @Query(SELECT_DOWNLOADS_QUERY)
    fun getDownloadsAsFlow(): Flow<List<DownloadWithMetadataView>>

    @Query(SELECT_ARCHIVED_DOWNLOADS_QUERY)
    fun getArchivedDownloadsAsFlow(): Flow<List<DownloadWithMetadataView>>

    companion object {
        private const val ORDER_BY = """
            ORDER BY
                CASE status
                    WHEN 'COMPLETED' THEN 1
                    WHEN 'FAILED' THEN 2
                    WHEN 'STOPPED' THEN 3
                    ELSE 0
                END,
                CASE WHEN status = 'COMPLETED' THEN COALESCE(completedAtMillis, enqueuedAtMillis)
                     ELSE enqueuedAtMillis END DESC,
                id DESC
        """

        private const val SELECT_DOWNLOADS_QUERY =
            "SELECT * FROM downloads_with_metadata_view WHERE archived = 0\n$ORDER_BY"
        private const val SELECT_ARCHIVED_DOWNLOADS_QUERY =
            "SELECT * FROM downloads_with_metadata_view WHERE archived = 1\n$ORDER_BY"
    }
}
