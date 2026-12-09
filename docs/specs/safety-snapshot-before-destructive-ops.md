# Safety snapshot before destructive operations — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source idea:** Memex MX-6 (memex-lab/memex, **GPL-3.0 — ideas-only**).
No Memex code was copied or ported here; only the behavior described in
REA pass 3 §2 (Worker A) is specified, in MemoirForge's own terms.
**Upstream, re-verified live 9 Dec 2026:** `memex-lab/memex`, main
`3804d60c1c5c28764f7b1dd47d20cb33f6b9e9fc` (commit "fix: preserve photo
proportions with display-sized previews (#503)", 2026-11-30). GitHub API
`license: GPL-3.0`. Upstream file: `lib/data/services/backup_service.dart`
(`createSafetySnapshot(reason)`; backup file `d287f751…`, 60,063 bytes —
byte-identical to the copy read in pass 3). Because the upstream is
GPL-3.0 and MemoirForge is MIT, this spec is **ideas-only by rule**:
behavior in prose, never code.
**Decision:** none settled here — whether this lands, and where its
trigger lives, is Glenn's call (see §5).

## 1. What it is

A full backup taken automatically, immediately before a destructive
operation, so the user can undo the operation even if it goes wrong.
Memex calls this a *safety snapshot*: a complete backup whose filename
carries the reason it was taken (`memex_safety_<sanitized-reason>_…`),
made before the destructive step runs, never pruned by the automatic
retention rules that prune ordinary auto-backups.

MemoirForge has no equivalent today — stated plainly. There is no
pre-operation backup anywhere in the app: no snapshot before restore,
no snapshot before a destructive settings reset, no snapshot before a
bulk delete. The staged restore in `docs/specs/backup-p4-sbk.md` (P3)
protects the *restore* operation itself (rollback dir, interrupted-
restore recovery, last-good `.bak`), but it does not protect the user
from the decision to restore in the first place: once a restore applies,
everything created since the backup is gone, and there is no copy of
the pre-restore state to go back to. This spec is the candidate that
closes that gap.

## 2. Behavior contract

1. **Trigger.** Before any destructive operation begins, the app takes
   a safety snapshot. Destructive operations in MemoirForge's sense:
   restore from backup (the big one — a restore is a full replace, and
   anything created since the backup is silently lost), a destructive
   settings/data reset if one is ever added, and bulk delete if one is
   ever added. The snapshot is taken *before* the first mutation, not
   after, and not in parallel with it.
2. **Content.** The snapshot is a full backup, not a delta: the same
   envelope as a manual backup (database + persona files + media under
   the backup-scope decision D6 — see §5). A partial snapshot that
   omits the database or the media is not a safety snapshot; it is a
   false promise.
3. **Naming.** The filename carries the reason, sanitized to a safe
   filename, e.g. `memoirforge_safety_before-restore_<timestamp>.zip`
   (Memex's shape is `memex_safety_<reason>_…`; the MemoirForge prefix
   follows the existing `memoirforge-backup.zip` naming). The reason
   must be human-readable in the backup list — the user must be able
   to tell, weeks later, why that file exists.
4. **Never auto-pruned.** Safety snapshots are exempt from automatic
   retention pruning (Memex: prune keeps the newest auto snapshot
   unconditionally, then applies age/size caps, but safety snapshots
   and manual exports are never pruned). A safety snapshot is deleted
   only by an explicit user action in the backup UI. An auto-prune
   that silently deletes the one copy that could undo a restore is
   worse than no auto-prune at all.
5. **Failure to snapshot blocks the operation.** If the snapshot
   cannot be taken (no free space, SAF destination unreachable,
   database locked), the destructive operation does not start, and
   the user is told why in plain language. The one exception the
   implementing PR must decide explicitly: whether the user may
   override and proceed without a snapshot, with a confirmation that
   names the risk. The default is no override; an override, if Glenn
   wants one, must be a deliberate second confirmation, never a
   dismissible toast.
6. **Snapshot failure is not silent.** A snapshot that fails partway
   (write error mid-archive, hash mismatch on verify) is deleted, the
   operation is blocked as in (5), and the failure is reported — never
   a half-written file left in the backup list pretending to be a
   safety net.
7. **Restore from a safety snapshot is an ordinary restore.** No
   special path: a safety snapshot restores through the same staged
   restore (P3) as any backup, including its rollback and
   interrupted-restore recovery. Restoring a safety snapshot should
   itself take a safety snapshot first (a restore of a restore is
   still a destructive operation) — unless the implementing PR can
   show that would loop; if it loops, say so in the spec update
   rather than silently skipping it.

## 3. MemoirForge mapping (no code changed by this spec)

- `data/BackupRestoreManager.kt` — the existing manual backup/restore
  path; the safety snapshot reuses its export (same envelope, same
  manifest, same Zip-Slip/Zip-Bomb guards) and its staged restore.
  No second backup implementation.
- `docs/specs/backup-p4-sbk.md` — the P4 `.sbk` spec (D6 + KDF-gated);
  a safety snapshot of an encrypted backup is an encrypted snapshot,
  and the passphrase story for it is P4's, not this spec's. Until
  `.sbk` lands, safety snapshots are plaintext ZIPs like manual
  backups — say so in the UI, as the manual backup already must.
- Backup UI wired into Settings (PR #55, merged 2026-12-08,
  "NEW-01: wire binary backup/restore into Settings") — the candidate
  home for safety snapshots: listed alongside manual backups, marked
  with their reason, deletable by the user, never auto-pruned. This
  spec is a candidate for that UI **when auto-backup lands**; it does
  not add auto-backup itself, and it does not change the manual
  backup/restore UI.
- `data/BackupManifest.kt` — per-file SHA-256 manifest; the snapshot
  is hash-verified at creation (same as a manual backup) so a corrupt
  safety net is caught at creation time, not at restore time.

## 4. Acceptance criteria

- [ ] Restoring a backup first creates a safety snapshot whose
      filename names the reason (`before-restore`) and whose contents
      verify against the manifest.
- [ ] The safety snapshot appears in the backup list with its reason
      visible, and is not deleted by an auto-prune run (test: create
      one, run prune with an age/size cap that would delete an ordinary
      auto-backup, confirm the safety snapshot survives).
- [ ] If snapshot creation fails (simulated: destination unwritable),
      the restore does not start and the user sees a message naming
      the failure.
- [ ] A half-written snapshot (simulated write failure) leaves no
      file in the backup list.
- [ ] Restoring from a safety snapshot goes through the ordinary
      staged restore path (rollback + interrupted-restore recovery
      apply), and itself takes a safety snapshot first unless the
      implementing PR documents why not.
- [ ] No snapshot is taken for a non-destructive operation (e.g. a
      plain export) — the trigger list in §2.1 is exact, not "before
      anything important".

## 5. Open decisions (Glenn's — not settled here)

- **Whether this lands at all, and when.** It is a candidate for the
  backup UI when auto-backup lands. Auto-backup itself is not decided
  or built; this spec does not decide it.
- **Snapshot scope (D6):** whether a safety snapshot includes media
  (Full + Media) or database only. Follows the D6 backup-scope
  decision, not a new default invented here.
- **Override on snapshot failure:** whether the user may proceed with
  a destructive operation after a failed snapshot, and what the
  confirmation says. Default: no override.
- **Retention UI:** how safety snapshots are presented for manual
  deletion (list, age, size) — a UI decision for the implementing PR,
  not this spec.

## 6. Explicitly not this spec

- No auto-backup scheduling (that is P3-18, fingerprint-gated
  auto-backup — a separate spec).
- No merge/keep-newer restore mode (Memex's restore is destructive
  full-replace, and MemoirForge's P3 has the same replace semantics
  today; a merge mode is a Glenn-level decision, P3-29, not a clause
  here). A safety snapshot makes a destructive restore *recoverable*;
  it does not make it non-destructive.
- No change to the staged restore, the manifest, or the manual
  backup/restore UI beyond listing safety snapshots.
- No Memex code, no Memex filenames, no Memex strings. The behavior
  is re-specified here in MemoirForge's own words; only the idea
  (full backup before destructive ops, reason in the name, never
  auto-pruned) is taken.
