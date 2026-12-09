// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceOrbControllerTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun clipFile(name: String): File =
        File(temporary.root, name).also { it.parentFile!!.mkdirs(); it.writeText("test-container") }
    private class Harness(scope: CoroutineScope, clock: () -> Long) {
        val events = mutableListOf<String>()
        var permission = true
        var recording = false
        var recognizing = false
        var speaking = false
        var evaluating = false
        var focus = false
        var callActive = false
        var recorderStarts = 0
        var graceStarts = 0
        var recorderAborts = 0
        var finishInterruptedCalls = 0
        var clipFileExists = false
        var clipDurationMs = 1000L
        var sttStops = 0
        var ttsStops = 0
        var playbackStops = 0
        var monitorStops = 0
        var startsFail = false
        var graceStartsFail = false
        var answer: String? = "Which winter was that?"
        var readbackText = "Readback RAW"
        var discardKeepsFile = false
        var gate: CompletableDeferred<Unit>? = null
        var transcript: ((String) -> Unit)? = null
        var partial: ((String) -> Unit)? = null
        var speechError: ((String) -> Unit)? = null
        var finished: (() -> Unit)? = null
        var voiceOnset: (() -> Unit)? = null
        val saved = mutableListOf<Pair<String, AudioClip?>>()
        val recorder = object : VoiceRecorder {
            override fun start(sessionId: Long) {
                check(!recording && !recognizing && !evaluating)
                // m-03 grace: a start while speaking is the early grace
                // recording, not an overlap — the recorder itself is idle
                // (nothing else is recording); the real AudioVaultRecorder
                // only forbids a start while a recording is already active.
                if (speaking && graceStartsFail) error("low storage")
                if (startsFail) error("low storage")
                if (speaking) graceStarts++
                recording = true
                recorderStarts++
                clipFileExists = true
                events += "recorder.start"
            }
            override fun finish(): AudioClip {
                check(recording)
                recording = false
                events += "recorder.finish"
                return AudioClip(1, "/private/memoir_vault/audio/session_1_123.m4a", 0, clipDurationMs)
            }
            override fun abort() {
                recording = false
                recorderAborts++
                clipFileExists = false
                events += "recorder.abort"
            }
            override fun finishInterrupted(): AudioClip? {
                finishInterruptedCalls++
                if (!recording) return null
                recording = false
                events += "recorder.finishInterrupted"
                return AudioClip(1, "/private/memoir_vault/audio/session_1_123.m4a", 0, clipDurationMs)
            }
            override fun amplitude() = 0
        }
        val stt = object : VoiceSttEngine {
            override suspend fun startListening(
                onPartial: (String) -> Unit, onFinal: (String) -> Unit, clip: AudioClip?, onError: (String) -> Unit
            ) {
                check(!recording && !recognizing && !speaking && !evaluating)
                checkNotNull(clip)
                recognizing = true
                transcript = onFinal
                partial = onPartial
                speechError = onError
                events += "stt.start"
            }
            override suspend fun stopListening() { cancelImmediately() }
            override fun cancelImmediately() { recognizing = false; sttStops++; events += "stt.stop" }
        }
        val tts = object : VoiceTtsEngine {
            override suspend fun speak(text: String, onFinished: () -> Unit) {
                check(!recording && !recognizing && !evaluating && !speaking)
                speaking = true
                focus = true
                finished = onFinished
                events += "tts.start"
            }
            override fun interruptImmediately() {
                speaking = false
                focus = false
                ttsStops++
                events += "tts.stop"
            }
        }
        val store = object : VoiceTurnStore {
            override suspend fun ensureSession() = 1L
            override suspend fun evaluate(text: String, clip: AudioClip?): String? {
                check(!recording && !recognizing && !speaking && !evaluating)
                evaluating = true
                events += "evaluate"
                try {
                    gate?.await()
                    saved += text to clip
                    return answer
                } finally {
                    evaluating = false
                }
            }
            override suspend fun readback(mode: EchoMode) = readbackText
            override suspend fun distill() { events += "distill" }
            override suspend fun discard(clip: AudioClip): Boolean {
                if (discardKeepsFile) return false
                return File(clip.audioPath).delete()
            }
        }
        val monitor = object : VoiceOnsetMonitor {
            override fun start(onVoice: () -> Unit): Boolean { voiceOnset = onVoice; return true }
            override fun stop() { monitorStops++; voiceOnset = null }
        }
        val controller = VoiceOrbController(scope, recorder, stt, tts, store, { permission },
            { playbackStops++ }, monitor, { callActive }, clock).also { it.onForeground() }

        fun finalText(text: String = "The porch was cold.") { transcript!!.invoke(text) }
        fun ttsDone() { speaking = false; focus = false; finished!!.invoke() }
    }

    @Test fun typedTextSubmitEmitsNoAudioCues() = runTest {
        val h = harness()
        val cues = mutableListOf<OrbAudioCue>()
        backgroundScope.launch { h.controller.audioCues.collect { cues.add(it) } }
        h.controller.submitText("The porch was cold.")
        runCurrent()
        h.ttsDone()
        runCurrent()
        assertTrue(cues.isEmpty())
    }

    @Test fun voiceCaptureEmitsMicAndSpokenCues() = runTest {
        val h = harness()
        val cues = mutableListOf<OrbAudioCue>()
        backgroundScope.launch { h.controller.audioCues.collect { cues.add(it) } }
        transcribing(h)
        assertEquals(listOf(OrbAudioCue.MIC_LISTEN_START), cues)
        h.finalText()
        runCurrent()
        assertEquals(
            listOf(OrbAudioCue.MIC_LISTEN_START, OrbAudioCue.SPOKEN_PROBE_START), cues)
        h.ttsDone()
    }

    @Test fun clipRetryEmitsNoAudioCuesAndDistillEmitsSceneSaved() = runTest {
        val h = harness()
        val cues = mutableListOf<OrbAudioCue>()
        backgroundScope.launch { h.controller.audioCues.collect { cues.add(it) } }
        h.controller.restorePendingClip(AudioClip(1, "/private/memoir_vault/audio/session_1_123.m4a", 0, 1000))
        h.controller.retryTranscription()
        runCurrent()
        h.finalText()
        runCurrent()
        h.ttsDone()
        runCurrent()
        assertTrue(cues.isEmpty())
        h.controller.distill()
        runCurrent()
        assertEquals(listOf(OrbAudioCue.SCENE_SAVED), cues)
    }

    // BR-10: ALL pending clips go into the queue; saving one promotes the next.
    @Test fun restorePendingClipsQueuesAllAndSavingPromotesTheNext() = runTest {
        val h = harness()
        val first = AudioClip(1, "/private/memoir_vault/audio/session_1_100.m4a", 0, 1000)
        val second = AudioClip(2, "/private/memoir_vault/audio/session_2_200.m4a", 0, 2000)
        h.controller.restorePendingClips(listOf(first, second))
        assertEquals(first, h.controller.state.value.pendingClip)
        assertEquals(listOf(second), h.controller.state.value.pendingQueue)
        h.controller.submitText("The porch was cold.")
        runCurrent()
        h.ttsDone()
        runCurrent()
        assertEquals(second, h.controller.state.value.pendingClip)
        assertTrue(h.controller.state.value.pendingQueue.isEmpty())
        assertEquals(first, h.saved.single().second)
    }

    @Test fun discardPendingClipDeletesItsFileAndPromotesTheNext() = runTest {
        val h = harness()
        val first = clipFile("session_1_100.m4a")
        val second = clipFile("session_2_200.m4a")
        h.controller.restorePendingClips(listOf(
            AudioClip(1, first.canonicalPath, 0, 1000),
            AudioClip(2, second.canonicalPath, 0, 2000)))
        h.controller.discardPendingClip()
        runCurrent()
        assertFalse(first.exists())
        assertTrue(second.exists())
        assertEquals(second.canonicalPath, h.controller.state.value.pendingClip!!.audioPath)
        assertTrue(h.controller.state.value.pendingQueue.isEmpty())
        h.controller.discardPendingClip()
        runCurrent()
        assertFalse(second.exists())
        assertNull(h.controller.state.value.pendingClip)
    }

    // F-03: discard never deletes audio that a saved memory still uses.
    @Test fun discardKeepsAClipLinkedToASavedMemory() = runTest {
        val h = harness()
        h.discardKeepsFile = true
        val file = clipFile("session_1_linked.m4a")
        h.controller.restorePendingClips(listOf(AudioClip(1, file.canonicalPath, 0, 1000)))
        h.controller.discardPendingClip()
        runCurrent()
        assertTrue(file.exists())
        assertNull(h.controller.state.value.pendingClip)
        assertEquals("The clip is kept: its audio is linked to a saved memory.",
            h.controller.state.value.status)
    }

    @Test fun damagedClipsAreSurfacedAndDeletable() = runTest {
        val h = harness()
        val file = clipFile("session_1_123.m4a")
        h.controller.restoreDamagedClips(listOf(
            DamagedClip(1, file.canonicalPath, "unreadable or zero-length recording")))
        assertEquals(1, h.controller.state.value.damagedClips.size)
        assertNull(h.controller.state.value.pendingClip)
        h.controller.discardDamagedClip(file.canonicalPath)
        assertFalse(file.exists())
        assertTrue(h.controller.state.value.damagedClips.isEmpty())
    }

    // BR-20, re-decided by M-01 (main 16481cb): a lifecycle stop no longer
    // discards the partial — it is kept as the pending clip. The old
    // "discarded" assertion is replaced by main's lifecycle-keep tests
    // below; a stop with no recording in progress still keeps the old text.
    @Test fun onStopWithNoRecordingKeepsTheOldStoppedText() = runTest {
        val h = harness()
        h.controller.onStop()
        assertEquals("Stopped. Completed clips and saved memories are kept.",
            h.controller.state.value.status)
    }

    private fun TestScope.harness() = Harness(backgroundScope) { testScheduler.currentTime }
    private fun TestScope.transcribing(h: Harness) {
        h.controller.start()
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
    }
    private fun TestScope.speaking(h: Harness) {
        transcribing(h)
        h.finalText()
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
    }

    @Test fun captureStopsBeforeSttAndSttStopsBeforeEvaluationAndTts() = runTest {
        val h = harness()
        transcribing(h)
        assertFalse(h.recording)
        assertTrue(h.recognizing)
        h.finalText()
        runCurrent()
        assertTrue(h.events.indexOf("recorder.finish") < h.events.indexOf("stt.start"))
        assertTrue(h.events.indexOf("stt.stop") < h.events.indexOf("evaluate"))
        assertTrue(h.events.indexOf("evaluate") < h.events.indexOf("tts.start"))
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        assertNotNull(h.saved.single().second)
        h.ttsDone()
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        h.controller.onStop()
    }

    @Test fun illegalStartWhileTranscribingDoesNotOpenAnotherMicrophoneOrTts() = runTest {
        val h = harness()
        transcribing(h)
        h.controller.start()
        assertEquals(1, h.recorderStarts)
        assertTrue(h.recognizing)
        assertFalse(h.speaking)
        assertNotNull(h.controller.state.value.error)
        h.controller.onStop()
    }

    @Test fun illegalTextDuringEvaluationDoesNotOverlapOrWriteASecondTurn() = runTest {
        val h = harness()
        h.gate = CompletableDeferred()
        transcribing(h)
        h.finalText()
        runCurrent()
        assertEquals(OrbState.EVALUATING, h.controller.state.value.orb)
        h.controller.submitText("concurrent")
        h.controller.start()
        assertTrue(h.evaluating)
        assertFalse(h.speaking)
        h.gate!!.complete(Unit)
        runCurrent()
        assertEquals(1, h.saved.size)
        h.controller.onStop()
    }

    @Test fun tapBargeInStopsTtsAndFocusBeforeStartingNewRecording() = runTest {
        val h = harness()
        speaking(h)
        val oldCompletion = h.finished!!
        h.controller.bargeIn()
        assertFalse(h.speaking)
        assertFalse(h.focus)
        assertEquals(OrbState.LISTENING, h.controller.state.value.orb)
        runCurrent()
        assertTrue(h.recording)
        assertEquals(2, h.recorderStarts)
        assertTrue(h.events.lastIndexOf("tts.stop") < h.events.lastIndexOf("recorder.start"))
        oldCompletion()
        runCurrent()
        assertEquals(OrbState.LISTENING, h.controller.state.value.orb)
        h.controller.onStop()
    }

    @Test fun restartSpeechWhileSpeakingUsesTheBargeInPath() = runTest {
        val h = harness()
        speaking(h)
        h.controller.start()
        runCurrent()
        assertTrue(h.recording)
        assertFalse(h.speaking)
        assertEquals(2, h.recorderStarts)
        h.controller.onStop()
    }

    @Test fun homeStopImmediatelyTearsDownEveryAudioResource() = runTest {
        val h = harness()
        speaking(h)
        h.controller.onStop()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertFalse(h.recording)
        assertFalse(h.recognizing)
        assertFalse(h.speaking)
        assertFalse(h.focus)
        assertTrue(h.sttStops > 0 && h.ttsStops > 0 && h.playbackStops > 0 && h.monitorStops > 0)
        // M-01: no recording was active, so there is no partial clip to
        // abort — the lifecycle stop attempts the keep (finishInterrupted)
        // and deletes nothing.
        assertEquals(0, h.recorderAborts)
        assertEquals(1, h.finishInterruptedCalls)
        assertFalse(h.controller.state.value.handsFree)
    }

    @Test fun stopDuringCaptureAbortsWithoutWritingAPrimarySource() = runTest {
        val h = harness()
        h.controller.start()
        runCurrent()
        // M-01: user stop is stopNow(), not the lifecycle onStop() — the
        // delete-on-user-stop behaviour stays pinned exactly as before.
        h.controller.stopNow()
        runCurrent()
        assertFalse(h.recording)
        assertTrue(h.saved.isEmpty())
        assertNull(h.controller.state.value.pendingClip)
        assertTrue(h.recorderAborts > 0)
        assertFalse(h.clipFileExists)
        assertEquals("Stopped — partial clip deleted. Completed clips and saved memories are kept.",
            h.controller.state.value.status)
    }

    @Test fun lifecycleStopKeepsThePartialClipInsteadOfDeletingIt() = runTest {
        val h = harness()
        h.controller.start()
        runCurrent()
        assertTrue(h.recording)
        h.controller.onStop()
        runCurrent()
        assertFalse(h.recording)
        assertEquals(1, h.finishInterruptedCalls)
        assertEquals(0, h.recorderAborts)
        assertTrue(h.clipFileExists)
        assertNotNull(h.controller.state.value.pendingClip)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertEquals("Recording interrupted — clip kept, retry transcription or type it.",
            h.controller.state.value.status)
        assertTrue(h.saved.isEmpty())
    }

    @Test fun callAnsweredMidRecordingKeepsThePartialClipWithoutTranscribing() = runTest {
        val h = harness()
        h.controller.start()
        runCurrent()
        assertTrue(h.recording)
        h.callActive = true
        advanceTimeBy(100)
        runCurrent()
        assertFalse(h.recording)
        assertFalse(h.recognizing)
        assertTrue(h.clipFileExists)
        assertEquals(0, h.recorderAborts)
        assertNotNull(h.controller.state.value.pendingClip)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertEquals("Recording interrupted — clip kept, retry transcription or type it.",
            h.controller.state.value.status)
        assertNull(h.controller.state.value.error)
        assertTrue(h.saved.isEmpty())
    }

    @Test fun interruptedClipCanBeRetriedAndSaved() = runTest {
        val h = harness()
        h.controller.start()
        runCurrent()
        h.controller.onStop()
        runCurrent()
        val kept = h.controller.state.value.pendingClip
        assertNotNull(kept)
        // Returning to the foreground (onStart) re-arms the controller.
        h.controller.onForeground()
        h.controller.retryTranscription()
        runCurrent()
        assertTrue(h.recognizing)
        h.finalText("Recovered words.")
        runCurrent()
        assertEquals(kept, h.saved.single().second)
        assertEquals("Recovered words.", h.saved.single().first)
        assertNull(h.controller.state.value.pendingClip)
    }

    @Test fun lateSttResultsAfterHomeCannotEvaluateOrSpeak() = runTest {
        val h = harness()
        transcribing(h)
        val stale = h.transcript!!
        h.controller.onStop()
        stale("late private words")
        runCurrent()
        assertTrue(h.saved.isEmpty())
        assertFalse(h.speaking)
        assertNotNull(h.controller.state.value.pendingClip)
    }

    @Test fun backgroundStartIsRejectedBeforeOpeningTheMicrophone() = runTest {
        val h = harness()
        h.controller.onStop()
        h.controller.start()
        runCurrent()
        assertEquals(0, h.recorderStarts)
        assertNotNull(h.controller.state.value.error)
    }

    @Test fun microphonePermissionFailureKeepsTextFallbackAvailable() = runTest {
        val h = harness()
        h.permission = false
        h.controller.start()
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertEquals(0, h.recorderStarts)
        h.controller.submitText("A typed memory.")
        runCurrent()
        assertEquals("A typed memory.", h.saved.single().first)
        h.controller.onStop()
    }

    @Test fun lowStorageFailureDisablesTheHandsFreeLoop() = runTest {
        val h = harness()
        h.startsFail = true
        h.controller.start(true)
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertFalse(h.controller.state.value.handsFree)
        assertNotNull(h.controller.state.value.error)
    }

    @Test fun offlineSttFailureKeepsTheCompletedClipForTypedTranscription() = runTest {
        val h = harness()
        transcribing(h)
        h.speechError!!.invoke("offline pack unavailable")
        runCurrent()
        val clip = h.controller.state.value.pendingClip
        assertNotNull(clip)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        h.controller.submitText("Reviewed transcript.")
        runCurrent()
        assertEquals(clip, h.saved.single().second)
        assertNull(h.controller.state.value.pendingClip)
        h.controller.onStop()
    }

    @Test fun pendingUntranscribedClipBlocksAccidentalReplacementRecording() = runTest {
        val h = harness()
        transcribing(h)
        h.speechError!!.invoke("unavailable")
        runCurrent()
        h.controller.start()
        runCurrent()
        assertEquals(1, h.recorderStarts)
        assertNotNull(h.controller.state.value.pendingClip)
    }

    @Test fun retryTranscribesTheSameSavedClipWithoutRecordingOrDuplicatingIt() = runTest {
        val h = harness()
        transcribing(h)
        h.speechError!!.invoke("language unavailable")
        runCurrent()
        val retained = h.controller.state.value.pendingClip
        h.controller.retryTranscription()
        runCurrent()
        assertEquals(1, h.recorderStarts)
        assertTrue(h.recognizing)
        h.finalText("Recovered transcript.")
        runCurrent()
        assertEquals(retained, h.saved.single().second)
        assertNull(h.controller.state.value.pendingClip)
        h.controller.onStop()
    }

    @Test fun sttTimeoutReleasesAudioInsteadOfLeavingAStuckListeningState() = runTest {
        val h = harness()
        transcribing(h)
        advanceTimeBy(45_001)
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertFalse(h.recognizing)
        assertNotNull(h.controller.state.value.pendingClip)
        assertNotNull(h.controller.state.value.error)
    }

    @Test fun noSpeechTimeoutAbortsThePartialRatherThanLoopingForever() = runTest {
        val h = harness()
        h.controller.start(true)
        runCurrent()
        advanceTimeBy(10_101)
        runCurrent()
        assertFalse(h.recording)
        assertFalse(h.controller.state.value.handsFree)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
    }

    @Test fun handsFreeRestartsOnlyAfterTtsCompletion() = runTest {
        val h = harness()
        h.controller.start(true)
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        h.finalText()
        runCurrent()
        // m-03 grace: the second start is the early grace recording during
        // SPEAKING, not the next turn — the next turn starts only after
        // the readback ends.
        assertEquals(2, h.recorderStarts)
        assertEquals(1, h.graceStarts)
        assertTrue(h.speaking)
        h.ttsDone()
        runCurrent()
        // The grace clip was discarded at the end of the readback (one
        // abort), then the hands-free loop started the next turn fresh.
        assertEquals(3, h.recorderStarts)
        assertEquals(1, h.recorderAborts)
        assertTrue(h.recording)
        h.controller.onStop()
    }

    // m-03 (barge-in grace): the recorder starts BEFORE the onset gate
    // confirms, and the gate's barge-in keeps that recording instead of
    // starting a fresh one — the utterance head is not clipped.
    @Test fun bargeInKeepsTheGraceRecordingInsteadOfStartingFresh() = runTest {
        val h = harness()
        h.controller.start(true)
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        h.finalText()
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        assertEquals(2, h.recorderStarts)
        assertEquals(1, h.graceStarts)
        assertTrue(h.recording)
        assertTrue(h.clipFileExists)
        h.voiceOnset!!.invoke()
        runCurrent()
        // No fresh start, no discard: the same grace clip carries the turn.
        assertEquals(2, h.recorderStarts)
        assertEquals(0, h.recorderAborts)
        assertTrue(h.recording)
        assertTrue(h.clipFileExists)
        assertEquals(OrbState.LISTENING, h.controller.state.value.orb)
        assertFalse(h.speaking)
        // The turn completes on the grace clip. (saved already holds the
        // first turn's "The porch was cold." — the barged-in turn is the
        // second entry.)
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        assertTrue(h.recognizing)
        h.finalText("Barged-in words.")
        runCurrent()
        assertEquals(2, h.saved.size)
        assertEquals("Barged-in words.", h.saved.last().first)
        assertNotNull(h.saved.last().second)
        h.controller.onStop()
    }

    // m-03: no voice follows the readback, so the grace clip is discarded
    // when the readback ends — and the discard sits between the grace
    // start and the next turn's fresh start.
    @Test fun graceRecordingIsDiscardedWhenNoVoiceFollowsTheReadback() = runTest {
        val h = harness()
        h.controller.start(true)
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        h.finalText()
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        assertEquals(2, h.recorderStarts)
        assertEquals(1, h.graceStarts)
        assertTrue(h.clipFileExists)
        h.ttsDone()
        runCurrent()
        assertEquals(3, h.recorderStarts)
        assertEquals(1, h.recorderAborts)
        assertTrue(h.recording)
        assertTrue(h.clipFileExists)
        val starts = h.events.mapIndexedNotNull { i, e -> if (e == "recorder.start") i else null }
        val abort = h.events.indexOf("recorder.abort")
        assertEquals(3, starts.size)
        assertTrue(starts[1] < abort && abort < starts[2])
        h.controller.onStop()
    }

    // m-03: a lifecycle stop during the grace recording discards the
    // unconfirmed clip — the M-01 keep applies to a turn the user was
    // recording, not to a speculative early start nobody spoke into.
    @Test fun lifecycleStopDuringGraceDiscardsTheUnconfirmedClip() = runTest {
        val h = harness()
        h.controller.start(true)
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        h.finalText()
        runCurrent()
        assertEquals(1, h.graceStarts)
        assertTrue(h.recording)
        h.controller.onStop()
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertFalse(h.recording)
        assertEquals(1, h.recorderAborts)
        assertEquals(0, h.finishInterruptedCalls)
        assertFalse(h.clipFileExists)
        assertNull(h.controller.state.value.pendingClip)
        assertEquals("Stopped. Completed clips and saved memories are kept.",
            h.controller.state.value.status)
    }

    // m-03: a failed grace start degrades to the old gate-only barge-in —
    // the turn still reaches SPEAKING and the gate still starts a fresh
    // recording when it fires.
    @Test fun graceStartFailureFallsBackToGateOnlyBargeIn() = runTest {
        val h = harness()
        h.graceStartsFail = true
        h.controller.start(true)
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        h.finalText()
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        assertEquals(1, h.recorderStarts)
        assertEquals(0, h.graceStarts)
        assertFalse(h.recording)
        h.voiceOnset!!.invoke()
        runCurrent()
        assertEquals(2, h.recorderStarts)
        assertTrue(h.recording)
        assertEquals(OrbState.LISTENING, h.controller.state.value.orb)
        h.controller.onStop()
    }

    @Test fun lightweightVoiceOnsetCancelsTtsWithoutRunningSttConcurrently() = runTest {
        val h = harness()
        h.controller.start(true)
        runCurrent()
        h.controller.finishTurn()
        advanceTimeBy(100)
        runCurrent()
        h.finalText()
        runCurrent()
        h.voiceOnset!!.invoke()
        assertFalse(h.speaking)
        assertFalse(h.recognizing)
        runCurrent()
        assertTrue(h.recording)
        h.controller.onStop()
    }

    @Test fun listenMoreDoesNotStartTtsOrInventAnOrbUtterance() = runTest {
        val h = harness()
        h.answer = null
        transcribing(h)
        h.finalText()
        runCurrent()
        assertFalse(h.speaking)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertEquals(1, h.saved.size)
        h.controller.onStop()
    }

    @Test fun readbackCanBeInterruptedAndHomeStopsItsFocus() = runTest {
        val h = harness()
        h.controller.readback(EchoMode.RAW)
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        assertTrue(h.focus)
        h.controller.onStop()
        assertFalse(h.focus)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
    }

    @Test fun distillRunsWithoutActivatingRecorderSttOrTts() = runTest {
        val h = harness()
        h.controller.distill()
        runCurrent()
        assertTrue("distill" in h.events)
        assertFalse(h.recording || h.recognizing || h.speaking)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
    }

    @Test fun blankTextDoesNotEvaluateOrConsumeAPendingClip() = runTest {
        val h = harness()
        h.controller.submitText(" ")
        runCurrent()
        assertTrue(h.saved.isEmpty())
        assertNotNull(h.controller.state.value.error)
    }

    @Test fun stoppingEvaluationPreventsLateSpeechAndCancelsTheEvaluationLease() = runTest {
        val h = harness()
        h.gate = CompletableDeferred()
        transcribing(h)
        h.finalText()
        runCurrent()
        h.controller.onStop()
        h.gate!!.complete(Unit)
        runCurrent()
        assertFalse(h.evaluating || h.speaking)
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
    }

    @Test fun sttTimeoutScalesWithClipDuration() {
        assertEquals(45_000, sttTimeoutMs(AudioClip(1, "x", 0, 1_000)))
        assertEquals(45_000, sttTimeoutMs(AudioClip(1, "x", 0, 15_000)))
        assertEquals(60_000, sttTimeoutMs(AudioClip(1, "x", 0, 30_000)))
        assertEquals(90_000, sttTimeoutMs(AudioClip(1, "x", 0, 60_000)))
    }

    @Test fun sixtySecondClipTranscribesWhenRecognitionCompletesAtFiftySeconds() = runTest {
        val h = harness()
        h.clipDurationMs = 60_000
        transcribing(h)
        advanceTimeBy(50_000)
        runCurrent()
        assertTrue(h.recognizing)
        h.finalText()
        runCurrent()
        assertEquals(1, h.saved.size)
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        h.ttsDone()
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
    }

    @Test fun stalledRecognizerStillTimesOutForALongClip() = runTest {
        val h = harness()
        h.clipDurationMs = 60_000
        transcribing(h)
        advanceTimeBy(90_001)
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
        assertFalse(h.recognizing)
        assertNotNull(h.controller.state.value.pendingClip)
        assertNotNull(h.controller.state.value.error)
    }

    @Test fun ttsTimeoutScalesWithQueuedText() {
        assertEquals(180_000, ttsTimeoutMs("Short reply."))
        assertEquals(180_000, ttsTimeoutMs("x".repeat(240)))
        assertEquals(230_000, ttsTimeoutMs("x".repeat(10 * 240)))
        assertEquals(630_000, ttsTimeoutMs("x".repeat(30 * 240)))
    }

    @Test fun thirtyChunkReadbackFinishesWhenEachChunkIsSlow() = runTest {
        val h = harness()
        h.readbackText = "x".repeat(30 * 240)
        h.controller.readback(EchoMode.RAW)
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        // 30 chunks at ~20 s each: 600 s of slow speech, past the old 180 s wall.
        advanceTimeBy(600_000)
        runCurrent()
        assertEquals(OrbState.SPEAKING, h.controller.state.value.orb)
        assertNull(h.controller.state.value.error)
        h.ttsDone()
        runCurrent()
        assertEquals(OrbState.IDLE, h.controller.state.value.orb)
    }
}
