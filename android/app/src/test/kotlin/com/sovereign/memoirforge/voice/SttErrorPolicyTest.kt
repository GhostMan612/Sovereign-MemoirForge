// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.speech.SpeechRecognizer
import org.junit.Assert.*
import org.junit.Test

class SttErrorPolicyTest {
    @Test fun everyDocumentedCodeMapsToAUserFacingMessageThatKeepsTheAudio() {
        val codes = listOf(
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT
        )
        assertEquals(14, codes.distinct().size)
        for (code in codes) {
            val message = sttErrorMessage(code)
            assertTrue("code $code lost the clip-kept contract: $message",
                message.contains("Audio is kept"))
            assertFalse("code $code leaked a raw code into the message: $message",
                message.contains("code $code"))
        }
    }

    @Test fun unknownCodeKeepsTheCodeForDiagnosisAndTheClipForTheUser() {
        val message = sttErrorMessage(999)
        assertTrue(message.contains("(code 999)"))
        assertTrue(message.contains("Audio is kept"))
    }

    @Test fun busyErrorRetriesOnceAndThenSurfaces() {
        val retry = SttBusyRetry()
        assertTrue(retry.shouldRetry(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertFalse(retry.shouldRetry(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertFalse(retry.shouldRetry(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
    }

    @Test fun nonBusyErrorsNeverRetry() {
        val retry = SttBusyRetry()
        assertFalse(retry.shouldRetry(SpeechRecognizer.ERROR_NO_MATCH))
        assertFalse(retry.shouldRetry(SpeechRecognizer.ERROR_NETWORK))
        // A non-busy error does not consume the one retry.
        assertTrue(retry.shouldRetry(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
    }
}
