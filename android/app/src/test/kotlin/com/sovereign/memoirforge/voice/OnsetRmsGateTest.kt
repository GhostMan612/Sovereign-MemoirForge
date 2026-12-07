// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class OnsetRmsGateTest {
    private fun constantFrame(value: Short, size: Int = 512) = ShortArray(size) { value }

    private fun toneFrame(amplitude: Int, size: Int = 512): ShortArray {
        // 440 Hz sine at 16 kHz. A sine's RMS is amplitude / sqrt(2), so
        // amplitude 3000 has RMS ~2121 — below the 2200 gate — and cannot be
        // the firing fixture; amplitude 3200 has RMS ~2263 and fires.
        val frame = ShortArray(size) { i ->
            (amplitude * sin(2 * PI * 440 * i / 16_000)).toInt().toShort()
        }
        assertTrue(OnsetRmsGate.rms(frame, size) > 2200)
        return frame
    }

    @Test fun silenceNeverFires() {
        val gate = OnsetRmsGate()
        val silence = constantFrame(0)
        repeat(20) { assertFalse(gate.sample(OnsetRmsGate.rms(silence, silence.size))) }
    }

    @Test fun toneFiresOnTheFourthVoicedFrameNotTheThird() {
        val gate = OnsetRmsGate()
        val tone = toneFrame(3200)
        val rms = OnsetRmsGate.rms(tone, tone.size)
        assertFalse(gate.sample(rms))
        assertFalse(gate.sample(rms))
        assertFalse(gate.sample(rms))
        assertTrue(gate.sample(rms))
    }

    @Test fun singleLoudClickResetsAndNeverFires() {
        val gate = OnsetRmsGate()
        val click = constantFrame(3000)
        val silence = constantFrame(0)
        assertFalse(gate.sample(OnsetRmsGate.rms(click, click.size)))
        repeat(10) { assertFalse(gate.sample(OnsetRmsGate.rms(silence, silence.size))) }
        // The count really restarted: three more voiced frames still do not fire.
        val tone = toneFrame(3200)
        val rms = OnsetRmsGate.rms(tone, tone.size)
        assertFalse(gate.sample(rms))
        assertFalse(gate.sample(rms))
        assertFalse(gate.sample(rms))
        assertTrue(gate.sample(rms))
    }

    @Test fun rmsExactlyAtTheThresholdDoesNotFire() {
        val gate = OnsetRmsGate()
        val boundary = constantFrame(2200)
        assertEquals(2200.0, OnsetRmsGate.rms(boundary, boundary.size), 0.0)
        repeat(10) { assertFalse(gate.sample(OnsetRmsGate.rms(boundary, boundary.size))) }
        val above = constantFrame(2201)
        assertFalse(gate.sample(OnsetRmsGate.rms(above, above.size)))
        assertFalse(gate.sample(OnsetRmsGate.rms(above, above.size)))
        assertFalse(gate.sample(OnsetRmsGate.rms(above, above.size)))
        assertTrue(gate.sample(OnsetRmsGate.rms(above, above.size)))
    }

    @Test fun sustainedSubThresholdSpeechNeverFires() {
        val gate = OnsetRmsGate()
        val quiet = constantFrame(1500)
        assertEquals(1500.0, OnsetRmsGate.rms(quiet, quiet.size), 0.0)
        repeat(50) { assertFalse(gate.sample(OnsetRmsGate.rms(quiet, quiet.size))) }
    }

    @Test fun calibrationFloorsAt1200AndTriplesTheNoiseFloor() {
        assertEquals(1200.0, OnsetThreshold.calibrate(0.0), 0.0)
        assertEquals(1200.0, OnsetThreshold.calibrate(100.0), 0.0)
        assertEquals(1200.0, OnsetThreshold.calibrate(400.0), 0.0)
        assertEquals(1500.0, OnsetThreshold.calibrate(500.0), 0.0)
        assertEquals(3000.0, OnsetThreshold.calibrate(1000.0), 0.0)
    }
}
