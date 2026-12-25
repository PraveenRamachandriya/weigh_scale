package com.example.weightscale.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Zero-config offline/cloud backup and restore via Android Storage Access Framework (SAF).
 * Users can save and restore `weight_scale.db` directly to/from Google Drive, Downloads,
 * SD card, or any installed document provider with zero OAuth setup and zero Internet permission.
 */
object BackupManager {
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    suspend fun backupDatabaseToUri(
        context: Context,
        dbFile: File,
        destinationUri: Uri,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(dbFile.exists() && dbFile.length() > 0) {
                "Local database is empty or not initialized yet"
            }
            val output = context.contentResolver.openOutputStream(destinationUri, "wt")
                ?: error("Could not open destination for writing")
            output.use { out ->
                dbFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                out.flush()
            }
            "Backup saved (${dbFile.length() / 1024} KB)"
        }
    }

    suspend fun restoreDatabaseFromUri(
        context: Context,
        sourceUri: Uri,
        dbFile: File,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: error("Could not open selected backup file")
            val tempFile = File(dbFile.parentFile, "${dbFile.name}.restore.tmp")
            try {
                input.use { src ->
                    tempFile.outputStream().use { dst ->
                        src.copyTo(dst)
                    }
                }
                require(tempFile.length() >= SQLITE_MAGIC.size) {
                    "Selected file is not a valid Body Weigh SQLite backup"
                }
                val header = ByteArray(SQLITE_MAGIC.size)
                tempFile.inputStream().use { it.read(header) }
                require(header.contentEquals(SQLITE_MAGIC)) {
                    "Selected file is not a valid SQLite database (.db)"
                }

                // Remove any stale WAL/SHM sidecar files before swapping
                File("${dbFile.absolutePath}-wal").delete()
                File("${dbFile.absolutePath}-shm").delete()

                if (!tempFile.renameTo(dbFile)) {
                    tempFile.copyTo(dbFile, overwrite = true)
                    tempFile.delete()
                }
                "Database restored (${dbFile.length() / 1024} KB)"
            } catch (exc: Exception) {
                tempFile.delete()
                throw exc
            }
        }
    }
}
