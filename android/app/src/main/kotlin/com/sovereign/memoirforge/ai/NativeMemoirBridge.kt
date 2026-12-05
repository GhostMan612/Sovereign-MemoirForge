// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import org.json.JSONObject

data class NativeLoadStats(val loadMs: Long, val modelLoadCount: Long, val rssKiB: Long)
data class NativePrefixStats(val prefixMs: Long, val prefixTokens: Int, val cacheHit: Boolean, val modelLoadCount: Long)
data class NativeGeneration(
    val output: String, val prefixMs: Long, val suffixMs: Long, val generationMs: Long,
    val firstTokenMs: Long, val generatedTokens: Int, val tokensPerSecond: Double, val peakRssKiB: Long,
    val prefixTokens: Int, val suffixTokens: Int, val modelLoadCount: Long, val cacheHit: Boolean
)

interface NativeMemoirBridge {
    val available: Boolean
    fun load(path: String, context: Int, threads: Int): NativeLoadStats
    fun encodePrefix(prefix: String, expectedEpoch: Long): NativePrefixStats
    fun countTokens(prefix: String, suffix: String): Int
    fun generateConstrained(suffix: String, grammar: String, maxTokens: Int, expectedEpoch: Long): NativeGeneration
    fun currentEpoch(): Long
    fun cancel()
    fun unload()
}

class JniMemoirBridge : NativeMemoirBridge {
    override val available = runCatching { NativeMethods.ensureLoaded(); true }.getOrDefault(false)
    override fun load(path: String, context: Int, threads: Int): NativeLoadStats =
        json(NativeMethods.load(path.toByteArray(Charsets.UTF_8), context, threads)).let {
            NativeLoadStats(it.getLong("load_ms"), it.getLong("model_load_count"), it.getLong("rss_kib"))
        }
    override fun encodePrefix(prefix: String, expectedEpoch: Long): NativePrefixStats =
        json(NativeMethods.encodePrefix(prefix.toByteArray(Charsets.UTF_8), expectedEpoch)).let {
            NativePrefixStats(it.getLong("prefix_ms"), it.getInt("prefix_tokens"), it.getBoolean("cache_hit"),
                it.getLong("model_load_count"))
        }
    override fun countTokens(prefix: String, suffix: String): Int =
        NativeMethods.countTokens(prefix.toByteArray(Charsets.UTF_8), suffix.toByteArray(Charsets.UTF_8))
    override fun generateConstrained(suffix: String, grammar: String, maxTokens: Int, expectedEpoch: Long): NativeGeneration =
        json(NativeMethods.generateConstrained(suffix.toByteArray(Charsets.UTF_8),
            grammar.toByteArray(Charsets.UTF_8), maxTokens, expectedEpoch)).let {
            NativeGeneration(it.getString("output"), it.getLong("prefix_ms"), it.getLong("suffix_ms"),
                it.getLong("generation_ms"), it.getLong("first_token_ms"), it.getInt("generated_tokens"),
                it.getDouble("tokens_per_second"), it.getLong("peak_rss_kib"), it.getInt("prefix_tokens"),
                it.getInt("suffix_tokens"), it.getLong("model_load_count"), it.getBoolean("cache_hit"))
        }
    override fun currentEpoch(): Long = if (available) NativeMethods.currentEpoch() else 0L
    override fun cancel() { if (available) NativeMethods.cancel() }
    override fun unload() { if (available) NativeMethods.unload() }
    private fun json(bytes: ByteArray): JSONObject = JSONObject(bytes.toString(Charsets.UTF_8)).also {
        check(!it.has("error")) { it.optString("error") }
    }
}

internal object NativeMethods {
    init { System.loadLibrary("memoirforge_llama") }
    fun ensureLoaded() = Unit
    @JvmStatic external fun load(path: ByteArray, context: Int, threads: Int): ByteArray
    @JvmStatic external fun encodePrefix(prefix: ByteArray, expectedEpoch: Long): ByteArray
    @JvmStatic external fun countTokens(prefix: ByteArray, suffix: ByteArray): Int
    @JvmStatic external fun generateConstrained(suffix: ByteArray, grammar: ByteArray, maxTokens: Int, expectedEpoch: Long): ByteArray
    @JvmStatic external fun currentEpoch(): Long
    @JvmStatic external fun cancel()
    @JvmStatic external fun unload()
}
