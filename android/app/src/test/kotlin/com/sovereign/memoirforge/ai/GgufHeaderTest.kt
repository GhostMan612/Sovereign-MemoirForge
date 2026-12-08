// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

/**
 * GGUF header parser tests. The synthetic files below are built byte-for-byte
 * in the GGUF v3 (and v1) layout verified against ggml docs/gguf.md — magic,
 * version, counts, KV pairs, tensor infos — so the tests prove the parser
 * reads the real format, not just its own output.
 */
class GgufHeaderTest {

    /** Minimal writer for little-endian GGUF bytes. */
    private class Builder(val version: Int = 3) {
        private val out = ByteArrayOutputStream()
        fun u8(v: Int) = out.write(v)
        fun u16(v: Int) {
            out.write(v and 0xff)
            out.write((v shr 8) and 0xff)
        }
        fun u32(v: Int) {
            for (i in 0 until 4) out.write((v shr (8 * i)) and 0xff)
        }
        fun u64(v: Long) {
            for (i in 0 until 8) out.write(((v shr (8 * i)) and 0xff).toInt())
        }
        fun count(v: Long) = if (version >= 2) u64(v) else u32(v.toInt())
        fun bytes(raw: ByteArray) = out.write(raw)
        fun string(s: String) {
            val raw = s.toByteArray(Charsets.UTF_8)
            count(raw.size.toLong())
            bytes(raw)
        }
        fun kvString(key: String, value: String) {
            string(key)
            u32(8)
            string(value)
        }
        fun kvU32(key: String, value: Int) {
            string(key)
            u32(4)
            u32(value)
        }
        fun kvU64(key: String, value: Long) {
            string(key)
            u32(10)
            u64(value)
        }
        fun kvArrayOfStrings(key: String, values: List<String>) {
            string(key)
            u32(9) // ARRAY
            u32(8) // STRING elements
            count(values.size.toLong())
            values.forEach { string(it) }
        }
        fun tensor(name: String, dims: LongArray, type: Int = 1) {
            string(name)
            u32(dims.size)
            dims.forEach { u64(it) }
            u32(type)
            u64(0)
        }
        fun build(): ByteArray = out.toByteArray()
    }

    private fun minimalV3(): ByteArray {
        val b = Builder(3)
        b.bytes("GGUF".toByteArray())
        b.u32(3)
        b.u64(2) // tensor_count
        b.u64(5) // metadata_kv_count
        b.kvString("general.name", "Qwen2.5-0.5B")
        b.kvString("general.architecture", "qwen2")
        b.kvU32("general.file_type", 15)
        b.kvU64("qwen2.block_count", 24)
        b.kvU64("qwen2.embedding_length", 896)
        b.tensor("token_embd.weight", longArrayOf(896, 151936))
        b.tensor("blk.0.attn_q.weight", longArrayOf(896, 896))
        return b.build()
    }

    @Test fun parsesNameArchQuantParamsLayersAndHidden() {
        val result = GgufHeader.parse(ByteArrayInputStream(minimalV3()))
        assertTrue(result is GgufHeaderResult.Parsed)
        val info = (result as GgufHeaderResult.Parsed).info
        assertEquals(3, info.version)
        assertEquals(2L, info.tensorCount)
        assertEquals(5L, info.metadataKvCount)
        assertEquals("Qwen2.5-0.5B", info.name)
        assertEquals("qwen2", info.architecture)
        assertEquals(15, info.fileType)
        assertEquals("MOSTLY_Q4_K_M", info.quantName)
        assertEquals(4.85, info.quantBitsPerParam!!, 0.001)
        // 896×151936 + 896×896 = 136,937,472 params.
        assertEquals(0.136937472, info.paramsB!!, 1e-9)
        assertEquals(ParamsSource.TENSOR_SUM, info.paramsSource)
        assertEquals(24, info.layers)
        assertEquals(896, info.hidden)
    }

    @Test fun badMagicIsUnrecognized() {
        val bytes = minimalV3().copyOf()
        bytes[0] = 'X'.code.toByte()
        val result = GgufHeader.parse(ByteArrayInputStream(bytes))
        assertTrue(result is GgufHeaderResult.Unrecognized)
    }

    @Test fun truncatedMidMetadataIsUnrecognized() {
        val bytes = minimalV3().copyOf(40)
        val result = GgufHeader.parse(ByteArrayInputStream(bytes))
        assertTrue(result is GgufHeaderResult.Unrecognized)
    }

    @Test fun emptyFileIsUnrecognized() {
        assertTrue(GgufHeader.parse(ByteArrayInputStream(ByteArray(0))) is GgufHeaderResult.Unrecognized)
    }

    @Test fun v1LayoutParsesWithU32Counts() {
        val b = Builder(1)
        b.bytes("GGUF".toByteArray())
        b.u32(1)
        b.u32(1)
        b.u32(2)
        b.kvString("general.name", "Old")
        b.kvU32("general.file_type", 7)
        b.tensor("w", longArrayOf(1000, 1000))
        val result = GgufHeader.parse(ByteArrayInputStream(b.build()))
        assertTrue(result is GgufHeaderResult.Parsed)
        val info = (result as GgufHeaderResult.Parsed).info
        assertEquals(1, info.version)
        assertEquals("Old", info.name)
        assertEquals("MOSTLY_Q8_0", info.quantName)
        assertEquals(0.001, info.paramsB!!, 1e-9)
    }

    @Test fun unknownFileTypeParsesWithNullBits() {
        val b = Builder(3)
        b.bytes("GGUF".toByteArray())
        b.u32(3)
        b.u64(1)
        b.u64(1)
        b.kvU32("general.file_type", 99)
        b.tensor("w", longArrayOf(10))
        val result = GgufHeader.parse(ByteArrayInputStream(b.build()))
        assertTrue(result is GgufHeaderResult.Parsed)
        val info = (result as GgufHeaderResult.Parsed).info
        assertEquals("type-99", info.quantName)
        assertNull(info.quantBitsPerParam)
    }

    @Test fun truncatedTensorWalkFallsBackToCatalogParams() {
        val full = minimalV3()
        // Cut inside the second tensor info: the header is unusable for params.
        val cut = full.copyOf(full.size - 10)
        val result = GgufHeader.parse(ByteArrayInputStream(cut), catalogParamsB = 0.5)
        assertTrue(result is GgufHeaderResult.Parsed)
        val info = (result as GgufHeaderResult.Parsed).info
        assertEquals(0.5, info.paramsB!!, 1e-9)
        assertEquals(ParamsSource.CATALOG, info.paramsSource)
        assertEquals("Qwen2.5-0.5B", info.name)
    }

    @Test fun unsupportedVersionIsUnrecognized() {
        val b = Builder(3)
        b.bytes("GGUF".toByteArray())
        b.u32(9)
        b.u64(0)
        b.u64(0)
        assertTrue(GgufHeader.parse(ByteArrayInputStream(b.build())) is GgufHeaderResult.Unrecognized)
    }

    @Test fun quantBitsMatchSpecRuleOfThumb() {
        // SPEC.md §6: Q4_K_M ≈ 0.58 GB per 1B params.
        val bytesPerBillion = 1_000_000_000.0 * GgufHeader.quantBitsPerParam(15)!! / 8.0
        assertEquals(0.58, bytesPerBillion / 1_000_000_000.0, 0.03)
    }

    @Test fun parsesTrainedContextHeadsVocabAndChatTemplate() {
        val b = Builder(3)
        b.bytes("GGUF".toByteArray())
        b.u32(3)
        b.u64(1) // tensor_count
        b.u64(11) // metadata_kv_count
        b.kvString("general.name", "Qwen3.5-0.8B")
        b.kvString("general.architecture", "qwen3")
        b.kvU32("general.file_type", 15)
        b.kvU64("qwen3.block_count", 36)
        b.kvU64("qwen3.embedding_length", 1024)
        b.kvU64("qwen3.context_length", 32768)
        b.kvU32("qwen3.attention.head_count", 16)
        b.kvU32("qwen3.attention.head_count_kv", 8)
        b.kvString("tokenizer.chat_template", "{% for m in messages %}{{ m.content }}{% endfor %}")
        b.kvArrayOfStrings("tokenizer.ggml.tokens", listOf("<|endoftext|>", "Hello", " world"))
        // A non-tokens string array still parses through the generic path.
        b.kvArrayOfStrings("general.languages", listOf("en", "fr"))
        b.tensor("token_embd.weight", longArrayOf(1024, 151936))
        val result = GgufHeader.parse(ByteArrayInputStream(b.build()))
        assertTrue(result is GgufHeaderResult.Parsed)
        val info = (result as GgufHeaderResult.Parsed).info
        assertEquals(32768L, info.contextLength)
        assertEquals(16, info.headCount)
        assertEquals(8, info.headCountKv)
        assertEquals(3, info.vocabSize)
        assertEquals("{% for m in messages %}{{ m.content }}{% endfor %}", info.chatTemplate)
        assertFalse(info.supportsThinking)
    }

    @Test fun chatTemplateWithThinkMarkerReportsSupportsThinking() {
        val b = Builder(3)
        b.bytes("GGUF".toByteArray())
        b.u32(3)
        b.u64(1)
        b.u64(2)
        b.kvString("general.name", "Thinker")
        b.kvString("tokenizer.chat_template", "{% if thinking %}<think>{% endif %}")
        b.tensor("w", longArrayOf(10))
        val result = GgufHeader.parse(ByteArrayInputStream(b.build()))
        assertTrue(result is GgufHeaderResult.Parsed)
        val info = (result as GgufHeaderResult.Parsed).info
        assertTrue(info.supportsThinking)
    }

    @Test fun newFileTypesHaveNamesAndBits() {
        // Names from llama.cpp include/llama.h enum llama_ftype (MIT);
        // bpw from upstream FileType.kt labels + tools/quantize/quantize.cpp.
        val expected = listOf(
            19 to ("MOSTLY_IQ2_XXS" to 2.06),
            20 to ("MOSTLY_IQ2_XS" to 2.31),
            22 to ("MOSTLY_IQ3_XS" to 3.30),
            23 to ("MOSTLY_IQ3_XXS" to 3.06),
            24 to ("MOSTLY_IQ1_S" to 1.56),
            25 to ("MOSTLY_IQ4_NL" to 4.5),
            26 to ("MOSTLY_IQ3_S" to 3.44),
            27 to ("MOSTLY_IQ3_M" to 3.66),
            28 to ("MOSTLY_IQ2_S" to 2.50),
            29 to ("MOSTLY_IQ2_M" to 2.70),
            30 to ("MOSTLY_IQ4_XS" to 4.25),
            31 to ("MOSTLY_IQ1_M" to 1.75),
            32 to ("MOSTLY_BF16" to 16.0),
            36 to ("MOSTLY_TQ1_0" to 1.69),
            37 to ("MOSTLY_TQ2_0" to 2.06),
            38 to ("MOSTLY_MXFP4_MOE" to 4.25),
            39 to ("MOSTLY_NVFP4" to 4.5),
            40 to ("MOSTLY_Q1_0" to 1.125),
            41 to ("MOSTLY_Q2_0" to 2.25),
            42 to ("MOSTLY_F8_E4M3" to 8.0)
        )
        for ((code, nameAndBits) in expected) {
            val (name, bits) = nameAndBits
            assertEquals(name, GgufHeader.fileTypeName(code))
            assertEquals(bits, GgufHeader.quantBitsPerParam(code)!!, 0.001)
        }
        // Retired upstream values stay unknown, as before.
        assertEquals("type-33", GgufHeader.fileTypeName(33))
        assertNull(GgufHeader.quantBitsPerParam(33))
        // Q2_K_S has no published bpw upstream: the suggester must not guess.
        assertEquals("MOSTLY_Q2_K_S", GgufHeader.fileTypeName(21))
        assertNull(GgufHeader.quantBitsPerParam(21))
    }
}
