package org.strigate.ferrot.domain.files

import java.io.File

interface CookieFileStore {
    suspend fun writeCookies(cookieSetId: Long, content: String): File
    suspend fun copyCookies(cookieSetId: Long, source: File): File
    suspend fun copyCookiesToTemp(cookieSetId: Long, name: String): File?
    suspend fun readCookies(cookieSetId: Long): String?
    suspend fun deleteCookieSet(cookieSetId: Long)
    suspend fun delete(file: File?)
    suspend fun deleteStaleTempCookies()
}
