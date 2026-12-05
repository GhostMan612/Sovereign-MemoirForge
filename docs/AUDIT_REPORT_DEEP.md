# Deep Adversarial Audit — Post-Release (main @ d73a788)

**Scope:** Full read-only sweep of main Kotlin/C++/JNI, UI wiring (screen → ViewModel → Studio → DB/engine),
dead-code/stub detection, plus live end-to-end exercise on the Moto G (`ZT4222BMWN`).
**No code was modified.** This report is the only file created.

## Verdict

**PASS WITH FINDINGS** — no P0/P1 blockers, no stubs/placeholders/TODOs in production code, and every
headline feature is genuinely wired end-to-end (see E2E evidence). The flaws found are UX-honesty,
wiring-completeness, and polish issues accumulated across WO-001→005B + the asset drop.

**Counts:** P1 = 0 · P2 = 5 · P3 = 6

## Live E2E evidence (this audit session)

- Fresh JVM suite execution: **26 suites / 205 tests / 0 failures** (`testDebugUnitTest` re-run forced).
- Native benchmark harness (debug-only `BenchmarkActivity`, current APK, real Qwen2.5-0.5B GGUF):
  verified-existing model via startup SHA rehash; cold load 812 ms wall / `model_load_count=1`;
  prefix encode 164 tokens in 6,387 ms native; native cache hit **0 ms**; changed Apply 168 tokens;
  cold/warm turns `LLAMA_CPP` (~9.8 tok/s); **cancel 174 ms → `GGUF_CANCELLED`**; post-cancel recovery
  turn `LLAMA_CPP` with `model_load_count` still **1**; peak RSS 708,884 KiB; thermal 1.
- Device smoke (deep links orb/vault/manuscript/settings): clean — 0 crashes, 0 app linker errors
  (the single `dlopen failed` line is the benign `ApexCodecsLazy` Vorbis probe, decoder created OK),
  0 SQLite exceptions; new gold theme/tab backgrounds/preset icons visually verified.
- Release APK dex scan: **no `BenchmarkActivity`** (debug isolation intact). No secrets found in main sources.

## Findings

### P2 — should fix

| ID | Finding | Evidence |
| --- | --- | --- |
| DEEP-P2-01 | Micro-SFX misfire on non-voice paths: listen chime plays for typed-text submit, saved-clip retry, and readback (all transition through LISTENING from IDLE); probe chime plays at distill start because `distill()` walks LISTENING→EVALUATING→SPEAKING→DISTILL with no actual speech | `OrbScreen.kt:71-81` (state-only trigger); `VoiceOrbController.kt:112,127,135,146-148` |
| DEEP-P2-02 | Residual cancellation TOCTOU: Kotlin re-checks its epoch after budgeting (`LlamaCppMemoirEngine.kt:206`) then calls JNI; native captures its epoch at entry (`jni.cpp:340-341`). A cancel landing in the gap between the Kotlin check and native entry is adopted as the new operation epoch and generation proceeds | `LlamaCppMemoirEngine.kt:206-215`; `jni.cpp:340-341` |
| DEEP-P2-03 | Round launcher icons shipped but never referenced: `android:roundIcon` is absent, so every `ic_launcher_round` asset (incl. the adaptive round XML) is dead weight — lint `UnusedResources` | `AndroidManifest.xml:15-23`; `res/mipmap-anydpi-v26/ic_launcher_round.xml`; lint report |
| DEEP-P2-04 | “Native GGUF distillation” label overclaims: the model only supplies title/open-loops; polished prose is always the deterministic baseline join, even on the native route | `LlamaCppMemoirEngine.kt:290`; route text `MemoirStudio.kt:205` |
| DEEP-P2-05 | Prose-coach suggestions are nonsense for abstract/vague phrases: any non-hedge phrase falls back to the first sensory verbs, so tapping a suggestion replaces e.g. “i was scared” with “flicker” / “it was crazy” with “glint” | `ProseCoachAnalyzer.kt:48-63` (sensory fallback + take(4)) |

### P3 — hygiene / completeness

| ID | Finding | Evidence |
| --- | --- | --- |
| DEEP-P3-01 | Manuscript dialogs close and clear input before the async write result is known; a failed save loses the typed chapter/scene text (error banner only) | `ManuscriptScreen.kt:126` (fields cleared on click), `:398`, `:480` (dialogs dismissed on save click) |
| DEEP-P3-02 | Dead production APIs: `MemoirStudio.cancelListening` has zero callers; `beginListening` is test-only; repository deletes/renames/searches (`deleteChapter`, `deleteScene`, `deleteEntity`, `deleteOpenLoop`, `renameSession`, `searchScenes`, `searchLexemes`) are test-only — there is no delete/rename anywhere in the UI | `MemoirStudio.kt:105-106`; `MemoirDatabase.kt:42,119,157,180,224,314`; `LexicalRefDatabase.kt:36` |
| DEEP-P3-03 | ViewModel command queue silently drops commands received while the voice orb is non-IDLE (no error surfaced if a race beats the UI disabled states) | `MemoirViewModel.kt` init command loop (`if IDLE …` else discard) |
| DEEP-P3-04 | Obsolete `mipmap-anydpi-v26` folder at minSdk 26 (lint `ObsoleteSdkInt`) duplicates the pre-existing `mipmap-anydpi` adaptive icon with the old vector foreground; merge the bundle icon into `mipmap-anydpi` and drop the qualified folder | Lint report; `res/mipmap-anydpi-v26/ic_launcher.xml` vs `res/mipmap-anydpi/ic_launcher.xml` |
| DEEP-P3-05 | Fragile `tts!!` force-unwraps in the TTS engine (currently guarded by generation/chunk-empty checks, but one refactor away from an NPE on the main thread) | `AndroidVoiceEngines.kt:259`, `:283` |
| DEEP-P3-06 | CI action deprecation debt: Node 20 actions and `setup-java@v4` warnings on every run — will force-migrate soon; bump to current majors | GitHub Actions run annotations (47497422158) |

## Verified clean (adversarial negatives)

- **No stubs/placeholders/TODOs:** zero `TODO/FIXME/XXX/placeholder/not-implemented` hits in main sources. The only `= Unit` bodies are framework listener callbacks (`RecognitionListener`, `UtteranceProgressListener`) and the intentional `NoVoiceOnsetMonitor` fallback (`VoiceOrbController.kt:22-25`), plus interface defaults (`MemoirLlmEngine.kt:45`, `NativeMemoirBridge.kt` `ensureLoaded` trigger).
- **No empty catch blocks;** `runCatching` uses are scoped to resource release, rollback, and the engine fallback ladder.
- **Wiring trace:** every screen callback in `MainActivity` resolves to a real ViewModel/Studio/DB/engine implementation (preset/session/submit/mic/stop/retry/distill/echo, entity/scene/resolve/world-play, manuscript CRUD/export/grill, persona edit/apply/discard/import, hands-free/echo-setup in Settings). One exception class: the test-only APIs in DEEP-P3-02.
- **Voice pipeline:** recorder → AAC decode → segmented on-device STT → Studio submit (voiceManaged) → TTS with generation-tagged callbacks, barge-in onset gate, and Home-stop teardown all traced and consistent; `checkCurrent` token discipline prevents stale callbacks from acting.
- **Data path:** parameterized SQL throughout; FTS input token-sanitized; sources validated as USER utterances; export is a pure snapshot read; lexical DB opened read-only + `query_only`.
- **Native:** entry-epoch cancellation verified live (174 ms cancel + recovery, load count 1); thread/context cache keys now include threads; release logging gated (release build + ELF verified at WO-005B).
- **DNA headers & hygiene:** contract test green (all `.kt/.cpp/.py` headers, no bundled GGUF); `res/raw/*.ogg` is the sole intentional audio-binary exception via `.gitignore` whitelist.

## Recommended remediation order

1. DEEP-P2-01 — drive SFX from intent (voice-turn events), not raw orb state.
2. DEEP-P2-03 + DEEP-P3-04 — add `android:roundIcon`, merge anydpi-v26 into mipmap-anydpi.
3. DEEP-P2-02 — pass the Kotlin epoch into JNI (or capture-and-compare at the bridge boundary) to close the check/entry gap.
4. DEEP-P2-04 — relabel native distillation honestly (or let the model draft prose with baseline fallback).
5. DEEP-P2-05 — restrict sensory-verb suggestions to weak-verb hits; abstract/vague hits get coaching tips only.
6. DEEP-P3-01…06 — dialog result handling, dead-API prune or delete-UI wiring, command-drop feedback, `tts` local-val refactor, CI action bumps.

*End of deep audit. No code was edited; fixes await authorization.*
