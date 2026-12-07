// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.persona

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PersonaStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun store() = PersonaStore(temporary.root) { "Default ${it.name}\n" }

    @Test fun firstRunMaterializesAllThreeDefaults() {
        val store = store()
        PersonaFile.entries.forEach {
            assertEquals("Default ${it.name}\n", File(temporary.root, it.fileName).readText())
        }
        assertEquals(64, store.prefix().sha256Hash.length)
        assertFalse(store.hasPendingChanges)
    }

    @Test fun editsRemainBufferedUntilExplicitApply() {
        val store = store()
        val before = store.prefix()
        store.edit(PersonaFile.SOUL, "New soul")
        assertEquals("New soul", store.drafts.value[PersonaFile.SOUL])
        assertEquals(before, store.prefix())
        assertEquals("Default SOUL\n", File(temporary.root, "soul.md").readText())
        assertTrue(store.hasPendingChanges)
        val applied = store.apply()
        assertEquals("New soul", applied.soulMarkdown)
        assertNotEquals(before.sha256Hash, applied.sha256Hash)
        assertEquals("New soul", File(temporary.root, "soul.md").readText())
        assertFalse(store.hasPendingChanges)
    }

    @Test fun noOpApplyAndReopenHaveStableHashes() {
        val store = store()
        val first = store.prefix().sha256Hash
        assertEquals(first, store.apply().sha256Hash)
        assertEquals(first, store().prefix().sha256Hash)
        assertEquals(first, store.apply().sha256Hash)
    }

    @Test fun allPersonaFilesParticipateInInvalidation() {
        val store = store()
        var previous = store.prefix().sha256Hash
        PersonaFile.entries.forEach {
            store.edit(it, "Applied ${it.name}")
            val next = store.apply().sha256Hash
            assertNotEquals(previous, next)
            previous = next
        }
    }

    @Test fun discardRestoresDraftWithoutChangingAppliedFiles() {
        val store = store()
        val before = store.prefix()
        store.edit(PersonaFile.INTENT, "Never applied")
        store.discard()
        assertFalse(store.hasPendingChanges)
        assertEquals(store.applied.value, store.drafts.value)
        assertEquals(before, store.prefix())
    }

    // BR-21: drafts survive a process death (a new store on the same
    // directory) via the .drafts.json sidecar; the applied files are
    // never touched by a draft.
    @Test fun draftsSurviveANewStoreInstanceViaTheSidecar() {
        val store = store()
        store.edit(PersonaFile.SOUL, "Draft soul")
        store.edit(PersonaFile.INTENT, "Draft intent")
        assertTrue(File(temporary.root, ".drafts.json").exists())
        val reopened = store()
        assertEquals("Draft soul", reopened.drafts.value[PersonaFile.SOUL])
        assertEquals("Draft intent", reopened.drafts.value[PersonaFile.INTENT])
        assertTrue(reopened.hasPendingChanges)
        assertEquals("Default SOUL\n", File(temporary.root, "soul.md").readText())
        assertEquals(store.prefix(), reopened.prefix())
    }

    @Test fun applyAndDiscardBothClearTheDraftSidecar() {
        val store = store()
        store.edit(PersonaFile.SOUL, "Draft soul")
        store.apply()
        assertFalse(File(temporary.root, ".drafts.json").exists())
        assertFalse(store.hasPendingChanges)
        store.edit(PersonaFile.SOUL, "Another draft")
        assertTrue(File(temporary.root, ".drafts.json").exists())
        store.discard()
        assertFalse(File(temporary.root, ".drafts.json").exists())
        assertEquals(store.applied.value, store.drafts.value)
    }

    @Test fun corruptDraftSidecarFallsBackToAppliedAndIsDropped() {
        val store = store()
        store.edit(PersonaFile.SOUL, "Draft soul")
        File(temporary.root, ".drafts.json").writeText("not json")
        val reopened = store()
        assertEquals("Default SOUL\n", reopened.drafts.value[PersonaFile.SOUL])
        assertFalse(reopened.hasPendingChanges)
        assertFalse(File(temporary.root, ".drafts.json").exists())
    }

    @Test fun existingUserFilesAreNotOverwrittenByDefaults() {
        File(temporary.root, "memory.md").writeText("A private memory.")
        val store = store()
        assertEquals("A private memory.", store.prefix().memoryMarkdown)
        assertEquals("A private memory.", store().prefix().memoryMarkdown)
    }

    @Test fun hashUsesLengthFramingToAvoidAmbiguousConcatenation() {
        val store = store()
        store.edit(PersonaFile.SOUL, "ab")
        store.edit(PersonaFile.INTENT, "c")
        val first = store.apply().sha256Hash
        store.edit(PersonaFile.SOUL, "a")
        store.edit(PersonaFile.INTENT, "bc")
        assertNotEquals(first, store.apply().sha256Hash)
    }

    @Test fun oversizeEditsAreRejectedWithoutTouchingDraftOrDisk() {
        val store = store()
        val before = store.prefix()
        assertThrows(IllegalArgumentException::class.java) {
            store.edit(PersonaFile.SOUL, "x".repeat(PersonaStore.MAX_FILE_BYTES + 1))
        }
        assertEquals(before, store.prefix())
        assertFalse(store.hasPendingChanges)
    }

    @Test fun interruptedExplicitApplyRollsForwardOnNextOpen() {
        store()
        val pending = JSONObject()
        PersonaFile.entries.forEach { pending.put(it.fileName, "Recovered ${it.name}") }
        File(temporary.root, ".apply-journal.json").writeText(pending.toString())
        File(temporary.root, "soul.md").writeText("Recovered SOUL")
        val recovered = store()
        assertEquals("Recovered INTENT", recovered.prefix().intentMarkdown)
        assertEquals("Recovered MEMORY", recovered.prefix().memoryMarkdown)
        assertFalse(File(temporary.root, ".apply-journal.json").exists())
    }
}
