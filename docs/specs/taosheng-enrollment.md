# Enrollment UX + source-matching — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-8 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §3 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — **this spec applies ONLY if MemoirForge
ever adds multi-speaker attribution.** There is no such feature today, no
decision to add one, and nothing in this spec should be read as proposing
one (see §1).

## 1. What it is — and when it applies

A voice-enrollment flow: the user records a short, guided voice sample
so the app can build a speaker template for them, and the discipline
that makes the template actually match later recordings. It has three
parts: a short guided sample, a pause in other capture while enrolling,
and a strict rule that the enrollment microphone source must be the same
source the app later captures with — otherwise the embeddings do not
match and attribution fails silently.

**Scope, stated plainly:** MemoirForge interviews are single-speaker
dictation today. There is no diarization, no speaker embedding, no
voiceprint store, and no multi-speaker attribution anywhere in the app.
This spec is conditional in full: it applies **only if** MemoirForge ever
adds multi-speaker attribution, and it becomes actionable only then.
Filing it now records the discipline before any enrollment UI is ever
sketched, so a future implementation does not discover the
source-matching rule by shipping broken attribution first.

## 2. Behavior contract

1. **Short guided sample.** Enrollment is a single guided recording of
   a fixed short duration (upstream: 15 seconds, with a 20-second
   timeout). The UI guides the user through it: one prompt, one
   recording, a visible countdown, and a clear success/failure result.
   The sample must contain a minimum amount of valid speech (upstream:
   1.5 seconds minimum for an embedding) — a silent or near-silent
   sample is rejected with a retry prompt, never stored as a template.
2. **Other capture pauses during enrollment.** While enrollment is in
   progress, any other audio capture is paused (upstream: ambient
   capture paused for 2 minutes around enrollment). The enrollment
   sample must contain only the enrolling voice, in a quiet moment —
   not the user's voice mixed with whatever else the app was recording.
   Capture resumes automatically when enrollment finishes or is
   abandoned; the user is never left wondering whether capture is still
   off.
3. **Enrollment mic source must match capture mic source.** The
   enrollment recording uses exactly the same audio source as the
   app's normal capture. If normal capture uses the phone microphone,
   enrollment uses the phone microphone — not the voice-recognition
   source, not a Bluetooth mic, not any other route. The reason is
   physical, not bureaucratic: different sources apply different
   processing (the voice-recognition source attenuates far-field voices
   and applies noise suppression tuned for commands), and embeddings
   computed from one source do not match embeddings computed from
   another. A source mismatch produces templates that silently fail to
   match — the worst failure mode, because attribution looks like it
   works and quietly does not.
4. **Source is recorded with the template.** The template record stores
   which audio source produced it, alongside the enrollment timestamp.
   A template whose recorded source differs from the current capture
   source is treated as invalid (not merely stale) and the user is
   prompted to re-enroll. Templates are never silently used across a
   source change.
5. **Enrollment is explicit and consented.** Enrollment happens only
   when the user deliberately starts it. There is no background
   enrollment, no enrollment from incidental audio, and no template
   built from a recording the user did not know was an enrollment
   sample. Deleting a template is a first-class action, and deleting it
   removes the stored embedding — not just the label.
6. **One template per person, per source.** A person has at most one
   active template per audio source. Re-enrolling replaces the old
   template for that source; it does not accumulate templates that
   could match inconsistently.

## 3. MemoirForge mapping

- **The capture source today is MIC.** `voice/AudioVaultRecorder.kt`
  pins `MediaRecorder.AudioSource.MIC` (verified live on main
  `658bd21`, line 185). If enrollment is ever built, it enrolls with
  MIC — the same source — or it does not enroll at all. The
  voice-recognition source (`VOICE_RECOGNITION`, used by the platform
  STT leg) is explicitly the wrong source for enrollment, for the
  reason in §2.3: it attenuates far-field voices and would mismatch
  the embeddings.
- **No enrollment UI exists and none is proposed here.** There is no
  enrollment screen, no voiceprint store, and no template storage in
  MemoirForge. This spec does not design them; it constrains them for
  the day they are proposed.
- **The pause rule has a MemoirForge analogue already.** Pausing other
  capture during enrollment is the same family as the mic-yield
  discipline (P3-13): capture is a state machine with named states,
  and enrollment is a state in which other capture is suspended. The
  implementing PR should reuse the capture state machine rather than
  adding a second pause mechanism.
- **The embedding engine, if ever pursued, is not TaoSheng's.** The
  reusable pieces are the CAMP+ model (Apache-2.0) and the sherpa-onnx
  engine (Apache-2.0), not TaoSheng's FSL code (Worker G §8). Adopting
  them means a new native dependency and a Glenn-level architecture
  decision — not something this spec settles.

## 4. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use). Clean-room
  re-derivation only.
- **No multi-speaker attribution.** This spec does not propose it,
  design it, or assume it. It is conditional on a decision that has
  not been made.
- **No speaker labeling or identity claims.** Even if enrollment is
  ever built, a template match distinguishes voices within one
  recording; it never proves identity, never proves a speaker count,
  and never proves a relationship between speakers. Anonymous tags
  distinguish voices only within one recording — that limitation is
  part of the design, not a footnote.
- **No background enrollment, no incidental templates.** A template
  exists only because the user deliberately enrolled. Audio recorded
  for any other purpose is never turned into a template.
- **No always-on capture.** Enrollment pauses other capture; it is
  not a reason to capture continuously.

## 5. Acceptance criteria

(These are testable only if multi-speaker attribution is ever built;
they are recorded here so the future implementing PR inherits them.)

1. An enrollment sample shorter than the minimum valid speech is
   rejected with a retry prompt; no template is stored.
2. Other capture is paused for the whole enrollment window and resumes
   automatically afterwards — proven by a test that starts capture,
   starts enrollment, and asserts capture is suspended, then finishes
   enrollment and asserts capture resumed.
3. A template enrolled with a different audio source than current
   capture is treated as invalid and the user is prompted to re-enroll
   — proven by a test that enrolls with one source and switches the
   capture source.
4. Deleting a template removes the stored embedding, not just the
   label.
5. No code path creates a template from audio the user did not
   deliberately enroll with.

## 6. Open decisions (Glenn's call, not settled here)

- Whether MemoirForge ever adds multi-speaker attribution at all —
  the precondition for this entire spec. No decision has been made,
  and this spec does not advocate for one.
- If attribution is ever pursued: the engine (sherpa-onnx + ONNX
  Runtime vs alternatives), the model set, the enrollment UI, and the
  template storage shape.
- The guided-sample duration and the minimum valid speech (upstream
  values are 15 s / 1.5 s; MemoirForge's are build-time measurements).

## 7. Verification / claim labels

- Upstream enrollment behavior (15 s guided sample, 20 s timeout,
  ambient capture paused for 2 min during enrollment, enrollment uses
  MIC because daily capture uses MIC, `VOICE_RECOGNITION` would
  attenuate far-field voices and mismatch embeddings, 1.5 s minimum
  valid speech): **verified** live 8 Dec 2026 by Worker G (REA pass 3,
  Worker G §3, `VoiceprintRecorder.kt` / `CampPlusEmbedding.kt`).
- The MIC-source claim rests partly on a comment in upstream's
  `VoiceprintRecorder.kt:24`, with the underlying routing file
  (`RoutedRecording`) **unread** by Worker G — labeled there as
  verified-from-comment; carried here as such.
- `voice/AudioVaultRecorder.kt` pins `MediaRecorder.AudioSource.MIC`:
  **verified** live on main `658bd21` via the contents endpoint,
  9 Dec 2026 (line 185).
- "MemoirForge has no diarization, no speaker embedding, no
  voiceprint store, interviews are single-speaker dictation":
  **verified** by pass 3 (Worker G §6, §8) and consistent with the
  `voice/` and `ai/` listings read live on main `658bd21`, 9 Dec 2026.
- Everything else is **MemoirForge's own design**.
