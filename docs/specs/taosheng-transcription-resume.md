# Transcription resume — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-3 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §2 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — this is a small, separable durability
feature for the future transcription path; it does not depend on D8's
engine choice, but it has nothing to resume until clip transcription
exists in a resumable form.

## 1. What it is

Per-segment progress for transcription, persisted as work proceeds, so a
crash or interruption resumes without re-transcribing chunks that are
already decoded. Today MemoirForge clip transcription has no resume: a
crash mid-transcription loses the work and the whole clip must be
transcribed again. This spec makes transcription restartable at chunk
granularity.

The key idea is that progress is keyed by *what was transcribed*, not by
*when*: a progress record names the exact audio (a hash of the PCM), the
exact model, and the exact software version that produced it. On restart,
only chunks whose key still matches are replayed; everything else is
re-transcribed. A model change or an app update invalidates progress
rather than silently reusing stale transcripts.

## 2. Behavior contract

1. **Progress is per segment, keyed by content + model + version.** Each
   progress record carries: a hash of the segment's PCM (so the same
   audio always maps to the same key), a model key (which ASR model
   produced the transcript), and a version (the app / transcription-code
   version that produced it). A record matches only when all three agree.
2. **Decoded chunks are replayed, not re-transcribed.** On resume, the
   transcriber loads the stored progress, replays the decoded chunks
   whose keys match, and transcribes only the remainder. Replaying a
   chunk means reusing its stored transcript text and timestamps, not
   re-running the model.
3. **Progress is written as work completes, not at the end.** Each chunk's
   progress record is persisted as soon as that chunk is decoded — before
   the next chunk starts. A crash loses at most the chunk in flight, never
   the chunks already finished.
4. **Stale progress is discarded, never trusted.** If the PCM hash does
   not match (audio re-encoded, re-trimmed, or re-recorded), or the model
   key differs (model swapped), or the version differs (transcription
   code changed), the stored progress for that chunk is ignored and the
   chunk is re-transcribed. Discarding is silent and safe; trusting stale
   progress is never allowed.
5. **Progress is private and bounded.** Progress records live in private
   app storage alongside the clip they describe, never in the vault or
   the backup. A completed transcription deletes its progress records —
   they are scaffolding, not data. Orphaned progress (clip deleted, job
   abandoned) is cleaned up on the next transcription start.
6. **Interrupt is not an error.** A user-cancelled or system-interrupted
   transcription leaves its progress records in place and reports
   "interrupted, N of M chunks done". The next start of the same clip
   resumes from them. Only a genuine failure (model load error, decode
   error) reports an error.

## 3. MemoirForge mapping

- **The gap is real and current.** Clip transcription today is
  all-or-nothing: `voice/SttDecodeJob.kt` decodes a clip and the engine
  transcribes it in one pass. There is no per-chunk progress store and
  no resume path — verified by pass 3 (Worker G §5.4: "MemoirForge clip
  transcription has no resume; a crash mid-transcription loses the
  work").
- **Chunk boundaries must be deterministic first.** Resume keys chunks
  by PCM hash, which only works if the same audio always chunks the
  same way. That determinism requirement is specified in P3-9
  (PauseChunks §2.5); the two specs land together or resume waits.
  Until chunking is deterministic, resume can only key whole clips —
  a coarser but still useful fallback (resume a whole clip, not a
  chunk).
- **Model key reuses existing discipline.** MemoirForge already pins
  models by hash before load (GGUF pin discipline; TaoSheng's own
  model delivery independently corroborates hash-before-load). The
  transcription model key should be the same kind of identifier — a
  model file hash, not a display name — so a model swap is detectable
  even when the filename is unchanged.
- **No new storage story.** Progress records are small structured rows
  (chunk index, PCM hash, model key, version, transcript text,
  timestamps). They belong wherever transcription jobs already keep
  their working state; they are not vault data and must never be
  exported or backed up as user content.

## 4. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use). Clean-room
  re-derivation only.
- **No upstream resume-file format.** Only the *shape* transfers
  (per-segment progress keyed by content + model + version); the file
  layout, hashing choice, and storage location are MemoirForge's own.
- **No cross-clip resume.** Progress is per clip. A re-recorded clip
  is new audio with a new hash and starts from zero — by design.
- **No cloud or server involvement.** Progress is on-device private
  state. Nothing here touches the no-`INTERNET` invariant.

## 5. Acceptance criteria

1. A transcription interrupted after K of M chunks resumes and
   transcribes only the remaining M − K chunks (proven by a JVM test
   with a fake engine that counts invocations).
2. Changing the model key invalidates all stored progress for a clip;
   changing the app version does the same; changing the PCM (one byte
   of audio) invalidates only the affected chunk(s).
3. A crash simulated between chunk N and chunk N+1 loses at most chunk
   N+1's work; chunks 1..N replay from stored progress.
4. A completed transcription leaves no progress records behind.
5. Orphaned progress (clip deleted) is removed on the next
   transcription start, and never blocks a new job.
6. Interruption reports "interrupted, N of M done" — never an error,
   never a silent full restart.

## 6. Open decisions (Glenn's call, not settled here)

- None product-level: this is a durability feature, not a product
  decision. The build-time calls are the hash function choice (reuse
  the existing SHA-256 manifest discipline or something cheaper for
  in-flight progress) and the exact progress store (a table vs a file
  per job) — both implementer calls, recorded in the implementing PR.

## 7. Verification / claim labels

- Upstream resume behavior (per-segment progress keyed by PCM hash +
  model key + version; decoded chunks replayed, remainder transcribed):
  **verified** live 8 Dec 2026 by Worker G (REA pass 3, Worker G §2).
  The exact upstream key composition (which also includes language,
  hotwords, version code, and speaker-file length/mtime) is recorded
  there; this spec takes the shape and names only the three keys that
  matter for MemoirForge.
- "MemoirForge clip transcription has no resume": **verified** by pass 3
  (Worker G §5.4); the `voice/SttDecodeJob.kt` file's existence on main
  `658bd21` is **verified** live via the contents endpoint, 9 Dec 2026
  (its internals were not re-read for this spec).
- Everything else is **MemoirForge's own design**.
