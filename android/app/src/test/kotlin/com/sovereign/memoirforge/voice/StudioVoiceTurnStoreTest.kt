// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.voice

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.ai.DeterministicInterviewerEngine
import com.sovereign.memoirforge.core.MemoirStudio
import com.sovereign.memoirforge.data.Confidence
import com.sovereign.memoirforge.data.GrillingPreset
import com.sovereign.memoirforge.data.Speaker
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StudioVoiceTurnStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var studio: MemoirStudio
    private lateinit var store: StudioVoiceTurnStore

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        studio = MemoirStudio(vault.memoir, vault.lexical, vault.persona,
            DeterministicInterviewerEngine(vault.memoir, vault.lexical))
        store = StudioVoiceTurnStore(studio)
    }
    @After fun tearDown() { vault.close() }

    @Test fun recognizedTurnPersistsExactClipMetadataAndOrbResponse() = runTest {
        studio.initialize()
        val session = store.ensureSession()
        val clip = AudioClip(session, "/private/memoir_vault/audio/session_${session}_123.m4a", 0, 1800)
        val response = store.evaluate("Back then we moved.", clip)
        val user = vault.memoir.utterances().first { it.speaker == Speaker.USER }
        assertEquals(clip.audioPath, user.audioPath)
        assertEquals(1800L, user.endMs)
        assertEquals(0L, user.startMs)
        assertEquals(Confidence.FUZZY, user.confidence)
        assertEquals("Back then we moved.", user.verbatimText)
        assertEquals(response, vault.memoir.utterances().last().verbatimText)
        assertEquals(OrbState.IDLE, studio.state.value.orb)
    }

    @Test fun clipCannotBeAttachedToADifferentSession() = runTest {
        studio.initialize()
        val session = store.ensureSession()
        val failed = runCatching { store.evaluate("A memory.", AudioClip(session + 1, "/other.m4a", 0, 10)) }
        assertTrue(failed.isFailure)
        assertTrue(vault.memoir.utterances().isEmpty())
    }

    @Test fun rawAndPolishedReadbackStaySeparateFromThePrimarySource() = runTest {
        studio.initialize()
        store.evaluate("The real words.", null)
        store.distill()
        val scene = vault.memoir.scenes().single()
        studio.editScene(scene.id, "Scene", "The edited words.")
        assertEquals("The real words.", store.readback(EchoMode.RAW))
        assertEquals("The edited words.", store.readback(EchoMode.POLISHED))
        assertEquals("The real words.", vault.memoir.utterances().first().verbatimText)
    }

    @Test fun porchListenMoreDoesNotCreateASpokenOrbTurn() = runTest {
        studio.initialize()
        studio.choosePreset(GrillingPreset.PORCH)
        assertNull(store.evaluate("Back then we moved.", null))
        assertEquals(1, vault.memoir.utterances().size)
    }
}
