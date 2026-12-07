# Spec: doc-publishing P7 — PDF exporter (R-02)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-02 (and R-03 for `/Author`, R-13 for front-matter pagination, R-15 for fonts),
  §5 D1/D8, §6 plan P7. Handbook: Offline Document Publishing Masterbook, Pack 6
  (trim/bleed/spine), Pack 7 (fonts/300 DPI), Pack 8 (front matter), §4 (PDF loop).
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12) re-verified and expanded below.
- **Decision it waits on:** **D1 — Markdown-only vs PDF/EPUB/DOCX fan-out (Glenn's).**
  If D1 is Markdown-only, R-02 closes as "deferred by decision". The print half of
  P7 (spine math, KDP/Ingram geometry) additionally waits on **D8** — but the PDF
  exporter itself is useful without print (screen-readable, archivable PDF), so if
  D1 is yes and D8 is no, build the exporter with the spine calculator included
  (it is pure math, no print commitment) and treat the KDP/Ingram cover workflow as
  out of scope. Do not build before D1.
- **Requires first:** **P6** (`doc-publishing-p6-canonical-ast.md`) — the exporter
  consumes `Manuscript`, never the Markdown string (R-12 contract). **P10's font half**
  (`doc-publishing-p10-book-identity.md` §fonts) — the paginator's line metrics
  depend on the chosen face (audit R-15: the font decision must precede the PDF, not
  follow it). Sequencing: land P10's font bundling + `PrintTypography.kt` before P7,
  or land them together; the golden pagination test is baselined against the OFL
  serif, not a system face.
- **Companion specs:** P6 (prerequisite), P8, P9 (sibling exporters), P10 (identity,
  front matter, cover, fonts), P11 (figures — the PDF draws `Figure` blocks once P11
  lands; until then the exporter asserts on encountering one, never silently drops it).

## Re-verification on main `13e67e9` — R-02 still open

- Zero `PdfDocument|StaticLayout|PrintManager|PdfRenderer` hits in `android/` (the
  only `java.util.zip` user is the backup writer,
  `data/BackupRestoreManager.kt:142-146` — no PDF code reuses it).
- `editor/MemoirExporter.kt:75` — `export()` returns a `String`;
  `core/MemoirStudio.kt:470-491` passes that `String` to a writer lambda; no
  `432|648|pageCount|PageInfo` anywhere in main code.
- Only export is Markdown: `ui/MemoirViewModel.kt:169-190` writes UTF-8 bytes to the
  SAF stream; `MainActivity.kt:75` (`CreateDocument("text/markdown")`,
  `launch("memoirforge-export.md")`).
- **No API barrier (verified):** `PdfDocument` is API 19+,
  `StaticLayout.Builder` is API 23+, app is `minSdk 26` / `compileSdk 35`
  (`android/app/build.gradle.kts:16,22-23`). The handbook's "(API 35–36)" label is
  framing, not a requirement.
- **No export font is selected either** (R-15, still open): no `res/font/` directory,
  `assets/` holds only `lexical_seed.db` — see P10 §fonts.
- **No trim size, bleed, or gutter is chosen anywhere**; no page count exists, so
  Pack 6's "lock page count before cover math" cannot be satisfied and spine math
  (pages × caliper) is uncomputable today. That is exactly what this plan builds.

## New files

All under `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/`:

| File | Contents |
|---|---|
| `PdfMemoirExporter.kt` | `PdfMemoirExporter` — `Manuscript → PdfExport(bytes, pageCount)` on `Dispatchers.IO`; per-block layout; the `/Info` + outline post-pass (below) |
| `PrintPageModel.kt` | Trim-size enum (default 6×9"), margin/gutter table keyed by page count, page geometry (points) |
| `CoverCalculator.kt` | `kdp_cover_inches()` + spine-text eligibility (KDP/Ingram) |
| `PrintTypography.kt` | Specified in P10 §fonts; consumed here — see "Fonts" below. If P10 has not landed, this file lands with P7 using P10's named OFL candidates, and P10's font half closes as satisfied-by-P7 for the bundling part. Do not duplicate the file. |

No new dependency. No schema change.

## The exporter (`PdfMemoirExporter.kt`)

```kotlin
data class PdfExport(val bytes: ByteArray, val pageCount: Int)

class PdfMemoirExporter(
    private val fonts: PrintTypography,   // P10: OFL serif/sans + type scale
    private val pageModel: PrintPageModel = PrintPageModel.DEFAULT_6X9,
) {
    /** Renders the whole manuscript. Runs on Dispatchers.IO (caller enforces). */
    fun export(manuscript: Manuscript): PdfExport
}
```

### Layout — two layers (testability is a design requirement)

1. **Pure layout layer (JVM-testable, no `android.graphics`).**
   `internal fun paginate(manuscript: Manuscript, metrics: FontMetrics): List<Page>` —
   given blocks and font metrics (line height, per-run widths from the chosen
   typeface), assigns blocks to pages. All pagination rules live here so they are
   unit-testable on the JVM without Robolectric or a device:
   - Page geometry from `PrintPageModel` (below): 6×9" = **432×648 pt**, margins
     **54 pt** (0.75"), `StaticLayout` line spacing **1.35×** (handbook §4 loop,
     verified in the masterbook source: `Triple(432, 648, 54)`, `.setLineSpacing(0f,
     1.35f)`).
   - **Heading lookahead:** a heading (`ChapterHeading`, `SectionHeading` level 2/3)
     is never the last line of a page — if it does not fit with at least two lines
     of the following paragraph, it moves to the next page.
   - **Widow/orphan control:** at least 2 lines of a paragraph stay together at a
     page top/bottom (no single-line orphans).
   - **`SceneBreak`:** vertical space (one blank line height) plus a centred ornament
     (`* * *` in the chosen serif, or a rule — the build PR picks one and pins it in
     the golden test; never a `<br><br>`-style spacer block in the AST — the block
     itself is the break).
   - **`BlockQuote`:** indented (left +36 pt, right +36 pt from the text column) and
     italic, attribution line right-aligned in small italic.
   - **`Paragraph`:** first-line indent (18 pt) except `FIRST_LINE_NO_INDENT`
     (first paragraph after a heading); `BULLET` items keep their `- ` marker with a
     hanging indent.
   - **`Figure` (P11):** until P11 lands, encountering a `Figure` block throws a
     clear error (`error("Figure export needs P11")`) — never silently dropped. Once
     P11 lands, the block is drawn as a scaled `Bitmap` at 300 DPI (see P11 §DPI).
   - **Chapter starts:** a `ChapterHeading` starts a new page (Pack 8 recto rule —
     see "Front matter and recto" below). A chapter never starts mid-page.
2. **Writer layer (thin, `android.graphics.pdf.PdfDocument`).**
   For each laid-out `Page`, `PdfDocument.PageInfo.Builder(432, 648,
   pageNumber).create()`, draw with `StaticLayout` per text block,
   `finishPage()` before the next page, `close()` in `finally` (handbook §4 loop).
   Footer: page number centred at the bottom margin on every content page
   (front-matter pages use Roman numerals — see below); running header is **not**
   in scope (no header rule in the audit; do not invent one — flag it as a
   follow-up if Glenn wants it).
   - **Mirrored gutters:** odd (recto) pages carry the inside margin on the left,
     even (verso) pages on the right, per the `PrintPageModel` gutter table.
     (The text column width is page width minus outside margin minus inside
     gutter; the writer, not the layout layer, applies the mirror — the layout
     layer works in column coordinates.)

### The `/Info` + outline post-pass (required, not optional)

`android.graphics.pdf.PdfDocument` exposes **no document-info API** (no `/Title` or
`/Author` setter) and **no outline/bookmark API**. The exporter therefore cannot
produce either through the framework writer. Implement a post-pass over the
generated bytes (same file, private function `injectInfoAndOutline(pdfBytes,
manuscript, chapterFirstPages): ByteArray`):

- Parse the xref table, append an `/Info` dict (`/Title` from `Manuscript.title`,
  `/Author` from `Manuscript.author` — omitted while empty, i.e. until P10 lands;
  `/Creator` = `"Sovereign MemoirForge"`, `/Producer` likewise), append an
  `/Outlines` tree with one entry per chapter (title + destination = the chapter's
  first page), rewrite the xref + trailer. Keep the post-pass dependency-free
  (byte-level PDF editing, stdlib only).
- **Verify the post-pass in CI with pypdf** (handbook Pack 9 names pypdf for the
  font audit; extend the same check): a test generates the golden PDF and asserts
  `pypdf` reads `/Title`, `/Author`, and the outline entries. If the repo has no
  pypdf step, add one to the existing `verify` job alongside the font audit (P10).
- **Risk flag (do not hide this):** byte-level xref surgery is the riskiest part of
  P7. If the post-pass proves too fragile in testing, ship P7 **without** outline
  (recorded as a known gap in the PR body) but **with** `/Info` — `/Info` is a
  single-dict append and strictly simpler. Outline is a Pack 8 nicety, not a blocker
  for print; a broken outline is worse than none.
- **Writer-layer test strategy:** the repo's CI (`ci.yml:43`) runs
  `testDebugUnitTest` only — no instrumentation job. `PdfDocument` cannot run on
  plain JVM tests, so add **Robolectric** as a `testImplementation` dependency
  (version per the repo's BOM practice at build time) for the writer-layer tests,
  keeping the pure layout layer on plain JVM tests. Alternative (recorded, not
  recommended): cover the writer only with an instrumented test — that needs a new
  CI job and a device/emulator, which this repo does not have for MemoirForge.

### Front matter and recto (shared with P10)

The paginator implements the **mechanics**; P10 supplies the **content**:

- Front-matter blocks (half-title, title page, copyright/verso, dedication, TOC —
  P10) are paginated first, numbered in **Roman numerals** (i, ii, …), and do **not**
  count toward the Arabic page count that drives spine math — but blank recto/verso
  filler pages **do** count toward the physical page count passed to
  `CoverCalculator` (handbook Pack 6: "finalize the interior PDF page count
  (including blank recto/verso pages) before generating the wrap-around cover").
- Chapter 1 restarts at **Arabic 1 on a right-hand (recto, odd) page**; the paginator
  inserts a blank verso page when a chapter would otherwise start even (recto
  enforcement). `PdfExport.pageCount` is the **physical** page count (all pages
  including front matter and blanks) — that is the number spine math needs.
- If P10 has not landed, the paginator runs with zero front-matter pages and
  Chapter 1 starts on Arabic p.1 (odd by construction) — no behaviour change for
  the no-front-matter case, and the mechanics are already tested by the
  chapter-start parity test (below).

### Fonts

Consumed from `PrintTypography.kt` (P10 §fonts): one OFL serif (body, 11 pt,
1.35× leading per Pack 6's 6×9" row) + one OFL sans (headings/UI-adjacent use —
  the exact heading face is P10's call), **100% K black** body text (Pack 7),
  subsets embedded (verified by the P10 CI font audit asserting zero unembedded
  fonts on the golden fixture). The paginator's `FontMetrics` come from the
  embedded faces, never from a system font — system Roboto is unembeddable,
  unlicensed-for-print, and absent on a print RIP. If the font files are absent,
  the exporter fails fast with a clear error (contract test, same style as
  `ProjectContractTest.assetManifestReferencesOnlyShippedAssets`).

## Page model (`PrintPageModel.kt`)

```kotlin
enum class TrimSize(val widthPt: Int, val heightPt: Int, val widthIn: Double, val heightIn: Double) {
    SIX_BY_NINE(432, 648, 6.0, 9.0),
    FIVE_HALF_BY_EIGHT_HALF(396, 612, 5.5, 8.5),
    EIGHT_HALF_BY_ELEVEN(612, 792, 8.5, 11.0),
    A4(595, 842, 8.27, 11.69),
}

data class PrintPageModel(
    val trim: TrimSize = TrimSize.SIX_BY_NINE,
    val outsideMarginPt: Int = 54,          // 0.75"
    val topMarginPt: Int = 54,
    val bottomMarginPt: Int = 54,
    /** Inside (gutter) margin in points, keyed by physical page count — VERIFY FIRST, see below. */
    val gutterForPageCount: (Int) -> Int,
) { companion object { val DEFAULT_6X9: PrintPageModel } }
```

- **Verify-against-live-KDP first (mandatory, audit C3):** the handbook's gutter
  breakpoints (6×9": 0.500" for 151–300 pp → 0.750" for 500+ pp, from the Pack 6
  trim table) are the **starting shape only — do not copy them verbatim**. Before
  locking the table, the builder checks the live KDP paperback manuscript margins
  page and records the verification (date + the values found) in the PR body. If
  the live page disagrees with the handbook, the live page wins and the handbook
  divergence is noted in the spec file. The same rule applies to the spine calipers
  below. This is a build gate, not a nicety: wrong gutters are unprintable books.
- Bleed is **0.125"** on outer/top/bottom (never the inside gutter), applied only
  when an image or colour bar touches the page edge (Pack 6). Text-only interiors
  (the current memoir shape) need no bleed; the model carries the constant so the
  cover calculator and P11 can use it.

## Cover calculator (`CoverCalculator.kt`)

```kotlin
object CoverCalculator {
    /** Mirrors the handbook's kdp_cover_inches(): full wrap width/height in inches. */
    fun kdpCoverInches(trimWIn: Double, trimHIn: Double, pages: Int, stock: PaperStock): CoverSize
    /** Spine width in inches for a page count and stock. */
    fun spineInches(pages: Int, stock: PaperStock): Double
    /** Whether spine text is permitted (KDP ≥ 79–80 pp, Ingram ≥ 48 pp). */
    fun spineTextAllowed(pages: Int, vendor: PrintVendor): Boolean
}

enum class PaperStock(val caliperIn: Double) {
    KDP_WHITE(0.002252), KDP_CREAM(0.002500), KDP_PREMIUM_COLOR(0.002347),
    STANDARD_COLOR(0.002252), GROUNDWOOD(0.00235),
}
data class CoverSize(val spineIn: Double, val fullWidthIn: Double, val fullHeightIn: Double)
```

- Calipers: the handbook's `CALIPER_IN` dict gives `kdp_white 0.002252`,
  `kdp_cream 0.002500`, `kdp_premium_color 0.002347` (verified from the masterbook
  source). The audit's R-02 plan adds the **two omitted calipers** — standard color
  `0.002252"` and groundwood `0.00235"` — bringing the table to **five stocks**
  (hence the five-stock table test below). Verify all five against the live
  KDP/Ingram caliper pages before locking, same rule as the gutter table.
  (Note: standard color and KDP white share `0.002252` — that is what the audit
  states; keep both keys, they are distinct vendor stocks.)
- Formula (handbook): `spine = pages × caliper`; `full_w = 2 × (bleed + trim_w) +
  spine`; `full_h = trim_h + 2 × bleed`; `bleed = 0.125"`. Round to 3 decimals, as
  the handbook does.
- Spine text: KDP allows spine text at **≥ 79–80 pp**, Ingram at **≥ 48 pp**
  (handbook Pack 6). `spineTextAllowed` encodes those thresholds; the 0.0625"
  spine-text safety margin belongs to `CoverExporter.kt` (P10), not here.
- **Never reuse a KDP wrap cover PDF on IngramSpark** (different calipers — Pack 6).
  The calculator takes the vendor/stock explicitly; there is no default-vendor
  silent choice.

## Wiring (UI + request — the part the audit leaves to the build)

- `MemoirExportRequest` (`data/Models.kt:62-66`) gains `format: ExportFormat =
  ExportFormat.MARKDOWN` (`enum class ExportFormat { MARKDOWN, PDF, EPUB, DOCX }`,
  default `MARKDOWN` so every existing caller and test is unchanged). The three
  format values beyond `MARKDOWN` are consumed by P7/P8/P9 respectively; P7 adds
  the enum + the `PDF` branch only.
- `ui/ManuscriptScreen.kt:317-324` gains a format selector (UI detail left to the
  build PR, with the requirement that the picker MIME and filename extension match
  the format); `MainActivity.kt:74-87` branches the `CreateDocument` MIME
  (`"application/pdf"` for PDF) and the suggested filename (`"memoirforge-export.pdf"`).
- `ui/MemoirViewModel.kt:169-190` (`export()`) branches on `request.format` inside
  the same `run {}` block, so under P3 Shape A the PDF export inherits the orb-gate
  exemption automatically (same entry point — do not re-decide it here). The staged
  write path (`MemoirStudio.writeExport`, `:470-491`) is format-agnostic: the PDF
  bytes are staged, `fsync`'d, and SHA-256-verified exactly like Markdown.
- `core/MemoirStudio.kt` gains a `writePdfExport`-style path only if the PDF render
  needs different staging (it does not — bytes are bytes); prefer reusing
  `writeExport` with a `render: (MemoirExportRequest) -> ByteArray` parameterisation,
  or a thin wrapper that builds the `Manuscript` and renders it. The build PR picks
  the smaller diff and says so in its body.

## Acceptance criteria + tests (audit plan, expanded)

1. **Golden-manuscript pagination test** (`editor/PdfMemoirExporterTest.kt`, new):
   render the golden fixture manuscript (P6's `ManuscriptBuilder` over
   `MemoirExporterGoldenTest.goldenSnapshot()`) and assert the **exact page count**.
   The expected count is determined at build time against the OFL serif at 11 pt /
   1.35× and pinned in the test — the spec cannot state the number now (it depends
   on font metrics); the PR body records the measured count and the font files it
   was measured against. A count change without a font or fixture change fails.
2. **Spine-width table test** (`editor/CoverCalculatorTest.kt`, new): all **five**
   stocks × 80/150/300/500 pp, asserting `spineInches` and `kdpCoverInches` against
   hand-computed values (pages × caliper; `2 × (0.125 + trim) + spine`).
3. **Spine-text eligibility boundary tests:** KDP boundary at 79/80 pp
   (`spineTextAllowed(79, KDP) == false`, `(80, KDP) == true`) and Ingram boundary
   at 47/48 pp. Vendor is an explicit parameter — no silent default.
4. **No heading as the last line of a page** (pure layout layer test): a fixture
   with a heading placed so it would land last on a page asserts the heading moves
   to the next page with at least two following lines.
5. **Widow/orphan test:** a paragraph split across pages keeps ≥ 2 lines on each side.
6. **Chapter-start test:** every `ChapterHeading` starts a new page; Chapter 1 starts
   on Arabic p.1 recto; a chapter that would start even is pushed to the next odd
   page with a blank verso inserted (physical page count includes the blank).
7. **Outline + `/Info` test:** the post-pass output, read back with pypdf in CI,
   has `/Title` = manuscript title, `/Author` = author (omitted while empty), and
   one outline entry per chapter pointing at the chapter's first page. JVM-side,
   assert the `/Info` dict bytes and the `/Outlines` tree are present.
8. **Font audit:** the P10 CI font audit (zero unembedded fonts on the golden
   fixture) covers the PDF produced here — the P7 PR runs it against its own
   golden PDF and does not duplicate the check.
9. **Existing tests stay green:** golden Markdown fixture, streaming test, and the
   full `testDebugUnitTest` suite. The PDF path adds no Markdown regression by
   construction (separate renderer, shared `Manuscript` only).

### Exact file sites (main `13e67e9`)

- `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt:75-87`
  (String-only export — replaced as a source, not a dependency), `:87-125`
  (`exportTo` — the staging contract P7 reuses).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/MemoirStudio.kt:470-491`
  (`writeExport` staging), `:497-514` (`writeExportStreaming` — PDF does not need a
  streaming twin; pages are rendered one at a time and the document is bounded by
  the page count, not held as one string).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/MemoirViewModel.kt:169-190`
  (`export()` — format branch lands here), `:196-215` (`exportBackup` — untouched).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/ManuscriptScreen.kt:317-324`
  (export button — format selector lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/MainActivity.kt:74-87`
  (SAF picker — MIME/filename branch lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Models.kt:62-66`
  (`MemoirExportRequest` — `format` field lands here).
- `android/app/build.gradle.kts:16,22-23` (`compileSdk 35`, `minSdk 26` — no API
  barrier); `:61-73` (dependencies — Robolectric is the only addition, test scope).
- `docs/handbooks/offline_document_publishing_complete_masterbook_3_h06h.pdf`,
  Pack 6 (trim/spine/gutter tables, `kdp_cover_inches`) and §4 (PDF loop:
  432×648, margin 54, 1.35×).

### Non-goals

- No EPUB/DOCX code (P8/P9). No cover PDF (P10 `CoverExporter.kt` consumes
  `pageCount` from here). No running headers (flag as follow-up). No PDF/A story
  yet (vacuous until a PDF exists; P10's font audit is the first archival step —
  do not promise PDF/A in P7).
- No print-vendor integration (no KDP/Ingram upload, no ISBN barcode rendering —
  P10). The spine math is pure computation; using it to order a print is Glenn's
  D8 call, not this plan's.
