# Portable encryption (`.sbk`) — Plan P4 spec (BR-14)

**Status:** SPEC ONLY — no code. Written 6 Dec 2026 from the 5 Dec 2026
backup/restore audit (NOT RECONCILED, BR-14). Builds on P1 (binary backup
export + archive format) and P3 (staged restore). Do not implement until
Glenn decides D6 and the KDF choice below.

## Why

A plaintext `.zip` backup of a private journal is a privacy failure on any
shared medium. The database itself is plaintext (no SQLCipher), persona
files and audio are plaintext, and the app has zero crypto of any kind today
— no `Argon2`, `BouncyCastle`, `libsodium`, `Tink`, `javax.crypto`,
`Cipher`, `KeyStore`, or `SecretKey` anywhere in main code or
`build.gradle.kts`. Passphrase-encrypted `.sbk` is therefore the *only*
encryption story a backup has. Keystore/`EncryptedSharedPreferences` must
never wrap the passphrase: Keystore keys cannot encrypt portable backups
(they do not leave the device), and a same-device-only backup mislabelled
"portable" is worse than no encryption at all.

## Decision for Glenn — D6 + KDF (not made here)

**D6 (book's):** binary backup alongside Markdown, or Markdown-only by
deliberate choice? If binary: plaintext archive vs passphrase-encrypted
`.sbk`? And whether audio is in the archive by default (P5's toggle).

**KDF choice — two options, both specified:**

| | (a) Bouncy Castle Argon2id | (b) Zero-dep PBKDF2-HMAC-SHA256 |
|---|---|---|
| Dependency | New: Bouncy Castle (`org.bouncycastle:bcprov-jdk18on`), MIT | None — `javax.crypto.SecretKeyFactory`, in the Android SDK since API 26 |
| Parameters | 64 MiB memory, t=3, p=1 (book params) | 600,000 iterations, 32-byte output |
| Risk | 64 MiB transient on the 4 GB Moto G must be measured before adopting | Weaker memory-hardness; still the honest zero-dep choice |
| Downgrade rule | Both: a header claiming weaker parameters than the build's floor is refused (see below) | |

Recommendation to Glenn: (b) first — zero new dependencies, no 64 MiB
transient to measure, and the `.sbk` format records the KDF so a later
move to Argon2id is a format-version bump, not a rewrite. Argon2id is the
stronger KDF and remains the preferred upgrade once the Moto G transient
is measured.

## Format — `SBK1`

```
header:  "SBK1" (4 bytes, magic) | ver (1 byte, = 1) | kdf_id (1 byte)
         | kdf_params (variable, see below) | salt (16 bytes)
         | nonce (12 bytes, base nonce for frame 0)
frames:  64 KB AES-256-GCM frames, each with its own 12-byte nonce
         (base nonce with the frame counter in the last 4 bytes),
         ciphertext + 16-byte GCM tag per frame
AAD:     the whole header, bound as AEAD additional authenticated data —
         a header claiming weaker KDF parameters fails authentication
```

- `kdf_id`: `0x01` = PBKDF2-HMAC-SHA256, `0x02` = Argon2id.
- `kdf_params` for PBKDF2: iterations as a 4-byte big-endian uint
  (600,000); for Argon2id: memory KiB (4 bytes) | iterations (1 byte) |
  parallelism (1 byte).
- The KDF output is 32 bytes (AES-256). The passphrase is zeroized
  (`CharArray.fill(0)`) and the derived key is zeroized (`key.fill(0)`)
  in a `finally` after every use; the key never leaves the
  encrypt/decrypt call.
- The plaintext being encrypted is exactly P1's `.zip` archive bytes
  (manifest + `memoir.db`, plus `media/*` under P5), streamed frame by
  frame — never held whole in memory.
- Decrypt-then-restore: the `.sbk` is decrypted to `cacheDir/restore-staging/`
  (streamed, frame by frame, AEAD-verified per frame) and the result is
  handed to P3's `restore()` unchanged. A wrong passphrase fails at the
  first frame's GCM tag check — no plaintext is ever produced.
- A KDF-parameter downgrade (header iterations below the build's floor,
  or an unknown `kdf_id`, or an unknown `ver`) is refused before any
  decryption, with a distinct error.

## Target files

| File | Change |
|---|---|
| `android/app/src/main/kotlin/com/sovereign/memoirforge/data/SbkArchive.kt` (new) | `SBK1` header encode/decode, KDF (both options behind the chosen one), 64 KB AES-256-GCM frame encrypt/decrypt streams, zeroize-in-`finally` |
| `android/app/src/main/kotlin/com/sovereign/memoirforge/data/BackupRestoreManager.kt` | `exportEncrypted(output, passphrase)` / `restoreEncrypted(input, passphrase, hooks)` wrapping the P1/P3 paths; `.sbk` magic validation before P3's ZIP magic |
| `android/app/build.gradle.kts` | Bouncy Castle dependency **only if** option (a) is chosen |
| `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/MemoirViewModel.kt` | `exportBackupEncrypted(uri, passphrase)` / `restoreBackupEncrypted(uri, passphrase)` mirroring the plaintext pair |
| `android/app/src/test/kotlin/com/sovereign/memoirforge/data/SbkArchiveTest.kt` (new) | Pack 9 gate 6 + KDF-downgrade refusal + zeroize assertion where feasible (see below) |
| UI (follow-up, not this spec) | Passphrase entry screen labelled "portable — the passphrase, not this device, unlocks the backup" |

## Acceptance criteria

1. Round-trip: export → encrypt → decrypt → restore reproduces the vault
   row-for-row (Pack 9 gate 1 payload, encrypted).
2. Pack 9 gate 6: a wrong passphrase fails at the first frame's AEAD check
   and produces no plaintext, no partial file, and no studio state change.
3. KDF-downgrade test: a header claiming weaker parameters than the floor
   (e.g. PBKDF2 iterations below 600,000) is refused before decryption.
4. Tamper test: flipping one byte in any frame's ciphertext fails that
   frame's GCM tag and aborts the restore with the live DB untouched.
5. Zeroize: after encrypt/decrypt, the passphrase `CharArray` and derived
   key bytes are all zeros (asserted in the test where the API exposes
   them; where the platform copies the key internally, the assertion covers
   the buffers this code owns).
6. Streaming: a 100 MB archive encrypts/decrypts without holding the whole
   archive in memory (frame-at-a-time; assert peak heap stays bounded in
   the JVM test with a large fixture, or document the measured peak).
7. No Keystore, no `EncryptedSharedPreferences`, no device-bound key
   anywhere in the `.sbk` path (grep-gated in the test).
8. If Argon2id is chosen: the 64 MiB transient is measured on the Moto G
   (4 GB) and recorded here before merge; if it OOMs or stalls the orb,
   fall back to PBKDF2.

## Spec-only stubs — P6, P8, P9, P11

These are recorded here so a future implementer does not build restore on
top of them by accident. None is decided; none is built in this PR.

### P6 — Migration chain + golden fixture (BR-11, BR-25)

- **Needs Glenn's decision:** hand-rolled versioned schema steps vs moving
  to Room migrations when v2 lands.
- Shape (audit plan): new `data/Migrations.kt` — `CURRENT_DB_VERSION = 1`
  constant (already exists as `MemoirDatabase.CURRENT_DB_VERSION` since
  P1); `MemoirDatabase` takes `migrations: List<MigrationStep>` where each
  step is `(from, to, List<String>)` of `ALTER`/data-migration SQL run
  inside one `BEGIN IMMEDIATE` transaction with `user_version` bumped only
  on commit; gate becomes `require(version in 0..CURRENT_DB_VERSION)`
  (already true since P1) with unknown-future still refusing.
- Golden v1 fixture: commit a generated v1 `.db` (from
  `schema/memoir_v1.sql` + fixed seed rows, built with the pinned test
  clock). Fixture-size decision for Glenn: ~100 KB budget (an empty v1 DB
  measures 98,304 bytes) vs `page_size=1024` vs schema-subset fixture.
- Add `schema/memoir_v2.sql` only when a real v2 change lands, plus a
  `v1→v2` upgrade test. P3's restore already refuses older schemas with
  "no migration chain exists yet" until this lands.

### P8 — Export-loss honesty batch (BR-04 footer half, BR-06, BR-17, BR-18, BR-19)

- **Needs Glenn's decisions:** appendix default (keep `includeAppendix`
  off, or default on — privacy trade-off: verbatim text is the most
  sensitive content) and Markdown footer hash now vs waiting for the
  binary-backup manifest (P1's manifest now exists, so the footer hash is
  arguably redundant — Glenn's call).
- Machine-readable Markdown footer block (`format=md-v1,
  db_schema_version=1, exported_at, sha256` of body bytes) in
  `MemoirExporter`; appendix-consequence label on the toggle in
  `ManuscriptScreen.kt`; scope line on partial exports (`Scope: chapter
  "<title>" only (1 of N chapters)`); uninstall warning in Settings + the
  export card ("Uninstalling MemoirForge permanently deletes your private
  vault — export Markdown regularly; there is no cloud backup."); exempt
  `writeExport` from the orb gate (or queue until IDLE) — P1 already
  exempts `exportBackup`; the Markdown path is still dropped when busy.
- Tests: footer parse + tamper failure; scope-line tests;
  export-while-SPEAKING test.

### P9 — Pending-clip recovery + lifecycle losses (BR-10, BR-20, BR-21)

- **Needs Glenn's intent check (BR-20):** is abort-on-background-stop
  deliberate? If yes, only the "Partial recording discarded" notice is
  needed; if no, keep the partial file and let `findPending` offer it.
- Recover *all* pending clips into a Vault UI queue (Retry/Discard), not
  just the first; startup orphan sweep listing unlinked `.m4a` files with
  re-link-or-delete; duration-0 clips surfaced as "damaged clip — keep or
  delete?" instead of silently skipped; gate `endSession()` on
  `pendingClip == null` (or carry the clip across the session end);
  persona drafts persisted on edit (draft sidecar) or the loss documented.
- Tests: two orphan clips → both offered; duration-0 clip → surfaced, not
  swallowed; end-session-with-pending → blocked or carried.

### P11 — Pack 9 CI suite (BR-16)

- **Needs Glenn's decision:** golden-fixture size (same decision as P6).
- New `data/BackupRestoreTest.kt` (+ `data/RestoreGoldenTest.kt`):
  the six gates, all on the existing JVM harness (`TestVault` /
  `JdbcSqlConnection`, sqlite-jdbc 3.46.1.3 — no device leg, no new CI
  job; `testDebugUnitTest` already runs them). Gates land incrementally
  with the PR that builds them — status after this program:
  - Gate 1 (round-trip uncheckpointed-WAL export → wipe → lossless
    restore, row-for-row + FTS): **landed with P1** (`BackupRestoreTest`).
  - Gate 2 (golden v1→current upgrade): **blocked on P6** (needs the
    fixture + the migration chain).
  - Gate 3 (future v999 refusal through the *restore* path, live DB
    byte-identical): **landed with P3** (`RestoreTest`).
  - Gate 4 (1-byte bit-flip rollback preserving the live DB): **landed
    with P3** (`RestoreTest`).
  - Gate 5 (Zip-Slip rejection): **landed with P3** (`RestoreTest`).
  - Gate 6 (wrong-passphrase AEAD failure): **blocked on P4** (this spec).
- The future-version test's no-write guarantee for WAL DBs (BR-16/F8) is
  now proven for the restore path (gate 3 asserts byte-identical live
  bytes); the `MemoirDatabase` open path proves it for `user_version`
  only — the golden fixture test in P6 should also pin `-wal`/`-shm`
  bytes around a refusal.
