// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.TextView
import com.sovereign.memoirforge.ai.ChatMlPrefix
import com.sovereign.memoirforge.ai.DistilledSceneDraft
import com.sovereign.memoirforge.ai.EngineKind
import com.sovereign.memoirforge.ai.EngineStatus
import com.sovereign.memoirforge.ai.InterviewTurnContext
import com.sovereign.memoirforge.ai.JniMemoirBridge
import com.sovereign.memoirforge.ai.LlamaCppMemoirEngine
import com.sovereign.memoirforge.ai.MemoirLlmEngine
import com.sovereign.memoirforge.ai.ModelCatalog
import com.sovereign.memoirforge.ai.ModelStorageManager
import com.sovereign.memoirforge.ai.NativeMemoirBridge
import com.sovereign.memoirforge.ai.PersonaPrefix
import com.sovereign.memoirforge.core.AndroidDeviceConditions
import com.sovereign.memoirforge.voice.InterviewerAction
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

@SuppressLint("SetTextI18n")
class BenchmarkActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        output = TextView(this).apply {
            text = "WO-003 benchmark running. Do not leave this screen.\n"
            setPadding(48, 48, 48, 48)
            textSize = 13f
        }
        setContentView(output)
        scope.launch {
            // M-06: cancel-only mode is the smoke script's post-install abort
            // probe (scripts/wo004-device-smoke.ps1 -Model ...): load the model,
            // start one generation, cancel it, and write wo003-cancel-probe.json.
            // The full benchmark is the default; nothing else changes.
            val cancelOnly = intent?.getStringExtra(EXTRA_MODE) == MODE_CANCEL_ONLY
            val resultFile = if (cancelOnly) "wo003-cancel-probe.json" else "wo003-benchmark.json"
            val result = runCatching { if (cancelOnly) cancelProbe() else benchmark() }
            result.exceptionOrNull()?.let { failure ->
                Log.e("MemoirForgeBenchmark", "Benchmark failed", failure)
                runCatching {
                    File(getExternalFilesDir(null), resultFile).writeText(
                        JSONObject().put("error", failure.stackTraceToString()).toString(2), Charsets.UTF_8)
                }
            }
            runOnUiThread {
                output.text = result.map { "WO-003 benchmark complete.\n\n$it" }
                    .getOrElse { "WO-003 benchmark failed: ${it.message}" }
            }
        }
    }

    companion object {
        /**
         * Pack 9 abort SLA (M-06): a mid-generation cancel must land in under
         * 500 ms wall time. Recorded in the cancel block of every benchmark
         * artifact as `sla_ms` and asserted by scripts/wo003-benchmark.ps1 —
         * never a JVM number (the JVM fake's cancel is synchronous and would
         * prove nothing).
         */
        const val ABORT_SLA_MS = 500L
        const val EXTRA_MODE = "memoirforge.benchmark.mode"
        const val MODE_CANCEL_ONLY = "cancel-only"
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun benchmark(): String {
        val spec = ModelCatalog.default
        val manager = ModelStorageManager(File(filesDir, "models"))
        val source = File(getExternalFilesDir(null), "wo003-model.gguf")
        val report = JSONObject()
            .put("device", Build.MODEL)
            .put("android", Build.VERSION.RELEASE)
            .put("abi", Build.SUPPORTED_ABIS.joinToString(","))
            .put("model", spec.displayName)
            .put("model_bytes", spec.sizeBytes)
            .put("model_sha256", spec.sha256)
            .put("model_license", spec.license)
            .put("os_page_cache", "Not flushed. cold_load_ms is process-cold model instantiation, not an OS-cold disk measurement.")

        val imported = manager.installed(spec)
        val verified = imported != null && manager.verifyHash(imported)
        val install = JSONObject()
        val model = if (verified) {
            install.put("imported", false).put("verified_existing", true)
            imported!!
        } else {
            require(source.isFile) { "Push ${spec.fileName} to ${source.absolutePath} before benchmarking" }
            val start = SystemClock.elapsedRealtime()
            val fresh = manager.import(FileInputStream(source), spec)
            install.put("imported", true).put("verified_existing", false)
                .put("import_wall_ms", SystemClock.elapsedRealtime() - start)
            fresh
        }
        report.put("install", install)
        require(manager.verifyHash(model)) { "Imported model failed post-import SHA-256 verification" }

        val bridge = JniMemoirBridge()
        val conditions = AndroidDeviceConditions(this)
        val fallback = BenchmarkFallback()
        val engine = LlamaCppMemoirEngine(bridge, fallback, conditions,
            manager, assets.open("interviewer_actions_schema.json").bufferedReader().use { it.readText() })
        val firstPrefix = persona("soul-a", "intent-a", "memory-a")
        val changedPrefix = persona("soul-a", "intent-a", "memory-b with one added detail")
        val firstPrefixText = ChatMlPrefix.build(firstPrefix)

        val loadStart = SystemClock.elapsedRealtime()
        engine.loadModel(model.file.absolutePath, 2048, 2).getOrThrow()
        val loadWall = SystemClock.elapsedRealtime() - loadStart
        val loaded = engine.status.value
        require(loaded.modelLoaded) { loaded.fallbackReason ?: "Model did not load" }
        report.put("cold_load", JSONObject()
            .put("wall_ms", loadWall)
            .put("model_load_count", loaded.modelLoadCount)
            .put("model_rss_kib_after_load", loaded.peakRssKiB))

        val prefixStart = SystemClock.elapsedRealtime()
        engine.updatePersonaPrefix(firstPrefix).getOrThrow()
        val prefixWall = SystemClock.elapsedRealtime() - prefixStart
        val encoded = engine.status.value
        report.put("prefix_cold_encode", JSONObject()
            .put("wall_ms", prefixWall)
            .put("native_prefix_ms", encoded.prefixMs)
            .put("prefix_tokens", encoded.prefixTokens)
            .put("cache_hit", encoded.prefixCacheHit)
            .put("model_load_count", encoded.modelLoadCount))

        val cacheStart = SystemClock.elapsedRealtime()
        val nativeCache = bridge.encodePrefix(firstPrefixText, bridge.currentEpoch())
        report.put("prefix_native_cache_hit", JSONObject()
            .put("wall_ms", SystemClock.elapsedRealtime() - cacheStart)
            .put("native_prefix_ms", nativeCache.prefixMs)
            .put("prefix_tokens", nativeCache.prefixTokens)
            .put("cache_hit", nativeCache.cacheHit)
            .put("model_load_count", nativeCache.modelLoadCount))

        val repeatStart = SystemClock.elapsedRealtime()
        engine.updatePersonaPrefix(firstPrefix).getOrThrow()
        report.put("apply_unchanged", JSONObject()
            .put("wall_ms", SystemClock.elapsedRealtime() - repeatStart)
            .put("model_load_count", engine.status.value.modelLoadCount))

        val firstTurn = evaluate(engine, "I remember the kitchen at 14 Maple Street. My mother Ada stood by the stove in 1974.")
        report.put("turn_cold_prefill", firstTurn)
        val warmTurn = evaluate(engine, "The stove was warm and the window fogged. What should I say next about that evening?")
        report.put("turn_warm_prefill", warmTurn)

        val applyStart = SystemClock.elapsedRealtime()
        engine.updatePersonaPrefix(changedPrefix).getOrThrow()
        val applyWall = SystemClock.elapsedRealtime() - applyStart
        val applied = engine.status.value
        report.put("apply_changed_prefix", JSONObject()
            .put("wall_ms", applyWall)
            .put("native_prefix_ms", applied.prefixMs)
            .put("prefix_tokens", applied.prefixTokens)
            .put("cache_hit", applied.prefixCacheHit)
            .put("model_load_count", applied.modelLoadCount))

        val cancelStart = SystemClock.elapsedRealtime()
        val pending = scope.async {
            engine.evaluateTurn(InterviewTurnContext(3,
                "I can still hear the radio in the front room.", emptyList(), emptyList(), emptyList()))
        }
        delay(150)
        engine.cancelInference()
        val cancelled = pending.await().getOrThrow()
        report.put("cancel", JSONObject()
            .put("sla_ms", ABORT_SLA_MS)
            .put("wall_ms", SystemClock.elapsedRealtime() - cancelStart)
            .put("returned_action", cancelled::class.simpleName)
            .put("last_turn_engine", engine.status.value.lastTurnEngine?.name)
            .put("fallback_reason", engine.status.value.fallbackReason ?: JSONObject.NULL)
            .put("model_load_count", engine.status.value.modelLoadCount))

        val recovery = evaluate(engine, "The radio was playing softly in the front room while the rain started.")
        report.put("turn_after_cancel", recovery)

        val memory = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        report.put("rss", JSONObject()
            .put("native_peak_rss_kib", engine.status.value.peakRssKiB)
            .put("total_mem_kib", memory.totalMem / 1024)
            .put("avail_mem_kib", memory.availMem / 1024)
            .put("low_memory", memory.lowMemory))
        report.put("final_model_load_count", engine.status.value.modelLoadCount)
        report.put("thermal_status", conditions.capabilities().thermalStatus)
        report.put("engine_badge", engine.status.value.badge)

        engine.unload()
        val destination = File(getExternalFilesDir(null), "wo003-benchmark.json")
        destination.writeText(report.toString(2), Charsets.UTF_8)
        Log.i("MemoirForgeBenchmark", report.toString())
        return "${destination.absolutePath}\n\n${report.toString(2)}"
    }

    /**
     * M-06 cancel-only probe, run by the device-smoke script with
     * `--es memoirforge.benchmark.mode cancel-only`: load the verified model,
     * start one generation, cancel it after 150 ms, and write
     * wo003-cancel-probe.json with the cancel wall time and fallback reason.
     * The model setup is deliberately the same shape as benchmark() (the full
     * benchmark additionally records the install reporting); the cancel
     * measurement itself is identical.
     */
    private suspend fun cancelProbe(): String {
        val spec = ModelCatalog.default
        val manager = ModelStorageManager(File(filesDir, "models"))
        val source = File(getExternalFilesDir(null), "wo003-model.gguf")
        val installed = manager.installed(spec)
        val verified = installed != null && manager.verifyHash(installed)
        val model = if (verified) {
            installed!!
        } else {
            require(source.isFile) { "Push ${spec.fileName} to ${source.absolutePath} before benchmarking" }
            manager.import(FileInputStream(source), spec)
        }
        require(manager.verifyHash(model)) { "Imported model failed post-import SHA-256 verification" }
        val bridge = JniMemoirBridge()
        val conditions = AndroidDeviceConditions(this)
        val fallback = BenchmarkFallback()
        val engine = LlamaCppMemoirEngine(bridge, fallback, conditions,
            manager, assets.open("interviewer_actions_schema.json").bufferedReader().use { it.readText() })
        engine.loadModel(model.file.absolutePath, 2048, 2).getOrThrow()
        val loaded = engine.status.value
        require(loaded.modelLoaded) { loaded.fallbackReason ?: "Model did not load" }
        val cancelStart = SystemClock.elapsedRealtime()
        val pending = scope.async {
            engine.evaluateTurn(InterviewTurnContext(3,
                "I can still hear the radio in the front room.", emptyList(), emptyList(), emptyList()))
        }
        delay(150)
        engine.cancelInference()
        val cancelled = pending.await().getOrThrow()
        val report = JSONObject()
            .put("mode", MODE_CANCEL_ONLY)
            .put("device", Build.MODEL)
            .put("android", Build.VERSION.RELEASE)
            .put("model", spec.displayName)
            .put("model_bytes", spec.sizeBytes)
            .put("cancel", JSONObject()
                .put("sla_ms", ABORT_SLA_MS)
                .put("wall_ms", SystemClock.elapsedRealtime() - cancelStart)
                .put("returned_action", cancelled::class.simpleName)
                .put("last_turn_engine", engine.status.value.lastTurnEngine?.name)
                .put("fallback_reason", engine.status.value.fallbackReason ?: JSONObject.NULL)
                .put("model_load_count", engine.status.value.modelLoadCount))
        engine.unload()
        val destination = File(getExternalFilesDir(null), "wo003-cancel-probe.json")
        destination.writeText(report.toString(2), Charsets.UTF_8)
        Log.i("MemoirForgeBenchmark", report.toString())
        return "${destination.absolutePath}\n\n${report.toString(2)}"
    }

    private suspend fun evaluate(engine: LlamaCppMemoirEngine, text: String): JSONObject {
        val start = SystemClock.elapsedRealtime()
        val action = engine.evaluateTurn(InterviewTurnContext(2, text, emptyList(), emptyList(), emptyList()))
            .getOrThrow()
        val status = engine.status.value
        return JSONObject()
            .put("wall_ms", SystemClock.elapsedRealtime() - start)
            .put("action", actionName(action))
            .put("suffix_ms", status.lastSuffixMs)
            .put("first_token_ms", status.lastFirstTokenMs)
            .put("generation_ms", status.lastGenerationMs)
            .put("generated_tokens", status.lastGeneratedTokens)
            .put("tokens_per_second", status.lastTokensPerSecond)
            .put("native_peak_rss_kib", status.peakRssKiB)
            .put("last_turn_engine", status.lastTurnEngine?.name ?: EngineKind.DETERMINISTIC.name)
            .put("fallback_reason", status.fallbackReason ?: JSONObject.NULL)
            .put("model_load_count", status.modelLoadCount)
    }

    private fun actionName(action: InterviewerAction): String = when (action) {
        InterviewerAction.ListenMore -> "LISTEN_MORE"
        is InterviewerAction.Probe -> "PROBE"
        is InterviewerAction.EchoBack -> "ECHO_BACK"
        is InterviewerAction.LogMetadata -> "LOG_METADATA"
        is InterviewerAction.FlagContradiction -> "FLAG_CONTRADICTION"
    }

    private fun persona(soul: String, intent: String, memory: String): PersonaPrefix {
        val digest = MessageDigest.getInstance("SHA-256")
        listOf(soul, intent, memory).forEach {
            val bytes = it.toByteArray(Charsets.UTF_8)
            digest.update(byteArrayOf(bytes.size.toByte(), (bytes.size shr 8).toByte(), (bytes.size shr 16).toByte(),
                (bytes.size shr 24).toByte()))
            digest.update(bytes)
        }
        return PersonaPrefix(soul, intent, memory,
            digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) })
    }

    private class BenchmarkFallback : MemoirLlmEngine {
        private val _status = MutableStateFlow(EngineStatus())
        override val status = _status.asStateFlow()
        override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int) = Result.success(Unit)
        override suspend fun updatePersonaPrefix(prefix: PersonaPrefix) = Result.success(1L)
        override suspend fun evaluateTurn(context: InterviewTurnContext) =
            Result.success(InterviewerAction.ListenMore)
        override suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float) =
            Result.success(DistilledSceneDraft("canned", rawUtterances.joinToString("\n\n"), emptyList(), emptyList()))
        override suspend fun unload() = Unit
    }
}
