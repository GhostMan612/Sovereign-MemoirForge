// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class AndroidVoiceOnsetMonitor(private val context: Context, private val scope: CoroutineScope) : VoiceOnsetMonitor {
    private var input: AudioRecord? = null
    private var echo: AcousticEchoCanceler? = null
    private var job: Job? = null
    private var generation = 0L
    private val main = Handler(Looper.getMainLooper())

    override fun start(onVoice: () -> Unit) {
        stop()
        if (!AcousticEchoCanceler.isAvailable() ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val token = generation
        try {
            val minimum = AudioRecord.getMinBufferSize(16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(minimum > 0)
            val recorder = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(16_000)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(minimum, 4096)).build()
            input = recorder
            check(recorder.state == AudioRecord.STATE_INITIALIZED)
            val cancellation = AcousticEchoCanceler.create(recorder.audioSessionId)
            echo = cancellation
            check(cancellation != null && cancellation.setEnabled(true) == 0)
            recorder.startRecording()
            job = scope.launch(Dispatchers.IO) {
                val samples = ShortArray(512)
                var voiced = 0
                try {
                    while (isActive) {
                        val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                        if (count <= 0) break
                        val rms = kotlin.math.sqrt((0 until count).sumOf { samples[it].toDouble() * samples[it] } / count)
                        voiced = if (rms > 2200) voiced + 1 else 0
                        if (voiced >= 4) {
                            main.post { if (generation == token) onVoice() }
                            break
                        }
                    }
                } catch (_: IllegalStateException) {
                    Unit
                }
            }
        } catch (_: Exception) {
            stop()
        }
    }

    override fun stop() {
        generation++
        job?.cancel()
        job = null
        val current = input
        input = null
        runCatching { current?.stop() }
        runCatching { echo?.release() }
        echo = null
        runCatching { current?.release() }
    }
}
