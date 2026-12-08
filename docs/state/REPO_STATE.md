# Sovereign-MemoirForge — repo state snapshot (6 Dec 2026, after round-2 reconciliation closeout)

Generated from LIVE state (GitHub API + local clone), 6 Dec 2026. Not from
memory. Replaces the `8540193` snapshot merged in PR #18, which is stale
(wrong main SHA, wrong test count 307 → 405, and a round-1-only open-PRs
list — see the round-2 history below).

## Head

- Repo: `GhostMan612/Sovereign-MemoirForge` (public)
- Default branch: `main`
- Main SHA (verified live via `gh api`, matches local clone):
  `3b7da70` — "fix(multimedia-p9): epoch assertion hardening + busy-gate
  and delete edges (M-10, m-16, m-18) (#30)"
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

### Round 2 — 6–7 Dec 2026 reconciliation closeout, 11 merges

Main moved `13e67e9` → `3b7da70` across eleven squash merges, all
green-head + MERGEABLE/CLEAN, all branches pruned after confirming each
merge commit. Full per-PR record (heads, merge commits, CI runs) is in the
table below; the round-1 record is in
`~/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md`.

| PR | Subject | Head | Merge commit | CI runs (verify, both pass) |
| --- | --- | --- | --- | --- |
| #22 | multimedia(P8): extract ExportWriter + busy-gate seam for the export write path (M-09) | `c1be1ad` | `29de694` | 47723294970, 47723316787 |
| #26 | multimedia(P6): assert the <500 ms abort SLA on-device (M-06) | `da4ead9` | `ed6f39e` | 47723655510, 47723682424 |
| #21 | multimedia(P10): model-import disk pre-flight (m-09), SoundPool load gate (m-11), FFmpeg LGPL rule (m-13), prose-coach pin (m-17), build-tools 35.0.0 + Kover (m-19), at-rest encryption spec (M-05) | `f19d56c` | `9d39476` | 47723896196, 47723901781 |
| #27 | spec: complete P3 orb-gate + P6–P11 build-ready specs (doc-publishing, no code) | `70504d9` (rebased via API) | `5c3560c` | 47725540755, 47725545073 |
| #24 | voice(M-01, M-03, m-14): keep interrupted clips, clip-scaled STT/TTS budgets | `c104738` | `16481cb` | 47725962474, 47725965715 |
| #20 | backup(P8): export-loss honesty — scope line, appendix consequence, uninstall warning (BR-06/BR-17/BR-19) + footer spec (BR-04) | `1332127` | `b87def2` | 47727570630, 47727577010 |
| #25 | backup(P9): pending-clip recovery queue, orphan sweep, damaged clips, end-session gate, draft sidecar (BR-10/BR-20/BR-21) | `64445e0` | `ae15f57` | 47727627075, 47727635570 |
| #28 | backup(P11+P6): Pack 9 gate-3 WAL sidecar pin (BR-16/F8) + migration-chain spec (BR-11/BR-25) | `d4c8c46` | `b99ba14` | 47727651336, 47727656744 |
| #23 | fix(multimedia-p4): utterance/session deletion + shared vault-clip confinement (M-04, m-08, m-05) | `a4b1cce` | `987d91f` | 47728061921, 47728066366 |
| #29 | fix(multimedia-p7): onset gate + real-engine test seams (M-07, M-08, m-01, m-02, m-06, m-15) | `0f0e342` | `c7ead7b` | 47730592857, 47730600313 |
| #30 | fix(multimedia-p9): epoch assertion hardening + busy-gate and delete edges (M-10, m-16, m-18) | `af66d5f` | `3b7da70` | 47732522805, 47732526968 |

Between the rounds, PR #19 (GGUF catalog default) merged as `13e67e9`:
"gguf(catalog): make Qwen3.5-0.8B (bartowski) the default model".

### Round 1 — 6 Dec 2026 reconciliation, 18 merges

Main moved `feea689` → `8540193` (PRs #1–#17 plus this snapshot's
predecessor, PR #18).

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
  scoped in that commit. **Correction to the previous snapshot (still
  applies):** WO-006 did NOT close the doc-publishing audit's atomic SAF
  write (R-04) or the orb-gate exemption (R-05/EX-02). Verified in code at
  `feea689`: SAF write was still a direct `resolver.openOutputStream(uri)`
  with no `.tmp` staging/verify/rename/fsync, and export still dropped
  when the orb was busy (only a busy hint was added). R-04 is now closed
  by PR #11 (atomic SAF export, Pack 9 `.tmp`+verify+rename). R-05/EX-02
  is still open — both fix shapes are specced in PR #27
  (`docs/specs/doc-publishing-p3-orb-gate.md`) and the choice is Glenn's.
- **405 JVM tests, 0 failures, 0 ignored** — read from the CI artifact of
  run 47732526968 (verify, head `af66d5f`, PR #30 — the content of main's
  last merge), `reports/tests/testDebugUnitTest/index.html` (100%
  successful, 12.402 s). The old "307 JVM tests" figure (PR #18 snapshot,
  from run 47694074252) is superseded; round 2 added 98 tests.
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
  `docs/specs/gguf-shared-store-device-checks.md` (D1–D14) — not verified
  from this VM. PR #19 (`13e67e9`) made Qwen3.5-0.8B the catalog default.
  Root re-point PR #40 (`1e88c90`, Glenn's 21:42 CST call) was REVERTED
  by PR #41 (revert + reverse migration) after Glenn reversed the call
  the same evening (22:13 CST, keep Documents) — the canonical parent is
  Documents again, and installs that adopted the root folder in the PR #40
  window are migrated back by the app (copy + SHA-256 verify + delete, D7).
  Hardened status quo (Glenn's decision 1, 7 Dec 2026) and deletion guard
  (decision 3, lease/refcount in `models.json`, 30-day stale lease) merged
  as PR #42 (`798e097`): D9 convergence hint, D10 rename-resilient
  resolution by stored document ID, D11 grant recovery on startup, D12
  single-writer convention + rescan-rebuild, D13 lease guard with
  only-copy confirmation; device legs T1/T2/T7 are Moto G work, specced in
  the device-checks doc. Missing-model scan (D14, Glenn's call 7 Dec 2026)
  follows in the next GGUF PR: the Models screen lists catalog models
  absent from the shared folder (or with a wrong size/hash) with fit info
  and a Download button per model, the recommendation highlighted when
  missing, and the D6 free-space gate (2× the model size, spec value)
  blocking a download below the gate with a message naming the space
  needed and available.
  The shared cross-repo GGUF spec (`~/workspace/shared-gguf-store/SPEC.md`,
  outside this repo) now names the real publisher file
  `Qwen_Qwen3.5-0.8B-Q4_K_M.gguf` (lines 27/41/43) — the lowercase name
  flagged in PR #19's body matches no publisher and no longer appears
  anywhere in that spec, so that flag is closed from this repo's side.

## Open PRs (0) / open issues (0)

No open PRs and no open issues, verified live 6 Dec 2026
(`open_issues_count` 0). All reconciliation PRs (#1–#30) are merged; the
full per-PR record (heads, merge commits, CI runs) is in the round-1
reconciliation report at
`~/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md`
and in the round-2 table above.

## Audit status (6 Dec 2026)

All three handbook-lens audits are NOT RECONCILED, no green light.
Reports live under `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/`
(not in this repo). The remainders are decision-gated, not code gaps.

### Offline Document Publishing lens audit (vs `d73a788`) — 3 blockers / 15 majors / 8 minors

Report: `offline-doc-publishing-audit-2026-12-05.md` (798 lines).
Merged in round 1: P1+P5 golden fixture / structural contract /
non-leakage / export-correctness (PR #6, R-16/R-17/R-24/R-19/R-21/R-23/R-26);
P4 ETL integrity gate + seed manifest (PR #8, R-18/R-25);
P2+P12 atomic SAF export + streaming export (PR #11, R-04/R-06/R-20);
P3 orb-gate shapes + P6–P11 stubs as spec only (PR #12).
Merged in round 2: P3/P6–P11 completed as build-ready specs only
(PR #27, `docs/specs/doc-publishing-p*.md`, no code).
Still open: P3 build (EX-02 shape is Glenn's decision); P6–P11
implementation (D1/D8-gated); the blockers R-01/R-02/R-03 (no canonical
AST, no PDF exporter/page model, no book identity) are untouched, and
R-01/R-02/R-03/R-07–R-15/R-22 still open awaiting decisions.

### Offline Backup / Restore lens audit (vs `feea689`) — 2 blockers / 14 majors / 11 minors

Report: `backup-restore-audit-2026-12-05.md` (836 lines).
Merged in round 1: P0 quiesce (PR #5, BR-02); P1+P2 binary backup
export, manifest, integrity gate, last-good copy (PR #10,
BR-01/BR-03/BR-04/BR-13); P3 staged restore with automatic rollback
(PR #13, BR-15/BR-27); P5 media portability mechanism (PR #14, BR-07,
default Database Only); P7+P10 seed-swap validation order, seed
versioning, refusal-path close guards (PR #15, BR-12/BR-22/BR-23/BR-24)
+ P4 `.sbk` spec (`docs/specs/backup-p4-sbk.md`, spec only).
Merged in round 2: P8 export-loss honesty (PR #20, BR-06/BR-17/BR-19)
+ footer spec (BR-04, `docs/specs/markdown-export-footer.md`); P9
pending-clip recovery queue, orphan sweep, damaged clips, end-session
gate, draft sidecar (PR #25, BR-10/BR-20/BR-21); P11+P6 Pack 9 gate-3
WAL sidecar pin (PR #28, BR-16/F8) + migration-chain spec (BR-11/BR-25,
`docs/specs/migration-chain.md`).
Still open: P4 build (needs D6 + KDF decisions — Glenn's); P6 build
(spec only); footer format + appendix default (specced only);
BR-18/EX-02 still open.

### Multimedia lens audit (vs `feea689`) — 0 blockers / 10 majors / 19 minors

Consolidated report:
`~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/multimedia-audit-2026-12-05.md`
(1,348 lines). Verdict: **NOT RECONCILED — no green light.**
Sharpest at audit time: M-01 any lifecycle stop aborts recording and
deletes the partial clip; M-02 ASR feed is MIC + 32 kbps AAC, not Pack 6's
VOICE_RECOGNITION PCM (blocking precondition for any whisper.cpp
migration); M-03 45 s STT budget vs 60 s maximum turn.
Round 2 fixed 8 of 10 majors — M-01 + M-03 (PR #24), M-04 (PR #23),
M-06 (PR #26), M-07 + M-08 (PR #29), M-09 (PR #22), M-10 (PR #30) —
and 15 of 19 minors — m-01, m-02, m-06, m-15 (PR #29), m-04 (PR #22),
m-05, m-08 (PR #23), m-09, m-11, m-13, m-17, m-19 (PR #21), m-14
(PR #24), m-16, m-18 (PR #30).
Still open: M-02 (MIC vs VOICE_RECOGNITION — Glenn's call, needs a
device A/B); M-05 (encryption shape — Glenn's, specced in
`docs/specs/at-rest-encryption.md`); m-03 (pre-roll — sequences after
the M-02 PCM option); m-07 (silence trim — migration-readiness, becomes
a blocker for whisper.cpp); m-10 (photo-readiness checklist, gated on
R-08/R-14); m-12 (FGS permissions — Glenn's foreground-service call).
The device legs (Moto G checks) and workflow legs (ffmpeg CI step,
Kover artifact upload, `connectedDebugAndroidTest` CI step) are specced
in the round-2 PR bodies, not built from this VM.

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
- **Multimedia audit, round-2 remainders:** M-02 MIC vs
  VOICE_RECOGNITION; M-05 encryption shape; m-09 disk rule 2× vs 1.5×
  (2× implemented in PR #21 as the audit's recommendation, flagged
  Glenn-adjustable); m-12 / foreground-service question.
- **Doc-publishing specs, round-2 remainders:** font pick (P10 —
  Source Serif 4 + Source Sans 3 recommended in
  `docs/specs/doc-publishing-p10-book-identity.md`); P10 Half A / Half B
  split confirmation; P11 DPI block floor 150 (recommended in
  `docs/specs/doc-publishing-p11-figure-support.md`).
- **Masterbook closeout (6 Dec 2026):** QA D15 decided — adopt the v1.2
  M15 fields verbatim, one JSON file per run at
  `docs/qa/runs/<date>_<sha>.json`, status `pass | fail | flaky |
  quarantined`. Implemented in PR #9 (emitter `scripts/qa-record-run.py`).
  See `docs/decisions/masterbook-closeout-2026-12-06.md`.

## Specced for laptop / device (not built from this VM)

- GGUF device checks D1–D14 (`docs/specs/gguf-shared-store-device-checks.md`):
  grant persistence, real fd load + generation on Moto G, migration,
  real download, grant loss, suggester on Moto G, legacy root-folder
  migration back to Documents, convergence hint (T1), rename resilience
  (T7), grant recovery after data-clear (T2), rescan-rebuild, deletion
  guard (D13), missing-model scan + free-space gate (D14).
- whisper.cpp JNI build (`docs/specs/whisper-cpp-laptop-build.md`):
  NDK 27.0.12077973, Q5_1 models, n_threads=2, abort_callback, SHA-256
  guard — plus the D8 decision above.
- Backup P4 `.sbk` build (`docs/specs/backup-p4-sbk.md`) — after D6 + KDF.
- Migration-chain build (`docs/specs/migration-chain.md`, PR #28) and
  Markdown export footer + appendix default
  (`docs/specs/markdown-export-footer.md`, PR #20) — spec only.
- Doc-publishing P3/P6–P11 builds (`docs/specs/doc-publishing-p*.md`,
  PR #27) — spec only, D1/D8/EX-02-gated.
- Multimedia device legs (Moto G checks) and workflow legs (ffmpeg CI
  step, Kover artifact upload, `connectedDebugAndroidTest` CI step) —
  specced in the round-2 PR bodies.
- At-rest encryption (`docs/specs/at-rest-encryption.md`, PR #21) — M-05
  spec, shape is Glenn's call.
- One-line CI workflow addition documented in PR #8's body (token on this
  VM cannot touch `.github/workflows/*` — needs Glenn's browser/laptop).

## Housekeeping

- The five stale remote `wo-00x` branches (`feat/wo-002` … `feat/wo-006`)
  were verified fully merged and deleted in round 2; no `wo-00*` remote
  branch remains.
- `~/workspace/sovereign-memoirforge-wt-pr3` is still left mid-rebase from
  round 1 (detached HEAD) — do not run git commands inside it; cleanup is
  a parent/Glenn-side job.
- Round-2 subagent worktrees left in place: `r2-a` … `r2-e`
  (`~/workspace/sovereign-memoirforge-r2-a` … `-r2-e`). No
  `r2b-rebase-scratch` worktree directory exists on this VM.
- This snapshot's own worktree is
  `~/workspace/sovereign-memoirforge-r2-state`
  (branch `docs/repo-state-refresh-r2-2026-12-06`).

## Masterbook buildout status

Closed 6 Dec 2026: 60 sets, 13 repos, zero book-sized Matrix gaps left.
All three MemoirForge handbooks are merged (#1–#3) and the knowledge-base
closeout is merged (#4). Glenn leads code builds from here.
