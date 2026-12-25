package org.strigate.ferrot.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.strigate.ferrot.data.local.entity.DownloadEntity
import org.strigate.ferrot.data.local.entity.DownloadStatus

@Dao
interface DownloadDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(downloadEntity: DownloadEntity): Long

    @Query("SELECT * FROM download ORDER BY enqueuedAtMillis DESC")
    suspend fun getAll(): List<DownloadEntity>

    @Query(
        """
        SELECT video.filePath FROM download_video AS video
        JOIN download ON download.id = video.downloadId
        WHERE :includeVideo
            AND download.id IN (:ids)
            AND download.status = :status
            AND NOT download.pendingDelete

        UNION ALL

        SELECT audio.filePath FROM download_audio AS audio
        JOIN download ON download.id = audio.downloadId
        WHERE :includeAudio
            AND download.id IN (:ids)
            AND download.status = :status
            AND NOT download.pendingDelete
        """,
    )
    suspend fun getMediaFilePaths(
        ids: Collection<Long>,
        status: DownloadStatus,
        includeVideo: Boolean,
        includeAudio: Boolean,
    ): List<String>

    @Query("SELECT * FROM download WHERE id = :id")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM download WHERE id = :id")
    fun getByIdAsFlow(id: Long): Flow<DownloadEntity?>

    @Query("UPDATE download SET status = :status, completedAtMillis = :completedAtMillis WHERE id = :id")
    suspend fun updateStatusById(id: Long, status: DownloadStatus, completedAtMillis: Long?): Int

    @Query("UPDATE download SET seen = :seen WHERE id IN (:ids)")
    suspend fun updateSeenByIds(ids: Collection<Long>, seen: Boolean): Int

    @Query("UPDATE download SET pendingDelete = :pendingDelete WHERE id IN (:ids)")
    suspend fun updatePendingDeleteByIds(ids: Collection<Long>, pendingDelete: Boolean): Int

    @Query("UPDATE download SET archived = :archived WHERE id IN (:ids)")
    suspend fun updateArchivedByIds(ids: Collection<Long>, archived: Boolean): Int

    @Query("UPDATE download SET errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateErrorMessageById(id: Long, errorMessage: String?): Int

    @Query("UPDATE download SET startedAtMillis = :startedAtMillis WHERE id = :id")
    suspend fun updateStartedAtById(id: Long, startedAtMillis: Long?): Int

    @Query("DELETE FROM download WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
