# Spec: doc-publishing P8 — EPUB exporter (R-10)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-10 (and R-03 for `dc:identifier`/`dc:creator`, R-11 for the shared sanitiser),
  §5 D1, §6 plan P8. Handbook: Offline Document Publishing Masterbook, Pack 4
  (OCF rules), Pack 7 (cover-image, font audit), Pack 9 (`test_epub3_ocf_contract`).
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12) re-verified and expanded below.
- **Decision it waits on:** **D1 — Markdown-only vs PDF/EPUB/DOCX fan-out (Glenn's).**
  This plan is the EPUB half of D1 (R-10 is labelled "blocker for the EPUB half of
  D1" in the audit). If D1 is Markdown-only, R-10 closes as "deferred by decision".
- **Requires first:** **P6** (`doc-publishing-p6-canonical-ast.md`) — the exporter
  consumes `Manuscript`, never the Markdown string (R-12 contract). **P10's identity
  half** supplies the stable `dc:identifier` (see "Identifier" below); until P10
  lands, the exporter generates a per-export UUID (flagged as temporary — see there).
- **Companion specs:** P6 (prerequisite), P7 (sibling exporter), P9 (sibling exporter
  + shared sanitiser), P10 (identity, cover-image), P11 (figures — `<img>` in XHTML).

## Re-verification on main `13e67e9` — R-10 still open

- Zero `ZipOutputStream|ZipEntry|EPUB|mimetype|container.xml|package.opf|nav.xhtml|
  OCF` hits in `android/` main code **for publishing** — the only `java.util.zip`
  user is the backup writer, `data/BackupRestoreManager.kt:14-16,142-146`
  (`ZipOutputStream(output.buffered(BUFFER_SIZE))`, 64 KB chunks, `.sbk` format).
  That file is the in-repo precedent for the stdlib-ZIP shape below (same buffered
  idiom, same no-new-dependency rule); it is not EPUB code and must not be confused
  with it.
- No `java.util.zip` import anywhere else in main code; no ebook CSS anywhere; no
  `dc:identifier` (the app has no publication UUID — DB row ids are not identifiers;
  R-03, still open).
- Every Pack 4 contract item is still absent: (1) no `mimetype` entry; (2) no
  `META-INF/container.xml`; (3) no `EPUB/package.opf`; (4) no `nav.xhtml`; (5) no
  XHTML5 strictness (a raw `&` from verbatim speech would crash a reader's XML
  parser); (6) no `dc:identifier`; (7) no ebook CSS (Pack 4's relative-`em` /
  no-hardcoded-black Dark-Mode rule has no home).

## New files

All under `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/`:

| File | Contents |
|---|---|
| `EpubMemoirExporter.kt` | `EpubMemoirExporter` — `Manuscript → ByteArray` (EPUB 3.3 ZIP) on `Dispatchers.IO` |
| `XmlSanitizer.kt` | **Shared with P9:** `stripForbiddenControlChars(text)`, `escapeXml(text)` — see "Shared sanitiser" below |

No new dependency (`java.util.zip` is stdlib). No schema change.

## The exporter (`EpubMemoirExporter.kt`)

```kotlin
data class EpubExport(val bytes: ByteArray)

class EpubMemoirExporter {
    /**
     * [bookUuid] is the stable per-memoir UUID from P10 (Manuscript.bookUuid) when
     * present; null until P10 lands, in which case a random UUID is generated per
     * export (temporary — see "Identifier"). [exportedAt] pins dcterms:modified
     * for tests; production passes System.currentTimeMillis().
     */
    fun export(manuscript: Manuscript, exportedAt: Long = System.currentTimeMillis()): EpubExport
}
```

Write order (handbook §6 order — the order is load-bearing, not cosmetic):

1. **`mimetype` — entry #0, `ZIP_STORED`, exactly 20 bytes.**
   Bytes are exactly `application/epub+zip`, no trailing newline. The Kotlin
   gotcha that will bite first (handbook §6, verified real per audit C10): for
   `ZipEntry.STORED`, `size`, `compressedSize`, **and** `crc` (via `CRC32`) must be
   set **before** `putNextEntry()` — Python's `zipfile` does this automatically,
   Kotlin does not. The test pins this (see acceptance #1).
2. **`META-INF/container.xml`** — points at the OPF:
   `<?xml version="1.0" encoding="UTF-8"?><container version="1.0"
   xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile
   full-path="EPUB/package.opf" media-type="application/oebps-package+xml"/>
   </rootfiles></container>`.
3. **`EPUB/package.opf`** — `<manifest>` lists **every** file under `EPUB/`
   (stylesheet, every `chNN.xhtml`, `nav.xhtml`, appendix files, cover image when
   P10 lands, figure images when P11 lands); `<spine>` = chapter order (see "File
   layout"); `dcterms:modified` = `exportedAt` as UTC ISO 8601
   (`yyyy-MM-dd'T'HH:mm:ss'Z'`); `dc:creator` from `Manuscript.author` (omitted
   while empty, i.e. until P10); `dc:language` from `Manuscript.lang` (`"en"` until
   P10); `dc:identifier` (see "Identifier"); `dc:title` from `Manuscript.title`.
   Every manifest item carries the correct `media-type`
   (`application/xhtml+xml`, `text/css`, `image/jpeg`/`image/png` for figures/cover).
4. **`EPUB/nav.xhtml`** — TOC nav (`properties="nav"`, `epub:type="toc"`) listing
   every chapter/section in spine order with `epub:type` landmarks
   (`bodymatter` for Chapter 1, `backmatter` for the appendices; front-matter
   landmarks arrive with P10). Anchor hrefs are the `anchorId`s from the AST
   (`chapter-<id>`, `appendix-verbatim-sources`, … — stable, title-free, pseudonym
   proof by construction from P6).
5. **Content files** (see "File layout") — strict XHTML5 (see below) + one small
   stylesheet.
6. **Everything else `DEFLATED`** (the ZIP default); only `mimetype` is `STORED`.

### File layout (one file per top-level section, spine = block order)

| File | Contents |
|---|---|
| `EPUB/chNN.xhtml` | One per `ChapterHeading` (`N` = chapter number, 2 digits, `ch01…`); heading + its paragraphs, quotes, scene breaks. `epub:type="bodymatter"` on the first, `chapter` on each. |
| `EPUB/unbound.xhtml` | The "Unbound scenes" section (P6 rule 7), only when unbound scenes exist. `epub:type="bodymatter"`. |
| `EPUB/appendix.xhtml` | The verbatim-sources appendix (P6 rule 8), only when it exists. `epub:type="backmatter"`. |
| `EPUB/appendix-open-questions.xhtml` | The open-questions appendix (P6 rule 9), only when it exists. `epub:type="backmatter"`. |
| `EPUB/style.css` | The single stylesheet (below). |
| `EPUB/nav.xhtml` | TOC + landmarks (above). |
| (P10) `EPUB/cover.xhtml` + image | Cover page + `cover-image` manifest item — P10's work; the manifest/spine code must not assume the cover exists until then. |
| (P10) `EPUB/front-*.xhtml` | Front-matter files (`epub:type="frontmatter"`, Roman-numeral sections) go **before** `ch01` in the spine when P10 lands. |

Single-chapter export: one `ch01.xhtml` (the chapter's scenes; no chapter heading
block exists in the AST for it — P6 rule 5 — so the file's `<title>` and nav entry
use `Manuscript.title`). The spine still lists every emitted file; the manifest
still lists every `EPUB/` entry. No file is ever emitted but unlisted, and no file
is ever listed but unemitted — the completeness test pins both directions.

### XHTML5 strictness

- Every content file is well-formed XML: self-closed void elements (`<br />`,
  `<img … />`, `<hr />`), `&amp;`/`&lt;`/`&gt;` escaping on **all** text (including
  verbatim speech — a raw `&` from a user dictation must never reach the file),
  quoted attributes, single root `<html xmlns="http://www.w3.org/1999/xhtml"
  xmlns:epub="http://www.idpf.org/2007/ops">`.
- Block mapping from the AST: `ChapterHeading` → `<h1>` (chapter title; the book
  title is `<h1>` only on the title/front-matter page — inside `chNN.xhtml` the
  chapter heading is `<h1>` per EPUB convention of one `<h1>` per file; record this
  choice in the build PR); `SectionHeading(level)` → `<h2>`/`<h3>`;
  `Paragraph(BODY)` → `<p>`; `FIRST_LINE_NO_INDENT` → `<p class="first">`;
  `BULLET` → `<li>` inside a single `<ul>` per contiguous run;
  `BlockQuote` → `<blockquote><p>…</p><cite>attribution</cite></blockquote>`;
  `SceneBreak` → `<p class="scene-break">* * *</p>` (typographic, visible — unlike
  Markdown, where it renders as zero bytes; the EPUB reader needs the visible
  break); `TextRun(bold)` → `<strong>`, `italic` → `<em>`, `code` → `<code>`,
  both flags → nested `<strong><em>…</em></strong>`; `Figure` → `<figure><img
  src="…" alt="…" /><figcaption>…</figcaption></figure>` (P11; until then the
  exporter throws on `Figure`, same rule as P7 — never silently drops it).
- **Substitution order (R-11 constraint, applies here too):** substitute → parse to
  AST → serialise. The builder already substitutes, so the EPUB writer only
  escapes. The pseudonym regex must never run over emitted XML — running it over
  `word/document.xml`-style output would rewrite tag contents and attribute values;
  the same holds for XHTML.

### Stylesheet (`EPUB/style.css`)

One small stylesheet, relative-`em` sizing, **no fixed colours** (Pack 4's Dark-Mode
rule: no hardcoded black text, so readers' Dark Mode and user font-size settings
keep working):

```css
body { font-family: serif; line-height: 1.5; margin: 5%; }
h1 { font-size: 1.5em; line-height: 1.2; }
h2 { font-size: 1.25em; }
h3 { font-size: 1.1em; }
p { text-indent: 1.5em; margin: 0; }
p.first { text-indent: 0; }
blockquote { margin-left: 1.5em; margin-right: 1.5em; font-style: italic; }
blockquote cite { display: block; text-align: right; font-size: 0.9em; }
p.scene-break { text-align: center; text-indent: 0; margin: 1em 0; }
```

(The build PR may refine the values; the invariants are: relative `em` units only,
no `color`/`background` declarations, no `px` font sizes.)

### Identifier (D1 sub-decision (iii) — flag, do not decide)

- **Until P10 lands:** `dc:identifier` is `urn:uuid:<random UUID v4 generated per
  export>`. Two exports of the same memoir therefore carry different identifiers —
  a known, temporary limitation, recorded in the P8 PR body.
- **After P10 lands:** `dc:identifier` is `urn:uuid:<Manuscript.bookUuid>` (stable
  per memoir, generated once at first memoir creation, never regenerated).
- **The decision Glenn owns (D1 sub-decision (iii)):** stable per-memoir publication
  UUID vs per-build UUID. If he picks **per-build**, the random-per-export behaviour
  above **is** the decision and P10 must not override it (the `book_uuid` column
  still exists for the footer, but the EPUB keeps generating per-export UUIDs —
  record the divergence explicitly). If he picks **stable**, P8's temporary behaviour
  is replaced by the P10 wiring in the P10 PR. Either way the choice is recorded in
  the spec file when it is made — do not leave it as a silent default.
- Distinct ISBN per format (Pack 7): if an ISBN-13 is ever set (P10), the EPUB uses
  its own ISBN, never the paperback's. Private/family exports use `urn:uuid:` —
  never invent an ISBN.

### Shared sanitiser (`XmlSanitizer.kt` — shared with P9)

```kotlin
object XmlSanitizer {
    /** Strips XML 1.0 forbidden control chars: 0x00–0x08, 0x0B, 0x0C, 0x0E–0x1F. Keeps tab/LF/CR. */
    fun stripForbiddenControlChars(text: String): String
    /** Escapes &, <, >, ", ' for XML text and attribute values. */
    fun escapeXml(text: String): String
    /** Both, in the right order: strip first, then escape. */
    fun sanitize(text: String): String
}
```

Both exporters call `sanitize()` on **every** text node and attribute value before
writing. The sanitiser lives in this plan's file list because P8 is built first in
the P8/P9 order (audit §6: P7/P8/P9 after P6); P9 consumes it unchanged. If P9
lands first, the file lands there instead — the file is owned once, by whichever
plan lands first, and the other plan's spec is updated to point at it.

## Wiring (UI + request — same pattern as P7)

- `MemoirExportRequest.format` (`ExportFormat` enum, default `MARKDOWN`) is added
  by whichever of P7/P8/P9 lands first; P8 adds the `EPUB` branch only.
- `MainActivity.kt:74-87` branches the `CreateDocument` MIME
  (`"application/epub+zip"` for EPUB) and the suggested filename
  (`"memoirforge-export.epub"`).
- `ui/MemoirViewModel.kt:169-190` (`export()`) branches on `request.format` inside
  the same `run {}` block, so under P3 Shape A the EPUB export inherits the
  orb-gate exemption automatically (same entry point — do not re-decide it here).
- The staged write path (`MemoirStudio.writeExport`, `:470-491`) is format-agnostic:
  EPUB bytes are staged, `fsync`'d, and SHA-256-verified exactly like Markdown.

## Acceptance criteria + tests (audit plan, expanded)

1. **OCF-order unit test, exactly as the handbook's Pack 9 prompt prescribes**
   (`editor/EpubMemoirExporterTest.kt`, new): build an EPUB from the golden
   fixture manuscript and assert entry #0 is `mimetype`, method `ZIP_STORED`,
   exactly 20 bytes (`application/epub+zip`, no trailing newline), and
   `META-INF/container.xml` is present and points at `EPUB/package.opf`.
2. **Manifest/spine completeness test:** every file under `EPUB/` in the ZIP is
   listed in the OPF `<manifest>` with the correct `media-type`, and the
   `<spine>` order equals chapter order (plus unbound/appendix files in block
   order). Both directions are asserted (no unlisted file, no listed-but-absent file).
3. **Malformed-input test:** verbatim text containing `&`, `<`, `>`, control chars
   (0x00–0x1F), and emoji produces well-formed XHTML — asserted by parsing every
   emitted `.xhtml` file with a strict XML parser in the test (not by string
   matching). Control chars are stripped, tab/LF/CR are kept.
4. **Nav test:** `nav.xhtml` lists every chapter/section in spine order; hrefs
   resolve to emitted files; `anchorId`s are identical between pseudonym-on and
   pseudonym-off exports.
5. **Metadata test:** `dcterms:modified` is a UTC ISO-8601 timestamp equal to the
   pinned `exportedAt`; `dc:language` is `"en"` until P10; `dc:creator` is omitted
   while the author is empty; `dc:identifier` is a `urn:uuid:` (random per export
   until P10, stable after — the test asserts the shape, and the P10 PR upgrades
   it to assert stability).
6. **Stylesheet test:** `style.css` is present, listed in the manifest, uses only
   relative `em` units, and declares no `color`/`background`.
7. **epubcheck (best effort, not a hard gate):** if `epubcheck` is available in CI,
   run it on the golden EPUB and record the result in the PR body. If it is not
   available, the JVM structural tests above are the gate and the PR body records
   that epubcheck was not run (audit §7: on-device/reader acceptance remains
   Glenn/device-side either way). Do not block the PR on installing epubcheck.
8. **Existing tests stay green:** golden Markdown fixture, streaming test, and the
   full `testDebugUnitTest` suite.

### Exact file sites (main `13e67e9`)

- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/BackupRestoreManager.kt:14-16,142-146`
  (stdlib-ZIP precedent — shape only, not EPUB code).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt:75-87`
  (String-only export — replaced as a source, not a dependency).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/MemoirStudio.kt:470-491`
  (`writeExport` staging — format-agnostic, reused).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/MemoirViewModel.kt:169-190`
  (`export()` — format branch lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/ManuscriptScreen.kt:317-324`
  (export button — format selector lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/MainActivity.kt:74-87`
  (SAF picker — MIME/filename branch lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Models.kt:62-66`
  (`MemoirExportRequest` — `format` field lands here, if P7 has not already added it).
- `docs/handbooks/offline_document_publishing_complete_masterbook_3_h06h.pdf`,
  Pack 4 (OCF rules) and Pack 9 (`test_epub3_ocf_contract`).

### Non-goals

- No PDF/DOCX code (P7/P9). No cover page or cover image (P10). No fixed-layout
  EPUB (reflowable only — a memoir is flowing text; do not add `rendition:layout-
  pre-paginated`). No JavaScript, no remote resources, no DRM (EPUB must stay
  fully offline-readable — a remote font or script would break the offline story).
- No `dc:identifier` stability until P10 (temporary per-export UUID, flagged above).

## Follow-up — NCX compatibility (REA pass 3, P3-22)

- **Source:** Calibre C-1 (kovidgoyal/calibre, GPL-3.0 — **ideas-only**; REA
  pass 3 §5, Worker F §2). Head read in pass 3:
  `934dbc1af3680e504795206b5768ea5a434b77ce`, 2026-12-08. No Calibre code was
  copied or ported; only the compat behaviour is specified here, in
  MemoirForge's own terms. License re-verified live 9 Dec 2026 (API
  `license: GPL-3.0`; head has since moved — the pass-3 SHA above is the
  pinned reference).
- **Status:** spec-only follow-up item to this plan, not a redesign. Nothing
  else in this spec changes.

### The gap

This plan is EPUB 3-only with no NCX anywhere: the TOC is `nav.xhtml` alone.
Calibre defaults to EPUB 2 for compat ("EPUB 2 is the most widely
compatible, only use EPUB 3 if you know you actually need it"). EPUB 3-only
therefore drops the oldest readers, which still navigate by NCX.

### The rule

Ship `EPUB/toc.ncx` **alongside** `EPUB/nav.xhtml`. EPUB 3 permits both in
the same package:

1. The NCX is listed in the OPF `<manifest>` with
   `media-type="application/x-dtbncx+xml"`.
2. The OPF `<spine>` carries the `toc` attribute pointing at the NCX
   manifest id (e.g. `<spine toc="ncx">`).
3. The NCX `navMap` mirrors the nav order exactly — chapters in spine
   order, then unbound scenes, then the appendices — with the same
   `anchorId`s the nav uses, so the two TOCs can never disagree about
   order.
4. NCX `docTitle` comes from `Manuscript.title` and `docAuthor` from
   `Manuscript.author` (omitted while empty, same rule as `dc:creator`).
5. The NCX is well-formed XML under the same strictness rules as the
   content files (sanitiser applied to every text node and attribute value).

### Acceptance (extends the P8 test list)

9. **NCX test:** the golden EPUB contains `EPUB/toc.ncx`, listed in the
   manifest with the NCX media-type; the spine `toc` attribute points at
   it; the `navMap` order equals spine order; the NCX parses as well-formed
   XML; `docTitle` matches `dc:title`.
10. **No-regression test:** acceptance #2 (manifest/spine completeness) and
    #4 (nav test) still pass unchanged — the NCX is additive, it does not
    replace or reorder the nav.

### Gate

Waits on **D1** (Markdown-only vs PDF/EPUB/DOCX fan-out — still Glenn's
call), like the rest of this plan. If D1 is Markdown-only, this follow-up
closes with the plan.

## Follow-up — 260 KB content-file split rule (REA pass 3, P3-23)

- **Source:** Calibre C-2 (kovidgoyal/calibre, GPL-3.0 — **ideas-only**; REA
  pass 3 §5, Worker F §2). Head read in pass 3:
  `934dbc1af3680e504795206b5768ea5a434b77ce`, 2026-12-08. No Calibre code was
  copied or ported; only the size behaviour is specified here, in
  MemoirForge's own terms. License re-verified live 9 Dec 2026 (API
  `license: GPL-3.0`; head has since moved to
  `5b86d30b7d42ea254163d5675833e1921784e083`, 2026-12-09 — the pass-3 SHA
  above is the pinned reference).
- **Status:** spec-only follow-up item to this plan, not a redesign. Nothing
  else in this spec changes. Do not touch the NCX follow-up above; this rule
  is additive to it.

### The gap

This plan emits one file per chapter (`chNN.xhtml`) with no size bound. A
long memoir chapter can exceed the reader-safety threshold Calibre's own
defaults enforce: Calibre splits any HTML file larger than **260 KB** by
default (`--flow-size`, default 260 KB — "most EPUB readers cannot handle
large file sizes… the size required for Adobe Digital Editions"; 0 disables).
A ~50k-word chapter is roughly that order of emitted XHTML (Worker F's
arithmetic, untested). This is the single most concrete gap Calibre's
defaults expose in P8.

### The rule

When a chapter's emitted XHTML would exceed **260 KB**, split it into
`chNN-partN.xhtml` parts (`ch01-part1.xhtml`, `ch01-part2.xhtml`, …):

1. Split only at a scene/paragraph boundary — never mid-paragraph, never
   mid-blockquote, never inside a verbatim block. The split point is a
   structural boundary in the `Manuscript` AST, not a byte offset in the
   emitted file.
2. Part 1 carries the chapter `<h1>`; continuation parts carry no repeated
   heading (they are continuations, not new chapters).
3. Every part is listed in the OPF `<manifest>` with
   `media-type="application/xhtml+xml"` and in the `<spine>` in reading
   order, immediately after the previous part — the manifest/spine
   completeness test (acceptance #2) covers parts exactly as it covers
   chapters.
4. The nav entry for the chapter points at part 1; the NCX `navMap` entry
   likewise. Parts beyond part 1 get no separate nav/NCX entry — the
   chapter is one TOC entry, however many files it spans.
5. `anchorId`s are unchanged by the split: an anchor lives in whichever part
   contains its block, and nav/NCX hrefs resolve to the part file that
   contains it.
6. **Alternative, recorded here for the build PR to choose:** instead of
   splitting, record the 260 KB limit as a **build-time assertion** — the
   exporter fails the build (test) when any single content file would exceed
   260 KB, and the chapter is shortened or split by hand. Either the split
   rule or the assertion ships; the build PR records which, and does not
   silently ship neither.

### Acceptance (extends the P8 test list)

11. **Split test:** a golden chapter whose emitted XHTML exceeds 260 KB is
    emitted as `chNN-part1.xhtml` + `chNN-part2.xhtml` (or more); no part
    exceeds 260 KB; every part is in the manifest and spine in order; the
    nav/NCX chapter entry points at part 1; acceptance #2 (completeness)
    and #4 (nav) still pass unchanged. If the build PR chose the assertion
    instead, the test asserts the exporter fails loudly above 260 KB and
    the PR body records the choice.
12. **Boundary test:** a split never lands mid-paragraph — every part parses
    as well-formed XHTML on its own (strict XML parser, same as acceptance
    #3), and no `<p>`, `<blockquote>`, or verbatim block is cut across two
    files.

### Gate

Waits on **D1** (Markdown-only vs PDF/EPUB/DOCX fan-out — still Glenn's
call), like the rest of this plan. If D1 is Markdown-only, this follow-up
closes with the plan.
