// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.media.AudioManager

/** What a focus change means for speech/audio playback (m-15). */
enum class AudioFocusAction {
    /** Lower the volume transiently; the speech continues. */
    DUCK,
    /** Stop / fail the current speech, as before. */
    STOP,
    /** Restore the volume after a duck. */
    RESUME,
    /** Not a change this app acts on (e.g. a transient gain request). */
    IGNORE
}

/**
 * m-15: the focus-change decision, extracted from AndroidSpeechFocus so it
 * is pinned by JVM tests. The old code mapped CAN_DUCK to the same onLoss()
 * as permanent loss, so a notification sound during a readback failed the
 * whole readback; ducking is now a transient volume drop, and only LOSS /
 * LOSS_TRANSIENT stop the speech.
 */
fun audioFocusAction(change: Int): AudioFocusAction = when (change) {
    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> AudioFocusAction.DUCK
    AudioManager.AUDIOFOCUS_LOSS,
    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> AudioFocusAction.STOP
    AudioManager.AUDIOFOCUS_GAIN -> AudioFocusAction.RESUME
    else -> AudioFocusAction.IGNORE
}
