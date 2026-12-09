# brain.md — Sovereign-MemoirForge

The working model of the codebase. Read after `memory.md`. Every
path below is repo-relative and was true on main `c62a109` (8 Dec
2026); if a path has moved, the code wins over this file.

## Layout

```
android/app/src/main/kotlin/com/sovereign/memoirforge/
  MainActivity.kt       # entry, SAF launchers, orb lifecycle wiring
  MemoirApplication.kt  # studio open/close, last-good seeding
  ai/ core/ data/ editor/ persona/ ui/ voice/
android/app/src/test/kotlin/.../        # JVM tests
android/app/src/androidTest/kotlin/.../ # device tests
schema/memoir_v1.sql        # mutable vault schema (7 tables)
schema/lexical_ref_v1.sql   # read-only lexical reference schema
etl/build_seed_db.py        # deterministic seed generator + manifest
docs/MASTER_BLUEPRINT.md    # Phase 0 invariants, orb state machine
docs/specs/                # 17 build-ready specs (decisions live here)
docs/handbooks/             # placed masterbook PDFs
persona_templates/          # app interviewer persona (NOT this overlay)
```

## Hard boundaries — the architecture in three lines

1. **Data isolation.** Read-only `lexical_ref.db` (dictionary,
   sensory verbs, crutch words, Proust prompts) is strictly isolated
   from mutable `memoir.db` (sessions, verbatim utterances, chapters,
   scenes, cast, timeline mentions, open loops) and from
   `filesDir/memoir_vault/audio/` (AAC `.m4a` clips). Nothing writes
   to the lexical DB at runtime.
2. **Originals are append-only.** Distillation creates separate,
   source-linked chapter/scene drafts; polishing and export never
   rewrite the original wording. The Markdown export is lossy by
   design — no audio, no cast/mention data, no open questions unless
   their appendices are on — and the app says so.
3. **The vault is private and local.** No cloud, no sync, no account.
   Uninstall deletes it. The binary backup (Settings → Back up now) and
   the SAF Markdown export are the only ways out.

## Key modules

- **Voice Orb** — `voice/VoiceOrbController.kt`: the orb state
  machine; `onStop()` → `interruptTurn()` keeps the partial clip as
  `pendingClip` (M-01); `stopNow()` aborts and deletes, labelled.
  `ui/MemoirViewModel.kt` runs the command loop: a command runs only
  `if (CommandGate.shouldRun(orb))` (IDLE), otherwise a busy hint is
  emitted and the command is dropped — the R-05 / EX-02 defect.
  `exportBackup()` deliberately bypasses the gate; Markdown `export()` does not.
- **Audio** — `voice/AudioVaultRecorder.kt`: `MediaRecorder`, `MIC`
  source, AAC, 32 kbps (M-02 — the carried major; no
  `VOICE_RECOGNITION` anywhere). `voice/AacPcmDecoder.kt`: decode
  with 1 ms dequeue timeouts and `ensureActive()` unwind (m-05,
  <500 ms SLA). `voice/AndroidVoiceEngines.kt`: platform
  `SpeechRecognizer` (API 33+), `EXTRA_SEGMENTED_SESSION` boolean
  (m-01), STT error mapping + one `ERROR_RECOGNIZER_BUSY` retry
  (m-06). `voice/OnsetRmsGate.kt`: calibrated onset gate
  (`max(1200.0, noiseFloorRms * 3)`, 4th frame fires).
- **Export** — `editor/MemoirExporter.kt`: `String`-in/`String`-out
  Markdown renderer; `PseudonymSubstitutor` (O(1) lookup, hyphen /
  underscore boundary lookarounds, R-19/R-21); open-loops appendix
  (off by default, R-23); footer scope line for partial exports
  (BR-17). `core/MemoirStudio.kt`: `writeExport` renders to staging,
  verifies byte count + SHA-256, then delivers via `ui/ExportWriter.kt`
  (8,192-byte chunked SAF copy, mid-copy failure reworded, fresh
  destination deleted — R-04/R-06). The live path calls
  `writeExportStreaming` (R-20, PR #49); the old full-String `writeExport`
  path no longer exists.
- **Backup / restore** — `data/BackupRestoreManager.kt`: `exportTo()`
  (`quick_check` → `VACUUM INTO` → `quick_check` on snapshot →
  `manifest.json` → ZIP in 64 KB chunks); `restore()` (staged restore:
  magic → Zip-Slip/Zip-Bomb extraction → manifest SHA-256 →
  `quick_check` → schema check → 2.2× disk pre-flight → quiesce →
  swap → reopen → commit or automatic rollback); `refreshLastGood()` /
  `restoreLastGoodIfCorrupt()` (rotating last-known-good copy, seeded
  on first launch). `data/BackupManifest.kt`: strict parse, per-file
  bytes + SHA-256. `data/MediaBundle.kt`: media portability mechanism
  — built and tested, **no production caller** (BR-07).
  `data/SeedInstaller.kt`: validates the staged seed read-only before
  the atomic move, keeps one previous generation (BR-12).
- **Database** — `data/MemoirDatabase.kt`: `PRAGMA quick_check` on
  open (refuses corrupt vaults without changing bytes), version gate
  `require(version in 0..CURRENT_DB_VERSION)` (BR-25),
  `CURRENT_DB_VERSION = 1`, FTS rebuild by `<fts>_docsize` count
  (BR-03). No migration chain exists (BR-11); `checkSchema()` refuses
  older-schema archives with "no migration chain exists yet".
- **GGUF / AI** — `ai/GgufHeader.kt` (pure v1+v2/v3 header parser,
  never throws), `ai/ModelsIndex.kt` (pure `models.json`, SHA-256
  required, atomic temp+rename), `ai/ModelSuggester.kt` (fit math:
  RAM ≈ params×bits/8×1.15 + KV reserve; Moto G 4 GB tier, 1.1 GB
  ceiling, never suggests 3B+), `ai/SharedGgufStore.kt` (SAF store,
  grant persist/loss, `openForLoad` fd handle, verified install,
  one-time migration), `ai/SharedGgufDownloader.kt` (catalog download
  to `.tmp` with Range resume, whole-file re-hash),
  `ai/LlamaCppMemoirEngine.kt` (loads `/proc/self/fd/<n>`, holds the
  PFD for the model's lifetime). Catalog default: Qwen3.5-0.8B
  (bartowski). `MemoirStudio` auto-loads a shared model at init only
  when its hash is catalog-known or this app loaded it before.
- **Persona** — `persona/PersonaStore.kt`: edits buffered until
  Apply; drafts persisted on every edit to a `.drafts.json` sidecar
  (BR-21). The pinned `filesDir/persona/` files feed the engine's
  static KV prefix — the *app's* interviewer persona, not this overlay.
- **Tests / contracts** — `core/ProjectContractTest.kt`: Sovereign DNA
  header as the first two lines of every `.py` file, asset-manifest
  references only shipped assets, LGPL grep guard (`ffmpeg_kit` /
  `gpl: true` fails). Golden fixtures:
  `android/app/src/test/resources/golden/memoir-golden.md` (+
  pseudonyms variant) with exact-byte equality. ETL self-checks in
  `etl/test_build_seed_db.py`; checked-in manifest
  `etl/lexical_seed.sha256`.

## Where decisions live

`docs/specs/` — 17 files. Each names its gating decision in the
header: `doc-publishing-p3-orb-gate.md` (EX-02), `p6-canonical-ast.md`
(D1), `p7-pdf-exporter.md` (D1+D8), `p8-epub-exporter.md` (D1),
`p9-docx-exporter.md` (D1), `p10-book-identity.md` (D1+D8),
`p11-figure-support.md` (D1), `backup-p4-sbk.md` (D6+KDF),
`migration-chain.md` (BR-11), `markdown-export-footer.md` (BR-04),
`at-rest-encryption.md` (M-05), `whisper-cpp-laptop-build.md`
(multimedia D8), `gguf-shared-store-device-checks.md` (D1–D6). Do
not re-decide them in code or in a PR body — build them when Glenn
calls them, or spec the next step.

## How to verify

- **CI is the gate.** One workflow (`.github/workflows/ci.yml`,
  job `verify`, on push + pull_request): ETL `--check` (logical dump,
  no writes) + the ETL self-tests, JVM tests + lint + `assembleDebug`,
  16 KB ELF alignment + `zipalign` checks. Run local Gradle only where
  an Android SDK is configured; a local build claim without a green CI
  run is untested.
- **Tests:** JVM suite under `android/app/src/test/` (**492 executed,
  56 suites, 0 failures** at the WO-008 close-out `ea929c7`; one
  parameterised class contributes extra executions). Re-count from the CI
  artifact, do not quote this figure as current. Device tests under
  `android/app/src/androidTest/` run on device/emulator only; no CI
  step runs them yet (workflow-scope; 20 tests, never executed).
- **Read the PR diff back before merging.** Rebase onto current main
  first when main moved under overlapping files — squash merges
  combine textually clean but semantically wrong (round-1 lesson:
  PR #16 fixed exactly that). Check no blob is the empty blob
  `e69de29bb2d1d6434b8b29ae775ad8c2e48c5391`.
- **Device legs are Moto G only:** rotate/lock/call mid-recording,
  real 60 s recognition timing, benchmark re-run under the <500 ms
  assertion, STT/TTS device tests, GGUF D1–D6 legs. Specced in PR
  bodies and `docs/specs/gguf-shared-store-device-checks.md`.
- **Workflow legs are Glenn's browser/laptop:** `ffmpeg -version`
  CI step, Kover report artifact upload, `connectedDebugAndroidTest`
  CI step. The token cannot touch `.github/workflows/*`.

## Known gaps (R-1, 8 Dec; WO-007/WO-008 closures applied)

No canonical AST, no PDF/EPUB/DOCX, no book identity, no cover, no
bundled fonts (all D1/D8-gated specs); export dropped when the orb is
busy (R-05/EX-02); media portability unwired (BR-07); no migration
chain (BR-11); no `.sbk` encryption (BR-14, D6+KDF); vault plaintext at
rest (M-05); MIC + 32 kbps AAC ASR feed (M-02); no EXIF/GPS
infrastructure (m-10, gated on R-08/R-14); FGS permissions declared with
no foreground service (m-12); damaged-clip path unreachable at startup
(NEW-02, minor). Closed since R-1: backup/restore UI (NEW-01), streaming
export wiring (R-20), barge-in grace (m-03), and the 12 prioritized
findings of the 8 Dec adversarial audit (WO-007/WO-008). Full per-finding
evidence is in `docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md` and the R-1
reports under `~/workspace/sovereign-memoirforge-docs/r1-2026-12-08/`.
