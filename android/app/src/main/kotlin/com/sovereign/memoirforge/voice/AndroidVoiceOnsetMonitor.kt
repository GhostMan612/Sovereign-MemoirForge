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

// Frames (~0.5 s at 512 samples / 16 kHz) spent measuring the ambient noise
// floor at start; they never fire the gate (m-02).
private const val ONSET_CALIBRATION_FRAMES = 16

class AndroidVoiceOnsetMonitor(private val context: Context, private val scope: CoroutineScope) : VoiceOnsetMonitor {
    private var input: AudioRecord? = null
    private var echo: AcousticEchoCanceler? = null
    private var job: Job? = null
    private var generation = 0L
    private val main = Handler(Looper.getMainLooper())

    /**
     * m-02: reports its outcome instead of silently no-op-ing. Returns false
     * when AEC is unavailable or the microphone permission is missing, so
     * the controller can say "Barge-in unavailable on this device" instead
     * of leaving hands-free barge-in silently dead. There is deliberately no
     * non-AEC fallback: without echo cancellation the TTS readback itself
     * would trip the energy gate, so barge-in is disabled explicitly rather
     * than made unreliable (a non-AEC fallback gated well above TTS level
     * is Glenn's call if hands-free ever needs to work on AEC-less devices).
     */
    override fun start(onVoice: () -> Unit): Boolean {
        stop()
        if (!AcousticEchoCanceler.isAvailable() ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        val token = generation
        return try {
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
                var noisePeak = 0.0
                var calibrationFrames = 0
                var gate: OnsetRmsGate? = null
                try {
                    while (isActive) {
                        val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                        if (count <= 0) break
                        val rms = OnsetRmsGate.rms(samples, count)
                        val activeGate = gate
                        if (activeGate == null) {
                            noisePeak = maxOf(noisePeak, rms)
                            if (++calibrationFrames >= ONSET_CALIBRATION_FRAMES) {
                                gate = OnsetRmsGate(OnsetThreshold.calibrate(noisePeak))
                            }
                        } else if (activeGate.sample(rms)) {
                            main.post { if (generation == token) onVoice() }
                            break
                        }
                    }
                } catch (_: IllegalStateException) {
                    Unit
                }
            }
            true
        } catch (_: Exception) {
            stop()
            false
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
