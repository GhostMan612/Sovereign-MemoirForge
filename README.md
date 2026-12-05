# Sovereign MemoirForge

Offline-first native Kotlin Android autobiographical memoir studio modeled directly on the **Sovereign LexiForge** architecture (`Mind-Body-Soul` static KV-prefix cached GGUF runtime + pre-computed SQLite FTS5 lexical engine), specialized for hands-free voice interviewing, sensory memory recall, living timeline & cast tracking, and voice-preserving memoir prose craft.

## Phase 2 Voice Orb

- Compose Orb, Vault, and Persona screens use real private SQLite repositories.
- Text input works on every supported device. Voice turns are captured once as private AAC `.m4a` clips; on Android 13+ the saved audio is transcribed by the on-device recognizer after a pause, without a second microphone client or cloud fallback.
- Original turns are append-only through the repository. Distillation creates separate, source-linked chapter/scene drafts; the deterministic Phase 1 engine preserves the original wording.
- Persona changes remain buffered until **Apply**, which persists all three files and invalidates the stable SHA-256 prefix.
- Hands-free interviewing, pause detection, offline RAW/POLISHED TTS, barge-in, Home-stop teardown, and original-clip playback are implemented in WO-002. Device smoke verification is a separate required gate; see its current status in `docs/WO-002_IMPLEMENTATION.md`.
- Native GGUF, exact tokenizer budgeting, and KV-prefix execution remain WO-003.

## Architectural Lineage (Reference: Sovereign LexiForge)

- **Package / App ID:** `com.sovereign.memoirforge`
- **Target Hardware Baseline:** Motorola Moto G (2025) — Android 15, 4 GB RAM (`TIER_4GB_COMPACT`, CPU-only 2-thread inference, `<= 1.1 GB` GGUF ceiling, 2048 context window, ADPF thermal guard).
- **Hard Data Isolation:** Read-only `lexical_ref.db` (dictionary, sensory verbs, crutch words, Proust recall prompts) is strictly isolated from mutable `memoir.db` (sessions, verbatim utterances, chapters, scenes, cast, timeline mentions, open loops) and `filesDir/memoir_vault/audio/`.
- **Cognitive Stack:** `filesDir/persona/` (`soul.md`, `intent.md`, `memory.md`) pinned via static KV-prefix caching so interviewer persona edits re-encode the prefix without unloading the model.

## Package Layout

- `docs/MASTER_BLUEPRINT.md` — Phase 0 invariants, Voice Orb state machine, memory graph, and hardware guardrails.
- `docs/WORK_ORDERS.md` — Scoped `WO-001` and `WO-002` execution specs for local coding agents.
- `schema/memoir_v1.sql` — Mutable user vault, manuscript, cast, timeline, and FTS5 schema.
- `schema/lexical_ref_v1.sql` — Read-only lexical craft and Proust prompt reference schema.
- `manifests/assets_manifest.json` — Visual orb state and micro-SFX manifest contract.
- `manifests/interviewer_actions_schema.json` — Constrained JSON action schema for the GGUF interviewer.
- `persona_templates/` — Starter `soul.md`, `intent.md`, and `memory.md` cognitive files.
- `etl/build_seed_db.py` — Deterministic Phase 1 seed generator (`lexical_seed.db`) + schema verification.
- `android/` — Android application, Gradle wrapper, repositories, deterministic engine, Compose screens, and JVM tests.
- `docs/WO-001_IMPLEMENTATION.md` — Build instructions, runtime boundaries, and verification coverage.
- `docs/WO-002_IMPLEMENTATION.md` — Voice architecture, D: environment setup, physical-device gate, and QA evidence.

## Build & Verification

Use JDK 17 or 21, Android SDK platform 35, and build-tools 34.0.0. Configure `JAVA_HOME` and `android/local.properties` (`sdk.dir`) or `ANDROID_HOME`; local configuration is ignored by Git.

From the repository root:

```sh
python etl/build_seed_db.py
cd android
./gradlew testDebugUnitTest assembleDebug
```

On Windows, run `.\gradlew.bat testDebugUnitTest assembleDebug` from `android/`.

For the WO-002 Windows environment, use `.\scripts\wo002-build.ps1` from the repository root instead. It pins Gradle/Android user homes, temporary files, caches, and build intermediates to D:, then copies the distributable APK to the normal path.

The ETL command generates and verifies the seed, then copies it to `android/app/src/main/assets/lexical_seed.db`. Gradle packages the canonical schemas and persona templates directly from the root directories. The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`; JVM test reports are in `android/app/build/reports/tests/testDebugUnitTest/`.
