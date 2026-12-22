package org.strigate.ferrot.test

import androidx.room3.Room
import androidx.room3.util.TableInfo
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL
import androidx.sqlite.async.prepare
import androidx.sqlite.async.step
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
import org.strigate.ferrot.data.local.Database
import org.strigate.ferrot.data.local.applyMigrations
import org.strigate.ferrot.data.local.entity.DownloadStatus
import java.io.File

internal suspend fun loadMigrationFixture(connection: SQLiteConnection, version: Int) {
    for (statement in migrationFixtureSql(version).split(';').filter { it.isNotBlank() }) {
        connection.executeSQL(statement)
    }
}

internal suspend fun assertMigrationSchema(connection: SQLiteConnection, version: Int) {
    AndroidSQLiteDriver().open(":memory:").use { expected ->
        loadMigrationFixture(expected, version)
        val expectedObjects = schemaObjects(expected)
        assertEquals(expectedObjects, schemaObjects(connection))
        for ((name, type) in expectedObjects) {
            if (type == "table") {
                assertEquals(
                    "Table $name",
                    TableInfo.read(expected, name),
                    TableInfo.read(connection, name)
                )
            } else if (type == "view") {
                assertEquals("View $name", viewSql(expected, name), viewSql(connection, name))
            }
        }
    }
}

internal suspend fun assertUpgradeToLatest(version: Int, directory: File) {
    val file = File(directory, "version$version.db")
    AndroidSQLiteDriver().open(file.absolutePath).use { connection ->
        loadMigrationFixture(connection, version)
    }
    val database = Room.databaseBuilder<Database>(
        context = RuntimeEnvironment.getApplication(),
        name = file.absolutePath,
    )
        .setDriver(AndroidSQLiteDriver())
        .applyMigrations()
        .build()
    try {
        assertEquals(if (version == 1) 5 else 2, database.downloadDao().getAll().size)
        val completed = database.downloadDao().getById(1)!!
        assertEquals("old-completed", completed.uid)
        assertEquals("https://example.com/video", completed.url)
        assertEquals(DownloadStatus.COMPLETED, completed.status)
        assertEquals(10L, completed.enqueuedAtMillis)
        assertEquals(20L, completed.startedAtMillis)
        assertEquals(30L, completed.completedAtMillis)
        assertFalse(completed.archived)
        assertTrue(completed.seen)
        val pending = database.downloadDao().getById(2)!!
        assertEquals("network failure", pending.errorMessage)
        assertEquals(version >= 9, pending.pendingDelete)
        assertEquals(version < 6, pending.seen)
        val video = database.downloadVideoDao().getByDownloadIdAsFlow(1).first()!!
        assertEquals("/video.mp4", video.filePath)
        assertEquals(if (version < 4) "" else "mp4", video.fileExtension)
        assertEquals(if (version < 7) null else "existing-digest", video.sha256)
        val metadata = database.downloadMetadataDao().getByDownloadIdAsFlow(1).first()!!
        assertEquals("Existing title", metadata.title)
        assertEquals("/thumbnail.jpg", metadata.thumbnailFilePath)
        assertEquals(if (version < 4) null else 120, metadata.durationSeconds)
        assertEquals(if (version < 8) null else "video-id", metadata.videoId)
        assertEquals(if (version < 8) null else "Example", metadata.source)
        assertEquals(
            4096L,
            database.downloadProgressDao().getByDownloadIdAsFlow(1).first()!!.bytesDownloaded
        )
        assertEquals("/update.apk", database.availableUpdateDao().get().first()!!.localFilePath)
        assertTrue(database.cookieSetDao().getAllWithDomains().isEmpty())
        val downloads = database.downloadWithMetadataViewDao().getDownloadsAsFlow().first()
        assertEquals("Existing title", downloads.single { it.id == 1L }.resolvedTitle)
        assertEquals("https://example.com/pending", downloads.single { it.id == 2L }.resolvedTitle)
    } finally {
        database.close()
    }
}

private suspend fun schemaObjects(connection: SQLiteConnection): Map<String, String> {
    return connection.prepare(
        sql = "SELECT name, type FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name",
    ).use { statement ->
        buildMap {
            while (statement.step()) {
                put(statement.getText(0), statement.getText(1))
            }
        }
    }
}

private suspend fun viewSql(connection: SQLiteConnection, name: String): String {
    return connection.prepare("SELECT sql FROM sqlite_master WHERE type = 'view' AND name = ?")
        .use { statement ->
            statement.bindText(1, name)
            check(statement.step())
            statement.getText(0).replace(Regex("""\s+"""), " ").trim()
        }
}

private fun migrationFixtureSql(version: Int): String = when (version) {
    1 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            filePath TEXT,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `DownloadWithMetadataView` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, filePath, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', '/video.mp4', NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', NULL, 'network failure', 40, 50, NULL);
        INSERT INTO download (id, uid, url, status, filePath, enqueuedAtMillis)
        VALUES (3, 'empty-path', 'https://example.com/empty', 'QUEUED', '', 60),
               (4, 'blank-path', 'https://example.com/blank', 'QUEUED', '   ', 70),
               (5, 'spaced-path', 'https://example.com/spaced', 'COMPLETED', ' /spaced.mp4 ', 80);
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg');
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 1;
    """.trimIndent()

    2 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `DownloadWithMetadataView` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg');
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 2;
    """.trimIndent()

    3 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg');
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 3;
    """.trimIndent()

    4 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120);
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 4;
    """.trimIndent()

    5 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                download_metadata.thumbnailFilePath AS thumbnailFilePath,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120);
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 5;
    """.trimIndent()

    6 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            seen INTEGER NOT NULL DEFAULT 1,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                download.seen AS seen,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                download_metadata.thumbnailFilePath AS thumbnailFilePath,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, seen, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', 1, NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 0, 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120);
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 6;
    """.trimIndent()

    7 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            seen INTEGER NOT NULL DEFAULT 1,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            sha256 TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE INDEX index_download_video_sha256 ON download_video(sha256);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                download.seen AS seen,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                download_metadata.thumbnailFilePath AS thumbnailFilePath,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, seen, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', 1, NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 0, 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4', 'existing-digest');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120);
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 7;
    """.trimIndent()

    8 -> """
        PRAGMA foreign_keys = ON;
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            seen INTEGER NOT NULL DEFAULT 1,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            sha256 TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE INDEX index_download_video_sha256 ON download_video(sha256);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL,
            fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER,
            videoId TEXT, source TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE INDEX index_download_metadata_source_videoId ON download_metadata(source, videoId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                download.seen AS seen,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                download_metadata.thumbnailFilePath AS thumbnailFilePath,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, seen, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', 1, NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 0, 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4', 'existing-digest');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120, 'video-id', 'Example');
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 8;
    """.trimIndent()

    9 -> """
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            seen INTEGER NOT NULL DEFAULT 1, pendingDelete INTEGER NOT NULL DEFAULT 0,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_pendingDelete ON download(pendingDelete);
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL, fileExtension TEXT NOT NULL DEFAULT '', sha256 TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE INDEX index_download_video_sha256 ON download_video(sha256);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL, fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER, videoId TEXT, source TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE INDEX index_download_metadata_source_videoId ON download_metadata(source, videoId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                download.seen AS seen,
                download.pendingDelete AS pendingDelete,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                download_metadata.thumbnailFilePath AS thumbnailFilePath,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, seen, pendingDelete, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', 1, 0, NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 0, 1, 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4', 'existing-digest');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120, 'video-id', 'Example');
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        PRAGMA user_version = 9;
    """.trimIndent()

    10 -> """
        CREATE TABLE available_update (id INTEGER NOT NULL PRIMARY KEY, tag TEXT NOT NULL, localFilePath TEXT);
        CREATE TABLE download (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            uid TEXT NOT NULL, url TEXT NOT NULL, status TEXT NOT NULL,
            seen INTEGER NOT NULL DEFAULT 1, pendingDelete INTEGER NOT NULL DEFAULT 0,
            archived INTEGER NOT NULL DEFAULT 0,
            errorMessage TEXT, enqueuedAtMillis INTEGER NOT NULL,
            startedAtMillis INTEGER, completedAtMillis INTEGER
        );
        CREATE INDEX index_download_pendingDelete ON download(pendingDelete);
        CREATE INDEX index_download_archived ON download(archived);
        CREATE INDEX index_download_status ON download(status);
        CREATE INDEX index_download_enqueuedAtMillis ON download(enqueuedAtMillis);
        CREATE INDEX index_download_uid ON download(uid);
        CREATE TABLE download_video (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL, fileExtension TEXT NOT NULL DEFAULT '', sha256 TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_video_downloadId ON download_video(downloadId);
        CREATE INDEX index_download_video_sha256 ON download_video(sha256);
        CREATE TABLE download_audio (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, downloadId INTEGER NOT NULL,
            filePath TEXT NOT NULL, fileExtension TEXT NOT NULL DEFAULT '',
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_audio_downloadId ON download_audio(downloadId);
        CREATE TABLE download_metadata (
            downloadId INTEGER NOT NULL PRIMARY KEY, title TEXT, thumbnailFilePath TEXT,
            durationSeconds INTEGER, videoId TEXT, source TEXT,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_metadata_downloadId ON download_metadata(downloadId);
        CREATE INDEX index_download_metadata_source_videoId ON download_metadata(source, videoId);
        CREATE TABLE download_progress (
            downloadId INTEGER NOT NULL PRIMARY KEY, updatedAtMillis INTEGER NOT NULL,
            progressPercent REAL NOT NULL, bytesDownloaded INTEGER NOT NULL,
            etaSeconds INTEGER, expectedBytes INTEGER,
            FOREIGN KEY(downloadId) REFERENCES download(id) ON DELETE CASCADE
        );
        CREATE UNIQUE INDEX index_download_progress_downloadId ON download_progress(downloadId);
        CREATE VIEW `downloads_with_metadata_view` AS SELECT
                download.id AS id,
                download.url AS url,
                download.status AS status,
                download.seen AS seen,
                download.pendingDelete AS pendingDelete,
                download.archived AS archived,
                COALESCE(download_metadata.title, download.url) AS resolvedTitle,
                download_metadata.thumbnailFilePath AS thumbnailFilePath,
                COALESCE(download_progress.progressPercent, 0) AS progressPercent,
                download_progress.etaSeconds AS etaSeconds,
                download_progress.bytesDownloaded AS bytesDownloaded,
                download_progress.expectedBytes AS expectedBytes,
                download.enqueuedAtMillis AS enqueuedAtMillis,
                download.startedAtMillis AS startedAtMillis,
                download.completedAtMillis AS completedAtMillis
            FROM download
            LEFT JOIN download_metadata ON download_metadata.downloadId = download.id
            LEFT JOIN download_progress ON download_progress.downloadId = download.id;
        INSERT INTO download (id, uid, url, status, seen, pendingDelete, errorMessage, enqueuedAtMillis, startedAtMillis, completedAtMillis)
        VALUES (1, 'old-completed', 'https://example.com/video', 'COMPLETED', 1, 0, NULL, 10, 20, 30),
               (2, 'old-pending', 'https://example.com/pending', 'FAILED', 0, 1, 'network failure', 40, 50, NULL);
        INSERT INTO download_video VALUES (1, 1, '/video.mp4', 'mp4', 'existing-digest');
        INSERT INTO download_audio VALUES (1, 1, '/audio.m4a', 'm4a');
        INSERT INTO download_metadata VALUES (1, 'Existing title', '/thumbnail.jpg', 120, 'video-id', 'Example');
        INSERT INTO download_progress VALUES (1, 30, 100, 4096, 0, 4096);
        INSERT INTO available_update VALUES (0, 'v2.0.0', '/update.apk');
        UPDATE download SET archived = 1 WHERE id = 1;
        PRAGMA user_version = 10;
    """.trimIndent()

    else -> error("Unsupported migration fixture version: $version")
}
