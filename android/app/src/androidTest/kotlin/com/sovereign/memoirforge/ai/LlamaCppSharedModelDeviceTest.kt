// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sovereign.memoirforge.core.DeviceCapabilities
import com.sovereign.memoirforge.core.DeviceConditions
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device test tying the real store to the engine (SPEC.md §8, §13): the
 * engine loads a shared-folder model through the store's real
 * [ParcelFileDescriptor] handle, so the fd path is a genuine
 * `/proc/self/fd/<n>` opened by the Android ContentResolver — not a fake.
 * The fake bridge stands in for the native .so (a real generation needs a
 * real model + the Moto G; see
 * docs/specs/gguf-shared-store-device-checks.md). Runs on device/emulator
 * only; CI does not run instrumentation tests.
 */
@RunWith(AndroidJUnit4::class)
class LlamaCppSharedModelDeviceTest {
    private lateinit var context: Context
    private lateinit var parent: File
    private lateinit var sharedFolder: File
    private lateinit var legacyDir: File
    private lateinit var store: SharedGgufStore
    private lateinit var bridge: FakeBridge
    private lateinit var engine: LlamaCppMemoirEngine

    private fun tinyGguf(name: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun u32(v: Int) {
            for (i in 0 until 4) out.write((v shr (8 * i)) and 0xff)
        }
        fun u64(v: Long) {
            for (i in 0 until 8) out.write(((v shr (8 * i)) and 0xff).toInt())
        }
        fun str(s: String) {
            val raw = s.toByteArray(Charsets.UTF_8)
            u64(raw.size.toLong())
            out.write(raw)
        }
        out.write("GGUF".toByteArray())
        u32(3)
        u64(1)
        u64(1)
        str("general.name")
        u32(8)
        str(name)
        str("w")
        u32(1)
        u64(1000)
        u32(1)
        u64(0)
        return out.toByteArray()
    }

    @Before fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        parent = File(context.cacheDir, "gguf-engine-test-parent").also { it.mkdirs() }
        sharedFolder = File(parent, ".Sovereign_GGUFs").also { it.mkdirs() }
        legacyDir = File(context.cacheDir, "gguf-engine-test-legacy").also { it.mkdirs() }
        store = SharedGgufStore(context, legacyDir, DocumentFile.fromFile(sharedFolder))
        bridge = FakeBridge()
        val schema = context.assets.open("interviewer_actions_schema.json")
            .bufferedReader().use { it.readText() }
        engine = LlamaCppMemoirEngine(bridge, FakeFallback(),
            DeviceConditions { DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, 0) },
            ModelStorageManager(File(context.cacheDir, "gguf-engine-models").also { it.mkdirs() }),
            schema, sharedModels = store)
    }

    @After fun tearDown() {
        parent.deleteRecursively()
        legacyDir.deleteRecursively()
    }

    @Test fun engineLoadsSharedModelThroughARealFd() = runBlocking {
        File(sharedFolder, "tiny.gguf").writeBytes(tinyGguf("Tiny Test"))
        val model = store.scan().models[0]
        engine.loadSharedModel(model, 2048, 2)
        assertEquals(1, bridge.loadCalls)
        assertTrue(bridge.lastLoadPath!!.startsWith("/proc/self/fd/"))
        assertTrue(engine.status.value.modelLoaded)
        assertEquals("Tiny Test", engine.status.value.modelName)
        // No copy of the model exists in app-private storage after the load.
        assertTrue(File(context.filesDir, "models").listFiles().orEmpty()
            .none { it.name.endsWith(".gguf") })
        engine.unload()
        assertFalse(engine.status.value.modelLoaded)
    }

    private class FakeFallback : MemoirLlmEngine {
        private val _status = MutableStateFlow(EngineStatus())
        override val status = _status.asStateFlow()
        override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int) =
            Result.success(Unit)
        override suspend fun updatePersonaPrefix(prefix: PersonaPrefix) = Result.success(1L)
        override suspend fun evaluateTurn(context: com.sovereign.memoirforge.ai.InterviewTurnContext) =
            Result.success(com.sovereign.memoirforge.voice.InterviewerAction.ListenMore)
        override suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float) =
            Result.success(DistilledSceneDraft("Baseline", rawUtterances.joinToString("\n\n"),
                listOf("ain't"), emptyList()))
        override suspend fun unload() = Unit
    }

    private class FakeBridge : NativeMemoirBridge {
        override val available = true
        var loadCalls = 0
        var lastLoadPath: String? = null
        override fun load(path: String, context: Int, threads: Int): NativeLoadStats {
            loadCalls++
            lastLoadPath = path
            // The fd path must be readable by the native side: prove it here
            // the same way llama.cpp would open it.
            File(path).inputStream().use { it.readBytes() }
            return NativeLoadStats(120, loadCalls.toLong(), 88_000)
        }
        override fun encodePrefix(prefix: String, expectedEpoch: Long) =
            NativePrefixStats(18, 80, false, loadCalls.toLong())
        override fun countTokens(prefix: String, suffix: String) = 100
        override fun generateConstrained(suffix: String, grammar: String, maxTokens: Int, expectedEpoch: Long) =
            NativeGeneration("""{"action":"LISTEN_MORE"}""", 0, 11, 250, 40, 12, 48.0, 88_000, 80, 40,
                loadCalls.toLong(), true)
        override fun currentEpoch() = 0L
        override fun cancel() = Unit
        override fun unload() = Unit
    }
}
