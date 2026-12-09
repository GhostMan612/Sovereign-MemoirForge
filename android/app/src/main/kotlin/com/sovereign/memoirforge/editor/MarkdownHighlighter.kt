// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.editor

/**
 * Span-group highlighting engine, ported from Markor's
 * `SyntaxHighlighterBase` + `HighlightingEditor` (Apache-2.0,
 * gsantner/markor, master ff754e4a64ebed59b1412dac0c6d02e6ee04f70a,
 * LICENSE.txt read live 9 Dec 2026; blobs cce81cff / ad24dfad).
 *
 * What changed in the port, and why:
 * - Markor targets the View system (`AppCompatEditText` + `Spannable`).
 *   MemoirForge is Compose, which has no `Spannable` to attach spans to.
 *   The engine therefore computes *ranges* ([SpanGroup] with a
 *   [HighlightKind]) instead of Android span objects; the Compose host
 *   turns them into an `AnnotatedString` via [MarkdownHighlightCompose].
 * - The discipline is Markor's, verbatim in structure:
 *   1. Compute ALL spans for the text into a buffer ([compute]), sort by
 *      start, commit with [setComputed].
 *   2. Apply only the spans intersecting the viewport ([applyDynamic]);
 *      static spans (ones that change layout — bigger headings) are
 *      applied once ([applyStatic]) and never re-applied on scroll.
 *   3. On edit, shift computed spans with [fixup], batched: overlapping
 *      fixups merge into one pending shift ([isFixupOverlap] rule).
 *   4. Recompute is debounced ([HighlightDebouncer]); the async worker
 *      only applies its result if the text did not change mid-compute
 *      (the `_textUnchangedWhileHighlighting` flag in the original).
 * - Markor's 2,400 ms default highlight delay is NOT taken (pass-3
 *   Worker E §(d)7): [HighlightDebouncer] takes the delay as a parameter
 *   and defaults to 300 ms, a MemoirForge choice for typing latency.
 * - Markor's hardcoded colors are NOT taken: see [MarkdownHighlightColors].
 *
 * This file is pure Kotlin — no Android framework, no Compose — so the
 * engine, the viewport math, and the debounce are all JVM-testable.
 * Nothing calls this yet (unwired by design, WhisperVadChunker precedent,
 * PR #52): there is no editor screen, and Tier D #46 (in-app Markdown
 * editor) is still Glenn's call.
 */

/** One computed highlight range. `kind` is resolved to a style by the host. */
data class SpanGroup(
    var start: Int,
    var end: Int,
    val kind: HighlightKind,
    /** True when the span changes layout (bigger headings): applied once, never on scroll. */
    val isStatic: Boolean = false,
    /** Heading level 1–6 for [HighlightKind.HEADING]; 0 otherwise. */
    val headingLevel: Int = 0,
)

/** The kind of a highlight range. Mirrors the span creators Markor wires in `generateSpans()`. */
enum class HighlightKind {
    HEADING, LINK, LIST_UNORDERED, LIST_ORDERED, QUOTATION,
    BOLD, ITALIC, STRIKETHROUGH, CODE, CODE_BLOCK, LINE_ENDING,
    URL, HEX_COLOR, TAB, SEARCH_MATCH,
}

/** Options for [MarkdownHighlighter.generateSpans]; MemoirForge choices, not Markor's AppSettings. */
data class MarkdownHighlightOptions(
    /** Headings render larger (static spans: they change layout). Default off. */
    val biggerHeadings: Boolean = false,
    /** Inline code renders monospace. */
    val monospaceCode: Boolean = true,
    /** Code ranges get a background block. */
    val highlightCodeBlock: Boolean = true,
    /** Trailing double-space line endings get a background. */
    val highlightLineEnding: Boolean = false,
    /** Tab stops, in spaces, for TAB replacement spans. */
    val tabSize: Int = 1,
)

/**
 * Themeable highlight palette (ARGB ints). The defaults are MemoirForge
 * placeholders — the editor host MUST supply theme colors at the call
 * site. Markor's hardcoded colors (`0xffef6D00` heading, `0xff1ea3fe`
 * link, `0xffdaa521` list, `0xff88b04c` quote, `0x60afafaf` code block)
 * are deliberately not reproduced.
 */
data class MarkdownHighlightColors(
    val heading: Int = 0xFF7C4DFF.toInt(),
    val link: Int = 0xFF1565C0.toInt(),
    val list: Int = 0xFF8D6E00.toInt(),
    val quote: Int = 0xFF558B2F.toInt(),
    val codeBlockBackground: Int = 0x1F000000,
    val lineEndingBackground: Int = 0x1F000000,
    val url: Int = 0xFF1565C0.toInt(),
    val searchMatchBackground: Int = 0x335C6BC0,
)

/**
 * The span-group engine: computes, fixes up, and viewport-filters spans.
 * Mirrors `SyntaxHighlighterBase`'s group bookkeeping (`_groups`,
 * `_groupBuffer`, `_appliedDynamic`, `_staticApplied`, `_fixupAfter` /
 * `_fixupDelta`) with the Android span objects replaced by [SpanGroup].
 */
class MarkdownHighlighter(
    private val options: MarkdownHighlightOptions = MarkdownHighlightOptions(),
) {
    private val groups = mutableListOf<SpanGroup>()
    private val groupBuffer = mutableListOf<SpanGroup>()
    private val appliedDynamic = sortedSetOf<Int>()
    private var staticApplied = false
    private var fixupAfter = -1
    private var fixupDelta = 0

    /** Additional spans (e.g. search matches) injected by the host; survive recompute. */
    private val additional = mutableListOf<SpanGroup>()

    /** Compute all spans for [text] into the buffer. Not current until [setComputed]. */
    fun compute(text: String): MarkdownHighlighter {
        groupBuffer.clear()
        textLength = text.length
        if (text.isEmpty()) return this
        try {
            generateSpans(text)
            groupBuffer.sortBy { it.start }
        } catch (e: Exception) {
            // Highlighting must never crash the editor (upstream: catches Exception + Error).
            groupBuffer.clear()
        }
        return this
    }

    /** Make the buffered spans current. Caller clears first if necessary. */
    fun setComputed(): MarkdownHighlighter {
        groups.clear()
        appliedDynamic.clear()
        staticApplied = false
        groups.addAll(groupBuffer)
        groupBuffer.clear()
        clearFixup()
        return this
    }

    /** [compute] + [setComputed] in one step. */
    fun recompute(text: String): MarkdownHighlighter = compute(text).setComputed()

    fun hasSpans(): Boolean = groups.isNotEmpty()

    /**
     * Shift computed spans after an edit at [start] that replaced [before]
     * chars with [count] chars. Batched: overlapping shifts merge.
     * (Upstream `fixup(start, before, count)` → `fixup(start + before, count - before)`.)
     */
    fun fixup(start: Int, before: Int, count: Int): MarkdownHighlighter =
        fixupAfter(start + before, count - before)

    /** Shift spans starting after [after] by [delta]. */
    fun fixupAfter(after: Int, delta: Int): MarkdownHighlighter {
        if (fixupAfter == -1) {
            fixupAfter = after
            fixupDelta = delta
        } else if (isFixupOverlap(after, delta)) {
            fixupAfter = minOf(fixupAfter, after)
            fixupDelta += delta
        } else {
            applyFixup()
            fixupAfter = after
            fixupDelta = delta
        }
        return this
    }

    private fun isFixupOverlap(after: Int, delta: Int): Boolean =
        (after >= fixupAfter && after <= fixupAfter + kotlin.math.abs(fixupDelta)) ||
            (fixupAfter >= after && fixupAfter <= after + kotlin.math.abs(delta))

    /** Apply the pending batched shift to the committed groups. */
    fun applyFixup(): MarkdownHighlighter {
        if (fixupAfter >= 0 && fixupDelta != 0) {
            // Groups are sorted by start; iterate backwards and stop at the first
            // group starting at or before the fixup point.
            for (i in groups.size - 1 downTo 0) {
                val group = groups[i]
                if (group.start <= fixupAfter) break
                group.start += fixupDelta
                group.end += fixupDelta
            }
            // The edit changed the text length by exactly the shift delta.
            textLength += fixupDelta
            clearFixup()
        }
        return this
    }

    private fun clearFixup() {
        fixupAfter = -1
        fixupDelta = 0
    }

    /**
     * Dynamic spans intersecting [range] (`[start, end)`), excluding
     * already-applied ones; marks the returned ones applied. Sorted by
     * start, so iteration stops at the first group starting past the range.
     */
    fun applyDynamic(range: IntRange): List<SpanGroup> {
        applyFixup()
        val out = mutableListOf<SpanGroup>()
        for (i in groups.indices) {
            val group = groups[i]
            if (group.isStatic) continue
            if (group.start >= range.last + 1) break
            val valid = group.start >= 0 && group.end > range.first && group.end <= textLength
            if (valid && i !in appliedDynamic) {
                out.add(group)
                appliedDynamic.add(i)
            }
        }
        return out
    }

    /** All static spans, once. Returns empty after the first call until [setComputed]. */
    fun applyStatic(): List<SpanGroup> {
        if (staticApplied) return emptyList()
        applyFixup()
        val out = groups.filter { it.isStatic }
        staticApplied = true
        return out
    }

    /** Forget which dynamic spans were applied (e.g. on scroll reset). */
    fun clearDynamic(): MarkdownHighlighter {
        appliedDynamic.clear()
        return this
    }

    /** Forget computed spans entirely. */
    fun clearComputed(): MarkdownHighlighter {
        groups.clear()
        return this
    }

    /** Inject additional spans (search matches); they join the committed set, sorted. */
    fun addAdditional(spans: Collection<SpanGroup>): MarkdownHighlighter {
        if (spans.isNotEmpty()) {
            groups.addAll(spans)
            groups.sortBy { it.start }
            // Indices into the committed list shifted: re-apply from scratch.
            appliedDynamic.clear()
        }
        return this
    }

    /** Remove previously injected additional spans. */
    fun clearAdditional(spans: Collection<SpanGroup>): MarkdownHighlighter {
        if (groups.removeAll(spans.toSet())) {
            appliedDynamic.clear()
        }
        return this
    }

    /** Replace the current additional spans with [spans] (HighlightingEditor.setSearchMatches). */
    fun setSearchMatches(spans: List<SpanGroup>): MarkdownHighlighter {
        clearAdditional(additional)
        additional.clear()
        additional.addAll(spans)
        addAdditional(additional)
        return this
    }

    fun clearSearchMatches(): MarkdownHighlighter {
        clearAdditional(additional)
        additional.clear()
        return this
    }

    /** Length of the text the committed spans were computed for. */
    var textLength: Int = 0
        private set

    /**
     * Port of `MarkdownSyntaxHighlighter.generateSpans()`, in the same order:
     * tabs, hex colors, small blue links, headings, links, lists,
     * line endings, bold, italics, quotes, strikethrough, code.
     */
    private fun generateSpans(text: String) {
        textLength = text.length
        val p = MarkdownHighlightPatterns
        if (options.tabSize > 0) {
            addMatches(Regex("\t"), text, HighlightKind.TAB)
        }
        addMatches(p.HEX_CODE, text, HighlightKind.HEX_COLOR, 1)
        addMatches(p.URL, text, HighlightKind.URL)
        addMatches(p.HEADING, text, HighlightKind.HEADING, headingLevelOf = true)
        addMatches(p.LINK, text, HighlightKind.LINK)
        addMatches(p.LIST_UNORDERED, text, HighlightKind.LIST_UNORDERED)
        addMatches(p.LIST_ORDERED, text, HighlightKind.LIST_ORDERED)
        if (options.highlightLineEnding) {
            addMatches(p.DOUBLESPACE_LINE_ENDING, text, HighlightKind.LINE_ENDING)
        }
        addMatches(p.BOLD, text, HighlightKind.BOLD)
        addMatches(p.ITALICS, text, HighlightKind.ITALIC)
        addMatches(p.QUOTATION, text, HighlightKind.QUOTATION)
        addMatches(p.STRIKETHROUGH, text, HighlightKind.STRIKETHROUGH)
        if (options.monospaceCode) {
            addMatches(p.CODE, text, HighlightKind.CODE)
        }
        if (options.highlightCodeBlock) {
            addMatches(p.CODE, text, HighlightKind.CODE_BLOCK)
        }
    }

    private fun addMatches(
        pattern: Regex,
        text: String,
        kind: HighlightKind,
        groupIndex: Int = 0,
        headingLevelOf: Boolean = false,
    ) {
        for (match in pattern.findAll(text)) {
            val range = match.groups[groupIndex] ?: continue
            if (range.range.isEmpty()) continue
            val level = if (headingLevelOf) headingLevel(text, range.range.first) else 0
            // Heading spans are static (layout-affecting) only when bigger headings are on.
            val isStatic = kind == HighlightKind.HEADING && options.biggerHeadings
            groupBuffer.add(
                SpanGroup(range.range.first, range.range.last + 1, kind, isStatic, level),
            )
        }
    }

    /** ATX `#` count, or 1 for `===` / 2 for `---` Setext underlines. */
    private fun headingLevel(text: String, start: Int): Int {
        var i = start
        // Skip a leading newline: Setext headings start on the text line.
        if (i < text.length && text[i] == '\n') i++
        var hashes = 0
        while (i < text.length && text[i] == '#') {
            hashes++
            i++
        }
        if (hashes in 1..6) return hashes
        val underline = text.indexOf('\n', start)
        if (underline >= 0) {
            val line = text.substring(underline + 1).lineSequence().firstOrNull()?.trim() ?: ""
            if (line.all { it == '=' } && line.isNotEmpty()) return 1
            if (line.all { it == '-' } && line.isNotEmpty()) return 2
        }
        return 1
    }
}

/**
 * Viewport math, ported from `HighlightingEditor.hlRegion()` /
 * `isScrollSignificant()` into line space (Compose hosts work in lines,
 * via `TextLayoutResult`, not pixels and `Layout`).
 *
 * - Region: the visible lines, extended by [REGION_SCREENS] visible
 *   screens on each side plus [SHIFT_LINES] lines (upstream:
 *   `HIGHLIGHT_REGION_SIZE = 0.75f` of the viewport height, plus
 *   `_hlShiftThreshold` = 8 lines of text height).
 * - Significance: the viewport moved more than [SHIFT_LINES] lines at
 *   either edge (upstream: `|old.top - new.top| > threshold` on either
 *   rect edge).
 */
object MarkdownHighlightViewport {
    /** Lines to scroll before highlighting is re-applied (upstream HIGHLIGHT_SHIFT_LINES = 8). */
    const val SHIFT_LINES = 8

    /** Extra screens of highlighting around the viewport (upstream HIGHLIGHT_REGION_SIZE = 0.75f). */
    const val REGION_SCREENS = 0.75f

    /** The line range to highlight for the visible lines [firstLine]..[lastLine] of [totalLines]. */
    fun regionFor(firstLine: Int, lastLine: Int, totalLines: Int): IntRange {
        val visible = (lastLine - firstLine + 1).coerceAtLeast(1)
        val extra = (REGION_SCREENS * visible).toInt() + SHIFT_LINES
        val start = (firstLine - extra).coerceAtLeast(0)
        val end = (lastLine + extra).coerceAtMost((totalLines - 1).coerceAtLeast(0))
        return start..end
    }

    /** True when the viewport moved enough to re-apply dynamic spans. */
    fun isScrollSignificant(oldFirst: Int, oldLast: Int, newFirst: Int, newLast: Int): Boolean =
        kotlin.math.abs(oldFirst - newFirst) > SHIFT_LINES ||
            kotlin.math.abs(oldLast - newLast) > SHIFT_LINES
}

/**
 * Debounced recompute, porting `HighlightingEditor`'s debounced runnable:
 * an edit arms the timer; the recompute fires only after [delayMs] with
 * no further edit. The host owns the actual scheduling (coroutine delay);
 * this class is the pure, JVM-testable half — `onEdit` + [isDue].
 *
 * Default delay is 300 ms — a MemoirForge choice. Markor's default
 * (`LONG_HIGHLIGHTING_DELAY = 2400` ms) is deliberately not taken.
 */
class HighlightDebouncer(private val delayMs: Long = 300L) {
    private var lastEditMs: Long = Long.MIN_VALUE
    private var pending: Boolean = false

    fun onEdit(nowMs: Long) {
        lastEditMs = nowMs
        pending = true
    }

    fun isDue(nowMs: Long): Boolean =
        pending && lastEditMs != Long.MIN_VALUE && nowMs - lastEditMs >= delayMs

    fun markRecomputed() {
        pending = false
    }

    val hasPending: Boolean get() = pending
}
