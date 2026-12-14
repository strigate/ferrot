package org.strigate.ferrot.util

import org.strigate.ferrot.app.Constants.Work.Name.ONETIME_DOWNLOAD

internal fun uniqueDownloadWorkName(downloadId: Long): String = "$ONETIME_DOWNLOAD-$downloadId"
