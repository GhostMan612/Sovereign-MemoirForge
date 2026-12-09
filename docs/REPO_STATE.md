# Sovereign-MemoirForge — repo state snapshot (8 Dec 2026, after R-1 re-verification closeout)

Generated from LIVE state (GitHub API + local clone), 8 Dec 2026. Not from
memory. Updated after the R-1 closeout for WO-007 (PR #59), WO-008 (PR #60),
and the WO-009 housekeeping pass — the head SHA below is the last verified one,
so re-read the remote rather than quoting this file. It replaces the `3b7da70`
snapshot merged in PR #31 (round-2 closeout), which was wrong on main SHA,
test count, open PRs, and one audit claim (see the m-04 correction below).
`README.md` is pointer-style now and no longer quotes a stale head.

## Head

- Repo: `GhostMan612/Sovereign-MemoirForge` (public)
- Default branch: `main`
- Main SHA (verified live via `gh api`, matches local clone):
  `ea929c7` — "fix(wo-008): stop barge-in TTS self-recording, keep clips on
  tab switch, drop in-app downloader (#60)", merged 2026-12-08. WO-007
  (`e791bff`, PR #59) precedes it.
- Tags: `v0.2.0-alpha` (at `feea689`), `v0.1.0-alpha` (at `3a2c1a2`);
  `v0.3.0-alpha` is cut from current main after WO-009.
- Local clone: this checkout, clean, on main at the same SHA before the
  WO-009 branch was cut.
- Root foundation (PR #50): `soul.md`, `intent.md`, `memory.md`, `brain.md`,
  `AGENTS.md` at the repo root — read order soul → intent → memory →
  brain, per `AGENTS.md`. `docs/state/` is NOT on main; draft PR #45 was
  closed as a superseded snapshot on 8 Dec 2026.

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

### Round 3 — 7–8 Dec 2026: handbooks, GGUF hardening, splash, R-1 fixes, REA, foundation

Main moved `3b7da70` → `ea929c7` across twenty-eight squash merges (PRs
#32–#60 except #45, which was closed), all green-head + MERGEABLE/CLEAN, all
branches pruned after confirming each merge commit. Full per-PR record
(heads, merge commits, CI runs) is in the table below; the round-1/round-2
record is in
`~/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md`.

| PR | Subject | Head | Merge commit | CI runs (verify, both success) |
| --- | --- | --- | --- | --- |
| #32 | docs(handbooks): Android Audio / Oboe / Whisper 10-Pack | `e930c53` | `eb117c0` | — |
| #33 | docs(handbooks): Android Background Work / FGS / Sensors & Thermal 10-Pack | `42539bf` | `49ea274` | — |
| #34 | docs(handbooks): Jetpack Compose 10-Pack | `c68e4a1` | `e298763` | — |
| #35 | docs(handbooks): SQL & SQLite Complete 10-Pack | `18017bf` | `97f3ffe` | — |
| #36 | docs(handbooks): Testing & QA Master 10-Pack (v1.2 Patched) | `77e63b5` | `5bdc59a` | — |
| #37 | docs(handbooks): Android Security Hardening 10-Pack | `7dad8d3` | `ecdc903` | — |
| #38 | docs(handbooks): On-Device AI & Local LLMs 10-Pack | `871b054` | `4e669af` | — |
| #39 | docs(handbooks): Android Gradle KTS / NDK / 16 KB 10-Pack | `b70aed4` | `b7471a4` | — |
| #40 | gguf(root): canonical shared folder is /storage/emulated/0/.Sovereign_GGUFs | `a5a2835` | `1e88c90` | — |
| #41 | gguf(documents): revert root re-point; migrate root folder back to Documents | `948bc16` | `fb61131` | — |
| #42 | gguf(hardened): D9–D13 hardened status quo + deletion guard | `cf9afe0` | `798e097` | 47935524940, 47935454677 |
| #43 | gguf(d14): missing-model scan + D6 free-space gate | `0db334d` | `0b6b696` | 47942017267, 47942007624 |
| #44 | splash: three-layer startup screens | `8b6f22e` | `0e862c0` | 47986068067, 47986027256 |
| #46 | docs(handbooks): OSS Licensing / SBOM v1.2 + README splash correction | `d3c7c0a` | `615576f` | 48001468425, 48001443850 |
| #47 | docs(handbooks): Kotlin & Android 10-pack | `85543c0` | `3277c89` | 48002966961, 48002948509 |
| #48 | docs(handbooks): Git & GitHub Actions CI-CD v1.1 | `804d5d1` | `c62a109` | 48005385125, 48005368765 |
| #49 | R-20: wire the live Markdown export to writeExportStreaming | `42067ed` | `3c0b0b5` | 48025875002, 48025802965 |
| #50 | docs(foundation): 4-file agent foundation + AGENTS.md read order | `230ae09` | `8b09f0b` | 48026149446, 48026079962 |
| #51 | ai(gguf): extend header metadata + FileType table to IQ/BF16/TQ (llama.cpp L-4/L-5) | `9459cef` | `11e5a79` | 48027868799, 48027785718 |
| #52 | voice(whisper): hand-rolled VAD chunker from Scribus SC-3 parameter sheet (m-07) | `3c35ae0` | `feee5dd` | 48030940237, 48030927336 |
| #53 | docs(specs): throwback / on-this-day behavioral spec (StoryPad SP-2, ideas-only) | `2a27164` | `b7805df` | 48029288068, 48029221362 |
| #54 | docs(specs): Markdown ZIP export behavioral spec (Palimpsest P-3b + DailyBeat DB-2) | `998eec7` | `c4704bd` | 48029526467, 48029505055 |
| #55 | NEW-01: wire binary backup/restore into Settings | `5e9fc32` | `e6bfff9` | 48029811978, 48029755030 |
| #56 | docs(specs): search snippets + unified scoped search behavioral spec (Palimpsest) | `61c361f` | `cc3d102` | 48029819408, 48029802942 |
| #57 | m-03: barge-in grace — start the recorder before the onset gate confirms | `0235a54` | `1bc546f` | 48037771347, 48037760362 |
| #58 | docs(state): REPO_STATE refresh — R-1 closeout | `2aea54b` | `7ae6bc9` | 48044415121 |
| #59 | fix(wo-007): integrity, privacy and seed-pipeline audit findings | `fd3befb` | `e791bff` | 48196078928, 48196035498 |
| #60 | fix(wo-008): barge-in capture hygiene, M-01 tab switch, zero-INTERNET acquisition | `1690d07` | `ea929c7` | 48210697437, 48210691688 |

(CI runs for the docs-only handbook placements #32–#41 were not re-pulled
for this snapshot; every PR in the table was verified merged with a merge
commit on main. CI runs shown are the pull_request + push `verify` runs on
each PR head, both `success`.)

- **14 handbook PDFs on main** (`docs/handbooks/`, verified by listing):
  Offline Document Publishing, Offline Backup/Restore, Multimedia /
  MediaStore / FFmpeg / Whisper, Android Audio / Oboe / Whisper, Android
  Background Work / FGS / Sensors & Thermal, Jetpack Compose, SQL &
  SQLite, Testing & QA v1.2, Android Security Hardening, On-Device AI &
  Local LLMs, Android Gradle KTS / NDK / 16 KB, OSS Licensing / SBOM
  v1.2, Kotlin & Android, Git & GitHub Actions CI-CD v1.1.
- **GGUF root re-point and reversal:** PR #40 (`1e88c90`, Glenn's 21:42
  CST call 6 Dec) moved the canonical parent to root; Glenn reversed the
  call the same evening (22:13 CST, keep Documents) and PR #41
  (`fb61131`) reverted it with a reverse migration — the canonical parent
  is Documents again, and installs that adopted the root folder in the
  PR #40 window are migrated back by the app (copy + SHA-256 verify +
  delete, D7). Hardened status quo (Glenn's decision 1, 7 Dec 2026) and
  deletion guard (decision 3, lease/refcount in `models.json`, 30-day
  stale lease) merged as PR #42 (`798e097`): D9 convergence hint, D10
  rename-resilient resolution by stored document ID, D11 grant recovery
  on startup, D12 single-writer convention + rescan-rebuild, D13 lease
  guard with only-copy confirmation. Missing-model scan (D14, Glenn's
  call 7 Dec 2026) merged as PR #43 (`0b6b696`): the Models screen lists
  catalog models absent from the shared folder (or with a wrong
  size/hash) with fit info and a Download button per model, the
  recommendation highlighted when missing, and the D6 free-space gate
  (2× the model size, spec value) blocking a download below the gate
  with a message naming the space needed and available.
- **Splash** (PR #44, `0e862c0`): three-layer startup screens, HuntingDog
  P6 pattern.
- **492 JVM tests, 0 failures, 0 skipped, 56 suites** at the WO-008
  close-out (`ea929c7`), verified locally and by the green CI run
  48210697437 (verify, PR #60 head `1690d07`). Cross-check: 468 `@Test`
  annotations at that head (executed count is higher because of one
  parameterised class). Progression: 405 (round 2) → 488 (PR #56) → 503
  (WO-007) → 492 (WO-008: the in-app downloader suite and the m-03 grace
  tests were deleted, the settle/navigation/URL tests added). Re-count from
  CI; do not quote any of these as current.

### Round 2 — 6–7 Dec 2026 reconciliation closeout, 11 merges

Main moved `13e67e9` → `3b7da70` across eleven squash merges, all
green-head + MERGEABLE/CLEAN, all branches pruned after confirming each
merge commit. Full per-PR record (heads, merge commits, CI runs) is in
the table below; the round-1 record is in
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
- **Assets v0.1.0 integrated** (`d73a788`): 32 files verified — 6
  backgrounds 768x1376 WebP, emblem 512x512, launcher foreground 432x432,
  mipmap icons per density, Play icon 512x512, feature graphic 1024x500,
  7 well-formed XMLs, 3 Ogg Vorbis SFX (24 kHz mono). Palette: obsidian
  `#121318`, espresso `#1B1917`, gold `#E2B466`, amber `#F29E38`,
  parchment `#F4EDE1`, ash `#A89F91`.
- **STT is platform SpeechRecognizer (API 33+), NOT whisper.cpp.**
  Verified in code 5 Dec 2026 and re-verified at R-1 (8 Dec, zero
  `whisper` hits in `android/app/src/main/kotlin`): onset monitor
  (`AndroidVoiceOnsetMonitor.kt`) is real AudioRecord 16 kHz mono PCM16,
  RMS 2200 gate, AEC attached — but source is `VOICE_COMMUNICATION`, not
  the book's `VOICE_RECOGNITION`. Zero MediaStore/Exif hits. Packs 6–7 of
  the Multimedia book are the dictation migration spec. A whisper.cpp JNI
  laptop-build spec is merged (`docs/specs/whisper-cpp-laptop-build.md`,
  PR #7); the whisper-vs-platform decision (Multimedia D8) is Glenn's.
  Round 3 added a hand-rolled VAD chunker (PR #52, `feee5dd`, from the
  Scribus SC-3 parameter sheet) — a trim step over decoded PCM, not a
  whisper.cpp build.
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
  The shared cross-repo GGUF spec (`~/workspace/shared-gguf-store/SPEC.md`,
  outside this repo) now names the real publisher file
  `Qwen_Qwen3.5-0.8B-Q4_K_M.gguf` (lines 27/41/43) — the lowercase name
  flagged in PR #19's body matches no publisher and no longer appears
  anywhere in that spec, so that flag is closed from this repo's side.
  Round 3 extended the header metadata + FileType table to IQ/BF16/TQ
  (PR #51, `11e5a79`, llama.cpp L-4/L-5). WO-008 removed the in-app model
  downloader while keeping zero `INTERNET`: the missing-model list opens the
  exact GGUF file URL in a browser and the file returns through the SAF import
  picker, so the D4/D14 download legs in
  `docs/specs/gguf-shared-store-device-checks.md` are superseded.

## Open PRs (0) / open issues (0)

- **PR #45** (`docs(state): VM state handoff snapshot 2026-12-07`) was
  **closed on 8 Dec 2026** as a superseded snapshot: it was based on 7 Dec
  main, duplicated `docs/REPO_STATE.md` and `docs/specs/`, and would have
  landed stale. Its branch `docs/state-2026-12-07` stays on the remote if
  the handoff is ever wanted deliberately.
- No open issues (verified live). All reconciliation PRs (#1–#44,
  #46–#60) are merged; the full per-PR record is in the round-1
  reconciliation report at
  `~/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md`
  and in the round-3 table above.

## Audit status (8 Dec 2026) — R-1 re-verification

All three handbook-lens audits are NOT RECONCILED, no green light.
R-1 reports (8 Dec 2026 ~02:40 CST, re-verified live against main
`c62a109`, reports under
`~/workspace/sovereign-memoirforge-docs/r1-2026-12-08/`): every finding
re-checked in code. The remainders are decision-gated, device-only, or
workflow-scope — plus three VM-fixable items that round 3 has since fixed
(R-20 via PR #49, NEW-01 via PR #55, m-03 grace via PR #57). WO-007/WO-008
then closed the 12 prioritized findings of the 8 Dec adversarial audit
(`docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md`).

### Offline Document Publishing lens audit (vs `d73a788`) — 3 blockers / 15 majors / 8 minors

Report: `offline-doc-publishing-audit-2026-12-05.md` (798 lines).
**R-1: 11 FIXED / 15 CARRIED / 0 NEW (26 total).**
Fixed: R-04, R-06, R-16, R-17, R-18, R-19, R-21, R-23, R-24, R-25, R-26
(PRs #6, #8, #11). Carried: R-01, R-02, R-03, R-05, R-07, R-08, R-09,
R-10, R-11, R-12, R-13, R-14, R-15, R-20, R-22.
- **Correction (R-20):** the ledger's "R-20 closed by PR #11" was
  overstated on the live path — PR #11 built `writeExportStreaming`
  but the only production caller (`MemoirViewModel.export`) still called
  `writeExport`, so a real export still held the full `String` + full
  `byte[]` in RAM. **Fixed for real by PR #49** (`3c0b0b5`), which wired
  the live export to `writeExportStreaming`. R-20 is now FIXED.
- Still open: P3 build (EX-02 shape is Glenn's decision); P6–P11
  implementation (D1/D8-gated); the blockers R-01/R-02/R-03 (no canonical
  AST, no PDF exporter/page model, no book identity) are untouched, and
  R-01/R-02/R-03/R-07–R-15/R-22 still open awaiting decisions. The
  Markdown export pipeline itself is solid — atomic staged SAF writes
  with SHA-256 verification, distinct render/write failure reporting,
  golden fixture, per-entity non-leakage coverage, ETL integrity gate.

### Offline Backup / Restore lens audit (vs `feea689`) — 2 blockers / 14 majors / 11 minors

Report: `backup-restore-audit-2026-12-05.md` (836 lines).
**R-1: 21 FIXED / 6 CARRIED / 2 NEW (29 total).**
Fixed: BR-01, BR-02, BR-03, BR-04, BR-05, BR-08, BR-09, BR-10, BR-12,
BR-13, BR-15, BR-17, BR-19, BR-20, BR-21, BR-22, BR-23, BR-24, BR-25,
BR-26, BR-27. Carried: BR-06, BR-07, BR-11, BR-14, BR-16, BR-18.
- **NEW-01 (major) — no UI entry point for binary backup/restore:**
  the mechanism was complete and tested but unreachable — no button,
  launcher, or Settings entry called `exportBackup()` /
  `restoreBackup()`, while the app's own copy told users to "take a
  binary backup regularly". **Fixed by PR #55** (`e6bfff9`), which wired
  binary backup/restore into Settings. NEW-01 is now FIXED.
- **NEW-02 (minor) — damaged-clip surfacing unreachable at startup:**
  `runSession()` runs `sweepOrphans()` before `scanPending()`, so
  duration-0 files are deleted by the sweep before `scanPending()` can
  classify them `Damaged` — `restoreDamagedClips()` never fires from
  startup. Still open; decision-gated on whether Glenn stands by M-01's
  silent-delete policy (then the Damaged path is dead code) or wants
  the keep-or-delete prompt (then the sweep must not delete first).
- Still open: P4 `.sbk` build (needs D6 + KDF decisions — Glenn's);
  P6 build (spec only); footer format + appendix default (specced only);
  BR-18/EX-02 still open; BR-07 media wiring (no production caller of
  `MediaBundle` — mechanism built, not wired into any backup flow);
  BR-16 gate 2 golden fixture (needs the fixture-size decision) and
  gate 6 (needs KDF); BR-02 quiesce shape — the implementation chose
  in-process studio rebuild, and that choice itself is Glenn's call.

### Multimedia lens audit (vs `feea689`) — 0 blockers / 10 majors / 19 minors

Consolidated report:
`~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/multimedia-audit-2026-12-05.md`
(1,348 lines). Verdict: **NOT RECONCILED — no green light.**
**R-1: 21 FIXED (8 majors + 13 minors) / 8 CARRIED (2 majors + 6 minors)
  / 1 NEW (docs).** Fixed majors: M-01, M-03, M-04, M-06, M-07, M-08,
M-09, M-10. Fixed minors: m-01, m-02, m-05, m-06, m-08, m-09, m-11,
m-13, m-14, m-15, m-16, m-17, m-18. Carried: M-02, M-05, m-03, m-04,
m-07, m-10, m-12, m-19 (partial).
- **Correction (N-01, docs) — m-04 was NEVER fixed:** the previous
  snapshot (and the round-2 ledger's minor count) wrongly listed m-04
  as fixed by PR #22. PR #22's own body states the exemption question
  "is Glenn's call and is untouched by this PR — the gate behaviour is
  preserved exactly", and the code confirms it: export is still
  orb-gated, `hasPendingExport` is still cleared before
  `model.export(...)`, and the busy hint names no export with no retry.
  **m-04 is still open, EX-02-gated — corrected here.** The round-2
  ledger's "15/19 minors fixed" is therefore 13/19; the second
  correction is m-19 (partial, not fixed — the `ffmpeg -version` CI
  step and Kover artifact upload are specced, not implemented, and
  zero `ffmpeg` hits exist in `ci.yml` / `scripts/` / `docs/`).
- **m-03 (barge-in grace) — FIXED in round 3 by PR #57** (`1bc546f`):
  the recorder now starts during hands-free readback and the grace clip
  is kept on barge-in / discarded if no voice follows. The full
  ring-buffer variant still waits on the M-02 PCM-capture option.
- Still open: M-02 (MIC vs VOICE_RECOGNITION — Glenn's call, needs a
  device A/B); M-05 (encryption shape — Glenn's, specced in
  `docs/specs/at-rest-encryption.md`); m-07 (silence trim / VAD
  chunking — the trim code itself landed as PR #52's hand-rolled VAD
  chunker, but it has no consumer until multimedia D8 lands, so it
  stays carried as a migration requirement); m-10 (photo-readiness
  checklist, gated on R-08/R-14); m-12 (FGS permissions — Glenn's
  foreground-service call); m-19 legs 1+3 (workflow-scope: `ffmpeg
  -version` CI step, Kover artifact upload — token cannot touch
  `.github/workflows/*`).
- The device legs (Moto G checks) and workflow legs (ffmpeg CI step,
  Kover artifact upload, `connectedDebugAndroidTest` CI step) are specced
  in the round-2/round-3 PR bodies, not built from this VM.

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

## Key open decisions for Glenn (none decided as of 8 Dec 2026)

- **Doc-publishing audit:** D1 Markdown-only vs PDF/EPUB/DOCX fan-out;
  D8 KDP/Ingram print-on-demand scope vs reference-only; EX-02/R-05 fix
  shape (exempt export from the orb gate vs disable the export button);
  m-04 / EX-02 (exempt export vs preserve-and-retry the pending
  export); UUID stability — D1 sub-decision (iii) per-memoir vs
  per-build UUID.
- **Multimedia D8:** whisper.cpp vs stay platform STT.
- **Backup audit:** D6 binary backup adopt-or-not; KDF choice (Bouncy
  Castle Argon2id vs zero-dep PBKDF2-600k); backup scope (Database Only
  vs Full + Media — P5 toggle defaults to Database Only); migration-chain
  shape; appendix default (`includeAppendix` off vs on); Markdown footer
  hash now vs never; golden-fixture size (~100 KB vs `page_size=1024` vs
  schema-subset); quiesce divergence — in-process studio rebuild vs
  Activity/process restart (implementation chose in-process; the choice
  itself is Glenn's call).
- **Multimedia audit, round-2/R-1 remainders:** M-02 MIC vs
  VOICE_RECOGNITION; M-05 encryption shape; m-09 disk rule 2× vs 1.5×
  (2× implemented in PR #21 as the audit's recommendation, flagged
  Glenn-adjustable); m-12 / foreground-service question; m-07
  (silence trim) as a migration requirement under D8.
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
- **GGUF catalog model — DECIDED, not open:** Qwen3.5-0.8B is the
  default catalog model (Glenn's call, 6 Dec 2026; PR #19). Qwen2.5-0.5B
  Instruct stays approved, not default.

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

## Device / laptop legs still owed (Moto G + laptop)

- **GGUF:** T1 convergence hint, T2 grant recovery after data-clear,
  T7 rename resilience, D13 deletion-guard behaviour, D14 missing-model
  scan + free-space gate — all on the Moto G
  (`docs/specs/gguf-shared-store-device-checks.md`).
- **whisper.cpp build** — laptop work, spec in
  `docs/specs/whisper-cpp-laptop-build.md` (no Android SDK/NDK on this
  VM); D8 decision first.
- **FGS / thermal:** m-12 foreground-service question (decide with
  M-01's screen-off half and the future `mediaProcessing` question);
  background-work / sensors & thermal device checks per the handbook
  pack placed in PR #33.
- **androidTest run:** the `androidTest` suite (voice device tests
  incl. `VoiceEnginesDeviceTest`, GGUF device tests) has never run on
  this VM (no device/emulator) and no `connectedDebugAndroidTest` CI
  step exists yet (workflow-scope).
- **Multimedia device legs:** rotate / lock-screen / answered-call
  mid-recording (M-01); real 60 s recognition timing (M-03); benchmark
  re-run under the new <500 ms assertion + first execution of the
  PowerShell smoke/benchmark scripts (M-06 — eye-reviewed only, no
  PowerShell on this VM); hands-free barge-in actually triggering on
  spoken audio (M-07); STT/TTS device tests generally.
- **Workflow legs (Glenn's browser/laptop):** `ffmpeg -version` CI step,
  Kover report artifact upload, `connectedDebugAndroidTest` CI step.

## Housekeeping

- The five stale remote `wo-00x` branches (`feat/wo-002` … `feat/wo-006`)
  were verified fully merged and deleted in round 2; no `wo-00*` remote
  branch remains.
- `~/workspace/sovereign-memoirforge-wt-pr3` is still left mid-rebase from
  round 1 (detached HEAD) — do not run git commands inside it; cleanup is
  a parent/Glenn-side job.
- Round-2 subagent worktrees left in place: `r2-a` … `r2-e`
  (`~/workspace/sovereign-memoirforge-r2-a` … `-r2-e`). Round-1 leftovers
  (`-whisper-spec-wt`, `-qa-d15-wt`) also remain. No `r2b-rebase-scratch`
  worktree directory exists on this VM.
- This snapshot's own branch is `docs/repo-state-refresh-r1-2026-12-08`
  (worktree: the main local clone, no separate worktree cut).

## Masterbook buildout status

Closed 6 Dec 2026: 60 sets, 13 repos, zero book-sized Matrix gaps left.
All three original MemoirForge handbooks are merged (#1–#3) and the
knowledge-base closeout is merged (#4); round 3 placed 11 more handbook
packs (#32–#39, #46–#48) for 14 PDFs on main. Glenn leads code builds
from here.
