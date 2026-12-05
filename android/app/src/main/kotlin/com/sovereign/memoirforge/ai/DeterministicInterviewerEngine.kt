// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.LexicalRefDatabase
import com.sovereign.memoirforge.data.MemoirDatabase
import com.sovereign.memoirforge.voice.EchoMode
import com.sovereign.memoirforge.voice.InterviewerAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class DeterministicInterviewerEngine(
    private val memoir: MemoirDatabase,
    private val lexical: LexicalRefDatabase
) : MemoirLlmEngine {
    var prefixHash: String? = null
        private set
    var prefixGeneration: Long = 0
        private set
    private val _status = MutableStateFlow(EngineStatus())
    override val status = _status.asStateFlow()

    override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int): Result<Unit> = runCatching {
        require(modelPath.isBlank()) { "The deterministic engine does not load model weights" }
        require(contextTokens in 1..2048 && cpuThreads in 1..2) { "Compact hardware guardrail exceeded" }
        _status.value = _status.value.copy(modelLoaded = false, active = EngineKind.DETERMINISTIC,
            contextTokens = contextTokens, cpuThreads = cpuThreads, fallbackReason = null)
    }

    override suspend fun updatePersonaPrefix(prefix: PersonaPrefix): Result<Long> = runCatching {
        if (prefixHash != prefix.sha256Hash) {
            prefixHash = prefix.sha256Hash
            prefixGeneration++
        }
        _status.value = _status.value.copy(prefixHash = prefix.sha256Hash,
            active = EngineKind.DETERMINISTIC, fallbackReason = null)
        prefixGeneration
    }

    override suspend fun evaluateTurn(context: InterviewTurnContext): Result<InterviewerAction> = runCatching {
        val text = context.recentTranscript
        if (text.isBlank()) return@runCatching InterviewerAction.ListenMore
        context.yearConflicts.firstOrNull()?.let {
            return@runCatching InterviewerAction.FlagContradiction(
                "Was that ${it.priorYear} or ${it.newYear}?", it.entityName, it.priorYear, it.newYear)
        }
        context.detectedYearConflicts.firstOrNull()?.let {
            return@runCatching InterviewerAction.Probe("Which year is right for that memory?", "timeline: ${it.take(120)}")
        }
        val crutches = lexical.scanCrutches(text)
        val vague = crutches.firstOrNull { it.category == "VAGUE_ANCHOR" }
        if (vague != null && context.preset != GrillingPreset.PORCH)
            return@runCatching InterviewerAction.Probe(vague.coachingTip, vague.phrase)
        context.detectedVagueAnchors.firstOrNull()?.let {
            if (context.preset != GrillingPreset.PORCH)
                return@runCatching InterviewerAction.Probe("What concrete detail would help place that memory?", it)
        }
        if (context.preset == GrillingPreset.SENSORY) {
            crutches.firstOrNull { it.category == "ABSTRACT_SUMMARY" }?.let {
                return@runCatching InterviewerAction.Probe(it.coachingTip, it.phrase)
            }
        }
        val recall = context.recalledMemorySnippets.ifEmpty {
            memoir.searchUtterances(text, context.utteranceId)
                .filterNot { it.verbatimText == text }.map { it.verbatimText }
        }
        if (context.preset == GrillingPreset.INVESTIGATIVE && recall.isNotEmpty())
            return@runCatching InterviewerAction.Probe("How does this connect to the earlier memory?", "FTS5 recall")
        if (context.preset == GrillingPreset.CHRONOLOGICAL) {
            memoir.openLoops().firstOrNull()?.let {
                return@runCatching InterviewerAction.Probe(it.question.take(240), it.topicTag)
            }
            if (!Regex("""\b(?:18|19|20)\d{2}\b|\bage[d]?\s+\d+""", RegexOption.IGNORE_CASE).containsMatchIn(text))
                return@runCatching InterviewerAction.Probe("About what year or age was that?", "chronology")
        }
        if (text.length <= 240 && context.preset != GrillingPreset.PORCH)
            InterviewerAction.EchoBack(EchoMode.RAW, text)
        else InterviewerAction.ListenMore
    }

    override suspend fun distillScene(
        rawUtterances: List<String>, voicePreservationBias: Float
    ): Result<DistilledSceneDraft> = runCatching {
        require(rawUtterances.isNotEmpty() && rawUtterances.all { it.isNotBlank() })
        require(voicePreservationBias in 0f..1f)
        val raw = rawUtterances.joinToString("\n\n")
        DistilledSceneDraft(
            suggestedTitle = rawUtterances.first().lineSequence().first().take(64),
            polishedMarkdown = raw,
            flaggedCrutchWords = lexical.scanCrutches(raw).map { it.phrase },
            extractedOpenLoops = emptyList()
        )
    }

    override suspend fun unload() { prefixHash = null }
}
