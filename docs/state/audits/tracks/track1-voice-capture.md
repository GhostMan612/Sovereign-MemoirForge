# Track 1 — Voice Capture & Dictation
## GhostMan612/Sovereign-MemoirForge — Multimedia / Whisper lens (Packs 6–7, Pack 9 abort test)

- **Date:** 5 Dec 2026
- **Repo / base:** `GhostMan612/Sovereign-MemoirForge`, main
  `feea689610ecf6184dfb808412d814c6e8e8ea64`
- **Lens:** Multimedia / MediaStore / FFmpeg / Whisper 10-pack (set #47) — notes at
  `~/workspace/research_notes/multimedia-mediastore-ffmpeg-whisper-master-handbook-notes.md`
  (387 lines). In scope: Pack 6 (On-Device Whisper & VAD), Pack 7 (Cancellation &
  Delivery), Pack 9's abort-latency test.
- **Method:** read-only audit against the detached worktree at
  `~/workspace/sovereign-memoirforge-audit-wt-2` (HEAD `feea689`, clean —
  verified by `git status` before writing). No commits, pushes, branches, PRs,
  merges, or modifications to any file in the repo or its clone. The local clone
  at `~/workspace/repos/Sovereign-MemoirForge` was not touched (docs PR branch).
- **Prior work respected:** findings R-01–R-26 from
  `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  are not re-filed. WO-005 remediation closures (P1-01–P1-03, P2-01–P2-17) and
  WO-006 remediation closures (DEEP P2/P3) are not re-filed; WO-006 P3-03
  (busy-orb CommandGate snackbar) is re-verified in code below (§1.5) and holds.
  One genuinely new angle on the R-05 residue is filed as V-07 and is explicitly
  not a re-filing of R-05 itself.

## Verdict: 2 major, 8 minor, 0 blocker

The voice stack is real and mostly careful — the onset gate matches Pack 6's
capture shape, the STT path has a timeout, a generation token, and a real
cancel path, and the GGUF engine already demonstrates the native-cancel pattern
Pack 7 wants. The two majors are both in the capture layer, not the recognizer:
(1) any lifecycle stop — rotation, screen-off, app-switch — aborts the
in-progress recording **and deletes the partial clip**, with no recovery; and
(2) the dictation clip that feeds STT is captured with `MIC` + 32 kbps AAC,
not the book's `VOICE_RECOGNITION` PCM — the one Pack 6 rule that matters for
the ASR feed is violated on the ASR feed itself, while the onset gate (where
the book's rule does *not* apply) is the part that got the careful treatment.
Everything else is minor, including a real wrong-typed Intent extra that kills
the segmented-transcript fallback, and a 45 s STT budget that is shorter than
the 60 s maximum clip.

## 1. Verified clean (checked, holds — do not re-file)

### 1.1 Pack 6 capture shape in the onset monitor — holds exactly

`android/app/src/main/kotlin/com/sovereign/memoirforge/voice/AndroidVoiceOnsetMonitor.kt`:

- 16 kHz mono PCM16: `AudioRecord.getMinBufferSize(16_000, CHANNEL_IN_MONO,
  ENCODING_PCM_16BIT)` (:31); format builder `setSampleRate(16_000)` /
  `CHANNEL_IN_MONO` / `ENCODING_PCM_16BIT` (:35–36).
- RMS gate 2200: `voiced = if (rms > 2200) voiced + 1 else 0` (:52).
- 4-frame ~128 ms gate: 512-sample frames at 16 kHz = 32 ms each
  (`ShortArray(512)`, :45; `READ_BLOCKING` read, :49); `if (voiced >= 4)` (:53)
  fires `onVoice()` once, then `break`s — one-shot, not repeating.
- AEC attached: `AcousticEchoCanceler.create(recorder.audioSessionId)` (:40),
  `setEnabled(true)` required to return 0 (:42).
- Buffer: `maxOf(minimum, 4096)` (:37) — the book wants min×4; 4096 bytes is
  2048 samples ≈ 128 ms, adequate for a 32 ms read loop but not literally the
  book's 4× rule (see note in §1.2 — not filed; the gate loop never blocks on
  buffer space in practice).

### 1.2 VOICE_COMMUNICATION is correct for the gate; VOICE_RECOGNITION belongs on the ASR feed

- The monitor is an **onset gate that runs while the orb is speaking**
  (`VoiceOrbController.kt:266` — `onset.start { … bargeIn() }` during
  `SPEAKING`; stopped at :268 after TTS completes). Echo cancellation is the
  feature, not distortion: the gate must hear the user *over* the orb's own
  TTS output. `VOICE_COMMUNICATION` (`AndroidVoiceOnsetMonitor.kt:34`) is the
  source that keeps AEC meaningful. The book's `VOICE_RECOGNITION` advice
  (Pack 6: it disables OEM AGC/noise suppression, which distorts speech
  features) is written for an **ASR feed**, and this monitor is not one.
- **No ASR feed reuses the onset monitor's stream.** The monitor's
  `AudioRecord` is local to `AndroidVoiceOnsetMonitor`, its samples are
  consumed by the RMS computation and discarded, and nothing else reads that
  stream. The STT feed is a completely separate path: `MediaRecorder` →
  `.m4a` clip on disk → `AacPcmDecoder` → PCM pipe → `SpeechRecognizer`
  (§1.3). The two microphones never run concurrently either — the monitor runs
  only during `SPEAKING`, the recorder only during `LISTENING`
  (`VoiceOrbController.captureLoop`, :193–240).
- The Pack 6 deviation is therefore **not** in the monitor. It is in the
  recorder — filed as V-02.

### 1.3 SpeechRecognizer path — feed, format, timeout, error behaviour — mostly holds

`android/app/src/main/kotlin/com/sovereign/memoirforge/voice/AndroidVoiceEngines.kt`
(`AndroidVoiceSttEngine`, :46–215):

- **How dictation audio reaches STT:** the clip is a saved `.m4a` file, never
  the live mic. `startListening(clip, …)` (:60–63) requires a non-null
  `AudioClip` (`requireNotNull(clip)`, :70 — "An archived recording is
  required"). A `ParcelFileDescriptor` pipe is created (:71); the read end is
  handed to the recognizer as `EXTRA_AUDIO_SOURCE` (:116) and the write end is
  fed by a background decode job (`AacPcmDecoder.decode(source.audioPath,
  output)`, :125). On-device recognizer only: `createOnDeviceSpeechRecognizer`
  (:74), API 33+ gate (:68), `EXTRA_PREFER_OFFLINE, true` (:114).
- **Clip format:** the recorder writes 16 kHz mono AAC
  (`AudioVaultRecorder.kt:123–128` — see V-02). The decoder enforces the STT
  contract twice: container track must be 16 kHz mono (`AacPcmDecoder.kt:27–29`)
  and the decoded output format must be 16 kHz mono PCM16
  (`AacPcmDecoder.kt:45–48`). The recognizer extras declare the same shape:
  channel count 1 (:118), `ENCODING_PCM_16BIT` (:119), sampling rate 16_000
  (:120). No resampling step exists anywhere — none is needed, because the
  whole chain is natively 16 kHz end to end.
- **VAD / silence gating / pre-roll / hangover before STT:** none on the STT
  feed itself (see V-10). What exists is capture-side energy gating:
  `VoicePauseDetector` (`VoicePauseDetector.kt:6–26`, threshold 600, 1300 ms
  silence hangover, 10 s no-speech, 60 s max turn) samples
  `recorder.amplitude()` every 100 ms in `captureLoop`
  (`VoiceOrbController.kt:217–227`). That bounds what is recorded; it does not
  trim what is fed to STT.
- **Timeout:** `withTimeout(45_000) { transcript.await() }`
  (`VoiceOrbController.kt:242`). On expiry the `TimeoutCancellationException`
  is caught in `launchOperation` (:177–178) → `fail("Voice timed out. Any
  completed clip is kept; use text input.")` → `stopNow()` →
  `invalidateResources()` → `stt.cancelImmediately()`. Tested:
  `VoiceOrbControllerTest.sttTimeoutReleasesAudioInsteadOfLeavingAStuckListeningState`
  (advances virtual time 45,001 ms; asserts orb IDLE, recognizer stopped,
  pending clip kept, error set).
- **Error / no-speech behaviour — surfaced, never silent:** recognizer
  `onError` (:104–109) → `cancelImmediately()` + `onError("Offline speech
  stopped (code $error). Audio is kept; type its transcript or check the
  offline language pack.")`; blank result → `complete()` (:78–82) →
  `onError("No transcript was recognized. Audio is kept; type the
  transcript.")`; decode failure (:129–137) → `onError("Cannot transcribe the
  saved clip: … Audio is kept.")`. In every path the clip survives as
  `pendingClip` and the user is offered typed transcription or
  `retryTranscription()` (`VoiceOrbController.kt:135–142`). No silent failure,
  no swallowed error, no automatic retry (see V-09 for the thin part: raw
  codes, no transient-error retry).
- **Stale-callback guard:** every listener callback checks the generation
  token (`if (generation != token) return`, e.g. :96, :99, :107), and
  `cancelImmediately()` bumps `generation` first (:203). Tested:
  `lateSttResultsAfterHomeCannotEvaluateOrSpeak`.

### 1.4 Cancellation on the voice path — Kotlin-level abort is real and prompt

- **STT abort:** `cancelImmediately()` (`AndroidVoiceEngines.kt:202–214`)
  bumps the generation, cancels the decode job, closes both pipe ends
  (`runCatching { reader?.close() }` / `writer?.close()`), then
  `recognizer?.cancel()` + `recognizer?.destroy()`, all under `runCatching`.
  It is called from `stopListening()` (:140), from `invalidateResources()`
  (`VoiceOrbController.kt:279`), and from every error/completion path. No
  equivalent of the GGUF native cancel *epoch* exists here — and none is
  needed, because there is no blocking native call to interrupt: the
  recognizer is an async platform service, not a JNI loop. The one gap is
  unwind latency of the decode job (V-08), not the abort itself.
- **Onset-monitor teardown:** `stop()` (`AndroidVoiceOnsetMonitor.kt:66–77`)
  bumps the generation, cancels the read job, then `stop()` → release AEC →
  `release()` the recorder, each under `runCatching`. The read loop catches
  `IllegalStateException` (:62–64) for the release-while-reading race.
  `start()` calls `stop()` first (:25), so a restart cannot leak the previous
  recorder. `start()`'s `catch (_: Exception) { stop() }` (:65–67) releases
  on any setup failure.
- **Recorder teardown:** `AudioVaultRecorder.abort()` (:99–110) stops and
  releases the backend and deletes the partial file; `finish()` (:78–97)
  releases on success and aborts (with delete) on failure. Every
  `VoiceOrbController` exit funnels through `invalidateResources()` (:274–282),
  which cancels the task, stops the onset monitor, interrupts TTS, cancels
  STT, aborts the recorder, and stops playback — each under `runCatching`.
  Tested: `homeStopImmediatelyTearsDownEveryAudioResource`.
- **GGUF contrast (the Pack 7 reference implementation in this repo):** the
  native cancel epoch is real — `jni.cpp:406–411` (`currentEpoch()` /
  `cancel()` doing `epoch.fetch_add(1)`), single `std::mutex` at `jni.cpp:30`,
  Kotlin-side `cancelledSince()` checks at `LlamaCppMemoirEngine.kt:140, 156,
  177, 190, 203, 246, 260`, and WO-006 measured cancel at **174 ms**
  (`GGUF_CANCELLED`, `docs/WO-006_REMEDIATION.md` final gates). The voice
  path has no measured abort latency and no Pack 9 < 500 ms abort test (V-08).

### 1.5 WO-006 P3-03 (busy-orb CommandGate snackbar) — holds in code

- `MemoirViewModel.kt:78–89`: the command loop still executes only when the
  orb is `IDLE`, but the else-branch now emits
  `CommandGate.busyHint(orb)?.let { _busyHints.tryEmit(it) }` instead of
  dropping silently. `CommandGate.busyHint` (:150–152) returns
  `"Voice Orb is busy — tap Stop to interrupt"` for any non-IDLE state.
- `MainActivity.kt:92–95`: `LaunchedEffect(model.busyHints)` collects the
  flow into `snackbarHostState.showSnackbar(it)`; the `Scaffold` wires the
  host (:97). The hint string itself is pinned by
  `MemoirStudioTest.busyCommandGateExplainsInsteadOfDroppingSilently`
  (`MemoirStudioTest.kt:32–36`).
- **Export is surfaced, not exempt.** The export path still goes through the
  same gated `run {}` (`MemoirViewModel.kt:101–110`), so an export attempted
  while the orb is busy is still dropped — but the user is now told, which is
  what P3-03 closed. R-05 is **not** re-filed. The residue of that fix (the
  dropped export loses the already-picked SAF destination) is a new, narrow
  angle filed as V-07.

### 1.6 Zero-hit verifications (grep-confirmed on feea689)

- `whisper` (case-insensitive): **0 hits** in `android/` and `docs/`.
  whisper.cpp is not built; Packs 6–7 are a migration spec, not a
  description. (The native code that exists is llama.cpp via FetchContent,
  `android/app/src/main/cpp/CMakeLists.txt:14–20`.)
- `silero` / `vad` / `voice activity`: **0 hits** in `android/app/src/main`.
  No Silero VAD, no energy VAD on the STT feed, no hallucination-on-silence
  guard (see §1.3 and V-10 for why that matters only for a migration).
- `mediaProcessing`: **0 hits** in `android/`. No `mediaProcessing`
  foreground-service type; no `Service` subclass exists at all in main code.
- `VOICE_RECOGNITION`: **0 hits** in `android/app/src/main` (see V-02).
- `detectPerformanceCoreCount`: **0 hits** — the book's function (error E4)
  is not referenced; see §4 for the real approach.
- `Range` / resume on the model-delivery path: **0 hits** in
  `ModelStorageManager.kt` — but there is no HTTP download channel at all;
  the only model channel is SAF user import (see §1.7).
- `configChanges` / `isChangingConfigurations`: **0 hits** (see V-01).

### 1.7 Model delivery already has the Pack 7 staging shape (for GGUF, via SAF import)

`ModelStorageManager.kt`:

- Staging file `.import`, `fd.sync()`, SHA-256 over the stream, exact-size
  check, GGUF magic-bytes check, then `ATOMIC_MOVE` + `REPLACE_EXISTING`
  (:94–145); sidecar metadata itself staged via `.tmp` + `fd.sync()` +
  atomic move (`writeMetadata`, :156–168); install re-verifies size, magic,
  sidecar, and full SHA-256 (`installed()`, :54–72; `verifyHash()`, :127–143).
  Tested: `ModelStorageManagerTest` (atomic verified import; wrong SHA-256
  rejected, nothing published — cited in the prior audit §4).
- This is the template a Whisper model delivery should copy (§4). What it
  does **not** have: HTTP download, Range resume, or a `StatFs` free-space
  check — none of which exist because the channel is a user-picked SAF file,
  not a download. Pack 7's Range-resume rule therefore has no current
  violation; it is a requirement on the future Whisper download channel.

### 1.8 Book errors E2/E4 — resolved against this repo's code

- **E2 (NDK r28+ vs r27+):** the repo uses NDK **r27**
  (`android/app/build.gradle.kts:17`, `ndkVersion = "27.0.12077973"`) **with
  the flag** — `-Wl,-z,max-page-size=16384` (and `common-page-size=16384`)
  in `android/app/src/main/cpp/CMakeLists.txt:13` and `:41`. WO-006 verified
  all 8 packaged arm64 libraries at `0x4000` and `zipalign -P 16` passing.
  Cite the flag, not the version — exactly the reconciliation the notes
  prescribe.
- **E4 (`detectPerformanceCoreCount()` is not a real API):** confirmed — no
  such API is used or referenced. The repo's real approach is a hardcoded
  cap: `EngineHardwareLimits.MAX_THREADS = 2`
  (`LlamaCppMemoirEngine.kt:340`), enforced by
  `require(cpuThreads in 1..MAX_THREADS)` (:45, "Compact inference allows at
  most two CPU threads"). That is the precedent for the Whisper
  `n_threads = 2` (Dimensity 6300: 2× A76 + 6× A55) — see §4.

### 1.9 Other checked-and-clean items

- **No 16 kHz resampling step exists — and none is needed.** Recorder,
  decoder, and recognizer extras are all natively 16 kHz mono PCM16 (§1.3).
  A resampler only becomes necessary if a future audio source is not 16 kHz
  (see §4).
- **No mic leak on STT error paths.** Every `startListening` failure mode
  funnels through `cancelImmediately()` via `launchOperation`'s catch →
  `fail()` → `stopNow()` → `invalidateResources()`; the pipes are created
  only after the permission/SDK checks pass
  (`AndroidVoiceEngines.kt:64–71`).
- **Process death:** the mic is in-process, so death releases it at the OS
  level; there is no cross-process mic holder to leak. The residual is an
  orphaned partial `.m4a`, not a mic leak — see the note under V-01.
- **Onset monitor never runs while recording.** It starts only in `respond()`
  during `SPEAKING` (`VoiceOrbController.kt:266`) and is stopped at :268 and
  in `invalidateResources()` (:277). No double-mic contention between the
  `AudioRecord` gate and the `MediaRecorder` clip.

## 2. Findings

### V-01 — MAJOR — Rotation / screen-off / backgrounding aborts the in-progress recording and deletes the partial clip

**Evidence:**

- `MainActivity.kt:218`: `override fun onStop() { model.onStop(); super.onStop() }`
  — unconditional, with no `isChangingConfigurations` check and no
  `android:configChanges` on the activity (zero hits for either in the repo).
- `MemoirViewModel.kt:117–122`: `onStop()` calls `studio?.cancelInference()`,
  `controller?.onStop()`, `player?.stop()`.
- `VoiceOrbController.kt:167–174`: `onStop()` sets `foreground = false` and
  calls `stopNow()` → `invalidateResources()` (:274–282) → `recorder.abort()`.
- `AudioVaultRecorder.kt:99–110`: `abort()` stops/releases the backend and
  then **deletes the partial file**:
  `file?.let { check(it.delete() || !it.exists()) { "Cannot remove the partial audio clip." } }`.
- The status copy set by `stopNow()` (`VoiceOrbController.kt:170–171`,
  `"Stopped. Completed clips and saved memories are kept."`) is misleading
  for this path: the in-progress clip is not kept, it is deleted.
- Recovery cannot help: `AudioVaultRecovery.findPending`
  (`AudioVaultRecovery.kt:12–27`) only recovers files that still exist on
  disk with a readable duration — an aborted file is gone by construction.
- Related: the manifest declares `FOREGROUND_SERVICE` and
  `FOREGROUND_SERVICE_MICROPHONE` (`AndroidManifest.xml:4–5`), but **no
  `Service` subclass exists** and no `startForeground` call exists anywhere.
  The permissions are dead declarations, and recording is foreground-only by
  controller design (`launchOperation` rejects background starts,
  `VoiceOrbController.kt:184–188`). So a screen timeout (default 30 s) during
  a 60 s turn, a rotation, or an app-switch all take the same path: up to a
  minute of dictated audio destroyed, with no way back.

**Why this is major, not "by design":** the delete-on-abort behaviour *is*
intentional for a user-initiated Stop — it is test-pinned
(`VoiceOrbControllerTest.stopDuringCaptureAbortsWithoutWritingAPrimarySource`:
asserts `saved.isEmpty()` and `pendingClip == null` after `onStop()`). The
defect is that the **same** path runs for lifecycle stops the user did not
ask for. Rotation is the sharpest case: the `ViewModel` (and the controller)
survive config change, but the turn is already dead — generation bumped,
task cancelled, file deleted — and `onStart` → `onForeground()` merely
re-arms an empty orb.

**Pack:** 7 (cancellation must not destroy user data; the GGUF side of this
repo cancels *inference* and keeps the vault — the voice side cancels the
*recording* and deletes it).

**Plan (draft only):**

1. `MainActivity.kt`: in `onStop()`, skip `model.onStop()` when
   `isChangingConfigurations` is true (rotation); the `ViewModel` survives
   and the turn continues across the config change.
2. `VoiceOrbController` / `AudioVaultRecorder`: split `abort()` into
   user-initiated abort (delete the partial, current behaviour) and
   lifecycle abort (keep the file, surface it as `pendingClip` via the
   existing `restorePendingClip` path, status "Recording interrupted — clip
   kept, retry transcription or type it"). `finish()` already produces an
   `AudioClip`; a lifecycle-abort path should stop the backend and return
   the partial as a clip instead of deleting it.
3. Decide the screen-off/background case explicitly (Glenn's call): either
   keep foreground-only and say so in the UI copy ("Recording stops if you
   leave the app — your partial clip is kept"), or add a real
   `microphone`-type foreground service (which would make the declared
   `FOREGROUND_SERVICE_MICROPHONE` permission true instead of dead) so a
   turn survives screen-off. Do not leave the permission declared while no
   service exists.
4. Fix the `stopNow()` status copy to distinguish "Stopped — partial clip
   deleted" from "Stopped — completed clips kept".

**Tests:** `VoiceOrbControllerTest` — rotation-equivalent test: start a turn,
call `onStop()` with a lifecycle flag, assert the partial clip survives as
`pendingClip` and the file still exists; user-stop test stays as-is (delete
pinned). JVM test with a fake `VoiceRecorder` that records `abort()` vs
`finish()` calls. Device test: rotate mid-recording on the Moto G, assert the
turn continues; lock the screen mid-recording, assert the clip is kept.

**Note (process-death orphan, not filed separately):** if the process dies
mid-recording, the `.m4a` remains on disk but is typically unfinalized (no
`moov` atom); `findPending` skips it (duration reads as 0) and nothing ever
cleans it up or tells the user. If the lifecycle-abort fix in (2) lands,
fold in a sweep that deletes zero-duration orphan clips older than the
current session, or surfaces them.

### V-02 — MAJOR — The ASR feed is captured with MIC + 32 kbps AAC, not Pack 6's VOICE_RECOGNITION PCM

**Evidence:**

- `AudioVaultRecorder.kt:121–128` (`AndroidRecorderBackend.start`):
  ```kotlin
  current.setAudioSource(MediaRecorder.AudioSource.MIC)
  current.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
  current.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
  current.setAudioSamplingRate(16_000)
  current.setAudioChannels(1)
  current.setAudioEncodingBitRate(32_000)
  ```
- `VOICE_RECOGNITION`: zero hits in `android/app/src/main`. The only audio
  sources in the app are `MIC` (dictation clip) and `VOICE_COMMUNICATION`
  (onset gate, correctly — §1.2).
- The STT feed is therefore a **lossy transcode**: AAC at 32 kbps, decoded back
  to PCM by `AacPcmDecoder` before it reaches the recognizer. Pack 6 wants
  16 kHz mono PCM16 captured with `VOICE_RECOGNITION` — raw, without OEM
  AGC/noise-suppression colouring the speech features and without a lossy
  codec in the middle.

**Why this is major:** this is the central Pack 6 rule, and it is violated on
exactly the feed the rule is written for. The onset monitor got the careful
source choice; the dictation clip — the audio that is actually transcribed —
did not. Two compounding quality hits: (a) `MIC` leaves OEM AGC/NS active,
which is precisely the processing the book says distorts speech features;
(b) 32 kbps AAC is a low-bitrate lossy stage before any recognizer sees the
audio. Platform `SpeechRecognizer` tolerates this today (it expects
device-processed audio, and no accuracy complaint is on file), so this is not
a blocker — but it is the live accuracy defect for the current STT path and a
blocking precondition for any whisper.cpp migration, whose accuracy premise
is clean PCM. The 16 kHz / mono parts of the shape are already right; only
the source and the codec are wrong.

**Pack:** 6 (capture).

**Plan (draft only):**

1. `AudioVaultRecorder.kt` (`AndroidRecorderBackend.start`): change the
   audio source to `MediaRecorder.AudioSource.VOICE_RECOGNITION`. Verify on
   the Moto G that `VOICE_RECOGNITION` + AAC still records (it should —
   source and encoder are independent), and A/B the recognizer output on
   Glenn's voice before/after.
2. Decide the codec (Glenn's call, two options): (a) keep AAC but raise the
   bitrate (e.g. 64–96 kbps) as a cheap improvement; or (b) capture raw PCM
   — replace the `MediaRecorder` backend with an `AudioRecord`
   `VOICE_RECOGNITION` 16 kHz mono PCM16 writer (WAV or raw PCM in the vault),
   which also removes the `AacPcmDecoder` transcode from the STT path
   entirely and is the exact Pack 6/Whisper capture shape. Option (b) is the
   migration-ready choice; it changes the vault clip format, so it needs a
   migration note for existing `.m4a` clips (keep the decoder for old clips).
3. If (b): `AacPcmDecoder` stays as the legacy-clip decoder; new clips are
   fed to STT as raw PCM (or via a WAV reader), and the 16 kHz hard checks
   become the resample-or-reject gate for foreign clips.

**Tests:** JVM test asserting the recorder backend config (source, rate,
channels) via the existing `RecorderBackend` seam; device A/B: same scripted
utterances through platform STT before/after, word-error comparison on the
Moto G; regression test that a legacy `.m4a` clip still transcribes after the
change.

### V-03 — MINOR — EXTRA_SEGMENTED_SESSION is given a String value, so segmented sessions never engage

**Evidence:** `AndroidVoiceEngines.kt:117`:

```kotlin
putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
```

`EXTRA_SEGMENTED_SESSION` is a **boolean** extra. The value passed is
`RecognizerIntent.EXTRA_AUDIO_SOURCE`, the String constant
`"android.speech.extra.AUDIO_SOURCE"`. A recognizer reading it with
`getBooleanExtra(EXTRA_SEGMENTED_SESSION, false)` gets `false`, so segmented
mode is off. Consequence: `onSegmentResults` / `onEndOfSegmentedSession`
(`AndroidVoiceEngines.kt:96–103`) can never fire, `SegmentedTranscript`
(`SegmentedTranscript.kt:6–10`) is dead code in practice, and the blank-result
fallback `text.ifBlank { segments.finalText() }` (:95) can never produce a
transcript. `onResults` still works, so this is minor — but it is a genuine
wrong-type bug, almost certainly a copy/paste from the `EXTRA_AUDIO_SOURCE`
line directly above it (:116).

**Pack:** 6 (STT feed correctness).

**Plan (draft only):** one-line fix in `AndroidVoiceEngines.kt:117` —
`putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, true)` — plus a test that
asserts the built `Intent` carries a boolean `true` for
`EXTRA_SEGMENTED_SESSION` (extract intent-building into a testable function
or assert via a Robolectric/`Intent` unit test). Device-verify that segmented
callbacks fire on a long clip.

### V-04 — MINOR — The 45 s STT budget is shorter than the 60 s maximum clip, and partial results do not extend it

**Evidence:**

- `VoiceOrbController.kt:242`: `val text = withTimeout(45_000) { transcript.await() }`.
- `VoicePauseDetector.kt:9`: `maxTurnMs: Long = 60_000` — a turn may record
  for 60 s, and the whole clip is then fed to STT under the 45 s budget.
- Nothing extends the deadline: `onPartial` (`VoiceOrbController.kt:236`)
  only updates `partialTranscript` state; the `withTimeout` is fixed.
- The existing test (`sttTimeoutReleasesAudioInsteadOfLeavingAStuckListeningState`)
  pins the timeout firing, but no test covers a 50–60 s clip against the
  45 s budget, and the fake STT in the test never delivers partials.

**Impact:** a long turn whose on-device recognition runs at or slower than
real time fails deterministically at 45 s with "Voice timed out" — and the
retry path (`retryTranscription`) re-feeds the *same* clip under the *same*
45 s budget, so it fails again the same way. Whether recognition of a 60 s
clip actually exceeds 45 s on the Moto G is unmeasured from this VM (on-device
recognizers often run faster than real time on pre-recorded audio), so this is
minor with a device-verification caveat, not a proven failure.

**Pack:** 7 (cancellation) / 9 (abort-latency SLA — the timeout is the only
STT deadline, and it is not scaled to the work).

**Plan (draft only):** scale the budget to the clip —
`withTimeout((clip.durationMs + MARGIN).coerceAtLeast(45_000))` — or reset/extend
the deadline on each partial result (recognition is demonstrably progressing).
Add a controller test: fake STT delivering partials past 45 s must not time
out; a 60 s clip must get a ≥60 s budget. Device-measure recognition time for
a 60 s clip on the Moto G to set the margin.

### V-05 — MINOR — The onset gate silently no-ops without AEC, and its threshold is fixed with no calibration

**Evidence:**

- `AndroidVoiceOnsetMonitor.kt:27–28`:
  ```kotlin
  if (!AcousticEchoCanceler.isAvailable() ||
      ContextCompat.checkSelfPermission(...) != PackageManager.PERMISSION_GRANTED) return
  ```
  A silent `return` — no status, no error, no log. The controller calls
  `onset.start { … bargeIn() }` (`VoiceOrbController.kt:266`) and has no way
  to know the monitor never started. On an AEC-less device, hands-free
  barge-in is silently dead: the user speaks during TTS and nothing happens.
- The gate threshold is a fixed constant: `rms > 2200` (:52), with no
  noise-floor measurement or adaptation. 2200/32767 ≈ 6.7% of full scale.
  In a noisy room it false-triggers; in a quiet room with a soft voice it
  misses. The capture-side `VoicePauseDetector` has the same shape problem
  (fixed amplitude threshold 600, `VoicePauseDetector.kt:7`), but it is at
  least exercised by tests; the onset threshold has no test at all.
  (`AndroidVoiceOnsetMonitor` has zero unit tests — only the fake
  `VoiceOnsetMonitor` in `VoiceOrbControllerTest`.)

**Pack:** 6 (VAD gating).

**Plan (draft only):** make `start()` report its outcome — return a Boolean
or take an `onUnavailable` callback — and surface "Barge-in unavailable on
this device" as a status when AEC is missing; add a non-AEC fallback (plain
energy gate without echo cancellation, accepting that the orb's own TTS may
trigger it — gate it to fire only well above TTS level, or disable barge-in
explicitly with a message rather than silently). Calibrate the RMS threshold
against a short ambient-noise sample at monitor start (e.g. threshold =
`max(1200, noiseFloorRms * 3)`), and add a JVM test for the threshold logic
extracted to a pure function.

### V-06 — MINOR — No pre-roll: the head of a barge-in utterance is clipped

**Evidence:** the onset monitor reads 512-sample frames and discards them
after the RMS computation (`AndroidVoiceOnsetMonitor.kt:45–59`); there is no
ring buffer. When the gate fires, the chain is: 4 voiced frames (~128 ms) →
`main.post` → `bargeIn()` → `invalidateResources()` → `launchOperation` →
`captureLoop` → `recorder.start(sessionId)` (`VoiceOrbController.kt:99–105,
196–215`) — plus `MediaRecorder` start latency (typically 100–300 ms). The
user's first word(s) — everything spoken between the actual voice onset and
the recorder starting — are lost. The normal (tap-to-talk) path has no
pre-roll issue because recording starts at the tap; this is specific to
hands-free barge-in, which is the path the onset monitor exists to serve.

**Pack:** 6 (capture).

**Plan (draft only):** keep a small ring buffer (e.g. 500 ms) of the onset
monitor's PCM frames and, on barge-in, prepend it to the recorded clip
(requires the recorder to accept a PCM prefix — pairs with the V-02 option
(b) PCM capture; with the current AAC `MediaRecorder` backend a PCM prefix
cannot be prepended, so this fix sequences after V-02(b) or is implemented as
a "barge-in grace" that starts the recorder *before* the gate confirms,
discarding the clip if no voice follows). At minimum, document the clipping
in the hands-free UX copy. Test: fake onset monitor + fake recorder asserting
the prepended prefix bytes are present in the clip handed to STT.

### V-07 — MINOR — Busy-drop residue: a dropped export loses the already-picked SAF destination

**Evidence (new angle on R-05 — R-05 itself is closed by WO-006 P3-03 and is
not re-filed):**

- `MainActivity.kt:76–79`: `hasPendingExport = false` is cleared **before**
  `model.export(request, uri)` is called. The export command then travels
  through the gated channel (`MemoirViewModel.kt:78–89`); if the orb is busy,
  the command is dropped and only the snackbar fires. The user picked a file,
  was told the orb is busy, and must re-tap export and re-pick the file —
  the snackbar text (`"Voice Orb is busy — tap Stop to interrupt"`,
  `MemoirViewModel.kt:152`) never names the export that was dropped.
- `_busyHints` is a `MutableSharedFlow` with `extraBufferCapacity = 1`
  (`MemoirViewModel.kt:31`) fed by `tryEmit` (:88): while one snackbar is
  showing (the collector is suspended in `showSnackbar`,
  `MainActivity.kt:93–94`), a second dropped command's hint is silently
  discarded.
- The pinning test (`MemoirStudioTest.kt:32–36`) asserts only the hint string
  for a given orb state — not the end-to-end behaviour, and not that a
  dropped export is recoverable.

**Pack:** 7 (cancellation surfacing — the drop is now surfaced, but the
user's completed file-picker work is still lost).

**Plan (draft only):** either (a) exempt export from the orb gate entirely —
the prior audit's preferred fix shape (R-05 plan (b)): export touches only
`memoir.snapshot()` and holds no orb state, so it need not be orb-gated; or
(b) keep the gate but preserve the pending export: do not clear
`hasPendingExport` until the command executes, and retry it automatically
when the orb returns to IDLE (or keep the SAF `Uri` + request and surface a
"Retry export" action on the snackbar). Also raise `_busyHints` buffering or
use `emit` from the command loop so a second hint is queued, not dropped.
Test: ViewModel test driving `export()` while orb is `SPEAKING`, asserting
either the write happens (a) or the pending export survives and the snackbar
offers retry (b).

### V-08 — MINOR — Decode-job unwind can take up to ~10 s per dequeue; no STT abort-latency test exists

**Evidence:**

- `AacPcmDecoder.kt:36`: `decoder.dequeueInputBuffer(10_000)`; `:50`:
  `decoder.dequeueOutputBuffer(info, 10_000)`. The loop checks cancellation
  only at the top of each iteration (`ensureActive()`, :34). If the job is
  cancelled while blocked in a dequeue, it does not notice for up to 10 s
  per call. `cancelImmediately()` itself returns promptly (it only cancels
  the job, closes the fds, and destroys the recognizer), so the user-visible
  state is prompt — but the background job lingers holding a `MediaCodec`
  instance, and the pipe writer's close is delayed with it.
- There is **no abort-latency test for the STT path at all** (Pack 9 wants
  `< 500 ms`). The GGUF side has a measured 174 ms cancel (WO-006). The STT
  side has no equivalent measurement, and `AndroidVoiceSttEngine` has zero
  direct unit tests — its behaviour is covered only indirectly through the
  fake STT in `VoiceOrbControllerTest`.

**Pack:** 9 (abort-latency test) / 7 (cancellation).

**Plan (draft only):** reduce the dequeue timeouts (e.g. 10_000 µs → 1_000 µs)
so the decode loop notices cancellation within ~1 ms per iteration, and
check `ensureActive()` after each dequeue return as well as at loop top. Add
a JVM test with a fake decoder asserting `cancelImmediately()` unwinds the
decode job within 500 ms (Pack 9's SLA, applied to the STT path), and an
instrumented/on-device test measuring real `cancel()` → recognizer-idle
latency on the Moto G.

### V-09 — MINOR — Raw STT error codes are surfaced verbatim; no transient-error retry

**Evidence:** `AndroidVoiceEngines.kt:108`:
`onError("Offline speech stopped (code $error). …")`. `SpeechRecognizer`
error codes (`ERROR_NO_MATCH` 7, `ERROR_SPEECH_TIMEOUT` 6,
`ERROR_RECOGNIZER_BUSY` 8, `ERROR_INSUFFICIENT_PERMISSIONS` 9, …) reach the
user as bare numbers with no mapping to what happened or what to do. There is
also no distinction between transient errors (busy — worth one automatic
retry after a short delay) and terminal ones (no match — ask the user to
re-record or type). The fallback is always correct (audio kept, typed
transcription offered), so this is minor — a clarity gap, not a loss gap.

**Pack:** 6 (STT behaviour).

**Plan (draft only):** map the documented `SpeechRecognizer` error codes to
user-facing strings in one function (`sttErrorMessage(code): String`), with
`ERROR_RECOGNIZER_BUSY` triggering a single automatic retry after ~1 s
before surfacing. Test: unit test over the mapping for every documented
code; controller test asserting a busy error retries once and then surfaces.

### V-10 — MINOR — No silence trim or VAD chunking on the STT feed (migration-readiness)

**Evidence:** the clip fed to STT is the whole recorded turn, including up to
10 s of leading silence (the `noSpeechMs` window, `VoicePauseDetector.kt:9`)
and the 1300 ms silence hangover, with no trimming, no energy gate, and no
chunking before `AacPcmDecoder.decode` streams it into the recognizer pipe.
Grep confirms zero `silero` / VAD / silence-trim symbols on the STT path.

**Why minor, not major:** for the *current* platform `SpeechRecognizer`,
this is harmless — the recognizer does its own endpointing, does not
hallucinate Whisper-style ("Thank you for watching" on dead air), and the
blank-result guard (`AndroidVoiceEngines.kt:78–82`) catches the empty case.
It becomes a live defect the moment the feed is pointed at whisper.cpp,
where untrimmed silence is exactly the hallucination trigger Pack 6's
VAD-chunking rule exists to prevent. Filed here so the migration (§4) does
not inherit a silent precondition.

**Pack:** 6 (VAD).

**Plan (draft only):** trim leading/trailing sub-threshold audio from the clip
before STT (reuse the `VoicePauseDetector` thresholds or a shared
energy-gate function over the decoded PCM), and — for the migration — chunk
on silence into Whisper-sized segments with timestamps. Test: golden clip
with 5 s leading silence → assert the bytes fed to the recognizer start at
the first voiced frame (fake decoder / fake recognizer seam).

## 3. The whisper.cpp migration, concretely (Packs 6–7)

whisper.cpp is **not** built (zero `whisper` hits in `android/` and `docs/`).
What follows is the migration spec, grounded in what this repo already has —
every item names the existing code it reuses or replaces.

### 3.1 What changes

| # | Change | Current state | Target |
|---|---|---|---|
| 1 | **VOICE_RECOGNITION feed** | Dictation clip is `MIC` + AAC (`AudioVaultRecorder.kt:123–128`) — V-02 | Capture the ASR feed with `VOICE_RECOGNITION` (V-02 option (b) is the migration-ready form: `AudioRecord` 16 kHz mono PCM16). The onset monitor **stays** `VOICE_COMMUNICATION` — the gate is not the ASR feed (§1.2). |
| 2 | **16 kHz WAV prep** | `AacPcmDecoder` already decodes to 16 kHz mono PCM16 and hard-checks it (`AacPcmDecoder.kt:27–29, 45–48`) | Keep the decoder as the legacy-clip path; add a WAV writer (or raw-PCM feed) for new clips and a resample step for any foreign clip that fails the 16 kHz check (today the check throws — a migration must resample instead of rejecting). Pack 5's canonical prep is `ffmpeg -ar 16000 -ac 1 -c:a pcm_s16le`; the in-app equivalent is the `AudioRecord` capture in (1) plus the decoder. |
| 3 | **abort_callback atomic JNI + single-flight Mutex** | GGUF already demonstrates it: `std::mutex` (`jni.cpp:30`), epoch `fetch_add` (`jni.cpp:406–411`), Kotlin `cancelledSince()` checks (`LlamaCppMemoirEngine.kt:140, 156, 177, 190, 203, 246, 260`), measured cancel 174 ms | Mirror it for Whisper: `params.abort_callback` wired to a `std::atomic<bool>` exposed via `requestAbort()`, reset to `false` at the start of every `transcribe()` call, one native mutex so two threads never enter the same `whisper_context*`; call `requestAbort()` from `finally` / `invokeOnCancellation`. Add the Pack 9 `< 500 ms` abort-latency test (missing for STT today — V-08). |
| 4 | **Model delivery: .tmp + Range resume + SHA-256** | GGUF delivery is SAF-import only with `.import` staging + `fd.sync()` + SHA-256 + `ATOMIC_MOVE` + magic bytes (`ModelStorageManager.kt:94–145`); no HTTP download, no Range resume, no `StatFs` check | Add an HTTP download channel for the Whisper model reusing that staging shape (`.tmp`, SHA-256, atomic rename, magic-bytes check), plus HTTP **Range resume** (new — no repo implements it), plus a `StatFs` free-space gate. Book conflict to resolve (Glenn's call): Pack 7 says 2× model bytes, Local AI Pack 8 says 1.5× (notes §E3) — recommend 2× (stricter, fails safe) and record it. Model pick: Q5_1 `ggml-base.en.bin` ~60 MB (Pack 6), SHA-pinned in a `ModelCatalog`-shaped entry the way the GGUF model is pinned today. SAF user-import of a `.bin` (stream → `.tmp`, magic + SHA-256, atomic rename) is the same `ModelStorageManager.import` shape. |
| 5 | **n_threads = 2** | `EngineHardwareLimits.MAX_THREADS = 2` (`LlamaCppMemoirEngine.kt:340`), enforced at :45 | Whisper `n_threads = 2` for the Dimensity 6300 (2× A76 + 6× A55). The book's `detectPerformanceCoreCount()` is **not a real API** (error E4) — do not call it; the real approach is reading `/sys/devices/system/cpu/cpu*/topology` (core siblings/capacity), or the hardcoded-2 precedent this repo already uses. The earlier audio book's `n_threads = 4` error is corrected by this book and must not be reintroduced. |
| 6 | **16 KB ELF** | Already done: NDK r27 + `-Wl,-z,max-page-size=16384` (`CMakeLists.txt:13, 41`; WO-006 verified all 8 arm64 libs at `0x4000`) | A whisper.cpp `.so` built under the same `CMakeLists.txt` inherits the flag. Book error E2 (NDK r28+ vs r27+): cite the flag, not the version. No new work except keeping the flag on any new native target and keeping the CI `readelf`/`zipalign -P 16` gate on it. |
| 7 | **mediaProcessing FGS for batch jobs** | No `Service` exists; mic FGS permissions are declared-but-unused (V-01) | Long/batch transcription (API 34+) runs under a `mediaProcessing` foreground-service type (Pack 6, first mention in any book). This is new surface: a real `Service`, the FGS declaration in the manifest, and the type in `startForeground`. Sequences after V-01's decision (foreground-only vs real mic FGS) — the two FGS questions should be decided together. |
| 8 | **VAD chunking + hallucination guard** | None (V-10); capture-side energy gating only (`VoicePauseDetector`) | Energy/Silero VAD gate before Whisper: trim silence, chunk on pauses, never feed dead air. V-10 becomes a migration blocker, not a minor. |

### 3.2 What the migration must not break

- The clip-kept-on-failure contract (§1.3): every STT failure mode today
  preserves the clip as `pendingClip` with typed-transcription fallback.
  A Whisper engine must preserve it — a native crash or abort must not
  delete the vault clip.
- The 45 s timeout shape (V-04): a Whisper `transcribe()` needs the same
  deadline discipline, scaled to clip length, with the native abort wired
  into it — otherwise the timeout cancels the Kotlin coroutine while
  `whisper_full()` keeps burning CPU, which is exactly the Pack 7 failure
  mode.
- The single-flight guard: the GGUF engine serializes heavy native work
  behind one mutex; Whisper + GGUF must share that discipline (Pack 7's
  "one Mutex gates Whisper + FFmpeg + batch jobs") or concurrent heavy ops
  OOM-kill the 4 GB phone.

## 4. Finding counts

| Severity | Count | IDs |
|---|---|---|
| Blocker | 0 | — |
| Major | 2 | V-01, V-02 |
| Minor | 8 | V-03 – V-10 |
| **Total** | **10** | |

## 5. What this track could not verify

- **On-device behaviour** (no Android SDK on this VM, no device): whether
  `VOICE_RECOGNITION` + AAC records cleanly on the Moto G; whether a 60 s
  clip actually exceeds the 45 s STT budget (V-04); whether
  `AcousticEchoCanceler.isAvailable()` is true on Glenn's devices (V-05);
  the real `MediaRecorder` start latency behind V-06; real Whisper accuracy
  deltas for V-02. All device-side items are flagged as such in their plans.
- **Whether CI is green on feea689** — workflow file not re-read on this
  track; the WO-006 doc records 211 tests / 0 failures on its branch.
- **Real-world STT accuracy impact of MIC + 32 kbps AAC** — no accuracy
  measurement exists in the repo; V-02's severity rests on the book's rule
  and the codec facts, not a measured word-error rate.

*Track 1 of the Multimedia / Whisper lens audit, 5 Dec 2026. Read-only; nothing
built, committed, pushed, or PR'd. Base feea689 verified in the worktree;
worktree left clean.*
