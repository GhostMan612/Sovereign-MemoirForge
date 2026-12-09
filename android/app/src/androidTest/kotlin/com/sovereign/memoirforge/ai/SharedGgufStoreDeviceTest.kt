// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device tests for the shared GGUF store (SPEC.md §13). These run on a device
 * or emulator (Glenn's laptop / Moto G) — CI runs JVM tests only, so they are
 * not part of the CI gate. They use a real [DocumentFile]-backed folder (no
 * user SAF grant needed in the test) and real [ParcelFileDescriptor] handles,
 * proving the fd path, the index cache, migration, and tamper refusal with
 * the real Android storage stack. The end-to-end legs (real SAF grant picked
 * by a human, real model download, real llama.cpp generation) are specced in
 * docs/specs/gguf-shared-store-device-checks.md.
 */
@RunWith(AndroidJUnit4::class)
class SharedGgufStoreDeviceTest {
    private lateinit var context: Context
    private lateinit var parent: File
    private lateinit var sharedFolder: File
    private lateinit var legacyDir: File
    private lateinit var store: SharedGgufStore

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    /** A tiny but structurally valid GGUF v3 file (1 KV, 1 tensor, 1000 params). */
    private fun tinyGguf(name: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun u32(v: Int) {
            for (i in 0 until 4) out.write((v shr (8 * i)) and 0xff)
        }
        fun u64(v: Long) {
            for (i in 0 until 8) out.write(((v shr (8 * i)) and 0xff).toInt())
        }
        fun str(s: String) {
            val raw = s.toByteArray(Charsets.UTF_8)
            u64(raw.size.toLong())
            out.write(raw)
        }
        out.write("GGUF".toByteArray())
        u32(3)
        u64(1)
        u64(1)
        str("general.name")
        u32(8)
        str(name)
        str("w")
        u32(1)
        u64(1000)
        u32(1)
        u64(0)
        return out.toByteArray()
    }

    @Before fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        parent = File(context.cacheDir, "gguf-test-parent").also { it.mkdirs() }
        sharedFolder = File(parent, ".Sovereign_GGUFs").also { it.mkdirs() }
        legacyDir = File(context.cacheDir, "gguf-test-legacy").also { it.mkdirs() }
        store = SharedGgufStore(context, legacyDir, DocumentFile.fromFile(parent))
    }

    @After fun tearDown() {
        parent.deleteRecursively()
        legacyDir.deleteRecursively()
        // The store's prefs (migrated markers, legacy-migrated flag) persist
        // across tests in one instrumentation run; clear them so the suite
        // is re-runnable without clearing app data.
        context.getSharedPreferences("shared_gguf_store", Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    @Test fun scanFindsSharedModelAndCachesVerifiedIndex() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        val first = store.scan()
        assertEquals(1, first.models.size)
        assertTrue(first.unrecognized.isEmpty())
        val model = first.models[0]
        assertEquals("Tiny Test", model.displayName)
        assertTrue(model.verified)
        assertEquals(sha(bytes), model.sha256)
        assertEquals(0.000001, model.paramsB, 1e-9)
        assertTrue(File(sharedFolder, "models.json").isFile)
        val second = store.scan()
        assertEquals(1, second.models.size)
        assertEquals(sha(bytes), second.models[0].sha256)
        assertTrue(second.models[0].verified)
    }

    @Test fun fdPathReadsTheSameBytes() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        val model = store.scan().models[0]
        val handle = store.openForLoad(model)
        try {
            assertTrue(handle.fdPath.startsWith("/proc/self/fd/"))
            val readBack = FileInputStream(handle.fdPath).use { it.readBytes() }
            assertArrayEquals(bytes, readBack)
        } finally {
            handle.close()
        }
    }

    @Test fun tamperedFileIsRefusedOnLoad() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        val unverified = store.scan().models[0].copy(verified = false)
        // Corrupt the file after the scan: the recorded hash no longer matches.
        val tampered = bytes.copyOf()
        tampered[30] = (tampered[30].toInt() xor 0xFF).toByte()
        File(sharedFolder, "tiny.gguf").writeBytes(tampered)
        val failure = runCatching { store.openForLoad(unverified) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("failed verification"))
    }

    @Test fun unrecognizedFileIsListedNeverSuggested() {
        File(sharedFolder, "junk.gguf").writeBytes(ByteArray(500) { 7 })
        val scan = store.scan()
        assertTrue(scan.models.isEmpty())
        assertEquals(listOf("junk.gguf"), scan.unrecognized)
    }

    @Test fun migrationMovesLegacyModelOnce() {
        val bytes = tinyGguf("Legacy Tiny")
        val legacy = File(legacyDir, "legacy.gguf").also { it.writeBytes(bytes) }
        val moved = store.migrateLegacy(legacy)
        assertNotNull(moved)
        assertFalse(legacy.exists())
        assertTrue(File(sharedFolder, "legacy.gguf").isFile)
        assertTrue(store.isMigrated(sha(bytes)))
        assertNull(store.migrateLegacy(File(legacyDir, "legacy.gguf")))
    }

    @Test fun storeWithoutAGrantRefusesInsteadOfFallingBack() {
        val ungranted = SharedGgufStore(context, legacyDir)
        assertFalse(ungranted.hasGrant())
        val failure = runCatching { ungranted.scan() }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("not set up"))
    }

    @Test fun canonicalParentGrantLabelsTheDocumentsFolder() {
        // setUp passes the parent as the tree (the canonical flow): the
        // folder inside it is adopted, and no legacy root folder is known.
        assertTrue(store.isCanonicalGrant())
        assertFalse(store.isLegacyRootGrant())
        assertEquals("gguf-test-parent/.Sovereign_GGUFs", store.folderLabel())
        assertNull(store.legacySharedFolder())
        assertNull(store.legacySharedFolderLabel())
        assertFalse(store.legacyMoveAvailable())
        // With a parent actually named Documents, the label is the
        // canonical path.
        val docsParent = File(context.cacheDir, "Documents").also { it.mkdirs() }
        File(docsParent, ".Sovereign_GGUFs").also { it.mkdirs() }
        val docsStore = SharedGgufStore(context, legacyDir, DocumentFile.fromFile(docsParent))
        try {
            assertTrue(docsStore.isCanonicalGrant())
            assertEquals("Documents/.Sovereign_GGUFs", docsStore.folderLabel())
            assertEquals("Documents/.Sovereign_GGUFs", SharedGgufStore.CANONICAL_PATH)
        } finally {
            docsParent.deleteRecursively()
        }
    }

    @Test fun legacyRootFolderIsDetectedAndMigrated() {
        // Legacy setup: the root folder from the PR #40 window, holding a
        // model. The canonical store is the Documents-flow store from setUp
        // (parent grant); the root folder is supplied via the legacy seam.
        val legacyFolder = File(context.cacheDir, ".Sovereign_GGUFs").also { it.mkdirs() }
        val bytes = tinyGguf("Legacy Tiny")
        File(legacyFolder, "legacy.gguf").writeBytes(bytes)
        val legacyStore = SharedGgufStore(context, legacyDir,
            DocumentFile.fromFile(parent),
            DocumentFile.fromFile(legacyFolder))
        try {
            assertTrue(legacyStore.isCanonicalGrant())
            assertFalse(legacyStore.isLegacyRootGrant())
            assertEquals("/storage/emulated/0/.Sovereign_GGUFs", legacyStore.legacySharedFolderLabel())
            assertTrue(legacyStore.legacyMoveAvailable())
            val result = legacyStore.migrateLegacySharedFolder()
            assertEquals(listOf("legacy.gguf"), result.moved)
            assertTrue(result.failed.isEmpty())
            assertTrue(result.legacyFolderRemoved)
            assertFalse(File(legacyFolder, "legacy.gguf").exists())
            assertTrue(File(sharedFolder, "legacy.gguf").isFile)
            assertArrayEquals(bytes, File(sharedFolder, "legacy.gguf").readBytes())
            assertNull(legacyStore.legacySharedFolder())
            // The move never re-prompts: a second move finds nothing to move.
            val again = runCatching { legacyStore.migrateLegacySharedFolder() }.exceptionOrNull()
            assertNotNull(again)
            assertTrue(again!!.message!!.contains("No legacy shared folder"))
        } finally {
            legacyFolder.deleteRecursively()
        }
    }

    // -- D13 deletion guard (lease/refcount in models.json) ---------------------

    @Test fun leaseIsWrittenOnOpen() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        val model = store.scan().models.single { it.fileName == "tiny.gguf" }
        val handle = store.openForLoad(model)
        try {
            val indexText = File(sharedFolder, "models.json").readText()
            assertTrue(indexText.contains("\"leases\""))
            assertTrue(indexText.contains(context.packageName))
            assertTrue(indexText.contains("tiny.gguf"))
        } finally {
            handle.close()
        }
    }

    @Test fun liveLeaseBlocksDelete() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        val model = store.scan().models.single { it.fileName == "tiny.gguf" }
        val handle = store.openForLoad(model)
        try {
            val outcome = store.deleteModel("tiny.gguf")
            assertTrue(outcome is SharedGgufStore.DeleteOutcome.BlockedByLease)
            assertEquals(
                listOf(context.packageName),
                (outcome as SharedGgufStore.DeleteOutcome.BlockedByLease).leasingPackages
            )
            assertTrue(File(sharedFolder, "tiny.gguf").isFile)
        } finally {
            handle.close()
        }
    }

    @Test fun staleLeaseDoesNotBlockDeleteAndIsRemoved() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        val hash = sha(bytes)
        File(sharedFolder, "models.json").writeText(
            """{"version":1,"updated_at":"2026-12-07T00:00:00Z","updated_by":"${context.packageName}",` +
                `"models":[{"file":"tiny.gguf","name":"Tiny Test","source_url":"","sha256":"$hash",` +
                `"params_b":0.0,"quant":"","bytes":${bytes.size},"added_by":"${context.packageName}",` +
                `"added_at":"2026-12-07T00:00:00Z","verified_at":"2026-12-07T00:00:00Z"}],` +
                `"leases":[{"package":"com.other.app","file":"tiny.gguf","last_open":"2020-01-01T00:00:00Z"}]}"""
        )
        // A stale lease does not block — but the single copy still needs its confirmation.
        assertEquals(
            SharedGgufStore.DeleteOutcome.NeedsOnlyCopyConfirmation,
            store.deleteModel("tiny.gguf")
        )
        assertTrue(File(sharedFolder, "tiny.gguf").isFile)
        assertEquals(SharedGgufStore.DeleteOutcome.Deleted, store.deleteModel("tiny.gguf", confirmed = true))
        assertFalse(File(sharedFolder, "tiny.gguf").exists())
        assertFalse(File(sharedFolder, "models.json").readText().contains("com.other.app"))
    }

    @Test fun onlyCopyDeleteNeedsConfirmation() {
        val bytes = tinyGguf("Tiny Test")
        File(sharedFolder, "tiny.gguf").writeBytes(bytes)
        store.scan()
        assertEquals(
            SharedGgufStore.DeleteOutcome.NeedsOnlyCopyConfirmation,
            store.deleteModel("tiny.gguf")
        )
        assertTrue(File(sharedFolder, "tiny.gguf").isFile)
        assertEquals(SharedGgufStore.DeleteOutcome.Deleted, store.deleteModel("tiny.gguf", confirmed = true))
        assertFalse(File(sharedFolder, "tiny.gguf").exists())
        assertTrue(store.readIndex().none { it.file == "tiny.gguf" })
    }

    // F-10: a failed install (wrong hash here) must leave an existing model
    // of the same name untouched, and must not leave the staging document.
    @Test fun failedInstallNeverDestroysAnExistingModel() {
        val existing = tinyGguf("Existing")
        File(sharedFolder, "target.gguf").writeBytes(existing)
        val spec = ApprovedModel(
            id = "test", displayName = "Test", fileName = "target.gguf",
            sizeBytes = 4L, sha256 = "0".repeat(64), license = "Apache-2.0",
            sourceRevision = "test", downloadUrl = "https://example.invalid/model.gguf",
            paramsB = 0.1, quantFileType = 15
        )
        val source = File(legacyDir, "source.bin").apply { writeBytes(tinyGguf("New")) }
        val failure = runCatching { store.installVerifiedFile("target.gguf", source, spec) }
            .exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("failed verification"))
        assertArrayEquals(existing, File(sharedFolder, "target.gguf").readBytes())
        assertFalse(File(sharedFolder, "target.gguf.installing").exists())
    }
}
