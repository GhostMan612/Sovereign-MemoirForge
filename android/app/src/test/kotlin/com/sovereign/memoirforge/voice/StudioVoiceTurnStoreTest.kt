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

    // F-04: a recovered clip may belong to a session that is no longer the
    // active one. It is re-linked (the open session is re-activated) instead
    // of being refused, which used to block the orb until the clip was
    // discarded and its audio deleted.
    @Test fun clipFromAnotherRecordingSessionIsRelinkedInsteadOfRefused() = runTest {
        studio.initialize()
        store.ensureSession()
        val other = vault.memoir.createSession("Recovered", GrillingPreset.SENSORY)
        val clip = AudioClip(other, "/private/memoir_vault/audio/session_${other}_9.m4a", 0, 10)
        store.evaluate("A memory.", clip)
        assertNull(studio.state.value.error)
        assertEquals(other, studio.state.value.activeSessionId)
        assertEquals(other,
            vault.memoir.utterances().first { it.speaker == Speaker.USER }.sessionId)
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
