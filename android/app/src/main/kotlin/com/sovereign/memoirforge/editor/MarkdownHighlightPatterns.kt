// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

/**
 * Markdown highlight patterns, ported from Markor (Apache-2.0).
 *
 * Source: gsantner/markor, master ff754e4a64ebed59b1412dac0c6d02e6ee04f70a
 * (2026-12-06), LICENSE.txt read live 9 Dec 2026 (Apache License 2.0,
 * Copyright 2017-2025 Gregor Santner; blob c0e1d9f).
 *
 * - `MarkdownSyntaxHighlighter.java` (blob 602c3eb6): the 11 Markdown
 *   patterns below, verbatim — same regex text, same match semantics.
 *   `java.util.regex` backs Kotlin `Regex` on the JVM and on Android, so
 *   the variable-length lookbehinds in BOLD/ITALICS behave identically.
 * - `SyntaxHighlighterBase.java` (blob cce81cff): the URL pattern.
 * - `ColorUnderlineSpan.java`: the hex-code pattern (group 1 is the code).
 *
 * Deliberately NOT taken (Worker E, pass-3 §(d)7): Markor's hardcoded
 * highlight colors (`0xffef6D00` heading, `0xff1ea3fe` link, …) — colors
 * live in [MarkdownHighlightColors], which the editor host must theme.
 */
object MarkdownHighlightPatterns {

 /** `**bold**` / `__bold__` / `***bold***`, bounded by whitespace/punctuation. */
    val BOLD = Regex("""(?<=(\n|^|\s|\[|\{|\())(([*_]){2,3})(?=\S)(.*?)\S\2(?=(\n|$|\s|\.|,|:|;|-|\]|\}|\)))""")

 /** `*italic*` / `_italic_`, not colliding with a bold run. */
    val ITALICS = Regex("""(?<=(\n|^|\s|\[|\{|\())([*_])(?=((?!\2)|\2{2,}))(?=\S)(.*?)\S\2(?=(\n|$|\s|\.|,|:|;|-|\]|\}|\)))""")

 /** ATX (`# …`) and Setext (`===` / `---` underline) headings. */
    val HEADING = Regex("""(?m)((^#{1,6}[^\S\n][^\n]+)|((\n|^)[^\s]+.*?\n(-{2,}|={2,})[^\S\n]*$))""")

 /** ATX headings only, one per line. */
    val HEADING_SIMPLE = Regex("""(?m)^(#{1,6}\s.*$)""")

 /**
     * `[text](url)` and `![alt](url)`. Group 1 is `!` for images, group 2
     * the text, group 3 the path.
     */
    val LINK = Regex("""(?m)(!)?\[([^]]*)]\(([^()]*(?:\([^()]*\)[^()]*)*)\)""")

 /** Unordered list markers, with an optional `[ ]` / `[x]` checkbox. */
    val LIST_UNORDERED = Regex("""(\n|^)\s{0,16}([*+-])( \[[ xX]\])?(?= )""")

 /** Ordered list markers (`1.` / `1)`), up to 16 leading spaces. */
    val LIST_ORDERED = Regex("""(?m)^\s{0,16}(\d+)(:?\.|\))\s""")

 /** Block-quote marker. */
    val QUOTATION = Regex("""(\n|^)>""")

 /** `~~strikethrough~~`. */
    val STRIKETHROUGH = Regex("""~{2}(.*?)\S~{2}""")

 /** Inline `` `code` `` and 4-space-indented code lines. */
    val CODE = Regex("""(?m)(`(?!`)(.*?)`)|(^[^\S\n]{4}(?![0-9\-*+]).*$)""")

 /** Trailing double-space hard line break. */
    val DOUBLESPACE_LINE_ENDING = Regex("""(?m)(?<=\S)([^\S\n]{2,})\n""")

 /** Bare `http(s)://` URL (SyntaxHighlighterBase.URL). */
    val URL = Regex("""\bhttps?://(?:(?:[-;:&=+$,\w]+@)?[A-Za-z0-9.-]+|(?:www\.|[-;:&=+$,\w]+@)[A-Za-z0-9.-]+)(?:/[+~%/.\w_-]*\??[-+=&;%@.\w_]*#?[.!/\\\w]*)?""")

 /** `#rrggbb` / `#aarrggbb` hex color literal (group 1 is the code). */
    val HEX_CODE = Regex("""(?:\s|[";,:'*]|^)(#[A-Fa-f0-9]{6,8})+(?:\s|[";,:'*]|$)""")

}