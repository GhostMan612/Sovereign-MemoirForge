// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MarkdownHighlighter tests. Pattern expectations are hand-computed from
 * the upstream regexes (Markor MarkdownSyntaxHighlighter.java); engine
 * expectations from the SyntaxHighlighterBase / HighlightingEditor
 * discipline the port mirrors.
 */
class MarkdownHighlighterTest {

    private val p = MarkdownHighlightPatterns

    private fun first(pattern: Regex, text: String) =
        pattern.find(text) ?: error("no match for $pattern in \"$text\"")

    // Patterns -----------------------------------------------------------------

    @Test fun boldMatchesDoubleStars() {
        val m = first(p.BOLD, "a **bold** word")
        assertEquals(2, m.range.first)
        assertEquals(10, m.range.last + 1)
    }

    @Test fun boldMatchesUnderscores() {
        assertTrue(p.BOLD.containsMatchIn("__bold__"))
    }

    @Test fun italicMatchesSingleStar() {
        val m = first(p.ITALICS, "a *italic* word")
        assertEquals(2, m.range.first)
        assertEquals(10, m.range.last + 1)
    }

    @Test fun italicDoesNotMatchInsideBold() {
        // `**b**` must not also produce an italic span.
        assertEquals(0, p.ITALICS.findAll("**b**").count())
    }

    @Test fun headingMatchesAtx() {
        val m = first(p.HEADING_SIMPLE, "# Title\nbody")
        assertEquals(0, m.range.first)
        assertEquals(7, m.range.last + 1)
    }

    @Test fun headingMatchesSetext() {
        assertTrue(p.HEADING.containsMatchIn("Title\n=====\n"))
        assertTrue(p.HEADING.containsMatchIn("Title\n-----\n"))
    }

    @Test fun linkCapturesTextAndPath() {
        val m = first(p.LINK, "see [text](https://example.com/a b) now")
        assertEquals("text", m.groupValues[2])
        assertEquals("https://example.com/a b", m.groupValues[3])
    }

    @Test fun linkMarksImages() {
        val m = first(p.LINK, "![alt](img.png)")
        assertEquals("!", m.groupValues[1])
    }

    @Test fun unorderedListMatchesDashAndCheckbox() {
        assertTrue(p.LIST_UNORDERED.containsMatchIn("- item"))
        assertTrue(p.LIST_UNORDERED.containsMatchIn("\n- [x] done"))
        assertTrue(p.LIST_UNORDERED.containsMatchIn("* item"))
    }

    @Test fun orderedListMatchesDotAndParen() {
        assertTrue(p.LIST_ORDERED.containsMatchIn("1. item"))
        assertTrue(p.LIST_ORDERED.containsMatchIn("12) item"))
    }

    @Test fun quoteMatchesLineStart() {
        assertTrue(p.QUOTATION.containsMatchIn("> quote"))
    }

    @Test fun strikethroughMatches() {
        val m = first(p.STRIKETHROUGH, "a ~~strike~~ word")
        assertEquals(2, m.range.first)
        assertEquals(12, m.range.last + 1)
    }

    @Test fun codeMatchesInlineAndIndented() {
        assertTrue(p.CODE.containsMatchIn("a `code` word"))
        assertTrue(p.CODE.containsMatchIn("    indented code"))
    }

    @Test fun doubleSpaceLineEndingMatches() {
        assertTrue(p.DOUBLESPACE_LINE_ENDING.containsMatchIn("word  \nnext"))
        assertFalse(p.DOUBLESPACE_LINE_ENDING.containsMatchIn("word \nnext"))
    }

    @Test fun urlMatchesBareLink() {
        assertTrue(p.URL.containsMatchIn("visit https://example.com/path?q=1 now"))
    }

    @Test fun hexCodeCapturesGroupOne() {
        val m = first(p.HEX_CODE, "color #ff0000 here")
        assertEquals("#ff0000", m.groupValues[1])
        assertTrue(p.HEX_CODE.containsMatchIn("color #80FF0000 here"))
    }

    // Engine -------------------------------------------------------------------

    @Test fun computeSortsSpansByStart() {
        val spans = MarkdownHighlighter().recompute("**b** *i*")
            .applyDynamic(0..9)
        assertEquals(listOf(HighlightKind.BOLD, HighlightKind.ITALIC), spans.map { it.kind })
        assertEquals(0, spans[0].start)
        assertEquals(5, spans[0].end)
        assertEquals(6, spans[1].start)
        assertEquals(9, spans[1].end)
    }

    @Test fun emptyTextHasNoSpans() {
        val engine = MarkdownHighlighter().recompute("")
        assertFalse(engine.hasSpans())
        assertTrue(engine.applyDynamic(0..0).isEmpty())
    }

    @Test fun fixupShiftsLaterSpansAndTextLength() {
        val engine = MarkdownHighlighter().recompute("xx **b**")
        // Insert 2 chars at position 0: the bold span moves 3..8 -> 5..10.
        engine.fixup(0, 0, 2)
        val spans = engine.applyDynamic(0..10)
        assertEquals(1, spans.size)
        assertEquals(5, spans[0].start)
        assertEquals(10, spans[0].end)
    }

    @Test fun fixupDoesNotShiftSpanAtInsertionPoint() {
        // Upstream rule: a span starting exactly at the fixup point does not move.
        val engine = MarkdownHighlighter().recompute("**b** tail")
        engine.fixup(0, 0, 3)
        val spans = engine.applyDynamic(0..11)
        assertEquals(0, spans[0].start)
        assertEquals(5, spans[0].end)
    }

    @Test fun overlappingFixupsBatchIntoOneShift() {
        val engine = MarkdownHighlighter().recompute("xx **b**")
        engine.fixup(0, 0, 1) // insert 1 at 0
        engine.fixup(1, 0, 1) // insert 1 at 1: overlaps the pending shift, merges
        val spans = engine.applyDynamic(0..10)
        assertEquals(5, spans[0].start)
        assertEquals(10, spans[0].end)
    }

    @Test fun applyDynamicReturnsOnlyIntersectingSpansOnce() {
        val engine = MarkdownHighlighter().recompute("**b** *i*")
        val first = engine.applyDynamic(0..5)
        assertEquals(listOf(HighlightKind.BOLD), first.map { it.kind })
        // Second call over the same range: already applied, nothing new.
        assertTrue(engine.applyDynamic(0..5).isEmpty())
        // A fresh range still yields the italic span.
        assertEquals(listOf(HighlightKind.ITALIC), engine.applyDynamic(6..9).map { it.kind })
    }

    @Test fun staticSpansApplyOnceAndOnlyWhenBiggerHeadings() {
        val plain = MarkdownHighlighter().recompute("# Title")
        assertTrue(plain.applyStatic().isEmpty())
        val bigger = MarkdownHighlighter(MarkdownHighlightOptions(biggerHeadings = true))
            .recompute("# Title")
        val statics = bigger.applyStatic()
        assertEquals(1, statics.size)
        assertEquals(HighlightKind.HEADING, statics[0].kind)
        assertTrue(statics[0].isStatic)
        assertEquals(1, statics[0].headingLevel)
        assertTrue(bigger.applyStatic().isEmpty())
    }

    @Test fun headingLevelCountsHashes() {
        val engine = MarkdownHighlighter(MarkdownHighlightOptions(biggerHeadings = true))
            .recompute("### Deep")
        val statics = engine.applyStatic()
        assertEquals(3, statics[0].headingLevel)
    }

    @Test fun searchMatchesInjectAndClear() {
        val engine = MarkdownHighlighter().recompute("hello world hello")
        val match = SpanGroup(0, 5, HighlightKind.SEARCH_MATCH)
        engine.setSearchMatches(listOf(match))
        assertTrue(engine.applyDynamic(0..17).contains(match))
        engine.clearSearchMatches()
        engine.clearDynamic()
        assertFalse(engine.applyDynamic(0..17).contains(match))
    }

    // Viewport -----------------------------------------------------------------

    @Test fun viewportRegionExtendsByScreensPlusShift() {
        // Visible lines 10..19 of 100: extra = 0.75*10 + 8 = 15 lines each side.
        assertEquals(0..34, MarkdownHighlightViewport.regionFor(10, 19, 100))
        // Visible lines 0..19: 20 visible lines, extra = 0.75*20 + 8 = 23.
        assertEquals(0..42, MarkdownHighlightViewport.regionFor(0, 19, 100))
        assertEquals(75..99, MarkdownHighlightViewport.regionFor(90, 99, 100))
    }

    @Test fun scrollSignificanceNeedsMoreThanShiftLines() {
        assertFalse(MarkdownHighlightViewport.isScrollSignificant(0, 19, 8, 27))
        assertTrue(MarkdownHighlightViewport.isScrollSignificant(0, 19, 9, 28))
    }

    // Debouncer ----------------------------------------------------------------

    @Test fun debouncerFiresOnlyAfterDelay() {
        val debouncer = HighlightDebouncer(delayMs = 300L)
        debouncer.onEdit(nowMs = 1000L)
        assertFalse(debouncer.isDue(1299L))
        assertTrue(debouncer.isDue(1300L))
        debouncer.markRecomputed()
        assertFalse(debouncer.isDue(2000L))
        assertFalse(debouncer.hasPending)
    }

    @Test fun debouncerRearmsOnNewEdit() {
        val debouncer = HighlightDebouncer(delayMs = 300L)
        debouncer.onEdit(nowMs = 1000L)
        debouncer.onEdit(nowMs = 1200L)
        assertFalse(debouncer.isDue(1300L))
        assertTrue(debouncer.isDue(1500L))
    }

    // Compose mapping ----------------------------------------------------------

    @Test fun annotatedStringCarriesBoldAndHeadingStyles() {
        val engine = MarkdownHighlighter().recompute("# Hi\n**bold**")
        val spans = engine.applyDynamic(0..12)
        val annotated = MarkdownHighlightCompose.toAnnotatedString("# Hi\n**bold**", spans)
        assertEquals("# Hi\n**bold**", annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())
        // The heading span (0..4) is bold too; the bold-run span is 5..13.
        val bold = annotated.spanStyles.first { it.start == 5 }
        assertEquals(5, bold.start)
        assertEquals(13, bold.end)
    }

    @Test fun parseHexColorHandlesSixAndEightDigits() {
        assertEquals(0xFFFF0000.toInt(), MarkdownHighlightCompose.parseHexColor("#ff0000"))
        assertEquals(0x80FF0000.toInt(), MarkdownHighlightCompose.parseHexColor("#80ff0000"))
        assertEquals(null, MarkdownHighlightCompose.parseHexColor("#xyz"))
        assertEquals(null, MarkdownHighlightCompose.parseHexColor("#12345"))
    }
}
