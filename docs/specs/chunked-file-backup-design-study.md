# Chunked file-backup design study — Seedvault's borg-inspired design vs MemoirForge's ZIP + manifest

**Status:** DESIGN STUDY — SPEC ONLY, prose only. No code in this PR
implements any of it, and no Seedvault code was copied or ported here.
**Source design:** Seedvault (seedvault-app/seedvault), Apache-2.0 main
code, studied as prose. The study compares Seedvault's design, as
documented by its authors, against MemoirForge's existing ZIP +
per-file SHA-256 manifest and staged restore, and concludes the
current design stands for now (see §5).
**License re-verified live 9 Dec 2026:** `seedvault-app/seedvault`,
branch `android17`, head `a5e321fe18ded8142c97dcfd23cb9ef5f657e549`
(merge of PR #1055, "fix(webdav): fall back to depth 1 when Depth:
infinity returns no members", 2026-12-08). There is no root `LICENSE`
file (GitHub API `license: null`), but the full Apache-2.0 text is
present under the REUSE layout: `LICENSES/Apache-2.0.txt` (blob
`137069b8`, 10,280 bytes; "Apache License / Version 2.0, January
2004"), `.reuse/dep5` (blob `d1133663`, 2,061 bytes) mapping the main
code — README, `app/` code, strings — to `License: Apache-2.0`
(copyright 2017–2020 Steve Soltys / 2020 The Calyx Institute), and
per-file SPDX identifiers (spot-check read live: `App.kt` header,
"SPDX-FileCopyrightText: 2020 The Calyx Institute /
SPDX-License-Identifier: Apache-2.0"). **Check per-file SPDX before
citing any Seedvault file:** the repo is multi-license —
`LICENSES/` also holds AGPL-3.0-or-later, GPL-3.0-only, CC-BY-SA-3.0,
MIT, and MPL-2.0 texts for bundled components (e.g. dav4jvm MPL-2.0,
kotlin-bip39 MIT). Only the Apache-2.0 main code is reusable with
attribution; nothing in this study touches a bundled component.
**Design source read live 9 Dec 2026:**
`storage/doc/design.md` (blob `a7c0cd57`, 22,873 bytes) — the
authors' own design document, quoted and paraphrased below, not any
Seedvault source file. The BIP39-mnemonic encryption UX is reported
in REA pass 3 §7 (Worker D) and was **not** re-read live in this PR;
treat it as pass-3-reported, not verified here.
**Decision:** none settled here — whether chunking is ever adopted is
Glenn's call (see §6). This study recommends against it for now.

## 1. Relevance caveat — read this first

Seedvault is a **system-level AOSP backup app**. It is integrated
into a ROM, it "can not be installed as a regular app", and its app
backup machinery uses internal Android backup APIs (the `BACKUP`
permission and friends) that a regular Play app like MemoirForge
cannot call. None of Seedvault's app-backup machinery transfers to
MemoirForge, and this study does not pretend otherwise.

What transfers — and all this study transfers — is the *file-backup
library design* in `storage/doc/design.md`: how to back up files
from external storage efficiently. That design is separable from the
system-level machinery, and it is the only Seedvault idea evaluated
here. Everything else Seedvault does (app backup, system integration,
its own encrypted storage backend) is out of scope.

## 2. Seedvault's design, as its authors document it

(Paraphrase of `storage/doc/design.md`, read live 9 Dec 2026.
"Heavily inspired by borgbackup, but simplified and adapted to the
Android context.")

- **Snapshot.** A backup snapshot is a collection of files at one
  point in time — technically a file containing metadata about the
  included files. Making a backup creates a snapshot and writes it
  to backup storage (an abstract location: flash drive, cloud).
- **Chunking.** Large files are split into **chunks** (smaller pieces)
  by a chunker. Small files are combined into **zip chunks** for
  transfer efficiency. A chunk is hashed (with a key / MACed), then
  compressed and encrypted (with authentication) and written to
  backup storage — but only if it is not already present.
- **Caches.** File information is cached locally in a **files cache**
  (to speed up operations) and chunk availability in a **chunks
  cache**. A file found in the cache is checked by its
  content-modification indicators (size, lastModified, and
  generation for media files) and by whether all its chunks are
  still present in backup storage. Unchanged files get an entry in
  the new snapshot with only their `lastSeen` timestamp updated —
  their chunks are not re-uploaded.
- **Reference counting.** Only after a backup completes and the
  snapshot is written are the reference counters of the included
  chunks incremented. A backup snapshot can reference a single chunk
  several times. Chunks with reference count `0` after a successful
  run can be deleted from storage and cache without risk. Deleting
  a snapshot decrements the counters of its chunks; chunks at `0`
  are then deleted.
- **Failure / resume.** If a backup fails, a new run is attempted at
  the next opportunity, creating a new snapshot. Chunks uploaded
  during the failed run remain in backup storage and in the cache
  with reference count `0`, "providing a seamless auto-resume" —
  the next run reuses them instead of re-uploading.
- **Restore.** The user selects a snapshot; each file's chunks are
  downloaded, authenticated, decrypted (and decompressed), and
  reassembled. The chunk ID is included so a swapped chunk can be
  detected.
- **Scope note from the same document:** the aim is "to efficiently
  backup media files from Android's `MediaStore` and other files
  from external storage. Apps and their data are explicitly out of
  scope."

The BIP39-mnemonic encryption UX (a word-list recovery phrase as the
backup key, per REA pass 3 §7 — not re-read live here) is a second,
separable idea: the key is something the user can write on paper,
not a file that itself needs backing up. It is noted in §4 as a UX
reference only; MemoirForge's `.sbk` passphrase story is P4's, and
this study does not redesign it.

## 3. MemoirForge's current design (the baseline this study judges against)

Per the specs on main (`docs/specs/backup-p4-sbk.md`, the P1/P3
backup work, `data/BackupManifest.kt`, `data/BackupRestoreManager.kt`):

- **Envelope:** one plaintext ZIP per backup (`.sbk` encryption is
  P4, D6 + KDF-gated, not built) with a manifest listing every file
  with `path/size/sha256`.
- **Integrity:** whole-file SHA-256 per entry, verified at staged
  restore; strict manifest parse, app-ID gate, exact contents-match.
- **Restore:** staged — inspect, extract to staging with hash
  verification, quiesce, swap — with a rollback directory,
  `recoverInterruptedRestore()`, a last-good `.bak`, a staged-DB
  `quick_check`, and a free-space pre-flight (BR-27: 2.2×/1.1×
  multipliers) plus a 100× Zip-Bomb ratio quota.
- **Granularity:** always full, never incremental. Every backup
  re-archives the entire vault: database + persona files + media
  under the D6 scope decision.

That baseline is simple, fully verifiable, and — per REA pass 3
(Worker A) — already strictly stronger than Memex's shipped backup
on the restore-safety axis (rollback, recovery, integrity checks,
free-space pre-flight, all of which Memex lacks).

## 4. When chunking would help MemoirForge

Chunking pays only where the same bytes recur across backups, or
where a single file is large enough that re-writing it whole is
wasteful. Against MemoirForge's actual vault:

- **Large audio files — the one real case.** MemoirForge records
  voice clips (`.m4a`, the M-02 capture path; the current profile
  is one fixed MIC/AAC/32 kbps profile). Audio is the only vault
  content that grows large, and it is append-only: once recorded, a
  clip never changes. Under the current always-full design, every
  backup re-archives every clip, so backup size and time grow
  linearly with total recorded audio. Chunking (or even just
  content-addressed per-file dedup, which is chunking with one
  chunk per file) would make the second and later backups carry
  only new clips. The win scales with the user's total recorded
  hours — small today, unbounded over a lifetime of memoir
  recording.
- **Interrupted / resumed backups.** A chunked uploader resumes
  after a failure by reusing already-uploaded chunks (Seedvault's
  refcount-`0` reuse). MemoirForge's current whole-ZIP write either
  completes or is discarded; on a slow SAF destination or a large
  vault, a failure near the end wastes the whole run. This matters
  more as the vault grows, and it is the same failure mode the
  fingerprint-gated auto-backup spec (P3-18) will meet.
- **What chunking would not help:** the database and persona files
  are small; the manifest already hashes them cheaply. Chunking
  small files buys nothing — Seedvault itself combines small files
  into zip chunks rather than chunking them, which is an admission
  that per-file granularity is the wrong unit below a size
  threshold.

## 5. What it would cost — and why the current ZIP + manifest stands for now

- **A second format and a migration.** Chunked backups are a
  different archive format from the current ZIP + manifest. Adopting
  them means either a format-version break (old backups unreadable
  by the new restore, or a permanent dual-format restore path) or a
  compatibility layer — both permanent complexity, for a vault whose
  total size today is dominated by a database and text, not audio.
- **Index and cache state.** The files cache, the chunks cache, and
  the reference counts are persistent local state that must itself
  be correct, crash-safe, and recoverable. A corrupt chunk index is
  a new failure mode the current design does not have: today there
  is no index at all, only the manifest inside each backup. Every
  cache needs its own integrity story, and a cache that disagrees
  with storage is a silent data-loss risk (a chunk believed present
  that is not).
- **Restore reassembly.** Restore stops being "unzip and verify" —
  a shape any tool can inspect — and becomes "fetch N chunks,
  authenticate each, reassemble in order". Debugging a corrupt
  chunked backup needs MemoirForge-specific tooling; debugging a
  corrupt ZIP needs `unzip -l`. The current format's inspectability
  is a real asset for a journal whose backups must outlive the app
  that wrote them.
- **Reference-counting bugs are data-loss bugs.** An off-by-one in
  refcount decrement deletes a chunk still referenced by a live
  snapshot; the loss is silent until that snapshot is restored.
  Seedvault's design handles this with careful ordering (increment
  only after the snapshot is written), but the ordering is exactly
  the kind of invariant that needs its own test suite and its own
  audit — a substantial new surface for a team of one app.
- **The cheap wins are available without chunking.** Per-file dedup
  (skip re-archiving a clip whose SHA-256 is already in the last
  backup's manifest) captures most of the audio win with no new
  format: the manifest already carries per-file hashes. A
  fingerprint-gated skip (P3-18) captures the "nothing changed,
  take no backup" win. Either can be added inside the current
  format; chunking is the expensive way to get the same savings.

**Verdict:** the current ZIP + per-file SHA-256 manifest and staged
restore stands. Chunking is a real design with a real payoff, but
the payoff is proportional to total recorded audio, and the cost is
a new format, persistent index state, and a new class of silent
data-loss bugs. Revisit when either trigger fires: (a) measured
backup size/time becomes a user-visible problem (e.g. a vault with
hours of audio where a full backup takes minutes on the Moto G), or
(b) auto-backup (P3-18) lands and its failure/resume behavior needs
the chunk-level resume Seedvault documents. Until then, the
proportionate steps are per-file dedup inside the current format
and the fingerprint gate — not chunking.

## 6. Open decisions (Glenn's — not settled here)

- **Whether chunking is ever adopted**, and if so at which trigger
  (§5 (a) or (b)) — Glenn's call, informed by measured backup
  size/time on a real vault, not by this study's reasoning alone.
- **Whether the BIP39-mnemonic UX is ever relevant** to the `.sbk`
  passphrase story (P4) — a UX decision for the `.sbk` build, not
  this study.
- **Per-file dedup inside the current format** (the cheap win in
  §5) — a candidate for a future backup PR, not ordered here.

## 7. Explicitly not this study

- No Seedvault code was copied, ported, or vendored. No chunker,
  cache, snapshot, or refcount implementation is specified here —
  the design is described in prose so a future decision can be
  made with eyes open, not so it can be transcribed.
- No change to the backup envelope, the manifest, the staged
  restore, the `.sbk` spec, or any backup UI.
- No claim about Seedvault's bundled components: only the
  Apache-2.0 main code and the authors' design document were read,
  and per-file SPDX must be checked before any Seedvault file is
  cited for anything beyond this study.
- No system-level backup: Seedvault's app-backup machinery and
  internal Android backup APIs are not evaluated and do not
  transfer to a Play app.
