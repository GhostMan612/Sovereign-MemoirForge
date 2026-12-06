# Sovereign-MemoirForge — repo state snapshot (6 Dec 2026, after reconciliation)

Generated from LIVE state (GitHub API + local clone), 6 Dec 2026. Not from
memory. Replaces the `feea689` snapshot merged in PR #4, which is stale
(wrong main SHA, wrong open-PRs list, wrong test count, and false WO-006
claims — see the correction below).

## Head

- Repo: `GhostMan612/Sovereign-MemoirForge` (public)
- Default branch: `main`
- Main SHA (verified live via `gh api`, matches local clone):
  `0d1ed99` — "backup(P7+P10): seed-swap validation order, seed
  versioning, refusal-path close guards (BR-12/BR-22/BR-23/BR-24) + P4
  .sbk spec (#15)"
- Tags: `v0.2.0-alpha` (at `feea689`), `v0.1.0-alpha`
- Local clone: `~/workspace/repos/Sovereign-MemoirForge`, clean, on main
  at the same SHA before this snapshot branch was cut.

## What this repo is

Offline-first native Kotlin Android autobiographical memoir studio, modeled
directly on the Sovereign LexiForge architecture (Mind-Body-Soul static
KV-prefix cached GGUF runtime + pre-computed SQLite FTS5 lexical engine).
Package `com.sovereign.memoirforge`. Hands-free voice interviewing, sensory
memory recall, living timeline & cast tracking, voice-preserving memoir
prose craft. Compose Orb, Vault, Manuscript, and Settings screens use real
private SQLite repositories; original turns are append-only; distillation
creates separate source-linked chapter/scene drafts; polishing/export never
rewrite original wording.

## Main history (recent, 6 Dec 2026 reconciliation — 17 merges)

| SHA | Subject |
| --- | --- |
| `0d1ed99` | backup(P7+P10): seed-swap validation order, seed versioning, refusal-path close guards + P4 .sbk spec (#15) |
| `6d192da` | backup(P3): staged restore with automatic rollback (#13) |
| `39b7e64` | backup(P1+P2): binary backup export, manifest, integrity gate, last-good copy (#10) |
| `48d0018` | gguf(shared-store): shared .Sovereign_GGUFs store, SAF picker, fd-load engine (#17) |
| `8ef526b` | backup(P0): add studio quiesce and rebuild path (BR-02) (#5) |
| `c245dc4` | fix(exporter): widen appendOpenLoops to Appendable (main does not compile) (#16) |
| `c2994ea` | backup(P5): media portability mechanism (BR-07) (#14) |
| `264cb12` | doc-publishing P2+P12: atomic SAF export + streaming export (#11) |
| `2052ad4` | qa: adopt QA D15 run records (#9) |
| `cc16b65` | spec: P3 orb-gate shapes + P6–P11 stubs, doc-publishing, no code (#12) |
| `cb48028` | doc-publishing P4: ETL integrity gate + seed manifest + ETL self-check tests (#8) |
| `719306a` | doc-publishing P1+P5: golden fixture, structural contract, non-leakage, export-correctness batch (#6) |
| `b73880a` | spec: whisper.cpp JNI laptop build (#7) |
| `2841657` | docs(knowledge-base): closeout decisions + repo state snapshot (#4) |
| `739bc31` | docs(handbooks): Offline Backup/Restore 10-Pack (#3) |
| `9c10d65` | docs(handbooks): Multimedia/MediaStore/FFmpeg/Whisper 10-Pack (#2) |
| `a41024b` | docs(handbooks): Offline Document Publishing 10-Pack (#1) |
| `feea689` | fix(wo-006): close deep-audit P2/P3 findings |
| `3a2c1a2` | fix(wo-005b): close audit P1/P2 findings and strengthen CI gate |
| `82cd7dd` | feat(wo-004): add manuscript workbench, gap radar, and pseudonym export |

- **WO-004 complete** — manuscript workbench: chapter create/reorder/edit,
  era-ranged scene polishing against immutable linked utterances with
  original-audio playback, cast-and-places dossier with mention counts,
  contradiction/open-loop radar with jump-to-utterance and Grill Me seeding,
  deterministic LexiForge prose coach, SAF Markdown exporter
  (`MemoirExporter.kt` — a pure renderer returning a String; SAF write +
  atomicity live in the caller).
- **WO-005 remediation closed** — tracked in `docs/WO-005_REMEDIATION.md`;
  WO-005b closed audit P1/P2 findings (native cancellation epoch, resident
  GGUF SHA-256 verify on startup, unload under memory pressure, debug-only
  native logging, llama.cpp pinned by full commit SHA, 16 KB ELF
  verification in CI, 11 regression tests).
- **WO-006 closed on main** (`feea689`) — deep-audit P2/P3 findings as
  scoped in that commit. **Correction to the previous snapshot:** WO-006
  did NOT close the doc-publishing audit's atomic SAF write (R-04) or the
  orb-gate exemption (R-05/EX-02). Verified in code at `feea689`: SAF write
  was still a direct `resolver.openOutputStream(uri)` with no `.tmp`
  staging/verify/rename/fsync, and export still dropped when the orb was
  busy (only a busy hint was added). R-04 is now closed by PR #11 (atomic
  SAF export, Pack 9 `.tmp`+verify+rename). R-05/EX-02 is still open — both
  fix shapes are specced in PR #12 and the choice is Glenn's.
- **307 JVM tests, 0 failures, 0 ignored** — read from the CI artifact of
  run 47694074252 (verify, head `acf9318`, PR #15), `reports/tests/
  testDebugUnitTest/index.html`. The old "205 JVM tests" figure (from the
  `d73a788` / `3a2c1a2` commit messages) was wrong even then; CI run
  47673793399 already read 211 tests.
- **Assets v0.1.0 integrated** (`d73a788`): 32 files verified — 6
  backgrounds 768x1376 WebP, emblem 512x512, launcher foreground 432x432,
  mipmap icons per density, Play icon 512x512, feature graphic 1024x500,
  7 well-formed XMLs, 3 Ogg Vorbis SFX (24 kHz mono). Palette: obsidian
  `#121318`, espresso `#1B1917`, gold `#E2B466`, amber `#F29E38`,
  parchment `#F4EDE1`, ash `#A89F91`.
- **STT is platform SpeechRecognizer (API 33+), NOT whisper.cpp.**
  Verified in code 5 Dec 2026: zero whisper hits in `android/` (the only
  whisper hits are the Multimedia handbook PR's own README); onset monitor
  (`AndroidVoiceOnsetMonitor.kt`) is real AudioRecord 16 kHz mono PCM16,
  RMS 2200 gate, AEC attached — but source is `VOICE_COMMUNICATION`, not
  the book's `VOICE_RECOGNITION`. Zero MediaStore/Exif hits. Packs 6–7 of
  the Multimedia book are the dictation migration spec. A whisper.cpp JNI
  laptop-build spec is merged (`docs/specs/whisper-cpp-laptop-build.md`,
  PR #7); the whisper-vs-platform decision (Multimedia D8) is Glenn's.
- **Shared GGUF store landed** (PR #17, `48d0018`): one shared folder
  `.Sovereign_GGUFs` inside a user-picked parent via SAF, `*.gguf` files
  plus a `models.json` index, SHA-256 verification before first load,
  fd-path load into llama.cpp, one-time migration of legacy private-dir
  models, best-fit suggester (Moto G 4 GB tier, never a 3B+ suggestion
  there). The default catalog model is **Qwen3.5-0.8B** (Glenn's call,
  6 Dec 2026), pinned to the bartowski build
  `bartowski/Qwen_Qwen3.5-0.8B-GGUF` — `Qwen_Qwen3.5-0.8B-Q4_K_M.gguf`,
  579,615,840 bytes, SHA-256 `fb044e93…d9526` (verified live from the
  HuggingFace tree API + file resolve endpoint; Qwen ships SafeTensors
  only, so there is no publisher GGUF to pin). Qwen2.5-0.5B Instruct
  stays approved, not default. Device-only legs are specced in
  `docs/specs/gguf-shared-store-device-checks.md` (D1–D6) — not verified
  from this VM.

## Open PRs (0) / open issues (0)

No open PRs and no open issues, verified live 6 Dec 2026
(`open_issues_count` 0). All 17 reconciliation PRs (#1–#17) are merged;
the full per-PR record (heads, merge commits, CI runs) is in the
reconciliation report at
`~/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md`.

## Audit status (6 Dec 2026)

All three handbook-lens audits are NOT RECONCILED, no green light.
Reports live under `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/`
(not in this repo). What the reconciliation merged from them:

### Offline Document Publishing lens audit (vs `d73a788`) — 3 blockers / 15 majors / 8 minors

Report: `offline-doc-publishing-audit-2026-12-05.md` (798 lines).
Merged: P1+P5 golden fixture / structural contract / non-leakage /
export-correctness (PR #6, R-16/R-17/R-24/R-19/R-21/R-23/R-26);
P4 ETL integrity gate + seed manifest (PR #8, R-18/R-25);
P2+P12 atomic SAF export + streaming export (PR #11, R-04/R-06/R-20);
P3 orb-gate shapes + P6–P11 stubs as spec only (PR #12).
Still open: P3 build (EX-02 shape is Glenn's decision); P6–P11
implementation; the blockers R-01/R-02/R-03 (no canonical AST, no PDF
exporter/page model, no book identity) are untouched and gated on D1/D8.

### Offline Backup / Restore lens audit (vs `feea689`) — 2 blockers / 14 majors / 11 minors

Report: `backup-restore-audit-2026-12-05.md` (836 lines).
Merged: P0 quiesce (PR #5, BR-02); P1+P2 binary backup export, manifest,
integrity gate, last-good copy (PR #10, BR-01/BR-03/BR-04/BR-13);
P3 staged restore with automatic rollback (PR #13, BR-15/BR-27);
P5 media portability mechanism (PR #14, BR-07, default Database Only);
P7+P10 seed-swap validation order, seed versioning, refusal-path close
guards (PR #15, BR-12/BR-22/BR-23/BR-24) + P4 `.sbk` spec
(`docs/specs/backup-p4-sbk.md`, spec only).
Still open: P4 build (needs D6 + KDF decisions — Glenn's); P6, P8, P9,
P11 (see the audit report for plan scopes).

### Multimedia lens audit (vs `feea689`) — 0 blockers / 10 majors / 19 minors

Consolidated report:
`~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/multimedia-audit-2026-12-05.md`
(1,348 lines). Verdict: **NOT RECONCILED — no green light.**
Sharpest: M-01 any lifecycle stop aborts recording and deletes the
partial clip; M-02 ASR feed is MIC + 32 kbps AAC, not Pack 6's
VOICE_RECOGNITION PCM (blocking precondition for any whisper.cpp
migration); M-03 45 s STT budget vs 60 s maximum turn. No build PRs
from this audit yet; M-02 gates the whisper.cpp migration.

### Backup posture — MemoirForge is the program model

Most complete `allowBackup` setup in the program:

- `android/app/src/main/AndroidManifest.xml:17` —
  `android:allowBackup="false"`.
- `android/app/src/main/res/xml/data_extraction_rules.xml` — excludes
  everything in BOTH `<cloud-backup>` and `<device-transfer>` (root, file,
  database, sharedpref, external, device_root, device_file,
  device_database, device_sharedpref). The only repo that does this;
  LexiForge / IndiOSINT / HuntingDog set `allowBackup="false"` with no
  rules file, and `allowBackup="false"` does NOT stop device-to-device
  transfer on API 31+ (verified vs Google's docs).

## Key open decisions for Glenn (none decided as of 6 Dec 2026)

- **Doc-publishing audit:** D1 Markdown-only vs PDF/EPUB/DOCX fan-out;
  D8 KDP/Ingram print-on-demand scope vs reference-only; EX-02/R-05 fix
  shape (exempt export from the orb gate vs disable the export button).
- **Multimedia D8:** whisper.cpp vs stay platform STT.
- **Backup audit:** D6 binary backup adopt-or-not; KDF choice (Bouncy
  Castle Argon2id vs zero-dependency PBKDF2-600k); backup scope
  (Database Only vs Full + Media — P5 toggle defaults to Database Only);
  migration-chain shape.
- **Masterbook closeout (6 Dec 2026):** QA D15 decided — adopt the v1.2
  M15 fields verbatim, one JSON file per run at
  `docs/qa/runs/<date>_<sha>.json`, status `pass | fail | flaky |
  quarantined`. Implemented in PR #9 (emitter `scripts/qa-record-run.py`).
  See `docs/decisions/masterbook-closeout-2026-12-06.md`.

## Specced for laptop / device (not built from this VM)

- GGUF device checks D1–D6 (`docs/specs/gguf-shared-store-device-checks.md`):
  grant persistence, real fd load + generation on Moto G, migration,
  real download, grant loss, suggester on Moto G.
- whisper.cpp JNI build (`docs/specs/whisper-cpp-laptop-build.md`):
  NDK 27.0.12077973, Q5_1 models, n_threads=2, abort_callback, SHA-256
  guard — plus the D8 decision above.
- Backup P4 `.sbk` build (`docs/specs/backup-p4-sbk.md`) — after D6 + KDF.
- One-line CI workflow addition documented in PR #8's body (token on this
  VM cannot touch `.github/workflows/*` — needs Glenn's browser/laptop).

## Masterbook buildout status

Closed 6 Dec 2026: 60 sets, 13 repos, zero book-sized Matrix gaps left.
All three MemoirForge handbooks are merged (#1–#3) and the knowledge-base
closeout is merged (#4). Glenn leads code builds from here.
