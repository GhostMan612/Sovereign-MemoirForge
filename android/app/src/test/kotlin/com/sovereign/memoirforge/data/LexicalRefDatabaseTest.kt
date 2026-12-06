// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.JdbcSqlConnection
import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.repositoryRoot
import java.io.File
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LexicalRefDatabaseTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    @Before fun setUp() { vault = TestVault(temporary.root) }
    @After fun tearDown() { vault.close() }

    @Test fun bundledSeedContainsCrutchWordsAndVagueAnchors() {
        assertTrue(vault.lexical.crutchWords("VAGUE_ANCHOR").any { it.phrase == "back then" })
        assertTrue(vault.lexical.crutchWords("VAGUE_ANCHOR").any { it.phrase == "that guy" })
        assertTrue(vault.lexical.crutchWords().any { it.category == "HEDGE" })
    }

    @Test fun crutchScannerUsesCaseInsensitiveWordBoundaries() {
        assertEquals(listOf("back then", "that guy"), vault.lexical.scanCrutches("BACK THEN, that guy left.").map { it.phrase })
        assertTrue(vault.lexical.scanCrutches("back thenish and literallyness").isEmpty())
    }

    @Test fun sensoryVerbShelfAndFiltersQuerySeedData() {
        assertTrue(vault.lexical.sensoryVerbs().any { it.word == "clatter" })
        assertTrue(vault.lexical.sensoryVerbs("sound").all { it.pos == "verb" && it.sensoryDomain == "SOUND" })
        assertTrue(vault.lexical.sensoryVerbs("sound").isNotEmpty())
    }

    @Test fun proustPromptsFilterByEraAndSense() {
        val prompt = vault.lexical.proustPrompts("childhood", "smell").single()
        assertEquals("SMELL", prompt.sense)
        assertTrue(prompt.promptText.contains("kitchen"))
        assertEquals(12, vault.lexical.proustPrompts().size)
    }

    @Test fun lexicalFtsIsRealAndEscapesArbitraryInput() {
        assertTrue(vault.lexical.searchLexemes("sharp").size >= 2)
        assertTrue(vault.lexical.searchLexemes("sharp\" ) OR *").isNotEmpty())
        assertTrue(vault.lexical.searchLexemes("***").isEmpty())
    }

    @Test fun referenceIsActuallyReadOnlyAndStoryWritesDoNotChangeIt() {
        val before = MessageDigest.getInstance("SHA-256").digest(vault.referenceFile.readBytes())
        assertThrows(Exception::class.java) { vault.lexicalSql.execute("INSERT INTO meta VALUES ('bad', 'write')") }
        val session = vault.memoir.createSession("Private", GrillingPreset.PORCH)
        vault.memoir.appendUtterance(session, "Only in the mutable vault.")
        val after = MessageDigest.getInstance("SHA-256").digest(vault.referenceFile.readBytes())
        assertArrayEquals(before, after)
        assertTrue(vault.lexicalSql.query("SELECT name FROM sqlite_master WHERE name = 'utterances'").isEmpty())
    }

    @Test fun wrongSeedVersionRefusesWithMessage() {
        val file = temporary.newFile("seed-v2.db")
        File(repositoryRoot, "android/app/src/main/assets/lexical_seed.db").copyTo(file, overwrite = true)
        JdbcSqlConnection(file).use {
            it.execute("UPDATE meta SET value = '2' WHERE key = 'schema_version'")
        }
        val connection = JdbcSqlConnection(file, readOnly = true)
        try {
            val failure = assertThrows(IllegalStateException::class.java) { LexicalRefDatabase(connection) }
            assertTrue(failure.message!!.contains("version 2"))
        } finally {
            connection.close()
        }
    }

    @Test fun seedWithoutSchemaVersionRefusesWithMessage() {
        val file = temporary.newFile("seed-nometa.db")
        File(repositoryRoot, "android/app/src/main/assets/lexical_seed.db").copyTo(file, overwrite = true)
        JdbcSqlConnection(file).use {
            it.execute("DELETE FROM meta WHERE key = 'schema_version'")
        }
        val connection = JdbcSqlConnection(file, readOnly = true)
        try {
            val failure = assertThrows(IllegalStateException::class.java) { LexicalRefDatabase(connection) }
            assertTrue(failure.message!!.contains("no schema version"))
        } finally {
            connection.close()
        }
    }
}
