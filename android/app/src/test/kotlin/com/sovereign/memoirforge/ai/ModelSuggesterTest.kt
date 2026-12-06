// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.DeviceCapabilities
import org.junit.Assert.*
import org.junit.Test

/**
 * Suggester tests on the Moto G 2025 profile: 4 GB RAM, 8 cores
 * (Dimensity 6300: 2 performance + 6 efficiency), tier TIER_4GB_COMPACT
 * with a 1.1 GB model ceiling.
 */
class ModelSuggesterTest {
    private val motoG = DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, 0)

    private fun model(
        fileName: String,
        paramsB: Double,
        bytes: Long,
        quantBits: Double? = 4.85,
        verified: Boolean = true
    ) = ScannedModel(
        fileName = fileName, displayName = fileName, architecture = "qwen2",
        quant = "MOSTLY_Q4_K_M", quantBitsPerParam = quantBits, paramsB = paramsB,
        bytes = bytes, sha256 = "f".repeat(64), verified = verified,
        source = ModelInfoSource.HEADER
    )

    private fun catalogModel() = ScannedModel.fromCatalog(ModelCatalog.QWEN_2_5_0_5B_INSTRUCT)

    @Test fun fitMathMatchesSpecFormula() {
        // 0.5B × 4.85 bits / 8 × 1.15 + KV (2048 × 24 × 896 × 2).
        val ram = ModelSuggester.estimateRamBytes(0.5, 4.85, 2048, 24, 896)
        assertEquals(348_593_750L + 88_080_384L, ram)
    }

    @Test fun fitMathFallsBackToFlatKvReserveWithoutDims() {
        val ram = ModelSuggester.estimateRamBytes(0.5, 4.85, 2048, null, null)
        assertEquals(348_593_750L + 64L * 1024L * 1024L, ram)
    }

    @Test fun presentVerifiedHalfBillionIsSuggested() {
        val result = ModelSuggester.suggest(
            present = listOf(model("qwen2.5-0.5b-instruct-q4_k_m.gguf", 0.5, 491_400_032L)),
            catalog = listOf(catalogModel()), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.Suggest)
        val suggestion = (result as SuggestionResult.Suggest).suggestion
        assertEquals(SuggestionAction.PRESENT, suggestion.action)
        assertTrue(suggestion.reason.contains("already in the shared folder"))
        assertTrue(suggestion.expectedRamBytes > 0)
    }

    @Test fun presentLfm17BIsSuggestedOnMotoG() {
        // SPEC.md §6: Moto G recommends Qwen3.5-0.8B or LFM3-1.7B.
        val result = ModelSuggester.suggest(
            present = listOf(model("lfm3-1.7b-q4_k_m.gguf", 1.7, 1_070_000_000L)),
            catalog = listOf(catalogModel()), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.Suggest)
        assertEquals(SuggestionAction.PRESENT, (result as SuggestionResult.Suggest).suggestion.action)
    }

    @Test fun threeBillionIsNeverSuggestedOnMotoG() {
        val result = ModelSuggester.suggest(
            present = listOf(model("qwen2.5-3b-instruct-q4_k_m.gguf", 3.0, 1_900_000_000L)),
            catalog = emptyList(), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.None)
        assertTrue((result as SuggestionResult.None).reason.contains("No known model fits"))
    }

    @Test fun unverifiedPresentModelFallsThroughToCatalogDownload() {
        val result = ModelSuggester.suggest(
            present = listOf(model("qwen2.5-0.5b-instruct-q4_k_m.gguf", 0.5, 491_400_032L, verified = false)),
            catalog = listOf(catalogModel()), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.Suggest)
        val suggestion = (result as SuggestionResult.Suggest).suggestion
        assertEquals(SuggestionAction.DOWNLOAD, suggestion.action)
        assertEquals("qwen2.5-0.5b-instruct-q4_k_m.gguf", suggestion.model.fileName)
    }

    @Test fun smallestFittingPresentModelWins() {
        val result = ModelSuggester.suggest(
            present = listOf(
                model("lfm3-1.7b-q4_k_m.gguf", 1.7, 1_070_000_000L),
                model("qwen2.5-0.5b-instruct-q4_k_m.gguf", 0.5, 491_400_032L)
            ),
            catalog = listOf(catalogModel()), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.Suggest)
        assertEquals("qwen2.5-0.5b-instruct-q4_k_m.gguf",
            (result as SuggestionResult.Suggest).suggestion.model.fileName)
    }

    @Test fun unknownQuantIsNeverSuggested() {
        val result = ModelSuggester.suggest(
            present = listOf(model("mystery.gguf", 0.5, 491_400_032L, quantBits = null)),
            catalog = emptyList(), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.None)
    }

    @Test fun nothingFittingSaysSoPlainly() {
        val result = ModelSuggester.suggest(
            present = emptyList(), catalog = emptyList(), capabilities = motoG, cpuCores = 8
        )
        assertTrue(result is SuggestionResult.None)
        assertTrue((result as SuggestionResult.None).reason.contains("No known model fits"))
    }
}
