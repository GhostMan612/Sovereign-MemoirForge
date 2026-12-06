// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.File

/**
 * One-time legacy migration planning (spec ~/workspace/shared-gguf-store/SPEC.md §9).
 *
 * Pure decision logic, unit-testable on the JVM: given the legacy private-dir
 * files, the hashes already present in the shared folder, and the moved
 * markers, decide which files still need a move. The actual copy + verify +
 * delete runs in [SharedGgufStore.migrateLegacy]; this planner is what the
 * settings screen shows ("Move Qwen2.5-0.5B (0.5 GB) to the shared folder?")
 * and what guarantees the app never re-prompts for a moved model.
 *
 * A file is a candidate only when its hash is neither already in the shared
 * folder nor marked moved. Declined files stay candidates until the next app
 * update — the planner itself is stateless; the caller records declines by
 * simply not migrating, and the marker is written only on a completed move.
 */
data class MigrationCandidate(
    val file: File,
    val sha256: String,
    val bytes: Long
)

object GgufMigration {
    fun plan(
        legacyFiles: List<File>,
        sharedHashes: Set<String>,
        movedHashes: Set<String>
    ): List<MigrationCandidate> {
        val candidates = ArrayList<MigrationCandidate>()
        legacyFiles
            .filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
            .sortedBy { it.name }
            .forEach { file ->
                val sha = runCatching {
                    file.inputStream().use { sha256Stream(it) }
                }.getOrNull() ?: return@forEach
                if (sha in sharedHashes || sha in movedHashes) return@forEach
                candidates += MigrationCandidate(file, sha, file.length())
            }
        return candidates
    }
}
