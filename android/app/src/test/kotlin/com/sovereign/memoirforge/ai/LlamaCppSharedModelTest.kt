// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.core.DeviceCapabilities
import com.sovereign.memoirforge.core.DeviceConditions
import com.sovereign.memoirforge.repositoryRoot
import com.sovereign.memoirforge.voice.InterviewerAction
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * fd-path load tests (SPEC.md §8). The fake shared source hands the engine a
 * `/proc/self/fd/<n>` path exactly as the real store does, so these JVM tests
 * prove the wiring CI can run: the engine loads through the descriptor, holds
 * it open for the model's lifetime, closes it on unload (and when a legacy
 * model replaces it), and never falls back to loading a file that failed
 * verification. The real descriptor + real llama.cpp load run on the device
 * (androidTest + docs/specs/gguf-shared-store-device-checks.md).
 */
class LlamaCppSharedModelTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var bridge: FakeBridge
    private lateinit var source: FakeSharedSource
    private lateinit var engine: LlamaCppMemoirEngine
    private lateinit var legacyModel: File

    private fun sharedModel(verified: Boolean = true, unrecognized: Boolean = false): ScannedModel {
        val spec = ModelCatalog.default
        return ScannedModel(
            fileName = spec.fileName,
            displayName = spec.displayName, architecture = "qwen35",
            quant = "MOSTLY_Q4_K_M", quantBitsPerParam = 4.85, paramsB = spec.paramsB,
            bytes = spec.sizeBytes, sha256 = spec.sha256,
            verified = verified, source = ModelInfoSource.BOTH, unrecognized = unrecognized
        )
    }

    @Before fun setUp() {
        val directory = File(temporary.root, "models").also { it.mkdirs() }
        legacyModel = File(directory, "test.gguf").also {
            it.writeBytes("GGUF".toByteArray() + ByteArray(512))
        }
        bridge = FakeBridge()
        source = FakeSharedSource()
        engine = LlamaCppMemoirEngine(bridge, FakeFallback(),
            DeviceConditions { DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, 0) },
            ModelStorageManager(directory),
            File(repositoryRoot, "manifests/interviewer_actions_schema.json").readText(),
            sharedModels = source)
    }

    @Test fun loadsThroughTheFdPathAndHoldsTheDescriptor() = runTest {
        val model = sharedModel()
        engine.loadSharedModel(model, 2048, 2)
        assertEquals(1, bridge.loadCalls)
        assertEquals("/proc/self/fd/42", bridge.lastLoadPath)
        assertTrue(engine.status.value.modelLoaded)
        assertEquals(ModelCatalog.default.displayName, engine.status.value.modelName)
        assertEquals(ModelCatalog.default.sha256, engine.status.value.modelSha256)
        assertEquals(ModelCatalog.default.sizeBytes, engine.status.value.modelBytes)
        assertFalse(source.handle.closed)
        assertEquals(listOf(model.sha256), source.recorded)
    }

    @Test fun unloadClosesTheDescriptor() = runTest {
        engine.loadSharedModel(sharedModel(), 2048, 2)
        engine.unload()
        assertTrue(source.handle.closed)
        assertEquals(1, bridge.unloadCalls)
        assertFalse(engine.status.value.modelLoaded)
    }

    @Test fun loadingALegacyModelClosesTheSharedDescriptor() = runTest {
        engine.loadSharedModel(sharedModel(), 2048, 2)
        assertFalse(source.handle.closed)
        engine.loadModel(legacyModel.absolutePath, 2048, 2)
        assertTrue(source.handle.closed)
        assertEquals(2, bridge.loadCalls)
    }

    @Test fun verificationFailureIsRefusedAndNeverReachesTheBridge() = runTest {
        source.fail = IllegalStateException("Model failed verification: ${ModelCatalog.default.fileName}")
        val result = engine.loadSharedModel(sharedModel(), 2048, 2)
        assertTrue(result.isSuccess)
        assertFalse(engine.status.value.modelLoaded)
        assertTrue(engine.status.value.fallbackReason!!.contains("verification"))
        assertEquals(0, bridge.loadCalls)
    }

    @Test fun unrecognizedFileIsNeverLoaded() = runTest {
        val result = engine.loadSharedModel(sharedModel(unrecognized = true), 2048, 2)
        assertTrue(result.isSuccess)
        assertFalse(engine.status.value.modelLoaded)
        assertTrue(engine.status.value.fallbackReason!!.contains("Unrecognized"))
        assertEquals(0, source.openCalls)
        assertEquals(0, bridge.loadCalls)
    }

    @Test fun missingStoreReportsUnavailableInsteadOfFallingBack() = runTest {
        val noStore = LlamaCppMemoirEngine(bridge, FakeFallback(),
            DeviceConditions { DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, 0) },
            ModelStorageManager(File(temporary.root, "models2").also { it.mkdirs() }),
            File(repositoryRoot, "manifests/interviewer_actions_schema.json").readText())
        val result = noStore.loadSharedModel(sharedModel(), 2048, 2)
        assertTrue(result.isSuccess)
        assertFalse(noStore.status.value.modelLoaded)
        assertTrue(noStore.status.value.fallbackReason!!.contains("not set up"))
        assertEquals(0, bridge.loadCalls)
    }

    @Test fun reloadingTheSameSharedModelDoesNotReloadWeights() = runTest {
        engine.loadSharedModel(sharedModel(), 2048, 2)
        engine.loadSharedModel(sharedModel(), 2048, 2)
        assertEquals(1, bridge.loadCalls)
        assertEquals(1, source.openCalls)
    }

    private class FakeHandle(override val fdPath: String = "/proc/self/fd/42") : SharedModelHandle {
        var closed = false
        override fun close() {
            closed = true
        }
    }

    private class FakeSharedSource : SharedModelSource {
        val handle = FakeHandle()
        var openCalls = 0
        var fail: Exception? = null
        val recorded = mutableListOf<String>()
        override fun openForLoad(model: ScannedModel): SharedModelHandle {
            openCalls++
            fail?.let { throw it }
            return handle
        }
        override fun recordLoaded(sha256: String) {
            recorded += sha256
        }
    }

    private class FakeFallback : MemoirLlmEngine {
        private val _status = MutableStateFlow(EngineStatus())
        override val status = _status.asStateFlow()
        override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int) =
            Result.success(Unit)
        override suspend fun updatePersonaPrefix(prefix: PersonaPrefix) = Result.success(1L)
        override suspend fun evaluateTurn(context: InterviewTurnContext): Result<InterviewerAction> =
            Result.success(InterviewerAction.ListenMore)
        override suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float) =
            Result.success(DistilledSceneDraft("Baseline", rawUtterances.joinToString("\n\n"),
                listOf("ain't"), emptyList()))
        override suspend fun unload() = Unit
    }

    private class FakeBridge : NativeMemoirBridge {
        override val available = true
        var loadCalls = 0
        var unloadCalls = 0
        var lastLoadPath: String? = null
        override fun load(path: String, context: Int, threads: Int): NativeLoadStats {
            loadCalls++
            lastLoadPath = path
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
        override fun unload() {
            unloadCalls++
        }
    }
}
