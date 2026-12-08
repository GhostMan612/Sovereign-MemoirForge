# Offline Backup / Restore / Encrypted Portability & Schema Migration Lens — Adversarial Deep-Audit Restart
## GhostMan612/Sovereign-MemoirForge

- **Date:** 5 Dec 2026
- **Repo / base:** `GhostMan612/Sovereign-MemoirForge`, main `feea689610ecf6184dfb808412d814c6e8e8ea64`
  ("fix(wo-006): close deep-audit P2/P3 findings"), tag `v0.2.0-alpha` at `feea689`
  (verified: `git rev-parse 'v0.2.0-alpha^{commit}'` = `feea689…`)
- **Lens:** Offline Backup, Restore, Encrypted Portability & Schema Migration 10-pack (set #59) —
  notes at `~/workspace/research_notes/offline-backup-restore-portability-master-handbook-notes.md`
  (155 lines)
- **Method:** 4 parallel read-only tracks against a detached worktree at
  `~/workspace/sovereign-memoirforge-audit-wt-3` (HEAD `feea689`, clean). Main SHA verified live
  via the GitHub connector (`list_commits` — remote head is `feea689…`, matching the local clone).
  No commits, pushes, branches, PRs, or merges. No file in the repo or its clone was modified.
  A Multimedia-lens audit restart ran in parallel in a different worktree; tracks did not overlap it.
  Draft PRs #1, #2, #3 (docs-only handbook placements) were not audited as code.
- **Coordinator reconciliation:** track findings were merged where two or more tracks filed the same
  gap (see §2), one coordinator correction to a cited line number (manifest attributes), and
  headline claims spot-checked by the coordinator (§2).

## Verdict: NOT RECONCILED — no green light

MemoirForge is a private voice-journal app whose data has exactly one way out — a lossy Markdown
export — and no way back in. There is no binary backup, no restore/import, no archive format, no
portable encryption, and no migration chain. The Auto Backup opt-out is the most complete in the
program (allowBackup=false plus exclude-everything data-extraction rules for cloud and device
transfer, verified entry by entry), which is the correct posture for a private journal — and it
makes the missing explicit backup acute, because nothing else preserves the data either:
uninstall, device loss, or a corrupt `memoir.db` is total, unrecoverable loss of memoir and audio.
The one future-version refusal the book asks for is built and tested; everything around it — the
upcaster chain, the integrity gate on the user DB, the quiesce path a restore would need, the
golden restore CI — is absent. The distance to a backup story is a missing subsystem (a
`BackupRestoreManager` plus a close/rebuild path for the studio), not a polish gap.

## Finding counts (reconciled)

| Severity | Count |
|---|---|
| Blocker | 2 |
| Major | 14 |
| Minor | 11 |
| **Total** | **27** |

- Blockers: BR-01 (no binary backup / no restore — uninstall/device loss is total loss), BR-02
  (restore cannot quiesce or re-initialise — one-way singleton, no close path).
- Majors: BR-03–BR-16 (integrity gate, manifest/version, pseudonym irreversibility, appendix
  default, audio portability, mention graph, stable IDs, pending-clip recovery, migration chain,
  seed-swap order, archive format, portable encryption, staged-restore protocol, Pack 9 CI).
- Minors: BR-17–BR-27 (partial-export scope, orb-gate residual, lossy-export silence, background
  abort, persona drafts, connection leak, stale WAL/SHM, seed versioning, negative user_version,
  cacheDir staging, free-space pre-flight).

## 1. Scope: what was audited, what was not

- **In scope:** the SAF Markdown export as a backup (Pack 1/4/7); the data-loss surface for
  uninstall / device-switch / process-death / DB corruption (Packs 2/3/4/8); schema and migration
  handling, future-version refusal coverage, WAL handling on every copy path (Packs 2/5/6); and
  restore-shape feasibility — what a Pack 5 staged restore + Pack 9 six-gate CI suite would need
  in this codebase, as plans only (Packs 1/2/3/5/9).
- **Out of scope / not re-filed:** every WO-005 remediation closure in
  `docs/WO-005_REMEDIATION.md` (P1-01–P1-03, P2-01–P2-17), including the atomic seed/model/persona
  copy patterns (P2-17) — verified still present, not re-filed. WO-006 P2/P3 closures: DEEP-P3-03
  (busy-orb commands emit a snackbar hint instead of silently dropping) verified holding in code
  (`ui/MemoirViewModel.kt:78-82`, `CommandGate`, `:137-140`); only its residual — the export
  command is still discarded with the SAF destination lost — is filed, as minor BR-18. No
  atomic-SAF-write change was found in the WO-006 remediation record, and the prior audit's R-04
  (non-atomic SAF write) / R-06 (mid-write failure) are not re-filed here; they are cited only
  where adjacent (BR-04).
- **Prior audit (Offline Document Publishing, base `d73a788`) — not re-filed, cited where adjacent:**
  R-12 (Markdown is lossy-only, no import path back) is the parent of BR-01/BR-05–BR-09, which
  itemise the backup-lens specifics R-12 did not (manifest/version, pseudonym irreversibility,
  appendix default, audio, mention graph, ID loss); R-18 (seed integrity gate — no
  `PRAGMA integrity_check` / SHA-256 manifest for the shipped seed) is cited, not duplicated —
  BR-03 is the distinct runtime half (no `quick_check` on `memoir.db` open); R-16/R-17/R-24
  (Markdown golden fixture / non-leakage / determinism) are a different suite from the Pack 9
  backup/restore suite in BR-16 — the overlap is stated explicitly there; R-23 (open loops dropped)
  is cited, not re-filed; R-22 (UI-only, hash-free asset manifest) is cited in BR-04/BR-13 context.
- **Carried corrections applied, not re-litigated:** the book's size numbers ("137 MB lexicons /
  141 MB Whisper weights" / "140 MB models") are template values describing no repo here — never
  quoted as app figures. Real numbers verified in this pass: GGUF model 491,400,032 bytes
  (`ai/ModelStorageManager.kt:33-34`), lexical seed 65,536 bytes, empty memoir v1 DB 98,304 bytes
  (measured by track 4 from `schema/memoir_v1.sql` — which also breaks the book's "< 50 KB golden
  fixtures" claim for this repo, see BR-16).
- **Decisions needed from Glenn (not decided here):** D6 (MemoirForge binary backup — adopt
  handbook Prompt 1 or keep Markdown-only deliberately), plus KDF choice, restore re-init shape,
  backup scope (Database Only vs Full + Media), and golden-fixture size — see §5.

## 2. Reconciliation notes (what changed between tracks and this report)

- **Merged — same gap, multiple tracks:** B-01 (no binary backup/restore) + DL-01 (uninstall is
  total silent loss) + BKR-01 (no binary backup/restore, D6) → BR-01. DL-02 (no integrity check
  on `memoir.db`, no rollback copy) + F2 (no integrity check on open) + BKR-03's `quick_check`
  half → BR-03 (BKR-03's `VACUUM INTO` half folds into BR-01's plan). B-05 (audio
  unrecoverable from any export) + DL-03 (audio has no copy-out path) + BKR-07 (audio paths are
  absolute) → BR-07. BKR-08 (no Pack 9 suite / no golden fixture) + F7 (future-version test
  proves almost nothing) + F8 (refusal's no-write guarantee unproven for WAL DBs) → BR-16.
  F1 (no migration mechanism) + BKR-11 (schema-version story half-built) → BR-11.
- **Folded:** BKR-12 (no vault-wide wipe/reset) is informational, not a finding — recorded in §4
  so a future implementer does not build restore on the per-item delete APIs. BKR-09/BKR-10
  (no `cacheDir` staging, no free-space pre-flight) stand as minors BR-26/BR-27. F5 (stale
  `-wal`/`-shm`) is the latent half of BR-15's swap step and also stands alone as minor BR-23.
- **Coordinator spot-checks (verified independently of track reports):** remote head `feea689`
  via the GitHub connector; tag `v0.2.0-alpha^{commit}` = `feea689`; worktree clean at end of
  work; zero `VACUUM INTO` / `wal_checkpoint` / `java.util.zip` hits in `android/app/src/main`;
  zero `cacheDir` hits in `android/`; `PRAGMA quick_check` appears only in
  `data/LexicalRefDatabase.kt:12`; `MemoirDatabase.kt:15-16` (`require(version <= 1)`) precedes
  all PRAGMA writes (`:17-19`) and the v0 schema apply (`:20-23`); `includeAppendix` defaults
  `false` and `includeMetadata` defaults `true` (`ui/ManuscriptScreen.kt:77-78`); audio clips
  store `target.canonicalPath` (`voice/AudioVaultRecorder.kt:87`); no `closeStudio()` /
  `MemoirStudio.close()` exists.
- **Coordinator correction:** track 2 cited the manifest attributes at
  `AndroidManifest.xml:15-17`; the coordinator re-read the file — they are at **`:17-19`**
  (`allowBackup="false"`, `dataExtractionRules`, `fullBackupContent="false"`). Finding
  substance is unchanged.
- **Spot-verified by coordinator (not just track-reported):** WO-006 DEEP-P3-03 holds (busy hint,
  `MemoirViewModel.kt:78-82`); the future-version refusal surfaces as a user-facing error, not a
  crash (`MemoirViewModel.kt:94-97` catches the `IllegalArgumentException` into `StudioState.error`).

## 3. Findings

### Blockers

#### BR-01 — BLOCKER — No binary backup and no restore path at all; uninstall / device loss is total, unrecoverable loss (B-01 + DL-01 + BKR-01)
**Evidence:** sole export is SAF `CreateDocument("text/markdown")` (`MainActivity.kt:68`, filename
`memoirforge-export.md`, `:174`); sole writer is `MemoirStudio.writeExport`
(`core/MemoirStudio.kt:243-247`) → `MemoirExporter.export()` returning a `String`. Repo-wide:
zero `VACUUM INTO`, zero `ZipOutputStream`/`ZipEntry`, zero `manifest.json`, zero `backup`/`restore`
hits in app Kotlin (only `importModel` for GGUF models, and the only "restore" is pending-clip
recovery, `MemoirViewModel.kt:73` → `VoiceOrbController.restorePendingClip`). No `OpenDocument`
for memoir data exists. Auto Backup is completely opted out — `allowBackup="false"` +
`fullBackupContent="false"` + `data_extraction_rules.xml` excluding all 9 domains in both
`cloud-backup` and `device-transfer` (`AndroidManifest.xml:17-19`, verified entry by entry;
enforced by `ProjectContractTest.kt:42-57`) — so no system backup compensates either.
**Why it matters (Packs 1/2/5/9, D6):** Pack 1's shape is "human-readable export *alongside*
binary backup" — MemoirForge built only the first half (handbook notes C7). Pack 2 (VACUUM INTO
snapshot + `quick_check`), Pack 5 (staged restore + rollback), Pack 9 (round-trip golden CI) have
zero code to land on. Combined with the complete opt-out, uninstall or device loss = total loss
of memoir + audio, and the Markdown file cannot rebuild the vault (BR-05–BR-09). The posture
itself may be correct for a private journal — the defect is that the user is never warned (BR-19)
and no explicit backup exists to take its place.
**Plan (draft only):** new `data/BackupRestoreManager.kt` (+ `data/BackupManifest.kt`): `export()` —
`PRAGMA quick_check` on the live DB → `VACUUM INTO` to a staging file (outside any `transaction {}`,
since `SqlStore.kt:26-37` forbids it inside one, and the target must not already exist) →
`quick_check` on the reopened snapshot → build `manifest.json` (`app_id
com.sovereign.memoirforge`, `format_version`, `db_schema_version` from `user_version`, per-file
bytes + SHA-256 via one shared `Sha256` helper extracted from `ModelStorageManager.kt:121`) → ZIP
(DB compressed; media `STORED` per Pack 1, minding the `STORED` gotcha: size/compressedSize/CRC
set before `putNextEntry()`) → SAF `CreateDocument` stream-copy in 64 KB chunks. Keep the
Markdown export untouched. Tests: Pack 9 gates 1/4/5 (round-trip wipe→restore, 1-byte bit-flip
rollback preserving the live DB, Zip-Slip rejection) as JVM tests; golden v1 fixture (~100 KB,
see BR-16). **Decision for Glenn (D6):** binary backup alongside Markdown, or Markdown-only by
deliberate choice — and plaintext archive vs passphrase-encrypted `.sbk` (BR-14), and whether
audio is in the archive (BR-07).

#### BR-02 — BLOCKER — Restore cannot quiesce or re-initialise: one-way singleton, no close path (BKR-02)
**Evidence:** single long-lived `MemoirDatabase`, created once in `MemoirApplication.openStudio()`
(`MemoirApplication.kt:56-67`) and never closed or replaced in production — `private var studio:
MemoirStudio?` (`:29,31,42`), `openStudio()` is `@Synchronized` one-way (returns the cached
instance or builds it), there is no `closeStudio()`/`resetStudio()`, the field is never nulled,
and `memoir.close()` is called only on construction-failure paths (`:70,74`). Holders, directly
or transitively: `core/MemoirStudio.kt:45` (`private val memoir`, no setter, no `close()` —
only `unloadEngine()` at `:87`, which unloads the LLM engine, never the DB);
`ai/DeterministicInterviewerEngine.kt:15` (second direct holder, constructed inside
`openStudio()`, `:64-65`); `ui/MemoirViewModel.kt:38` (holds the studio; `onCleared()` at `:146`
closes only the command Channel); `voice/StudioVoiceTurnStore.kt:11` (holds the studio). No
process-restart mechanism exists (zero `Process.*`/`recreate()` hits), so the book's "restart
process / re-init DI graph after swap" cannot be the process-restart variant without new code.
**Why it matters (Pack 5, steps 3 & 7):** any file swap under the live connection risks WAL
corruption, lost writes, or a crash mid-restore with no rollback; without quiesce, steps 4–7
are unimplementable safely. This is the precondition for all of BR-15 — restore UI must not land
before it.
**Plan (draft only — PR 0, prerequisite):** add `MemoirApplication.closeStudio()` — cancel
inference, stop voice/recording, drain `MemoirStudio.operation`'s `Mutex`
(`MemoirStudio.kt:261ff` — the serialisation point that makes quiesce definable), require orb
IDLE, `memoir.close()` (lexical stays open — different file, never swapped), null the cached
studio; add `MemoirStudio.close()` delegating to `memoir.close()`; rebuild path re-running
`openStudio()` and re-pointing ViewModel/controller/turn-store, or Activity restart (Glenn's call
on UX). Tests: JVM test closing a `TestVault` memoir mid-`MemoirStudio` use and reopening it;
assert no writes are lost and the reopened instance reads the swapped file. **Decision for
Glenn:** in-process studio rebuild vs Activity/process restart after swap.

### Majors

#### BR-03 — MAJOR — No integrity check on `memoir.db` open and no backup/rollback copy; corruption bricks the vault (DL-02 + F2 + BKR-03 quick_check half)
**Evidence:** `data/MemoirDatabase.kt:13-22` — open does only the `user_version` check
(`require(version <= 1)`), `foreign_keys = ON`, `journal_mode = WAL`, `busy_timeout = 5000`.
Repo-wide grep: zero `integrity_check` / `VACUUM` / `wal_checkpoint` / `.bak` hits for
`memoir.db`. Contrast 1: `data/LexicalRefDatabase.kt:12` **does** run `PRAGMA quick_check` on
open — the rebuildable seed DB is gated, the irreplaceable user DB is not. Contrast 2: the
atomic stage→`fsync`→`ATOMIC_MOVE` pattern exists for the seed (`MemoirApplication.kt:50-51`),
personas (`persona/PersonaStore.kt:84-88`), and models (`ai/ModelStorageManager.kt:141-145`) —
but never for `memoir.db`. Failure mode: `openStudio()` throws →
`ui/MemoirViewModel.kt:93-94` shows "Cannot open the private vault" and the app is unusable;
`core/MemoirStudio.kt:261-272` (`operation` catch/finally) can only surface "Cannot refresh the
private vault" — no repair, rebuild, or export-before-wipe path. FTS5 external-content tables
(`schema/memoir_v1.sql`, `utterances_fts`/`scenes_fts`) are equally unhandled: an index-only
corruption has no rebuild path.
**Why it matters (Packs 2/5/9):** Pack 2 requires `quick_check` on snapshot and on open; Pack 5
requires a live rollback copy until the restored DB opens cleanly; Pack 9 requires a bit-flip
rollback gate. All three are absent for the one asset that matters. (The ETL-side half of this
gap class is prior-audit R-18 — cited, not duplicated.)
**Plan (draft only):** (1) Add `PRAGMA quick_check` (expect `ok`) in `MemoirDatabase` init,
after the version gate and after the `version == 0` schema-apply block, failing open with a
distinct, actionable error ("vault failed its integrity check") instead of a generic open
failure. (2) Keep a rotating last-known-good copy: `VACUUM INTO` snapshot to `memoir.db.bak`
after a clean `quick_check` (on clean close / periodic, never a raw WAL copy), with a startup
"restore last good copy" path that keeps the corrupt file aside instead of deleting it.
(3) FTS rebuild: `INSERT INTO <fts>(<fts>, rowid, …) VALUES('rebuild', …)` on index mismatch.
Tests: corrupt-header and bit-flipped fixtures → open refuses + offers rollback; golden
round-trip export→wipe→restore.

#### BR-04 — MAJOR — Export carries no manifest, no hash, and no schema/format version; an archived file is unverifiable and unidentifiable (B-02)
**Evidence:** the only metadata emitted is the footer (`editor/MemoirExporter.kt:97-107`):
`Exported <timestamp> · Confidence tags: … · Era range: … · Pseudonyms: …`.
`MemoirExportRequest` (`data/Models.kt:62-65`) has no format/schema field.
`MemoirExporter.export(..., exportedAt: Long = System.currentTimeMillis())` (`:69`); the
production caller passes no `exportedAt` (`core/MemoirStudio.kt:243-244`). No
`MessageDigest`/SHA-256 anywhere in the export path (the app's SHA-256 helpers live only in
model/persona/seed code — `MemoirApplication.kt:48`, `ai/ModelStorageManager.kt:72`). The footer
timestamp is minute-precision UTC (`:66`, `:98-99`), so even byte-comparison of two exports is
meaningless.
**Why it matters (Pack 1/6):** Pack 1 requires `manifest.json` (per-file bytes + schema version +
SHA-256); Pack 6 requires `user_version` vs `CURRENT_DB_VERSION` handling with clean refusal for
newer archives. Today a future importer cannot tell whether a `.md` came from schema v1 or a
later version, cannot detect a truncated/corrupt file (cf. prior-audit R-04/R-06 — non-atomic SAF
write, partial file with no marker), and cannot distinguish two exports of the same vault.
**Plan (draft only):** short-term (no format change): prepend/append a machine-readable footer
block to the Markdown — `MemoirForge-Export: format=md-v1, db_schema_version=1, exported_at=<ISO-8601
UTC>, sha256=<of body bytes>` — computed in `MemoirExporter` (body hash before footer) and
asserted in `MemoirExporterTest`; long-term: the `manifest.json` in BR-01's archive supersedes
it. Tests: footer parses; tampering with one body byte fails the recorded hash; a v999
`db_schema_version` is refused by the (future) importer. **Decision for Glenn:** footer hash
now, or wait for the binary-backup manifest.

#### BR-05 — MAJOR — Pseudonym substitution is irreversible: the real↔pseudonym mapping is never exported, so a pseudonymised export permanently loses real names (B-03)
**Evidence:** `PseudonymSubstitutor` (`editor/MemoirExporter.kt:19-40`) rewrites rendered text
only; `export()` applies it to titles, era labels, summaries, scenes, appendix verbatim text
(`:70-71`, `:113-121`, `:134`) — but no mapping table, sidecar, or entity section is ever
written. `Entity.relationship`/`notesMd` (`data/Models.kt:34-37`) are never emitted at all.
Additional loss: `.distinctBy { realName.lowercase }` (`:30`) collapses same-name entities
across types (PERSON > PLACE > EVENT precedence, `:41-46`) — the dropped twin is unrecoverable
even in principle.
**Why it matters (Pack 1/7):** a backup must be restorable to the *same* vault. An export made
with "Use pseudonyms" on cannot be re-imported as the author's vault: every real name is gone
with no record of what it was, and there is no way to tell a pseudonym from a real name in the
file. Conversely with pseudonyms off there is still no entity table to rebuild the cast dossier.
This is distinct from prior-audit R-17 (non-leakage test coverage) — that is about *not
leaking*; this is about *not preserving*.
**Plan (draft only):** never put the mapping in the Markdown file itself (that would defeat
pseudonymisation). In BR-01's archive: store the entity table encrypted/inner-manifest as vault
data, and record in the Markdown footer only `Pseudonyms: applied (mapping held in vault, not in
this file)`. Add the loss to the documented export contract (BR-19). Tests: pseudonymised
export + binary archive round-trips the full entity table; Markdown-only re-import test asserts
entities are *absent by design*.

#### BR-06 — MAJOR — The default export drops every verbatim primary source; the appendix that saves them is opt-in and off by default (B-04)
**Evidence:** `includeAppendix` defaults `false` in both the request (`data/Models.kt:62-65`)
and the UI toggle state (`ui/ManuscriptScreen.kt:77`); `includeMetadata` defaults `true` (`:78`).
`appendAppendix` (`editor/MemoirExporter.kt:121-137`) is the only path that emits any utterance
text, and it only emits utterances linked from included scenes. `snapshot.sessions` and unlinked
utterances are never emitted under any toggle combination.
**Why it matters (Pack 1/7):** the default "backup" a user actually takes contains only polished
prose (`polishedMd`) — the original wording the README promises is append-only (`README.md:9`:
"polishing and export never rewrite the original wording") is left behind. If the vault is lost,
the user's own words as spoken are gone even though they took an export. The appendix-on export
is also incomplete (unlinked utterances, ORB turns, session context).
**Plan (draft only):** (a) UI/docs: label the toggle's consequence in `ManuscriptScreen.kt`
("Without the appendix, original dictated wording is not included"); (b) in BR-01's binary
backup, utterances are included by construction (full DB snapshot), making the toggle a
Markdown-only concern. Tests: default export asserts no verbatim text present *and* documents
why; appendix export asserts every linked USER utterance appears exactly once. **Decision for
Glenn:** whether the appendix should default on for exports (privacy trade-off: verbatim text
is the most sensitive content).

#### BR-07 — MAJOR — Audio clips are unrecoverable from any export, have no copy-out path, and store absolute paths (B-05 + DL-03 + BKR-07)
**Evidence:** `Utterance.audioPath/startMs/endMs` never appear in `MemoirExporter.kt`; clips are
private files at `memoir_vault/audio/session_<id>_<ts>.m4a` under `filesDir`
(`voice/AudioVaultRecorder.kt:35`, `AudioClip`, `:15`). No relative content-addressed key
(`media/ab/<sha256>…`), no dedup, no hash, no media manifest exists for memoir audio. Verified
exhaustively: zero `FileProvider`, `ACTION_SEND`, share-intent, or audio `CreateDocument` hits
in main; the only `CreateDocument` is `text/markdown` (`MainActivity.kt:68`) and the only
`OpenDocument` is GGUF import (`MainActivity.kt:63`). There is also no `deleteUtterance` API, so
clips only accumulate — unexportable and undeletable. And the stored path is absolute:
`voice/AudioVaultRecorder.kt:87` `clip = AudioClip(…, target.canonicalPath, …)` — a restored DB
on another device would carry dead absolute paths; `voice/AudioVaultPlayer.kt:24-28` requires
`file.parentFile == filesDir/memoir_vault/audio` and `.m4a`.
**Why it matters (Pack 7):** Pack 7 requires bundling only live-referenced files under relative
content-addressed keys with skip-present-on-restore + orphan prune. Today the audio — the
primary source for a voice-first memoir — has no export path at all, and even its stored path is
device-specific. A Markdown "backup" preserves zero seconds of audio and zero clip boundaries.
**Plan (draft only):** in BR-01's archive: bundle live-referenced clips only (referenced by
`utterances.audio_path`, non-null), stored as `media/<sha256>.m4a` with the SHA-256 recorded in
`manifest.json`, `startMs`/`endMs` preserved in the snapshot payload; restore re-links by hash,
skips present clips, prunes orphans, and rewrites `audio_path` to the new device's
`filesDir/memoir_vault/audio/`, re-verifying each file's SHA-256. Exclude rebuildable assets
(lexical seed, GGUF models) per Pack 7/8. Tests: round-trip with 2 clips asserting byte-identical
audio + preserved offsets; dangling `audio_path` fails loudly, never silently drops.
**Decision for Glenn:** "Database Only (Fast)" vs "Full + Media" toggle (Pack 7), and whether
audio is in the `.sbk` by default — audio is the dominant backup size. A smaller first step (a
separate SAF "export audio" action zipping a session's clips) is also on the table.

#### BR-08 — MAJOR — The mention graph and cast dossier are dropped: entity type/relationship/notes and mentioned age/year have no export representation (B-06)
**Evidence:** `Entity.type/relationship/notesMd` (`data/Models.kt:34-37`),
`EntityMention`/`EntityMentionView` (`:39-49` — `mentionedAge`, `mentionedYear`, utterance/scene
linkage) — `snapshot.mentions` is never referenced in `MemoirExporter.kt`; entities are
referenced only as the substitution dictionary (`:70`). The in-app Radar (open loops, conflicts)
is display-only (`ui/ManuscriptScreen.kt:80`, `GapRadarBuilder`).
**Why it matters (Pack 1/7):** the timeline graph (who was mentioned where, at what age/year) is
the vault's derived knowledge — it cannot be reconstructed from polished prose, because the prose
does not record which entity a name refers to (cf. BR-05's collapsed duplicates). This is new
relative to prior-audit R-23, which covers open loops only, not mentions or entity metadata.
**Plan (draft only):** include the `entities` + `entity_mentions` tables verbatim in BR-01's
snapshot payload (small, plain rows); no Markdown representation needed. Tests: round-trip
asserts `mentionedAge`/`mentionedYear` and entity `relationship`/`notesMd` survive byte-for-byte.
If a Markdown representation is ever wanted, it belongs in a structured appendix, not inline prose.

#### BR-09 — MAJOR — Stable identifiers are dropped, so even a perfect Markdown parser could not rebuild the vault's linkage (B-07)
**Evidence:** chapter `id`, scene `id`/`chapterId`/`updatedAt`, utterance `sessionId`/`createdAt`,
entity `id` are never emitted. The only IDs in the file are appendix utterance row-ids
(`editor/MemoirExporter.kt:137`, `utterance #<id>`) — bare integers with no table/version
qualifier, grouped under scene titles that may duplicate and are pseudonym-rewritten. Scene order
in the file is a re-sort by `yearStart` → title → `id` (`:76-80`), discarding insertion/`updatedAt`
order; chapter order survives only as sequence, not as `orderIndex` values.
**Why it matters (Pack 6):** Pack 6's restore discipline is versioned, identity-stable restore.
Row-ids without a schema version are not stable identities: a re-import would mint new ids,
breaking `sourceUtteranceIds` linkage and every mention/loop reference. The year-sort also means
the file's scene order is *not* the vault's scene order where `yearStart` is null or titles collide.
**Plan (draft only):** BR-01's snapshot payload preserves raw row-ids + `user_version` together
(snapshot-then-restore within one schema version is identity-preserving); add a stable
`export_format_version` independent of `db_schema_version` (Pack 6). Do not retrofit IDs into the
Markdown — that would leak internal structure into a human document. Tests: round-trip asserts
identical row-ids and identical `sourceUtteranceIds` lists.

#### BR-10 — MAJOR — Pending-clip recovery after process death is one-shot, active-session-only, and duration-gated; orphan clips strand silently (DL-04)
**Evidence:** `ui/MemoirViewModel.kt:68-73` calls `AudioVaultRecovery.findPending(application.filesDir,
session, …)` once at startup, with only the active `RECORDING` session's id.
`voice/AudioVaultRecovery.kt:10-27`: `firstNotNullOfOrNull` returns **only the first** matching
file; a clip is skipped silently if `duration == 0` (via `MediaMetadataRetriever` — exactly the
state of a clip killed mid-write with a corrupt header); skipped files are never surfaced and
never cleaned up (zero orphan-cleanup hits repo-wide). `voice/VoiceOrbController.kt:63-66`
(`restorePendingClip`) additionally requires orb IDLE and no existing pending clip. Stranding
paths: (a) a second unlinked clip for the same session is never offered; (b) `endSession()`
(`core/MemoirStudio.kt:102-106`) does not check for a pending clip, so ending the session while
one is pending orphans it permanently — no later scan looks at non-active sessions; (c)
duration-0 clips linger on disk forever, invisible.
**Why it matters (Packs 5/7):** Pack 7 requires orphan prune and "bundle only live-referenced
files" — the inverse (unreferenced files the user can neither recover nor delete) is the same
gap from the other side. The recovery design is good for the main kill-window (clip finished,
utterance row not yet linked at `core/MemoirStudio.kt:130-133`) but drops the edge cases silently.
**Plan (draft only):** recover *all* pending clips into a queue (not one), surfaced in the Vault
UI with per-clip Retry/Discard; add an orphan sweep at startup listing unlinked `.m4a` files with
re-link-or-delete; treat duration-0 files as "damaged clip — keep or delete?" instead of silently
skipping; gate `endSession()` on `pendingClip == null` (or carry the clip across the session
end). Tests: two orphan clips → both offered; duration-0 clip → surfaced, not swallowed;
end-session-with-pending → blocked or carried.

#### BR-11 — MAJOR — No migration mechanism exists; the first schema bump has no path, only a brick wall (F1 + BKR-11)
**Evidence:** zero hits for `Migration(`, `ALTER TABLE`, `onUpgrade`, `onDowngrade`,
`destructive`, `DROP TABLE`, `deleteDatabase` across `android/`, `etl/`, `schema/` (the one
`migrate` hit is a CI-action doc line). Only versioned files are `schema/memoir_v1.sql` (114
lines: 7 tables + 2 FTS5 + 6 triggers + 4 indexes) and `schema/lexical_ref_v1.sql` (51 lines) —
version-1-only, no v2 scaffolding, no `ALTER`. The version is a hard-coded literal in two places
(`MemoirDatabase.kt:16` gate, `:22` `PRAGMA user_version = 1`); Pack 6's `CURRENT_DB_VERSION`
constant does not exist. Schema files cannot even carry their own version stamp:
`MemoirDatabase.kt:21` filters out every statement starting with `PRAGMA`, so a
`PRAGMA user_version = N` in a future schema file would be silently dropped. `format_version`
vs `db_schema_version` is not modelled anywhere.
**Why it matters (Pack 6):** the book requires a staged `Migration(n, n+1)` chain; the app has
the refusal half and none of the upcast half. The moment any v2 DB appears (restore from a newer
install, or a future app version shipping v2), the app refuses and offers the user no upgrade, no
export, and no recovery — data is preserved but inaccessible. Note the refusal itself is correct
and must not be "fixed" by adding a destructive fallback (none exists today — verified clean, §4).
**Plan (draft only):** new `data/Migrations.kt` — `CURRENT_DB_VERSION = 1` constant;
`MemoirDatabase` takes `migrations: List<MigrationStep>` where each step is `(from, to,
List<String>)` of `ALTER`/data-migration SQL run inside one `BEGIN IMMEDIATE` transaction with
`user_version` bumped only on commit (Room `Migration(n,n+1)` language does not apply — hand-rolled
SQLite, so the chain is versioned schema-step functions); gate becomes
`require(version in 0..CURRENT_DB_VERSION)` with unknown-future still refusing (this also closes
BR-25); add `schema/memoir_v2.sql` only when a real v2 change lands, plus a committed golden v1
fixture (< ~100 KB, BR-16) and a `v1→v2` upgrade test. Files: `data/MemoirDatabase.kt`, new
`data/Migrations.kt`, new test in `data/MemoirDatabaseTest.kt`. **Decision for Glenn:**
whether v2 keeps the hand-rolled chain or moves to Room migrations.

#### BR-12 — MAJOR — Seed swap validates *after* replacing the live file — a bad asset destroys the last good seed with no rollback (F3)
**Evidence:** `MemoirApplication.kt:46-53`: SHA mismatch → `.tmp` + `fd.sync()` + `ATOMIC_MOVE
REPLACE_EXISTING` overwrites `lexical_ref.db` (`:50-52`); only **then** is `LexicalRefDatabase`
constructed (`:54`), whose `quick_check` (`data/LexicalRefDatabase.kt:12`) and `meta
schema_version == "1"` check (`:13`) run against the already-installed file. There is no backup
copy of the previous good `lexical_ref.db` anywhere. If the shipped asset is corrupt or
wrong-version, the good seed is gone and every subsequent launch repeats copy-then-fail — the app
can never open until an app update ships a good asset.
**Why it matters (Pack 5, golden rule 2):** "verify everything in staging before touching live
data." The per-file atomic move (WO-005 P2-17, verified still present — not re-filed) makes the
*replace* atomic, not the *decision*; Pack 5 also requires keeping a live rollback copy until the
new DB opens cleanly. The seed is rebuildable from the APK, so this is app-bricking, not
user-data loss — hence major, not blocker.
**Plan (draft only):** validate the asset bytes *before* the move — open the staging `.tmp` file
read-only via `LexicalRefDatabase(BundledSqlConnection(staging, readOnly = true))` and close it;
only then `ATOMIC_MOVE`; keep the previous good file as `lexical_ref.db.prev` (one generation)
until the new one opens cleanly, deleting it after a successful open. Files:
`MemoirApplication.kt`, test asserting a corrupt staged asset leaves the previous good seed in
place and the app opens.

#### BR-13 — MAJOR — No archive format: no ZIP, no manifest, no Zip-Slip/Zip-Bomb guards (BKR-04)
**Evidence:** zero `java.util.zip` / `ZipEntry` / `CRC32` hits in main or test;
`manifests/assets_manifest.json` is UI-only, hash-free, never read at runtime (prior-audit R-22 —
not re-filed; the backup `manifest.json` is a different manifest).
**Why it matters (Pack 1):** without a manifest there is no tamper-evident, versioned,
self-describing archive — a truncated or foreign archive restores blind.
**Plan (draft only — fold into BR-01's PR 1):** `manifest.json` via existing
`kotlinx-serialization-json` (`android/app/build.gradle.kts:71`):
`{app_id, format_version, db_schema_version, created_at, files: [{path, bytes, sha256}]}`; ZIP
writer with canonical-prefix Zip-Slip check (reuse the `ModelStorageManager.kt:135-137` idiom),
100× Zip-Bomb ratio quota, `STORED` for already-compressed media (mind the prior-audit R-10
`STORED` gotcha: set size/compressedSize/CRC before `putNextEntry()`); magic-byte validation
`PK\x03\x04` on import (precedent: `ModelStorageManager.kt:141-154` GGUF magic). Tests: Pack 9
gate 5 + a manifest-tamper test (flip one manifest digest ⇒ refusal).

#### BR-14 — MAJOR — No portable encryption: no KDF/crypto dependency; Argon2id needs a new dep (BKR-05)
**Evidence:** zero crypto hits of any kind — zero `Argon2`, `BouncyCastle`, `libsodium`, `Tink`,
`javax.crypto`, `Cipher`, `KeyStore`, `SecretKey`, `EncryptedSharedPreferences` in main code or
`build.gradle.kts`. The DB itself is plaintext (no SQLCipher dependency), so `.sbk` passphrase
encryption is the *only* encryption story a backup would have; persona files
(`filesDir/persona`) and audio (`.m4a`) are likewise plaintext today. The book's C10 gap is live
here: Argon2id is not in the Android SDK, so `.sbk` needs either a new dependency or the
zero-dependency fallback. There is no Keystore usage to un-reuse — Pack 3's "Keystore keys cannot
encrypt portable backups" is vacuous here (nothing to migrate), but it must be written as a
constraint in the implementation plan.
**Why it matters (Pack 3):** a plaintext `.zip` backup of a private journal is a privacy failure
on any shared medium; and the first implementer reaching for Keystore/`EncryptedSharedPreferences`
would build a same-device-only backup mislabelled portable.
**Plan (draft only — PR 2, `.sbk`):** decide KDF first (Glenn's call): (a) Bouncy Castle
`Argon2BytesGenerator` (new dep, MIT, book params 64 MiB/t=3/p=1 — measure the 64 MiB transient
on the 4 GB Moto G), or (b) zero-dep `PBKDF2WithHmacSHA256` 600k iterations. Then
`SbkArchive.kt`: `SBK1` header + ver + KDF params + 16 B salt + 12 B nonce bound as AEAD AAD,
64 KB AES-256-GCM frames, key/passphrase zeroize in `finally`; passphrase entry UI with explicit
"portable" labelling; never Keystore-wrap the passphrase. Tests: Pack 9 gate 6 + a KDF-parameter
downgrade test (header claiming weaker params ⇒ refusal) + a zeroize assertion where feasible.
**Decision for Glenn:** KDF choice — Bouncy Castle Argon2id vs zero-dep PBKDF2-HMAC-SHA256 600k.

#### BR-15 — MAJOR — No staged-restore protocol: no rollback copy, no atomic swap, no stale WAL/SHM deletion, no commit step (BKR-06)
**Evidence:** no rollback directory, no swap code, zero `-wal`/`-shm` hits repo-wide. The live DB
is WAL (`MemoirDatabase.kt:18`), so a swap that leaves `memoir.db-wal`/`-shm` behind would
resurrect pre-restore pages — this step is load-bearing, not cleanup. Also a hole in the reopen
path: a restored **v0 (empty) file would be silently schema-initialised** by the constructor
(`MemoirDatabase.kt:20-23`) instead of refused — restore must reject `user_version == 0` before
constructing.
**Why it matters (Pack 5, steps 4–7):** without staging, a failed restore destroys the live DB —
the exact data-loss mode Pack 5 exists to prevent.
**Plan (draft only — PR 3, restore, after BR-02):** `BackupRestoreManager.restore(uri)`: SAF
`OpenDocument` (launcher already exists for GGUF, `MainActivity.kt:63` — one new call site, not a
new mechanism) → stage to `cacheDir/restore-staging/` (new directory; `cacheDir` is never used
today, BR-26) → magic bytes → Zip-Slip → manifest SHA-256 → `quick_check` on staged DB → schema
check (refuse > current, refuse v0; upcast v<current when the chain from BR-11 exists) →
pre-flight gates (app-ID match, disk ≥ 2.2× uncompressed — BR-27) → quiesce (BR-02) → move live
`memoir.db` (+ `-wal`/`-shm`) to `rollback/` → atomic move staged→live → delete stale
`-wal`/`-shm` → reopen + `quick_check` + smoke read → commit (delete rollback) or automatic
rollback on any failure → rebuild studio. Tests: Pack 9 gates 3 and 4 + a mid-swap-failure
injection test asserting the live DB survives byte-identical.

#### BR-16 — MAJOR — No Pack 9 CI suite and no golden v1 fixture; the future-version test proves almost nothing (BKR-08 + F7 + F8)
**Evidence:** no `src/test/resources` directory exists; no golden fixture of any kind exists.
`MemoirDatabaseTest.kt:214-221` (`newerSchemaIsRejectedWithoutDowngradingIt`) sets
`user_version = 9` on an **empty** file (no tables, no rows) and asserts only that
`user_version` is still 9. It never tests v2 (the realistic next version), never uses a
populated DB, never places an uncheckpointed `-wal` beside the file, never asserts table/data
bytes or sidecars are untouched, and never covers the seed's `meta='2'` refusal or the
`MemoirApplication` open path (error surfacing, BR-22 leak). The refusal's no-write guarantee is
unproven for WAL DBs: `BundledSqlConnection` opens the file before `MemoirDatabase.init` runs,
and the first `PRAGMA user_version` read is itself a DB access on a WAL-mode file — no code
observes or pins `-wal`/`-shm` bytes around a refusal (track 3, F8 — not asserted as a write,
only as unproven). **Correction to the book:** the book's "< 50 KB fixtures" does not hold here —
an empty v1 DB built from `schema/memoir_v1.sql` measured **98,304 bytes** (host Python SQLite
3.45.1, scratch file outside the worktree, deleted after measuring). Either the fixture budget
becomes ~100 KB, or the fixture is built with `page_size=1024`, or it is a schema-subset fixture.
**Why it matters (Pack 9, golden rule 8):** gates 2–3 of the book's 6-gate suite (golden upgrade,
future-schema clean refusal) have no fixture behind them; an untested restore path is the book's
"data-loss bomb" — every gate green today is green by absence, not by verification.
**How this differs from prior-audit R-16/R-17/R-24 (explicit non-conflation):** R-16 pins the
*rendered Markdown string* (byte-equality against a checked-in `.md`); the Pack 9 suite pins a
*binary archive + database* (round-trip row equality, schema upgrade, bit-flip rollback, Zip-Slip,
AEAD). They share only infrastructure (`TestVault`, `JdbcSqlConnection`, the pinned-clock
determinism discipline from `TestVault.kt:46`). R-17 is a privacy negative test over exporter
output; Pack 9 gate 6 is a crypto negative test (wrong passphrase ⇒ AEAD failure, no plaintext).
R-24 pins `exportedAt` for Markdown determinism; Pack 9 determinism concerns manifest bytes and
`VACUUM INTO` output reproducibility. Building one suite does not satisfy the other.
**Plan (draft only — PR 5, CI; lands incrementally alongside BR-01/BR-15/BR-14):** new
`data/BackupRestoreTest.kt` (+ `data/RestoreGoldenTest.kt`) implementing the six gates, all on the
existing JVM harness (`TestVault`/`JdbcSqlConnection`, sqlite-jdbc 3.46.1.3 — no device leg, no new
CI job; `testDebugUnitTest` in `.github/workflows/ci.yml:43` already runs them). Unlike the
SQLCipher repos (handbook C9), MemoirForge is in the JVM-testable class — plain bundled SQLite on
both paths (bundled 3.46 app-side, sqlite-jdbc 3.46.1.3 test-side, via the shared `SqlConnection`
interface) — so the book's "zero emulator needed" claim *does* hold here once the manager exists.
Gate-by-gate: (1) round-trip uncheckpointed-WAL export → wipe → lossless restore, asserting
row-for-row equality **and** FTS search still works; (2) golden v1→current upgrade; (3) future
v999 refusal through the *restore* path (live DB byte-identical afterwards); (4) 1-byte bit-flip
rollback preserving the live DB; (5) Zip-Slip rejection; (6) wrong-passphrase AEAD failure.
Commit a generated golden v1 `.db` (from `schema/memoir_v1.sql` + fixed seed rows, built with the
pinned test clock) and record the fixture-size decision (~100 KB vs `page_size=1024` vs subset).
**Decision for Glenn:** golden-fixture size (~100 KB budget vs `page_size=1024` vs schema-subset).

### Minors

#### BR-17 — MINOR — Partial (single-chapter) exports are indistinguishable from full exports; the file never states its scope (B-08)
**Evidence:** `request.chapterId` selects one chapter (`editor/MemoirExporter.kt:75-78`); the file
then contains only that chapter, omits unbound scenes (`:94-100`), and computes the footer era
range over included scenes only (`:101-107`, `eraRange`, `:152-158`). No "partial export" header,
no chapter-count/total, no scope line is emitted. The export title is a per-export ephemeral
string defaulting to `"Sovereign Memoir"` (`:87`; book-identity gap already filed as prior-audit
R-03 — cited, not re-filed).
**Why it matters (Pack 1):** a user archiving chapter-by-chapter (the UI offers per-chapter chips,
`ui/ManuscriptScreen.kt:304-310`) can mistake one chapter's file for the whole memoir — a
silent-completeness failure for a backup story.
**Plan (draft only):** add a scope line to the metadata footer when `chapterId != null` — e.g.
`Scope: chapter "<title>" only (1 of N chapters)` — and the same scope into BR-04's
machine-readable footer block. Tests: single-chapter export asserts the scope line; full export
asserts its absence.

#### BR-18 — MINOR (residual, not a re-file) — Export is still dropped when the voice orb is busy; WO-006's fix only added a transient hint (B-09)
**Evidence:** `ui/MemoirViewModel.kt:78-82` — the command loop still executes only
`if (orb == OrbState.IDLE)` and otherwise emits `CommandGate.busyHint(orb)` (`:137-140`,
"Voice Orb is busy — tap Stop to interrupt"). WO-006 DEEP-P3-03 holds as written (the drop is no
longer *silent* — verified present). But the export command is still discarded,
`hasPendingExport` was already cleared (`MainActivity.kt:77`), and the already-picked SAF
destination URI is lost — the user must redo the file picker. The snackbar is transient and leaves
no record.
**Why it matters:** this is prior-audit R-05's remaining half, narrowed to the backup-reliability
angle: the one action that produces the user's only off-device copy can vanish mid-flow with no
retry. Filed as a minor residual rather than re-filing R-05.
**Plan (draft only):** exempt `writeExport` from the orb gate (export touches only
`memoir.snapshot()` and holds no orb state — the same exemption argument as R-05's option (b)),
or queue export commands until IDLE instead of dropping them. Tests: ViewModel test driving
`export()` while orb is SPEAKING asserting the write still happens (or is queued and then executed).

#### BR-19 — MINOR — Nothing tells the user the export is lossy and is not a backup (B-10)
**Evidence:** no doc or UI string says the Markdown export cannot restore the vault.
`README.md:9,13` describes export as "pseudonym Markdown export" with no loss inventory;
`docs/WO-004_IMPLEMENTATION.md:61-65` describes the exporter without listing dropped fields; UI
copy says only "Exporting never changes memoir.db." (`ui/ManuscriptScreen.kt:297-298`) and
"Choose file and export Markdown" (`:321`). Verified: the word "backup" is never (mis)applied to
the export — there is no false claim, only silence.
**Why it matters (Pack 1):** Pack 1 blesses Markdown as a backup *format* only alongside a binary
backup and with the loss contract explicit. A user who reasonably treats the exported file as "my
memoir, backed up" discovers the loss only after the vault is gone.
**Plan (draft only):** one paragraph in `README.md` + one line under the export card in
`ManuscriptScreen.kt` listing what the Markdown does *not* contain (original audio, verbatim
sources unless appendix on, cast/mention data, open loops) and pointing at the binary backup once
BR-01 lands; plus the uninstall warning from BR-01's plan (Settings + export card: "Uninstalling
MemoirForge permanently deletes your private vault — export Markdown regularly; there is no cloud
backup."). No code change beyond copy. **Decision for Glenn:** wording only.

#### BR-20 — MINOR — Backgrounding (or Stop) mid-recording silently deletes the partial clip (DL-05)
**Evidence chain:** `MainActivity.onStop` → `ui/MemoirViewModel.kt:118-124` (`onStop`) →
`voice/VoiceOrbController.kt:194-197` (`onStop`) → `:186-190` (`stopNow`) → `:239-246`
(`invalidateResources`) → `recorder.abort()` → `voice/AudioVaultRecorder.kt:119-128` (`abort()`
deletes the partial file). So an incoming call or app-switch mid-recording discards the take
exactly as if the user had pressed Stop. The status text, "Stopped. Completed clips and saved
memories are kept." (`VoiceOrbController.kt:188-189`), never mentions the partial being discarded.
`abort()`-on-stop is arguably by design (a partial take is not a memory); the defect is the
silence plus the routine lifecycle trigger.
**Why it matters (Pack 2/4):** process-lifecycle loss of in-progress work with no user-visible
signal; the user may reasonably believe the interrupted recording is recoverable like a
killed-process clip (BR-10).
**Plan (draft only):** confirm intent with Glenn first. If keep-as-designed: surface a snackbar
("Partial recording discarded") whenever `abort()` deletes a non-empty file on background-stop.
If change: keep the partial file and let `findPending` offer it (it already handles unlinked files
with duration > 0).

#### BR-21 — MINOR — Process death loses unapplied persona drafts and orb/partial-transcript state (config change is safe) (DL-06)
**Evidence:** persona drafts live only in the in-memory `_drafts` flow
(`persona/PersonaStore.kt:14-15`); `edit()` (`:43-46`) updates the flow only, and nothing reaches
disk until `apply()` (`:52-63`, journal + atomic writes). `VoiceOrbState`
(`voice/VoiceOrbController.kt:33-40`, incl. `partialTranscript`) is likewise in-memory. Mitigations
that work: the typed draft and the pending export request survive via `rememberSaveable`
(`MainActivity.kt:51,53-58`); the ViewModel survives config change; `MainActivity.kt:88-90`
restores the draft from `partialTranscript` when an error + pending clip are present; committed
vault data is re-read from the DB on every `operation()` refresh
(`core/MemoirStudio.kt:261-272`).
**Why it matters:** low — drafts are small and re-creatable, and the persona files themselves are
atomic-write protected. It is the residual process-death gap once BR-10 is fixed.
**Plan (draft only):** persist persona drafts to disk on edit (reuse the existing
`.apply-journal.json` mechanism with a distinct draft marker, or a `*.draft` sidecar per file) and
restore them at `PersonaStore` init; or accept the loss and document it. No orb-state persistence
needed — the clip file is the durable part.

#### BR-22 — MINOR — Leaked SQLite connection on future-version refusal (F4)
**Evidence:** `MemoirApplication.kt:56` constructs `BundledSqlConnection(...)` inline as the
`MemoirDatabase` constructor argument. When `init`'s `require` throws, the connection object is
unreachable and never closed; the `catch` at `:70-73` closes only `lexical`. (`MemoirDatabase.init`
itself also never closes `sql` on its own failure.)
**Why it matters (Pack 5):** a leaked connection holds the DB file handle and `-shm` open while
the app sits on the error screen; a later retry (`openStudio()` again) would stack a second
connection. Small, but it is a leak on exactly the error path Pack 6 cares about.
**Plan (draft only):** hold the connection in a local `val`, `try { MemoirDatabase(...) } catch {
connection.close(); throw }` in `MemoirApplication.openStudio()`; same guard inside
`MemoirDatabase.init` (close `sql` before rethrowing the version failure). Test: open a v9 file
through the application path and assert no open handle remains (or at minimum that a second
`openStudio()` succeeds after the first refusal is cleared).

#### BR-23 — MINOR — No stale `-wal`/`-shm` deletion on any swap path (latent Pack 5 violation) (F5)
**Evidence:** zero `-wal`/`-shm` hits repo-wide (code, ETL, docs). The seed swap
(`MemoirApplication.kt:50-52`) replaces only `lexical_ref.db`; the ETL bundle step
(`etl/build_seed_db.py:176-180`) likewise replaces only the file.
**Why it matters (Pack 5, golden rule 3):** "always delete stale `-wal`/`-shm` on swap." Currently
vacuous in practice — the seed ships `journal_mode = DELETE` (`schema/lexical_ref_v1.sql:1`,
verified live on the shipped asset: `journal_mode='delete'`, 16 pages × 4096 B = 65,536 B) and is
opened read-only, so no `-wal` should exist — but nothing enforces that at swap time. If a future
seed ever ships WAL mode, stale sidecars from the old file would silently attach to the new DB.
Same gap will apply to any future memoir-restore path.
**Plan (draft only):** in the seed-swap block, delete `lexical_ref.db-wal` / `-shm` siblings
alongside the atomic move (after the new file is verified open, per BR-12); add a comment + test
asserting a planted stale `-wal` next to the seed does not survive a swap. One-line-class change;
no new files.

#### BR-24 — MINOR — Seed versioning is split-brain, its refusal message is cryptic, and its FTS smoke query is vacuous (F6)
**Evidence:** the built seed carries `PRAGMA user_version = 0` — verified live against the shipped
asset (`android/app/src/main/assets/lexical_seed.db`, read-only query) — because neither
`schema/lexical_ref_v1.sql` nor `etl/build_seed_db.py` (which sets only `meta` rows
`schema_version='1'`, `build_seed_db.py:95`) ever sets `user_version`. The app's version signal is
instead the `meta` TEXT value, checked by bare `check(...)`
(`data/LexicalRefDatabase.kt:13`), which throws `IllegalStateException("Check failed.")` with no
message — that literal string is what the user sees in the banner via
`ui/MemoirViewModel.kt:96`. Separately, the FTS smoke query at `LexicalRefDatabase.kt:14`
discards its result, so a seed with zero `'sharp'` hits still opens (contrast the ETL, which at
least asserts `>= 2` hits, `build_seed_db.py:117-120`).
**Why it matters (Pack 6):** two DBs, two version schemes (`user_version` int vs `meta` text);
the seed's future-version refusal exists but is undebuggable by the user, and one of its two
open-time checks does nothing.
**Plan (draft only):** set `PRAGMA user_version = 1` in the ETL (`build_seed_db.py`) and assert it
in CI's `cmp` step; in `LexicalRefDatabase.init`, give both checks messages (`check(... ) {
"Lexical reference schema is version $v, this app supports 1" }`) and assert the smoke query
returns ≥ 1 row. Files: `etl/build_seed_db.py`, `data/LexicalRefDatabase.kt`, tests in
`data/LexicalRefDatabaseTest.kt`.

#### BR-25 — MINOR — A negative `user_version` slips past the gate and proceeds schema-less (F9)
**Evidence:** `MemoirDatabase.kt:16` upper-bounds only (`require(version <= 1)`). `version = -1`
passes, `version == 0` is false, so no schema is applied — the app proceeds against a DB with no
tables and crashes on its first query (`no such table`). `user_version` is a signed 32-bit field,
so a negative value is representable by any tool that writes it.
**Why it matters (Pack 6):** the gate's contract is "0 = create, 1 = open, >1 = refuse"; negative
values are a fourth, unhandled case that fails late and confusingly instead of cleanly.
**Plan (draft only):** change the gate to `require(version in 0..CURRENT_DB_VERSION)` (with
BR-11's constant) so negatives refuse with the same message; add a one-line test
(`user_version = -1` → refusal). File: `data/MemoirDatabase.kt`. Fold into BR-11's PR.

#### BR-26 — MINOR — No `cacheDir` staging area (Pack 4/5) (BKR-09)
**Evidence:** zero `cacheDir` hits in `android/` (coordinator-verified). Staging precedents all
live in `filesDir`/databases (`ModelStorageManager.kt:76-77,141-145`, `PersonaStore.kt:84-88`,
`MemoirApplication.kt:50-51`).
**Why it matters:** staging in `filesDir` would put transient multi-hundred-MB files next to user
data; `cacheDir` is auto-evictable and the book's prescribed location. Low severity because the
staging *pattern* is proven and the location is a one-line change.
**Plan (draft only):** create `cacheDir/backup-staging/` and `cacheDir/restore-staging/` in the
manager's init, always delete staging in `finally` (precedent:
`ModelStorageManager.kt:145-147`). Fold into BR-01/BR-15's PRs.

#### BR-27 — MINOR — No free-space pre-flight on any backup/restore path (Packs 2/5) (BKR-10)
**Evidence:** `StatFs`/`usableSpace` primitives exist (`core/DeviceConditions.kt:22`,
`voice/AudioVaultRecorder.kt:45`) but no backup/restore gate uses them.
**Why it matters:** a restore needs live + rollback + staged copies simultaneously (book's 2.2×
rule of thumb); without the gate the failure surfaces mid-swap as ENOSPC. Minor, not major,
*provided* BR-15's rollback copy exists — with rollback intact, disk-full is a failed restore,
not data loss.
**Plan (draft only):** pre-flight in `restore()` and `export()`: `StatFs(filesDir).availableBytes`
vs 2.2× uncompressed (restore) / 1.1× compacted DB (export, `VACUUM INTO` temp space); reuse the
`HardwareGate.kt:46` comparison shape and the `AudioVaultPolicy.requireStorage` error style.
Fold into BR-01/BR-15's PRs.

## 4. Verified clean (do not re-file)

- **Future-version refusal exists, correctly ordered, tested, and surfaced as an error, not a
  crash.** `MemoirDatabase.kt:15-16` read + `require` precede all PRAGMA writes (`:17-19`) and
  schema application (`:20-23`); test `MemoirDatabaseTest.kt:214-221` proves `user_version` stays
  9; `IllegalArgumentException` is caught by `MemoirViewModel.kt:94-97` into `StudioState.error`.
  Handbook notes C7 confirmed.
- **No destructive migration anywhere.** Zero `fallbackToDestructiveMigration` / `deleteDatabase` /
  `DROP TABLE` / `ALTER TABLE` / `onUpgrade` / `Migration(` hits in `android/`, `etl/`,
  `schema/`. Pack 6's "never destructive" half is satisfied by absence.
- **D2D transfer is genuinely blocked; the handbook's C2 hole does NOT apply here.**
  `targetSdk = 35` (`android/app/build.gradle.kts:23`, ≥ API 31, so `data_extraction_rules`
  governs). `res/xml/data_extraction_rules.xml`: `device-transfer` excludes all 9 domains —
  `root`, `file`, `database`, `sharedpref`, `external`, `device_root`, `device_file`,
  `device_database`, `device_sharedpref` — each at path `"."`; `cloud-backup` excludes the same 9
  plus `disableIfNoEncryptionCapabilities="true"`. Entry-by-entry match with the domain set
  enforced by `ProjectContractTest.kt:42-57`.
- **Backup opt-out complete on all API levels:** `allowBackup="false"` +
  `fullBackupContent="false"` (`AndroidManifest.xml:17-19`); no `backup_rules.xml` is needed
  (API 31+ uses `data_extraction_rules`; API ≤30 is covered by `fullBackupContent="false"`). No
  `INTERNET` permission (`ProjectContractTest.kt:14-31`).
- **No raw copy of an open WAL DB exists.** There is no copy path touching `memoir.db` at all
  (no backup/restore/`VACUUM INTO`/export-of-DB; Markdown export reads via `snapshot()`, never
  the file). The two `.db` copy paths that do exist (seed in app + ETL) copy from a closed source /
  in-memory asset bytes, not an open WAL DB — no Pack 2 violation. The *absence* of any binary
  backup is BR-01, not a new finding.
- **Seed copy is atomic, both sides.** App: `MemoirApplication.kt:50-52` (`.tmp` + `fd.sync()` +
  `ATOMIC_MOVE`); ETL: `etl/build_seed_db.py:176-180` (staging copy + `os.fsync` + `os.replace`).
  WO-005 P2-17 closure stands.
- **Seed opened strictly read-only.** `MemoirApplication.kt:54` (`readOnly = true`),
  `LexicalRefDatabase.kt:11` (`PRAGMA query_only = ON`), `quick_check` gate at `:12`; test
  proves byte-identical seed after writes. Seed asset verified live (read-only):
  `user_version=0`, `journal_mode='delete'`, `meta schema_version='1'`,
  `integrity_check='ok'`, `quick_check='ok'`, 65,536 bytes.
- **WAL + FK + busy_timeout set on every memoir open.** `MemoirDatabase.kt:17-19`; test
  `MemoirDatabaseTest.kt:197-204` pins `journal_mode='wal'`, `foreign_keys=1`.
- **VACUUM INTO is available in principle on both paths.** Bundled SQLite
  (`androidx.sqlite:sqlite-bundled:2.5.0`, `android/app/build.gradle.kts:69`, upstream pin 3.46.0)
  app-side; `org.xerial:sqlite-jdbc:3.46.1.3` (`build.gradle.kts:76`) test-side — both ≫ 3.27.
  No code asserts the version; BR-01's plan adds a `sqlite_version() >= 3.27` assertion rather
  than relying on this triangulation. One structural constraint: `VACUUM INTO` cannot run inside
  a transaction, and the only transaction helper is `SqlStore.kt:26-37`.
- **JVM-testable SQLite on both paths — the book's "zero emulator needed" claim holds here.**
  Plain bundled SQLite via the shared `SqlConnection` interface; all six Pack 9 gates can run on
  JVM with no device leg, unlike the SQLCipher repos (handbook C9). A device leg would only be
  needed for the SAF picker UX itself, which is not one of the six gates.
- **Reusable precedents, all verified in code:** SHA-256 streaming pattern
  (`ModelStorageManager.kt:72,121-130` — needs extraction into one shared helper, not
  reinvention); canonical-path containment idiom, i.e. the Zip-Slip shape
  (`ModelStorageManager.kt:135-137`, `voice/AudioVaultPlayer.kt:24`,
  `voice/AudioVaultRecovery.kt:19-20`); atomic stage → `fsync` → `ATOMIC_MOVE` → cleanup-in-`finally`
  (three sites); SAF `OpenDocument` (`MainActivity.kt:63`) and `CreateDocument` (`:68`) both wired
  through `MemoirViewModel`; GGUF magic-byte validation precedent
  (`ModelStorageManager.kt:141-154`); free-space primitives (`DeviceConditions.kt:22`,
  `HardwareGate.kt:46` model-load gate, `AudioVaultRecorder.kt:32,37-39,45` 64 MiB minimum);
  `kotlinx-serialization-json:1.7.3` (`build.gradle.kts:71`) already a dependency, so
  `manifest.json` needs no new dependency; deterministic test clock (`TestVault.kt:46`, fixed
  `now = 123456789L`).
- **Rebuildable assets need no backup:** GGUF re-importable via SAF + GGUF-magic + exact-size +
  SHA-256 + atomic install (`ai/ModelStorageManager.kt:70-145`); lexical seed re-installed from
  assets on SHA-256 mismatch (`MemoirApplication.kt:44-53`).
- **The main kill-window recovery exists and is sound:** recorder writes the clip file first
  (`AudioVaultRecorder.kt:63-71`), `evaluate()` links `audioPath` into the utterance row
  (`core/MemoirStudio.kt:130-133`), and a kill between the two is recovered by `findPending` on
  next launch. Config change is safe: ViewModel survives; draft + pending export request in
  `rememberSaveable` (`MainActivity.kt:51-58`).
- **Pseudonym substitution does not mutate the vault.** `MemoirExporter` renders from
  `VaultSnapshot` strings only; prior-audit R-17 / WO-005 P2-11 coverage stands.
- **Export ordering is deterministic given a pinned timestamp.** Chapters sorted by `orderIndex`
  then `id`, scenes by `yearStart`/title/`id` (`editor/MemoirExporter.kt:74-80`); tests pin
  `exportedAt = 0L`. (Byte-equality itself is still unasserted — prior-audit R-24, cited.)
- **GGUF model import is not a memoir import — confirmed and excluded.**
  `MainActivity.kt:63-66`, `MemoirStudio.importModel` (`MemoirStudio.kt:72-83`), `MemoirViewModel`
  (`:92-94`). It touches only model storage.
- **No accidental copy-out:** zero `FileProvider` / `ACTION_SEND` / share intents in main; the only
  SAF surfaces are Markdown export and GGUF import.
- **No vault-wide wipe/reset exists** (only per-item deletes, `MemoirStudio.kt:253-256`) — nothing
  for a restore implementation to collide with or be built on top of; the WO-006
  confirmation-dialog UX pattern (`ui/ManuscriptScreen.kt:588-612`) is the reusable piece.
- **WO-006 DEEP-P3-03 holds:** busy-orb commands emit a snackbar hint instead of vanishing
  silently (`MemoirViewModel.kt:78-82`, `CommandGate`, `:137-140`).
- **No `noBackupFilesDir` usage is needed:** zero `cacheDir`/`getExternalFilesDir`/
  `noBackupFilesDir` hits in main; everything lives in private internal storage, already covered
  by the exclude-everything rules via the `file` domain.

## 5. Decisions for Glenn (not decided here)

- **D6 (book's) — MemoirForge binary backup:** add `VACUUM INTO` + manifest alongside Markdown,
  or keep Markdown-only deliberately? (BR-01.) If yes: plaintext archive vs passphrase-encrypted
  `.sbk` (BR-14); audio in the backup by default or opt-in, "Database Only (Fast)" vs
  "Full + Media" (BR-07); persona files in or out (BR-07 sub-decision).
- **KDF choice:** Bouncy Castle Argon2id (book params 64 MiB/t=3/p=1 — measure the 64 MiB transient
  on the 4 GB Moto G) vs zero-dep PBKDF2-HMAC-SHA256 600k iterations. (BR-14.)
- **Restore re-init shape:** in-process studio rebuild (BR-02 plan) vs Activity/process restart
  after swap.
- **Migration chain:** hand-rolled versioned schema steps vs moving to Room migrations when v2
  lands. (BR-11.)
- **Golden fixture size:** ~100 KB budget vs `page_size=1024` vs schema-subset fixture. (BR-16.)
- **Appendix default:** keep `includeAppendix` default off, or default on for exports (privacy
  trade-off: verbatim text is the most sensitive content). (BR-06.)
- **Markdown footer hash now, or wait for the binary-backup manifest?** (BR-04.)
- **DL-05 intent check:** is abort-on-background-stop deliberate? If yes, only the "discarded"
  notice is needed. (BR-20.)
- **Sequencing suggestion (not a decision):** BR-02 (quiesce/re-init) → BR-01/03/04/13 (export +
  archive) → BR-15 (staged restore) → BR-14 (`.sbk`) → BR-07 (media) → BR-11/16 (migration +
  CI gates, landing incrementally with each PR).

## 6. Ranked implementation-PR plans (draft plans only — nothing built)

Suggested order: P0 → P1 → P2 → P3 → P4 → P5 → P6 → P7 → P8 → P9 → P10 → P11 (P11's gates
land incrementally with P1/P3/P4).

| Plan | Findings | Scope (draft) | Gating |
|---|---|---|---|
| **P0 — Quiesce / re-init prerequisite** | BR-02 | `MemoirApplication.closeStudio()` + `MemoirStudio.close()`; cancel inference, stop voice/recording, drain `operation` mutex, require orb IDLE, `memoir.close()`, null cached studio; rebuild path re-running `openStudio()` + re-pointing ViewModel/controller/turn-store (or Activity restart). Tests: close mid-use + reopen, no lost writes, swapped file read. | None — land first; blocks P3 |
| **P1 — Binary backup export + archive format** | BR-01, BR-13 (VACUUM INTO half), BR-04 (manifest half) | `data/BackupRestoreManager.kt` + `data/BackupManifest.kt`: `quick_check` → `VACUUM INTO` to staging (outside any `transaction {}`) → `quick_check` on snapshot → `manifest.json` (app_id, format_version, db_schema_version, per-file bytes + SHA-256) → ZIP (DB compressed, media `STORED`, Zip-Slip canonical check, 100× Zip-Bomb quota, `PK\x03\x04` magic) → SAF `CreateDocument` 64 KB chunked copy. One shared `Sha256` helper extracted from `ModelStorageManager.kt:121`. `cacheDir/backup-staging/` (BR-26). Tests: Pack 9 gate 1 + manifest-shape test. | **D6** |
| **P2 — Integrity gate + last-known-good copy** | BR-03 | `PRAGMA quick_check` in `MemoirDatabase` init (fail closed, distinct error); rotating `VACUUM INTO` snapshot to `memoir.db.bak` after clean `quick_check`; startup "restore last good copy" path keeping the corrupt file aside; FTS rebuild on index mismatch. Tests: corrupt-header / bit-flipped fixtures. | None |
| **P3 — Staged restore** | BR-15, BR-27 (restore half) | `BackupRestoreManager.restore(uri)`: SAF `OpenDocument` → `cacheDir/restore-staging/` → magic bytes → Zip-Slip → manifest SHA-256 → `quick_check` on staged DB → schema check (refuse > current, refuse v0; upcast when BR-11's chain exists) → pre-flight gates (app-ID, disk ≥ 2.2×) → quiesce (P0) → move live to `rollback/` → atomic swap → delete stale `-wal`/`-shm` → reopen + `quick_check` + smoke read → commit or automatic rollback → rebuild studio. Tests: Pack 9 gates 3/4 + mid-swap-failure injection. | P0, **D6** |
| **P4 — Portable encryption (`.sbk`)** | BR-14 | `SbkArchive.kt`: `SBK1` header + ver + KDF params + 16 B salt + 12 B nonce as AEAD AAD, 64 KB AES-256-GCM frames, zeroize in `finally`; passphrase UI labelled portable; never Keystore-wrap. Tests: Pack 9 gate 6 + KDF-downgrade refusal. | **D6**, KDF decision |
| **P5 — Media portability** | BR-07 | Bundle live-referenced `.m4a` only, relative content-addressed keys `media/<sha256>.m4a`, dedup by SHA-256, skip-present + orphan prune; restore rewrites `audio_path` + re-verifies SHA-256; "Database Only" vs "Full + Media" toggle; persona-file scope sub-decision. Tests: restore-with-audio playback resolution; missing-audio fails loudly. | P1, **D6** scope decision |
| **P6 — Migration chain + golden fixture** | BR-11, BR-25 | `data/Migrations.kt` (`CURRENT_DB_VERSION = 1`, versioned schema-step functions, `BEGIN IMMEDIATE`, `user_version` bump on commit); gate becomes `require(version in 0..CURRENT_DB_VERSION)`; golden v1 fixture committed (size decision per BR-16); `v1→v2` upgrade test when a real v2 lands. | Migration-shape decision |
| **P7 — Seed-swap validation order + seed versioning** | BR-12, BR-24, BR-23 | Validate staged asset read-only *before* the atomic move; keep `lexical_ref.db.prev` one generation until the new seed opens cleanly; delete stale `-wal`/`-shm` siblings at swap; set `PRAGMA user_version = 1` in the ETL + assert in CI; message-bearing checks in `LexicalRefDatabase` + smoke-query assertion. Tests: corrupt staged asset leaves the good seed in place. | None |
| **P8 — Export-loss honesty batch** | BR-04 (footer half), BR-06, BR-17, BR-18, BR-19 | Machine-readable Markdown footer block (`format=md-v1, db_schema_version=1, exported_at, sha256`); appendix-consequence label on the toggle; scope line on partial exports; uninstall warning in Settings + export card; exempt `writeExport` from the orb gate (or queue until IDLE). Tests: footer parse + tamper failure; scope-line tests; export-while-SPEAKING test. | Appendix-default + footer decisions |
| **P9 — Pending-clip recovery + lifecycle losses** | BR-10, BR-20, BR-21 | Recover *all* pending clips into a Vault UI queue (Retry/Discard); startup orphan sweep (re-link-or-delete); duration-0 clips surfaced as damaged; gate `endSession()` on pending clip; "Partial recording discarded" snackbar on background abort (or keep the partial for `findPending`); persona drafts persisted on edit (draft sidecar) or loss documented. Tests: two orphans → both offered; duration-0 surfaced; end-session-with-pending blocked/carried. | BR-20 intent check |
| **P10 — Small hardening batch** | BR-22, BR-23, BR-26, BR-27 | Connection-close guards on the refusal path (`openStudio()` + `MemoirDatabase.init`); stale `-wal`/`-shm` deletion at seed swap; `cacheDir` staging dirs (with P1/P3); free-space pre-flight in `export()`/`restore()` (1.1× / 2.2×). | None |
| **P11 — Pack 9 CI suite** | BR-16 | `data/BackupRestoreTest.kt` (+ `data/RestoreGoldenTest.kt`): the six gates per §3/BR-16, all on the existing JVM harness (`TestVault`/`JdbcSqlConnection`, sqlite-jdbc 3.46.1.3; no device leg, no new CI job — `testDebugUnitTest` already runs them). Gates land incrementally with P1 (gate 1), P3 (gates 3/4), P4 (gate 6), P6 (gate 2); gate 5 with P1. | Fixture-size decision |

## 7. What the tracks could not verify

- **Whether CI is currently green on main** — workflow file read only; no Actions run was queried.
  The WO-006 commit message claims 211 JVM tests; track 4 counted 187 `@Test` annotations across
  26 test files by grep — unreconciled; do not rely on either count without a CI run.
- **On-device SAF behaviour** (what a real `ContentResolver` does on interruption, e.g. partial file
  left behind) — no device, no instrumented test; BR-01/BR-15 rest on the documented
  `ContentResolver` contract and the code as written. No Android SDK exists on this VM.
- **Whether opening a populated v2 WAL DB touches `-wal`/`-shm` before the refusal** (BR-16/F8) —
  needs the golden-fixture test; cannot be settled from code. The "no data was changed" message is
  proven only for `user_version` on an empty test DB.
- **Whether `VACUUM INTO`'s target can be a bound parameter** through `BundledSqlConnection.kt:18-24`
  (`prepare` + `bind`) — unverified; the plan must test it on JVM first and fall back to a
  validated literal path if binding is rejected.
- **Whether real vaults in the wild contain unlinked utterances, ORB turns a user would want
  preserved, or multi-year scenes** where the `Years: min–max` collapse loses information — the code
  paths are verified; prevalence in Glenn's data is not (needs a vault sample, which no track
  accessed).
- **Exact on-disk size of a typical user's audio directory** (drives BR-07's "Full + Media"
  sizing) — not measurable from code; needs a device check.
- **Whether a D2D transfer exclusion behaves identically on every OEM's transfer implementation**
  — verified against the XML + the API 31+ platform rule, not by a device test.
- **The SQLite `synchronous` pragma level and the bundled-SQLite version for `memoir.db`** — neither
  is set or logged in code (`BundledSqlConnection.kt` opens with `BundledSQLiteDriver` defaults), so
  no durability claim beyond WAL mode is made here. The 3.46 version is triangulated from the
  `sqlite-bundled` upstream pin and the `sqlite-jdbc` test dependency, not read from the repo.

## 8. Track provenance

| Track | Scope | Findings filed |
|---|---|---|
| 1 — Export-as-backup | SAF Markdown export vs Pack 1/4/7; what is preserved/dropped, restore-source viability | B-01–B-10 → BR-01 (part), BR-04, BR-05, BR-06, BR-07 (part), BR-08, BR-09, BR-17, BR-18, BR-19 |
| 2 — Data-loss surface | Uninstall / device-switch / process-death / corruption; allowBackup + extraction rules; copy-out paths | DL-01–DL-06 → BR-01 (part), BR-03 (part), BR-07 (part), BR-10, BR-20, BR-21 |
| 3 — Schema & migration | user_version, migration chain, future-version refusal coverage, WAL on copy paths | F1–F9 → BR-03 (part), BR-11 (part), BR-12, BR-16 (part), BR-22, BR-23, BR-24, BR-25 |
| 4 — Restore-shape feasibility | Pack 5 staged restore + Pack 9 CI vs this codebase; VACUUM INTO, SHA-256, ZIP, SAF, staging, KDF | BKR-01–BKR-12 → BR-01 (part), BR-02, BR-03 (part), BR-07 (part), BR-11 (part), BR-13, BR-14, BR-15, BR-16 (part), BR-26, BR-27 |
| Coordinator spot-checks | Remote head + tag, worktree cleanliness, zero-hit greps, refusal ordering, manifest lines, appendix defaults, audio path, close-path absence | BR-01/BR-02/BR-03 evidence confirmed; manifest line correction (§2); WO-006 DEEP-P3-03 verified holding |

*Report written by the audit coordinator from the four track reports plus independent spot-checks.
All finding IDs in the body are reconciled IDs (BR-01–BR-27); track-original IDs (B-/DL-/F-/BKR-)
are shown in parentheses for traceability. Nothing was built, committed, pushed, or PR'd. The
worktree `~/workspace/sovereign-memoirforge-audit-wt-3` was left clean at `feea689`.*
