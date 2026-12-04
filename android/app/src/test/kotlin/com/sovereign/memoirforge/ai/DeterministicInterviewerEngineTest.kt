// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.data.*
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.voice.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeterministicInterviewerEngineTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var engine: DeterministicInterviewerEngine

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        engine = DeterministicInterviewerEngine(vault.memoir, vault.lexical)
    }
    @After fun tearDown() { vault.close() }
    private fun context(text: String, preset: GrillingPreset = GrillingPreset.SENSORY) =
        InterviewTurnContext(1, text, emptyList(), emptyList(), emptyList(), preset = preset)

    @Test fun vagueAnchorsProduceSeedBackedProbe() = runTest {
        val action = engine.evaluateTurn(context("Back then, that guy was around.")).getOrThrow() as InterviewerAction.Probe
        assertEquals("back then", action.targetGap)
        assertTrue(action.spokenQuestion.contains("age"))
        assertTrue(action.spokenQuestion.split(" ").size < 30)
    }

    @Test fun porchLetsVagueRamblesBreathe() = runTest {
        assertEquals(InterviewerAction.ListenMore,
            engine.evaluateTurn(context("Back then, that guy was around.", GrillingPreset.PORCH)).getOrThrow())
    }

    @Test fun typedYearConflictWinsOverVagueAnchor() = runTest {
        val turn = context("Back then, graduation happened.").copy(yearConflicts = listOf(YearConflict("Graduation", 1995, 1998)))
        val action = engine.evaluateTurn(turn).getOrThrow() as InterviewerAction.FlagContradiction
        assertEquals("Graduation", action.entityName)
        assertEquals(1995, action.priorYear)
        assertEquals(1998, action.newYear)
        assertEquals("FLAG_CONTRADICTION", action.toJson().getString("action"))
    }

    @Test fun legacyConflictHintsProduceProbeWithoutInventingYears() = runTest {
        val action = engine.evaluateTurn(context("A memory.").copy(detectedYearConflicts = listOf("uncertain")))
            .getOrThrow()
        assertTrue(action is InterviewerAction.Probe)
    }

    @Test fun sensoryModeCoachesAbstractSummary() = runTest {
        val action = engine.evaluateTurn(context("I was scared.")).getOrThrow() as InterviewerAction.Probe
        assertEquals("i was scared", action.targetGap)
    }

    @Test fun concreteTurnEchoesExactOriginalWords() = runTest {
        val text = "  Oil clattered in the garage.  "
        val echo = engine.evaluateTurn(context(text)).getOrThrow() as InterviewerAction.EchoBack
        assertEquals(EchoMode.RAW, echo.mode)
        assertEquals(text, echo.spokenText)
    }

    @Test fun blankAndLongConcreteTurnsDoNotEmitOversizeJsonEchoes() = runTest {
        assertEquals(InterviewerAction.ListenMore, engine.evaluateTurn(context(" ")).getOrThrow())
        assertEquals(InterviewerAction.ListenMore, engine.evaluateTurn(context("concrete ".repeat(50))).getOrThrow())
    }

    @Test fun investigativeModeUsesPersistedFtsRecall() = runTest {
        val session = vault.memoir.createSession("Earlier", GrillingPreset.INVESTIGATIVE)
        vault.memoir.appendUtterance(session, "The garage smelled of oil.")
        val action = engine.evaluateTurn(context("The garage was cold.", GrillingPreset.INVESTIGATIVE)).getOrThrow()
            as InterviewerAction.Probe
        assertEquals("FTS5 recall", action.targetGap)
    }

    @Test fun chronologicalModeUsesOpenLoopsThenAsksForYear() = runTest {
        val turn = context("I moved away.", GrillingPreset.CHRONOLOGICAL)
        assertEquals("chronology", (engine.evaluateTurn(turn).getOrThrow() as InterviewerAction.Probe).targetGap)
        vault.memoir.createOpenLoop("Which school was that?", "school")
        assertEquals("school", (engine.evaluateTurn(turn).getOrThrow() as InterviewerAction.Probe).targetGap)
    }

    @Test fun distillationPreservesVoiceWithoutPretendingToGenerateProse() = runTest {
        val lines = listOf("Ain't nobody moving.", "Literally, the door was frozen.")
        val draft = engine.distillScene(lines).getOrThrow()
        assertEquals(lines.joinToString("\n\n"), draft.polishedMarkdown)
        assertTrue("literally" in draft.flaggedCrutchWords)
        assertTrue(draft.extractedOpenLoops.isEmpty())
    }

    @Test fun deterministicLoadRejectsNativeModelAndExcessHardwareBudgets() = runTest {
        assertTrue(engine.loadModel("", 2048, 2).isSuccess)
        assertTrue(engine.loadModel("model.gguf", 2048, 2).isFailure)
        assertTrue(engine.loadModel("", 4096, 2).isFailure)
        assertTrue(engine.loadModel("", 2048, 4).isFailure)
    }

    @Test fun personaInvalidationOccursOnlyOnAppliedHashChangesWithoutUnload() = runTest {
        val original = vault.persona.prefix()
        assertEquals(1L, engine.updatePersonaPrefix(original).getOrThrow())
        vault.persona.edit(PersonaFile.SOUL, "Buffered")
        assertEquals(1L, engine.updatePersonaPrefix(vault.persona.prefix()).getOrThrow())
        assertEquals(original.sha256Hash, engine.prefixHash)
        val next = vault.persona.apply()
        assertEquals(2L, engine.updatePersonaPrefix(next).getOrThrow())
        assertEquals(2L, engine.updatePersonaPrefix(next).getOrThrow())
        assertEquals(next.sha256Hash, engine.prefixHash)
    }
}
