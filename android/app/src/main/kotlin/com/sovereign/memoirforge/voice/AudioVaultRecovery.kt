// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.media.MediaMetadataRetriever
import java.io.File

object AudioVaultRecovery {
    fun findPending(
        filesDirectory: File,
        sessionId: Long,
        linkedPaths: Set<String>,
        durationMs: (File) -> Long = ::androidDuration
    ): AudioClip? {
        val directory = File(filesDirectory, "memoir_vault/audio")
        return directory.listFiles().orEmpty().sortedBy { it.name }.firstNotNullOfOrNull { file ->
            val match = Regex("""session_(\d+)_(\d+)\.m4a""").matchEntire(file.name) ?: return@firstNotNullOfOrNull null
            if (!file.isFile || file.length() == 0L || file.canonicalFile.parentFile != directory.canonicalFile ||
                match.groupValues[1].toLongOrNull() != sessionId || file.canonicalPath in linkedPaths)
                return@firstNotNullOfOrNull null
            val duration = runCatching { durationMs(file) }.getOrDefault(0)
            if (duration > 0) AudioClip(sessionId, file.canonicalPath, 0, duration) else null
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
}
