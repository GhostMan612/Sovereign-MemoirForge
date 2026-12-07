// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AudioVaultRecorderTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Backend : RecorderBackend {
        var stops = 0
        var releases = 0
        var failStart = false
        var failStop = false
        var writeBytes = true
        override fun start(file: File) {
            if (failStart) error("start failed")
            if (writeBytes) file.writeBytes(byteArrayOf(1, 2, 3))
        }
        override fun stop() { stops++; if (failStop) error("stop failed") }
        override fun release() { releases++ }
        override fun amplitude() = 1700
    }
    private var elapsed = 0L
    private fun recorder(backend: Backend, space: Long = AudioVaultPolicy.MIN_FREE_BYTES) =
        AudioVaultRecorder(temporary.root, { backend }, { space }, { 123456789L }, { elapsed })

    @Test fun clipPathMatchesThePrivateVaultContract() {
        assertEquals(File(temporary.root, "memoir_vault/audio/session_42_123456789.m4a"),
            AudioVaultPolicy.clipFile(temporary.root, 42, 123456789))
    }

    @Test fun invalidSessionAndTimestampAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { AudioVaultPolicy.clipFile(temporary.root, 0, 1) }
        assertThrows(IllegalArgumentException::class.java) { AudioVaultPolicy.clipFile(temporary.root, 1, -1) }
    }

    @Test fun lowStorageIsRejectedBeforeCreatingFilesOrOpeningTheRecorder() {
        var opened = false
        val recorder = AudioVaultRecorder(temporary.root, { opened = true; Backend() },
            { AudioVaultPolicy.MIN_FREE_BYTES - 1 })
        assertThrows(IllegalStateException::class.java) { recorder.start(1) }
        assertFalse(opened)
        assertFalse(File(temporary.root, "memoir_vault").exists())
    }

    @Test fun exactly64MiBIsAccepted() {
        val recorder = recorder(Backend())
        recorder.start(1)
        assertEquals(1700, recorder.amplitude())
        recorder.abort()
    }

    @Test fun completedClipHasImmutablePathAndMonotonicDuration() {
        val backend = Backend()
        val recorder = recorder(backend)
        recorder.start(7)
        elapsed = 1_800_000_000L
        val clip = recorder.finish()
        assertEquals(7L, clip.sessionId)
        assertEquals(0L, clip.startMs)
        assertEquals(1800L, clip.endMs)
        assertEquals("session_7_123456789.m4a", File(clip.audioPath).name)
        assertTrue(File(clip.audioPath).length() > 0)
        assertEquals(1, backend.releases)
        recorder.abort()
        assertTrue(File(clip.audioPath).exists())
    }

    @Test fun abortRemovesPartialClipAndReleasesTheRecorder() {
        val backend = Backend()
        val recorder = recorder(backend)
        recorder.start(1)
        recorder.abort()
        assertEquals(1, backend.releases)
        assertFalse(AudioVaultPolicy.clipFile(temporary.root, 1, 123456789).exists())
        assertEquals(0, recorder.amplitude())
    }

    @Test fun failedPrepareRemovesTheAllocatedClip() {
        val backend = Backend().apply { failStart = true }
        val recorder = recorder(backend)
        assertThrows(IllegalStateException::class.java) { recorder.start(1) }
        assertEquals(1, backend.releases)
        assertFalse(AudioVaultPolicy.clipFile(temporary.root, 1, 123456789).exists())
    }

    @Test fun failedStopRemovesPartialClipAndStillReleasesResources() {
        val backend = Backend().apply { failStop = true }
        val recorder = recorder(backend)
        recorder.start(1)
        elapsed = 1_000_000_000L
        assertThrows(IllegalStateException::class.java) { recorder.finish() }
        assertEquals(1, backend.releases)
        assertFalse(AudioVaultPolicy.clipFile(temporary.root, 1, 123456789).exists())
    }

    @Test fun zeroByteClipIsNeverReturned() {
        val backend = Backend().apply { writeBytes = false }
        val recorder = recorder(backend)
        recorder.start(1)
        elapsed = 1_000_000_000L
        assertThrows(IllegalStateException::class.java) { recorder.finish() }
        assertFalse(AudioVaultPolicy.clipFile(temporary.root, 1, 123456789).exists())
    }

    @Test fun timestampCollisionNeverOverwritesAnExistingOriginal() {
        val file = AudioVaultPolicy.clipFile(temporary.root, 1, 123456789)
        file.parentFile!!.mkdirs()
        file.writeText("original")
        assertThrows(IllegalStateException::class.java) { recorder(Backend()).start(1) }
        assertEquals("original", file.readText())
    }

    @Test fun doubleStartIsRejectedWithoutDiscardingTheActiveRecording() {
        val backend = Backend()
        val recorder = recorder(backend)
        recorder.start(1)
        assertThrows(IllegalStateException::class.java) { recorder.start(2) }
        assertEquals(0, backend.releases)
        recorder.abort()
    }

    @Test fun finishInterruptedKeepsAUsablePartialClip() {
        val backend = Backend()
        val recorder = recorder(backend)
        recorder.start(7)
        elapsed = 1_800_000_000L
        val clip = recorder.finishInterrupted()
        assertNotNull(clip)
        assertEquals(1800L, clip!!.endMs)
        assertEquals(1, backend.releases)
        assertTrue(File(clip.audioPath).exists())
        recorder.abort()
        assertTrue(File(clip.audioPath).exists())
    }

    @Test fun finishInterruptedWithNoActiveRecordingReturnsNull() {
        assertNull(recorder(Backend()).finishInterrupted())
    }

    @Test fun finishInterruptedDeletesAnEmptyPartial() {
        val backend = Backend().apply { writeBytes = false }
        val recorder = recorder(backend)
        recorder.start(1)
        elapsed = 1_000_000_000L
        assertNull(recorder.finishInterrupted())
        assertEquals(1, backend.releases)
        assertFalse(AudioVaultPolicy.clipFile(temporary.root, 1, 123456789).exists())
    }

    @Test fun finishInterruptedDeletesWhenStopFails() {
        val backend = Backend().apply { failStop = true }
        val recorder = recorder(backend)
        recorder.start(1)
        elapsed = 1_000_000_000L
        assertNull(recorder.finishInterrupted())
        assertEquals(1, backend.releases)
        assertFalse(AudioVaultPolicy.clipFile(temporary.root, 1, 123456789).exists())
    }

    @Test fun finishWithoutStartIsRejectedAndRepeatedAbortIsSafe() {
        val recorder = recorder(Backend())
        assertThrows(IllegalStateException::class.java) { recorder.finish() }
        recorder.abort()
        recorder.abort()
    }
}
