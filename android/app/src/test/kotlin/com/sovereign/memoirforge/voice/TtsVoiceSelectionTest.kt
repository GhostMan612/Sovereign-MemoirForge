// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class TtsVoiceSelectionTest {
    private fun voice(language: String, network: Boolean = false) =
        OfflineVoiceCandidate(Locale(language), network)

    @Test fun offlineVoiceInTheDeviceLocaleWins() {
        val voices = listOf(voice("en"), voice("fr"), voice("de"))
        assertEquals(voice("fr"), selectOfflineVoice(voices, "fr"))
    }

    @Test fun offlineEnglishIsTheFallbackWhenTheLocaleIsMissing() {
        val voices = listOf(voice("de"), voice("en"))
        assertEquals(voice("en"), selectOfflineVoice(voices, "fr"))
    }

    @Test fun networkVoicesAreNeverSelected() {
        val voices = listOf(voice("fr", network = true), voice("en", network = true))
        assertNull(selectOfflineVoice(voices, "fr"))
        assertNull(selectOfflineVoice(voices, "en"))
    }

    @Test fun networkVoiceInTheLocaleLosesToAnOfflineVoice() {
        val voices = listOf(voice("fr", network = true), voice("fr"), voice("en"))
        assertEquals(voice("fr"), selectOfflineVoice(voices, "fr"))
    }

    @Test fun noVoicesMeansNoSelection() {
        assertNull(selectOfflineVoice(emptyList(), "en"))
        assertNull(selectOfflineVoice(null, "en"))
    }
}
