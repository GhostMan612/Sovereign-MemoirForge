// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.JdbcSqlConnection
import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.repositoryRoot
import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoirDatabaseTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private val db get() = vault.memoir

    @Before fun setUp() { vault = TestVault(temporary.root) }
    @After fun tearDown() { vault.close() }
    private fun session() = db.createSession("Porch", GrillingPreset.SENSORY)
    private fun turn() = db.appendUtterance(session(), "Oil clattered in the garage.")

    @Test fun sessionCrudAndStatusArePersisted() {
        val id = session()
        db.renameSession(id, "Winter porch")
        assertEquals("Winter porch", db.sessions().single().title)
        db.finishSession(id)
        assertEquals(SessionStatus.TRANSCRIBED, db.sessions().single().status)
        assertEquals(123456789L, db.sessions().single().endedAt)
        db.deleteEmptySession(id)
        assertTrue(db.sessions().isEmpty())
    }

    @Test fun rawSourcesArePreservedIncludingWhitespaceAndSpeaker() {
        val id = session()
        val raw = "  Ain't changing this.\nNot one word.  "
        db.appendUtterance(id, raw, audioPath = "memoir_vault/audio/turn.m4a", startMs = 10, endMs = 20,
            confidence = Confidence.LORE)
        db.appendUtterance(id, "What happened next?", Speaker.ORB)
        val source = db.utterances(id).first()
        assertEquals(raw, source.verbatimText)
        assertEquals(Confidence.LORE, source.confidence)
        assertEquals(10L, source.startMs)
        assertEquals(20L, source.endMs)
        assertEquals("memoir_vault/audio/turn.m4a", source.audioPath)
        assertEquals(Speaker.ORB, db.utterances(id).last().speaker)
    }

    @Test fun sessionsWithPrimarySourcesCannotBeDeleted() {
        val id = session()
        db.appendUtterance(id, "Do not erase me.")
        assertThrows(IllegalArgumentException::class.java) { db.deleteEmptySession(id) }
        assertEquals(1, db.utterances(id).size)
        assertEquals(1, db.sessions().size)
    }

    @Test fun finalizedSessionsRejectNewTurns() {
        val id = session()
        db.finishSession(id)
        assertThrows(IllegalArgumentException::class.java) { db.appendUtterance(id, "Too late") }
    }

    @Test fun invalidUtterancesDoNotWriteRows() {
        val id = session()
        assertThrows(IllegalArgumentException::class.java) { db.appendUtterance(id, " ") }
        assertThrows(IllegalArgumentException::class.java) { db.appendUtterance(id, "x", startMs = 20, endMs = 10) }
        assertThrows(IllegalArgumentException::class.java) { db.appendUtterance(999, "x") }
        assertTrue(db.utterances().isEmpty())
    }

    @Test fun ftsSearchFindsRealUserTurnsAndExcludesCurrentTurnAndOrb() {
        val id = session()
        val prior = db.appendUtterance(id, "Acrid oil in the garage.")
        val current = db.appendUtterance(id, "Acrid oil again.")
        db.appendUtterance(id, "Acrid?", Speaker.ORB)
        assertEquals(listOf(prior), db.searchUtterances("acrid", current).map { it.id })
    }

    @Test fun ftsInputIsEscapedRatherThanExecutedAsQuerySyntax() {
        turn()
        assertEquals(1, db.searchUtterances("garage\" OR (clattered*) --").size)
        assertTrue(db.searchUtterances("\"***\"").isEmpty())
        assertTrue(db.searchUtterances("the and I").isEmpty())
    }

    @Test fun chapterAndSceneCrudMaintainFtsAndSourceLinks() {
        val source = turn()
        val chapter = db.createChapter("Teen years", "1990s", "The old town")
        val scene = db.createScene("Garage", "Acrid fumes.", listOf(source), chapter, 1991, 1992)
        assertEquals(scene, db.searchScenes("acrid").single().id)
        val stored = db.scenes().single()
        assertEquals(listOf(source), stored.sourceUtteranceIds)
        assertEquals(1991, stored.yearStart)
        db.updateScene(stored.copy(title = "River", polishedMd = "Cold water."))
        assertTrue(db.searchScenes("acrid").isEmpty())
        assertEquals(scene, db.searchScenes("water").single().id)
        db.updateChapter(db.chapters().single().copy(title = "By the river"))
        assertEquals("By the river", db.chapters().single().title)
        db.deleteChapter(chapter)
        assertNull(db.scenes().single().chapterId)
        db.deleteScene(scene)
        assertTrue(db.searchScenes("water").isEmpty())
        assertEquals("Oil clattered in the garage.", db.utterances().single().verbatimText)
    }

    @Test fun sceneValidationRejectsInvalidSourcesAndDates() {
        val source = turn()
        assertThrows(IllegalArgumentException::class.java) { db.createScene("x", "text", listOf(999)) }
        assertThrows(IllegalArgumentException::class.java) { db.createScene("x", "text", listOf(source), yearStart = 2000, yearEnd = 1990) }
        assertThrows(IllegalArgumentException::class.java) { db.createScene("x", "", listOf(source)) }
        assertTrue(db.scenes().isEmpty())
    }

    @Test fun distillationIsTransactionalAndPreservesOriginals() {
        val id = session()
        val source = db.appendUtterance(id, "My exact voice.")
        assertThrows(IllegalArgumentException::class.java) { db.saveDistillation(id, "Draft", "") }
        assertTrue(db.chapters().isEmpty())
        assertTrue(db.scenes().isEmpty())
        val scene = db.saveDistillation(id, "Draft", "My edited voice.")
        assertEquals(scene, db.scenes().single().id)
        assertEquals(listOf(source), db.scenes().single().sourceUtteranceIds)
        assertEquals("My exact voice.", db.utterances().single().verbatimText)
        assertEquals(SessionStatus.DISTILLED, db.sessions().single().status)
        assertThrows(IllegalArgumentException::class.java) { db.saveDistillation(id, "Duplicate", "x") }
        assertEquals(1, db.chapters().size)
    }

    @Test fun entityUpsertPreservesIdentityAndPseudonyms() {
        val id = db.upsertEntity(EntityType.PERSON, "Joe", "J", "father", "Builder")
        val same = db.upsertEntity(EntityType.PERSON, "Joe", "John", "father", "Carpenter")
        assertEquals(id, same)
        assertEquals("John", db.entities().single().pseudonym)
        assertEquals("Carpenter", db.entities().single().notesMd)
        db.deleteEntity(id)
        assertTrue(db.entities().isEmpty())
    }

    @Test fun uniqueEventYearChangesAreFlagged() {
        val entity = db.upsertEntity(EntityType.EVENT, "Graduation")
        db.addMention(entity, turn(), 1995)
        assertTrue(db.yearConflicts(entity, 1995).isEmpty())
        assertEquals(YearConflict("Graduation", 1995, 1998), db.yearConflicts(entity, 1998).single())
    }

    @Test fun personAgeYearChecksAllowBirthdaysButNotConflictingBirthYears() {
        val entity = db.upsertEntity(EntityType.PERSON, "Joe")
        db.addMention(entity, turn(), 1990, 20)
        assertTrue(db.yearConflicts(entity, 2000, 30).isEmpty())
        assertTrue(db.yearConflicts(entity, 2001, 30).isEmpty())
        assertEquals(YearConflict("Joe", 2000, 2005), db.yearConflicts(entity, 2005, 30).single())
        assertTrue(db.yearConflicts(entity, 2010).isEmpty())
    }

    @Test fun differentVisitsToAPlaceAreNotTimelineContradictions() {
        val place = db.upsertEntity(EntityType.PLACE, "Garage")
        db.addMention(place, turn(), 1980)
        assertTrue(db.yearConflicts(place, 1990).isEmpty())
    }

    @Test fun knownNamesProducePersistedMentionsAndConflicts() {
        val event = db.upsertEntity(EntityType.EVENT, "Graduation")
        val id = session()
        val prior = db.appendUtterance(id, "Graduation was in 1995.")
        assertTrue(db.recordKnownMentions(prior, "Graduation was in 1995.").isEmpty())
        val current = db.appendUtterance(id, "Graduation was in 1998.")
        assertEquals(YearConflict("Graduation", 1995, 1998),
            db.recordKnownMentions(current, "Graduation was in 1998.").single())
        assertEquals(2, db.mentions(event).size)
    }

    @Test fun ambiguousSentencesDoNotFabricateEntityMentions() {
        val joe = db.upsertEntity(EntityType.PERSON, "Joe")
        db.upsertEntity(EntityType.PERSON, "Jane")
        val source = turn()
        db.recordKnownMentions(source, "Joe and Jane went in 1995. Joe moved between 1996 and 1998.")
        assertTrue(db.mentions(joe).isEmpty())
    }

    @Test fun openLoopCreateReadResolveAndDeleteUseForeignKeys() {
        val source = turn()
        val loop = db.createOpenLoop("Which winter?", "timeline", 1)
        assertEquals(loop, db.openLoops().single().id)
        assertThrows(Exception::class.java) { db.resolveOpenLoop(loop, 999) }
        db.resolveOpenLoop(loop, source)
        assertTrue(db.openLoops().isEmpty())
        assertEquals(source, db.openLoops(false).single().resolvedByUtteranceId)
        db.deleteOpenLoop(loop)
        assertTrue(db.openLoops(false).isEmpty())
    }

    @Test fun exactSchemasUseWalForeignKeysAndAllFtsTables() {
        assertEquals("wal", vault.sql.query("PRAGMA journal_mode").single().text("journal_mode"))
        assertEquals(1L, vault.sql.query("PRAGMA foreign_keys").single().long("foreign_keys"))
        val tables = vault.sql.query("SELECT name FROM sqlite_master WHERE type = 'table'").map { it.text("name") }
        assertTrue(tables.containsAll(listOf("sessions", "utterances", "chapters", "scenes", "entities",
            "entity_mentions", "open_loops", "utterances_fts", "scenes_fts")))
        assertTrue(vault.sql.query("PRAGMA foreign_key_check").isEmpty())
    }

    @Test fun existingDatabaseReopensWithoutReplacingStories() {
        turn()
        JdbcSqlConnection(vault.file).let { connection ->
            MemoirDatabase(connection, File(repositoryRoot, "schema/memoir_v1.sql").readText()).use {
                assertEquals(1, it.utterances().size)
            }
        }
    }

    @Test fun newerSchemaIsRejectedWithoutDowngradingIt() {
        val file = temporary.newFile("future.db")
        JdbcSqlConnection(file).use { it.execute("PRAGMA user_version = 9") }
        // The refused connection is closed by MemoirDatabase init (BR-22),
        // so the no-write assertion re-opens the file.
        assertThrows(IllegalArgumentException::class.java) {
            MemoirDatabase(JdbcSqlConnection(file), "")
        }
        JdbcSqlConnection(file).use {
            assertEquals(9L, it.query("PRAGMA user_version").single().long("user_version"))
        }
    }

    @Test fun negativeUserVersionIsRefused() {
        val file = temporary.newFile("negative.db")
        JdbcSqlConnection(file).use {
            it.execute("PRAGMA user_version = -1")
            val failure = assertThrows(IllegalArgumentException::class.java) { MemoirDatabase(it, "") }
            assertTrue(failure.message!!.contains("invalid"))
        }
    }

    @Test fun corruptHeaderRefusesOpenWithoutChangingBytes() {
        val file = populatedCopy("header-copy")
        val flipped = file.readBytes().also { it[0] = 'X'.code.toByte() }
        file.writeBytes(flipped)
        JdbcSqlConnection(file).use { connection ->
            assertThrows(Exception::class.java) {
                MemoirDatabase(connection, File(repositoryRoot, "schema/memoir_v1.sql").readText())
            }
        }
        assertArrayEquals(flipped, file.readBytes())
    }

    @Test fun bitFlippedDbRefusesOpenWithoutChangingBytes() {
        val file = populatedCopy("bitflip-copy")
        val flipped = flipPageHeaderByte(file.readBytes())
        file.writeBytes(flipped)
        JdbcSqlConnection(file).use { connection ->
            val failure = assertThrows(Exception::class.java) {
                MemoirDatabase(connection, File(repositoryRoot, "schema/memoir_v1.sql").readText())
            }
            assertTrue(failure.message!!.contains("integrity check"))
        }
        assertArrayEquals(flipped, file.readBytes())
    }

    @Test fun deleteUtteranceRemovesTheRowAndReturnsItsAudioPath() {
        val id = session()
        val withAudio = db.appendUtterance(id, "With audio.", audioPath = "memoir_vault/audio/session_1_1.m4a")
        val typed = db.appendUtterance(id, "Typed only.")
        assertEquals("memoir_vault/audio/session_1_1.m4a", db.deleteUtterance(withAudio))
        assertNull(db.deleteUtterance(typed))
        assertTrue(db.utterances().isEmpty())
        assertTrue(db.searchUtterances("audio").isEmpty())
        assertEquals(1, db.sessions().size)
    }

    @Test fun deleteSessionRemovesEveryTurnAndReturnsTheirAudioPaths() {
        val id = session()
        db.appendUtterance(id, "One.", audioPath = "memoir_vault/audio/a.m4a")
        db.appendUtterance(id, "Two.", audioPath = "memoir_vault/audio/b.m4a")
        db.appendUtterance(id, "Three.")
        assertEquals(listOf("memoir_vault/audio/a.m4a", "memoir_vault/audio/b.m4a"), db.deleteSession(id))
        assertTrue(db.sessions().isEmpty())
        assertTrue(db.utterances().isEmpty())
    }

    @Test fun ftsRebuildRepairsDesyncedIndex() {
        val id = turn()
        assertEquals(1, db.searchUtterances("clattered").size)
        vault.sql.execute(
            "INSERT INTO utterances_fts(utterances_fts, rowid, verbatim_text) VALUES('delete', ?, ?)",
            listOf(id, "Oil clattered in the garage."))
        assertTrue(db.searchUtterances("clattered").isEmpty())
        JdbcSqlConnection(vault.file).use { connection ->
            MemoirDatabase(connection, File(repositoryRoot, "schema/memoir_v1.sql").readText()).use { reopened ->
                assertEquals(listOf(id), reopened.searchUtterances("clattered").map { it.id })
            }
        }
    }

    private fun populatedCopy(name: String): File {
        val dir = File(temporary.root, name).apply { mkdirs() }
        val copy = TestVault(dir)
        val session = copy.memoir.createSession("Porch", GrillingPreset.SENSORY)
        copy.memoir.appendUtterance(session, "Acrid oil in the garage.")
        copy.close()
        return copy.file
    }

    /**
     * Flips the first byte of page 2 (a b-tree page header). A byte flipped
     * inside a text payload stays structurally valid and `quick_check`
     * still reports "ok" — verified on host SQLite 3.45.1 — so the
     * structural flip is the deterministic corruption fixture.
     */
    private fun flipPageHeaderByte(bytes: ByteArray): ByteArray {
        val pageSize = ((bytes[16].toInt() and 0xff) shl 8) or (bytes[17].toInt() and 0xff)
        return bytes.copyOf().also { it[pageSize] = (it[pageSize].toInt() xor 0xff).toByte() }
    }
}
