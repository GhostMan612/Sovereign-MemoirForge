// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

/**
 * Hand-rolled VAD chunker for the future Whisper STT feed (m-07 pre-work).
 *
 * Pure Kotlin, no framework, no threads: 16 kHz mono PCM16 in, timestamped
 * float32 speech segments out. Nothing calls this yet — the Whisper engine
 * itself is gated on decision D8, and the M-02 PCM-capture prerequisite is
 * still open — so this is the chunking half of the m-07 gap, built and
 * JVM-tested ahead of the engine, exactly as the R-1 multimedia pass
 * blessed ("a trim step over decoded PCM is VM-writable and JVM-testable
 * now; it only becomes load-bearing once D8 lands").
 *
 * What is copied here, and from where (both permissive, attribution kept):
 * - The segmentation parameter sheet is Scribus SC-3 (Apache-2.0,
 *   tcsenpai/scribus-android, main 7bf25c9, read live 8 Dec 2026):
 *   `Transcriber.kt` wires Silero VAD with `minSilenceDuration = 0.4 s`,
 *   `minSpeechDuration = 0.25 s`, `maxSpeechDuration = 25 s`
 *   (`data/Settings.kt`: `vadThreshold = 0.5f`, `minSilenceSec = 0.4f`,
 *   `maxSegmentSec = 25f`), 512-sample windows at 16 kHz. The thresholds
 *   themselves do not transfer — Silero's 0.5 is a speech probability,
 *   not an energy level — so the voice decision reuses MemoirForge's own
 *   calibrated RMS gate (`OnsetRmsGate`, threshold 2200.0 by default)
 *   while the timing constants are Scribus's, verbatim.
 * - `normalizeBoostOnly` is Scribus's `Transcriber.normalize`, behaviour
 *   verbatim (peak toward 0.95f, boost only, capped at 8x), lifted from a
 *   private method to a top-level function so the future `WhisperSttEngine`
 *   can apply it per segment.
 * - The PCM16-to-float conversion is whisper.cpp W-7 (MIT, ggml-org/whisper.cpp):
 *   `short / 32767f`, as in the Android sample's `RiffWaveHelper`
 *   decode. (Scribus's VAD+ASR demo uses `/ 32768.0f`; whisper.cpp's own
 *   sample uses 32767f, and the segments here feed whisper.cpp, so the
 *   whisper convention wins. -32768 therefore maps to -1.00003f, exactly
 *   as upstream.)
 * - The structured-segment shape (start/end timestamps + samples, no
 *   string assembly) follows the Java fork's `WhisperSegment` bean
 *   (pass-2 §2A: `examples/whisper.android.java`, MIT), preferred over
 *   the Kotlin sample's `"[t0 --> t1]: text"` strings so timestamps stay
 *   typed for scene alignment.
 *
 * Deliberately NOT copied: Scribus's VAD itself (Silero inside sherpa-onnx —
 * adopting it means adopting the §2F engine, Glenn's call, SH-6), the
 * recorder (SC-1 is the M-02 template, also Glenn's call), and any
 * streaming/partial-result machinery (the file-based `WhisperSttEngine`
 * fits the existing clip-based `VoiceSttEngine` contract; W-9).
 */

/** One speech segment: float32 mono samples at 16 kHz with typed timestamps. */
data class WhisperSegment(
    val startMs: Long,
    val endMs: Long,
    val samples: FloatArray
)

/** PCM16 shorts to whisper.cpp's float32 mono input: `short / 32767f` (W-7). */
fun pcm16ToFloat(samples: ShortArray): FloatArray =
    FloatArray(samples.size) { i -> samples[i] / 32767f }

/**
 * Peak-normalizes a speech segment toward -0.4 dBFS, boost only, capped at
 * 8x, in place (Scribus `Transcriber.normalize`, verbatim behaviour).
 * Skipped when the peak is already loud (>= 0.9f) or effectively silent
 * (< 1e-3f): never attenuates, never amplifies noise.
 */
fun normalizeBoostOnly(x: FloatArray) {
    var peak = 0f
    for (v in x) {
        val a = kotlin.math.abs(v)
        if (a > peak) peak = a
    }
    if (peak < 1e-3f || peak >= 0.9f) return
    val g = minOf(0.95f / peak, 8f)
    for (i in x.indices) x[i] *= g
}

/**
 * Energy-gate chunker: splits a 16 kHz mono PCM16 clip into speech segments,
 * trimming leading/trailing silence and excluding dead air from the model
 * input (the m-07 anti-hallucination requirement: never feed silence to
 * Whisper — the spec's "Thank you for watching" case).
 *
 * A segment starts at the first voiced frame and ends when silence holds
 * for [minSilenceMs] or the segment reaches [maxSegmentMs] (Scribus SC-3:
 * 400 ms / 25 s). A voiced run shorter than [minSpeechMs] (250 ms) is
 * discarded as a click or blip. Silence shorter than [minSilenceMs] inside
 * a segment is kept — it is a pause, not a boundary. A trailing partial
 * frame (< [frameSamples] samples) is dropped and documented as such.
 */
class WhisperVadChunker(
    private val sampleRate: Int = SAMPLE_RATE_HZ,
    private val frameSamples: Int = FRAME_SAMPLES,
    private val minSilenceMs: Int = MIN_SILENCE_MS,
    private val minSpeechMs: Int = MIN_SPEECH_MS,
    private val maxSegmentMs: Int = MAX_SEGMENT_MS,
    private val rmsThreshold: Double = OnsetRmsGate.DEFAULT_THRESHOLD
) {
    companion object {
        const val SAMPLE_RATE_HZ = 16000
        /** 512-sample (32 ms) windows — Scribus's VAD windowSize, and the onset monitor's frame. */
        const val FRAME_SAMPLES = 512
        /** Scribus `minSilenceSec = 0.4f`. */
        const val MIN_SILENCE_MS = 400
        /** Scribus `minSpeechDuration = 0.25f`. */
        const val MIN_SPEECH_MS = 250
        /** Scribus `maxSegmentSec = 25f`. */
        const val MAX_SEGMENT_MS = 25000
    }

    private val frameMs: Int = 1000 * frameSamples / sampleRate
    private val minSilenceFrames: Int = (minSilenceMs + frameMs - 1) / frameMs
    private val minSpeechFrames: Int = (minSpeechMs + frameMs - 1) / frameMs
    private val maxSegmentFrames: Int = maxSegmentMs / frameMs

    fun chunk(samples: ShortArray): List<WhisperSegment> {
        val frameCount = samples.size / frameSamples
        val out = ArrayList<WhisperSegment>()
        var segmentStart: Int? = null
        var voicedFrames = 0
        var silenceRun = 0

        fun close(endFrameExclusive: Int) {
            val start = segmentStart ?: return
            if (voicedFrames >= minSpeechFrames) {
                val firstSample = start * frameSamples
                val lastSample = endFrameExclusive * frameSamples
                out += WhisperSegment(
                    startMs = start.toLong() * frameMs,
                    endMs = endFrameExclusive.toLong() * frameMs,
                    samples = pcm16ToFloat(samples.copyOfRange(firstSample, lastSample))
                )
            }
            segmentStart = null
            voicedFrames = 0
            silenceRun = 0
        }

        for (frame in 0 until frameCount) {
            val offset = frame * frameSamples
            val rms = OnsetRmsGate.rms(samples.copyOfRange(offset, offset + frameSamples), frameSamples)
            if (rms > rmsThreshold) {
                if (segmentStart == null) segmentStart = frame
                voicedFrames++
                silenceRun = 0
                if (frame - segmentStart!! + 1 >= maxSegmentFrames) close(frame + 1)
            } else if (segmentStart != null) {
                silenceRun++
                if (silenceRun >= minSilenceFrames) close(frame + 1 - silenceRun)
            }
        }
        // End of input: trim any trailing silence run that never reached
        // min-silence, so a clip ending in dead air does not pad the segment.
        if (segmentStart != null) close(frameCount - silenceRun)
        return out
    }
}
