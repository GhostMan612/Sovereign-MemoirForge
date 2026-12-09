# Spool-first durability — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-5 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §1 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — the encoder choice and the PCM-capture
shape are the M-02 decision, still Glenn's call (see §5). This spec is
the durability model M-02 should be built against.

## 1. What it is

A durability rule for recorded audio: **the raw PCM hits disk before
anything else happens to it.** Encoding, transcription, and every later
stage work from the spooled copy, never from a buffer that exists only
in memory. If the app is killed mid-recording, mid-encode, or
mid-transcription, the raw audio survives and the pipeline can resume
from disk on the next start — nothing the user said is lost because a
later stage had not finished yet.

The rule has four parts: spool first, encode serially, publish
atomically, and retry on restart. Each part is independently testable,
and each part exists because the stage after it can fail.

## 2. Behavior contract

1. **Spool raw PCM to disk first.** As audio is captured, raw PCM is
   written to a spool file in private storage before any encoding
   runs. The spool write is the first durable act of the recording;
   no audio is held only in RAM past a small bounded buffer. If the
   process dies, the spool file is the record of what was said.
2. **Serial encode queue.** Encoding jobs run one at a time, in order,
   from a single queue. A second recording (or a second segment) waits
   behind the first; encoders never run concurrently over the same
   spool. This bounds memory and makes the encode order deterministic.
3. **Retry on restart.** On every app start, the spool is scanned for
   completed-but-unencoded PCM. Each such spool is re-queued for
   encoding; each spool that never reached the minimum useful length
   is deleted. Restart recovery is automatic — the user is never asked
   whether to retry, and a crash never leaves a spool stranded
   forever.
4. **Atomic publish (`.part` + rename).** An encoder never writes
   directly to the final file. It writes to a temporary sibling
   (`.part`), and only when the encode is complete and verified does
   it rename the temp into place. A crash during encoding leaves a
   `.part` file and no final file — never a truncated final file.
   Stale `.part` files are cleaned up on the next start.
5. **Discard markers.** A spool (or segment) that is deliberately
   discarded — below the minimum-speech threshold, or abandoned by
   the user — is marked discarded and its bytes deleted, including
   any pre-roll. Discard is explicit and complete: no discarded audio
   lingers in a spool, a temp file, or a cache. (Privacy: discarding
   must delete the audio, not just forget the pointer.)
6. **No silent loss, no silent duplication.** Every spool ends in
   exactly one of three states: encoded and published, discarded by
   rule, or retried on restart. A spool in none of those states after
   a restart is a bug, and the restart scan must surface it (log +
   retry), never drop it quietly.

## 3. MemoirForge mapping

- **This is the model for the M-02 PCM-capture prerequisite.** M-02
  (the D8 spec's prerequisite: capture raw PCM so the future Whisper
  engine has something to transcribe) is still open, and the R-1
  multimedia pass carries it. When M-02 is built, it should be built
  against this spool-first shape — not against an in-memory record
  path. The current recorder is the thing M-02 replaces:
  `voice/AudioVaultRecorder.kt` still records straight to a plaintext
  `.m4a` file via `MediaRecorder` (MIC source, AAC encoder,
  32 kbps — verified live on main `658bd21`, lines 185–190). There is
  no PCM spool, no encode queue, and no restart retry today.
- **The `.part` + rename discipline already exists elsewhere in the
  app.** `ExportWriter`'s staged atomic SAF copy is the same idea at
  the export layer. This spec applies the same discipline to the
  capture layer, so the codebase has one atomic-publish shape, not two.
- **The minimum-speech threshold reuses existing work.** The VAD /
  onset-gate family (`OnsetRmsGate`, `WhisperVadChunker`'s
  `MIN_SPEECH_MS = 250`) already defines what "too short to keep"
  means. The spool's discard rule should reuse that definition, not
  invent a second threshold.
- **Interaction with P3-10 (transcription resume).** Spool-first
  durability is what makes transcription resume *possible*: resume
  replays decoded chunks from disk, and those chunks only exist on
  disk because the spool survived. The two specs are ordered:
  spool-first first, resume second.

## 4. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use). Clean-room
  re-derivation only.
- **No OGG-first encoder with a kill-switch history.** Upstream
  encodes Opus/OGG first with an AAC fallback, and its OGG path once
  crashed the process (upstream's own scar tissue). M-02 should pick
  **one** encoder deliberately — the choice is the M-02 decision, not
  something this spec makes. Do not import the two-encoder shape or
  the kill-switch.
- **No always-on capture.** Spool-first is a durability rule for
  audio MemoirForge already records (interview sessions). It is not a
  reason to record continuously.
- **No cloud, no server.** The spool is private on-device storage.
  Nothing here touches the no-`INTERNET` invariant.
- **No at-rest encryption is implied by this spec.** Spooling raw PCM
  to disk is a durability decision; whether the spool is encrypted is
  the M-05 at-rest encryption decision (still open). Do not read this
  spec as settling M-05 — a plaintext spool is the current recorder's
  posture and M-05 is the decision that changes it.

## 5. Acceptance criteria

1. Killing the app mid-recording leaves a spool file on disk that the
   next start re-queues for encoding (proven by a test that writes a
   spool, simulates a restart, and asserts the encode runs).
2. Killing the app mid-encode leaves a `.part` file and no final file;
   the next start deletes the stale `.part` and re-encodes from the
   spool.
3. Two recordings started in quick succession encode strictly in
   order, one at a time (serial queue — proven by an ordering test).
4. A spool below the minimum-speech threshold is deleted on restart
   with no final file and no leftover bytes (including pre-roll).
5. No recording path holds audio only in RAM past a bounded buffer;
   the spool write precedes any encode start (proven by code
   inspection in the implementing PR, not by assertion alone).
6. After a restart scan, every spool is in exactly one of the three
   terminal states (encoded, discarded, retried) — no spool is left
   unaccounted for.

## 6. Open decisions (Glenn's call, not settled here)

- M-02: the PCM-capture prerequisite itself, including the encoder
  choice (one encoder, deliberately picked) and the spool location /
  retention policy.
- M-05: whether the spool is encrypted at rest (this spec is
  durability-only and does not settle it).
- The spool retention window: how long an unencoded spool may wait
  before it is considered abandoned (implementer call with a default
  in the implementing PR).

## 7. Verification / claim labels

- Upstream spool-first behavior (raw PCM to disk first, serial encode
  queue, retry on restart, `.part` + rename atomic publish, discard
  markers, sub-threshold fragments deleted): **verified** live
  8 Dec 2026 by Worker G (REA pass 3, Worker G §1, `SegmentFiles.kt`
  / `SegmentEncoder.kt`).
- Upstream OGG crash history (kill-switch scar tissue): **verified**
  by Worker G §1 (reported as upstream's own history, not re-verified
  here).
- `voice/AudioVaultRecorder.kt` records to `.m4a` via `MediaRecorder`,
  MIC source, AAC encoder, 32,000 bitrate: **verified** live on main
  `658bd21` via the contents endpoint, 9 Dec 2026 (lines 185–190).
- `ExportWriter`'s staged atomic SAF copy: **verified** by pass 3
  (Worker G §5.7 / pass-3 report §6); not re-read for this spec.
- Everything else is **MemoirForge's own design**.
