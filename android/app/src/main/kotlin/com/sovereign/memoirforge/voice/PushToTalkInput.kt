// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class PushToTalkInput(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var finished = true
    private var generation = 0L

    val available: Boolean get() = Build.VERSION.SDK_INT >= 31 &&
        SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun start() {
        cancel()
        if (Build.VERSION.SDK_INT < 31 || !available) {
            onError("On-device speech recognition is unavailable. Use text input; no cloud recognizer will be used.")
            return
        }
        finished = false
        val activeGeneration = generation
        try {
            val input = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer = input
            input.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onPartialResults(results: Bundle?) {
                    if (!finished && generation == activeGeneration)
                        onPartial(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
                }
                override fun onResults(results: Bundle?) {
                    if (finished || generation != activeGeneration) return
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    release()
                    if (text.isNullOrBlank()) onError("No speech was recognized. Your text draft is still available.")
                    else onFinal(text)
                }
                override fun onError(error: Int) {
                    if (finished || generation != activeGeneration) return
                    release()
                    onError("On-device recognition stopped (code $error). Use text input or check the device's offline language pack.")
                }
            })
            input.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            })
        } catch (failure: Exception) {
            release()
            onError(failure.message ?: "Cannot start on-device speech input")
        }
    }

    fun stop() { recognizer?.stopListening() }

    fun cancel() {
        generation++
        finished = true
        recognizer?.cancel()
        release()
    }

    private fun release() {
        finished = true
        recognizer?.destroy()
        recognizer = null
    }
}
