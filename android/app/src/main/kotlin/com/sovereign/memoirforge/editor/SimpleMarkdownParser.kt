// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Simple inline-only Markdown parser, ported from Markor's
 * `GsSimpleMarkdownParser.java` (248 lines, blob 032a5e78).
 *
 * Source: gsantner/markor, master ff754e4a64ebed59b1412dac0c6d02e6ee04f70a
 * (2026-12-06). License verified live 9 Dec 2026: the file header reads
 * `SPDX-License-Identifier: Unlicense OR CC0-1.0` — public domain, no
 * attribution required (the source is recorded here anyway).
 *
 * Faithful port, with two renames and one restructure:
 * - `FILTER_ANDROID_TEXTVIEW` → [FILTER_TEXTVIEW_HTML]: the output is
 *   TextView-compatible HTML; in MemoirForge it feeds
 *   [SimpleMarkdownText.htmlToAnnotatedString] for plain Compose `Text`,
 *   not a `TextView`. The transforms are unchanged.
 * - The Java singleton (`get()` + mutable `_html`) becomes a stateless
 *   [SimpleMarkdownParser] object with pure functions; `parse` returns
 *   the HTML string instead of storing it.
 * - Upstream's `parse(String, lineMdPrefix, …)` never uses `lineMdPrefix`
 *   (it is only used by the `InputStream` overload), so the string
 *   overload drops it.
 *
 * Inline-only by design (upstream doc): headings, bold/italic, links,
 * images, lists, code, HTML comments. No block syntax — no multiline
 * code, no tables, no blockquotes. Intended for short notes and
 * changelogs, without a WebView. For full Markdown → HTML rendering,
 * see [MarkdownPreviewConverter] (flexmark, P3-6).
 *
 * The `●` sentinel in the bold/italic steps is upstream's: escaped
 * `\*` is parked as `●` while `**…**` / `*…*` are replaced, then
 * restored. The `#000000` / `#000001` font colors in the filters are
 * upstream placeholders for the host's color — see
 * [SimpleMarkdownText.htmlToAnnotatedString], which treats them as
 * "inherit" instead of painting black text.
 */
fun interface SmpFilter {
    fun filter(text: String): String
}

object SimpleMarkdownParser {

    /**
     * TextView-compatible HTML (upstream FILTER_ANDROID_TEXTVIEW).
     * Headings become sized/bold `<font>` runs; lists become `&#8226;`
     * bullets; code becomes monospace `<font>`. Feed the output to
     * [SimpleMarkdownText.htmlToAnnotatedString] for plain Compose `Text`.
     */
    val FILTER_TEXTVIEW_HTML: SmpFilter = SmpFilter { text ->
        // Don't start a new line if 2 empty lines and a heading.
        var t = text
        while (t.contains("""

#""")) {
            t = t.replace("""

#""", """
#""")
        }
        t
            .replace(Regex("""(?s)<!--.*?-->"""), """""")
            .replace("""

""", """
<br/>
""")
            .replace("""~°""", """&nbsp;&nbsp;""")
            .replace(Regex("""(?m)^### (.*)$"""), """<br/><big><b><font color='#000000'>$1</font></b></big><br/>""")
            .replace(Regex("""(?m)^## (.*)$"""), """<br/><big><big><b><font color='#000000'>$1</font></b></big></big><br/><br/>""")
            .replace(Regex("""(?m)^# (.*)$"""), """<br/><big><big><big><b><font color='#000000'>$1</font></b></big></big></big><br/><br/>""")
            .replace(Regex("""!\[(.*?)\]\((.*?)\)"""), """<a href=\'$2\'>$1</a>""")
            .replace(Regex("""\[(.*?)\]\((.*?)\)"""), """<a href=\'$2\'>$1</a>""")
            .replace(Regex("""<http(s?):\/\/(.*)>"""), """<a href='http$1://$2'>$1://$2</a>""")
            .replace(Regex("""(?m)^([-*] )(.*)$"""), """<font color='#000000'>&#8226;</font> $2<br/>""")
            .replace(Regex("""(?m)^  (-|\*) ([^<]*)$"""), """&nbsp;&nbsp;<font color='#000000'>&#8226;</font> $2<br/>""")
            .replace(Regex("""`([^<]*)`"""), """<font face='monospace'>$1</font>""")
            .replace("""\*""", """●""")
            .replace(Regex("""(?m)\*\*(.*)\*\*"""), """<b>$1</b>""")
            .replace(Regex("""(?m)\*(.*)\*"""), """<i>$1</i>""")
            .replace("""●""", """*""")
            .replace(Regex("""(?m)  $"""), """<br/>""")
    }

    /**
     * Plain-web HTML (upstream FILTER_WEB): `<h1>`–`<h3>`, `<img>`,
     * `<code>`, `<b>` / `<i>`. For engines that understand common HTML.
     */
    val FILTER_WEB: SmpFilter = SmpFilter { text ->
        // Don't start a new line if 2 empty lines and a heading.
        var t = text
        while (t.contains("""

#""")) {
            t = t.replace("""

#""", """
#""")
        }
        t
            .replace(Regex("""(?s)<!--.*?-->"""), """""")
            .replace("""

""", """
<br/>
""")
            .replace(Regex("""~°"""), """&nbsp;&nbsp;""")
            .replace(Regex("""(?m)^### (.*)$"""), """<h3>$1</h3>""")
            .replace(Regex("""(?m)^## (.*)$"""), """<h2>$1</h2>""")
            .replace(Regex("""(?m)^# (.*)$"""), """<h1>$1</h1>""")
            .replace(Regex("""!\[(.*?)\]\((.*?)\)"""), """<img src=\'$2\' alt='$1' />""")
            .replace(Regex("""<http(s?):\/\/(.*)>"""), """<a href='http$1://$2'>$1://$2</a>""")
            .replace(Regex("""\[(.*?)\]\((.*?)\)"""), """<a href=\'$2\'>$1</a>""")
            .replace(Regex("""(?m)^[-*] (.*)$"""), """<font color='#000001'>&#8226;</font> $1  """)
            .replace(Regex("""(?m)^  [-*] (.*)$"""), """&nbsp;&nbsp;<font color='#000001'>&#8226;</font> $1  """)
            .replace(Regex("""`([^<]*)`"""), """<code>$1</code>""")
            .replace("""\*""", """●""")
            .replace(Regex("""(?m)\*\*(.*)\*\*"""), """<b>$1</b>""")
            .replace(Regex("""(?m)\*(.*)\*"""), """<i>$1</i>""")
            .replace("""●""", """*""")
            .replace(Regex("""(?m)  $"""), """<br/>""")
    }

    /**
     * Changelog keyword tinting (upstream FILTER_CHANGELOG): `New:` /
     * `Added:` green, `Fixed:` blue, `Removed:` red, the rest grey.
     * Compose AFTER a rendering filter — it colorizes the keywords
     * in the already-produced HTML.
     */
    val FILTER_CHANGELOG: SmpFilter = SmpFilter { text ->
        text
            .replace("""New:""", """<font color='#276230'>New:</font>""")
            .replace("""New features:""", """<font color='#276230'>New:</font>""")
            .replace("""Added:""", """<font color='#276230'>Added:</font>""")
            .replace("""Add:""", """<font color='#276230'>Add:</font>""")
            .replace("""Fixed:""", """<font color='#005688'>Fixed:</font>""")
            .replace("""Fix:""", """<font color='#005688'>Fix:</font>""")
            .replace("""Removed:""", """<font color='#C13524'>Removed:</font>""")
            .replace("""Updated:""", """<font color='#555555'>Updated:</font>""")
            .replace("""Improved:""", """<font color='#555555'>Improved:</font>""")
            .replace("""Modified:""", """<font color='#555555'>Modified:</font>""")
            .replace("""Mod:""", """<font color='#555555'>Mod:</font>""")
    }

    /**
     * Demotes `<h1>`–`<h3>` to nested `<sup>` (upstream FILTER_H_TO_SUP).
     */
    val FILTER_H_TO_SUP: SmpFilter = SmpFilter { text ->
        text
            .replace("""<h1>""", """<sup><sup><sup>""")
            .replace("""</h1>""", """</sup></sup></sup>""")
            .replace("""<h2>""", """<sup><sup>""")
            .replace("""</h2>""", """</sup></sup>""")
            .replace("""<h3>""", """<sup>""")
            .replace("""</h3>""", """</sup>""")
    }

    /** No-op filter (upstream FILTER_NONE). */
    val FILTER_NONE: SmpFilter = SmpFilter { text -> text }

    /** Default filter (upstream: FILTER_WEB). Declared after the filters: object properties initialize in declaration order. */
    var defaultFilter: SmpFilter = FILTER_WEB

    /**
     * Parse [markdown] through [filters] (default: [defaultFilter]).
     * Filters run in order; each receives the previous filter's output.
     * Mirrors upstream `parse(String, …)`.
     */
    fun parse(markdown: String, vararg filters: SmpFilter): String {
        var html = markdown
        val chain = if (filters.isEmpty()) arrayOf(defaultFilter) else filters
        for (filter in chain) {
            html = filter.filter(html).trim()
        }
        return html
    }

    /**
     * Parse Markdown read from [inputStream], prefixing each line with
     * [linePrefix]. Mirrors upstream `parse(InputStream, lineMdPrefix, …)`.
     * The stream is closed by this call.
     */
    fun parse(inputStream: InputStream, linePrefix: String = "", vararg filters: SmpFilter): String {
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(inputStream)).use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(linePrefix)
                sb.append(line)
                sb.append("\n")
            }
        }
        return parse(sb.toString(), *filters)
    }

    /** Collapse runs of 3+ `<br/>` to two (upstream `removeMultiNewlines`). */
    fun removeMultiNewlines(html: String): String =
        html.replace("\n", "").replace(Regex("(<br/>){3,}"), "<br/><br/>")

    /** Replace the `&#8226;` bullet with [replacement] (upstream `replaceBulletCharacter`). */
    fun replaceBulletCharacter(html: String, replacement: String): String =
        html.replace("&#8226;", replacement)

    /**
     * Replace the placeholder hex color [hexColor] (e.g. `#000001`) with
     * [newArgb] (upstream `replaceColor`). The host's way to theme the
     * bullet/heading colors the filters hardcode.
     */
    fun replaceColor(html: String, hexColor: String, newArgb: Int): String =
        html.replace(hexColor, String.format("#%06X", 0xFFFFFF and newArgb))
}
