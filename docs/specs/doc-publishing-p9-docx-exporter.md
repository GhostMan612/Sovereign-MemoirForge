# Spec: doc-publishing P9 — DOCX exporter (R-11)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-11 (and R-10 for the shared sanitiser, R-07 for the inline parser),
  §5 D1, §6 plan P9. Handbook: Offline Document Publishing Masterbook, Pack 5
  (WordprocessingML rules), Pack 9 (DOCX structure tests).
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12) re-verified and expanded below.
- **Decision it waits on:** **D1 — Markdown-only vs PDF/EPUB/DOCX fan-out (Glenn's).**
  If D1 is Markdown-only, R-11 closes as "deferred by decision".
- **Requires first:** **P6** (`doc-publishing-p6-canonical-ast.md`) — the exporter
  consumes `Manuscript`, never the Markdown string (R-12 contract); the inline parser
  from P6 supplies the runs this writer serialises. The shared sanitiser
  (`XmlSanitizer.kt`) is specified in P8 and owned by whichever of P8/P9 lands first.
- **Companion specs:** P6 (prerequisite), P7/P8 (sibling exporters), P10 (page
  geometry source — `PrintPageModel`), P11 (figures — `<w:drawing>` image parts).

## Re-verification on main `13e67e9` — R-11 still open

- Zero `docx|WordprocessingML|XmlSerializer` hits in `android/`; zero hits for
  control-char stripping/sanitisation anywhere in main code.
- `editor/MemoirExporter.kt:20-66` — `PseudonymSubstitutor` is a regex over plain
  rendered text. It would corrupt XML if run after serialisation (it would rewrite
  tag contents and attribute values) — hence the sequencing constraint below, which
  the builder already satisfies (substitution happens in P6, before the AST exists).
- The `.docx` 5-part minimum (`[Content_Types].xml`, `_rels/.rels`,
  `word/_rels/document.xml.rels`, `word/styles.xml`, `word/document.xml` — verified
  correct per audit C10) is entirely absent, and beyond the package: no named styles
  (Word's Navigation Pane and auto-TOC would be empty), no `xml:space="preserve"`,
  no `<w:sectPr>` twips geometry (6×9" = 8640×12960, verified per C10), no
  `<w:pageBreakBefore/>` chapter starts (the current Markdown uses blank lines,
  which Pack 5 explicitly forbids as a substitute), and no XML 1.0 control-char
  strip (bytes 0x00–0x08, 0x0B, 0x0C, 0x0E–0x1F must go before `word/document.xml`
  is written, or Word reports "Corrupt file") — verbatim speech is user-dictated
  text and is exactly where a stray control char will come from.

## New files

All under `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/`:

| File | Contents |
|---|---|
| `DocxMemoirExporter.kt` | `DocxMemoirExporter` — `Manuscript → ByteArray` (.docx OPC ZIP) on `Dispatchers.IO` |
| `XmlSanitizer.kt` | Specified in P8; consumed here unchanged. If P9 lands before P8, this file lands here instead and P8's spec is updated to point at it. |

No new dependency — **dependency-free pure-ZIP writer, no Apache POI**. (The
handbook's "25+ MB" POI figure is plausible but unsourced per audit C10 — the
decision recorded here is "stdlib ZIP", not "POI is too big".) No schema change.

## The exporter (`DocxMemoirExporter.kt`)

```kotlin
data class DocxExport(val bytes: ByteArray)

class DocxMemoirExporter(
    private val pageModel: PrintPageModel = PrintPageModel.DEFAULT_6X9,  // P7: same table, no duplicate
) {
    fun export(manuscript: Manuscript): DocxExport
}
```

### Package (5-part minimum + 1)

Emit with `java.util.zip.ZipOutputStream` (stdlib; same buffered idiom as the
backup writer, `data/BackupRestoreManager.kt:142-146`). All parts `DEFLATED`
except nothing is `STORED` (DOCX has no `mimetype`-style first-entry rule — do not
import the EPUB rule here).

| Part | Contents |
|---|---|
| `[Content_Types].xml` | Defaults for `rels` + `xml`; overrides for `/word/document.xml`, `/word/styles.xml`, `/word/settings.xml` (and image parts when P11 lands). |
| `_rels/.rels` | Single relationship: `officeDocument` → `word/document.xml`. |
| `word/_rels/document.xml.rels` | Relationships to `styles.xml` and `settings.xml` (and image parts when P11 lands). Targets must resolve — the structure test pins this. |
| `word/styles.xml` | Named styles (below). |
| `word/settings.xml` | **6th part (see "Mirrored gutters"):** `<w:mirrorMargins/>` + `<w:zoom>` off; nothing else. The 5-part minimum is the floor, not the ceiling. |
| `word/document.xml` | The body (below). |

### Styles (`word/styles.xml`)

Define: `Normal`, `Title`, `Heading1`, `Heading2`, `Heading3`, `Quote`. (`Title`
is one style beyond the audit's five — the document has a title paragraph
(`# <title>` in Markdown) and it must be a named style, not direct formatting.
`Title` is based on `Normal`, larger, bold, centred, with page-break-after
avoidance left to the paragraph properties.)

- `Normal`: the OFL serif body face at 11 pt (named font — see "Fonts" below),
  1.35× line spacing (`<w:spacing w:line="324" w:lineRule="auto"/>` — 324 twentieths
  of a point = 1.35 × 240), first-line indent 18 pt via `<w:ind w:firstLine="360"/>`
  (360 twentieths of a point = 0.25" — hmm, P7 uses 18 pt = 360 twips; 18 pt =
  360 twentieths of a point, yes: 1 pt = 20 twips, 18 pt = 360 twips. Keep the
  numbers consistent with P7's 18 pt first-line indent.)
- `Heading1/2/3`: based on `Normal`, sans face (P10's OFL sans), bold, sizes
  16/13/11 pt respectively (the build PR pins the scale; the invariant is that
  heading size comes from the style, never from direct formatting).
- `Quote`: based on `Normal`, italic, left indent 0.5" + right indent 0.5"
  (`<w:ind w:left="720" w:right="720"/>`), matching the P7 BlockQuote geometry.
- **Every paragraph carries `w:pStyle`.** No direct-format headings, ever — that is
  Pack 5's core rule (headings must be `w:pStyle Heading1/Heading2`, not direct
  formatting), because Word's Navigation Pane and auto-TOC read styles, not runs.
  A `FIRST_LINE_NO_INDENT` paragraph is still `Normal` style with a paragraph-level
  `<w:ind w:firstLine="0"/>` override (an indent override is not a heading, and it
  is the only direct paragraph property the writer emits besides
  `pageBreakBefore` — see below).

### Body mapping (`word/document.xml`)

One `Manuscript` block → paragraphs, in order:

| AST block | DOCX |
|---|---|
| `Manuscript.title` | `Title` style paragraph, once, first. |
| `ChapterHeading` | `Heading1` paragraph, with `<w:pageBreakBefore/>` in its `<w:pPr>` (chapter starts; the Markdown blank-line substitute is forbidden by Pack 5). |
| `SectionHeading(level 2)` | `Heading2` paragraph. |
| `SectionHeading(level 3)` | `Heading3` paragraph. |
| `Paragraph(BODY)` | `Normal` paragraph. |
| `Paragraph(FIRST_LINE_NO_INDENT)` | `Normal` paragraph + `<w:ind w:firstLine="0"/>`. |
| `Paragraph(BULLET)` | `Normal` paragraph with `<w:numPr>` list numbering (a single `<w:numbering>`-free bullet list: use `<w:pStyle w:val="ListBullet"/>`? No — do not invent a `ListBullet` style dependency. Simplest correct shape: emit the literal `"- "` text run at the start of the paragraph and a hanging indent via `<w:ind w:left="360" w:hanging="360"/>`. Record this choice; a numbered-list implementation is a follow-up, not this plan.) |
| `BlockQuote` | `Quote` style paragraph(s): text as runs, then the attribution as a second `Quote` paragraph, right-aligned (`<w:jc w:val="right"/>`), italic (from the style). Multi-line quote text: one paragraph per line (a `<w:br/>` inside a `Quote` paragraph is also acceptable — the build PR picks one and pins it). |
| `SceneBreak` | `Normal` paragraph, centred (`<w:jc w:val="center"/>`), text `* * *`, with spacing before/after (one blank-line height each). Never a blank-paragraph spacer chain. |
| `Figure` | `<w:drawing>` + image part (P11). Until P11 lands, the exporter throws on `Figure` — never silently drops it (same rule as P7/P8). |
| Runs | `TextRun(bold)` → `<w:b/>`, `italic` → `<w:i/>`, `code` → `<w:rFonts w:ascii="Courier New" w:hAnsi="Courier New"/>` (see "Fonts"). Combined flags nest in one run's `<w:rPr>`. |

### Run text rules (the two details that corrupt documents if missed)

1. **`xml:space="preserve"` on every `<w:t>`.** Word silently collapses spaces
   around italic runs without it — the exact failure the audit names. Every text
   node the writer emits carries the attribute, no exceptions.
2. **Whitespace mapping inside run text:** a `\n` in run text becomes `<w:br/>`
   (Word line break — a literal newline inside `<w:t>` is normalised by the XML
   parser and must not be relied on); a `\t` becomes `<w:tab/>`; a lone `\r` is
   dropped (it only ever arrives as part of `\r\n` from verbatim speech — the
   sanitiser keeps `\r` at the sanitiser level per the shared test, and the writer
   maps `\r\n` → `<w:br/>`). The writer splits run text on these characters and
   emits alternating `<w:t>` / `<w:br/>` / `<w:tab/>` elements.
3. **Sequencing (R-11, load-bearing):** substitute → parse to AST → serialise.
   The builder already substitutes, so this writer only escapes (via
   `XmlSanitizer.sanitize()` on every text node and attribute value). The pseudonym
   regex must **never** run over emitted XML. A test pins the order (see
   acceptance #5).

### Page geometry (`<w:sectPr>`, last child of `<w:body>`)

- `<w:pgSz w:w="8640" w:h="12960"/>` for 6×9" (1440 twips per inch — verified per
  audit C10). Other trim sizes come from the same `PrintPageModel` P7 defines; do
  not duplicate the table.
- `<w:pgMar w:top="1080" w:bottom="1080" w:left="1080" w:right="1080"
  w:header="720" w:footer="720" w:gutter="…"/>` — top/bottom/left/right are the
  0.75" (54 pt) margins; `w:gutter` is the inside gutter from `PrintPageModel`'s
  KDP-verified table (same verify-first rule as P7 — the live KDP margins page is
  the source of truth, not the handbook's breakpoints).
- **Mirrored gutters:** `<w:mirrorMargins/>` in `word/settings.xml` (the 6th part)
  makes Word treat `left`/`right` as outside/inside per page parity. Without it,
  `w:gutter` alone does not mirror. Include `settings.xml` from day one — it is
  one small part and the mirror behaviour is a Pack 6 requirement, not an optional.
- Footer page numbers: Word computes these from a field, not from literal text —
  the writer emits a `<w:ftr>` part? No. Footer page numbers in DOCX require a
  footer part (`word/footer1.xml`) + a `<w:footerReference>` in `sectPr` + a
  `PAGE` field. That is a 7th/8th part and field-code work. **Scope decision
  (recorded):** P9 v1 omits the footer page-number part. Rationale: the audit's
  P9 plan does not list page numbers (they are a P7/PDF requirement); Word
  auto-numbers in the status bar, and a reader can insert page numbers in one
  click. If Glenn wants Word-native page numbers, that is a follow-up part
  (`footer1.xml` + `PAGE` field), not this plan — flag it in the P9 PR body, do
  not build it here. (Do not fake it with literal numbers — literal numbers would
  be wrong on every page after an edit.)

### Fonts

DOCX font embedding is **out of scope** for P9 (embedding a subset into a DOCX
font table is a separate work item; the audit does not require it). Named fonts
only: body runs name the P10 OFL serif by family name, headings name the P10 OFL
sans, code runs name `Courier New`. If the reader lacks the OFL faces, Word
substitutes — the document stays readable and the styles stay correct. Record the
no-embedding scope in the P9 PR body so it is not mistaken for an oversight.

## Wiring (UI + request — same pattern as P7/P8)

- `MemoirExportRequest.format` (`ExportFormat` enum, default `MARKDOWN`) is added
  by whichever of P7/P8/P9 lands first; P9 adds the `DOCX` branch only.
- `MainActivity.kt:74-87` branches the `CreateDocument` MIME
  (`"application/vnd.openxmlformats-officedocument.wordprocessingml.document"`)
  and the suggested filename (`"memoirforge-export.docx"`).
- `ui/MemoirViewModel.kt:169-190` (`export()`) branches on `request.format` inside
  the same `run {}` block, so under P3 Shape A the DOCX export inherits the
  orb-gate exemption automatically (same entry point — do not re-decide it here).
- The staged write path (`MemoirStudio.writeExport`, `:470-491`) is format-agnostic:
  DOCX bytes are staged, `fsync`'d, and SHA-256-verified exactly like Markdown.

## Acceptance criteria + tests (audit plan, expanded)

1. **ZIP-structure test** (`editor/DocxMemoirExporterTest.kt`, new): the golden
   fixture manuscript produces a ZIP containing all six parts
   (`[Content_Types].xml`, `_rels/.rels`, `word/_rels/document.xml.rels`,
   `word/styles.xml`, `word/settings.xml`, `word/document.xml`); every
   relationship target in both `.rels` files resolves to an emitted part; every
   `Content_Types` override resolves.
2. **Styles test:** every heading paragraph in `word/document.xml` has
   `w:pStyle` (`Heading1`/`Heading2`/`Heading3`/`Title`) and no direct-format
   heading exists (assert no `<w:b/>`, `<w:i/>`, or `<w:sz/>` inside any heading
   paragraph's run properties); every paragraph in the document carries a
   `w:pStyle`.
3. **Whitespace test:** an italic run with leading/trailing space round-trips —
   assert `xml:space="preserve"` is present on every `<w:t>` and the spaces
   survive verbatim in the text nodes.
4. **Control-char test:** verbatim text containing 0x00–0x1F is stripped (assert
   no forbidden byte survives in any part), tab/LF/CR are kept at the sanitiser
   level and mapped to `<w:tab/>`/`<w:br/>` at the writer level. The sanitiser
   half is the shared `XmlSanitizerTest` (P8); the writer-mapping half lives here.
5. **Substitution-order test:** a fixture whose pseudonym, if substituted after
   serialisation, would corrupt a tag (e.g. an entity whose real name appears
   inside an attribute value's text) exports with intact XML and substituted
   visible text — proving substitution ran before serialisation. (The builder
   guarantees this structurally; the test pins it.)
6. **Geometry test:** `<w:sectPr>` asserts `pgSz` 8640×12960 for 6×9", `pgMar`
   1080/1080/1080/1080, and `w:gutter` equal to `PrintPageModel`'s value for the
   golden fixture's page count; `settings.xml` contains `<w:mirrorMargins/>`;
   every `ChapterHeading` paragraph carries `<w:pageBreakBefore/>`.
7. **LibreOffice-open smoke in CI if available:** if `soffice` exists on the CI
   runner, open the golden DOCX headless (`soffice --headless --convert-to pdf`)
   and assert exit 0. If it is not available, the JVM structural tests above are
   the gate and the PR body records that the smoke test was not run. Do not block
   the PR on installing LibreOffice.
8. **Existing tests stay green:** golden Markdown fixture, streaming test, and the
   full `testDebugUnitTest` suite.

### Exact file sites (main `13e67e9`)

- `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt:20-66`
  (substitutor — the sequencing constraint's origin), `:75-87` (String-only export
  — replaced as a source, not a dependency).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/MemoirStudio.kt:470-491`
  (`writeExport` staging — format-agnostic, reused).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/MemoirViewModel.kt:169-190`
  (`export()` — format branch lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/ManuscriptScreen.kt:317-324`
  (export button — format selector lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/MainActivity.kt:74-87`
  (SAF picker — MIME/filename branch lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Models.kt:62-66`
  (`MemoirExportRequest` — `format` field lands here, if P7/P8 has not already added it).
- `docs/handbooks/offline_document_publishing_complete_masterbook_3_h06h.pdf`,
  Pack 5 (WordprocessingML rules) and Pack 9 (DOCX structure tests).

### Non-goals

- No PDF/EPUB code (P7/P8). No font embedding in DOCX (flagged above). No
  Word-native footer page numbers in v1 (flagged above). No tracked changes,
  comments, or footnotes (the AST has no such blocks; a footnote/endnote design
  is a separate plan, not this one). No `ListBullet` numbering part (literal
  `"- "` + hanging indent, flagged above).
