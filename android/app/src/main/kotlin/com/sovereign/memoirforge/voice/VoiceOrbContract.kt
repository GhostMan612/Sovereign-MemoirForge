// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

enum class OrbState {
    IDLE,
    LISTENING,
    EVALUATING,
    SPEAKING,
    DISTILL
}

enum class EchoMode {
    RAW,
    POLISHED
}

enum class OrbAudioCue {
    MIC_LISTEN_START,
    SPOKEN_PROBE_START,
    SCENE_SAVED
}

data class ExtractedEntity(
    val type: String,
    val realName: String,
    val mentionedYear: Int? = null,
    val mentionedAge: Int? = null
)

sealed interface InterviewerAction {
    data object ListenMore : InterviewerAction

    data class Probe(
        val spokenQuestion: String,
        val targetGap: String
    ) : InterviewerAction

    data class EchoBack(
        val mode: EchoMode,
        val spokenText: String
    ) : InterviewerAction

    data class LogMetadata(
        val entities: List<ExtractedEntity>,
        val newOpenLoop: String?
    ) : InterviewerAction

    data class FlagContradiction(
        val spokenQuestion: String,
        val entityName: String,
        val priorYear: Int,
        val newYear: Int
    ) : InterviewerAction
}

interface VoiceSttEngine {
    suspend fun startListening(
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        clip: AudioClip? = null,
        onError: (String) -> Unit = {}
    )
    suspend fun stopListening()
    fun cancelImmediately()
}

interface VoiceTtsEngine {
    suspend fun speak(text: String, onFinished: () -> Unit)
    fun interruptImmediately()
}
