// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.data.EntityType
import com.sovereign.memoirforge.data.GrillingPreset
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GapAndContradictionRadarTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private var sessionId: Long = 0L

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        sessionId = vault.memoir.createSession("Timeline", GrillingPreset.CHRONOLOGICAL)
    }

    @After fun tearDown() { vault.close() }

    @Test fun eventMentionsWithDifferentYearsSurfaceOneJumpableConflictPerYearPair() {
        val event = vault.memoir.upsertEntity(EntityType.EVENT, "Graduation")
        val first = utterance("Graduation was in 1995.", audioPath = "memoir_vault/audio/first.m4a")
        val second = utterance("Graduation was in 1998.")
        val third = utterance("Graduation moved to 2001.")
        vault.memoir.addMention(event, first, 1995)
        vault.memoir.addMention(event, second, 1998)
        vault.memoir.addMention(event, third, 2001)

        val conflicts = GapRadarBuilder.build(vault.memoir.snapshot()).conflicts

        assertEquals(3, conflicts.size)
        assertEquals(listOf(1995 to 1998, 1995 to 2001, 1998 to 2001),
            conflicts.map { it.first.mentionedYear!! to it.second.mentionedYear!! })
        val firstConflict = conflicts.first()
        assertEquals(event, firstConflict.entityId)
        assertEquals(first, firstConflict.first.utteranceId)
        assertEquals(second, firstConflict.second.utteranceId)
        assertEquals("memoir_vault/audio/first.m4a", firstConflict.first.utteranceAudioPath)
        assertTrue(firstConflict.first.utteranceText.contains("1995"))
        assertTrue(firstConflict.explanation.contains("1995"))
        assertTrue(firstConflict.explanation.contains("1998"))
    }

    @Test fun personAgeAndYearMentionsSurfaceDifferentImpliedBirthYears() {
        val person = vault.memoir.upsertEntity(EntityType.PERSON, "Joe")
        val first = utterance("Joe turned twenty in 1990.")
        val sameBirth = utterance("Joe turned thirty in 2000.")
        val conflicting = utterance("Joe turned thirty in 2005.")
        vault.memoir.addMention(person, first, 1990, 20)
        vault.memoir.addMention(person, sameBirth, 2000, 30)
        vault.memoir.addMention(person, conflicting, 2005, 30)

        val conflicts = GapRadarBuilder.build(vault.memoir.snapshot()).conflicts

        assertEquals(1, conflicts.size)
        assertEquals(EntityType.PERSON, conflicts.single().entityType)
        assertEquals(first, conflicts.single().first.utteranceId)
        assertEquals(conflicting, conflicts.single().second.utteranceId)
        assertTrue(conflicts.single().explanation.contains("1970"))
        assertTrue(conflicts.single().explanation.contains("1975"))
    }

    @Test fun impliedBirthYearsWithinOneYearDoNotConflict() {
        val person = vault.memoir.upsertEntity(EntityType.PERSON, "Joe")
        val first = utterance("Joe turned twenty in 1990.")
        val birthdayBoundary = utterance("Joe turned thirty in 2001.")
        vault.memoir.addMention(person, first, 1990, 20)
        vault.memoir.addMention(person, birthdayBoundary, 2001, 30)

        assertTrue(GapRadarBuilder.build(vault.memoir.snapshot()).conflicts.isEmpty())
    }

    @Test fun repeatedPlaceYearsAreVisitsNotContradictions() {
        val place = vault.memoir.upsertEntity(EntityType.PLACE, "Garage")
        val first = utterance("The garage mattered in 1980.")
        val second = utterance("The garage mattered again in 1990.")
        vault.memoir.addMention(place, first, 1980)
        vault.memoir.addMention(place, second, 1990)

        assertTrue(GapRadarBuilder.build(vault.memoir.snapshot()).conflicts.isEmpty())
    }

    @Test fun personMentionsWithoutBothYearAndAgeDoNotInventBirthYears() {
        val person = vault.memoir.upsertEntity(EntityType.PERSON, "Joe")
        val first = utterance("Joe turned twenty in 1990.")
        val second = utterance("Joe was remembered in 2000.")
        vault.memoir.addMention(person, first, 1990, 20)
        vault.memoir.addMention(person, second, 2000)

        assertTrue(GapRadarBuilder.build(vault.memoir.snapshot()).conflicts.isEmpty())
    }

    @Test fun unresolvedLoopsAreOrderedByPriorityThenCreationAndResolvedLoopsAreExcluded() {
        val low = vault.memoir.createOpenLoop("Which car was it?", "objects", 3)
        val highFirst = vault.memoir.createOpenLoop("Which winter?", "timeline", 1)
        val highSecond = vault.memoir.createOpenLoop("Who owned the garage?", "people", 1)
        val medium = vault.memoir.createOpenLoop("What did the room smell like?", "sensory", 2)
        val resolved = vault.memoir.createOpenLoop("Already answered", "timeline", 1)
        val source = utterance("The garage smelled of oil.")
        vault.memoir.resolveOpenLoop(resolved, source)

        val radar = GapRadarBuilder.build(vault.memoir.snapshot())

        assertEquals(listOf(highFirst, highSecond, medium, low), radar.loops.map { it.id })
        assertEquals(listOf(1, 1, 2, 3), radar.loops.map { it.priority })
        assertFalse(radar.loops.any { it.id == resolved })
    }

    private fun utterance(text: String, audioPath: String? = null): Long =
        vault.memoir.appendUtterance(sessionId, text, audioPath = audioPath)
}
