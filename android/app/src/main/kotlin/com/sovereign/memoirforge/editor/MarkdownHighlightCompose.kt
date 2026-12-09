// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Compose rendering half of the Markor highlighting port (P3-4).
 *
 * Turns the pure-Kotlin [SpanGroup]s from [MarkdownHighlighter] into an
 * [AnnotatedString] a Compose `TextField` / `Text` can display. The engine
 * stays framework-free; only this file knows about Compose.
 *
 * Style mapping (MemoirForge choices, not Markor's View spans):
 * - HEADING: bold + heading color; with `biggerHeadings` the level scales
 *   the font size (22/20/18/16/15/14 sp for levels 1–6 — placeholder
 *   scale, the host theme owns the real sizes).
 * - BOLD/ITALIC: weight/style. STRIKETHROUGH: line-through.
 * - CODE: monospace. CODE_BLOCK / LINE_ENDING: background.
 * - LINK / URL: link color + underline. LIST_*: list color.
 *   QUOTATION: quote color.
 * - HEX_COLOR: an underline in the literal color itself (Markor's
 *   `ColorUnderlineSpan` behaviour — the swatch IS the color).
 * - TAB: no visual style (the host handles tab width); SEARCH_MATCH:
 *   search-match background.
 *
 * Rendering fidelity (sizes, colors on device) is a device check, owed
 * on the Moto G with the future editor host. The mapping itself is
 * covered by `MarkdownHighlighterTest` (span ranges + styles on a built
 * string).
 */
object MarkdownHighlightCompose {

    /** Font-size scale for bigger headings, by level 1–6. Placeholder scale; theme it. */
    private val HEADING_SIZES_SP = listOf(22, 20, 18, 16, 15, 14)

    fun toAnnotatedString(
        text: String,
        spans: List<SpanGroup>,
        colors: MarkdownHighlightColors = MarkdownHighlightColors(),
        biggerHeadings: Boolean = false,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(text)
        for (span in spans) {
            val start = span.start.coerceIn(0, text.length)
            val end = span.end.coerceIn(0, text.length)
            if (end <= start) continue
            val style = styleFor(span, text.substring(start, end), colors, biggerHeadings)
                ?: continue
            builder.addStyle(style, start, end)
            if (span.kind == HighlightKind.LINK) {
                builder.addStringAnnotation("URL", text.substring(start, end), start, end)
            }
        }
        return builder.toAnnotatedString()
    }

    private fun styleFor(
        span: SpanGroup,
        spanText: String,
        colors: MarkdownHighlightColors,
        biggerHeadings: Boolean,
    ): SpanStyle? = when (span.kind) {
        HighlightKind.HEADING -> {
            val size = if (biggerHeadings) {
                HEADING_SIZES_SP.getOrElse((span.headingLevel - 1).coerceIn(0, 5)) { 16 }.sp
            } else {
                TextUnit.Unspecified
            }
            SpanStyle(
                color = Color(colors.heading),
                fontWeight = FontWeight.Bold,
                fontSize = size,
            )
        }
        HighlightKind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
        HighlightKind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
        HighlightKind.STRIKETHROUGH -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        HighlightKind.CODE -> SpanStyle(fontFamily = FontFamily.Monospace)
        HighlightKind.CODE_BLOCK -> SpanStyle(background = Color(colors.codeBlockBackground))
        HighlightKind.LINE_ENDING -> SpanStyle(background = Color(colors.lineEndingBackground))
        HighlightKind.LINK, HighlightKind.URL ->
            SpanStyle(color = Color(colors.link), textDecoration = TextDecoration.Underline)
        HighlightKind.LIST_UNORDERED, HighlightKind.LIST_ORDERED ->
            SpanStyle(color = Color(colors.list))
        HighlightKind.QUOTATION -> SpanStyle(color = Color(colors.quote))
        HighlightKind.HEX_COLOR -> {
            // The underline color is the literal hex code in the text (Markor behaviour).
            val hex = MarkdownHighlightPatterns.HEX_CODE.find(spanText)
                ?.groupValues?.getOrNull(1) ?: return null
            val argb = parseHexColor(hex) ?: return null
            SpanStyle(color = Color(argb), textDecoration = TextDecoration.Underline)
        }
        HighlightKind.SEARCH_MATCH -> SpanStyle(background = Color(colors.searchMatchBackground))
        HighlightKind.TAB -> null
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
