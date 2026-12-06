// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.InputStream

/**
 * Pure GGUF header parser (spec ~/workspace/shared-gguf-store/SPEC.md §5).
 *
 * Layout, verified against the GGUF spec (ggml docs/gguf.md, v3 current):
 * magic "GGUF" u32 LE, version u32 LE, tensor_count u64 LE (v2/v3; u32 in v1),
 * metadata_kv_count u64 LE (v2/v3; u32 in v1), then KV pairs, then tensor infos.
 * A KV pair is a length-prefixed key string, a u32 value-type tag, and the value.
 * A tensor info is a name string, a u32 dimension count, u64 dimensions,
 * a u32 ggml type, and a u64 offset. All integers little-endian.
 *
 * The parser reads sequentially from the stream and stops as soon as the
 * tensor infos end — tensor weights (the gigabytes) are never read — and it
 * never reads more than [MAX_HEADER_BYTES] in total. It never throws for a
 * malformed file: it returns [GgufHeaderResult.Unrecognized] so the scanner
 * can list the file as unrecognized instead of crashing the scan.
 */
data class GgufHeaderInfo(
    val version: Int,
    val tensorCount: Long,
    val metadataKvCount: Long,
    val name: String?,
    val architecture: String?,
    val fileType: Int?,
    val quantName: String?,
    val quantBitsPerParam: Double?,
    val paramsB: Double?,
    val layers: Int?,
    val hidden: Int?,
    val paramsSource: ParamsSource
)

enum class ParamsSource { TENSOR_SUM, CATALOG }

sealed interface GgufHeaderResult {
    data class Parsed(val info: GgufHeaderInfo) : GgufHeaderResult
    data class Unrecognized(val reason: String) : GgufHeaderResult
}

object GgufHeader {
    const val MAX_HEADER_BYTES = 16L * 1024L * 1024L
    private const val MAX_TENSORS = 1_000_000L
    private const val MAX_KV_PAIRS = 1_000_000L
    private const val MAX_STRING_BYTES = 1L * 1024L * 1024L

    /** GGUF `general.file_type` values (ggml docs/gguf.md). */
    fun fileTypeName(type: Int): String = when (type) {
        0 -> "ALL_F32"
        1 -> "MOSTLY_F16"
        2 -> "MOSTLY_Q4_0"
        3 -> "MOSTLY_Q4_1"
        4 -> "MOSTLY_Q4_1_SOME_F16"
        7 -> "MOSTLY_Q8_0"
        8 -> "MOSTLY_Q5_0"
        9 -> "MOSTLY_Q5_1"
        10 -> "MOSTLY_Q2_K"
        11 -> "MOSTLY_Q3_K_S"
        12 -> "MOSTLY_Q3_K_M"
        13 -> "MOSTLY_Q3_K_L"
        14 -> "MOSTLY_Q4_K_S"
        15 -> "MOSTLY_Q4_K_M"
        16 -> "MOSTLY_Q5_K_S"
        17 -> "MOSTLY_Q5_K_M"
        18 -> "MOSTLY_Q6_K"
        else -> "type-$type"
    }

    /**
     * Effective bits per parameter for the file type, for the fit estimate
     * (SPEC.md §6: Q4_K_M ≈ 0.58 GB per 1B params as the rule of thumb —
     * 1e9 × 4.85 / 8 ≈ 0.61 GB before the 1.15 safety factor and KV reserve).
     * Unknown types return null: the suggester must not guess a fit for them.
     */
    fun quantBitsPerParam(type: Int): Double? = when (type) {
        0 -> 32.0
        1 -> 16.0
        2, 3 -> 4.5
        7 -> 8.5
        8, 9 -> 5.5
        10 -> 2.7
        11, 12, 13 -> 3.9
        14 -> 4.3
        15 -> 4.85
        16 -> 5.3
        17 -> 5.54
        18 -> 6.56
        else -> null
    }

    /**
     * Parse the header from [input]. [catalogParamsB] is used only when the
     * tensor-info walk is unavailable (SPEC.md §5) and is recorded as the source.
     */
    fun parse(input: InputStream, catalogParamsB: Double? = null): GgufHeaderResult {
        val cursor = StreamCursor(input)
        return try {
            parseCursor(cursor, catalogParamsB)
        } catch (failure: Exception) {
            GgufHeaderResult.Unrecognized("Cannot read the header: ${failure.message}")
        }
    }

    private fun parseCursor(cursor: StreamCursor, catalogParamsB: Double?): GgufHeaderResult {
        val magic = cursor.bytes(4) ?: return GgufHeaderResult.Unrecognized("Truncated magic")
        if (!magic.contentEquals("GGUF".toByteArray(Charsets.US_ASCII))) {
            return GgufHeaderResult.Unrecognized("Missing GGUF magic")
        }
        val version = cursor.u32() ?: return GgufHeaderResult.Unrecognized("Truncated version")
        if (version !in 1..3) return GgufHeaderResult.Unrecognized("Unsupported GGUF version $version")
        // v1 counts and string lengths are u32; v2+ are u64.
        val wide = version >= 2
        val tensorCount = cursor.count(wide) ?: return GgufHeaderResult.Unrecognized("Truncated tensor count")
        val kvCount = cursor.count(wide) ?: return GgufHeaderResult.Unrecognized("Truncated metadata count")
        if (tensorCount < 0 || tensorCount > MAX_TENSORS) {
            return GgufHeaderResult.Unrecognized("Implausible tensor count $tensorCount")
        }
        if (kvCount < 0 || kvCount > MAX_KV_PAIRS) {
            return GgufHeaderResult.Unrecognized("Implausible metadata count $kvCount")
        }
        var name: String? = null
        var architecture: String? = null
        var fileType: Int? = null
        var layers: Int? = null
        var hidden: Int? = null
        repeat(kvCount.toInt()) {
            val key = cursor.string(wide) ?: return GgufHeaderResult.Unrecognized("Truncated metadata key")
            val type = cursor.u32() ?: return GgufHeaderResult.Unrecognized("Truncated metadata value type")
            val value = cursor.value(type, wide)
                ?: return GgufHeaderResult.Unrecognized("Truncated metadata value for key $key")
            when (key) {
                "general.name" -> if (value is String) name = value
                "general.architecture" -> if (value is String) architecture = value
                "general.file_type" -> if (value is Number) fileType = value.toInt()
                // Architecture hyperparameters live under "<arch>.block_count" (layers)
                // and "<arch>.embedding_length" (hidden size); the arch name is only
                // known after general.architecture is read, so match the suffix.
                else -> {
                    if (key.endsWith(".block_count") && value is Number) layers = value.toInt()
                    if (key.endsWith(".embedding_length") && value is Number) hidden = value.toInt()
                }
            }
        }
        var params = 0L
        var walked = true
        for (tensorIndex in 0 until tensorCount.toInt()) {
            if (!walked) break
            if (cursor.string(wide) == null) {
                walked = false
                break
            }
            val nDims = cursor.u32()
            if (nDims == null || nDims > 8) {
                walked = false
                break
            }
            var elements = 1L
            for (dimIndex in 0 until nDims.toInt()) {
                val dim = cursor.u64()
                if (dim == null || dim <= 0 || dim > 1_000_000_000L) {
                    walked = false
                    break
                }
                elements = elements.saturatingMul(dim)
            }
            if (!walked) break
            params = params.saturatingAdd(elements)
            if (cursor.u32() == null || cursor.u64() == null) { // ggml type, offset
                walked = false
                break
            }
        }
        val paramsB: Double?
        val source: ParamsSource
        if (walked && params > 0) {
            paramsB = params / 1_000_000_000.0
            source = ParamsSource.TENSOR_SUM
        } else if (catalogParamsB != null) {
            paramsB = catalogParamsB
            source = ParamsSource.CATALOG
        } else {
            paramsB = null
            source = ParamsSource.TENSOR_SUM
        }
        val bits = fileType?.let { quantBitsPerParam(it) }
        return GgufHeaderResult.Parsed(
            GgufHeaderInfo(
                version = version, tensorCount = tensorCount, metadataKvCount = kvCount,
                name = name, architecture = architecture, fileType = fileType,
                quantName = fileType?.let { fileTypeName(it) }, quantBitsPerParam = bits,
                paramsB = paramsB, layers = layers, hidden = hidden, paramsSource = source
            )
        )
    }

    private fun Long.saturatingMul(other: Long): Long {
        if (this == 0L || other == 0L) return 0L
        if (this > Long.MAX_VALUE / other) return Long.MAX_VALUE
        return this * other
    }

    private fun Long.saturatingAdd(other: Long): Long {
        if (Long.MAX_VALUE - this < other) return Long.MAX_VALUE
        return this + other
    }

    /**
     * Sequential little-endian reader over a stream. Every read returns null
     * past EOF or past [MAX_HEADER_BYTES]; the cap is enforced on total bytes
     * read so a hostile file cannot make the scanner read unbounded input.
     */
    private class StreamCursor(private val input: InputStream) {
        private var total = 0L
        private var overCap = false

        fun bytes(n: Int): ByteArray? {
            if (n < 0 || overCap) return null
            if (total + n > MAX_HEADER_BYTES) {
                overCap = true
                return null
            }
            val out = ByteArray(n)
            var offset = 0
            while (offset < n) {
                val read = input.read(out, offset, n - offset)
                if (read < 0) return null
                offset += read
            }
            total += n
            return out
        }

        fun u16(): Int? {
            val raw = bytes(2) ?: return null
            return (raw[0].toInt() and 0xff) or ((raw[1].toInt() and 0xff) shl 8)
        }

        fun u32(): Int? {
            val raw = bytes(4) ?: return null
            var value = 0
            for (i in 0 until 4) value = value or ((raw[i].toInt() and 0xff) shl (8 * i))
            return value
        }

        fun u64(): Long? {
            val raw = bytes(8) ?: return null
            var value = 0L
            for (i in 0 until 8) value = value or ((raw[i].toLong() and 0xff) shl (8 * i))
            return value
        }

        /** A count/length: u64 on v2+, u32 on v1. */
        fun count(wide: Boolean): Long? = if (wide) u64() else u32()?.toLong()?.and(0xffffffffL)

        fun string(wide: Boolean): String? {
            val length = count(wide) ?: return null
            if (length < 0 || length > MAX_STRING_BYTES) return null
            val raw = bytes(length.toInt()) ?: return null
            return raw.toString(Charsets.UTF_8)
        }

        /** Read one metadata value of GGUF value-type [type]; null when truncated. */
        fun value(type: Int, wide: Boolean): Any? {
            return when (type) {
            0 -> bytes(1)?.firstOrNull()?.toInt()?.and(0xff) // UINT8
            1 -> bytes(1)?.firstOrNull()?.toInt() // INT8
            2 -> u16() // UINT16
            3 -> u16()?.let { if (it >= 0x8000) it - 0x10000 else it } // INT16
            4 -> u32() // UINT32
            5 -> u32() // INT32
            6 -> u32()?.let { Float.fromBits(it) } // FLOAT32
            7 -> bytes(1)?.firstOrNull()?.let { it != 0.toByte() } // BOOL
            8 -> string(wide) // STRING
            9 -> { // ARRAY: element type u32, count u64/u32, elements
                val elementType = u32() ?: return null
                val count = count(wide) ?: return null
                if (count < 0 || count > 1_000_000L) return null
                var last: Any? = null
                repeat(count.toInt()) {
                    last = value(elementType, wide) ?: return null
                }
                last
            }
            10 -> u64() // UINT64
            11 -> u64() // INT64
            12 -> u64()?.let { Double.fromBits(it) } // FLOAT64
            else -> null
            }
        }
    }
}
