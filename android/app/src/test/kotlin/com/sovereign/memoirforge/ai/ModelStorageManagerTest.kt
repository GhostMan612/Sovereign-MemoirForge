// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelStorageManagerTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun spec(bytes: ByteArray, sha256: String = digest(bytes)) = ApprovedModel(
        id = "test-model", displayName = "Test GGUF", fileName = "test.gguf",
        sizeBytes = bytes.size.toLong(), sha256 = sha256, license = "Apache-2.0",
        sourceRevision = "test", downloadUrl = "https://example.invalid/test"
    )

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun sample() = "GGUF".toByteArray() + ByteArray(996) { (it % 251).toByte() }

    @Test fun verifiedImportLandsAtomicallyAndIsDiscoverable() {
        val directory = File(temporary.root, "models")
        val manager = ModelStorageManager(directory)
        val bytes = sample()
        val installed = manager.import(ByteArrayInputStream(bytes), spec(bytes))
        assertEquals(File(directory, "test.gguf").canonicalFile, installed.file.canonicalFile)
        assertEquals(bytes.size.toLong(), installed.file.length())
        assertTrue(manager.installed(spec(bytes)) != null)
        assertTrue(manager.verifyHash(installed))
        assertFalse(File(directory, "test.gguf.import").exists())
        assertTrue(File(directory, "test.gguf.verified.json").isFile)
    }

    @Test fun wrongSha256IsRejectedAndNoModelIsPublished() {
        val directory = File(temporary.root, "models")
        val manager = ModelStorageManager(directory)
        val bytes = sample()
        val failure = runCatching {
            manager.import(ByteArrayInputStream(bytes), spec(bytes, "0".repeat(64)))
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("SHA-256"))
        assertFalse(File(directory, "test.gguf").exists())
        assertFalse(File(directory, "test.gguf.import").exists())
    }

    @Test fun magicSizeAndTruncationAreRejected() {
        val directory = File(temporary.root, "models")
        val manager = ModelStorageManager(directory)
        val valid = sample()
        assertTrue(runCatching {
            manager.import(ByteArrayInputStream(ByteArray(valid.size)), spec(valid))
        }.isFailure)
        assertTrue(runCatching {
            manager.import(ByteArrayInputStream(valid.copyOf(valid.size - 1)), spec(valid))
        }.isFailure)
        val oversized = valid + byteArrayOf(1)
        assertTrue(runCatching {
            manager.import(ByteArrayInputStream(oversized), spec(valid))
        }.isFailure)
        assertFalse(File(directory, "test.gguf").exists())
    }

    @Test fun tamperedSameSizeModelIsRejectedByInstalledHashVerification() {
        val directory = File(temporary.root, "models")
        val manager = ModelStorageManager(directory)
        val bytes = sample()
        val installed = manager.import(ByteArrayInputStream(bytes), spec(bytes))
        val tampered = bytes.copyOf()
        tampered[100] = (tampered[100].toInt() xor 0xFF).toByte()
        installed.file.writeBytes(tampered)
        assertEquals(bytes.size.toLong(), installed.file.length())
        assertEquals("GGUF", String(tampered.copyOfRange(0, 4), Charsets.US_ASCII))
        assertNull(manager.installed(spec(bytes)))
        assertFalse(manager.verifyHash(installed))
    }

    @Test fun lowFreeSpaceRejectsImportBeforeAnyByteIsWritten() {
        val directory = File(temporary.root, "models")
        val bytes = sample()
        val manager = ModelStorageManager(directory, freeBytes = { 0L })
        val failure = runCatching {
            manager.import(ByteArrayInputStream(bytes), spec(bytes))
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("Not enough free space"))
        // The message names the required bytes (2× the model size).
        assertTrue(failure.message!!.contains((bytes.size.toLong() * 2).toString()))
        assertFalse(File(directory, "test.gguf.import").exists())
        assertFalse(File(directory, "test.gguf").exists())
    }

    @Test fun justBelowTwiceModelSizeRejectsImport() {
        val directory = File(temporary.root, "models")
        val bytes = sample()
        val manager = ModelStorageManager(directory, freeBytes = { bytes.size.toLong() * 2 - 1 })
        assertTrue(runCatching {
            manager.import(ByteArrayInputStream(bytes), spec(bytes))
        }.isFailure)
        assertFalse(File(directory, "test.gguf.import").exists())
    }

    @Test fun exactlyTwiceModelSizePassesThePreflight() {
        val directory = File(temporary.root, "models")
        val bytes = sample()
        val manager = ModelStorageManager(directory, freeBytes = { bytes.size.toLong() * 2 })
        val installed = manager.import(ByteArrayInputStream(bytes), spec(bytes))
        assertEquals(bytes.size.toLong(), installed.file.length())
        assertTrue(manager.installed(spec(bytes)) != null)
    }

    @Test fun installedRequiresSidecarAndManagedPathIsCanonical() {
        val directory = File(temporary.root, "models")
        val manager = ModelStorageManager(directory)
        val bytes = sample()
        val installed = manager.import(ByteArrayInputStream(bytes), spec(bytes))
        assertTrue(File(directory, "test.gguf.verified.json").delete())
        assertNull(manager.installed(spec(bytes)))
        assertTrue(manager.isManaged(installed.file))
        assertFalse(manager.isManaged(File(temporary.root, "outside.gguf")))
    }
}
