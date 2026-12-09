// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.content.Intent
import android.speech.RecognizerIntent

/**
 * Segmented-session continuous STT — the Expo pattern, extracted into
 * MemoirForge's own code. REA pass 3, item P3-2.
 *
 * Pattern source (MIT, reusable with attribution; no Expo dependency taken):
 * - jamsch/expo-speech-recognition, `ExpoSpeechService.kt`, main
 *   `00684e0dc197909acfa5663af1a3153bc70bea3e`, read live 9 Dec 2026.
 *   LICENSE (MIT, "Copyright (c) 2024 jamsch") read live from the repo root.
 * - What was taken, as a pattern (not a copy): `createOnDeviceSpeechRecognizer()`
 *   + `EXTRA_AUDIO_SOURCE` + `EXTRA_SEGMENTED_SESSION` + `EXTRA_PREFER_OFFLINE`
 *   + `onSegmentResults()` for continuous transcription; the generation counter
 *   that invalidates a stale start; destroy-and-recreate on start; and the
 *   single-"end"-event discipline — Expo's `teardownAndEnd` note that
 *   `onError` + `onEndOfSegmentedSession` can overlap and must emit one end.
 *
 * What this file is: the session coordinator for a future LIVE-MICROPHONE
 * continuous leg, plus the mic-session intent builder. MemoirForge's existing
 * engine (`AndroidVoiceSttEngine`) transcribes SAVED CLIPS through a
 * `ParcelFileDescriptor` pipe; it does not listen to the mic. Nothing calls
 * this file yet — unwired + JVM-tested by design, the same precedent as
 * `WhisperVadChunker` (PR #52). Wiring it in is a product decision, and the
 * whisper.cpp-vs-platform-STT call (D8) is still Glenn's — this file settles
 * neither.
 *
 * Android-version caveat (search-index, UNTESTED on device): on Android 16
 * `createOnDeviceSpeechRecognizer()` calls a built-in on-device ASR engine
 * and works offline; on Android 15 and earlier the same call often reports
 * `ERROR_NETWORK` when offline, and some OEM ROMs strip the system ASR
 * service. The platform leg's offline guarantee is OS-version-dependent.
 *
 * EXTRA_SEGMENTED_SESSION VALUE — READ THIS BEFORE TOUCHING EITHER INTENT
 * BUILDER. The Android Developers reference for `RecognizerIntent` states
 * the value is an "Optional string to enable segmented session mode of the
 * specified type, which can be `EXTRA_AUDIO_SOURCE`,
 * `EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS` or
 * `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS`" — a String naming
 * the mode, NOT a Boolean. Expo passes the String (the key name) as the
 * value, and Chromium's continuous path does the same with the
 * minimum-length key. MemoirForge's file-based builder `sttRecognitionIntent`
 * currently passes Boolean `true` for this extra (m-01 comment claims it is
 * a Boolean); on the documented reading that never engages segmented mode,
 * and the `onResults` fallback in `AndroidVoiceSttEngine` masks it — the
 * clip still transcribes, just never as segments. This file uses the
 * documented String form. Reconciling the two builders is a DEVICE check
 * (does the Boolean form engage segments on the Moto G, or only the String
 * form?) — owed, not settled here, and `sttRecognitionIntent` is deliberately
 * NOT edited by this PR (new files only).
 */
enum class SegmentedSessionMode(val extraValue: String) {
    /** Segments are cut from the streamed audio source (Expo's continuous path). */
    AUDIO_SOURCE(RecognizerIntent.EXTRA_AUDIO_SOURCE),
    /** Segments are cut by a minimum input length; Chromium uses 5 minutes. */
    MINIMUM_LENGTH(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS),
    /** Segments are cut by a complete-silence length. */
    COMPLETE_SILENCE(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS),
}

/**
 * The live-mic continuous-session intent: no `EXTRA_AUDIO_SOURCE` parcel,
 * so the recognizer opens the mic itself (per the `EXTRA_AUDIO_SOURCE`
 * docs: "If this extra is not set ... the recognizer will open the mic for
 * audio and close it when the recognition is finished"). Pair with
 * `SpeechRecognizer.createOnDeviceSpeechRecognizer(context)` on API 33+ and
 * `EXTRA_PREFER_OFFLINE`, exactly as Expo's `createSpeechRecognizer` does
 * when `requiresOnDeviceRecognition` is set.
 *
 * Default mode is [SegmentedSessionMode.MINIMUM_LENGTH] with a 5-minute
 * minimum length (Chromium's continuous value, search-index): a mic session
 * has no audio-source parcel, so the audio-source mode has nothing to name.
 * Callers that stream a parcel should use [SegmentedSessionMode.AUDIO_SOURCE]
 * and attach the parcel themselves — this builder does not take one.
 *
 * JVM-untestable, same as `sttRecognitionIntent`: `Intent.putExtra` is an
 * Android-framework stub under local unit tests. The mode → String mapping
 * is the testable half and is pinned by `SegmentedSessionSttTest`.
 */
internal fun segmentedMicSessionIntent(
    language: String,
    mode: SegmentedSessionMode = SegmentedSessionMode.MINIMUM_LENGTH,
    minimumLengthMillis: Long = 300_000L,
): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    // Documented String form — see the file header. NOT a Boolean.
    putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, mode.extraValue)
    when (mode) {
        SegmentedSessionMode.MINIMUM_LENGTH ->
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, minimumLengthMillis)
        SegmentedSessionMode.COMPLETE_SILENCE ->
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, minimumLengthMillis)
        SegmentedSessionMode.AUDIO_SOURCE -> Unit
    }
}

enum class SegmentedSessionState {
    INACTIVE,
    STARTING,
    ACTIVE,
    STOPPING,
    ERROR,
}

/**
 * What the coordinator reports. `onFinal` fires at most once per session,
 * with the segments joined in arrival order; `onEnded` fires exactly once
 * per session, on every terminal path — that is the Expo single-end
 * discipline, applied here: `onError` racing `onEndOfSegmentedSession`
 * still ends the session once.
 */
interface SegmentedSessionListener {
    fun onPartial(text: String)
    fun onFinal(text: String)
    fun onError(code: Int, message: String)
    fun onEnded()
}

/**
 * Pure-Kotlin state machine for one segmented session, following Expo's
 * `RecognitionState` lifecycle (INACTIVE → STARTING → ACTIVE → STOPPING →
 * INACTIVE/ERROR). No Android imports: fully JVM-testable.
 *
 * - Generation token: `start()` bumps it; callbacks carrying a stale token
 *   are ignored, so an `abort()` or a newer `start()` cancels a start that
 *   has not run yet (Expo's `startGeneration`).
 * - Segments accumulate in the existing [SegmentedTranscript] and are joined
 *   in arrival order; blank segments are dropped by that class.
 * - STOPPING rule (Expo's `onSegmentResults`): a segment arriving while
 *   stopping is committed, then the session ends with it.
 * - `onResults` is the non-segmented fallback: if segmented mode never
 *   engaged (see the file header — the Boolean-vs-String question), the
 *   session still completes with the full result, or with the accumulated
 *   segments when the result is blank — the same shape as
 *   `AndroidVoiceSttEngine.complete()`.
 * - `abort()` ends immediately with no final and no error, discarding
 *   in-progress segments — matching `cancelImmediately()`'s silence.
 *   `onError` keeps the clip-kept contract via [sttErrorMessage].
 */
class SegmentedSessionCoordinator(
    private val listener: SegmentedSessionListener,
    private val errorMessage: (Int) -> String = ::sttErrorMessage,
) {
    private var segments = SegmentedTranscript()
    private var generation = 0L

    var state: SegmentedSessionState = SegmentedSessionState.INACTIVE
        private set

    /** True once a terminal event has fired; further callbacks are ignored. */
    var ended: Boolean = false
        private set

    /** Starts (or restarts) a session; returns the token its callbacks must carry. */
    fun start(): Long {
        generation++
        // Fresh session: prior segments belong to the dead session.
        segments = SegmentedTranscript()
        state = SegmentedSessionState.STARTING
        ended = false
        return generation
    }

    fun onReady(token: Long) {
        if (!isCurrent(token)) return
        state = SegmentedSessionState.ACTIVE
    }

    fun onPartial(token: Long, text: String) {
        if (!isCurrent(token) || text.isBlank()) return
        listener.onPartial(text)
    }

    fun onSegment(token: Long, text: String) {
        if (!isCurrent(token)) return
        segments.addSegment(text)
        // Expo's STOPPING rule: the segment lands, then the session ends.
        if (state == SegmentedSessionState.STOPPING) endWithFinal(segments.finalText())
    }

    fun onResults(token: Long, text: String) {
        if (!isCurrent(token)) return
        endWithFinal(text.ifBlank { segments.finalText() })
    }

    fun onEndOfSegmentedSession(token: Long) {
        if (!isCurrent(token)) return
        endWithFinal(segments.finalText())
    }

    fun onError(token: Long, code: Int) {
        if (!isCurrent(token)) return
        state = SegmentedSessionState.ERROR
        listener.onError(code, errorMessage(code))
        end()
    }

    /** Asks the session to stop after the next segment (or the session end). */
    fun requestStop() {
        if (ended || state == SegmentedSessionState.INACTIVE) return
        state = SegmentedSessionState.STOPPING
    }

    /** Ends immediately: no final, no error, segments discarded. */
    fun abort() {
        if (ended) return
        end()
    }

    private fun isCurrent(token: Long): Boolean = token == generation && !ended

    private fun endWithFinal(text: String) {
        if (ended) return
        ended = true
        state = SegmentedSessionState.INACTIVE
        if (text.isNotBlank()) listener.onFinal(text)
        listener.onEnded()
    }

    private fun end() {
        if (ended) return
        ended = true
        // An errored session stays ERROR (Expo's teardownAndEnd(ERROR));
        // a clean end returns to INACTIVE.
        if (state != SegmentedSessionState.ERROR) state = SegmentedSessionState.INACTIVE
        listener.onEnded()
    }
}
