# Spec: doc-publishing P10 — book identity + front matter + cover + fonts (R-03, R-13, R-14, R-15)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-03, R-13, R-14, R-15, §5 D1/D8, §6 plan P10. Handbook: Offline Document
  Publishing Masterbook, Pack 6 (trim/spine), Pack 7 (fonts/300 DPI/ISBN),
  Pack 8 (front matter/cover). Multimedia audit m-10 (EXIF/GPS) applies to the cover
  picker — see "Image privacy (m-10)".
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12) re-verified and expanded below.
- **Decisions it waits on:** this plan splits in two, with separate gates —
  **Half A (identity: table, UUID, ISBN, UI, footer, TOC/front-matter emission) is
  gated on D1** (P8 needs the stable `dc:identifier`; the footer UUID is useful
  without print). **Half B (print: cover wrap PDF, fonts, typography, PDF front
  matter) is gated on D8** (KDP/Ingram print scope). If D8 is no, Half B closes as
  "out of scope by decision" and only Half A lands; if D1 is no, the whole plan
  closes as "deferred by decision". The split itself is this spec's recommendation
  — Glenn confirms it with the D1/D8 calls (the audit gates all of P10 on D8 "and
  D1 for the exporter wiring"; this spec reads that as Half A ← D1, Half B ← D8).
  Do not build either half before its gate.
- **Requires first:** **P6** (`doc-publishing-p6-canonical-ast.md`) — the builder
  fills `Manuscript.author/lang/bookUuid` from the record this plan adds; **P7**
  for the PDF front-matter mechanics and `CoverCalculator` (Half B consumes both).
- **Companion specs:** P6 (prerequisite), P7 (PDF mechanics + spine math), P8
  (`dc:identifier` consumer), P9 (page geometry consumer), P11 (figures — reuses
  the image-privacy module defined here).

## Re-verification on main `13e67e9` — R-03, R-13, R-14, R-15 still open

- **R-03 (no book identity):** `data/Models.kt:62-66` — `MemoirExportRequest`
  carries only `title, chapterId, usePseudonyms, includeAppendix, includeMetadata,
  includeOpenLoops`; `Models.kt:73-80` (`VaultSnapshot`) and
  `schema/memoir_v1.sql:25-70` (`chapters`/`scenes`/`entities`) contain no author,
  language, ISBN, UUID, publisher, or copyright column. `editor/MemoirExporter.kt:106`
  — the title is a per-export request field defaulting to `"Sovereign Memoir"`; it
  is never stored. `MemoirExporter.kt:124-132` — the metadata footer is only
  `Exported <timestamp> · Confidence tags: … · Era range: … · Pseudonyms: …`.
  `persona/PersonaStore.kt` holds only interviewer-persona files, not a book author
  (per audit §3; no author field exists anywhere in `data/`). No anchor/slug
  generation anywhere — P6 establishes `chapter-<id>` anchors; this plan consumes
  them, it does not re-derive them.
- **R-13 (no front matter/TOC/recto):** `MemoirExporter.kt:87-125` — output is
  `# <title>`, then `## <chapter>` / `### <scene>` blocks, then optional appendix;
  no half-title, title page, copyright (verso) page, dedication, or table of
  contents anywhere. `schema/memoir_v1.sql:25-31` — chapters have only
  `title/era_label/summary_md`; no front-matter entity exists.
- **R-14 (no cover art):** no cover-image column in `schema/memoir_v1.sql` or field
  in `data/Models.kt`; no image field of any kind (see R-08). `manifests/
  assets_manifest.json` lists only UI art (splash/tab backgrounds, launcher icon,
  `store/play_store_icon_512.png` + `store/feature_graphic_1024x500.png` — Play
  Store assets, dimensions from filenames, actual pixel dimensions not verified by
  header read per audit §7). `android/app/src/main/res/drawable-nodpi/` holds
  `.webp` splash/tab backgrounds and the launcher foreground only.
- **R-15 (fonts):** `android/app/src/main/res/` has no `font/` directory;
  `android/app/src/main/assets/` contains only `lexical_seed.db` — zero TTF/OTF
  anywhere. `android/app/src/main/res/values/themes.xml` is a bare
  `android:Theme.Material.NoActionBar`; `MainActivity.kt:42-45` sets only a dark
  `colorScheme` and uses default `MaterialTheme.typography` — platform Roboto,
  nothing embedded, nothing licensed for print. `android/app/build.gradle.kts`
  has no font dependency.

## Half A — book identity

### Schema + migration (`schema/memoir_v1.sql`, `data/MemoirDatabase.kt`, `data/Models.kt`)

The vault is hand-rolled SQL, not Room (`MemoirDatabase.kt:9`). The migration
mechanism already exists in skeleton form: `CURRENT_DB_VERSION = 1`
(`MemoirDatabase.kt:16-18`, comment: "The only schema version this build opens
(BR-11/P6 grows the chain)"), the init gate `require(version in
0..CURRENT_DB_VERSION)` (`:21-24`), the fresh-install path that runs the schema
file then sets `PRAGMA user_version = 1` (`:35-38`), and the schema file loaded
from assets at `MemoirApplication.kt:57`. This plan grows the chain to **version 2**:

```sql
CREATE TABLE IF NOT EXISTS book_metadata (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    author_name TEXT NOT NULL DEFAULT '',
    language TEXT NOT NULL DEFAULT 'en',
    book_uuid TEXT NOT NULL UNIQUE,
    isbn13 TEXT,
    copyright_year INTEGER,
    edition TEXT NOT NULL DEFAULT '',
    dedication TEXT NOT NULL DEFAULT '',
    copyright_notice TEXT NOT NULL DEFAULT '',
    about_author_md TEXT NOT NULL DEFAULT '',
    cover_image_path TEXT,
    cover_image_sha256 TEXT
);
```

- **Single row, enforced by `CHECK (id = 1)`.** One memoir per vault, one identity
  record. Repository upsert always writes `id = 1`.
- **Add the `CREATE TABLE` to `schema/memoir_v1.sql`** (fresh installs get the
  table at creation) **and** add a migration step in `MemoirDatabase` init:
  `if (version == 1L) sql.transaction { <create book_metadata>; INSERT INTO
  book_metadata(id, book_uuid) VALUES (1, <generated UUID v4>); PRAGMA
  user_version = 2 }`, with `CURRENT_DB_VERSION = 2`. Fresh installs set
  `user_version = 2` after running the (extended) schema file, generating the UUID
  at creation. Write the migration as an **ordered chain of steps** applied in
  sequence while `version < CURRENT_DB_VERSION` (P11 adds the version-3 step the
  same way; if P10 and P11 land in one release the chain runs 1→2→3 in a single
  open — the init must loop steps, not `if/else` on a single version).
- **`book_uuid`: generated once (UUID v4), never regenerated.** The repository's
  update path must not touch `book_uuid` — only the insert (fresh-install and
  migration) sets it. It survives backup/restore unchanged (it lives in the DB;
  `VACUUM INTO` copies it) and is recorded in the backup manifest's
  `dbSchemaVersion` (`data/BackupRestoreManager.kt:94-97` reads `user_version`).
  A version-1 backup restored into a version-2 app migrates on open through the
  same init path — the P10 PR tests exactly that (restore a v1 `.sbk`, assert the
  migrated vault opens with a generated UUID and all data intact).
- **`isbn13`: nullable, digits-only.** Normalised on write (strip hyphens/spaces),
  validated by check digit (below). Distinct ISBN per format (Pack 7): paperback,
  hardcover, and retail EPUB each require their own ISBN. Private/family exports
  use `urn:uuid:` — never invent an ISBN. This plan stores **one** ISBN field;
  if Glenn later needs per-format ISBNs, that is a follow-up column, not this plan
  (flag it — do not build a three-ISBN model speculatively).
- **`language`: BCP-47, default `"en"`.** Validated on write (2–3 letter primary
  subtag, optional script/region); anything else is rejected with a clear error.
- **`copyright_year`: nullable integer.** When null, the copyright page falls back
  to the current year (see Half A "Front matter").

```kotlin
// data/Models.kt
data class BookMetadata(
    val authorName: String = "",
    val language: String = "en",
    val bookUuid: String,            // UUID v4, generated once, never regenerated
    val isbn13: String? = null,
    val copyrightYear: Int? = null,
    val edition: String = "",
    val dedication: String = "",
    val copyrightNotice: String = "",
    val aboutAuthorMd: String = "",
    val coverImagePath: String? = null,       // relative to filesDir (Half B)
    val coverImageSha256: String? = null,     // over the stored bytes (Half B)
)
```

Repository methods on `MemoirDatabase`: `bookMetadata(): BookMetadata`,
`updateBookMetadata(metadata: BookMetadata)` (upsert, `id = 1`, never touches
`book_uuid` except on insert). `VaultSnapshot` gains `bookMetadata: BookMetadata`
(`snapshot()`, `MemoirDatabase.kt:359-360`) so P6's `ManuscriptBuilder` can fill
`Manuscript.author / .lang / .bookUuid` from it — a one-line builder change in the
P10 PR (until then the builder fills `""` / `"en"` / `null`).

### ISBN-13 check-digit validation (Pack 7 rule, carried from audit C10)

Multiply the first 12 digits alternately by 1 and 3, sum them, and compute
`(10 - (sum % 10)) % 10`. Validate before the value is stored **and** before it
is rendered anywhere (back-cover barcode is out of scope — no barcode rendering
in this plan). Tests: known-valid ISBN-13 accepted, one-digit-off rejected,
12-digit and 14-digit inputs rejected, hyphenated input normalised then validated.

### UI (Settings / Manuscript screen)

Settings/Manuscript UI to edit author, language, ISBN-13, copyright year, edition,
dedication, copyright notice, and about-the-author (Markdown). Exact screen
placement is left to the build PR (the manuscript screen already hosts the export
card at `ui/ManuscriptScreen.kt:295-330`; a "Book identity" card beside it is the
natural home — the PR says where it landed). Requirements: ISBN field validates
live with the check-digit rule and shows a clear error on failure; language field
validates BCP-47 shape; empty author/language fall back to `""`/`"en"` (never a
placeholder name — do not invent an author).

### Footer + TOC + front-matter emission (Markdown)

- **Footer:** P6's `FooterData` gains `bookUuid: String` and `isbn13: String?`
  (P6 named this extension point). The Markdown renderer appends
  `· Book: <uuid>` and, when set, `· ISBN: <isbn13>` to the existing footer line:
  `*Exported <ts> · Confidence tags: … · Era range: … · Pseudonyms: … · Book:
  <uuid>[ · ISBN: <isbn13>]*`. The footer therefore carries the stable identifier
  on every export — two exports of the same memoir are matchable downstream.
- **TOC:** the Markdown renderer emits a generated TOC after the title, from the
  ordered chapter/scene list: `## Contents\n\n` then `- [Chapter title]
  (#chapter-<id>)` per chapter with nested `  - [Scene title](#scene-<id>)` lines.
  Links use the P6 anchorIds (stable, title-free). TOC links are best-effort in
  Markdown (only some renderers resolve heading ids) — the anchor scheme is the
  point: the same ids drive EPUB nav (P8) and PDF outline (P7).
- **Front-matter block (Markdown):** when metadata is present (any of dedication /
  copyright notice / about-author non-empty), emit after the TOC: dedication as an
  italic paragraph, the copyright notice as a plain line, `about_author_md`
  parsed by P6's inline parser as paragraphs under a `## About the Author`
  heading. When all metadata fields are empty, the block is omitted cleanly (no
  empty headings, no blank section).
- **Deliberate golden-fixture change:** the footer and TOC change the Markdown
  bytes, so the P10 PR updates the checked-in golden fixtures
  (`android/app/src/test/resources/golden/memoir-golden.md`,
  `memoir-golden-pseudonyms.md`, empty-vault case) and the golden test's expected
  footer. The fixture's `BookMetadata` uses a **fixed** UUID in tests (e.g.
  `00000000-0000-4000-8000-000000000001` — v4-shaped, deterministic) so the
  fixtures stay deterministic. The PR body shows the fixture diff and it must be
  footer + TOC lines only — any other byte change is a regression, not a fixture
  update. (P6 pinned the bytes; P10 changes them deliberately, with review.)
- **PDF front matter (Half B mechanics, P7):** the P10 PR supplies the content
  blocks to P7's paginator: half-title page (title only), title page (title +
  author), copyright/verso page (copyright notice when set, else the generated
  line `© <copyright_year or current year> <author or "The Author">. All rights
  reserved.`), dedication page, TOC (Roman i, ii, …). Chapter 1 still restarts at
  Arabic 1 recto (P7's recto enforcement). The TOC is laid out in **two passes**:
  pass 1 lays out content and records chapter first-pages; pass 2 lays out the TOC
  with those numbers; front matter is then paginated (Roman) in front. There is no
  circularity: content page numbers are Arabic and independent of front-matter
  length. The pseudonym note is **not** on the copyright page (it is export
  metadata, in the footer) — if Glenn wants a pseudonym note on the copyright page,
  that is his call, flagged here, not built here.
- **EPUB front matter:** separate XHTML files in the spine before `ch01`,
  `epub:type="frontmatter"` (P8's file-layout table already reserves the slots);
  the EPUB TOC is `nav.xhtml`, which P8 already builds — P10 adds the files, not
  a new nav.

### Acceptance criteria + tests — Half A (audit plan, expanded)

1. UUID stable across exports (same vault, two exports, identical `Book:` footer
   and identical `dc:identifier` once P8 consumes it); UUID never regenerated by
   an update (update author, assert UUID unchanged).
2. ISBN-13 check-digit accept/reject (valid, one-digit-off, wrong length, hyphenated
   normalisation).
3. Export footer contains the UUID (and ISBN when set).
4. Author/language round-trip through the repository (write, reopen, read back).
5. Pseudonym on/off exports produce identical anchors; duplicate chapter titles
   produce distinct anchors (P6 establishes these in the builder; P10 re-pins them
   with identity present).
6. TOC lists every chapter/scene in export order (Markdown + EPUB nav).
7. Front matter omitted cleanly when metadata is empty (no empty headings, no
   blank section, in all three formats that have front matter).
8. Chapter-start parity test on the golden fixture (with front matter present,
   Chapter 1 still starts Arabic 1 recto; physical page count includes the Roman
   pages).
9. Migration test: version-1 vault (old schema, real data) opens as version 2 with
   `book_metadata` present, a generated UUID, and all existing rows intact; a
   version-1 backup restores and migrates the same way.

## Half B — cover + fonts (gated on D8)

### Cover picker + `CoverExporter.kt`

- Add `cover_image_path` + `cover_image_sha256` to the `book_metadata` record
  (columns already in the Half A table — they are filled here, not in Half A).
  `cover_image_path` is **relative to `filesDir`** (Pack 1: relative manifest keys
  so offline exports never break when Android moves directories); never store an
  absolute path. The file lives under `filesDir/covers/<uuid>.jpg`.
- **SAF image picker** in Manuscript/Settings to attach a cover. Validation on
  attach: **reject below 1600×2560** (the EPUB floor, Pack 8); **warn below
  1875×2775** (the print floor: 6×9" + 0.125" bleed at 300 DPI) — warn, do not
  block, below print DPI. The stored file is re-encoded as JPEG (quality 90)
  unless the picked file is already JPEG; the SHA-256 is computed over the
  **stored** bytes with the existing helper (`data/Sha256.kt:18,32-33`,
  `MessageDigest` SHA-256 — the same helper the GGUF path uses).
- **Image privacy (m-10) — lands with the first image path.** The cover picker is
  the first image path in the app (P10 precedes P11 in plan order), so the GPS
  strip + orientation handling lands **here**, defined in full in P11 §"Image
  privacy (m-10)" and built in whichever of P10/P11 lands first: add
  `androidx.exifinterface:exifinterface:1.4.2` to `build.gradle.kts`; never import
  platform `android.media.ExifInterface` (the Tagger's C-M1 mistake); strip GPS
  tags (`TAG_GPS_LATITUDE/LONGITUDE` + `_REF`) before the image is stored; apply
  the EXIF orientation so the stored pixels are upright; gate any GPS read behind
  `ACCESS_MEDIA_LOCATION` + `setRequireOriginal`, and document that GPS is read
  only to strip it. If P11 lands first, P10 reuses its module unchanged — the
  module is owned once.
- **Backup coverage — check, do not assume:** the P10 PR must record whether the
  cover file is included in backup/restore (the `.sbk` is DB-centric; the media
  mechanism `data/MediaBundle.kt` currently covers audio paths). If it is not
  covered, the cover file is vault-local only until a follow-up extends the media
  mechanism — record the answer in the PR body; do not silently assume backup
  coverage.
- **`editor/CoverExporter.kt` — full-wrap PDF** from trim + spine (P7's
  `CoverCalculator.kdpCoverInches`) + bleed: front/back/spine layout with the
  **0.0625" spine-text safety margin** (Pack 6), front cover image, back cover
  (solid or author text — the build PR picks the minimal back: title + author +
  ISBN when set, centred; no back-cover marketing copy is invented), spine text
  only when `CoverCalculator.spineTextAllowed` is true for the vendor/page count.
  **Never reuse a KDP wrap cover PDF on IngramSpark** (different calipers — Pack 6);
  the exporter takes the vendor explicitly. The wrap is a **separate PDF, never
  page 1 of the interior** (Pack 8).
- **EPUB path (P8):** the same stored image is embedded as the `cover-image`
  manifest item (`properties="cover-image"`, 1600×2560 px JPG). The P10 PR wires
  it into P8's manifest/spine code (the slots are reserved there).

### Fonts + `PrintTypography.kt`

- **Pick one OFL serif + one OFL sans**, bundled under
  `android/app/src/main/assets/fonts/` with their OFL license files alongside.
  Selection criteria (all mandatory): SIL OFL (or Apache 2.0) licensed for
  embedding; true italic + bold faces (synthesised obliques are not acceptable
  for print); Latin + Latin Extended coverage (the golden fixture needs `é`,
  curly quotes, `–`, `·`, `—`); small enough not to bloat the APK absurdly
  (a few hundred KB per file is the expected range).
- **The choice is Glenn's — options with a recommendation (do not decide here):**
  - **Option A (recommended): Source Serif 4 + Source Sans 3** (both OFL, Adobe;
    designed as a family; full Latin Extended; true italics/bold).
  - Option B: Crimson Pro (serif) + Inter (sans) — both OFL; Crimson Pro is a
    book face, Inter is a UI face (its print texture is more neutral than a book
    sans).
  - Option C: EB Garamond + Libertinus Sans — both OFL; EB Garamond is elegant
    but its x-height is small at 11 pt (readability risk — noted, not recommended
    for a memoir body face without a size bump).
  Record the pick in this spec file when Glenn calls it. The P7 golden pagination
  test is baselined against the picked serif — the font decision must precede the
  PDF (audit R-15), so the pick blocks P7's pagination baseline, not just P10.
- **`editor/PrintTypography.kt`:** type scale (11 pt serif body, 1.35× leading per
  Pack 6's 6×9" row; heading scale pinned by the build PR); **100% K black** body
  text (pure black, no gray — Pack 7); font loading from `assets/fonts/` with a
  clear error if a file is absent; a `FontMetrics` provider for P7's layout layer.
  The PDF exporter embeds **subsets** of the faces (verified by the CI font audit
  below).
- **No print preview exists today** — the audit's "PrintDocument preview uses the
  same faces so screen matches print" is recorded here as a constraint on any
  future preview (it must use these faces), not built in this plan. Do not claim a
  preview exists.

### Acceptance criteria + tests — Half B (audit plan, expanded)

1. Undersized-cover rejection (< 1600×2560 rejected with a clear error) and
   print-DPI warning (< 1875×2775 warns, does not block).
2. Wrap-width math test: `2 × (bleed + trim) + spine` and `trim_h + 2 × bleed`
   against hand-computed values (P7's `CoverCalculatorTest` covers the math; the
   P10 test asserts `CoverExporter` uses it and the wrap PDF's page size equals
   the computed full width/height).
3. Cover-image SHA-256 round-trip test: stored bytes hash to `cover_image_sha256`;
   a corrupted cover file fails loudly at export, never silently drops the cover.
4. Spine-text safety margin test: spine text stays inside the 0.0625" safety
   margin (assert the drawn text box, or the layout coordinates, are within
   bounds); spine text omitted entirely when `spineTextAllowed` is false.
5. Rendered-PDF font audit asserting **zero unembedded fonts** on the golden
   fixture (pypdf in CI — same step as P7's outline/`/Info` check; extend it, do
   not duplicate it).
6. Font files present + OFL license files present (contract test in the style of
   `ProjectContractTest.assetManifestReferencesOnlyShippedAssets`,
   `android/app/src/test/kotlin/com/sovereign/memoirforge/core/ProjectContractTest.kt:104-126`).
7. m-10 tests (defined in P11): golden 64×64 EXIF JPEG fixture — strip GPS on a
   rotated JPEG, assert GPS tags null and orientation/pixel dimensions unchanged;
   export test asserting no GPS tags survive into any exported file (cover PDF and
   EPUB alike).

### Exact file sites (main `13e67e9`)

- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Models.kt:21-25`
  (`Chapter`/`Scene`), `:62-66` (`MemoirExportRequest`), `:73-80`
  (`VaultSnapshot` — `bookMetadata` field lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MemoirDatabase.kt:16-18`
  (`CURRENT_DB_VERSION`), `:21-24` (version gate), `:35-38` (fresh-install path),
  `:359-360` (`snapshot()`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/MemoirApplication.kt:57`
  (schema loaded from `assets/schema/memoir_v1.sql`).
- `schema/memoir_v1.sql:25-70` (tables — `book_metadata` lands here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt:106,124-132`
  (title default, footer — footer gains `Book:`/`ISBN:`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Sha256.kt:18,32-33`
  (SHA-256 helper reused for the cover).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/BackupRestoreManager.kt:94-97`
  (`schemaVersion` — recorded in the backup manifest), `:142-146` (ZIP precedent).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MediaBundle.kt:39,74`
  (`MediaEntry`, media mechanism — backup-coverage check, see above).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/ManuscriptScreen.kt:295-330`
  (export card — "Book identity" card's natural home).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/ProjectContractTest.kt:104-126`
  (contract-test style for the font files).
- `android/app/build.gradle.kts:16,22-23` (SDK levels), `:61-73` (dependencies —
  `exifinterface:1.4.2` lands here, Half B).
- `manifests/assets_manifest.json` (40 lines, UI art only — the cover is **not**
  added to the UI manifest; content assets get their own manifest section in P11).
- `docs/handbooks/offline_document_publishing_complete_masterbook_3_h06h.pdf`,
  Packs 6/7/8 (spine, fonts/DPI/ISBN, front matter/cover).

### Non-goals

- No per-format ISBN model (one ISBN field; flagged above). No back-cover barcode
  rendering. No Word-native footer page numbers (P9). No print-vendor upload or
  ordering (D8 is scope, not integration). No cover-image reuse as app chrome
  (the 1024×500 Play Store feature graphic stays marketing; it is the wrong
  aspect ratio and far below print resolution — audit R-14).
- The identity half does not wait for D8; the print half does not wait for D1
  beyond the exporter wiring it consumes (P7/P8). If Glenn rejects the split,
  the whole plan falls back to the audit's single D8 gate — record his call.

## Follow-up — generated-text default cover / SVG cover page (REA pass 3, P3-24)

- **Source:** Calibre C-3 (kovidgoyal/calibre, GPL-3.0 — **ideas-only**; REA
  pass 3 §5, Worker F §2). Head read in pass 3:
  `934dbc1af3680e504795206b5768ea5a434b77ce`, 2026-12-08. No Calibre code was
  copied or ported; only the cover behaviours are specified here, in
  MemoirForge's own terms. License re-verified live 9 Dec 2026 (API
  `license: GPL-3.0`; head has since moved — the pass-3 SHA above is the
  pinned reference).
- **Status:** spec-only refinement to this plan's cover wiring (Half B), not
  a P8 change. Nothing else in this spec changes.

### The gap

Half B plans a stored 1600x2560 JPG as the `cover-image` manifest item, and
until a cover image is attached the book is coverless (valid EPUB, but a
bare spine in every reader's library view). Calibre auto-generates a default
cover (title/authors) when none is supplied, and renders the cover as an
**SVG cover page** by default (aspect-ratio-preserving; `--no-svg-cover`
exists for devices without SVG).

### The rules

1. **Generated-text fallback.** When no stored cover image exists
   (`cover_image_path` is null), the EPUB cover page is generated from
   `BookMetadata`: title + author as text on a cover page. If the author is
   empty, the title stands alone — never invent an author name, never use a
   placeholder. The generated cover is a cover *page*, not a fake image
   file: no synthetic JPG is written and no SHA-256 is recorded for it.
2. **SVG cover page, not a bare image item.** The EPUB cover page
   (`EPUB/cover.xhtml`, slot already reserved in P8's file-layout table) is
   an SVG cover page — the image (stored or, for the fallback, the
   generated text) is presented inside SVG, aspect-ratio-preserving — rather
   than a bare `<img>` manifest item. This follows Calibre's
   `--preserve-cover-aspect-ratio` default behaviour as an idea: the cover
   keeps its proportions instead of distorting to full-bleed.
3. **Stored image still wins.** When a stored cover image exists, it is used
   exactly as Half B already specifies (1600x2560 JPG, `properties=
   "cover-image"`); the generated fallback only covers the no-image case.
   The generated cover never overwrites or replaces a stored image.

### Acceptance (extends the P10 test list)

10. **Generated-cover test:** a vault with title + author and no stored
    cover exports an EPUB whose `cover.xhtml` is an SVG cover page carrying
    the title and author text; no synthetic image file is emitted and no
    cover SHA-256 is recorded.
11. **No-author test:** a vault with a title and an empty author exports a
    generated cover carrying the title only — no invented or placeholder
    author appears anywhere in the export.
12. **Stored-image precedence test:** a vault with a stored cover image
    exports the stored image as `cover-image` (Half B acceptance #3
    unchanged); the generated fallback does not appear.
13. **Aspect-ratio test:** the SVG cover page preserves the cover's aspect
    ratio (no stretch to full-bleed); a non-matching viewport does not
    distort the image.

### Gates

Waits on **D1** and the **P10 font/split decisions** (the Half A vs Half B
split and the font pick — see "Decisions it waits on" at the top of this
spec). The generated-text fallback is Half B cover wiring; it does not move
ahead of the split decision.
