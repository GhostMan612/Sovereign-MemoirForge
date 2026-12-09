# Sovereign MemoirForge — Phase 0 Master Blueprint

## 1. Product Vision & Core Loop

Sovereign MemoirForge is an offline-first, hands-free autobiographical interviewer and memoir workbench. Instead of staring at a blank page, you talk to a **Voice Orb** that actively listens, transcribes locally, preserves your raw voice clips in an immutable vault, interrupts gently when details are vague or timelines clash, reads back what you just said (raw or polished), and distills sessions into chapters enhanced by LexiForge-grade lexical craft tools—without flattening your natural voice.

## 2. Non-Negotiable Architectural Invariants

1. **Read-Only Reference vs. Mutable Vault Split:**
   - `lexical_ref.db` (read-only asset/download): sensory verbs, crutch words, synonyms, etymology/cadence cues, and era-tagged Proust prompts. Updating lexical data never touches user stories.
   - `memoir.db` (mutable SQLite WAL + FTS5): sessions, verbatim `utterances`, edited `scenes`, `chapters`, `entities`, `entity_mentions`, and `open_loops`.
   - `filesDir/memoir_vault/audio/`: raw compressed `.m4a` (AAC) voice clips linked by `utterances.audio_path` (the vault recorder and confinement rule accept `.m4a` only; `.ogg` is not read). Raw utterances are append-only primary sources; AI polishing writes exclusively to `scenes`.
2. **Sequential Voice Orb State Machine (4 GB RAM Safe):**
   - On `TIER_4GB_COMPACT` (Moto G 2025, ~1.2–1.8 GB usable AI RAM), STT, GGUF inference, and TTS must never peak concurrently.
   - Allowed transitions: `IDLE -> LISTENING -> EVALUATING -> (LISTENING | SPEAKING) -> DISTILL -> IDLE`.
   - **Barge-In Rule:** During `SPEAKING`, lightweight VAD monitors for user voice onset and cancels TTS immediately, snapping back to `LISTENING`.
3. **Buffered Persona Edits & Static KV-Prefix Cache:**
   - `filesDir/persona/` holds `soul.md`, `intent.md`, and `memory.md`.
   - Settings editors buffer changes behind an explicit **Apply** action; applying re-encodes the static KV prefix without unloading the GGUF model (matching LexiForge PR #6 behavior).
   - Exact tokenizer budget trimming guarantees persona + FTS5 recall + the current turn never exceed the 2048-token ceiling.
4. **Constrained JSON Interviewer Contract:**
   - The local GGUF model outputs strictly structured JSON matching `manifests/interviewer_actions_schema.json` (`LISTEN_MORE`, `PROBE`, `ECHO_BACK`, `LOG_METADATA`, `FLAG_CONTRADICTION`).
   - Deterministic Kotlin heuristics run *before* LLM evaluation to detect vague anchors (`"that guy"`, `"back then"`, `"some place"`) and `entity_mentions` year/age conflicts.
5. **Privacy & Sovereignty:**
   - `android:allowBackup="false"` on the app manifest so private life stories and raw voice clips never auto-upload to cloud backups.
   - **Pseudonym Vault:** Every `entities` row stores `real_name` and optional `pseudonym`; export pipelines support one-tap deterministic pseudonym substitution.
   - Zero required cloud calls; optional future cloud escalation stays strictly opt-in behind `MemoirLlmEngine`.

## 3. Grilling Presets (`intent.md` Modes)

- **`PORCH` (Late-Night Porch Talk):** Loose, associative, minimal interruption; lets long rambles breathe before asking one grounding question.
- **`INVESTIGATIVE` (Fact & Gap Hunter):** Pushes back on timeline jumps, skipped motives, and contradictions flagged by `entity_mentions`.
- **`SENSORY` (Show, Don't Tell Coach):** Interrupts summary statements (*"I was furious"*, *"it was a rough winter"*) to pull concrete weather, smells, music, clothing, and verbatim dialogue.
- **`CHRONOLOGICAL` (Chapter Builder):** Steers systematically through life eras and unresolved `open_loops`.

## 4. LexiForge Lexical Craft Bridge

When distilling a session into a `scenes` draft (or editing manually):
- **Crutch-Word Scanner:** Flags user-specific and general filler words from `lexical_ref.db` (`crutch_words`) without rewriting slang or intentional voice markers.
- **Sensory Verb & Synonym Shelf:** Surfaces stronger concrete verbs and LexiForge-style synonym/etymology cards on tap.
- **Dual-Layer Readback:** User can ask the orb to read back either `RAW` (exact `utterances.verbatim_text`) or `POLISHED` (`scenes.polished_md`) and approve, revise, or re-record.

## 5. Phased Delivery Roadmap

- **Phase 0 (Complete):** Blueprint, schemas, JSON manifests, persona templates, seed ETL, and Kotlin contracts.
- **Phase 1 (`WO-001`):** Seed-first `lexical_seed.db` + `memoir.db` repositories, persona prefix manager, and push-to-talk/text vertical slice with automated JVM tests.
- **Phase 2 (`WO-002`):** Early physical compile & smoke gate on Moto G (2025) + Voice Orb VAD/STT/TTS barge-in loop and `.m4a` audio vault capture.
- **Phase 3 (`WO-003`, Complete):** Native GGUF `llama.cpp` JNI integration, static KV-prefix benchmarks on Moto G (2025), and full lexical pack import. Native distillation extracts title/open loops only; scene prose remains deterministic and voice-preserving.
- **Phase 4 (`WO-004`, Complete):** Entity/timeline graph UI, contradiction & `open_loops` radar, Pseudonym Vault Markdown export, and UX restraint pass.
- **Phase 5 (`WO-005`, Complete):** Hostile read-only audit (WO-005A), CI gate, and green-light remediation (WO-005B).

## 6. Media / FFmpeg licensing

MemoirForge ships no FFmpeg. There is no `ffmpeg` / `FFmpegKit` surface in
`android/` or any Gradle file, and no native audio processing beyond
llama.cpp (GGUF inference) and `MediaCodec` decode. That absence is
deliberate, and the rule for the day it stops being true is recorded here so
it is a decision, not a discovery at release:

- If FFmpegKit is ever adopted, it must be the **LGPL build** with H.264
  offloaded to `MediaCodec`. Verify no `--enable-gpl` in the build
  configuration: bundling a GPL build (e.g. `full+gpl` with libx264) would
  trigger GPLv3 across the whole app.
- A GPL build requires a deliberate relicense of MemoirForge to GPLv3.
  MemoirForge is MIT-licensed today, so that relicense is **Glenn's call** —
  it is not made by adopting the dependency.
- The rule is enforced, not just written: `ProjectContractTest`
  fails the JVM suite if `ffmpeg_kit` or `gpl: true` appears in any Gradle
  file. (The `META-INF/LGPL2.1` packaging exclusion is unrelated and does
  not trip the guard.)
