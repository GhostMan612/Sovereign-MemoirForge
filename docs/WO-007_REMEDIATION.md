# WO-007 — Data Integrity, Privacy & Seed Pipeline Hardening

Closes the WO-007 slice of `docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md` on branch
`feat/wo-007-integrity-privacy-and-seed`, based on `main` `7ae6bc9`.

Out of scope by work-order split (WO-008): barge-in grace TTS self-recording,
tab-switch partial-clip preservation, and the no-`INTERNET` download UI. Out of
scope by decision: the decision-gated specs (fan-out, EX-02, M-02, M-05,
BR-07/11/14/16, m-07/m-10/m-12).

## Changes

### 1. Seed pipeline: logical-dump identity, non-mutating CI check

- `etl/lexical_seed.sha256` now carries **`dump_sha256`** (SHA-256 of SQLite's
  canonical logical SQL dump) as the enforced contract. `sha256` and
  `sqlite_version` remain as informational provenance only: the same content
  legitimately produces different bytes and a different DB header under
  different SQLite builds (R-25).
- `etl/build_seed_db.py`:
  - `logical_dump()` / `logical_sha256()` added.
  - `verify_manifest()` enforces the logical hash on every toolchain and only
    prints a note for a binary difference. The old version-conditional skip
    (and its false red on a matching SQLite version) is gone.
  - New `--check` mode builds into a temporary directory, verifies the
    manifest, compares the logical dump against the tracked
    `android/app/src/main/assets/lexical_seed.db`, and **writes nothing**.
  - The default build now leaves the bundled asset untouched when its logical
    content already matches, instead of rewriting it on every run.
- `.github/workflows/ci.yml`: the two seed steps are replaced by
  `python3 etl/build_seed_db.py --check` and
  `python3 -m unittest discover -s etl -p "test_*.py" -v`. The old
  `cmp etl/out/... assets/...` step was tautological because the generator had
  already copied over the asset it was compared against.
- The tracked seed asset was intentionally NOT rewritten (its logical content
  is already canonical); only the manifest was regenerated.

### 2. Partial-turn atomicity and protected discard

- `MemoirStudio.submit`: if engine evaluation fails after the user utterance
  row is written, the row is deleted again (audio untouched) before the error
  is rethrown. A retry of the same clip no longer inserts a duplicate row.
- `VoiceTurnStore.discard` (default for test doubles) / `StudioVoiceTurnStore` /
  `MemoirStudio.discardPendingClipAudio`: a pending clip's audio is deleted only
  when no saved utterance references it. `VoiceOrbController.discardPendingClip`
  runs this through the operation loop and reports "kept" when linked.

### 3. Recovered clips from prior sessions

- `MemoirStudio.submit` re-links a recovered clip instead of refusing it: a
  still-open `RECORDING` session is re-activated; a finished or missing one gets
  a new `Recovered audio` session. The old `require(clip.sessionId == sessionId)`
  refusal (which forced the user to discard and delete the audio) is gone.

### 4. Failed vault open is no longer a dead UI

- `MemoirViewModel.sessionFailed` flag, a ViewModel-level `clearError()` (the
  old Dismiss queued a studio command into the loop that had already exited),
  and `retrySession()`. `run()` now refuses with an explanation instead of
  queueing forever when the session is down.
- `MainActivity` shows a Retry action in the error banner while the session
  has failed.

### 5. Interrupted restore recovery at startup

- `BackupRestoreManager.recoverInterruptedRestore()` is public and returns
  whether it put a rollback copy back; it also removes a stale
  `memoir.db.restore-tmp`. `MemoirApplication.openStudio()` runs it before
  the last-good check, so a crash mid-restore no longer presents as an empty
  vault.

### 6. Silent last-good rollback is now loud

- `restoreLastGoodIfCorrupt()`'s result is no longer discarded.
  `MemoirApplication.startupNotice` carries a one-shot message when a rollback
  (or interrupted-restore recovery) happened; the UI shows it until dismissed.

### 7. Persistent backup/restore feedback

- Backup/restore outcomes now go to `MemoirViewModel.notice`, rendered as a
  dismissible banner in `MainActivity`, instead of `StudioState.reply`/`error`
  which the session's combine collector overwrote within seconds (and which
  was only rendered on the Orb screen).

### 8. Safe model swap

- `SharedGgufStore.installVerifiedFile`: copies to a `.installing` staging
  document, verifies its SHA-256, then moves the existing model aside
  (`.superseded`), publishes the verified copy by rename, and only then
  deletes the aside copy. On failure the staging copy is removed and the
  previous model is renamed back. A failed install never destroys the working
  model. (The private-store `ModelStorageManager.import` already staged and
  verified before its atomic replace; it was left as is.)
- Index metadata now records the installed file's real length.

### 9. D10 rename resilience

- `documentFileForId()` resolves the stored folder ID **under the persisted
  tree grant** (`treeDocumentUriString`) and wraps it with
  `DocumentFile.fromTreeUri`, so the result can list and create children. The
  previous `DocumentFile.fromSingleUri` produced a `SingleDocumentFile`, whose
  `listFiles`/`createFile` throw, so D10 either broke scans or silently did
  nothing. New pure helper is covered by JVM tests.

### 10. Pseudonym first-name redaction

- `PseudonymSubstitutor` adds first-name aliases for multi-word PERSON entities
  when the first name is unique (`Renée O'Brien → Rosa Quinn` also covers
  `Renée` and `Renée's`), longest match first. Shared first names are never
  auto-substituted; they are listed and reported in the export footer
  (`Shared first names left unsubstituted: …`).
- The pseudonyms golden fixture is regenerated (`Renée` → `Rosa` in the title
  and scene body) and the non-leakage test now asserts the bare first name
  does not survive.

## Regression tests added (11)

- ETL: `test_manifest_logical_hash_matches_tracked_seed_asset`,
  `test_check_mode_never_writes_the_tracked_seed`,
  `test_verify_manifest_enforces_logical_content_only` (plus the reworked
  manifest-format test).
- Studio: `failedTurnRollsBackItsUtteranceSoARetryCannotDuplicateIt`,
  `discardingAPendingClipNeverDeletesAudioALinkedMemoryUses`,
  `recoveredClipFromAFinishedSessionGetsARecoverySession`,
  `recoveredClipFromADanglingRecordingSessionReactivatesIt`.
- Orb: `discardKeepsAClipLinkedToASavedMemory` (+ async discard updated).
- Store: `clipFromAnotherRecordingSessionIsRelinkedInsteadOfRefused`.
- Export: `firstNameAndPossessiveAreCoveredByAnUnambiguousAlias`,
  `sharedFirstNameIsNeverSubstitutedAndIsReportedInTheFooter`.
- Restore: `interruptedRestoreIsRecoveredWhenTheLiveDatabaseIsMissing`,
  `staleRollbackIsDiscardedWhenTheLiveDatabaseIsHealthy`.
- Shared store: `storedFolderIdResolvesUnderTheTreeGrant`,
  `treeUriHelperRefusesABareDocumentUri` (JVM) and
  `failedInstallNeverDestroysAnExistingModel` (androidTest, device-only).

## Final gates

- **JVM:** 57 suites / **503 tests / 0 failures / 0 skipped** (492 before + 11).
- **ETL:** `python3 -m unittest discover -s etl -p "test_*.py"` → 8 tests OK;
  `python3 etl/build_seed_db.py --check` passes and leaves the tracked seed
  untouched.
- **assembleDebug + lintDebug:** pass; **0 lint errors**, 32 warnings
  (pre-existing categories: GradleDependency 11, UsableSpace 8, InlinedApi 5,
  UnusedResources 4, IconXmlAndPng 2, ChromeOsAbiSupport 1, OldTargetApi 1).
- **16 KB ELF:** all 8 arm64 libraries `0x4000`; `zipalign -P 16` passes.
- **Debug APK:** `20,197,039` bytes,
  SHA-256 `689b126e5c735f68e5454ba67a9293907d67390df0216d2d2076257b0c533e80`.

## Not covered here

- **Device legs (Moto G):** the SAF rename (D10/T7), failed-install rollback,
  backup/restore round-trip, and the notice/Retry banners need a real device.
  The `androidTest` suite has still never run; do not run
  `connectedDebugAndroidTest` against a device holding a real vault without a
  backup (Gradle may uninstall the app afterwards).
- **Workflow push:** if the repository token refuses `.github/workflows/*`
  changes, the CI seed-step edit must be applied from Glenn's browser/laptop.
