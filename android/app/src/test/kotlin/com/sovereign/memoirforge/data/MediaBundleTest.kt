// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.TestVault
import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaBundleTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var audioDir: File
    private lateinit var stagedDir: File

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        audioDir = File(temporary.root, "audio").apply { mkdirs() }
        stagedDir = File(temporary.root, "staged").apply { mkdirs() }
    }

    @After fun tearDown() { vault.close() }

    private fun clip(name: String, bytes: ByteArray): File =
        File(audioDir, name).apply { writeBytes(bytes) }

    private fun stagedClip(sha: String, bytes: ByteArray): File =
        File(stagedDir, "$sha.m4a").apply { writeBytes(bytes) }

    @Test fun collectLiveMediaDedupsByHashAndKeysAreContentAddressed() {
        val same = "fake-audio-bytes".toByteArray(Charsets.UTF_8)
        val first = clip("session_1_100.m4a", same)
        val twin = clip("session_1_200.m4a", same)
        val other = clip("session_2_300.m4a", "other-clip".toByteArray(Charsets.UTF_8))
        val entries = MediaBundle.collectLiveMedia(
            listOf(first.absolutePath, twin.absolutePath, other.absolutePath, null), audioDir)
        assertEquals(2, entries.size)
        val bySha = entries.associateBy { it.sha256 }
        assertEquals(setOf(MediaBundle.sha256(first), MediaBundle.sha256(other)), bySha.keys)
        assertEquals("media/${MediaBundle.sha256(first)}.m4a",
            entries.single { it.sourcePath == first.absolutePath }.archivePath)
        assertTrue(entries.any { it.sourcePath == other.absolutePath })
    }

    @Test fun collectLiveMediaFailsLoudlyOnMissingOutsideOrWrongType() {
        val missing = File(audioDir, "session_9_9.m4a")
        val failure = runCatching {
            MediaBundle.collectLiveMedia(listOf(missing.absolutePath), audioDir)
        }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("missing"))
        val outside = File(temporary.root, "elsewhere.m4a").apply { writeBytes("x".toByteArray()) }
        assertThrows(IllegalArgumentException::class.java) {
            MediaBundle.collectLiveMedia(listOf(outside.absolutePath), audioDir)
        }
        val text = clip("notes.txt", "not audio".toByteArray(Charsets.UTF_8))
        assertThrows(IllegalArgumentException::class.java) {
            MediaBundle.collectLiveMedia(listOf(text.absolutePath), audioDir)
        }
    }

    @Test fun restoreMediaInstallsSkipsPresentAndReplacesCorrupt() {
        val bytes = "fake-audio-bytes".toByteArray(Charsets.UTF_8)
        val sha = MediaBundle.sha256(File(audioDir, "seed.m4a").apply { writeBytes(bytes) })
        val staged = stagedClip(sha, bytes)
        val installed = MediaBundle.restoreMedia(mapOf("media/$sha.m4a" to staged), audioDir)
        assertEquals(1, installed.size)
        val target = File(audioDir, "$sha.m4a")
        assertArrayEquals(bytes, target.readBytes())

        // Skip-present: a correct installed clip is left untouched.
        val before = target.readBytes()
        MediaBundle.restoreMedia(mapOf("media/$sha.m4a" to staged), audioDir)
        assertArrayEquals(before, target.readBytes())

        // Present-but-corrupt: replaced from staging.
        target.writeBytes("corrupt".toByteArray(Charsets.UTF_8))
        MediaBundle.restoreMedia(mapOf("media/$sha.m4a" to staged), audioDir)
        assertArrayEquals(bytes, target.readBytes())

        // Staged bytes that do not hash to their key refuse.
        val liar = stagedClip("a".repeat(64), "different-bytes".toByteArray(Charsets.UTF_8))
        assertThrows(IllegalArgumentException::class.java) {
            MediaBundle.restoreMedia(mapOf("media/${"a".repeat(64)}.m4a" to liar), audioDir)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MediaBundle.restoreMedia(mapOf("audio/$sha.m4a" to staged), audioDir)
        }
    }

    @Test fun restoreWithAudioRewritesPathsAndPlaybackResolves() {
        val bytes = "fake-audio-bytes".toByteArray(Charsets.UTF_8)
        val oldPath = "/old/device/memoir_vault/audio/session_1_100.m4a"
        val session = vault.memoir.createSession("Porch", GrillingPreset.SENSORY)
        vault.memoir.appendUtterance(session, "Acrid oil in the garage.", audioPath = oldPath,
            startMs = 10, endMs = 20)
        val sha = MediaBundle.sha256(File(audioDir, "seed.m4a").apply { writeBytes(bytes) })
        val staged = stagedClip(sha, bytes)
        MediaBundle.restoreMedia(mapOf("media/$sha.m4a" to staged), audioDir)
        val rewritten = MediaBundle.rewriteAudioPaths(vault.sql, audioDir, mapOf(oldPath to sha))
        assertEquals(1, rewritten)
        val stored = vault.memoir.utterances().single().audioPath!!
        assertEquals(File(audioDir, "$sha.m4a").canonicalPath, stored)
        assertEquals(10L, vault.memoir.utterances().single().startMs)
        assertEquals(20L, vault.memoir.utterances().single().endMs)
        // The rewritten path satisfies AudioVaultPlayer's rule.
        val resolved = MediaBundle.resolvePlaybackPath(stored, audioDir)
        assertNotNull(resolved)
        assertArrayEquals(bytes, resolved!!.readBytes())
        assertNull(MediaBundle.resolvePlaybackPath(oldPath, audioDir))
    }

    @Test fun missingAudioFailsLoudlyOnRestore() {
        val session = vault.memoir.createSession("Porch", GrillingPreset.SENSORY)
        vault.memoir.appendUtterance(session, "Acrid oil in the garage.",
            audioPath = "/old/device/memoir_vault/audio/session_1_100.m4a")
        val failure = runCatching {
            MediaBundle.rewriteAudioPaths(vault.sql, audioDir, emptyMap())
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure!!.message!!.contains("no bundled clip"))
    }

    @Test fun pruneOrphansDeletesOnlyUnreferencedClips() {
        val kept = clip("a".repeat(64) + ".m4a", "kept".toByteArray(Charsets.UTF_8))
        val orphan = clip("b".repeat(64) + ".m4a", "orphan".toByteArray(Charsets.UTF_8))
        val notes = clip("notes.txt", "keep me".toByteArray(Charsets.UTF_8))
        val deleted = MediaBundle.pruneOrphans(setOf("a".repeat(64)), audioDir)
        assertEquals(listOf(orphan), deleted)
        assertTrue(kept.isFile)
        assertTrue(notes.isFile)
        assertFalse(orphan.exists())
    }

    @Test fun databaseOnlyIsTheDefaultScope() {
        // The export toggle defaults to Database Only (BR-07); Glenn's call
        // to change it. Pinned here so a reorder is a deliberate decision.
        assertEquals(BackupScope.DATABASE_ONLY, BackupScope.entries.first())
    }
}
