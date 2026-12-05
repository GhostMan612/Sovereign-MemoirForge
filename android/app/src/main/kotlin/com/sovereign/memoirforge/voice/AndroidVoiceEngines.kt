// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.ModelDownloadListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.*

internal class AndroidSpeechFocus(context: Context, private val onLoss: () -> Unit) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setOnAudioFocusChangeListener({ change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) onLoss()
        }, Handler(Looper.getMainLooper()))
        .build()

    fun acquire() = manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    fun release() { manager.abandonAudioFocusRequest(request) }
}

class AndroidVoiceSttEngine(
    private val context: Context,
    private val scope: CoroutineScope
) : VoiceSttEngine {
    private var recognizer: SpeechRecognizer? = null
    private var generation = 0L
    private var reader: ParcelFileDescriptor? = null
    private var writer: ParcelFileDescriptor? = null
    private var decoding: Job? = null
    private val main = Handler(Looper.getMainLooper())

    val available: Boolean get() = Build.VERSION.SDK_INT >= 33 &&
        SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    override suspend fun startListening(
        onPartial: (String) -> Unit, onFinal: (String) -> Unit, clip: AudioClip?, onError: (String) -> Unit
    ) = withContext(Dispatchers.Main.immediate) {
        cancelImmediately()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            throw SecurityException("Microphone permission is unavailable. Use text input.")
        if (Build.VERSION.SDK_INT < 33 || !available)
            error("Offline recorded-audio recognition is unavailable. Your clip is kept; type its transcript to save it.")
        val source = requireNotNull(clip) { "An archived recording is required for voice transcription." }
        val token = generation
        val pipe = ParcelFileDescriptor.createPipe()
        reader = pipe[0]
        writer = pipe[1]
        val input = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = input
        val segments = SegmentedTranscript()
        fun complete(text: String) {
            if (generation != token) return
            cancelImmediately()
            if (text.isBlank()) onError("No transcript was recognized. Audio is kept; type the transcript.")
            else onFinal(text)
        }
        input.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            override fun onPartialResults(partialResults: android.os.Bundle?) {
                if (generation == token) onPartial(partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
            }
            override fun onResults(results: android.os.Bundle?) {
                if (generation != token) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                complete(text.ifBlank { segments.finalText() })
            }
            override fun onSegmentResults(segmentResults: android.os.Bundle) {
                if (generation != token) return
                segments.addSegment(segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty())
            }
            override fun onEndOfSegmentedSession() { complete(segments.finalText()) }
            override fun onError(error: Int) {
                if (generation != token) return
                cancelImmediately()
                onError("Offline speech stopped (code $error). Audio is kept; type its transcript or check the offline language pack.")
            }
        })
        input.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLanguage(Locale.getDefault()))
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
            putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000)
        })
        decoding = scope.launch(Dispatchers.IO) {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { output ->
                    AacPcmDecoder.decode(source.audioPath, output)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                main.post {
                    if (generation == token) {
                        cancelImmediately()
                        onError("Cannot transcribe the saved clip: ${failure.message}. Audio is kept.")
                    }
                }
            }
        }
    }

    override suspend fun stopListening() = withContext(Dispatchers.Main.immediate) { cancelImmediately() }

    fun prepareOffline(onStatus: (String) -> Unit) {
        cancelImmediately()
        if (Build.VERSION.SDK_INT < 33 || !available) {
            onStatus("On-device speech setup is unavailable. Recording and typed transcription still work.")
            return
        }
        val token = generation
        val language = recognitionLanguage(Locale.getDefault())
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        val setup = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = setup
        onStatus("Checking the on-device speech pack for $language…")
        setup.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                if (generation != token) return
                if (recognitionSupport.installedOnDeviceLanguages.any { it.equals(language, ignoreCase = true) }) {
                    cancelImmediately()
                    onStatus("Offline $language is installed. Retry the saved clip's transcript.")
                    return
                }
                onStatus("Requesting the offline $language pack from Android's speech provider…")
                if (Build.VERSION.SDK_INT >= 34) {
                    setup.triggerModelDownload(intent, context.mainExecutor, object : ModelDownloadListener {
                        override fun onProgress(completedPercent: Int) {
                            if (generation == token) onStatus("Offline speech pack: $completedPercent%")
                        }
                        override fun onSuccess() {
                            if (generation != token) return
                            cancelImmediately()
                            onStatus("Offline $language is ready. Retry the saved clip's transcript.")
                        }
                        override fun onScheduled() {
                            if (generation != token) return
                            cancelImmediately()
                            onStatus("Android scheduled the offline pack. Retry when its download completes.")
                        }
                        override fun onError(error: Int) {
                            if (generation != token) return
                            cancelImmediately()
                            onStatus("Offline pack setup stopped (code $error). Audio is kept; typed transcription remains available.")
                        }
                    })
                } else {
                    setup.triggerModelDownload(intent)
                    cancelImmediately()
                    onStatus("Android was asked to download $language. Retry after the offline pack finishes.")
                }
            }
            override fun onError(error: Int) {
                if (generation != token) return
                cancelImmediately()
                onStatus("Android could not check the offline pack (code $error). Audio is kept.")
            }
        })
    }

    override fun cancelImmediately() {
        generation++
        decoding?.cancel()
        decoding = null
        runCatching { reader?.close() }
        runCatching { writer?.close() }
        reader = null
        writer = null
        val current = recognizer
        recognizer = null
        runCatching { current?.cancel() }
        runCatching { current?.destroy() }
    }
}

fun recognitionLanguage(locale: Locale): String = locale.stripExtensions().toLanguageTag()

class AndroidVoiceTtsEngine(private val context: Context) : VoiceTtsEngine {
    private val main = Handler(Looper.getMainLooper())
    private val focus = AndroidSpeechFocus(context) { failCurrent("Speech audio focus was lost.") }
    private var tts: TextToSpeech? = null
    private var ready: CompletableDeferred<Unit>? = null
    private var generation = 0L
    private var activeId: String? = null
    private val chunks = ArrayDeque<String>()
    private var completion: (() -> Unit)? = null
    var onError: (String) -> Unit = {}

    override suspend fun speak(text: String, onFinished: () -> Unit) = withContext(Dispatchers.Main.immediate) {
        interruptImmediately()
        require(text.isNotBlank())
        val token = generation
        withTimeout(15_000) { initialize().await() }
        ensureActive()
        if (token != generation) return@withContext
        val engine = checkNotNull(tts)
        val local = engine.voices?.filter { !it.isNetworkConnectionRequired }
            ?.firstOrNull { it.locale.language == Locale.getDefault().language }
            ?: engine.voices?.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language == "en" }
            ?: error("No offline TTS voice is installed. The response remains on screen.")
        check(engine.setVoice(local) == TextToSpeech.SUCCESS) { "Cannot select the offline TTS voice." }
        check(focus.acquire()) { "Speech audio focus was not granted." }
        chunks.addAll(echoChunks(text, EchoMode.RAW).map { it.spokenText })
        completion = onFinished
        nextChunk(token)
    }

    private fun initialize(): CompletableDeferred<Unit> {
        ready?.let { return it }
        val result = CompletableDeferred<Unit>()
        ready = result
        val engine = TextToSpeech(context) { status ->
            main.post {
                if (status == TextToSpeech.SUCCESS) result.complete(Unit)
                else result.completeExceptionally(IllegalStateException("Offline text-to-speech could not initialize."))
            }
        }
        tts = engine
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                main.post { if (activeId == utteranceId) nextChunk(generation) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { if (activeId == utteranceId) failCurrent("Offline speech playback failed.") }
            }
        })
        return result
    }

    private fun nextChunk(token: Long) {
        if (token != generation) return
        if (chunks.isEmpty()) {
            val callback = completion
            completion = null
            activeId = null
            focus.release()
            callback?.invoke()
            return
        }
        activeId = "$token:${System.nanoTime()}"
        val engine = tts ?: return
        if (engine.speak(chunks.removeFirst(), TextToSpeech.QUEUE_FLUSH, null, activeId) == TextToSpeech.ERROR)
            failCurrent("Offline speech playback failed.")
    }

    private fun failCurrent(message: String) {
        interruptImmediately()
        onError(message)
    }

    override fun interruptImmediately() {
        generation++
        activeId = null
        completion = null
        chunks.clear()
        runCatching { tts?.stop() }
        focus.release()
    }

    fun shutdown() {
        interruptImmediately()
        tts?.shutdown()
        tts = null
        ready?.cancel()
        ready = null
    }
}
