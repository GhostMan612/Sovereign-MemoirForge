# Machine-readable Markdown export footer — Plan P8 spec (BR-04 footer half)

**Status:** SPEC ONLY — no code. Written 6 Dec 2026 from the 5 Dec 2026
backup/restore audit (NOT RECONCILED, BR-04). The scope line (BR-17) and
the loss-contract copy (BR-06, BR-19) from the same plan are built in the
accompanying PR; this footer block is NOT built here — it is a decision
for Glenn.

## Why

The Markdown export today carries no manifest, no hash, and no
schema/format version — only a human-readable footer
(`editor/MemoirExporter.kt`): `Exported <timestamp> · Confidence tags: …
· Era range: … · Pseudonyms: …`. A future importer cannot tell whether a
`.md` came from schema v1 or a later version, cannot detect a truncated
or corrupt file, and cannot distinguish two exports of the same vault.
The timestamp is minute-precision UTC, so even byte-comparison of two
exports is meaningless.

## Decision for Glenn — footer hash now, or wait for the binary-backup manifest?

P1 already ships a `manifest.json` (app_id, format_version,
db_schema_version, per-file bytes + SHA-256) inside the binary backup
archive, so the footer hash is arguably redundant: the binary backup is
the verifiable artefact, and the Markdown file is the human-readable one.
The two options:

| | (a) Add the footer block now | (b) Wait / never |
|---|---|---|
| Gain | A Markdown file alone becomes tamper-evident and self-identifying (schema version, export time, body hash) | No second integrity story to maintain; one manifest, in the archive |
| Cost | A second integrity story: footer parse + tamper tests, and a format (`md-v1`) to version alongside the archive's `format_version` | A Markdown file found on its own stays unverifiable — same as today |

Recommendation to the coordinator: (b), unless Glenn wants Markdown
files to stand alone as verifiable artefacts. The binary manifest
already answers the question the footer would answer, for the artefact
that can actually restore a vault.

## Format — `md-v1` (proposed, NOT decided)

If Glenn picks (a), append to the Markdown (after the existing human
footer, as its own block — never interleaved with it, so the human footer
stays byte-stable for the R-16 golden test):

```text
<!-- MemoirForge-Export: format=md-v1, db_schema_version=1, exported_at=<ISO-8601 UTC>, sha256=<hex of body bytes> -->
```

- `format=md-v1` — the Markdown export format version, independent of
  `db_schema_version` (Pack 6: the two versions are different axes).
- `db_schema_version` — the vault's `PRAGMA user_version` at export time
  (today `1`, i.e. `MemoirDatabase.CURRENT_DB_VERSION`).
- `exported_at` — ISO-8601 UTC with second precision (e.g.
  `2026-12-06T18:00:00Z`), replacing the minute-precision human timestamp
  as the machine timestamp. The human footer keeps its own format.
- `sha256` — lowercase hex SHA-256 of the body bytes *before* the footer
  block, computed in `MemoirExporter` (body hash before footer). The
  existing staging SHA-256 check in `MemoirStudio.writeExport` verifies
  staging integrity, not export tamper — the footer hash is the
  tamper-evidence for the file after it leaves the app.
- The block is an HTML comment so it never renders in a Markdown viewer
  and never changes the visible document.

## Target files (if decided)

| File | Change |
|---|---|
| `android/app/src/main/kotlin/com/sovereign/memoirforge/editor/MemoirExporter.kt` | Compute the body hash in `exportTo()` (both the `String` and streaming paths must emit identical bytes — the hash covers the document before the footer block) and append the comment block after the human footer, only when `includeMetadata` is true (a footerless export carries no machine block either) |
| `android/app/src/test/kotlin/com/sovereign/memoirforge/editor/MemoirExporterTest.kt` | Footer parse test (fields present, `db_schema_version` matches `CURRENT_DB_VERSION`); tamper test (flip one body byte → recorded hash fails); a `db_schema_version` of 999 in a footer is refused by the (future) importer |
| `android/app/src/test/kotlin/com/sovereign/memoirforge/editor/MemoirExporterGoldenTest.kt` | The R-16 golden bytes change (footer block appended) — update the golden strings, do not weaken the test |

## Acceptance criteria (if decided)

1. Footer parses: all four fields present, `format=md-v1`,
   `db_schema_version` equals the exporting app's `CURRENT_DB_VERSION`.
2. Tamper test: flipping one body byte fails the recorded hash.
3. A footer claiming a future `db_schema_version` is refused by the
   (future) importer with a distinct error — same refusal shape as P3's
   restore path ("newer than this app").
4. Byte-identical output for the same input and pinned `exportedAt`
   (R-24 determinism extends to the footer block).
5. The streaming path (`writeExportStreaming`) emits byte-identical
   output to `writeExport` for the same input, footer block included.

## What this spec does NOT decide

- The appendix default (BR-06) — separate Glenn decision; the toggle
  keeps defaulting off and the consequence label built in the
  accompanying PR does not presume the outcome.
- The BR-18 orb-gate exemption for the Markdown export — EX-02-gated,
  owned by the multimedia track; not built here and not specced here
  beyond this note.
- Whether the Markdown export ever gains an importer. The footer block
  makes a file *identifiable and tamper-evident*; it does not make it
  *restorable* — the pseudonym mapping, entity table, mention graph,
  stable IDs, and audio are still absent by design (BR-05, BR-08,
  BR-09, BR-07), and no Markdown importer is proposed.
