// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.core

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.ai.DeterministicInterviewerEngine
import com.sovereign.memoirforge.ai.InterviewTurnContext
import com.sovereign.memoirforge.ai.MemoirLlmEngine
import com.sovereign.memoirforge.ai.PersonaPrefix
import com.sovereign.memoirforge.data.*
import com.sovereign.memoirforge.editor.MemoirExporter
import com.sovereign.memoirforge.ui.CommandGate
import com.sovereign.memoirforge.persona.PersonaFile
import com.sovereign.memoirforge.voice.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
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
        for (orb in OrbState.entries) {
            assertEquals(orb == OrbState.IDLE, CommandGate.shouldRun(orb))
            if (orb == OrbState.IDLE) assertNull(CommandGate.onBusy(orb))
            else assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.onBusy(orb))
        }
    }

    // m-18: the deleteChapter contract, written down first and then pinned —
    // deleting a chapter never deletes its scenes; the schema's ON DELETE
    // SET NULL unparents them and they survive with a null chapterId.
    @Test fun deleteChapterWithLiveScenesKeepsTheScenesUnparented() = runTest {
        studio.initialize()
        studio.newSession("Old name")
        studio.submit("The garage smelled of acrid oil.")
        val sourceId = vault.memoir.utterances().first { it.speaker == Speaker.USER }.id
        val chapterId = vault.memoir.createChapter("Garage chapter")
        val sceneId = vault.memoir.createScene("Garage scene", "Acrid oil prose.", listOf(sourceId), chapterId)
        studio.deleteChapter(chapterId)
        assertNull(studio.state.value.error)
        assertTrue(vault.memoir.chapters().isEmpty())
        val scene = vault.memoir.scenes().single()
        assertEquals(sceneId, scene.id)
        assertNull(scene.chapterId)
        assertEquals("Acrid oil prose.", scene.polishedMd)
    }

    @Test fun blankRenameIsAnErrorAndChangesNothing() = runTest {
        studio.initialize()
        studio.newSession("Keep me")
        val sessionId = studio.state.value.activeSessionId!!
        studio.renameSession(sessionId, "   ")
        assertTrue(studio.state.value.error?.contains("Give the session a title") == true)
        assertEquals("Keep me", vault.memoir.sessions().single { it.id == sessionId }.title)
    }

    @Test fun searchLexemesReturnsTheExactSeededWordSet() = runTest {
        studio.initialize()
        studio.searchLexemes("sharp")
        // Exact set for the seed lexicon, verified against lexical_seed.db:
        // acrid ("Sharp, pungent…"), brittle ("…sharp yet ready…"), glint
        // ("…sharp flash…"). No other seed entry contains the token "sharp".
        assertEquals(setOf("acrid", "brittle", "glint"),
            studio.state.value.lexemeSearchResults.map { it.word }.toSet())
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

    @Test fun endSessionWithPendingClipIsBlockedAndSessionStaysActive() = runTest {
        studio.initialize()
        studio.newSession("Still here")
        val id = studio.state.value.activeSessionId
        studio.endSession(pendingClipPresent = true)
        assertNotNull(studio.state.value.error)
        assertTrue(studio.state.value.error!!.contains("recovered clip"))
        assertEquals(id, studio.state.value.activeSessionId)
        assertEquals(SessionStatus.RECORDING, vault.memoir.sessions().single().status)
        studio.endSession()
        assertNull(studio.state.value.activeSessionId)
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

    // P2 (R-04/R-06) + P12 (R-20): the live export path is streaming —
    // writeExportStreaming renders chapter-by-chapter into
    // cacheDir/export-<uuid>.tmp, fsyncs, verifies trailing newline, then
    // delivers the staging file to the sink; the staging file is cleaned up
    // and the success reply is set only after the sink returns. Metadata is
    // off so the expected bytes are deterministic (no export timestamp in
    // the output). The old String path (writeExport) no longer exists, so
    // every export scenario below drives the streaming entry point — that
    // is the proof the live path streams.
    @Test fun streamingExportWritesVerifiedBytesAndCleansUpStaging() = runTest {
        studio.initialize()
        seedExportFixture()
        val cache = temporary.newFolder("cache")
        val request = MemoirExportRequest("Our Story", includeMetadata = false)
        val sink = ByteArrayOutputStream()
        studio.writeExportStreaming(request, cache) { staged ->
            staged.inputStream().use { it.copyTo(sink) }
        }
        assertNull(studio.state.value.error)
        assertTrue(studio.state.value.reply.startsWith("Exported Our Story"))
        assertEquals(
            MemoirExporter.export(vault.memoir.snapshot(), request),
            sink.toString(Charsets.UTF_8)
        )
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test fun streamingMidCopyFaultSurfacesIncompleteExportAndCleansUpStaging() = runTest {
        studio.initialize()
        seedExportFixture()
        val cache = temporary.newFolder("cache")
        val request = MemoirExportRequest("Our Story", includeMetadata = false)
        studio.writeExportStreaming(request, cache) { staged ->
            staged.inputStream().use { it.copyTo(FaultingOutputStream(afterBytes = 10)) }
        }
        assertEquals(
            "Export did not complete — the file may be incomplete. Please export again.",
            studio.state.value.error
        )
        assertFalse(studio.state.value.reply.startsWith("Exported"))
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test fun streamingRenderFailureNeverTouchesTheSinkOrLeavesStaging() = runTest {
        studio.initialize()
        val cache = temporary.newFolder("cache")
        var sinkInvoked = false
        studio.writeExportStreaming(MemoirExportRequest("Our Story", chapterId = 999L), cache) {
            sinkInvoked = true
        }
        assertTrue(studio.state.value.error?.contains("no longer exists") == true)
        assertFalse(sinkInvoked)
        assertFalse(studio.state.value.reply.startsWith("Exported"))
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    // P12 (R-20): the streaming path produces byte-identical output to the String
    // path for the same input, and cleans up its staging file.
    @Test fun streamingExportMatchesStringExportByteForByte() = runTest {
        studio.initialize()
        seedExportFixture()
        val cache = temporary.newFolder("cache")
        val request = MemoirExportRequest("Our Story", includeMetadata = false)
        val sink = ByteArrayOutputStream()
        studio.writeExportStreaming(request, cache) { staged ->
            staged.inputStream().use { it.copyTo(sink) }
        }
        assertNull(studio.state.value.error)
        assertTrue(studio.state.value.reply.startsWith("Exported Our Story"))
        assertEquals(
            MemoirExporter.export(vault.memoir.snapshot(), request),
            sink.toString(Charsets.UTF_8)
        )
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    private fun seedExportFixture() {
        val chapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.",
            emptyList(), chapter, 1990, 1991)
    }

    // A sink that accepts `afterBytes` bytes and then fails with an IOException,
    // simulating a SAF provider dying mid-copy (full disk, revoked permission).
    private class FaultingOutputStream(private val afterBytes: Int) : OutputStream() {
        private var written = 0

        override fun write(b: Int) {
            if (written >= afterBytes) throw IOException("Injected mid-copy fault")
            written++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (written >= afterBytes) throw IOException("Injected mid-copy fault")
            val allowed = minOf(len, afterBytes - written)
            written += allowed
            if (written >= afterBytes) throw IOException("Injected mid-copy fault")
        }
    }

    // M-04: utterance/session deletion unlinks the vault clip file as well
    // as the row — and never unlinks a file outside the vault audio dir.
    @Test fun deleteUtteranceRemovesRowAndUnlinksVaultClip() = runTest {
        val audioDir = java.io.File(temporary.root, "memoir_vault/audio").apply { mkdirs() }
        val clip = java.io.File(audioDir, "session_1_1.m4a").apply { writeText("fake-aac") }
        val local = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine, audioVaultDir = audioDir)
        local.initialize()
        local.newSession("Porch")
        val sessionId = local.state.value.activeSessionId!!
        val id = vault.memoir.appendUtterance(sessionId, "The garage smelled of oil.", audioPath = clip.absolutePath)
        local.deleteUtterance(id)
        assertNull(local.state.value.error)
        assertTrue(vault.memoir.utterances().none { it.id == id })
        assertFalse(clip.exists())
    }

    @Test fun deleteUtteranceNeverUnlinksAFileOutsideTheVaultDir() = runTest {
        val audioDir = java.io.File(temporary.root, "memoir_vault/audio").apply { mkdirs() }
        val outside = java.io.File(temporary.root, "outside.m4a").apply { writeText("not-vault") }
        val local = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine, audioVaultDir = audioDir)
        local.initialize()
        local.newSession("Porch")
        val sessionId = local.state.value.activeSessionId!!
        val absolute = vault.memoir.appendUtterance(sessionId, "Absolute outsider.",
            audioPath = outside.absolutePath)
        val traversal = vault.memoir.appendUtterance(sessionId, "Traversal outsider.",
            audioPath = java.io.File(audioDir, "../outside.m4a").absolutePath)
        local.deleteUtterance(absolute)
        local.deleteUtterance(traversal)
        assertNull(local.state.value.error)
        assertTrue(vault.memoir.utterances().isEmpty())
        assertTrue(outside.exists())
    }

    @Test fun deleteSessionRemovesEveryTurnAndUnlinksTheirClips() = runTest {
        val audioDir = java.io.File(temporary.root, "memoir_vault/audio").apply { mkdirs() }
        val clip = java.io.File(audioDir, "session_1_1.m4a").apply { writeText("fake-aac") }
        val local = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine, audioVaultDir = audioDir)
        local.initialize()
        local.newSession("Porch")
        val sessionId = local.state.value.activeSessionId!!
        vault.memoir.appendUtterance(sessionId, "With audio.", audioPath = clip.absolutePath)
        vault.memoir.appendUtterance(sessionId, "Typed only.")
        local.deleteSession(sessionId)
        assertNull(local.state.value.error)
        assertNull(local.state.value.activeSessionId)
        assertTrue(vault.memoir.sessions().isEmpty())
        assertTrue(vault.memoir.utterances().isEmpty())
        assertFalse(clip.exists())
    }

    @Test fun deleteEmptySessionIsWiredToAStudioOperation() = runTest {
        val local = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine)
        local.initialize()
        local.newSession("Empty")
        val empty = local.state.value.activeSessionId!!
        local.deleteEmptySession(empty)
        assertNull(local.state.value.error)
        assertTrue(vault.memoir.sessions().isEmpty())
        local.newSession("Full")
        val full = local.state.value.activeSessionId!!
        vault.memoir.appendUtterance(full, "Do not erase me.")
        local.deleteEmptySession(full)
        assertTrue(local.state.value.error?.contains("cannot be deleted") == true)
        assertEquals(1, vault.memoir.sessions().size)
    }

    @Test fun closeWhileOrbBusyRefusesAndStudioStaysUsable() = runTest {
        studio.initialize()
        studio.beginListening()
        assertEquals(OrbState.LISTENING, studio.state.value.orb)
        val refusal = runCatching { studio.close() }.exceptionOrNull()
        assertTrue(refusal is IllegalStateException)
        assertTrue(refusal?.message?.contains("Finish the current turn") == true)
        studio.submit("The garage smelled of oil.")
        assertNull(studio.state.value.error)
        assertEquals(OrbState.IDLE, studio.state.value.orb)
        studio.close()
        // close() closes the memoir connection (BR-02 quiesce), so durability
        // is verified by reopening the file, not by reading the closed handle.
        reopenedMemoir().use { reopened ->
            assertTrue(reopened.utterances().any { it.verbatimText == "The garage smelled of oil." })
        }
    }

    @Test fun closeLosesNoWritesAndLaterOperationsFailClosed() = runTest {
        studio.initialize()
        studio.newSession("Porch")
        studio.submit("The garage smelled of oil.")
        assertNull(studio.state.value.error)
        studio.close()
        studio.close()
        reopenedMemoir().use { reopened ->
            assertEquals(1, reopened.utterances().count { it.speaker == Speaker.USER })
        }
        studio.submit("Too late.")
        assertEquals("The studio is closed", studio.state.value.error)
    }

    /**
     * Reopens the vault file with a fresh connection. studio.close() closes
     * the memoir connection (BR-02 quiesce: the WAL is checkpointed and the
     * file is safe to copy/swap), so post-close durability checks must read
     * through a reopened database, never through the closed handle.
     */
    private fun reopenedMemoir(): MemoirDatabase {
        val schema = java.io.File(com.sovereign.memoirforge.repositoryRoot, "schema/memoir_v1.sql").readText()
        return MemoirDatabase(com.sovereign.memoirforge.JdbcSqlConnection(vault.file), schema)
    }

    @Test fun closeThenSwappedFileIsReadOnReopen() = runTest {
        studio.initialize()
        studio.newSession("Original")
        studio.submit("The original garage.")
        studio.close()

        val otherDir = java.io.File(temporary.root, "other").apply { mkdirs() }
        val other = TestVault(otherDir)
        try {
            val otherSession = other.memoir.createSession("Swapped", GrillingPreset.SENSORY)
            other.memoir.appendUtterance(otherSession, "The swapped garage.")
        } finally {
            other.close()
        }
        java.nio.file.Files.copy(other.file.toPath(), vault.file.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING)

        val schema = java.io.File(com.sovereign.memoirforge.repositoryRoot, "schema/memoir_v1.sql").readText()
        MemoirDatabase(com.sovereign.memoirforge.JdbcSqlConnection(vault.file), schema).use { reopened ->
            val reopenedStudio = MemoirStudio(reopened, vault.lexical, vault.persona,
                DeterministicInterviewerEngine(reopened, vault.lexical))
            reopenedStudio.initialize()
            assertNull(reopenedStudio.state.value.error)
            val utterances = reopenedStudio.state.value.vault.utterances
            assertEquals(listOf("The swapped garage."), utterances.map { it.verbatimText })
            reopenedStudio.close()
        }
    }

    // F-03: a failed engine evaluation must not leave the user utterance
    // behind, or a retry of the same clip inserts a duplicate row and a
    // discard deletes audio that row still references.
    @Test fun failedTurnRollsBackItsUtteranceSoARetryCannotDuplicateIt() = runTest {
        val failing = FailingOnceEngine(engine)
        studio = MemoirStudio(vault.memoir, vault.lexical, vault.persona, failing)
        studio.initialize()
        studio.newSession("Turn")
        studio.submit("The garage smelled of acrid oil.")
        assertTrue(studio.state.value.error?.contains("engine boom") == true)
        assertEquals(0, vault.memoir.utterances().count { it.speaker == Speaker.USER })
        studio.submit("The garage smelled of acrid oil.")
        assertEquals(1, vault.memoir.utterances().count { it.speaker == Speaker.USER })
    }

    // F-03: a pending clip whose audio is linked to a saved memory is kept.
    @Test fun discardingAPendingClipNeverDeletesAudioALinkedMemoryUses() = runTest {
        val audioDir = temporary.newFolder("vault-audio")
        val guarded = MemoirStudio(vault.memoir, vault.lexical, vault.persona, engine,
            audioVaultDir = audioDir)
        guarded.initialize()
        guarded.newSession("Audio")
        val session = guarded.state.value.activeSessionId!!
        val linked = java.io.File(audioDir, "linked.m4a").apply { writeText("audio") }
        val orphan = java.io.File(audioDir, "orphan.m4a").apply { writeText("audio") }
        vault.memoir.appendUtterance(session, "saved memory", audioPath = linked.canonicalPath)
        assertFalse(guarded.discardPendingClipAudio(AudioClip(session, linked.canonicalPath, 0, 1000)))
        assertTrue(linked.exists())
        assertTrue(guarded.discardPendingClipAudio(AudioClip(session, orphan.canonicalPath, 0, 1000)))
        assertFalse(orphan.exists())
    }

    // F-04: a recovered clip from a finished session gets its own recovery
    // session instead of being unretryable (and blocking the orb forever).
    @Test fun recoveredClipFromAFinishedSessionGetsARecoverySession() = runTest {
        studio.initialize()
        studio.newSession("Closed session")
        val closed = studio.state.value.activeSessionId!!
        studio.endSession()
        studio.submit("typed transcript",
            AudioClip(closed, "/private/memoir_vault/audio/session_1_1.m4a", 0, 1000))
        assertNull(studio.state.value.error)
        val active = studio.state.value.activeSessionId!!
        assertNotEquals(closed, active)
        assertEquals("Recovered audio", vault.memoir.sessions().single { it.id == active }.title)
        assertEquals(active, vault.memoir.utterances().first { it.speaker == Speaker.USER }.sessionId)
    }

    // F-04: a still-open recording session is re-activated for its clip.
    @Test fun recoveredClipFromADanglingRecordingSessionReactivatesIt() = runTest {
        studio.initialize()
        studio.endSession()
        val dangling = vault.memoir.createSession("Dangling", GrillingPreset.SENSORY)
        studio.submit("typed transcript",
            AudioClip(dangling, "/private/memoir_vault/audio/session_2_2.m4a", 0, 1000))
        assertNull(studio.state.value.error)
        assertEquals(dangling, studio.state.value.activeSessionId)
        assertEquals(dangling,
            vault.memoir.utterances().first { it.speaker == Speaker.USER }.sessionId)
    }

    private class FailingOnceEngine(private val delegate: MemoirLlmEngine) : MemoirLlmEngine {
        private var remainingFailures = 1
        override val status = delegate.status
        override suspend fun loadModel(modelPath: String, contextTokens: Int, cpuThreads: Int) =
            delegate.loadModel(modelPath, contextTokens, cpuThreads)
        override suspend fun updatePersonaPrefix(prefix: PersonaPrefix) =
            delegate.updatePersonaPrefix(prefix)
        override suspend fun evaluateTurn(context: InterviewTurnContext) =
            if (remainingFailures > 0) {
                remainingFailures--
                Result.failure(IllegalStateException("engine boom"))
            } else delegate.evaluateTurn(context)
        override suspend fun distillScene(rawUtterances: List<String>, voicePreservationBias: Float) =
            delegate.distillScene(rawUtterances, voicePreservationBias)
        override suspend fun unload() = delegate.unload()
    }
}
