# EPUB preview in a WebView over the exporter's own XHTML — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** WebView-over-own-XHTML preview (REA pass 3 §5, Worker F §4;
Librera/Foliate pattern — foobnix/LibreraReader, GPL-3.0-or-later —
**ideas-only**). Head read in pass 3: `e4431a7f7457005404709f64463a0035e47dc3b6`,
2026-12-04. Librera's EPUB pipeline shape is file-name evidence only (bundled
Foliate JS assets under `app/src/main/assets/foliate/`, EBookDroid-based
`EpubContext`/`EpubExtractor`); the exact pipeline was not read and is not
claimed here. No Librera or Foliate code was copied or ported.
**Base verified:** main `658bd21` (9 Dec 2026).
**Decision:** none settled here — whether a preview screen exists at all, and
where it sits in the UI, is Glenn's call; see §6.

## 1. What it is

A book preview that renders the exact files the P8 EPUB exporter already
emits — `EPUB/chNN.xhtml` plus `EPUB/style.css` — inside an Android WebView.
No new rendering engine, no new dependency, no vendored reader. The preview
shows the user what the exported book will look like, using the book's own
output as its input.

This is the proportionate preview answer. A memoir preview does not need a
full ebook engine; it needs to show the chapters the exporter just produced,
in the styles the exporter just produced.

## 2. Mapping to the P8 exporter output (verified live, main `658bd21`)

The P8 spec (`docs/specs/doc-publishing-p8-epub-exporter.md`) defines exactly
what the preview consumes:

- **Content files:** `EPUB/chNN.xhtml` — one per `ChapterHeading`, strict
  XHTML5, `epub:type="bodymatter"`/`chapter`; plus `unbound.xhtml` and the
  appendix files when they exist. The preview renders these files as-is; it
  never re-parses the Markdown string and never re-derives the layout (P6/R-12:
  exporters consume the `Manuscript` AST, and so does the preview's source).
- **Stylesheet:** `EPUB/style.css` — one small stylesheet, relative-`em`
  sizing, no fixed colours, no `px` font sizes (P8's Dark-Mode rule). The
  preview applies this stylesheet unchanged, so the preview honours the
  reader's Dark Mode and font-size settings exactly as an exported EPUB would.
- **Navigation:** `EPUB/nav.xhtml` — the TOC nav in spine order. The preview
  uses it as its table of contents: tapping a nav entry opens that chapter
  file. No second TOC is built.
- **Cover:** `EPUB/cover.xhtml` + image when P10 lands; until then the preview
  has no cover page, matching the coverless export.
- **Non-goals carried over from P8:** no JavaScript, no remote resources, no
  DRM, no fixed layout. The preview loads local files only; a chapter that
  references anything remote is a defect in the exporter, not something the
  preview papers over.

Loading shape: the preview reads the staged export bytes (the same bytes the
staged write path verifies) and loads each chapter file with a base URL scoped
to the export, so relative references (`style.css`, figure images when P11
lands) resolve and nothing else does. The preview never writes to the vault and
never mutates the export.

## 3. Reader behaviours to mirror (ideas only, not code)

KOReader (AGPL-3.0 — ideas-only) and Librera both demonstrate reader
behaviours worth mirroring in MemoirForge's own preview, as behaviours, not
as vendored code:

1. **Font / margin / line-spacing overrides** — the reader may enlarge text
   or widen margins; the preview reflows because the stylesheet is
   relative-`em` and the layout is reflowable.
2. **Hyphenation** — desirable for justified-looking text; a nice-to-have,
   not a v1 requirement.
3. **Reflow on rotation** — the preview re-lays-out on orientation change;
   no fixed pagination is kept.
4. **TOC navigation** — via `nav.xhtml` (§2), not a rebuilt index.
5. **Handoff to a real reader** — the escape hatch for serious reading is
   exporting the EPUB and opening it in the user's own reader app (KOReader↔
   Calibre-style OPDS/wireless handoff is the model, as an idea); the preview
   itself stays a preview.

## 4. What is explicitly NOT pursued

**Do NOT pursue KOReader or Librera as vendored preview engines.**

- KOReader's engines are AGPL-3.0, Lua/C++ (MuPDF, CREngine, K2pdfopt), and
  cannot be embedded in an MIT app.
- Librera's native engine is MuPDF 1.28.5 (AGPL-3.0) plus EBookDroid under
  GPL-3.0-or-later, and **Librera development is frozen** (README: "the
  development and support of Librera is frozen for an unpredictable time").
  It is not a live dependency target in any case.

Either engine would be a larger dependency than the feature it serves. The
WebView route above is the whole answer.

## 5. Acceptance criteria

1. The preview renders the golden-fixture EPUB chapters byte-identical to the
   P8 exporter's output: same files, same stylesheet, no re-rendering or
   re-derivation step between export and preview.
2. Zero new dependencies (WebView is platform; no engine, no JS library, no
   vendored reader).
3. No network: the preview loads local export bytes only; no `INTERNET`
   permission is added and no remote resource is fetched. A chapter
   referencing a remote resource fails visibly in the preview (same as in a
   reader), it is not silently fixed.
4. TOC navigation works: tapping a `nav.xhtml` entry opens the corresponding
   chapter file in spine order.
5. Rotation reflows the text; font-size/margin overrides (if offered) reflow
   without re-exporting.
6. The preview never writes to the vault and never mutates the staged export
   bytes.
7. Existing tests stay green; P8's exporter tests are untouched (the preview
   consumes the exporter, it does not change it).

## 6. Decisions owed (Glenn's call, not settled here)

- Whether a preview screen exists at all, and where it sits (export flow,
  manuscript screen, or both).
- Whether hyphenation and reader overrides (font/margin/line-spacing) ship in
  v1 or later.
- Whether the OPDS/wireless handoff to a real reader is in scope at all.
