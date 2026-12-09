// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GgmlModelMagicTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun ggmlBytes(bodySize: Int = 996) =
        byteArrayOf(0x6c, 0x6d, 0x67, 0x67) + ByteArray(bodySize) { (it % 251).toByte() }

    private fun write(name: String, bytes: ByteArray): File {
        val file = File(temporary.root, name)
        file.writeBytes(bytes)
        return file
    }

    @Test fun magicConstantIsPinned() {
        assertEquals(0x67676d6c, GgmlModelMagic.GGML_MODEL_MAGIC)
        assertArrayEquals(byteArrayOf(0x6c, 0x6d, 0x67, 0x67), GgmlModelMagic.MAGIC_BYTES)
    }

    @Test fun ggmlFilePasses() {
        assertTrue(GgmlModelMagic.hasGgmlMagic(write("model.bin", ggmlBytes())))
    }

    @Test fun ggufFileFails() {
        val gguf = "GGUF".toByteArray() + ByteArray(996)
        assertFalse(GgmlModelMagic.hasGgmlMagic(write("model.gguf", gguf)))
    }

    @Test fun shortFileFails() {
        assertFalse(GgmlModelMagic.hasGgmlMagic(write("short.bin", byteArrayOf(0x6c, 0x6d))))
    }

    @Test fun emptyFileFails() {
        assertFalse(GgmlModelMagic.hasGgmlMagic(write("empty.bin", ByteArray(0))))
    }

    @Test fun missingFileFailsWithoutThrowing() {
        assertFalse(GgmlModelMagic.hasGgmlMagic(File(temporary.root, "absent.bin")))
    }

    @Test fun headerOverloadChecksFirstFourBytesOnly() {
        assertTrue(GgmlModelMagic.hasGgmlMagic(byteArrayOf(0x6c, 0x6d, 0x67, 0x67, 0x00)))
        assertFalse(GgmlModelMagic.hasGgmlMagic(byteArrayOf(0x6c, 0x6d, 0x67, 0x68)))
        assertFalse(GgmlModelMagic.hasGgmlMagic(byteArrayOf(0x6c, 0x6d, 0x67)))
        // Big-endian spelling of the same int is NOT the magic: order matters.
        assertFalse(GgmlModelMagic.hasGgmlMagic(byteArrayOf(0x67, 0x67, 0x6d, 0x6c)))
    }

    @Test fun magicOnlyIsNotAShaCheck() {
        // A file with the right magic and garbage after it still passes:
        // this is format identification, not verification. The catalog's
        // SHA-256 + exact-size bar (ModelStorageManager) is what verifies.
        assertTrue(GgmlModelMagic.hasGgmlMagic(write("garbage.bin", ggmlBytes(4))))
    }
}
