// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.HardwareTier

enum class EngineKind {
    DETERMINISTIC,
    LLAMA_CPP
}

data class EngineStatus(
    val active: EngineKind = EngineKind.DETERMINISTIC,
    val modelLoaded: Boolean = false,
    val modelName: String = "No GGUF model imported",
    val modelBytes: Long = 0,
    val modelSha256: String = "",
    val tier: HardwareTier = HardwareTier.TIER_4GB_COMPACT,
    val contextTokens: Int = HardwareTier.TIER_4GB_COMPACT.contextTokens,
    val cpuThreads: Int = HardwareTier.TIER_4GB_COMPACT.cpuThreads,
    val thermalStatus: Int = 0,
    val modelLoadCount: Long = 0,
    val prefixHash: String = "",
    val prefixTokens: Int = 0,
    val prefixMs: Long = 0,
    val prefixCacheHit: Boolean = false,
    val recalledSnippetsDropped: Int = 0,
    val lastSuffixMs: Long = 0,
    val lastGenerationMs: Long = 0,
    val lastFirstTokenMs: Long = 0,
    val lastGeneratedTokens: Int = 0,
    val lastTokensPerSecond: Double = 0.0,
    val peakRssKiB: Long = 0,
    val lastTurnEngine: EngineKind? = null,
    val fallbackReason: String? = null
) {
    val ready: Boolean get() = active == EngineKind.LLAMA_CPP && modelLoaded
    val badge: String
        get() = when {
            ready && lastTurnEngine == EngineKind.LLAMA_CPP -> "On-device GGUF · resident"
            ready -> "On-device GGUF · ready"
            modelLoaded -> "GGUF loaded · deterministic fallback"
            else -> "Deterministic fallback"
        }
}
