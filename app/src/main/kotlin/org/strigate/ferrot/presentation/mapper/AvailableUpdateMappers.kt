package org.strigate.ferrot.presentation.mapper

import org.strigate.ferrot.domain.model.AvailableUpdate
import org.strigate.ferrot.presentation.model.AvailableUpdateUiData

fun AvailableUpdate.toUiData() = AvailableUpdateUiData(
    tag = tag,
    localFilePath = localFilePath,
)
