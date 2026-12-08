# Offline Document Publishing Lens — Adversarial Deep-Audit
## GhostMan612/Sovereign-MemoirForge

- **Date:** 5 Dec 2026
- **Repo / base:** `GhostMan612/Sovereign-MemoirForge`, main `d73a7880266dbe5814ce7f6977cf21ad8f54cec4`
  ("feat(assets): integrate v0.1.0 visual and micro-SFX bundle")
- **Lens:** Offline Document Publishing 10-pack (set #42) — notes at
  `~/workspace/research_notes/offline-document-publishing-master-handbook-notes.md` (382 lines)
- **Method:** 4 parallel read-only tracks against a detached worktree at
  `~/workspace/sovereign-memoirforge-audit-wt` (HEAD `d73a788`, clean). Main SHA verified live
  via the GitHub connector (`list_commits` — remote head is `d73a788…`, matching the local clone).
  No commits, pushes, branches, PRs, or merges. No file in the repo or its clone was modified.
  Draft PR #1 (docs-only handbook placement) was not audited as code.
- **Coordinator reconciliation:** track findings were merged where two tracks filed the same gap
  (see §2), one track-3 finding was refuted by a coordinator code read (PO-07), and one new
  finding was added by the coordinator's own spot-checks (R-26).

## Verdict: NOT RECONCILED — no green light

MemoirForge is a real, working Markdown-only memoir workbench whose export pipeline has three
live safety defects (non-atomic SAF write, silently dropped exports while the orb is busy,
unreported mid-write failure), no test coverage of the write path at all, and no golden fixture.
Beyond the current format, the distance to PDF/EPUB/DOCX fan-out and to print-on-demand is a
missing subsystem, not a polish gap: there is no canonical AST, no PDF paginator or page model,
no book-identity metadata, no cover art, and no bundled fonts.

## Finding counts (reconciled)

| Severity | Count |
|---|---|
| Blocker | 3 |
| Major | 15 |
| Minor | 8 |
| **Total** | **26** |

- Blockers: R-01 (no canonical AST), R-02 (no PDF exporter / no page model), R-03 (no book identity).
- Majors: R-04–R-18 (SAF atomicity, silent export drop, failure reporting, rich-text runs,
  Figures, BlockQuote/SceneBreak, EPUB, DOCX, lossy-only Markdown, front matter/TOC, cover art,
  fonts, golden fixture, non-leakage coverage, seed integrity gate).
- Minors: R-19–R-26 (pseudonym hyphen boundary, unbounded-RAM export + no stress test,
  per-match linear scan, UI-only asset manifest, open loops dropped at export, determinism never
  golden-compared, ETL test/version sensitivity, WO-005 manifest-drift).

## 1. Scope: what was audited, what was not

- **In scope:** the export pipeline end-to-end (Manuscript workbench → `MemoirExporter` →
  SAF caller), the manuscript model as a Pack 1 AST candidate, PDF/EPUB/DOCX fan-out gaps,
  print-on-demand readiness (Packs 6/7/8), and preflight/golden CI (Pack 9).
- **Out of scope / not re-filed:** every WO-005 remediation closure in
  `docs/WO-005_REMEDIATION.md` (P1-01–P1-03, P2-01–P2-17), including P2-11 (pseudonym
  precedence + Title Case) and P2-13 (pending SAF export parameters persist; URI-without-request
  surfaces an error) — both re-verified present in code. Carried corrections C2 (KDP spine
  calipers verified vs KDP's own help page), C7 (MemoirExporter is a pure renderer; atomicity
  lives in the caller), and C10 (spec facts check out) were not re-litigated.
- **Decisions needed from Glenn (not decided here):** D1 (Markdown-only vs PDF/EPUB/DOCX
  fan-out), D2 (atomic SAF write in the caller), D8 (KDP/Ingram print scope) — see §5.

## 2. Reconciliation notes (what changed between tracks and this report)

- **Merged — same gap, two tracks:** FO-5 (no PDF exporter) + PO-01 (no page model / spine
  uncomputable) → R-02. PO-02 (no book identity) + FO-10 (no author/lang/identifier/anchors)
  → R-03. EX-05 (unbounded whole-document-in-RAM) + CI-05 (no streaming stress test) → R-20.
- **Folded:** PO-06 (300 DPI rule vacuous — memoirs contain no images) is the corollary of
  FO-3 (no Figure) and is recorded under R-08, not as a separate finding.
- **Refuted — PO-07 (appendix ordering diverges from body ordering): DROPPED.** Track 3 claimed
  the appendix is year-sorted while the body is chapter-sorted. Coordinator re-read
  `editor/MemoirExporter.kt:76-80` and `:121-136`: `scenesByChapter` is year-sorted within each
  chapter, the body iterates chapters in `orderIndex` with those same per-chapter lists, and
  `includedScenes` (the appendix input) is the flatMap of exactly the same per-chapter lists in
  the same chapter order, plus unbound scenes last — the same order the body renders them in.
  The appendix is a subsequence (scenes without linked sources are skipped), but its relative
  order is identical to the body's. No fix needed; do not re-file.
- **Added by coordinator spot-check — R-26** (WO-005 manifest drift): `manifests/assets_manifest.json`
  at main `d73a788` contains 11 `.webp`/`.ogg` references, while the WO-005 remediation doc
  (AUD-P2-05) claims the manifest was "rewritten to shipped reality only… zero `.webp`/`.ogg`
  references". Commit order explains it: the P2-05 rewrite landed in `3a2c1a2`, and the assets
  integration `d73a788` touched the manifest afterwards and re-expanded it. The remediation
  claim was true on its branch and is stale on main.
- **Spot-verified by coordinator (not just track-reported):** EX-02 orb-gate drop
  (`ui/MemoirViewModel.kt:78-82` — command consumed unconditionally, executed only if orb is
  IDLE); EX-01 (zero `fsync`/`.tmp`/`ATOMIC_MOVE` hits in `MemoirViewModel.kt`); zero-hit
  PDF/EPUB grep (`PdfDocument|StaticLayout|ZipOutputStream|mimetype|package.opf|nav.xhtml` = 0
  hits in `android/app/src/main`); P2-13 present (`MainActivity.kt:70-79`, request rebuilt from
  `rememberSaveable` pending fields, URI-without-request → "The export request was lost").

## 3. Findings

### Blockers

#### R-01 — BLOCKER — No canonical AST type exists; all content is opaque Markdown strings (FO-1)
**Evidence:** `data/Models.kt:21-24` (`Chapter`/`Scene` carry only `summaryMd`/`polishedMd: String`);
`schema/memoir_v1.sql:30,39` (same as `TEXT`); `editor/MemoirExporter.kt:68,121` (`export()` returns a
`String`, passes `polishedMd` through untouched); zero hits for `TextRun|ParaStyle|DocBlock|canonical`
in `editor/` + `data/`.
Pack 1 Golden Rule 1 requires every format to fan out from one typed block tree, yet there is no
tree to fan out from. Every downstream gap (R-07–R-12) is a consequence of this one: without
`Paragraph(runs, style)`, `BlockQuote`, `Figure`, and `SceneBreak` as types, PDF pagination, EPUB
XHTML, and DOCX WordprocessingML each have to re-parse the same Markdown independently and will
drift. The mapping is genuinely close at chapter/scene level (ordered chapters, era ranges, linked
sources), so this is a modelling step, not a redesign — but it is the prerequisite for all of it.
**Plan (draft only):** new `editor/CanonicalAst.kt` — `sealed interface DocBlock { ChapterHeading(number,
title, anchorId); Paragraph(runs, style); BlockQuote(text, attribution); Figure(assetPath, caption,
altText); SceneBreak }`, `TextRun`, `ParaStyle`, `Manuscript(title, author, lang, blocks)` per handbook
§3; new `editor/ManuscriptBuilder.kt` — `VaultSnapshot + MemoirExportRequest → Manuscript` (respect
`chapterId` scope and unbound-scenes-only-on-full-export; chapter number = `orderIndex` position;
`anchorId` = slug of `chapter-<id>`); re-express the Markdown renderer as one `Manuscript → String`
renderer over the AST (keeping current output byte-identical as the regression gate); PDF/EPUB/DOCX
builders consume `Manuscript`, never the Markdown string. **Tests:** golden-fixture unit test —
fixed `VaultSnapshot` → assert exact `DocBlock` sequence; existing `MemoirExporterTest` must stay
green byte-for-byte.

#### R-02 — BLOCKER — No PDF exporter, no pagination, no page model at all; spine math uncomputable (FO-5 + PO-01)
**Evidence:** zero `PdfDocument|StaticLayout|PrintManager|PdfRenderer` hits in `android/`;
`editor/MemoirExporter.kt:68` returns `String`; `core/MemoirStudio.kt:243-248` passes that `String`
to a writer lambda; no `432|648|pageCount|PageInfo` anywhere. Only export is Markdown:
`ui/MemoirViewModel.kt:89-98` writes UTF-8 bytes straight to the SAF stream;
`MainActivity.kt:~66-80` (`CreateDocument("text/markdown")`, `launch("memoirforge-export.md")`).
There is nothing to extend — no `PdfDocument` lifecycle, no `StaticLayout` pagination loop, no
6×9" (432×648 pt) geometry, no 54 pt margins, no widow/orphan or heading lookahead, no mirrored
gutters, no running headers/footers or page numbers, no outline/bookmarks, no `/Title`/`/Author`,
and — critically — no page count, so Pack 6's rule "lock page count before cover math" cannot be
satisfied and spine math (pages × caliper) is uncomputable. No trim size is chosen anywhere, no
bleed (0.125"), no gutter. No API barrier: `PdfDocument` is API 19+, `StaticLayout.Builder` API 23+,
app is `minSdk 26` / `compileSdk 35` (`android/app/build.gradle.kts:16,22-23`) — the handbook's
"(API 35–36)" label is framing (C9). No export font is selected either (see R-15).
**Plan (draft only):** new `editor/PdfMemoirExporter.kt` — `Manuscript → (bytes, pageCount)` on
`Dispatchers.IO`, handbook §4 loop as the starting shape (432×648, margin 54, `StaticLayout` line
spacing 1.35×, `finishPage()` before next page, `close()` in `finally`), per-block layout (heading
lookahead; `SceneBreak` as vertical space/ornament; `BlockQuote` indented + italic), odd/even
mirrored gutters, footer page numbers, PDF outline entries per chapter, `/Title`/`/Author` from
`Manuscript` metadata (R-03); return the final page count for spine math. New `editor/PrintPageModel.kt`
(trim-size enum, default 6×9"; margin/gutter table keyed by page count — verify against the live KDP
margins page first per C3, do not copy the book's gutter breakpoints verbatim) and
`editor/CoverCalculator.kt` (`kdp_cover_inches()` incl. the two omitted calipers: standard color
0.002252", groundwood 0.00235"). **Tests:** golden-manuscript pagination test asserting exact page
count; spine-width table test for all five stocks at 80/150/300/500 pp; spine-text eligibility
boundary tests at 79/80 and 47/48 pp; no heading as the last line of a page.

#### R-03 — BLOCKER — No book identity: no author, no language, no stable identifier; the title itself is ephemeral (PO-02 + FO-10)
**Evidence:** `data/Models.kt:62-65` — `MemoirExportRequest` carries only `title, chapterId,
usePseudonyms, includeAppendix, includeMetadata`; `Models.kt:72-80` (`VaultSnapshot`) and
`schema/memoir_v1.sql:25-52` (`chapters`/`scenes`/`entities`) contain no author, language, ISBN,
UUID, publisher, or copyright column. `editor/MemoirExporter.kt:81` — the title is a per-export
request field defaulting to `"Sovereign Memoir"`; it is never stored. `MemoirExporter.kt:95-101` —
the metadata footer is only `Exported <timestamp> · Confidence tags: … · Era range: … · Pseudonyms: …`.
`persona/PersonaStore.kt` holds only interviewer-persona files, not a book author. No anchor/slug
generation anywhere.
Pack 8 requires `/Title`, `/Author`, `/Creator`, and an ISBN-13 or `urn:uuid:` identifier (distinct
ISBN per format; `urn:uuid:` is the correct fallback for private/family exports). MemoirForge has
none of the four: the app never asks who the author is, never records a language, and every export
is anonymous — two exports of the same memoir carry no shared identifier, so nothing downstream
(KDP, Ingram, or the user's own filesystem) can tell two editions apart or match a cover to its
interior. Anchors derived from titles would also be fragile — duplicate titles are possible, and
pseudonym substitution rewrites titles at export time, so a title-derived anchor would differ
between pseudonym on/off exports.
**Plan (draft only):** new `book_metadata` table (`author_name, language BCP-47 default "en",
book_uuid TEXT UNIQUE, isbn13 nullable, copyright_year, edition, dedication, copyright_notice,
about_author_md`) + `BookMetadata` data class in `data/Models.kt`; `MemoirDatabase` migration +
repository methods; generate `book_uuid` once (UUID v4) at first memoir creation, never regenerate;
Settings/Manuscript UI to edit author/language/ISBN-13 with check-digit validation per the carried
C10 formula; `MemoirExporter` footer gains `Book: <uuid>` (and ISBN when set); PDF/EPUB exporters
(when built) consume the same record for `/Author` and `dc:identifier`; `ManuscriptBuilder` generates
`anchorId` deterministically from `chapter-<id>` (never from the substitutable title);
`dcterms:modified` = export timestamp UTC. **Tests:** UUID stable across exports; ISBN-13
check-digit accept/reject; export footer contains the UUID; author/language round-trip through the
repository; pseudonym on/off exports produce identical anchors; duplicate chapter titles produce
distinct anchors.

### Majors

#### R-04 — MAJOR — SAF write is non-atomic: direct `openOutputStream` write, no .tmp / verify / rename / fsync (EX-01)
**Evidence:** `ui/MemoirViewModel.kt:99-104` — `writeExport(request) { markdown ->
resolver.openOutputStream(uri)?.use { stream -> stream.write(markdown.toByteArray(Charsets.UTF_8));
stream.flush() } ?: error("Cannot open the selected export file") }`. No staging file, no
checksum/verify, no rename, no `fsync` — and a `ContentResolver` stream exposes no `FileDescriptor`,
so `fsync` is not even reachable from this code shape. On crash, process kill, cancellation, or an
`IOException` mid-write (full disk, revoked URI permission, provider error), the user-chosen URI is
left holding a truncated, partial Markdown file with no marker that it is incomplete.
`openOutputStream(uri)` defaults to mode `"w"`, which truncates on open — so in the
replace-existing flow the previous good export is destroyed before the first byte of the new one is
written. `stream.flush()` is redundant inside `use` and is not a durability guarantee. This directly
violates Pack 9. The in-repo precedent makes this a consistency failure, not a knowledge gap:
`ai/ModelStorageManager.kt:94,141-145` (`.tmp` + `fd.sync()`), `persona/PersonaStore.kt:84-88`
(`.tmp` + `fd.sync()`), `MemoirApplication.kt:50-51` (`.tmp` + `fd.sync()`) all stage-then-verify-then-install.
The vault itself is never at risk (export is read-only against `memoir.db`), so this is major rather
than blocker. **Decision D2 applies.**
**Plan (draft only):** change `MemoirStudio.writeExport` to render to an app-cache staging file
(`cacheDir/export-<uuid>.tmp`), `fsync`, verify (byte count + trailing-newline sanity check,
optionally SHA-256), then stream-copy the staging file into the SAF `OutputStream` in bounded chunks;
on any failure delete the staging file and surface "export incomplete" (see R-06). Files:
`core/MemoirStudio.kt` (staging + verify), `ui/MemoirViewModel.kt` (chunked copy, keep `use`), new
tests in `core/MemoirStudioTest.kt` + a fake-`ContentResolver` test asserting a fault injected mid-copy
leaves no partial user file and the staging file is cleaned up. Note: SAF has no cross-provider
atomic rename, so true atomicity at the user URI is impossible — the honest design goal is "verified
bytes before first SAF byte + staging file survives for retry" (the handbook's own Pack 2
prescription: "write to app-cache `.tmp` first, then stream into the SAF `OutputStream`").

#### R-05 — MAJOR — Export silently discarded when the voice orb is not IDLE (EX-02)
**Evidence:** `ui/MemoirViewModel.kt:78-82` — the command loop consumes from `Channel.UNLIMITED`
unconditionally and executes only `if (voiceController.state.value.orb == OrbState.IDLE)`; otherwise
the command is dropped with no error, no retry, and no user feedback. The export button is gated
only on `!state.loading` (`ui/ManuscriptScreen.kt:275-281`), with no orb-state gating, so the reachable
sequence is: user taps "Choose file and export Markdown" → picks a destination in the SAF picker →
`MainActivity.kt:78` calls `model.export(request, uri)` → the command is silently swallowed → no file
is created, no error banner appears, and `hasPendingExport` was already cleared
(`MainActivity.kt:77`), so there is nothing to retry. Every other `run {}` action shares the drop,
but export is the worst case because the user has already completed a file-picker interaction and
reasonably believes the export happened.
**Plan (draft only):** either (a) gate the export button on orb IDLE in `ManuscriptScreen.kt`
(disable + explain), or preferably (b) make the command loop not drop: wait for IDLE or execute
export commands unconditionally — export touches only `memoir.snapshot()` and holds no orb state,
so it need not be orb-gated at all (split the channel into orb-gated vs. ungated commands, or exempt
`writeExport`). Files: `ui/MemoirViewModel.kt` (loop + `run`/`export`), `ui/ManuscriptScreen.kt`
(button gating if option (a)). **Tests:** a ViewModel test driving `export()` while orb is `SPEAKING`
and asserting the write still happens (or the button is disabled with a reason, per the chosen fix);
a regression test that a dropped command surfaces an error instead of vanishing. **Fix shape is a
decision for Glenn** (exempt export vs. disable the button; the latter leaves the silent-drop hazard
in place for every other `run {}` command).

#### R-06 — MAJOR — Mid-write failure leaves a partial file and the user is never told (EX-03)
**Evidence:** `ui/MemoirViewModel.kt:100-103` + `core/MemoirStudio.kt:243-247` + `core/MemoirStudio.kt:261-272`
(`operation` catch). If `stream.write` throws halfway, the exception propagates through `use` (a
close-time exception can mask the original) into `operation`'s `catch (failure: Exception)`, which
sets `state.error = failure.message ?: "The operation failed"` — the raw provider message, shown in
the `MainActivity` error banner. Nothing distinguishes "render failed, your file was never touched"
from "write failed halfway, the file at your chosen location is incomplete"; nothing attempts cleanup
or offers retry; the success reply (`MemoirStudio.kt:246-247`, "Exported …") is correctly withheld,
but the user is left with a corrupt file they may trust. The invalid-URI case is handled (`:103`
`error("Cannot open the selected export file")` → same catch → banner), but the message does not
distinguish a revoked permission from a deleted file from a full disk.
**Plan (draft only):** in `MemoirViewModel.kt`, catch write-phase failures separately from
render-phase failures and report "Export did not complete — the file at \<name\> may be incomplete.
Please export again."; attempt `DocumentsContract.deleteDocument` best-effort cleanup of a partially
written fresh file only when the URI was newly created (never delete a pre-existing file the user
chose to replace). **Tests:** fake `ContentResolver` whose stream throws after N bytes; assert the
surfaced error names incompleteness and no success reply is set. Pairs with R-04 (D2).

#### R-07 — MAJOR — No rich-text runs: bold/italic structure is unparsed and unrecoverable from storage (FO-2)
**Evidence:** no Markdown parser in `android/app/build.gradle.kts` dependencies; `ui/ManuscriptScreen.kt:367,430,503`
(plain text field in, plain `Text` out — no `AnnotatedString`/bold/italic rendering anywhere);
test fixtures use only plain sentences (`editor/MemoirExporterTest.kt:25-28`).
Because `polishedMd`/`summaryMd` are never parsed, emphasis the user typed as Markdown is
indistinguishable from literal asterisks, and emphasis the exporter adds (`**Years:**`, `*Era:*`)
exists only in the rendered string. A PDF builder needs `TextRun(bold)` to set a bold `Typeface`; a
DOCX builder needs `<w:b/>` runs; an EPUB builder needs `<strong>`/`<em>` — none can be derived
reliably from the stored string without a parser, and a parser retrofitted onto free text will misread
literal `*`s (e.g. in verbatim speech).
**Plan (draft only):** in `ManuscriptBuilder` (R-01), add a small dependency-free inline parser for an
explicit subset (`**bold**`, `*italic*`, `` `code` ``, escaped literals; links/images deferred to R-08)
applied to `polishedMd`/`summaryMd`/`notesMd` after pseudonym substitution; `ParaStyle` from block
context (first paragraph after a heading → `FIRST_LINE_NO_INDENT`). **Tests:** parser unit tests —
nested/adjacent runs, unmatched `*` left literal, `**Years:**`-style exporter-added markup never
double-parsed, pseudonym-substituted names inside bold runs survive; golden AST fixture asserts run
boundaries. Check the parser subset against a real vault sample before locking it (test fixtures use
plain sentences only; whether real `polishedMd` contains emphasis is unverified).

#### R-08 — MAJOR — No `Figure`: memoir content has no images, captions, or alt text at all (FO-3; PO-06 folded)
**Evidence:** `schema/memoir_v1.sql:25-42` (`chapters`/`scenes` — no image column); `data/Models.kt:21-24`
(no image field); content grep for `Bitmap|Figure|altText` = zero; only media is audio
(`Models.kt:18`, `schema/memoir_v1.sql:17`). Corollary (PO-06): Pack 7's 300 DPI check is vacuous
today — memoirs are text + audio, so there is nothing to be blurry. That is genuinely good news for
print readiness, but it is also a capability boundary: the moment a user wants a photo in their
memoir, the schema, the AST, and the exporter all need an image model that does not exist.
Pack 1 `Figure(assetPath, caption, altText)`, Pack 7 (300-DPI audit, downsampling), and Pack 8 (EPUB
`cover-image`, PDF/UA tagged alt text) are all unimplementable against the current model.
**Plan (draft only):** D1 sub-decision for Glenn — (a) ship text-only fan-out with `Figure` in the AST
but no producer (builders skip it; golden fixture includes one `Figure` to prove the path), or (b)
add a `scene_images`/`chapter_images` table + schema migration + workbench picker first. If (b):
`Figure` holds a relative `assetPath` + `caption` + `altText` (alt mandatory, per Pack 7/PDF-UA),
images downsampled at export (300 DPI print / 1600 px EPUB edge — the latter labelled rule-of-thumb
per C4). **Tests:** golden fixture with one figure → assert `<img alt="…"/>` in EPUB XHTML,
`<w:drawing>`/image part in DOCX, scaled `Bitmap` draw in PDF; missing-file test fails loudly, never
silently drops the figure. When photos land, add a DPI gate at export (warn/block below threshold)
and a `figures` table (`scene_id, asset_path, sha256, alt_text, width_px, height_px`).

#### R-09 — MAJOR — `BlockQuote` and `SceneBreak` missing as types; appendix quotes are export-time string prefixes (FO-4)
**Evidence:** `editor/MemoirExporter.kt:124-137` (`appendAppendix` builds `> verbatimText` +
`> speaker · confidence · utterance #` strings); `:98,130` (`---` used only as footer/appendix
dividers); `:116-121` (scenes emitted with no separator between them).
The verbatim-source appendix is the closest thing to `BlockQuote` in the app, but it is not one: the
quote, its speaker, its confidence, and its utterance id are concatenated into Markdown at render
time, so an EPUB builder cannot emit `<blockquote>` with a `<cite>`, a DOCX builder cannot apply the
`Quote` named style, and a PDF builder cannot indent/italicise it as a unit — each would have to
re-parse `> ` lines. Likewise, scenes have no typographic break at all, so a paginator cannot honour
Pack 1's "store `SceneBreak`, never `<br><br>` spacers" rule. Both map cleanly from data the vault
already holds.
**Plan (draft only):** `ManuscriptBuilder` (R-01) maps each appendix source to `BlockQuote(text =
verbatimText, attribution = "speaker · confidence · utterance #id")` and inserts `SceneBreak` between
consecutive scenes within a chapter (and optionally before the appendix); Markdown renderer emits them
as `> …` / `* * *` (or `---`) to preserve current output shape where compatible — any output change is
a deliberate, tested decision, not drift. **Tests:** golden AST fixture asserts `BlockQuote`
count/attribution and `SceneBreak` positions; Markdown regression test pins the emitted quote/break text.

#### R-10 — MAJOR (blocker for the EPUB half of D1) — No EPUB/OCF/ZIP code; every Pack 4 contract item absent (FO-6)
**Evidence:** zero `ZipOutputStream|ZipEntry|EPUB|mimetype|container.xml|package.opf|nav.xhtml|OCF`
hits in `android/`; no `java.util.zip` import anywhere in main code.
An EPUB 3.3 file is a strict ZIP, and every load-bearing rule is currently unmet: (1) `mimetype` must
be entry #1, `ZIP_STORED`, exactly 20 bytes (`application/epub+zip`, no trailing newline) — nothing
writes it; (2) no `META-INF/container.xml` pointing at the OPF; (3) no `EPUB/package.opf` with
`<manifest>`, `<spine>`, or the required `dcterms:modified` UTC timestamp; (4) no `nav.xhtml` with
`properties="nav"` TOC; (5) no XHTML5 strictness — unclosed `<br>`/`<img>` or a raw `&` from verbatim
speech would crash a reader's XML parser; (6) no `dc:identifier` (`urn:uuid:` — the app has no
publication UUID; DB row ids are not identifiers); (7) no ebook CSS at all, so Pack 4's relative-`em`/
no-hardcoded-black Dark-Mode rule has no home. The Kotlin gotcha that will bite first: for
`ZipEntry.STORED`, `size`, `compressedSize`, and `crc` (via `CRC32`) must be set **before**
`putNextEntry()` — Python's `zipfile` does this automatically, Kotlin does not (handbook §6, verified
real per C10). No dependency is needed (`java.util.zip` is stdlib).
**Plan (draft only):** new `editor/EpubMemoirExporter.kt` — pure-`ZipOutputStream` writer in handbook
§6 order: `mimetype` (STORED, CRC32/size set first) → `META-INF/container.xml` →
`EPUB/package.opf` (manifest lists every file under `EPUB/`; spine = chapter order;
`dcterms:modified` UTC now; `dc:creator`/`dc:language` from R-03; `dc:identifier urn:uuid:<random>`) →
`EPUB/nav.xhtml` (TOC + landmarks) → `EPUB/chNN.xhtml` per chapter (strict XHTML5: self-closed voids,
`&amp;` escaping, control-char strip per R-11) + one small relative-`em` stylesheet, no fixed colours.
**Tests:** OCF-order unit test exactly as the handbook's Pack 9 prompt prescribes (entry #0 is
`mimetype`, `ZIP_STORED`, 20 bytes, `container.xml` present); manifest/spine completeness test
(every `EPUB/` entry listed, spine order = chapter order); malformed-input test (verbatim text
containing `&`, `<`, control chars, emoji) produces well-formed XHTML.

#### R-11 — MAJOR — No DOCX package: 5-part minimum, named styles, twips, `xml:space`, control-char sanitisation all absent (FO-7)
**Evidence:** zero `docx|WordprocessingML|XmlSerializer` hits; zero hits for control-char
stripping/sanitisation; `editor/MemoirExporter.kt:19-33` (`PseudonymSubstitutor` is a regex over plain
rendered text — it would corrupt XML if run after serialisation).
A `.docx` is an OPC ZIP needing the 5-part minimum (`[Content_Types].xml`, `_rels/.rels`,
`word/_rels/document.xml.rels`, `word/styles.xml`, `word/document.xml` — verified correct per C10),
and none of the five exists. Beyond the package: no named styles, so Word's Navigation Pane and
auto-TOC would be empty (Pack 5's core rule — headings must be `w:pStyle Heading1/Heading2`, not
direct formatting); no `xml:space="preserve"` on `<w:t>`, so Word silently collapses spaces around
italic runs; no `<w:sectPr>` twips geometry (6×9" = 8640×12960, verified per C10); no
`<w:pageBreakBefore/>` chapter starts (the current Markdown uses blank lines, which Pack 5 explicitly
forbids as a substitute); and no XML 1.0 control-char strip (bytes 0x00–0x08, 0x0B, 0x0C, 0x0E–0x1F
must go before `word/document.xml` is written, or Word reports "Corrupt file") — verbatim speech is
user-dictated text and is exactly where a stray control char will come from. The
Markdown→WordprocessingML parse is unavoidable: `polishedMd`/`summaryMd` are raw strings, so the DOCX
builder needs the same inline parser as R-07 plus block mapping (`#`→`Heading1`, `##`→`Heading2`,
`###`→`Heading3`, `> `→`Quote`, `---`→break). One sequencing constraint: pseudonym substitution must
run **before** AST/XML construction — running it over emitted XML would rewrite tag contents and
attribute values.
**Plan (draft only):** new `editor/DocxMemoirExporter.kt` — dependency-free pure-ZIP writer (no Apache
POI; the handbook's "25+ MB" POI figure is plausible but unsourced per C10 — the decision is "stdlib
ZIP", not "POI is too big"): emit the 5 parts; `styles.xml` defines `Normal`, `Heading1`, `Heading2`,
`Heading3`, `Quote`; every paragraph carries `w:pStyle`; every `<w:t>` carries `xml:space="preserve"`;
chapter headings get `pageBreakBefore`; `<w:sectPr>` sets 8640×12960 twips; shared sanitiser (with
R-10) strips forbidden control chars and escapes XML before any part is written; substitution order is
substitute → parse to AST → serialise. **Tests:** ZIP-structure test (5 parts present, `_rels` targets
resolve); styles test (every heading paragraph has `w:pStyle`, no direct-format headings); whitespace
test (italic run with leading/trailing space round-trips); control-char test (0x00–0x1F in verbatim text
stripped, tab/LF/CR kept); LibreOffice-open smoke in CI if available.

#### R-12 — MAJOR — Markdown is the only export and it is lossy-only; no import path back, and metadata survives only as a footer string (FO-8)
**Evidence:** single export path — `MainActivity.kt:68,174` (`text/markdown` only),
`ui/ManuscriptScreen.kt:280` button label `"Choose file and export Markdown"`, `MemoirExportRequest`
has no format field (`Models.kt:62-64`); no Markdown→vault import — the only `importModel` in the app
imports GGUF models (`MainActivity.kt:64`, `ui/MemoirViewModel.kt:92-94`); footer is the sole metadata
carrier, `MemoirExporter.kt:97-107` (`*Exported <ts> · Confidence tags: VERIFIED, FUZZY · Era range:
1990–2003 · Pseudonyms: off*`).
Per-utterance confidence survives only inside the optional appendix (`:136-137`, speaker · confidence ·
utterance #); per-scene years survive only as a `**Years:**` line (`:119`); and entity relationships,
`notesMd`, mention years/ages, open loops, session preset, `audioPath`/`startMs`/`endMs`, and
`sourceUtteranceIds` linkage are flattened or dropped entirely — the exported file cannot rebuild the
vault, and there is no code that tries. That is fine for an archival backup (Pack 1's format matrix
explicitly blesses Markdown/JSON for backup/Git-diff), but it makes Golden Rule 1 load-bearing for the
new work: if PDF/EPUB/DOCX are built by converting the rendered Markdown string, every loss above is
baked into all three formats plus fresh Markdown-parsing drift.
**Plan (draft only):** architectural rule enforced in code review + one test, not a feature:
`Pdf/Epub/DocxMemoirExporter` constructors take `Manuscript` (R-01), never `String`; add a test
asserting no new exporter calls `MemoirExporter.export()`; document in `docs/` which fields are
exportable vs vault-only (audio paths, mentions, open loops, entity notes stay vault-only unless R-08/
R-03 extend the AST); do **not** add YAML frontmatter to the Markdown export without an escaping rule
(Pack 1 warns unescaped frontmatter is the Markdown failure mode — currently there is no frontmatter
at all, which is the safe state). **Tests:** round-trip honesty test — export Markdown, assert the
footer aggregates but per-utterance audio paths and open loops are absent by design (documents the
contract rather than pretending round-trip exists).

#### R-13 — MAJOR — No front matter, no TOC, no recto chapter starts (Pack 8) (PO-03)
**Evidence:** `editor/MemoirExporter.kt:83-93` — output is `# <title>`, then `## <chapter>` /
`### <scene>` blocks, then optional appendix; no half-title, title page, copyright (verso) page,
dedication, or table of contents anywhere in the function. `schema/memoir_v1.sql:25-31` — chapters
have only `title/era_label/summary_md`; no front-matter entity exists. No pagination exists (see
R-02), so Roman-numeral front matter (i, ii) and "Chapter 1 starts on Arabic p.1, recto/odd page" are
unimplementable in the current output.
A KDP/Ingram interior is not a flat Markdown dump: front matter is paginated separately (Roman
numerals), Chapter 1 restarts at Arabic 1 on a right-hand page, and a TOC is expected. MemoirForge's
export has the raw ingredients for a TOC (ordered chapters + scenes) but emits none, and it has no
place to put a dedication or copyright notice — the two things a memoir most needs on its copyright
page (author, year, "all rights reserved" / pseudonym note) have no field to live in (see R-03).
Major rather than blocker because the chapter/scene structure itself is sound; it is the
book-architecture wrapper that is missing.
**Plan (draft only):** extend the `book_metadata` record (R-03) with `dedication`,
`copyright_notice`, `about_author_md`; `MemoirExporter` (or the future PDF exporter) emits a
generated TOC from the ordered chapter/scene list and a front-matter block when metadata is present;
PDF paginator (R-02) implements Roman front matter + Arabic restart + recto enforcement (insert blank
verso when a chapter would start even). **Tests:** TOC lists every chapter/scene in export order;
front matter omitted cleanly when metadata is empty; chapter-start parity test on the golden fixture.

#### R-14 — MAJOR — No cover art: no cover-image field, no 1600×2560 asset (Pack 8) (PO-04)
**Evidence:** no cover-image column in `schema/memoir_v1.sql` or field in `data/Models.kt`; no image
field of any kind (see R-08). `manifests/assets_manifest.json` lists only UI art: `splash_title`,
`tab_*` backgrounds, launcher icon, and `store/play_store_icon_512.png` +
`store/feature_graphic_1024x500.png` (Play Store assets, dimensions from filenames — actual pixel
dimensions not verified by header read). `android/app/src/main/res/drawable-nodpi/` holds `.webp`
splash/tab backgrounds and the launcher foreground only.
Pack 8 requires a print wrap-around cover PDF (separate from the interior — never page 1 of it) and,
for EPUB, a 1600×2560 px JPG flagged `properties="cover-image"`. MemoirForge has no cover concept at
all: nothing the user uploads, nothing generated, nothing at the right aspect ratio. The existing art
is app chrome and store marketing, at the wrong sizes and wrong purpose; reusing the 1024×500 feature
graphic as a book cover would be both the wrong aspect ratio and far below print resolution.
**Plan (draft only):** add `cover_image_path` + `cover_image_sha256` to the `book_metadata` record
(R-03); SAF image picker in Manuscript/Settings to attach a cover (validate ≥1600×2560, warn below
300 DPI at 6×9"); new `editor/CoverExporter.kt` — full-wrap PDF from trim + spine (R-02) + bleed,
front/back/spine layout with 0.0625" spine-text safety margin; EPUB path (when built) embeds the same
image as `cover-image`. **Tests:** undersized-cover rejection/warning; wrap-width math test
(2×(bleed+trim)+spine); cover-image SHA-256 round-trip test.

#### R-15 — MAJOR — Fonts: system fonts only, no bundled typeface, no embedding path (Pack 7) (PO-05)
**Evidence:** `android/app/src/main/res/` has no `font/` directory; `android/app/src/main/assets/`
contains only `lexical_seed.db` — zero TTF/OTF anywhere. `android/app/src/main/res/values/themes.xml`
is a bare `android:Theme.Material.NoActionBar` (3 lines); `MainActivity.kt:42-45` sets only a dark
`colorScheme` (hardcoded palette colors) and uses default `MaterialTheme.typography` — i.e. platform
Roboto, nothing embedded, nothing licensed for print. `android/app/build.gradle.kts` has no font
dependency.
Pack 7's rule is "never assume Helvetica/Times/system fonts exist on a print RIP; embed a subset of
every TTF/OTF, licensed for embedding (SIL OFL / Apache 2.0)." Today a future PDF exporter would have
exactly two bad options: rely on Android system fonts (unembeddable, unlicensed-for-print, and absent
on the RIP) or rasterize text. There is also no 100%-K-black body-text rule and no PDF/A story — both
vacuous until a PDF exists, but the font decision must precede the PDF, not follow it, because the
paginator's line metrics depend on the chosen face.
**Plan (draft only):** pick one OFL serif + one OFL sans (record license files under
`android/app/src/main/assets/fonts/`); new `editor/PrintTypography.kt` — type scale (11 pt serif body,
1.35× leading per Pack 6's 6×9" row), 100% K black for body text; PDF exporter embeds subsets (verify
with the book's pypdf font audit in CI); `PrintDocument` preview uses the same faces so screen matches
print. **Tests:** font files present + OFL license files present (contract test in the style of
`ProjectContractTest.assetManifestReferencesOnlyShippedAssets`); rendered-PDF font audit asserting zero
unembedded fonts on the golden fixture.

#### R-16 — MAJOR — No golden-manuscript fixture or structural contract test (CI-01)
**Evidence:** `android/app/src/test/kotlin/com/sovereign/memoirforge/editor/MemoirExporterTest.kt:1-136`
(whole file, 6 tests); `find` for `*golden*` / `*fixture*` and `android/app/src/test/resources` — zero
hits anywhere in the repo. All 6 tests assert `contains(...)` fragments (e.g. `:40-47` heading order,
years, footer fields) — never full-string equality against a checked-in expected `.md`. There is no
deterministic golden manuscript: no Unicode accents/quotes in any input (the only non-ASCII in the
file is the exporter's own `–`/`·` format characters in expected strings), no long heading (longest
title is `"John Doe at the garage"`, `:72`), no embedded image (N/A for Markdown, but no image/link
case either), no empty-vault export, no multi-chapter ordering beyond 2 chapters / 2 scenes / 1
utterance (`:19-31` is the largest fixture in the file).
Pack 9's printed `test_epub3_ocf_contract` maps to a Markdown structural contract — `#` title first,
`##` chapters in `orderIndex` order, `###` scenes present, `## Appendix · Verbatim Sources` present iff
`includeAppendix` and sources exist, metadata footer present iff `includeMetadata`. The printed
`test_pdf_export_integrity` maps to: headings present + at least one verbatim appendix line present +
footer fields (`Confidence tags:`, `Era range:`, `Pseudonyms:`) present. Neither exists.
**Plan (draft only):** add `android/app/src/test/resources/golden/memoir-golden.md` (checked-in expected
output, built from a fixture with Unicode — e.g. `Renée`, curly quotes, a 200-char heading — plus an
empty-vault case and a pseudonym-on case) and `MemoirExporterGoldenTest.kt` that builds the same snapshot
programmatically, calls `MemoirExporter.export(..., exportedAt = 0L)`, and asserts exact string equality;
add a structural-contract test asserting heading hierarchy/order and footer presence independent of the
golden bytes so a formatting change fails loudly in exactly one place. CI needs no change —
`testDebugUnitTest` already runs it (see §4).

#### R-17 — MAJOR — Pseudonym non-leakage is only partially pinned (CI-02)
**Evidence:** `android/app/src/test/kotlin/com/sovereign/memoirforge/editor/MemoirExporterTest.kt:60-88`
(`pseudonymExportCoversTitlesScenesAndAppendixWithoutMutatingVault`). What is covered: exact
substituted strings in title (`:77`), scene (`:78-79`), appendix (`:81-82`), and vault immutability
(`:84-88`). What is **not** covered: the only negative assertion is a single
`assertFalse(markdown.contains("John Doe"))` (`:83`). There is no assertion that *no* real name from
the entity table appears anywhere (no loop over `snapshot.entities` asserting absence of each
`realName` in any case), no bare-`"John"` / `"JOHN"` assertion, and no pseudonym case for chapter
`eraLabel` / `summaryMd` (summary `"John Doe arrives."` at `:71` is rendered but never asserted),
unbound scenes, or selected-chapter export with pseudonyms on. The footer is in the asserted output
(request defaults `includeMetadata = true`, `data/Models.kt:62-65`) so the footer is covered by the
one `assertFalse` — but only for the two-word form.
This is the Markdown analogue of `epubcheck` — the one preflight scan that *should* exist for this
format, since a leaked real name in an exported memoir is a privacy failure, not a cosmetic one. A
regression that substitutes only the longest form, or that adds a new footer/appendix field containing
a raw name, passes today.
**Plan (draft only):** extend the existing test (or a new `MemoirExporterNonLeakageTest.kt`) to, for
every entity, assert `!markdown.contains(realName)` case-insensitively across the whole output, with
fixtures placing real names in every rendered field (title, chapter title/era/summary, scene
title/body, appendix verbatim + speaker line, unbound scenes, selected-chapter mode). Keep the existing
exact-string positive assertions.

#### R-18 — MAJOR — No `integrity_check` / SHA-256-manifest gate for the shipped seed DB (CI-04)
**Evidence:** `etl/build_seed_db.py:113-165` — verification is FTS5 `MATCH 'sharp'` (`:117-121`), FTS5
`integrity-check` pseudo-command (`:121`, `:163` — this rebuilds/checks the FTS index, it is **not**
`PRAGMA integrity_check`), and `PRAGMA foreign_key_check` (`:122`, `:164`). Repo-wide grep for
`integrity_check` / `PRAGMA integrity` returns zero hits outside those FTS lines. The script prints
only size (`:185`, `... bytes`), no SHA-256; no manifest file exists. The only byte gate is CI's `cmp`
(`ci.yml:30-31`, see §4).
This is Pack 9's ETL-side gap verbatim (handbook notes C6 names the same shape for LexiForge). `cmp`
catches a *drifted* committed blob, but nothing records the expected hash, nothing verifies page-level
DB integrity, and a corrupt-but-same-length regeneration would pass the FTS spot-checks (they query a
handful of rows) while shipping a damaged seed.
**Plan (draft only):** in `etl/build_seed_db.py`, after the atomic copy (`:175-180`), run `PRAGMA
integrity_check` (expect `ok`) on the staged file, compute SHA-256, and write/verify a checked-in
manifest (e.g. `etl/lexical_seed.sha256` or a `manifests/` entry); add a CI step (or extend the existing
`cmp` step) asserting the regenerated hash matches the manifest. Runtime already has a partial gate —
`LexicalRefDatabase.kt:12` runs `PRAGMA quick_check` on open — so the ETL gate closes the build side,
not the run side.

### Minors

#### R-19 — MINOR — Hyphen/underscore word-boundary over-substitution in pseudonyms (EX-04)
**Evidence:** `editor/MemoirExporter.kt:23-26` — the substitution regex uses
`(?<![\p{L}\p{N}])` / `(?![\p{L}\p{N}])` lookarounds. `-` and `_` are neither `\p{L}` nor
`\p{N}`, so they count as boundaries. With entity `Mary → Jack`, text `Mary-Jane` becomes
`Jack-Jane` and `Mary_Jane` becomes `Jack_Jane` — a hyphenated/compound name is half-substituted
(corrupting the text and partially defeating the pseudonym's purpose for the surviving half). The
existing test only covers the no-separator case (`"JohnDoe stayed"` unchanged,
`MemoirExporterTest.kt:52-56`). Possessives (`"John Doe's"` → `"JD's"`) and `C.J.`/`O'Brien` are
correctly handled and tested.
**Plan (draft only):** extend the boundary classes to treat `-` and `_` as word characters for the
lookaround (e.g. `(?<![\p{L}\p{N}_-])`), or match an optional trailing `(-[\p{L}]+)?` segment as part
of a compound name. Add cases to `MemoirExporterTest.kt` (`"Mary-Jane"`, `"Mary_Jane"`,
`"Anne-Marie"` as an entity vs. `"Anne"` as an entity).

#### R-20 — MINOR — Export is unbounded whole-document-in-RAM, twice over; no streaming bound, no stress test (EX-05 + CI-05)
**Evidence:** `editor/MemoirExporter.kt:88-113` builds the entire document in one `StringBuilder`,
returns `body.toString()`; `core/MemoirStudio.kt:244` holds that `String`;
`ui/MemoirViewModel.kt:101` then allocates a second full copy as
`markdown.toByteArray(Charsets.UTF_8)` before a single `write()`. `data/MemoirDatabase.kt:317`
`snapshot()` loads the *entire* vault (all sessions, utterances, chapters, scenes, entities, loops,
mentions) into memory lists first. There is no size check, no chunked write, and the
`writeExport(request, write: (String) -> Unit)` signature (`MemoirStudio.kt:243`) forces the full
`String` to exist before writing can start — Pack 9's "stream big books on bounded RAM" rule is
structurally unimplementable without a signature change. Largest export fixture anywhere is
`MemoirExporterTest.kt:19-31` (2 chapters, 2 scenes, 1 utterance); no test creates more than a
handful of scenes/utterances; no 500-page-equivalent fixture exists.
Minor, not major: there is no evidence memoirs at this scale exist or are expected (the app is a
personal memoir studio, not a book pipeline), and a `StringBuilder` is fine for realistic sizes. A
single turn is capped at 16,384 chars (`MemoirStudio.kt:139`) but scene/session counts are unbounded,
so a lifetime memoir is plausibly multi-MB (String + byte[] + builder ≈ 3× the document in RAM) —
uncomfortable on a 4 GB Moto G, not yet a demonstrated OOM.
**Plan (draft only):** introduce a streaming overload — `MemoirExporter.exportTo(appendable: Appendable,
…)` emitting chapter-by-chapter, and a `writeExportStreaming` path that writes the staging file
incrementally; keep the `String` API for tests. Add a stress test generating a large synthetic vault
(e.g. 200 chapters × 5 scenes, or 500 scenes × 8 KB) asserting export completes and output contains
first/last headings (optionally with a generous time/memory bound, not a hard perf gate). Only promote
to a CI gate if it ever gets slow.

#### R-21 — MINOR — Per-match linear entity scan inside the substitution hot loop (EX-06)
**Evidence:** `editor/MemoirExporter.kt:36-40`: `regex.replace(text) { match ->
replacements.firstOrNull { it.realName.equals(match.value, ignoreCase = true) } … }` — an O(entities)
scan per match, on top of a single alternation regex whose size grows with the entity count (rebuilt
per export at `:21-31`). Worst case is O(text positions × entities + matches × entities). No map from
lowercase real name → entity is built, although the information is already in hand.
**Plan (draft only):** build `replacements.associateBy { it.realName.lowercase(Locale.ROOT) }` once in
`PseudonymSubstitutor` and look up by `match.value.lowercase(Locale.ROOT)` — O(1) per match. Add a
perf test with ~200 entities over a large scene asserting substitution completes within a generous bound.

#### R-22 — MINOR — An asset manifest exists, but it is UI-only, hash-free, not read at runtime, and memoir content references no assets (FO-9)
**Evidence:** `manifests/assets_manifest.json` (40 lines: `schema_version 2`, palette, `screens` webp
backgrounds, launcher, preset icons, `micro_sfx` ogg files; **zero** `sha256`/hash fields);
`core/ProjectContractTest.kt:106-` (`assetManifestReferencesOnlyShippedAssets` — verifies every
`android/`/`store/` path exists on disk, nothing more); grep for `assets_manifest` in main Kotlin =
zero hits (the manifest is a repo contract checked by a test, not loaded by the app); export never
references any asset — `audioPath` appears in `Models.kt:18` but never in `MemoirExporter.kt`.
Pack 1 wants SHA-256-hashed embedded assets with relative manifest keys so offline exports never
break when Android moves cache directories. The existing manifest satisfies the *shape* (relative repo
paths, schema version) for UI chrome only, and it proves the repo already thinks in manifests — but it
hashes nothing, the app never reads it, and memoir content has no assets to manifest (R-08) and its
one media reference (utterance audio) is an opaque path string the exporter ignores.
**Plan (draft only):** no change now; when R-08 lands, add a separate content-asset section (or file)
with `{relativeKey, sha256, bytes}` per embedded asset, computed with the existing `MessageDigest`
SHA-256 helper already used for GGUF models (`MemoirApplication.kt:48`, `ai/ModelStorageManager.kt:72`)
— do not retrofit hashes into the UI manifest as a drive-by. **Tests:** extend
`ProjectContractTest.assetManifestReferencesOnlyShippedAssets` (or a new content-manifest test) to
assert every referenced content asset exists and its SHA-256 matches; export test asserts an asset
whose file is missing fails loudly.

#### R-23 — MINOR — Export drops open loops and radar: no "unresolved questions" back matter (Pack 8) (PO-08)
**Evidence:** `data/Models.kt:72-80` — `VaultSnapshot` carries `openLoops` and `mentions`;
`editor/MemoirExporter.kt:66-104` — `export()` never references `snapshot.openLoops` (or `mentions`);
`ui/ManuscriptScreen.kt` "Radar" section displays them in-app only.
A memoir's honest back matter includes what is still unknown — Pack 8 lists appendix/sources/endnotes/
index/about-the-author as back matter, and MemoirForge's open loops (unresolved questions,
priority-tagged) are the natural "questions I still carry" appendix. Today they vanish at export: the
printed book would silently present a resolved narrative while the vault knows otherwise. Minor because
it is an omission of optional back matter, not a correctness defect, and because including it is a
product choice (some authors would not want it in print).
**Plan (draft only):** add `includeOpenLoops: Boolean = false` to `MemoirExportRequest` (default off —
print is a product decision, not a default leak of unfinished threads), render a
`## Appendix · Open Questions` section ordered by priority when enabled. **Tests:** default export
excludes loops; enabled export lists them in priority order.

#### R-24 — MINOR — Determinism is test-pinned but never golden-compared; production output is never byte-identical (CI-06)
**Evidence:** `MemoirExporter.export(..., exportedAt: Long = System.currentTimeMillis())`
(`MemoirExporter.kt:69`); production caller `MemoirStudio.writeExport` (`MemoirStudio.kt:243-244`)
passes no `exportedAt`, so the footer timestamp (`MemoirExporter.kt:98-99`) differs on every run. All
three test calls pin `exportedAt = 0L` (`MemoirExporterTest.kt:35, 73, 101`) — good — but tests assert
fragments only, so determinism itself (same input → same bytes) is never asserted. Sorting is
deterministic by construction (chapters by `orderIndex` then `id`, scenes by `yearStart`/title/`id`,
`MemoirExporter.kt:74-79`), which is why this is minor.
**Plan (draft only):** in the golden test from R-16, assert `export(a) == export(a)` with pinned
`exportedAt`, and assert two exports with different `exportedAt` differ *only* in the footer line. No
production change needed (the timestamp is a feature, not a bug) — the golden test just passes
`exportedAt` explicitly, as existing tests already do.

#### R-25 — MINOR — ETL has no test suite and its byte gate is SQLite-version sensitive (CI-07)
**Evidence:** `etl/` contains only `build_seed_db.py` (no `test_*.py` anywhere in the repo); CI runs the
ETL as a bare script (`ci.yml:27-28`, exit code is the only gate) with `setup-python@v5` Python 3.11
(`ci.yml:22-25`) and whatever SQLite that interpreter bundles — no pinned SQLite version. The script
deletes and rebuilds the DB on every run (`build_seed_db.py:108-109`), so a SQLite-version change that
alters file bytes breaks the `cmp` gate (`ci.yml:30-31`) with no indication whether the content or the
toolchain changed.
**Plan (draft only):** add a small Python test (or a `--self-check` mode) asserting row counts + the
FTS checks independently of the build, and pin/record the SQLite version in CI (e.g. echo
`sqlite3.sqlite_version` in the ETL step, or assert it matches the version recorded in the manifest
from R-18). Fold into the R-18 PR if convenient.

#### R-26 — MINOR — WO-005 manifest claim is stale on main: `.webp`/`.ogg` references are back (coordinator-added)
**Evidence:** `manifests/assets_manifest.json` at main `d73a788` contains 11 `.webp`/`.ogg` references
(splash/tab backgrounds, launcher foreground, micro-SFX); `docs/WO-005_REMEDIATION.md` AUD-P2-05
claims the manifest was "rewritten to shipped reality only… zero `.webp`/`.ogg` references". Commit
order explains it: the P2-05 rewrite landed in `3a2c1a2` (`fix(wo-005b)`), and the assets integration
`d73a788` touched `manifests/assets_manifest.json` afterwards and re-expanded it. The remediation
claim was true on its branch and is stale on main. This is a docs-vs-main drift item, not a code
defect — the manifest's contract test (`ProjectContractTest.assetManifestReferencesOnlyShippedAssets`)
still passes because the referenced files do ship.
**Plan (draft only):** one-line-class docs fix: update the AUD-P2-05 row in `docs/WO-005_REMEDIATION.md`
(or a short note in `docs/MASTER_BLUEPRINT.md`) to record that the v0.1.0 asset bundle re-added
`.webp`/`.ogg` entries by design, and that the "zero references" claim describes the pre-bundle
manifest. No code change.

## 4. Verified clean (do not re-file)

- **WO-005 P2-13 (URI without request) — present.** `MainActivity.kt:70-79`: request rebuilt from
  `rememberSaveable` pending fields only `if (hasPendingExport)`; `uri != null && request == null` →
  `reportError("The export request was lost. Please export again.")`. Pending fields are
  `rememberSaveable` (`MainActivity.kt:55-60`), surviving config change/process death.
- **WO-005 P2-11 (duplicate real_name precedence + multi-word Title Case) — present.**
  `MemoirExporter.kt:20-31`: sort is length-desc, then `typePrecedence` PERSON(0) > PLACE(1) >
  EVENT(2) (`:44-48`), then `id`; `distinctBy { realName.lowercase(ROOT) }` keeps the precedence
  winner. `preserveCase` (`:50-66`) handles ALL-CAPS, all-lowercase, and multi-word Title Case
  word-wise. Covered by `MemoirExporterTest.kt:59-73` and `:126-139`.
- **Regex injection via real names — safe.** `Regex.escape(it.realName)` at `MemoirExporter.kt:24`;
  punctuation names (`C.J.`, `O'Brien`) tested at `MemoirExporterTest.kt:126-139`.
- **Vanished-chapter `error()` does not crash.** `MemoirExporter.kt:76-78`
  `error("The selected chapter no longer exists")` is thrown inside `MemoirStudio.writeExport`
  (`MemoirStudio.kt:243-244`), caught by `operation`'s `catch (failure: Exception)`
  (`MemoirStudio.kt:267-270`), surfaced as `state.error` in the banner. Render happens *before*
  `openOutputStream`, so a render failure never touches the user file.
- **No chapter/unbound duplication.** `MemoirExporter.kt:84-96`: chapter scenes render inside their
  chapters; unbound scenes render once in the `## Unbound scenes` section (only when `selected ==
  null`); `includedScenes` is used only for appendix/metadata counts, not body rendering.
  Single-chapter export correctly excludes unbound scenes and other chapters' appendix sources
  (tested, `MemoirExporterTest.kt:104-123`).
- **Orphaned-scene loss impossible.** `schema/memoir_v1.sql:36`: `scenes.chapter_id REFERENCES
  chapters(id) ON DELETE SET NULL`; `PRAGMA foreign_keys = ON` (`schema/memoir_v1.sql:2`,
  `MemoirDatabase.kt:17`); `deleteChapter` (`MemoirDatabase.kt:119`) has no UI caller — only a test
  asserts the nulling (`MemoirDatabaseTest.kt:103-104`).
- **Pseudonym coverage complete.** Title, chapter title/eraLabel/summary, scene title/body, appendix
  verbatim text all pass through `rendered()` (`MemoirExporter.kt:82, 114-126, 134-142`). The
  appendix's un-pseudonymised `source.speaker.name` (`MemoirExporter.kt:138`) is **not** a leak:
  `Speaker` is an enum with only `USER`/`ORB` (`data/Models.kt:8`), never a person's name. Metadata
  footer carries only enum names, years, and an applied/off flag.
- **No cascading re-substitution.** `Regex.replace` with a lambda is a single pass over the original
  text; a pseudonym that itself contains another entity's real name is not re-scanned.
- **Empty export is well-defined.** Zero chapters/scenes yields `"# <title>\n"` plus the metadata
  footer when enabled (`MemoirExporter.kt:97-113`) — a valid small file, never an empty or crashing
  export. Blank title falls back to the selected chapter title or `"Sovereign Memoir"` (`:82`).
- **Export runs off the main thread; success message only on success.** Command execution wrapped in
  `withContext(Dispatchers.IO)` (`MemoirViewModel.kt:80`); the "Exported …" reply is set only after
  `write()` returns (`MemoirStudio.kt:246-247`).
- **Name storage is normalised.** `upsertEntity` trims `realName` (`MemoirDatabase.kt:204`), so
  whitespace-padded names cannot silently fail to match.
- **Headings as outline source (Pack 8).** `MemoirExporter.kt:83` (`#` title), `:108` (`##` chapter),
  `:114` (`###` scene) — a strict, ordered heading hierarchy mapping 1:1 to PDF outline bookmarks /
  EPUB `nav.xhtml`. The one Pack 8 element that already exists in usable form.
- **Appendix as real back matter (Pack 8).** `MemoirExporter.kt:121-136` — `## Appendix · Verbatim
  Sources`, grouped per scene, each quote carrying `speaker · confidence · utterance #<id>`
  (`:132-134`). Utterance IDs are stable, provenance-preserving identifiers; the appendix is ordered,
  deduplicated (`distinct()` at `:123`/`:128`), and scoped correctly to the exported chapters.
- **Chapter order + era metadata.** `Chapter.orderIndex` with move up/down, `eraLabel` +
  `summaryMd` (`schema/memoir_v1.sql:25-31`), scene `yearStart/yearEnd` (`:33-42`) feeding the footer's
  `Era range: 1990–2003` (`MemoirExporter.kt:99`). Usable as TOC annotations and era front-matter material.
- **No chained lossy conversions exist today.** Exactly one exporter, Markdown-only; Golden Rule 1 is
  currently satisfied vacuously. The risk is entirely prospective (R-12).
- **Blueprint no longer overclaims EPUB.** `docs/MASTER_BLUEPRINT.md:49` reads "Pseudonym Vault Markdown
  export" (WO-005 AUD-P2-02 closed); the stale "Markdown/EPUB export" claim survives only as a quoted
  finding in `docs/AUDIT_REPORT_WO005.md:25,83-88`, a historical audit record, not a live claim.
- **No API-level blocker for the fan-out.** `PdfDocument` (API 19+) / `StaticLayout.Builder` (API 23+)
  predate `minSdk 26`; no new dependency is strictly required for PDF (framework), EPUB (stdlib
  `java.util.zip`), or DOCX (stdlib ZIP + `XmlSerializer`) — the work is code, not dependency surgery.
- **SHA-256 infrastructure exists for reuse.** `MessageDigest` SHA-256 helpers in
  `MemoirApplication.kt:48` and `ai/ModelStorageManager.kt:72,101` (GGUF model verification) — proven
  pattern, just not wired to memoir assets.
- **Export scope model is already fan-out-friendly.** Full-memoir vs single-chapter selection
  (`MemoirExportRequest.chapterId`, `Models.kt:62-64`; `MemoirExporter.kt:75-96`) maps directly onto
  per-chapter OPF spine entries and per-chapter `chNN.xhtml` files.
- **CI triggers have no branch gap.** `ci.yml:5-7` triggers on `push` + `pull_request` with **no
  `branches:` filter** — unlike the LexiForge GC-M7 gap, non-main-base PRs do get CI. Single workflow
  file, single `verify` job.
- **CI does exercise the export renderer.** `ci.yml:40-44` runs `./gradlew testDebugUnitTest lintDebug
  assembleDebug`, which includes all 6 `MemoirExporterTest` cases. The gap is the *kind* of coverage
  (R-16, R-17, R-04/R-06 coverage), not absence of the export path from CI.
- **CI runs the ETL + byte-for-byte seed check.** `ci.yml:27-31` — `python3 etl/build_seed_db.py` then
  `cmp etl/out/lexical_seed.db android/app/src/main/assets/lexical_seed.db`.
- **CI runs 16 KB ELF + zipalign verification.** `ci.yml:46-84` (readelf `LOAD` alignment ≥ `0x4000`,
  `zipalign -c -P 16`); artifacts uploaded on `always()` (`:86-94`).
- **ETL atomic copy (WO-005 P2-17) verified present.** `build_seed_db.py:175-180` — same-directory
  `lexical_seed.db.tmp` + `os.fsync` + `os.replace`. WO-005 remediation doc confirms 65,536-byte
  byte-identical regeneration.
- **ETL verification that does exist.** FTS5 `MATCH 'sharp'` ≥ 2 hits, FTS `integrity-check`,
  `foreign_key_check` empty (`build_seed_db.py:117-122`); memoir-schema smoke test with FTS
  update/delete trigger checks (`:127-165`), temp DB deleted after (`:183`).
- **Model-install atomicity is tested.** `ModelStorageManagerTest.kt:28-39`
  (`verifiedImportLandsAtomicallyAndIsDiscoverable`) and `:41-49` (wrong SHA-256 rejected, nothing
  published). Persona crash-recovery is tested (`PersonaStoreTest.kt:97`).
- **Runtime seed integrity gate exists.** `LexicalRefDatabase.kt:12` runs `PRAGMA quick_check` on open
  (note: `quick_check`, not full `integrity_check` — the ETL-side gap in R-18 stands).
- **300 DPI vacuous (Pack 7).** No images exist (R-08) — nothing to be blurry; no action needed until
  photos arrive.
- **Delivery channel exists.** SAF `CreateDocument("text/markdown")` export that "never changes
  memoir.db" — the export plumbing is real; only the print formats are missing.

## 5. Decisions for Glenn (not decided here)

- **D1 — Markdown-only vs PDF/EPUB/DOCX fan-out?** The handbook is the WO-006-shaped spec for
  upgrading `MemoirExporter` from Markdown-only to a canonical-AST fan-out (Packs 1/2/4/5), and the
  manuscript model is nearly 1:1 at chapter/scene level — but the work is a new subsystem (R-01
  first, then R-02/R-10/R-11, with R-07/R-09 inside R-01), not a small exporter tweak. If Glenn says
  Markdown-only, R-01–R-03 and R-07–R-15 all close as "deferred by decision" with no code change;
  if he says fan-out, recommended order is R-01 (AST + builder, Markdown re-expressed over it) →
  R-02/R-10/R-11 (one exporter PR each, each with its golden-fixture tests) → R-08 only if images
  are separately approved. Sub-decisions folded into D1: (i) text-only fan-out vs adding
  `Figure`/image support (R-08); (ii) author/language source — per-export fields vs a stored
  profile (R-03); (iii) stable per-memoir publication UUID vs per-build UUID (R-03).
- **D2 — SAF write atomicity?** Adopt Pack 9's `.tmp` + verify + stream-to-SAF shape (the handbook's
  own Pack 2 prescription, and the pattern already used by `ModelStorageManager`/`PersonaStore`/
  `MemoirApplication`) for `MemoirViewModel.export` / `MemoirStudio.writeExport`, or leave the
  direct-write path as-is? Note: SAF offers no cross-provider atomic rename, so the achievable
  guarantee is "verified bytes in a staging file before the first SAF byte, staging file retained for
  retry" — not true atomicity at the user URI. If Glenn declines, R-04 and R-06 close as accepted-risk
  with the partial-file behaviour documented in the export UI copy instead.
- **D8 — Print-on-demand scope?** Is KDP/Ingram print (Packs 6/7/8) in scope for any repo — a
  MemoirForge memoir-as-book is the obvious candidate — or is the whole print half reference-only for
  now? Print is nowhere on the roadmap: `docs/MASTER_BLUEPRINT.md` §5 lists Phases 0–5 and stops;
  `docs/WORK_ORDERS.md` covers only WO-001/WO-002; the words print, KDP, Ingram, PDF, EPUB, DOCX,
  trim, spine, and ISBN appear nowhere in the blueprint, work orders, or README as a goal — print is
  not deferred or rejected, it is simply absent. Every print finding (R-02 spine half, R-03, R-13,
  R-14, R-15) is contingent: if yes, sequencing is whether the PDF/EPUB/DOCX fan-out (D1) lands first
  as WO-006 with print geometry as WO-007, or as one combined print work order. If no, R-13–R-15
  close as "out of scope by decision".
- **EX-02 fix shape (for Glenn or the build coordinator).** Exempt export from the orb-IDLE gate
  (export touches no orb state) vs. disable the export button while the orb is busy. The former
  preserves the current UI; the latter is a one-line change but leaves the silent-drop hazard in place
  for every other `run {}` command.

## 6. Ranked implementation-PR plans (draft plans only — nothing built)

Suggested order: P1 → P3 → P5 → P4 → (D2) P2 → (D1) P6 → P7/P8/P9 → (D8) P10 → P11 → P12.

| Plan | Findings | Scope (draft) | Gating |
|---|---|---|---|
| **P1 — Golden fixture + structural contract + non-leakage tests** | R-16, R-17, R-24 | `MemoirExporterGoldenTest.kt` + `test/resources/golden/memoir-golden.md` (Unicode, 200-char heading, empty-vault, pseudonym-on cases; exact-string equality with `exportedAt = 0L`); structural-contract test (heading hierarchy/order, footer presence); per-entity case-insensitive non-leakage assertions across every rendered field. No CI change needed. | None — land first |
| **P2 — Atomic SAF write + failure surfacing** | R-04, R-06 | `MemoirStudio.writeExport` stages to `cacheDir/export-<uuid>.tmp`, fsync, verify (byte count + trailing-newline, optional SHA-256), chunked stream-copy into the SAF `OutputStream`; write-phase vs render-phase errors distinguished in the UI ("Export did not complete — the file may be incomplete"); best-effort `DocumentsContract.deleteDocument` cleanup for newly created URIs only. Tests: fake-`ContentResolver` mid-copy fault test; staging cleanup test. | **D2** |
| **P3 — Orb-gate exemption for export** | R-05 | Exempt export (or split orb-gated vs ungated commands) in `MemoirViewModel.kt`; optionally gate the button in `ManuscriptScreen.kt`. Tests: export while orb is `SPEAKING` still writes; dropped command surfaces an error. | Fix-shape decision (§5) |
| **P4 — ETL integrity gate + manifest + ETL tests** | R-18, R-25 | `PRAGMA integrity_check` on the staged seed + SHA-256 + checked-in manifest (`etl/lexical_seed.sha256`); CI asserts regenerated hash matches manifest; small Python self-check test; pin/record SQLite version in CI. | None |
| **P5 — Small export-correctness batch** | R-19, R-21, R-23, R-26 | Hyphen/underscore boundary fix + tests; `associateBy` lookup map + perf test; `includeOpenLoops` (default off) appendix section; remediation-doc note correcting the AUD-P2-05 manifest claim. | None |
| **P6 — Canonical AST + builder** | R-01, R-07, R-09 | `editor/CanonicalAst.kt` + `editor/ManuscriptBuilder.kt` (incl. inline-run parser for an explicit subset, `BlockQuote` mapping, `SceneBreak` insertion); Markdown renderer re-expressed over the AST with byte-identical output as the regression gate. Tests: golden AST fixture. | **D1** |
| **P7 — PDF exporter** | R-02 (PDF half) | `editor/PdfMemoirExporter.kt` (handbook §4 loop, mirrored gutters, heading lookahead, outline, `/Title`/`/Author`) + `PrintPageModel.kt` + `CoverCalculator.kt`. Tests: golden pagination page count, spine table, eligibility boundaries. | **D1** |
| **P8 — EPUB exporter** | R-10 | `editor/EpubMemoirExporter.kt` (OCF order, OPF manifest/spine, `nav.xhtml`, XHTML5 strictness, relative-`em` CSS). Tests: OCF-order test, manifest/spine completeness, malformed-input test. | **D1** |
| **P9 — DOCX exporter** | R-11 | `editor/DocxMemoirExporter.kt` (5-part package, named styles, `xml:space="preserve"`, twips `sectPr`, control-char sanitiser shared with P8). Tests: ZIP structure, styles, whitespace round-trip, control-char strip. | **D1** |
| **P10 — Book identity + front matter + cover + fonts** | R-03, R-13, R-14, R-15 | `book_metadata` table + migration + UI; TOC/front-matter emission; cover picker + `CoverExporter.kt` wrap PDF; OFL serif/sans bundling + `PrintTypography.kt` + CI font audit. | **D8** (and D1 for the exporter wiring) |
| **P11 — Figure / image support** | R-08, R-22 (content half) | `scene_images`/`chapter_images` tables + migration + workbench picker + `Figure` in the AST; DPI gate at export; content-asset manifest section with SHA-256. | **D1** sub-decision |
| **P12 — Streaming export + stress test** | R-20 | `MemoirExporter.exportTo(Appendable)` + `writeExportStreaming` path; large-vault stress test (200 chapters × 5 scenes) with a generous bound, not a hard perf gate. | None (minor; schedule last) |

## 7. What the tracks could not verify

- **Whether CI is currently green on main** — workflow file read only; no Actions run was queried.
  The WO-005 doc claims the gates passed locally on 2026-12-05 (205 JVM tests, 0 lint errors); that
  claim was not re-run here.
- **On-device SAF behaviour** (what a real `ContentResolver` does on interruption, e.g. partial file
  left behind) — no device, no instrumented test; R-04–R-06 rest on the documented `ContentResolver`
  contract and the code as written. No Android SDK exists on this VM.
- **Real-world OOM threshold for R-20** — no large-vault fixture exists and no device run was
  possible; the "minor" rating is an engineering judgement, not a measurement.
- **Whether real user `polishedMd` contains Markdown emphasis** — test fixtures use plain sentences
  only, and no production vault exists on this VM; R-07's parser-subset decision should be checked
  against a real vault sample before locking the subset.
- **Actual pixel dimensions of `store/play_store_icon_512.png` and
  `store/feature_graphic_1024x500.png`** — dimensions cited from filenames only.
- **Whether `Utterance.audioPath` values are absolute or relative paths** — stored opaquely
  (`Models.kt:18`); matters only if audio embedding is ever scoped (R-22), not for the text fan-out.
- **On-device PDF rendering / reader acceptance** — FO-5/FO-6/FO-7 tests are JVM structural tests;
  visual/reader checks (EPUB in a real reader, DOCX in Word/LibreOffice) remain Glenn/device-side.

## 8. Track provenance

| Track | Scope | Findings filed |
|---|---|---|
| 1 — Export pipeline end-to-end | ManuscriptScreen → ViewModel SAF caller → MainActivity → MemoirStudio → MemoirExporter | EX-01–EX-06 → R-04, R-05, R-06, R-19, R-20, R-21 |
| 2 — Fan-out gaps (PDF/EPUB/DOCX/AST) | Manuscript model vs Pack 1 AST; Pack 2/4/5 gaps | FO-1–FO-10 → R-01, R-07, R-08, R-09, R-10, R-11, R-12, R-22, R-02 (part), R-03 (part) |
| 3 — Print-on-demand readiness | Packs 6/7/8 vs Markdown-only output | PO-01–PO-08 → R-02 (part), R-03 (part), R-13, R-14, R-15, R-23; PO-06 folded into R-08; PO-07 refuted (§2) |
| 4 — Preflight / golden CI | Pack 9 vs CI + MemoirExporterTest + ETL | CI-01–CI-07 → R-16, R-17, R-18, R-20 (part), R-24, R-25 |
| Coordinator spot-checks | Orb gate, zero-hit greps, manifest drift, appendix ordering | R-26 added; PO-07 refuted |

*Report written by the audit coordinator from the four track reports plus independent spot-checks.
All finding IDs in the body are reconciled IDs (R-01–R-26); track-original IDs (EX-/FO-/PO-/CI-) are
shown in parentheses for traceability. Nothing was built, committed, pushed, or PR'd.*
