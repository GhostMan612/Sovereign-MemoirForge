// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Binary backup export (BR-01/BR-13) and last-known-good recovery (BR-03).
 *
 * The manager is storage-only: it works on files and [SqlConnection]s, so
 * the JVM test harness drives it through [JdbcSqlConnection] while
 * production uses [BundledSqlConnection]. It never touches the live studio:
 * export snapshots the database with `VACUUM INTO`, which reads a
 * consistent committed state through the WAL while the studio stays open.
 * Restore (P3) is the only operation that needs the studio quiesced, and
 * it takes that as a caller-supplied hook.
 *
 * Staging always lives under `cacheDir` (BR-26): `backup-staging/` for
 * export snapshots, `restore-staging/` for restore (P3). Staging is deleted
 * in `finally` on every path.
 */
class BackupRestoreManager(
    private val dbFile: File,
    private val cacheDir: File,
    private val connectionFactory: (File, Boolean) -> SqlConnection =
        { file, readOnly -> BundledSqlConnection(file, readOnly) },
    private val freeBytes: () -> Long = { dbFile.parentFile?.usableSpace ?: 0L },
    private val clock: () -> Long = System::currentTimeMillis
) {
    companion object {
        const val APP_ID = "com.sovereign.memoirforge"
        const val DB_ENTRY = "memoir.db"
        const val MANIFEST_ENTRY = "manifest.json"
        const val BACKUP_STAGING_DIR = "backup-staging"
        const val RESTORE_STAGING_DIR = "restore-staging"
        const val BUFFER_SIZE = 64 * 1024
        const val ZIP_BOMB_RATIO = 100L
        /** Restore needs live + rollback + staged copies at once (BR-27). */
        const val RESTORE_SPACE_MULTIPLIER_NUMERATOR = 22L
        /** Export needs the VACUUM INTO snapshot plus the archive itself. */
        const val EXPORT_SPACE_MULTIPLIER_NUMERATOR = 11L
        const val SPACE_MULTIPLIER_DENOMINATOR = 10L
    }

    /** `cacheDir/backup-staging/` (BR-26). */
    fun backupStagingDir(): File = File(cacheDir, BACKUP_STAGING_DIR)

    /** `cacheDir/restore-staging/` (BR-26). */
    fun restoreStagingDir(): File = File(cacheDir, RESTORE_STAGING_DIR)

    /** The rotating last-known-good copy next to the live database (BR-03). */
    fun lastGoodFile(): File = File(dbFile.parentFile, dbFile.name + ".bak")

    /**
     * True when the file at [file] opens and reports `PRAGMA quick_check` = ok.
     * Opens read-write on purpose: a read-only connection to a WAL database
     * whose `-shm` is absent can refuse to open at all, and this check must
     * not fail a healthy database. `quick_check` itself writes nothing.
     */
    fun quickCheck(file: File): Boolean =
        connectionFactory(file, false).use { it.quickCheckOk() }

    /** `PRAGMA user_version` of the database at [file]. */
    fun schemaVersion(file: File): Int =
        connectionFactory(file, false).use {
            it.query("PRAGMA user_version").single().long("user_version").toInt()
        }

    /**
     * Consistent snapshot of the live database into [target] via
     * `VACUUM INTO`, run outside any transaction (SqlStore forbids it
     * inside one). The target must not already exist.
     *
     * Audit §7 open question, answered: the target IS a bound parameter.
     * Verified on host Python SQLite 3.45.1 (`VACUUM INTO ?` prepares and
     * binds; the literal path is not needed), and CI exercises the same
     * statement on sqlite-jdbc 3.46.1.3 and the bundled 3.46 driver.
     */
    fun vacuumInto(target: File) {
        check(!target.exists()) { "VACUUM INTO target already exists: ${target.name}" }
        connectionFactory(dbFile, false).use { sql ->
            sql.execute("PRAGMA busy_timeout = 5000")
            sql.execute("VACUUM INTO ?", listOf(target.canonicalPath))
        }
    }

    /**
     * Binary backup export (BR-01/BR-13): `quick_check` on the live DB →
     * `VACUUM INTO` to staging → `quick_check` on the snapshot → manifest
     * → ZIP (DB compressed, manifest alongside) written to [output] in
     * 64 KB chunks. The caller owns [output] (SAF `CreateDocument` stream
     * in production); this closes it. The Markdown export is untouched.
     */
    fun exportTo(output: OutputStream) {
        val staging = freshStagingDir(BACKUP_STAGING_DIR)
        try {
            val liveBytes = dbFile.length()
            requireFreeSpace(
                liveBytes * EXPORT_SPACE_MULTIPLIER_NUMERATOR / SPACE_MULTIPLIER_DENOMINATOR, "backup")
            check(quickCheck(dbFile)) { "The private vault failed its integrity check; backup refused" }
            val snapshot = File(staging, DB_ENTRY)
            vacuumInto(snapshot)
            check(quickCheck(snapshot)) { "The backup snapshot failed its integrity check" }
            val manifest = BackupManifest(
                appId = APP_ID,
                formatVersion = BackupManifest.FORMAT_VERSION,
                dbSchemaVersion = schemaVersion(snapshot),
                createdAt = clock(),
                files = listOf(BackupManifestFile(DB_ENTRY, snapshot.length(), Sha256.file(snapshot)))
            )
            ZipOutputStream(output.buffered(BUFFER_SIZE)).use { zip ->
                zip.putNextEntry(ZipEntry(DB_ENTRY))
                snapshot.inputStream().use { it.copyTo(zip, BUFFER_SIZE) }
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zip.write(manifest.toJson().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Refresh the rotating last-known-good copy (BR-03): `VACUUM INTO` a
     * snapshot after a clean `quick_check` — never a raw WAL copy — staged
     * through `<name>.bak.tmp` + `fsync` + atomic move. Silently does
     * nothing when the live DB is not clean.
     */
    fun refreshLastGood() {
        if (!quickCheck(dbFile)) return
        val tmp = File(dbFile.parentFile, dbFile.name + ".bak.tmp")
        tmp.delete()
        try {
            vacuumInto(tmp)
            check(quickCheck(tmp)) { "The last-good snapshot failed its integrity check" }
            FileOutputStream(tmp, true).use { it.fd.sync() }
            Files.move(tmp.toPath(), lastGoodFile().toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }

    /**
     * Startup "restore last good copy" path (BR-03). When the live DB fails
     * `quick_check` and a last-good copy exists and passes, the corrupt file
     * (plus its `-wal`/`-shm` siblings) is moved aside — never deleted —
     * and the good copy is put in its place. Returns true when a restore
     * happened. Throws a distinct error when the vault is corrupt and no
     * good copy exists.
     */
    fun restoreLastGoodIfCorrupt(): Boolean {
        if (!dbFile.exists() || quickCheck(dbFile)) return false
        val backup = lastGoodFile()
        check(backup.exists() && quickCheck(backup)) {
            "The private vault failed its integrity check and no last good copy is available"
        }
        val aside = File(dbFile.parentFile, "${dbFile.name}.corrupt-${clock()}")
        moveAside(dbFile, aside)
        Files.copy(backup.toPath(), dbFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        deleteStaleSidecars(dbFile)
        check(quickCheck(dbFile)) { "The restored last good copy failed its integrity check" }
        return true
    }

    /** Free-space pre-flight (BR-27): refuse before any bytes move. */
    fun requireFreeSpace(requiredBytes: Long, what: String) {
        val available = freeBytes()
        check(available >= requiredBytes) {
            "Not enough free space for $what: need $requiredBytes bytes, $available available"
        }
    }

    /** Delete stale `-wal`/`-shm` siblings of [file] (BR-23). */
    fun deleteStaleSidecars(file: File) {
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
    }

    private fun freshStagingDir(name: String): File =
        File(cacheDir, name).also {
            it.deleteRecursively()
            check(it.mkdirs()) { "Cannot create the backup staging directory" }
        }

    private fun moveAside(file: File, aside: File) {
        Files.move(file.toPath(), aside.toPath(), StandardCopyOption.ATOMIC_MOVE)
        listOf("-wal", "-shm").forEach { suffix ->
            val sibling = File(file.path + suffix)
            if (sibling.exists()) {
                Files.move(sibling.toPath(), File(aside.path + suffix).toPath(),
                    StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
