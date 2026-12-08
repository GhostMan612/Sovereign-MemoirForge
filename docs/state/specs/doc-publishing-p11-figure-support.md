# Spec: doc-publishing P11 — Figure / image support (R-08, R-22 content half)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-08, R-22, §5 D1, §6 plan P11. Handbook: Offline Document Publishing
  Masterbook, Pack 1 (Figure in the AST; SHA-256-hashed embedded assets, relative
  manifest keys), Pack 7 (300 DPI audit, downsampling; PDF/UA alt text), Pack 8
  (EPUB `cover-image` — see P10). Multimedia audit **m-10** (EXIF/GPS) is the
  prerequisite defined below — it lands with the first image path.
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12) re-verified and expanded below.
- **Decision it waits on:** **D1 sub-decision (Glenn's)** — (a) ship text-only fan-out
  with `Figure` in the AST but no producer, or (b) add the image tables + migration
  + workbench picker first. P6 already declares the `Figure` type, so option (a) is
  the **current state, not a build** — if Glenn picks (a), this plan closes as
  "AST-only, golden fixture proves the path" with no code change. If he picks (b),
  build this plan. Do not build (b) without his call.
- **Requires first:** **P6** (`doc-publishing-p6-canonical-ast.md`) — the `Figure`
  type and the builder hook it fills. The DPI gate needs `PrintPageModel` (P7) for
  placed-size math in PDF; the EPUB downsampling needs no P7. If P11 lands before
  P7, P7 implements its `Figure` draw branch using this plan's helpers (P7's spec
  says it throws on `Figure` until P11 lands — the order works either way).
- **Companion specs:** P6 (prerequisite), P7/P8/P9 (exporters that render `Figure`),
  P10 (cover picker — the other image path; whichever lands first builds the m-10
  module below, the other reuses it).

## Re-verification on main `13e67e9` — R-08, R-22 still open

- **R-08 (no `Figure`):** `schema/memoir_v1.sql:25-42` (`chapters`/`scenes` — no
  image column); `data/Models.kt:21-25` (no image field); content grep for
  `Bitmap|Figure|altText` = zero in main Kotlin; the only media is audio
  (`Models.kt:18` `audioPath`, `schema/memoir_v1.sql:17`). Corollary (PO-06,
  folded into R-08): Pack 7's 300 DPI check is vacuous today — memoirs are text +
  audio, so there is nothing to be blurry. That is genuinely good news for print
  readiness, and it is also a capability boundary: the moment a user wants a photo
  in their memoir, the schema, the AST, and the exporter all need an image model
  that does not exist. Pack 1 `Figure(assetPath, caption, altText)`, Pack 7
  (300-DPI audit, downsampling), and Pack 8 (EPUB `cover-image`, PDF/UA tagged alt
  text) are all unimplementable against the current model.
- **R-22 (asset manifest is UI-only, hash-free, not read at runtime):**
  `manifests/assets_manifest.json` is 40 lines (`schema_version 2`, palette,
  `screens` webp backgrounds, launcher, preset icons, `micro_sfx` ogg files) with
  **zero** `sha256`/hash fields; `core/ProjectContractTest.kt:104-126`
  (`assetManifestReferencesOnlyShippedAssets`) verifies only that every
  `android/`/`store/` path exists on disk, nothing more; grep for
  `assets_manifest` in main Kotlin = zero hits (the manifest is a repo contract
  checked by a test, not loaded by the app); export never references any asset —
  `audioPath` appears in `Models.kt:18` but never in `MemoirExporter.kt`.
- **m-10 (multimedia audit, noted gap, not live):** no `androidx.exifinterface`
  dependency in `android/app/build.gradle.kts`; no GPS-strip step anywhere (there
  is no share step to strip *for*). Not a live defect — there are no photos to leak
  GPS from — and it must not become one: the day photos arrive, the strip lands
  with them. That day is this plan (or P10's cover picker, whichever lands first).

## Image privacy (m-10) — lands with the first image path

Whichever image path lands first (P10's cover picker or this plan's figure picker)
builds this module; the second reuses it unchanged. It is owned once.

**New file:** `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/ImagePrivacy.kt`
(+ `androidx.exifinterface:exifinterface:1.4.2` in `android/app/build.gradle.kts`).

```kotlin
object ImagePrivacy {
    /**
     * Ingest step for a user-picked image. Strips GPS tags, normalises orientation
     * (pixels rotated upright, orientation tag reset to normal), re-encodes as
     * JPEG (quality 90) when the source is not JPEG. Returns the stored file.
     * Never import platform android.media.ExifInterface (the Tagger's C-M1 mistake).
     */
    fun prepareForVault(source: File, dest: File): File
    /** Strips GPS tags only (TAG_GPS_LATITUDE/LONGITUDE + _REF); leaves all other tags and pixels untouched. */
    fun stripGps(file: File)
}
```

Rules (multimedia audit Pack 2 prescription, verified against that report):

- ExifInterface **1.4.2 via AndroidX**; never import platform
  `android.media.ExifInterface`.
- Strip GPS tags (`TAG_GPS_LATITUDE`, `TAG_GPS_LONGITUDE`, `TAG_GPS_LATITUDE_REF`,
  `TAG_GPS_LONGITUDE_REF`, and the rest of the `TAG_GPS_*` family) **before** the
  image is stored or shared — the stored file must never contain location.
- **Orientation is normalised on ingest:** read the EXIF orientation, rotate/flip
  the pixels upright, and reset the orientation tag to normal — so downstream
  renderers (PDF `Bitmap` draw, EPUB `<img>`, DOCX `<w:drawing>`) never need to
  interpret EXIF orientation. (Do not store a rotated image with a "rotate me"
  tag and hope every renderer honours it.)
- If the picker ever reads third-party photos, gate the GPS read behind
  `ACCESS_MEDIA_LOCATION` + `setRequireOriginal`, and document that GPS is read
  only to strip it. (The SAF picker flow reads a copy the user explicitly chose;
  the permission gate applies to `MediaStore` reads — record which path the build
  used in the PR body.)
- Tests (multimedia audit m-10, Pack 9's shape): a golden 64×64 EXIF JPEG fixture
  in test resources — (1) strip-GPS test: write a comment + strip GPS on a rotated
  JPEG, assert GPS tags are null and orientation tag + pixel dimensions are
  unchanged by the strip alone; (2) normalise test: a rotated fixture becomes
  upright pixels with orientation normal (dimensions swap appropriately for
  90°/270°); (3) export test: assert no GPS tags survive into any exported file
  (cover PDF and EPUB alike once P10 exists; figure exports here).

## Schema + migration (option (b) only)

Version **3** (P10 is version 2; the chain rule from P10 applies — ordered steps,
applied in sequence while `version < CURRENT_DB_VERSION`):

```sql
CREATE TABLE IF NOT EXISTS scene_images (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    scene_id INTEGER NOT NULL REFERENCES scenes(id) ON DELETE CASCADE,
    asset_path TEXT NOT NULL,              -- relative to filesDir, e.g. images/<uuid>.jpg
    sha256 TEXT NOT NULL,                  -- over the stored bytes
    bytes INTEGER NOT NULL,                -- stored file length
    alt_text TEXT NOT NULL,                -- mandatory (Pack 7 / PDF-UA); enforced non-blank in the repository
    caption TEXT NOT NULL DEFAULT '',
    width_px INTEGER NOT NULL,
    height_px INTEGER NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS chapter_images (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    chapter_id INTEGER NOT NULL REFERENCES chapters(id) ON DELETE CASCADE,
    asset_path TEXT NOT NULL,
    sha256 TEXT NOT NULL,
    bytes INTEGER NOT NULL,
    alt_text TEXT NOT NULL,
    caption TEXT NOT NULL DEFAULT '',
    width_px INTEGER NOT NULL,
    height_px INTEGER NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_scene_images_scene ON scene_images(scene_id, sort_order, id);
CREATE INDEX IF NOT EXISTS idx_chapter_images_chapter ON chapter_images(chapter_id, sort_order, id);
```

- Add the `CREATE TABLE`s to `schema/memoir_v1.sql` (fresh installs) and a
  version-3 migration step in `MemoirDatabase` init; bump `CURRENT_DB_VERSION` to 3.
- `asset_path` is **relative to `filesDir`** (same rule as P10's cover path);
  stored under `filesDir/images/<uuid>.jpg`. Never store an absolute path.
- `alt_text` is **mandatory**: the repository rejects blank alt text, and the
  picker UI must not allow saving an image without alt text (Pack 7 / PDF-UA —
  a figure without alt text is an accessibility failure in print, not a cosmetic gap).
- `width_px`/`height_px` are recorded at ingest (from the decoded, normalised
  image) for the DPI-gate math below.
- Repository methods on `MemoirDatabase`: `sceneImages(sceneId)`,
  `chapterImages(chapterId)`, `addSceneImage(...)`, `addChapterImage(...)`,
  `deleteImage(...)` (deletes the row **and** the stored file — an orphaned file
  with no row is pruned; a row with no file fails loudly at export, see below).
  `VaultSnapshot` gains `sceneImages: List<SceneImage>` /
  `chapterImages: List<ChapterImage>` (with `SceneImage`/`ChapterImage` data
  classes in `Models.kt` mirroring the tables), and `ManuscriptBuilder` maps them
  to `Figure` blocks (below).

## `Figure` in the AST — the producer (option (b) only)

P6 declares `Figure(assetPath, caption, altText)` and the Markdown renderer renders
it as `![altText](assetPath)` + caption line. This plan wires the producer:

- **Chapter images** map to `Figure` blocks immediately after their
  `ChapterHeading` block (before the chapter's scenes).
- **Scene images** map to `Figure` blocks after the scene's last paragraph and
  before the `SceneBreak` that follows the scene (attached to the scene, rendered
  with it).
- Ordering within a scene/chapter: `sort_order`, then `id`. `assetPath` is the
  stored relative path; `altText`/`caption` come straight from the row.
- **Workbench picker:** ManuscriptScreen/workbench UI to attach an image to a
  scene or chapter (SAF image picker + alt-text field (required) + caption field
  (optional)), with ingest through `ImagePrivacy.prepareForVault` before storing.
  Exact screen placement is left to the build PR. The picker must not allow
  saving without alt text (repository enforcement is the backstop, the UI is the
  frontstop).
- **Option (a) reminder:** if Glenn picks text-only fan-out, none of this is
  built. The `Figure` type stays declared, builders skip it, and the golden
  fixture's one `Figure` proves the path structurally. This section is then closed
  as "deferred by decision", not deleted — the type is the proof.

## Content-asset manifest (R-22 content half)

The audit asks for "a separate content-asset section (or file) with
`{relativeKey, sha256, bytes}` per embedded asset". The manifest **is the pair of
tables above**: each row carries exactly that triple (`asset_path` = relativeKey,
`sha256`, `bytes`). No new JSON file is created, for a recorded reason: user images
are runtime data, not shipped repo assets, so a checked-in manifest cannot list
them; and a vault-side JSON file would duplicate the tables and drift from them.
The tables are the source of truth, covered by the DB's integrity gate
(`MemoirDatabase.kt:26-30` quick-check on open) and by backup/restore
(`VACUUM INTO` copies the tables; the image files travel with the media mechanism
— see "Backup coverage" below).

**Do not retrofit hashes into the UI manifest as a drive-by** (audit R-22 plan,
honoured here): `manifests/assets_manifest.json` stays the repo contract for
shipped UI chrome, hash-free, tested by `ProjectContractTest.
assetManifestReferencesOnlyShippedAssets` (`:104-126`) only for existence. Content
assets get their own test (below), not an extension of the UI-manifest test.

**Backup coverage — check, do not assume:** the P11 PR must record whether the
`filesDir/images/` files are included in backup/restore (the `.sbk` is DB-centric;
`data/MediaBundle.kt:39,74` currently covers audio paths). If they are not covered,
figure files are vault-local only until a follow-up extends the media mechanism —
record the answer in the PR body; do not silently assume backup coverage. (Same
open item as P10's cover file — answer it once, in whichever plan lands first,
and reference the answer from the other.)

## DPI gate + export rendering

### DPI gate (at export, all three formats)

- **Print (PDF):** placed DPI = `width_px / placed_width_inches`, where the placed
  width is the text-column width from `PrintPageModel` (figures are placed at
  column width; full-bleed figures are out of scope — flag as a follow-up).
  - **Warn below 300 DPI** (Pack 7: "never upscale a 72 DPI phone thumbnail").
    The warning is surfaced in the export result (a non-fatal warning in the UI
    reply, e.g. "1 image below 300 DPI at print size") — the export still completes.
  - **Block below 150 DPI** (recommended floor — this number is this spec's
    recommendation, not the audit's; Glenn confirms or adjusts it): the image
    would be visibly pixelated in print; the export fails with a clear error
    naming the image. The only override is removing the image.
- **EPUB:** images are **downsampled at export to 1600 px max edge** (Pack 7,
  rule-of-thumb per audit C4 — label it as such in code, not as a standard),
  keeping aspect ratio; never upscaled.
- **DOCX:** embedded at native resolution, scaled to column width via the drawing
  extent (EMUs from the placed size); Word handles the display scaling.
- **Missing or mismatched file → fail loudly, never silently drop the figure.**
  Before embedding, the exporter verifies each referenced file exists and its
  SHA-256 matches the recorded value (reusing `data/Sha256.kt:18,32-33`). A
  missing file or a hash mismatch is an export error; the staged write path means
  the user file is never touched on failure (P2's guarantee, unchanged).

### Per-format rendering

| Format | `Figure` rendering |
|---|---|
| PDF (P7) | Scaled `Bitmap` draw at 300 DPI (decode with `BitmapFactory.Options.inSampleSize` down to placed size — downsample, never upscale), alt text as the PDF/UA `/Alt` entry on the figure structure element; caption as a centred small-italic paragraph beneath. |
| EPUB (P8) | `<figure><img src="img/<file>" alt="…" /><figcaption>…</figcaption></figure>`; image file embedded under `EPUB/img/` with a manifest entry (`image/jpeg`) and a spine-adjacent listing (manifest only — images are not spine items). |
| DOCX (P9) | `<w:drawing>` inline with an image part (`word/media/imageN.jpg`, `Content_Types` override + relationship in `document.xml.rels`); extent in EMUs from the placed size; caption as a centred small paragraph beneath. |
| Markdown (P6) | Already specified: `![altText](assetPath)` + caption line. |

## Acceptance criteria + tests (audit plan, expanded)

1. **Golden fixture with one figure** (extends P6's fixture; the figure file is a
   small test JPEG in `android/app/src/test/resources/golden/`, checked in by the
   build PR): assert `<img alt="…"/>` in the EPUB XHTML (with the image part
   present in the ZIP and listed in the manifest), `<w:drawing>` + image part in
   the DOCX, and a scaled `Bitmap` draw in the PDF (assert via the layout layer:
   the figure's placed rect and downsample factor — a pixel-level draw assertion
   belongs in an instrumented test, flagged as such, not faked on the JVM).
2. **Missing-file test fails loudly:** delete (or never create) a referenced image
   file and assert the export errors with the image named, no partial file is
   delivered, and no success reply is set. Same for a SHA-256 mismatch (corrupt
   the stored file after ingest).
3. **Content-manifest test** (new test, not an extension of the UI-manifest test):
   assert every `scene_images`/`chapter_images` row's file exists and its SHA-256
   matches the recorded value; assert every stored image file under
   `filesDir/images/` has a row (no orphans — or, if orphans are tolerated, assert
   the prune path removes them; the build PR picks one and pins it).
4. **DPI-gate tests:** a figure at ≥ 300 DPI placed exports cleanly; a figure at
   200 DPI placed exports with the warning surfaced; a figure at 100 DPI placed
   blocks the export with a clear error (thresholds per the gate above; if Glenn
   adjusts the 150 floor, the test follows the decision).
5. **Alt-text tests:** the repository rejects blank alt text; the EPUB `<img>`
   always carries a non-empty `alt`; the PDF figure carries `/Alt`.
6. **m-10 tests** (defined above): GPS strip, orientation normalisation, no GPS in
   any exported file.
7. **Existing tests stay green:** golden Markdown fixture (extended deliberately
   with the figure — fixture diff reviewed line by line, as in P10), streaming
   test, full `testDebugUnitTest` suite.

### Exact file sites (main `13e67e9`)

- `schema/memoir_v1.sql:25-42` (tables — image tables land here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Models.kt:21-25`
  (`Chapter`/`Scene`), `:73-80` (`VaultSnapshot` — image lists land here).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MemoirDatabase.kt:16-18`
  (`CURRENT_DB_VERSION` — 2 after P10, 3 here), `:21-24` (version gate),
  `:359-360` (`snapshot()`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/Sha256.kt:18,32-33`
  (SHA-256 helper reused for images and for the export-time verification).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MediaBundle.kt:39,74`
  (`MediaEntry`, media mechanism — backup-coverage check, see above).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt:75-125`
  (export never references assets today — the baseline the figure tests build on).
- `manifests/assets_manifest.json` (40 lines, UI-only — explicitly **not** extended).
- `android/app/src/test/kotlin/com/sovereign/memoirforge/core/ProjectContractTest.kt:104-126`
  (UI-manifest test — explicitly **not** extended for content assets).
- `android/app/build.gradle.kts:61-73` (dependencies — `exifinterface:1.4.2` lands here).
- `docs/handbooks/offline_document_publishing_complete_masterbook_3_h06h.pdf`,
  Packs 1/7/8 (Figure, 300 DPI/downsampling, alt text).

### Non-goals

- No audio embedding (audio stays vault-only; `audioPath` is out of scope here).
- No full-bleed figures, no multi-image galleries per scene beyond sort order, no
  image editing (crop/rotate UI — orientation is normalised on ingest, not edited
  by hand). No remote images (all figures are embedded local files — an offline
  export must never reference a URL).
- Option (a) closes this plan with no code. If Glenn picks (a) and later reverses
  it, this spec is the build order — nothing in it goes stale except the base
  line numbers, which the builder re-verifies.
