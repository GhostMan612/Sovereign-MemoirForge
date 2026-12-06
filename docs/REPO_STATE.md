# Sovereign-MemoirForge — repo state snapshot (6 Dec 2026)

Generated from LIVE state (GitHub API + local clone), 6 Dec 2026. Not from
memory. Glenn is sole merge authority; all PRs below are DRAFTS.

## Head

- Repo: `GhostMan612/Sovereign-MemoirForge` (public)
- Default branch: `main`
- Main SHA (verified live via `gh api`, matches local clone):
  `feea689610ecf6184dfb808412d814c6e8e8ea64`
  — "fix(wo-006): close deep-audit P2/P3 findings"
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

## Main history (recent)

| SHA | Subject |
| --- | --- |
| `feea689` | fix(wo-006): close deep-audit P2/P3 findings |
| `d73a788` | feat(assets): integrate v0.1.0 visual and micro-SFX bundle |
| `3a2c1a2` | fix(wo-005b): close audit P1/P2 findings and strengthen CI gate |
| `82cd7dd` | feat(wo-004): add manuscript workbench, gap radar, and pseudonym export |
| `9d2c3ba` | feat(wo-003): add resident GGUF engine with KV prefix cache |
| `72b07d9` | feat: deliver WO-002 private voice orb and Moto G hardware gate |

- **WO-004 complete** — manuscript workbench: chapter create/reorder/edit,
  era-ranged scene polishing against immutable linked utterances with
  original-audio playback, cast-and-places dossier with mention counts,
  contradiction/open-loop radar with jump-to-utterance and Grill Me seeding,
  deterministic LexiForge prose coach, SAF Markdown exporter
  (`MemoirExporter.kt` — a pure renderer returning a String; SAF write +
  atomicity live in the caller).
- **WO-005 remediation in flight** — tracked in `docs/WO-005_REMEDIATION.md`;
  WO-005b closed audit P1/P2 findings (native cancellation epoch, resident
  GGUF SHA-256 verify on startup, unload under memory pressure, debug-only
  native logging, llama.cpp pinned by full commit SHA, 16 KB ELF
  verification in CI, 11 regression tests).
- **WO-006 closed on main** (`feea689`) — the doc-publishing audit's P2
  (atomic SAF write) and P3 (orb-gate exemption) are closed.
- **205 JVM tests** (per the `d73a788` / `3a2c1a2` commit messages; clean
  lint, 16 KB ELF checks, Moto G device smoke at assets integration).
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
  the Multimedia book are the dictation migration spec.

## Open PRs (3 — all DRAFT, all MERGEABLE, verified live 6 Dec 2026)

| # | Title | Branch | Head | Created |
| --- | --- | --- | --- | --- |
| 1 | docs(handbooks): add Offline Document Publishing 10-Pack Masterbook | `docs/handbooks-offline-document-publishing-10pack-2026-12-04` | `b51b162a7cfeefb71aa1805dff3c88c17b34df16` | 2026-12-05T10:31:20Z |
| 2 | docs(handbooks): add Multimedia / MediaStore / FFmpeg / Whisper 10-Pack Masterbook | `docs/handbooks-multimedia-mediastore-ffmpeg-whisper-10pack-2026-12-04` | `6b835f35b4d96edc40ff3747da23bd811cf57532` | 2026-12-05T17:36:36Z |
| 3 | docs(handbooks): add Offline Backup / Restore / Encrypted Portability 10-Pack Masterbook | `docs/handbooks-offline-backup-restore-10pack-2026-12-05` | `13f6c6475dbf394f248b9da2b67809304875d22c` | 2026-12-05T18:58:58Z |

All three are handbook draft PRs; no code PRs open. No standalone open
issues (`open_issues_count` is 3, which is exactly these 3 PRs).

## Live catches (from the 5 Dec 2026 handbook-lens audits)

All audits are NOT RECONCILED, no green light. Reports live under
`~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/` (not in this
repo). Nothing built or merged from them — Glenn's call.

### Offline Document Publishing lens audit (vs `d73a788`) — DONE

3 blockers, 15 majors, 8 minors (26 total). Report:
`offline-doc-publishing-audit-2026-12-05.md` (798 lines). Headlines:

- R-05 (major) exports requested while the voice orb is busy were silently
  discarded (`MemoirViewModel.kt:78-82`) — **CLOSED on main by WO-006
  (`feea689`)**.
- R-04 (major) SAF write non-atomic (direct `openOutputStream`, mode
  `"w"` truncates the previous good export) — **CLOSED on main by WO-006**.
- R-06 (major) mid-write failure leaves a partial file, user never told.
- R-01/R-02/R-03 (blockers): no canonical AST (opaque Markdown strings),
  no PDF exporter or page model, no book identity (no author, language,
  ISBN, stable UUID).
- R-16/R-17 (majors): no golden-manuscript fixture; pseudonym non-leakage
  pinned by a single `assertFalse(contains("John Doe"))`.
- R-18 (major): no `integrity_check`/SHA-256-manifest gate for the shipped
  seed DB.
- R-26 (minor): WO-005 remediation doc claims zero `.webp`/`.ogg`
  manifest refs, but main has 11 (assets commit re-expanded it).
- Verified clean: WO-005 P2-11 and P2-13 present; CI has no branch gap.

### Offline Backup / Restore lens audit (vs `feea689`) — DONE

2 blockers, 14 majors, 11 minors (27 total). Report:
`backup-restore-audit-2026-12-05.md` (836 lines, 72,930 B). Headlines:

- BR-01 (blocker) no binary backup / no restore at all — lossy Markdown
  export is the only way out; uninstall/device loss is total unrecoverable
  loss of memoir and audio.
- BR-02 (blocker) restore cannot quiesce or re-initialise — one-way
  `MemoirApplication` singleton, no `closeStudio()`/`MemoirStudio.close()`,
  no process-restart mechanism.
- BR-03 no integrity check on `memoir.db` open and no rollback copy (the
  rebuildable seed DB gets `quick_check`, the irreplaceable user DB does
  not).
- BR-07 audio unrecoverable/unportable — `audio_path` stores absolute
  canonical paths.
- BR-11 no migration mechanism (refusal built, no upcaster chain — first
  schema bump is a brick wall).
- BR-12 seed swap validates AFTER replacing the live file.
- BR-16 no Pack 9 CI suite / golden fixture; book correction — an empty v1
  DB measures 98,304 B, so the book's "< 50 KB fixtures" claim fails here.
- Verified clean: future-version refusal correctly ordered/tested/surfaced
  (`MemoirDatabase.kt:16`, `require(version <= 1)`); device-to-device
  transfer genuinely blocked (the handbook's hole does not apply here —
  see below); no destructive migration; no raw copy of an open WAL DB;
  VACUUM INTO available in principle (bundled SQLite 3.46); all six Pack 9
  gates JVM-runnable with no device leg.

### Multimedia lens audit (vs `feea689`) — DISPATCHED, PENDING

Full adversarial deep-audit restarted 5 Dec 2026 with the Multimedia lens
(fresh read-only tracks, never re-audit closed items). No verdict or report
as of 6 Dec 2026 — do not cite it as done.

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
  D2 adopt Pack 9 atomic `.tmp` + verify + rename for the SAF caller
  (note: WO-006 closed the audit's P2 atomic-write finding on main — the
  D2 decision framing predates that closure); D8 KDP/Ingram
  print-on-demand scope vs reference-only; EX-02/R-05 fix shape (exempt
  export from the orb gate vs disable the export button — also closed by
  WO-006). Suggested plan order: P1 (golden fixture) → P3 → P5 → P4 →
  (D2) P2 → (D1) P6 → P7/P8/P9 → (D8) P10.
- **Multimedia D8** (label collides with the doc-audit D8 above):
  whisper.cpp or stay platform STT.
- **Backup audit:** D6 binary backup (adopt the book's Prompt 1 or keep
  Markdown-only); KDF choice (Bouncy Castle Argon2id vs zero-dependency
  PBKDF2-600k); restore re-init shape; backup scope (Database Only vs
  Full + Media); migration-chain shape; golden-fixture size; appendix
  default. Suggested plan order: P0 (quiesce) → P1 (export) → P2
  (integrity) → P3 (restore) → P4 (`.sbk`) → P5 (media) → P6
  (migration/CI).
- **Masterbook closeout (6 Dec 2026):** QA D15 most relevant here — adopt
  the v1.2 M15 fields verbatim, one JSON file per run at
  `docs/qa/runs/<date>_<sha>.json`, status `pass | fail | flaky |
  quarantined`. See `docs/decisions/masterbook-closeout-2026-12-06.md`.

## Masterbook buildout status

Closed 6 Dec 2026: 60 sets, 13 repos, zero book-sized Matrix gaps left.
No repo-specific audit reports landed for MemoirForge in Wave 5.
Glenn leads code builds from here.
