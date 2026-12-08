# WO-002 — Local Voice Orb & Audio Vault

## Architecture

- `AudioVaultRecorder`: one `MediaRecorder` microphone owner per turn; MPEG-4/AAC-LC, 16 kHz mono, 32 kbps, app-private `filesDir/memoir_vault/audio/session_<id>_<timestamp>.m4a`. A 64 MiB free-space guard runs before allocating the file or recorder. Abort, failed prepare/stop, and empty clips release the recorder and remove partial files. Completed clips remain immutable.
- Clip metadata stores an absolute private path and clip-relative millisecond bounds (`startMs = 0`, `endMs = monotonic duration`). Recognized USER turns are marked `FUZZY`; their original audio remains authoritative. Text-only turns retain `VERIFIED`.
- A lightweight amplitude pause detector ends a turn after 1.3 seconds of silence following sustained sound. Initial silence times out after 10 seconds; a turn is bounded to one minute.
- **Single-capture STT:** after recording stops, `AacPcmDecoder` decodes that exact `.m4a` to 16-bit, 16 kHz mono PCM. An Android 13+ audio-source pipe feeds Android's on-device `SpeechRecognizer`, with partial results and `EXTRA_PREFER_OFFLINE = true`. The segmented-session contract commits complete segments and finalizes when the PCM source closes; partial text is never promoted silently to a final utterance. No second microphone client competes with `MediaRecorder`, and no cloud recognizer is selected.
- On older Android versions, missing offline providers/packs, denied permission, or recognizer failure, text input remains available. A completed untranscribed clip is kept and can be attached to a typed transcript with **Save turn**. Partial results appear during the post-pause transcription stage, not during the recording stage.
- **Offline speech setup** is an explicit opt-in action using Android's public recognition-support/model-download APIs. It never downloads a GGUF or uploads story audio. Formatting-only locale extensions are stripped before selecting the speech language. **Retry saved transcript** reuses a retained clip without re-recording it; valid, unlinked clips from the active session are recovered after process restart without fabricating a transcript.
- `AndroidVoiceTtsEngine`: offline-only installed voices, `QUEUE_FLUSH`, bounded lossless text chunks, generation-tagged progress callbacks, audio-focus acquisition/release, instant stop, and initialization cancellation. TTS cannot start until STT has stopped and evaluation has returned.
- `VoiceOrbController` owns the runtime state/resource leases. An interview turn runs `IDLE → LISTENING → EVALUATING → SPEAKING → IDLE`; quiet `LISTEN_MORE` actions return through `LISTENING` without inventing a spoken answer. Hands-free mode records the next turn only after TTS completes.
- Tapping the orb or the Interrupt button cancels TTS/focus immediately, invalidates old callbacks, and resumes listening. While hands-free TTS is active, `AndroidVoiceOnsetMonitor` uses only a small PCM/VAD buffer with acoustic echo cancellation; unsupported AEC falls back to tap interruption rather than starting full STT alongside TTS. Onset detection is amplitude-based, not a semantic speech classifier.
- `MainActivity.onStop()` calls full teardown synchronously, not through the command queue: recorder, recognizer, TTS, onset monitor, clip player, and audio focus all stop. Old asynchronous work must finish cancellation before a replacement turn acquires resources. Foreground return does not restart the microphone automatically.
- `AudioVaultPlayer` uses `MediaPlayer` with audio focus and permits only canonical `.m4a` paths directly inside the private audio directory. Vault playback is stopped before recording, TTS, navigation, or Home-stop.
- The original data/FTS/persona layers remain intact. The voice adapter persists USER audio metadata and deterministic ORB replies through the real repositories. Persona editors remain buffered behind Apply.

## UI & navigation

Orb provides state-specific visuals, runtime microphone permission, hands-free toggle, manual finish/stop, barge-in, partial transcripts, retained-clip fallback, and RAW/POLISHED spoken readback. Vault adds play/stop controls for utterances with original audio.

Deep links resolve only the three defined screens and do not accept file paths:

- `memoirforge://orb`
- `memoirforge://vault`
- `memoirforge://settings`

Both cold launch and `onNewIntent` are handled; navigating away stops audio.

## Local environment

Run from the repository root:

```powershell
.\scripts\wo002-build.ps1
```

The script pins all four required environment variables and all build intermediates to `D:\MemoirForge-WO002`:

| Purpose | Location |
| --- | --- |
| `GRADLE_USER_HOME` | `D:\MemoirForge-WO002\gradle` |
| `ANDROID_USER_HOME` | `D:\MemoirForge-WO002\android` |
| `TEMP`, `TMP` | `D:\MemoirForge-WO002\temp` |
| Project cache / Kotlin persistent files | `D:\MemoirForge-WO002\project-cache`, `D:\MemoirForge-WO002\kotlin` |
| Build outputs and reports | `D:\MemoirForge-WO002\build\app` |

JBR 21 is read from the existing C: installation. The build uses in-process Kotlin compilation. Only the requested distributable APK is copied back to `android/app/build/outputs/apk/debug/app-debug.apk`; caches/intermediates are not redirected back to C:. Without the environment override, the normal Gradle/CI layout remains supported.

The script runs `testDebugUnitTest assembleDebug lintDebug`. A clean gate can be requested with:

```powershell
.\scripts\wo002-build.ps1 -Tasks @('clean','testDebugUnitTest','assembleDebug','lintDebug')
```

## Device safety & reproducible evidence

The initially verified device was Motorola **moto g - 2025**, serial **ZT4222BMWN**, running **Android 16 / API 36** (the blueprint's Android 15 is the baseline, not the current installed OS).

```powershell
.\scripts\wo002-device-smoke.ps1 -Serial ZT4222BMWN
```

The script enumerates first, verifies the selected model, and sends every subsequent ADB command with the explicit serial. It installs the APK, launches all three deep links, captures actual PNG screenshots and UI hierarchy XML, and saves package/PID-correlated logcat and a machine-readable summary under `docs/qa/wo-002/`. It does not clear the user's global logcat buffer or replace real screenshots with generated images.

## Final verification — 2026-12-04

- `testDebugUnitTest`: **154 passed**, **0 failures**, **0 errors**, **0 skipped**, across 18 suites. This retains all 96 WO-001 tests and adds 58 WO-002 tests.
- `assembleDebug`: **passed**.
- `lintDebug`: **0 errors**, 14 non-blocking warnings (pinned target/dependencies, intent-filter formatting, storage-stat caution, and optional monochrome icon).
- Final APK: `android/app/build/outputs/apk/debug/app-debug.apk`.
- SHA-256: `4be33bd113eb09ae9c75c78f1d3f311b8d5fb341972c8ab89598c05e2262c0a2`.
- Physical installation and all three deep links: **passed** on `ZT4222BMWN`, Android 16/API 36. Screenshots were captured and visually checked from the real device; the same APK hash is recorded in the JVM and device summaries.
- Logcat: **0 fatal crashes**, **0 application native-loader failures**, **0 SQLite exceptions**. Native `libsqliteJni.so` loaded successfully. Three non-fatal OEM `HWUI` optional-hook `undefined symbol` messages are preserved and counted separately; these are not suppressed or described as a completely warning-free platform log.

The first real audio attempt produced a non-empty private `.m4a`, but the device's on-device speech provider returned `ERROR_LANGUAGE_UNAVAILABLE` (code 13). Audio retention and typed fallback were verified. With the author's approval, the public model-download API displayed Android's **English (US), 62.06 MB** update confirmation, then reported offline `en-US` ready. No private activity/export restriction was bypassed.

The provider also exposed a file-input finalization issue: partial words arrived, but the ordinary final callback was empty. Selecting the platform's segmented-audio-source contract fixed finalization. A retained recording was recovered after APK replacement, transcribed offline without re-recording, persisted as a `FUZZY` USER utterance, and followed by a persisted/spoken ORB response.

Physical audio checks:

- Two completed original clips remained private on the phone; Vault showed source bounds of **4267 ms** and **4352 ms**, with four real USER/ORB rows. No raw clip was pulled to the host or committed.
- Tapping Vault's original-audio control reached **Stop original audio**, verifying native preparation/playback of a saved `.m4a`.
- RAW readback reached the **Interrupt** control while speaking; tapping it reached **Finish turn**/recording. Home then stopped the resumed capture.
- Home during active recording: recording was observed first; after Home/idle, completed clip count remained **2 → 2**, no partial file remained, and no MemoirForge audio-focus entry was held.
- VAD onset sensitivity/AEC quality and long-running hands-free endurance are not benchmarked by this smoke gate. Tap interruption, real offline file transcription, original playback, and lifecycle teardown were exercised.

The prior 96 tests are retained. New tests cover recorder storage/path/lifecycle behavior, every voice pipeline stage, forbidden overlapping starts, tap and voice-onset barge-in, stale callbacks, Home-stop teardown, timeouts, hands-free restart order, retained-clip fallback, pause detection, source metadata persistence, RAW/POLISHED separation, and deep-link routing.

Evidence:

- [Orb screenshot](qa/wo-002/orb.png), [Vault screenshot](qa/wo-002/vault.png), [Persona Settings screenshot](qa/wo-002/settings.png).
- [JVM summary](qa/wo-002/jvm-summary.json) and raw JUnit XML under `qa/wo-002/junit/`.
- [Device summary](qa/wo-002/device-smoke.json), [logcat](qa/wo-002/logcat.txt), [Home-stop](qa/wo-002/home-stop.json), [barge-in](qa/wo-002/barge-in.json).

## Boundaries

No `.gguf` download, native LLM JNI, lexical schema change, or writable lexical reference was added. Actual GGUF tokenizer/KV-prefix execution remains WO-003. Unlinked clips are not deleted automatically or represented as fabricated transcripts; only positive-duration containers from the active recording session are offered for recovery.
