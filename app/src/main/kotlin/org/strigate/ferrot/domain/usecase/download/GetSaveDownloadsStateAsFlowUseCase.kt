package org.strigate.ferrot.domain.usecase.download

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_SAVE_DOWNLOADS
import org.strigate.ferrot.domain.model.SaveDownloadsState
import javax.inject.Inject

class GetSaveDownloadsStateAsFlowUseCase @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
) {
    operator fun invoke(): Flow<SaveDownloadsState> {
        return WorkManager.getInstance(appContext)
            .getWorkInfosForUniqueWorkFlow(ONETIME_SAVE_DOWNLOADS)
            .map { work ->
                SaveDownloadsState(
                    saving = work.any { !it.state.isFinished },
                    successfulWorkId = work.firstOrNull { it.state == WorkInfo.State.SUCCEEDED }
                        ?.id?.toString(),
                )
            }
            .distinctUntilChanged()
    }
}
