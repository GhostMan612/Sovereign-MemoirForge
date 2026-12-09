// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.em

/**
 * Renders [SimpleMarkdownParser] HTML output into a Compose
 * [AnnotatedString] for plain `Text` — the last step of the P3-5
 * "short Markdown note / changelog in plain Text" use case, with no
 * WebView anywhere.
 *
 * This is a MemoirForge addition, not upstream code: Markor feeds this
 * HTML to a `TextView` (`Html.fromHtml`). The parser below understands
 * exactly the tag subset the filters emit — nothing more:
 * `<b>`, `<i>`, `<big>` (nested: 1.25× per level), `<font color='…'>`,
 * `<font face='monospace'>`, `<a href='…'>`, `<br/>`, `<sup>`, plus the
 * entities `&#8226;` (•), `&nbsp;`, `&amp;`, `&lt;`, `&gt;`, `&quot;`.
 * Unknown tags are stripped (their text is kept); malformed HTML fails
 * soft — the rest is treated as plain text.
 *
 * Placeholder colors: the filters hardcode `#000000` (headings, bullets)
 * and `#000001` (web bullets) as "the host's color". Here those two are
 * treated as *inherit* — no color span is emitted — so a dark theme
 * never gets black-on-black text. Any other `#rrggbb` is honored
 * (notably the changelog greens/blues/reds). The host can pre-theme the
 * placeholders instead via [SimpleMarkdownParser.replaceColor].
 *
 * Pure Kotlin + Compose text types; JVM-testable.
 */
object SimpleMarkdownText {

    /** Upstream placeholder colors, treated as "inherit" (no span). */
    private val PLACEHOLDER_COLORS = setOf("#000000", "#000001")

    /** One open tag's pushes onto the builder, so a close tag pops exactly those. */
    private data class OpenTag(
        val name: String,
        val pushedStyle: Boolean,
        val pushedAnnotation: Boolean,
    )

    fun htmlToAnnotatedString(html: String): AnnotatedString {
        val builder = AnnotatedString.Builder()
        val stack = ArrayDeque<OpenTag>()
        var i = 0
        while (i < html.length) {
            when {
                html.startsWith("<!--", i) -> {
                    // Skip HTML comments (the filters strip them, but be safe).
                    val end = html.indexOf("-->", i + 4).let { if (it < 0) html.length else it + 3 }
                    i = end
                }
                html[i] == '<' -> {
                    val close = html.indexOf('>', i)
                    if (close < 0) {
                        builder.append(html.substring(i))
                        break
                    }
                    val rawTag = html.substring(i + 1, close).trim()
                    i = close + 1
                    applyTag(rawTag, builder, stack)
                }
                html[i] == '&' -> {
                    val semi = html.indexOf(';', i)
                    val entity = if (semi in (i + 1)..(i + 7)) html.substring(i, semi + 1) else null
                    if (entity != null) {
                        builder.append(decodeEntity(entity))
                        i = semi + 1
                    } else {
                        builder.append('&')
                        i++
                    }
                }
                else -> {
                    builder.append(html[i])
                    i++
                }
            }
        }
        return builder.toAnnotatedString()
    }

    private fun applyTag(
        rawTag: String,
        builder: AnnotatedString.Builder,
        stack: ArrayDeque<OpenTag>,
    ) {
        val tag = rawTag.trimEnd('/')
        val isClose = tag.startsWith("/")
        val name = tag.removePrefix("/").substringBefore(' ').substringBefore('\t').lowercase()
        when {
            name == "br" && !isClose -> builder.append("\n")
            name == "a" -> {
                if (isClose) {
                    popTag("a", builder, stack)
                } else {
                    val href = attrValue(rawTag, "href")
                    if (href != null) builder.pushStringAnnotation("URL", href)
                    stack.addLast(OpenTag("a", pushedStyle = false, pushedAnnotation = href != null))
                }
            }
            name == "b" || name == "i" || name == "big" || name == "sup" || name == "font" -> {
                if (isClose) {
                    popTag(name, builder, stack)
                } else {
                    val style = openStyle(name, rawTag)
                    if (style != null) builder.pushStyle(style)
                    stack.addLast(OpenTag(name, pushedStyle = style != null, pushedAnnotation = false))
                }
            }
            // Unknown tag: stripped, text kept. No style pushed, nothing recorded.
        }
    }

    private fun openStyle(name: String, rawTag: String): SpanStyle? = when (name) {
        "b" -> SpanStyle(fontWeight = FontWeight.Bold)
        "i" -> SpanStyle(fontStyle = FontStyle.Italic)
        "big" -> SpanStyle(fontSize = 1.25.em)
        "sup" -> SpanStyle(baselineShift = BaselineShift.Superscript)
        "font" -> {
            val colorAttr = attrValue(rawTag, "color")
            val faceAttr = attrValue(rawTag, "face")
            val color = colorAttr?.takeIf { it !in PLACEHOLDER_COLORS }
                ?.let { parseHexColor(it) }?.let { Color(it) }
            val family = if (faceAttr.equals("monospace", ignoreCase = true)) {
                FontFamily.Monospace
            } else {
                null
            }
            if (color == null && family == null) {
                null
            } else {
                SpanStyle(color = color ?: Color.Unspecified, fontFamily = family)
            }
        }
        else -> null
    }

    /** Read a single- or double-quoted attribute value out of a raw tag. */
    private fun attrValue(rawTag: String, attr: String): String? {
        // NOTE: the double-quote is matched as ["] so the raw string never
        // ends with a `"` — `...*"…""""` would let Kotlin end the raw
        // string one quote early and swallow the rest of the file.
        val m = Regex("""$attr\s*=\s*'([^']*)'|$attr\s*=\s*["]([^"]*)["]""").find(rawTag)
            ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }
    }

    /**
     * Pop the most recent open tag named [name], plus anything opened
     * after it (unclosed inner tags fail soft). Each popped entry pops
     * exactly what it pushed — annotation first, then style, mirroring
     * the push order.
     * `big` nests (upstream emits `<big><big><big>` for h1): each open
     * pushes its own 1.25× style, each close pops one.
     */
    private fun popTag(
        name: String,
        builder: AnnotatedString.Builder,
        stack: ArrayDeque<OpenTag>,
    ) {
        val idx = stack.indexOfLast { it.name == name }
        if (idx < 0) return
        repeat(stack.size - idx) {
            val popped = stack.removeLast()
            if (popped.pushedAnnotation) builder.pop()
            if (popped.pushedStyle) builder.pop()
        }
    }

    private fun decodeEntity(entity: String): String = when (entity) {
        "&#8226;" -> "•"
        "&nbsp;" -> "\u00A0"
        "&amp;" -> "&"
        "&lt;" -> "<"
        "&gt;" -> ">"
        "&quot;" -> "\""
        "&#39;" -> "'"
        else -> entity
    }

    /** `#rrggbb` → opaque ARGB; `#aarrggbb` → ARGB as written. Null when malformed. */
    fun parseHexColor(hex: String): Int? {
        val digits = hex.removePrefix("#")
        return when (digits.length) {
            6 -> digits.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            8 -> digits.toLongOrNull(16)?.toInt()
            else -> null
        }
    }
}
