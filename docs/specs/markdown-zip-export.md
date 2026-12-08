# Markdown ZIP export — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source patterns:** Palimpsest P-3b (tetogon/Palimpsest, GPL-3.0-or-later —
ideas-only) and DailyBeat DB-3 (sampathmannam/dailybeat, GPL-3.0-only —
ideas-only). No code from either project was copied or ported here; only
the behaviors described in REA pass 2 §2C P-3b and §2J DB-3 are specified,
in MemoirForge's own terms. **Decision:** none settled here — the appendix
default and the backup-scope question are Glenn's calls (see §5).

## 1. What it is

A second export shape alongside the single-document Markdown export: one
memoir as a ZIP of many small Markdown files instead of one big one. Each
chapter/scene becomes its own file with YAML front matter; attachments ride
along under a stable directory; internal references become relative links
that work when the ZIP is unzipped anywhere.

MemoirForge's single-document export is richer (pseudonym substitution,
appendix, open loops, scope honesty — Palimpsest has none of that). This
spec adds the multi-file shape without touching the single-document path.

## 2. Behavior contract

1. **Layout.** One ZIP per export: per-chapter files and per-scene files
   (exact directory layout is the implementing PR's choice; the layout
   must be documented in the exporter and stable across exports).
2. **YAML front matter.** Every file carries front matter with at least
   title, chapter, era, and confidence where the data exists. Front
   matter is generated from the same source the single-document exporter
   renders — never hand-typed, never a second source of truth.
3. **Attachment bundling.** Attachments are bundled under
   `attachments/<id>.<ext>` and referenced by relative link from the
   file that mentions them. An attachment that cannot be found fails the
   export loudly; it is never silently dropped.
4. **Reference rewriting.** Internal `att:` / `note:`-style references are
   rewritten to relative links on export. A reference with no target is
   an export error, not a dangling link.
5. **Filename sanitisation.** File names are safe on every desktop system:
   illegal characters become spaces, names are capped at 80 characters,
   and case-insensitive collisions are deduplicated with a ` (2)` suffix
   (`Diary.md`, `Diary (2).md`). The sanitisation rule is one function
   with its own tests — never inline string surgery at each call site.
6. **Pseudonyms apply.** Every rendered field — body, front matter,
   file names, appendix — passes through the same pseudonym substitution
   as the single-document export. A real name must not leak through a
   file name or a front-matter field.
7. **Export integrity (DailyBeat DB-3).** The export is preview-then-
   validate: build a fingerprint (SHA-256 over all source records for
   the export, length-framed so delimiters cannot collide) when the
   export is prepared, and re-validate the fingerprint **and** the
   data-generation counter immediately before **and** after rendering.
   If the memoir changed mid-export, reject the stale output and tell
   the user to export again. This rule governs this ZIP exporter and
   every future P7–P9 exporter; it is written here because this is the
   first multi-file exporter to need it.

## 3. MemoirForge mapping (no code changed by this spec)

- `editor/MemoirExporter.kt` — new ZIP entry point reusing the existing
  per-chapter/per-scene rendering (no second renderer).
- `ui/ExportWriter.kt` — reuse as-is for the staged atomic SAF copy.
- `data/BackupRestoreManager.kt` — the ZIP machinery precedent (manifest,
  Zip-Slip/Zip-Bomb guards); the export ZIP is not a backup and must not
  be confused with one in copy or UI.

## 4. Acceptance criteria

- [ ] The ZIP opens in standard unzip tools; every file parses as
      Markdown with valid YAML front matter.
- [ ] File names contain no characters illegal on Windows/macOS/Linux
      and none exceeds 80 characters; a forced collision produces the
      ` (2)` suffix.
- [ ] No real name appears anywhere in the ZIP (file names and front
      matter included) when pseudonyms are on — the non-leakage test
      from `MemoirExporterGoldenTest` extends to this exporter.
- [ ] A missing attachment fails the export with a message naming it.
- [ ] A memoir edited mid-export is detected by the fingerprint check
      and the stale output is rejected, not delivered.

## 5. Open decisions (Glenn's — not settled here)

- **Appendix default (BR-06):** whether the verbatim appendix rides in
  the ZIP by default. The single-document default (`includeAppendix`
  off) is a privacy call that already exists; this exporter must follow
  whatever Glenn decides there, not invent its own default.
- **Attachment scope (BR-07 / D6):** whether audio clips are in the ZIP
  by default. The backup-scope decision (Database Only vs Full + Media)
  governs this too; until it is decided, the ZIP carries no audio.
- **Directory layout:** per-chapter directories vs flat files — the
  implementing PR's choice, documented in the exporter.

## 6. Explicitly not this spec

- No EPUB/PDF/DOCX (P7–P9 specs; this ZIP is Markdown-only).
- No dated-fragment layout (`YYYY/MM/DD.md#ts_N`, Memex MX-5): a
  related but distinct export shape for fragment export, not chapter
  export. If Glenn wants it, it is a second spec, not a clause here.
- No change to the single-document exporter, its golden fixture, or
  its non-leakage coverage.
