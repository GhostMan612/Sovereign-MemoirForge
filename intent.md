# intent.md — Sovereign-MemoirForge

What this repo is for, and what "done" means. Read after `soul.md`.

## The repo in one paragraph

Sovereign-MemoirForge (`GhostMan612/Sovereign-MemoirForge`, public) is
an offline-first native Kotlin Android autobiographical memoir studio,
modeled directly on the Sovereign LexiForge architecture: a
Mind-Body-Soul static KV-prefix cached GGUF runtime plus a
pre-computed SQLite FTS5 lexical engine. Package
`com.sovereign.memoirforge`. It interviews the user hands-free by
voice, keeps the original dictated wording append-only in a private
vault, distills it into source-linked chapter/scene drafts, and
exports honest Markdown — never rewriting the originals, never
touching the cloud.

Target hardware baseline: Motorola Moto G (2025) — Android 16 / API 36
device, API 35 target SDK, 4 GB RAM (`TIER_4GB_COMPACT`, CPU-only
2-thread inference, ≤ 1.1 GB GGUF ceiling, 2048 context window, ADPF
thermal guard). If it does not run well on that phone, it is not done.

## Vision

A person should be able to speak their life story aloud, hands-free,
and end up with a real book — without surrendering their words to a
server, a subscription, or a format they cannot leave. The vault is
theirs, on their device, in the open: original turns append-only,
every draft traceable to the utterance it came from, every export
labelled for exactly what it does and does not contain.

## Scope — what the repo does

- **Voice Orb** (`voice/`, `ui/`): hands-free interviewing, pause
  detection, barge-in, on-device STT/TTS, Home-stop teardown, original
  clip playback. Lifecycle stops keep the partial clip; user stops
  delete it and say so.
- **Vault** (`data/`, `schema/memoir_v1.sql`): private SQLite
  `memoir.db` (sessions, verbatim utterances, chapters, scenes, cast,
  timeline mentions, open loops) strictly isolated from read-only
  `lexical_ref.db` and from `filesDir/memoir_vault/audio/`.
- **Manuscript workbench** (`editor/`, `ui/`): chapter/scene editing,
  cast dossier, contradiction / open-loop radar, pseudonym Markdown
  export, LexiForge prose coach, Proust prompt deck.
- **On-device AI** (`ai/`): native GGUF inference with exact
  tokenizer budgeting, static KV-prefix caching, constrained JSON
  actions, deterministic fallback; shared model store in
  `Documents/.Sovereign_GGUFs` via SAF, fd-load, SHA-256 before first
  load.
- **Backup / restore** (`data/BackupRestoreManager.kt`): binary
  backup (`VACUUM INTO` snapshot + `manifest.json` + ZIP), staged
  restore with automatic rollback, integrity gate with a rotating
  last-known-good copy, seed-swap validation.
- **Publishing pipeline**: atomic staged SAF export with SHA-256
  verification, golden-fixture export tests, ETL integrity gate with
  a checked-in seed manifest.

## Non-goals — what the repo does NOT do

- **No cloud, ever.** No sync, no account, no server copy of the
  vault. Uninstalling permanently deletes the private vault; the app
  says so in the README, on the export card, and in Settings.
- **No print fan-out until D1/D8 are decided.** PDF, EPUB, DOCX,
  front matter, TOC, cover, and bundled fonts exist only as
  build-ready specs in `docs/specs/doc-publishing-p6-*.md` through
  `p11-*.md`. Markdown-only is the shipped reality; the fan-out is
  Glenn's decision, not a quiet build.
- **No whisper.cpp migration until D8 is decided.** STT stays
  platform on-device `SpeechRecognizer` (API 33+). The laptop build
  spec is `docs/specs/whisper-cpp-laptop-build.md`.
- **No encrypted backup (`.sbk`) until D6 + KDF are decided.**
  No at-rest encryption until M-05 is decided. The vault is plaintext
  at rest today; the specs say so plainly.
- **No social, no sharing, no marketplace.** This is a private
  studio, not a publishing platform.

## What "done" means

1. **The code is real and tested.** JVM tests green in CI
   (`testDebugUnitTest`); lint clean; debug APK assembles; 16 KB ELF
   alignment and `zipalign` checks pass. CI is the gate — there is no
   Android SDK on this VM, so a local "it builds" claim is untested.
2. **The merge rule held.** Draft PR, CI green on the head, PR
   MERGEABLE/CLEAN, draft marked ready, squash-merge, branch pruned
   only after the merge commit is confirmed on main. See `soul.md`.
3. **The record matches the code.** `docs/REPO_STATE.md` refreshed
   to the new main; audit findings re-verified against live code, not
   asserted from memory; decisions recorded as open until Glenn
   calls them.
4. **The user is never lied to by the app.** Exports say what they
   are (the Markdown export is not a backup); failures say what
   happened (render vs write, incomplete vs complete); a dropped
   export is a known open defect (R-05 / EX-02), not a silent success.

## How work is organized

- `docs/MASTER_BLUEPRINT.md` — Phase 0 invariants, Voice Orb state
  machine, memory graph, hardware guardrails.
- `docs/WORK_ORDERS.md` and `docs/WO-00*.md` — scoped execution
  specs (WO-001 through WO-006; WO-004 complete, WO-005B and WO-006
  closed).
- `docs/specs/` — 17 build-ready specs for decision-gated work; the
  real decisions live here, not in PR bodies.
- `docs/qa/runs/` — one JSON run record per QA run (QA D15, decided).
- `docs/handbooks/` — placed masterbook PDFs with README fit sections.
- The three 5 Dec audits (doc-publishing, backup/restore,
  multimedia) are **NOT RECONCILED** — see `memory.md` for the
  R-1 (8 Dec) re-verification state. The 8 Dec adversarial audit
  (`docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md`) had its 12 prioritized
  findings closed by WO-007 and WO-008; its minor findings remain. The
  remaining work is decision-gated, device-only, or workflow-scope —
  not unbuilt code anyone forgot.
