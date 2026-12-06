# Spec: doc-publishing P3 — orb-gate shapes for export (R-05), plus P6–P11 stubs

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §6 plans P3, P6–P11; findings R-05 (P3), R-01/R-07/R-09 (P6), R-02 (P7),
  R-10 (P8), R-11 (P9), R-03/R-13/R-14/R-15 (P10), R-08/R-22 (P11).
- **Base verified:** main `2841657` (code identical to the audit base for every file cited).

## Correction this spec records

WO-006 did **not** close R-05. Verified in code at this base: `ui/MemoirViewModel.kt:83-91`
consumes every command unconditionally and executes it only `if (orb == OrbState.IDLE)`
(`:85`); otherwise the command is dropped with only a busy hint, no error, no retry.
`MemoirViewModel.export()` (`:104-115`) goes through `run {}` (`:99`), so the reachable
sequence is still: user taps "Choose file and export Markdown"
(`ui/ManuscriptScreen.kt:320-321`, gated only on `!state.loading`) → picks a destination
in the SAF picker → `MainActivity.kt:77-78` clears `hasPendingExport` and calls
`model.export(request, uri)` → the command is silently swallowed if the orb is not IDLE →
no file is created, no error banner appears, and there is nothing to retry. R-04
(non-atomic SAF write) is likewise still open and is being built separately
(PR #11, plan P2); the orb-gate decision below is independent of the write mechanics.

## P3 — orb-gate exemption for export (R-05)

### The decision (Glenn's — do not build either shape without his call)

**Shape A (recommended by the audit): exempt export from the orb gate.**
Export touches only `memoir.snapshot()` (`core/MemoirStudio.kt:246-250`) and holds no
orb state, so it need not be orb-gated at all. Split the command channel into
orb-gated vs. ungated commands, or exempt `writeExport` specifically: in
`ui/MemoirViewModel.kt`, the `for (command in commands)` loop (`:83-91`) executes
export commands unconditionally (still on `Dispatchers.IO`, still through
`MemoirStudio.operation`, still surfacing errors in `state.error`), while every other
`run {}` command keeps the current IDLE-only behaviour. The export button in
`ui/ManuscriptScreen.kt:320-321` is unchanged.

**Shape B: disable the export button while the orb is busy.**
In `ui/ManuscriptScreen.kt:320`, change `enabled = !state.loading` to also require the
orb to be IDLE (the screen already receives `state: StudioState`, whose `orb` field is
kept in sync with the voice controller by `MemoirViewModel.kt:78-82`), with a caption
explaining why it is disabled ("Voice Orb is busy — tap Stop to interrupt", reusing
`CommandGate.busyHint`, `MemoirViewModel.kt:150-152`). No `MemoirViewModel.kt` change.
This is a one-line-class change, but it leaves the silent-drop hazard in place for
every other `run {}` command — a dropped `importModel`, `distill`, or `submit` still
vanishes with only a snackbar hint.

### Acceptance criteria (either shape)

1. With the orb in `SPEAKING` (or any non-IDLE state), tapping export after picking a
   destination either (A) writes the file and shows the "Exported …" reply, or
   (B) the button is disabled with a visible reason and no SAF picker opens.
2. A dropped command never vanishes silently: any command that is not executed
   surfaces an error in `state.error` (or, for shape B, is uninvocable by construction).
3. No other `run {}` command changes behaviour under the chosen shape (shape A: only
   export is exempted; shape B: only the export button gains gating).
4. Tests: a ViewModel test driving `export()` while the orb is `SPEAKING` asserting
   the write still happens (shape A) or the button is disabled with a reason
   (shape B); a regression test that a dropped command surfaces an error instead
   of vanishing.

### Exact file sites

- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/MemoirViewModel.kt:83-91`
  (command loop + IDLE gate), `:99` (`run`), `:104-115` (`export`),
  `:150-152` (`CommandGate.busyHint`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/ManuscriptScreen.kt:317-321`
  (export request construction + button).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/MainActivity.kt:55-60`
  (pending-export `rememberSaveable` fields), `:67-79` (SAF picker + pending consumption).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/MemoirStudio.kt:246-250`
  (`writeExport` — read-only against `memoir.snapshot()`).

## P6 — canonical AST + builder (R-01, R-07, R-09) — gated on D1

One paragraph: introduce `editor/CanonicalAst.kt` (`sealed interface DocBlock` with
`ChapterHeading(number, title, anchorId)`, `Paragraph(runs, style)`, `BlockQuote(text,
attribution)`, `Figure(assetPath, caption, altText)`, `SceneBreak`; `TextRun`;
`ParaStyle`; `Manuscript(title, author, lang, blocks)`) and
`editor/ManuscriptBuilder.kt` (`VaultSnapshot + MemoirExportRequest → Manuscript`,
respecting `chapterId` scope and unbound-scenes-only-on-full-export, chapter number =
`orderIndex` position, `anchorId` = slug of `chapter-<id>`), including the small
dependency-free inline parser for an explicit subset (`**bold**`, `*italic*`,
`` `code` ``, escaped literals) applied after pseudonym substitution, the appendix
sources mapped to `BlockQuote`, and `SceneBreak` inserted between consecutive scenes.
Re-express the Markdown renderer as one `Manuscript → String` renderer keeping current
output byte-identical as the regression gate (the P1 golden fixture is the gate).
Acceptance: golden-fixture unit test asserting the exact `DocBlock` sequence;
existing `MemoirExporterTest` stays green byte-for-byte; parser tests for
nested/adjacent runs, unmatched `*` left literal, and pseudonym-substituted names
inside bold runs.

## P7 — PDF exporter (R-02, PDF half) — gated on D1

One paragraph: new `editor/PdfMemoirExporter.kt` (`Manuscript → (bytes, pageCount)` on
`Dispatchers.IO`, handbook §4 loop: 6×9" / 432×648 pt, 54 pt margins, `StaticLayout`
line spacing 1.35×, `finishPage()` before the next page, `close()` in `finally`),
per-block layout (heading lookahead, `SceneBreak` as vertical space/ornament,
`BlockQuote` indented + italic), odd/even mirrored gutters, footer page numbers, PDF
outline entries per chapter, `/Title`/`/Author` from `Manuscript` metadata (R-03);
plus `editor/PrintPageModel.kt` (trim-size enum, default 6×9", margin/gutter table
keyed by page count — verify against the live KDP margins page first, do not copy the
book's gutter breakpoints verbatim) and `editor/CoverCalculator.kt` (`kdp_cover_inches()`
including the two omitted calipers: standard color 0.002252", groundwood 0.00235").
Acceptance: golden-manuscript pagination test asserting exact page count; spine-width
table test for all five stocks at 80/150/300/500 pp; spine-text eligibility boundary
tests at 79/80 and 47/48 pp; no heading as the last line of a page.

## P8 — EPUB exporter (R-10) — gated on D1

One paragraph: new `editor/EpubMemoirExporter.kt`, a pure-`java.util.zip` writer in
handbook §6 order: `mimetype` (entry #0, `ZIP_STORED`, exactly 20 bytes
`application/epub+zip`, `CRC32`/size/`compressedSize` set before `putNextEntry()`) →
`META-INF/container.xml` → `EPUB/package.opf` (manifest lists every file under `EPUB/`,
spine = chapter order, `dcterms:modified` UTC now, `dc:creator`/`dc:language` from R-03,
`dc:identifier urn:uuid:<random>`) → `EPUB/nav.xhtml` (TOC + landmarks) →
`EPUB/chNN.xhtml` per chapter (strict XHTML5: self-closed voids, `&amp;` escaping,
control-char strip) + one small relative-`em` stylesheet, no fixed colours.
Acceptance: OCF-order unit test exactly as the handbook's Pack 9 prompt prescribes;
manifest/spine completeness test (every `EPUB/` entry listed, spine order = chapter
order); malformed-input test (verbatim text containing `&`, `<`, control chars, emoji)
produces well-formed XHTML.

## P9 — DOCX exporter (R-11) — gated on D1

One paragraph: new `editor/DocxMemoirExporter.kt`, a dependency-free pure-ZIP writer
(no Apache POI) emitting the 5-part minimum (`[Content_Types].xml`, `_rels/.rels`,
`word/_rels/document.xml.rels`, `word/styles.xml`, `word/document.xml`); `styles.xml`
defines `Normal`, `Heading1`, `Heading2`, `Heading3`, `Quote`; every paragraph carries
`w:pStyle`; every `<w:t>` carries `xml:space="preserve"`; chapter headings get
`pageBreakBefore`; `<w:sectPr>` sets 8640×12960 twips (6×9"); shared sanitiser (with
P8) strips XML 1.0 forbidden control chars and escapes XML before any part is written;
substitution order is substitute → parse to AST → serialise (never run the pseudonym
regex over emitted XML). Acceptance: ZIP-structure test (5 parts present, `_rels`
targets resolve); styles test (every heading paragraph has `w:pStyle`, no
direct-format headings); whitespace test (italic run with leading/trailing space
round-trips); control-char test (0x00–0x1F in verbatim text stripped, tab/LF/CR kept).

## P10 — book identity + front matter + cover + fonts (R-03, R-13, R-14, R-15) — gated on D8 (and D1 for exporter wiring)

One paragraph: new `book_metadata` table in `schema/memoir_v1.sql` + `MemoirDatabase`
migration (`author_name`, `language` BCP-47 default `"en"`, `book_uuid TEXT UNIQUE`,
`isbn13` nullable, `copyright_year`, `edition`, `dedication`, `copyright_notice`,
`about_author_md`, `cover_image_path`, `cover_image_sha256`) with a `BookMetadata` data
class in `data/Models.kt`; generate `book_uuid` once (UUID v4) at first memoir creation,
never regenerate; Settings/Manuscript UI to edit author/language/ISBN-13 with check-digit
validation; `MemoirExporter` footer gains `Book: <uuid>` (and ISBN when set) and emits a
generated TOC plus a front-matter block when metadata is present; PDF paginator (P7)
implements Roman front matter + Arabic restart + recto enforcement; new
`editor/CoverExporter.kt` (full-wrap PDF from trim + spine + bleed, 0.0625" spine-text
safety margin; EPUB `cover-image` when P8 lands; SAF image picker validating ≥1600×2560,
warn below 300 DPI at 6×9"); pick one OFL serif + one OFL sans under
`android/app/src/main/assets/fonts/` with license files, plus `editor/PrintTypography.kt`
(11 pt serif body, 1.35× leading, 100% K black body text). Acceptance: UUID stable
across exports; ISBN-13 check-digit accept/reject; export footer contains the UUID;
author/language round-trip through the repository; pseudonym on/off exports produce
identical anchors; duplicate chapter titles produce distinct anchors; TOC lists every
chapter/scene in export order; front matter omitted cleanly when metadata is empty;
chapter-start parity test on the golden fixture; undersized-cover rejection/warning;
wrap-width math test; cover-image SHA-256 round-trip test; rendered-PDF font audit
asserting zero unembedded fonts on the golden fixture.

## P11 — Figure / image support (R-08, R-22 content half) — gated on D1 sub-decision

One paragraph: either (a) ship text-only fan-out with `Figure` in the AST but no
producer (builders skip it; golden fixture includes one `Figure` to prove the path),
or (b) add a `scene_images`/`chapter_images` table + schema migration + workbench
picker first — Glenn decides. If (b): `Figure` holds a relative `assetPath` + `caption`
+ `altText` (alt mandatory), images downsampled at export (300 DPI print / 1600 px EPUB
edge), a DPI gate at export (warn/block below threshold), and a content-asset manifest
section (separate file, not the UI manifest) with `{relativeKey, sha256, bytes}` per
embedded asset, computed with the existing `MessageDigest` SHA-256 helper
(`MemoirApplication.kt:48`, `ai/ModelStorageManager.kt:72`). Acceptance: golden fixture
with one figure → `<img alt="…"/>` in EPUB XHTML, `<w:drawing>`/image part in DOCX,
scaled `Bitmap` draw in PDF; missing-file test fails loudly, never silently drops the
figure; content-manifest test asserts every referenced content asset exists and its
SHA-256 matches.
