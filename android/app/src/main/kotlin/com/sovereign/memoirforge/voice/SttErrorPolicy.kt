// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.speech.SpeechRecognizer

/**
 * M-08 / m-06: the STT error-code → user-message mapping, extracted from
 * AndroidVoiceSttEngine so the user-facing strings are pinned by JVM tests.
 * Every message keeps the clip-kept contract: a recognition failure never
 * implies the audio is gone.
 */
fun sttErrorMessage(code: Int): String = when (code) {
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
        "Offline speech timed out waiting for the recognizer. Audio is kept; type its transcript or retry."
    SpeechRecognizer.ERROR_NETWORK ->
        "Offline speech could not reach the on-device recognizer. Audio is kept; type its transcript."
    SpeechRecognizer.ERROR_AUDIO ->
        "The microphone feed failed during transcription. Audio is kept; type its transcript."
    SpeechRecognizer.ERROR_SERVER ->
        "The on-device recognizer returned a server error. Audio is kept; type its transcript or retry."
    SpeechRecognizer.ERROR_CLIENT ->
        "The speech request was rejected by the recognizer. Audio is kept; type its transcript."
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
        "No speech was detected in the clip. Audio is kept; type its transcript."
    SpeechRecognizer.ERROR_NO_MATCH ->
        "No transcript was recognized. Audio is kept; type the transcript."
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
        "The recognizer is busy. Audio is kept; retry in a moment."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
        "Microphone permission is unavailable. Audio is kept; type its transcript."
    SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
        "The recognizer is rate-limited. Audio is kept; retry in a moment."
    SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
        "The on-device recognizer disconnected. Audio is kept; type its transcript or retry."
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
        "This language is not supported for offline speech. Audio is kept; type its transcript."
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
        "The offline language pack is unavailable. Audio is kept; type its transcript or check the offline pack."
    SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT ->
        "Android could not check offline speech support. Audio is kept; type its transcript."
    else ->
        "Offline speech stopped (code $code). Audio is kept; type its transcript or check the offline language pack."
}

/**
 * m-06: the single automatic retry for a busy recognizer. One retry only —
 * a second busy error surfaces instead of looping forever against a
 * recognizer that will not free up.
 */
class SttBusyRetry {
    private var retried = false

    fun shouldRetry(code: Int): Boolean {
        if (code != SpeechRecognizer.ERROR_RECOGNIZER_BUSY || retried) return false
        retried = true
        return true
    }
}
