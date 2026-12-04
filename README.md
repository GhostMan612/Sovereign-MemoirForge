# Sovereign MemoirForge

Offline-first native Kotlin Android autobiographical memoir studio modeled directly on the **Sovereign LexiForge** architecture (`Mind-Body-Soul` static KV-prefix cached GGUF runtime + pre-computed SQLite FTS5 lexical engine), specialized for hands-free voice interviewing, sensory memory recall, living timeline & cast tracking, and voice-preserving memoir prose craft.

## Phase 1 Vertical Slice

- Compose Orb, Vault, and Persona screens use real private SQLite repositories.
- Text input works on every supported device. Push-to-talk uses only Android's on-device recognizer on API 31+ when available; otherwise text remains available without cloud fallback.
- Original turns are append-only through the repository. Distillation creates separate, source-linked chapter/scene drafts; the deterministic Phase 1 engine preserves the original wording.
- Persona changes remain buffered until **Apply**, which persists all three files and invalidates the stable SHA-256 prefix.
- Readback is an on-screen RAW/POLISHED preview. Audio vault capture, TTS, hands-free VAD/barge-in, and physical Moto G verification belong to WO-002; native GGUF and tokenizer/KV-cache execution belong to WO-003.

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

## Build & Verification

Use JDK 17 or 21, Android SDK platform 35, and build-tools 34.0.0. Configure `JAVA_HOME` and `android/local.properties` (`sdk.dir`) or `ANDROID_HOME`; local configuration is ignored by Git.

From the repository root:

```sh
python etl/build_seed_db.py
cd android
./gradlew testDebugUnitTest assembleDebug
```

On Windows, run `.\gradlew.bat testDebugUnitTest assembleDebug` from `android/`.

The ETL command generates and verifies the seed, then copies it to `android/app/src/main/assets/lexical_seed.db`. Gradle packages the canonical schemas and persona templates directly from the root directories. The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`; JVM test reports are in `android/app/build/reports/tests/testDebugUnitTest/`.
