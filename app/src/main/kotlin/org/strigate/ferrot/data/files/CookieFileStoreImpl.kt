package org.strigate.ferrot.data.files

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.strigate.ferrot.app.di.module.IoDispatcher
import org.strigate.ferrot.app.provider.CookieSetPathProvider
import org.strigate.ferrot.domain.files.CookieFileStore
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CookieFileStoreImpl @Inject constructor(
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val cookieSetPathProvider: CookieSetPathProvider,
) : CookieFileStore {
    override suspend fun writeCookies(cookieSetId: Long, content: String): File {
        return withContext(ioDispatcher) {
            cookieSetPathProvider.cookieFile(cookieSetId).apply {
                parentFile?.mkdirs()
                writeText(content)
            }
        }
    }

    override suspend fun copyCookies(cookieSetId: Long, source: File): File {
        return withContext(ioDispatcher) {
            cookieSetPathProvider.cookieFile(cookieSetId).apply {
                parentFile?.mkdirs()
                source.copyTo(this, overwrite = true)
            }
        }
    }

    override suspend fun copyCookiesToTemp(cookieSetId: Long, name: String): File? {
        return withContext(ioDispatcher) {
            val source = cookieSetPathProvider.cookieFile(cookieSetId)
            if (!source.exists() || source.length() <= 0L) {
                return@withContext null
            }
            cookieSetPathProvider.tempCookieFile(cookieSetId, name).apply {
                parentFile?.mkdirs()
                source.copyTo(this, overwrite = true)
            }
        }
    }

    override suspend fun readCookies(cookieSetId: Long): String? {
        return withContext(ioDispatcher) {
            val source = cookieSetPathProvider.cookieFile(cookieSetId)
            if (!source.exists() || source.length() <= 0L) {
                return@withContext null
            }
            source.readText()
        }
    }

    override suspend fun deleteCookieSet(cookieSetId: Long) {
        withContext(ioDispatcher) {
            cookieSetPathProvider.cookieSetDir(cookieSetId).deleteRecursively()
        }
    }

    override suspend fun delete(file: File?) {
        withContext(ioDispatcher) {
            file?.delete()
        }
    }

    override suspend fun deleteStaleTempCookies() {
        withContext(ioDispatcher) {
            val cutoffMillis = System.currentTimeMillis() - STALE_TEMP_COOKIE_MAX_AGE_MILLIS
            listOf(
                cookieSetPathProvider.tempDir(),
                legacyTempDir(),
            ).distinctBy { directory -> directory.absolutePath }
                .forEach { directory -> deleteStaleTempCookies(directory, cutoffMillis) }
        }
    }

    private fun deleteStaleTempCookies(directory: File, cutoffMillis: Long) {
        directory
            .listFiles()
            .orEmpty()
            .filter { file -> file.isFile && file.lastModified() < cutoffMillis }
            .forEach { file -> file.delete() }
    }

    private fun legacyTempDir(): File {
        return File(cookieSetPathProvider.cookiesDir(), LEGACY_TEMP_DIR_NAME)
    }

    companion object {
        private const val LEGACY_TEMP_DIR_NAME = "temp"
        private const val STALE_TEMP_COOKIE_MAX_AGE_MILLIS = 24 * 60 * 60 * 1_000L
    }
}
