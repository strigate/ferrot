package org.strigate.ferrot.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.strigate.ferrot.data.local.dao.DownloadDao
import org.strigate.ferrot.data.mapper.toDomain
import org.strigate.ferrot.data.mapper.toEntity
import org.strigate.ferrot.domain.model.Download
import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.repository.DownloadRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    private val downloadDao: DownloadDao,
) : DownloadRepository {
    override suspend fun save(download: Download): Long {
        return downloadDao.insert(download.toEntity())
    }

    override suspend fun getAll(): List<Download> {
        return downloadDao
            .getAll()
            .map { it.toDomain() }
    }

    override suspend fun getCompletedMediaFilePaths(
        ids: Collection<Long>,
        mediaType: SaveDownloadsMediaType,
    ): List<String> {
        return ids.chunked(MEDIA_FILE_PATH_IDS_BATCH_SIZE).flatMap { batch ->
            downloadDao.getMediaFilePaths(
                ids = batch,
                status = DownloadStatus.COMPLETED.toEntity(),
                includeVideo = mediaType != SaveDownloadsMediaType.AUDIO,
                includeAudio = mediaType != SaveDownloadsMediaType.VIDEO,
            )
        }
    }

    override suspend fun getById(id: Long): Download? {
        return downloadDao.getById(id)?.toDomain()
    }

    override fun getByIdAsFlow(id: Long): Flow<Download?> {
        return downloadDao
            .getByIdAsFlow(id)
            .map { it?.toDomain() }
    }

    override suspend fun updateStatusById(
        id: Long,
        status: DownloadStatus,
        completedAtMillis: Long?,
    ): Int {
        return downloadDao.updateStatusById(id, status.toEntity(), completedAtMillis)
    }

    override suspend fun updateErrorMessageById(id: Long, errorMessage: String?): Int {
        return downloadDao.updateErrorMessageById(id, errorMessage)
    }

    override suspend fun updateSeenByIds(ids: Collection<Long>, seen: Boolean): Int {
        return downloadDao.updateSeenByIds(ids, seen)
    }

    override suspend fun updatePendingDeleteByIds(
        ids: Collection<Long>,
        pendingDelete: Boolean,
    ): Int {
        return downloadDao.updatePendingDeleteByIds(ids, pendingDelete)
    }

    override suspend fun updateArchivedByIds(ids: Collection<Long>, archived: Boolean): Int {
        return downloadDao.updateArchivedByIds(ids, archived)
    }

    override suspend fun updateStartedAtById(id: Long, startedAtMillis: Long?): Int {
        return downloadDao.updateStartedAtById(id, startedAtMillis)
    }

    override suspend fun deleteById(id: Long): Int {
        return downloadDao.deleteById(id)
    }

    companion object {
        private const val MEDIA_FILE_PATH_IDS_BATCH_SIZE = 490
    }
}
