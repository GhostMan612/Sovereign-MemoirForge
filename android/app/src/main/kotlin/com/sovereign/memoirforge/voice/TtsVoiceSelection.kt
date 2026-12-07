// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.util.Locale

/** A TTS voice reduced to the two facts the selection order depends on. */
data class OfflineVoiceCandidate(val locale: Locale, val requiresNetwork: Boolean)

/**
 * M-08: the TTS voice-selection preference order, extracted from
 * AndroidVoiceTtsEngine so it is pinned by JVM tests without a TextToSpeech
 * instance: offline voice in the device locale first, then offline English,
 * then nothing (the caller errors). Network voices are never selected.
 */
fun selectOfflineVoice(
    voices: Collection<OfflineVoiceCandidate>?,
    defaultLanguage: String
): OfflineVoiceCandidate? {
    val offline = voices?.filter { !it.requiresNetwork }.orEmpty()
    return offline.firstOrNull { it.locale.language == defaultLanguage }
        ?: offline.firstOrNull { it.locale.language == "en" }
}
