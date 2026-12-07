// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioVaultRecoveryTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun clip(name: String): File = File(temporary.root, "memoir_vault/audio/$name").also {
        it.parentFile!!.mkdirs()
        it.writeText("test-container")
    }
    @Test fun completeUnlinkedClipIsRecoveredWithoutChangingItsBytes() {
        val file = clip("session_1_123.m4a")
        val recovered = AudioVaultRecovery.findPending(temporary.root, 1, emptySet()) { 1800 }
        assertEquals(file.canonicalPath, recovered!!.audioPath)
        assertEquals(1800L, recovered.endMs)
        assertEquals("test-container", file.readText())
    }
    @Test fun linkedSourcesAreNeverReattachedAutomatically() {
        val file = clip("session_1_123.m4a")
        assertNull(AudioVaultRecovery.findPending(temporary.root, 1, setOf(file.canonicalPath)) { 1800 })
    }
    @Test fun foreignSessionAndArbitraryFilenamesAreIgnored() {
        clip("session_2_123.m4a")
        clip("arbitrary.m4a")
        assertNull(AudioVaultRecovery.findPending(temporary.root, 1, emptySet()) { 1800 })
    }
    @Test fun emptyOrIncompleteClipsAreNotClaimedAsCompleted() {
        val file = clip("session_1_123.m4a")
        assertNull(AudioVaultRecovery.findPending(temporary.root, 1, emptySet()) { error("invalid container") })
        file.writeBytes(byteArrayOf())
        assertNull(AudioVaultRecovery.findPending(temporary.root, 1, emptySet()) { 1800 })
        assertTrue(file.exists())
    }
    @Test fun oldestPendingClipIsChosenDeterministically() {
        clip("session_1_200.m4a")
        val first = clip("session_1_100.m4a")
        assertEquals(first.canonicalPath,
            AudioVaultRecovery.findPending(temporary.root, 1, emptySet()) { 1800 }!!.audioPath)
    }

    // BR-10: the startup sweep returns EVERY orphan, across sessions —
    // not just the first file for the active session.
    @Test fun scanPendingReturnsEveryOrphanAcrossSessions() {
        val first = clip("session_1_100.m4a")
        val third = clip("session_1_200.m4a")
        val second = clip("session_2_100.m4a")
        val found = AudioVaultRecovery.scanPending(temporary.root, emptySet()) { 1800 }
        assertEquals(
            listOf(first.canonicalPath, third.canonicalPath, second.canonicalPath),
            found.filterIsInstance<PendingClipResult.Recoverable>().map { it.clip.audioPath })
    }

    // BR-10: a duration-0 clip is surfaced as damaged, never silently skipped.
    @Test fun durationZeroClipIsSurfacedAsDamagedNotSkipped() {
        val file = clip("session_1_123.m4a")
        val found = AudioVaultRecovery.scanPending(temporary.root, emptySet()) { 0 }
        assertEquals(1, found.size)
        val damaged = found.single() as PendingClipResult.Damaged
        assertEquals(1L, damaged.clip.sessionId)
        assertEquals(file.canonicalPath, damaged.clip.audioPath)
        assertTrue(damaged.clip.reason.isNotBlank())
        assertTrue(file.exists())
        // And it is never offered as a transcribable clip.
        assertNull(AudioVaultRecovery.findPending(temporary.root, 1, emptySet()) { 0 })
    }

    @Test fun unreadableClipIsSurfacedAsDamaged() {
        clip("session_1_123.m4a")
        val found = AudioVaultRecovery.scanPending(temporary.root, emptySet()) { error("invalid container") }
        assertEquals(1, found.size)
        assertTrue(found.single() is PendingClipResult.Damaged)
    }

    @Test fun emptyFileIsSurfacedAsDamaged() {
        val file = clip("session_1_123.m4a")
        file.writeBytes(byteArrayOf())
        val found = AudioVaultRecovery.scanPending(temporary.root, emptySet()) { 1800 }
        assertEquals(1, found.size)
        assertTrue(found.single() is PendingClipResult.Damaged)
    }

    @Test fun linkedClipsAndForeignNamesAreNeverSwept() {
        val linked = clip("session_1_100.m4a")
        clip("session_1_200.m4a")
        clip("arbitrary.m4a")
        val found = AudioVaultRecovery.scanPending(temporary.root, setOf(linked.canonicalPath)) { 1800 }
        assertEquals(listOf("session_1_200.m4a"),
            found.filterIsInstance<PendingClipResult.Recoverable>().map { File(it.clip.audioPath).name })
    }

    @Test fun unfinalisedOrphansAreSweptAndLinkedOrUsableFilesAreUntouched() {
        val orphan = clip("session_1_100.m4a")
        val usable = clip("session_1_200.m4a")
        val linkedOrphan = clip("session_1_300.m4a")
        val empty = clip("session_1_400.m4a")
        empty.writeBytes(byteArrayOf())
        val deleted = AudioVaultRecovery.sweepOrphans(temporary.root,
            setOf(linkedOrphan.canonicalPath)) {
            if (it.name.contains("100") || it.name.contains("300")) 0 else 1800
        }
        assertEquals(listOf(orphan.canonicalFile, empty.canonicalFile),
            deleted.map { it.canonicalFile })
        assertFalse(orphan.exists())
        assertFalse(empty.exists())
        assertTrue(usable.exists())
        assertTrue(linkedOrphan.exists())
    }

    @Test fun sweepIgnoresForeignNamesAndNonFiles() {
        val foreign = clip("arbitrary.m4a")
        val deleted = AudioVaultRecovery.sweepOrphans(temporary.root, emptySet()) { 0 }
        assertTrue(deleted.isEmpty())
        assertTrue(foreign.exists())
    }
}
