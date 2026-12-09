// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.JdbcSqlConnection
import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.repositoryRoot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RestoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var manager: BackupRestoreManager
    private val schema get() = File(repositoryRoot, "schema/memoir_v1.sql").readText()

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

    private inner class TestHooks : RestoreHooks {
        var quiesced = false
        var reopenFailures = 0
        var reopens = 0
        override suspend fun quiesce() {
            quiesced = true
            vault.memoir.close()
        }
        override suspend fun reopen() {
            reopens++
            if (reopenFailures > 0) {
                reopenFailures--
                error("injected reopen failure")
            }
            MemoirDatabase(JdbcSqlConnection(vault.file), schema).use { it.sessions() }
        }
    }

    private fun populate(text: String) {
        val session = vault.memoir.createSession("Porch", GrillingPreset.SENSORY)
        vault.memoir.appendUtterance(session, text)
    }

    private fun exportBytes(): ByteArray {
        val output = ByteArrayOutputStream()
        manager.exportTo(output)
        return output.toByteArray()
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

    private fun rezip(entries: Map<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun withManifest(mutate: (BackupManifest) -> BackupManifest): ByteArray {
        val entries = readArchive(exportBytes()).toMutableMap()
        val manifest = BackupManifest.parse(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        entries["manifest.json"] = mutate(manifest).toJson().toByteArray(Charsets.UTF_8)
        return rezip(entries)
    }

    private fun liveBytes(): ByteArray = vault.file.readBytes()

    private fun sidecarBytes(suffix: String): ByteArray? =
        File(vault.file.path + suffix).takeIf { it.exists() }?.readBytes()

    private fun assertLiveReads(vararg texts: String) {
        MemoirDatabase(JdbcSqlConnection(vault.file), schema).use { db ->
            assertEquals(texts.toList(), db.utterances().map { it.verbatimText })
        }
    }

    @Test fun restoreRoundTripAfterWipeReplacesLiveVault() = runTest {
        populate("Acrid oil in the garage.")
        val archive = exportBytes()
        populate("Winter slush by the door.")
        val hooks = TestHooks()
        manager.restore(ByteArrayInputStream(archive), hooks)
        assertTrue(hooks.quiesced)
        assertEquals(1, hooks.reopens)
        assertFalse(File(temporary.root, "rollback").exists())
        assertFalse(File(temporary.root, "cache/restore-staging").exists())
        assertLiveReads("Acrid oil in the garage.")
    }

    @Test fun futureSchemaRefusesBeforeQuiesceAndLiveSurvives() = runTest {
        populate("Acrid oil in the garage.")
        val before = liveBytes()
        val archive = withManifest { it.copy(dbSchemaVersion = 999) }
        val hooks = TestHooks()
        val failure = runCatching { manager.restore(ByteArrayInputStream(archive), hooks) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure!!.message!!.contains("newer than this app"))
        assertFalse(hooks.quiesced)
        assertArrayEquals(before, liveBytes())
        assertLiveReads("Acrid oil in the garage.")
    }

    // P11 / BR-16 (F8): the future-version refusal's no-write guarantee,
    // pinned for the WAL sidecars as well as the main file. The vault is
    // deliberately NOT closed here, so the WAL is uncheckpointed — the
    // exact case the audit could not settle from code. A refusal through
    // the restore path must not touch memoir.db, memoir.db-wal, or
    // memoir.db-shm: nothing opens the live database before checkSchema
    // throws, and this test fails if that ever changes.
    //
    // The bytes are captured AFTER building the archive, not before:
    // building it (exportTo) legitimately opens new connections to the
    // live database, and opening a WAL connection updates the -shm
    // read marks — so a capture taken before the export would differ
    // from the post-export state even though the restore touched
    // nothing. The pin is about the restore attempt only.
    @Test fun futureSchemaRefusalLeavesWalSidecarsUntouched() = runTest {
        populate("Acrid oil in the garage.")
        val archive = withManifest { it.copy(dbSchemaVersion = 999) }
        val before = liveBytes()
        val walBefore = sidecarBytes("-wal")
        val shmBefore = sidecarBytes("-shm")
        assertNotNull("expected an uncheckpointed WAL beside the live vault", walBefore)
        val hooks = TestHooks()
        val failure = runCatching { manager.restore(ByteArrayInputStream(archive), hooks) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure!!.message!!.contains("newer than this app"))
        assertFalse(hooks.quiesced)
        assertArrayEquals(before, liveBytes())
        assertArrayEquals(walBefore, sidecarBytes("-wal"))
        assertArrayEquals(shmBefore, sidecarBytes("-shm"))
        assertLiveReads("Acrid oil in the garage.")
    }

    @Test fun bitFlippedStagedDbRefusesAtQuickCheckAndLiveSurvives() = runTest {
        populate("Acrid oil in the garage.")
        val before = liveBytes()
        val entries = readArchive(exportBytes()).toMutableMap()
        val snapshot = entries.getValue("memoir.db")
        val pageSize = ((snapshot[16].toInt() and 0xff) shl 8) or (snapshot[17].toInt() and 0xff)
        val flipped = snapshot.copyOf().also { it[pageSize] = (it[pageSize].toInt() xor 0xff).toByte() }
        entries["memoir.db"] = flipped
        val manifest = BackupManifest.parse(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        entries["manifest.json"] = manifest.copy(
            files = listOf(BackupManifestFile("memoir.db", flipped.size.toLong(), Sha256.bytes(flipped)))
        ).toJson().toByteArray(Charsets.UTF_8)
        val hooks = TestHooks()
        val failure = runCatching {
            manager.restore(ByteArrayInputStream(rezip(entries)), hooks)
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("integrity check"))
        assertFalse(hooks.quiesced)
        assertArrayEquals(before, liveBytes())
    }

    @Test fun manifestTamperRefusesAndLiveSurvives() = runTest {
        populate("Acrid oil in the garage.")
        val before = liveBytes()
        // Corrupt ONLY the hash, keeping the true size: verifyManifest
        // checks size first, so a wrong size trips "Manifest size mismatch"
        // and this test would never exercise the SHA-256 gate it names.
        val entries = readArchive(exportBytes()).toMutableMap()
        val dbBytes = entries.getValue("memoir.db")
        val manifest = BackupManifest.parse(entries.getValue("manifest.json").toString(Charsets.UTF_8))
        entries["manifest.json"] = manifest.copy(
            files = listOf(BackupManifestFile("memoir.db", dbBytes.size.toLong(), "b".repeat(64)))
        ).toJson().toByteArray(Charsets.UTF_8)
        val archive = rezip(entries)
        val hooks = TestHooks()
        val failure = runCatching { manager.restore(ByteArrayInputStream(archive), hooks) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("SHA-256"))
        assertFalse(hooks.quiesced)
        assertArrayEquals(before, liveBytes())
    }

    @Test fun zipSlipEntryIsRefused() = runTest {
        populate("Acrid oil in the garage.")
        val before = liveBytes()
        val entries = readArchive(exportBytes()).toMutableMap()
        entries["../evil.db"] = "evil".toByteArray(Charsets.UTF_8)
        val hooks = TestHooks()
        val failure = runCatching {
            manager.restore(ByteArrayInputStream(rezip(entries)), hooks)
        }.exceptionOrNull()
        assertNotNull(failure)
        assertFalse(File(temporary.root, "evil.db").exists())
        assertFalse(hooks.quiesced)
        assertArrayEquals(before, liveBytes())
    }

    @Test fun badMagicWrongAppAndEmptySchemaRefuse() = runTest {
        populate("Acrid oil in the garage.")
        val before = liveBytes()
        val hooks = TestHooks()
        val raw = exportBytes()
        val badMagic = byteArrayOf('X'.code.toByte(), 'X'.code.toByte(), 'X'.code.toByte(), 'X'.code.toByte()) +
            raw.copyOfRange(4, raw.size)
        assertTrue(runCatching {
            manager.restore(ByteArrayInputStream(badMagic), hooks)
        }.exceptionOrNull()!!.message!!.contains("ZIP magic"))
        val wrongApp = withManifest { it.copy(appId = "com.example.other") }
        assertTrue(runCatching {
            manager.restore(ByteArrayInputStream(wrongApp), hooks)
        }.exceptionOrNull()!!.message!!.contains("different app"))
        val empty = withManifest { it.copy(dbSchemaVersion = 0) }
        assertTrue(runCatching {
            manager.restore(ByteArrayInputStream(empty), hooks)
        }.exceptionOrNull()!!.message!!.contains("empty database"))
        assertFalse(hooks.quiesced)
        assertArrayEquals(before, liveBytes())
    }

    @Test fun restoreRefusesWhenFreeSpaceIsShort() = runTest {
        populate("Acrid oil in the garage.")
        val archive = exportBytes()
        val short = manager(freeBytes = 10)
        val hooks = TestHooks()
        val failure = runCatching { short.restore(ByteArrayInputStream(archive), hooks) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("free space"))
        assertFalse(hooks.quiesced)
    }

    @Test fun midSwapFailureRollsBackByteIdentical() = runTest {
        populate("Acrid oil in the garage.")
        val archive = exportBytes()
        populate("Winter slush by the door.")
        // Checkpoint the WAL first: a byte comparison is only meaningful
        // once the frames are in the main file (reopen would checkpoint).
        vault.close()
        val before = liveBytes()
        val hooks = TestHooks().also { it.reopenFailures = 1 }
        val failure = runCatching { manager.restore(ByteArrayInputStream(archive), hooks) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("injected reopen failure"))
        assertEquals(2, hooks.reopens)
        assertArrayEquals(before, liveBytes())
        assertFalse(File(temporary.root, "rollback").exists())
        assertLiveReads("Acrid oil in the garage.", "Winter slush by the door.")
    }

    @Test fun reopenAlwaysFailingStillRestoresLiveDb() = runTest {
        populate("Acrid oil in the garage.")
        val archive = exportBytes()
        populate("Winter slush by the door.")
        vault.close()
        val before = liveBytes()
        val hooks = TestHooks().also { it.reopenFailures = 2 }
        val failure = runCatching { manager.restore(ByteArrayInputStream(archive), hooks) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("injected reopen failure"))
        assertTrue(failure.suppressed.any { it.message!!.contains("injected reopen failure") })
        assertArrayEquals(before, liveBytes())
        assertLiveReads("Acrid oil in the garage.", "Winter slush by the door.")
    }

    @Test fun restoreIntoFreshInstallWithNoLiveDb() = runTest {
        populate("Acrid oil in the garage.")
        val archive = exportBytes()
        vault.close()
        vault.file.delete()
        File(vault.file.path + "-wal").delete()
        File(vault.file.path + "-shm").delete()
        assertFalse(vault.file.exists())
        val hooks = TestHooks()
        manager.restore(ByteArrayInputStream(archive), hooks)
        assertTrue(hooks.quiesced)
        assertLiveReads("Acrid oil in the garage.")
    }

    private fun recoveryManager(db: File, dir: File) = BackupRestoreManager(
        dbFile = db,
        cacheDir = File(dir, "cache"),
        connectionFactory = { file, readOnly -> JdbcSqlConnection(file, readOnly) },
        freeBytes = { Long.MAX_VALUE },
        clock = { 1_700_000_000_000L }
    )

    // F-06: a restore that crashed after moving the live DB into rollback/
    // must be recovered at startup, not presented as an empty vault.
    @Test fun interruptedRestoreIsRecoveredWhenTheLiveDatabaseIsMissing() {
        val dir = temporary.newFolder("recovery")
        val db = File(dir, "memoir.db")
        MemoirDatabase(JdbcSqlConnection(db), schema).use {
            it.createSession("Porch", GrillingPreset.SENSORY)
        }
        val rollback = File(dir, "rollback").apply { mkdirs() }
        java.nio.file.Files.move(db.toPath(), File(rollback, "memoir.db").toPath())
        assertFalse(db.exists())

        assertTrue(recoveryManager(db, dir).recoverInterruptedRestore())
        assertTrue(db.exists())
        assertFalse(rollback.exists())
        MemoirDatabase(JdbcSqlConnection(db), schema).use {
            assertEquals(listOf("Porch"), it.sessions().map { session -> session.title })
        }
    }

    // F-06: a healthy live DB means the swap completed; the stale rollback is
    // discarded and nothing is reported as recovered.
    @Test fun staleRollbackIsDiscardedWhenTheLiveDatabaseIsHealthy() {
        val dir = temporary.newFolder("stale")
        val db = File(dir, "memoir.db")
        MemoirDatabase(JdbcSqlConnection(db), schema).use {
            it.createSession("Porch", GrillingPreset.SENSORY)
        }
        val rollback = File(dir, "rollback").apply { mkdirs() }
        java.nio.file.Files.copy(db.toPath(), File(rollback, "memoir.db").toPath())

        assertFalse(recoveryManager(db, dir).recoverInterruptedRestore())
        assertFalse(rollback.exists())
        assertTrue(db.exists())
    }
}
