// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.voice.InterviewerAction
import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.YearConflict

data class PersonaPrefix(
    val soulMarkdown: String,
    val intentMarkdown: String,
    val memoryMarkdown: String,
    val sha256Hash: String
)

data class InterviewTurnContext(
    val sessionId: Long,
    val recentTranscript: String,
    val recalledMemorySnippets: List<String>,
    val detectedVagueAnchors: List<String>,
    val detectedYearConflicts: List<String>,
    val yearConflicts: List<YearConflict> = emptyList(),
    val utteranceId: Long = -1,
    val preset: GrillingPreset = GrillingPreset.SENSORY
)

data class DistilledSceneDraft(
    val suggestedTitle: String,
    val polishedMarkdown: String,
    val flaggedCrutchWords: List<String>,
    val extractedOpenLoops: List<String>
)

interface MemoirLlmEngine {
    suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int): Result<Unit>
    suspend fun updatePersonaPrefix(prefix: PersonaPrefix): Result<Long>
    suspend fun evaluateTurn(context: InterviewTurnContext): Result<InterviewerAction>
    suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float = 0.85f): Result<DistilledSceneDraft>
    suspend fun unload()
}
