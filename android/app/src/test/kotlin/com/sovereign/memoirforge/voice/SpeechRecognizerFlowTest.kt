// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.speech.SpeechRecognizer
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SpeechRecognizerFlowTest {

    @Test fun onlyNoMatchAndSpeechTimeoutAreSoft() {
        assertEquals(SttFlowErrorKind.SOFT, classifySttFlowError(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(SttFlowErrorKind.SOFT, classifySttFlowError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }

    @Test fun everyOtherDocumentedCodeIsHard() {
        val hard = listOf(
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
        )
        assertEquals(12, hard.distinct().size)
        for (code in hard) {
            assertEquals("code $code should be hard", SttFlowErrorKind.HARD, classifySttFlowError(code))
        }
        assertEquals(SttFlowErrorKind.HARD, classifySttFlowError(999))
    }

    @Test fun flowErrorsKeepTheClipKeptContract() {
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
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
        )
        for (code in codes) {
            val error = sttFlowError(code)
            assertEquals(code, error.code)
            assertEquals(classifySttFlowError(code), error.kind)
            assertTrue("code $code lost the clip-kept contract: ${error.message}",
                error.message.contains("Audio is kept"))
        }
    }

    @Test fun driverEmitsLifecycleEventsInOrderAndNoneAreTerminal() {
        val seen = mutableListOf<SttFlowEvent>()
        val driver = SttFlowDriver { event -> seen += event; true }
        assertFalse(driver.onReady())
        assertFalse(driver.onBeginningOfSpeech())
        assertFalse(driver.onRmsChanged(-12.5f))
        assertFalse(driver.onEndOfSpeech())
        assertEquals(
            listOf(
                SttFlowEvent.Ready,
                SttFlowEvent.Listening,
                SttFlowEvent.RmsChanged(-12.5f),
                SttFlowEvent.Processing,
            ),
            seen,
        )
    }

    @Test fun driverForwardsPartialsAndSegmentsAndDropsBlanks() {
        val seen = mutableListOf<SttFlowEvent>()
        val driver = SttFlowDriver { event -> seen += event; true }
        assertFalse(driver.onPartial(""))
        assertFalse(driver.onPartial("   "))
        assertFalse(driver.onPartial("heard so"))
        assertFalse(driver.onSegment(""))
        assertFalse(driver.onSegment("far, the garage"))
        assertEquals(
            listOf(
                SttFlowEvent.PartialResult("heard so"),
                SttFlowEvent.SegmentResult("far, the garage"),
            ),
            seen,
        )
    }

    @Test fun driverResultCarriesConfidenceAndAlternativesAndIsTerminal() {
        val seen = mutableListOf<SttFlowEvent>()
        val driver = SttFlowDriver { event -> seen += event; true }
        assertTrue(driver.onResult("final words", 0.9f, listOf("final word", "vinyl words")))
        assertEquals(
            listOf(SttFlowEvent.Result("final words", 0.9f, listOf("final word", "vinyl words"))),
            seen,
        )
    }

    @Test fun driverBlankResultBecomesNoMatchError() {
        val seen = mutableListOf<SttFlowEvent>()
        val driver = SttFlowDriver { event -> seen += event; true }
        assertTrue(driver.onResult("", 0f, emptyList()))
        val error = (seen.single() as SttFlowEvent.Error).error
        assertEquals(SpeechRecognizer.ERROR_NO_MATCH, error.code)
        assertEquals(SttFlowErrorKind.SOFT, error.kind)
        assertTrue(error.message.contains("Audio is kept"))
    }

    @Test fun driverSoftErrorDoesNotDemandDestroyHardErrorDoes() {
        val seen = mutableListOf<SttFlowEvent>()
        val driver = SttFlowDriver { event -> seen += event; true }
        assertTrue(driver.onError(SpeechRecognizer.ERROR_NO_MATCH))
        assertFalse(driver.mustDestroyAfterError(SpeechRecognizer.ERROR_NO_MATCH))
        assertFalse(driver.mustDestroyAfterError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(driver.mustDestroyAfterError(SpeechRecognizer.ERROR_NETWORK))
        assertTrue(driver.mustDestroyAfterError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertTrue(driver.mustDestroyAfterError(999))
        val error = (seen.single() as SttFlowEvent.Error).error
        assertEquals(SpeechRecognizer.ERROR_NO_MATCH, error.code)
    }

    @Test fun driverSessionEndIsTerminal() {
        val seen = mutableListOf<SttFlowEvent>()
        val driver = SttFlowDriver { event -> seen += event; true }
        assertTrue(driver.onEndOfSegmentedSession())
        assertEquals(listOf(SttFlowEvent.SessionEnded), seen)
    }

    @Test fun driverFeedsACallbackFlow() = runTest {
        val flow = callbackFlow {
            val driver = SttFlowDriver { event -> trySend(event).isSuccess }
            driver.onReady()
            driver.onPartial("heard")
            driver.onSegment("so far")
            driver.onResult("heard so far", 0.8f, emptyList())
            close() // onResult is terminal; without this the collect never ends
            awaitClose { }
        }
        val collected = mutableListOf<SttFlowEvent>()
        val job = launch { flow.collect { collected += it } }
        job.join()
        assertEquals(
            listOf(
                SttFlowEvent.Ready,
                SttFlowEvent.PartialResult("heard"),
                SttFlowEvent.SegmentResult("so far"),
                SttFlowEvent.Result("heard so far", 0.8f, emptyList()),
            ),
            collected,
        )
    }
}
