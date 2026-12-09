// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.content.Context
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * `RecognitionListener` as a cancellable Flow — the openclaw skeleton,
 * rewritten in MemoirForge's own shape. REA pass 3, item P3-3.
 *
 * Pattern source (MIT, reusable with attribution; no openclaw code copied
 * verbatim, no dependency taken):
 * - yuga-hashimoto/openclaw-assistant, `SpeechRecognizerManager.kt`, main
 *   `8562cea927b3efb808d12f35b30521a1117efcfb`, read live 9 Dec 2026.
 *   LICENSE (MIT, "Copyright (c) 2026 yuga-hashimoto") read live from the
 *   repo root.
 * - What was taken, as a pattern: `callbackFlow`-based `startListening`;
 *   destroy-and-recreate the recognizer on every start to avoid the race
 *   between `awaitClose` cleanup and a new start; the full error-code
 *   mapping; the soft-vs-hard error split (`ERROR_NO_MATCH` /
 *   `ERROR_SPEECH_TIMEOUT` are soft); `onRmsChanged` forwarded as a flow
 *   event; the sealed result type.
 *
 * DISTINCTION THAT MATTERS: this wrapper uses
 * `SpeechRecognizer.createSpeechRecognizer()` — the general factory, exactly
 * as openclaw does — NOT `createOnDeviceSpeechRecognizer()`. The on-device
 * factory is the platform leg's (`AndroidVoiceSttEngine`) and carries the
 * API-33 gate plus the offline-pack story; this flow is the general
 * recognizer path, usable back to minSdk, and says nothing about which
 * engine answers. Do not "upgrade" this file to the on-device factory
 * without a decision: the two factories have different availability,
 * offline, and language-pack behaviour.
 *
 * What this file is: the wrapper plus the pure driver underneath it.
 * Nothing calls this file yet — unwired + JVM-tested by design, the same
 * precedent as `WhisperVadChunker` (PR #52). The driver (`SttFlowDriver`)
 * is pure Kotlin and fully JVM-tested; the `SpeechRecognizer` shim and the
 * `callbackFlow` lifecycle cannot run under local unit tests (the Android
 * framework classes are stubs there), exactly as `AndroidVoiceSttEngine`'s
 * listener is untested at the framework level. Device verification of the
 * wrapper itself is owed on the Moto G.
 *
 * Error messages reuse the existing [sttErrorMessage] — the clip-kept
 * contract is shared, not duplicated. Openclaw's own messages come from
 * string resources; MemoirForge's already exist and are pinned by
 * `SttErrorPolicyTest`.
 */
sealed interface SttFlowEvent {
    data object Ready : SttFlowEvent
    data object Listening : SttFlowEvent
    data object Processing : SttFlowEvent
    data class RmsChanged(val rmsdB: Float) : SttFlowEvent
    data class PartialResult(val text: String) : SttFlowEvent
    /** A committed segment from `onSegmentResults` — openclaw has no equivalent; the platform leg is segmented. */
    data class SegmentResult(val text: String) : SttFlowEvent
    data class Result(
        val text: String,
        val confidence: Float,
        val alternatives: List<String>,
    ) : SttFlowEvent
    data class Error(val error: SttFlowError) : SttFlowEvent
    /** `onEndOfSegmentedSession` fired; the flow closes after this event. */
    data object SessionEnded : SttFlowEvent
}

enum class SttFlowErrorKind {
    /** The session may end cleanly; the recognizer instance is reusable. */
    SOFT,
    /** The recognizer must be destroyed; a fresh instance is needed next start. */
    HARD,
}

data class SttFlowError(
    val code: Int,
    val message: String,
    val kind: SttFlowErrorKind,
)

/**
 * The openclaw soft-vs-hard split, verbatim in shape: only "no match" and
 * "speech timeout" are soft. Everything else — including the busy,
 * network, and language errors — is hard and forces recreation.
 */
fun classifySttFlowError(code: Int): SttFlowErrorKind = when (code) {
    SpeechRecognizer.ERROR_NO_MATCH,
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SttFlowErrorKind.SOFT
    else -> SttFlowErrorKind.HARD
}

/** One error value carrying the code, the clip-kept user message, and the kind. */
fun sttFlowError(code: Int): SttFlowError =
    SttFlowError(code, sttErrorMessage(code), classifySttFlowError(code))

/**
 * Pure driver: translates `RecognitionListener` callbacks — already reduced
 * to plain values — into [SttFlowEvent]s. No Android imports, fully
 * JVM-testable. Each method returns true when the event is terminal and the
 * flow must close after emitting it.
 *
 * - Blank partials/segments are dropped (Expo filters empty partials the
 *   same way); a blank final result becomes a NO_MATCH error, as openclaw
 *   does.
 * - `onRmsChanged` is forwarded on every call, as openclaw does. Expo
 *   throttles volume events by an interval instead; consumers that display
 *   a level meter should throttle, not this driver.
 * - `onError` returns whether the recognizer must be destroyed: true for
 *   hard errors, false for soft ones (openclaw's reuse-the-instance split).
 */
class SttFlowDriver(private val emit: (SttFlowEvent) -> Boolean) {

    fun onReady(): Boolean {
        emit(SttFlowEvent.Ready)
        return false
    }

    fun onBeginningOfSpeech(): Boolean {
        emit(SttFlowEvent.Listening)
        return false
    }

    fun onRmsChanged(rmsdB: Float): Boolean {
        emit(SttFlowEvent.RmsChanged(rmsdB))
        return false
    }

    fun onEndOfSpeech(): Boolean {
        emit(SttFlowEvent.Processing)
        return false
    }

    fun onPartial(text: String): Boolean {
        if (text.isBlank()) return false
        emit(SttFlowEvent.PartialResult(text))
        return false
    }

    fun onSegment(text: String): Boolean {
        if (text.isBlank()) return false
        emit(SttFlowEvent.SegmentResult(text))
        return false
    }

    fun onResult(text: String, confidence: Float, alternatives: List<String>): Boolean {
        if (text.isBlank()) {
            emit(SttFlowEvent.Error(sttFlowError(SpeechRecognizer.ERROR_NO_MATCH)))
        } else {
            emit(SttFlowEvent.Result(text, confidence, alternatives))
        }
        return true
    }

    fun onError(code: Int): Boolean {
        emit(SttFlowEvent.Error(sttFlowError(code)))
        return true
    }

    /** True when the caller must destroy the recognizer after this error. */
    fun mustDestroyAfterError(code: Int): Boolean =
        classifySttFlowError(code) == SttFlowErrorKind.HARD

    fun onEndOfSegmentedSession(): Boolean {
        emit(SttFlowEvent.SessionEnded)
        return true
    }
}

/**
 * The `callbackFlow` wrapper. A fresh recognizer is created on every
 * `startListening` and the previous one destroyed first — openclaw's race
 * avoidance between `awaitClose` cleanup and a new start — with the destroy
 * guarded because the framework can throw `IllegalArgumentException` from
 * `unbindService` (Expo's note, same guard).
 *
 * The factory is injectable so a test double can supply the recognizer on
 * a device test; the default is `createSpeechRecognizer(context)` — the
 * general factory, NOT the on-device one (see the file header).
 */
class SpeechRecognizerFlow(
    private val context: Context,
    private val createRecognizer: (Context) -> SpeechRecognizer =
        { ctx -> SpeechRecognizer.createSpeechRecognizer(ctx) },
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: String? = null,
        silenceTimeoutMs: Long = 2500L,
    ): Flow<SttFlowEvent> = callbackFlow {
        val targetLanguage = language ?: Locale.getDefault().toLanguageTag()

        // Destroy-and-recreate on every start, on the main thread, before
        // anything else touches the recognizer. The factory failure is
        // captured in a variable and handled AFTER the withContext block:
        // a non-local return is prohibited inside withContext (Kotlin:
        // "'return' is prohibited here" — CI compileDebugKotlin, 9 Dec 2026),
        // so the error send + close() + return@callbackFlow must live at
        // the callbackFlow top level, not inside the suspend block.
        var createFailure: Throwable? = null
        withContext(Dispatchers.Main) {
            destroyQuietly(recognizer)
            recognizer = null
            runCatching { recognizer = createRecognizer(context) }
                .onFailure { failure -> createFailure = failure }
        }
        val startFailure = createFailure
        if (startFailure != null) {
            trySend(SttFlowEvent.Error(
                SttFlowError(SpeechRecognizer.ERROR_CLIENT,
                    "Offline speech could not start: ${startFailure.message}. Audio is kept; type its transcript.",
                    SttFlowErrorKind.HARD)))
            close()
            return@callbackFlow
        }
        val current = recognizer
        if (current == null) {
            trySend(SttFlowEvent.Error(sttFlowError(SpeechRecognizer.ERROR_CLIENT)))
            close()
            return@callbackFlow
        }

        val driver = SttFlowDriver { event -> trySend(event).isSuccess }
        current.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { driver.onReady() }
            override fun onBeginningOfSpeech() { driver.onBeginningOfSpeech() }
            override fun onRmsChanged(rmsdB: Float) { driver.onRmsChanged(rmsdB) }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { driver.onEndOfSpeech() }
            override fun onError(error: Int) {
                driver.onError(error)
                if (driver.mustDestroyAfterError(error)) destroy()
                close()
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                if (!matches.isNullOrEmpty()) {
                    driver.onResult(matches[0], confidence?.getOrNull(0) ?: 0f, matches.drop(1))
                } else {
                    driver.onResult("", 0f, emptyList())
                }
                close()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) driver.onPartial(matches[0])
            }
            override fun onSegmentResults(segmentResults: Bundle) {
                val matches = segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) driver.onSegment(matches[0])
            }
            override fun onEndOfSegmentedSession() {
                driver.onEndOfSegmentedSession()
                close()
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLanguage)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLanguage)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceTimeoutMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceTimeoutMs)
            // Openclaw's hidden/unofficial extra to enforce a minimum
            // length where the recognizer honours it; harmless where not.
            putExtra("android.speech.extras.SPEECH_INPUT_MINIMUM_LENGTH_MILLIS", silenceTimeoutMs)
        }

        withContext(Dispatchers.Main) {
            runCatching { current.startListening(intent) }.onFailure { failure ->
                trySend(SttFlowEvent.Error(
                    SttFlowError(SpeechRecognizer.ERROR_CLIENT,
                        "Offline speech could not start: ${failure.message}. Audio is kept; type its transcript.",
                        SttFlowErrorKind.HARD)))
                close()
            }
        }

        awaitClose {
            // Cleanup must survive the producer scope's cancellation, so it
            // runs on GlobalScope like openclaw's — not on the flow's scope.
            @OptIn(DelicateCoroutinesApi::class)
            GlobalScope.launch(Dispatchers.Main) {
                runCatching { current.cancel() }
                destroyQuietly(current)
            }
            recognizer = null
        }
    }

    /**
     * No-op by design: flow cancellation triggers cleanup in `awaitClose`.
     * Kept so callers migrating from a listener API have the call to make.
     */
    fun stopListening() = Unit

    /** Destroys the current recognizer, if any. Safe to call repeatedly. */
    @OptIn(DelicateCoroutinesApi::class)
    fun destroy() {
        val current = recognizer
        recognizer = null
        GlobalScope.launch(Dispatchers.Main) { destroyQuietly(current) }
    }

    private fun destroyQuietly(target: SpeechRecognizer?) {
        runCatching { target?.destroy() }
    }
}
