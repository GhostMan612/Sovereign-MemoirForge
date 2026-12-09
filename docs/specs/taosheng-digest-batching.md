# Digest batching shape — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-7 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §4 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — this is a batching shape for a future
"distill long sessions into scenes" path. It does not change `distillScene`
today, and the constants must be retuned for interview cadence (see §4).

## 1. What it is

A rule for grouping a long run of transcribed speech into batches worth
processing, instead of processing line-by-line or waiting forever for the
session to end. The batching has four parts: sessions are cut on long
gaps; a session that runs too long is cut at its longest pause; tiny
batches wait for the next round; and a batch that fails to process is
shrunk and retried, up to a give-up cap after which it is marked done
without results rather than retried forever.

The point is resource discipline. Each batch costs model work (tokens,
time, battery). Batching too small wastes that cost on fragments;
batching too large waits too long and risks losing everything if the
session dies; retrying forever burns the budget on a batch that will
never succeed. The shape below bounds all three.

## 2. Behavior contract

1. **Sessionization on gaps.** Transcribed lines are grouped into
   sessions: a gap of silence (or of no new transcript) longer than the
   session-gap threshold starts a new session. Lines within a session
   belong together; lines across a session boundary do not. A session
   is only processed once it is *settled* — its last line is older
   than the gap threshold and no transcription is pending nearby — so
   a session still being spoken into is never processed prematurely.
2. **Max-wait cut at the longest pause.** A session that runs past the
   max-wait threshold is cut, even though it has not settled: the cut
   falls at the longest pause inside the settled prefix of the session,
   and the settled prefix is processed as a batch while the remainder
   continues as a new session. No session waits indefinitely for a gap
   that never comes.
3. **Small-batch deferral.** A batch below the minimum useful size (too
   little speech to be worth a processing pass) is deferred to the next
   round rather than processed now. It accumulates with the next
   session's lines until the combined batch is worth processing — or
   until the max-wait rule forces a cut anyway, so a small batch is
   never deferred forever.
4. **Shrink-and-retry with a give-up cap.** A batch that fails to
   process (malformed output, a validation failure, a model error) is
   retried at a smaller size — split, and each half retried — up to a
   fixed consecutive-failure cap. After the cap, the batch is marked
   processed *without results* so the pipeline stops spending budget on
   it. The give-up is recorded (which batch, why, how many attempts),
   not silent: a batch that produced nothing must be visible as such,
   never mistaken for a batch that produced an empty result.
5. **Batches are bounded in size.** A batch has a maximum line count
   (and/or character count). A session longer than the maximum is split
   into multiple batches at pause boundaries, in order. No batch is
   ever unbounded.

## 3. MemoirForge mapping

- **Maps to the future "distill long sessions into scenes" batching.**
  MemoirForge's distill entry point is `ai/distillScene`
  (`ai/MemoirLlmEngine.kt:52` — `suspend fun distillScene(
  rawUtterances: List<String>, voicePreservationBias: Float = 0.85f):
  Result<DistilledSceneDraft>`, verified live on main `658bd21`).
  Today it takes a list of utterances for one scene and distills them;
  it has no batching shape for a *long session* — no sessionization,
  no max-wait cut, no small-batch deferral, no shrink-and-retry.
  When long sessions are distilled into multiple scenes, this spec is
  the batching layer that decides which utterances go into each
  `distillScene` call.
- **The batcher sits above `distillScene`, not inside it.**
  `distillScene` keeps its contract (utterances in, scene draft out).
  The batcher groups utterances into sessions, cuts them by the rules
  above, and calls `distillScene` once per batch. The batcher's inputs
  are the session's utterance list with timestamps; its outputs are
  batches. That separation keeps `distillScene` testable on its own
  and the batching testable without a model.
- **The gap rule reuses the pause vocabulary.** The session-gap
  threshold is a silence gap in the transcript timeline, and the
  "longest pause" cut needs pause locations. Both should reuse the
  same pause definition the VAD chunker uses (`voice/
  WhisperVadChunker.kt`, `MIN_SILENCE_MS = 400`) rather than inventing
  a second notion of "pause" — but the *thresholds* are different
  (minutes, not milliseconds) and are retuned per §4.
- **The give-up rule has a scope-honesty consequence.** A batch marked
  processed-without-results must surface in the session record as a
  gap in distillation, not as an empty scene. MemoirForge's
  scope-honesty and `GapRadar` contradiction-detection goals depend on
  knowing what was *not* distilled, not just what was.

## 4. Constants — retune, do not adopt

The upstream constants (a 10-minute session gap, a 30-minute max wait,
deferral below 60 seconds of speech, a 600-line batch cap) are tuned
for a lifelogging cadence — all-day ambient capture chopped into
digestible events — and for a remote LLM with large context windows.
**Do not adopt them as-is.** MemoirForge's retune must consider:

- Interview cadence, not lifelog cadence: a memoir interview is a
  single sitting with natural pauses of seconds to a minute, not hours
  of ambient audio. A 10-minute gap would almost never fire inside one
  interview, and a 30-minute max wait would let a whole interview sit
  undistilled. The gap and max-wait values must be measured on real
  interview sessions.
- On-device model limits, not cloud limits: the distill model is a
  small on-device model (Qwen3.5-0.8B class) with a 2048-token context,
  not a remote model taking 600-line batches and 8–32k output tokens.
  The batch size cap must fit the on-device context window with room
  for the prompt and the output — a build-time measurement, and a much
  smaller number than upstream's.
- The small-batch deferral threshold must be small enough that a
  short but complete answer (a single vivid memory, a few utterances)
  is not deferred indefinitely — it is a *scene*, and short scenes are
  legitimate in a memoir.

## 5. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use). Clean-room
  re-derivation only.
- **No remote/cloud LLM leg.** Upstream's digest runs against cloud
  providers with BYO keys and a vendor credit service. MemoirForge is
  no-`INTERNET` by design; the batching shape transfers, the
  extraction backend does not. The batcher calls the on-device
  `distillScene`, nothing remote.
- **No digest prompt, verbatim or paraphrased line-by-line.** The
  evidence-anchored extraction rules are a separate item (P3-21, not
  this PR). This spec is about *batching*, not about what the model is
  asked to produce.
- **No always-on capture.** Sessionization here groups utterances from
  sessions MemoirForge already runs. It is not a reason to capture
  continuously.

## 6. Acceptance criteria

1. A session with a gap longer than the session-gap threshold is split
   into two sessions, and neither is processed before it settles.
2. A session running past max-wait is cut at its longest pause in the
   settled prefix; the prefix is batched and the remainder continues.
3. A batch below the minimum size is deferred and merged with the next
   round's lines; it is still processed once max-wait forces a cut.
4. A failing batch is retried smaller, up to the consecutive-failure
   cap; after the cap it is marked processed-without-results and the
   give-up is recorded in the session record.
5. No batch exceeds the maximum size; a long session produces multiple
   ordered batches.
6. The batcher is pure Kotlin over timestamped utterances and is
   JVM-testable without a model (proven by tests with fixed utterance
   lists and timestamps).

## 7. Open decisions (Glenn's call, not settled here)

- Whether long sessions are distilled into multiple scenes at all
  (the product shape this batching serves) — and if so, the retuned
  gap / max-wait / minimum-size / batch-cap values (build-time
  measurement on real interview sessions and the on-device context
  window).
- The consecutive-failure cap value (implementer call with a default
  in the implementing PR).

## 8. Verification / claim labels

- Upstream batching behavior (10-min-gap sessionization, 30-min
  max-wait cut at longest pause, <60 s deferral, ≤600-line batches,
  shrink-and-retry with a give-up cap marking the batch digested
  without events): **verified** live 8 Dec 2026 by Worker G (REA
  pass 3, Worker G §4, `DigestRunner.kt` / `DigestBatches.kt` /
  `DigestPreferenceStore.kt:79–80`).
- `ai/distillScene` signature in `ai/MemoirLlmEngine.kt:52`:
  **verified** live on main `658bd21` via the contents endpoint,
  9 Dec 2026.
- On-device context window (2048) and the 0.8B-class model: **assumed**
  from the pass-2 record (MAX_CONTEXT=2048, Qwen3.5-0.8B); the trained
  context number itself is **unverified** (pass-3 correction #2) and
  the batch cap must be measured, not derived from it.
- Everything else is **MemoirForge's own design**.
