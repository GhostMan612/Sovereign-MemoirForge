# Sovereign MemoirForge — Master Work Orders

All Kotlin and Python source files MUST prepend the Sovereign DNA header, contain complete top-to-bottom implementations (zero partial snippets), and omit conversational or TODO comments.

## WO-001 — Phase 1: Seed-First Data, Repositories & Push-to-Talk Vertical Slice

### Scope & Target Files
1. `android/build.gradle.kts`, `android/app/build.gradle.kts`, `android/app/src/main/AndroidManifest.xml`
   - Application ID: `com.sovereign.memoirforge`, `minSdk = 26`, `targetSdk = 35`, `android:allowBackup="false"`.
   - Permissions: `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`.
2. `etl/build_seed_db.py` -> bundle generated `lexical_seed.db` into `android/app/src/main/assets/lexical_seed.db`.
3. `android/app/src/main/kotlin/com/sovereign/memoirforge/data/MemoirDatabase.kt` & `LexicalRefDatabase.kt`
   - Implement exact schemas from `schema/memoir_v1.sql` and `schema/lexical_ref_v1.sql` using SQLite WAL + FTS5.
   - Keep `lexical_seed.db` strictly read-only.
4. `android/app/src/main/kotlin/com/sovereign/memoirforge/persona/PersonaStore.kt`
   - Materialize default `soul.md`, `intent.md`, `memory.md` into `filesDir/persona/` on first run.
   - Buffer Settings edits behind an explicit `apply()` call; expose stable SHA-256 prefix hash for KV-cache invalidation.
5. `android/app/src/main/kotlin/com/sovereign/memoirforge/ai/DeterministicInterviewerEngine.kt`
   - Phase 1 implementation of `MemoirLlmEngine` using deterministic heuristics (vague-anchor detection + `entity_mentions` year conflict check + FTS5 recall) emitting valid `InterviewerAction` objects so UI and Voice Orb can be tested before native GGUF JNI lands in `WO-003`.
6. `android/app/src/main/kotlin/com/sovereign/memoirforge/ui/OrbScreen.kt`, `VaultScreen.kt`, `PersonaSettingsScreen.kt`
   - Jetpack Compose UI bound directly to real SQLite repositories (zero hardcoded mock lists).
   - Push-to-talk + text fallback input writing real `sessions` and `utterances` rows, triggering `EVALUATING` -> `PROBE` / `ECHO_BACK`.

### Strict Do-Not Boundaries
- Do NOT bundle any `.gguf` binary or native `llama.cpp` JNI in `WO-001`.
- Do NOT merge `memoir.db` and `lexical_ref.db` into a single SQLite file.
- Do NOT reload engines on individual Settings keystrokes.

### Objective Exit Criteria
- `python3 etl/build_seed_db.py` passes with exit code 0 and verifies all FTS5 tables.
- `./gradlew testDebugUnitTest` passes with 100% green tests covering:
  - `memoir.db` CRUD, FTS5 utterance search, and year-conflict detection in `entity_mentions`.
  - `lexical_seed.db` crutch-word and sensory-verb queries.
  - `PersonaStore` buffered edit + hash change behavior.
  - `OrbState` sequential state machine transition invariants.
- `./gradlew assembleDebug` produces a clean debug APK.

---

## WO-002 — Phase 2: Physical Moto G (2025) Compile Gate & Hands-Free Voice Orb

### Scope & Target Files
1. `android/app/src/main/kotlin/com/sovereign/memoirforge/voice/AudioVaultRecorder.kt`
   - Records raw user turns to `filesDir/memoir_vault/audio/session_<id>_<ts>.m4a` (AAC-LC, 16 kHz mono) and links path/timestamps to `utterances`.
2. `android/app/src/main/kotlin/com/sovereign/memoirforge/voice/AndroidVoiceEngines.kt`
   - Concrete `VoiceSttEngine` (Android `SpeechRecognizer` / offline pack fallback) and `VoiceTtsEngine` (Android `TextToSpeech` with instant barge-in cancellation).
3. `android/app/src/main/kotlin/com/sovereign/memoirforge/voice/VoiceOrbController.kt`
   - Enforces sequential `IDLE -> LISTENING -> EVALUATING -> SPEAKING -> IDLE` transitions, pause-triggered evaluation, and audio focus teardown on `onStop` / Home press.
4. Deterministic deep-link launch hook (`memoirforge://orb`, `memoirforge://vault`, `memoirforge://settings`) for repeatable ADB screenshot verification.

### Objective Exit Criteria
- `./gradlew testDebugUnitTest assembleDebug` green.
- Installed on connected Moto G (2025) via explicit `adb -s <serial> install -r`.
- Verified via `adb logcat` (zero fatal exceptions, zero SQLite/linker errors) and real device screenshots of Orb, Vault, and Persona Settings screens.
