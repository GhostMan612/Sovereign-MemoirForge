// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import com.sovereign.memoirforge.JdbcSqlConnection
import com.sovereign.memoirforge.TestVault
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

/**
 * NEW-01: the share contract between the Settings backup entry point
 * (MainActivity's SAF launchers) and the backup mechanism. The launchers
 * cannot run on the JVM (no Activity, no ContentResolver), so this pins
 * the contract they are built from — and proves the mechanism produces
 * exactly the bytes the contract advertises. The on-device SAF round-trip
 * (picker → exportBackup/restoreBackup → file a user can re-open) is a
 * Moto G device leg, not claimed here.
 */
class BackupContractTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var manager: BackupRestoreManager

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        manager = BackupRestoreManager(
            dbFile = vault.file,
            cacheDir = File(temporary.root, "cache"),
            connectionFactory = { file, readOnly -> JdbcSqlConnection(file, readOnly) },
            freeBytes = { Long.MAX_VALUE },
            clock = { 1_700_000_000_000L }
        )
    }

    @After fun tearDown() { vault.close() }

    @Test fun exportAdvertisesAZipMimeType() {
        assertEquals("application/zip", BackupRestoreManager.EXPORT_MIME_TYPE)
    }

    @Test fun exportFileNameIsAZipNeverAnSbk() {
        assertEquals("memoirforge-backup.zip", BackupRestoreManager.EXPORT_FILE_NAME)
        // `.sbk` is the passphrase-encrypted format from P4 (BR-14,
        // decision-gated). Naming this plaintext archive `.sbk` would
        // promise encryption that does not exist yet.
        assertFalse(BackupRestoreManager.EXPORT_FILE_NAME.endsWith(".sbk"))
    }

    @Test fun restoreAcceptsTheExportMimeTypeWithAWildcardFallback() {
        val types = BackupRestoreManager.RESTORE_MIME_TYPES
        assertTrue(types.contains("application/zip"))
        // A `.zip` saved by another app or renamed by the user may arrive
        // with a generic MIME type; without the fallback the picker would
        // refuse to show it at all.
        assertTrue(types.contains("*/*"))
    }

    @Test fun exportedArchiveMatchesTheAdvertisedShareContract() {
        val output = ByteArrayOutputStream()
        manager.exportTo(output)
        val bytes = output.toByteArray()
        // The picker advertises a ZIP: the first four bytes are the ZIP
        // magic, and the entries are exactly the companion's documented
        // entry names — nothing the picker cannot hand back to restore.
        assertArrayEquals(BackupRestoreManager.ZIP_MAGIC, bytes.copyOfRange(0, 4))
        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries += entry.name
            }
        }
        assertEquals(
            setOf(BackupRestoreManager.DB_ENTRY, BackupRestoreManager.MANIFEST_ENTRY),
            entries
        )
    }
}
