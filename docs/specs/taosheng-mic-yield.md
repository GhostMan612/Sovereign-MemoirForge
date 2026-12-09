# Mic-yield discipline — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-6 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **source-available, IDEAS-ONLY**; no TaoSheng code
was copied or ported here, and no TaoSheng text is quoted; only the behavior
described in REA pass 3 §6 / Worker G §1 is specified, in MemoirForge's own
words). **Upstream read live 8 Dec 2026:** head
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06.
**Decision:** none settled here — the orb-capture application of this
discipline is a robustness improvement to existing capture, not a product
decision; the fail-open caveat (§4) is a hard boundary, not a choice.

## 1. What it is

A rule for what capture does when the microphone is taken away or the
audio environment becomes unknown: **finish the current segment cleanly,
then stop — and resume fresh when the mic comes back.** Never truncate a
segment mid-word, never hold a half-finished segment open while waiting,
and never stay silent forever because the state is unclear.

Upstream's version has two halves. The mic-loss half: when another app
takes the mic, the current segment is finished cleanly (finalized and
published like any completed segment), the capture enters a "mic busy"
state, and recording resumes fresh — a new segment — when the mic is
free again. The unknown-playback half: when the phone is playing audio
through its speaker and the playback state cannot be determined, the
capture records anyway rather than staying silent — upstream's stated
rationale being that recording unwanted audio is better than losing the
microphone entirely.

Only the first half transfers cleanly to MemoirForge. The second half
transfers **with the caveat in §4**, which in MemoirForge's case reverses
its conclusion.

## 2. Behavior contract

1. **Mic loss finishes the current segment cleanly.** When the mic
   becomes unavailable (another app takes it, a route change fails, the
   audio session is interrupted), the recorder finalizes the segment in
   progress — flushes the encoder, publishes the segment through the
   normal atomic path (P3-12), and records the segment as complete —
   before yielding. A yielded segment is indistinguishable from a
   normally finished one: same format, same metadata, same durability.
2. **Resume is fresh, never a continuation.** When the mic becomes
   available again, capture resumes as a *new* segment (new segment
   boundary, new timestamps), not by appending to the yielded one. The
   gap between the yielded segment and the resumed segment is recorded
   as a gap, not papered over — the transcript timeline must show that
   audio is missing there.
3. **Yield is a state, not a crash.** Mic-busy is a named, recoverable
   capture state. It is logged, surfaced to the user (the orb / session
   UI shows capture is paused because the mic is busy), and it never
   reports an error. The session itself is not failed by a mic yield.
4. **Repeated mic loss backs off and notifies once.** If the mic is
   repeatedly taken and returned in a short window, the capture backs
   off (does not thrash between yield and resume) and notifies the user
   once, not once per cycle. The exact backoff is an implementer call;
   the requirement is that a mic fight does not produce a notification
   storm or a segment storm.
5. **Unknown playback state: fail-open — except where §4 forbids it.**
   When the capture cannot determine whether audio is playing through
   the speaker, the default is to record rather than stay silent, so a
   transient unknown does not permanently mute the session. This is
   the upstream rule, and it applies to MemoirForge's *interview*
   capture — with the orb-TTS exception in §4, which takes precedence.

## 3. MemoirForge mapping

- **Transfers to orb capture robustness.** The voice orb is the
  component that holds the mic during interviews
  (`voice/VoiceOrbController.kt`, `voice/VoiceOrbContract.kt`). Today
  the orb's capture path has no specified mic-yield behavior: what
  happens to the in-progress segment when the mic is lost is
  unspecified. This spec gives it a rule — finish cleanly, resume
  fresh — that the orb controller can implement without changing the
  interview flow.
- **The gap is part of the record.** A mic yield creates a hole in the
  interview audio. That hole must be visible in the session timeline
  (a gap marker with start/end), because the distill path
  (`ai/distillScene`) works from utterances and must not hallucinate
  continuity across a gap it cannot see. How the gap is rendered in
  the UI is an implementer call; that it is recorded is not.
- **The onset gate is the neighbor, not the replacement.** MemoirForge
  already has an onset / RMS gate (`voice/OnsetRmsGate.kt`) and
  barge-in handling for the orb. Mic-yield is a different layer: the
  onset gate decides *whether audio is speech*; mic-yield decides
  *what happens to the segment when the mic itself goes away*. The two
  must agree on segment boundaries — a yielded segment's end is a
  segment boundary for both.
- **The recorder already has a partial-finish shape.** The `VoiceRecorder`
  interface (`voice/AudioVaultRecorder.kt`) defines `finishInterrupted()`
  — stop an in-progress recording without deleting it, returning the
  partial clip when it holds audio. Mic-yield should be built on that
  shape: yield calls the interrupted-finish path, so the yielded segment
  goes through the same "partial but valid" handling as any other
  interruption.

## 4. The orb-TTS caveat — a hard boundary

**The orb's own TTS must never be transcribed as user speech.**

Upstream's fail-open rule ("record rather than stay silent") exists
because upstream's worst case is losing the user's voice. MemoirForge's
orb inverts the problem: the orb *speaks* via TTS during interviews,
and its own voice is in the mic feed. If the capture fails open while
the orb is speaking, the orb's questions and prompts are transcribed
as if the user said them — polluting the transcript with the app's own
words, which then flow into scenes and prose as false memories.

Therefore, in MemoirForge:

1. **Fail-open never applies while the orb is speaking.** When the orb's
   TTS is active (or its state is unknown *while a TTS turn is in
   progress*), the capture must not fail open. Silence — or, better,
   exclusion of the TTS window from the transcript — is correct, and
   recording the orb's voice as user speech is a defect.
2. **The TTS window is excluded at the segment layer.** The same
   mechanism that tracks playback/speaker ranges inside segments
   upstream (so media audio can be excluded at digest) has a MemoirForge
   analogue: the orb's TTS ranges must be tracked inside segments so
   they can be excluded from transcription. The exact mechanism is the
   implementing PR's call; the requirement is that TTS audio never
   reaches the transcript as user utterances.
3. **This caveat outranks §2.5.** Where the fail-open rule and the
   TTS-exclusion rule conflict, TTS exclusion wins. A session that
   stays silent while the orb speaks is correct; a session that
   transcribes the orb is not.

## 5. What is NOT taken / boundaries

- **No TaoSheng code, ever** (FSL bars competitive use). Clean-room
  re-derivation only.
- **No upstream playback-pause logic as-is.** Upstream pauses recording
  while the phone plays media aloud; MemoirForge's orb *is* the audio
  source during interviews — the problem is inverted (exclude own TTS,
  already handled by the onset gate / barge-in), and the upstream shape
  does not transfer directly.
- **No automatic mic re-acquisition fight.** If another app holds the
  mic, MemoirForge waits. It does not attempt to reclaim the mic, does
  not raise priority, and does not prompt the user to close the other
  app.
- **No always-on capture.** Mic-yield is a rule for sessions MemoirForge
  already runs, not a reason to capture continuously.

## 6. Acceptance criteria

1. Simulating mic loss mid-segment yields a finalized, playable
   segment (same format and metadata as a normal finish) and a named
   mic-busy state — never a truncated file, never an error.
2. Resuming after a yield starts a new segment; the gap between the
   yielded segment and the new one is recorded in the session
   timeline.
3. The orb / session UI shows "mic busy" during a yield and clears it
   on resume.
4. A test proves the TTS caveat: audio that is the orb's own TTS is
   never emitted as a user utterance, including in the fail-open path
   (a TTS window during an unknown-playback-state interval is excluded,
   not transcribed).
5. Repeated mic loss in a short window produces one notification, not
   one per cycle, and does not produce a storm of tiny segments.
6. A yield never fails the session and never deletes audio.

## 7. Open decisions (Glenn's call, not settled here)

- None product-level. The build-time calls are the backoff values for
  repeated mic loss and the exact TTS-exclusion mechanism — both
  implementer calls, recorded in the implementing PR.

## 8. Verification / claim labels

- Upstream mic-yield behavior (finish segment cleanly on mic loss,
  `MicBusy` state, resume fresh; fail-open on unknown playback state
  after 3 s): **verified** live 8 Dec 2026 by Worker G (REA pass 3,
  Worker G §1).
- "The orb's own TTS must never be transcribed": **verified** as a
  MemoirForge requirement by pass 3 (Worker G §5.2, §6, §7.7 — the
  orb speaks via TTS during interviews and the problem is inverted
  from upstream's media-playback case).
- `voice/AudioVaultRecorder.kt` defines `finishInterrupted()` and the
  `VoiceRecorder` interface: **verified** live on main `658bd21` via
  the contents endpoint, 9 Dec 2026 (lines 1–60 read).
- `voice/VoiceOrbController.kt` and `voice/VoiceOrbContract.kt` exist:
  **verified** live from the `voice/` directory listing on main
  `658bd21`, 9 Dec 2026 (internals not re-read for this spec).
- Everything else is **MemoirForge's own design**.
