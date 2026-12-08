// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import com.sovereign.memoirforge.TestVault
import com.sovereign.memoirforge.ai.DeterministicInterviewerEngine
import com.sovereign.memoirforge.core.MemoirStudio
import com.sovereign.memoirforge.data.MemoirExportRequest
import com.sovereign.memoirforge.editor.MemoirExporter
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * M-09: the export write path, driven through the injectable ExportWriter
 * with a fake OutputStream — no Robolectric, no ContentResolver. The studio
 * half (staging + verification + the "did not complete" rewording) is pinned
 * end-to-end here through the real writer, so the reporting the user sees is
 * the reporting tested.
 */
class ExportWriterTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var vault: TestVault
    private lateinit var studio: MemoirStudio

    @Before fun setUp() {
        vault = TestVault(temporary.root)
        studio = MemoirStudio(vault.memoir, vault.lexical, vault.persona,
            DeterministicInterviewerEngine(vault.memoir, vault.lexical))
    }

    @After fun tearDown() { vault.close() }

    @Test fun happyPathWritesExactBytes() {
        val staged = temporary.newFile("staged.md").apply { writeText("line one\nline two\n") }
        val sink = ByteArrayOutputStream()
        ExportWriter(openStream = { sink }).copy(staged, newlyCreated = true)
        assertEquals("line one\nline two\n", sink.toString(Charsets.UTF_8))
    }

    @Test fun nullStreamReportsCannotOpenTheSelectedExportFile() {
        val staged = temporary.newFile("staged.md").apply { writeText("x\n") }
        val failure = runCatching {
            ExportWriter(openStream = { null }).copy(staged, newlyCreated = true)
        }.exceptionOrNull()
        assertNotNull(failure)
        assertEquals("Cannot open the selected export file", failure!!.message)
    }

    @Test fun faultAfterNBytesPropagatesAndDeletesAFreshDestination() {
        val staged = temporary.newFile("staged.md").apply { writeText("0123456789abcdef\n") }
        var deleted = false
        val writer = ExportWriter(
            openStream = { FaultingOutputStream(afterBytes = 10) },
            deleteDestination = { deleted = true }
        )
        val failure = runCatching { writer.copy(staged, newlyCreated = true) }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertTrue("A fresh destination must be cleaned up after a mid-copy fault", deleted)
    }

    @Test fun faultAfterNBytesNeverDeletesAPreExistingDestination() {
        val staged = temporary.newFile("staged.md").apply { writeText("0123456789abcdef\n") }
        var deleted = false
        val writer = ExportWriter(
            openStream = { FaultingOutputStream(afterBytes = 10) },
            deleteDestination = { deleted = true }
        )
        runCatching { writer.copy(staged, newlyCreated = false) }
        assertFalse("A pre-existing file the user chose to replace is never deleted", deleted)
    }

    @Test fun midCopyFaultThroughTheRealWriterSurfacesIncompletenessAndNoSuccessReply() = runTest {
        studio.initialize()
        val chapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.",
            emptyList(), chapter, 1990, 1991)
        val cache = temporary.newFolder("cache")
        val request = MemoirExportRequest("Our Story", includeMetadata = false)
        val writer = ExportWriter(openStream = { FaultingOutputStream(afterBytes = 10) })
        studio.writeExportStreaming(request, cache) { staged -> writer.copy(staged, newlyCreated = true) }
        assertEquals(
            "Export did not complete — the file may be incomplete. Please export again.",
            studio.state.value.error
        )
        assertFalse(studio.state.value.reply.startsWith("Exported"))
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test fun nullStreamThroughTheRealWriterSurfacesCannotOpenAndNoSuccessReply() = runTest {
        studio.initialize()
        val chapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.",
            emptyList(), chapter, 1990, 1991)
        val cache = temporary.newFolder("cache")
        val request = MemoirExportRequest("Our Story", includeMetadata = false)
        val writer = ExportWriter(openStream = { null })
        studio.writeExportStreaming(request, cache) { staged -> writer.copy(staged, newlyCreated = true) }
        assertEquals("Cannot open the selected export file", studio.state.value.error)
        assertFalse(studio.state.value.reply.startsWith("Exported"))
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test fun happyPathThroughTheRealWriterWritesExactBytesAndSetsTheReply() = runTest {
        studio.initialize()
        val chapter = vault.memoir.createChapter("Early years", "1990s", "A beginning.")
        vault.memoir.createScene("Garage morning", "John Doe opened the garage.",
            emptyList(), chapter, 1990, 1991)
        val cache = temporary.newFolder("cache")
        val request = MemoirExportRequest("Our Story", includeMetadata = false)
        val sink = ByteArrayOutputStream()
        val writer = ExportWriter(openStream = { sink })
        studio.writeExportStreaming(request, cache) { staged -> writer.copy(staged, newlyCreated = true) }
        assertNull(studio.state.value.error)
        assertTrue(studio.state.value.reply.startsWith("Exported Our Story"))
        assertEquals(
            MemoirExporter.export(vault.memoir.snapshot(), request),
            sink.toString(Charsets.UTF_8)
        )
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    // A sink that accepts `afterBytes` bytes and then fails with an IOException,
    // simulating a SAF provider dying mid-copy (full disk, revoked permission).
    private class FaultingOutputStream(private val afterBytes: Int) : OutputStream() {
        private var written = 0

        override fun write(b: Int) {
            if (written >= afterBytes) throw IOException("Injected mid-copy fault")
            written++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (written >= afterBytes) throw IOException("Injected mid-copy fault")
            val allowed = minOf(len, afterBytes - written)
            written += allowed
            if (written >= afterBytes) throw IOException("Injected mid-copy fault")
        }
    }
}
