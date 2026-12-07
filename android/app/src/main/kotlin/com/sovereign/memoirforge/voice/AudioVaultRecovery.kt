// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.media.MediaMetadataRetriever
import java.io.File

/** A clip whose header cannot be read (duration 0 / unreadable container). */
data class DamagedClip(val sessionId: Long, val audioPath: String, val reason: String)

/**
 * One unlinked `.m4a` file found by the startup sweep: either a clip that
 * can still be recovered, or a damaged one the user must decide about.
 */
sealed interface PendingClipResult {
    data class Recoverable(val clip: AudioClip) : PendingClipResult
    data class Damaged(val clip: DamagedClip) : PendingClipResult
}

object AudioVaultRecovery {
    fun findPending(
        filesDirectory: File,
        sessionId: Long,
        linkedPaths: Set<String>,
        durationMs: (File) -> Long = ::androidDuration
    ): AudioClip? {
        // The one-shot shape the startup path used to offer: the first
        // recoverable clip for this session, oldest first. The queue
        // (scanPending) is the replacement; this stays for callers that
        // only ever wanted one clip.
        return scanPending(filesDirectory, linkedPaths, durationMs)
            .filterIsInstance<PendingClipResult.Recoverable>()
            .firstOrNull { it.clip.sessionId == sessionId }?.clip
    }

    /**
     * Startup orphan sweep (BR-10): every unlinked `.m4a` under
     * `memoir_vault/audio`, across ALL sessions — not just the active
     * one, and not just the first file. Sorted by filename (oldest
     * first: `session_<id>_<timestamp>.m4a` sorts by session, then time).
     *
     * A file is Recoverable when its duration reads > 0. A non-empty file
     * whose duration reads 0 (or cannot be read at all — exactly the state
     * of a clip killed mid-write with a corrupt header) is Damaged, never
     * silently skipped: the user sees "damaged clip — keep or delete?"
     * instead of the file lingering on disk forever, invisible. Zero-length
     * files are Damaged too ("empty file") — they are not completed clips,
     * but they are not nothing either.
     */
    fun scanPending(
        filesDirectory: File,
        linkedPaths: Set<String>,
        durationMs: (File) -> Long = ::androidDuration
    ): List<PendingClipResult> {
        val directory = File(filesDirectory, "memoir_vault/audio")
        return directory.listFiles().orEmpty().sortedBy { it.name }.mapNotNull { file ->
            val match = Regex("""session_(\d+)_(\d+)\.m4a""").matchEntire(file.name) ?: return@mapNotNull null
            if (!file.isFile || file.canonicalFile.parentFile != directory.canonicalFile ||
                file.canonicalPath in linkedPaths)
                return@mapNotNull null
            val sessionId = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            if (file.length() == 0L) {
                return@mapNotNull PendingClipResult.Damaged(
                    DamagedClip(sessionId, file.canonicalPath, "empty file"))
            }
            val duration = runCatching { durationMs(file) }.getOrDefault(0)
            if (duration > 0) PendingClipResult.Recoverable(
                AudioClip(sessionId, file.canonicalPath, 0, duration))
            else PendingClipResult.Damaged(
                DamagedClip(sessionId, file.canonicalPath,
                    "unreadable or zero-length recording — likely killed mid-write"))
        }
    }

    /**
     * Process-death orphans (M-01): a process that dies mid-recording leaves
     * an unfinalised `.m4a` behind (no `moov` atom, so its duration reads as
     * 0) and `findPending` will never re-link it — nothing ever cleaned it
     * up. Such a file is untranscribable and unplayable, so the startup
     * sweep deletes it best-effort instead of letting orphans accumulate
     * forever. Only files matching the vault clip name shape are ever
     * touched, linked files are never deleted, and the sweep runs at startup
     * when no recording can be active. Returns the files actually deleted.
     */
    fun sweepOrphans(
        filesDirectory: File,
        linkedPaths: Set<String>,
        durationMs: (File) -> Long = ::androidDuration
    ): List<File> {
        val directory = File(filesDirectory, "memoir_vault/audio")
        return directory.listFiles().orEmpty().sortedBy { it.name }.mapNotNull { file ->
            if (Regex("""session_\d+_\d+\.m4a""").matchEntire(file.name) == null ||
                !file.isFile || file.canonicalFile.parentFile != directory.canonicalFile ||
                file.canonicalPath in linkedPaths) return@mapNotNull null
            val duration = runCatching { durationMs(file) }.getOrDefault(0)
            if (file.length() == 0L || duration <= 0) {
                runCatching { file.delete() }
                if (!file.exists()) file else null
            } else null
        }
    }

    private fun androidDuration(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } finally {
            runCatching { retriever.release() }
        }
    }
}
