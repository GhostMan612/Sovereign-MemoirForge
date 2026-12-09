// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import com.vladsch.flexmark.ext.autolink.AutolinkExtension
import com.vladsch.flexmark.ext.footnotes.FootnoteExtension
import com.vladsch.flexmark.ext.gfm.strikethrough.StrikethroughSubscriptExtension
import com.vladsch.flexmark.ext.gfm.tasklist.TaskListExtension
import com.vladsch.flexmark.ext.gfm.tasklist.TaskListItem
import com.vladsch.flexmark.ext.tables.TablesExtension
import com.vladsch.flexmark.ext.yaml.front.matter.AbstractYamlFrontMatterVisitor
import com.vladsch.flexmark.ext.yaml.front.matter.YamlFrontMatterExtension
import com.vladsch.flexmark.html.HtmlRenderer
import com.vladsch.flexmark.parser.Parser
import com.vladsch.flexmark.util.ast.Node
import com.vladsch.flexmark.util.data.MutableDataSet
import com.vladsch.flexmark.util.misc.Extension

/**
 * Markdown → HTML preview pipeline, ported from Markor's
 * `MarkdownTextConverter.java` (blob 8743d31c) + flexmark-java 0.64.8.
 *
 * Sources (both verified live 9 Dec 2026):
 * - Markor: gsantner/markor, master ff754e4a64ebed59b1412dac0c6d02e6ee04f70a,
 *   Apache-2.0 (LICENSE.txt blob c0e1d9f). The converter shape — extension
 *   list, checkbox source-index ↔ JS bridge, front-matter extraction +
 *   `{{scope.key}}` token substitution — is Markor's, adapted below.
 * - flexmark-java: vsch/flexmark-java, BSD-2-Clause (LICENSE.txt blob
 *   8b1cbd6, API `license: BSD-2-Clause`); version 0.64.8 verified on
 *   Maven Central (latest/release = 0.64.8; all artifacts below return
 *   HTTP 200). GitHub carries no 0.64.8 tag/release (latest tag 0.64.6)
 *   — the Maven Central artifact is the version evidence.
 *
 * What was taken, and what was deliberately reduced:
 * - Extension subset: tables, tasklist, strikethrough, autolink,
 *   footnotes, YAML front matter. Markor wires 20 extensions; the rest
 *   (KaTeX, emoji, GitLab, admonition, wikilink, typographic,
 *   superscript, anchorlink, ins, Jekyll tag/front-matter, TOC/SimToc,
 *   LineNumberId) serve blog/markdown dialects MemoirForge's export
 *   Markdown (`MemoirExporter`: headings, bold/italic, lists, quotes,
 *   code, `---` rules, links) never emits. TOC is the one plausible
 *   follow-up for long manuscripts — not wired here.
 * - The checkbox JS bridge keeps Markor's wire shape (source indices
 *   collected from the AST, JS attaches `markorSourceIndex` to each box
 *   and calls back on change) but the payload is a single
 *   `markdown-checkbox|<index>|<true|false>` string instead of Markor's
 *   JS array — simpler to parse on the Kotlin side, see
 *   [parseCheckboxToggle]. The `Android` interface name is kept so the
 *   generated JS reads like upstream.
 * - The CSS bundles are MemoirForge's own minimal light/dark sheet, not
 *   Markor's (which bundles KaTeX/Prism/admonition assets). No remote
 *   assets, no KaTeX, no Prism: preview is local HTML only.
 * - Jekyll bits are dropped (`{{ site.baseurl }}`, `@attachment/`,
 *   beamer presentations, TOC auto-injection): MemoirForge exports are
 *   not Jekyll posts.
 *
 * P6 / R-12 boundary (read this before touching export code): this
 * converter consumes the *already-rendered export Markdown string* for
 * display only. It is NOT an export-path parser — exporters consume the
 * `Manuscript` AST, never a Markdown string, and flexmark must never be
 * wired into `MemoirExporter` or P7/P8/P9. P6's dependency-free decision
 * stands; flexmark lives only behind this preview.
 *
 * Pure Kotlin + flexmark (no Android framework): the converter and its
 * tests run on the JVM. The WebView host is [com.sovereign.memoirforge.ui.MarkdownPreview].
 */
data class MarkdownPreviewConfig(
    /** Light CSS when true, dark CSS when false. */
    val lightMode: Boolean = true,
    /** Front-matter keys shown in the preview header; empty shows none. Use `"*"` for all. */
    val shownFrontMatterKeys: Set<String> = emptySet(),
)

/** The rendered preview: body HTML, full page, front matter, checkbox indices. */
data class MarkdownPreview(
    val bodyHtml: String,
    val fullHtml: String,
    val frontMatter: Map<String, List<String>>,
    val checkboxSourceIndices: List<Int>,
)

/** One checkbox toggle reported by the preview's JS bridge. */
data class CheckboxToggle(val sourceIndex: Int, val checked: Boolean)

object MarkdownPreviewConverter {

    /** flexmark-java version pinned (see build.gradle.kts). */
    const val FLEXMARK_VERSION = "0.64.8"

    /** Front-matter token scope, as upstream (`YAML_FRONTMATTER_SCOPES = "post"`). */
    const val FRONT_MATTER_SCOPE = "post"

    private val extensions: List<Extension> = listOf(
        StrikethroughSubscriptExtension.create(),
        AutolinkExtension.create(),
        TablesExtension.create(),
        TaskListExtension.create(),
        FootnoteExtension.create(),
        YamlFrontMatterExtension.create(),
    )

    private val parser: Parser = Parser.builder().extensions(extensions).build()

    /** Render [markdown] to a preview page. Pure; safe to call from tests. */
    fun convert(markdown: String, config: MarkdownPreviewConfig = MarkdownPreviewConfig()): MarkdownPreview {
        var markup = markdown
        val options = MutableDataSet()
        options.set(Parser.EXTENSIONS, extensions)
        options.set(Parser.SPACE_IN_LINK_URLS, true)
        // GENERATE alone only computes ids internally (its default is
        // already true); RENDER is what emits them as id="…" attributes
        // (default false — without it, headings render with no id).
        options.set(HtmlRenderer.GENERATE_HEADER_ID, true)
        options.set(HtmlRenderer.RENDER_HEADER_ID, true)
        options.set(HtmlRenderer.HEADER_ID_GENERATOR_RESOLVE_DUPES, true)
        options.set(
            TaskListExtension.ITEM_NOT_DONE_MARKER,
            "<input type=checkbox class=task-list-item-checkbox style='accent-color: #6750A4;' />",
        )
        options.set(
            TaskListExtension.ITEM_DONE_MARKER,
            "<input type=checkbox class=task-list-item-checkbox checked=checked style='accent-color: #6750A4;' />",
        )
        options.set(TablesExtension.WITH_CAPTION, false)
        options.set(TablesExtension.COLUMN_SPANS, true)
        options.set(TablesExtension.MIN_HEADER_ROWS, 0)
        options.set(TablesExtension.MAX_HEADER_ROWS, 1)
        options.set(TablesExtension.APPEND_MISSING_COLUMNS, false)
        options.set(TablesExtension.DISCARD_EXTRA_COLUMNS, true)
        options.set(TablesExtension.HEADER_SEPARATOR_COLUMN_MATCH, true)

        val sourceDocument = parser.parse(markup)
        val checkboxSourceIndices = checkboxSourceIndices(sourceDocument)

        // Front matter: extract + substitute `{{ post.key }}` tokens (upstream
        // extractYamlAttributes / replaceTokens), and build the display block.
        var frontMatter: Map<String, List<String>> = emptyMap()
        var frontMatterHtml = ""
        if (markup.startsWith("---")) {
            frontMatter = extractYamlAttributes(markup)
            if (config.shownFrontMatterKeys.isNotEmpty() && frontMatter.isNotEmpty()) {
                val shown = frontMatter.filterKeys { key ->
                    config.shownFrontMatterKeys.contains(key) || config.shownFrontMatterKeys.contains("*")
                }
                if (shown.isNotEmpty()) {
                    val items = shown.entries.joinToString("\n") { (key, _) ->
                        "<div class='front-matter-item front-matter-container-$key'>{{ $FRONT_MATTER_SCOPE.$key }}</div>"
                    }
                    frontMatterHtml = "<div class='front-matter-container'>\n$items\n</div>\n"
                }
            }
        }
        markup = escapeSpacesInLink(markup)
        markup = replaceTokens(markup, frontMatter)
        if (frontMatterHtml.isNotEmpty()) {
            frontMatterHtml = replaceTokens(frontMatterHtml, frontMatter)
        }

        val document = if (markup == markdown) sourceDocument else parser.parse(markup)
        var bodyHtml = frontMatterHtml + HtmlRenderer.builder(options).build().render(document)
        if (bodyHtml.contains("footnote-")) {
            // Upstream footnote fix: drop the line break between footnote text and backref.
            bodyHtml = bodyHtml
                .replace("</p>\n<a href=\"#fnref-", "<a href=\"#fnref-")
                .replace("class=\"footnote-backref\">&#8617;</a>", "class=\"footnote-backref\"> &#8617;</a></p>")
        }

        val onLoadJs = checkboxBridgeJs(checkboxSourceIndices)
        val fullHtml = wrapInPage(bodyHtml, onLoadJs, config.lightMode)
        return MarkdownPreview(bodyHtml, fullHtml, frontMatter, checkboxSourceIndices)
    }

    /** JS that wires each preview checkbox back to its source offset (upstream shape). */
    fun checkboxBridgeJs(checkboxSourceIndices: List<Int>): String {
        if (checkboxSourceIndices.isEmpty()) return ""
        return "var checkboxSourceIndices=$checkboxSourceIndices;" +
            "var boxes=document.querySelectorAll('input.task-list-item-checkbox');" +
            "for(var i=0;i<boxes.length&&i<checkboxSourceIndices.length;i++){" +
            "boxes[i].markorSourceIndex=checkboxSourceIndices[i];" +
            "boxes[i].addEventListener('change',function(){" +
            "Android.webViewJavascriptCallback('markdown-checkbox|'+this.markorSourceIndex+'|'+(this.checked?'true':'false'));" +
            "});}"
    }

    /** Parse a `markdown-checkbox|<index>|<true|false>` bridge payload. Null when malformed. */
    fun parseCheckboxToggle(payload: String): CheckboxToggle? {
        val parts = payload.split("|")
        if (parts.size != 3 || parts[0] != "markdown-checkbox") return null
        val index = parts[1].toIntOrNull() ?: return null
        val checked = when (parts[2]) {
            "true" -> true
            "false" -> false
            else -> return null
        }
        return CheckboxToggle(index, checked)
    }

    /** Collect checkbox source indices by walking the AST (upstream getCheckboxSourceIndices). */
    fun checkboxSourceIndices(document: Node): List<Int> {
        val indices = mutableListOf<Int>()
        collectCheckboxSourceIndices(document, indices)
        return indices
    }

    private fun collectCheckboxSourceIndices(parent: Node, indices: MutableList<Int>) {
        var node = parent.firstChild
        while (node != null) {
            if (node is TaskListItem) {
                indices.add(node.markerSuffix.startOffset + 1)
            }
            collectCheckboxSourceIndices(node, indices)
            node = node.next
        }
    }

    /** Read YAML front matter via flexmark's visitor (upstream extractYamlAttributes). */
    fun extractYamlAttributes(markup: String): Map<String, List<String>> {
        val fmParser = Parser.builder()
            .extensions(listOf(YamlFrontMatterExtension.create()))
            .build()
        val visitor = object : AbstractYamlFrontMatterVisitor() {}
        visitor.visit(fmParser.parse(markup))
        return visitor.data
    }

    /**
     * Substitute `{{ post.key }}` tokens with the front-matter values
     * (upstream replaceTokens). Values are HTML-encoded; `---`/`--`
     * become em/en dashes; `tags` splits a comma-separated bracketed
     * string into a list. Multi-valued keys are joined with a delimiter span.
     */
    fun replaceTokens(markup: String, frontMatter: Map<String, List<String>>): String {
        var out = markup
        for ((attrName, attrValueRaw) in frontMatter) {
            var attrValue = attrValueRaw
            if (attrName == "tags" && attrValue.size == 1) {
                attrValue = attrValue[0]
                    .replaceFirst("^\\[".toRegex(), "")
                    .replaceFirst("]$".toRegex(), "")
                    .split(",\\s*".toRegex())
                    .distinct()
            }
            val items = attrValue.map { v ->
                val clean = v.replaceFirst("^(['\"])(.*)\\1".toRegex(), "$2")
                val encoded = htmlEncode(clean)
                    .replace("(?<!-)---(?!-)".toRegex(), "&mdash;")
                    .replace("(?<!-)--(?!-)".toRegex(), "&ndash;")
                    .trim()
                "<span class='$FRONT_MATTER_SCOPE-item-$attrName'>$encoded</span>"
            }
            val tokenValue = items.joinToString(
                "<span class='$FRONT_MATTER_SCOPE-delimiter-$attrName delimiter'></span>",
            )
            val token = "{{ $FRONT_MATTER_SCOPE.$attrName }}"
            out = out.replace(token, tokenValue)
        }
        return out
    }

    /** `%20`-escape spaces inside `[text](url)` links (upstream escapeSpacesInLink). */
    fun escapeSpacesInLink(markup: String): String {
        val linkPattern = Regex("""\[(.*?)\]\((.*?)(\s+".*")?\)""")
        val matcher = linkPattern.find(markup) ?: return markup
        val sb = StringBuilder(markup.length + 64)
        var previousEnd = 0
        var current: MatchResult? = matcher
        while (current != null) {
            val url = current.groupValues[2]
            val title = current.groupValues[3]
            sb.append(markup.substring(previousEnd, current.range.first))
            sb.append("[${current.groupValues[1]}](${url.trim().replace(" ", "%20")}$title)")
            previousEnd = current.range.last + 1
            current = current.next()
        }
        sb.append(markup.substring(previousEnd))
        return sb.toString()
    }

    /** `TextUtils.htmlEncode` equivalent: `&` first, then `<`, `>`, `"`, `'`. */
    fun htmlEncode(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Minimal MemoirForge page shell (own CSS, not Markor's bundles). Local only. */
    fun wrapInPage(bodyHtml: String, onLoadJs: String, lightMode: Boolean): String {
        val css = if (lightMode) CSS_LIGHT else CSS_DARK
        val script = if (onLoadJs.isEmpty()) "" else "<script>$onLoadJs</script>"
        return "<!DOCTYPE html>\n<html><head><meta charset=\"utf-8\" />" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\" />" +
            "<style>$css</style></head><body>$bodyHtml$script</body></html>"
    }

    private const val CSS_SHARED = "body{font-family:sans-serif;line-height:1.6;margin:16px;}" +
        "h1,h2{border-bottom:1px solid #8883;padding-bottom:4px;}" +
        "code{font-family:monospace;padding:0 4px;border-radius:4px;}" +
        "pre{padding:12px;border-radius:6px;overflow-x:auto;}" +
        "pre code{padding:0;}" +
        "blockquote{border-left:3px solid #888;margin-left:0;padding-left:12px;}" +
        "table{border-collapse:collapse;margin:12px 0;}" +
        "th,td{border:1px solid #888;padding:6px 10px;text-align:left;}" +
        "ul.task-list{list-style:none;padding-left:0;}" +
        "li.task-list-item{list-style:none;}" +
        ".front-matter-container{margin-bottom:1.5em;border-bottom:2px solid;padding-bottom:4px;}" +
        ".front-matter-item{text-align:right;margin-bottom:0.25em;}" +
        "span.delimiter::before{content:', ';}" +
        ".footnotes{font-size:90%;}"

    private const val CSS_LIGHT = CSS_SHARED +
        "body{color:#1c1b1f;background:#ffffff;}" +
        "code,pre{background:#f2f0f4;}" +
        "blockquote{color:#49454f;}" +
        "a{color:#0b57d0;}"

    private const val CSS_DARK = CSS_SHARED +
        "body{color:#e6e1e5;background:#141218;}" +
        "code,pre{background:#2b2930;}" +
        "blockquote{color:#cac4d0;}" +
        "a{color:#a8c7fa;}"
}
