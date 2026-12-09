// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Hooks a staged restore needs from the app layer (BR-15). The manager owns
 * files and validation; the app owns the studio lifecycle, so quiesce and
 * reopen are supplied by the caller and run at exactly the points below.
 */
interface RestoreHooks {
    /** Stop voice/recording and close the studio (P0's `closeStudio()`). */
    suspend fun quiesce()

    /**
     * Re-open the studio on the live file and verify it opens cleanly
     * (production: `openStudio()` — its `MemoirDatabase` init runs
     * `quick_check`; the smoke read follows in the restarted session's
     * `initialize()`). Throws on any failure; the manager then rolls back.
     */
    suspend fun reopen()
}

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
        // NEW-01: the share contract for the Settings backup entry point.
        // The archive is P1's plaintext ZIP, so the picker advertises
        // `application/zip` and the file is named `.zip` — never `.sbk`:
        // `.sbk` is the passphrase-encrypted format from P4 (BR-14,
        // decision-gated), and naming a plaintext ZIP `.sbk` would promise
        // encryption that does not exist yet. The restore picker accepts
        // the ZIP MIME plus a wildcard fallback: a `.zip` saved by another
        // app or renamed by the user may arrive with a generic MIME type.
        const val EXPORT_MIME_TYPE = "application/zip"
        const val EXPORT_FILE_NAME = "memoirforge-backup.zip"
        val RESTORE_MIME_TYPES = listOf("application/zip", "*/*")
        const val BUFFER_SIZE = 64 * 1024
        const val ZIP_BOMB_RATIO = 100L
        /** `PK\x03\x04` — a ZIP local file header; an empty archive is `PK\x05\x06`. */
        val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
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

    /**
     * Staged restore (BR-15/BR-27): SAF `OpenDocument` bytes in, live vault
     * swapped, studio rebuilt by the hooks — with automatic rollback on any
     * failure after the swap. Every check that can refuse runs BEFORE the
     * quiesce, so a bad archive never disturbs a running studio:
     * magic bytes → Zip-Slip + Zip-Bomb extraction into
     * `cacheDir/restore-staging/` → manifest SHA-256 → `quick_check` on the
     * staged DB → schema check (refuse newer, refuse v0, refuse older —
     * no migration chain exists yet, P6) → pre-flight gates (app-ID,
     * disk ≥ 2.2× uncompressed) → quiesce → move live to `rollback/` →
     * atomic swap → delete stale `-wal`/`-shm` → reopen + commit, or
     * automatic rollback on any failure. A restore into a fresh install
     * (no live DB yet) is supported: there is simply nothing to roll back.
     */
    suspend fun restore(input: InputStream, hooks: RestoreHooks) {
        val staging = freshStagingDir(RESTORE_STAGING_DIR)
        try {
            recoverInterruptedRestore()
            extractArchive(input, staging)
            val manifest = BackupManifest.parse(File(staging, MANIFEST_ENTRY).readText(Charsets.UTF_8))
            checkSchema(manifest)
            verifyManifest(staging, manifest)
            val stagedDb = File(staging, DB_ENTRY)
            check(quickCheck(stagedDb)) { "The staged backup database failed its integrity check" }
            require(schemaVersion(stagedDb) == manifest.dbSchemaVersion) {
                "Backup manifest disagrees with its database schema version"
            }
            val totalBytes = manifest.files.sumOf { it.bytes }
            requireFreeSpace(
                totalBytes * RESTORE_SPACE_MULTIPLIER_NUMERATOR / SPACE_MULTIPLIER_DENOMINATOR, "restore")
            hooks.quiesce()
            val rollbackDir = File(dbFile.parentFile, "rollback")
            moveLiveToRollback(rollbackDir)
            try {
                swapIn(stagedDb)
                hooks.reopen()
            } catch (failure: Exception) {
                val rollbackFailure = runCatching { rollbackFrom(rollbackDir) }.exceptionOrNull()
                rollbackFailure?.let { failure.addSuppressed(it) }
                val reopenFailure = runCatching { hooks.reopen() }.exceptionOrNull()
                if (rollbackFailure == null && reopenFailure == null) {
                    // The live vault is back byte-identical and the studio
                    // reopened on it, so the rollback copy is redundant.
                    // Keep it whenever either step failed: the next
                    // restore's recoverInterruptedRestore() can still use it.
                    rollbackDir.deleteRecursively()
                } else {
                    reopenFailure?.let { failure.addSuppressed(it) }
                }
                throw failure
            }
            rollbackDir.deleteRecursively()
        } finally {
            staging.deleteRecursively()
        }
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

    private fun extractArchive(input: InputStream, staging: File) {
        val pushback = PushbackInputStream(input, ZIP_MAGIC.size)
        val magic = ByteArray(ZIP_MAGIC.size)
        var read = 0
        while (read < magic.size) {
            val n = pushback.read(magic, read, magic.size - read)
            if (n < 0) break
            read += n
        }
        require(read == magic.size && magic.contentEquals(ZIP_MAGIC)) {
            "Not a MemoirForge backup archive (missing ZIP magic)"
        }
        pushback.unread(magic, 0, magic.size)
        val counting = CountingInputStream(pushback)
        var uncompressed = 0L
        val seen = mutableSetOf<String>()
        ZipInputStream(counting).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(entry.name !in seen) { "Duplicate archive entry: ${entry.name}" }
                seen += entry.name
                val target = File(staging, entry.name).canonicalFile
                require(target.path.startsWith(staging.canonicalFile.path + File.separator)) {
                    "Archive entry escapes the staging directory: ${entry.name}"
                }
                // P5 extends this allowlist with media/<sha256>.m4a.
                require(entry.name == DB_ENTRY || entry.name == MANIFEST_ENTRY) {
                    "Unexpected archive entry: ${entry.name}"
                }
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        uncompressed += n
                        // Zip-Bomb quota (BR-13): 100x ratio against the
                        // compressed bytes actually consumed. Read-ahead can
                        // only make the count larger (lenient), never smaller.
                        check(uncompressed <= ZIP_BOMB_RATIO * maxOf(1L, counting.bytes)) {
                            "Archive expands more than ${ZIP_BOMB_RATIO}x its compressed size"
                        }
                    }
                    out.fd.sync()
                }
                zip.closeEntry()
            }
        }
        require(seen.containsAll(listOf(DB_ENTRY, MANIFEST_ENTRY))) {
            "Backup archive is missing its database or manifest"
        }
    }

    private fun checkSchema(manifest: BackupManifest) {
        require(manifest.appId == APP_ID) { "Backup is from a different app: ${manifest.appId}" }
        require(manifest.formatVersion == BackupManifest.FORMAT_VERSION) {
            if (manifest.formatVersion > BackupManifest.FORMAT_VERSION) "Backup format is newer than this app"
            else "Backup format version is invalid: ${manifest.formatVersion}"
        }
        require(manifest.dbSchemaVersion != 0) { "Backup contains an empty database" }
        require(manifest.dbSchemaVersion <= MemoirDatabase.CURRENT_DB_VERSION) {
            if (manifest.dbSchemaVersion > MemoirDatabase.CURRENT_DB_VERSION)
                "Backup database is newer than this app"
            else "Backup database is older than this app and no migration chain exists yet"
        }
    }

    private fun verifyManifest(staging: File, manifest: BackupManifest) {
        val staged = staging.walkTopDown().filter { it.isFile }
            .map { it.relativeTo(staging).invariantSeparatorsPath }.toSet()
        val expected = manifest.files.map { it.path }.toSet() + MANIFEST_ENTRY
        require(staged == expected) { "Archive contents do not match its manifest" }
        manifest.files.forEach { file ->
            val target = File(staging, file.path)
            require(target.length() == file.bytes) { "Manifest size mismatch: ${file.path}" }
            require(Sha256.file(target) == file.sha256) { "Manifest SHA-256 mismatch: ${file.path}" }
        }
    }

    private fun moveLiveToRollback(rollbackDir: File) {
        check(rollbackDir.mkdirs()) { "Cannot create the rollback directory" }
        if (dbFile.exists()) moveAside(dbFile, File(rollbackDir, dbFile.name))
    }

    private fun swapIn(stagedDb: File) {
        val tmp = File(dbFile.parentFile, dbFile.name + ".restore-tmp")
        tmp.delete()
        try {
            Files.copy(stagedDb.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING)
            FileOutputStream(tmp, true).use { it.fd.sync() }
            Files.move(tmp.toPath(), dbFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        deleteStaleSidecars(dbFile)
    }

    private fun rollbackFrom(rollbackDir: File) {
        val backup = File(rollbackDir, dbFile.name)
        if (!backup.exists()) return
        deleteStaleSidecars(dbFile)
        dbFile.delete()
        moveAside(backup, dbFile)
    }

    /**
     * A previous restore that crashed mid-swap leaves the rollback copy
     * behind. When the live DB is missing or corrupt, the verified rollback
     * copy is the last good vault: put it back (keeping the corrupt live
     * file aside). When the live DB is healthy, the swap already completed
     * and the stale rollback is redundant. Runs at startup and before a new
     * restore; in the healthy case it only deletes a stale directory.
     *
     * Returns true when a rollback copy was actually put back, so the caller
     * can tell the user instead of silently presenting a different vault.
     */
    fun recoverInterruptedRestore(): Boolean {
        val rollbackDir = File(dbFile.parentFile, "rollback")
        // A crash mid-swap can also leave the staged copy behind; it is never
        // authoritative (the rollback copy is), so it is always removed.
        File(dbFile.parentFile, dbFile.name + ".restore-tmp").delete()
        val backup = File(rollbackDir, dbFile.name)
        if (!backup.exists()) {
            rollbackDir.deleteRecursively()
            return false
        }
        var recovered = false
        if (!dbFile.exists() || !quickCheck(dbFile)) {
            check(quickCheck(backup)) {
                "A previous restore did not complete and its rollback copy is damaged"
            }
            if (dbFile.exists()) {
                moveAside(dbFile, File(dbFile.parentFile, "${dbFile.name}.corrupt-${clock()}"))
            }
            deleteStaleSidecars(dbFile)
            moveAside(backup, dbFile)
            check(quickCheck(dbFile)) { "The recovered rollback copy failed its integrity check" }
            recovered = true
        }
        rollbackDir.deleteRecursively()
        return recovered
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

/** Counts compressed bytes consumed from the underlying archive stream. */
private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
    var bytes = 0L
        private set

    override fun read(): Int = super.read().also { if (it >= 0) bytes++ }

    override fun read(b: ByteArray, off: Int, len: Int): Int =
        super.read(b, off, len).also { if (it > 0) bytes += it }
}
