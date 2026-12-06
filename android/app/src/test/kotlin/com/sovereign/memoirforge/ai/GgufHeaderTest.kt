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
}
