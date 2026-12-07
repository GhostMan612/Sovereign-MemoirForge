// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.ParcelFileDescriptor
import android.speech.RecognizerIntent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device tests for the real voice engines (M-08). These run on a device or
 * emulator (Glenn's laptop / Moto G) — CI runs JVM tests only, so they are
 * not part of the CI gate; run them with
 * `./gradlew connectedDebugAndroidTest`. The connectedDebugAndroidTest CI
 * step is workflow-scope, so it is specced here, not added: until CI runs
 * it, these tests are a laptop/device leg, not a gate.
 *
 * The STT leg asserts a transcript or the "audio is kept" error — never a
 * crash — whether or not the emulator has an on-device recognizer: when
 * on-device recognition is unavailable the engine reports that and the clip
 * is kept, which is the contract under test.
 */
@RunWith(AndroidJUnit4::class)
class VoiceEnginesDeviceTest {
    private lateinit var context: Context
    private lateinit var filesDir: File
    private lateinit var audioDir: File

    @Before fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        filesDir = File(context.filesDir, "voice-engines-device-test").also { it.mkdirs() }
        audioDir = File(filesDir, "memoir_vault/audio").also { it.mkdirs() }
    }

    @After fun tearDown() {
        filesDir.deleteRecursively()
    }

    /** Encodes a 440 Hz tone to a real .m4a clip with MediaCodec + MediaMuxer. */
    private fun writeAacClip(file: File, sampleRate: Int, seconds: Int = 1) {
        val totalSamples = sampleRate * seconds
        val pcm = ShortArray(totalSamples) { i ->
            (8000 * sin(2 * PI * 440 * i / sampleRate)).toInt().toShort()
        }
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 32_000)
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        var trackIndex = -1
        var muxerStarted = false
        var fed = 0
        val info = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false
        val chunk = 1024
        while (!outputEnded) {
            if (!inputEnded) {
                val index = codec.dequeueInputBuffer(10_000)
                if (index >= 0) {
                    val buffer = checkNotNull(codec.getInputBuffer(index))
                    buffer.clear()
                    val n = minOf(chunk, totalSamples - fed)
                    if (n <= 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        for (i in 0 until n) buffer.putShort(pcm[fed + i])
                        codec.queueInputBuffer(index, 0, n * 2, fed * 1_000_000L / sampleRate, 0)
                        fed += n
                    }
                }
            }
            val index = codec.dequeueOutputBuffer(info, 10_000)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                }
                index >= 0 -> {
                    val buffer = checkNotNull(codec.getOutputBuffer(index))
                    if (info.size > 0 && muxerStarted) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(trackIndex, buffer, info)
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(index, false)
                }
            }
        }
        codec.stop()
        codec.release()
        muxer.stop()
        muxer.release()
    }

    @Test fun decoderDecodesLegit16kHzClipToPcm() {
        val clip = File(audioDir, "session_1_1.m4a")
        writeAacClip(clip, 16_000, seconds = 1)
        val out = ByteArrayOutputStream()
        runBlocking { AacPcmDecoder.decode(filesDir, clip.absolutePath, out) }
        assertTrue(out.size() > 0)
    }

    @Test fun decoderRejectsNon16kHzClipWithThePreconditionError() {
        val clip = File(audioDir, "session_1_2.m4a")
        writeAacClip(clip, 8_000, seconds = 1)
        val failure = runCatching {
            runBlocking { AacPcmDecoder.decode(filesDir, clip.absolutePath, ByteArrayOutputStream()) }
        }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure?.message?.contains("16 kHz mono") == true)
    }

    @Test fun decoderRejectsAPathOutsideTheVaultDir() {
        val outside = File(filesDir, "outside.m4a")
        writeAacClip(outside, 16_000, seconds = 1)
        val failure = runCatching {
            runBlocking { AacPcmDecoder.decode(filesDir, outside.absolutePath, ByteArrayOutputStream()) }
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun sttIntentCarriesBooleanTrueForSegmentedSession() {
        val pipe = ParcelFileDescriptor.createPipe()
        try {
            val intent = sttRecognitionIntent("en-US", pipe[0])
            assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, false))
            assertNull(intent.getStringExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION))
        } finally {
            runCatching { pipe[0].close() }
            runCatching { pipe[1].close() }
        }
    }

    @Test fun sttOnSyntheticClipYieldsATranscriptOrTheKeptAudioErrorNeverACrash() {
        val clip = File(audioDir, "session_1_1.m4a")
        writeAacClip(clip, 16_000, seconds = 2)
        val engine = AndroidVoiceSttEngine(context, CoroutineScope(Dispatchers.Main))
        val outcome = AtomicReference<String?>(null)
        val done = CountDownLatch(1)
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch {
            try {
                engine.startListening(
                    onPartial = {},
                    onFinal = { outcome.set("final:$it"); done.countDown() },
                    clip = AudioClip(1, clip.absolutePath, 0, 2000),
                    onError = { outcome.set("error:$it"); done.countDown() }
                )
            } catch (failure: Exception) {
                outcome.set("thrown:${failure.message}")
                done.countDown()
            }
        }
        assertTrue("STT produced no outcome within 60 s", done.await(60, TimeUnit.SECONDS))
        InstrumentationRegistry.getInstrumentation().runOnMainSync { engine.cancelImmediately() }
        scope.cancel()
        val result = outcome.get().orEmpty()
        assertTrue("Unexpected STT outcome: $result",
            result.startsWith("final:") || result.contains("kept") || result.contains("unavailable"))
    }

    @Test fun ttsSpeakThenInterruptNeverCallsCompletion() {
        val engine = AndroidVoiceTtsEngine(context)
        val finished = AtomicReference(false)
        val scope = CoroutineScope(Dispatchers.Main)
        scope.launch {
            try {
                engine.speak("Hello world, this is a readback test.") { finished.set(true) }
            } catch (_: Exception) {
                // No TTS engine on this device: speak throws, completion
                // still never fires — the assertion below still holds.
            }
        }
        // Give the utterance a moment to start, then interrupt on the main
        // thread, as production does (the engine's generation counter is
        // main-thread state).
        Thread.sleep(3000)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { engine.interruptImmediately() }
        Thread.sleep(2000)
        scope.cancel()
        assertFalse("Completion fired after interruptImmediately", finished.get())
    }

    @Test fun playerDoublePlayStopsTheFirstClip() {
        val first = File(audioDir, "session_1_1.m4a")
        val second = File(audioDir, "session_1_2.m4a")
        writeAacClip(first, 16_000, seconds = 5)
        writeAacClip(second, 16_000, seconds = 5)
        val player = AudioVaultPlayer(context)
        try {
            var firstError: String? = null
            var secondError: String? = null
            player.play(first.absolutePath) { firstError = it }
            player.play(second.absolutePath) { secondError = it }
            // Wait for the second clip to become the playing one.
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline && player.playingPath.value != second.absolutePath) {
                Thread.sleep(100)
            }
            assertNull(firstError)
            assertNull(secondError)
            assertEquals(second.absolutePath, player.playingPath.value)
        } finally {
            player.stop()
        }
        assertNull(player.playingPath.value)
    }
}
