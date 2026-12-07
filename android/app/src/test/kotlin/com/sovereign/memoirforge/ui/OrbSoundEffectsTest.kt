// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import org.junit.Assert.*
import org.junit.Test

/**
 * m-11: the load/play contract of the orb SFX, pinned without Compose.
 * SoundPool.load() is async and play() returns 0 (not an exception) while a
 * sample is still loading — the gate below is what stops the first cue after
 * composition from being silently dropped.
 */
class OrbSoundEffectsTest {
    @Test fun cueIsNotPlayableBeforeItsSampleLoads() {
        val state = SoundCueState()
        assertFalse(state.isLoaded(1))
    }

    @Test fun successfulLoadCompletionMakesTheCuePlayable() {
        val state = SoundCueState()
        state.markLoaded(1, 0)
        assertTrue(state.isLoaded(1))
        // Other samples are unaffected: loading one cue never unlocks another.
        assertFalse(state.isLoaded(2))
    }

    @Test fun failedLoadNeverMakesTheCuePlayable() {
        val state = SoundCueState()
        state.markLoaded(1, -1)
        assertFalse(state.isLoaded(1))
    }

    @Test fun sampleIdZeroIsNeverPlayable() {
        val state = SoundCueState()
        // load() returns 0 for an undecodable sample; 0 must never count as loaded.
        state.markLoaded(0, 0)
        assertFalse(state.isLoaded(0))
    }
}
