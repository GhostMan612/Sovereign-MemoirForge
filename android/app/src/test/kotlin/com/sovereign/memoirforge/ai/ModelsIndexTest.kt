// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.junit.Assert.*
import org.junit.Test

class ModelsIndexTest {
    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)

    private fun entry(file: String, sha: String) = IndexEntry(
        file = file, name = file, sourceUrl = "https://example.invalid/x",
        sha256 = sha, paramsB = 0.5, quant = "MOSTLY_Q4_K_M", bytes = 1000,
        addedBy = "com.sovereign.memoirforge", addedAt = "2026-12-06T00:00:00Z",
        verifiedAt = "2026-12-06T00:00:00Z"
    )

    @Test fun parseIgnoresEntriesWithoutHashAndPathFilenames() {
        val text = """
            {"version":1,"updated_at":"2026-12-06T00:00:00Z","updated_by":"com.x",
             "models":[
               {"file":"good.gguf","name":"Good","sha256":"$shaA","params_b":0.5,"quant":"MOSTLY_Q4_K_M","bytes":1000,"extra_field":"ignored"},
               {"file":"no-hash.gguf","name":"No hash","params_b":0.5},
               {"file":"../escape.gguf","name":"Escape","sha256":"$shaB"},
               {"file":"sub/dir.gguf","name":"Sub","sha256":"$shaB"}
             ]}
        """.trimIndent()
        val parsed = ModelsIndex.parse(text)
        assertEquals(1, parsed.size)
        assertEquals("good.gguf", parsed[0].file)
        assertEquals(shaA, parsed[0].sha256)
    }

    @Test fun parseMalformedJsonIsEmptyNotThrow() {
        assertTrue(ModelsIndex.parse("not json").isEmpty())
        assertTrue(ModelsIndex.parse("").isEmpty())
        assertTrue(ModelsIndex.parse("{}").isEmpty())
    }

    @Test fun mergeIsLastWriterWinsKeyedBySha256() {
        val existing = listOf(entry("old.gguf", shaA))
        val incoming = listOf(entry("new.gguf", shaA), entry("other.gguf", shaB))
        val merged = ModelsIndex.merge(existing, incoming)
        assertEquals(2, merged.size)
        assertEquals("new.gguf", merged.first { it.sha256 == shaA }.file)
        assertEquals("other.gguf", merged.first { it.sha256 == shaB }.file)
        // Stable order: sorted by filename.
        assertEquals(listOf("new.gguf", "other.gguf"), merged.map { it.file })
    }

    @Test fun serializeParseRoundTrip() {
        val entries = listOf(entry("b.gguf", shaB), entry("a.gguf", shaA))
        val text = ModelsIndex.serialize(entries, "com.sovereign.memoirforge", "2026-12-06T00:00:00Z")
        val parsed = ModelsIndex.parse(text)
        assertEquals(2, parsed.size)
        assertEquals(shaA, parsed.first { it.file == "a.gguf" }.sha256)
        assertEquals("com.sovereign.memoirforge", parsed.first().addedBy)
    }
}
