// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.sovereign.memoirforge.data.*
import java.io.IOException
import java.io.StringWriter
import kotlin.system.measureTimeMillis
import org.junit.Assert.*
import org.junit.Test

/**
 * P12 (R-20): streaming export — MemoirExporter.exportTo(Appendable) renders
 * chapter-by-chapter without holding the whole document in RAM, and the
 * TrailingNewlineTrimmingAppendable restores export()'s exact bytes over a stream.
 */
class MemoirExporterStreamingTest {

    @Test fun exportToWritesTheSameDocumentAsExport() {
        val snapshot = smallSnapshot()
        val request = MemoirExportRequest("Our Story", includeAppendix = true)
        val streamed = StringBuilder()
        MemoirExporter.exportTo(streamed, snapshot, request, exportedAt = 0L)
        val rendered = MemoirExporter.export(snapshot, request, exportedAt = 0L)
        assertEquals(rendered, streamed.toString().trimEnd() + "\n")
    }

    @Test fun trimmingAppendableRestoresExportBytesExactly() {
        val snapshot = smallSnapshot()
        val withFooter = MemoirExportRequest("Our Story", includeAppendix = true)
        val out = StringBuilder()
        val trimming = TrailingNewlineTrimmingAppendable(out)
        MemoirExporter.exportTo(trimming, snapshot, withFooter, exportedAt = 0L)
        trimming.finish()
        assertEquals(MemoirExporter.export(snapshot, withFooter, exportedAt = 0L), out.toString())

        // The no-footer shape ends with a blank line in the raw stream; the trimmer
        // still collapses it to exactly one trailing newline.
        val noFooter = MemoirExportRequest("Our Story", includeMetadata = false)
        val plain = StringBuilder()
        val plainTrimming = TrailingNewlineTrimmingAppendable(plain)
        MemoirExporter.exportTo(plainTrimming, snapshot, noFooter, exportedAt = 0L)
        plainTrimming.finish()
        assertEquals(MemoirExporter.export(snapshot, noFooter, exportedAt = 0L), plain.toString())
        assertEquals("# Our Story\n\n## Only\n", MemoirExporter.export(
            VaultSnapshot(chapters = listOf(Chapter(1, 0, "Only", "", ""))),
            MemoirExportRequest("Our Story", includeMetadata = false), exportedAt = 0L))
    }

    @Test fun exportToEmitsIncrementallyAndFailsMidStreamWhenTheSinkFails() {
        val failing = object : Appendable {
            var headings = 0
            override fun append(csq: CharSequence?): Appendable {
                val text = csq?.toString().orEmpty()
                if (text.startsWith("## ")) {
                    headings++
                    if (headings == 2) throw IOException("Injected sink fault")
                }
                return this
            }

            override fun append(csq: CharSequence?, start: Int, end: Int): Appendable =
                append(csq?.subSequence(start, end))

            override fun append(c: Char): Appendable = this
        }
        assertThrows(IOException::class.java) {
            MemoirExporter.exportTo(
                failing, smallSnapshot(), MemoirExportRequest("Our Story"), exportedAt = 0L)
        }
    }

    // P12 stress test: 200 chapters x 5 scenes, ~1 KB per scene (~1.1 MB document).
    // Asserts completion within a generous bound (not a hard perf gate) and that the
    // streamed bytes are identical to the String export, first/last headings included.
    @Test fun largeVaultStressTestCompletesWithinAGenerousBound() {
        val snapshot = largeSnapshot()
        val request = MemoirExportRequest("A Lifetime", includeMetadata = true)
        var streamed = ""
        val elapsed = measureTimeMillis {
            val writer = StringWriter()
            val trimming = TrailingNewlineTrimmingAppendable(writer)
            MemoirExporter.exportTo(trimming, snapshot, request, exportedAt = 0L)
            trimming.finish()
            streamed = writer.toString()
        }
        assertTrue("Streaming a 200-chapter vault took ${elapsed}ms", elapsed < 60_000)
        assertEquals(MemoirExporter.export(snapshot, request, exportedAt = 0L), streamed)
        assertTrue(streamed.contains("## Chapter 1\n"))
        assertTrue(streamed.contains("## Chapter 200\n"))
        assertTrue(streamed.contains("### Scene 200-5\n"))
        assertTrue(streamed.endsWith("\n"))
    }

    private fun smallSnapshot() = VaultSnapshot(
        utterances = listOf(
            Utterance(1, 1, Speaker.USER, "John Doe met Mary in the garage.",
                null, 0, 0, Confidence.VERIFIED, 0)
        ),
        chapters = listOf(
            Chapter(1, 0, "Early years", "1990s", "A beginning."),
            Chapter(2, 1, "Later years", "2000s", "A departure.")
        ),
        scenes = listOf(
            Scene(1, 1, "Garage morning", 1990, 1991,
                "John Doe opened the garage.", listOf(1), 0),
            Scene(2, 2, "Leaving town", 2003, 2003,
                "Mary watched John Doe leave.", emptyList(), 0)
        )
    )

    private fun largeSnapshot(): VaultSnapshot {
        val chapters = (1..200).map { Chapter(it.toLong(), it - 1, "Chapter $it", "Era $it", "") }
        val scenes = chapters.flatMap { chapter ->
            (1..5).map { n ->
                Scene(chapter.id * 10 + n, chapter.id, "Scene ${chapter.id}-$n", 1990, 1990,
                    "The garage smelled of acrid oil. ".repeat(32), emptyList(), 0)
            }
        }
        return VaultSnapshot(chapters = chapters, scenes = scenes)
    }
}
