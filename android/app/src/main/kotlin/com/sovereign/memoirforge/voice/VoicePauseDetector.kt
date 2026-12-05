// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

enum class CaptureDecision { CONTINUE, FINISH, NO_SPEECH }

class VoicePauseDetector(
    private val startedAtMs: Long,
    private val threshold: Int = 600,
    private val silenceMs: Long = 1300,
    private val noSpeechMs: Long = 10_000,
    private val maxTurnMs: Long = 60_000
) {
    private var voiceSamples = 0
    private var lastVoiceMs: Long? = null
    fun sample(amplitude: Int, nowMs: Long): CaptureDecision {
        if (amplitude >= threshold) {
            voiceSamples++
            if (voiceSamples >= 2) lastVoiceMs = nowMs
        } else voiceSamples = 0
        val last = lastVoiceMs
        return when {
            nowMs - startedAtMs >= maxTurnMs -> if (last != null) CaptureDecision.FINISH else CaptureDecision.NO_SPEECH
            last != null && nowMs - last >= silenceMs -> CaptureDecision.FINISH
            last == null && nowMs - startedAtMs >= noSpeechMs -> CaptureDecision.NO_SPEECH
            else -> CaptureDecision.CONTINUE
        }
    }
}
