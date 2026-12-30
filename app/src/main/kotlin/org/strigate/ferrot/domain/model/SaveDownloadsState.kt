package org.strigate.ferrot.domain.model

data class SaveDownloadsState(
    val saving: Boolean = false,
    val successfulWorkId: String? = null,
)
