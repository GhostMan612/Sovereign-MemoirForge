# WO-008 — Voice Capture Hygiene, M-01 Tab-Switch Preservation & Zero-INTERNET Model Acquisition

Closes the WO-008 slice of `docs/AUDIT_REPORT_ADVERSARIAL_2026-12-08.md` on branch
`feat/wo-008-voice-ux-and-zero-internet`, based on `main` `e791bff` (WO-007
merged).

## Changes

### 1. Barge-in no longer records the orb's own TTS (#2)

- The m-03 "grace recording" (starting `AudioVaultRecorder` while the readback
  is still speaking) is removed. `VoiceOrbController` no longer opens the
  microphone during TTS at all: the readback owns the mic until it is
  interrupted.
- On barge-in (onset gate or tap), TTS is interrupted immediately
  (`tts.interruptImmediately()` through `invalidateResources()`), then the
  capture loop waits a **150 ms post-TTS settle window**
  (`POST_TTS_SETTLE_MS`) before `recorder.start()`. The settle is an injectable
  `settle: suspend (Long) -> Unit` constructor lambda (default `delay`), so JVM
  tests drive it deterministically with virtual time.
- No buffer that overlapped TTS is ever persisted: nothing is recorded during
  playback, so there is no contaminated clip to save.
- The onset monitor (AEC-enabled `AudioRecord`, `VOICE_COMMUNICATION`) still
  listens during playback; it only triggers the barge-in.

### 2. Tab switch preserves the partial clip (M-01) (#8)

- Bottom-nav taps and deep-link navigation now call
  `MemoirViewModel.pauseAudioForNavigation()` →
  `VoiceOrbController.pauseForNavigation()` → the lifecycle-stop path
  (`interruptTurn`): the recorder is finished (not aborted), the clip is kept
  as the pending clip, and the orb returns to IDLE with the
  "Recording interrupted — clip kept" status.
- The explicit Stop button keeps its delete semantics (`stopNow()`); Home-stop
  teardown is unchanged.
- The clip stays linked to the active session and is recoverable through the
  normal Retry / type-transcript / Discard queue.

### 3. Zero-INTERNET model acquisition (#11)

- Deleted the in-app HTTP downloader: `ai/SharedGgufDownloader.kt` and its
  test, `MemoirStudio.downloadSharedModel()`, the two
  `MemoirViewModel.downloadSharedModel()` entry points, and
  `SharedStoreUiState.downloadProgress`.
- `SuggestionAction.DOWNLOAD` is now `ACQUIRE` (the model must be acquired
  outside the app).
- The Settings shared-model section now offers **"Open in browser"** per
  missing model (and for the recommended model) instead of Download.
  `MemoirViewModel.openModelPage()` fires an `ACTION_VIEW` intent at the
  catalog's exact GGUF file URL and reports "No browser is available" on
  `ActivityNotFoundException`.
- `ModelCatalog.QWEN_2_5_0_5B_INSTRUCT.downloadUrl` now points at the real
  file (`.../resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf`; confirmed against
  the HuggingFace tree API, repo revision `9217f5db…` matches the pin).
- `MissingModelScan` and the 2× free-space import gate
  (`ModelStorageManager.requireFreeSpace`) are unchanged and intact.
- `AndroidManifest.xml` still declares no `INTERNET` permission, and
  `ProjectContractTest` still asserts its absence.

## Regression tests

- `ModelCatalogTest.everyApprovedUrlIsTheExactGgufFile`: every catalog URL is
  `https://huggingface.co/.../resolve/main/<pinned fileName>` and nothing else.
  (`ProjectContractTest` already pins the zero-`INTERNET` manifest.)
- `VoiceOrbControllerTest.bargeInInterruptsTtsThenWaitsTheSettleWindowBeforeRecording`:
  TTS is interrupted first, no recorder start before the settle window, one
  start after it.
- The voice harness recorder now fails any `start()` while TTS is speaking, so
  every voice test enforces zero TTS/mic overlap.
- `VoiceOrbControllerTest.navigationDuringRecordingKeepsThePartialClip`:
  navigation finalizes and keeps the clip instead of deleting it.
- Existing barge-in tests updated to advance the settle window.

## Final gates

- **JVM:** 56 suites / **492 tests / 0 failures / 0 skipped** (the deleted
  downloader suite and grace tests are gone; the new settle, navigation and URL
  tests are included).
- **ETL:** `python3 etl/build_seed_db.py --check` passes (logical dump
  `73d1c328…`, nothing written); `python3 -m unittest discover -s etl` → 8
  tests OK.
- **assembleDebug + lintDebug:** pass; **0 lint errors**, 30 warnings
  (GradleDependency 11, UsableSpace 6, InlinedApi 5, UnusedResources 4,
  IconXmlAndPng 2, ChromeOsAbiSupport 1, OldTargetApi 1).
- **16 KB ELF:** all 8 arm64 libraries `0x4000`; `zipalign -P 16` passes.
- **Debug APK:** `20,196,749` bytes,
  SHA-256 `b5094ba065a84c3882ab79443d4bd717b6ada30b7a44f3761871ab6bd69989b3`.

## Not covered here

- **Device legs:** real barge-in with AEC on the Moto G (does the 150 ms window
  actually suppress the speaker tail?), tab-switch during a real recording,
  and the browser intent round-trip. The `androidTest` suite has still never
  run; do not run `connectedDebugAndroidTest` against a device holding a real
  vault without a backup.
- **Doc follow-up (WO-009):** `docs/specs/gguf-shared-store-device-checks.md`
  still describes D4/D14 download legs; they are superseded by the
  zero-`INTERNET` acquisition decision.
