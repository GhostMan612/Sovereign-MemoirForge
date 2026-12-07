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

class LlamaCppMemoirEngineTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var model: File
    private lateinit var bridge: FakeBridge
    private lateinit var fallback: FakeFallback
    private lateinit var engine: LlamaCppMemoirEngine
    private var thermal = 0

    @Before fun setUp() {
        val directory = File(temporary.root, "models").also { it.mkdirs() }
        model = File(directory, "test.gguf").also {
            it.writeBytes("GGUF".toByteArray() + ByteArray(512))
        }
        bridge = FakeBridge()
        fallback = FakeFallback()
        engine = LlamaCppMemoirEngine(bridge, fallback,
            DeviceConditions { DeviceCapabilities(4_000_000_000L, Long.MAX_VALUE, thermal) },
            ModelStorageManager(directory),
            File(repositoryRoot, "manifests/interviewer_actions_schema.json").readText())
    }

    private fun persona(hash: String = "a", memory: String = "memory") =
        PersonaPrefix("soul", "intent", memory, hash)

    private suspend fun ready(prefix: PersonaPrefix = persona()) {
        engine.loadModel(model.absolutePath, 2048, 2).getOrThrow()
        engine.updatePersonaPrefix(prefix).getOrThrow()
    }

    private fun turn() = InterviewTurnContext(1, "The kitchen smelled of rain.", listOf("old"), emptyList(), emptyList())

    @Test fun applyReencodesPrefixWithoutReloadingWeights() = runTest {
        ready()
        assertEquals(1, bridge.loadCalls)
        assertEquals(1, bridge.encodeCalls)
        assertEquals(1L, engine.status.value.modelLoadCount)

        val generation = engine.updatePersonaPrefix(persona()).getOrThrow()
        assertEquals(1L, generation)
        assertEquals(1, bridge.encodeCalls)
        assertEquals(1, bridge.loadCalls)

        assertEquals(2L, engine.updatePersonaPrefix(persona("b", "changed")).getOrThrow())
        assertEquals(2, bridge.encodeCalls)
        assertEquals(1, bridge.loadCalls)
        assertEquals(1L, engine.status.value.modelLoadCount)
        assertTrue(engine.status.value.modelLoaded)
    }

    @Test fun cancelDuringTokenCountingPreventsGeneration() = runTest {
        ready()
        bridge.countHook = { engine.cancelInference() }
        val action = engine.evaluateTurn(turn()).getOrThrow()
        assertEquals(InterviewerAction.ListenMore, action)
        assertEquals(1, fallback.turns)
        assertEquals(0, bridge.generateCalls)
        assertEquals("GGUF_CANCELLED", engine.status.value.fallbackReason)
    }

    @Test fun thermalEscalationDuringBudgetingBlocksGeneration() = runTest {
        ready()
        bridge.countHook = { thermal = 3 }
        engine.evaluateTurn(turn()).getOrThrow()
        assertEquals(1, fallback.turns)
        assertEquals(0, bridge.generateCalls)
        assertTrue(engine.status.value.fallbackReason!!.contains("Thermal"))
    }

    @Test fun changedThreadOrContextConfigurationReloadsWeights() = runTest {
        ready()
        assertEquals(1, bridge.loadCalls)
        engine.loadModel(model.absolutePath, 2048, 1).getOrThrow()
        assertEquals(2, bridge.loadCalls)
        assertEquals(1, engine.status.value.cpuThreads)
        engine.loadModel(model.absolutePath, 2048, 1).getOrThrow()
        assertEquals(2, bridge.loadCalls)
        engine.loadModel(model.absolutePath, 1024, 1).getOrThrow()
        assertEquals(3, bridge.loadCalls)
        assertEquals(1024, engine.status.value.contextTokens)
    }

    @Test fun nativeEvaluationUsesConstrainedBridgeWhenReady() = runTest {
        ready()
        bridge.output = """{"action":"PROBE","spoken_text":"What did the rain sound like?","target_gap":"sensory"}"""
        val action = engine.evaluateTurn(turn()).getOrThrow()
        assertTrue(action is InterviewerAction.Probe)
        assertEquals(0, fallback.turns)
        assertEquals(bridge.epochCounter, bridge.lastGenerateExpectedEpoch)
        assertEquals(bridge.epochCounter, bridge.lastEncodeExpectedEpoch)
        assertEquals(EngineKind.LLAMA_CPP, engine.status.value.lastTurnEngine)
        assertEquals(1L, engine.status.value.modelLoadCount)
        assertTrue(engine.status.value.lastTokensPerSecond > 0)
    }

    @Test fun staleEpochGenerateIsRejected() = runTest {
        ready()
        // The cancel lands after the engine's last cancelledSince check but
        // before generateConstrained executes — the bridge, not the engine,
        // enforces the epoch. Distinct from cancelDuringTokenCounting, which
        // cancels during budgeting, before generation is even attempted.
        bridge.generateHook = { engine.cancelInference() }
        val action = engine.evaluateTurn(turn()).getOrThrow()
        assertEquals(InterviewerAction.ListenMore, action)
        assertEquals(1, fallback.turns)
        assertEquals(0, bridge.generateCalls)
        assertEquals("GGUF_CANCELLED", engine.status.value.fallbackReason)
    }

    @Test fun nativeDistillationPassesTheEpochCapturedAtDistillStart() = runTest {
        ready()
        bridge.output = """{"suggested_title":"Winter porch","open_loops":["Who else was there?"]}"""
        val draft = engine.distillScene(listOf("The porch froze.", "We waited inside.")).getOrThrow()
        assertEquals("Winter porch", draft.suggestedTitle)
        assertEquals(bridge.epochCounter, bridge.lastGenerateExpectedEpoch)
        assertEquals(bridge.epochCounter, bridge.lastEncodeExpectedEpoch)
        assertEquals(EngineKind.LLAMA_CPP, engine.status.value.lastTurnEngine)
    }

    @Test fun staleEpochDistillIsRejected() = runTest {
        ready()
        bridge.generateHook = { engine.cancelInference() }
        val draft = engine.distillScene(listOf("The porch froze.")).getOrThrow()
        // The native distillation fell back to the deterministic baseline.
        assertEquals("Baseline", draft.suggestedTitle)
        assertEquals(0, bridge.generateCalls)
        assertEquals("GGUF_CANCELLED", engine.status.value.fallbackReason)
    }

    @Test fun fakeBridgeRejectsStaleEpochs() = runTest {
        ready()
        assertThrows(IllegalStateException::class.java) {
            bridge.generateConstrained("x", InterviewGrammar.INTERVIEW, 10, bridge.epochCounter + 1)
        }
        assertThrows(IllegalStateException::class.java) {
            bridge.encodePrefix("prefix", bridge.epochCounter + 1)
        }
        // The current epoch still works — the fake enforces, it does not refuse.
        bridge.generateConstrained("x", InterviewGrammar.INTERVIEW, 10, bridge.epochCounter)
        assertEquals(1, bridge.generateCalls)
    }

    @Test fun rejectedNativeJsonFallsBackWithoutUnloadingTheModel() = runTest {
        ready()
        bridge.output = """{"action":"INVENT_SOMETHING"}"""
        val action = engine.evaluateTurn(turn()).getOrThrow()
        assertEquals(InterviewerAction.ListenMore, action)
        assertEquals(1, fallback.turns)
        assertEquals(1, bridge.loadCalls)
        assertNotNull(engine.status.value.fallbackReason)
        assertEquals(EngineKind.DETERMINISTIC, engine.status.value.active)
    }

    @Test fun severeThermalStatusBlocksLoadBeforeWeightsAreTouched() = runTest {
        thermal = 3
        engine.loadModel(model.absolutePath, 2048, 2).getOrThrow()
        assertFalse(engine.status.value.modelLoaded)
        assertEquals(0, bridge.loadCalls)
        assertTrue(engine.status.value.fallbackReason!!.contains("Thermal"))
        engine.evaluateTurn(turn()).getOrThrow()
        assertEquals(1, fallback.turns)
    }

    @Test fun noModelKeepsTheDeterministicPathAvailable() = runTest {
        engine.loadModel("", 2048, 2).getOrThrow()
        assertEquals(InterviewerAction.ListenMore, engine.evaluateTurn(turn()).getOrThrow())
        assertEquals(1, fallback.turns)
        assertEquals(0, bridge.loadCalls)
        assertEquals(EngineKind.DETERMINISTIC, engine.status.value.active)
    }

    @Test fun nativeDistillationKeepsRawWordingAndConstrainedMetadata() = runTest {
        ready()
        bridge.output = """{"suggested_title":"Winter porch","open_loops":["Who else was there?"]}"""
        val draft = engine.distillScene(listOf("The porch froze.", "We waited inside.")).getOrThrow()
        assertEquals("Winter porch", draft.suggestedTitle)
        assertEquals("The porch froze.\n\nWe waited inside.", draft.polishedMarkdown)
        assertEquals(listOf("ain't"), draft.flaggedCrutchWords)
        assertEquals(listOf("Who else was there?"), draft.extractedOpenLoops)
        assertEquals(1, bridge.loadCalls)
        assertEquals(EngineKind.LLAMA_CPP, engine.status.value.lastTurnEngine)
    }

    private class FakeFallback : MemoirLlmEngine {
        private val _status = MutableStateFlow(EngineStatus())
        override val status = _status.asStateFlow()
        var turns = 0
        override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int) = Result.success(Unit)
        override suspend fun updatePersonaPrefix(prefix: PersonaPrefix) = Result.success(1L)
        override suspend fun evaluateTurn(context: InterviewTurnContext): Result<InterviewerAction> {
            turns++
            return Result.success(InterviewerAction.ListenMore)
        }
        override suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float) =
            Result.success(DistilledSceneDraft("Baseline", rawUtterances.joinToString("\n\n"),
                listOf("ain't"), emptyList()))
        override suspend fun unload() = Unit
    }

    private class FakeBridge : NativeMemoirBridge {
        override val available = true
        var loadCalls = 0
        var encodeCalls = 0
        var unloadCalls = 0
        var loadCount = 0L
        var output = """{"action":"LISTEN_MORE"}"""
        private var lastPrefix = ""
        override fun load(path: String, context: Int, threads: Int): NativeLoadStats {
            loadCalls++
            loadCount++
            return NativeLoadStats(120, loadCount, 88_000)
        }
        var epochCounter = 0L
        var lastEncodeExpectedEpoch = -1L
        var lastGenerateExpectedEpoch = -1L
        override fun currentEpoch(): Long = epochCounter
        override fun encodePrefix(prefix: String, expectedEpoch: Long): NativePrefixStats {
            lastEncodeExpectedEpoch = expectedEpoch
            check(expectedEpoch == epochCounter) { "GGUF_CANCELLED" }
            encodeCalls++
            val hit = prefix == lastPrefix
            lastPrefix = prefix
            return NativePrefixStats(if (hit) 0 else 18, 80, hit, loadCount)
        }
        var countHook: (() -> Unit)? = null
        var generateHook: (() -> Unit)? = null
        var generateCalls = 0
        override fun countTokens(prefix: String, suffix: String): Int {
            countHook?.invoke()
            return 100
        }
        override fun generateConstrained(suffix: String, grammar: String, maxTokens: Int, expectedEpoch: Long): NativeGeneration {
            generateHook?.invoke()
            lastGenerateExpectedEpoch = expectedEpoch
            check(expectedEpoch == epochCounter) { "GGUF_CANCELLED" }
            generateCalls++
            return NativeGeneration(output, 0, 11, 250, 40, 12, 48.0, 88_000, 80, 40, loadCount, true)
        }
        override fun cancel() { epochCounter++ }
        override fun unload() { unloadCalls++ }
    }
}
