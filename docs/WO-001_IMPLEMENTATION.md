# WO-001 — Implementation & Verification

## Delivered architecture

- **Build:** LexiForge's Gradle 8.9 wrapper, AGP 8.7.2, Kotlin/Compose compiler 2.0.21, Compose BOM 2024.10.01, Material3, Java 17 bytecode, minimum API 26, target/compile API 35. The local reference has no version catalog; its dependency versions are mirrored directly. Room/KSP, network clients, and the native LLM toolchain are not needed for this slice.
- **Canonical assets:** `syncReferenceAssets` packages the unchanged SQL schemas, default persona Markdown, and interviewer action schema. The deterministic ETL builds and bundles the lexical seed and verifies all three FTS5 tables.
- **SQLite:** AndroidX's bundled SQLite 2.5.0 supplies consistent FTS5 support across Android versions. `memoir.db` uses WAL, foreign keys, non-destructive version checking, and parameterized queries. `lexical_ref.db` is a separate seed copy opened with SQLite's read-only flag and `query_only`.
- **Repositories:** Sessions, immutable source turns, chapters, editable scenes with source IDs, entities/pseudonyms, timeline mentions, and unresolved loops. Deleting a session containing source turns is prohibited by the repository. Mutable scene edits never rewrite source utterances.
- **Timeline checks:** A unique named event with differing years is flagged. Person age/year pairs are compared for inconsistent inferred birth years with one year of birthday tolerance. Merely mentioning the same person or place in different years is not a contradiction. Automatic mention capture requires exactly one known name and one distinct year per sentence; ambiguous statements are not guessed.
- **Interviewer:** Seed-backed vague-anchor and sensory-summary probes, typed contradiction actions, FTS5 recall, chronological open-loop prompts, exact short RAW echoes, and quiet PORCH behavior. Actions serialize to the existing JSON contract; long RAW previews are losslessly chunked into valid actions.
- **Persona:** First-run materialization of `soul.md`, `intent.md`, and `memory.md`; buffered edits and discard; explicit Apply; length-framed SHA-256; same-directory atomic file replacement and a recovery journal for interrupted applies. The existing deterministic engine instance receives the new prefix only on Apply, not on keystrokes.
- **UI:** Orb capture/transcript/presets, lexical coaching and recall; Vault sources, chapters/scenes, cast/pseudonyms, and explicit loop resolution; Persona buffered editors and prefix status. Commands execute serially off the UI thread, preserving edit order.
- **Privacy:** Backups disabled, including explicit Android 12+ exclusions for cloud backup and device transfer across credential/device-protected storage. No Internet permission, network clients, cloud recognizer fallback, bundled model, or llama.cpp/JNI integration.

## Phase boundaries

Push-to-talk uses Android's **on-device** speech recognizer only on API 31+ devices that expose it. An unavailable recognizer or language pack produces a text fallback, never a request to a cloud recognizer. Dictation fills an editable draft; the author reviews it and chooses **Save turn** before it becomes an immutable source. The recognizer is released before evaluation and cancelled on lifecycle stop or navigation.

Phase 1 does not record original audio. RAW/POLISHED readback is an explicitly labelled on-screen preview, not TTS. Deterministic distillation joins original turns without inventing prose; users can edit the separate scene.

The prefix hash/generation contract is exercised now; actual tokenizer budgeting, native prefix re-encoding, and performance measurements require WO-003's GGUF engine. Free-form persona Markdown is persisted but does not replace the deterministic engine's coded heuristics. WO-002 retains the physical-device smoke gate, `.m4a` capture, spoken playback, VAD, and instant barge-in.

## Verification

From the repository root:

```sh
python etl/build_seed_db.py
cd android
./gradlew testDebugUnitTest assembleDebug
```

Windows uses `.\gradlew.bat` with `JAVA_HOME` pointing to JDK 17 or 21. Gradle 8.9 should not be launched with JDK 25.

JVM repository and end-to-end tests run against real SQLite/JDBC with FTS5, not mocked records. The Android adapter is compiled into the APK; Android's bundled native driver and platform speech behavior still require WO-002 device verification. Coverage includes:

- Session/manuscript/cast/open-loop persistence, validation, foreign keys, rollback, reopen behavior, and source preservation.
- All mutable FTS5 triggers, safe search input, seed crutch/sensory/Proust queries, and reference read-only enforcement.
- Event and person age/year conflicts, known-name mention capture, and ambiguity rejection.
- Buffered persona edits, no-op hashes, Apply-only invalidation, persistence, and interrupted-apply recovery.
- All 25 Orb state transition pairs, the full sequential cycle, cancellation, and barge-in contract.
- Deterministic interview actions, JSON serialization, RAW chunking, end-to-end capture/distill/edit/readback, hardware ceilings, and manifest/source contracts.

Outputs:

- APK: `android/app/build/outputs/apk/debug/app-debug.apk`
- HTML report: `android/app/build/reports/tests/testDebugUnitTest/index.html`
- JUnit XML: `android/app/build/test-results/testDebugUnitTest/`

The GitHub Actions workflow regenerates/verifies the seed and runs the JVM tests plus APK assembly on JDK 17.

## Local gate results — 2026-12-04

- Host: Windows, JBR 21.0.11.
- `python etl/build_seed_db.py`: exit 0; 65,536-byte seed bundled; lexical, utterance, and scene FTS5 checks passed. Repeated generation produced identical bytes.
- `gradlew.bat clean testDebugUnitTest assembleDebug lintDebug --console=plain --no-daemon`: exit 0; all 53 tasks executed successfully.
- JVM: **96 tests across 10 suites; 0 failures, 0 errors, 0 skipped**.
- Lint: **0 errors**; 12 non-blocking warnings for pinned dependency/target versions and the optional monochrome launcher icon.
- APK: **17,188,514 bytes**; SHA-256 `b68839bcba7fc37ebf07348704d0353b90a30e35f9ede616b58ece4000e4f461`.
- Packaged schemas and seed match the canonical files. The merged manifest disables backup and includes the Android 12+ extraction rules; it has no Internet permission. No GGUF is packaged.
- Physical installation, native SQLite runtime behavior on Moto G, and speech-provider availability have **not** been device-verified; those remain WO-002 gates.

The local SDK XML-version warning and a recoverable Kotlin daemon startup retry did not prevent the clean build from succeeding.
