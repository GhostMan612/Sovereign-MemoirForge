// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.DeviceCapabilities
import org.junit.Assert.*
import org.junit.Test

/**
 * Missing-model scan tests (SPEC.md D14): the catalog-vs-folder diff, the
 * fit info attached to each missing entry, and the recommendation highlight.
 * The Moto G 2025 profile is the same one [ModelSuggesterTest] uses: 4 GB
 * RAM, 8 cores, TIER_4GB_COMPACT with a 1.1 GB model ceiling.
 */
class MissingModelScanTest {
    private val motoG = DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, 0)

    private fun present(
        fileName: String,
        bytes: Long,
        sha256: String,
        verified: Boolean = true
    ) = ScannedModel(
        fileName = fileName, displayName = fileName, architecture = "qwen2",
        quant = "MOSTLY_Q4_K_M", quantBitsPerParam = 4.85, paramsB = 0.8,
        bytes = bytes, sha256 = sha256, verified = verified,
        source = ModelInfoSource.BOTH
    )

    private val qwen35 = ModelCatalog.QWEN_3_5_0_8B
    private val qwen25 = ModelCatalog.QWEN_2_5_0_5B_INSTRUCT

    @Test fun emptyFolderListsBothCatalogModelsAbsent() {
        val missing = findMissingModels(ModelCatalog.approved, emptyList())
        assertEquals(2, missing.size)
        assertEquals(MissingReason.ABSENT, missing[0].reason)
        assertEquals(qwen35.fileName, missing[0].spec.fileName)
        assertNull(missing[0].presentFile)
        assertEquals(MissingReason.ABSENT, missing[1].reason)
        assertEquals(qwen25.fileName, missing[1].spec.fileName)
        // Catalog order: the default (Qwen3.5-0.8B) first.
        assertEquals(qwen35, missing[0].spec)
    }

    @Test fun presentVerifiedModelIsNotMissing() {
        val missing = findMissingModels(
            ModelCatalog.approved,
            listOf(present(qwen35.fileName, qwen35.sizeBytes, qwen35.sha256))
        )
        assertEquals(listOf(qwen25.fileName), missing.map { it.spec.fileName })
    }

    @Test fun wrongSizeCountsAsMissing() {
        val missing = findMissingModels(
            ModelCatalog.approved,
            listOf(present(qwen35.fileName, qwen35.sizeBytes - 1, qwen35.sha256))
        )
        val entry = missing.first { it.spec.fileName == qwen35.fileName }
        assertEquals(MissingReason.WRONG_SIZE, entry.reason)
        assertNotNull(entry.presentFile)
    }

    @Test fun wrongHashCountsAsMissing() {
        val missing = findMissingModels(
            ModelCatalog.approved,
            listOf(present(qwen35.fileName, qwen35.sizeBytes, "0".repeat(64)))
        )
        val entry = missing.first { it.spec.fileName == qwen35.fileName }
        assertEquals(MissingReason.WRONG_HASH, entry.reason)
        assertNotNull(entry.presentFile)
    }

    @Test fun wrongHashBeatsWrongSizeWhenBothAreWrong() {
        val missing = findMissingModels(
            ModelCatalog.approved,
            listOf(present(qwen35.fileName, qwen35.sizeBytes - 1, "0".repeat(64)))
        )
        assertEquals(
            MissingReason.WRONG_HASH,
            missing.first { it.spec.fileName == qwen35.fileName }.reason
        )
    }

    @Test fun nonCatalogFileIsIgnored() {
        val missing = findMissingModels(
            ModelCatalog.approved,
            listOf(present("someone-elses-model.gguf", 100L, "a".repeat(64)))
        )
        assertEquals(2, missing.size)
        assertTrue(missing.all { it.reason == MissingReason.ABSENT })
    }

    @Test fun presentButUnverifiedFileWithRightHashIsNotMissing() {
        // The scan re-hashes on demand; the catalog hash is the authority,
        // not the advisory index's verified flag.
        val missing = findMissingModels(
            ModelCatalog.approved,
            listOf(present(qwen35.fileName, qwen35.sizeBytes, qwen35.sha256, verified = false))
        )
        assertEquals(listOf(qwen25.fileName), missing.map { it.spec.fileName })
    }

    @Test fun diffIsAPureListOnlyNoDownloadStarts() {
        // The diff is a pure function: same input, same output, no I/O and
        // no download state anywhere in the result. Downloads start only
        // from a Download button tap (D14).
        val present = listOf(present(qwen35.fileName, qwen35.sizeBytes, qwen35.sha256))
        val first = findMissingModels(ModelCatalog.approved, present)
        val second = findMissingModels(ModelCatalog.approved, present)
        assertEquals(first, second)
        assertEquals(1, first.size)
    }

    @Test fun fitInfoForDefaultModelOnMotoG() {
        // 0.8B × 4.85 bits / 8 × 1.15 + flat 64 MiB KV reserve (no dims).
        // The weights double is 484,999,999.99999994, so the ×1.15
        // truncation lands one byte below the decimal-math value — this
        // exact value is the formula's output, not a rounding choice.
        val ui = toMissingUi(
            findMissingModels(ModelCatalog.approved, emptyList()),
            recommendedFileName = null, capabilities = motoG
        )
        val entry = ui.first { it.spec.fileName == qwen35.fileName }
        assertEquals(624_858_863L, entry.expectedRamBytes)
        assertTrue(entry.fitsThisDevice)
    }

    @Test fun fitInfoForHalfBillionModelOnMotoG() {
        // 0.5B × 4.85 bits / 8 × 1.15 + flat 64 MiB KV reserve.
        val ui = toMissingUi(
            findMissingModels(ModelCatalog.approved, emptyList()),
            recommendedFileName = null, capabilities = motoG
        )
        val entry = ui.first { it.spec.fileName == qwen25.fileName }
        assertEquals(415_702_614L, entry.expectedRamBytes)
        assertTrue(entry.fitsThisDevice)
    }

    @Test fun threeBillionModelDoesNotFitMotoG() {
        val big = ApprovedModel(
            id = "qwen2.5-3b-instruct-q4_k_m", displayName = "Qwen2.5 3B · Q4_K_M",
            fileName = "qwen2.5-3b-instruct-q4_k_m.gguf", sizeBytes = 1_900_000_000L,
            sha256 = "b".repeat(64), license = "Apache-2.0", sourceRevision = "",
            downloadUrl = "", paramsB = 3.0, quantFileType = 15
        )
        val ui = toMissingUi(
            findMissingModels(listOf(big), emptyList()),
            recommendedFileName = null, capabilities = motoG
        )
        assertEquals(1, ui.size)
        assertFalse(ui[0].fitsThisDevice)
    }

    @Test fun recommendedMissingModelIsHighlighted() {
        val ui = toMissingUi(
            findMissingModels(ModelCatalog.approved, emptyList()),
            recommendedFileName = qwen35.fileName, capabilities = motoG
        )
        assertTrue(ui.first { it.spec.fileName == qwen35.fileName }.recommended)
        assertFalse(ui.first { it.spec.fileName == qwen25.fileName }.recommended)
    }

    @Test fun recommendedPresentModelIsNotHighlightedAsMissing() {
        // The recommendation is a present model: it is not in the missing
        // list at all, so nothing is highlighted.
        val ui = toMissingUi(
            findMissingModels(
                ModelCatalog.approved,
                listOf(present(qwen35.fileName, qwen35.sizeBytes, qwen35.sha256))
            ),
            recommendedFileName = qwen35.fileName, capabilities = motoG
        )
        assertEquals(1, ui.size)
        assertFalse(ui[0].recommended)
    }
}
