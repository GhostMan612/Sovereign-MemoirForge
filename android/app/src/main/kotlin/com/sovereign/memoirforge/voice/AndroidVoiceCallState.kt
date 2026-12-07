// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.content.Context
import android.media.AudioManager

/**
 * M-01, permission-free call detection for the record path.
 *
 * `AudioManager.mode` needs no permission, unlike
 * `TelephonyCallback.CallStateListener`, which requires READ_PHONE_STATE —
 * a dangerous permission this app does not hold, and adding it is Glenn's
 * call (if he approves it, the callback can replace or augment this poll
 * with exact RINGING/OFFHOOK events). The mode flips to MODE_IN_CALL when
 * a cellular call is answered and to MODE_IN_COMMUNICATION for a VoIP call,
 * which is exactly when the microphone is pre-empted; mere ringing leaves
 * the mode alone, so a declined call never interrupts the turn. Polled by
 * the capture loop every 100 ms, so a call is noticed within ~100 ms.
 */
class AndroidVoiceCallState(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    operator fun invoke(): Boolean =
        audio?.mode == AudioManager.MODE_IN_CALL ||
            audio?.mode == AudioManager.MODE_IN_COMMUNICATION
}
