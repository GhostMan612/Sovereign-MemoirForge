// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Migration planning tests (SPEC.md §9): only legacy files whose hash is
 * neither already in the shared folder nor marked moved are candidates, so
 * the app never re-prompts for a moved model.
 */
class GgufMigrationTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun legacyFile(name: String, bytes: ByteArray): File {
        val dir = File(temporary.root, "legacy").also { it.mkdirs() }
        return File(dir, name).also { it.writeBytes(bytes) }
    }

    @Test fun alreadySharedAndAlreadyMovedFilesAreNotCandidates() {
        val present = legacyFile("present.gguf", ByteArray(100) { 1 })
        val moved = legacyFile("moved.gguf", ByteArray(100) { 2 })
        val pending = legacyFile("pending.gguf", ByteArray(100) { 3 })
        legacyFile("notes.txt", ByteArray(10) { 4 })
        val candidates = GgufMigration.plan(
            legacyFiles = listOf(present, moved, pending, File(temporary.root, "legacy/notes.txt")),
            sharedHashes = setOf(digest(present.readBytes())),
            movedHashes = setOf(digest(moved.readBytes()))
        )
        assertEquals(1, candidates.size)
        assertEquals("pending.gguf", candidates[0].file.name)
        assertEquals(digest(pending.readBytes()), candidates[0].sha256)
    }

    @Test fun emptyLegacyDirPlansNothing() {
        assertTrue(GgufMigration.plan(emptyList(), emptySet(), emptySet()).isEmpty())
    }

    @Test fun candidatesAreSortedByFilename() {
        val b = legacyFile("b.gguf", ByteArray(10) { 9 })
        val a = legacyFile("a.gguf", ByteArray(10) { 8 })
        val candidates = GgufMigration.plan(listOf(b, a), emptySet(), emptySet())
        assertEquals(listOf("a.gguf", "b.gguf"), candidates.map { it.file.name })
    }
}
