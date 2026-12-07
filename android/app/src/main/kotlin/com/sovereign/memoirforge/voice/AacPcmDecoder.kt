// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Decodes a vault clip to 16 kHz mono PCM16. The decoder is the seam the STT
 * engine (and its tests) program against: a fake can stand in for
 * [AacPcmDecoder] without touching MediaCodec. A fun interface so tests can
 * supply a fake decoder as a lambda.
 */
fun interface AudioClipDecoder {
    suspend fun decode(filesDirectory: File, path: String, output: OutputStream)
}

object AacPcmDecoder : AudioClipDecoder {
    override suspend fun decode(filesDirectory: File, path: String, output: OutputStream) {
        // m-08: confine before any framework call — setDataSource must never
        // see a path outside the vault audio dir.
        AudioVaultPolicy.requireVaultClip(AudioVaultPolicy.vaultAudioDir(filesDirectory), path)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            check(format.getInteger(MediaFormat.KEY_SAMPLE_RATE) == 16_000 &&
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1) { "The vault clip must be 16 kHz mono." }
            val decoder = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            var inputEnded = false
            var outputEnded = false
            val info = MediaCodec.BufferInfo()
            while (!outputEnded) {
                currentCoroutineContext().ensureActive()
                if (!inputEnded) {
                    // m-05: 1 ms dequeue timeouts (was 10 ms), with an
                    // ensureActive check after every dequeue return as well
                    // as at the loop top, so a cancelled decode unwinds
                    // within one dequeue slice instead of lingering behind
                    // a blocking call.
                    val index = decoder.dequeueInputBuffer(1_000)
                    currentCoroutineContext().ensureActive()
                    if (index >= 0) {
                        val buffer = checkNotNull(decoder.getInputBuffer(index))
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = decoder.dequeueOutputBuffer(info, 1_000)
                currentCoroutineContext().ensureActive()
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val decoded = decoder.outputFormat
                    check(decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE) == 16_000 &&
                        decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1)
                    check(!decoded.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                        decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT)
                } else if (index >= 0) {
                    val buffer = checkNotNull(decoder.getOutputBuffer(index))
                    if (info.size > 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        buffer.get(bytes)
                        output.write(bytes)
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    decoder.releaseOutputBuffer(index, false)
                }
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}
