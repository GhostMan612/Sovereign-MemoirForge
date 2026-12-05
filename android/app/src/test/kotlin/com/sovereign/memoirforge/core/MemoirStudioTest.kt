// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.ai.DeterministicInterviewerEngine
import com.sovereign.memoirforge.data.*
import com.sovereign.memoirforge.ui.CommandGate
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.voice.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoirStudioTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var engine: DeterministicInterviewerEngine
    private lateinit var studio: MemoirStudio
    @Before fun setUp() {
        vault = TestVault(temporary.root)
        engine = DeterministicInterviewerEngine(vault.memoir, vault.lexical)
        studio = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine)
    }
    @After fun tearDown() { vault.close() }

    @Test fun busyCommandGateExplainsInsteadOfDroppingSilently() {
        assertNull(CommandGate.busyHint(OrbState.IDLE))
        assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.busyHint(OrbState.SPEAKING))
        assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.busyHint(OrbState.LISTENING))
    }

    @Test fun deleteRenameAndSearchOperationsReachTheVault() = runTest {
        studio.initialize()
        studio.newSession("Old name")
        studio.submit("The garage smelled of acrid oil.")
        val sourceId = vault.memoir.utterances().first { it.speaker == Speaker.USER }.id
        val chapterId = vault.memoir.createChapter("Garage chapter")
        val sceneId = vault.memoir.createScene("Garage scene", "Acrid oil prose.", listOf(sourceId), chapterId)
        val entityId = vault.memoir.upsertEntity(EntityType.PERSON, "Joe", "J")
        val loopId = vault.memoir.createOpenLoop("Which winter?")
        val sessionId = studio.state.value.activeSessionId!!

        studio.renameSession(sessionId, "New name")
        assertEquals("New name", vault.memoir.sessions().single { it.id == sessionId }.title)

        studio.searchScenes("acrid")
        assertEquals(listOf(sceneId), studio.state.value.sceneSearchResults.map { it.id })
        studio.searchLexemes("sharp")
        assertTrue(studio.state.value.lexemeSearchResults.any { it.word == "acrid" })

        studio.deleteScene(sceneId)
        assertTrue(vault.memoir.scenes().isEmpty())
        studio.deleteChapter(chapterId)
        assertTrue(vault.memoir.chapters().isEmpty())
        studio.deleteEntity(entityId)
        assertTrue(vault.memoir.entities().isEmpty())
        studio.deleteOpenLoop(loopId)
        assertTrue(vault.memoir.openLoops(unresolvedOnly = false).isEmpty())
    }

    @Test fun unloadEngineReleasesTheResidentEngineForMemoryPressure() = runTest {
        studio.initialize()
        assertNotNull(engine.prefixHash)
        studio.unloadEngine()
        assertNull(engine.prefixHash)
        assertFalse(studio.state.value.engine.modelLoaded)
    }

    @Test fun textVerticalSliceWritesRealSessionTurnReplyAndLoop() = runTest {
        studio.initialize()
        studio.newSession("The old garage")
        studio.submit("Back then I was in some place.")
        val state = studio.state.value
        assertNull(state.error)
        assertEquals(OrbState.IDLE, state.orb)
        assertEquals("The old garage", state.vault.sessions.single().title)
        assertEquals(2, state.vault.utterances.size)
        assertEquals(Speaker.USER, state.vault.utterances.first().speaker)
        assertEquals("Back then I was in some place.", state.vault.utterances.first().verbatimText)
        assertEquals("PROBE", org.json.JSONObject(state.actionJson).getString("action"))
        assertEquals(1, state.vault.openLoops.size)
    }

    @Test fun emptyVaultIsRealAndFirstTextTurnCanCreateASession() = runTest {
        studio.initialize()
        assertTrue(studio.state.value.vault.sessions.isEmpty())
        studio.submit("The garage smelled of oil.")
        assertNull(studio.state.value.error)
        assertEquals(1, studio.state.value.vault.sessions.size)
        assertEquals(2, studio.state.value.vault.utterances.size)
    }

    @Test fun speechInputHandoffLeavesListeningBeforeEvaluation() = runTest {
        studio.initialize()
        studio.beginListening()
        assertEquals(OrbState.LISTENING, studio.state.value.orb)
        studio.submit("The garage smelled of oil.")
        assertNull(studio.state.value.error)
        assertEquals(OrbState.IDLE, studio.state.value.orb)
    }

    @Test fun distillationAndSceneEditingNeverModifyOriginalTurns() = runTest {
        studio.initialize()
        studio.newSession("Winter")
        studio.submit("Ain't nobody moving.")
        studio.submit("The porch boards froze.")
        val originals = vault.memoir.utterances()
        studio.distill()
        val scene = studio.state.value.vault.scenes.single()
        assertEquals("Ain't nobody moving.\n\nThe porch boards froze.", scene.polishedMd)
        assertEquals(SessionStatus.DISTILLED, studio.state.value.vault.sessions.single().status)
        assertNull(studio.state.value.activeSessionId)
        assertEquals(2, scene.sourceUtteranceIds.size)
        studio.editScene(scene.id, "Frozen boards", "A revised scene.")
        assertEquals("A revised scene.", studio.state.value.vault.scenes.single().polishedMd)
        assertEquals(originals, vault.memoir.utterances())
    }

    @Test fun rawAndPolishedReadbackUseTheirRespectiveLayers() = runTest {
        studio.initialize()
        studio.submit("My exact original.")
        studio.distill()
        val scene = studio.state.value.vault.scenes.single()
        studio.editScene(scene.id, "Revision", "My separate polished scene.")
        studio.chooseEchoMode(EchoMode.RAW)
        studio.echo()
        assertEquals("My exact original.", studio.state.value.reply)
        studio.chooseEchoMode(EchoMode.POLISHED)
        studio.echo()
        assertEquals("My separate polished scene.", studio.state.value.reply)
    }

    @Test fun timelineConflictsAreCheckedAgainstPersistedMentions() = runTest {
        studio.initialize()
        studio.addEntity(EntityType.EVENT, "Graduation", "The ceremony")
        studio.submit("Graduation was in 1995.")
        studio.submit("Graduation was in 1998.")
        assertEquals("FLAG_CONTRADICTION", org.json.JSONObject(studio.state.value.actionJson).getString("action"))
        assertTrue(studio.state.value.reply.contains("1995"))
        assertTrue(studio.state.value.vault.openLoops.any { it.topicTag == "timeline" })
    }

    @Test fun personaKeystrokesDoNotReencodePrefixUntilApply() = runTest {
        studio.initialize()
        val hash = engine.prefixHash
        studio.editPersona(PersonaFile.INTENT, "One")
        studio.editPersona(PersonaFile.INTENT, "One more")
        assertTrue(studio.state.value.personaDirty)
        assertEquals(hash, engine.prefixHash)
        assertEquals(1L, engine.prefixGeneration)
        studio.applyPersona()
        assertFalse(studio.state.value.personaDirty)
        assertNotEquals(hash, engine.prefixHash)
        assertEquals(2L, engine.prefixGeneration)
        studio.applyPersona()
        assertEquals(2L, engine.prefixGeneration)
    }

    @Test fun errorsReturnToIdleAndDoNotCreateMockOrBlankData() = runTest {
        studio.initialize()
        studio.submit(" ")
        assertNotNull(studio.state.value.error)
        assertEquals(OrbState.IDLE, studio.state.value.orb)
        assertTrue(vault.memoir.sessions().isEmpty())
        studio.distill()
        assertNotNull(studio.state.value.error)
        assertTrue(vault.memoir.scenes().isEmpty())
        studio.clearError()
        assertNull(studio.state.value.error)
    }

    @Test fun presetIsFrozenForActiveSessionAndPorchDoesNotInventReplies() = runTest {
        studio.initialize()
        studio.choosePreset(GrillingPreset.PORCH)
        studio.newSession("A ramble")
        studio.choosePreset(GrillingPreset.INVESTIGATIVE)
        assertNotNull(studio.state.value.error)
        studio.submit("Back then I was in some place.")
        assertNull(studio.state.value.error)
        assertEquals(GrillingPreset.PORCH, vault.memoir.sessions().single().preset)
        assertEquals(1, vault.memoir.utterances().size)
        assertEquals(OrbState.IDLE, studio.state.value.orb)
    }

    @Test fun existingRecordingSessionIsResumedByNewStudioInstance() = runTest {
        studio.initialize()
        studio.newSession("Still here")
        val id = studio.state.value.activeSessionId
        val reopened = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine)
        reopened.initialize()
        assertEquals(id, reopened.state.value.activeSessionId)
        reopened.endSession()
        assertNull(reopened.state.value.activeSessionId)
        assertEquals(SessionStatus.TRANSCRIBED, vault.memoir.sessions().single().status)
    }

    @Test fun explicitSourceResolutionRemovesUnresolvedLoop() = runTest {
        studio.initialize()
        studio.submit("Back then we moved.")
        val loop = studio.state.value.vault.openLoops.single()
        val source = studio.state.value.vault.utterances.first { it.speaker == Speaker.USER }
        studio.resolveLoop(loop.id, source.id)
        assertTrue(studio.state.value.vault.openLoops.isEmpty())
    }
}
