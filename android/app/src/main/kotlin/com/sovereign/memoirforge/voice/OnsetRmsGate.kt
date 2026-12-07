// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import kotlin.math.max
import kotlin.math.sqrt

/**
 * M-07: the pure barge-in gate extracted from AndroidVoiceOnsetMonitor's
 * AudioRecord loop. No framework, no threads — the monitor feeds one RMS
 * value per 512-sample frame and the gate fires once the threshold has held
 * for [frames] consecutive voiced frames. A single loud click resets the
 * count; the strict `>` at the boundary is deliberate (RMS exactly at the
 * threshold is ambient, not voice).
 */
class OnsetRmsGate(
    private val threshold: Double = DEFAULT_THRESHOLD,
    private val frames: Int = DEFAULT_FRAMES
) {
    private var voiced = 0

    /** Returns true the moment the gate fires (the [frames]th voiced frame). */
    fun sample(rms: Double): Boolean {
        voiced = if (rms > threshold) voiced + 1 else 0
        return voiced >= frames
    }

    fun reset() {
        voiced = 0
    }

    companion object {
        const val DEFAULT_THRESHOLD = 2200.0
        const val DEFAULT_FRAMES = 4

        /** Root-mean-square of the first [count] samples, as the monitor computes it. */
        fun rms(samples: ShortArray, count: Int): Double {
            require(count in 0..samples.size) { "Frame size out of range" }
            if (count == 0) return 0.0
            var sum = 0.0
            for (i in 0 until count) {
                val value = samples[i].toDouble()
                sum += value * value
            }
            return sqrt(sum / count)
        }
    }
}

/**
 * m-02: ambient-noise calibration for the onset threshold. The monitor
 * measures the noise floor for ~0.5 s at start; the gate then sits at three
 * times that floor, never below 1200 — quiet rooms keep the 2200-era
 * behaviour, noisy rooms stop firing on the room itself.
 */
object OnsetThreshold {
    fun calibrate(noiseFloorRms: Double): Double = max(1200.0, noiseFloorRms * 3)
}
