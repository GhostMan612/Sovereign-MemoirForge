// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class RecognitionLanguageTest {
    @Test fun localeFormattingExtensionsDoNotBecomeAnUnsupportedSpeechModelId() {
        assertEquals("en-US", recognitionLanguage(Locale.forLanguageTag("en-US-u-fw-sun-ms-ussystem-mu-fahrenhe")))
    }
    @Test fun languageAndRegionArePreserved() {
        assertEquals("en-AU", recognitionLanguage(Locale.forLanguageTag("en-AU")))
    }
}
