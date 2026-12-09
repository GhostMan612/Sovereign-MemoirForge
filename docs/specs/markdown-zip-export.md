# Markdown ZIP export — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source patterns:** Palimpsest P-3b (tetogon/Palimpsest, GPL-3.0-or-later —
ideas-only) and DailyBeat DB-3 (sampathmannam/dailybeat, GPL-3.0-only —
ideas-only). No code from either project was copied or ported here; only
the behaviors described in REA pass 2 §2C P-3b and §2J DB-3 are specified,
in MemoirForge's own terms. §7 records the Markor front-matter read-side
pattern (REA pass 3, item P3-16, Apache-2.0, reusable with attribution —
see §7 for the license re-verification). **Decision:** none settled here — the appendix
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

## 7. Front-matter extraction shape — Markor read-side pattern (REA P3-16)

Added 9 Dec 2026 by REA pass-3 item P3-16. This section records a
**verified extraction shape for the implementing PR to use** when it
needs to read front matter back out of a Markdown file (round-trip
checks, re-import, preview). It corroborates §2.2's front-matter choice;
it does not redesign it, and it changes no rule above.

**License re-verified live 9 Dec 2026:** `gsantner/markor`, master
`ff754e4a64ebed59b1412dac0c6d02e6ee04f70a` (commit "Markdown: Fix
incorrect rendering of dollar sign in code block, closes #2954 (#2955)",
2026-12-06). `LICENSE.txt` read live (blob `c0e1d9f`, 10,462 bytes):
Apache License, Version 2.0, "Copyright 2017–2025 Gregor Santner".
GitHub's API field returns `NOASSERTION` for this repo — the file
content governs, and it is unambiguously Apache-2.0. Reusable with
attribution; the attribution is this section and the PR body.
Upstream file: `app/src/main/java/net/gsantner/markor/format/markdown/MarkdownTextConverter.java`
(`extractYamlAttributes`, `replaceTokens`).

**The verified shape (behavior, in MemoirForge's own terms):**

1. **Parse with a front-matter-aware parser.** The Markdown parser is
   configured with a YAML front-matter extension, so the `---` block at
   the top of the file is recognised as metadata, not as a horizontal
   rule or body text. Markor does this with flexmark-java's
   `YamlFrontMatterExtension` (flexmark-java 0.64.8, BSD-2-Clause).
   MemoirForge's implementing PR should use whatever front-matter-aware
   parsing it already has for the ZIP exporter — the requirement is
   that front matter is parsed as data, never scraped with a regex
   over the raw text.
2. **Visit, don't string-scan.** The parsed front matter is collected
   by a visitor over the parsed document (Markor: flexmark's
   `AbstractYamlFrontMatterVisitor`), producing a key → list-of-values
   map. Each key may hold more than one value; the implementing PR
   must not assume single-valued keys.
3. **Token substitution.** Markor substitutes `{{scope.key}}` tokens in
   the body with the extracted front-matter values (`scope` is the
   front-matter scope, `key` the field name). For MemoirForge this is
   the shape to use wherever an exported file's body references its
   own front matter (e.g. a title token in a template) — substitute
   from the parsed map, after pseudonym substitution (§2.6), so a real
   name can never leak through a substituted token. An unknown token
   is left untouched and logged, never silently replaced with an
   empty string.

**Write side — explicitly NOT Markor's:** Markor never writes front
matter; there is no write-side pattern to take from it. Front-matter
generation stays MemoirForge's own spec (§2.2: generated from the same
source the single-document exporter renders, never hand-typed, never a
second source of truth). Do not copy any Markor write path — there is
none, and inventing one from the read side would be a design error.

**What this section does not do:**

- It does not add a flexmark dependency. The extraction shape above is
  parser-agnostic; flexmark is named only as the upstream proof that
  the shape works in a shipping app. If the implementing PR wants
  flexmark for preview, that is the P3-6 preview pipeline's decision,
  not this section's.
- It does not change the front-matter field set (§2.2: title, chapter,
  era, confidence where the data exists) or the pseudonym rule (§2.6).
- It does not permit front matter to be parsed by regex. A regex that
  mistakes a body `---` for a front-matter delimiter is exactly the
  failure this shape exists to prevent.

**Acceptance criteria (for the implementing PR):**

- [ ] A file with front matter round-trips: parse returns the same
      key → values map that was generated, including a multi-valued key.
- [ ] A body `---` below the front-matter block is never mistaken for
      front matter.
- [ ] A `{{scope.key}}` token in a template body is replaced from the
      parsed map after pseudonym substitution; an unknown token is left
      untouched.
- [ ] No real name appears in an extracted or substituted value when
      pseudonyms are on (§2.6 extends to this path).
