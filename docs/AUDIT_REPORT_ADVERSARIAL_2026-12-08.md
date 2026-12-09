# Adversarial Audit & Reconciliation Report

Date: 2026-12-08
Base: `origin/main` @ `7ae6bc9` (pulled from `feea689`, 57 commits, fast-forward)
Method: five independent adversarial lens agents over the pulled tree (voice/orb,
AI/GGUF, data/backup/export, UI wiring, record-vs-code reconciliation), each claim
re-checked against live code. Build truth: local Gradle run on this machine plus the
CI run for the same head. Evidence labels: **[V]** = re-verified first-hand by the
lead auditor; **[A]** = reported by a lens agent with file:line evidence, not
independently re-read.

---

## 1. Reconciliation

- **Pull:** `feea689 → 7ae6bc9`, fast-forward, 158 files. **No conflicts materialised.**
  The working tree was clean, no stashes existed, and local `main` was a strict
  ancestor of `origin/main`, so nothing had to be merged by hand.
- **Local branches:** six `feat/wo-00x` branches (all merged, all upstream-gone) pruned.
  Only `main` remains locally. [V]
- **Remote branches not in `main`:** four. `backup/p0-quiesce`,
  `fix-main-exporter-appendable`, `gguf-shared-store` are superseded squash-merge
  leftovers; their final fixes were spot-checked as present in `main`
  (`GgufHeader.value()` block body, `estimateRamBytes(contextTokens)`, post-close
  durability test). Prune candidates, not lost work. [V]
  `docs/state-2026-12-07` is the one genuinely unmerged branch: draft **PR #45**
  (`docs(state): VM state handoff snapshot 2026-12-07`, head `24083c4`,
  MERGEABLE/CLEAN). `docs/state/` does not exist on main. Its snapshot is stale
  against current main. Merge or close is Glenn's call. [V]
- **Tags / releases:** `v0.1.0-alpha → 3a2c1a2`, `v0.2.0-alpha → feea689` (57 commits
  behind main). **No GitHub Release objects exist for either tag.** The app still
  declares `versionCode = 1`, `versionName = "0.1.0-alpha"` at HEAD (confirmed in the
  built APK), so the v0.2.0-alpha tag never bumped the app version metadata. [V]

## 2. Ground truth

| Gate | Result |
|---|---|
| CI on HEAD `7ae6bc9` | **PASS** (run 48044415121) |
| Local JVM tests | **492 tests / 57 suites / 0 failures / 0 skipped** [V] |
| Local `assembleDebug` + `lintDebug` | **PASS**, 0 lint errors, 32 warnings [V] |
| Lint warning breakdown | GradleDependency 11, UsableSpace 8, InlinedApi 5, UnusedResources 4, IconXmlAndPng 2, ChromeOsAbiSupport 1, OldTargetApi 1 |
| Debug APK | `19,885,740` bytes, SHA-256 `5e47ce06db65810ab8812ea7a1d5d54f3e4cbc4f2603aa0a70b3e3ffa1996933` |
| 16 KB ELF + zipalign | all 8 arm64 libs `0x4000`, `zipalign -P 16` PASS [V] |
| ETL seed regeneration | **FAIL on this machine** (see F-01) |
| ETL self-check tests | **1 failed / 6 passed** (see F-01) |

Environment note: `testDebugUnitTest` runs the whole suite green, then the build fails in
`koverGenerateArtifactDebug` ("this and base files have different roots") because the
D: build-directory redirect (`MEMOIR_BUILD_ROOT`) crosses the C: project root. The
tests are unaffected; only Kover's artifact task fails. CI (default build dir) is not
affected.

## 3. New findings not in the record

### F-01 (major) Seed manifest is self-contradictory, the ETL self-test is red, and the CI seed check is tautological [V]

- `etl/lexical_seed.sha256` records `sha256: f2fceb2e…` and `sqlite_version: 3.50.4`.
- The committed asset `android/app/src/main/assets/lexical_seed.db` is
  `40025284…`, and its SQLite header reports **3.45.1**, not 3.50.4.
- On a real SQLite 3.50.4 toolchain (this machine, Python 3.14.6), regeneration yields
  `ae6ee6c3…` and `etl/build_seed_db.py` **hard-fails** the hash check, even though
  `iterdump()` output is byte-identical across asset and regeneration
  (`73d1c328…`): same content, different page bytes.
- `etl/test_build_seed_db.py::test_manifest_hash_matches_tracked_seed_asset` is **red at
  HEAD** (`f2fceb2e… != 40025284…`), and CI never runs the ETL self-tests, so the
  failure is invisible.
- CI's "Verify generated seed is bundled byte-for-byte" step is vacuous:
  `build_seed_db.py` itself overwrites the bundled asset (`main()` copies the generated
  seed into `assets/`) before `cmp` compares the two. The step cannot detect a stale
  bundle.

Fixable now (regenerate manifest from the committed asset on a pinned toolchain, or pin
one SQLite for CI + laptop; replace the `cmp` with a `git diff --exit-code` on the asset
and wire the ETL tests into CI). The canonical-SQLite decision is Glenn's.

### F-02 (major) Barge-in grace clip records the orb's own TTS readback [V]

Grace recording starts immediately after the first TTS chunk is queued
(`VoiceOrbController.kt:487-488`, awaited readback at `:490`) and is kept on barge-in
(`:211-223`). The recorder is `MIC` without echo cancellation, so the barged clip
contains the interviewer's readback tail followed by the user's speech. STT can
transcribe the orb's own words and save them as the user's memory; a false gate trigger
saves pure TTS as a user utterance. Fix shape: trim at the barge-in instant, use an
AEC-capable source, or pre-roll ring buffer (M-02-gated).

### F-03 (major) Retry/Discard after a partially committed submit duplicates utterances or deletes referenced audio [V]

`MemoirStudio.submit` appends the user utterance (`MemoirStudio.kt:512`) **before** the
engine evaluation (`:520-523`, `getOrThrow`). If evaluation fails, the pending clip is
kept for retry; retrying writes a second utterance row with the same audio path, and
discarding deletes a file the saved utterance still references.

### F-04 (major) Recovered clips from a non-active session cannot be re-linked and block the orb [V]

Recovery scans all sessions (`MemoirViewModel.kt:119-125`), but submission requires
`clip.sessionId == activeSessionId` (`MemoirStudio.kt:507`) on a still-RECORDING session
(`MemoirDatabase.kt:138-140`). There is no UI to make an old session active, the orb
refuses new recordings while a pending clip exists, and ending the session is blocked
too. The user's only escape is Discard, which deletes the audio.

### F-05 (major) Failed vault open leaves a dead UI [V]

On exception the session loop replaces state with an error and exits
(`MemoirViewModel.kt:142-146`). Dismiss calls `model.run { clearError() }`, which only
queues into `commands` (`:164`) whose sole consumer is the loop that just exited. Every
other button also queues forever. No retry, no restore affordance.

### F-06 (major) A corrupt live vault is silently rolled back to last-good at startup [V]

`MemoirApplication.kt:49` discards the Boolean from `restoreLastGoodIfCorrupt()`
(`BackupRestoreManager.kt:195-207`); nothing surfaces it. Everything recorded since the
last clean close disappears with no explanation and no pointer to the corrupt file kept
aside.

### F-07 (major) Switching tabs while recording silently deletes the in-progress clip [V]

Every bottom-nav tap calls `model.stopAudio()` (`MainActivity.kt:147`) →
`controller?.stopNow()` (`MemoirViewModel.kt:300`) → `invalidateResources()` →
`recorder.abort()` (deletes the file). Backgrounding the app keeps the clip
(`onStop` → `interruptTurn`). This contradicts M-01's keep-on-interruption policy.

### F-08 (major) Backup/restore outcome feedback is invisible and can be overwritten [V/A]

`exportBackup`/`restoreBackup` write to `_state.reply`/`error`
(`MemoirViewModel.kt:229-235, 267-272`), but the session's combine collector
(`:130-133`) replaces `_state` on the next studio/voice emission; restore relaunches
the session in `finally` (`:273-275`), guaranteeing the overwrite. `reply` renders only
on the Orb screen, never in Settings. A failed restore can look like nothing happened.

### F-09 (major) Interrupted restore is not recovered at startup — presents as an empty vault [A, structure verified [V]]

`recoverInterruptedRestore()` runs only at the start of the next `restore()`
(`BackupRestoreManager.kt:226`), never from `openStudio()`. If the process dies between
moving the live DB to `rollback/` and completing the swap, `restoreLastGoodIfCorrupt()`
returns false because the DB is missing (`:195-196`), and a fresh empty DB is created
(`MemoirApplication.kt:54`, `MemoirDatabase.kt:21-38`). The old vault sits in
`rollback/` and `.bak`, unconsulted.

### F-10 (major, privacy) Pseudonym export leaks partial names [V]

`PseudonymSubstitutor` matches full real names only. The checked-in pseudonyms golden
fixture demonstrates it: entity `Renée O'Brien → Rosa Quinn`, but the golden still
contains "Renée said" (line 13) and "# Renée's Winter". The non-leakage test only checks
full names plus hard-coded `john`/`mary`, so it cannot catch this class. How aggressive
substitution should be is a decision.

### F-11 (major) D10 rename-resilient resolution is unusable [A, code verified [V]]

`documentFileForId()` wraps a bare document URI with `DocumentFile.fromSingleUri`
(`SharedGgufStore.kt:801-805`). A `SingleDocumentFile` cannot `listFiles()`/`createFile()`
(throws `UnsupportedOperationException`), and the BY_ID branch returns it directly
(`:820`). If the URI resolves, scans/writes break; if it does not (outside the persisted
tree grant), the code falls back to name lookup and after a rename creates a second
empty folder, orphaning models. Device tests cannot see it because they use
`DocumentFile.fromFile` (no document ID).

### F-12 (major, decision-gated) Download flow exists but the app has no INTERNET permission [V]

`SharedGgufDownloader` performs HTTP GETs and the Download buttons are wired, but
`AndroidManifest.xml` declares no INTERNET permission, and
`ProjectContractTest.kt:30` explicitly asserts it is absent. Every real download fails
with a SecurityException, so D4/D14 download legs cannot pass. Glenn must decide: add
the permission and amend the contract/invariant, or drop the download UI and scope the
legs out.

### F-13 (major) Qwen2.5-0.5B catalog download URL is a repo page, not a file [V]

`ModelStorageManager.kt:61` uses `https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF`
(no `/resolve/main/<file>`), unlike the default model (`:48`). The Download button would
fetch HTML, fail the size check, and never install. `ModelCatalogTest` pins the file name
and size, not the URL.

### F-14 (major) Legacy-root migration can orphan models permanently [A]

`migrateLegacySharedFolder` ignores `doc.delete()`'s result, still records the file as
moved, and sets the migrated flag when `failed` is empty
(`SharedGgufStore.kt:300-310`). A refused delete means the copy stays in a folder the
app never looks at again. `models.json` is deliberately not copied (`:252-261`), so the
legacy folder is rarely empty anyway.

### F-15 (major) Installing a model deletes an existing same-name model before verifying the replacement [V]

`installVerifiedFile` starts with `folder.findFile(fileName)?.delete()`
(`SharedGgufStore.kt:632`) and only then copies and hashes. A failed copy/hash destroys
the previously working model. The D7 root-migration spec promises collisions never lose
a model; this path has no such protection.

### F-16 (minor) `LexicalRefDatabase` leaks its connection when init validation fails [V]

Unlike `MemoirDatabase`'s BR-22 close-on-refusal, `LexicalRefDatabase.init` can throw
without closing `sql`; `SeedInstaller` never closes the failed handle. Each retry stacks
another connection.

### F-17 (minor) Restore staging gaps [A]

The 2.2× disk pre-flight runs after the full archive is extracted; the zip-bomb guard is
relative-only (100× compressed, no absolute cap) and has no test; `freeBytes` measures the
database dir while staging is the cache dir. `checkSchema` accepts a negative
`dbSchemaVersion` (`require(... != 0)` + `<= CURRENT`), so a malformed archive can force a
quiesce/swap/failed-reopen/rollback cycle.

### F-18 (minor) Streaming export is not byte-identical, and its test masks it [V]

`export()` returns `trimEnd() + "\n"` (all trailing whitespace), while
`TrailingNewlineTrimmingAppendable` collapses only trailing `\n` and emits no final
newline when the raw document ends with content. `MemoirExporterStreamingTest` line 26
compares against `streamed.toString().trimEnd() + "\n"`, so it cannot catch either
divergence. Two trailing spaces are Markdown hard breaks.

### F-19 (minor) Backup/restore concurrency and partial-file gaps [A/V partial]

`exportBackup` has no in-flight guard and shares one staging directory
(`freshStagingDir` deletes it), so two exports can destroy each other's snapshot; a
failed binary backup leaves a partial SAF document (Markdown cleans up, binary does
not); `.bak` stays stale after a committed restore until the next clean close; restore
cancels the session before the archive is validated, contradicting the manager's own
"every refusal runs before quiesce" contract.

### F-20 (minor) Dialog and command-channel edges [A]

Save dialogs allow double-submit (duplicate rows); awaiting dialogs can hang forever when a
save changes nothing (equality-keyed `LaunchedEffect`); a save dropped by the busy-orb
gate leaves the dialog awaiting with no error; rename mismatches on whitespace; all dialog
state uses `remember`, so rotation discards open dialogs and typed text; the splash
overlay does not consume pointer input, so blind taps can queue destructive commands.

### F-21 (minor) Voice lifecycle edges [A]

`MediaRecorder.prepare/start/stop` run on the main thread from `viewModelScope`
(ANR/jank risk); pending-queue entries are clobbered by the next recording or interrupt
(systematically in hands-free mode); grace recording runs the whole readback when the
onset monitor cannot start, holding the mic during TTS; a TTS init failure is sticky for
the session; discard paths bypass `AudioVaultPolicy` and report success on failed
deletes; the onset monitor's stop does not join its capture job, which can fail into the
ViewModel scope.

### F-22 (minor) GGUF hardening edges [A]

v1 header tensor dims/offset are read as u64 (the v1 test mirrors the assumption);
nested-array recursion is unbounded (a hostile header can `StackOverflowError`, which
`catch (Exception)` misses); `nDims` is signed so `0xFFFFFFFF` passes; big-endian v3 is
rejected. `MissingModelScan`'s WRONG_SIZE branch is unreachable in practice and its test
fabricates an impossible state. Parsed header metadata (`contextLength`, `chatTemplate`,
`supportsThinking`, `headCount`) has no production consumer (the L-10 guard is not
implemented). The index is keyed by SHA-256, so duplicate copies flip-flop and re-hash
gigabytes per scan. Verification and load open separate streams (TOCTOU) and an
already-"verified" index entry skips hashing entirely. `readDocument` can throw despite its
"never throws" contract. Downloads cannot be cancelled. Index publish has no fsync and a
delete-then-rename fallback. No RAM check before load; no thermal abort of in-flight
generation; 8 GB-tier limits are dead because every caller clamps to 2 threads/2048.
The hardware gate charges model size as free storage even for fd loads that copy
nothing. The 1.1 GB ceiling is duplicated in four places. Index metadata can be wrong by
construction (installed `bytes` from the catalog, legacy models labelled Q4_K_M).
Legacy hashes are computed twice per refresh. `wasLoadedBefore` remembers only one SHA.

### Nits

Dead APIs and unused fields across `data/`, `ai/`, `ui/`, `voice/` (e.g.
`BackupRestoreManager.backupStagingDir/restoreStagingDir`, `MediaBundle.MEDIA_DIR`,
`SharedGgufStore.checkDelete`, `ModelsIndex.parse/serialize`, `MemoirViewModel.rebuildStudio/
cancelInference`, `OnsetRmsGate.reset`); a literal "?" separator in the lexeme search line;
hardcoded UI strings with no `strings.xml` (localization decision); haptic cues still keyed
on raw `OrbState`; no Compose UI tests; accessibility polish; test gaps exactly where the
defects live (no JVM test for resume, BY_ID resolution, install overwrite, grace content,
partial commit, or restore crash recovery).

## 4. Record staleness [A, spot-verified [V]]

`memory.md`/`brain.md` are the agent read-order and are stale at HEAD:

1. NEW-01 (backup UI) listed open — **fixed** by PR #55 (`PersonaSettingsScreen.kt:87-94`,
   `MainActivity.kt:99-110,258-259`). [V]
2. R-20 (streaming export wiring) listed open — **fixed** by PR #49;
   `MemoirViewModel.kt:209` calls `writeExportStreaming` and `writeExport` no longer
   exists. [V]
3. m-03 barge-in grace listed open — **implemented** by PR #57.
4. README status line still quotes the `3b7da70` / 405-test / 0-open-PR snapshot.
5. `docs/specs/` is 17 files (3,749 lines), not 13 (3,479).
6. `memory.md`'s REPO_STATE row still describes the pre-#58 snapshot; the N-01 m-04
   correction is already applied in `docs/REPO_STATE.md`.
7. AGENTS.md attributes the foundation to PR #49; it was PR #50 (#49 was R-20).
8. AGENTS.md's "REPO_STATE is stale at 3b7da70 / main c62a109" is obsolete.
9. README says build-tools 34.0.0; the build uses 35.0.0.

Also inconsistent: REPO_STATE says "twenty-six" round-3 merges where its table has 25,
and "two VM-fixable items" where it lists three.

## 5. Verified still open (the known backlog)

**Decision-gated (Glenn):** print fan-out D1/D8 (no canonical AST, no PDF page model,
no book identity, no cover, no bundled fonts); EX-02/R-05/m-04 export-drop shape;
M-02 MIC vs VOICE_RECOGNITION; M-05 at-rest encryption; BR-11 migration chain; BR-14
`.sbk` + KDF; BR-16 golden fixture size; m-07 VAD consumer (whisper D8); m-10
photo-readiness; m-12 foreground service; INTERNET-vs-downloader (F-12); quiesce shape;
footer/appendix defaults; m-09 disk rule.

**Workflow-scope (not fixable from this VM per AGENTS.md):** `ffmpeg -version` CI step,
Kover artifact upload, `connectedDebugAndroidTest` CI step.

**Device-only / owed:** GGUF D1–D14 legs; Moto G voice legs (rotate/lock/call mid-recording,
real 60 s recognition, barge-in on spoken audio); the 20 `androidTest`s have never run
anywhere. Do not run `connectedDebugAndroidTest` against a device holding a real vault
without a backup: Gradle may uninstall the app afterwards, which deletes the private vault.

**Unmerged / release:** PR #45 (stale docs snapshot, draft); no GitHub Release objects;
`v0.2.0-alpha` is 57 commits behind main; `versionName` still `0.1.0-alpha`.

## 6. Priority list for the next work order

VM-fixable, highest impact first:

1. F-05 dead UI on failed vault open (retry / restore affordance, working Dismiss).
2. F-09 startup recovery of an interrupted restore (`rollback/` + missing-DB case).
3. F-02 grace clip TTS contamination.
4. F-03 atomic submit (no duplicate utterance, no audio deletion while referenced).
5. F-11 D10 resolver (tree-backed DocumentFile, not `fromSingleUri`).
6. F-15 install-over-existing (temp name, verify, then replace).
7. F-01 seed manifest + real CI seed check + wire the ETL tests.
8. F-06/F-08 surface restore/backup outcomes (last-good rollback notice, durable message).
9. F-07 tab-switch clip deletion (align with M-01 keep-on-interruption).
10. F-14 legacy migration delete handling; F-04 recovered-clip re-linking.
11. F-10 pseudonym partial-name leak (needs a decision on aggressiveness, then a fix).
12. F-16/F-17/F-18/F-19/F-20/F-21/F-22 minors as capacity allows.

Then the decision-gated list in §5 once Glenn calls the shapes.
