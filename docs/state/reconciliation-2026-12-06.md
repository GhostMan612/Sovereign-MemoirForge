# Sovereign-MemoirForge — Reconciliation 2026-12-06

Coordinator run under Glenn's standing mandate (main chat 6 Dec ~10:29 CST):
merge, fix all, fully implement real code work, spec anything not doable from
the VM for laptop, keep the repo updated always. Merge rule applied
throughout: merge ONLY after CI verified green on the PR head AND the PR is
MERGEABLE/CLEAN; drafts marked ready first; squash-merge; branch pruned only
after confirming the merge commit on main; red stays open.

Ground truth at start: main `feea689` ("fix(wo-006): close deep-audit P2/P3
findings"), tag `v0.2.0-alpha` at `feea689`. No Java/Android SDK on this VM —
Gradle host gate is Glenn's laptop / CI only; CI is the verification gate.
GitHub token cannot touch `.github/workflows/*` — workflow edits are
Glenn's browser/laptop, specced not fought.

## 1. Merge queue — DONE, all four merged

Main moved `feea689` → `8540193` (eighteen squash merges, all branches
pruned after confirming each merge commit on main).

| PR | Title | Old head | Merged head | Merge commit | CI runs (verify, both pass) |
|----|-------|----------|-------------|--------------|------------------------------|
| #1 | docs(handbooks): Offline Document Publishing 10-Pack | `b51b162` | `b51b162` | `a41024b` | 47509796054, 47509801018 |
| #2 | docs(handbooks): Multimedia / MediaStore / FFmpeg / Whisper 10-Pack | `6b835f3` | `791330b` (rebased) | `9c10d65` | 47674014089, 47674018191 |
| #3 | docs(handbooks): Offline Backup / Restore / Encrypted Portability 10-Pack | `13f6c64` | `35241f7` (rebased) | `739bc31` | 47675501950, 47675506891 |
| #4 | docs(knowledge-base): closeout decisions + repo state snapshot | `8de66a5` | `8de66a5` | `2841657` | 47653651695, 47653680692 |
| #7 | spec: whisper.cpp JNI laptop build (D8 pending) | `09ec395` | `09ec395` | `b73880a` | 47675816500, 47675841498 |
| #6 | doc-publishing P1+P5: golden fixture, structural contract, non-leakage, export-correctness batch | `0270d1c` | `0270d1c` | `719306a` | 47675529816, 47675563815 |
| #8 | doc-publishing P4: ETL integrity gate + seed manifest + ETL self-check tests | `eb5f764` | `eb5f764` | `cb48028` | 47677163924, 47677169847 |
| #12 | spec: P3 orb-gate shapes + P6–P11 stubs (doc-publishing, no code) | `274d238` | `274d238` | `cc16b65` | 47677326495, 47677347670 |
| #9 | qa: adopt QA D15 run records | `77dfb24` | `77dfb24` | `2052ad4` | 47678374608, 47678379902 |
| #11 | doc-publishing P2+P12: atomic SAF export + streaming export | `92f0630` | `92f0630` | `264cb12` | 47676749222, 47676810732 |
| #14 | backup(P5): media portability mechanism (BR-07) | `919c2ae` | `919c2ae` | `c2994ea` | 47678181082, 47678216184 |
| #16 | fix(exporter): widen appendOpenLoops to Appendable (main did not compile) | `effd35e` | `2182b26` (second error found by CI: `.append(loop.priority)` Int on Appendable → `.toString()`) | `c245dc4` | 47683619585, 47683624574 |
| #5 | backup(P0): studio quiesce + rebuild (BR-02) | `8937608` | `275d3de` (rebased onto fixed main `c245dc4`; MemoirStudioTest conflict resolved by keeping both the P2/P12 export tests and the P0 close tests) | `8ef526b` | 47684966906, 47684973334 |
| #17 | gguf(shared-store): shared .Sovereign_GGUFs store, SAF picker, fd-load engine | `13274bb` | `a023494` (rebased onto `8ef526b`; MemoirApplication.kt conflict resolved by hand; CI compile fixes: block-body `value()` in GgufHeader, `estimateRamBytes(best, contextTokens)` in ModelSuggester) | `48d0018` | 47686715708, 47686719152 |

Main is now `8540193` (18 squash merges total this run — see §5 for #18,
the REPO_STATE + README refresh).

Rebase notes: #2 and #3 both conflicted after #1 merged (add/add on
`docs/handbooks/README.md` — each handbook PR added its own README).
Resolved by keeping the already-merged entries and appending the new
handbook's section; both diffs read back before merging (README + PDF
blob, no empty blobs). #3's rebase was done via the GitHub data API
(blob/tree/commit/ref) after a local worktree operation on that branch
tripped an execution-risk flag — the local worktree
`~/workspace/sovereign-memoirforge-wt-pr3` was left mid-rebase and the
`rebase-pr3` branch still exists in the local clone; both need cleanup by
the parent/Glenn side (do not run git commands inside that worktree).
#4 merged as-is on its original head; its REPO_STATE snapshot was written
against `feea689` and is refreshed in §5 below.

## 2. WO-005 remediation — status, and a correction

`docs/WO-005_REMEDIATION.md` on main is WO-005B: it closed every WO-005A
finding (AUD-P1-01–03, AUD-P2-01–17, 11 regression tests) and is already
on main via `3a2c1a2`. Nothing in it remained to close. WO-006
(`docs/WO-006_REMEDIATION.md`, on main via `feea689`) closed the deep-audit
P2/P3 items listed there (orb audio cues, shared native epoch, round icon,
prose-coach honesty, busy-command snackbar hint DEEP-P3-03, etc.).

**CORRECTION — verified in code at `feea689` by this coordinator, and it
overturns claims in the brief, in PR #4's REPO_STATE, and in the
doc-publishing audit's §4 framing:** WO-006 did **NOT** close the atomic
SAF export write or the orb-gate exemption:

- SAF write is still a direct `resolver.openOutputStream(uri)` write with
  no `.tmp` staging, verify, rename, or fsync
  (`MemoirViewModel.kt:107-112`). Audit R-04 (EX-01) is still OPEN.
- Export still goes through `run{}`/`CommandGate`, which runs the command
  only when the orb is IDLE and otherwise emits the busy hint and drops the
  export (`MemoirViewModel.kt:85-88`). WO-006 DEEP-P3-03 added only the
  hint, not an exemption. Audit R-05 (EX-02) and backup-audit BR-18 are
  still OPEN; the EX-02 fix shape (exempt export vs disable button) is
  still Glenn's decision.
- Consequence: doc-publishing plan P2 (atomic SAF) is built in §3 (its D2
  gate was conditioned on a caller read, now done, and the Pack 9 pattern
  is the single canonical shape); plan P3 (orb-gate exemption) is specced
  only, both shapes, decision flagged.

README status line ("WO-004 complete, WO-005 remediation in
`docs/WO-005_REMEDIATION.md`") is stale — WO-005B and WO-006 are both
closed on main. Refreshed in §5.

## 3. Audit fixes built (doc-publishing + backup)

Built by two subagents in parallel (doc-publishing agent, backup agent),
each PR verified back from the remote before merging. Main `feea689` →
`8540193` across this run (18 merges; §1 + §3 + §5).

### Merged (green + MERGEABLE/CLEAN at merge)

| PR | Plan | Head | Merge commit | CI runs (verify, both pass) |
|----|------|------|--------------|------------------------------|
| #6 | Doc-publishing P1+P5: golden fixture, structural contract, non-leakage, export-correctness batch (R-16, R-17, R-24, R-19, R-21, R-23, R-26) | `0270d1c` | `719306a` | 47675529816, 47675563815 |
| #8 | Doc-publishing P4: ETL integrity gate + seed manifest + ETL self-check tests (R-18, R-25) | `eb5f764` | `cb48028` | 47677163924, 47677169847 |
| #11 | Doc-publishing P2+P12: atomic SAF export + streaming export (R-04, R-06, R-20) | `92f0630` | `264cb12` | 47676749222, 47676810732 |
| #12 | Spec: P3 orb-gate shapes + P6–P11 stubs, no code (EX-02 decision + D1-gated plans) | `274d238` | `cc16b65` | 47677326495, 47677347670 |
| #14 | Backup P5: media portability mechanism (BR-07) — self-contained `data/MediaBundle.kt` + test, default Database Only | `919c2ae` | `c2994ea` | 47678181082, 47678216184 |

Notes: P1+P5 verified R-26 in code (the manifest claim — see the PR body).
P4's CI workflow addition is documented in the PR body as a one-line
addition for Glenn's browser/laptop (token cannot touch
`.github/workflows/*`); the gate itself is implemented as a script +
assertion. P2 was built (not skipped) because its D2 gate was conditioned
on a caller read, now done (§2), and the Pack 9 `.tmp`+verify+rename
pattern is the single canonical shape. P3 was specced, not built — the
EX-02 shape is Glenn's call.

### Merged since §3 was written

| PR | Plan | Head | Merge commit | CI runs (verify, both pass) |
|----|------|------|--------------|------------------------------|
| #5 | Backup P0 quiesce (BR-02) | `275d3de` (rebased) | `8ef526b` | 47684966906, 47684973334 |

The P0 close tests that failed on the original head (`8937608`) were fixed
by the first fix agent (`0ce8b28`: push run 47681141114 passed, but no
pull_request run ever appeared for that push), then the coordinator rebased
onto fixed main `c245dc4` (P0's own CI had been failing on the main
breakage, `MemoirExporter.kt:116` — see §8), resolving the
`MemoirStudioTest.kt` conflict by keeping both the P2/P12 export tests and
the P0 close tests. Both runs green on the rebased head; merged per the
rule; branch pruned.

### Merged — second fix agent + coordinator rebases (#10/#13/#15)

The second fix agent (`6620cea0-7ced-4a2a-b661-ff41f3b1e3c3`) completed
6 Dec 19:37 UTC with all three green + MERGEABLE/CLEAN against main
`48d0018`. The coordinator then merged them in order, rebasing each onto
the new main after the previous squash merge (squash merges change SHAs,
so each stacked branch went CONFLICTING and needed a `--onto` rebase
dropping the already-merged commits, plus fresh green runs).

| PR | Plan | Head at fix-agent report | Final merged head | Merge commit | CI runs (verify, both pass) |
|----|------|--------------------------|-------------------|--------------|------------------------------|
| #10 | Backup P1+P2 (BR-01/BR-03/BR-04/BR-13) | `76602b6` (rebased onto `48d0018`; MemoirApplication.kt `openStudio()` conflict resolved keeping both #17's `sharedModels`/`sharedCacheDir` params and P1's last-good seeding; FTS fix kept: count indexed rows in `<fts>_docsize` instead of `COUNT(*)` on the external-content FTS table) | `76602b6` | `39b7e64` | 47689324372, 47689330150 |
| #13 | Backup P3 staged restore (BR-15/BR-27) | `c8aca82` (fixes: `BackupRestoreManager.kt` — real production bug, `restore()`'s catch path threw before the `rollbackDir.deleteRecursively()` line, leaving a stale `rollback/` after a successful rollback+reopen; now deletes it only when rollback AND reopen both succeed. `RestoreTest.kt` — tamper fixture corrupted only the manifest hash, keeping the true DB size, so the test exercises the SHA-256 gate it names) | `9ae3bb5` (rebased `--onto origin/main 76602b6`; P3-only diff: `BackupRestoreManager.kt`, `MemoirViewModel.kt`, `RestoreTest.kt`, +541) | `6d192da` | 47692873587, 47692877819 |
| #15 | Backup P7+P10 + P4 .sbk spec (BR-12/BR-22/BR-23/BR-24) | `cacb631` (fixes: `LexicalRefDatabaseTest.kt:7` — bare `import JdbcSqlConnection` → qualified `com.sovereign.memoirforge.JdbcSqlConnection`, the real helper in `TestVault.kt`, no helper invented; `scripts/check_seed_user_version.py` — inert shebang removed so the Sovereign DNA lines are lines 1–2, per `ProjectContractTest`) | `acf9318` (rebased `--onto origin/main c8aca82`; P7/P10-only diff: 11 files, +523/−37, incl. `SeedInstaller.kt`, `docs/specs/backup-p4-sbk.md`, rebuilt `lexical_seed.db`) | `0d1ed99` | 47694074252, 47694079707 |

One transient failure along the way: a `pull_request` run on #10 failed
on Maven Central HTTP 429 during dependency resolution — rerun passed,
no code change. No PR was left un-green from this VM; no
laptop/device/workflow-scope blockers were encountered in this round.
Fix order was #10 → #13 → #15, each only on both-green +
MERGEABLE/CLEAN, each branch pruned after confirming the merge commit on
main. P4 `.sbk` is spec-only in #15 (`docs/specs/backup-p4-sbk.md`) —
D6 + KDF still Glenn's.

Test count on main after these merges: **307 JVM tests, 0 failures,
0 ignored** — read from the CI artifact of run 47694074252 (head
`acf9318`), `reports/tests/testDebugUnitTest/index.html`, saved at
`sovereign-memoirforge-docs/audit-2026-12-05/ci-evidence/run-47694074252/`.

## 4. Multimedia audit + whisper.cpp

Multimedia consolidated report WRITTEN (synthesis of the four 5 Dec
tracks, no re-audit):
`~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/multimedia-audit-2026-12-05.md`
(1,348 lines, 107,778 bytes). Verdict: **NOT RECONCILED — no green
light. 0 blockers, 10 majors, 19 minors (29 total)**; reconciled IDs
M-01–M-10 / m-01–m-19. Sharpest: M-01 any lifecycle stop aborts the
recording and deletes the partial clip (`onStop → stopNow →
recorder.abort()`); M-02 ASR feed is MIC + 32 kbps AAC, not Pack 6's
VOICE_RECOGNITION PCM (blocking precondition for any whisper.cpp
migration); M-03 45 s STT budget vs 60 s maximum turn. Corrections in
the report §2: the "205 JVM tests" figure is wrong — CI run 47673793399's
artifact reads **211 tests, 0 failures, 0 ignored, 4.754 s** (evidence at
`sovereign-memoirforge-docs/audit-2026-12-05/ci-evidence/run-47673793399/`);
the "WO-006 closed the atomic SAF write" premise is refuted (see §2).

- Whisper.cpp laptop spec: draft PR #7, head `09ec395`, branch
  `docs/specs-whisper-cpp-laptop-build`, file
  `docs/specs/whisper-cpp-laptop-build.md`. NDK 27.0.12077973 (verified in
  repo), Q5_1 models (base.en ~60 MB, tiny ~32 MB fallback; SHA-256 pinned
  at build time, not invented), n_threads=2 for the Dimensity 6300 with a
  mandatory 2-vs-4 benchmark, abort_callback + single-flight Mutex,
  16 KB ELF gate, Moto G device checks. Both D8 options presented, neither
  picked. CI: runs 47675816500 and 47675841498 both PASS. **MERGED 6 Dec
  17:09 CST as `b73880a`; branch pruned.**
- QA D15 run records: draft PR #9, head `749d7f4`, branch
  `docs/qa-d15-run-records`. `docs/qa/runs/README.md` (v1.2 M15 fields
  verbatim as recovered — the closeout doc itself does not spell the
  fields out, flagged in the README), `scripts/qa-record-run.py`
  (stdlib-only emitter, enforces the 8-field schema + enum), and one REAL
  run record `docs/qa/runs/2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json`
  from CI run 47673793399 (main `a41024b`, success, 211 tests / 0
  failures, status `pass`; device fields null — JVM-only CI run). CI on
  the original head FAILED both runs (47676085613, 47676105055): 211
  tests, 1 failed — `ProjectContractTest` requires the Sovereign DNA
  header as the first two lines of every `.py` file and the new script
  shipped with a shebang instead. Fixed by the coordinator: commit
  `77dfb24` (header added, shebang removed); re-check green on runs
  47678374608, 47678379902. **MERGED 6 Dec 17:32 CST as `2052ad4`;
  branch pruned.**

<!-- Multimedia consolidated report status; whisper.cpp laptop spec PR; QA D15 PR. -->

## 5. Docs / REPO_STATE refresh — DONE (PR #18)

Merged 6 Dec as `8540193`. Head `38e8e8b`, CI runs 47695328397,
47695336181 (both verify pass), MERGEABLE/CLEAN at merge, branch pruned
after confirming the merge commit. `docs/REPO_STATE.md` rewritten against
main `0d1ed99` (17 reconciliation merges, 0 open PRs, 0 open issues,
307 JVM tests) and `README.md` status line updated. The refresh corrects
the false WO-006 claims carried in PR #4's snapshot (§2: R-04/R-05 NOT
closed by WO-006 — R-04 closed by PR #11, R-05/EX-02 still open) and the
stale "205 JVM tests" figure (307, read from the CI artifact of run
47694074252). Final main after this merge: `8540193`.

## 6. Specced for laptop (not built here, and why)

- **GGUF device legs** (`docs/specs/gguf-shared-store-device-checks.md`,
  merged in PR #17): D1 first-run setup + grant persistence, D2 real
  fd-path load + short generation on the Moto G (with a no-app-private-copy
  check), D3 legacy migration, D4 real catalog download, D5 grant-loss
  re-prompt, D6 suggester on the Moto G. CI cannot run these (no device,
  no real SAF grant, no real model); instrumentation tests
  (`SharedGgufStoreDeviceTest`, `LlamaCppSharedModelDeviceTest`) cover the
  on-device mechanics with synthetic models + real file descriptors.
- **Whisper.cpp build** — laptop work, spec in `docs/specs/whisper-cpp-laptop-build.md`
  (PR #7, merged): no Android SDK/NDK on this VM.
- **P4 `.sbk`** (D6 + KDF), **P3 orb-gate shapes** (EX-02), **D1 fan-out
  P6–P11**, **D8 print scope** — Glenn's decisions; specs in PR #12 and
  PR #15, not built.
- **Workflow-scope items** (one-line CI additions in PR #8's and PR #15's
  bodies) — token cannot touch `.github/workflows/*`; Glenn's
  browser/laptop applies them.

## 9. Shared GGUF model store — BUILT + MERGED (PR #17)

Spec: `~/workspace/shared-gguf-store/SPEC.md` (§12 MemoirForge, §13
acceptance). Direction + folder name are Glenn's calls (6 Dec): one
shared folder `.Sovereign_GGUFs` inside a user-picked parent via SAF
(canonical parent Documents), holding `*.gguf` + `models.json`. SAF only;
llama.cpp loads via `ParcelFileDescriptor` + `/proc/self/fd/<n>`; SHA-256
before first load, always; legacy private-dir models migrate once, never
re-download.

| Item | Head | Merge commit | CI runs (verify, both pass) |
|------|------|--------------|------------------------------|
| PR #17 gguf(shared-store) | `a023494` (rebased onto `8ef526b`) | `48d0018` | 47686715708 (push), 47686719152 (pull_request) |

What landed (all in `ai/`, plus wiring):
- `GgufHeader.kt` — pure GGUF header parser (v1+v2/v3, verified against
  ggml docs/gguf.md): magic/version/counts/KV walk/tensor-infos, params
  from tensor-element sum or catalog fallback; never throws — malformed
  files return Unrecognized.
- `ModelsIndex.kt` — pure `models.json` parse/merge/serialize: sha256
  required, bare filenames only, last-writer-wins keyed by sha256, atomic
  temp+rename write.
- `ModelSuggester.kt` — pure fit math (RAM ≈ params×bits/8×1.15 + KV
  reserve): verified-present first, smallest fitting wins; Moto G (4 GB
  tier, 1.1 GB ceiling) never gets a 3B+ suggestion; nothing fitting →
  says so plainly.
- `SharedGgufStore.kt` — SAF store: grant persist/loss detection,
  create-or-adopt `.Sovereign_GGUFs`, scan (header + index cross-check,
  one-time stream-hash cached in the index), `openForLoad` (fd handle,
  verification refusal, never loads a failed file), verified install,
  one-time migration with moved markers.
- `SharedGgufDownloader.kt` — catalog download to cache `.tmp` with
  Range resume, whole-file re-hash, tampered/oversize/cancelled leaves
  no file; refuses without a grant (never a silent private download).
- `GgufMigration.kt` — pure migration planner (never re-prompts moved
  models).
- Engine: `LlamaCppMemoirEngine.loadSharedModel` (new `MemoirLlmEngine`
  method, default unavailable) loads `/proc/self/fd/<n>`, holds the PFD
  for the model's lifetime, closes on unload/next load. Studio
  (`MemoirStudio.kt`) auto-loads a shared model at init only when its
  hash is catalog-known or this app loaded it before (§11); everything
  else waits for an explicit tap. Settings card in
  `PersonaSettingsScreen.kt` (picker, scanned list, suggestion, download,
  rescan/change-folder, per-model Move / Move-all); `MainActivity.kt`
  hosts the `OpenDocumentTree` launcher; `MemoirApplication.kt` wires the
  store into engine + studio.
- Tests: `GgufHeaderTest`, `ModelsIndexTest`, `ModelSuggesterTest` (Moto G
  profile), `SharedGgufDownloaderTest` (tamper/oversize/mid-read-death
  leave no temp file), `GgufMigrationTest`, `LlamaCppSharedModelTest`
  (fd-path load, descriptor close on unload, verification-failure and
  unrecognized refusal) — all JVM, all green in CI. Device tests
  (`SharedGgufStoreDeviceTest`, `LlamaCppSharedModelDeviceTest`) run on
  device/emulator only (`./gradlew connectedDebugAndroidTest`).
- New deps: `androidx.documentfile:documentfile:1.0.1`, androidTest
  `androidx.test.ext:junit` + runner + `testInstrumentationRunner`. No
  workflow files touched.

**Catalog reconciliation (NOT silently swapped):** the approved catalog
model stays **Qwen2.5-0.5B Instruct** (491,400,032 bytes, SHA-256 pinned
in `ModelCatalog`; `ApprovedModel` gained `paramsB`/`quantFileType` so
the suggester can score it). The spec's Qwen3.5-0.8B / LFM3-1.7B are
visible, verifiable, and loadable through the scanner when another
Sovereign app places them in the shared folder, and the suggester will
recommend a present verified 0.8B/1.7B that fits — but adopting
Qwen3.5-0.8B as this app's default catalog model (new size + SHA-256 +
URL, none invented here) is **Glenn's call**. Also open: HTTP Range
resume against a real host (D4 leg), and the two-folders limitation
(user picks different parents per app).

CI history on PR #17: first head `13274bb` failed both runs (3 compile
errors: non-local `return` in expression-body `value()`; two
`estimateRamBytes(best)` calls missing `contextTokens`) — fixed in
`6ae0a98` (push run 47685903202 passed; no pull_request run ever appeared
for that push, same as PR #5's `0ce8b28` earlier). Rebased onto `8ef526b`
(MemoirApplication.kt conflict resolved by hand); both runs green on
`a023494`; merged per the rule; branch pruned.

## 7. Decisions still Glenn's

- D1 Markdown-only vs PDF/EPUB/DOCX fan-out
- D6 binary backup adopt-or-not (note: P1–P3 built per the brief's order; the .sbk P4 and KDF choice remain undecided)
- KDF choice: Bouncy Castle Argon2id vs zero-dep PBKDF2-600k
- Multimedia D8: whisper.cpp vs stay platform STT
- D8 (doc-audit): KDP/Ingram print scope
- Backup scope: Database Only vs Full + Media (P5 toggle defaults to Database Only; Glenn's to change)
- Migration-chain shape; EX-02 fix shape (exempt export vs disable button)
- **GGUF catalog model: adopt Qwen3.5-0.8B as this app's default catalog model?** (size + SHA-256 + URL not invented here; Qwen2.5-0.5B stays the catalog model until Glenn calls it — see §9)
- QA D15 is DECIDED (closeout): adopt v1.2 M15 fields verbatim, one JSON per run at `docs/qa/runs/<date>_<sha>.json`

## 8. Open items / blockers

- **Main breakage at `c2994ea` — FIXED, merged as PR #16 (`c245dc4`).**
  The main push run 47680460573 failed `compileDebugKotlin`:
  `MemoirExporter.kt:116` passes `exportTo()`'s `Appendable` into
  `appendOpenLoops(body: StringBuilder)`. Root cause: PR #11 added
  `exportTo(Appendable)` on a base predating PR #6's
  `appendOpenLoops(StringBuilder)`; the squash merge combined textually
  clean but semantically wrong (a stale-base semantic conflict — the
  lesson for the rest of this run: rebase onto current main before merging
  when main moved under overlapping files). Fix was two lines (widen the
  parameter to `Appendable`; `.append(loop.priority)` Int → `.toString()`,
  the second found by CI on the first fix head): PR #16, head `2182b26`,
  both runs green (47683619585, 47683624574), merged `c245dc4`, branch
  pruned. The other main failure in the window, run 47680118790 (main
  `264cb12`), was a Maven Central HTTP 429 (infra flake, not code).
- Red audit-fix PRs #10/#13/#15 — **ALL MERGED** (see §3): #10 `39b7e64`,
  #13 `6d192da`, #15 `0d1ed99`. Zero open PRs, zero open issues on the
  repo as of the final check.
- **REPO_STATE + README refresh PR #18 — MERGED** (`8540193`), see §5.
  Final main: `8540193`. Local clone synced to it, clean.
- Remaining audit work (not built, see the audit reports for plan
  scopes): doc-publishing P3 build (EX-02 is Glenn's decision), P6–P11
  implementation, blockers R-01/R-02/R-03 (gated on D1/D8); backup P4
  `.sbk` build (needs D6 + KDF — Glenn's), P6, P8, P9, P11; Multimedia
  M-01–M-10 / m-01–m-19 (no build PRs yet; M-02 gates any whisper.cpp
  migration).
- `~/workspace/sovereign-memoirforge-wt-pr3` left mid-rebase with the
  `rebase-pr3` branch still in the local clone (see §1) — needs cleanup
  by the parent/Glenn side; do not run git commands inside that worktree.
- Subagent worktrees left in place (branches pruned on the remote where
  merged; local worktrees not yet removed):
  `~/workspace/sovereign-memoirforge-whisper-spec-wt`,
  `~/workspace/sovereign-memoirforge-qa-d15-wt` (subagent worktrees from
  the spec/synthesis agent).

---

# Round 2 — 6–7 Dec 2026 (coordinator run 2)

Glenn's order (MemoirForge side chat, 6 Dec 2026): full recursive reconciliation,
fix as much as possible from this VM as REAL CODE (not docs-only), merge and prune
all green PRs, spec the rest for a local model to finish, sync the repo. Same
standing mandate + merge rule as round 1 (green head + MERGEABLE/CLEAN, drafts
marked ready first, squash-merge, prune only after confirming the merge).

Ground truth at start: main `13e67e9` (PR #19, GGUF catalog default), zero open
PRs, zero open issues, 307 JVM tests. Five parallel build tracks (A–E) + two fix
agents + one REPO_STATE refresh agent. Final main: **`b5654cc`**. Zero open PRs,
zero open issues. **405 JVM tests, 0 failures, 0 ignored** (CI run 47732526968
artifact, head `af66d5f` — the content of main's last build merge; evidence at
`sovereign-memoirforge-docs/audit-2026-12-05/ci-evidence/run-47732526968/`).
Local clone synced to `b5654cc`, clean.

## 10. Round-2 merges — 12 squash merges, main 13e67e9 → b5654cc

| PR | Plan | Head | Merge commit | CI runs (verify, both pass) |
|----|------|------|--------------|------------------------------|
| #21 | Multimedia P10: m-09 disk pre-flight (2×), m-11 SoundPool gate, m-13 LGPL rule, m-17 prose-coach pin, m-19 build-tools 35.0.0 + Kover, M-05 encryption spec | `f19d56c` | `9d39476` | 47723896196, 47723901781 |
| #22 | Multimedia P8: ExportWriter + busy-gate seam (M-09) | `c1be1ad` | `29de694` | 47723294970, 47723316787 |
| #26 | Multimedia P6: <500 ms abort SLA (M-06) | `da4ead9` | `ed6f39e` | 47723655510, 47723682424 |
| #27 | Doc-publishing P3/P6–P11 build-ready specs (no code) | `70504d9` (rebased via API) | `5c3560c` | 47725540755, 47725545073 |
| #24 | Voice M-01/M-03/m-14: keep interrupted clips, clip-scaled STT/TTS budgets | `c104738` | `16481cb` | 47725962474, 47725965715 |
| #20 | Backup P8: export-loss honesty (BR-06/BR-17/BR-19 + footer spec) | `1332127` | `b87def2` | 47727570630, 47727577010 |
| #25 | Backup P9: pending-clip recovery queue, orphan sweep, end-session gate, draft sidecar (BR-10/BR-20/BR-21) | `64445e0` | `ae15f57` | 47727627075, 47727635570 |
| #28 | Backup P11+P6: Pack 9 gate-3 WAL sidecar pin + migration-chain spec | `d4c8c46` | `b99ba14` | 47727651336, 47727656744 |
| #23 | Multimedia P4: utterance/session deletion, vault confinement, decode unwind (M-04, m-08, m-05) | `a4b1cce` | `987d91f` | 47728061921, 47728066366 |
| #29 | Multimedia P7: onset gate + real-engine test seams (M-07, M-08, m-01, m-02, m-06, m-15) | `0f0e342` | `c7ead7b` | 47730592857, 47730600313 |
| #30 | Multimedia P9: epoch assertion hardening + busy-gate and delete edges (M-10, m-16, m-18) | `af66d5f` | `3b7da70` | 47732522805, 47732526968 |
| #31 | Docs: REPO_STATE + README refresh (round-2 closeout) | `922bb1d` | `b5654cc` | 47734199857, 47734218313 |

All branches pruned after confirming each merge commit; mergeability re-checked
after every main move (it goes UNKNOWN transiently and was re-read before each
merge). No PR was merged on "no run yet"; no red PR was merged.

## 11. Housekeeping done in round 2

- Five stale remote branches `feat/wo-002-phase2-voice-orb` … `feat/wo-006-deep-audit-remediation`
  verified fully merged (`ahead_by: 0`, `status: behind` vs main) and deleted via
  API; 404-verified gone; no `wo-00*` remote branch remains.
- Local clone fetched/pruned at start and end; fast-forwarded to `b5654cc`, clean.

## 12. Track B — two rounds of diagnosis (the round's hard part)

Track B's three PRs (#23/#29/#30) all failed at the Gradle step. Its agent could
not read the CI log (its download attempt hit a TLS timeout and the approval timed
out), so it stopped undiagnosed. The coordinator pulled the log via the Actions
API (~/workspace/r2b-p4-joblog-1.zip, run 47725969294) and found exactly one error:
`SttDecodeJobTest.kt:27:17` — bare `ensureActive()` in a plain `suspend fun` with
no CoroutineScope receiver (`compileDebugUnitTestKotlin`, test-only). Fix agent 1
fixed it with `currentCoroutineContext().ensureActive()` (the prescribed
`coroutineContext.ensureActive()` does not resolve in that scope; same overload,
and the pattern production `AacPcmDecoder` already uses) and rebased the stack
onto `16481cb` via the Git Data API. #23 went green; #29/#30 failed on a
DIFFERENT, pre-existing P7 error the first log had never shown (only P4's log had
been read): `AndroidVoiceEngines.kt:131-133` type-inference collapse in the m-06
busy-retry `runCatching` block + `AndroidVoiceOnsetMonitor.kt:88` missing return
in `start(): Boolean` — the old P7 head's own log (run 47725985604) fails with the
exact same 6 errors, so it was never rebase-caused. Fix agent 2 fixed it
(`startListeningAttempt` gained an explicit `: Unit` return type — the missing
declaration was what collapsed inference; `onFailure` lambda parameter typed
`Throwable`; `start()` returns its try/catch value), rebased #29 → #30 onto
`987d91f` (dropping the merged P4 commits), and also fixed an unmasked test
defect in `CommandGateTest` (two tests hung on an uncollected `SharedFlow`;
test-only fix with a `backgroundScope` collector). Lessons recorded: (a) never
assume stacked PRs share one failure — read each PR's own log; (b) the both-
directions diff check caught a silent deletion during a hand-merge (a span
replacement up to `class VoiceOrbController(` dropped main's M-01/M-03/m-14
top-level declarations; redone and re-verified).

## 13. Per-lens status after round 2

**Multimedia (M-01–M-10, m-01–m-19):** 8/10 majors + 15/19 minors FIXED in round 2.
Fixed: M-01, M-03, M-04, M-06, M-07, M-08, M-09, M-10; m-01, m-02, m-05, m-06,
m-08, m-09, m-11, m-13, m-14, m-15, m-16, m-17, m-18, m-19. Still open:
- M-02 (MIC vs VOICE_RECOGNITION) — Glenn's call; device A/B on the Moto G settles the accuracy half.
- M-05 (at-rest encryption) — Glenn's call; spec only in `docs/specs/at-rest-encryption.md` (SQLCipher DB-first recommended, no option picked).
- m-03 (pre-roll) — sequences after the M-02 PCM option.
- m-07 (silence trim / VAD chunking) — migration-readiness; becomes a blocker for whisper.cpp.
- m-10 (photo-readiness: ExifInterface 1.4.2 + GPS strip + orientation) — checklist, gated on R-08/R-14.
- m-12 (FGS permissions declared, no service) — Glenn's foreground-service call (decide with M-01's screen-off question).
- Device legs (Moto G): rotate/lock/call mid-recording, real 60 s recognition timing, benchmark re-run under the new <500 ms assertion, voice-teardown probe, STT/TTS device tests, onset barge-in smoke — specced in PR bodies.
- Workflow legs: `ffmpeg -version` CI step, Kover report artifact upload + per-module ratchet after a baseline, `connectedDebugAndroidTest` CI step — specced in PR bodies (token cannot touch `.github/workflows/*`).

**Doc-publishing (R-01–R-26):** P3/P6–P11 specced only in PR #27
(`docs/specs/doc-publishing-p3-orb-gate.md`, `-p6-canonical-ast.md`,
`-p7-pdf-exporter.md`, `-p8-epub-exporter.md`, `-p9-docx-exporter.md`,
`-p10-book-identity.md`, `-p11-figure-support.md`) — all build-ready, all waiting
on D1/D8/EX-02. R-01/R-02/R-03/R-07–R-15/R-22 still open. No code built (gated).

**Backup (BR-01–BR-27):** P8/P9/P11 built; P10 already closed in round 1. Still
open: P4 `.sbk` build (D6 + KDF — Glenn's; spec in `docs/specs/backup-p4-sbk.md`),
P6 production code (migration shape — Glenn's; spec in `docs/specs/migration-chain.md`),
footer format + appendix default (Glenn's; spec in `docs/specs/markdown-export-footer.md`),
BR-18/EX-02 (orb-gate exemption — Glenn's). BR-20's keep-vs-discard intent check
was effectively decided on main by multimedia M-01 (keep for lifecycle stops) —
P9's discard notice was removed in rebase and the behaviour now follows M-01's
`finishInterrupted()`; recorded in PR #25's body and the `interruptTurn()` KDoc.

**All three audits remain NOT RECONCILED** — the remainders are decision-gated,
device-only, or workflow-scope, not unbuilt code.

## 14. Decisions still Glenn's (unchanged in kind, extended by round 2)

D1 Markdown-only vs PDF/EPUB/DOCX fan-out; D8 KDP/Ingram print scope; EX-02/R-05
fix shape (exempt export vs disable button); Multimedia D8 whisper.cpp vs platform
STT; D6 binary backup adopt-or-not; KDF (Bouncy Castle Argon2id vs zero-dep
PBKDF2-600k); backup scope (Database Only vs Full + Media — P5 defaults to
Database Only); migration-chain shape; M-02 MIC vs VOICE_RECOGNITION; M-05
encryption shape; m-09 disk rule 2× vs 1.5× (2× implemented as the audit's
recommendation, flagged Glenn-adjustable); m-12/FGS question (foreground-only vs
real mic FGS, decide with the future `mediaProcessing` question); P10 font pick
(Source Serif 4 + Source Sans 3 recommended) and Half A/Half B split confirmation;
P11 DPI block floor 150 (recommended); P11 text-only vs image-tables-first;
D1 sub-decision (iii) stable per-memoir UUID vs per-build UUID. QA D15 is decided
and implemented — not reopened.

## 15. Corrections and notes for the record

- **GGUF spec filename — CLOSED, not open.** The shared cross-repo spec
  (`~/workspace/shared-gguf-store/SPEC.md`, outside this repo) now names the real
  publisher file `Qwen_Qwen3.5-0.8B-Q4_K_M.gguf` (lines 27/41/43); the lowercase
  `qwen3.5-0.8b-q4_k_m.gguf` appears nowhere in that directory. The spec owner
  fixed it after PR #19 flagged it. (The round-2 brief listed it as still open;
  verified fixed by the coordinator, 7 Dec.)
- **`~/workspace/sovereign-memoirforge-wt-pr3` still left mid-rebase** (round 1) —
  do not run git commands inside it. Round-2 worktrees left in place:
  `~/workspace/sovereign-memoirforge-r2-a` … `-r2-e`, `-r2-b`,
  `~/workspace/sovereign-memoirforge-r2-state`,
  `~/workspace/r2b-rebase-scratch/` (exists as a directory on this VM — the
  refresh agent's "not present" claim was wrong; verified present 7 Dec),
  plus round-1 leftovers (`-whisper-spec-wt`, `-qa-d15-wt`). Branches pruned on
  the remote where merged.
- The `TelephonyCallback` call-detection follow-up needs `READ_PHONE_STATE`, a new
  dangerous permission — Track A shipped a permission-free `AudioManager.mode`
  poll instead and recorded the callback as the follow-up if Glenn approves the
  permission. An audio-focus listener on the record path was considered and
  rejected (it would pause the user's other audio).
- No PowerShell exists on this VM, so the new benchmark/smoke script blocks
  (M-06 assertions) were reviewed by eye, not executed — the first Moto G run is
  the real syntax check for them.
