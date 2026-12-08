# Track 3 — FFmpeg & Audio Pipeline
## GhostMan612/Sovereign-MemoirForge — Adversarial Deep-Audit, 5 Dec 2026

- **Base:** main `feea689610ecf6184dfb808412d814c6e8e8ea64`, verified live via GitHub
  (remote head matches the worktree HEAD; worktree clean, `git status` empty).
- **Worktree:** `~/workspace/sovereign-memoirforge-audit-wt-2` (detached HEAD `feea689`).
  The local clone at `~/workspace/repos/Sovereign-MemoirForge` was not touched.
- **Lens:** Multimedia / MediaStore / FFmpeg / Whisper 10-pack — Packs 1, 5, 6, 8,
  plus Pack 7's single-flight heavy-op guard as it applies to audio work.
  Notes: `~/workspace/research_notes/multimedia-mediastore-ffmpeg-whisper-master-handbook-notes.md`.
- **Method:** read-only grep + full-file reads of every audio-path file. No commits,
  pushes, branches, PRs, merges, or modifications to any repo file. One output file
  only (this report).
- **Prior findings not re-filed:** R-01–R-26 from
  `offline-doc-publishing-audit-2026-12-05.md`; WO-005 closures
  (`docs/WO-005_REMEDIATION.md`) and WO-006 closures
  (`docs/WO-006_REMEDIATION.md`), including WO-006 P3-03 (CommandGate busy hint).

## Verdict for this track: 0 blockers, 1 major, 8 minors

The audio pipeline is real, offline, and mostly well-guarded — the 16 kHz shape is
enforced loudly rather than assumed, clip playback fails loudly, recording is
bounded at 60 s per turn, and heavy ops are serialized by two Mutex layers. The
one major is a bound mismatch in the flagship voice flow: the STT wait (45 s) is
shorter than the longest legal recorded turn (60 s), so the longest turns can
never be transcribed and retry hits the same wall. The minors are all real but
small: a mistyped Intent extra that silently disables segmented STT, a SoundPool
load race, no call/interruption handling on the record path, vestigial microphone
foreground-service permissions, an unrecorded LGPL decision (the repo is MIT),
a 180 s readback cap against unbounded echo text, a silently dead onset monitor,
and ducking treated as full focus loss.

## 0. Scope map — what exists, what does not

| Surface | Verdict |
|---|---|
| FFmpeg / FFmpegKit / ffprobe, any encode/decode/transcode/remux | **None.** Zero hits repo-wide for `ffmpeg\|ffprobe\|ffmpegkit\|libx264\|avcodec\|swresample` across `.kt/.kts/.md/.json/.xml/.cpp/.h/.cmake`. No `build.gradle.kts` media dependency (no ExoPlayer/Media3, no FFmpegKit, no Oboe). |
| Whisper / whisper.cpp / VAD model | **None.** Zero `whisper` hits repo-wide. No Silero/energy VAD model; the only VAD-like logic is an RMS/amplitude pause gate (`VoicePauseDetector`). |
| Audio tags (ID3/MP4/FLAC) read or write | **None.** Zero `ID3\|REPLAYGAIN\|R128` hits. Pack 1 N/A (see §5). |
| Loudness / LUFS / ReplayGain / normalization | **None.** Zero `LUFS\|loudness\|normalize\|ebur128` hits. Pack 8 loudness N/A (see §4). |
| Batch audio jobs (batch transcription, batch audio export) | **None.** No batch audio path; no `mediaProcessing` foreground-service type; no foreground service at all. |
| MediaStore / ExifInterface / `loadThumbnail` | **None.** Zero hits (consistent with handbook notes C-M6). |
| Mic capture | `AudioVaultRecorder` — `MediaRecorder`, AAC 16 kHz mono 32 kbps (`AudioVaultRecorder.kt`). |
| Onset monitor | `AndroidVoiceOnsetMonitor` — `AudioRecord` 16 kHz mono PCM16, `VOICE_COMMUNICATION` + AEC (`AndroidVoiceOnsetMonitor.kt`). |
| STT | `AndroidVoiceSttEngine` — platform on-device `SpeechRecognizer` (API 33+), clip fed via `ParcelFileDescriptor` pipe, decoded by `AacPcmDecoder` (MediaCodec). |
| TTS readback | `AndroidVoiceTtsEngine` — platform `TextToSpeech`, offline voice only, 240-char chunks. |
| Utterance playback | `AudioVaultPlayer` — `MediaPlayer`, vault-private `.m4a` only. |
| Micro-SFX | `OrbScreen` — `SoundPool`, 3 `.ogg` files from `res/raw/`. |
| GGUF engine (heavy-op peer) | `LlamaCppMemoirEngine` — llama.cpp JNI, own `Mutex`, native cancel epoch (WO-005 P1-02, closed — not re-filed). |

## 1. Verified clean (checked, holds — do not re-file)

- **No FFmpeg surface, so no LGPL exposure today.** Grep above; `android/app/build.gradle.kts:62-77`
  lists only Compose/lifecycle/sqlite-bundled/coroutines/serialization. The only native
  code is llama.cpp (`FetchContent` SHA-pinned per WO-005 P2-15). Pack 5's buildconf
  check has nothing to check — the gap is the *unrecorded decision* (F-06), not a defect.
- **16 kHz shape is enforced loudly, not silently assumed.** Recorder writes AAC at
  16,000 Hz mono (`AudioVaultRecorder.kt:145-147`); `AacPcmDecoder.decode` rejects any
  clip whose container or decoded output is not 16 kHz mono PCM16
  (`AacPcmDecoder.kt:20-21,34-38`, `check(...)` throws); the STT intent declares
  `EXTRA_AUDIO_SOURCE_SAMPLING_RATE 16_000`, mono, PCM16
  (`AndroidVoiceEngines.kt:118-120`). There is no resampling anywhere, and the
  no-resampling design is safe *because* the decoder's `check` fails the turn
  loudly instead of feeding wrong-rate audio to the recognizer.
- **STT clip decode failures are loud and non-destructive.** `decode()` throws on
  missing/corrupt/truncated clips (`setDataSource`, no-audio-track `first{}`, format
  `check`s); the decode coroutine catches and posts
  `"Cannot transcribe the saved clip: … Audio is kept."`
  (`AndroidVoiceEngines.kt:143-151`); recognizer errors surface as
  `"Offline speech stopped (code …). Audio is kept; …"`
  (`AndroidVoiceEngines.kt:113-117`). The clip is never deleted on STT failure.
- **Clip decode is streaming-bounded.** `AacPcmDecoder` writes one `MediaCodec`
  output buffer at a time to the pipe (`AacPcmDecoder.kt:50-57`); no whole-clip
  buffer exists. (The *time* bound is the problem — F-01 — not memory.)
- **Recording is bounded: 60 s per turn, not unbounded.** `VoicePauseDetector`
  (`VoicePauseDetector.kt:10-13,24-26`): `maxTurnMs = 60_000` forces `FINISH`,
  `noSpeechMs = 10_000` forces `NO_SPEECH`, 1.3 s silence ends the turn. At
  32 kbps AAC a maximal clip is ~240 KB. The suspected "unbounded recording"
  gap is **refuted by code**. The 64 MiB free-space pre-check
  (`AudioVaultRecorder.kt:26-28`, `AudioVaultPolicy.MIN_FREE_BYTES`) is far above
  any legal clip size.
- **Utterance playback fails loudly and cannot escape the vault.**
  `AudioVaultPlayer.play` (`AudioVaultPlayer.kt:21-56`): canonical-path check
  restricts to `filesDir/memoir_vault/audio` + `.m4a` + `isFile`; focus denial,
  `setDataSource` failure, and `MediaPlayer` errors all route to `onError`
  ("Cannot play the original audio clip." / "This original audio clip is
  unavailable in the private vault."); `setOnErrorListener` returns `true`
  (error consumed, player stopped). Generation tokens prevent a stale
  `onPrepared` from starting a superseded player (`:30-40`). `stop()` releases
  the player and abandons focus (`:58-66`).
- **Orphan-clip recovery is guarded.** `AudioVaultRecovery.findPending`
  (`AudioVaultRecovery.kt:12-26`): filename regex, same-session match, zero-length
  excluded, canonical-parent check (no traversal), `MediaMetadataRetriever`
  duration must be `> 0`, retriever released in `finally`. Only one pending clip
  is surfaced per launch; the rest remain on disk and are found on the next
  cold start — a one-per-launch limitation, not a loss.
- **TTS is offline-only and fails loudly.** `AndroidVoiceTtsEngine.speak`
  (`AndroidVoiceEngines.kt:225-254`): 15 s init timeout (`:234`), offline voice
  preferred by locale with offline-`en` fallback, `setVoice` result checked,
  focus acquisition checked (`:243`), `speak == ERROR` → `failCurrent`. Focus
  is released on completion, interrupt, and failure (`:264-266, :283-290`).
  No network TTS voice can be selected.
- **Heavy ops serialize — two Mutex layers, no OOM collision path.**
  `MemoirStudio.operation` holds one `Mutex` for the whole of every operation —
  GGUF generate/distill, model import, export, unload
  (`MemoirStudio.kt:54,271-288`); `LlamaCppMemoirEngine` holds a second `Mutex`
  around every native call (`LlamaCppMemoirEngine.kt:28,46,116,139,155,165`).
  Two heavy jobs cannot run concurrently: the second *queues* behind the first
  (Pack 7 prescribes `tryLock` + reject, which is not implemented — but the
  observable gap is narrow: the ViewModel command loop hints-and-drops busy-orb
  commands before they reach the mutex, WO-006 P3-03; and `onTrimMemory`
  calls `cancelInference()` *before* `unloadEngine()`
  (`MemoirApplication.kt:30-36`), so the memory-pressure unload waits only for
  the native abort to propagate — measured 174 ms cancel in the WO-006 gates,
  not an unbounded stall). Queue-instead-of-reject is recorded here as a
  nuance, not a finding.
- **Thread count is correct for the Moto G.** `HardwareGate.TIER_4GB_COMPACT`
  sets `cpuThreads = 2` (`HardwareGate.kt:12-16`); `MemoirStudio.initialize`
  and `importModel` pass `minOf(tier.cpuThreads, 2)`
  (`MemoirStudio.kt:61,87-88`). This is Pack 6's corrected n_threads = 2 for
  the Dimensity 6300 (2 performance cores) — the audio book's n_threads = 4
  error does not live here.
- **Micro-SFX files ship and are valid Ogg Vorbis.** All three manifest paths
  exist (`manifests/assets_manifest.json:35-38` →
  `android/app/src/main/res/raw/sfx_*.ogg`); `file` reports each as
  `Ogg data, Vorbis audio, mono, 24000 Hz`, and each starts with the `OggS`
  magic. The contract test `ProjectContractTest.assetManifestReferencesOnlyShippedAssets`
  (`ProjectContractTest.kt:104-122`) asserts every manifest path is a file.
  (What the test does *not* assert — validity decodability — is F-03.)
- **AudioFocus exists on the TTS and playback paths.** `AndroidSpeechFocus`
  (`AndroidVoiceEngines.kt:29-45`): `AUDIOFOCUS_GAIN_TRANSIENT`,
  `USAGE_ASSISTANT` + `CONTENT_TYPE_SPEECH`, loss/transient-loss/duck all call
  `onLoss`. A phone call therefore *does* stop TTS and clip playback — the
  hole is the *record* path, which holds no focus at all (F-04).
- **Onset monitor shape matches Pack 6 (with the documented delta).**
  16,000 Hz mono PCM16, `getMinBufferSize` floor, RMS gate 2200 over 4 × 32 ms
  frames ≈ 128 ms (`AndroidVoiceOnsetMonitor.kt:31-56`). Source is
  `VOICE_COMMUNICATION` with AEC attached (`:32-40`) — intentional, because the
  orb listens while speaking (handbook notes C-M6); the book's
  `VOICE_RECOGNITION` advice targets the ASR feed, and this monitor is a gate,
  not the feed.
- **Recorder uses `MIC`, not `VOICE_RECOGNITION` — acceptable here, not a finding.**
  The recorder's output is the *archived* clip (listenable AAC), and the ASR
  feed is that same clip re-decoded and piped to the platform recognizer.
  OEM AGC/noise-suppression on `MIC` is desirable for an archive clip and the
  platform recognizer is built to consume it; there is no evidence of
  recognition failure, and no whisper.cpp path exists to which the book's
  distortion warning would strictly apply.
- **Model import is SHA-256-gated with `.tmp` staging.**
  `ModelStorageManager.kt:68,72,101,121,141`: approved-spec SHA-256 required,
  digest verified before publish, staging file `<name>.tmp`. (No HTTP Range
  resume — user picks a local file via SAF, so Pack 7's Range rule is N/A for
  this import path; there is no model *download* in the app.)
- **No `MediaPlayer.prepareAsync` hang was found.** Prepare errors route to
  `onErrorListener` / the `try/catch` in `play()`; a tap while "preparing"
  re-enters `play()` → `stop()` → retry, so there is no dead-end UI state.
  There is no prepare watchdog timer — noted as a residual nit, not a finding,
  because every documented failure mode of `prepareAsync` surfaces via the
  error listener rather than hanging.
- **WO-005/WO-006 audio closures hold in code.** Native cancel epoch adopted
  before setup (WO-005 P1-02); `tts!!` force-unwraps removed (WO-006 P3-05 —
  `AndroidVoiceEngines.kt` uses safe locals throughout); busy-orb commands
  emit a snackbar hint instead of dropping (WO-006 P3-03,
  `MemoirViewModel.kt:70-76` + `CommandGate` at `:176-179`); cue events are
  typed (`OrbAudioCue`) and emitted only on real mic start / spoken probe /
  scene save (WO-006 P2-01).

## 2. Findings

### F-01 — MAJOR — STT wait (45 s) is shorter than the longest legal turn (60 s): the longest turns can never be transcribed
**Pack:** 6 (capture shape) + 7 (cancellation/delivery bounds).
**Evidence:**
- `VoicePauseDetector.kt:13` — `maxTurnMs: Long = 60_000`: a turn may legally
  record for 60 seconds.
- `VoiceOrbController.kt:242` — `val text = withTimeout(45_000) { transcript.await() }`:
  the whole transcription wait is capped at 45 s.
- `VoiceOrbController.kt:243-248` — on timeout the turn fails with
  `"Voice timed out. Any completed clip is kept; use text input."`
- `VoiceOrbController.kt:145-150` (`retryTranscription`) re-enters the *same*
  `transcribeAndRespond` with the *same* 45 s timeout, so retrying a 60 s clip
  that needs > 45 s to recognize fails identically, every time.

A 60 s clip needs its full audio decoded and recognized inside 45 s of wall
clock. Decode is faster than real time, but on-device recognition latency on a
4 GB Moto G is unmeasured anywhere in the repo, and the margin is negative by
construction: the longest legal input exceeds the wait budget by 15 s before
any device slowness is counted. Failure is loud and the clip is preserved
(typed transcript remains available), so this is major, not blocker — but it is
a hard functional cap on the flagship voice flow, and the retry path is futile
for exactly the clips that hit it.
**Plan (draft only):** in `VoiceOrbController.transcribeAndRespond`, derive the
timeout from the clip instead of a constant — e.g.
`withTimeout((clip.durationMs + 30_000).coerceAtLeast(45_000))` using
`clip.endMs - clip.startMs` (already carried on `AudioClip`), or drop the
`withTimeout` in favour of the recognizer's own `onError` + a user Stop.
Add a JVM test with a fake `VoiceSttEngine` that completes at 50 s for a
60 s clip and asserts success, plus a test that a genuinely stalled recognizer
still surfaces the timeout error. Device-check: time on-device recognition of
a real 60 s clip on the Moto G and record the number.

### F-02 — MINOR — Segmented-session extra passes a String key name instead of a Boolean: segmented STT is silently off
**Pack:** 6 (on-device Whisper/STT shape).
**Evidence:** `AndroidVoiceEngines.kt:116-120`:
```kotlin
putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
```
`EXTRA_SEGMENTED_SESSION` is a Boolean extra; the value passed here is
`RecognizerIntent.EXTRA_AUDIO_SOURCE` — the *String key name*
`"android.speech.extra.AUDIO_SOURCE"`, not `true`. `getBooleanExtra` on a
String value returns the default (`false`), so segmented mode is effectively
disabled. The `onSegmentResults` / `onEndOfSegmentedSession` handlers
(`AndroidVoiceEngines.kt:107-112`) and the `SegmentedTranscript` accumulator
therefore never fire in practice; the flow survives only because `onResults`
falls back to `segments.finalText()` when the primary result is blank
(`:102-104`). This looks like a copy-paste from the line above it. The
user-visible cost today is nil (graceful fallback), which is why this is
minor — but the segmented machinery is dead code as written, and if segmented
results were ever relied on for partial transcripts, they would silently
never arrive.
**Plan (draft only):** change `:117` to
`putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, true)`; add a JVM test
asserting the built `Intent` carries a Boolean `true` for that key (extract
the intent construction into a testable function first); device-check whether
`onSegmentResults` fires on the Moto G after the fix.

### F-03 — MINOR — SoundPool cues race the async load: the first cue can be silently dropped, and a corrupt .ogg fails silently
**Pack:** 8 (micro-SFX / asset audio).
**Evidence:** `OrbScreen.kt:66-68` — `soundPool.load(...)` is called inside
`remember`; `SoundPool.load` is asynchronous and there is no
`setOnLoadCompleteListener` anywhere in the repo (zero hits). `:83`:
```kotlin
runCatching { soundPool.play(soundId, 0.45f, 0.45f, 1, 0, 1f) }
```
`play()` returns `0` (not an exception) when the sample is not yet loaded,
and the return value is ignored — `runCatching` cannot catch it. So the first
`MIC_LISTEN_START` cue emitted shortly after first composition plays nothing,
with no log and no fallback. Same silence for a corrupt file: `load()` returns
`0` for an undecodable sample, `play(0, …)` returns `0`, nothing is reported.
The contract test (`ProjectContractTest.kt:104-122`) asserts only that the
manifest paths *exist as files* — it never decodes them. The files are valid
today (`OggS` magic + Vorbis headers verified, §1), so this is a latent
robustness gap, not a live breakage.
**Plan (draft only):** in `OrbScreen`, track load completion with
`setOnLoadCompleteListener` into a `MutableState<Set<Int>>` and only `play()`
samples in the loaded set (or defer the cue until loaded); check the `play()`
return value and `Log.w` on `0`. Extend `ProjectContractTest` (or a new
`SfxContractTest`) to assert each `res/raw/*.ogg` starts with `OggS` and
parses as Vorbis (header read, no Android framework needed). Consider moving
the pool into a small `OrbSoundEffects` class so the load/play contract is
unit-testable without Compose.

### F-04 — MINOR — No interruption handling on the record path: a phone call (or any backgrounding) aborts and deletes the in-progress recording
**Pack:** 6 (capture) + 7 (cancellation).
**Evidence:**
- Zero `TelephonyCallback|PhoneStateListener|PHONE_STATE|CALL_STATE` hits in
  `android/`; the recorder holds no `AudioFocus` (no `requestAudioFocus` in
  `AudioVaultRecorder.kt`).
- `MainActivity.onStop()` → `model.onStop()` → `controller.onStop()` →
  `stopNow()` → `invalidateResources()` → `recorder.abort()`
  (`MainActivity.kt:243`, `MemoirViewModel.kt:112-117`,
  `VoiceOrbController.kt:169-176,200-207`).
- `AudioVaultRecorder.abort()` (`AudioVaultRecorder.kt:105-113`) stops the
  recorder **and deletes the partial file**
  (`file?.let { check(it.delete() || !it.exists()) … }`).
- The same deletion happens on the silence path: during a call the mic is
  pre-empted, amplitude drops to zero, and after 10 s `VoicePauseDetector`
  returns `NO_SPEECH` (`VoicePauseDetector.kt:12,26`), which throws inside
  `captureLoop` and funnels into the same `fail() → stopNow() → abort()`
  chain — misattributing a call interruption as "No voice detected."

The app's design deliberately stops audio on background (WO-002 doc:
"`MainActivity.onStop()` calls full teardown synchronously"), so background
recording is not the ask. The defect is narrower: an *external* interruption
is indistinguishable from user abandonment, and the partial recording — the
user's spoken memory, up to 60 s — is destroyed instead of preserved through
the existing pending-clip recovery path (`AudioVaultRecovery`, which already
recovers orphan clips left by process death). Note the asymmetry: TTS and
playback *do* get focus-loss handling (`AndroidSpeechFocus`), only the
recorder has none.
**Plan (draft only):** in `VoiceOrbController`, distinguish interruption from
abandonment: on `onStop()` during an active recording, finish (don't abort)
the clip and surface it as a pending clip via `restorePendingClip` instead of
deleting it; add an `AudioManager` focus-loss listener on the record path (or
a `TelephonyCallback` for `CALL_STATE_RINGING/OFFHOOK`) that finishes the
clip the same way. Tests: fake-recorder test asserting `onStop()` mid-record
leaves the file on disk and sets `pendingClip`; test asserting the NO_SPEECH
error message is not shown for an interruption finish.

### F-05 — MINOR — Microphone foreground-service permissions declared, but no foreground service exists
**Pack:** 6 (capture shape / `mediaProcessing` FGS).
**Evidence:** `android/app/src/main/AndroidManifest.xml:4-5`:
```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />
```
Zero `<service>` declarations in either manifest; zero `startForeground` /
`Service(` hits in main Kotlin (grep returns only `getSystemService` calls).
Docs repeat the claim (`docs/WO-001.md:16`, `docs/WORK_ORDERS.md:10` list the
permissions; `docs/AUDIT_REPORT_WO005.md:209` describes them as the app's
permissions). Since `onStop()` tears audio down by design, background
recording is intentionally unsupported — the permissions are vestigial and
misdescribe the app to reviewers and to Play's permission review. Pack 6's
`mediaProcessing` FGS type is N/A for the same reason: there is no long
background transcription job to host in one.
**Plan (draft only):** either remove both permissions + the docs lines (if
background recording stays out of scope — the one-line fix), or, if Glenn
wants recording to survive app-switch/phone-call, build the mic FGS first and
keep them. Record the choice; do not leave declared-but-unused permissions.
No test change except a contract test asserting manifest permissions match a
checked-in allow-list (fold into `ProjectContractTest`).

### F-06 — MINOR — LGPL decision unrecorded: the repo is MIT, so a future GPL FFmpegKit build would force a relicense
**Pack:** 5 (FFmpeg LGPL).
**Evidence:** `LICENSE` is the MIT License (copyright Glenn Lee Clark IV,
GhostMan612, 2026). Zero FFmpeg surface today (§0), so nothing is violated —
but Pack 5's headline rule ("verify no `--enable-gpl` in `-buildconf`;
bundling GPL libx264 triggers GPLv3 across the app") has never been recorded
as a decision anywhere in this repo. The Tagger precedent cuts the other way:
it ships FFmpegKit `full+gpl` deliberately *because* it is GPLv3-licensed
(handbook notes C-M5). MemoirForge is MIT; adopting the same `full+gpl`
build would either violate the GPL (if the MIT license were kept) or force a
whole-app relicense to GPLv3. That is a decision to record now, not discover
at release — exactly the handbook's D6.
**Plan (draft only):** docs-only: add a "Media / FFmpeg licensing" section to
`docs/MASTER_BLUEPRINT.md` (or `README.md`) recording: "MemoirForge ships no
FFmpeg. If FFmpegKit is ever adopted, it must be the LGPL build with H.264
offloaded to `MediaCodec`; a GPL build requires a deliberate relicense to
GPLv3, Glenn's call." Add a CI grep guard (extend `ci.yml` or
`ProjectContractTest`) failing on `ffmpeg_kit|gpl: true` appearing in Gradle
files, so the decision is enforced, not just written.

### F-07 — MINOR — TTS readback 180 s cap vs unbounded echo text: long sessions can never be fully read aloud
**Pack:** 6 (TTS/readback) + 8 (batch safety — unbounded job vs fixed timeout).
**Evidence:**
- `MemoirStudio.echo()` (`MemoirStudio.kt:181-190`) joins *all* user utterances
  of a session with no length cap (`sources.joinToString("\n")`), and the
  POLISHED branch can likewise return a full scene.
- `AndroidVoiceEngines.kt:244` splits the text into 240-char chunks
  (`echoChunks`, `InterviewerActionJson.kt:46-58`); at ordinary TTS rates
  (~800 chars/min) 180 s covers roughly 2,400 characters — about ten chunks.
- `VoiceOrbController.kt:267` — `withTimeout(180_000) { finished.await() }`:
  a readback longer than 180 s of speech throws `TimeoutCancellationException`
  → `fail("Voice timed out. …")` (`:190-192`).

Failure is loud and nothing is lost, so minor — but the cap is a hard wall
with no workaround: re-tapping readback replays from the start and fails at
the same point, and there is no "resume from chunk N" path. Same bound-mismatch
family as F-01, on the other half of the voice loop.
**Plan (draft only):** make the timeout proportional to the queued text
(e.g. `estimateMs = chunks * 240 chars ÷ ~13 chars/s + margin`), or remove
the wall-clock timeout for readback and rely on user Stop + focus loss (the
existing interrupt paths). Add a test driving a 30-chunk readback through a
fake TTS that completes each chunk slowly and asserting it finishes.

### F-08 — MINOR — Onset monitor fails silently when AEC is unavailable: hands-free voice barge-in dies with no status
**Pack:** 6 (VAD / capture shape).
**Evidence:** `AndroidVoiceOnsetMonitor.start()`
(`AndroidVoiceOnsetMonitor.kt:26-28`):
```kotlin
if (!AcousticEchoCanceler.isAvailable() ||
    ContextCompat.checkSelfPermission(...) != PackageManager.PERMISSION_GRANTED) return
```
and the `catch (_: Exception) { stop() }` at `:62-64` — both silent. The
monitor is only used for hands-free barge-in during TTS
(`VoiceOrbController.kt:265`: `if (_state.value.handsFree) onset.start { … bargeIn() }`).
If `AcousticEchoCanceler` is unavailable on a device, hands-free mode
silently degrades to tap-only barge-in: the orb speaks, the user speaks over
it, nothing happens, and no status line ever says why. (The permission leg is
unreachable in practice — the controller checks permission before starting —
so the live leg is AEC availability, which is device-dependent and unmeasured
here.)
**Plan (draft only):** surface the failure: give `VoiceOnsetMonitor.start` a
failure callback (or return a `Boolean`/reason) and have the controller post
a status such as "Voice barge-in unavailable on this device — tap to
interrupt." when AEC is missing. Test: fake monitor reporting unavailable →
assert the status string appears and TTS still completes.

### F-09 — MINOR — Audio-focus ducking is treated as full loss: a notification aborts TTS readback and stops clip playback
**Pack:** 6 (AudioFocus behaviour).
**Evidence:** `AndroidVoiceEngines.kt:36-40`:
```kotlin
.setOnAudioFocusChangeListener({ change ->
    if (change == AudioManager.AUDIOFOCUS_LOSS ||
        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) onLoss()
}, …)
```
`AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` — the OS asking the app to lower its
volume briefly (e.g. a notification sound) — is mapped to the same `onLoss()`
as a permanent loss. For TTS, `onLoss` is `failCurrent("Speech audio focus was lost.")`
(`:224`), which aborts the whole readback with an error; for clip playback,
`onLoss` is `stop()` (`AudioVaultPlayer.kt:15`). A notification during a
readback therefore fails the readback instead of ducking it. Secondary nit in
the same lines: the player requests focus with `USAGE_ASSISTANT`
(`AndroidSpeechFocus`, built for speech) while its `MediaPlayer` is
configured `USAGE_MEDIA` (`AudioVaultPlayer.kt:32-33`) — the focus request
and the player disagree about what is playing.
**Plan (draft only):** split the listener: `CAN_DUCK` → lower TTS/player
volume transiently (or pause-and-resume on `AUDIOFOCUS_GAIN`), `LOSS` /
`LOSS_TRANSIENT` → current stop/fail behaviour; request playback focus with
`USAGE_MEDIA` (separate `AudioFocusRequest` for the player, or parameterize
`AndroidSpeechFocus` by usage). Tests: fake `AudioManager` focus-change test
asserting duck → volume lowered and speech continues, loss → stop/fail.

## 3. Pack-by-pack verdicts

- **Pack 1 (Audio Tag Formats) — N/A.** No audio tags are read or written
  anywhere (zero ID3/MP4/FLAC hits). Utterance metadata (`audioPath`,
  `startMs`/`endMs`, confidence) lives in the vault DB and is dropped at
  export — but that lossy-export point is already filed as R-12; Pack 1's
  tag-write rules (ID3v2.3 default, DJ-frame preservation) have no surface to
  apply to. The only metadata read is duration via `MediaMetadataRetriever`
  in `AudioVaultRecovery.kt:28-31`, which reads no tags.
- **Pack 5 (FFmpeg & ffprobe LGPL) — no surface; one decision to record.**
  Zero FFmpeg surface (§0). The 16 kHz WAV prep shape is achieved without
  FFmpeg (recorder → MediaCodec decode → PCM pipe). F-06 is the standing-rule
  record. The `packaging.resources.excludes += "META-INF/LGPL2.1"`
  (`build.gradle.kts:58`) is a pre-emptive exclusion with no LGPL library
  behind it — harmless, no action.
- **Pack 6 (On-Device Whisper & VAD) — migration spec, not a description.**
  No whisper.cpp, no VAD model, no `VOICE_RECOGNITION` ASR feed: STT is
  platform on-device `SpeechRecognizer`. What *is* built matches the pack's
  capture shape (16 kHz mono PCM16, §1) with the documented deltas (recorder
  `MIC`, onset `VOICE_COMMUNICATION` + AEC). n_threads = 2 is correct for the
  Dimensity 6300 (§1). Findings: F-01, F-02, F-04, F-05, F-08.
- **Pack 7 (Cancellation & Delivery, single-flight guard) — serialization holds; reject-shape does not.**
  Heavy ops serialize via `MemoirStudio`'s `Mutex` + the engine's `Mutex`
  (§1); native cancel is epoch-based and measured (174 ms, WO-006 gates).
  Pack 7's `tryLock` + `BusyException` shape is not implemented (queue
  instead of reject) — recorded as a nuance in §1, not filed, because the
  ViewModel gate and cancel-before-unload ordering close the observable gap.
  Model delivery (SHA-256 + `.tmp` + atomic rename) holds for the GGUF import
  path; Range resume is N/A (SAF file pick, no download). Findings: none
  filed under Pack 7 directly; F-01/F-04 are its bound/cancellation family.
- **Pack 8 (Art, LUFS & Batch Safety) — loudness N/A; SFX covered; no batch jobs.**
  No loudness normalisation or ReplayGain anywhere (zero hits): the three
  output levels are fixed constants (SFX `0.45f`, TTS default, player
  default). There is no loudness feature to mis-calibrate and no user-facing
  loudness defect demonstrated, so this is recorded as N/A with reason rather
  than filed — do not inflate it. No batch audio job exists (no batch
  transcription/export), so batch progress/resume rules are N/A. SFX finding:
  F-03. The six-step atomic tag-write protocol is N/A (no tag writes).
- **Pack 9 (Golden Fixtures & CI) — not this track's lens, one note.**
  No synthetic audio fixtures exist (no generated tones/clips in tests);
  audio tests are JVM fakes (`AudioVaultRecorderTest`,
  `VoiceOrbControllerTest`, etc.). A 0.5 s 16 kHz sine fixture + a
  corrupt/truncated-`.m4a` fixture would directly serve F-01/F-03 tests; the
  plans above name them. Not filed as a separate finding — it is the test
  shape for F-01/F-03.

## 4. Suspected gaps checked and refuted (with evidence)

- **Unbounded recording** — refuted: 60 s `maxTurnMs` cap
  (`VoicePauseDetector.kt:13,24`).
- **Silent assumption that input is already 16 kHz** — refuted: the decoder
  `check`s sample rate, channel count, and PCM encoding loudly
  (`AacPcmDecoder.kt:20-21,34-38`).
- **Corrupt/missing/truncated clip crashes or hangs STT/playback** — refuted:
  STT decode errors → `onError` with clip kept
  (`AndroidVoiceEngines.kt:143-151`); playback errors → `onErrorListener` /
  `try/catch` with a user message (`AudioVaultPlayer.kt:21-56`); recovery
  rejects zero-length/unparseable orphans (`AudioVaultRecovery.kt:18-25`).
- **Two heavy jobs OOM-colliding on a 4 GB phone** — refuted: Studio `Mutex`
  + engine `Mutex` serialize all heavy work (§1).
- **Export dropped while orb busy** — already filed as R-05; the WO-006 P3-03
  hint now surfaces instead of a silent drop. Not re-filed.
- **Unbounded whole-document export in RAM** — already filed as R-20. The
  audio pipeline adds no new angle: STT decode streams chunk-wise
  (`AacPcmDecoder.kt:50-57`) and no audio path holds a whole file in RAM.
  (One adjacent note: `MemoirApplication.openStudio` reads the whole seed DB
  into RAM for hashing — `MemoirApplication.kt:47-50` — but that is the
  lexical seed, not audio, and out of this track's scope.)

## 5. Ranked implementation-PR plans (draft plans only — nothing built)

| Plan | Findings | Scope (draft) | Gating |
|---|---|---|---|
| **A1 — STT/TTS timeout bounds** | F-01, F-07 | Derive both timeouts from the audio/text length (`VoiceOrbController.kt:242,267`); fake-engine tests (50 s recognition of a 60 s clip succeeds; 30-chunk readback completes); Moto G timing measurement for a real 60 s clip. | None — land first |
| **A2 — STT intent + onset feedback** | F-02, F-08 | Fix the segmented-session extra to Boolean `true`; onset-unavailable status surfaced in the controller; intent-construction test; device check that `onSegmentResults` fires. | None |
| **A3 — SFX load/play contract** | F-03 | `OnLoadCompleteListener` gating + `play()` return check in `OrbScreen`; `OggS`/Vorbis header assertions in the contract test; optional `OrbSoundEffects` extraction. | None |
| **A4 — Interruption-safe recording** | F-04, F-05 | Finish-instead-of-abort on `onStop()` mid-record + pending-clip surfacing; record-path focus/call listener; remove vestigial FGS permissions *or* build the mic FGS — Glenn's call on which half. | Glenn's call (FGS half) |
| **A5 — Focus ducking + LGPL record** | F-09, F-06 | Split duck vs loss in `AndroidSpeechFocus`; `USAGE_MEDIA` focus for the player; docs-only LGPL standing rule + CI grep guard against `ffmpeg_kit`/`gpl: true`. | None (docs half needs no gate) |

## 6. What this track could not verify

- **On-device recognition latency** for a 60 s clip (F-01's exact margin) —
  no Android SDK on this VM, no device run; the bound mismatch itself is
  proven in code, the wall-clock cost is not.
- **Whether `onSegmentResults` ever fires** on the Moto G with the current
  mistyped extra (F-02) — needs a device log check.
- **Whether `AcousticEchoCanceler.isAvailable()` is true on the Moto G 2025**
  (F-08's live leg) — device property, unmeasured here.
- **Telephony behaviour of `MediaRecorder` during a call** (silence vs error)
  — F-04 rests on the code paths that are certain (`onStop` teardown,
  `NO_SPEECH` abort), not on a device observation of mic pre-emption.
- **Whether CI is currently green on `feea689`** — workflow file not
  re-audited on this track; the prior audit (§4 of the main report) covers CI.

## Finding counts

| Severity | Count |
|---|---|
| Blocker | 0 |
| Major | 1 (F-01) |
| Minor | 8 (F-02–F-09) |
| **Total** | **9** |
