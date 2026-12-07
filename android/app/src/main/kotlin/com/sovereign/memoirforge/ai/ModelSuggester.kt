// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.DeviceCapabilities
import com.sovereign.memoirforge.core.HardwareGate
import com.sovereign.memoirforge.core.HardwareTier

/**
 * Device-fit suggester (spec ~/workspace/shared-gguf-store/SPEC.md §6).
 *
 * Pure logic over [ScannedModel] + [DeviceCapabilities], so it is unit-testable.
 * Fit estimate (spec §6): RAM ≈ (Params_B × Bits/8) × 1.15 + KV reserve, where the
 * KV reserve is n_ctx × layers × hidden × 2 bytes when the header supplied
 * layers/hidden, and a flat [DEFAULT_KV_RESERVE_BYTES] otherwise (documented
 * assumption — the header walk usually supplies both).
 *
 * Rules:
 * - Only verified, recognized models are ever suggested.
 * - A model's bytes must fit the device tier's ceiling ([HardwareTier.maxModelBytes]).
 * - On the 4 GB tier (Moto G 2025) a 3B+ model is never suggested.
 * - Prefer a verified model already present in the shared folder; otherwise
 *   recommend the smallest catalog model that fits (a download candidate).
 * - If nothing fits, say so plainly — never suggest a model that will OOM.
 * The suggester never auto-downloads; the UI acts only on the user's tap.
 */
data class ModelSuggestion(
    val model: ScannedModel,
    /** PRESENT: the file is already in the shared folder. DOWNLOAD: fetch it first. */
    val action: SuggestionAction,
    val reason: String,
    val expectedRamBytes: Long
)

enum class SuggestionAction { PRESENT, DOWNLOAD }

sealed interface SuggestionResult {
    data class Suggest(val suggestion: ModelSuggestion) : SuggestionResult
    data class None(val reason: String) : SuggestionResult
}

/** Per-model fit info for the D14 missing list: expected RAM and whether it fits this device. */
data class ModelFit(val expectedRamBytes: Long, val fits: Boolean)

object ModelSuggester {
    /** Flat KV reserve when the header did not supply layers/hidden (ctx ≤ 2048). */
    const val DEFAULT_KV_RESERVE_BYTES = 64L * 1024L * 1024L
    /** A model may use at most half the device's total RAM (OS + app need the rest). */
    const val MAX_RAM_FRACTION = 0.5
    /** The 4 GB tier never gets a 3B+ suggestion (SPEC.md §6, Moto G 2025). */
    const val COMPACT_MAX_PARAMS_B = 3.0

    /**
     * Fit info for one model (D14): the same estimate + tier/ceiling rules
     * [suggest] uses, exposed per model so the missing list can show
     * expected RAM and "fits / does not fit this device" for each entry.
     * Unknown quant reports Long.MAX_VALUE RAM and never fits.
     */
    fun fit(
        model: ScannedModel,
        capabilities: DeviceCapabilities,
        contextTokens: Int = 2048
    ): ModelFit {
        val tier = HardwareGate.resolveTier(capabilities)
        return ModelFit(
            expectedRamBytes = estimateRamBytes(model, contextTokens),
            fits = fits(model, tier, capabilities, contextTokens)
        )
    }

    fun estimateRamBytes(
        paramsB: Double,
        quantBitsPerParam: Double,
        contextTokens: Int,
        layers: Int?,
        hidden: Int?
    ): Long {
        val weights = paramsB * 1_000_000_000.0 * quantBitsPerParam / 8.0
        val kv = if (layers != null && hidden != null) {
            contextTokens.toLong() * layers.toLong() * hidden.toLong() * 2L
        } else {
            DEFAULT_KV_RESERVE_BYTES
        }
        return (weights * 1.15).toLong() + kv
    }

    /**
     * Suggest a model. [present] are the scanned shared-folder models;
     * [catalog] are the app's approved models as [ScannedModel] download
     * candidates (bytes/sha from the catalog, verified = false until downloaded
     * — a download candidate is suggested only when no present model fits).
     */
    fun suggest(
        present: List<ScannedModel>,
        catalog: List<ScannedModel>,
        capabilities: DeviceCapabilities,
        cpuCores: Int,
        contextTokens: Int = 2048
    ): SuggestionResult {
        val tier = HardwareGate.resolveTier(capabilities)
        val fittingPresent = present
            .filter { it.verified && !it.unrecognized }
            .filter { fits(it, tier, capabilities, contextTokens) }
            .sortedWith(compareBy<ScannedModel> { it.paramsB }.thenBy { it.bytes })
        if (fittingPresent.isNotEmpty()) {
            val best = fittingPresent.first()
            return SuggestionResult.Suggest(
                ModelSuggestion(
                    model = best,
                    action = SuggestionAction.PRESENT,
                    reason = "${best.displayName} is already in the shared folder and fits " +
                        "this ${tier.name} device (${formatBytes(best.bytes)} on disk, " +
                        "~${formatBytes(estimateRamBytes(best, contextTokens))} RAM).",
                    expectedRamBytes = estimateRamBytes(best, contextTokens)
                )
            )
        }
        val fittingCatalog = catalog
            .filter { it.paramsB > 0 }
            .filter { fits(it, tier, capabilities, contextTokens) }
            .sortedWith(compareBy<ScannedModel> { it.paramsB }.thenBy { it.bytes })
        if (fittingCatalog.isNotEmpty()) {
            val best = fittingCatalog.first()
            return SuggestionResult.Suggest(
                ModelSuggestion(
                    model = best,
                    action = SuggestionAction.DOWNLOAD,
                    reason = "No fitting model is in the shared folder yet. " +
                        "${best.displayName} is the smallest approved model that fits " +
                        "this ${tier.name} device (${formatBytes(best.bytes)} download, " +
                        "~${formatBytes(estimateRamBytes(best, contextTokens))} RAM).",
                    expectedRamBytes = estimateRamBytes(best, contextTokens)
                )
            )
        }
        return SuggestionResult.None(
            "No known model fits this ${tier.name} device " +
                "(${formatBytes(capabilities.totalRamBytes)} RAM, $cpuCores cores, " +
                "tier ceiling ${formatBytes(tier.maxModelBytes)}). Nothing is suggested " +
                "rather than a model that would fail to load."
        )
    }

    private fun estimateRamBytes(model: ScannedModel, contextTokens: Int): Long {
        val bits = model.quantBitsPerParam ?: return Long.MAX_VALUE
        return estimateRamBytes(model.paramsB, bits, contextTokens, model.layers, model.hidden)
    }

    private fun fits(
        model: ScannedModel,
        tier: HardwareTier,
        capabilities: DeviceCapabilities,
        contextTokens: Int
    ): Boolean {
        if (model.paramsB <= 0 || model.bytes <= 0) return false
        if (model.quantBitsPerParam == null) return false
        if (model.bytes > tier.maxModelBytes) return false
        if (tier == HardwareTier.TIER_4GB_COMPACT && model.paramsB >= COMPACT_MAX_PARAMS_B) return false
        val ram = estimateRamBytes(model, contextTokens)
        if (ram > (capabilities.totalRamBytes * MAX_RAM_FRACTION).toLong()) return false
        return true
    }

    internal fun formatBytes(bytes: Long): String = when {
        bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> "%.0f MB".format(bytes / 1_000_000.0)
        else -> "$bytes bytes"
    }
}
