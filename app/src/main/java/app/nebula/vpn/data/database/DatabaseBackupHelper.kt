package app.nebula.vpn.data.database

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/**
 * Creates a non-destructive snapshot backup of the Room SQLite database (+ WAL/SHM) and
 * Settings DataStore before Room opens/migrates the database across app upgrades or schema changes.
 */
object DatabaseBackupHelper {

    private const val PREFS_NAME = "nebula_db_meta"
    private const val KEY_LAST_VERSION = "last_db_version"
    private const val BACKUP_DIR_NAME = "migration_backups"
    private const val MAX_BACKUPS_TO_KEEP = 3

    fun backupBeforeOpenIfNeeded(
        context: Context,
        dbName: String = "nebula.db",
        targetVersion: Int = 2
    ): File? {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists() || dbFile.length() == 0L) {
            return null
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recordedVersion = prefs.getInt(KEY_LAST_VERSION, 0)
        val headerVersion = readSqliteUserVersion(dbFile)

        // Back up whenever the SQLite file version differs from targetVersion or this code
        // has never recorded a completed migration to targetVersion (e.g., upgrade from legacy build).
        if (headerVersion != targetVersion || recordedVersion != targetVersion) {
            val created = createBackupSnapshot(
                context = context,
                dbName = dbName,
                tag = "v${headerVersion}_to_v${targetVersion}"
            )
            prefs.edit().putInt(KEY_LAST_VERSION, targetVersion).apply()
            return created
        }
        return null
    }

    fun createBackupSnapshot(
        context: Context,
        dbName: String = "nebula.db",
        tag: String = "manual"
    ): File? {
        val dbFile = context.getDatabasePath(dbName)
        if (!dbFile.exists() || dbFile.length() == 0L) return null

        val backupRoot = File(context.filesDir, BACKUP_DIR_NAME).apply { mkdirs() }
        val snapDir = File(backupRoot, "${tag}_${System.currentTimeMillis()}").apply { mkdirs() }

        listOf(
            dbFile,
            File(dbFile.path + "-wal"),
            File(dbFile.path + "-shm")
        ).forEach { src ->
            if (src.exists() && src.length() > 0L) {
                src.copyTo(File(snapDir, src.name), overwrite = true)
            }
        }

        val dataStoreFile = File(context.filesDir, "datastore/nebula_settings.preferences_pb")
        if (dataStoreFile.exists() && dataStoreFile.length() > 0L) {
            dataStoreFile.copyTo(File(snapDir, dataStoreFile.name), overwrite = true)
        }

        pruneOldBackups(backupRoot)
        return snapDir
    }

    fun listBackupSnapshots(context: Context): List<File> {
        val backupRoot = File(context.filesDir, BACKUP_DIR_NAME)
        if (!backupRoot.exists()) return emptyList()
        return backupRoot.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    /**
     * Reads SQLite PRAGMA user_version directly from database header bytes 60..63 without
     * opening SQLite (avoids locks/schema mutation before Room runs).
     */
    fun readSqliteUserVersion(dbFile: File): Int {
        if (!dbFile.exists() || dbFile.length() < 64L) return 0
        return try {
            RandomAccessFile(dbFile, "r").use { raf ->
                raf.seek(60L)
                val b0 = raf.read()
                val b1 = raf.read()
                val b2 = raf.read()
                val b3 = raf.read()
                if (b0 < 0 || b1 < 0 || b2 < 0 || b3 < 0) return 0
                ((b0 and 0xFF) shl 24) or
                    ((b1 and 0xFF) shl 16) or
                    ((b2 and 0xFF) shl 8) or
                    (b3 and 0xFF)
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun pruneOldBackups(backupRoot: File) {
        val dirs = backupRoot.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() } ?: return
        if (dirs.size > MAX_BACKUPS_TO_KEEP) {
            dirs.drop(MAX_BACKUPS_TO_KEEP).forEach { it.deleteRecursively() }
        }
    }
}
