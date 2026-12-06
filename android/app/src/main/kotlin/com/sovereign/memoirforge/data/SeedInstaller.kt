// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Lexical seed install (BR-12/BR-23/BR-24). The shipped seed is rebuildable
 * from the APK, but a bad asset used to destroy the last good seed: the old
 * code moved the asset over the live file and only then opened it.
 *
 * This installer validates the staged asset read-only BEFORE the atomic
 * move, keeps the previous good file as `lexical_ref.db.prev` for one
 * generation until the new seed opens cleanly, restores it if the new seed
 * fails to open, and deletes stale `-wal`/`-shm` siblings at the swap.
 * A corrupt staged asset leaves the good seed in place.
 *
 * Extracted from `MemoirApplication.openStudio()` so the JVM test harness
 * can drive it through `JdbcSqlConnection`; production uses
 * `BundledSqlConnection`.
 */
class SeedInstaller(
    private val directory: File,
    private val connectionFactory: (File, Boolean) -> SqlConnection =
        { file, readOnly -> BundledSqlConnection(file, readOnly) }
) {
    companion object {
        const val SEED_FILE = "lexical_ref.db"
        const val PREV_FILE = "lexical_ref.db.prev"
        const val STAGING_FILE = "lexical_ref.db.tmp"
    }

    fun install(seedBytes: ByteArray): LexicalRefDatabase {
        val reference = File(directory, SEED_FILE)
        val seedHash = Sha256.bytes(seedBytes)
        if (reference.exists() && Sha256.file(reference) == seedHash) {
            return open(reference)
        }
        val staging = File(directory, STAGING_FILE)
        FileOutputStream(staging).use { it.write(seedBytes); it.fd.sync() }
        try {
            // Validate the staged asset read-only BEFORE touching live data.
            val probe = connectionFactory(staging, true)
            try {
                LexicalRefDatabase(probe).close()
            } catch (failure: Exception) {
                runCatching { probe.close() }
                throw failure
            }
            val prev = File(directory, PREV_FILE)
            if (reference.exists()) moveWithSidecars(reference, prev)
            Files.move(staging.toPath(), reference.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            deleteStaleSidecars(reference)
            try {
                return open(reference).also {
                    // The new seed opened cleanly: the previous generation is redundant.
                    prev.delete()
                    deleteStaleSidecars(prev)
                }
            } catch (failure: Exception) {
                // The new seed failed to open: put the previous generation back.
                if (prev.exists()) {
                    runCatching { deleteStaleSidecars(reference) }
                    reference.delete()
                    runCatching { moveWithSidecars(prev, reference) }
                }
                throw failure
            }
        } finally {
            staging.delete()
        }
    }

    private fun open(file: File) = LexicalRefDatabase(connectionFactory(file, true))

    private fun moveWithSidecars(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(),
            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        listOf("-wal", "-shm").forEach { suffix ->
            val sibling = File(from.path + suffix)
            if (sibling.exists()) {
                Files.move(sibling.toPath(), File(to.path + suffix).toPath(),
                    StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private fun deleteStaleSidecars(file: File) {
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
    }
}
