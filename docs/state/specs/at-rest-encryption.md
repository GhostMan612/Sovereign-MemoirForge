# At-rest encryption for the MemoirForge vault (M-05) — decision spec

- **Status:** SPEC ONLY. No code in this PR implements any of it. The encryption
  shape is Glenn's decision; this document presents the options, a
  recommendation, and the exact build plan so the decision can be executed the
  moment it lands. Pick neither option here.
- **Finding:** M-05 (multimedia audit, 5–6 Dec 2026). `memoir.db` is a plaintext
  SQLite database (WAL) and voice clips are plaintext AAC files. The "private
  vault" rests solely on the OS sandbox today.
- **Threat model (honest calibration):** on a non-rooted device with a locked
  bootloader, private internal storage is not readable by other apps — the
  sandbox is a real control, and there is no live leak today (no export,
  share, backup, or network path exposes the plaintext; `allowBackup="false"`,
  extraction rules exclude every domain). Encryption is defense-in-depth
  against a rooted device, a forensic image, or an unlocked-bootloader dump —
  and it becomes a blocker the day the vault is synced, backed up, or moved
  off-device in any form.

## 1. What is plaintext today (verified against main 13e67e9)

| Asset | Location | Opened by | Contents |
|---|---|---|---|
| `memoir.db` (+ `-wal`, `-shm`) | `getDatabasePath("memoir.db")` | `MemoirApplication.openStudio()` → `BundledSqlConnection` → `MemoirDatabase(connection, schema)`; `PRAGMA journal_mode = WAL` (`MemoirDatabase.kt`) | Verbatim speech, real names, entity tables, absolute audio paths (`schema/memoir_v1.sql`) |
| Voice clips | `filesDir/memoir_vault/audio/session_<id>_<ts>.m4a` | `AudioVaultRecorder` (writes), `AudioVaultPlayer` / `AacPcmDecoder` / `AudioVaultRecovery` (read) | Raw voice, the most biometrically sensitive data in the vault |
| Persona files | `filesDir/persona/` | `PersonaStore` | User-authored text |
| GGUF model | `filesDir/models/` | `ModelStorageManager` | Public model bytes — plaintext by design, out of scope |
| Lexical seed | `lexical_seed.db` (installed copy) | `SeedInstaller` → `LexicalRefDatabase` | Public seed data — **stays plaintext** under every option |

## 2. Options

### Option A — SQLCipher for `memoir.db` (audit-recommended)

- Replace the bundled-SQLite open path with SQLCipher (e.g.
  `net.zetetic:sqlcipher-android` + the matching `androidx.sqlite` driver
  surface, or SQLCipher's own `SQLiteDatabase` open with a passphrase).
  `MemoirApplication.openStudio()` gains a key-resolution step before
  `BundledSqlConnection` is constructed; `MemoirDatabase` takes an encrypted
  connection and otherwise does not change (same schema, same WAL mode —
  SQLCipher supports WAL).
- Covers, in one choke point, every name, every verbatim turn, every entity,
  and every audio path. This is the HuntingDog precedent (Room/SQLCipher
  field vault) and the reason the audit recommends it first.
- Cost: a native `.so` (SQLCipher ships its own SQLite build). The 16 KB
  page-size interplay (§5) must be re-verified before merging.

### Option B — EncryptedFile (Jetpack Security) per audio clip

- Each clip is written through `EncryptedFile` (AES-256-GCM, per-file key
  derived from a Keystore master key) instead of a raw `FileOutputStream`;
  `AudioVaultPlayer` / `AacPcmDecoder` / `AudioVaultRecovery` decrypt on read.
  The DB stays plaintext.
- Covers the raw voice but leaves verbatim text, real names, and audio paths
  in the clear — the DB is the larger identity surface, so on its own this
  option protects the biometric half and not the identity half.
- Cost: three readers must learn the decrypt path (player, decoder,
  recovery); the `.m4a` container is no longer directly playable by
  `MediaPlayer` / `MediaExtractor` without a decrypt-then-feed step.

### Option C — Both (A + B)

- SQLCipher for the DB, EncryptedFile for the clips. Full at-rest coverage.
- Cost is the sum of A and B; sequencing still matters (§3).

## 3. Sequencing: DB-first vs audio-first

- **DB-first (recommended):** the DB is the single choke point — one open
  path, all identity data, and the audio paths themselves live there. Land A,
  verify the migration (§4) and the CI gates (§5), then do B as a follow-up.
- **Audio-first:** protects the biometric half first, but leaves names and
  verbatim text in the clear in the meantime, and the three-reader decrypt
  change is the larger code surface. Only prefer this if Glenn's priority is
  voice specifically rather than the vault as a whole.

## 4. Key management (non-negotiable under every option)

- The encryption key is **Android Keystore-backed** (e.g. an AES key in the
  Keystore, or a Keystore-wrapped data key). It is **never** stored in
  `SharedPreferences`, never stored in the DB, and never written to a file
  in the vault.
- Key loss = vault loss: if the Keystore entry is gone (or the device is
  wiped), the vault cannot be opened. The refusal path must say so plainly
  ("The vault key is unavailable — the vault cannot be opened on this
  device") rather than surfacing a raw SQLCipher error. This is a product
  decision to confirm alongside the shape: there is no password fallback
  unless Glenn asks for one (a user passphrase adds a whole recovery story;
  do not build it unasked).

## 5. In-place migration (the repo already has this shape)

The migration reuses the stage-verify-install pattern the repo already uses
three times over (`ModelStorageManager.import`: `.import` staging + `fd.sync()`
+ SHA-256 + `ATOMIC_MOVE`; `PersonaStore` sidecar: `.tmp` + sync + atomic
move; `SeedInstaller` DB copy):

1. **Stage:** copy the live plaintext `memoir.db` (after a WAL checkpoint,
   so `-wal` is empty) to `memoir.db.migrate-tmp`; encrypt the copy
   (SQLCipher: `sqlcipher_export`, or attach-and-export; EncryptedFile: stream
   each clip to a `.enc-tmp` sibling).
2. **Verify:** open the ciphertext with the real key and run
   `PRAGMA quick_check` (DB) / decrypt-and-verify the header (clips);
   row-count the ciphertext against the plaintext.
3. **Install:** atomic rename over the live file; delete the plaintext
   original **only after** the verify step passes. A failed migration leaves
   the plaintext vault untouched and the app opens it as before, with a
   surfaced error — never a half-migrated vault.
4. **Backup interplay:** `BackupRestoreManager`'s last-good copy
   (`restoreLastGoodIfCorrupt`, refreshed on clean close) must be taken
   *after* migration, from ciphertext — a plaintext last-good copy would
   silently reintroduce plaintext at rest on the next corrupt-DB recovery,
   and a ciphertext last-good copy is only restorable with the same key.
   The BR-01 binary backup export then exports ciphertext; document that the
   backup is only restorable on a device holding the key.

## 6. `MemoirApplication` open-path changes (Option A)

- `openStudio()` resolves the Keystore key *before* constructing the
  `BundledSqlConnection` (or its SQLCipher replacement), and passes the
  keyed connection into `MemoirDatabase`. The `restoreLastGoodIfCorrupt()`
  call that runs first must operate on ciphertext (see §5.4) and must fail
  closed — a corrupt ciphertext is refused, never opened as plaintext.
- `LexicalRefDatabase` (public seed data) stays plaintext: its open path does
  not change.
- `MemoirDatabase` itself does not change shape — same schema file, same
  `PRAGMA journal_mode = WAL`, same `@Synchronized` deletes. Only the
  connection it is handed is encrypted.

## 7. Tests (required before any encryption PR merges)

- Migration test: a plaintext fixture DB (seeded sessions/utterances/entities,
  WAL checkpointed) migrates to ciphertext; all rows present;
  `quick_check` ok on the ciphertext; the old plaintext bytes are gone from
  disk (no `memoir.db` plaintext copy remains, including `-wal`/`-shm`).
- Wrong-key open fails: opening the ciphertext with a different Keystore key
  (or a wrong passphrase) throws before any vault read, and the error is the
  plain-language refusal from §4, not a raw SQLCipher error.
- Tampered ciphertext is rejected before any vault read: flip bytes in the
  ciphertext file; startup refuses to open the vault.
- Audio (Option B/C): a clip encrypted then decrypted round-trips byte-identical;
  a tampered `.enc` clip is rejected by the player/decoder before playback;
  the vault-confinement check (`AudioVaultPlayer` canonical-parent + `.m4a`
  rule) still holds on the encrypted paths.
- Regression: the full existing JVM suite stays green; the export path is
  unaffected (text-only Markdown, pseudonym substitution unchanged).

## 8. 16 KB page-size interplay (must be verified, not assumed)

- The repo pins NDK r27 with `-Wl,-z,max-page-size=16384` in
  `android/app/src/main/cpp/CMakeLists.txt`, and CI enforces it (ELF
  `LOAD` alignments `>= 0x4000` + `zipalign -P 16` on the debug APK).
- SQLCipher ships its own native `.so`; that library's `LOAD` alignments
  must pass the same CI gate. Before merging an encryption PR: build the
  debug APK, run the CI ELF step, and confirm every packaged arm64 `.so`
  (including SQLCipher's) is 16 KB-aligned. If SQLCipher's prebuilt `.so`
  is 4 KB-aligned, the options are rebuilding it with the flag or pinning a
  version that ships 16 KB alignment — do not weaken the CI gate to fit
  the library.
- `androidx.sqlite:sqlite-bundled:2.5.0` stays for the plaintext lexical DB;
  the encrypted DB uses SQLCipher's SQLite build. Two SQLite builds in one
  APK is the expected shape here — keep them from sharing a connection
  (the DB files are distinct; the code paths already are).

## 9. Recommendation (not a decision)

**Option A first (SQLCipher for `memoir.db`), then Option B for the clips.**
One choke point, the largest identity surface, the HuntingDog precedent, the
smallest reader-surface change. Audio second, once the DB migration is proven
on-device. The sequencing, the key-loss story (§4), and the no-password-fallback
default are Glenn's calls — this spec picks neither option and decides none
of them.
