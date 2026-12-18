package org.strigate.ferrot.domain.usecase.download

import org.strigate.ferrot.domain.model.DownloadStatus
import org.strigate.ferrot.domain.repository.DownloadRepository
import javax.inject.Inject

class UpdateDownloadStatusUseCase @Inject constructor(
    private val downloadRepository: DownloadRepository,
) {
    suspend operator fun invoke(downloadId: Long, status: DownloadStatus): Boolean {
        val completedAtMillis = if (status == DownloadStatus.COMPLETED) {
            System.currentTimeMillis()
        } else {
            null
        }
        return downloadRepository.updateStatusById(
            id = downloadId,
            status = status,
            completedAtMillis = completedAtMillis,
        ) >= 1
    }
}
