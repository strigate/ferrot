package org.strigate.ferrot.domain.usecase.download

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.work.SaveDownloadsWorker
import javax.inject.Inject

class RequestSaveDownloadsUseCase @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
) {
    operator fun invoke(downloadIds: Collection<Long>, mediaType: SaveDownloadsMediaType): String? {
        return SaveDownloadsWorker.enqueueOneTimeKeep(
            context = appContext,
            downloadIds = downloadIds,
            mediaType = mediaType,
        )
    }
}
