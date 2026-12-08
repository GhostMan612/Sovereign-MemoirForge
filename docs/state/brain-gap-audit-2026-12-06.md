# MemoirForge → Drive Brain-Gap Audit

- **Date:** 6 Dec 2026 (evening, CST)
- **Direction:** REPO → DRIVE, plus REPO PLACEMENT. What does this repo need that the Google Drive "coding cheat sheets" masterbook brain does NOT cover, and what does the brain already hold that is NOT yet placed in this repo? The reverse of the 6 Dec Drive audit (which found Drive complete and the repos behind).
- **Repo baseline:** main `b5654cc` — verified: local clone `~/workspace/repos/Sovereign-MemoirForge` on main `b5654cc`, clean, in sync with remote HEAD (verified live 6 Dec by the parent). 0 open PRs, 0 open issues, 405 JVM tests.
- **Drive baseline:** root folder "coding cheat sheets" (`1wQZPGownqldKEiP3wJ07ubO2k_02KszP`). The 6 Dec ~12:25 CST snapshot counted **43 set-folders** (`~/workspace/inventory-2026-12-06/REPORT.md`); the Godot-vault gap audit re-listed live ~20:35 CST and found **48** — five folders added 2026-12-07 ~01:17 UTC (Adaptive Soundscapes, Ebook Reader Engines & Comic-Manga Panel-OCR, Expressive Neural TTS, Metered AI Proxy, Spoiler-Safe Literary RAG; full list with IDs in `~/workspace/vault-drive-audit-scratch/drive-inventory.md`). This audit uses the **48** figure.
- **Method:** read-only inventory of the repo (deps, source tree, placed handbooks, REPO_STATE, the three lens-audit reports, the 499-line reconciliation report) diffed against the Drive inventory (REPORT.md) + local research notes as the extracted-text proxy for the Drive PDFs. No branches created, nothing pushed, merged, uploaded, or modified anywhere. Placement decisions are Glenn's; this report only names them.

## Verdict

**No new masterbook needs to be added to the brain for this repo.** The brain covers MemoirForge's entire dependency/feature surface with sets that already exist on Drive — 11 sets, of which 3 are placed in the repo and 8 are present on Drive (with notes) but unplaced. **Zero brain gaps.**

What exists instead is a **placement gap: 8 sets the brain holds that this repo needs but has not placed**, in priority order: Jetpack Compose (the sharpest — a Drive-only set this Compose app genuinely needs), Android Audio/Oboe/Whisper (placement already approved by Glenn — see §2 P-1), Android Gradle KTS/NDK/16 KB, SQL & SQLite, On-Device AI & Local LLMs, Android Security Hardening, Testing & QA Master, and (conditionally, for the open m-12 decision) Android Background Work / Foreground Services. None of the five new StoryWeaver-adjacent Drive sets is needed by this repo, and neither are ZDoom or Godot 4 base — each cleared with file:line evidence in §3.

**REA (re-audit) verdict:** one re-verification pass is **owed now** — all three lens audits are stamped against stale bases (doc vs `d73a788`, backup + multimedia vs `feea689`), 31 merges ago, and no independent re-verification has run since rounds 1–2. Everything else is trigger-gated: re-audit only after Glenn's open decisions land (D1, D8, EX-02, Multimedia D8, D6 + KDF, M-02, M-05, migration chain, backup scope, m-12). See §4.

| # | Gap / item | Kind | Severity | Evidence |
|---|-----|------|----------|----------|
| P-1 | Android Audio / Oboe / Whisper — place in repo | Placement (decided) | — | Drive set #20, notes 1,377 lines; not in `docs/handbooks/`; Glenn already said yes (parent's thread) |
| P-2 | Jetpack Compose 10-pack — place in repo | Placement | HIGH | Drive-only set; notes 404 lines in `~/workspace/knowledge/`; repo is a Compose app; not placed |
| P-3 | Android Gradle KTS / NDK / 16 KB — place in repo | Placement | HIGH | Notes 1,142 lines; repo builds llama.cpp via CMake FetchContent, NDK 27, 16 KB pages; not placed |
| P-4 | SQL & SQLite — place in repo | Placement | HIGH | Notes 1,103 lines; repo is raw bundled SQLite 2.5.0 + FTS5; not placed |
| P-5 | On-Device AI & Local LLMs — place in repo | Placement | HIGH | Notes 1,509 lines; repo is a llama.cpp GGUF app; not placed |
| P-6 | Android Security Hardening — place in repo | Placement | MEDIUM | Notes 1,914 lines; M-05 encryption decision open; not placed |
| P-7 | Testing & QA Master — place in repo | Placement | MEDIUM | Notes 2,061 lines; QA D15 adopted from this book; not placed |
| P-8 | Android Background / FGS / Sensors & Thermal — place when m-12 is decided | Placement (conditional) | MEDIUM | Notes 1,263 lines; no FGS in repo yet; m-12 is Glenn's call |
| P-9 | Kotlin & Android 4-pack — place in repo | Placement | LOW | Notes 1,539 lines; generic foundation |
| P-10 | Git & CI-CD — place in repo | Placement | LOW | Notes exist; repo CI is one verify workflow |
| P-11 | OSS Licensing / SBOM — place in repo | Placement | LOW | Notes exist; bartowski GGUF inherits Apache-2.0 upstream |
| R-1 | Re-verify all three lenses vs `b5654cc` | REA — owed now | HIGH | Audit bases 31 merges stale; no re-verification since rounds 1–2 |
| R-2 | QA D15 run-file coverage check | REA — owed now | LOW | `docs/qa/runs/` holds 1 run file vs 31 merges |

## §1 — Inventory summary

### Repo areas inventoried (all with file:line evidence)

1. **Dependencies** (`android/app/build.gradle.kts`): Compose BOM 2024.10.01, core-ktx 1.15.0, activity-compose, lifecycle-runtime/viewmodel-compose, material3, `androidx.sqlite:sqlite-bundled:2.5.0`, documentfile 1.0.1, coroutines-android 1.9.0, kotlinx-serialization-json 1.7.3. Test: junit, coroutines-test, sqlite-jdbc 3.46.1.3, org.json. NDK 27.0.12077973, CMake 3.22.1, C++17, `arm64-v8a` only, 16 KB flexible page sizes, compileSdk/targetSdk 35, minSdk 26. **Not present:** Room, SQLCipher, WorkManager, Hilt, Navigation, DataStore, Media3/ExoPlayer, ML Kit, MapLibre, CameraX — confirmed by dep list and zero code hits.
2. **Native** (`android/app/src/main/cpp/`): `CMakeLists.txt` fetches llama.cpp from `github.com/ggml-org/llama.cpp` via `FetchContent`; `jni.cpp` is the only JNI file. **No whisper.cpp** (zero hits in `android/`).
3. **AI** (`ai/`, 17 files): `LlamaCppMemoirEngine.kt`, `ModelStorageManager.kt` (catalog; default Qwen3.5-0.8B bartowski, PR #19), `SharedGgufStore.kt` / `SharedGgufDownloader.kt` / `ModelsIndex.kt` / `ModelSuggester.kt` / `GgufHeader.kt` / `GgufMigration.kt`, `DeterministicInterviewerEngine.kt`, `InterviewGrammar.kt`, `TokenBudgetTrimmer.kt`, `NativeMemoirBridge.kt`.
4. **Voice** (`voice/`, 18 files): platform `SpeechRecognizer` STT (`AndroidVoiceEngines.kt`), `AndroidVoiceOnsetMonitor.kt` (AudioRecord 16 kHz mono PCM16, RMS 2200 gate), `AudioVaultRecorder.kt` / `AudioVaultPlayer.kt` (android.media.MediaPlayer), `AacPcmDecoder.kt` (MediaCodec + MediaExtractor, hand-rolled), `TtsVoiceSelection.kt` + `AndroidVoiceEngines.kt:269-339` (platform `android.speech.tts.TextToSpeech`, **offline voices only** — network voices never selected, M-08), `OrbSoundEffects.kt` (SoundPool + shipped Ogg cues), `SttDecodeJob.kt`, `SegmentedTranscript.kt`.
5. **Data** (`data/`, 9 files): `MemoirDatabase.kt` (raw bundled SQLite, FTS5), `SqlStore.kt`, `LexicalRefDatabase.kt` (seed DB), `SeedInstaller.kt`, `BackupRestoreManager.kt` + `BackupManifest.kt`, `MediaBundle.kt`, `Sha256.kt`, `BundledSqlConnection.kt`. `AndroidManifest.xml:17` `allowBackup="false"` + `data_extraction_rules.xml` excluding everything in both cloud-backup and device-transfer (program model for the API 31+ D2D hole).
6. **Editor / export** (`editor/`, `ui/`): `MemoirExporter.kt` (pure renderer — `export()` returns a String), `ExportWriter.kt`, `ProseCoachAnalyzer.kt`, `GapRadar.kt`, `ManuscriptScreen.kt` / `OrbScreen.kt` / `VaultScreen.kt` / `PersonaSettingsScreen.kt` (Compose), `MemoirViewModel.kt`. No EPUB parsing, no PDF/EPUB/DOCX exporter in tree (D1-gated specs only, `docs/specs/doc-publishing-p*.md`).
7. **Core** (`core/`): `MemoirStudio.kt`, `HardwareGate.kt`, `DeviceConditions.kt`, `MemoryPressurePolicy.kt`. Zero hits for SensorManager / LocationManager / MapLibre / CameraX / sqlite-vec / Godot anywhere in `android/`.
8. **Placed handbooks** (`docs/handbooks/`): exactly 3 merged PDFs — Multimedia/MediaStore/FFmpeg/Whisper (#2, `9c10d65`), Offline Backup/Restore (#3, `739bc31`), Offline Document Publishing (#1, `a41024b`). REPO_STATE.md:301: "All three MemoirForge handbooks are merged (#1–#3)". **Not placed:** Android Audio, Gradle/NDK, SQL/SQLite, Local AI, Android Sec, QA, Background/FGS, Kotlin/Android, Git/CI-CD, OSS, Jetpack Compose.
9. **Specs awaiting decisions** (`docs/specs/`, 12 files): `at-rest-encryption.md` (M-05), `backup-p4-sbk.md` (D6+KDF), `migration-chain.md`, `markdown-export-footer.md`, `doc-publishing-p3/p6–p11` (D1/D8/EX-02), `whisper-cpp-laptop-build.md` (D8), `gguf-shared-store-device-checks.md` (D1–D6).
10. **Decisions** (`docs/decisions/masterbook-closeout-2026-12-06.md` + REPO_STATE.md:236-280): QA D15 decided + implemented (one JSON per run at `docs/qa/runs/<date>_<sha>.json`); open: D1, D8, EX-02/R-05, Multimedia D8, D6, KDF, backup scope, migration chain, M-02, M-05, m-09 disk rule (2× implemented, Glenn-adjustable), m-12/FGS, P10 font pick, P11 DPI floor 150 + text-only vs image-tables-first, D1 sub-decision (iii).
11. **Lens audits** (all NOT RECONCILED): doc-publishing vs `d73a788` — 3 blockers / 15 majors / 8 minors (798 lines); backup/restore vs `feea689` — 2 / 14 / 11 (836 lines); multimedia vs `feea689` — 0 / 10 / 19 (1,348 lines). Rounds 1–2 merged 30 PRs + PR #19 (GGUF default) = 31 merges since `feea689`.

### Drive sets relevant to this repo (11 of 48)

Placed (3): Multimedia Tagging / MediaStore / FFmpeg & Whisper (set #9); Offline Backup, Restore, Encrypted Portability & Schema Migration (set #2); Offline Document Publishing & Export (set #13). All at v1.0 — **none of the three has a v1.1 on Drive** (v1.1 list: Federal Trust, Godot Profiling, TS MCP, Flutter Play Billing, Android Background, OSS Licensing, CV/OCR, Offline Mesh, OSINT), so **no version drift** for this repo's placed books. The mixed-version-packs issue (OSINT, CV/OCR, Offline Mesh — §(d) of REPORT.md) touches none of this repo's sets.

Unplaced but present on Drive, with notes (8): Android Audio / Oboe & Whisper ASR (set #20, notes 1,377 lines); Jetpack Compose (set #43, notes 404 lines in `~/workspace/knowledge/`); Android Gradle KTS / NDK & 16 KB (set #21, notes 1,142 lines); SQL & SQLite (set #37, notes 1,103 lines); On-Device AI & Local LLMs (set #36, notes 1,509 lines); Android Security Hardening (set #28, notes 1,914 lines); Testing & QA Master (set #26, notes 2,061 lines); Android Background Work / FGS / Sensors & Thermal (set #10, v1.1, notes 1,263 lines). Plus lower-priority: Kotlin & Android (set #35, notes 1,539 lines); Git & CI-CD (set #31, notes exist); OSS Licensing / SBOM (set #11, v1.1, notes exist).

## §2 — Placement gaps (brain has it, repo hasn't placed it)

Nothing here requires a new book to be written or added to Drive. Each item is a placement of an existing Drive set into `docs/handbooks/`, following the PR #1–#3 pattern.

### P-1 — Android Audio, Oboe & Whisper ASR (placement already decided)

**Repo need.** The voice stack is the app's core: platform STT today, onset monitoring, AAC decode, SoundPool SFX, offline TTS — and the whisper.cpp migration (Multimedia D8) is the biggest open technical question in the repo. The book is written for MemoirForge by name (per the 4 Dec handoff). **Drive evidence.** Set #20 on Drive (10-pack); notes `~/workspace/research_notes/android-audio-oboe-whisper-master-handbook-notes.md` (1,377 lines); source PDF `~/workspace/user/files/android_audio_oboe_whisper_complete_masterbook_12_1mxg.pdf` (21 pp, 1,794,661 B). Known corrections recorded in the notes: Oboe pin 1.9.3 stale → 1.11.2 (23 Nov 2026); `n_threads=4` wrong for Dimensity 6300 (benchmark `n_threads=2`); Pack 4 SPSC snippet partial; Pack 9 hardcodes ADB serial `ZT4222BMWN`. **Status.** Placed as drafts in Tagger (#135), TCS (#35), LexiForge (#39) — never in MemoirForge. Glenn already tapped "Yes, place it in MemoirForge too" (parent's thread, 6 Dec 20:51 CST); execution sits with the parent, not this analysis.

### P-2 — Jetpack Compose 10-pack (HIGH — the one Drive-only set this repo needs)

**Repo need.** The entire UI is Compose: Compose BOM 2024.10.01, material3, `OrbScreen` / `VaultScreen` / `ManuscriptScreen` / `PersonaSettingsScreen`, `buildFeatures { compose = true }`. There is no Compose reference anywhere in the repo today. **Drive evidence.** Set #43 on Drive (10-pack, 11 PDFs) — one of the three sets the 6 Dec Drive audit found in no repo. Notes exist but in the wrong directory: `~/workspace/knowledge/jetpack-compose-handbook-notes.md` (404 lines, source `00_Jetpack_Compose_Master_For_Dummies_Handbook_0_f9bk.pdf`, 63 pp, 2.2 MB), "tuned for offline-first, tactical / dark-themed Android apps (maps, audio/EQ, voice AI, vaults)" — that is this app's shape. **Note.** The Drive audit said the set has "no obvious single home" and is "the generic Compose reference every Android repo could use" — MemoirForge is exactly such a home, and it is the only one of the three Drive-only sets with a verified need here.

### P-3 — Android Gradle KTS, NDK & 16 KB Compliance (HIGH)

**Repo need.** The repo builds llama.cpp from source at build time (CMake `FetchContent` from `ggml-org/llama.cpp`, NDK 27.0.12077973, C++17, `arm64-v8a`, 16 KB flexible page sizes) and the whisper.cpp laptop-build spec (`docs/specs/whisper-cpp-laptop-build.md`) is NDK work. No NDK/16 KB reference is placed in the repo. **Drive evidence.** Set #21 on Drive; notes 1,142 lines.

### P-4 — SQL & SQLite (HIGH)

**Repo need.** The data layer is raw bundled SQLite 2.5.0 with FTS5 external-content tables, WAL, `VACUUM INTO`, `integrity_check`, seed-DB ETL — and the round-1 FTS fix (count rows in `<fts>_docsize`, not `COUNT(*)` on the external-content FTS table) is exactly this book's territory. No SQL reference is placed in the repo. **Drive evidence.** Set #37 on Drive; notes 1,103 lines.

### P-5 — On-Device AI & Local LLMs (HIGH)

**Repo need.** The app is a llama.cpp GGUF app: model catalog with pinned SHA-256 (bartowski Qwen3.5-0.8B), fd-path loading, model suggester with device-fit math, shared `.Sovereign_GGUFs` store, migration from private dirs. No local-AI reference is placed in the repo. **Drive evidence.** Set #36 on Drive; notes 1,509 lines.

### P-6 — Android Security Hardening (MEDIUM)

**Repo need.** At-rest encryption shape (M-05) is an open Glenn decision with a spec (`docs/specs/at-rest-encryption.md`, SQLCipher DB-first recommended); the backup posture (`allowBackup="false"` + full extraction rules) is the program model. The decision would be better made with the book in-repo. **Drive evidence.** Set #28 on Drive; notes 1,914 lines.

### P-7 — Testing & QA Master (MEDIUM)

**Repo need.** QA D15 (one JSON per run at `docs/qa/runs/<date>_<sha>.json`) was adopted verbatim from this book's v1.2 M15 fields and is implemented (emitter `scripts/qa-record-run.py`), but the book itself is not placed in the repo. **Drive evidence.** Set #26 on Drive (v1.1 + v1.2 kept alongside); notes 2,061 lines.

### P-8 — Android Background Work, Foreground Services, Sensors & Thermal (MEDIUM, conditional)

**Repo need.** None in current code — zero foreground-service hits in `android/` — but m-12 (FGS permissions) is an open Glenn decision, and any future long recording / background interview work will need it. Place it when m-12 is decided, or place it now so the decision is made with the book in hand. **Drive evidence.** Set #10 on Drive (v1.1); notes 1,263 lines.

### P-9 — Kotlin & Android 4-pack (LOW)

Generic foundation for a Kotlin Android app; notes 1,539 lines. Place if the repo ever wants the full foundation set; nothing in the current code demands it specifically.

### P-10 — Git & CI-CD (LOW)

Repo CI is a single `verify` workflow; the book is generic. Place only for completeness.

### P-11 — OSS Licensing / SBOM (LOW)

One fact is repo-relevant: the OSS book's rule that a quantized GGUF inherits upstream terms — the bartowski Qwen3.5-0.8B pin inherits Qwen's Apache-2.0. The repo already records this in `THIRD_PARTY_LICENSES.md`. Place only for completeness.

## §3 — Not gaps (checked and cleared)

### The five new StoryWeaver-adjacent Drive sets (added 2026-12-07 ~01:17 UTC)

- **Adaptive Soundscapes, Generative SFX & Godot 4 Virtual Room Sync.** Repo audio is SoundPool cues + MediaPlayer playback of recorded clips; no generative SFX, no Godot room, no virtual-room sync (`OrbSoundEffects.kt`, `AudioVaultPlayer.kt`). Not needed.
- **Ebook Reader Engines & Comic-Manga Panel-OCR Pipelines.** MemoirForge *writes* EPUB (exporter, D1-gated) and never *reads* ebooks or comics; zero OCR surface (no OCR deps, no image text extraction). Not needed.
- **Expressive Neural TTS, Realtime Voice & Barge-In.** Repo TTS is platform `android.speech.tts.TextToSpeech` with **offline voices only, by design** (M-08, `TtsVoiceSelection.kt`, `AndroidVoiceEngines.kt:269-339`); neural/expressive TTS and barge-in would contradict the offline-only voice policy. If Glenn ever wants neural narration, that is a new feature + a decision — not a brain gap today. Not needed.
- **Metered AI Proxy, Trial Guardrails & Audio FinOps.** Offline-first app, zero cloud AI calls, no trials, no Play Billing (no billing dep in `build.gradle.kts`). Not needed.
- **Spoiler-Safe Literary RAG & Strict Grounding Guardrails.** No RAG in this repo; search is FTS5 (`MemoirDatabase.kt`); there is no grounded-Q&A feature (that is StoryWeaver's). Not needed.
- **Notes status for the five:** none of the five has a research-notes file (verified from the `~/workspace/research_notes/` listing — 41 files, none matching). That is a *notes* gap for StoryWeaver's sets, not a MemoirForge gap; recorded here so it isn't mistaken for one.

### The other two Drive-only sets

- **ZDoom-GZDoom, ZScript, ACS & UDMF Modding.** No game/modding surface in this repo (zero hits). Not needed. Likely home remains TacPlanShooter per the Drive audit.
- **Godot 4 Cheat Sheets (4-Pack).** No Godot in this repo (zero hits for `Godot`/`godot` in `android/`; native Kotlin only). Not needed. Likely home remains godot4-asset-vault per the Drive audit.

### Other sets checked and cleared

- **Offline Knowledge Graphs, sqlite-vec & Python ETL.** Zero `sqlite-vec`/`vec0` hits in the repo; the seed-DB ETL is plain SQLite, covered by the SQL & SQLite book (P-4). Not needed as a separate placement.
- **Media Processing & FFmpeg (4-Pack).** Zero FFmpeg in the repo (no FFmpeg dep or code; AAC decode is hand-rolled MediaCodec in `AacPcmDecoder.kt`); the placed Multimedia book already covers FFmpeg/Whisper. Duplicative. Not needed.
- **Android Sensors, GNSS & CameraX; Geospatial/MapLibre; Federal Archival/Kinship; Federal Trust/Probate; OSINT/GEDCOM; CV/OCR/Drone; MCP Servers; MCP Tool Bridges; Docker/DevOps; Python & API; TypeScript/Node; HTML/CSS/JS; React/Tailwind; Dart/Flutter; Windows Packaging; C++/JUCE; Tracktion Engine; Transit/GTFS; Android Graphics; Performance Profiling.** No such surface: zero hits for SensorManager / LocationManager / MapLibre / CameraX; no maps, no sensors, no camera, no MCP, no Docker, no web, no JUCE, no transit. Android Graphics / Performance Profiling are generic (repo has `docs/benchmarks/`); neither is demanded by current code. Not needed.

### Brain-side corrections surfaced (not gaps, for the record)

- **Jetpack Compose notes are in the wrong directory.** `~/workspace/knowledge/jetpack-compose-handbook-notes.md` (404 lines) is the only handbook-notes file in `~/workspace/knowledge/`; the Drive audit already flagged this. One move (or copy) puts it with the other 41 notes files.
- **The "60 sets" closeout figure does not reconcile.** 43 Drive topics at the 6 Dec snapshot (48 now), 40 repo topics, 147 repo×set placements — the only arithmetic yielding 60 is 43 folders + 17 nested 10-pack box-set subfolders (Drive audit §(e), inference, unverified). The MemoirForge closeout doc (`docs/decisions/masterbook-closeout-2026-12-06.md`) repeats the 60 figure. Not a MemoirForge gap, but the number should not be quoted as counted fact.
- **No version drift for this repo.** None of its three placed sets has a newer complete on Drive; the mixed-version-packs issue (OSINT, CV/OCR, Offline Mesh) touches none of this repo's sets.

## §4 — REA (re-audit / re-verification) items

### Owed now

- **R-1 — Re-verify all three lenses against main `b5654cc` (HIGH).** The verdicts are stamped against stale bases: doc-publishing vs `d73a788`, backup + multimedia vs `feea689`. Since then: 18 round-1 merges + PR #19 (GGUF default) + 12 round-2 merges = **31 merges**, 405 JVM tests. Rounds 1–2 *claim* closures per finding in the reconciliation report (e.g. multimedia 8/10 majors + 15/19 minors fixed), but **no independent re-verification pass has run since** — the "NOT RECONCILED" verdicts are all still dated to the old bases. A read-only re-verification (4-track style, same as the original audits, re-checking every finding against `b5654cc`) is the only thing that can flip any lens to RECONCILED — or catch regressions. Precedent that it matters: round 1 hit a stale-base semantic conflict in `MemoirExporter.kt` that merged textually clean but was semantically wrong; audits against old bases cannot see that class of breakage. *Trigger: none — owed now.*
- **R-2 — QA D15 run-file coverage check (LOW).** `docs/qa/runs/` holds **one** run file (`2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json`, keyed to PR #1's merge commit) against 31 merges with CI runs. The D15 decision requires one JSON per QA run. Verify whether the emitter (`scripts/qa-record-run.py`) is invoked per merge or only on demand — if the latter, the run record is thinner than the decision requires. This is a check, not a finding of non-compliance: the emitter exists and the one file is well-formed.

### Owed only after a decision lands (trigger-gated — do not run early)

| Trigger (Glenn's decision) | Re-audit owed after it lands |
|---|---|
| D1 Markdown-only vs PDF/EPUB/DOCX fan-out | Doc lens P6–P11 builds (canonical AST, PDF/EPUB/DOCX exporters, book identity) once built; R-01/R-02/R-03 close-out check |
| D8 KDP/Ingram print scope | Doc lens R-02/R-03 print paths (spine calipers, cover, print eligibility) once built |
| EX-02 / R-05 fix shape | Doc lens P3 build + export-gate behaviour (exempt-export vs disable-button) once built |
| Multimedia D8 — whisper.cpp vs platform STT | Full Multimedia re-audit if whisper.cpp is chosen (M-02 becomes the migration precondition; m-07 silence trim becomes a blocker) |
| M-02 MIC vs VOICE_RECOGNITION | Device A/B on Moto G first, then re-audit the ASR-feed findings (M-02, m-03 pre-roll sequences after the PCM option) |
| M-05 encryption shape | Backup BR-16/at-rest + multimedia at-rest findings once the chosen shape lands |
| D6 + KDF (binary backup + Argon2id vs PBKDF2-600k) | Backup P4 `.sbk` build once built (spec exists at `docs/specs/backup-p4-sbk.md`) |
| Migration-chain shape | Backup P6 / BR-11 / BR-25 once built (spec exists at `docs/specs/migration-chain.md`) |
| Backup scope (Database Only vs Full + Media) | Backup P5 / BR-07 media portability if the scope changes from the Database-Only default |
| m-09 disk rule 2× vs 1.5× | Trivial re-check of PR #21's model-import disk pre-flight if Glenn adjusts the rule |
| m-12 foreground-service question | Voice lifecycle re-audit (M-01/M-06 abort paths) under FGS if a foreground service is adopted |
| P10 font pick / P11 DPI floor + text-vs-image-tables | Doc lens P10/P11 spec conformance once built |
| D1 sub-decision (iii) per-memoir vs per-build UUID | Doc lens book-identity (R-03) close-out check once built |

### Device / workflow verification owed (not re-audits — recorded so they aren't lost)

- **GGUF device checks D1–D6** (Moto G: grant persistence, real fd load + generation, migration, real download, grant loss, suggester) — specced in `docs/specs/gguf-shared-store-device-checks.md`; needs Glenn's Moto G, not a re-audit.
- **whisper.cpp device leg** — NDK build + Moto G load, specced in `docs/specs/whisper-cpp-laptop-build.md`; needs the D8 decision + laptop.
- **Workflow legs** — ffmpeg CI step, Kover artifact upload, `connectedDebugAndroidTest` CI step (specced in round-2 PR bodies; token cannot touch `.github/workflows/*`, needs Glenn's browser/laptop).

## §5 — Proposed placements summary (for Glenn's call — nothing placed)

| Priority | Addition | Target | Item |
|----------|----------|--------|------|
| 1 | Place Android Audio / Oboe / Whisper 10-pack | `docs/handbooks/` (PR #1–#3 pattern) | P-1 (already approved by Glenn) |
| 2 | Place Jetpack Compose 10-pack | `docs/handbooks/` | P-2 |
| 3 | Place Android Gradle KTS / NDK / 16 KB 10-pack | `docs/handbooks/` | P-3 |
| 4 | Place SQL & SQLite 4-pack | `docs/handbooks/` | P-4 |
| 5 | Place On-Device AI & Local LLMs 4-pack | `docs/handbooks/` | P-5 |
| 6 | Place Android Security Hardening 4-pack | `docs/handbooks/` | P-6 |
| 7 | Place Testing & QA Master (v1.2) | `docs/handbooks/` | P-7 |
| 8 | Place Android Background / FGS / Sensors & Thermal (v1.1) | `docs/handbooks/` | P-8 (with/after the m-12 call) |
| 9 | Place Kotlin & Android 4-pack | `docs/handbooks/` | P-9 |
| 10 | Place Git & CI-CD 4-pack | `docs/handbooks/` | P-10 |
| 11 | Place OSS Licensing / SBOM (v1.1) | `docs/handbooks/` | P-11 |
| — | Move Jetpack Compose notes into `research_notes/` | `~/workspace/knowledge/` → `~/workspace/research_notes/` | §3 correction |

## §6 — Method limits & caveats

- **Notes-as-proxy.** Drive PDF content was judged through the local notes files and the 6 Dec Drive inventory (REPORT.md) plus the vault audit's live 48-folder re-listing. A zero-hit in the notes is strong evidence, not proof, for sets without notes files (the five new sets, ZDoom, Jetpack Compose's PDF itself). The five new sets were cleared on *repo-surface* grounds (no TTS-neural / RAG / ebook-reading / proxy / soundscape code exists), which does not depend on reading their PDFs.
- **What counts as a gap.** The brain is a cheat-sheet library, not a code mirror. Repo-specific implementation (line-level fixes, test files, the GGUF pin, the FTS docsize fix) is not a gap just because the books don't print it. Every placement above is generalizable reference knowledge the repo's surface demonstrably uses.
- **Placement ≠ brain addition.** P-1–P-11 need no new writing and no Drive upload — the sets already exist on Drive. The work is copying the PDFs into `docs/handbooks/` via the PR #1–#3 pattern (draft PR, CI green + MERGEABLE/CLEAN, squash-merge, prune). That work is Glenn's call and the parent's thread, not this analysis.
- **Drive count.** "43 sets" (6 Dec 12:25 snapshot) vs "48 sets" (live ~20:35) — five StoryWeaver-adjacent sets landed overnight. Both figures are cited with their timestamps so a future reader doesn't mistake one for the other.
- **Nothing was written to Google Drive, the repo, or any PR.** Analysis only.
