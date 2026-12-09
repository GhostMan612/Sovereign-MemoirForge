# Pause-targeted ASR chunking (PauseChunks) — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-2 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §2 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — D8 (whisper.cpp vs platform STT) is still
Glenn's call, and this chunking shape is a D8 build-plan option, not a
decision (see §5).

## 1. What it is

A rule for cutting decoded speech audio into pieces sized for one ASR call,
where the cuts follow *pauses in the audio*, not changes of speaker. The
target chunk length is a soft aim, not a hard wall: the chunker prefers to
cut at a pause near the target, accepts a pause shortly after it, and only
falls back to a hard cut at a length cap — with a short overlap so no word
is lost at the seam. Who is speaking is decided *after* recognition, by
joining each recognized word's timestamp against the speaker-turn timeline
(timestamp attribution), never by cutting the audio at a speaker change.

The upstream motivation, restated in MemoirForge's terms: cutting on speaker
change fragments audio into very short pieces (upstream measured ~4 s
chunks), which wastes ASR calls and hurts recognition quality. Cutting on
pauses keeps chunks long enough for the recognizer to have context, and
timestamp attribution recovers the speaker information afterwards without
touching the audio.

## 2. Behavior contract

1. **Pause-first cutting.** Given decoded 16 kHz mono PCM and a pause map
   (from the VAD / pause detector), the chunker emits chunks that end at a
   pause. It never cuts mid-word and never cuts on a speaker-change signal.
2. **Soft target, hard cap.** Each chunk aims at a target duration (a
   MemoirForge constant to be tuned at build time — see §4). The preferred
   cut is the last pause in a short window before the target; failing that,
   the first pause after the target; failing that (no pause at all), the
   quietest point in the audio near the target. A hard cap bounds every
   chunk: no chunk may exceed the cap, whatever the pauses do.
3. **Overlap on hard cuts.** A chunk that ends at the hard cap (not at a
   pause) overlaps the next chunk by a short fixed duration, so a word
   straddling the cut is fully present in at least one chunk. The overlap
   must be deduplicated downstream — the transcript assembler must not
   emit the overlapped words twice.
4. **Timestamp attribution, not speaker cutting.** Speaker identity is a
   post-recognition join: each recognized word carries a timestamp, and the
   word is attributed to whichever diarization turn contains that
   timestamp. If no turn contains it, the chunk's dominant speaker is the
   fallback. The chunker itself knows nothing about speakers.
5. **Deterministic inputs.** Chunk boundaries depend only on the PCM, the
   pause map, and the three constants (target, cap, overlap). Same inputs,
   same boundaries — so a transcription resume (P3-10) can replay chunk
   boundaries without recomputing them from scratch.

## 3. MemoirForge mapping

- **Sits next to, not inside, `voice/WhisperVadChunker.kt`.** That file
  (built ahead by PR #52, JVM-tested, nothing calls it yet — verified live
  on main `658bd21`) already does VAD chunking with Scribus timing
  constants (`MIN_SILENCE_MS = 400`, `MIN_SPEECH_MS = 250`,
  `MAX_SEGMENT_MS = 25000`) over MemoirForge's own calibrated RMS gate.
  Pause-targeted chunking is the *next* stage for the future
  `WhisperSttEngine`: the VAD chunker finds speech segments; this spec's
  chunker re-cuts long speech into ASR-sized pieces on pauses. The two
  must agree on what a "pause" is — the pause map here should reuse the
  same silence definition the VAD chunker uses, not invent a second one.
- **Fold into the D8 build plan as a chunking option.** It is an option
  alongside pure VAD chunking, not a replacement decided here. Which one
  the engine uses is a D8 build-time call.
- **No engine dependency.** The chunker is pure Kotlin over PCM + a pause
  map. It does not require whisper.cpp, sherpa-onnx, or any ASR model to
  exist yet, and it is JVM-testable the same way `WhisperVadChunker` is.

## 4. Constants — retune, do not adopt

The upstream constants (a ~20 s target, a 28 s hard cap, a 1 s overlap)
are tuned for a different engine (SenseVoice, whose NPU path caps at
30 s) and a different cadence (continuous lifelogging). **Do not adopt
them as-is.** MemoirForge's retune must consider:

- The Whisper window: whisper.cpp natively processes 30-second windows,
  and the existing VAD chunker already caps segments at 25 s. A target
  near the existing 25 s cap and a hard cap at or below the 30 s Whisper
  window is the natural starting point — but the exact numbers are a
  build-time measurement, not a spec value.
- Interview cadence, not lifelog cadence: memoir interviews have long
  turns with thinking pauses. A target tuned for lifelog chatter will cut
  mid-thought; the retune must be measured on real interview audio
  (Moto G device leg).
- The overlap must be long enough to cover a whole word at interview
  speaking pace, and the deduplication rule in the assembler must be
  specified alongside it — an overlap without a dedup rule double-counts
  words.

## 5. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use; MemoirForge's
  voice→memory overlap is a competing use). This spec is a clean-room
  re-derivation in MemoirForge's own words.
- **No SenseVoice / QNN / NPU stack.** Upstream's ASR engine and its
  per-SoC model tables do not transfer; MemoirForge is CPU-only by
  design and its D8 decision is whisper.cpp vs platform STT.
- **No speaker-change cutting.** Cutting per speaker change is the
  anti-pattern this spec exists to avoid.
- **No diarization is implied.** Timestamp attribution needs a speaker
  timeline; MemoirForge has no diarization today and no ONNX Runtime.
  Until a diarization stage exists, the attribution half of this spec is
  inert — the chunking half stands alone and is the part worth building
  first.
- **No always-on capture.** This is a chunking rule for audio MemoirForge
  already has (interview clips), not a reason to capture continuously.

## 6. Acceptance criteria

1. A pure-Kotlin chunker takes PCM + pause map and emits chunks that all
   end at a pause, except chunks that hit the hard cap.
2. No chunk exceeds the hard cap; every hard-capped chunk overlaps the
   next by exactly the overlap constant.
3. Same PCM + pause map + constants always yields the same boundaries
   (deterministic — verified by a JVM test with a fixed pause map).
4. A JVM test proves a pause near the target is preferred over a pause
   far from it, and that a chunk with no pause at all falls back to the
   quietest point.
5. The transcript assembler deduplicates overlapped words (no word
   emitted twice from a hard-cut overlap) — tested with a word straddling
   the cap.
6. The spec's constants are recorded as *tuning parameters with a
   measurement plan* (Moto G interview audio), not as adopted values.

## 7. Open decisions (Glenn's call, not settled here)

- D8: whisper.cpp vs platform STT — this chunking option only becomes
  load-bearing once the engine exists.
- The retuned target / cap / overlap values (build-time measurement).
- Whether timestamp attribution is ever built (needs a diarization
  stage first; see P3-11 and P3-15).

## 8. Verification / claim labels

- Upstream head, license, and the pause-chunking behavior: **verified**
  live 8 Dec 2026 by Worker G (REA pass 3, Worker G §2: target 20 s,
  hard limit 28 s, 1 s overlap, cut at last pause in the 5 s before
  target else first pause after, else quietest point; TurnTags
  timestamp attribution).
- Upstream's own measurement (chunks 779 → 153, recognition time
  ~halved, error rate unchanged on AliMeeting): **untested here** —
  upstream's claim, not re-measured.
- `voice/WhisperVadChunker.kt` exists, unwired, with the stated
  constants: **verified** live on main `658bd21` via the GitHub API
  contents endpoint, 9 Dec 2026.
- Everything else in this spec (retune direction, dedup rule,
  determinism requirement) is **MemoirForge's own design**, not an
  upstream claim.
