# Spec: whisper.cpp JNI laptop build (D8 — decision pending)

- **Status:** DRAFT SPEC — laptop work, not built. No code in this PR.
- **Base:** `origin/main` (see PR base SHA).
- **Decision:** **D8 (Multimedia) is Glenn's call and is NOT made here.** This spec presents
  both options — (A) migrate dictation to whisper.cpp, (B) stay on platform
  `SpeechRecognizer` — with the evidence for each, and picks neither. Do not start the
  build until Glenn calls D8.
- **Why this is a laptop spec:** this VM has no Java/Android SDK and no NDK, so no Gradle
  run, no native compile, and no device test is possible here. Every build, link, and
  device check below runs on Glenn's laptop (Android SDK + NDK) and the Moto G 2025.
  Nothing in this spec may be claimed as built or verified until CI is green on the
  implementation PR and the device checks in §9 pass.

## 1. Current state (verified in code at `feea689`, carried forward to current main)

- **STT today is platform on-device `SpeechRecognizer` (API 33+).**
  `voice/AndroidVoiceEngines.kt:47` (`AndroidVoiceSttEngine`, :46–215): the dictation
  clip is a saved `.m4a`, decoded by `voice/AacPcmDecoder.kt` to 16 kHz mono PCM16 and
  fed to the recognizer through a `ParcelFileDescriptor` pipe as `EXTRA_AUDIO_SOURCE`
  (:116), with `EXTRA_PREFER_OFFLINE, true` (:114) and `createOnDeviceSpeechRecognizer`
  (:74). The contract is `VoiceSttEngine` (`voice/VoiceOrbContract.kt:58`).
- **whisper.cpp is NOT built.** Zero `whisper` hits in `android/` and `docs/`
  (re-confirmed by the audit coordinator at `a41024b`). There is no VAD model, no
  `abort_callback`, no JNI transcription to cancel, no Whisper model file anywhere.
- **Onset monitor is NOT the ASR feed.** `voice/AndroidVoiceOnsetMonitor.kt` is a real
  `AudioRecord` 16 kHz mono PCM16 gate (:31–36), RMS 2200 over 4 × 32 ms frames (:52–53),
  AEC attached (:40–42), source `VOICE_COMMUNICATION` (:34). It runs only while the orb
  is speaking, to hear the user *over* TTS. It stays `VOICE_COMMUNICATION` under either
  D8 option — the book's `VOICE_RECOGNITION` advice targets the ASR feed, not the gate.
- **The ASR feed is the defect D8 inherits.** `voice/AudioVaultRecorder.kt:121–128`
  captures the dictation clip with `MIC` + 32 kbps AAC. Pack 6 wants 16 kHz mono PCM16
  captured with `VOICE_RECOGNITION`. The consolidated multimedia audit files this as
  major M-02 (V-02 + S-06): the onset monitor got the careful source choice; the
  dictation clip — the audio that is actually transcribed — did not. A whisper.cpp
  migration whose accuracy premise is clean PCM cannot land on the current feed. The
  M-02 fix (option (b): `AudioRecord` `VOICE_RECOGNITION` PCM capture) is a
  **prerequisite** for option A, not part of it; it also benefits option B.
- **Native toolchain (verified).** NDK **27.0.12077973**
  (`android/app/build.gradle.kts:17`); CMake 3.22.1 (CI installs `cmake;3.22.1`,
  `.github/workflows/ci.yml:36`); C++17 (`-std=c++17`,
  `android/app/build.gradle.kts` cmake block). The 16 KB page-size flag is already on
  every native target: `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`
  (`android/app/src/main/cpp/CMakeLists.txt:10,39`); WO-006 verified all 8 packaged
  arm64 libraries at `0x4000` and `zipalign -P 16` passing. **Cite the flag, not the
  version** (book error E2: NDK r28+ vs r27+ is a red herring — the flag is the
  requirement, and it is already met).
- **GGUF is the in-repo precedent for everything native.** `android/app/src/main/cpp/`
  holds exactly two files: `CMakeLists.txt` (FetchContent llama.cpp, SHA-pinned tag
  `b1b770d90d94cad9e9ea5b993bdbc383a522fb28`, `:14–20`) and `jni.cpp`. The native
  cancel epoch is real: single `std::mutex` (`jni.cpp:30`), `epoch.fetch_add(1)`
  (`jni.cpp:406–411`), Kotlin-side `cancelledSince()` checks
  (`ai/LlamaCppMemoirEngine.kt:140, 156, 177, 190, 203, 246, 260`), measured cancel
  174 ms (WO-006 gates). Thread cap is a hardcoded precedent:
  `EngineHardwareLimits.MAX_THREADS = 2` (`LlamaCppMemoirEngine.kt:340`), enforced by
  `require(cpuThreads in 1..MAX_THREADS)` (:45).
- **Model delivery already has the staging shape — for GGUF, via SAF import.**
  `ai/ModelStorageManager.kt`: `ApprovedModel` + `ModelCatalog` object (:14–38) pin
  the approved model (id, file name, exact `sizeBytes = 491_400_032L`, SHA-256,
  license, source revision, download URL); `import()` (:66–116) stages to `.import`,
  streams SHA-256, checks exact size + GGUF magic bytes, `fd.sync()`, then
  `ATOMIC_MOVE` + `REPLACE_EXISTING`; sidecar `.verified.json` is written by the same
  atomic helper (:140–150); `installed()` re-verifies size, magic, sidecar, and full
  SHA-256 (:51–64). There is **no HTTP download channel, no Range resume, and no
  `StatFs` free-space check** — none exists because the channel is a user-picked SAF
  file, not a download.
- **Oboe is NOT a dependency.** Zero `oboe`/`Oboe` hits in `android/`. Do not add it
  speculatively (§5).
- **Do not conflate with the Tagger.** The Tagger transcribes through FFmpegKit's
  whisper filter with FP32 `base.en`. That is the Tagger, NOT MemoirForge. MemoirForge
  ships no FFmpeg and no FFmpegKit; this migration is a native whisper.cpp JNI build
  with Q5_1 models, not a filter invocation. The Tagger's FP32 `base.en` choice must
  not be copied here — §4 explains why Q5_1 is the pick.

## 2. The D8 decision (Glenn — not made here)

| | Option A — Migrate to whisper.cpp | Option B — Stay on platform SpeechRecognizer |
|---|---|---|
| **What changes** | Native whisper.cpp JNI engine replaces `AndroidVoiceSttEngine` as the `VoiceSttEngine` implementation (behind a flag; platform engine kept as fallback). Model downloaded/imported once, transcribed fully offline on-device. | Nothing ships. M-02's source/codec fix (option (a): `VOICE_RECOGNITION` + raised AAC bitrate) still lands — it improves the platform feed too. |
| **For** | No dependence on the platform recognizer or its offline language pack; deterministic behaviour across devices; timestamps + language detection available; the GGUF precedent proves the JNI + epoch + mutex shape works in this repo; VAD chunking + silence trim (audit m-07) become first-class instead of bolted on. | Zero new native surface, zero new model-delivery channel, zero new permissions, zero new binary size; platform recognizer already tolerates the current feed; no 60 MB model to ship, verify, or update; no JNI crash surface in the voice path. |
| **Against** | ~60 MB model to download/verify/store + ~180–260 MB RSS budget to verify on a 4 GB phone; new JNI crash surface (a native crash in `whisper_full()` kills the app, not just the turn); new HTTP download channel with Range resume to build and test; model-update story to own; needs M-02 option (b) PCM capture first. | Accuracy is whatever the platform recognizer does on Glenn's device, with no tuning lever; offline language-pack availability is OEM-dependent (`prepareOffline` already has an API-34 vs pre-34 split, `AndroidVoiceEngines.kt:158-221`); no timestamps, no language detection; segmented-session machinery is already dead code (audit m-01). |
| **Cost if wrong** | A JNI engine that must be maintained, updated, and kept under the 16 KB ELF gate forever; rollback is a flag flip, but the model files and download channel stay. | None — the status quo, plus the M-02 fix that helps either way. |
| **What this spec does** | §§3–9 are the build plan for A, written so it can start the day D8 lands. | §8 lists the B work (M-02 option (a) + m-01 + m-06) so B is also shovel-ready. |

**Recommendation recorded, not decided:** the audit's position is that A is worth
building *only after* M-02 option (b) lands and the `n_threads` benchmark (§6) is run —
the migration's accuracy premise (clean PCM) and its performance premise (2 threads
beat 4 on this SoC) are both unmeasured today. That is a sequencing recommendation,
not a D8 call. Glenn decides.

## 3. Files to create / modify (option A)

### 3.1 New files

| File | Purpose |
|---|---|
| `android/app/src/main/cpp/whisper_jni.cpp` | **New, separate from `jni.cpp`.** Do not extend the GGUF `jni.cpp` — the two engines have different lifetimes, different cancel semantics, and different crash surfaces; one file per engine keeps a Whisper native crash attributable. Exports: `nativeInit(modelPath) → handle`, `nativeTranscribe(handle, pcmPath, params) → json`, `nativeRequestAbort(handle)`, `nativeFree(handle)`. Holds the `std::atomic<bool> cancelFlag`, the `whisper_context*`, and the single native mutex (§7). |
| `android/app/src/main/cpp/whisper_params.h` (optional) | Only if the JNI file grows past ~300 lines: the `whisper_full_params` construction (language `en`, `translate=false`, `n_threads`, `abort_callback` wiring). Otherwise keep it in `whisper_jni.cpp`. Do not over-split. |
| `voice/WhisperSttEngine.kt` | Kotlin engine implementing `VoiceSttEngine` (`voice/VoiceOrbContract.kt:58`), mirroring `AndroidVoiceSttEngine`'s public shape: `startListening(clip, onPartial, …)` → transcript or error, `cancelImmediately()` that bumps the generation, calls `nativeRequestAbort()`, and closes the PCM source. Must preserve the clip-kept-on-failure contract (§7): every failure mode leaves the clip as `pendingClip` with typed-transcription fallback. |
| `voice/WhisperModelCatalog.kt` **or** extend `ai/ModelStorageManager.kt` | One new `ApprovedModel` entry per model (§4), in the same `ModelCatalog` object shape (`ai/ModelStorageManager.kt:25-38`). Prefer extending the existing object over a new file — one catalog, one pinning discipline. New file only if the Whisper entries need fields `ApprovedModel` lacks (e.g. `quantization`, `expectedRssMb`) — then add the fields to `ApprovedModel` with defaults, don't fork the type. |
| `voice/WhisperModelDownloader.kt` (or `ai/WhisperModelDownloader.kt`) | HTTP download channel (§5): `HttpURLConnection` with `Range` resume, `.tmp` staging in `filesDir/models`, streaming SHA-256, `StatFs` 2× free-space gate, `fd.sync()` + `ATOMIC_MOVE` publish, magic-bytes check (`ai/GgmlModelMagic.kt` — GGML magic `0x67676d6c`, verified REA P3-7; do not use the GGUF `GGUF` magic). SAF user-import of a `.bin` reuses `ModelStorageManager.import`'s shape directly — no new code for that path beyond the catalog entry. |
| `voice/WhisperVadChunker.kt` | Silence trim + chunking (audit m-07, now a migration blocker): energy gate over decoded PCM (reuse `VoicePauseDetector` thresholds or a shared energy-gate function), trim leading/trailing sub-threshold audio, chunk on pauses into Whisper-sized segments with timestamps. Never feed dead air — untrimmed silence is the hallucination trigger ("Thank you for watching" on dead air). Pure Kotlin, JVM-testable with synthetic PCM. |
| `ui/WhisperModelScreen.kt` (or a section in the existing settings tab) | Model management UI (§8): list installed/available Whisper models, download progress + resume, verify status, delete, storage used. Wired from the existing settings tab (`MainActivity.kt:192` → `PersonaSettingsScreen`; add a "Speech models" section there or a new tab entry — laptop decision at build time, do not invent a new navigation pattern here). |
| `voice/WhisperSttEngineTest.kt`, `voice/WhisperVadChunkerTest.kt`, `voice/WhisperModelDownloaderTest.kt` | JVM tests (§9). Synthetic PCM fixtures (Pack 9 shape); fake `HttpURLConnection`/fake file channel for the downloader; fake JNI bridge for the engine (same `FakeBridge` pattern as `LlamaCppMemoirEngineTest`). |

### 3.2 Files to modify

| File | Change |
|---|---|
| `android/app/src/main/cpp/CMakeLists.txt` | Add `FetchContent_Declare(whisper_cpp …)` with a **SHA-pinned tag** (same discipline as llama.cpp `:14–20` — pin a commit SHA, not a branch, not `master`). Add `add_library(memoirforge_whisper SHARED whisper_jni.cpp)` with the **same** `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384` link options (`:39`). Keep `CMAKE_CXX_STANDARD 17` — Oboe 1.11 requires C++17 from source, and the repo already builds C++17, so no toolchain change is needed even if Oboe is added later. Do not touch the llama target. |
| `android/app/build.gradle.kts` | **Only if Oboe is adopted (§5):** add the Oboe Prefab dependency (see §5 for the version pin — 1.11.2, re-verified at build time). No change needed for the AudioRecord path. Do not bump `ndkVersion` — 27.0.12077973 stays (§1). |
| `voice/AndroidVoiceEngines.kt` | Keep `AndroidVoiceSttEngine` as the platform implementation and the fallback. Add the engine-selection seam: `VoiceOrbController` receives its `VoiceSttEngine` by construction (it already does — verify the injection point at build time), and a settings flag (default: platform) selects `AndroidVoiceSttEngine` vs `WhisperSttEngine`. Do not delete the platform engine in the migration PR — rollback is a flag flip. |
| `voice/AudioVaultRecorder.kt` | **Prerequisite, separate PR (audit M-02 option (b)):** `AudioRecord` `VOICE_RECOGNITION` 16 kHz mono PCM16 writer (WAV or raw PCM in the vault). The Whisper engine reads PCM directly; `AacPcmDecoder` stays as the legacy-`.m4a`-clip decoder. Do not start the Whisper PR until M-02(b) is merged or the migration PR includes it explicitly with Glenn's call. |
| `voice/AacPcmDecoder.kt` | No change for new clips (Whisper reads PCM directly). Keep as the legacy-clip path. If a foreign clip fails the 16 kHz check, the migration must **resample instead of rejecting** — today the check throws (`:24-26`); add the resample step here or in `WhisperVadChunker` (laptop decision; record it in the PR). |
| `core/MemoirStudio.kt` / `ui/MemoirViewModel.kt` | Wire model-download progress + errors into the existing `run {}` command channel and status/error surfaces. Model download is a Studio operation (same `operation` Mutex — §7 single-flight). Do not add a second mutex. |
| `docs/MASTER_BLUEPRINT.md` | Record the D8 outcome once Glenn calls it, the model choice (§4), the `n_threads` benchmark result (§6), and the download URL + SHA-256 pins. The spec is not the record — the blueprint is. |
| `.github/workflows/ci.yml` | **Do not touch from this VM** (token cannot touch workflow files). The laptop PR must add: the new native target to the 16 KB ELF `readelf` gate (it globs `lib/arm64-v8a/*.so`, so the new `.so` is covered automatically — verify, don't assume), and a JVM-test run for the new test files (covered automatically by `testDebugUnitTest` — verify). File this as a laptop checklist item, not a change in this spec. |

### 3.3 Files explicitly NOT touched

- `android/app/src/main/cpp/jni.cpp` — GGUF engine stays as-is. The Whisper JNI is a
  separate file (§3.1) so a Whisper crash is attributable and the GGUF epoch wiring is
  not disturbed.
- `voice/AndroidVoiceOnsetMonitor.kt` — stays `VOICE_COMMUNICATION` + AEC (§1).
- `voice/VoiceOrbController.kt` — no logic change; it already takes its engines by
  construction and already funnels every exit through `invalidateResources()`. Only
  the injected engine instance changes.
- `ai/LlamaCppMemoirEngine.kt` — the GGUF engine is untouched; the single-flight
  discipline is shared at the `MemoirStudio.operation` Mutex level (§7), not by editing
  the GGUF engine.

## 4. Model choice — Q5_1 (verified against the handbook, not assumed)

- **Primary: `ggml-base.en-q5_1.bin`, ~60 MB.** Pack 6's pick. English-only (`base.en`
  — the app is English-only; do not ship the multilingual `base` and pay the size for
  languages the app never transcribes). Q5_1 is the quantized format cutting model size
  and RAM 2–3× with minimal WER loss (handbook Pack 6). RSS budget **~180–260 MB, to
  verify on device** (handbook note) — on a 4 GB Moto G this fits alongside the GGUF
  engine only because of the single-flight guard (§7); measure it, don't assume it.
- **Fallback: `ggml-tiny.en-q5_1.bin`, ~32 MB.** For low-RAM devices and for the
  first device smoke before the base model is downloaded. Same Q5_1 quantization,
  same English-only scope.
- **Do NOT copy the Tagger's model.** The Tagger uses FP32 `base.en` through FFmpegKit's
  whisper filter. FP32 is the wrong quantization for a 4 GB phone (larger, slower,
  hotter), and the filter's model compatibility with Q5_1 is unverified. MemoirForge's
  pick is Q5_1, native JNI, no FFmpeg.
- **Source + pinning.** Source: `ggerganov/whisper.cpp` releases (or the Hugging Face
  mirror the laptop verifies at build time). **SHA-256 values are NOT in this spec and
  must not be invented here** — the laptop records the SHA-256 from the release page
  at build time and pins it in the `ModelCatalog` entry exactly the way the GGUF model
  is pinned (`ai/ModelStorageManager.kt:30-35`: exact `sizeBytes` + `sha256` +
  `sourceRevision`). A model entry without a pinned SHA-256 must not merge.
- **Magic-bytes check — VERIFIED (REA P3-7, 9 Dec 2026).** The whisper `.bin` (GGML) magic is `0x67676d6c` — the first four bytes on disk are `6c 6d 67 67` ("lmgg"), which read little-endian is `0x67676d6c`. Verified live in Voxscribe source 8 Dec 2026 (REA pass 3, Worker C: `GGML_MODEL_MAGIC = 0x67676d6c` in `Keys.kt`, compared against the first four bytes little-endian by `ModelHelper.kt`); a Codeberg re-read on 9 Dec was blocked by an HTTP 429, so the 8 Dec live read stands as the verification. The check lives in `ai/GgmlModelMagic.kt` (`hasGgmlMagic`, JVM-tested, unwired — no whisper catalog entry exists yet to call it). The downloader checks it before publish, mirroring `hasGgufMagic` (`ModelStorageManager.kt:154`). Magic is format identification only — it does NOT replace the SHA-256 bar: a catalog entry still needs a pinned SHA-256 + exact `sizeBytes` before it merges (none recorded yet — do not invent them).

## 5. Download + install channel

Copy the GGUF staging shape (`ModelStorageManager.kt:66-116`) and add the two pieces it
lacks:

1. **HTTP download with Range resume (new — no repo implements it).**
   `HttpURLConnection` with `Range: bytes=<downloaded>-`, resuming into the existing
   `.tmp` staging file; verify the server answers `206 Partial Content` (if it answers
   `200`, restart from zero — never append a full body onto a partial file); re-verify
   the streaming SHA-256 over the *whole* file after completion, not just the resumed
   tail. SAF user-import of a `.bin` needs no download code — it reuses
   `ModelStorageManager.import`'s shape (stream → `.tmp`, magic + SHA-256, atomic
   rename).
2. **StatFs free-space gate (new — the GGUF import lacks it; audit m-09).** Before
   opening the stream: `directory.usableSpace >= spec.sizeBytes * 2` (Pack 7's rule;
   the Local AI book says 1.5× — the books disagree and Glenn's call is still open,
   handbook notes §E3 / decision D5; this spec recommends 2×, fails safe, and records
   the choice — do not re-litigate it in the implementation PR). Reuse the
   `StatFs` shape in `core/DeviceConditions.kt:22` or the recorder's `usableSpace`
   lambda (`AudioVaultRecorder.kt:45`). Throw a clear "not enough free space" error
   naming the required bytes *before* the copy starts.
3. **Publish:** `fd.sync()` + `ATOMIC_MOVE` + `REPLACE_EXISTING` + sidecar
   `.verified.json` (same as GGUF); staging deleted in `finally`; install re-verifies
   size, magic, sidecar, and full SHA-256 on every `installed()` call.
4. **Oboe / Prefab — only if needed.** Oboe is not a dependency today, and capture
   via `AudioRecord` (the onset monitor's proven pattern, 16 kHz mono PCM16) is the
   default. Add Oboe **only** if the laptop finds a latency or underrun problem
   `AudioRecord` cannot solve. If added: pin `com.google.oboe:oboe:1.11.2` (current as
   of 23 Nov 2026, verified live 5 Dec 2026 — the handbook's 1.9.3 pin is STALE, do
   not copy it), re-verify the Prefab/CMake surface at build time, and note that 1.11
   requires C++17 from source — already satisfied (§1). Do not add Oboe speculatively
   for a migration whose capture path already works.

## 6. Threads — n_threads = 2 for the Dimensity 6300, with a benchmark step

- **The book's `n_threads = 4` is WRONG for this phone and must not be reintroduced.**
  The Moto G 2025 runs a Dimensity 6300 — **2× Cortex-A76 performance cores + 6×
  Cortex-A55 efficiency cores**. `n_threads = 4` does not mean "4 performance cores";
  two of those threads land on LITTLE cores. The corrected rule (handbook Pack 6) is
  `n_threads = 2`, matching the repo's own precedent
  (`EngineHardwareLimits.MAX_THREADS = 2`, `LlamaCppMemoirEngine.kt:340`).
- **The book's `detectPerformanceCoreCount()` is NOT a real API (error E4).** Do not
  call it; it does not exist. The real approaches are reading
  `/sys/devices/system/cpu/cpu*/topology` (core siblings/capacity) or the hardcoded-2
  precedent this repo already uses. Hardcode 2.
- **Benchmark step (mandatory, on the phone, before the migration PR merges):**
  transcribe the same 60 s golden clip with `n_threads = 2` and `n_threads = 4` on the
  Moto G 2025 and record real-time factor (RTF) + peak RSS for each. `n_threads = 2`
  may beat 4 on RTF, or 4 may still win through the LITTLE cores — measure it, don't
  assume it. Record the numbers in `docs/MASTER_BLUEPRINT.md` and in the
  implementation PR description. If 4 wins by a real margin, the spec's hardcoded 2
  is revisited with numbers in hand — not before.

## 7. Cancellation + single-flight (mirror the GGUF precedent exactly)

- **`params.abort_callback` wired to a `std::atomic<bool>`.** `whisper_jni.cpp` exposes
  `nativeRequestAbort(handle)` setting the flag; `params.abort_callback` polls it;
  the flag is **reset to `false` at the start of every `transcribe()` call** (a stale
  `true` from a previous turn must never abort the next one); `nativeRequestAbort()`
  is called from Kotlin `finally` / `invokeOnCancellation` — the same shape as the
  GGUF epoch bump on cancel.
- **One native mutex.** A single `std::mutex` in `whisper_jni.cpp` so two threads never
  enter the same `whisper_context*`. The GGUF side has exactly this (`jni.cpp:30`).
- **Single-flight across engines.** Whisper + GGUF must share the serialisation
  discipline (Pack 7's "one Mutex gates Whisper + FFmpeg + batch jobs") — in this repo
  that is `MemoirStudio.operation`'s `Mutex` (`MemoirStudio.kt:54,271-288`), which
  already serializes every heavy operation. Model download, model load, and
  transcription are all Studio operations under that Mutex. Do not add a second
  Kotlin mutex. Concurrent heavy ops on a 4 GB phone OOM-kill; the Mutex is the guard.
- **Pack 9 `< 500 ms` abort-latency test.** The STT path has no abort-latency test
  today (audit M-06). The migration PR must add the device-side abort probe:
  `cancel()` mid-transcription → recognizer idle within 500 ms wall time on the Moto G.
  Do not add a JVM latency test — it would assert against the fake and prove nothing.
- **Must not break:** (a) the clip-kept-on-failure contract — every STT failure mode
  today preserves the clip as `pendingClip` with typed-transcription fallback; a native
  crash or abort must not delete the vault clip. (b) The timeout discipline (audit
  M-03): `transcribe()` needs the same deadline discipline, scaled to clip length,
  with the native abort wired into it — otherwise the timeout cancels the Kotlin
  coroutine while `whisper_full()` keeps burning CPU, which is exactly the Pack 7
  failure mode. (c) The VAD precondition: m-07 (silence trim + chunking) becomes a
  migration blocker — never feed dead air to Whisper.

## 8. Settings UI for model management

- New "Speech models" surface in the existing settings tab (`MainActivity.kt:192` →
  `PersonaSettingsScreen`): per-model rows showing installed/available state, size,
  SHA-256 verified badge, download progress with resume, delete (confirmation-gated,
  following the WO-006 delete-confirmation UX pattern), and storage used.
- Download and delete go through the existing `MemoirViewModel.run {}` command channel
  (same orb-gate semantics as every other command — note the audit's m-04 residue: if
  the orb is busy, the command is dropped-with-hint; model download must not be
  silently dropped, so either exempt it or preserve-and-retry per the m-04 decision).
- No new navigation pattern: extend the settings tab, do not invent a new tab or
  activity. Exact layout is the laptop's call at build time; this spec fixes the
  *surface* (what the user can do), not the pixels.
- **Option B work (if Glenn stays on platform STT):** M-02 option (a)
  (`VOICE_RECOGNITION` + AAC bitrate raised to 64–96 kbps), m-01 (segmented-session
  extra → Boolean `true`), m-06 (STT error-code mapping + one automatic retry on
  `ERROR_RECOGNIZER_BUSY`). No model UI, no JNI, no download channel.

## 9. Acceptance criteria (all must pass before the implementation PR merges)

**Build / CI (laptop + CI):**
- [ ] `./gradlew testDebugUnitTest lintDebug assembleDebug` green on the PR head
  (CI run number recorded in the PR description; never "no run yet").
- [ ] New `memoirforge_whisper` `.so` passes the existing CI `readelf` gate (all `LOAD`
  alignments ≥ `0x4000`) and `zipalign -c -P 16 4`.
- [ ] No new lint errors; the 16 KB flag is present on the new native target
  (`CMakeLists.txt` read-back in the PR).
- [ ] JVM tests added and green: catalog pin test (wrong SHA-256 rejected, nothing
  published), downloader resume test (fault mid-download → resume completes, SHA-256
  verifies), VAD chunker tests (synthetic PCM: 5 s leading silence trimmed, chunk
  boundaries on pauses, dead air never fed), engine tests (fake JNI bridge: abort
  mid-transcription → `GGUF_CANCELLED`-equivalent fallback, clip preserved as
  `pendingClip`).

**Device checks (Moto G 2025, Glenn's laptop + phone):**
- [ ] `ggml-base.en-q5_1.bin` (~60 MB) downloads with resume (kill the download
  mid-way, resume, SHA-256 verifies), installs via atomic rename, survives an app
  restart (sidecar re-verified on `installed()`).
- [ ] `n_threads = 2` vs `4` benchmark recorded (RTF + peak RSS for a 60 s golden
  clip, §6). The merged value is the measured winner, or 2 with numbers showing why.
- [ ] A 60 s clip transcribes end-to-end on-device with no network (airplane mode),
  transcript word-error within the laptop's recorded baseline vs platform STT on the
  same clip (record the numbers; no WER target is set in this spec — the baseline is
  the comparison, not a gate).
- [ ] Cancel mid-transcription aborts within **500 ms** wall time (Pack 9 SLA), and
  the clip survives as `pendingClip` for retry/typed transcription.
- [ ] VAD: a clip with 5 s leading silence produces no hallucinated text; a
  silence-only clip produces an empty transcript (not "Thank you for watching").
- [ ] Peak RSS during transcription recorded (budget ~180–260 MB for base.en Q5_1);
  no OOM with the GGUF engine resident (single-flight verified: start a generation,
  start a transcription, second waits or is rejected cleanly — never concurrent).
- [ ] `VOICE_RECOGNITION` + PCM capture (M-02 option (b)) verified recording cleanly
  on the Moto G before the Whisper engine is wired to it.
- [ ] Free-space gate: download with < 2× model bytes free is refused *before* any
  byte is written, with a message naming the required bytes.

**Docs:**
- [ ] `docs/MASTER_BLUEPRINT.md` records the D8 outcome, model choice + SHA-256 pins,
  `n_threads` benchmark numbers, and the download URL.
- [ ] This spec file is updated to "implemented" status (or deleted) when the
  implementation PR merges — a stale spec is worse than no spec.

## 10. What this spec is not

- Not a decision: D8 stays open until Glenn calls it (§2).
- Not a build: no code, no native compile, no Gradle run happened on this VM — and
  none is claimed. The implementation PR is laptop work.
- Not the Tagger's approach: no FFmpeg, no FFmpegKit whisper filter, no FP32 `base.en`.
- Not a re-audit: the findings it cites (M-02, M-03, M-06, m-01, m-06, m-07, m-09,
  m-12) are from the consolidated multimedia audit
  (`~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/multimedia-audit-2026-12-05.md`,
  6 Dec 2026 — NOT RECONCILED, 0 blockers / 10 majors / 19 minors).

## 11. Follow-up — RecognitionService pattern (REA pass 3, P3-8)

- **Source:** soniqo/speech-android, Apache-2.0 — **reusable pattern**
  (REA pass 3 §3, Worker B). License re-verified live 9 Dec 2026: the root
  `LICENSE` file read live (full Apache License 2.0 text, blob
  `c21908585b6183369a7ebc9815fd7856fa24be93`, 10,757 bytes); GitHub API
  `license: Apache-2.0`. Head read live 9 Dec 2026:
  `63a49400d825070b6e26ba4bd4b5e13aba98e407` ("Merge pull request #121 …
  Prepare v0.0.29 release", 2026-12-04). No soniqo code was copied or
  ported; only the pattern is recorded here, in MemoirForge's own terms.
- **Status:** spec-only follow-up note, not a build. Nothing in this spec is
  built by this note. **Do NOT build the recognizer service from this note** —
  D8 is still Glenn's call (§2), and presenting as a system recognizer is a
  separate product decision on top of D8.

### The pattern

soniqo/speech-android ships a custom ONNX Parakeet STT engine **behind the
platform `SpeechRecognizer` API**: it implements Android's
`RecognitionService` so other apps' `SpeechRecognizer` calls are answered by
its own engine instead of the system one. That proves the "custom engine
behind the platform API" pattern — the engine and the platform API are
separable, and a custom engine can present itself as a system recognizer
without the calling app knowing or caring which engine answers.

### What it means for MemoirForge

If the D8 whisper leg (option A) is ever built **and** Glenn later wants it
to present itself as a system recognizer — i.e. other apps' `SpeechRecognizer`
calls route to MemoirForge's whisper engine — the shape is a
`RecognitionService` subclass wrapping `WhisperSttEngine` (§3.1) behind the
platform API. Pattern reference only: no engine code, no dependency, no
service is specified or built here.

Constraints that would apply if it is ever built (recorded now so the
option is not taken up half-specified):

1. The service answers with the same engine the app itself uses — the
   whisper leg (§§3–9), not a second engine. soniqo's engine is ONNX
   Parakeet; that engine does **not** transfer — only the
   RecognitionService shape does.
2. The no-`INTERNET` invariant holds for the service too: a system
   recognizer that phones home would break the offline story for every app
   that calls it, not just MemoirForge.
3. The clip-kept-on-failure contract (§7) and the single-flight discipline
   (§7, `MemoirStudio.operation` Mutex) apply to service calls exactly as
   they apply to in-app transcription — an external caller must never be
   able to run transcription concurrently with the GGUF engine or delete a
   vault clip.
4. Presenting as a system recognizer makes MemoirForge's engine callable by
   other apps. That is a product/permission decision in its own right
   (which apps may call it, what audio leaves the vault, what the service
   declares in the manifest) — Glenn's call, separate from D8 itself. Do
   not fold it into the D8 implementation PR.

### Gate

Waits on **D8** (§2) — and, beyond D8, on the separate system-recognizer
product decision above. If D8 lands as option B (stay on platform STT),
this note closes with the plan: there is no custom engine to present.
