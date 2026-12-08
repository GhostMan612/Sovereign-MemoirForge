# Sovereign-MemoirForge — VM state handoff snapshot (7 Dec 2026)

Frozen snapshot of VM-side state for the laptop agent (Tinsel) and future
reconciliation work. Placed 2026-12-08 04:26 UTC (7 Dec 2026 ~22:26 CST) as a single
draft PR from base main `0b6b696ed902d34538f2934906a58d82f3021d25` (verified live via `gh api` before
placement; 0 open PRs at placement time). **Draft only — do not merge on the
standing auto-merge order; this handoff is draft-only by Glenn's scope.**

This README is the live-state index. It lists every placed file with its
source path, size, and SHA-256, records the four triage decisions, and flags
what is stale or missing. The placed files themselves are historical
snapshots — read them as of their own dates, not as current state.

## Triage decisions

### 1. REPO_STATE — clone variant chosen (newest by content)

Four variants existed across 21 worktrees + the clone. Each was read and
compared by stated head SHA and content (hashes are SHA-256, first 12 shown):

- **CHOSEN: clone `2705b828fa6f`, 19,859 B** —
  `~/workspace/repos/Sovereign-MemoirForge/docs/REPO_STATE.md`. States head
  `3b7da70` (round-2 closeout, 405 tests). Verified a strict superset of the
  r2-state variant (same head, +18 lines of GGUF D9–D14 coverage).
- r2-state + place-* `c2ba9e08d15`, 18,385 B — same stated head `3b7da70`,
  subset of the clone variant.
- r2-a..e `3d65cb714ab1`, 11,996 B — states head `0d1ed99` (mid-round-2).
- wt-spec/p1/p3/p5/p7 `65736314091b`, 10,207 B — states head `feea689`
  (v0.2.0-alpha).

**STALENESS — read the placed file as history, not current state.** Its
stated head `3b7da70` is behind the live head at placement (`0b6b696`):
the snapshot predates the handbook placement wave (PRs #32–#39) and the GGUF
wave (root re-point #40 / revert #41, hardened status quo #42, D14 #43). Its
GGUF section is current through PR #42 (`798e097`) with D14 noted as
forthcoming — D14 has since merged as PR #43 (`0b6b696`). A fresh
REPO_STATE refresh is owed; this snapshot does not replace it.

### 2. MASTER_BLUEPRINT — clone variant chosen (superset)

Two variants: **CHOSEN clone `f699ebcb2241`, 6,259 B** (also in r2-c and
r2-state) vs worktree `68e4e1c64672`, 5,206 B (most worktrees). The clone
variant is the worktree text plus §6 "Media / FFmpeg licensing" (LGPL rule:
FFmpegKit must be the LGPL build with H.264 offloaded to MediaCodec, no
`--enable-gpl`; a GPL build would require relicensing MemoirForge to GPLv3,
which is Glenn's call; enforced by `ProjectContractTest`).

### 3. REA pass-2 collections — deduped, NOT placed

Two overlapping collections in `~/workspace/sovereign-memoirforge-docs/`:

- `rea-pass-2/` — 32 files, 496,744 B (flat `prefix-name` files)
- `rea-pass2/` — 53 files, 1,517,039 B (path-flattened names + tree listings)

Deduped by SHA-256: **15 files identical by content** (same upstream file
under two naming schemes, e.g. `scribus-Recorder.kt` ==
`scribus/app_src_main_java_dev_scribus_app_engine_Recorder.kt`),
**17 unique to `rea-pass-2/`**, **38 unique to `rea-pass2/`** — 70 unique
files total. Neither collection is placed: both are upstream **source copies**
(including GPL-licensed Memex and StoryPad code), and the REA guardrails
forbid GPL code in this MIT repo (ideas-only) — and `docs/state/` is a
document snapshot, not a code store. The collections stay at their local
paths. The REA **reports** (pass-1, pass-2, worker-returns, candidates-4-7,
rea-candidates) ARE placed under `docs/state/rea/` — those are the state
record.

### 4. GGUF push payloads — NOT placed

`~/workspace/memoirforge-gguf-push/` (PR #42 payloads) and
`~/workspace/memoirforge-d14-pr-body.md` (PR #43 body) are already-merged
history. Excluded.

## Excluded (with reason)

- `docs/handbooks/` (11 masterbook PDFs + README) — already placed on main;
  not re-placed.
- `assets-v0.1.0/` (32 files, docs hub) — binary assets already on main as
  `res/`; not state documents.
- `audit-2026-12-05/ci-evidence/` (106 files, ~54 MB incl. APKs) and
  `ci-evidence/run-47694074252/artifact.zip` (13.9 MB) and
  `~/workspace/memoirforge-ci/run5b/`, `run10b/` (74 junit HTML files) —
  generated CI artifacts; retained locally at their docs-hub paths.
- `~/workspace/memoirforge-scratch/`, `gen_memoir_golden.py`,
  `poll-memoir-ci.sh`, `sovereign-memoirforge-wt-pr3-*.md` — scratch scripts
  and worktree fragments, not state.
- `~/workspace/research_notes/` MemoirForge-pertinent notes (18 files) —
  shared cross-repo reference material; listed with hashes in
  `inventory-2026-12-07.md`, not copied (copying would fork them).
- `rea-pass-2/` + `rea-pass2/` code collections — see triage 3 above.

## Overlay note

`overlay/soul.md`, `intent.md`, `memory.md` are placed from
`~/workspace/repos/Sovereign-MemoirForge/persona_templates/` (hashes match
the inventory and the audit-wt spot-check). **`brain.md` was not found in any
worktree checked — it is missing**, not merely unplaced. (Compare Vision,
where the 4-file root protocol was placed as PR #47 with a `brain.md`.)

## No-decomp attestation

No decompiled code is in this snapshot. The only `jadx`/`apktool` mentions
are prose in the REA pass-2 decomp ledger, which states tooling was listed
but never run and **no decompilation was performed** (no APK obtained from a
legitimate source). REA reports carry behavioral specs only. Nothing in
`docs/state/` was copied from a decompiled binary.

## Placed files

| Destination (`docs/state/…`) | Source | Bytes | SHA-256 |
| --- | --- | --- | --- |
| `AUDIT_REPORT_DEEP.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/AUDIT_REPORT_DEEP.md` | 7797 | `d923b6bdfcbe` |
| `AUDIT_REPORT_WO005.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/AUDIT_REPORT_WO005.md` | 33009 | `32ac1d78d7f4` |
| `MASTER_BLUEPRINT.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/MASTER_BLUEPRINT.md` | 6259 | `f699ebcb2241` |
| `REPO_STATE.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/REPO_STATE.md` | 19859 | `2705b828fa6f` |
| `WO-001.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-001.md` | 3597 | `2f81013b53c4` |
| `WO-001_IMPLEMENTATION.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-001_IMPLEMENTATION.md` | 6593 | `958e7dece988` |
| `WO-002_IMPLEMENTATION.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-002_IMPLEMENTATION.md` | 10262 | `5d4f307527d1` |
| `WO-003_IMPLEMENTATION.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-003_IMPLEMENTATION.md` | 16077 | `5935d7c83e88` |
| `WO-004_IMPLEMENTATION.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-004_IMPLEMENTATION.md` | 10149 | `f6cc2e126112` |
| `WO-005_REMEDIATION.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-005_REMEDIATION.md` | 7690 | `293b9ed754d6` |
| `WO-006_REMEDIATION.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WO-006_REMEDIATION.md` | 4811 | `656ff3411c5d` |
| `WORK_ORDERS.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/WORK_ORDERS.md` | 4162 | `06b14a00a680` |
| `audits/backup-restore-audit-2026-12-05.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/backup-restore-audit-2026-12-05.md` | 72930 | `b429bab3aed7` |
| `audits/multimedia-audit-2026-12-05.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/multimedia-audit-2026-12-05.md` | 107778 | `f246028622aa` |
| `audits/offline-doc-publishing-audit-2026-12-05.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md` | 70506 | `f79b1e286306` |
| `audits/tracks/track1-voice-capture.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/tracks/track1-voice-capture.md` | 43620 | `e7e96e04f937` |
| `audits/tracks/track2-storage-privacy.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/tracks/track2-storage-privacy.md` | 46139 | `83f8ef253755` |
| `audits/tracks/track3-ffmpeg-audio.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/tracks/track3-ffmpeg-audio.md` | 34285 | `5cf5565bbea0` |
| `audits/tracks/track4-test-ci.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/audit-2026-12-05/tracks/track4-test-ci.md` | 49915 | `767469fd4e3e` |
| `benchmarks/wo-003-benchmark-logcat.txt` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/benchmarks/wo-003-benchmark-logcat.txt` | 3481 | `0e9bf67dd4a2` |
| `benchmarks/wo-003-benchmark.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/benchmarks/wo-003-benchmark.json` | 2580 | `c295b76dfdbb` |
| `benchmarks/wo-003-moto-g-2025.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/benchmarks/wo-003-moto-g-2025.md` | 7964 | `fdd899d71d4e` |
| `brain-gap-audit-2026-12-06.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/brain-gap-audit-2026-12-06.md` | 27156 | `cfe6aac16b88` |
| `decisions/masterbook-closeout-2026-12-06.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/decisions/masterbook-closeout-2026-12-06.md` | 4179 | `69194fc8af95` |
| `gguf-root-canonical-coverage-2026-12-06.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/gguf-root-canonical-coverage-2026-12-06.md` | 17369 | `a00d0c1c8cdf` |
| `goal/GOAL.md` | `/home/hatch/workspace/goals/sovereign-memoirforge-voice-journal-app/GOAL.md` | 447 | `4dfa57a7b064` |
| `history/pr-revert-body.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/pr-revert-body.md` | 2558 | `95a84cd4c075` |
| `history/r2-pr27-rebase-commit.json` | `/home/hatch/workspace/sovereign-memoirforge-docs/r2-pr27-rebase-commit.json` | 807 | `a27c2b4e1ef2` |
| `history/r2-pr27-rebase-tree.json` | `/home/hatch/workspace/sovereign-memoirforge-docs/r2-pr27-rebase-tree.json` | 1014 | `9eb44eba710e` |
| `inventory-2026-12-07.md` | `/home/hatch/workspace/inventory-2026-12-07/INVENTORY.md` | 24742 | `e4178f4f2fbb` |
| `overlay/intent.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/persona_templates/intent.md` | 474 | `4eea12ac3676` |
| `overlay/memory.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/persona_templates/memory.md` | 269 | `6f28907d7b18` |
| `overlay/soul.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/persona_templates/soul.md` | 575 | `9629b95e3918` |
| `qa/runs/2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/runs/2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json` | 267 | `7c9a9854881d` |
| `qa/runs/README.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/runs/README.md` | 5627 | `a7b5d9a75002` |
| `qa/wo-002/README.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/README.md` | 1440 | `c96d25590167` |
| `qa/wo-002/barge-in.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/barge-in.json` | 254 | `266c51286e95` |
| `qa/wo-002/device-smoke.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/device-smoke.json` | 575 | `4e6bb3283ca1` |
| `qa/wo-002/home-stop.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/home-stop.json` | 300 | `bddfd6d3f5b5` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.ai.DeterministicInterviewerEngineTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.ai.DeterministicInterviewerEngineTest.xml` | 2211 | `44bda1cc383f` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.DeepLinkDestinationTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.DeepLinkDestinationTest.xml` | 771 | `899b7a4ec2c7` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.HardwareGateTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.HardwareGateTest.xml` | 732 | `7604fc50b547` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.MemoirStudioTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.MemoirStudioTest.xml` | 1921 | `43dab9c55339` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.ProjectContractTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.core.ProjectContractTest.xml` | 945 | `c05ad8cf7af6` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.data.LexicalRefDatabaseTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.data.LexicalRefDatabaseTest.xml` | 1201 | `df94e4049f8e` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.data.MemoirDatabaseTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.data.MemoirDatabaseTest.xml` | 3154 | `f6bbee629c1c` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.persona.PersonaStoreTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.persona.PersonaStoreTest.xml` | 1600 | `3f0410d65bfb` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.AudioVaultRecorderTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.AudioVaultRecorderTest.xml` | 2088 | `85434b40ba15` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.AudioVaultRecoveryTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.AudioVaultRecoveryTest.xml` | 1079 | `5c2303bc32fd` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.InterviewerActionJsonTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.InterviewerActionJsonTest.xml` | 830 | `7186ab28e563` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.OrbStateMachineTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.OrbStateMachineTest.xml` | 747 | `1536d1c04c8b` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.OrbTransitionTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.OrbTransitionTest.xml` | 4213 | `3861785eb5e7` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.RecognitionLanguageTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.RecognitionLanguageTest.xml` | 639 | `7b7df3b8d2cd` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.SegmentedTranscriptTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.SegmentedTranscriptTest.xml` | 784 | `07aa9776064e` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.StudioVoiceTurnStoreTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.StudioVoiceTurnStoreTest.xml` | 945 | `530c186169c2` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.VoiceOrbControllerTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.VoiceOrbControllerTest.xml` | 3883 | `2749df8fe942` |
| `qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.VoicePauseDetectorTest.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/junit/TEST-com.sovereign.memoirforge.voice.VoicePauseDetectorTest.xml` | 1168 | `3fc2d468a226` |
| `qa/wo-002/jvm-summary.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/jvm-summary.json` | 5579 | `c149b75eaa92` |
| `qa/wo-002/logcat-initial.txt` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/logcat-initial.txt` | 8179 | `e3aaa0176fdb` |
| `qa/wo-002/logcat.txt` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/logcat.txt` | 8930 | `3f31c9fbc1d4` |
| `qa/wo-002/orb.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/orb.png` | 129815 | `38a1928e8d41` |
| `qa/wo-002/orb.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/orb.xml` | 22184 | `3b9ca81d637e` |
| `qa/wo-002/settings.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/settings.png` | 171190 | `e970aa5a3d09` |
| `qa/wo-002/settings.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/settings.xml` | 11434 | `875d68dd392f` |
| `qa/wo-002/vault.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/vault.png` | 138186 | `7646b6aa1c4f` |
| `qa/wo-002/vault.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-002/vault.xml` | 18537 | `5a961766c228` |
| `qa/wo-004/crash-logcat.txt` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/crash-logcat.txt` | 0 | `e3b0c44298fc` |
| `qa/wo-004/device-smoke.json` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/device-smoke.json` | 670 | `d13afe5a567a` |
| `qa/wo-004/logcat.txt` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/logcat.txt` | 55878 | `eb53b13ec0a0` |
| `qa/wo-004/manuscript-cast.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/manuscript-cast.png` | 444432 | `ced63a1798bb` |
| `qa/wo-004/manuscript-export.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/manuscript-export.png` | 267414 | `c978bf65d1a9` |
| `qa/wo-004/manuscript-radar.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/manuscript-radar.png` | 473122 | `a1327396b797` |
| `qa/wo-004/manuscript.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/manuscript.png` | 321024 | `df6ef5022943` |
| `qa/wo-004/manuscript.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/manuscript.xml` | 20362 | `2aa5b8427eac` |
| `qa/wo-004/orb.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/orb.png` | 269965 | `a864c9031e10` |
| `qa/wo-004/orb.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/orb.xml` | 29721 | `9a1771461816` |
| `qa/wo-004/settings.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/settings.png` | 216856 | `abcd4cc86084` |
| `qa/wo-004/settings.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/settings.xml` | 20374 | `35b5490941e2` |
| `qa/wo-004/vault.png` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/vault.png` | 388251 | `ab8d70d0a32c` |
| `qa/wo-004/vault.xml` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/vault.xml` | 17813 | `a36cc0662b74` |
| `qa/wo-004/voice-teardown-probe.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/qa/wo-004/voice-teardown-probe.md` | 2523 | `790d26097b84` |
| `rea/check_repos.sh` | `/home/hatch/workspace/memoirforge-rea/check_repos.sh` | 497 | `40e85aa5c3e1` |
| `rea/pass2-llama-delta-files.txt` | `/home/hatch/workspace/memoirforge-rea/pass2-llama-delta-files.txt` | 9001 | `6935faa49c4c` |
| `rea/rea-candidates-2026-12-07.md` | `/home/hatch/workspace/memoirforge-rea/rea-candidates-2026-12-07.md` | 13353 | `99334ab976cc` |
| `rea/rea-pass-1-2026-12-07.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/rea-pass-1-2026-12-07.md` | 120840 | `47aa0900c166` |
| `rea/rea-pass-2-2026-12-07.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/rea-pass-2-2026-12-07.md` | 184236 | `6c9fd446e8e8` |
| `rea/rea-pass-2-candidates-4-7.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/rea-pass-2/rea-pass-2-candidates-4-7.md` | 56122 | `817c7360f785` |
| `rea/rea-pass-2-worker-returns.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/rea-pass-2-worker-returns.md` | 119441 | `a0c035062e77` |
| `reconciliation-2026-12-06.md` | `/home/hatch/workspace/sovereign-memoirforge-docs/reconciliation-2026-12-06.md` | 34468 | `5b6e263ec63e` |
| `specs/at-rest-encryption.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/at-rest-encryption.md` | 10063 | `a7541adb1720` |
| `specs/backup-p4-sbk.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/backup-p4-sbk.md` | 11024 | `eb1e83b0bbb7` |
| `specs/doc-publishing-p10-book-identity.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p10-book-identity.md` | 23995 | `02a7888e3967` |
| `specs/doc-publishing-p11-figure-support.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p11-figure-support.md` | 18924 | `eacfc6558169` |
| `specs/doc-publishing-p3-orb-gate.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p3-orb-gate.md` | 10941 | `fba8a02bebeb` |
| `specs/doc-publishing-p6-canonical-ast.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p6-canonical-ast.md` | 25946 | `a7d1117f374a` |
| `specs/doc-publishing-p7-pdf-exporter.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p7-pdf-exporter.md` | 21160 | `a8e195a0db96` |
| `specs/doc-publishing-p8-epub-exporter.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p8-epub-exporter.md` | 16524 | `9034dcb5115f` |
| `specs/doc-publishing-p9-docx-exporter.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/doc-publishing-p9-docx-exporter.md` | 16392 | `1cea33ed2ef9` |
| `specs/gguf-shared-store-device-checks.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/gguf-shared-store-device-checks.md` | 18188 | `5ad0e2fdb756` |
| `specs/markdown-export-footer.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/markdown-export-footer.md` | 5642 | `0ea5b0fcfea8` |
| `specs/migration-chain.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/migration-chain.md` | 10035 | `468f20766f89` |
| `specs/splash-screen.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/splash-screen.md` | 6899 | `c7bdf945153f` |
| `specs/whisper-cpp-laptop-build.md` | `/home/hatch/workspace/repos/Sovereign-MemoirForge/docs/specs/whisper-cpp-laptop-build.md` | 27697 | `de1e83c52050` |
| `sweep/Sovereign-MemoirForge.md` | `/home/hatch/workspace/sweeps/2026-12-07/Sovereign-MemoirForge.md` | 31872 | `0e99794897dc` |
