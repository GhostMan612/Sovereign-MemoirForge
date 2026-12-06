// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.YearConflict
import com.sovereign.memoirforge.voice.InterviewerAction
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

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
    val extractedOpenLoops: List<String>,
    val proseOrigin: String = "Deterministic voice-preserving prose"
)

interface MemoirLlmEngine {
    val status: StateFlow<EngineStatus>
    suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int): Result<Unit>
    /**
     * Load a model from the shared GGUF store via its file-descriptor path
     * (SPEC.md §8). Engines without a shared store report it as unavailable;
     * [LlamaCppMemoirEngine] overrides it. The descriptor stays open for the
     * model's lifetime and is closed on unload or on the next load.
     */
    suspend fun loadSharedModel(model: ScannedModel, contextTokens: Int, cpuThreads: Int): Result<Unit> =
        Result.failure(IllegalStateException("Shared model loading is unavailable"))
    suspend fun updatePersonaPrefix(prefix: PersonaPrefix): Result<Long>
    suspend fun evaluateTurn(context: InterviewTurnContext): Result<InterviewerAction>
    suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float = 0.85f): Result<DistilledSceneDraft>
    suspend fun unload()
    fun cancelInference() = Unit

    companion object {
        internal fun turnRequest(context: InterviewTurnContext): String = JSONObject()
            .put("recent_transcript", context.recentTranscript)
            .put("preset", context.preset.name)
            .put("vague_anchors", JSONArray(context.detectedVagueAnchors))
            .put("year_conflict_notes", JSONArray(context.detectedYearConflicts))
            .put("year_conflicts", JSONArray(context.yearConflicts.map {
                JSONObject().put("entity", it.entityName).put("prior_year", it.priorYear)
                    .put("new_year", it.newYear)
            }))
            .put("utterance_id", context.utteranceId)
            .toString()
    }
}
