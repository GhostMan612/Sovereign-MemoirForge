// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import org.junit.Assert.*
import org.junit.Test

class SegmentedSessionSttTest {

    private class RecordingListener : SegmentedSessionListener {
        val partials = mutableListOf<String>()
        val finals = mutableListOf<String>()
        val errors = mutableListOf<Pair<Int, String>>()
        var endedCount = 0
        override fun onPartial(text: String) { partials += text }
        override fun onFinal(text: String) { finals += text }
        override fun onError(code: Int, message: String) { errors += code to message }
        override fun onEnded() { endedCount++ }
    }

    @Test fun modeExtraValuesAreTheDocumentedRecognizerIntentStrings() {
        // Pins the EXTRA_SEGMENTED_SESSION value form: a String naming the
        // mode (Android Developers reference), not a Boolean. The literals
        // are the framework's public constant values. Authoritative source
        // is the Android Developers RecognizerIntent reference (constant
        // values) and the AOSP RecognizerIntent.java source — NOT the
        // constant names: the two length keys use the PLURAL prefix
        // "android.speech.extras." while EXTRA_AUDIO_SOURCE uses the
        // SINGULAR "android.speech.extra.". The earlier literals wrongly
        // used the singular prefix for the length keys (CI:
        // ComparisonFailure at line 32, 9 Dec 2026). The implementation
        // maps via the framework constants directly, so it was already
        // right; only these literals were wrong. Expo passes the same
        // String form (ExpoSpeechService.kt: EXTRA_SEGMENTED_SESSION =
        // EXTRA_AUDIO_SOURCE / EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS).
        assertEquals("android.speech.extra.AUDIO_SOURCE",
            SegmentedSessionMode.AUDIO_SOURCE.extraValue)
        assertEquals(RecognizerIntent.EXTRA_AUDIO_SOURCE,
            SegmentedSessionMode.AUDIO_SOURCE.extraValue)
        assertEquals("android.speech.extras.SPEECH_INPUT_MINIMUM_LENGTH_MILLIS",
            SegmentedSessionMode.MINIMUM_LENGTH.extraValue)
        assertEquals(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
            SegmentedSessionMode.MINIMUM_LENGTH.extraValue)
        assertEquals("android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS",
            SegmentedSessionMode.COMPLETE_SILENCE.extraValue)
        assertEquals(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
            SegmentedSessionMode.COMPLETE_SILENCE.extraValue)
    }

    @Test fun segmentsAccumulateInOrderAndEndOnce() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val token = session.start()
        session.onReady(token)
        assertEquals(SegmentedSessionState.ACTIVE, session.state)
        session.onSegment(token, "Back then,")
        session.onSegment(token, "the garage smelled like oil.")
        session.onSegment(token, " ")
        session.onEndOfSegmentedSession(token)
        assertEquals(listOf("Back then, the garage smelled like oil."), listener.finals)
        assertEquals(1, listener.endedCount)
        assertTrue(session.ended)
        assertEquals(SegmentedSessionState.INACTIVE, session.state)
    }

    @Test fun errorThenSessionEndEmitsExactlyOneEnd() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val token = session.start()
        session.onSegment(token, "kept segment")
        session.onError(token, SpeechRecognizer.ERROR_NETWORK)
        // The overlapping onEndOfSegmentedSession Expo warns about: ignored.
        session.onEndOfSegmentedSession(token)
        session.onSegment(token, "late segment")
        assertEquals(1, listener.errors.size)
        assertEquals(SpeechRecognizer.ERROR_NETWORK, listener.errors.single().first)
        assertTrue("error kept the clip-kept contract: ${listener.errors.single().second}",
            listener.errors.single().second.contains("Audio is kept"))
        assertEquals(1, listener.endedCount)
        assertTrue("error ends with no final", listener.finals.isEmpty())
        assertEquals(SegmentedSessionState.ERROR, session.state)
    }

    @Test fun sessionEndThenErrorEmitsExactlyOneEnd() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val token = session.start()
        session.onSegment(token, "done")
        session.onEndOfSegmentedSession(token)
        session.onError(token, SpeechRecognizer.ERROR_NETWORK)
        assertEquals(listOf("done"), listener.finals)
        assertEquals(1, listener.endedCount)
        assertTrue("late error is swallowed, not surfaced", listener.errors.isEmpty())
    }

    @Test fun staleGenerationCallbacksAreIgnored() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val oldToken = session.start()
        val newToken = session.start()
        assertNotEquals(oldToken, newToken)
        session.onSegment(oldToken, "stale segment")
        session.onSegment(newToken, "live segment")
        session.onEndOfSegmentedSession(newToken)
        assertEquals(listOf("live segment"), listener.finals)
        assertEquals(1, listener.endedCount)
    }

    @Test fun stopThenSegmentCommitsAndEnds() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val token = session.start()
        session.onReady(token)
        session.requestStop()
        assertEquals(SegmentedSessionState.STOPPING, session.state)
        session.onSegment(token, "last words")
        assertEquals(listOf("last words"), listener.finals)
        assertEquals(1, listener.endedCount)
    }

    @Test fun abortEndsWithNoFinalAndNoError() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val token = session.start()
        session.onSegment(token, "discarded")
        session.abort()
        session.onSegment(token, "too late")
        assertTrue(listener.finals.isEmpty())
        assertTrue(listener.errors.isEmpty())
        assertEquals(1, listener.endedCount)
        assertTrue(session.ended)
    }

    @Test fun resultsFallbackCompletesWithFullTextOrSegments() {
        val withText = RecordingListener()
        val first = SegmentedSessionCoordinator(withText)
        val firstToken = first.start()
        first.onResults(firstToken, "whole clip at once")
        assertEquals(listOf("whole clip at once"), withText.finals)
        assertEquals(1, withText.endedCount)

        val withSegments = RecordingListener()
        val second = SegmentedSessionCoordinator(withSegments)
        val secondToken = second.start()
        second.onSegment(secondToken, "segment one")
        second.onResults(secondToken, "")
        assertEquals(listOf("segment one"), withSegments.finals)
        assertEquals(1, withSegments.endedCount)
    }

    @Test fun blankPartialsNeverReachTheListener() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val token = session.start()
        session.onPartial(token, "")
        session.onPartial(token, "   ")
        session.onPartial(token, "heard")
        assertEquals(listOf("heard"), listener.partials)
        assertEquals(0, listener.endedCount)
    }

    @Test fun restartDropsPriorSessionSegments() {
        val listener = RecordingListener()
        val session = SegmentedSessionCoordinator(listener)
        val firstToken = session.start()
        session.onSegment(firstToken, "first session")
        val secondToken = session.start()
        session.onSegment(secondToken, "second session")
        session.onEndOfSegmentedSession(secondToken)
        assertEquals(listOf("second session"), listener.finals)
    }
}
