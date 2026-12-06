// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.JdbcSqlConnection
import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.repositoryRoot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupRestoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var manager: BackupRestoreManager

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        manager = manager(freeBytes = Long.MAX_VALUE)
    }

    @After fun tearDown() { vault.close() }

    private fun manager(freeBytes: Long) = BackupRestoreManager(
        dbFile = vault.file,
        cacheDir = File(temporary.root, "cache"),
        connectionFactory = { file, readOnly -> JdbcSqlConnection(file, readOnly) },
        freeBytes = { freeBytes },
        clock = { 1_700_000_000_000L }
    )

    private fun populate() {
        val session = vault.memoir.createSession("Porch", GrillingPreset.SENSORY)
        val first = vault.memoir.appendUtterance(session, "Acrid oil in the garage.")
        vault.memoir.appendUtterance(session, "Winter slush by the door.")
        val entity = vault.memoir.upsertEntity(EntityType.EVENT, "Graduation", "G", "school", "June")
        vault.memoir.addMention(entity, first, 1995)
        val chapter = vault.memoir.createChapter("Teen years", "1990s", "The old town")
        vault.memoir.createScene("Garage", "Acrid fumes.", listOf(first), chapter, 1991, 1992)
        vault.memoir.createOpenLoop("Which winter?")
    }

    private fun readArchive(bytes: ByteArray): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    private fun exportBytes(): ByteArray {
        val output = ByteArrayOutputStream()
        manager.exportTo(output)
        return output.toByteArray()
    }

    @Test fun exportRoundTripPreservesEveryRowAndFtsStillWorks() {
        populate()
        // Deliberately NOT closing the vault: the WAL is uncheckpointed,
        // which is Pack 9 gate 1's exact case.
        val rawBytes = exportBytes()
        val archive = readArchive(rawBytes)
        assertEquals(setOf("memoir.db", "manifest.json"), archive.keys)
        assertFalse(File(temporary.root, "cache/backup-staging").exists())

        val manifest = BackupManifest.parse(archive.getValue("manifest.json").toString(Charsets.UTF_8))
        assertEquals("com.sovereign.memoirforge", manifest.appId)
        assertEquals(1, manifest.formatVersion)
        assertEquals(1, manifest.dbSchemaVersion)
        assertEquals(1_700_000_000_000L, manifest.createdAt)
        assertEquals(listOf("memoir.db"), manifest.files.map { it.path })
        val snapshot = archive.getValue("memoir.db")
        assertEquals(snapshot.size.toLong(), manifest.files.single().bytes)
        assertEquals(Sha256.bytes(snapshot), manifest.files.single().sha256)
        // The ZIP magic is the archive's first four bytes.
        assertEquals("PK\u0003\u0004", rawBytes.copyOfRange(0, 4).toString(Charsets.UTF_8))

        val restored = temporary.newFile("restored.db").apply { writeBytes(snapshot) }
        MemoirDatabase(JdbcSqlConnection(restored),
            File(repositoryRoot, "schema/memoir_v1.sql").readText()).use { db ->
            assertEquals(vault.memoir.sessions(), db.sessions())
            assertEquals(vault.memoir.utterances(), db.utterances())
            assertEquals(vault.memoir.chapters(), db.chapters())
            assertEquals(vault.memoir.scenes(), db.scenes())
            assertEquals(vault.memoir.entities(), db.entities())
            assertEquals(vault.memoir.openLoops(), db.openLoops())
            assertEquals(vault.memoir.mentionViews(), db.mentionViews())
            assertEquals(1, db.searchUtterances("acrid").size)
            assertEquals(1, db.searchScenes("acrid").size)
        }
        // Export did not disturb the live vault.
        assertEquals(2, vault.memoir.utterances().size)
    }

    @Test fun manifestRoundTripAndStrictParse() {
        val manifest = BackupManifest("com.sovereign.memoirforge", 1, 1, 1_700_000_000_000L,
            listOf(BackupManifestFile("memoir.db", 12, "a".repeat(64))))
        assertEquals(manifest, BackupManifest.parse(manifest.toJson()))
        assertThrows(IllegalArgumentException::class.java) { BackupManifest.parse("not json") }
        assertThrows(IllegalArgumentException::class.java) {
            BackupManifest.parse("""{"app_id":"x","format_version":1,"db_schema_version":1,"created_at":0}""")
        }
        val badDigest = manifest.copy(files = listOf(BackupManifestFile("memoir.db", 12, "zz")))
        assertThrows(IllegalArgumentException::class.java) { BackupManifest.parse(badDigest.toJson()) }
        val absolute = manifest.copy(files = listOf(BackupManifestFile("/etc/passwd", 12, "a".repeat(64))))
        assertThrows(IllegalArgumentException::class.java) { BackupManifest.parse(absolute.toJson()) }
        val parent = manifest.copy(files = listOf(BackupManifestFile("../evil.db", 12, "a".repeat(64))))
        assertThrows(IllegalArgumentException::class.java) { BackupManifest.parse(parent.toJson()) }
    }

    @Test fun exportRefusesCorruptLiveDb() {
        populate()
        vault.close()
        val bytes = vault.file.readBytes().also { it[0] = 'X'.code.toByte() }
        vault.file.writeBytes(bytes)
        val failure = runCatching { exportBytes() }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("integrity check"))
        assertFalse(File(temporary.root, "cache/backup-staging").exists())
    }

    @Test fun exportRefusesWhenFreeSpaceIsShort() {
        populate()
        val short = manager(freeBytes = 10)
        val failure = runCatching { short.exportTo(ByteArrayOutputStream()) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("free space"))
    }

    @Test fun vacuumIntoTargetMustNotExist() {
        populate()
        val target = File(temporary.root, "snap.db")
        manager.vacuumInto(target)
        assertTrue(manager.quickCheck(target))
        assertThrows(IllegalStateException::class.java) { manager.vacuumInto(target) }
    }

    @Test fun refreshLastGoodAndStartupRestoreRecoversCorruptVault() {
        populate()
        vault.close()
        manager.refreshLastGood()
        val backup = manager.lastGoodFile()
        assertTrue(backup.isFile)
        assertTrue(manager.quickCheck(backup))

        val bytes = vault.file.readBytes()
        val pageSize = ((bytes[16].toInt() and 0xff) shl 8) or (bytes[17].toInt() and 0xff)
        bytes[pageSize] = (bytes[pageSize].toInt() xor 0xff).toByte()
        vault.file.writeBytes(bytes)
        assertFalse(manager.quickCheck(vault.file))

        assertTrue(manager.restoreLastGoodIfCorrupt())
        val aside = temporary.root.listFiles()!!.single { it.name.startsWith("memoir.db.corrupt-") }
        assertTrue(aside.isFile)
        assertFalse(manager.restoreLastGoodIfCorrupt())
        MemoirDatabase(JdbcSqlConnection(vault.file),
            File(repositoryRoot, "schema/memoir_v1.sql").readText()).use { db ->
            assertEquals(2, db.utterances().size)
            assertEquals("Acrid oil in the garage.", db.utterances().first().verbatimText)
            assertEquals(1, db.searchUtterances("acrid").size)
        }
    }

    @Test fun refreshLastGoodNeverSnapshotsACorruptDb() {
        populate()
        vault.close()
        val bytes = vault.file.readBytes().also { it[0] = 'X'.code.toByte() }
        vault.file.writeBytes(bytes)
        manager.refreshLastGood()
        assertFalse(manager.lastGoodFile().exists())
    }

    @Test fun startupRestoreRefusesWhenNoGoodCopyExists() {
        populate()
        vault.close()
        val bytes = vault.file.readBytes().also { it[0] = 'X'.code.toByte() }
        vault.file.writeBytes(bytes)
        val failure = runCatching { manager.restoreLastGoodIfCorrupt() }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("no last good copy"))
    }
}
