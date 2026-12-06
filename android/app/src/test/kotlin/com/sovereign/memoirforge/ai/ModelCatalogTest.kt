// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.*
import org.junit.Test

/**
 * Pins the default catalog model (Glenn's call, 6 Dec 2026): Qwen3.5-0.8B
 * from the bartowski build. Qwen2.5-0.5B Instruct stays approved, not
 * default. The pinned hash/size/file come from the live HuggingFace
 * listing for bartowski/Qwen_Qwen3.5-0.8B-GGUF — never invented here.
 */
class ModelCatalogTest {
    @Test fun defaultIsQwen35_0_8B() {
        val spec = ModelCatalog.default
        assertEquals(ModelCatalog.QWEN_3_5_0_8B, spec)
        assertEquals(ModelCatalog.approved.first(), spec)
        assertEquals("qwen3.5-0.8b-q4_k_m", spec.id)
        assertEquals("Qwen3.5 0.8B · Q4_K_M", spec.displayName)
        assertEquals("Qwen_Qwen3.5-0.8B-Q4_K_M.gguf", spec.fileName)
        assertEquals(579_615_840L, spec.sizeBytes)
        assertEquals(
            "fb044e93939a70469c905781334f5de1e6c8b608ced6cbc8c9249bd4127d9526",
            spec.sha256)
        assertEquals("Apache-2.0", spec.license)
        assertEquals("f36b1ea49a332ede8fe5f389bbf5b3575ef71f48", spec.sourceRevision)
        assertEquals(
            "https://huggingface.co/bartowski/Qwen_Qwen3.5-0.8B-GGUF/resolve/main/Qwen_Qwen3.5-0.8B-Q4_K_M.gguf",
            spec.downloadUrl)
        assertEquals(0.8, spec.paramsB, 0.0)
        assertEquals(15, spec.quantFileType)
    }

    @Test fun qwen25_0_5BStaysApprovedButNotDefault() {
        val spec = ModelCatalog.QWEN_2_5_0_5B_INSTRUCT
        assertTrue(ModelCatalog.approved.contains(spec))
        assertNotEquals(ModelCatalog.default, spec)
        assertEquals("qwen2.5-0.5b-instruct-q4_k_m.gguf", spec.fileName)
        assertEquals(491_400_032L, spec.sizeBytes)
    }

    @Test fun approvedListIsDefaultFirstThenLegacy() {
        assertEquals(
            listOf(ModelCatalog.QWEN_3_5_0_8B, ModelCatalog.QWEN_2_5_0_5B_INSTRUCT),
            ModelCatalog.approved)
    }

    @Test fun everyApprovedEntryHasAWellFormedPin() {
        for (spec in ModelCatalog.approved) {
            assertTrue(spec.sha256.matches(Regex("[0-9a-f]{64}")))
            assertTrue(spec.sizeBytes in 1..ModelStorageManager.MAX_MODEL_BYTES)
            assertFalse(spec.fileName.contains("/"))
            assertTrue(spec.fileName.endsWith(".gguf"))
        }
    }
}
