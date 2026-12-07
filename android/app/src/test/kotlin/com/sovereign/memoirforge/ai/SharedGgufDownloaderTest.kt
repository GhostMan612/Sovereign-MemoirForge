// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Downloader core tests (SPEC.md §7). The network leg is not exercised here —
 * [SharedGgufDownloader.fetchToTemp] takes a plain [InputStream], so the
 * tamper-rejection path (the acceptance criterion) is testable on the JVM:
 * a mismatched hash, an oversize stream, or a stream that dies mid-read must
 * leave no temp file behind.
 */
class SharedGgufDownloaderTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun downloader() = SharedGgufDownloader(temporary.root)

    @Test fun verifiedStreamLandsInTempFile() {
        val bytes = ByteArray(10_000) { (it % 251).toByte() }
        val tmp = File(temporary.root, "model.download.tmp")
        val landed = downloader().fetchToTemp(
            ByteArrayInputStream(bytes), tmp, bytes.size.toLong(), digest(bytes)
        )
        assertTrue(landed.isFile)
        assertArrayEquals(bytes, landed.readBytes())
    }

    @Test fun tamperedStreamIsRejectedAndNoTempFileRemains() {
        val bytes = ByteArray(10_000) { (it % 251).toByte() }
        val tmp = File(temporary.root, "model.download.tmp")
        val failure = runCatching {
            downloader().fetchToTemp(
                ByteArrayInputStream(bytes), tmp, bytes.size.toLong(), "0".repeat(64)
            )
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("SHA-256"))
        assertFalse(tmp.exists())
    }

    @Test fun oversizeStreamIsRejectedAndNoTempFileRemains() {
        val bytes = ByteArray(10_000) { 1 }
        val tmp = File(temporary.root, "model.download.tmp")
        val failure = runCatching {
            downloader().fetchToTemp(
                ByteArrayInputStream(bytes), tmp, 9_999L, digest(bytes)
            )
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("larger"))
        assertFalse(tmp.exists())
    }

    @Test fun streamDyingMidReadDeletesTheTempFile() {
        val bytes = ByteArray(10_000) { 2 }
        val dying = object : InputStream() {
            private var pos = 0
            override fun read(): Int {
                if (pos >= 5_000) throw java.io.IOException("Connection reset")
                return bytes[pos++].toInt() and 0xff
            }
        }
        val tmp = File(temporary.root, "model.download.tmp")
        val failure = runCatching {
            downloader().fetchToTemp(dying, tmp, bytes.size.toLong(), digest(bytes))
        }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure is java.io.IOException)
        assertFalse(tmp.exists())
    }

    @Test fun downloadWithoutAStoreRefusesInsteadOfDownloadingPrivately() {
        val spec = ModelCatalog.QWEN_2_5_0_5B_INSTRUCT
        val failure = runCatching { downloader().download(spec) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("Shared model store is unavailable"))
        assertTrue(temporary.root.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    // D6 free-space gate (SPEC.md §7): free space must be ≥ 2× the model
    // size before a download starts; below that the download is blocked
    // with a message naming the space needed and the space available.
    // The 2× multiplier is a spec value (Glenn's call, 7 Dec 2026).

    @Test fun exactlyTwiceTheModelSizePassesTheGate() {
        val spec = ModelCatalog.QWEN_3_5_0_8B
        val gated = SharedGgufDownloader(temporary.root, freeBytes = { spec.sizeBytes * 2 })
        assertNull(gated.freeSpaceBlockMessage(spec, spec.sizeBytes * 2))
        gated.checkFreeSpace(spec) // must not throw
    }

    @Test fun oneByteBelowTwiceTheModelSizeBlocks() {
        val spec = ModelCatalog.QWEN_3_5_0_8B
        val message = SharedGgufDownloader(temporary.root)
            .freeSpaceBlockMessage(spec, 1_000_000_000L)
        assertNotNull(message)
        // Needed is 2× the model (1.16 GB); available is 1.00 GB.
        assertTrue(message!!.contains("1.16 GB"))
        assertTrue(message.contains("1.00 GB"))
        // The boundary itself is exact: one byte below 2× blocks.
        assertNotNull(
            SharedGgufDownloader(temporary.root)
                .freeSpaceBlockMessage(spec, spec.sizeBytes * 2 - 1)
        )
    }

    @Test fun blockMessageNamesNeededAndAvailableSpace() {
        val spec = ModelCatalog.QWEN_3_5_0_8B
        val message = SharedGgufDownloader(temporary.root)
            .freeSpaceBlockMessage(spec, 500_000_000L)
        assertNotNull(message)
        assertTrue(message!!.contains("1.16 GB")) // needed: 2× the model
        assertTrue(message.contains("500 MB")) // available
        assertTrue(message.contains("2×"))
    }

    @Test fun zeroFreeSpaceBlocks() {
        val spec = ModelCatalog.QWEN_3_5_0_8B
        assertNotNull(SharedGgufDownloader(temporary.root).freeSpaceBlockMessage(spec, 0L))
    }

    @Test fun checkFreeSpaceThrowsTheBlockMessage() {
        val spec = ModelCatalog.QWEN_3_5_0_8B
        val gated = SharedGgufDownloader(temporary.root, freeBytes = { 0L })
        val failure = runCatching { gated.checkFreeSpace(spec) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("1.16 GB"))
        // A blocked download leaves no temp file behind.
        assertTrue(temporary.root.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }
}
