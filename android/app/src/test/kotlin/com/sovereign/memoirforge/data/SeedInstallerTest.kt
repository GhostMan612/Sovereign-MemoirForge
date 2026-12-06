// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.JdbcSqlConnection
import com.sovereign.memoirforge.repositoryRoot
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SeedInstallerTest {
    @get:Rule val temporary = TemporaryFolder()

    private val assetBytes: ByteArray
        get() = File(repositoryRoot, "android/app/src/main/assets/lexical_seed.db").readBytes()

    private fun installer(
        dir: File,
        factory: (File, Boolean) -> SqlConnection = { file, readOnly -> JdbcSqlConnection(file, readOnly) }
    ) = SeedInstaller(dir, factory)

    @Test fun installWritesSeedWhenMissingAndOpensIt() {
        val dir = temporary.newFolder("seed")
        val lexical = installer(dir).install(assetBytes)
        lexical.use {
            assertTrue(it.crutchWords("VAGUE_ANCHOR").any { word -> word.phrase == "back then" })
            assertTrue(it.searchLexemes("sharp").size >= 2)
        }
        val reference = File(dir, "lexical_ref.db")
        assertArrayEquals(assetBytes, reference.readBytes())
        JdbcSqlConnection(reference, readOnly = true).use {
            assertEquals(1L, it.query("PRAGMA user_version").single().long("user_version"))
        }
        // Re-installing the same bytes is a no-op open, not a rewrite.
        installer(dir).install(assetBytes).close()
        assertArrayEquals(assetBytes, reference.readBytes())
    }

    @Test fun corruptStagedAssetLeavesGoodSeedInPlace() {
        val dir = temporary.newFolder("seed")
        installer(dir).install(assetBytes).close()
        val good = File(dir, "lexical_ref.db").readBytes()
        val corrupt = assetBytes.copyOf().also {
            // Flip a page-2 b-tree header byte: a byte flipped inside text
            // stays structurally valid and quick_check still reports "ok".
            val pageSize = ((it[16].toInt() and 0xff) shl 8) or (it[17].toInt() and 0xff)
            it[pageSize] = (it[pageSize].toInt() xor 0xff).toByte()
        }
        val failure = runCatching { installer(dir).install(corrupt) }.exceptionOrNull()
        assertNotNull(failure)
        assertArrayEquals(good, File(dir, "lexical_ref.db").readBytes())
        assertFalse(File(dir, "lexical_ref.db.prev").exists())
        assertFalse(File(dir, "lexical_ref.db.tmp").exists())
        installer(dir).install(assetBytes).use {
            assertTrue(it.crutchWords().isNotEmpty())
        }
    }

    @Test fun newSeedFailingToOpenRestoresPreviousGeneration() {
        val dir = temporary.newFolder("seed")
        installer(dir).install(assetBytes).close()
        val good = File(dir, "lexical_ref.db").readBytes()
        // A second seed that differs only in the meta profile value: same
        // length, still a valid database, so it passes staged validation.
        val marker = "seed_v1".toByteArray(Charsets.UTF_8)
        val at = assetBytes.toList().windowed(marker.size).indexOfFirst { it == marker.toList() }
        assertTrue(at >= 0)
        val newer = assetBytes.copyOf()
        "seed_v2".toByteArray(Charsets.UTF_8).copyInto(newer, at)
        var opens = 0
        val flaky = { file: File, readOnly: Boolean ->
            opens++
            if (opens == 2) throw IllegalStateException("injected open failure")
            JdbcSqlConnection(file, readOnly)
        }
        val failure = runCatching { installer(dir, flaky).install(newer) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("injected open failure"))
        assertArrayEquals(good, File(dir, "lexical_ref.db").readBytes())
        assertFalse(File(dir, "lexical_ref.db.prev").exists())
        installer(dir).install(assetBytes).use {
            assertTrue(it.crutchWords().isNotEmpty())
        }
    }

    @Test fun staleWalShmSiblingsDoNotSurviveASwap() {
        val dir = temporary.newFolder("seed")
        installer(dir).install(assetBytes).close()
        File(dir, "lexical_ref.db-wal").writeBytes("stale".toByteArray(Charsets.UTF_8))
        File(dir, "lexical_ref.db-shm").writeBytes("stale".toByteArray(Charsets.UTF_8))
        val newer = assetBytes.copyOf()
        val marker = "seed_v1".toByteArray(Charsets.UTF_8)
        val at = assetBytes.toList().windowed(marker.size).indexOfFirst { it == marker.toList() }
        "seed_v2".toByteArray(Charsets.UTF_8).copyInto(newer, at)
        installer(dir).install(newer).close()
        assertTrue(File(dir, "lexical_ref.db").exists())
        assertFalse(File(dir, "lexical_ref.db-wal").exists())
        assertFalse(File(dir, "lexical_ref.db-shm").exists())
        assertFalse(File(dir, "lexical_ref.db.prev-wal").exists())
        assertFalse(File(dir, "lexical_ref.db.prev-shm").exists())
    }
}
