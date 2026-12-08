# Spec: doc-publishing P3 — orb-gate shapes for export (R-05)

- **Status:** spec only — no code. Decision required from Glenn before any build.
- **Audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  §3 R-05, §5 EX-02, §6 plan P3.
- **Base verified:** main `13e67e9` (PR #19 merged; zero open PRs/issues). Round-1 stub
  (PR #12, base `2841657`) re-verified and updated below — line numbers moved and
  R-04/R-06 have since closed (see §"What changed since the round-1 stub").
- **Decision it waits on:** **EX-02 fix shape (Glenn's)** — exempt export from the
  orb-IDLE gate (Shape A, audit-recommended) vs. disable the export button while the
  orb is busy (Shape B). Do not build either shape without his call.
- **Companion specs (same round, same audit):** P6 `doc-publishing-p6-canonical-ast.md`,
  P7 `doc-publishing-p7-pdf-exporter.md`, P8 `doc-publishing-p8-epub-exporter.md`,
  P9 `doc-publishing-p9-docx-exporter.md`, P10 `doc-publishing-p10-book-identity.md`,
  P11 `doc-publishing-p11-figure-support.md`.

## Re-verification on main `13e67e9` — R-05 still open

WO-006 did **not** close R-05, and neither did any round-1 PR. Verified in code at
this base:

- `ui/MemoirViewModel.kt:114-120` — the command loop still consumes every command
  unconditionally and executes it only `if (orb == OrbState.IDLE)` (`:116`); otherwise
  the command is dropped with only a busy hint (`CommandGate.busyHint`, `:119`,
  defined `:288-289`), no error, no retry, no queue.
- `ui/MemoirViewModel.kt:144` — `fun run(action: ...)` sends every action through that
  channel (`Command`, `:38`; `Channel.UNLIMITED`, `:39`).
- `ui/MemoirViewModel.kt:169-190` — `export(request, uri, newlyCreated = true)` still
  goes through `run { ... }`, so the reachable sequence is unchanged: user taps
  "Choose file and export Markdown" (`ui/ManuscriptScreen.kt:317-324`, gated only on
  `enabled = !state.loading`, `:322`) → picks a destination in the SAF picker →
  `MainActivity.kt:74-87` clears `hasPendingExport` (`:85`) and calls
  `model.export(request, uri, newlyCreated = true)` (`:86`) → the command is silently
  swallowed if the orb is not IDLE → no file is created, no error banner appears, and
  there is nothing to retry.
- The button's `state` is `StudioState`, whose `orb` field (`core/MemoirStudio.kt:44`,
  default `OrbState.IDLE`) is kept in sync with the voice controller by the `combine`
  collector in `runSession` (`ui/MemoirViewModel.kt:111`) — so Shape B can read the orb
  state from the state the screen already receives; no new plumbing is needed for it.

## What changed since the round-1 stub (base `2841657` → `13e67e9`)

1. **R-04 and R-06 are CLOSED** (PR #11, `264cb12`, plan P2). The stub's note that
   "R-04 … is being built separately (PR #11, plan P2)" is stale. The export path the
   P3 shapes touch is now the staged one:
   - `core/MemoirStudio.kt:470-491` — `writeExport(request, cacheDir, write)` renders
     to an app-cache staging file (`stageExport`, `:523-545`: `cacheDir/export-<uuid>.tmp`,
     `fd.sync()`, trailing-newline + byte-count + SHA-256 verification), then delivers
     it; render-phase and write-phase failures are distinguished (`deliverStaged`,
     `:547-556`, throws `ExportWriteException`, `:67`, "Export did not complete — the
     file may be incomplete. Please export again.").
   - `ui/MemoirViewModel.kt:169-190` — `export()` now takes `newlyCreated: Boolean = true`
     and stream-copies the staged file into the SAF stream in 8 KB chunks
     (`copyTo(out, 8192)`), best-effort `DocumentsContract.deleteDocument` on mid-copy
     failure **only when `newlyCreated`** (a pre-existing file the user chose to replace
     is never deleted). `MainActivity.kt:86` passes `newlyCreated = true`.
   - Consequence for P3: the hazard that remains is **purely the pre-render silent
     drop**. The partial-file / never-told hazards (R-04/R-06) are gone, so neither
     shape needs to touch staging, verification, or failure wording — both shapes are
     strictly about whether the export command reaches `writeExport` at all.
2. **New in-repo precedent for Shape A:** `ui/MemoirViewModel.kt:196-215` —
   `exportBackup(uri)` **bypasses the orb command gate on purpose** (comment cites the
   BR-18 residual: a busy orb must not drop the user's only off-device copy). It
   launches directly on `viewModelScope.launch(Dispatchers.IO)` instead of `run {}`.
   Shape A is therefore no longer a novel pattern in this file — it extends a
   precedent Glenn's program already accepted for the backup export. (Caveat, see
   Shape A §A1 vs §A2: the backup path sets `_state` directly and does not go through
   `MemoirStudio.operation`; the Markdown export **must** keep its `operation()` path
   for error surfacing and the success reply, so the implementer must not copy the
   backup shape wholesale.)
3. **Line numbers moved** (all stub citations updated in this file): loop `83-91` →
   `114-120`; `run` `:99` → `:144`; `export` `:104-115` → `:169-190`; `busyHint`
   `:150-152` → `:288-289`; export button `:317-321` → `:317-324`; `MainActivity`
   pending fields `:55-60` → `:53-60`, picker `:67-79` → `:74-87`.
4. **Unchanged:** the SAF picker contract (`CreateDocument("text/markdown")`,
   `MainActivity.kt:75`), the pending-request `rememberSaveable` fields
   (`MainActivity.kt:53-60`), and the "request was lost" guard (`:87`, verified clean
   in audit §4).

## P3 — orb-gate exemption for export (R-05)

### The decision (Glenn's — do not build either shape without his call)

**Shape A (recommended by the audit): exempt export from the orb gate.**
Export touches only `memoir.snapshot()` — read-only against the vault
(`core/MemoirStudio.kt:470-491`, `snapshot()` at `data/MemoirDatabase.kt:359-360`) —
and holds no orb state, so it need not be orb-gated at all. Two implementation
variants, both within Shape A; **A1 is recommended**:

- **A1 (recommended): gate flag on the command.** Add a `gated: Boolean = true` field
  to the private `Command` data class (`ui/MemoirViewModel.kt:38`) and a matching
  parameter on `run()` (`:144`, default `true` so every existing caller is unchanged).
  The loop (`:114-120`) becomes: execute unconditionally when `!command.gated`, else
  keep the current IDLE-only behaviour. `export()` (`:169-190`) calls
  `run(gated = false) { ... }`. Everything else — `Dispatchers.IO` execution,
  `MemoirStudio.operation` error surfacing, the success reply, staging/verification —
  is untouched. Smallest diff; keeps the one error path.
- **A2 (acceptable alternative): launch like `exportBackup`.** `export()` launches
  directly on `viewModelScope.launch(Dispatchers.IO)` (the `:196-215` precedent)
  instead of `run {}`. Only acceptable if the body still delegates to
  `MemoirStudio.writeExport` (so `operation()` still owns error state and the
  "Exported …" reply) — do **not** replicate `exportBackup`'s direct `_state`
  writes, which would fork the export error path in two.

The export button in `ui/ManuscriptScreen.kt:317-324` is unchanged under Shape A.

**Shape B: disable the export button while the orb is busy.**
In `ui/ManuscriptScreen.kt:322`, change `enabled = !state.loading` to also require the
orb to be IDLE (`state.orb == OrbState.IDLE` — `state` is the `StudioState` the screen
already receives; `orb` is `core/MemoirStudio.kt:44`, synced at
`ui/MemoirViewModel.kt:111`), with a caption explaining why it is disabled
("Voice Orb is busy — tap Stop to interrupt", reusing `CommandGate.busyHint`,
`ui/MemoirViewModel.kt:288-289`). No `MemoirViewModel.kt` change.
This is a one-line-class change, but it leaves the silent-drop hazard in place for
every other `run {}` command — a dropped `importModel`, `distill`, or `submit` still
vanishes with only a snackbar hint. It also leaves the race where the orb leaves IDLE
between the tap and the command's execution (picker round-trip); the button can only
gate the tap, not the delivery.

### Acceptance criteria (either shape)

1. With the orb in `SPEAKING` (or any non-IDLE state), tapping export after picking a
   destination either (A) writes the file and shows the "Exported …" reply, or
   (B) the button is disabled with a visible reason and no SAF picker opens.
2. A dropped command never vanishes silently: any command that is not executed
   surfaces an error in `state.error` (or, for shape B, is uninvocable by construction).
3. No other `run {}` command changes behaviour under the chosen shape (shape A: only
   export is exempted; shape B: only the export button gains gating).
4. The staged-write guarantees from P2 are unchanged: staging file verified before the
   first SAF byte, mid-copy failure still deletes a newly created partial file, a
   pre-existing replaced file is never deleted.
5. Tests (from the audit plan, unchanged):
   - A ViewModel test driving `export()` while the orb is `SPEAKING` asserting the
     write still happens (shape A) or the button is disabled with a reason (shape B).
   - A regression test that a dropped command surfaces an error instead of vanishing.
   - Existing export tests stay green (golden fixture
     `android/app/src/test/kotlin/com/sovereign/memoirforge/editor/MemoirExporterGoldenTest.kt`,
     streaming test `MemoirExporterStreamingTest.kt`).

### Exact file sites (main `13e67e9`)

- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/MemoirViewModel.kt:38-39`
  (`Command`, channel), `:111` (orb sync), `:114-120` (command loop + IDLE gate),
  `:144` (`run`), `:169-190` (`export`), `:196-215` (`exportBackup` bypass precedent),
  `:288-289` (`CommandGate.busyHint`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/ManuscriptScreen.kt:317-324`
  (export request construction + button; `enabled = !state.loading` at `:322`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/MainActivity.kt:53-60`
  (pending-export `rememberSaveable` fields), `:74-87` (SAF picker + pending consumption;
  `model.export(request, uri, newlyCreated = true)` at `:86`).
- `android/app/src/main/kotlin/com/sovereign/memoirforge/core/MemoirStudio.kt:44`
  (`StudioState.orb`), `:470-491` (`writeExport` — read-only against
  `memoir.snapshot()`), `:523-556` (staging + write/read failure distinction).

### Non-goals

- No change to the orb state machine, the voice controller, or any other `run {}`
  caller. No change to staging, verification, or failure wording (P2, closed).
- No new export format: this spec is the gate fix only. The fan-out (P6–P11) is
  gated on D1/D8 and is specified separately; whichever shape Glenn picks, the
  future PDF/EPUB/DOCX exports go through the same `export()` entry point and inherit
  the exemption automatically under Shape A (flag that in the P6 spec's wiring
  section — do not re-decide it there).
