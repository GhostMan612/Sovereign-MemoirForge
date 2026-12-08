// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import org.junit.Assert.*
import org.junit.Test

/**
 * WhisperVadChunker tests. Fixtures are synthetic PCM16: constant-value
 * frames (RMS == the constant, so 10000 is voiced against the 2200 gate
 * and 0 is silence) counted in 512-sample / 32 ms frames at 16 kHz.
 */
class WhisperVadChunkerTest {

    private fun frames(value: Short, count: Int): ShortArray {
        val out = ShortArray(count * 512)
        out.fill(value)
        return out
    }

    private fun concat(vararg parts: ShortArray): ShortArray {
        val out = ShortArray(parts.sumOf { it.size })
        var at = 0
        for (part in parts) {
            part.copyInto(out, at)
            at += part.size
        }
        return out
    }

    @Test fun emptyInputHasNoSegments() {
        assertTrue(WhisperVadChunker().chunk(ShortArray(0)).isEmpty())
    }

    @Test fun pureSilenceHasNoSegments() {
        assertTrue(WhisperVadChunker().chunk(frames(0, 100)).isEmpty())
    }

    @Test fun shortBlipBelowMinSpeechIsDiscarded() {
        // 7 voiced frames = 224 ms < 250 ms min-speech: a click, not speech.
        assertTrue(WhisperVadChunker().chunk(frames(10000, 7)).isEmpty())
    }

    @Test fun oneSecondToneIsOneSegment() {
        val segments = WhisperVadChunker().chunk(frames(10000, 32))
        assertEquals(1, segments.size)
        assertEquals(0L, segments[0].startMs)
        assertEquals(1024L, segments[0].endMs)
        assertEquals(32 * 512, segments[0].samples.size)
        assertEquals(10000 / 32767f, segments[0].samples[0], 0.0001f)
    }

    @Test fun twoTonesSeparatedByLongSilenceAreTwoSegments() {
        val input = concat(frames(10000, 16), frames(0, 32), frames(10000, 16))
        val segments = WhisperVadChunker().chunk(input)
        assertEquals(2, segments.size)
        assertEquals(0L, segments[0].startMs)
        assertEquals(512L, segments[0].endMs)
        assertEquals(1536L, segments[1].startMs)
        assertEquals(2048L, segments[1].endMs)
    }

    @Test fun leadingAndTrailingSilenceIsTrimmed() {
        val input = concat(frames(0, 8), frames(10000, 16), frames(0, 8))
        val segments = WhisperVadChunker().chunk(input)
        assertEquals(1, segments.size)
        assertEquals(256L, segments[0].startMs)
        assertEquals(768L, segments[0].endMs)
    }

    @Test fun shortPauseInsideSpeechDoesNotSplit() {
        // 8 silent frames = 256 ms < 400 ms min-silence: one segment, pause kept.
        val input = concat(frames(10000, 16), frames(0, 8), frames(10000, 16))
        val segments = WhisperVadChunker().chunk(input)
        assertEquals(1, segments.size)
        assertEquals(0L, segments[0].startMs)
        assertEquals(1280L, segments[0].endMs)
    }

    @Test fun longToneSplitsAtMaxSegment() {
        val chunker = WhisperVadChunker(maxSegmentMs = 1024)
        val segments = chunker.chunk(frames(10000, 64))
        assertEquals(2, segments.size)
        assertEquals(0L, segments[0].startMs)
        assertEquals(1024L, segments[0].endMs)
        assertEquals(1024L, segments[1].startMs)
        assertEquals(2048L, segments[1].endMs)
    }

    @Test fun pcm16ConversionMatchesWhisperContract() {
        val floats = pcm16ToFloat(shortArrayOf(32767, 0, -32768, 16384))
        assertEquals(1.0f, floats[0], 0.0001f)
        assertEquals(0.0f, floats[1], 0.0f)
        assertEquals(-1.00003f, floats[2], 0.0001f)
        assertEquals(0.5f, floats[3], 0.0001f)
    }

    @Test fun normalizeBoostOnlyLiftsQuietSegmentTowardPointNineFive() {
        // Peak 0.2 needs 4.75x to reach 0.95 — under the 8x cap. (0.1 would
        // need 9.5x, so the cap would hold it at 0.8; that is the cap test's
        // job, not this one's. CI caught the original 0.1 choice, 8 Dec 2026.)
        val quiet = FloatArray(4) { 0.2f }
        normalizeBoostOnly(quiet)
        assertEquals(0.95f, quiet.max(), 0.0001f)
    }

    @Test fun normalizeBoostOnlyLeavesLoudAndSilentSegmentsAlone() {
        val loud = FloatArray(4) { 0.95f }
        normalizeBoostOnly(loud)
        assertEquals(0.95f, loud.max(), 0.0f)
        val silent = FloatArray(4) { 0.0005f }
        normalizeBoostOnly(silent)
        assertEquals(0.0005f, silent.max(), 0.0f)
    }

    @Test fun normalizeBoostOnlyCapsGainAtEight() {
        // Peak 0.05 would need 19x to reach 0.95; the cap holds it at 8x = 0.4.
        val faint = FloatArray(4) { 0.05f }
        normalizeBoostOnly(faint)
        assertEquals(0.4f, faint.max(), 0.0001f)
    }
}
