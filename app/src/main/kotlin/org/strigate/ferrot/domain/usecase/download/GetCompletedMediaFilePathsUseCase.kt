package org.strigate.ferrot.domain.usecase.download

import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.domain.repository.DownloadRepository
import javax.inject.Inject

class GetCompletedMediaFilePathsUseCase @Inject constructor(
    private val downloadRepository: DownloadRepository,
) {
    suspend operator fun invoke(
        downloadIds: Collection<Long>,
        mediaType: SaveDownloadsMediaType,
    ): List<String> {
        return downloadRepository.getCompletedMediaFilePaths(downloadIds, mediaType)
    }
}
