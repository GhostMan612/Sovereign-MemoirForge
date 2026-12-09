// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GsSimpleMarkdownParser port tests. Expected HTML strings are
 * hand-computed from the upstream filter chains (Markor
 * GsSimpleMarkdownParser.java) — the port must reproduce them exactly,
 * including ordering quirks (h3 before h2 before h1, image before link,
 * the `●` escaped-star sentinel).
 */
class SimpleMarkdownParserTest {

    private val parser = SimpleMarkdownParser

    @Test fun textviewRendersHeadingBoldItalic() {
        val out = parser.parse(
            "# Title\n\nSome **bold** and *italic* text.",
            SimpleMarkdownParser.FILTER_TEXTVIEW_HTML,
        )
        assertEquals(
            "<br/><big><big><big><b><font color='#000000'>Title</font></b></big></big></big>" +
                "<br/><br/>\n<br/>\nSome <b>bold</b> and <i>italic</i> text.",
            out,
        )
    }

    @Test fun webRendersHeadingListCodeLink() {
        val out = parser.parse(
            "# Title\n\n- one\n- two\n\n`code` and [link](https://example.com)",
            SimpleMarkdownParser.FILTER_WEB,
        )
        assertEquals(
            "<h1>Title</h1>\n<br/>\n" +
                "<font color='#000001'>&#8226;</font> one<br/>\n" +
                "<font color='#000001'>&#8226;</font> two<br/>\n" +
                "<br/>\n<code>code</code> and <a href='https://example.com'>link</a>",
            out,
        )
    }

    @Test fun escapedStarsSurviveBoldItalic() {
        // The `●` sentinel: `\*` is parked while `**…**` is replaced, then restored.
        val out = parser.parse(
            "a \\*literal\\* and **bold**",
            SimpleMarkdownParser.FILTER_TEXTVIEW_HTML,
        )
        assertEquals("a *literal* and <b>bold</b>", out)
    }

    @Test fun changelogTintAppliesAfterRendering() {
        val out = parser.parse(
            "Fixed: crash\nNew: feature",
            SimpleMarkdownParser.FILTER_TEXTVIEW_HTML,
            SimpleMarkdownParser.FILTER_CHANGELOG,
        )
        assertEquals(
            "<font color='#005688'>Fixed:</font> crash\n" +
                "<font color='#276230'>New:</font> feature",
            out,
        )
    }

    @Test fun htmlCommentsAreStripped() {
        assertEquals(
            "a  b",
            parser.parse("a <!-- secret --> b", SimpleMarkdownParser.FILTER_TEXTVIEW_HTML),
        )
    }

    @Test fun hToSupDemotesHeadings() {
        assertEquals(
            "<sup><sup><sup>T</sup></sup></sup>",
            parser.parse("<h1>T</h1>", SimpleMarkdownParser.FILTER_H_TO_SUP),
        )
    }

    @Test fun noneFilterIsIdentity() {
        assertEquals("a **b**", parser.parse("a **b**", SimpleMarkdownParser.FILTER_NONE))
    }

    @Test fun defaultFilterIsWeb() {
        assertEquals("<h1>T</h1>", parser.parse("# T"))
    }

    @Test fun inputStreamParsePrefixesLines() {
        val bytes = "a **b**".toByteArray(Charsets.UTF_8)
        val out = parser.parse(ByteArrayInputStream(bytes), "", SimpleMarkdownParser.FILTER_WEB)
        assertEquals("a <b>b</b>", out)
    }

    @Test fun removeMultiNewlinesCollapsesBreaks() {
        assertEquals(
            "a<br/><br/>b",
            parser.removeMultiNewlines("a<br/><br/><br/><br/>b"),
        )
    }

    @Test fun replaceBulletCharacterSwapsBullet() {
        assertEquals(
            "a - b",
            parser.replaceBulletCharacter("a &#8226; b", "-"),
        )
    }

    @Test fun replaceColorThemesPlaceholder() {
        assertEquals(
            "<font color='#FF0000'>x</font>",
            parser.replaceColor("<font color='#000001'>x</font>", "#000001", 0xFFFF0000.toInt()),
        )
    }

    // htmlToAnnotatedString ----------------------------------------------------

    @Test fun annotatedStringCarriesBoldAndItalic() {
        val annotated = SimpleMarkdownText.htmlToAnnotatedString("a <b>bold</b> and <i>it</i>")
        assertEquals("a bold and it", annotated.text)
        val bold = annotated.spanStyles.first { it.item.fontWeight == FontWeight.Bold }
        assertEquals(2, bold.start)
        assertEquals(6, bold.end)
        val italic = annotated.spanStyles.first { it.item.fontStyle != null }
        assertEquals(11, italic.start)
        assertEquals(13, italic.end)
    }

    @Test fun annotatedStringNestsBigAndInheritsPlaceholderColor() {
        val html = parser.parse("# Title", SimpleMarkdownParser.FILTER_TEXTVIEW_HTML)
        val annotated = SimpleMarkdownText.htmlToAnnotatedString(html)
        // Leading/trailing <br/> survive as newlines; "Title" sits at 1..6.
        assertEquals("\nTitle\n\n", annotated.text)
        // h1 = three nested <big>: three font-size spans, no black color span.
        assertEquals(
            3,
            annotated.spanStyles.count { it.item.fontSize != TextUnit.Unspecified },
        )
        assertTrue(annotated.spanStyles.none { it.item.color == Color(0xFF000000.toInt()) })
    }

    @Test fun annotatedStringHonorsRealFontColors() {
        val annotated = SimpleMarkdownText.htmlToAnnotatedString(
            "<font color='#276230'>New:</font> x",
        )
        assertEquals("New: x", annotated.text)
        assertEquals(
            Color(0xFF276230.toInt()),
            annotated.spanStyles.first().item.color,
        )
    }

    @Test fun annotatedStringKeepsLinkAnnotation() {
        val annotated = SimpleMarkdownText.htmlToAnnotatedString(
            "<a href='https://example.com'>link</a>",
        )
        assertEquals("link", annotated.text)
        val urls = annotated.getStringAnnotations("URL", 0, 4)
        assertEquals(1, urls.size)
        assertEquals("https://example.com", urls[0].item)
    }

    @Test fun annotatedStringStripsUnknownTagsAndDecodesEntities() {
        val annotated = SimpleMarkdownText.htmlToAnnotatedString("a <u>under</u> &#8226; b &amp; c")
        assertEquals("a under • b & c", annotated.text)
    }

    @Test fun annotatedStringFailsSoftOnMalformedHtml() {
        assertEquals(
            "a <b bold",
            SimpleMarkdownText.htmlToAnnotatedString("a <b bold").text,
        )
        // Unclosed <b> still styles to the end; the close is simply missing.
        val unclosed = SimpleMarkdownText.htmlToAnnotatedString("a <b>bold")
        assertEquals("a bold", unclosed.text)
        assertEquals(1, unclosed.spanStyles.size)
    }

    @Test fun parseHexColorHandlesSixAndEightDigits() {
        assertEquals(0xFFFF0000.toInt(), SimpleMarkdownText.parseHexColor("#ff0000"))
        assertEquals(0x80FF0000.toInt(), SimpleMarkdownText.parseHexColor("#80ff0000"))
        assertEquals(null, SimpleMarkdownText.parseHexColor("#xyz"))
    }
}
