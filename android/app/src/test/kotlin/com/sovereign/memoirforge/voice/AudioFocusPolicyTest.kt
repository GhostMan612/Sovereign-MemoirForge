// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.media.AudioManager
import org.junit.Assert.*
import org.junit.Test

class AudioFocusPolicyTest {
    @Test fun duckLowersVolumeInsteadOfStoppingSpeech() {
        assertEquals(AudioFocusAction.DUCK,
            audioFocusAction(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK))
    }

    @Test fun lossAndTransientLossStopSpeech() {
        assertEquals(AudioFocusAction.STOP, audioFocusAction(AudioManager.AUDIOFOCUS_LOSS))
        assertEquals(AudioFocusAction.STOP,
            audioFocusAction(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT))
    }

    @Test fun gainRestoresVolumeAfterADuck() {
        assertEquals(AudioFocusAction.RESUME, audioFocusAction(AudioManager.AUDIOFOCUS_GAIN))
    }

    @Test fun transientGainRequestsAreIgnored() {
        assertEquals(AudioFocusAction.IGNORE,
            audioFocusAction(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT))
        assertEquals(AudioFocusAction.IGNORE,
            audioFocusAction(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK))
        assertEquals(AudioFocusAction.IGNORE, audioFocusAction(999))
    }
}
