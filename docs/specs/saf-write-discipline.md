# SAF write discipline — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source idea:** Memex MX-8 (memex-lab/memex, **GPL-3.0 — ideas-only**).
No Memex code was copied or ported here; only the behavior described in
REA pass 3 §2 (Worker A) is specified, in MemoirForge's own terms.
**Upstream, re-verified live 9 Dec 2026:** `memex-lab/memex`, main
`3804d60c1c5c28764f7b1dd47d20cb33f6b9e9fc` (commit "fix: preserve photo
proportions with display-sized previews (#503)", 2026-11-30). GitHub API
`license: GPL-3.0`. Upstream file:
`android/app/src/main/kotlin/com/memexlab/memex/BackupStorageChannelHandler.kt`
(`writeFileToTree` — temp document → write → rename into place, delete
temp on failure; 14,852 bytes, live SHA `0ff8158f…` per pass 3). Because
the upstream is GPL-3.0 and MemoirForge is MIT, this spec is
**ideas-only by rule**: behavior in prose, never code.
**Decision:** none settled here — this spec adds a rule for a write path
that does not exist yet; nothing is built here (see §2).

## 1. What it is

A write discipline for Storage Access Framework (SAF) document writes:
create a temporary document, write the full content into it, and only
then rename it into place as the destination. If anything fails, delete
the temporary document and leave the destination untouched. The user
never sees a half-written destination file, and a crash mid-write
leaves at worst an orphaned temp document — never a corrupt file at the
path the user asked for.

In Memex's words (re-specified here): `writeFileToTree` creates a temp
document in the target tree, writes to it, renames it over the
destination, and deletes the temp on failure. The rename is the atomic
publish step: before it, the destination is either the old complete
file or nothing; after it, the new complete file.

## 2. What already exists in MemoirForge — read live 9 Dec 2026

This section is exact, because the whole point of this spec is the gap
between what exists and what it adds. Verified live against main
`658bd21`:

**What exists — `ui/ExportWriter.kt`** (blob `94335f83`, 1,912 bytes):
the staged atomic SAF copy for Markdown export. The split of
responsibilities is:

- The studio (`MemoirStudio.writeExportStreaming`) renders
  chapter-by-chapter into an **app-cache staging file**, fsyncs it,
  verifies it is non-empty with a trailing newline — and only then
  hands it to `ExportWriter.copy`.
- `ExportWriter.copy(staged, newlyCreated)` opens the destination
  stream (the user-picked SAF document, already created by the
  system file picker), copies the verified staging file into it,
  and on a mid-copy failure deletes the destination — but only if
  `newlyCreated` is true.

**What that is not:** it is not temp-then-rename. `ExportWriter`
writes **directly into the destination stream** the picker created;
there is no temp document and no rename. Its atomicity comes from
staging + verification *before* the copy, plus
delete-the-destination on failure — which is strictly weaker than
rename-into-place in two ways:

1. If the destination already existed (an overwrite, `newlyCreated`
   is false), a mid-copy failure leaves the old file destroyed and
   replaced by a partial new one — the delete-on-failure branch does
   not run, because deleting would destroy the user's old file too.
   Temp-then-rename would have left the old file intact.
2. There is no single atomic publish moment. A crash mid-copy leaves
   a partial file at the destination path; the next thing the user
   sees is a corrupt export, not the old file or nothing.

For the export path this is a known, accepted shape (the staging +
verify half is strong, and exports are normally to a fresh file the
picker just created, where delete-on-failure does apply). This spec
does **not** ask for `ExportWriter` to be rewritten. It records the
gap so the next SAF write path does not copy the weaker half by
accident.

**What does not exist:** any MemoirForge code that creates a SAF
document itself and writes to it natively — every current SAF write
goes through the picker-created stream + `ExportWriter`. The backup
path (`data/BackupRestoreManager.kt`) writes archives the same way
through the export machinery. There is no `writeFileToTree`
equivalent anywhere in the repo.

## 3. Behavior contract — when it applies

**This spec applies only if SAF writes are ever done natively outside
`ExportWriter`** — i.e. only if some future path creates its own SAF
document and writes content into it directly, rather than receiving
an already-created stream from the picker. Examples of paths that
would trigger it: a backup writer that creates the backup document
itself in a user-picked tree (instead of the picker flow), an
auto-backup writer (P3-18) writing into a persisted SAF tree, or any
future direct-to-tree export. Until such a path exists, this spec is
a rule on the shelf, not work to do.

When it applies, the rule is:

1. **Create temp first.** Create a temporary document in the same
   SAF tree as the destination (same tree matters: a rename across
   trees is a copy, not an atomic rename, and may not even be
   supported by the provider). The temp name must be unmistakable
   (e.g. a `.tmp` suffix plus a unique token) so a leftover temp is
   never mistaken for a real file.
2. **Write fully, then verify.** Write the complete content into the
   temp document. If the content has a known hash or size (a backup
   manifest, a staged verified file), verify the temp against it
   before proceeding — the same stage-then-verify half `ExportWriter`
   already does, applied to the temp.
3. **Rename into place.** Rename the temp document to the destination
   name. This is the publish step. On `DocumentsContract` this is a
   rename of the temp document; if the provider cannot rename over
   an existing document, delete-then-rename is not acceptable as a
   substitute without a documented reason, because it re-opens the
   torn-write window this discipline exists to close.
4. **Delete temp on failure.** Any failure before the rename —
   write error, verification failure, cancellation — deletes the temp
   document (best-effort, failure to delete is logged, not fatal)
   and leaves the destination exactly as it was: old complete file,
   or nothing. The error propagates with a message naming the
   destination.
5. **Orphaned temps are harmless and collectable.** A crash between
   write and rename leaves a temp document behind. Temps must be
   recognisable by name so a later run (or a manual tidy in the
   backup UI) can remove them, and a temp must never be offered as a
   backup/export to restore or open.
6. **No partial destination is ever presented as success.** If the
   rename did not happen, the operation did not succeed — even if
   every byte was written to the temp. Success means renamed.

## 4. MemoirForge mapping (no code changed by this spec)

- `ui/ExportWriter.kt` — **unchanged by this spec.** The existing
  staged atomic SAF copy stays as-is for picker-driven exports.
  If a future change ever touches `ExportWriter`'s failure path,
  this spec is the reference for what "atomic" should mean there —
  but this spec does not order that change.
- `data/BackupRestoreManager.kt` + `data/BackupManifest.kt` — the
  backup envelope and per-file SHA-256 manifest; the verification
  material for rule §3.2 when the native SAF write path is a backup
  writer.
- P3-18 (fingerprint-gated auto-backup) — the most likely future
  consumer: an auto-backup writing into a persisted SAF tree creates
  its own documents and would follow this discipline rather than
  the picker flow.
- P3-17 (safety snapshot) — safety snapshots written into a SAF tree
  by an automatic path would follow this discipline too; a snapshot
  that is half-written at its destination path is worse than no
  snapshot, because it claims to be a safety net.

## 5. Acceptance criteria

- [ ] A native SAF write that follows this spec, interrupted
      mid-write (simulated failure), leaves the destination file
      byte-identical to its previous content (or absent, if there
      was none) and leaves no file at the destination path claiming
      to be the new content.
- [ ] A simulated failure deletes the temp document (or, after a
      simulated crash, the orphaned temp is recognisable by name and
      removable without touching real files).
- [ ] A successful write is visible at the destination path only
      after the full content is written and verified — never a
      partial file presented as complete.
- [ ] The discipline is applied only to native SAF writes outside
      `ExportWriter`; `ExportWriter`'s behavior and tests are
      untouched by the implementing PR.
- [ ] If a provider cannot rename over an existing document, the
      implementing PR documents the fallback it chose and why —
      it does not silently substitute delete-then-rename.

## 6. Open decisions (Glenn's — not settled here)

- **Whether any native SAF write path is ever built.** This spec is
  conditional on one existing. No path is ordered here.
- **Whether `ExportWriter` should ever be upgraded to
  temp-then-rename.** Not ordered here; the export path's current
  staging + delete-on-failure shape is accepted, and changing it
  would need its own decision.
- **Temp naming and orphan cleanup:** exact temp-name scheme and
  whether orphan cleanup is automatic or manual — the implementing
  PR's choice, documented.

## 7. Explicitly not this spec

- No rewrite of `ExportWriter`, no change to the picker-driven
  export flow, no change to the backup envelope or manifest.
- No Memex code. The behavior is re-specified here in MemoirForge's
  own words; only the discipline (temp → write → rename, delete
  temp on failure) is taken.
- No claim that SAF rename is atomic on every provider. The rename
  is the closest thing to an atomic publish the SAF API offers; if
  a provider implements it as copy-then-delete, the implementing PR
  records that for the provider it tested on — it does not pretend
  the API guarantees more than it does.
