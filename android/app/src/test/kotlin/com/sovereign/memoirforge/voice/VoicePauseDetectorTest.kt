// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import org.junit.Assert.*
import org.junit.Test

class VoicePauseDetectorTest {
    @Test fun initialSilenceDoesNotImmediatelyEndATurn() {
        assertEquals(CaptureDecision.CONTINUE, VoicePauseDetector(0).sample(0, 500))
    }
    @Test fun sustainedSpeechThenPauseFinalizesTheClip() {
        val detector = VoicePauseDetector(0)
        detector.sample(2000, 100)
        detector.sample(2000, 200)
        assertEquals(CaptureDecision.CONTINUE, detector.sample(0, 1400))
        assertEquals(CaptureDecision.FINISH, detector.sample(0, 1500))
    }
    @Test fun isolatedClickIsNotEnoughToMarkSpeech() {
        val detector = VoicePauseDetector(0)
        detector.sample(2500, 100)
        assertEquals(CaptureDecision.NO_SPEECH, detector.sample(0, 10_000))
    }
    @Test fun noSpeechTimeoutTerminatesRatherThanRetryLooping() {
        assertEquals(CaptureDecision.NO_SPEECH, VoicePauseDetector(0).sample(0, 10_000))
    }
    @Test fun longSpeechIsBoundedAtOneMinute() {
        val detector = VoicePauseDetector(0)
        detector.sample(2000, 100)
        detector.sample(2000, 200)
        assertEquals(CaptureDecision.FINISH, detector.sample(2000, 60_000))
    }
    @Test fun newSpeechResetsThePauseDeadline() {
        val detector = VoicePauseDetector(0)
        detector.sample(2000, 100)
        detector.sample(2000, 200)
        detector.sample(2000, 1400)
        assertEquals(CaptureDecision.CONTINUE, detector.sample(0, 2000))
        assertEquals(CaptureDecision.FINISH, detector.sample(0, 2700))
    }
}
