// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioVaultPolicyTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var filesDir: File
    private lateinit var audioDir: File

    @Before fun setUp() {
        filesDir = temporary.root
        audioDir = File(filesDir, "memoir_vault/audio").apply { mkdirs() }
    }

    @Test fun legitClipInsideTheVaultIsAccepted() {
        val clip = File(audioDir, "session_1_1.m4a").apply { writeText("aac") }
        assertTrue(AudioVaultPolicy.isVaultClip(audioDir, clip.absolutePath))
        assertEquals(clip.canonicalFile, AudioVaultPolicy.requireVaultClip(audioDir, clip.absolutePath))
    }

    @Test fun traversalOutOfTheVaultIsRejectedAndLeavesTheFileAlone() {
        val outside = File(filesDir, "outside.m4a").apply { writeText("not-vault") }
        val traversal = File(audioDir, "../outside.m4a").absolutePath
        assertFalse(AudioVaultPolicy.isVaultClip(audioDir, traversal))
        assertThrows(IllegalArgumentException::class.java) {
            AudioVaultPolicy.requireVaultClip(audioDir, traversal)
        }
        assertTrue(outside.exists())
    }

    @Test fun absolutePathOutsideTheVaultIsRejected() {
        val sibling = File(filesDir, "memoir_vault/other.m4a").apply { writeText("x") }
        assertFalse(AudioVaultPolicy.isVaultClip(audioDir, sibling.absolutePath))
        assertThrows(IllegalArgumentException::class.java) {
            AudioVaultPolicy.requireVaultClip(audioDir, sibling.absolutePath)
        }
    }

    @Test fun nonM4aMissingAndDirectoryPathsAreRejected() {
        val text = File(audioDir, "notes.txt").apply { writeText("x") }
        assertFalse(AudioVaultPolicy.isVaultClip(audioDir, text.absolutePath))
        assertFalse(AudioVaultPolicy.isVaultClip(audioDir, File(audioDir, "missing.m4a").absolutePath))
        assertFalse(AudioVaultPolicy.isVaultClip(audioDir, audioDir.absolutePath))
        assertThrows(IllegalArgumentException::class.java) {
            AudioVaultPolicy.requireVaultClip(audioDir, text.absolutePath)
        }
    }

    @Test fun vaultAudioDirResolvesUnderFilesDir() {
        assertEquals(File(filesDir, "memoir_vault/audio").canonicalFile,
            AudioVaultPolicy.vaultAudioDir(filesDir))
    }
}
