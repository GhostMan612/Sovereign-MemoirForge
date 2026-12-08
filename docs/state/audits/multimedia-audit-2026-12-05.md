# Multimedia / MediaStore / FFmpeg / Whisper Lens — Adversarial Deep-Audit
## GhostMan612/Sovereign-MemoirForge

- **Date:** 5–6 Dec 2026
- **Repo / base:** `GhostMan612/Sovereign-MemoirForge`, main `feea689610ecf6184dfb808412d814c6e8e8ea64`
  ("fix(wo-006): close deep-audit P2/P3 findings") — the base all four tracks audited.
  Coordinator note: main has since advanced to `a41024b8c372e2dab06d871b587f9f3b7ae575c0`
  (PR #1, docs-only handbook placement). The `feea689..a41024b` diff is 2 files
  (`docs/handbooks/README.md` + one PDF, 13 insertions); no code changed, so every
  finding below carries forward to `a41024b` unchanged.
- **Lens:** Multimedia / MediaStore / FFmpeg / Whisper 10-pack (set #47) — notes at
  `~/workspace/research_notes/multimedia-mediastore-ffmpeg-whisper-master-handbook-notes.md`
  (387 lines). Packs 1–10 as they apply: Pack 1 audio tags, Pack 2 EXIF/XMP & privacy,
  Pack 3 scoped storage & MediaStore, Pack 4 thumbnails, Pack 5 FFmpeg LGPL, Pack 6
  on-device Whisper & VAD, Pack 7 cancellation & delivery, Pack 8 atomic commit /
  loudness / batch safety, Pack 9 golden fixtures & CI, Pack 10 blueprints 3–4.
- **Method:** 4 parallel read-only tracks against a detached worktree at
  `~/workspace/sovereign-memoirforge-audit-wt-2` (HEAD `feea689`, clean). No commits,
  pushes, branches, PRs, or merges. No file in the repo or its clone was modified.
  The coordinator synthesized this report from the four track files plus independent
  spot-checks (§2); it did not re-audit. The suite was not run by any track (no Android
  SDK on this VM); the coordinator verified CI from the run artifact instead (§7).
- **Coordinator reconciliation:** track findings were merged where two or more tracks
  filed the same gap (see §2), one finding was split (V-08), one severity dispute
  was settled by the coordinator (V-02/S-06), one track premise was refuted (the
  WO-006 atomic-SAF-write closure does not exist — R-04 still open), and one
  head-count claim was corrected against CI evidence (205 vs 211 tests).

## Verdict: NOT RECONCILED — no green light

The voice stack is real, offline, and mostly careful — the onset gate matches Pack 6's
capture shape, the STT path has a timeout, a generation token, and a real cancel path,
the GGUF engine already demonstrates the native-cancel pattern Pack 7 wants, and the
app touches no shared media at all (zero MediaStore / ExifInterface surface, by design).
What is actually wrong is concentrated in three places: **the capture lifecycle destroys
user data** (any lifecycle stop aborts and deletes the in-progress recording, and the
longest legal turn can never be transcribed under the 45 s STT budget); **the vault
holds voice it cannot delete and cannot protect** (no utterance deletion, plaintext at
rest); and **the test suite has a structural hole precisely where this lens looks**
(the real voice/audio implementations have zero tests, the Pack 9 `<500 ms` abort SLA is
asserted nowhere, and the WO-006 epoch wiring is pinned by a single assertion). The
whisper.cpp migration is a spec, not a description: zero `whisper` hits in `android/` or
`docs/`, and its adoption is Glenn's decision D8, not this audit's.

## Finding counts (reconciled)

| Severity | Count |
|---|---|
| Blocker | 0 |
| Major | 10 |
| Minor | 19 |
| **Total** | **29** |

- Majors: M-01–M-10 (lifecycle abort deletes clip; MIC+AAC ASR feed; 45 s vs 60 s
  bound; no clip deletion; plaintext at rest; no abort-SLA test; onset gate untested;
  real engines/decoder/player untested; export write path untested; epoch wiring
  thinly pinned).
- Minors: m-01–m-19 (segmented extra; silent onset no-op; no pre-roll; busy-drop
  residue; decode unwind; raw STT codes; no silence trim; decoder unconfined;
  no import disk gate; no EXIF/GPS infra; SoundPool race; vestigial FGS permissions;
  LGPL decision unrecorded; TTS 180 s cap; ducking as loss; busy-hint test shape;
  prose-coach scoping; delete/search edges; CI gaps).
- Track-raw total was 34 (10 + 6 + 9 + 9); five merges (§2) bring it to 29.

## 1. Scope: what was audited, what was not

- **In scope:** voice capture & dictation (onset monitor, `MediaRecorder` clip,
  platform on-device `SpeechRecognizer` via PCM pipe, TTS readback, utterance
  playback, micro-SFX), media storage & privacy (vault layout, SAF export/import,
  manifest permission matrix, EXIF/thumbnail surface), the audio pipeline (FFmpeg
  absence, 16 kHz shape, focus handling, heavy-op serialisation), and the test/CI
  shape for all of it (Pack 9 fixtures, Pack 10 blueprints 3–4, `.github/workflows/ci.yml`).
- **Out of scope / not re-filed:** findings R-01–R-26 from the offline-doc-publishing
  audit (base `d73a788`) and every WO-005 remediation closure (P1-01–P1-03,
  P2-01–P2-17) and WO-006 remediation closure (DEEP P2/P3) — cited only where a track
  adds a genuinely new angle or corrects a premise. WO-006 P3-03 (busy-orb CommandGate
  snackbar) was re-verified holding in code by three tracks and is not re-filed; its
  residues are filed as m-04 and m-16. The backup/restore audit ran in parallel in a
  different worktree; its findings (BR-01–BR-27) are cited where adjacent, not duplicated.
- **Decisions needed from Glenn (not decided here):** D8 (whisper.cpp vs stay on
  platform STT), the MIC vs `VOICE_RECOGNITION` archival question, the
  foreground-service question, at-rest encryption shape, the 2× vs 1.5× disk rule,
  and the export-gate exemption — see §5.

## 2. Reconciliation notes (what changed between tracks and this report)

- **Merged — same gap, multiple tracks:**
  - V-01 (rotation/screen-off/backgrounding aborts and deletes the partial clip) +
    F-04 (no interruption handling on the record path; phone call → same abort chain,
    misattributed as NO_SPEECH) → **M-01**. Same root cause
    (`onStop` → `stopNow` → `recorder.abort()` deletes the file); F-04 adds the
    call-interruption angle and the NO_SPEECH misattribution.
  - V-02 (ASR feed is `MIC` + 32 kbps AAC) + S-06 (same `MIC` source, filed as a
    minor decision-to-record) → **M-02**. See the severity dispute below.
  - V-03 + F-02 (segmented-session extra passes a String key name instead of a
    Boolean) → **m-01**. Identical bug, identical line.
  - V-04 + F-01 (45 s STT budget vs 60 s maximum turn) → **M-03**. Identical bound
    mismatch; F-01 adds that retry hits the same wall.
  - V-05 + F-08 (onset monitor silently no-ops when AEC is unavailable) → **m-02**.
    Identical silent `return`; V-05 adds the fixed-threshold/no-calibration half.
- **Split — V-08:** the decode-job finding had two halves. Its test half (no STT
  abort-latency test) folds into **M-06** (T-01, the general `<500 ms` abort-SLA gap);
  its mechanism half (10 s `dequeueInputBuffer`/`dequeueOutputBuffer` timeouts let a
  cancelled decode job linger) stands alone as **m-05**.
- **Severity dispute settled — M-02 (V-02 + S-06), with a dissent on record.** Track 1
  rates the `MIC` + 32 kbps AAC ASR feed **major** (the central Pack 6 rule, violated
  on exactly the feed it is written for). Track 2 rates the same source choice
  **minor** (plausibly right for an *archival* clip; no accuracy measurement either
  way). Track 3 rates it **not a finding** (OEM processing desirable for an archive
  clip; the platform recognizer is built to consume it). The coordinator keeps it
  **major**, for two reasons: (a) the Pack 6 rule is written for the ASR feed, and
  this clip *is* the ASR feed — the onset monitor, where the rule does not apply,
  got the careful source choice while the dictation clip did not; (b) the
  archival-fidelity argument is real but is nowhere recorded in code or docs — no
  comment at `AudioVaultRecorder.kt:123` explains the choice. The dissent is
  preserved: there is no measured word-error rate either way, platform
  `SpeechRecognizer` tolerates the feed today, and Glenn's call (keep `MIC` for
  archival fidelity, switch to `VOICE_RECOGNITION`, or capture PCM) gates the fix.
  The fix plan carries all three options (§3, M-02).
- **Premise correction — the WO-006 atomic-SAF-write closure does not exist (track 2
  §2).** Track 2 was asked to verify "the prior audit's P2" as a WO-006 closure.
  `docs/WO-006_REMEDIATION.md` closes DEEP-P2-01–P2-05 (cue events, native epoch,
  round icon, distillation labelling, prose-coach scoping) — none touches the SAF
  export path. The atomic SAF write is R-04 from the prior audit; it was never a
  WO-006 item, no WO-006 commit claims it, and the direct `openOutputStream` write
  is still live at `feea689` (`ui/MemoirViewModel.kt:103-113`). **R-04 stands open,
  with no regression and no partial fix.** Do not re-file it here; do not cite WO-006
  as having closed it.
- **Head-count correction — 205 vs 211 tests.** The masterbook closeout doc says
  "MemoirForge runs 205 JVM tests (main `feea689`)". Track 4 reconciled the WO-006
  doc's "26 suites / 211 tests / 0 failures" exactly by grep-count (187 `@Test`
  annotations + 25 parameterized orb cases − 1 method = 211). The coordinator
  settled it against CI evidence: the artifact of run **47673793399** (main
  `a41024b`, success, 6 Dec 2026) contains the Gradle test report index reading
  **211 tests, 0 failures, 0 ignored, 4.754 s**. The 205 figure is stale/wrong;
  211 is the CI-measured number. (Pass/fail at `feea689` itself was never read from
  a run by any track; the `a41024b` run is docs-only over `feea689`, so the count
  carries.)
- **Folded:** track 3's "queue-instead-of-reject" nuance (Pack 7's `tryLock` +
  `BusyException` shape is not implemented; heavy ops serialize behind a `Mutex`
  instead) is recorded in §4, not filed — the ViewModel gate and
  cancel-before-unload ordering close the observable gap. Track 2's S-05 note that
  Pack 4 is N/A with reason (no thumbnail surface) is recorded in §4, not filed.
  Track 4's observation that two unrelated `!!`s remain near the TTS fix
  (`AudioVaultRecorder.kt:64`, `MemoirStudio.kt:149`) is recorded in §4, not filed.
- **Coordinator spot-checks (verified independently of track reports):** remote head
  `a41024b` via `gh`; `feea689..a41024b` diff is docs-only (2 files); zero `whisper`
  hits in `android/` or `docs/` at `a41024b` (re-confirmed via `git grep`); zero
  `VOICE_RECOGNITION` hits in `android/app/src/main`; onset-monitor shape confirmed
  in code at `a41024b` (`AndroidVoiceOnsetMonitor.kt:30-56` — 16 kHz mono PCM16,
  `VOICE_COMMUNICATION`, AEC attached, RMS 2200, 4-frame gate); NDK r27
  (`27.0.12077973`, `android/app/build.gradle.kts:17`) with the 16 KB page-size flag
  in `android/app/src/main/cpp/CMakeLists.txt:10,39`; CI run 47673793399 success with
  the 211/0 test report in its artifact.
- **Cross-refs to the sibling backup audit (not re-filed):** BR-18 is the same
  busy-drop residue as m-04 from the backup angle; BR-10/BR-20 are the same
  lifecycle-loss family as M-01 from the recovery angle; BR-16's Pack 9 suite is the
  backup half of M-06–M-10's test gaps; R-04/R-06 (prior audit) are the parents of
  M-09's test gap.

## 3. Findings

### Majors

#### M-01 — MAJOR — Any lifecycle stop or interruption aborts the in-progress recording and deletes the partial clip (V-01 + F-04)
**Evidence:** `MainActivity.kt:218` — `onStop()` calls `model.onStop()` unconditionally,
with no `isChangingConfigurations` check and no `android:configChanges` on the activity
(zero hits for either). `MemoirViewModel.kt:117-122` → `VoiceOrbController.onStop()`
(`VoiceOrbController.kt:167-174`) sets `foreground = false` and calls `stopNow()` →
`invalidateResources()` (:274-282) → `recorder.abort()`. `AudioVaultRecorder.kt:99-110`
— `abort()` stops/releases the backend and then **deletes the partial file**.
The status copy set by `stopNow()` ("Stopped. Completed clips and saved memories are
kept.", :170-171) is misleading for this path: the in-progress clip is not kept, it is
deleted. Recovery cannot help: `AudioVaultRecovery.findPending` only recovers files
that still exist on disk. Related: the manifest declares `FOREGROUND_SERVICE` and
`FOREGROUND_SERVICE_MICROPHONE` (`AndroidManifest.xml:4-5`), but **no `Service`
subclass exists** and no `startForeground` call exists — the permissions are dead
declarations, and recording is foreground-only by controller design
(`launchOperation` rejects background starts, :184-188). So a screen timeout (default
30 s) during a 60 s turn, a rotation, an app-switch, or an incoming call all take the
same path: up to a minute of dictated audio destroyed, with no way back. The call
angle (F-04): zero `TelephonyCallback|PhoneStateListener` hits; the recorder holds no
`AudioFocus`; during a call the mic is pre-empted, amplitude drops to zero, and after
10 s `VoicePauseDetector` returns `NO_SPEECH`, which funnels into the same
`fail() → stopNow() → abort()` chain — misattributing a call interruption as "No
voice detected."
**Why major, not "by design":** delete-on-abort *is* intentional for a user-initiated
Stop — it is test-pinned (`VoiceOrbControllerTest.stopDuringCaptureAbortsWithoutWritingAPrimarySource`).
The defect is that the **same** path runs for lifecycle stops and interruptions the
user did not ask for. Rotation is the sharpest case: the `ViewModel` (and the
controller) survive config change, but the turn is already dead — generation bumped,
task cancelled, file deleted.
**Pack:** 7 (cancellation must not destroy user data; the GGUF side cancels
*inference* and keeps the vault — the voice side cancels the *recording* and deletes
it) + 6 (capture).
**Plan (draft only):** (1) `MainActivity.onStop()`: skip `model.onStop()` when
`isChangingConfigurations` is true; the `ViewModel` survives and the turn continues
across the config change. (2) Split `abort()` into user-initiated abort (delete the
partial, current behaviour) and lifecycle abort (keep the file, surface it as
`pendingClip` via the existing `restorePendingClip` path, status "Recording
interrupted — clip kept, retry transcription or type it"). `finish()` already produces
an `AudioClip`; a lifecycle-abort path should stop the backend and return the partial
as a clip instead of deleting it. (3) Decide the screen-off/background case explicitly
(Glenn's call — §5): either keep foreground-only and say so in the UI copy, or add a
real `microphone`-type foreground service so a turn survives screen-off. Do not leave
the permission declared while no service exists. (4) Fix the `stopNow()` status copy
to distinguish "Stopped — partial clip deleted" from "Stopped — completed clips kept".
(5) Add a record-path focus-loss listener (or `TelephonyCallback` for
`CALL_STATE_RINGING/OFFHOOK`) that finishes the clip the same way, and never surface
the NO_SPEECH message for an interruption finish.
**Tests:** rotation-equivalent test: start a turn, call `onStop()` with a lifecycle
flag, assert the partial clip survives as `pendingClip` and the file still exists;
user-stop test stays as-is (delete pinned). JVM test with a fake `VoiceRecorder`
recording `abort()` vs `finish()` calls. Device test: rotate mid-recording on the
Moto G, assert the turn continues; lock the screen mid-recording, assert the clip is
kept. Note (process-death orphan, not filed separately): if the process dies
mid-recording, the `.m4a` remains but is typically unfinalized (no `moov` atom);
`findPending` skips it (duration reads as 0) and nothing ever cleans it up — fold an
orphan sweep into fix (2).

#### M-02 — MAJOR — The ASR feed is captured with MIC + 32 kbps AAC, not Pack 6's VOICE_RECOGNITION PCM (V-02 + S-06)
**Evidence:** `AudioVaultRecorder.kt:121-128` (`AndroidRecorderBackend.start`):
`setAudioSource(MIC)`, `MPEG_4`, `AAC`, 16 kHz, mono, 32 kbps. `VOICE_RECOGNITION`:
zero hits in `android/app/src/main`. The only audio sources are `MIC` (dictation clip)
and `VOICE_COMMUNICATION` (onset gate — correctly, §4). The STT feed is therefore a
**lossy transcode**: AAC at 32 kbps, decoded back to PCM by `AacPcmDecoder` before it
reaches the recognizer. Pack 6 wants 16 kHz mono PCM16 captured with
`VOICE_RECOGNITION` — raw, without OEM AGC/noise-suppression colouring the speech
features and without a lossy codec in the middle. Two compounding quality hits:
(a) `MIC` leaves OEM AGC/NS active, which is precisely the processing the book says
distorts speech features; (b) 32 kbps AAC is a low-bitrate lossy stage before any
recognizer sees the audio. The 16 kHz / mono parts of the shape are already right;
only the source and the codec are wrong.
**Why major (coordinator's call — dissent recorded in §2):** this is the central Pack
6 rule, violated on exactly the feed the rule is written for, and it is a blocking
precondition for any whisper.cpp migration, whose accuracy premise is clean PCM.
Platform `SpeechRecognizer` tolerates the feed today and no accuracy complaint is on
file, so this is not a blocker — but it is the live accuracy defect for the current
STT path. The archival-fidelity counter-argument (track 2/3) is real but unrecorded
and unmeasured.
**Pack:** 6 (capture).
**Plan (draft only):** (1) Change the audio source to `VOICE_RECOGNITION`. Verify on
the Moto G that `VOICE_RECOGNITION` + AAC still records, and A/B the recognizer output
on Glenn's voice before/after. (2) Decide the codec (Glenn's call, §5 — two options):
(a) keep AAC but raise the bitrate (e.g. 64–96 kbps) as a cheap improvement; or
(b) capture raw PCM — replace the `MediaRecorder` backend with an `AudioRecord`
`VOICE_RECOGNITION` 16 kHz mono PCM16 writer (WAV or raw PCM in the vault), which also
removes the `AacPcmDecoder` transcode from the STT path entirely and is the exact
Pack 6/Whisper capture shape. Option (b) is the migration-ready choice; it changes
the vault clip format, so it needs a migration note for existing `.m4a` clips (keep
the decoder for old clips). (3) If (b): `AacPcmDecoder` stays as the legacy-clip
decoder; new clips are fed to STT as raw PCM (or via a WAV reader), and the 16 kHz
hard checks become the resample-or-reject gate for foreign clips. Record the
archival-fidelity decision in a code comment at `AudioVaultRecorder.kt:123` either way.
**Tests:** JVM test asserting the recorder backend config (source, rate, channels) via
the existing `RecorderBackend` seam; device A/B: same scripted utterances through
platform STT before/after, word-error comparison on the Moto G; regression test that
a legacy `.m4a` clip still transcribes after the change.

#### M-03 — MAJOR — STT wait (45 s) is shorter than the longest legal turn (60 s): the longest turns can never be transcribed (V-04 + F-01)
**Evidence:** `VoicePauseDetector.kt:9` — `maxTurnMs: Long = 60_000`: a turn may legally
record for 60 seconds. `VoiceOrbController.kt:242` — `withTimeout(45_000) {
transcript.await() }`. On timeout the turn fails with "Voice timed out. Any completed
clip is kept; use text input." `VoiceOrbController.kt:145-150`
(`retryTranscription`) re-enters the *same* `transcribeAndRespond` with the *same*
45 s timeout, so retrying a 60 s clip that needs > 45 s to recognize fails
identically, every time. Nothing extends the deadline: `onPartial` (:236) only updates
`partialTranscript` state; the `withTimeout` is fixed. A 60 s clip needs its full audio
decoded and recognized inside 45 s of wall clock. Decode is faster than real time, but
on-device recognition latency on a 4 GB Moto G is unmeasured anywhere in the repo, and
the margin is negative by construction: the longest legal input exceeds the wait budget
by 15 s before any device slowness is counted. Failure is loud and the clip is
preserved (typed transcript remains available), so this is major, not blocker — but it
is a hard functional cap on the flagship voice flow, and the retry path is futile for
exactly the clips that hit it.
**Pack:** 6 (capture shape) + 7 (cancellation/delivery bounds) + 9 (abort-latency SLA —
the timeout is the only STT deadline, and it is not scaled to the work).
**Plan (draft only):** derive the timeout from the clip instead of a constant — e.g.
`withTimeout((clip.durationMs + 30_000).coerceAtLeast(45_000))` using
`clip.endMs - clip.startMs` (already carried on `AudioClip`), or reset/extend the
deadline on each partial result (recognition is demonstrably progressing). Add a JVM
test with a fake `VoiceSttEngine` that completes at 50 s for a 60 s clip and asserts
success, plus a test that a genuinely stalled recognizer still surfaces the timeout
error. Device-check: time on-device recognition of a real 60 s clip on the Moto G and
record the number.

#### M-04 — MAJOR — No way to delete a recorded voice clip: utterances and their audio files are unerasureable (S-01)
**Evidence:** `core/MemoirStudio.kt:253-256` exposes exactly four deletes —
`deleteChapter`, `deleteScene`, `deleteEntity`, `deleteOpenLoop`. There is **no
`deleteUtterance`, no `deleteSession`, no "clear vault", no audio-file deletion**
anywhere in `MemoirStudio` or the UI (`VaultScreen` / `ManuscriptScreen` offer delete
only for chapters, scenes, entities, open loops). `data/MemoirDatabase.kt:56-59` has
`deleteEmptySession(id)`, but it *refuses* any session that contains utterances
(`require(utterances(id).isEmpty())`) — by design, a session holding voice recordings
can never be deleted through it. Worse, it has **zero production callers** — it is
dead API from the user's point of view. There is no `DELETE FROM utterances` statement
anywhere in main code, and no `File.delete()` call against an audio path anywhere
except the recorder's own abort path (`AudioVaultRecorder.kt:106`, partial-clip cleanup
only). Consequence: every voice recording the user ever makes — raw voice, the most
biometrically sensitive data in the vault, attached to verbatim text and real names —
accumulates in `filesDir/memoir_vault/audio/` forever. The user cannot remove a
mis-recorded turn, a clip recorded by mistake, or their own voice on request. The app
positions itself as a *private* vault ("The private vault", `VaultScreen.kt:50`; "The
real name stays in the private vault", `ManuscriptScreen.kt:218`) but gives the user
less control over their voice data than over a chapter title.
**Pack:** 3 (scoped storage is about user control of their media, not just
permissions); Pack 2 privacy corollary (data the user cannot remove is data the user
does not control).
**Plan (draft only):** (1) `data/MemoirDatabase.kt`: add `deleteUtterance(id)` — delete
the row, return the stored `audioPath` so the caller can unlink the file; add
`deleteSession(id)` — delete the session's utterances (collecting their audio paths),
then the session row. Both `@Synchronized`, in the style of the existing deletes.
(2) `core/MemoirStudio.kt`: add `deleteUtterance(id)` / `deleteSession(id)` operations
that call the DB delete, then delete each returned audio file **only if** its canonical
path is confined to `filesDir/memoir_vault/audio/` and ends `.m4a` (reuse the
`AudioVaultPlayer` confinement check as a shared helper — see m-08), best-effort with
a surfaced error if unlinking fails after the row is gone. (3) `ui/VaultScreen.kt`:
confirmation-gated delete affordance per utterance (voice clips) and per session,
wired through the existing `MemoirViewModel.run {}` channel (WO-006 DEEP-P3-02 already
wired confirmation-gated deletes for chapters/scenes/entities/open loops — follow that
exact UI pattern). (4) **Tests:** `MemoirDatabaseTest` — deleting an utterance removes
the row and returns the path; deleting a session removes all its utterances;
traversal-guard test — file outside the vault dir is never unlinked; ViewModel test —
delete while orb is busy surfaces the busy hint, not a silent drop (R-05 interaction).
Also add a repo test asserting `deleteEmptySession` is either wired to a Studio
operation or removed as dead API.

#### M-05 — MAJOR — Vault DB and voice clips are plaintext at rest; the "private vault" relies solely on the OS sandbox (S-02)
**Evidence:** zero `encrypt` / `SQLCipher` / `sqlcipher` hits in `android/app/src/main`,
`docs/MASTER_BLUEPRINT.md`, or `README.md` at `feea689`. `build.gradle.kts` has no
SQLCipher / `EncryptedFile` / Tink dependency; the only SQLite is
`androidx.sqlite:sqlite-bundled:2.5.0`. `memoir.db` is a plaintext SQLite database in
the private database dir (`MemoirApplication.kt:56`, `MemoirDatabase.kt:15-22` — WAL,
foreign keys, busy timeout, no encryption pragma). It holds verbatim speech, real
names, entity tables, and absolute audio paths (`schema/memoir_v1.sql:17,25-52`).
Voice clips are plaintext AAC/MPEG-4 files in `filesDir/memoir_vault/audio/`
(`AudioVaultRecorder.kt:121-129`). Persona files and the GGUF model are likewise
plaintext (the model is public by design; the persona files are user-authored text).
The app *does* invest in privacy at the boundary — `allowBackup="false"`,
`fullBackupContent="false"`, extraction rules excluding every domain (§4, VC-5) — which
shows the privacy intent is real. But all of that protects against backup/transfer
extraction, not against the data at rest: on a rooted device, a forensic image, an
unlocked-bootloader dump, or any other app that gains root, the entire vault (voice +
verbatim text + real names) reads out in the clear. The sibling repo HuntingDog
encrypts its field vault with Room/SQLCipher for exactly this threat; LexiForge's
audit filed the same shape as a major (SE-M3, plaintext Studio DB). The "private
vault" label promises more than the sandbox delivers.
**Honest calibration:** the OS sandbox *is* a real control — on a non-rooted device
with a locked bootloader, private internal storage is not readable by other apps, and
this is the Android default posture. This is rated major, not blocker, because there is
no live leak (no export, share, backup, or network path exposes the plaintext) and no
broken promise in a doc (no doc claims encryption). It is a defense-in-depth gap
against the product's own positioning, and it becomes a blocker the day the vault is
synced, backed up, or moved off-device in any form.
**Pack:** 2 (a vault that holds voice + identity needs at-rest protection, not just
access control); Pack 8 (verify-before-install assumes the stored bytes are the bytes
you verified — true here, but only while the device is intact).
**Plan (draft only):** (1) Decision for Glenn first (§5): SQLCipher for `memoir.db`
(matching HuntingDog's precedent) vs. `EncryptedFile` (Jetpack Security) per audio
clip vs. both. Recommend SQLCipher for the DB first (single choke point, all
names/text/paths), audio second. (2) Key management: Android Keystore-backed key,
never in `SharedPreferences` or the DB; migration path that encrypts the existing
plaintext DB in place (stage-verify-install — copy to `.tmp`, encrypt, verify
`quick_check` on the ciphertext, atomic rename; the repo already has this shape three
times over, §4). (3) `MemoirApplication.kt` — open path changes; `MemoirDatabase`
constructor takes an encrypted connection; `LexicalRefDatabase` (public seed data)
stays plaintext. (4) **Tests:** migration test (plaintext fixture DB → encrypted, all
rows present, `quick_check` ok, old plaintext bytes gone); wrong-key open fails;
startup test that a tampered ciphertext is rejected before any vault read. Note the
16 KB page-size interplay: SQLCipher + bundled SQLite 2.5.0 must still pass the
existing ELF/zipalign CI gate, and the SQLCipher `.so` 16 KB alignment should be
checked before merging.

#### M-06 — MAJOR — Pack 9's <500 ms abort SLA is asserted by no test on any path (T-01 + V-08 test half)
**Evidence:** grep for `500`, `latency`, `elapsed`, `measureTime` across `src/test`
returns no abort-latency assertion (the only `500` hits are a token-count fixture,
`TokenBudgetTrimmerTest.kt:29`, and `VoicePauseDetectorTest` timestamps). The GGUF
cancel path is measured only in a device benchmark:
`docs/benchmarks/wo-003-benchmark.json` records `"cancel": {"wall_ms": 168, …
"fallback_reason": "GGUF_CANCELLED"}` and `docs/benchmarks/wo-003-moto-g-2025.md:88`
tabulates "Cancel wall time | `168 ms`". The WO-006 remediation doc, re-running the
benchmark on the current APK, instead reports "**cancel 174 ms** `GGUF_CANCELLED`" —
the number already drifts by 6 ms between prose and the committed artifact, and
nothing pins either value. For voice/STT there is not even a benchmark:
`VoiceOrbController` cancellation is covered only functionally (`onStop` tears down
resources, `VoiceOrbControllerTest.kt:277-290`), with no timing assertion, and the
STT path has no measured abort latency at all (V-08's test half — the GGUF side has a
measured 174 ms cancel; the STT side has no equivalent measurement).
**Why this is not a phantom JVM gap:** a JVM test *cannot* assert native abort latency
— the `FakeBridge.cancel()` in `LlamaCppMemoirEngineTest.kt:202` just bumps a counter
synchronously, so any JVM "latency" assertion would measure the fake. The honest shape
is a device-side harness, not a JVM test. The book's SLA is a device SLA.
**Pack:** 9 ("cancel mid-transcription — 1st aborts in **< 500 ms**", "assert
abort_elapsed_ms < 500"); Pack 10 blueprint 3 (single-flight Mutex with a < 500 ms
abort test).
**Plan (draft only):** (1) Extend the existing device benchmark
(`docs/benchmarks/wo-003-benchmark*` + the `scripts/wo003-benchmark.ps1` flow) to
assert `cancel.wall_ms < 500` and fail the run otherwise; commit the updated
`wo-003-benchmark.json` (which currently still says 168 ms) alongside the assertion
so prose and artifact cannot drift again. (2) Add the same assertion to the
device-smoke script (`scripts/wo004-device-smoke.ps1`) as a post-install check: start
a generation, cancel, assert the `GGUF_CANCELLED` fallback lands within 500 ms wall
time. (3) For the voice path, add a device-side (not JVM) timing probe:
`VoiceOrbController.onStop()` during an active STT turn, measuring teardown-to-IDLE
wall time on the Moto G; record it in the smoke JSON rather than asserting a JVM
number. Do **not** add a JVM latency test — it would assert against the fake and prove
nothing.

#### M-07 — MAJOR — Onset-monitor RMS gate (2200 / 4 frames) has zero tests (T-02)
**Evidence:** `AndroidVoiceOnsetMonitor.kt:48-56` — the entire gate is inline in the
`AudioRecord` read loop: RMS computed per 512-sample frame, `voiced = if (rms > 2200)
voiced + 1 else 0`, `if (voiced >= 4)` fires `onVoice()` once, then `break`s. Zero
references to `AndroidVoiceOnsetMonitor` in `src/test`. No synthetic PCM exists
anywhere in tests. The gate is the sole trigger for hands-free barge-in
(`VoiceOrbController.kt:267`), so a threshold regression (e.g. `2200` → `0`, firing on
silence, or `2200` → `20000`, never firing) breaks zero tests — the controller test's
fake monitor (`VoiceOrbControllerTest.kt:106-109`) invokes `onVoice` directly and never
exercises the RMS computation. The adjacent gate *is* tested (`VoicePauseDetectorTest`),
which makes this omission look covered until you notice the two gates are different
classes with different thresholds (600 amplitude vs 2200 RMS) and different call sites.
**Pack:** 6 (16 kHz mono PCM16 capture shape); Pack 9 (synthetic fixtures for capture
gates).
**Plan (draft only):** (1) Extract the gate as a pure function, e.g.
`OnsetRmsGate(threshold = 2200, frames = 4)` with `sample(rms: Double): Boolean`, in
`voice/`; `AndroidVoiceOnsetMonitor` calls it per frame. (Pure extraction, no behavior
change; the `AudioRecord` loop stays device-only.) (2) New
`voice/OnsetRmsGateTest.kt` with synthetic `ShortArray` PCM: silence (all zeros) never
fires; a 440 Hz tone at amplitude 3000 fires on the 4th voiced frame, not the 3rd; a
single loud click (1 voiced frame then silence) resets and never fires; RMS exactly at
the 2200 boundary (assert the strict `>`); sustained sub-threshold speech (RMS 1500)
never fires. (3) Add a device-smoke line: hands-free barge-in actually triggers on
spoken audio on the Moto G (the existing smoke only checks install/crash-free, not the
gate firing).

#### M-08 — MAJOR — The real STT/TTS engines, AAC decoder, and audio player have zero tests (T-03)
**Evidence:** zero test references to `AndroidVoiceSttEngine`, `AndroidVoiceTtsEngine`,
`AacPcmDecoder`, `AudioVaultPlayer`. The untested surface, by file:
- `voice/AndroidVoiceEngines.kt` (whole file, ~290 lines): STT `onError` code mapping
  and the "audio is kept" fallback (:124-129); decode-failure path posting to main
  (:141-152); the `ParcelFileDescriptor` pipe setup (:77-80); `prepareOffline`
  model-download callbacks incl. the API-34 `ModelDownloadListener` vs pre-34
  fire-and-forget split (:158-221); TTS 15 s init timeout (:234), offline-voice
  selection fallback chain (:240-246), chunked speak + focus-loss `failCurrent`
  (:252-280).
- `voice/AacPcmDecoder.kt`: the 16 kHz-mono precondition (`check(… SAMPLE_RATE ==
  16_000 && CHANNEL_COUNT == 1)`, :24-26) — a corrupt/non-conforming clip throws
  `IllegalStateException` here, and no test proves the message or the failure mode;
  the `MediaCodec` drain loop is entirely unexercised.
- `voice/AudioVaultPlayer.kt`: `MediaPlayer` lifecycle (`play` :21, `stop` :56) — no
  test proves a second `play()` stops the first, or that an error calls `onError`
  instead of crashing.
- The controller test's fakes (`VoiceOrbControllerTest.kt:44-105`) prove the
  *controller* calls `speak`/`stopListening`/`cancelImmediately` in the right order;
  they prove nothing about what the real engines do when called.
**Why this is major, not "untestable, skip it":** the STT error strings are
user-facing ("Offline speech stopped (code $error)…", "Cannot transcribe the saved
clip…") and the TTS focus-loss path (`failCurrent`) is a user-visible failure mode;
both can regress silently today. The honest constraint is that these need `android.*`
APIs — JVM tests cannot run them as written (no Robolectric, no `androidTest` source
set; `build.gradle.kts:74-77`). The fix is a seam + device tests, not more fakes.
**Pack:** 6 (capture + on-device STT shape); Pack 9 CI test matrix (heavy-op guard &
abort, error paths); Pack 10 blueprint 3 (cancellation wiring must be tested, not just
written).
**Plan (draft only):** (1) Extract the pure, framework-free logic out of
`AndroidVoiceEngines.kt` into JVM-testable units: the STT error-code → user-message
mapping, the TTS voice-selection preference order (offline + locale → offline + `en`
→ error), and the `SegmentedTranscript` accumulation (already tested — use it as the
pattern). Add JVM tests for each mapping, incl. unknown error codes. (2) Add an
`androidTest` source set (new `android/app/src/androidTest`,
`connectedDebugAndroidTest` CI step on an emulator or the Moto G) with: STT on a
synthetic 16 kHz mono AAC clip (generated in CI per m-19) asserting a transcript or
the "audio is kept" error — never a crash; `AacPcmDecoder` on a non-16 kHz clip
asserting the precondition error; TTS `speak` → `interruptImmediately` → no completion
callback; `AudioVaultPlayer` double-`play` behaviour. Keep these device tests out of
`testDebugUnitTest` so the JVM suite stays fast. (3) Do **not** "fix" this by extending
the controller fakes — the fakes are the reason the gap is invisible.

#### M-09 — MAJOR — Export write path has zero tests; the demanded mid-copy fault test still does not exist (T-04)
**Evidence:** zero `writeExport` / `ContentResolver` / `openOutputStream` references in
`src/test`; no `ui/` test directory exists at all, so `MemoirViewModel` (including its
command loop, `MemoirViewModel.kt:83-90`) is entirely untested.
`MemoirStudio.writeExport` (`MemoirStudio.kt:246-250`) renders the whole document to a
`String` and hands it to a `write: (String) -> Unit` lambda; `MemoirViewModel.export`
(`MemoirViewModel.kt:104-113`) writes it to the SAF stream with a single
`stream.write(...)` + `flush()`. The prior audit's R-04 (non-atomic SAF write) and R-06
(mid-write failure leaves a partial file, user never told) are filed majors; this
track's finding is the *test* gap that lets them persist undetected, plus a new WO-006
interaction: since WO-006, an export issued while the orb is busy is dropped-with-hint
rather than dropped-silently — but no test proves the hint fires for an export command,
because no test can drive `MemoirViewModel.export` at all. The prior audit's P2 plan
explicitly demanded "a fake-`ContentResolver` test asserting a fault injected mid-copy
leaves no partial user file"; WO-006 landed no export change and no such test.
**Pack:** 9 (golden-fixture + failure-path CI matrix; "prove zero corruption on every
PR"); Pack 8's six-step atomic-commit shape as the test target (stage → verify →
commit), adapted to SAF (verified bytes before first SAF byte + staging survives for
retry, per R-04's plan).
**Plan (draft only):** (1) Refactor for testability first: extract the SAF copy out of
`MemoirViewModel.export` into a small injectable `ExportWriter` (takes the rendered
bytes + an `OutputStream` factory), so the JVM suite can drive it with a fake
`OutputStream` that throws after N bytes — no Robolectric needed for this leg. Keep
`MemoirViewModel` as the thin wiring layer. (2) New `core/ExportWriterTest.kt` (or
`editor/`): fault-after-N-bytes test asserting the surfaced error names incompleteness
and no success reply is set; null-stream test asserting the "Cannot open the selected
export file" path; happy-path test asserting exact bytes out. (These tests pin R-06's
reporting requirement; the atomicity half, R-04, needs the staging change from the
sibling export track first — test the reporting now, the staging when it lands.)
(3) New `MemoirViewModel` busy-gate test once a JVM seam exists (e.g. extract the
command-loop gate decision into a testable function, or add Robolectric): export while
orb is `SPEAKING` emits the busy hint on `busyHints` and performs no write; export
while `IDLE` writes. Until that seam exists, the WO-006 P3-03 fix is verified only by
reading `MemoirViewModel.kt:84-88`.

#### M-10 — MAJOR — WO-006's epoch wiring is pinned by one assertion; the fake's enforcement would break zero tests (T-05)
**Evidence:** The only behavioral epoch assertion in the suite is
`LlamaCppMemoirEngineTest.kt:110` (`assertEquals(bridge.epochCounter,
bridge.lastGenerateExpectedEpoch)`, generate path of `evaluateTurn` only). The gaps,
all verified by read:
- `FakeBridge.lastEncodeExpectedEpoch` (`LlamaCppMemoirEngineTest.kt:182-183`) is
  recorded and **never asserted**. The encode path's epoch is therefore unpinned.
- The distillation path's `generateConstrained(..., epochAtStart)`
  (`LlamaCppMemoirEngine.kt:269`) is never asserted —
  `nativeDistillationKeepsRawWordingAndConstrainedMetadata`
  (`LlamaCppMemoirEngineTest.kt:144-158`) checks title/prose/loops but not the epoch
  passed.
- No test drives a **stale epoch into** `generateConstrained`/`encodePrefix`. The fake
  enforces equality (`check(expectedEpoch == epochCounter) { "GGUF_CANCELLED" }`,
  `:185,197`), but the only cancel-during-flight test,
  `cancelDuringTokenCountingPreventsGeneration` (`:76-85`), cancels inside
  `countTokens` — *before* `nativeTurn` runs — so `generateConstrained` is never
  called with a stale epoch; the engine's own `cancelledSince` pre-checks
  (`LlamaCppMemoirEngine.kt:140,190,203`) short-circuit first. Deleting the fake's
  `check(...)` lines would break **zero** tests. The enforcement that WO-006 P2-02
  claims ("no check-then-act gap remains") is therefore verified by construction + a
  source-text ordering test, not by a behavioral test.
- Adjacent smell (not a separate finding): `encodePrefixLocked`
  (`LlamaCppMemoirEngine.kt:311`) passes a *fresh* `bridge.currentEpoch()` rather than
  a captured `epochAtStart`, so the encode path has no stale-epoch window to test at
  all — if a cancel lands mid-encode, the native side's
  `operation_epoch.store(expected)` adopts the already-new epoch. Whether that is safe
  depends on the native check-then-act ordering (pinned only by
  `ProjectContractTest.kt:90-101` string indices), not on any Kotlin-level test.
**Pack:** 7 (abort wiring must be *tested* — the `<500 ms` abort test is the
acceptance test for the wiring); Pack 9 (CI must kill-test the guard, not just assert
the happy path).
**Plan (draft only):** (1) In `LlamaCppMemoirEngineTest`, add
`staleEpochGenerateIsRejected`: drive `evaluateTurn` with a `countHook`/`generateHook`
that calls `engine.cancelInference()` *after* the epoch is captured but *before*
`generateConstrained` executes (hook inside the fake's `generateConstrained` before its
`check`, or a hook in `countTokens` that fires on the second call), and assert the turn
falls back with `fallbackReason == "GGUF_CANCELLED"` and `generateCalls == 0` — i.e.
the fake's `check` actually fires and the engine handles it. (2) Assert
`lastEncodeExpectedEpoch == bridge.epochCounter` in
`nativeEvaluationUsesConstrainedBridgeWhenReady` and in a new distill-epoch test
asserting the epoch passed to `generateConstrained` during `distillScene` equals the
epoch captured at distill start. (3) Add a mutation-style comment/test note: the
fake's `check(expectedEpoch == epochCounter)` must stay — consider a test that fails if
the fake stops enforcing (e.g. a direct fake-level test calling
`generateConstrained(..., staleEpoch)` and expecting the `IllegalStateException`).
Decide on the `encodePrefixLocked` fresh-`currentEpoch()` shape explicitly (capture
`epochAtStart` in `updatePersonaPrefix` and pass it through, or document why fresh-read
is safe) — do not leave it as an undocumented asymmetry.

### Minors

#### m-01 — MINOR — EXTRA_SEGMENTED_SESSION is given a String value, so segmented sessions never engage (V-03 + F-02)
**Evidence:** `AndroidVoiceEngines.kt:117`:
`putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)`.
`EXTRA_SEGMENTED_SESSION` is a **boolean** extra. The value passed is
`RecognizerIntent.EXTRA_AUDIO_SOURCE`, the String constant
`"android.speech.extra.AUDIO_SOURCE"`. A recognizer reading it with
`getBooleanExtra(EXTRA_SEGMENTED_SESSION, false)` gets `false`, so segmented mode is
off. Consequence: `onSegmentResults` / `onEndOfSegmentedSession`
(`AndroidVoiceEngines.kt:96-103`) can never fire, `SegmentedTranscript`
(`SegmentedTranscript.kt:6-10`) is dead code in practice, and the blank-result fallback
`text.ifBlank { segments.finalText() }` (:95) can never produce a transcript. `onResults`
still works, so this is minor — but it is a genuine wrong-type bug, almost certainly a
copy/paste from the `EXTRA_AUDIO_SOURCE` line directly above it (:116).
**Pack:** 6 (STT feed correctness).
**Plan (draft only):** one-line fix in `AndroidVoiceEngines.kt:117` —
`putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, true)` — plus a test that asserts
the built `Intent` carries a boolean `true` for `EXTRA_SEGMENTED_SESSION` (extract
intent-building into a testable function or assert via a Robolectric/`Intent` unit
test). Device-verify that segmented callbacks fire on a long clip.

#### m-02 — MINOR — The onset gate silently no-ops without AEC, and its threshold is fixed with no calibration (V-05 + F-08)
**Evidence:** `AndroidVoiceOnsetMonitor.kt:27-28`: if `!AcousticEchoCanceler.isAvailable()`
or the permission check fails, a silent `return` — no status, no error, no log. The
controller calls `onset.start { … bargeIn() }` (`VoiceOrbController.kt:266`) and has no
way to know the monitor never started. On an AEC-less device, hands-free barge-in is
silently dead: the user speaks during TTS and nothing happens. The gate threshold is a
fixed constant: `rms > 2200` (:52), with no noise-floor measurement or adaptation.
2200/32767 ≈ 6.7% of full scale. In a noisy room it false-triggers; in a quiet room
with a soft voice it misses. The capture-side `VoicePauseDetector` has the same shape
problem (fixed amplitude threshold 600, `VoicePauseDetector.kt:7`), but it is at least
exercised by tests; the onset threshold has no test at all (`AndroidVoiceOnsetMonitor`
has zero unit tests — only the fake `VoiceOnsetMonitor` in `VoiceOrbControllerTest`).
**Pack:** 6 (VAD gating).
**Plan (draft only):** make `start()` report its outcome — return a Boolean or take an
`onUnavailable` callback — and surface "Barge-in unavailable on this device" as a
status when AEC is missing; add a non-AEC fallback (plain energy gate without echo
cancellation, accepting that the orb's own TTS may trigger it — gate it to fire only
well above TTS level, or disable barge-in explicitly with a message rather than
silently). Calibrate the RMS threshold against a short ambient-noise sample at monitor
start (e.g. threshold = `max(1200, noiseFloorRms * 3)`), and add a JVM test for the
threshold logic extracted to a pure function.

#### m-03 — MINOR — No pre-roll: the head of a barge-in utterance is clipped (V-06)
**Evidence:** the onset monitor reads 512-sample frames and discards them after the RMS
computation (`AndroidVoiceOnsetMonitor.kt:45-59`); there is no ring buffer. When the
gate fires, the chain is: 4 voiced frames (~128 ms) → `main.post` → `bargeIn()` →
`invalidateResources()` → `launchOperation` → `captureLoop` → `recorder.start(sessionId)`
(`VoiceOrbController.kt:99-105, 196-215`) — plus `MediaRecorder` start latency
(typically 100–300 ms). The user's first word(s) — everything spoken between the actual
voice onset and the recorder starting — are lost. The normal (tap-to-talk) path has no
pre-roll issue because recording starts at the tap; this is specific to hands-free
barge-in, which is the path the onset monitor exists to serve.
**Pack:** 6 (capture).
**Plan (draft only):** keep a small ring buffer (e.g. 500 ms) of the onset monitor's PCM
frames and, on barge-in, prepend it to the recorded clip (requires the recorder to
accept a PCM prefix — pairs with the M-02 option (b) PCM capture; with the current AAC
`MediaRecorder` backend a PCM prefix cannot be prepended, so this fix sequences after
M-02(b) or is implemented as a "barge-in grace" that starts the recorder *before* the
gate confirms, discarding the clip if no voice follows). At minimum, document the
clipping in the hands-free UX copy. Test: fake onset monitor + fake recorder asserting
the prepended prefix bytes are present in the clip handed to STT.

#### m-04 — MINOR — Busy-drop residue: a dropped export loses the already-picked SAF destination (V-07)
**Evidence (new angle on R-05 — R-05 itself is closed by WO-006 P3-03 and is not
re-filed):** `MainActivity.kt:76-79`: `hasPendingExport = false` is cleared **before**
`model.export(request, uri)` is called. The export command then travels through the
gated channel (`MemoirViewModel.kt:78-89`); if the orb is busy, the command is dropped
and only the snackbar fires. The user picked a file, was told the orb is busy, and must
re-tap export and re-pick the file — the snackbar text ("Voice Orb is busy — tap Stop
to interrupt", `MemoirViewModel.kt:152`) never names the export that was dropped.
`_busyHints` is a `MutableSharedFlow` with `extraBufferCapacity = 1`
(`MemoirViewModel.kt:31`) fed by `tryEmit` (:88): while one snackbar is showing (the
collector is suspended in `showSnackbar`, `MainActivity.kt:93-94`), a second dropped
command's hint is silently discarded. The pinning test (`MemoirStudioTest.kt:32-36`)
asserts only the hint string for a given orb state — not the end-to-end behaviour, and
not that a dropped export is recoverable.
**Pack:** 7 (cancellation surfacing — the drop is now surfaced, but the user's
completed file-picker work is still lost).
**Plan (draft only):** either (a) exempt export from the orb gate entirely — the prior
audit's preferred fix shape (R-05 plan (b)): export touches only `memoir.snapshot()`
and holds no orb state, so it need not be orb-gated; or (b) keep the gate but preserve
the pending export: do not clear `hasPendingExport` until the command executes, and
retry it automatically when the orb returns to IDLE (or keep the SAF `Uri` + request
and surface a "Retry export" action on the snackbar). Also raise `_busyHints` buffering
or use `emit` from the command loop so a second hint is queued, not dropped. Test:
ViewModel test driving `export()` while orb is `SPEAKING`, asserting either the write
happens (a) or the pending export survives and the snackbar offers retry (b). **Glenn's
call** on (a) vs (b) (§5).

#### m-05 — MINOR — Decode-job unwind can take up to ~10 s per dequeue (V-08 dequeue half)
**Evidence:** `AacPcmDecoder.kt:36`: `decoder.dequeueInputBuffer(10_000)`; `:50`:
`decoder.dequeueOutputBuffer(info, 10_000)`. The loop checks cancellation only at the
top of each iteration (`ensureActive()`, :34). If the job is cancelled while blocked in
a dequeue, it does not notice for up to 10 s per call. `cancelImmediately()` itself
returns promptly (it only cancels the job, closes the fds, and destroys the recognizer),
so the user-visible state is prompt — but the background job lingers holding a
`MediaCodec` instance, and the pipe writer's close is delayed with it. (The test half
of V-08 — no STT abort-latency test — is folded into M-06.)
**Pack:** 9 (abort-latency test) / 7 (cancellation).
**Plan (draft only):** reduce the dequeue timeouts (e.g. 10_000 µs → 1_000 µs) so the
decode loop notices cancellation within ~1 ms per iteration, and check `ensureActive()`
after each dequeue return as well as at loop top. Add a JVM test with a fake decoder
asserting `cancelImmediately()` unwinds the decode job within 500 ms (Pack 9's SLA,
applied to the STT path), and an instrumented/on-device test measuring real `cancel()`
→ recognizer-idle latency on the Moto G.

#### m-06 — MINOR — Raw STT error codes are surfaced verbatim; no transient-error retry (V-09)
**Evidence:** `AndroidVoiceEngines.kt:108`:
`onError("Offline speech stopped (code $error). …")`. `SpeechRecognizer` error codes
(`ERROR_NO_MATCH` 7, `ERROR_SPEECH_TIMEOUT` 6, `ERROR_RECOGNIZER_BUSY` 8,
`ERROR_INSUFFICIENT_PERMISSIONS` 9, …) reach the user as bare numbers with no mapping
to what happened or what to do. There is also no distinction between transient errors
(busy — worth one automatic retry after a short delay) and terminal ones (no match —
ask the user to re-record or type). The fallback is always correct (audio kept, typed
transcription offered), so this is minor — a clarity gap, not a loss gap.
**Pack:** 6 (STT behaviour).
**Plan (draft only):** map the documented `SpeechRecognizer` error codes to user-facing
strings in one function (`sttErrorMessage(code): String`), with
`ERROR_RECOGNIZER_BUSY` triggering a single automatic retry after ~1 s before
surfacing. Test: unit test over the mapping for every documented code; controller test
asserting a busy error retries once and then surfaces.

#### m-07 — MINOR — No silence trim or VAD chunking on the STT feed (migration-readiness) (V-10)
**Evidence:** the clip fed to STT is the whole recorded turn, including up to 10 s of
leading silence (the `noSpeechMs` window, `VoicePauseDetector.kt:9`) and the 1300 ms
silence hangover, with no trimming, no energy gate, and no chunking before
`AacPcmDecoder.decode` streams it into the recognizer pipe. Grep confirms zero
`silero` / VAD / silence-trim symbols on the STT path.
**Why minor, not major:** for the *current* platform `SpeechRecognizer`, this is
harmless — the recognizer does its own endpointing, does not hallucinate Whisper-style
("Thank you for watching" on dead air), and the blank-result guard
(`AndroidVoiceEngines.kt:78-82`) catches the empty case. It becomes a live defect the
moment the feed is pointed at whisper.cpp, where untrimmed silence is exactly the
hallucination trigger Pack 6's VAD-chunking rule exists to prevent. Filed here so the
migration (§6, P11) does not inherit a silent precondition.
**Pack:** 6 (VAD).
**Plan (draft only):** trim leading/trailing sub-threshold audio from the clip before
STT (reuse the `VoicePauseDetector` thresholds or a shared energy-gate function over
the decoded PCM), and — for the migration — chunk on silence into Whisper-sized
segments with timestamps. Test: golden clip with 5 s leading silence → assert the bytes
fed to the recognizer start at the first voiced frame (fake decoder / fake recognizer
seam).

#### m-08 — MINOR — AacPcmDecoder.decode takes an unconfined path; the player confines, the decoder does not (S-03)
**Evidence:** `voice/AacPcmDecoder.kt:15-18`: `decode(path: String, output: OutputStream)`
calls `extractor.setDataSource(path)` with **no validation at all** — no
canonical-directory check, no extension check, no existence check before the extractor
opens it. Contrast `voice/AudioVaultPlayer.kt:25-31` (canonical parent == vault audio
dir, `.m4a` only, `isFile` required) and `voice/AudioVaultRecovery.kt:17-19`
(canonical-parent check + filename regex). Two of the three consumers of `audioPath`
confine; the decoder is the odd one out.
**Why it is minor, not major:** every live caller passes `audioPath` straight from the
DB (`AndroidVoiceEngines.kt:125`, via `retryTranscription` on the pending clip,
`VoiceOrbController.kt:126-128`), and the only writers of that column are the recorder
(canonical vault path, `AudioVaultRecorder.kt:86`) and recovery (same). There is no
user-controlled path into the decoder today, and the DB is private. The hole opens only
if a future writer (import, restore, sync, or a bug in a new `appendUtterance` caller)
ever sets `audioPath` to an arbitrary string — at which point `setDataSource` would
hand an arbitrary file to `MediaExtractor` and feed its audio into the on-device
recognizer (and its failure modes into user-visible error text). That is a latent
trust-boundary inconsistency, not a live exploit.
**Pack:** 3 (validate the path at the trust boundary, not just at the writer); Pack
4-adjacent (the decoder is the app's only `MediaExtractor` consumer).
**Plan (draft only):** extract the confinement check from `AudioVaultPlayer.play` into
a shared `AudioVaultPolicy.requireVaultClip(filesDirectory, path)` (canonical parent ==
`memoir_vault/audio`, `.m4a`, `isFile`) and call it at the top of
`AacPcmDecoder.decode` — or, better, change `decode` to take the `File` the caller
already confined rather than a raw `String`.
**Tests:** decoder rejects a path outside the vault dir, a `..` traversal, and a
non-`.m4a` file, all before `setDataSource` is reached; existing STT retry tests stay
green with a legitimately confined clip.

#### m-09 — MINOR — Model import has no pre-import free-space check; the only disk gate runs at load time, after the copy (S-04)
**Evidence:** `ai/ModelStorageManager.kt:67-116` (`import`): streams up to `spec.sizeBytes`
(**491,400,032 bytes** for the only approved model, `ModelCatalog.kt:25-35`) in 1 MiB
chunks with an oversize abort (`:84-88`) — but **no `StatFs` / `usableSpace` check
before or during the stream**. On a nearly-full disk the import fails mid-copy with a
raw `IOException` (disk full), after minutes of writing; the staging file is cleaned up
(`:112-114`) and the installed model untouched, so it is safe but user-hostile and
wasteful. The disk gate exists — `core/HardwareGate.kt:46`: `canLoadModel` requires
`freeStorageBytes >= modelSizeBytes + 512_000_000L` — but it is enforced only at engine
load time (`ai/LlamaCppMemoirEngine.kt:77`), i.e. **after** `import()` has already
streamed the file (`core/MemoirStudio.kt:74-77` calls `import` then `loadModel`). A user
can successfully import a model the gate would then refuse to load.
**Book-rule arithmetic (honest note):** for the current 491 MB model, `size + 512 MB`
(≈ 1,003 MB) coincidentally *exceeds* Pack 7's 2× rule (≈ 983 MB) and the Local AI
book's 1.5× rule (≈ 737 MB). But the rule is absolute (`+512 MB`), not proportional:
for a future model at the `TIER_8GB_STANDARD` cap of 2.4 GB (`HardwareGate.kt:16-19`),
`+512 MB` is only ≈ 1.21× — below both books. The gate's *shape* (absolute add-on,
enforced at load) is the defect, not its current numeric value.
**Pack:** 7 (StatFs disk check before starting a model delivery — 2×; the Local AI book
says 1.5×; the two books disagree and Glenn's call is still open — handbook notes §E3
/ decision D5). Pack 7's HTTP Range resume is N/A here: the import is a user-picked
SAF stream, not a download, so there is nothing to resume.
**Plan (draft only):** (1) `ai/ModelStorageManager.import`: before opening the stream,
check `directory.usableSpace >= spec.sizeBytes * 2` (Pack 7's stricter rule; or
`max(1.5×, +512 MB)` if Glenn picks the Local AI rule — record the choice, don't
re-litigate it) and throw a clear "not enough free space" error naming the required
bytes. Reuse `AndroidDeviceConditions`' `StatFs` shape (`core/DeviceConditions.kt:22`)
or the recorder's `usableSpace` lambda pattern (`AudioVaultRecorder.kt:45`).
(2) `core/MemoirStudio.kt:71-83` (`importModel`): surface the pre-flight failure before
the SAF stream is opened, so the user is told *before* the copy starts. (3) **Tests:**
`ModelStorageManagerTest` — fake directory with low `usableSpace` rejects the import
before any byte is written (assert staging file never created); boundary test at
exactly 2×; existing verified-import / wrong-SHA tests stay green.

#### m-10 — MINOR (noted gap, not live) — No EXIF/GPS infrastructure exists for the day photos arrive (R-08/R-14 trigger) (S-05)
**Evidence:** no `androidx.exifinterface` dependency in `android/app/build.gradle.kts`
(dependencies list, full read — Compose, lifecycle, sqlite-bundled, coroutines,
serialization only); zero `ACCESS_MEDIA_LOCATION` / `setRequireOriginal` / orientation
handling anywhere; no GPS-strip step anywhere (there is no share step to strip *for*).
This is **not** a live defect — there are no photos to leak GPS from — and it must not
be rated higher. It is filed so the obligation is on record at the point where it will
be cheapest to meet it: the PR that implements R-08 (`Figure`) or R-14 (cover art).
**Pack:** 2 (ExifInterface 1.4.2 via AndroidX, in-place `"rw"` FD edits, GPS strip
`TAG_GPS_LATITUDE/LONGITUDE` + `_REF` before sharing, `ACCESS_MEDIA_LOCATION` +
`setRequireOriginal` for unredacted GPS reads).
**Plan (draft only):** when R-08/R-14 lands: add
`androidx.exifinterface:exifinterface:1.4.2` to `build.gradle.kts`; never import
platform `android.media.ExifInterface` (the Tagger's C-M1 mistake — don't repeat it).
Cover/figure import path: read orientation via
`getAttributeInt(TAG_ORIENTATION, ORIENTATION_NORMAL)` and rotate per the 1–8 matrix;
strip GPS tags before any share/export of the image; if the picker ever reads
third-party photos, gate the GPS read behind `ACCESS_MEDIA_LOCATION` +
`setRequireOriginal` and document that GPS is read only to strip it.
**Tests:** golden 64×64 EXIF JPEG fixture (Pack 9's shape) — write comment + strip GPS
on a rotated JPEG, assert GPS tags null and orientation/pixel dimensions unchanged;
export test asserting no GPS tags survive into any exported file.

#### m-11 — MINOR — SoundPool cues race the async load: the first cue can be silently dropped, and a corrupt .ogg fails silently (F-03)
**Evidence:** `OrbScreen.kt:66-68` — `soundPool.load(...)` is called inside `remember`;
`SoundPool.load` is asynchronous and there is no `setOnLoadCompleteListener` anywhere
in the repo (zero hits). `:83`: `runCatching { soundPool.play(soundId, 0.45f, 0.45f, 1,
0, 1f) }`. `play()` returns `0` (not an exception) when the sample is not yet loaded,
and the return value is ignored — `runCatching` cannot catch it. So the first
`MIC_LISTEN_START` cue emitted shortly after first composition plays nothing, with no
log and no fallback. Same silence for a corrupt file: `load()` returns `0` for an
undecodable sample, `play(0, …)` returns `0`, nothing is reported. The contract test
(`ProjectContractTest.kt:104-122`) asserts only that the manifest paths *exist as
files* — it never decodes them. The files are valid today (`OggS` magic + Vorbis
headers verified, §4), so this is a latent robustness gap, not a live breakage.
**Pack:** 8 (micro-SFX / asset audio).
**Plan (draft only):** in `OrbScreen`, track load completion with
`setOnLoadCompleteListener` into a `MutableState<Set<Int>>` and only `play()` samples
in the loaded set (or defer the cue until loaded); check the `play()` return value and
`Log.w` on `0`. Extend `ProjectContractTest` (or a new `SfxContractTest`) to assert each
`res/raw/*.ogg` starts with `OggS` and parses as Vorbis (header read, no Android
framework needed). Consider moving the pool into a small `OrbSoundEffects` class so the
load/play contract is unit-testable without Compose.

#### m-12 — MINOR — Microphone foreground-service permissions declared, but no foreground service exists (F-05)
**Evidence:** `android/app/src/main/AndroidManifest.xml:4-5`:
`FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE`. Zero `<service>` declarations
in either manifest; zero `startForeground` / `Service(` hits in main Kotlin (grep
returns only `getSystemService` calls). Docs repeat the claim (`docs/WO-001.md:16`,
`docs/WORK_ORDERS.md:10` list the permissions; `docs/AUDIT_REPORT_WO005.md:209`
describes them as the app's permissions). Since `onStop()` tears audio down by design,
background recording is intentionally unsupported — the permissions are vestigial and
misdescribe the app to reviewers and to Play's permission review. Pack 6's
`mediaProcessing` FGS type is N/A for the same reason: there is no long background
transcription job to host in one.
**Plan (draft only):** either remove both permissions + the docs lines (if background
recording stays out of scope — the one-line fix), or, if Glenn wants recording to
survive app-switch/phone-call, build the mic FGS first and keep them. Record the
choice; do not leave declared-but-unused permissions. No test change except a contract
test asserting manifest permissions match a checked-in allow-list (fold into
`ProjectContractTest`). **Glenn's call** (§5) — decide together with M-01's
screen-off/background question and the future `mediaProcessing` question for batch
transcription.

#### m-13 — MINOR — LGPL decision unrecorded: the repo is MIT, so a future GPL FFmpegKit build would force a relicense (F-06)
**Evidence:** `LICENSE` is the MIT License (copyright Glenn Lee Clark IV, GhostMan612,
2026). Zero FFmpeg surface today (§4), so nothing is violated — but Pack 5's headline
rule ("verify no `--enable-gpl` in `-buildconf`; bundling GPL libx264 triggers GPLv3
across the app") has never been recorded as a decision anywhere in this repo. The
Tagger precedent cuts the other way: it ships FFmpegKit `full+gpl` deliberately
*because* it is GPLv3-licensed. MemoirForge is MIT; adopting the same `full+gpl` build
would either violate the GPL (if the MIT license were kept) or force a whole-app
relicense to GPLv3. That is a decision to record now, not discover at release —
exactly the handbook's D6.
**Plan (draft only):** docs-only: add a "Media / FFmpeg licensing" section to
`docs/MASTER_BLUEPRINT.md` (or `README.md`) recording: "MemoirForge ships no FFmpeg.
If FFmpegKit is ever adopted, it must be the LGPL build with H.264 offloaded to
`MediaCodec`; a GPL build requires a deliberate relicense to GPLv3, Glenn's call."
Add a CI grep guard (extend `ci.yml` or `ProjectContractTest`) failing on
`ffmpeg_kit|gpl: true` appearing in Gradle files, so the decision is enforced, not just
written.

#### m-14 — MINOR — TTS readback 180 s cap vs unbounded echo text: long sessions can never be fully read aloud (F-07)
**Evidence:** `MemoirStudio.echo()` (`MemoirStudio.kt:181-190`) joins *all* user
utterances of a session with no length cap (`sources.joinToString("\n")`), and the
POLISHED branch can likewise return a full scene. `AndroidVoiceEngines.kt:244` splits
the text into 240-char chunks; at ordinary TTS rates (~800 chars/min) 180 s covers
roughly 2,400 characters — about ten chunks. `VoiceOrbController.kt:267` —
`withTimeout(180_000) { finished.await() }`: a readback longer than 180 s of speech
throws `TimeoutCancellationException` → `fail("Voice timed out. …")` (`:190-192`).
Failure is loud and nothing is lost, so minor — but the cap is a hard wall with no
workaround: re-tapping readback replays from the start and fails at the same point, and
there is no "resume from chunk N" path. Same bound-mismatch family as M-03, on the
other half of the voice loop.
**Pack:** 6 (TTS/readback) + 8 (batch safety — unbounded job vs fixed timeout).
**Plan (draft only):** make the timeout proportional to the queued text (e.g.
`estimateMs = chunks * 240 chars ÷ ~13 chars/s + margin`), or remove the wall-clock
timeout for readback and rely on user Stop + focus loss (the existing interrupt paths).
Add a test driving a 30-chunk readback through a fake TTS that completes each chunk
slowly and asserting it finishes.

#### m-15 — MINOR — Audio-focus ducking is treated as full loss: a notification aborts TTS readback and stops clip playback (F-09)
**Evidence:** `AndroidVoiceEngines.kt:36-40`: the focus-change listener maps
`AUDIOFOCUS_LOSS`, `AUDIOFOCUS_LOSS_TRANSIENT`, **and**
`AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` all to the same `onLoss()`.
`AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` — the OS asking the app to lower its volume
briefly (e.g. a notification sound) — is mapped to the same `onLoss()` as a permanent
loss. For TTS, `onLoss` is `failCurrent("Speech audio focus was lost.")` (`:224`),
which aborts the whole readback with an error; for clip playback, `onLoss` is `stop()`
(`AudioVaultPlayer.kt:15`). A notification during a readback therefore fails the
readback instead of ducking it. Secondary nit in the same lines: the player requests
focus with `USAGE_ASSISTANT` (`AndroidSpeechFocus`, built for speech) while its
`MediaPlayer` is configured `USAGE_MEDIA` (`AudioVaultPlayer.kt:32-33`) — the focus
request and the player disagree about what is playing.
**Pack:** 6 (AudioFocus behaviour).
**Plan (draft only):** split the listener: `CAN_DUCK` → lower TTS/player volume
transiently (or pause-and-resume on `AUDIOFOCUS_GAIN`), `LOSS` / `LOSS_TRANSIENT` →
current stop/fail behaviour; request playback focus with `USAGE_MEDIA` (separate
`AudioFocusRequest` for the player, or parameterize `AndroidSpeechFocus` by usage).
Tests: fake `AudioManager` focus-change test asserting duck → volume lowered and speech
continues, loss → stop/fail.

#### m-16 — MINOR — busyCommandGateExplainsInsteadOfDroppingSilently tests a pure function, not the explanation (T-06)
**Evidence:** `MemoirStudioTest.kt:32-36` asserts only `CommandGate.busyHint` for
`IDLE`/`SPEAKING`/`LISTENING`. The test name claims a behavior ("explains instead of
dropping silently") but the body asserts a string function. It never drives
`MemoirViewModel`'s command loop (`MemoirViewModel.kt:83-90`), never observes a command
being dropped, never collects `_busyHints`, and never proves the hint reaches the UI
(`MainActivity.kt:93-94` collects `busyHints` into a snackbar — also untested). Deleting
the `CommandGate.busyHint(orb)?.let { _busyHints.tryEmit(it) }` call site would break
zero tests. It also covers only 2 of the 4 non-IDLE states (`EVALUATING`, `DISTILL`
unasserted — trivially non-null by the implementation, but the test's job was to pin
the gate, and it pins half of it). Secondary fragility, same file: `_busyHints` is a
`MutableSharedFlow` with `extraBufferCapacity = 1` and the loop uses `tryEmit`
(`MemoirViewModel.kt:31,88`) — a second busy command while the first hint is unconsumed
silently drops the hint, re-introducing a silent drop one layer down; nothing tests
that either.
**Pack:** 9 (CI matrix: "trigger 2nd job while 1st active; 2nd rejected cleanly" — the
*rejection* must be observed, not just the rejection message computed).
**Plan (draft only):** (1) Extend the existing test to all five `OrbState` values
(parameterize over the enum; assert `null` iff `IDLE`). (2) Extract the loop's gate
decision into a testable unit (e.g. `CommandGate.shouldRun(orb)` /
`CommandGate.onBusy(orb): String?`) and test the *decision*, or add a Robolectric
`MemoirViewModel` test driving `run {}` while orb is `SPEAKING` and asserting a hint is
emitted on `busyHints` and the action never runs. Prefer the extraction — it keeps the
JVM suite Robolectric-free. (3) Decide the `tryEmit` buffer-1 drop explicitly: either
assert in the test that a burst of busy commands still yields at least one hint, or
switch to a replay/buffer that cannot drop hints and test the burst.

#### m-17 — MINOR — Prose-coach no-chip test does not pin category-scoping (co-occurring WEAK_VERB still offers chips) (T-07)
**Evidence:** `ProseCoachAnalyzerTest.kt:43-48` asserts every hit in `"Back then it was
crazy and i was scared."` has empty `suggestions` and a category in
`{VAGUE_ANCHOR, ABSTRACT_SUMMARY}`. The production rule is category-scoped
(`ProseCoachAnalyzer.kt:50`: `if (category == ABSTRACT_SUMMARY || category ==
VAGUE_ANCHOR) return emptyList()`; `WEAK_VERB` still gets chips at `:57`). The test
would still pass if `suggestionsFor` returned `emptyList()` unconditionally — i.e. if
the fix had been implemented as global suppression instead of category-scoped
suppression. Mitigating factor, stated honestly: the suite *does* catch global
suppression elsewhere — `sensoryVerbSuggestionsAreOfferedWithoutRewritingTheDraft`
(`:53-63`) proves a lone `WEAK_VERB` hit offers chips. The unpinned case is narrowly
the **co-occurrence**: a `WEAK_VERB` hit in the same text as
`ABSTRACT_SUMMARY`/`VAGUE_ANCHOR` hits still offering chips. (The "coaching tip only"
half of the fix *is* pinned: `detectsEverySeededCrutchCategoryWithSourceSpans` asserts
`coachingTip.isNotBlank()` for every hit including abstract/vague ones, `:28-40`.)
**Pack:** 9 (golden-fixture tests should pin the boundary, not just the happy path);
this is the test-suite analogue of the LexiForge TQ-M1 mutation lens — the test as
written has no killing power for the global-suppression mutant in the co-occurring case.
**Plan (draft only):** extend `abstractAndVagueHitsOfferNoWordReplacementChips` (or add
a sibling test) with input containing all three categories in one string, e.g. `"Back
then it was crazy and we went to the garage."` — assert the `VAGUE_ANCHOR`/
`ABSTRACT_SUMMARY` hits have empty `suggestions` **and** the `WEAK_VERB` hit (`"went
to"`) has non-empty `suggestions`. One test, no production change.

#### m-18 — MINOR — deleteRenameAndSearchOperationsReachTheVault leaves cascade/validation edges unpinned (T-08)
**Evidence:** `MemoirStudioTest.kt:38-64` proves rename, scene search, lexeme search, and
the four deletes reach the vault. Unpinned edges, all read from the test and the
`MemoirStudio` delete/search implementations (`MemoirStudio.kt:252-266`):
- Delete-with-live-children: the test deletes the scene *before* the chapter
  (`deleteScene(sceneId)` at `:59`, then `deleteChapter(chapterId)` at `:61`), so
  chapter-delete with live scenes — and whatever orphaning/cascade
  `MemoirDatabase.deleteChapter` does — is never exercised.
- Rename validation: `renameSession(sessionId, "New name")` asserts the happy path only;
  blank or duplicate titles are never attempted.
- `searchLexemes("sharp")` asserts only `any { it.word == "acrid" }` (`:56`) — a loose
  any-match, not the result set; a search returning extra junk rows would still pass.
- Entity search is absent (WO-006 P3-02 wired "scene/lexicon search bars" — the test
  covers exactly those two; entity *deletion* is covered, entity *search* was never in
  the P3-02 scope, so this is a scope note, not a broken promise).
**Pack:** 9 (fixture tests should cover the boundary/cascade cases, not just the happy
path).
**Plan (draft only):** add to `MemoirStudioTest`: delete-chapter-with-live-scenes test
asserting the vault state afterwards (scenes gone / orphaned / rejected — whichever
`deleteChapter`'s contract is; assert the contract, and if there is no contract, write
one down first); blank-rename test asserting an error and no vault change;
`searchLexemes` exact-result test asserting the full returned word set for a seeded
query. No production change implied — if the cascade test reveals an orphaning bug,
that becomes a sibling-track (vault) finding, not a test-track one.

#### m-19 — MINOR — CI gaps: no FFmpeg for Pack 9 fixtures, build-tools version skew, no coverage measurement (T-09)
**Evidence:** (1) **No FFmpeg.** No step in `.github/workflows/ci.yml` installs, invokes,
or asserts `ffmpeg`. Any Pack 9 sine-tone fixture step (`ffmpeg -f lavfi -i
"sine=frequency=440:duration=0.5" …`, handbook Pack 9) added later would rest on
`ffmpeg` happening to be present in the `ubuntu-latest` image — unpinned and
unverified. (2) **Build-tools skew.** `android/app/build.gradle.kts:22` pins
`buildToolsVersion = "34.0.0"`, but the CI setup step installs only
`build-tools;35.0.0` (`.github/workflows/ci.yml:36`). From a read of the file alone
this looks like a build failure waiting to happen (AGP 8.7.2,
`android/build.gradle.kts:2`, requires the pinned revision). The WO-006 remediation
doc asserts CI ran green on the branch, which — if the run log confirms it — means
AGP or `setup-android` resolves the skew somehow; this track did not query Actions
runs (out of scope), so the skew is flagged as **unverified**, not as a confirmed
break. Coordinator update: CI run **47673793399** on main `a41024b` is green
(`success`, 6 Dec 2026, 211 tests / 0 failures), so the skew is evidently tolerated
by the toolchain in practice — but it is still unpinned and unexplained, and the
one-line resolution below still applies. (3) **No coverage measurement.** No
JaCoCo/Kover task, no coverage gate, no per-module ratchet. The 187-vs-211
reconciliation in §2 had to be done by hand-grep; a coverage gate would have made the
zero-test areas in §1 (onset monitor, real engines, ViewModel) visible mechanically.
**Pack:** 9 (CI test matrix + synthetic fixtures via FFmpeg in CI); Pack 10 blueprint 4
("Add an offline pytest/JUnit suite that synthesizes 0.5 s FLAC/MP3/WAV fixtures via
FFmpeg" — the CI half of that prompt is the missing step).
**Plan (draft only):** (1) Add a CI step asserting the fixture toolchain before any
fixture lands: `ffmpeg -version` (pin via `apt-get install ffmpeg` or
`actions/setup-ffmpeg`-equivalent rather than relying on the runner image), failing
the run if absent. (2) Resolve the build-tools skew in one line either way: install
`build-tools;34.0.0` in the setup step *or* bump `buildToolsVersion` to `35.0.0` — and
record which resolution matches the green runs. (3) Add a coverage task (Kover or
JaCoCo) reporting per-module line/branch coverage as a non-gating artifact first;
promote to a per-module ratchet only after a baseline run, so the gate cannot be gamed
by a global threshold (cf. the LexiForge TQ-M15 lesson — a global 80% line gate would
be gamed; ratchet per module).

## 4. Verified clean (checked, holds — do not re-file)

- **Zero shared-media surface, by design (Pack 3).** Zero `MediaStore` /
  `ExifInterface` / `loadThumbnail` / `createWriteRequest` / `IS_PENDING` /
  `setRequireOriginal` / `MediaScanner` / `scanFile` hits; zero `READ_MEDIA_*` /
  `ACCESS_MEDIA_LOCATION` / `MANAGE_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` /
  `requestLegacyExternalStorage` hits; zero `getExternalFilesDir` /
  `Environment.getExternalStorage` hits. The app cannot read or write another app's
  media, by construction. The absence is by design, not a gap: the app has no photo
  library, no media browser, no gallery integration, and no feature that reads or
  writes shared media. Adding MediaStore would *create* a shared-storage surface the
  app does not need. Pack 2 and Pack 4 are N/A today for the reason stated, not
  because the work was skipped. The single `MediaMetadataRetriever` use is safe:
  `AudioVaultRecovery.kt:28-36` reads only `METADATA_KEY_DURATION` from a file the
  recovery scanner itself found inside `filesDir/memoir_vault/audio`.
- **Audio playback is confined to the vault.** `AudioVaultPlayer.kt:25-31`:
  canonical parent == `memoir_vault/audio`, `.m4a` only, `isFile` required. A stored
  path pointing anywhere else (including a `..` traversal) is refused.
- **Audio files are private, unshared, unscanned.** Clips live under `filesDir`
  (mode-private by default; zero `MODE_WORLD_*` / `setReadable` / `chmod` hits
  repo-wide). Zero `MediaScannerConnection.scanFile`, zero `FileProvider` /
  `getUriForFile`, zero `ACTION_SEND` / `createChooser` hits. Private audio can never
  surface in the Gallery or in another app's share sheet.
- **No backup / device-transfer exfiltration.** `AndroidManifest.xml`:
  `allowBackup="false"`, `fullBackupContent="false"`,
  `dataExtractionRules="@xml/data_extraction_rules"`; the rules file excludes every
  domain (`root`, `file`, `database`, `sharedpref`, `external`, and all `device_*`
  variants) under both `<cloud-backup disableIfNoEncryptionCapabilities="true">` and
  `<device-transfer>`. Contract-tested: `ProjectContractTest.kt:23` asserts
  `allowBackup == "false"`.
- **Pseudonym substitution covers everything the export emits; audio has nothing to
  leak.** Export is text-only Markdown; `audioPath` never appears in
  `editor/MemoirExporter.kt`. The appendix speaker field is the `Speaker` enum
  (`USER`/`ORB`), never a name. Clip filenames are
  `session_<id>_<timestamp>.m4a` — no names, no titles, no pseudonyms in the filename.
- **Onset monitor matches Pack 6's capture shape (with the documented delta).**
  16,000 Hz mono PCM16, `getMinBufferSize` floor, RMS gate 2200 over 4 × 32 ms frames
  ≈ 128 ms (`AndroidVoiceOnsetMonitor.kt:31-56`, re-confirmed by the coordinator at
  `a41024b`). Source is `VOICE_COMMUNICATION` with AEC attached (`:32-40`) —
  intentional, because the orb listens while speaking; the book's
  `VOICE_RECOGNITION` advice targets the ASR feed, and this monitor is a gate, not
  the feed. Buffer is `maxOf(minimum, 4096)` (:37) — the book wants min×4; 4096 bytes
  is 2048 samples ≈ 128 ms, adequate for a 32 ms read loop but not literally the book's
  4× rule (not filed; the gate loop never blocks on buffer space in practice).
- **STT path — feed, format, timeout, error behaviour — mostly holds.**
  `AndroidVoiceSttEngine` (`AndroidVoiceEngines.kt:46-215`): clip is a saved `.m4a`,
  never the live mic; `requireNotNull(clip)`; `ParcelFileDescriptor` pipe; read end
  handed to the recognizer as `EXTRA_AUDIO_SOURCE`; write end fed by a background
  decode job (`AacPcmDecoder.decode`); on-device recognizer only
  (`createOnDeviceSpeechRecognizer`, API 33+ gate, `EXTRA_PREFER_OFFLINE`). The decoder
  enforces the STT contract twice: container track must be 16 kHz mono
  (`AacPcmDecoder.kt:27-29`) and decoded output must be 16 kHz mono PCM16
  (`:45-48`); recognizer extras declare the same shape. No resampling step exists —
  none is needed, because the whole chain is natively 16 kHz end to end. Error /
  no-speech behaviour is surfaced, never silent; every failure mode preserves the clip
  as `pendingClip` with typed-transcription fallback or `retryTranscription()`.
  Stale-callback guard: every listener callback checks the generation token, and
  `cancelImmediately()` bumps `generation` first.
- **Cancellation on the voice path — Kotlin-level abort is real and prompt.** STT
  `cancelImmediately()` (`AndroidVoiceEngines.kt:202-214`) bumps the generation,
  cancels the decode job, closes both pipe ends, then `recognizer?.cancel()` +
  `recognizer?.destroy()`, all under `runCatching`. Onset-monitor teardown
  (`AndroidVoiceOnsetMonitor.kt:66-77`) bumps the generation, cancels the read job,
  then `stop()` → release AEC → `release()` the recorder, each under `runCatching`.
  Recorder `abort()`/`finish()` and every `VoiceOrbController` exit funnels through
  `invalidateResources()` (:274-282), each step under `runCatching`. Tested:
  `homeStopImmediatelyTearsDownEveryAudioResource`.
- **GGUF contrast (the Pack 7 reference implementation in this repo):** the native
  cancel epoch is real — `jni.cpp:406-411` (`currentEpoch()` / `cancel()` doing
  `epoch.fetch_add(1)`), single `std::mutex` at `jni.cpp:30`, Kotlin-side
  `cancelledSince()` checks at `LlamaCppMemoirEngine.kt:140, 156, 177, 190, 203, 246,
  260`, and WO-006 measured cancel at **174 ms** (`GGUF_CANCELLED`,
  `docs/WO-006_REMEDIATION.md` final gates).
- **16 kHz shape is enforced loudly, not silently assumed.** Recorder writes AAC at
  16,000 Hz mono; `AacPcmDecoder.decode` rejects any clip whose container or decoded
  output is not 16 kHz mono PCM16 (`check(...)` throws); the STT intent declares
  `EXTRA_AUDIO_SOURCE_SAMPLING_RATE 16_000`, mono, PCM16. STT clip decode failures are
  loud and non-destructive; clip decode is streaming-bounded (one `MediaCodec` output
  buffer at a time, no whole-clip buffer).
- **Recording is bounded: 60 s per turn, not unbounded.** `VoicePauseDetector`
  (`VoicePauseDetector.kt:10-13,24-26`): `maxTurnMs = 60_000` forces `FINISH`,
  `noSpeechMs = 10_000` forces `NO_SPEECH`, 1.3 s silence ends the turn. At 32 kbps AAC
  a maximal clip is ~240 KB. The suspected "unbounded recording" gap is **refuted by
  code**. The 64 MiB free-space pre-check (`AudioVaultRecorder.kt:26-28`) is far above
  any legal clip size.
- **Utterance playback fails loudly and cannot escape the vault.** Focus denial,
  `setDataSource` failure, and `MediaPlayer` errors all route to `onError`;
  `setOnErrorListener` returns `true` (error consumed, player stopped). Generation
  tokens prevent a stale `onPrepared` from starting a superseded player. `stop()`
  releases the player and abandons focus.
- **Orphan-clip recovery is guarded.** `AudioVaultRecovery.findPending`
  (`AudioVaultRecovery.kt:12-26`): filename regex, same-session match, zero-length
  excluded, canonical-parent check (no traversal), `MediaMetadataRetriever` duration
  must be `> 0`, retriever released in `finally`. Only one pending clip is surfaced per
  launch; the rest remain on disk and are found on the next cold start — a
  one-per-launch limitation, not a loss.
- **TTS is offline-only and fails loudly.** `AndroidVoiceTtsEngine.speak`
  (`AndroidVoiceEngines.kt:225-254`): 15 s init timeout, offline voice preferred by
  locale with offline-`en` fallback, `setVoice` result checked, focus acquisition
  checked, `speak == ERROR` → `failCurrent`. Focus is released on completion,
  interrupt, and failure. No network TTS voice can be selected.
- **Heavy ops serialize — two Mutex layers, no OOM collision path.**
  `MemoirStudio.operation` holds one `Mutex` for the whole of every operation
  (`MemoirStudio.kt:54,271-288`); `LlamaCppMemoirEngine` holds a second `Mutex` around
  every native call (`LlamaCppMemoirEngine.kt:28,46,116,139,155,165`). Two heavy jobs
  cannot run concurrently: the second *queues* behind the first (Pack 7 prescribes
  `tryLock` + reject, which is not implemented — recorded as a nuance, not a finding,
  because the ViewModel command loop hints-and-drops busy-orb commands before they
  reach the mutex, WO-006 P3-03; and `onTrimMemory` calls `cancelInference()` *before*
  `unloadEngine()`, so the memory-pressure unload waits only for the native abort to
  propagate — measured 174 ms, not an unbounded stall).
- **Thread count is correct for the Moto G.** `HardwareGate.TIER_4GB_COMPACT` sets
  `cpuThreads = 2` (`HardwareGate.kt:12-16`); `MemoirStudio.initialize` and
  `importModel` pass `minOf(tier.cpuThreads, 2)` (`MemoirStudio.kt:61,87-88`). This is
  Pack 6's corrected n_threads = 2 for the Dimensity 6300 (2 performance cores) — the
  audio book's n_threads = 4 error does not live here.
- **Micro-SFX files ship and are valid Ogg Vorbis.** All three manifest paths exist
  (`manifests/assets_manifest.json:35-38` → `res/raw/sfx_*.ogg`); `file` reports each
  as `Ogg data, Vorbis audio, mono, 24000 Hz`, each starting with the `OggS` magic.
  The contract test asserts every manifest path is a file (what it does *not* assert —
  decodability — is m-11).
- **AudioFocus exists on the TTS and playback paths.** `AndroidSpeechFocus`
  (`AndroidVoiceEngines.kt:29-45`): `AUDIOFOCUS_GAIN_TRANSIENT`,
  `USAGE_ASSISTANT` + `CONTENT_TYPE_SPEECH`. A phone call therefore *does* stop TTS
  and clip playback — the hole is the *record* path, which holds no focus at all
  (M-01).
- **Model delivery already has the Pack 7 staging shape (for GGUF, via SAF import).**
  `ModelStorageManager.kt`: staging file `.import`, `fd.sync()`, SHA-256 over the
  stream, exact-size check, GGUF magic-bytes check, then `ATOMIC_MOVE` +
  `REPLACE_EXISTING` (:94-145); sidecar metadata itself staged via `.tmp` + `fd.sync()`
  + atomic move (`writeMetadata`, :156-168); install re-verifies size, magic, sidecar,
  and full SHA-256 (`installed()`, :54-72; `verifyHash()`, :127-143). Tested:
  `ModelStorageManagerTest` (atomic verified import; wrong SHA-256 rejected). This is
  the template a Whisper model delivery should copy (§6). What it does **not** have:
  HTTP download, Range resume, or a `StatFs` free-space check — none of which exist
  because the channel is a user-picked SAF file, not a download.
- **Pack 8 six-step atomic commit holds for three of four private writers** (GGUF
  model import — full shape, exemplary; persona store — substantially follows, missing
  only read-back verify; seed DB copy — follows; vault DB — follows by engine). The
  audio-clip writer is a deliberate exception (a crash mid-record must leave a
  recoverable partial clip). The Markdown export (SAF) is the lone holdout — R-04,
  still open (§2).
- **No FFmpeg surface, so no LGPL exposure today.** Zero `ffmpeg` / `FFmpegKit` hits
  in `android/` or `build.gradle.kts`; no native audio processing beyond llama.cpp
  (GGUF inference) and `MediaCodec` decode. Pack 5's buildconf check has nothing to
  check — the gap is the *unrecorded decision* (m-13), not a defect. No audio tags
  (zero `ID3|REPLAYGAIN|R128` hits — Pack 1 N/A), no loudness normalisation (zero
  `LUFS|loudness|normalize|ebur128` hits — Pack 8 loudness N/A with reason), no batch
  audio jobs, no thumbnail surface (Pack 4 N/A with reason — see §1).
- **Book errors E2/E4 — resolved against this repo's code.** E2 (NDK r28+ vs r27+):
  the repo uses NDK **r27** (`android/app/build.gradle.kts:17`,
  `ndkVersion = "27.0.12077973"`) **with the flag** — `-Wl,-z,max-page-size=16384`
  (and `common-page-size=16384`) in `android/app/src/main/cpp/CMakeLists.txt:10,39`.
  WO-006 verified all 8 packaged arm64 libraries at `0x4000` and `zipalign -P 16`
  passing. Cite the flag, not the version. E4 (`detectPerformanceCoreCount()` is not
  a real API): confirmed — no such API is used or referenced. The repo's real approach
  is a hardcoded cap: `EngineHardwareLimits.MAX_THREADS = 2`
  (`LlamaCppMemoirEngine.kt:340`), enforced by `require(cpuThreads in 1..MAX_THREADS)`
  (:45). That is the precedent for the Whisper `n_threads = 2`.
- **WO-006 P3-03 (busy-orb CommandGate snackbar) — holds in code.** `MemoirViewModel.kt:78-89`:
  the command loop still executes only when the orb is `IDLE`, but the else-branch now
  emits `CommandGate.busyHint(orb)?.let { _busyHints.tryEmit(it) }` instead of dropping
  silently. `MainActivity.kt:92-95` collects the flow into a snackbar. The hint string
  is pinned by `MemoirStudioTest.busyCommandGateExplainsInsteadOfDroppingSilently`
  — but see m-16 for what that test does *not* pin.
- **WO-006 regression tests — 5 of 6 genuinely pin what they claim.** All six exist
  under their exact claimed names; the three `VoiceOrbControllerTest` cue tests are
  mutually reinforcing (the voice-capture test is the positive control for the two
  no-cue tests). `cancelListening` was dead code with no replacement, correctly so
  (single definition, zero callers in the parent; deleted by `feea689`; live stop path
  is `VoiceOrbController.stopNow()`/`onStop()`, test-covered). `tts!!` force-unwraps
  are gone from the voice path (`AndroidVoiceEngines.kt:239,271` use safe
  bindings/guards). Two unrelated `!!`s remain nearby (`AudioVaultRecorder.kt:64`,
  `MemoirStudio.kt:149`) — recorded as an observation, not a finding, since no test
  covers either line and neither was in WO-006's scope.
- **211-test claim reconciles — and is now CI-confirmed.** 187 `@Test` annotations +
  25 parameterized orb cases − 1 method = 211 executed tests; 26 suites. The
  coordinator verified against CI run 47673793399's artifact (main `a41024b`): **211
  tests, 0 failures, 0 ignored, 4.754 s**. The closeout doc's "205 JVM tests" is
  corrected in §2.
- **CI runs the voice/audio tests.** `testDebugUnitTest`
  (`.github/workflows/ci.yml:39-43`) executes everything under `android/app/src/test`,
  including all voice tests. 16 KB ELF + zipalign step still present (`:45-80`); ETL
  byte gate `cmp` still present (`:31-32`).
- **STT timeout/error paths are tested at controller level**
  (`VoiceOrbControllerTest.kt:342-382,398-412`: offline failure keeps clip, 45 s
  timeout releases audio, no-speech timeout aborts the partial). **`VoicePauseDetector`
  thresholds are boundary-tested** (`VoicePauseDetectorTest.kt:11-40`: 1300 ms silence
  finish, 10 s no-speech, 60 s cap, isolated-click rejection, pause-deadline reset) —
  note this is the *capture* amplitude gate (threshold 600), not the onset monitor's
  RMS gate (2200) — M-07.
- **Native epoch ordering is pinned by source-text test**
  (`ProjectContractTest.kt:90-101`: `operation_epoch.store(expected)` precedes
  `tokenize(...)` in both `encodePrefix` and `generateConstrained` in `jni.cpp`).
- **PCM MD5 invariance is N/A, not a gap.** No FFmpeg/tag path exists, so there is no
  audio-mutating code for such a test to guard. The transferable Pack 9 shape here is
  synthetic-PCM gate tests (M-07) and the abort-latency test (M-06).
- **No `MediaPlayer.prepareAsync` hang was found.** Prepare errors route to
  `onErrorListener` / the `try/catch` in `play()`; a tap while "preparing" re-enters
  `play()` → `stop()` → retry, so there is no dead-end UI state. There is no prepare
  watchdog timer — noted as a residual nit, not a finding, because every documented
  failure mode of `prepareAsync` surfaces via the error listener rather than hanging.
- **Prior-audit items still hold at `feea689`, not re-filed:** R-16 (no golden fixture
  — still zero `*golden*`/`*fixture*` hits, no `src/test/resources`); R-17 (pseudonym
  non-leakage — still a single `assertFalse(markdown.contains("John Doe"))`,
  `MemoirExporterTest.kt:83`); R-18 (no `integrity_check`/SHA-256 manifest for the seed
  DB); R-24 (determinism pinned only by `exportedAt = 0L` fragment assertions); R-25
  (ETL still a single `etl/build_seed_db.py` with zero `test_*.py` in the repo).

## 5. Decisions for Glenn (not decided here)

- **D8 (Multimedia) — whisper.cpp vs stay on platform SpeechRecognizer.** The migration
  spec is §6; the decision is Glenn's. Do not build the migration before D8 is called.
  A separate laptop spec draft PR (docs-only) is being opened alongside this report so
  the build is ready the moment D8 lands either way — it presents both options and
  picks neither.
- **M-02 — MIC vs VOICE_RECOGNITION for the archival clip.** Keep `MIC` for archival
  fidelity (document the reason in code), switch the recorder to `VOICE_RECOGNITION`
  and accept processed audio in the archive, or capture raw PCM (option (b)). Do not
  dual-record — two simultaneous `MediaRecorder`s on a mid-range phone is a new failure
  mode for a marginal gain. Device A/B on the Moto G settles the accuracy half.
- **M-01 / m-12 — foreground-service question (decide all three halves together).**
  Keep foreground-only recording and say so in the UI copy, or build a real
  `microphone`-type foreground service so a turn survives screen-off/app-switch/call.
  The same decision covers the future `mediaProcessing` FGS type for batch
  transcription (Pack 6's first mention) — the two FGS questions should be decided
  together, not one PR at a time.
- **M-05 — at-rest encryption shape.** SQLCipher for `memoir.db` (matching HuntingDog's
  precedent) vs `EncryptedFile` (Jetpack Security) per audio clip vs both; DB-first vs
  audio-first. Recommend SQLCipher for the DB first (single choke point).
- **m-09 — disk-rule choice (2× vs 1.5×).** Pack 7 says 2× model bytes, Local AI Pack 8
  says 1.5× (handbook notes §E3 / decision D5). Recommend 2× (stricter, fails safe) and
  record it. Applies to the model-import pre-flight and to any future Whisper model
  download channel.
- **m-04 — export-gate exemption.** Exempt `writeExport` from the orb gate (export
  touches only `memoir.snapshot()` and holds no orb state) vs keep the gate but preserve
  and retry the pending export. The same choice closes R-05's remaining half.
- **m-13 — FFmpeg licensing standing rule.** Record now (LGPL build only, H.264 via
  `MediaCodec`; a GPL build requires a deliberate relicense to GPLv3). No decision to
  make about adopting FFmpeg itself — the rule is the decision.
- **m-19 — golden-fixture size / coverage ratchet.** Fixture budget (~100 KB vs
  `page_size=1024` vs subset) and whether the coverage task ever becomes a gate (ratchet
  per module, never a global threshold).
- **Sequencing suggestion (not a decision):** M-01/M-03 (capture lifecycle + bounds) →
  M-04/M-05 (vault control + encryption) → M-06–M-10 (test gaps, landing with the
  code they pin) → m-01–m-19 (small hardening batch) → D8-gated whisper.cpp migration.

## 6. Ranked implementation-PR plans (draft plans only — nothing built)

| Plan | Findings | Scope (draft) | Gating |
|---|---|---|---|
| **P1 — Capture lifecycle + interruption safety** | M-01, m-12 (FGS half) | `isChangingConfigurations` skip in `MainActivity.onStop()`; split `abort()` into user vs lifecycle abort (keep partial as `pendingClip`); record-path focus/call listener; status-copy fix; orphan sweep; mic FGS *or* permission removal + docs lines; contract test for the manifest allow-list | Glenn's FGS call |
| **P2 — STT/TTS timeout bounds** | M-03, m-14 | Derive both timeouts from the audio/text length (`VoiceOrbController.kt:242,267`); fake-engine tests (50 s recognition of a 60 s clip succeeds; 30-chunk readback completes); Moto G timing measurement for a real 60 s clip | None — land first with P1 |
| **P3 — ASR feed capture** | M-02, m-03, m-07 | `VOICE_RECOGNITION` source switch + codec decision (AAC raise vs PCM capture); pre-roll ring buffer (after PCM option); migration note for existing `.m4a` clips; device A/B word-error comparison on the Moto G | Glenn's MIC call; PCM option is the migration-ready form |
| **P4 — Utterance/session deletion** | M-04, m-08 | `MemoirDatabase.deleteUtterance/deleteSession` + `MemoirStudio` ops + VaultScreen confirmation-gated UI + shared `requireVaultClip` confinement helper + tests incl. traversal guard | None — the privacy gap; land first |
| **P5 — At-rest encryption** | M-05 | SQLCipher (or EncryptedFile) decision → Keystore-backed key → in-place migration with stage-verify-install → startup + tamper tests → CI ELF/16 KB re-check | Glenn's encryption decision |
| **P6 — Abort SLA + decode unwind** | M-06, m-05 | Device-benchmark `cancel.wall_ms < 500` assertion (GGUF) + smoke-script check; device-side STT teardown timing probe; dequeue timeouts 10_000 µs → 1_000 µs + `ensureActive()` after each dequeue | None (device leg is Glenn's Moto G) |
| **P7 — Onset-gate + real-engine test seams** | M-07, M-08, m-01, m-02, m-06 | `OnsetRmsGate` pure-function extraction + `OnsetRmsGateTest` (synthetic PCM); STT error-code → message mapping + TTS voice-selection extraction + JVM tests; `androidTest` source set (`connectedDebugAndroidTest` CI step) for STT/TTS/decoder/player; segmented-extra one-line fix + intent test; onset-unavailable status | None |
| **P8 — Export write-path tests + busy-gate wiring** | M-09, m-16, m-04 | `ExportWriter` extraction; `ExportWriterTest` (fault-after-N-bytes, null-stream, happy-path); ViewModel busy-gate test via extracted gate decision; busy-hint test extended to all five `OrbState` values; `tryEmit` buffer-1 decision | m-04's exemption decision |
| **P9 — Epoch assertion hardening** | M-10 | `staleEpochGenerateIsRejected` test (hook cancels after epoch capture, before `generateConstrained`); assert `lastEncodeExpectedEpoch` + distill-epoch; fake-enforcement mutation test; decide `encodePrefixLocked` fresh-epoch shape explicitly | None |
| **P10 — Small audio hardening batch** | m-09, m-10, m-11, m-13, m-15, m-17, m-18, m-19 | Import disk pre-flight (2× or 1.5×); photo-readiness checklist (ExifInterface 1.4.2 + GPS-strip + orientation, gated on R-08/R-14); SoundPool `OnLoadCompleteListener` + `play()` return check + `OggS` header test; LGPL standing-rule doc + CI grep guard; duck-vs-loss split + `USAGE_MEDIA` focus for the player; prose-coach co-occurrence test; delete/rename/search edge tests; CI `ffmpeg -version` pin + build-tools skew resolution + coverage task (non-gating first) | Disk-rule choice (m-09); R-08/R-14 (m-10) |
| **P11 — whisper.cpp migration** | D8-gated; m-07 becomes a blocker here | See the migration spec below. **Do not build before D8.** A docs-only laptop spec draft PR is opened alongside this report. | **D8** |

### The whisper.cpp migration, concretely (Packs 6–7) — spec summary

whisper.cpp is **not** built (zero `whisper` hits in `android/` and `docs/`). What follows
is the migration spec, grounded in what this repo already has — every item names the
existing code it reuses or replaces. The full laptop build spec is the separate draft PR
(`docs/specs/whisper-cpp-laptop-build.md`).

| # | Change | Current state | Target |
|---|---|---|---|
| 1 | **VOICE_RECOGNITION feed** | Dictation clip is `MIC` + AAC (`AudioVaultRecorder.kt:123-128`) — M-02 | Capture the ASR feed with `VOICE_RECOGNITION` (M-02 option (b) is the migration-ready form: `AudioRecord` 16 kHz mono PCM16). The onset monitor **stays** `VOICE_COMMUNICATION` — the gate is not the ASR feed (§4). |
| 2 | **16 kHz WAV prep** | `AacPcmDecoder` already decodes to 16 kHz mono PCM16 and hard-checks it (`AacPcmDecoder.kt:27-29, 45-48`) | Keep the decoder as the legacy-clip path; add a WAV writer (or raw-PCM feed) for new clips and a resample step for any foreign clip that fails the 16 kHz check (today the check throws — a migration must resample instead of rejecting). Pack 5's canonical prep is `ffmpeg -ar 16000 -ac 1 -c:a pcm_s16le`; the in-app equivalent is the `AudioRecord` capture in (1) plus the decoder. |
| 3 | **abort_callback atomic JNI + single-flight Mutex** | GGUF already demonstrates it: `std::mutex` (`jni.cpp:30`), epoch `fetch_add` (`jni.cpp:406-411`), Kotlin `cancelledSince()` checks (`LlamaCppMemoirEngine.kt:140, 156, 177, 190, 203, 246, 260`), measured cancel 174 ms | Mirror it for Whisper: `params.abort_callback` wired to a `std::atomic<bool>` exposed via `requestAbort()`, reset to `false` at the start of every `transcribe()` call, one native mutex so two threads never enter the same `whisper_context*`; call `requestAbort()` from `finally` / `invokeOnCancellation`. Add the Pack 9 `< 500 ms` abort-latency test (missing for STT today — M-06). |
| 4 | **Model delivery: .tmp + Range resume + SHA-256** | GGUF delivery is SAF-import only with `.import` staging + `fd.sync()` + SHA-256 + `ATOMIC_MOVE` + magic bytes (`ModelStorageManager.kt:94-145`); no HTTP download, no Range resume, no `StatFs` check | Add an HTTP download channel for the Whisper model reusing that staging shape (`.tmp`, SHA-256, atomic rename, magic-bytes check), plus HTTP **Range resume** (new — no repo implements it), plus a `StatFs` free-space gate. Book conflict to resolve (Glenn's call): Pack 7 says 2× model bytes, Local AI Pack 8 says 1.5× (notes §E3) — recommend 2× (stricter, fails safe) and record it. Model pick: Q5_1 `ggml-base.en-q5_1.bin` ~60 MB (Pack 6), SHA-pinned in a `ModelCatalog`-shaped entry the way the GGUF model is pinned today. SAF user-import of a `.bin` (stream → `.tmp`, magic + SHA-256, atomic rename) is the same `ModelStorageManager.import` shape. |
| 5 | **n_threads = 2** | `EngineHardwareLimits.MAX_THREADS = 2` (`LlamaCppMemoirEngine.kt:340`), enforced at :45 | Whisper `n_threads = 2` for the Dimensity 6300 (2× A76 + 6× A55). The book's `detectPerformanceCoreCount()` is **not a real API** (error E4) — do not call it; the real approach is reading `/sys/devices/system/cpu/cpu*/topology` (core siblings/capacity), or the hardcoded-2 precedent this repo already uses. The earlier audio book's `n_threads = 4` error is corrected by this book and must not be reintroduced. Benchmark `n_threads = 2` vs `4` on the phone — 2 may beat 4 on RTF, or 4 may still win through the LITTLE cores. |
| 6 | **16 KB ELF** | Already done: NDK r27 + `-Wl,-z,max-page-size=16384` (`CMakeLists.txt:10, 39`; WO-006 verified all 8 arm64 libs at `0x4000`) | A whisper.cpp `.so` built under the same `CMakeLists.txt` inherits the flag. Book error E2 (NDK r28+ vs r27+): cite the flag, not the version. No new work except keeping the flag on any new native target and keeping the CI `readelf`/`zipalign -P 16` gate on it. |
| 7 | **mediaProcessing FGS for batch jobs** | No `Service` exists; mic FGS permissions are declared-but-unused (m-12) | Long/batch transcription (API 34+) runs under a `mediaProcessing` foreground-service type (Pack 6, first mention in any book). This is new surface: a real `Service`, the FGS declaration in the manifest, and the type in `startForeground`. Sequences after M-01/m-12's decision (foreground-only vs real mic FGS) — the two FGS questions should be decided together. |
| 8 | **VAD chunking + hallucination guard** | None (m-07); capture-side energy gating only (`VoicePauseDetector`) | Energy/Silero VAD gate before Whisper: trim silence, chunk on pauses, never feed dead air. m-07 becomes a migration blocker, not a minor. |

**What the migration must not break:**

- The clip-kept-on-failure contract (§4): every STT failure mode today preserves the
  clip as `pendingClip` with typed-transcription fallback. A Whisper engine must
  preserve it — a native crash or abort must not delete the vault clip.
- The 45 s timeout shape (M-03): a Whisper `transcribe()` needs the same deadline
  discipline, scaled to clip length, with the native abort wired into it — otherwise
  the timeout cancels the Kotlin coroutine while `whisper_full()` keeps burning CPU,
  which is exactly the Pack 7 failure mode.
- The single-flight guard: the GGUF engine serializes heavy native work behind one
  mutex; Whisper + GGUF must share that discipline (Pack 7's "one Mutex gates Whisper
  + FFmpeg + batch jobs") or concurrent heavy ops OOM-kill the 4 GB phone.
- **Do not conflate with the Tagger.** The Tagger transcribes through FFmpegKit's
  whisper filter with FP32 `base.en` — that is the Tagger, NOT MemoirForge. MemoirForge
  ships no FFmpeg, no FFmpegKit, and no whisper filter; its migration is a native
  whisper.cpp JNI build with Q5_1 models, not a filter invocation.

## 7. What the tracks could not verify

- **On-device behaviour** (no Android SDK on this VM, no device): whether
  `VOICE_RECOGNITION` + AAC records cleanly on the Moto G (M-02); whether a 60 s clip
  actually exceeds the 45 s STT budget (M-03); whether
  `AcousticEchoCanceler.isAvailable()` is true on Glenn's devices (m-02); the real
  `MediaRecorder` start latency behind m-03; real Whisper accuracy deltas for M-02;
  whether `onSegmentResults` ever fires on the Moto G (m-01); telephony behaviour of
  `MediaRecorder` during a call — M-01 rests on the code paths that are certain
  (`onStop` teardown, `NO_SPEECH` abort), not on a device observation of mic
  pre-emption; whether the vault plaintext (M-05) is exploitable on Glenn's device —
  depends on root/lock state, not on code.
- **Real-world STT accuracy impact of MIC + 32 kbps AAC** — no accuracy measurement
  exists in the repo; M-02's severity rests on the book's rule and the codec facts,
  not a measured word-error rate. The device A/B in M-02's plan is the measurement.
- **Whether CI is green on `feea689`** — workflow file read only by the tracks; no
  Actions run was queried by any track. Coordinator update: CI run **47673793399** on
  main `a41024b` (docs-only over `feea689`) is **success** (6 Dec 2026, 211 tests / 0
  failures per its artifact's Gradle report index), which settles the question for the
  current main, not for `feea689` as a standalone commit.
- **On-device SAF behaviour** (what a real `ContentResolver` does on interruption) —
  no device, no instrumented test; M-09 rests on the documented `ContentResolver`
  contract and the code as written.
- **Pixel dimensions of the store graphics** (`store/feature_graphic_1024x500.png`,
  `store/play_store_icon_512.png`) — cited from filenames only, as in the prior audit;
  the bundled webp dimensions were verified by header read.
- **Whether opening a populated v2 WAL DB touches `-wal`/`-shm` before the refusal** —
  a sibling-audit question (BR-16/F8), not this lens's; listed here because track 4
  shares the test tree with it.
- **The 6 ms GGUF cancel drift** (168 ms in `wo-003-benchmark.json` vs 174 ms in the
  WO-006 remediation doc) — M-06's plan pins the number; until then, neither value is
  test-pinned.

## 8. Track provenance

| Track | Scope | Findings filed |
|---|---|---|
| 1 — Voice capture & dictation | Pack 6/7/9-abort; onset monitor, STT feed, cancel paths, WO-006 P3-03 re-verification, whisper.cpp migration spec | V-01–V-10 → M-01 (part), M-02 (part), M-03 (part), m-01 (part), m-02 (part), m-03, m-04, m-05 (part), m-06, m-07 |
| 2 — Media storage & privacy | Packs 2/3/4/8; zero-hit verification, manifest matrix, atomic-commit mapping, WO-006 SAF premise check | S-01–S-06 → M-02 (part), M-04, M-05, m-08, m-09, m-10 |
| 3 — FFmpeg & audio pipeline | Packs 1/5/6/8 + Pack 7 single-flight; FFmpeg absence, 16 kHz shape, focus, SFX, LGPL | F-01–F-09 → M-01 (part), M-03 (part), m-01 (part), m-02 (part), m-11, m-12, m-13, m-14, m-15 |
| 4 — Test / CI golden fixtures | Pack 9 + Pack 10 blueprints 3–4; test-tree inventory, WO-006 regression-test verification, CI file read | T-01–T-09 → M-06 (part), M-07, M-08, M-09, M-10, m-16, m-17, m-18, m-19 |
| Coordinator spot-checks | Remote head + docs-only diff, zero-hit greps at `a41024b`, onset-monitor re-read, NDK/CMake flags, CI run 47673793399 artifact (211 tests / 0 failures) | §2 corrections (205→211, WO-006 SAF premise refuted); M-02 severity settlement; V-08 split |

*Report written by the audit coordinator from the four track reports plus independent
spot-checks. All finding IDs in the body are reconciled IDs (M-01–M-10, m-01–m-19);
track-original IDs (V-/S-/F-/T-) are shown in parentheses for traceability. Nothing was
built, committed, pushed, or PR'd for this report. The worktree
`~/workspace/sovereign-memoirforge-audit-wt-2` was left clean at `feea689` by the tracks.*
