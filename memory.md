# memory.md — Sovereign-MemoirForge

Where the durable record lives and what it says. Read after
`intent.md`. This file POINTS at the record; it does not duplicate
it. If a claim here and a record below disagree, the record wins —
and the disagreement itself is worth flagging.

## Where the record lives

| Record | Location | Status at time of writing (8 Dec 2026 ~02:55 CST) |
|---|---|---|
| Repo state snapshot | `docs/REPO_STATE.md` | **Current** (refreshed 8 Dec by PR #58, then updated through WO-007/WO-008). It corrects m-04 to still-open and no longer describes the `3b7da70` snapshot; re-read it for the live head and test count instead of quoting one from this file. |
| State handoff | `docs/state/` | **NOT ON MAIN.** Draft PR #45 was closed as a superseded snapshot on 8 Dec 2026; the durable record lives in `docs/REPO_STATE.md`, `docs/specs/`, and the audits. |
| Decisions + build-ready specs | `docs/specs/` (17 files) | Current. This is where the real decisions live. |
| Reconciliation ledger | `~/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md` (outside the repo) | Rounds 1–2, complete per-PR record (heads, merge commits, CI runs). |
| R-1 re-verification (8 Dec ~02:40 CST) | `~/workspace/sovereign-memoirforge-docs/r1-2026-12-08/` (outside the repo) | Three lens reports re-checking all 82 audit findings against live main `c62a109`. |
| QA run records | `docs/qa/runs/` (QA D15, decided) | One JSON per run at `docs/qa/runs/<date>_<sha>.json`. |
| Closeout decisions | `docs/decisions/masterbook-closeout-2026-12-06.md` | QA D15, GGUF canonical path, and the other 6 Dec closeout decisions. |
| Work orders + remediation | `docs/WO-001.md`, `docs/WORK_ORDERS.md`, `docs/WO-005_REMEDIATION.md`, `docs/WO-006_REMEDIATION.md`, `docs/AUDIT_REPORT_WO005.md`, `docs/AUDIT_REPORT_DEEP.md` | On main. WO-004 complete; WO-005B and WO-006 closed. |
| Handbooks | `docs/handbooks/` | Placed masterbook PDFs with README fit sections (PRs #1–#3, #32–#39, #46–#48). |

## What the record says — history that matters

- **Tags:** `v0.1.0-alpha`, `v0.2.0-alpha`; run `git tag` for the current set (the next release is cut from current main).
- **Round 1 reconciliation (6 Dec):** main `feea689` → `8540193`,
  18 squash merges (handbook 10-packs, audit fixes, GGUF shared
  store PR #17, QA D15 PR #9, whisper.cpp laptop spec PR #7).
  One main breakage fixed in flight (PR #16: `MemoirExporter`
  `Appendable` widening). Lesson recorded: rebase onto current main
  before merging when main moved under overlapping files — squash
  merges combine textually clean but semantically wrong.
- **Round 2 reconciliation (6–7 Dec):** main `13e67e9` → `3b7da70`,
  11 squash merges (multimedia P4/P6–P10, backup P8/P9/P11+P6,
  doc-publishing P3/P6–P11 specs). The closeout snapshot PR #31
  (`b5654cc`) is the record written between rounds, not part of the
  round-2 merge count. 405 JVM tests, 0 failures, at that closeout (CI
  artifact). GGUF catalog default set to Qwen3.5-0.8B (bartowski) by PR #19.
- **Since round 2:** main `b5654cc` → `c62a109` via handbook
  placements (#32–#39, #46–#48), splash (#44), and GGUF work
  (#19, #40–#43). No doc-publishing, backup, or multimedia code
  changed in that window except GGUF-adjacent edits that do not
  touch the export path.
- **R-1 re-verification (8 Dec ~02:40 CST, base `c62a109`):**
  doc-publishing 11 fixed / 15 carried / 0 new (26 total);
  backup/restore 21 fixed / 6 carried / 2 new (27 original + 2);
  multimedia 21 fixed / 8 carried / 1 new (29 original + 1 docs).
  **All three audits remain NOT RECONCILED.**
- **Correction that overturned the brief:** WO-006 did NOT close
  the atomic SAF export write or the orb-gate exemption. R-04 was
  closed by PR #11; R-05 / EX-02 is still open. Do not repeat the
  old claim.
- **Correction on the ledger:** multimedia m-04 was never fixed
  (PR #22's own body says the exemption question is Glenn's call
  and untouched); m-19 is partial, not fixed (the `ffmpeg -version`
  CI step and Kover artifact upload are specced, not implemented —
  workflow-scope).

## What is open — the live edge (R-1, 8 Dec; WO-007/WO-008 applied)

- **Closed by WO-007/WO-008 (PR #59/#60):** the 12 prioritized findings of
  `docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md` — seed identity, turn
  atomicity, recovered-clip re-linking, failed-open recovery, interrupted
  restore, silent rollback, persistent backup feedback, safe model swap,
  D10 resolution, pseudonym first names, barge-in TTS self-recording,
  tab-switch clip preservation, and zero-INTERNET model acquisition.
  NEW-01 (backup UI), R-20 (streaming export) and m-03 (barge-in grace)
  are also fixed. The audit's remaining minor findings are in that report.
- **Blockers, all decision-gated:** R-01 (no canonical AST), R-02
  (no PDF exporter / page model), R-03 (no book identity) — the
  whole print fan-out, specs only, gated on D1/D8.
- **Safety defect:** R-05 / EX-02 — Markdown export silently dropped
  when the orb is busy (a busy hint is now shown, but the export is
  still discarded with no file and no retry). Fix shape is Glenn's
  call: exempt export vs disable the button.
- **Carried majors:** M-02 (MIC + 32 kbps AAC ASR feed, not Pack 6
  VOICE_RECOGNITION PCM — blocks any whisper.cpp migration), M-05
  (vault plaintext at rest), BR-07 (media portability mechanism
  built, not wired into any backup flow), BR-11 (no migration
  chain), BR-14 (no portable encryption `.sbk`), BR-16 gate 2
  (no golden v1→current fixture).
- **Small VM-fixable items:** NEW-02 (damaged-clip surfacing is
  unreachable at startup because the orphan sweep deletes zero-duration
  files before classification); m-07's VAD chunker has no consumer until
  the Whisper engine exists; the workflow-scope legs (ffmpeg CI step,
  Kover artifact upload, connectedDebugAndroidTest).

## Decisions still Glenn's — do not settle these here

D1 Markdown-only vs PDF/EPUB/DOCX fan-out (and sub-decisions:
text-only vs image-tables-first, author source, per-memoir vs
per-build UUID, font pick Source Serif 4 + Source Sans 3);
D8 KDP/Ingram print scope; EX-02 / R-05 / BR-18 orb-gate fix shape;
multimedia D8 whisper.cpp vs platform STT; M-02 MIC vs
VOICE_RECOGNITION vs raw PCM; M-05 at-rest encryption shape
(SQLCipher DB-first recommended); D6 binary backup adopt-or-not;
KDF (Bouncy Castle Argon2id vs zero-dep PBKDF2-600k); backup scope
(Database Only vs Full + Media — P5 defaults to Database Only);
migration-chain shape (hand-rolled vs Room); appendix default
(`includeAppendix` off vs on); Markdown footer hash now vs never;
m-09 disk rule 2× vs 1.5× (2× implemented as the audit's
recommendation); m-12 foreground-service question; golden-fixture
size (~100 KB); quiesce shape (in-process rebuild was implemented —
the choice itself is still Glenn's call).

## Decided — do not reopen

- **QA D15:** one JSON file per run at
  `docs/qa/runs/<date>_<sha>.json`; status pass | fail | flaky |
  quarantined.
- **GGUF canonical:** the shared GGUF folder for ALL Sovereign AI
  apps is `Documents/.Sovereign_GGUFs`
  (`/storage/emulated/0/Documents/.Sovereign_GGUFs`); folder name
  stays exactly `.Sovereign_GGUFs`. Root is out — the earlier
  root re-point was reversed and must never be re-proposed.
  Spec: `~/workspace/shared-gguf-store/SPEC.md` (outside the repo).
- **GGUF catalog default:** Qwen3.5-0.8B (bartowski), set by PR #19.
- **M-01 intent:** lifecycle stops keep the partial clip; user stops
  delete it and say so. BR-20's keep-vs-discard check was decided by
  M-01 in favour of keep.
- **LGPL rule:** the repo ships no FFmpeg; an LGPL build only with
  H.264 via MediaCodec; a GPL build requires a deliberate relicense
  to GPLv3, Glenn's call (enforced by a `ProjectContractTest` guard).

## How this file stays true

When main moves, when a PR merges, when a decision lands: update the
record first (`docs/REPO_STATE.md`, `docs/specs/`, `docs/qa/runs/`),
then update the pointers here. Never the reverse. A foundation file
that duplicates the record will drift from it within one merge; a
foundation file that points at it stays true as long as the record
is maintained.
