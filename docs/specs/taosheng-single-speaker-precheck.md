# Single-speaker precheck — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-4 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §3 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — this is a cost gate for *future*
multi-speaker work. MemoirForge has no diarization today, and this spec
creates none. It exists so that if diarization is ever built, the cheap
path is specified before the expensive one.

## 1. What it is

A cheap test, run before full diarization, that answers one narrow
question: "are we confident this audio has exactly one speaker?" If the
answer is a confident yes, the expensive diarization stage is skipped
entirely and the audio is treated as single-speaker. If the answer is
anything else — uncertain, inconclusive, or failed — full diarization
runs as if the precheck never happened.

The test itself is cheap by design: voice-activity detection plus a
speaker-embedding comparison over a few windows of speech. It costs a
fraction of a full diarization pass (which segments the whole recording
and clusters embeddings across all of it). The precheck is a gate, not
a diarizer: it never names speakers, never counts them beyond "one vs
not-one", and never produces attribution.

## 2. Behavior contract

1. **Confident-one-speaker skips diarization.** The precheck samples
   embedding windows across the recording. If the embeddings are
   consistent with a single voice (within a defined similarity bound)
   across enough windows, it reports `SINGLE_SPEAKER` and diarization
   is skipped. The downstream pipeline treats the audio as one
   speaker, with no turn boundaries.
2. **Precheck failure is never evidence of single speaker.** A precheck
   that errors, times out, finds too little speech to judge, or returns
   an ambiguous result reports `UNKNOWN` — and `UNKNOWN` always means
   "run full diarization". The only outcome that skips diarization is
   a positive, confident `SINGLE_SPEAKER`. This asymmetry is the whole
   point: a failed cheap test must never silently downgrade the
   expensive test.
3. **Ambiguity also runs diarization.** If the embeddings show two or
   more distinct voices, or the evidence is mixed, the precheck
   reports `MULTI_SPEAKER` (or `UNKNOWN` if it cannot tell) and full
   diarization runs. The precheck never claims a speaker *count*
   above one — counting is diarization's job.
4. **The precheck's cost is bounded and small.** It examines a bounded
   number of embedding windows (not the whole recording), and it has
   its own timeout well below the diarization stage's. If it cannot
   decide within its budget, it reports `UNKNOWN` and gets out of the
   way.
5. **The decision is recorded, not silent.** Every transcription that
   touches diarization records which path was taken: `precheck skipped
   diarization`, `precheck deferred to diarization`, or `no precheck
   (diarization ran directly)`, plus the precheck's outcome. A later
   audit can tell whether a single-speaker assumption came from the
   precheck or from nowhere.

## 3. MemoirForge mapping

- **Nothing to gate yet.** MemoirForge interviews are single-speaker
  dictation today. There is no diarization stage, no speaker-embedding
  model, and no ONNX Runtime in the app. This spec gates a stage that
  does not exist — deliberately. It is filed now so the cost gate is
  designed before the expensive stage, not retrofitted after it.
- **The embedding engine, if ever pursued, is not TaoSheng's.** The
  reusable pieces upstream relies on are the *model* and the *engine*,
  not TaoSheng's FSL code: the CAMP+ speaker-embedding model is
  Apache-2.0 and the sherpa-onnx engine is Apache-2.0 (per pass 1 /
  Worker G §8). Adopting diarization would still mean a new native
  dependency (~34 MB of models) plus ONNX Runtime — a Glenn-level
  architecture decision (D8-adjacent), not something this spec settles.
- **The natural trigger is multi-speaker attribution.** This precheck
  only matters if MemoirForge ever adds multi-speaker attribution
  (see P3-15, which is also conditional on that). Until then, the
  single-speaker assumption is already the product reality, and no
  precheck is needed to assert it.
- **A two-speaker fast path is out of scope.** Upstream also has a
  fast path when the speaker count is already known to be two. That
  is not specified here: MemoirForge has no known-count case today,
  and inventing one would be speculation.

## 4. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use). Clean-room
  re-derivation only.
- **No diarization pipeline.** This spec does not specify segmentation,
  clustering, or embedding models. It specifies only the gate in front
  of them.
- **No speaker counting, naming, or attribution.** The precheck
  answers "one vs not-one" and nothing else. It never labels a voice,
  never counts speakers, and never proves identity — anonymous tags
  distinguish voices only within one recording and never prove who
  someone is (see P3-15).
- **No ONNX Runtime, no model download.** Nothing in this spec adds a
  dependency or a download. The day diarization is decided, the engine
  choice is a separate decision.
- **No always-on capture.** The precheck runs over audio MemoirForge
  already has, not over continuous ambient capture.

## 5. Acceptance criteria

1. A precheck that confidently finds one speaker causes diarization to
   be skipped, and the skip is recorded in the job's audit trail.
2. A precheck that errors, times out, or finds too little speech
   causes full diarization to run (proven by a test that fails the
   precheck on purpose and asserts diarization still ran).
3. A precheck that finds two distinct voices causes full diarization
   to run — it never reports `SINGLE_SPEAKER` on mixed embeddings.
4. The precheck's runtime is bounded: it examines at most N windows
   and respects its own timeout, after which it reports `UNKNOWN`.
5. No code path exists in which a precheck failure, ambiguity, or
   timeout results in diarization being skipped.

## 6. Open decisions (Glenn's call, not settled here)

- Whether MemoirForge ever adds multi-speaker attribution at all
  (the precondition for this spec to matter).
- If diarization is ever pursued: the engine (sherpa-onnx + ONNX
  Runtime vs alternatives), the model set, and the ~34 MB download
  story — a D8-adjacent architecture decision.
- The similarity bound and window count for "confidently one speaker"
  (build-time measurement on real interview audio, not spec values).

## 7. Verification / claim labels

- Upstream precheck behavior (VAD + embedding windows decide
  "confidently one speaker" → skip full diarization; precheck failure
  never counts as evidence of single speaker): **verified** live
  8 Dec 2026 by Worker G (REA pass 3, Worker G §3).
- CAMP+ model Apache-2.0, sherpa-onnx engine Apache-2.0: **verified**
  by pass 1 / Worker G §8 (model SHA and size read live by Worker G;
  not re-read for this spec).
- "MemoirForge has no diarization today, no ONNX Runtime, interviews
  are single-speaker dictation": **verified** by pass 3 (Worker G §6,
  §8) and consistent with the `voice/` and `ai/` listings read live
  on main `658bd21`, 9 Dec 2026.
- Everything else is **MemoirForge's own design**.
