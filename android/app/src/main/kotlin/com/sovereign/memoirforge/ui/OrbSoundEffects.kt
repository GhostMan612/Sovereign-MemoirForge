// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import android.media.SoundPool
import android.util.Log
import com.sovereign.memoirforge.voice.OrbAudioCue

/**
 * Pure, framework-free half of the orb SFX contract (m-11). SoundPool.load()
 * is asynchronous: play() returns 0 while a sample is still loading (or when
 * the sample is undecodable), and returns no exception — so the load/play
 * contract is tracked here, where the JVM suite can pin it without Compose.
 */
class SoundCueState {
    private val loaded = mutableSetOf<Int>()

    /** Records a load completion. Only a successful (status == 0) load of a real sample id counts. */
    fun markLoaded(sampleId: Int, status: Int) {
        if (status == 0 && sampleId != 0) loaded += sampleId
    }

    /** True only once the sample has loaded successfully. A cue for an unloaded sample must be deferred, not played. */
    fun isLoaded(sampleId: Int): Boolean = sampleId != 0 && sampleId in loaded
}

/**
 * Owns the orb [SoundPool] and its cue routing (m-11). Tracks load completion
 * via setOnLoadCompleteListener into a [SoundCueState] and only plays samples
 * in the loaded set; checks the play() return value and logs a warning on 0
 * instead of silently dropping the first cue after composition.
 */
class OrbSoundEffects(
    private val pool: SoundPool,
    private val sounds: Map<OrbAudioCue, Int>,
    private val state: SoundCueState = SoundCueState()
) {
    init {
        pool.setOnLoadCompleteListener { _, sampleId, status -> state.markLoaded(sampleId, status) }
    }

    /**
     * Plays the cue, or returns false (with a warning log) when the sample is
     * not loaded yet or play() returns 0. Never throws for a not-yet-loaded
     * sample — the first cue after composition is deferred, not crashed on.
     */
    fun play(cue: OrbAudioCue): Boolean {
        val sampleId = sounds[cue] ?: return false
        if (!state.isLoaded(sampleId)) {
            Log.w(TAG, "Orb cue $cue not loaded yet; dropping it instead of playing silence")
            return false
        }
        val streamId = pool.play(sampleId, 0.45f, 0.45f, 1, 0, 1f)
        if (streamId == 0) {
            Log.w(TAG, "SoundPool.play() returned 0 for cue $cue (sample $sampleId)")
            return false
        }
        return true
    }

    fun release() = pool.release()

    companion object {
        private const val TAG = "MemoirForgeSfx"
    }
}
