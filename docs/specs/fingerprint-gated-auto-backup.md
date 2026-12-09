# Fingerprint-gated auto-backup — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source idea:** Memex MX-7 (memex-lab/memex, **GPL-3.0 — ideas-only**).
No Memex code was copied or ported here; only the behavior described in
REA pass 3 §2 (Worker A) is specified, in MemoirForge's own terms.
**Upstream, re-verified live 9 Dec 2026:** `memex-lab/memex`, main
`3804d60c1c5c28764f7b1dd47d20cb33f6b9e9fc` (commit "fix: preserve photo
proportions with display-sized previews (#503)", 2026-11-30). GitHub API
`license: GPL-3.0`. Upstream file: `lib/data/services/backup_service.dart`
(`maybeCreateAutoBackup`, `pruneAutoBackups`; fingerprint
`_calculateSourceFingerprint`). Because the upstream is GPL-3.0 and
MemoirForge is MIT, this spec is **ideas-only by rule**: behavior in
prose, never code.
**Decision:** none settled here — auto-backup itself, its default, and
its gating are Glenn's calls (see §5).

## 1. What it is

An automatic backup that runs at most once every 24 hours, and only
when the vault has actually changed since the last auto-backup. The
change test is a cheap *fingerprint* of the backup source: Memex's
fingerprint is the string `fileCount:totalSize:latestModifiedMs` — the
number of files, their total size, and the latest modification time.
If the fingerprint is identical to the one recorded at the last
auto-backup, the run is skipped; if it differs, a full backup is taken
and the new fingerprint recorded.

This is a scheduling shape, not a backup format: the backup it takes
is the ordinary full backup (same envelope, same manifest, same staged
restore), and the fingerprint only decides *whether* to take it.

## 2. The coarseness caveat — read this first

**The fingerprint is coarse, and a coarse fingerprint can lie.**
`fileCount:totalSize:latestModifiedMs` says "unchanged" whenever the
count, the total size, and the latest mtime all match — and all three
can match while the content has changed:

- An edit that replaces one word with another word of the same length
  changes nothing in the count, nothing in the total size, and — if
  the file was already the newest — nothing in the latest mtime that
  a second-resolution clock can see. The fingerprint calls it
  unchanged. It is not.
- A delete of one file plus an add of another file of the same size
  leaves count and size identical.
- A filesystem that reports mtime at coarse granularity, or a restore
  that preserves mtimes, can replay an old `latestModifiedMs` over
  new content.

So the fingerprint is a *cheap skip heuristic*, not a proof of
unchangedness. Any implementation of this spec must do one of the
following, explicitly — silence on this point is a defect in the
implementing PR:

- **(a) Pair it with a content hash.** Keep a cheap content digest
  alongside the fingerprint (for example, the manifest's per-file
  SHA-256 list from the last backup, compared against a fresh scan
  of the live files — or a single rolling hash over file
  path + size + SHA-256). The fingerprint gates the expensive scan;
  the hash decides. Cost: one read of every file on each candidate
  run, which is exactly the cost the fingerprint was trying to
  avoid — so record the trade-off honestly and measure it on the
  Moto G before choosing.
- **(b) Accept the staleness risk explicitly.** Ship the coarse
  fingerprint as-is, and say so in the UI and in this spec's
  implementing PR: "auto-backup may skip a run after an edit that
  did not change the file count, total size, or latest modification
  time." The user must be able to see that sentence, and Glenn must
  have accepted it as a documented limitation — it cannot be a
  silent default.

Memex ships the coarse form (option (b), without a prominent warning
that pass 3 found). MemoirForge must not repeat that silence. The
implementing PR records which option it took and why; the default
recommendation of this spec is (a) if the scan cost measures
acceptable, otherwise (b) with the warning visible.

## 3. Behavior contract

1. **Interval.** At most one auto-backup per 24 hours (Memex:
   `_autoBackupInterval = 24h`). The interval is measured from the
   last *successful* auto-backup, not from the last attempt — a failed
   run does not reset the clock, and a skipped run does not either.
   The interval itself is a constant the implementing PR may expose
   as a setting later; this spec does not add a setting.
2. **Fingerprint.** The source fingerprint is computed over exactly
   the set of files the backup would contain (database + persona
   files + media under the D6 backup-scope decision — the same set,
   or the fingerprint and the backup disagree about what "changed"
   means). Memex's three fields are the starting shape:
   `fileCount:totalSize:latestModifiedMs`. If option (a) from §2 is
   chosen, the content digest is a fourth element of the decision,
   recorded alongside the fingerprint.
3. **Skip.** If the fingerprint matches the stored one from the last
   auto-backup, no backup is taken, nothing is written, and the skip
   is recorded (a log line / a "last checked" timestamp the UI can
   show). A skip is not an error and not a failure.
4. **Single-flight.** Only one auto-backup runs at a time (Memex: a
   static lock). A second trigger while one is running is dropped,
   not queued.
5. **Opt-in, default off.** Auto-backup is opt-in and default OFF
   (Memex: `user_storage.dart:1219–1221`). Nothing in this spec turns
   it on. The user enables it explicitly in Settings; the enabling
   screen states the interval, the fingerprint basis, and — under
   option (b) — the staleness caveat from §2.
6. **Retention.** Auto-backups are pruned by the retention rule
   (Memex: default 30 days, options 7/14/30/90, `-1` = forever;
   default total cap 2 GiB; prune keeps the newest auto snapshot
   unconditionally, then applies the age cap, then the size cap).
   Retention values are Glenn's call (see §5); this spec records
   Memex's as the reference shape, not as MemoirForge's decision.
   Prune runs on skip as well as on create, so a skipped run still
   tidies old auto-backups. Safety snapshots (P3-17) and manual
   exports are never pruned.
7. **Trigger timing is not specified here.** Memex's callers are
   navigation/settings-driven and the exact trigger timing was
   untested in pass 3. The implementing PR chooses the trigger
   (app start, settings visit, idle) and documents it; the trigger
   must not run a backup while the user is mid-interview or
   mid-recording.
8. **Failure handling.** A failed auto-backup (no space, SAF
   destination unreachable, write error) is logged and surfaced in
   the backup UI as a failed run — it is not retried in a tight loop,
   and it never blocks the app. The next trigger re-evaluates from
   the stored fingerprint as usual.

## 4. MemoirForge mapping (no code changed by this spec)

- `data/BackupRestoreManager.kt` — the existing manual backup path;
  the auto-backup reuses its export (same envelope, same manifest,
  same guards). No second backup implementation.
- `data/BackupManifest.kt` — per-file SHA-256 manifest; the raw
  material for option (a)'s content-hash pairing in §2.
- `docs/specs/backup-p4-sbk.md` — the P4 `.sbk` spec (D6 + KDF-gated);
  a future auto-`.sbk` is the encrypted form of this spec's backup,
  and its passphrase story is P4's. Until `.sbk` lands, auto-backups
  are plaintext ZIPs like manual backups — the enabling screen must
  say so.
- Backup UI wired into Settings (PR #55, merged 2026-12-08) — the
  candidate home for the auto-backup toggle, the last-run / last-
  skipped timestamps, and the failed-run notice.
- P3-17 (safety snapshot before destructive ops) — the companion
  spec. The two are independent: safety snapshots protect single
  destructive operations; this spec protects against the slow loss
  of never backing up at all.

## 5. Acceptance criteria

- [ ] With auto-backup enabled and the vault unchanged, a trigger
      takes no backup and records a skip with a visible "last
      checked" time.
- [ ] With the vault changed (added entry), the next trigger after
      the 24 h interval takes a full backup and updates the stored
      fingerprint.
- [ ] A second trigger inside the 24 h window takes no backup even
      after a change (interval honored).
- [ ] **Coarseness test (the §2 test):** an edit that preserves file
      count, total size, and latest mtime is either detected (option
      (a) — content hash catches it) or the implementing PR documents
      option (b) with the user-visible warning. A PR that ships the
      coarse fingerprint with neither the hash nor the warning fails
      this spec.
- [ ] Two overlapping triggers produce one backup, not two.
- [ ] A failed auto-backup is shown as failed in the backup UI and
      does not retry in a loop.
- [ ] With auto-backup off (the default), no trigger takes a backup.

## 6. Open decisions (Glenn's — not settled here)

- **Whether auto-backup lands at all, its default (off is the spec's
  position; on would need an explicit decision), the interval, and
  the retention values (age options, size cap).**
- **D6 + KDF:** whether auto-backups are plaintext ZIPs or future
  auto-`.sbk`; the passphrase story for an unattended encrypted
  backup is an open decision, not settled here.
- **§2 option (a) vs (b):** content-hash pairing vs explicit
  acceptance of the staleness risk — Glenn's call, informed by a
  Moto G scan-cost measurement the implementing PR supplies.
- **Trigger timing:** when the check runs (app start, settings
  visit, idle) — the implementing PR's choice, documented.

## 7. Explicitly not this spec

- No safety snapshot (that is P3-17, a separate spec).
- No merge/keep-newer restore mode (P3-29, Glenn's call).
- No change to the backup envelope, the manifest, the staged
  restore, or the manual backup/restore UI beyond the auto-backup
  toggle and status.
- No Memex code. The behavior is re-specified here in MemoirForge's
  own words; only the scheduling idea (24 h + fingerprint skip) is
  taken — and this spec is stricter than Memex on the coarseness
  caveat, which Memex does not warn about.
