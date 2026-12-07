# Spec: doc-publishing P6 — canonical AST + builder (R-01, R-07, R-09)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-01, R-07, R-09 (and R-12 as the fan-out contract enforced here), §5 D1, §6 plan P6.
  Handbook: Offline Document Publishing Masterbook, Pack 1 (Golden Rule 1: every format
  fans out from one typed block tree; §3 AST shapes).
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12) re-verified and expanded below.
- **Decision it waits on:** **D1 — Markdown-only vs PDF/EPUB/DOCX fan-out (Glenn's).**
  If Glenn says Markdown-only, R-01/R-07/R-09 close as "deferred by decision" with no
  code change. If he says fan-out, this plan lands **first** — P7/P8/P9 all consume its
  `Manuscript` type and must not start before it.
- **Companion specs:** P3 `doc-publishing-p3-orb-gate.md` (independent, EX-02),
  P7 `doc-publishing-p7-pdf-exporter.md`, P8 `doc-publishing-p8-epub-exporter.md`,
  P9 `doc-publishing-p9-docx-exporter.md`, P10 `doc-publishing-p10-book-identity.md`,
  P11 `doc-publishing-p11-figure-support.md`.

## Re-verification on main `13e67e9` — R-01, R-07, R-09 still open

- **R-01 (no canonical AST):** `editor/` contains exactly three files —
  `GapRadar.kt`, `MemoirExporter.kt`, `ProseCoachAnalyzer.kt` — and a repo-wide grep
  for `TextRun|CanonicalAst|ManuscriptBuilder|DocBlock|ParaStyle|SceneBreak` returns
  zero hits in main Kotlin. `data/Models.kt:21` (`Chapter`) and `:22-25` (`Scene`)
  carry only `summaryMd`/`polishedMd: String`; `schema/memoir_v1.sql:25-42` stores the
  same as `TEXT`. `editor/MemoirExporter.kt:75-87` — `export()` returns a `String` and
  `exportTo()` (`:87-125`) passes `polishedMd` through untouched. Every downstream gap
  (R-07–R-12) is still a consequence of this one.
- **R-07 (no rich-text runs):** no Markdown parser dependency in
  `android/app/build.gradle.kts:61-73` (Compose, lifecycle, sqlite-bundled,
  coroutines, kotlinx-serialization only); zero `AnnotatedString|CommonMark|markwon|
  flexmark` hits in main Kotlin. `ui/ManuscriptScreen.kt` renders plain `Text`; test
  fixtures use plain sentences. Emphasis the exporter adds (`**Years:**`,
  `*Era:*` — `MemoirExporter.kt:130,137`) exists only in the rendered string.
- **R-09 (no `BlockQuote`/`SceneBreak`):** `MemoirExporter.kt:143-163`
  (`appendAppendix`) still builds `> verbatimText` + `> speaker · confidence ·
  utterance #` strings; `:127-141` emit scenes with **no separator between them**;
  `---` is used only as footer/appendix dividers (`:121,124`). The appendix quote,
  speaker, confidence, and utterance id are still concatenated at render time.
- **R-12 (Markdown-only, lossy):** `data/Models.kt:62-66` — `MemoirExportRequest` has
  no format field; `MainActivity.kt:75` offers only `CreateDocument("text/markdown")`.
  The R-12 plan is an architectural rule, not a feature, and it is enforced **here**:
  every future exporter takes `Manuscript`, never `String` (see §"Fan-out contract").

## What changed since the round-1 stub — the gate and the seams are now real

Round-1 closures changed what P6 builds on. The stub's one-paragraph plan is still
correct in shape; the following are now verified facts the builder must use, not
assumptions:

1. **P1 closed (PR #6, `719306a`) — the regression gate is a checked-in artifact.**
   `android/app/src/test/resources/golden/memoir-golden.md` and
   `memoir-golden-pseudonyms.md` exist, with `MemoirExporterGoldenTest.kt`
   (`goldenSnapshot()` at `:27`, `goldenExportMatchesCheckedInFixture` at `:78`,
   `goldenPseudonymExportMatchesCheckedInFixture` at `:87`,
   `emptyVaultExportIsGolden` at `:96`, `structuralContractPinsHeadingHierarchyAndFooterPresence`
   at `:117`, `nonLeakageCoversEveryRenderedField` at `:151`). The P6 acceptance gate
   is: `render(build(snapshot, request))` is byte-identical to those fixtures for the
   golden, pseudonym-on, and empty-vault cases, with `exportedAt = 0L`. No new golden
   file is needed — the existing one **is** the gate.
2. **P12 closed (PR #11, `264cb12`) — the renderer must be streaming-capable.**
   `MemoirExporter.exportTo(out: Appendable, ...)` (`:87-125`) exists, `export()` is
   `exportTo()` plus `trimEnd() + "\n"` (`:75-81`), and
   `core/MemoirStudio.kt:497-514` (`writeExportStreaming`) renders chapter-by-chapter
   into a staging file via `TrailingNewlineTrimmingAppendable`
   (`MemoirExporter.kt:197-232`). The AST renderer therefore writes to an `Appendable`,
   not only to `String` — otherwise P6 would regress the bounded-RAM path P12 just
   built. The renderer must emit the same untrimmed shape `exportTo` emits today so
   the trimming wrapper stays byte-identical.
3. **R-19/R-21 closed (PR #6) — substitution is settled; the parser runs after it.**
   `PseudonymSubstitutor` (`MemoirExporter.kt:20-66`) now has the O(1) `associateBy`
   lookup (`:31`) and the `-`/`_` boundary fix (`:33-39`: "Mary-Jane" / "Mary_Jane"
   are compound names). The builder applies substitution **first**, then parses —
   so a pseudonym-substituted name inside a bold run survives as run text, and the
   parser must never re-split a compound name the substitutor already resolved.
4. **R-23 closed (PR #6) — the open-questions appendix is now in scope for the AST.**
   `MemoirExportRequest.includeOpenLoops` (`Models.kt:66`, default off) and
   `appendOpenLoops` (`MemoirExporter.kt:165-175`, ordered by priority, then
   `createdAt`, then `id`) exist. The AST must model this appendix too, or the
   re-expression would drop a shipped feature.
5. **R-04/R-06 closed (PR #11)** — the renderer output still flows through
   `MemoirStudio.writeExport` staging/verification (`MemoirStudio.kt:470-491`); P6
   changes what produces the bytes, not how they are delivered. No P6 change to
   `MemoirStudio.kt` is needed beyond the unchanged `export()`/`exportTo()` calls.

## New files

All under `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/`:

| File | Contents |
|---|---|
| `CanonicalAst.kt` | `DocBlock`, `TextRun`, `ParaStyle`, `Manuscript`, `FooterData` (below) |
| `ManuscriptBuilder.kt` | `object ManuscriptBuilder { fun build(snapshot: VaultSnapshot, request: MemoirExportRequest): Manuscript }` |
| `InlineParser.kt` | Dependency-free inline-run parser (subset below) |
| `MarkdownRenderer.kt` | `object MarkdownRenderer { fun renderTo(out: Appendable, manuscript: Manuscript, exportedAt: Long); fun render(manuscript: Manuscript, exportedAt: Long): String }` |

`MemoirExporter.kt` stays as the public facade: `PseudonymSubstitutor` stays where it
is, and `export()`/`exportTo()` delegate to `MarkdownRenderer.render` /
`renderTo(ManuscriptBuilder.build(snapshot, request), exportedAt)`. The private
`appendChapter`/`appendScene`/`appendAppendix`/`appendOpenLoops` string builders
(`:127-175`) are **deleted**, replaced by builder + renderer. Public signatures do
not change, so `MemoirStudio.writeExport`/`writeExportStreaming` and all callers are
untouched. No new dependency.

## The AST (`CanonicalAst.kt`)

```kotlin
sealed interface DocBlock {
    data class ChapterHeading(val number: Int, val title: String, val anchorId: String) : DocBlock
    data class SectionHeading(val level: Int, val title: String, val anchorId: String) : DocBlock
    data class Paragraph(val runs: List<TextRun>, val style: ParaStyle) : DocBlock
    data class BlockQuote(val text: String, val attribution: String) : DocBlock
    data class Figure(val assetPath: String, val caption: String, val altText: String) : DocBlock
    data object SceneBreak : DocBlock
}

data class TextRun(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)
enum class ParaStyle { BODY, FIRST_LINE_NO_INDENT, BULLET }

data class Manuscript(
    val title: String,
    val author: String,      // "" until P10 lands; exporters omit /Author and dc:creator while empty
    val lang: String,        // "en" until P10 lands (BCP-47)
    val bookUuid: String? = null,  // P10 fills from book_metadata; null until then (P8 dc:identifier)
    val blocks: List<DocBlock>,
    val footer: FooterData?  // null when includeMetadata == false
)

/** Values for the "*Exported …*" footer line; computed by the builder, formatted by the renderer. */
data class FooterData(val confidenceTags: String, val eraRange: String, val pseudonymsApplied: Boolean)
```

Notes on the shapes (each is a deliberate decision, not drift):

- `Figure` is present in the AST from day one with **no producer** (P11 option (a)):
  builders skip it, the golden fixture includes one `Figure` to prove the path, and
  the Markdown renderer renders it as `![altText](assetPath)` followed by the caption
  line — matching no current output, so the fixture's figure is a new block the
  golden test asserts structurally, not byte-wise against the old fixture. (If Glenn
  picks P11 option (b) first, the producer lands with P11; the type does not change.)
- `SectionHeading` is the **one block beyond the audit's five**, added because the
  appendix headings have no home in the five: `## Appendix · Verbatim Sources`
  (level 2), `## Appendix · Open Questions` (level 2), and the per-scene appendix
  subheadings `### <scene title>` (level 3). `ChapterHeading` stays reserved for
  numbered chapters — its `number` drives EPUB nav numbering and PDF outline
  numbering, and a per-scene appendix subheading is not a chapter. Alternative
  (recorded, not recommended): fold them into `ChapterHeading(number = 0, …)`.
- `ParaStyle.BULLET` is for the open-questions list items only. `FIRST_LINE_NO_INDENT`
  is the first paragraph after a heading, per the audit; every other paragraph is
  `BODY`.
- `BlockQuote.text` holds the verbatim text **with its original newlines** (the
  renderer re-applies the `> ` continuation); `attribution` holds the pre-formatted
  `"speaker · confidence · utterance #id"` string (speaker is the `Speaker` enum name,
  never a person's name — audit §4).
- `author`/`lang` are carried now so P7/P8/P9 do not need a signature change when
  P10 lands; until then the builder fills `""` / `"en"` and exporters omit the
  corresponding metadata fields. Do not invent an author source (per-export field vs
  stored profile is D1 sub-decision (ii) — see P10).

## The builder (`ManuscriptBuilder.kt`) — mapping rules

Build order mirrors the current renderer exactly
(`MemoirExporter.kt:87-125`); any deviation is a bug, not a choice:

1. **Substitution first.** Build one `PseudonymSubstitutor(snapshot.entities)` and a
   local `rendered(value)` exactly as today (`:88-89`): substitute only when
   `request.usePseudonyms`. Every user-facing string below passes through `rendered`
   before parsing or construction — **except** `BlockQuote.attribution` (enum names +
   ids, never substituted; the speaker name is `USER`/`ORB`) and `anchorId`s (never
   from the substitutable title — see rule 4).
2. **Scope and ordering — identical to today.** Chapters sorted by `orderIndex` then
   `id` (`:93`); selected chapter via `singleOrNull` or `error("The selected chapter
   no longer exists")` (`:94-96`); scenes sorted by `yearStart ?: Int.MAX_VALUE`,
   then title lowercase, then `id`, grouped by `chapterId` (`:97-101`);
   `includedChapters` = all chapters, or the single selected one (`:102`);
   `includedScenes` = included chapters' scenes plus unbound scenes **only when
   `selected == null`** (`:103-105`); unbound scenes render once, only on full
   export (`:111-117`).
3. **Title.** `rendered(request.title.ifBlank { selected?.title ?: "Sovereign Memoir" })`
   (`:106`) → `Manuscript.title`. The Markdown renderer emits `# <title>\n\n` first.
4. **Chapter headings.** For each included chapter (full export only — see rule 5):
   `ChapterHeading(number = position in includedChapters, 1-based, title =
   rendered(chapter.title), anchorId = "chapter-<id>")`. `number` is the **position**,
   not `orderIndex` (which may have gaps); `anchorId` is derived from the stable DB
   row `id`, never from the title — so pseudonym on/off exports produce identical
   anchors and duplicate chapter titles produce distinct anchors (P10 tests pin
   this; the builder establishes it here).
5. **Single-chapter export omits the `ChapterHeading` block.** Today the renderer
   emits no `##` heading when a chapter is selected (`includeHeading = false`,
   `:127-129`); the builder reproduces that by omitting the block, keeping the
   renderer a pure function of `Manuscript` (no request leaks into the renderer).
   `Manuscript.title` already falls back to the selected chapter title (rule 3), so
   EPUB nav / PDF outline still have a title for the document.
6. **Per chapter, in order:** era label → summary → scenes, each separated by
   `SceneBreak`:
   - Era label, when non-blank: `Paragraph(runs = [TextRun("Era: $label", italic =
     true)], style = FIRST_LINE_NO_INDENT)` — **constructed** runs, never parsed
     (today: `"*Era: " + rendered(label) + "*\n\n"`, `:130`). The first paragraph after
     the heading gets `FIRST_LINE_NO_INDENT`.
   - Summary, when non-blank: `Paragraph(runs = parse(rendered(summaryMd)), style =
     FIRST_LINE_NO_INDENT if no era paragraph precedes it, else BODY)` (today:
     `rendered(summaryMd) + "\n\n"`, `:131`).
   - Scenes, in the rule-2 order, each as: `Paragraph` for the `###` title? No — the
     scene title is a `SectionHeading(level = 3, title = rendered(scene.title),
     anchorId = "scene-<id>")`, then the years line (when any year is set) as a
     **constructed** `Paragraph(runs = [TextRun("Years:", bold = true),
     TextRun(" $min–$max")], style = BODY)` (today: `"**Years:** $min–$max\n\n"`,
     `:137-139`), then one `Paragraph` per parsed paragraph of `polishedMd`
     (split on blank lines; each parsed by the inline parser; first one
     `FIRST_LINE_NO_INDENT`, rest `BODY`). Insert `SceneBreak` **between consecutive
     scenes within a chapter** (not before the first, not after the last).
   - Scene anchorIds use the same `"scene-<id>"` shape as rule 4 (stable, title-free).
7. **Unbound scenes (full export only, when non-empty):** a `ChapterHeading(number =
   0, title = "Unbound scenes", anchorId = "unbound-scenes")` followed by the scenes
   per rule 6 (with `SceneBreak` between them). `number = 0` means "not a numbered
   chapter" — the renderer still emits `## Unbound scenes`; EPUB nav treats it as an
   unnumbered section. (Today: `"## Unbound scenes\n\n"` then scenes, `:111-117`.)
8. **Appendix (when `includeAppendix` and sources exist):**
   `SectionHeading(level = 2, title = "Appendix · Verbatim Sources", anchorId =
   "appendix-verbatim-sources")`, then per scene (in scene order) that has linked
   sources: `SectionHeading(level = 3, title = rendered(scene.title), anchorId =
   "scene-<id>-sources")`, then one `BlockQuote(text = rendered(verbatimText),
   attribution = "<SPEAKER> · <CONFIDENCE> · utterance #<id>")` per linked utterance,
   in `sourceUtteranceIds` order, deduplicated (`distinct()`), scoped to included
   scenes (today: `:143-163`). No `SceneBreak` before the appendix (none exists
   today); the `---` divider before it is renderer formatting (see below).
9. **Open questions (when `includeOpenLoops` and loops exist):**
   `SectionHeading(level = 2, title = "Appendix · Open Questions", anchorId =
   "appendix-open-questions")`, then one `Paragraph(runs = parse(rendered(question))
   + [TextRun(" (Priority $priority · $topicTag)")], style = BULLET)` per loop,
   ordered by priority, then `createdAt`, then `id` (today: `:165-175`). The suffix
   run is constructed, the question is parsed.
10. **Footer.** When `includeMetadata`: `FooterData(confidenceTags =
    confidenceTags(includedScenes, utterances)` — enum names in `Confidence` order,
    `"none recorded"` when empty (`:176-182`); `eraRange = eraRange(includedScenes)`
    (`:184-190`, `"not specified"` when empty); `pseudonymsApplied =
    request.usePseudonyms)`. Otherwise `footer = null` (renderer emits nothing).
    P10 extends `FooterData` with `bookUuid`/`isbn13` — the field additions, not the
    shape, are P10's work.

## The inline parser (`InlineParser.kt`) — explicit subset, nothing more

Dependency-free, single-pass scanner over one paragraph string (already substituted).
Subset, exactly as the audit prescribes: `**bold**`, `*italic*`, `` `code` ``,
escaped literals (`\*`, `\_`, `` \` ``, `\\`). Links and images are **deferred to
P11** (R-08) — the parser treats `[`/`]`/`(`/`)` and `!` as literal text.

- A delimiter opens a run only if a matching closer exists later in the same
  paragraph with non-empty content between; otherwise the delimiter is literal text
  (this is what makes unmatched `*` stay literal and keeps stray `*`s from
  pseudonyms literal — the byte-identical gate depends on it).
- `**` takes precedence over `*` at a scan position; nested runs are supported
  (bold inside italic and italic inside bold produce adjacent runs; a run is a flat
  `(text, bold, italic, code)` tuple — nesting is represented by a run carrying
  both flags, e.g. `***both***` → one run with `bold = true, italic = true`).
- Code spans are opaque: no markup is recognised inside backticks, and backticks
  inside a code span do not close it unless matched (single-backtick spans only;
  double-backtick spans are out of subset — left literal).
- Escaped literals produce a plain run containing the literal character; the escape
  backslash is consumed.
- **Check against a real vault sample before locking the subset** (audit §7 open
  item): test fixtures use plain sentences only, and whether real `polishedMd`
  contains emphasis is unverified. The builder PR must record in its PR body whether
  a real-vault sample was checked; if Glenn provides one, the subset is re-validated
  against it before merge. The subset is locked to the golden fixture + parser unit
  tests until then — do not widen it speculatively.
- **Never double-parse:** exporter-added markup (`**Years:**`, `*Era:*`, the footer
  `*…*` line, the open-questions suffix) is built as **constructed runs** (rules 6,
  9, 10) and never passes through this parser. The parser applies only to
  user-authored fields (`polishedMd`, `summaryMd`, `notesMd` via `rendered()`) and
  the open-loop `question`. A test pins this (see acceptance).

## The Markdown renderer (`MarkdownRenderer.kt`) — byte-identical is the gate

`renderTo(out, manuscript, exportedAt)` emits, in order, exactly what `exportTo`
emits today (`MemoirExporter.kt:87-125`):

- `# <title>\n\n`; `ChapterHeading` → `## <title>\n\n`; `SectionHeading(level)` →
  `"#".repeat(level) + " <title>\n\n"`; `Paragraph(BODY)` → runs + `\n\n`,
  `FIRST_LINE_NO_INDENT` identical in Markdown (the distinction exists for P7/P9
  only); `BULLET` → `"- " + runs + "\n"` per item, then `"\n"`;
  `BlockQuote` → `"> " + text with "\n" replaced by "\n> " + "\n>\n" +
  "> <attribution>\n\n"` (today: `:152-157`); `SceneBreak` → **zero bytes** (see
  below); `Figure` → `![<altText>](<assetPath>)\n\n<caption>\n\n` (new block, no
  current output to preserve); appendix dividers: the renderer emits `"\n---\n\n"`
  before the first appendix `SectionHeading` and before the footer (today:
  `:121,124` — the leading `\n` is part of the divider, reproduce it exactly);
  footer (when non-null): `"*Exported <yyyy-MM-dd HH:mm UTC> · Confidence tags:
  <…> · Era range: <…> · Pseudonyms: <applied|off>*\n"` with the UTC timestamp
  format from `MemoirExporter.kt:71` (`DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm
  'UTC'")`, `Locale.ROOT`).
- `render(manuscript, exportedAt)` = `renderTo(StringBuilder)` + `trimEnd() + "\n"`
  (today: `:75-81`).
- Run serialisation wraps runs in the same delimiters the current code uses (`**`
  bold, `*` italic, backtick code) with **no additional escaping** — byte-identical
  to the current concatenation for every input, including pathological ones, because
  it performs the same concatenation. (Escaping lives in the parser, on the way in.)
- **`SceneBreak` renders as zero bytes in Markdown.** Today there is no separator
  between scenes — the blank line after each paragraph *is* the separation — so any
  visible rendering (`* * *`, `---`) would break the byte-identical gate. The break
  is typographic information for P7/P8/P9, invisible in Markdown. If Glenn wants a
  visible scene break in Markdown exports, that is a deliberate product decision
  (and a golden-fixture change), not part of P6 — flag it in the P6 PR body and do
  not implement it here.

## Fan-out contract (R-12, enforced here)

1. `PdfMemoirExporter`, `EpubMemoirExporter`, `DocxMemoirExporter` (P7/P8/P9)
   constructors take `Manuscript`, never `String`. They never call
   `MemoirExporter.export()` / `exportTo()`.
2. A test asserts (1): a source-level or behavioural test that no exporter in
   `editor/` calls `MemoirExporter.export` — e.g. a test that builds each exporter
   from a `Manuscript` whose source `VaultSnapshot` strings contain a sentinel that
   must not appear in output, plus a code-review checklist item in each exporter PR.
3. Documented exportable-vs-vault-only split (audit R-12 plan): audio paths
   (`Utterance.audioPath`, `Models.kt:18`), mention years/ages, entity relationships
   and `notesMd`, session presets, and `sourceUtteranceIds` linkage stay vault-only
   unless R-08/R-03 extend the AST. The Markdown export documents this by its
   footer aggregates (confidence tags, era range) — the round-trip honesty test from
   the audit (export Markdown, assert per-utterance audio paths and open loops are
   absent by design when their toggles are off) lives in the golden test file; add
   it in the P6 PR if not already present.

## Acceptance criteria + tests (audit plan, expanded)

1. **Golden AST fixture test** (`editor/ManuscriptBuilderTest.kt`, new): build the
   same fixed `VaultSnapshot` the golden test uses (`MemoirExporterGoldenTest.kt:27`
   `goldenSnapshot()` — reuse it, do not fork a second fixture) and assert the exact
   `DocBlock` sequence: heading numbers/anchors, `BlockQuote` count and attributions,
   `SceneBreak` positions, paragraph styles, run boundaries.
2. **Byte-identical regression gate** (`editor/MarkdownRendererTest.kt`, new, or
   extended golden test): for the golden, pseudonym-on, and empty-vault snapshots,
   `MarkdownRenderer.render(ManuscriptBuilder.build(snapshot, request), exportedAt =
   0L)` equals the checked-in fixtures (`memoir-golden.md`,
   `memoir-golden-pseudonyms.md`, empty-vault case) byte-for-byte, and equals
   `MemoirExporter.export(snapshot, request, exportedAt = 0L)` for the same inputs.
   Existing `MemoirExporterTest` stays green byte-for-byte.
3. **Parser unit tests** (`editor/InlineParserTest.kt`, new): nested runs
   (`**bold *and italic* inside**`, `*italic **and bold** inside*`), adjacent runs,
   unmatched `*` left literal, escaped literals (`\*`, `` \` ``), code spans opaque
   (`` `a *b* c` `` is one code run), `**Years:**`-style exporter-added markup never
   double-parsed (a scene with years renders exactly; the Years paragraph holds
   constructed runs), pseudonym-substituted names inside bold runs survive.
4. **Streaming preserved:** `MemoirExporterStreamingTest` stays green; the renderer
   writes to `Appendable` and `writeExportStreaming` output stays byte-identical to
   `writeExport` for the same input.
5. **Scope/anchor tests:** single-chapter export omits the `ChapterHeading` and the
   unbound section; unbound scenes appear exactly once on full export; pseudonym
   on/off exports produce identical anchors; duplicate chapter titles produce
   distinct anchors (the P10 tests reuse these — the builder establishes them here).
6. **Non-leakage preserved:** `nonLeakageCoversEveryRenderedField`
   (`MemoirExporterGoldenTest.kt:151`) stays green — substitution still runs before
   parsing, on every rendered field.

### Exact file sites (main `13e67e9`)

- `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt:20-66`
  (substitutor), `:71` (timestamp format), `:75-87` (`export`), `:87-125`
  (`exportTo`), `:127-175` (append helpers — to be deleted), `:197-232`
  (trailing-newline trimming — kept as-is).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Models.kt:17-25`
  (`Utterance`/`Chapter`/`Scene`), `:62-66` (`MemoirExportRequest`), `:72-80`
  (`VaultSnapshot`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MemoirDatabase.kt:359-360`
  (`snapshot()`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/MemoirStudio.kt:470-514`
  (`writeExport` / `writeExportStreaming` — callers, unchanged).
- `android/app/src/test/kotlin/com/sovereign/memoirforge/editor/MemoirExporterGoldenTest.kt:27,78,87,96,117,151`
  (fixtures + tests the gate reuses); `android/app/src/test/resources/golden/`
  (`memoir-golden.md`, `memoir-golden-pseudonyms.md`).
- `android/app/build.gradle.kts:61-73` (no parser dependency — none is added).

### Sequencing and non-goals

- P6 lands before P7/P8/P9; nothing in P7/P8/P9 may start from the Markdown string.
- No PDF/EPUB/DOCX code in this plan (that is P7/P8/P9). No schema change, no UI
  change, no `MemoirExportRequest` change. No new dependency.
- The `Figure` type is declared but unproduced (P11). The `author`/`lang` fields are
  carried but empty/default until P10.
- The parser subset is **not** widened in this plan (no links/images — P11; no
  headings/lists in user text — out of scope; a `polishedMd` containing `#` stays a
  literal `#` inside a paragraph run, exactly as today).
