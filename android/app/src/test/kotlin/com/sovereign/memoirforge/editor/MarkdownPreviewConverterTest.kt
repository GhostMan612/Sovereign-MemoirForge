// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MarkdownPreviewConverter tests. Expectations are structural (flexmark
 * output shape) rather than golden HTML — the converter's contract is
 * "renders this Markdown construct", not byte-identical markup.
 */
class MarkdownPreviewConverterTest {

    private val converter = MarkdownPreviewConverter

    @Test fun headingsAndEmphasisRender() {
        val out = converter.convert("# Title\n\nSome **bold** and *italic* text.")
        assertTrue(out.bodyHtml.contains("<h1 id=\"title\">Title</h1>"))
        assertTrue(out.bodyHtml.contains("<strong>bold</strong>"))
        assertTrue(out.bodyHtml.contains("<em>italic</em>"))
    }

    @Test fun listsQuotesAndCodeRender() {
        val out = converter.convert("- one\n- two\n\n> quoted\n\n`code`")
        assertTrue(out.bodyHtml.contains("<ul>"))
        assertTrue(out.bodyHtml.contains("<li>one</li>"))
        assertTrue(out.bodyHtml.contains("<blockquote>"))
        assertTrue(out.bodyHtml.contains("<code>code</code>"))
    }

    @Test fun tablesRender() {
        val out = converter.convert("| A | B |\n|---|---|\n| 1 | 2 |")
        assertTrue(out.bodyHtml.contains("<table>"))
        assertTrue(out.bodyHtml.contains("<th>A</th>"))
        assertTrue(out.bodyHtml.contains("<td>2</td>"))
    }

    @Test fun strikethroughAndAutolinkRender() {
        val out = converter.convert("~~gone~~ and visit https://example.com now")
        assertTrue(out.bodyHtml.contains("<del>gone</del>"))
        assertTrue(out.bodyHtml.contains("<a href=\"https://example.com\">https://example.com</a>"))
    }

    @Test fun tasklistRendersCheckboxesWithSourceIndices() {
        val out = converter.convert("- [ ] todo\n- [x] done\n- plain")
        assertTrue(out.bodyHtml.contains("task-list-item-checkbox"))
        assertEquals(2, out.checkboxSourceIndices.size)
        assertTrue(out.checkboxSourceIndices[0] < out.checkboxSourceIndices[1])
        assertTrue(out.checkboxSourceIndices.all { it >= 0 })
        assertTrue(out.fullHtml.contains("checkboxSourceIndices=["))
        assertTrue(out.fullHtml.contains("webViewJavascriptCallback"))
    }

    @Test fun noTasklistMeansNoBridgeJs() {
        val out = converter.convert("plain text")
        assertTrue(out.checkboxSourceIndices.isEmpty())
        assertFalse(out.fullHtml.contains("webViewJavascriptCallback"))
    }

    @Test fun frontMatterExtractsAndSubstitutesTokens() {
        val markdown = "---\ntitle: My Memoir\nauthor: Glenn\n---\n\n{{ post.title }} by {{ post.author }}"
        val out = converter.convert(
            markdown,
            MarkdownPreviewConfig(shownFrontMatterKeys = setOf("title")),
        )
        assertEquals(listOf("My Memoir"), out.frontMatter["title"])
        assertEquals(listOf("Glenn"), out.frontMatter["author"])
        // The raw YAML block is consumed, not rendered; the tokens resolve.
        assertFalse(out.bodyHtml.contains("author: Glenn"))
        assertTrue(out.bodyHtml.contains("My Memoir"))
        assertTrue(out.bodyHtml.contains("Glenn"))
        // The shown key gets a front-matter display block.
        assertTrue(out.bodyHtml.contains("front-matter-container-title"))
    }

    @Test fun frontMatterHiddenByDefault() {
        val markdown = "---\ntitle: My Memoir\n---\n\nBody {{ post.title }}"
        val out = converter.convert(markdown)
        assertEquals(listOf("My Memoir"), out.frontMatter["title"])
        assertFalse(out.bodyHtml.contains("front-matter-container"))
        assertTrue(out.bodyHtml.contains("My Memoir"))
    }

    @Test fun tagsSplitCommaSeparatedList() {
        val markdown = "---\ntags: [a, b, a]\n---\n\n{{ post.tags }}"
        val out = converter.convert(markdown)
        // The visitor stores a one-line flow list as a single scalar value;
        // replaceTokens splits it (upstream's size == 1 branch).
        assertEquals(listOf("[a, b, a]"), out.frontMatter["tags"])
        // Rendered as two distinct items (deduped), joined by a delimiter span.
        assertTrue(out.bodyHtml.contains(">a</span>"))
        assertTrue(out.bodyHtml.contains(">b</span>"))
        assertTrue(out.bodyHtml.contains("post-delimiter-tags"))
    }

    @Test fun footnotesRender() {
        val out = converter.convert("Text[^1]\n\n[^1]: the note")
        assertTrue(out.bodyHtml.contains("footnote-"))
        assertTrue(out.bodyHtml.contains("the note"))
    }

    @Test fun linkSpacesArePercentEncoded() {
        val out = converter.convert("[a](my file.md)")
        assertTrue(out.bodyHtml.contains("my%20file.md"))
    }

    @Test fun lightAndDarkCssDiffer() {
        val light = converter.convert("hi", MarkdownPreviewConfig(lightMode = true))
        val dark = converter.convert("hi", MarkdownPreviewConfig(lightMode = false))
        assertTrue(light.fullHtml.contains("background:#ffffff"))
        assertTrue(dark.fullHtml.contains("background:#141218"))
        assertFalse(light.fullHtml == dark.fullHtml)
    }

    @Test fun fullHtmlIsACompletePage() {
        val out = converter.convert("# Hi")
        assertTrue(out.fullHtml.startsWith("<!DOCTYPE html>"))
        assertTrue(out.fullHtml.contains("<meta charset=\"utf-8\" />"))
        assertTrue(out.fullHtml.contains(out.bodyHtml))
    }

    @Test fun checkboxToggleParses() {
        assertEquals(CheckboxToggle(12, true), converter.parseCheckboxToggle("markdown-checkbox|12|true"))
        assertEquals(CheckboxToggle(0, false), converter.parseCheckboxToggle("markdown-checkbox|0|false"))
        assertNull(converter.parseCheckboxToggle("markdown-checkbox|12"))
        assertNull(converter.parseCheckboxToggle("markdown-checkbox|xx|true"))
        assertNull(converter.parseCheckboxToggle("markdown-checkbox|12|yes"))
        assertNull(converter.parseCheckboxToggle("other|12|true"))
        assertNull(converter.parseCheckboxToggle(""))
    }

    @Test fun htmlEncodeEscapesInOrder() {
        assertEquals("&amp;&lt;&gt;&quot;&#39;", converter.htmlEncode("&<>\"'"))
    }

    @Test fun replaceTokensLeavesUnknownTokensAlone() {
        val out = converter.replaceTokens(
            "Hello {{ post.missing }}",
            mapOf("title" to listOf("T")),
        )
        assertEquals("Hello {{ post.missing }}", out)
    }

    @Test fun memoirExporterShapeRenders() {
        // The constructs MemoirExporter actually emits (see its golden file).
        val markdown = "# Export Title\n\n## Chapter One\n\n*Era: 1980s*\n\n" +
            "### Scene One\n\n**Years:** 1980–1982\n\nSome prose.\n\n" +
            "> Verbatim source · HIGH · utterance #1\n\n---\n\n" +
            "## Appendix · Open Questions\n\n- Why? (Priority 1 · topic)\n"
        val out = converter.convert(markdown)
        assertTrue(out.bodyHtml.contains("<h1"))
        assertTrue(out.bodyHtml.contains("<h2"))
        assertTrue(out.bodyHtml.contains("<h3"))
        assertTrue(out.bodyHtml.contains("<em>Era: 1980s</em>"))
        assertTrue(out.bodyHtml.contains("<strong>Years:</strong>"))
        assertTrue(out.bodyHtml.contains("<blockquote>"))
        assertTrue(out.bodyHtml.contains("<hr />"))
        assertTrue(out.bodyHtml.contains("<li>Why?"))
    }
}
