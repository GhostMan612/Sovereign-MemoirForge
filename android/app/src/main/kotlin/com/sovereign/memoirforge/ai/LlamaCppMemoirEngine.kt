// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.DeviceConditions
import com.sovereign.memoirforge.core.HardwareGate
import com.sovereign.memoirforge.voice.InterviewerAction
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONArray
import org.json.JSONObject

class LlamaCppMemoirEngine(
    private val bridge: NativeMemoirBridge,
    private val fallback: MemoirLlmEngine,
    private val conditions: DeviceConditions,
    private val models: ModelStorageManager,
    schemaText: String,
    private val sharedModels: SharedModelSource? = null
) : MemoirLlmEngine {
    private val parser = InterviewerActionParser(schemaText)
    private val mutex = Mutex()
    private val _status = MutableStateFlow(EngineStatus())
    override val status = _status.asStateFlow()

    private var loadedPath: String? = null
    private var loadedContext = 0
    private var loadedThreads = 0
    private var sharedHandle: SharedModelHandle? = null
    private var prefixText: String? = null
    private var prefixHash = ""
    private var prefixEncoded = false
    private var prefixGeneration = 0L
    private var modelLoadCount = 0L

    override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int): Result<Unit> = runCatching {
        require(contextTokens in EngineHardwareLimits.MIN_CONTEXT..EngineHardwareLimits.MAX_CONTEXT) {
            "Compact context must be between ${EngineHardwareLimits.MIN_CONTEXT} and ${EngineHardwareLimits.MAX_CONTEXT}"
        }
        require(cpuThreads in 1..EngineHardwareLimits.MAX_THREADS) { "Compact inference allows at most two CPU threads" }
        mutex.withLock {
            val capabilities = conditions.capabilities()
            val tier = HardwareGate.resolveTier(capabilities)
            val file = modelPath.takeIf { it.isNotBlank() }?.let(::File)
            if (file == null) {
                releaseLocked()
                _status.value = EngineStatus(tier = tier, contextTokens = contextTokens,
                    cpuThreads = cpuThreads, thermalStatus = capabilities.thermalStatus,
                    prefixHash = prefixHash, modelLoadCount = modelLoadCount,
                    fallbackReason = "No GGUF model imported")
                return@withLock
            }
            if (!models.isManaged(file)) {
                releaseLocked()
                _status.value = EngineStatus(tier = tier, contextTokens = contextTokens,
                    cpuThreads = cpuThreads, thermalStatus = capabilities.thermalStatus,
                    prefixHash = prefixHash, modelLoadCount = modelLoadCount,
                    fallbackReason = "GGUF models must be imported into private model storage")
                return@withLock
            }
            if (loadedPath == file.canonicalPath && loadedContext == contextTokens && loadedThreads == cpuThreads) {
                _status.value = _status.value.copy(tier = tier, thermalStatus = capabilities.thermalStatus,
                    cpuThreads = cpuThreads)
                return@withLock
            }
            val rejection = when {
                !bridge.available -> "Native llama.cpp library is unavailable on this device"
                file.length() > tier.maxModelBytes -> "Model exceeds the ${tier.name} size ceiling"
                file.length() > EngineHardwareLimits.MAX_MODEL_BYTES -> "Model exceeds compact storage"
                capabilities.thermalStatus >= EngineHardwareLimits.SEVERE_THERMAL_STATUS ->
                    "Thermal status ${capabilities.thermalStatus} blocks model loading"
                !HardwareGate.canLoadModel(capabilities, file.length()) ->
                    "Hardware gate rejected the model for free storage or thermal state"
                else -> null
            }
            if (rejection != null) {
                releaseLocked()
                _status.value = EngineStatus(tier = tier, contextTokens = contextTokens,
                    cpuThreads = cpuThreads, thermalStatus = capabilities.thermalStatus,
                    prefixHash = prefixHash, modelLoadCount = modelLoadCount, fallbackReason = rejection)
                return@withLock
            }
            releaseLocked()
            try {
                val load = bridge.load(file.absolutePath, contextTokens, cpuThreads)
                loadedPath = file.canonicalPath
                loadedContext = contextTokens
                loadedThreads = cpuThreads
                modelLoadCount = load.modelLoadCount
                prefixEncoded = false
                val spec = ModelCatalog.approved.firstOrNull { it.fileName == file.name }
                _status.value = EngineStatus(active = EngineKind.LLAMA_CPP, modelLoaded = true,
                    modelName = spec?.displayName ?: file.name, modelBytes = file.length(),
                    modelSha256 = spec?.sha256.orEmpty(), tier = tier, contextTokens = contextTokens,
                    cpuThreads = cpuThreads, thermalStatus = capabilities.thermalStatus,
                    modelLoadCount = load.modelLoadCount, peakRssKiB = load.rssKiB, prefixHash = prefixHash)
                prefixText?.let { encodePrefixLocked(it, bridge.currentEpoch()) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                releaseLocked()
                _status.value = _status.value.copy(active = EngineKind.DETERMINISTIC, modelLoaded = false,
                    tier = tier, contextTokens = contextTokens, cpuThreads = cpuThreads,
                    thermalStatus = capabilities.thermalStatus, modelLoadCount = modelLoadCount,
                    fallbackReason = failure.message ?: "GGUF model load failed")
            }
        }
    }

    override suspend fun loadSharedModel(
        model: ScannedModel,
        contextTokens: Int,
        cpuThreads: Int
    ): Result<Unit> = runCatching {
        require(contextTokens in EngineHardwareLimits.MIN_CONTEXT..EngineHardwareLimits.MAX_CONTEXT) {
            "Compact context must be between ${EngineHardwareLimits.MIN_CONTEXT} and ${EngineHardwareLimits.MAX_CONTEXT}"
        }
        require(cpuThreads in 1..EngineHardwareLimits.MAX_THREADS) { "Compact inference allows at most two CPU threads" }
        mutex.withLock {
            val capabilities = conditions.capabilities()
            val tier = HardwareGate.resolveTier(capabilities)
            val marker = "shared:${model.sha256}:${model.fileName}"
            fun fallbackStatusLocked(reason: String) {
                _status.value = EngineStatus(tier = tier, contextTokens = contextTokens,
                    cpuThreads = cpuThreads, thermalStatus = capabilities.thermalStatus,
                    prefixHash = prefixHash, modelLoadCount = modelLoadCount,
                    fallbackReason = reason)
            }
            val source = sharedModels
            if (source == null) {
                releaseLocked()
                fallbackStatusLocked("Shared model store is not set up")
                return@withLock
            }
            if (model.unrecognized) {
                releaseLocked()
                fallbackStatusLocked("Unrecognized model file is never loaded: ${model.fileName}")
                return@withLock
            }
            if (loadedPath == marker && loadedContext == contextTokens && loadedThreads == cpuThreads) {
                _status.value = _status.value.copy(tier = tier, thermalStatus = capabilities.thermalStatus,
                    cpuThreads = cpuThreads)
                return@withLock
            }
            val rejection = when {
                !bridge.available -> "Native llama.cpp library is unavailable on this device"
                model.bytes > tier.maxModelBytes -> "Model exceeds the ${tier.name} size ceiling"
                model.bytes > EngineHardwareLimits.MAX_MODEL_BYTES -> "Model exceeds compact storage"
                capabilities.thermalStatus >= EngineHardwareLimits.SEVERE_THERMAL_STATUS ->
                    "Thermal status ${capabilities.thermalStatus} blocks model loading"
                !HardwareGate.canLoadModel(capabilities, model.bytes) ->
                    "Hardware gate rejected the model for free storage or thermal state"
                else -> null
            }
            if (rejection != null) {
                releaseLocked()
                fallbackStatusLocked(rejection)
                return@withLock
            }
            releaseLocked()
            try {
                // The store verifies SHA-256 before the first load (D4) and
                // throws on mismatch; the fd stays open for the model's
                // lifetime and is closed by releaseLocked() on unload.
                val handle = source.openForLoad(model)
                try {
                    val load = bridge.load(handle.fdPath, contextTokens, cpuThreads)
                    sharedHandle = handle
                    loadedPath = marker
                    loadedContext = contextTokens
                    loadedThreads = cpuThreads
                    modelLoadCount = load.modelLoadCount
                    prefixEncoded = false
                    source.recordLoaded(model.sha256)
                    _status.value = EngineStatus(active = EngineKind.LLAMA_CPP, modelLoaded = true,
                        modelName = model.displayName, modelBytes = model.bytes,
                        modelSha256 = model.sha256, tier = tier, contextTokens = contextTokens,
                        cpuThreads = cpuThreads, thermalStatus = capabilities.thermalStatus,
                        modelLoadCount = load.modelLoadCount, peakRssKiB = load.rssKiB,
                        prefixHash = prefixHash)
                    prefixText?.let { encodePrefixLocked(it, bridge.currentEpoch()) }
                } catch (failure: Exception) {
                    runCatching { handle.close() }
                    throw failure
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                releaseLocked()
                _status.value = _status.value.copy(active = EngineKind.DETERMINISTIC, modelLoaded = false,
                    tier = tier, contextTokens = contextTokens, cpuThreads = cpuThreads,
                    thermalStatus = capabilities.thermalStatus, modelLoadCount = modelLoadCount,
                    fallbackReason = failure.message ?: "Shared GGUF model load failed")
            }
        }
    }

    override suspend fun updatePersonaPrefix(prefix: PersonaPrefix): Result<Long> = runCatching {
        mutex.withLock {
            val epochAtStart = bridge.currentEpoch()
            val document = ChatMlPrefix.build(prefix)
            val changed = prefix.sha256Hash != prefixHash || document != prefixText
            prefixText = document
            prefixHash = prefix.sha256Hash
            if (changed) {
                prefixGeneration++
                prefixEncoded = false
            }
            if (loadedPath != null && !prefixEncoded) {
                encodePrefixLocked(document, epochAtStart)
            } else if (loadedPath != null) {
                _status.value = _status.value.copy(prefixHash = prefixHash, prefixMs = 0,
                    prefixCacheHit = true)
            } else {
                _status.value = _status.value.copy(prefixHash = prefixHash)
            }
            prefixGeneration
        }
    }

    override suspend fun evaluateTurn(context: InterviewTurnContext): Result<InterviewerAction> = runCatching {
        val epochAtStart = bridge.currentEpoch()
        val native = mutex.withLock {
            if (cancelledSince(epochAtStart)) {
                fallbackStatus("GGUF_CANCELLED")
                null
            } else nativeTurn(context, epochAtStart)
        }
        native ?: fallback.evaluateTurn(context).getOrThrow()
    }

    override suspend fun distillScene(
        rawUtterances: List<String>, voicePreservationBias: Float
    ): Result<DistilledSceneDraft> = runCatching {
        require(rawUtterances.isNotEmpty() && rawUtterances.all { it.isNotBlank() })
        require(voicePreservationBias in 0f..1f)
        val epochAtStart = bridge.currentEpoch()
        val baseline = fallback.distillScene(rawUtterances, voicePreservationBias).getOrThrow()
        val native = mutex.withLock {
            if (cancelledSince(epochAtStart)) {
                fallbackStatus("GGUF_CANCELLED")
                null
            } else nativeDistillation(rawUtterances, voicePreservationBias, baseline, epochAtStart)
        }
        native ?: baseline
    }

    override suspend fun unload() {
        mutex.withLock {
            releaseLocked()
            prefixEncoded = false
            _status.value = _status.value.copy(active = EngineKind.DETERMINISTIC, modelLoaded = false,
                modelLoadCount = modelLoadCount, prefixTokens = 0, prefixMs = 0, prefixCacheHit = false)
        }
    }

    override fun cancelInference() {
        bridge.cancel()
    }

    private fun cancelledSince(epoch: Long): Boolean = bridge.currentEpoch() != epoch

    private fun nativeTurn(context: InterviewTurnContext, epochAtStart: Long): InterviewerAction? {
        val rejected = unavailableReason()
        if (rejected != null) {
            fallbackStatus(rejected)
            return null
        }
        val prefix = prefixText
        if (prefix == null) {
            fallbackStatus("Persona prefix is not ready")
            return null
        }
        if (cancelledSince(epochAtStart)) {
            fallbackStatus("GGUF_CANCELLED")
            return null
        }
        var capabilities = conditions.capabilities()
        if (capabilities.thermalStatus >= EngineHardwareLimits.SEVERE_THERMAL_STATUS) {
            fallbackStatus("Thermal status ${capabilities.thermalStatus} blocked this turn")
            return null
        }
        return try {
            val budget = TokenBudgetTrimmer.fit(prefix, MemoirLlmEngine.turnRequest(context),
                context.recalledMemorySnippets, maximumOutput = TokenBudgetTrimmer.OUTPUT,
                purpose = "interview", countTokens = bridge::countTokens)
            if (cancelledSince(epochAtStart)) {
                fallbackStatus("GGUF_CANCELLED")
                return null
            }
            capabilities = conditions.capabilities()
            if (capabilities.thermalStatus >= EngineHardwareLimits.SEVERE_THERMAL_STATUS) {
                fallbackStatus("Thermal status ${capabilities.thermalStatus} blocked this turn")
                return null
            }
            val generation = bridge.generateConstrained(budget.suffix, InterviewGrammar.INTERVIEW,
                budget.reservedOutputTokens, epochAtStart)
            _status.value = _status.value.copy(active = EngineKind.LLAMA_CPP, modelLoaded = true,
                prefixHash = prefixHash, thermalStatus = capabilities.thermalStatus,
                recalledSnippetsDropped = context.recalledMemorySnippets.size - budget.retainedRecall.size,
                lastSuffixMs = generation.suffixMs, lastGenerationMs = generation.generationMs,
                lastFirstTokenMs = generation.firstTokenMs,
                lastGeneratedTokens = generation.generatedTokens,
                lastTokensPerSecond = generation.tokensPerSecond, peakRssKiB = generation.peakRssKiB,
                modelLoadCount = generation.modelLoadCount, lastTurnEngine = EngineKind.LLAMA_CPP,
                fallbackReason = null)
            parser.parse(generation.output).getOrElse { failure ->
                fallbackStatus("Rejected model JSON: ${failure.message}")
                null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            fallbackStatus(failure.message ?: "Native inference failed").let { null }
        }
    }

    private fun nativeDistillation(
        rawUtterances: List<String>, bias: Float, baseline: DistilledSceneDraft, epochAtStart: Long
    ): DistilledSceneDraft? {
        val rejected = unavailableReason()
        if (rejected != null) {
            fallbackStatus(rejected)
            return null
        }
        val prefix = prefixText ?: run {
            fallbackStatus("Persona prefix is not ready")
            return null
        }
        if (cancelledSince(epochAtStart)) {
            fallbackStatus("GGUF_CANCELLED")
            return null
        }
        var capabilities = conditions.capabilities()
        if (capabilities.thermalStatus >= EngineHardwareLimits.SEVERE_THERMAL_STATUS) {
            fallbackStatus("Thermal status ${capabilities.thermalStatus} blocked distillation")
            return null
        }
        return try {
            val request = JSONObject().put("voice_preservation_bias", bias.toDouble())
                .put("raw_turns", JSONArray(rawUtterances)).toString()
            val budget = TokenBudgetTrimmer.fit(prefix, request, emptyList(), maximumOutput = 160,
                purpose = "distill", countTokens = bridge::countTokens)
            if (cancelledSince(epochAtStart)) {
                fallbackStatus("GGUF_CANCELLED")
                return null
            }
            capabilities = conditions.capabilities()
            if (capabilities.thermalStatus >= EngineHardwareLimits.SEVERE_THERMAL_STATUS) {
                fallbackStatus("Thermal status ${capabilities.thermalStatus} blocked distillation")
                return null
            }
            val generation = bridge.generateConstrained(budget.suffix, InterviewGrammar.DISTILLATION, 160, epochAtStart)
            val output = StrictJson.objectValue(generation.output)
            val title = output.requiredText("suggested_title").trim().take(80)
            require(title.isNotBlank()) { "The model returned a blank title" }
            val loops = output["open_loops"]?.jsonArray?.mapNotNull { element ->
                val primitive = element.jsonPrimitive
                if (!primitive.isString) return@mapNotNull null
                primitive.content.trim().take(160).takeIf(String::isNotEmpty)
            }.orEmpty()
            require(loops.size <= 5) { "The model returned too many open loops" }
            _status.value = _status.value.copy(active = EngineKind.LLAMA_CPP, modelLoaded = true,
                prefixHash = prefixHash, thermalStatus = capabilities.thermalStatus,
                lastSuffixMs = generation.suffixMs, lastGenerationMs = generation.generationMs,
                lastFirstTokenMs = generation.firstTokenMs,
                lastGeneratedTokens = generation.generatedTokens,
                lastTokensPerSecond = generation.tokensPerSecond, peakRssKiB = generation.peakRssKiB,
                modelLoadCount = generation.modelLoadCount, lastTurnEngine = EngineKind.LLAMA_CPP,
                fallbackReason = null)
            DistilledSceneDraft(title, baseline.polishedMarkdown, baseline.flaggedCrutchWords, loops,
                "Native title & open-loop extraction + deterministic voice-preserving prose")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            fallbackStatus(failure.message ?: "Native distillation failed")
            null
        }
    }

    private fun unavailableReason(): String? {
        if (loadedPath == null) return "No GGUF model is loaded"
        if (!bridge.available) return "Native llama.cpp library is unavailable"
        if (!prefixEncoded) return _status.value.fallbackReason ?: "Persona prefix is not encoded"
        return null
    }

    private fun fallbackStatus(reason: String) {
        _status.value = _status.value.copy(active = EngineKind.DETERMINISTIC,
            lastTurnEngine = EngineKind.DETERMINISTIC, fallbackReason = reason)
    }

    /**
     * M-10: the epoch is captured at the start of the operation that owns the
     * encode and passed through — never freshly read inside the encode. A
     * cancel racing the encode bumps the epoch, the bridge rejects the stale
     * expected epoch, and the prefix stays unencoded (the next prefix update
     * retries) instead of the encode silently succeeding under the new epoch
     * as a fresh read would allow. This is the same capture-and-pass shape
     * evaluateTurn / distillScene use for generateConstrained.
     */
    private fun encodePrefixLocked(document: String, epochAtStart: Long) {
        try {
            val encoded = bridge.encodePrefix(document, epochAtStart)
            prefixEncoded = true
            _status.value = _status.value.copy(active = EngineKind.LLAMA_CPP, modelLoaded = true,
                prefixHash = prefixHash, prefixTokens = encoded.prefixTokens, prefixMs = encoded.prefixMs,
                prefixCacheHit = encoded.cacheHit, modelLoadCount = encoded.modelLoadCount,
                fallbackReason = null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            prefixEncoded = false
            _status.value = _status.value.copy(active = EngineKind.DETERMINISTIC, modelLoaded = true,
                prefixHash = prefixHash, prefixTokens = 0, prefixCacheHit = false,
                fallbackReason = failure.message ?: "Persona prefix encoding failed")
        }
    }

    private fun releaseLocked() {
        if (loadedPath != null) runCatching { bridge.unload() }
        sharedHandle?.let { runCatching { it.close() } }
        sharedHandle = null
        loadedPath = null
        loadedContext = 0
        loadedThreads = 0
        prefixEncoded = false
    }

}

internal object EngineHardwareLimits {
    const val MIN_CONTEXT = 256
    const val MAX_CONTEXT = 2048
    const val MAX_THREADS = 2
    const val MAX_MODEL_BYTES = 1_100_000_000L
    const val SEVERE_THERMAL_STATUS = 3
}
