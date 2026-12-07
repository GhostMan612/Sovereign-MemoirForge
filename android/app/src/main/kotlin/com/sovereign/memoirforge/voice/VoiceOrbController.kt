// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

interface VoiceTurnStore {
    suspend fun ensureSession(): Long
    suspend fun evaluate(text: String, clip: AudioClip?): String?
    suspend fun readback(mode: EchoMode): String
    suspend fun distill()
}

interface VoiceOnsetMonitor {
    fun start(onVoice: () -> Unit)
    fun stop()
}

object NoVoiceOnsetMonitor : VoiceOnsetMonitor {
    override fun start(onVoice: () -> Unit) = Unit
    override fun stop() = Unit
}

data class VoiceOrbState(
    val orb: OrbState = OrbState.IDLE,
    val handsFree: Boolean = false,
    val recording: Boolean = false,
    val partialTranscript: String = "",
    val pendingClip: AudioClip? = null,
    val status: String = "Ready. Voice clips stay on this device.",
    val error: String? = null
)

/** M-01: the status shown when a turn ends by interruption (lifecycle stop
 *  or an answered call) with the partial clip kept as the pending clip. */
private const val INTERRUPTED_CLIP_STATUS =
    "Recording interrupted — clip kept, retry transcription or type it."

/** M-03: the STT wait budget is derived from the clip instead of a
 *  constant 45 s, so the longest legal 60 s turn can be transcribed. A
 *  30 s margin covers decode + recognition startup on a slow device; the
 *  45 s floor keeps the existing budget for short clips. Retry re-enters
 *  transcribeAndRespond with the same clip, so it gets the same budget. */
internal fun sttTimeoutMs(clip: AudioClip): Long =
    ((clip.endMs - clip.startMs) + 30_000).coerceAtLeast(45_000)

/** m-14: the TTS readback budget scales with the queued text instead of a
 *  fixed 180 s. The engine speaks 240-char chunks at roughly 13 chars/s
 *  (~18.5 s per chunk); each chunk gets a 20 s budget plus a 30 s margin
 *  for init and inter-chunk gaps, floored at the old 180 s so short
 *  readbacks never get less time than before. User Stop and audio-focus
 *  loss still end a readback immediately; the timeout is only the backstop
 *  for a wedged engine that never calls back. */
internal fun ttsTimeoutMs(text: String): Long {
    val chunks = echoChunks(text, EchoMode.RAW).size
    return (chunks * 20_000L + 30_000L).coerceAtLeast(180_000L)
}

class VoiceOrbController(
    private val scope: CoroutineScope,
    private val recorder: VoiceRecorder,
    private val stt: VoiceSttEngine,
    private val tts: VoiceTtsEngine,
    private val store: VoiceTurnStore,
    private val permissionGranted: () -> Boolean,
    private val stopPlayback: () -> Unit = {},
    private val onset: VoiceOnsetMonitor = NoVoiceOnsetMonitor,
    private val callActive: () -> Boolean = { false },
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private val machine = OrbStateMachine()
    private val _state = MutableStateFlow(VoiceOrbState())
    val state = _state.asStateFlow()
    private val _audioCues = MutableSharedFlow<OrbAudioCue>(extraBufferCapacity = 4)
    val audioCues = _audioCues.asSharedFlow()
    private var foreground = false
    private var generation = 0L
    private var task: Job? = null
    private var finishRequested = false

    fun onForeground() { foreground = true }
    fun clearError() { _state.value = _state.value.copy(error = null) }
    fun notice(message: String) { _state.value = _state.value.copy(status = message, error = null) }
    fun restorePendingClip(clip: AudioClip) {
        check(_state.value.orb == OrbState.IDLE && _state.value.pendingClip == null)
        _state.value = _state.value.copy(pendingClip = clip,
            status = "Recovered an untranscribed clip. Retry offline speech or type its transcript.")
    }

    fun start(handsFree: Boolean = _state.value.handsFree) {
        if (_state.value.orb == OrbState.SPEAKING) {
            bargeIn()
            return
        }
        if (_state.value.orb != OrbState.IDLE) {
            _state.value = _state.value.copy(error = "Finish the active turn before starting another.")
            return
        }
        if (_state.value.pendingClip != null) {
            _state.value = _state.value.copy(error = "Audio is kept. Type and save its transcript before recording again.")
            return
        }
        _state.value = _state.value.copy(handsFree = handsFree)
        launchOperation { token -> captureLoop(token) }
    }

    fun finishTurn() {
        if (_state.value.orb == OrbState.LISTENING && _state.value.recording) finishRequested = true
    }

    fun setHandsFree(enabled: Boolean) {
        if (!enabled) stopNow()
        else if (_state.value.orb == OrbState.IDLE) start(true)
        else _state.value = _state.value.copy(handsFree = true)
    }

    fun bargeIn() {
        if (_state.value.orb != OrbState.SPEAKING) return
        val repeat = _state.value.handsFree
        invalidateResources()
        machine.bargeIn()
        publish()
        _state.value = _state.value.copy(handsFree = repeat)
        launchOperation { token -> captureLoop(token) }
    }

    fun submitText(text: String, onSaved: () -> Unit = {}) {
        if (_state.value.orb != OrbState.IDLE) {
            _state.value = _state.value.copy(error = "Stop the voice turn before submitting text.")
            return
        }
        if (text.isBlank()) {
            _state.value = _state.value.copy(error = "Type a memory or a transcript first.")
            return
        }
        launchOperation { token ->
            transition(OrbState.LISTENING)
            transition(OrbState.EVALUATING)
            val reply = store.evaluate(text, _state.value.pendingClip)
            checkCurrent(token)
            _state.value = _state.value.copy(pendingClip = null, partialTranscript = "")
            onSaved()
            respond(reply, token, spokenCue = false)
        }
    }

    fun retryTranscription() {
        if (_state.value.orb != OrbState.IDLE) return
        val clip = _state.value.pendingClip ?: return
        launchOperation { token ->
            check(permissionGranted()) { "Microphone permission is unavailable. Text input remains available." }
            transition(OrbState.LISTENING)
            transcribeAndRespond(clip, token, spokenCue = false)
        }
    }

    fun readback(mode: EchoMode) {
        if (_state.value.orb != OrbState.IDLE) return
        launchOperation { token ->
            transition(OrbState.LISTENING)
            transition(OrbState.EVALUATING)
            val text = store.readback(mode)
            checkCurrent(token)
            respond(text, token, spokenCue = false)
        }
    }

    fun distill() {
        if (_state.value.orb != OrbState.IDLE) return
        launchOperation { token ->
            transition(OrbState.LISTENING)
            transition(OrbState.EVALUATING)
            transition(OrbState.SPEAKING)
            transition(OrbState.DISTILL)
            store.distill()
            checkCurrent(token)
            _audioCues.tryEmit(OrbAudioCue.SCENE_SAVED)
            transition(OrbState.IDLE)
            _state.value = _state.value.copy(status = "Source-linked scene saved.")
        }
    }

    /**
     * User-initiated stop (M-01): the in-progress recording is aborted and
     * its partial clip deleted, as before — this is the delete path the
     * user asked for, and its copy now says so. Lifecycle stops do not come
     * here; see onStop()/interruptTurn().
     */
    fun stopNow() {
        // M-06 device-side timing probe: teardown-to-IDLE wall time, measured
        // with the injected clock and recorded in logcat so the Moto G smoke
        // run can read it (scripts/wo004-device-smoke.ps1 -ProbeVoiceTeardown).
        // This is a device measurement, never a JVM assertion — the JVM
        // fakes tear down synchronously and would prove nothing.
        val startMs = clock()
        val wasRecording = _state.value.recording
        invalidateResources()
        machine.cancel()
        _state.value = _state.value.copy(orb = OrbState.IDLE, recording = false, handsFree = false,
            status = if (wasRecording) "Stopped — partial clip deleted. Completed clips and saved memories are kept."
            else "Stopped. Completed clips and saved memories are kept.")
        // android.util.Log throws ("Stub!") under the JVM suite, which drives
        // stopNow() through VoiceOrbControllerTest — so the log call is
        // guarded: on-device it lands in logcat for the smoke probe, in tests
        // it is a no-op.
        runCatching { Log.i("MemoirForgeVoice", "stopNow teardown took ${clock() - startMs} ms") }
    }

    fun onStop() {
        foreground = false
        interruptTurn()
    }

    /**
     * Lifecycle / interruption stop (M-01): unlike stopNow(), the
     * in-progress recording is finished — not aborted — and the partial clip
     * is kept as the pending clip so the user can retry transcription or
     * type it. A screen-off, app-switch, or answered call mid-turn must
     * never delete up to a minute of dictated audio. finishInterrupted()
     * is null-safe when nothing is recording, so it is attempted
     * unconditionally rather than trusting the recording flag.
     */
    private fun interruptTurn() {
        generation++
        task?.cancel()
        runCatching { onset.stop() }
        runCatching { tts.interruptImmediately() }
        runCatching { stt.cancelImmediately() }
        val kept = runCatching { recorder.finishInterrupted() }.getOrNull()
        runCatching { stopPlayback() }
        machine.cancel()
        _state.value = _state.value.copy(orb = OrbState.IDLE, recording = false, handsFree = false,
            pendingClip = kept ?: _state.value.pendingClip,
            status = if (kept != null) INTERRUPTED_CLIP_STATUS
            else "Stopped. Completed clips and saved memories are kept.")
    }

    fun fail(message: String) {
        stopNow()
        _state.value = _state.value.copy(error = message)
    }

    private fun launchOperation(block: suspend (Long) -> Unit) {
        if (!foreground) {
            fail("Return to the foreground before starting audio.")
            return
        }
        val previous = task
        val token = ++generation
        task = scope.launch {
            try {
                previous?.join()
                checkCurrent(token)
                stopPlayback()
                _state.value = _state.value.copy(error = null)
                block(token)
            } catch (timeout: TimeoutCancellationException) {
                if (generation == token) fail("Voice timed out. Any completed clip is kept; use text input.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (generation == token) fail(failure.message ?: "Voice stopped. Use text input.")
            }
        }
    }

    private suspend fun captureLoop(token: Long) {
        do {
            checkCurrent(token)
            check(permissionGranted()) { "Microphone permission is unavailable. Text input remains available." }
            val sessionId = store.ensureSession()
            checkCurrent(token)
            if (machine.state.value == OrbState.IDLE) transition(OrbState.LISTENING)
            check(machine.state.value == OrbState.LISTENING)
            finishRequested = false
            recorder.start(sessionId)
            _state.value = _state.value.copy(recording = true, partialTranscript = "",
                status = "Recording locally. Pause to send the turn.")
            _audioCues.tryEmit(OrbAudioCue.MIC_LISTEN_START)
            val pause = VoicePauseDetector(clock())
            var interrupted = false
            while (!finishRequested) {
                delay(100)
                checkCurrent(token)
                // M-01: a call answered mid-turn pre-empts the microphone.
                // Finish the partial clip and keep it instead of letting the
                // silence degrade to NO_SPEECH, which would delete it. The
                // NO_SPEECH message is never surfaced for this finish.
                if (runCatching { callActive() }.getOrDefault(false)) { interrupted = true; break }
                when (pause.sample(recorder.amplitude(), clock())) {
                    CaptureDecision.FINISH -> break
                    CaptureDecision.NO_SPEECH -> error("No voice detected. The partial recording was removed; tap to try again.")
                    CaptureDecision.CONTINUE -> Unit
                }
            }
            val clip = recorder.finish()
            _state.value = _state.value.copy(recording = false, pendingClip = clip,
                status = if (interrupted) INTERRUPTED_CLIP_STATUS
                else "Transcribing the saved audio offline…")
            if (interrupted) {
                // End the turn here: no auto-transcription, no hands-free
                // restart — the user retries transcription (or types it)
                // from the kept clip when they are back.
                machine.cancel()
                publish()
                return
            }
            transcribeAndRespond(clip, token, spokenCue = true)
        } while (_state.value.handsFree && foreground && generation == token)
    }

    private suspend fun transcribeAndRespond(clip: AudioClip, token: Long, spokenCue: Boolean) {
        _state.value = _state.value.copy(status = "Transcribing the saved audio offline…")
        val transcript = CompletableDeferred<String>()
        stt.startListening(
            onPartial = { if (generation == token) _state.value = _state.value.copy(partialTranscript = it) },
            onFinal = { if (generation == token) transcript.complete(it) },
            clip = clip,
            onError = { if (generation == token) transcript.completeExceptionally(IllegalStateException(it)) }
        )
        val text = withTimeout(sttTimeoutMs(clip)) { transcript.await() }
        stt.stopListening()
        checkCurrent(token)
        check(text.isNotBlank()) { "No transcript recognized. The audio is kept; type its transcript." }
        transition(OrbState.EVALUATING)
        val reply = store.evaluate(text, clip)
        checkCurrent(token)
        _state.value = _state.value.copy(pendingClip = null, partialTranscript = "")
        respond(reply, token, spokenCue)
    }

    private suspend fun respond(reply: String?, token: Long, spokenCue: Boolean) {
        if (reply.isNullOrBlank()) {
            transition(OrbState.LISTENING)
            machine.cancel()
            publish()
            _state.value = _state.value.copy(status = "Saved. Keep going when ready.")
            return
        }
        transition(OrbState.SPEAKING)
        if (spokenCue) _audioCues.tryEmit(OrbAudioCue.SPOKEN_PROBE_START)
        _state.value = _state.value.copy(status = "Speaking. Tap the orb to interrupt.")
        val finished = CompletableDeferred<Unit>()
        tts.speak(reply) { if (generation == token) finished.complete(Unit) }
        if (_state.value.handsFree) onset.start { if (generation == token) bargeIn() }
        withTimeout(ttsTimeoutMs(reply)) { finished.await() }
        onset.stop()
        checkCurrent(token)
        transition(OrbState.IDLE)
        _state.value = _state.value.copy(status = "Saved. Ready for the next memory.")
    }

    private fun invalidateResources() {
        generation++
        task?.cancel()
        runCatching { onset.stop() }
        runCatching { tts.interruptImmediately() }
        runCatching { stt.cancelImmediately() }
        runCatching { recorder.abort() }
        runCatching { stopPlayback() }
    }

    private fun checkCurrent(token: Long) {
        if (!foreground || token != generation) throw CancellationException("Voice turn was stopped.")
    }

    private fun transition(next: OrbState) { machine.transition(next); publish() }
    private fun publish() { _state.value = _state.value.copy(orb = machine.state.value) }
}
