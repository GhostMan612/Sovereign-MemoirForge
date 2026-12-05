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
}
