# Sovereign MemoirForge

Offline-first native Kotlin Android autobiographical memoir studio modeled directly on the **Sovereign LexiForge** architecture (`Mind-Body-Soul` static KV-prefix cached GGUF runtime + pre-computed SQLite FTS5 lexical engine), specialized for hands-free voice interviewing, sensory memory recall, living timeline & cast tracking, and voice-preserving memoir prose craft.

## Current status — WO-007 and WO-008 closed (data-integrity/privacy/seed hardening, barge-in capture hygiene, M-01 tab-switch preservation, zero-INTERNET model acquisition); JVM tests, lint and 16 KB ELF gates green in CI; 0 open PRs/issues; see `docs/REPO_STATE.md` for the live head and counts

- Compose Orb, Vault, Manuscript, and Settings screens use real private SQLite repositories.
- Text input works on every supported device. Voice turns are captured once as private AAC `.m4a` clips; on Android 13+ the saved audio is transcribed by the on-device recognizer after a pause, without a second microphone client or cloud fallback.
- Original turns are append-only through the repository. Distillation creates separate, source-linked chapter/scene drafts; polishing and export never rewrite the original wording.
- Persona changes remain buffered until **Apply**, which persists all three files and re-encodes only the static KV prefix on the resident engine.
- The Markdown export is not a backup: it holds no audio, no cast or mention data, and no open questions unless their appendices are on — and without the verbatim appendix it holds none of your original dictated wording. Uninstalling MemoirForge permanently deletes the private vault; there is no cloud backup. Take a binary backup regularly and keep the file somewhere safe.
- Hands-free interviewing, pause detection, offline RAW/POLISHED TTS, barge-in, Home-stop teardown, and original-clip playback are implemented (WO-002).
- Native GGUF inference with exact tokenizer budgeting, static KV-prefix caching, constrained JSON actions, and deterministic fallback is implemented (WO-003); see `docs/WO-003_IMPLEMENTATION.md` and `docs/benchmarks/wo-003-moto-g-2025.md`.
- The Manuscript workbench adds chapter/scene editing, the cast dossier, contradiction/open-loop radar, pseudonym Markdown export, the LexiForge prose coach, and the Proust prompt deck (WO-004); see `docs/WO-004_IMPLEMENTATION.md`.
- Deep links: `memoirforge://orb`, `memoirforge://vault`, `memoirforge://manuscript`, `memoirforge://settings` (legacy `://persona` alias).

## Architectural Lineage (Reference: Sovereign LexiForge)

- **Package / App ID:** `com.sovereign.memoirforge`
- **Target Hardware Baseline:** Motorola Moto G (2025) — Android 16 / API 36 device with Android 15 / API 35 target SDK, 4 GB RAM (`TIER_4GB_COMPACT`, CPU-only 2-thread inference, `<= 1.1 GB` GGUF ceiling, 2048 context window, ADPF thermal guard).
- **Hard Data Isolation:** Read-only `lexical_ref.db` (dictionary, sensory verbs, crutch words, Proust recall prompts) is strictly isolated from mutable `memoir.db` (sessions, verbatim utterances, chapters, scenes, cast, timeline mentions, open loops) and `filesDir/memoir_vault/audio/`.
- **Cognitive Stack:** `filesDir/persona/` (`soul.md`, `intent.md`, `memory.md`) pinned via static KV-prefix caching so interviewer persona edits re-encode the prefix without unloading the model.

## Package Layout

- `docs/MASTER_BLUEPRINT.md` — Phase 0 invariants, Voice Orb state machine, memory graph, and hardware guardrails.
- `docs/WORK_ORDERS.md` — Scoped work-order specs for local coding agents (`WO-001` onward).
- `schema/memoir_v1.sql` — Mutable user vault, manuscript, cast, timeline, and FTS5 schema.
- `schema/lexical_ref_v1.sql` — Read-only lexical craft and Proust prompt reference schema.
- `manifests/assets_manifest.json` — Visual orb state and micro-SFX manifest contract.
- `manifests/interviewer_actions_schema.json` — Constrained JSON action schema for the GGUF interviewer.
- `persona_templates/` — Starter `soul.md`, `intent.md`, and `memory.md` cognitive files.
- `etl/build_seed_db.py` — Deterministic Phase 1 seed generator (`lexical_seed.db`) + schema verification.
- `android/` — Android application, Gradle wrapper, repositories, deterministic engine, Compose screens, and JVM tests.
- `docs/WO-001_IMPLEMENTATION.md` — Build instructions, runtime boundaries, and verification coverage.
- `docs/WO-002_IMPLEMENTATION.md` — Voice architecture, D: environment setup, physical-device gate, and QA evidence.
- `docs/WO-003_IMPLEMENTATION.md` — Native GGUF engine, KV-prefix cache, model import, and benchmark evidence (`docs/benchmarks/`).
- `docs/WO-004_IMPLEMENTATION.md` — Manuscript workbench, cast/radar, pseudonym export, prose coach, and UX restraint (`docs/qa/wo-004/`).
- `docs/AUDIT_REPORT_WO005.md` — WO-005A hostile audit findings; `docs/WO-005_REMEDIATION.md` — WO-005B close-out.
- `scripts/` — D:-pinned build (`wo003-build.ps1`), 16 KB ELF verification (`wo003-verify-elf.ps1`), WO-003 benchmark (`wo003-benchmark.ps1`), and device-smoke QA (`wo002-device-smoke.ps1`, `wo004-device-smoke.ps1`).

## Build & Verification

Use JDK 17 or 21, Android SDK platform 35, and build-tools 35.0.0. Configure `JAVA_HOME` and `android/local.properties` (`sdk.dir`) or `ANDROID_HOME`; local configuration is ignored by Git.

From the repository root:

```sh
python3 etl/build_seed_db.py
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows, run `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug` from `android/`, or use `.\scripts\wo003-build.ps1` from the repository root. It pins Gradle/Android user homes, temporary files, caches, and build intermediates to D:, then copies the distributable APK to the normal path. GitHub Actions (`.github/workflows/ci.yml`) runs the same ETL verification, JVM tests, lint, debug assembly, and 16 KB ELF/`zipalign -P 16` checks on push and pull requests.

The ETL command generates the seed, enforces the toolchain-independent logical-dump manifest, and re-bundles the asset only when its logical content differs; `python3 etl/build_seed_db.py --check` verifies the manifest and the bundled asset without writing anything. Gradle packages the canonical schemas and persona templates directly from the root directories. The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`; JVM test reports are in `android/app/build/reports/tests/testDebugUnitTest/`.
