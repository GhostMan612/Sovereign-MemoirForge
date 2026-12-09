# Evidence-anchored extraction — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** TaoSheng T-1 (0xCoach/TaoSheng, Functional Source License
v1.1, MIT Future License — **ideas-only**; REA pass 3 §6). Head read in pass 3:
`0fa45bca8d0e379965215a6a90a22fb86afb538b`, v0.8.2, 2026-12-06. The upstream
digest prompt text was **not** copied, quoted, or paraphrased line-by-line
here; the rules below are re-derived in MemoirForge's own words from the
behavior pass 3 describes. No TaoSheng code was copied or ported.
**Base verified:** main `658bd21` (9 Dec 2026).
**Decision:** none settled here — whether a free-form distillation path exists
at all, and when, is Glenn's call (D8-adjacent); see §6.

## 1. What it is

A set of evidence rules for any future step that turns interview transcript
into generated claims — scene titles, summaries, extracted follow-ups, recorded
facts. The core idea, stated once: **a generated claim is only as good as the
transcript lines it can point at.** If a claim cannot name the lines that prove
it, it is not emitted.

This is the highest-value transfer in REA pass 3 because it directly serves
scope-honesty: a memoir that cannot show its work cannot be trusted, and a
distilled scene that cites its sources can be checked against the verbatim
appendix instead of taken on faith.

Nothing in this spec changes what MemoirForge does today. The deterministic
distiller returns the transcript verbatim (see §4) — there are no generated
claims to anchor yet. These rules govern the future LLM distill path, so that
when it arrives it is honest by construction rather than audited afterwards.

## 2. The evidence base: numbered transcript lines

1. **The transcript is the only proof.** A fact is proven only by a numbered
   line of the interview transcript. Calendar data, hotwords, playback
   information, and anything the model "knows" are auxiliary: they may help
   find or frame a claim, but they never prove one on their own.
2. **Lines are numbered in recording order** and the numbering is stable for a
   session — a citation is a line number (or a short line range), not a
   paraphrase and not a timestamp.
3. **Every generated claim carries its citations.** Each title, summary point,
   extracted item, and recorded fact names the 1–3 transcript lines that
   support it. A claim with no supporting line is dropped, not emitted
   uncited.
4. **Citations are checkable.** The build keeps the cited lines alongside the
   claim (in the data model, not just in prose) so a reader — or GapRadar —
   can open the exact lines and verify them. A citation that cannot be
   resolved to a stored line is a defect, not a decoration.

## 3. Claim hygiene

1. **Keep claim kinds distinct.** A question is not a quote, a guess is not a
   plan, a condition is not a completed fact, and a wish is not a commitment.
   The distiller must not blur these into one another, and must not upgrade a
   weaker kind into a stronger one (a "maybe" never becomes a "did").
2. **Do not merge claims unless they clearly correspond.** Two lines may be
   combined into one claim only when the object, number, time, unit,
   causality, and agent clearly match. When in doubt, keep them separate —
   over-merging invents connections the speaker never made.
3. **No invention by completion.** The distiller fills no gaps. If the
   transcript does not say it, the output does not say it either — it says
   nothing, or it records the gap as an open loop.

## 4. Two standards: strict for follow-ups, looser for records

Not every extracted item deserves the same bar. The spec sets two:

1. **Strict — follow-ups (action items, to-dos, promises).** Only
   uncompleted, owner-responsible follow-ups are extracted. Proposals,
   conditions, wishes, and questions do not count. **When unsure, do not
   extract.** A missed follow-up is a smaller failure than an invented
   obligation the user never agreed to.
2. **Looser — record items (inspirations, key information, decisions,
   knowledge).** An original-quote basis suffices: if the speaker said
   something worth keeping, in their own words, it may be recorded even when
   it is not a crisp fact. The looser bar still requires a citation (§2.3) —
   "looser" means the claim may be interpretive, not that it may be
   unsupported.

Completing an existing follow-up requires an explicit completion in the
transcript — a later line saying it was done. Silence is not completion.

## 5. Speaker rules

MemoirForge interviews are single-speaker dictation today, so these rules are
written for the future multi-speaker case and for any transcript that ever
carries more than one voice:

1. **Anonymous voice tags distinguish voices only within one recording.**
   They never prove identity, never prove how many people were present, and
   never prove a relationship between two voices.
2. **Never label a voice as "the other party"** or assign it a role the
   transcript does not establish. The owner may be among the unrecognized
   voices.
3. **Unnamed people stay unnamed.** Write them as neutral references ("someone",
   "another voice"), never as a numbered speaker identity that implies a
   stable person across recordings.

## 6. Mapping to MemoirForge's real surfaces (verified live, main `658bd21`)

- **Deterministic interviewer** (`ai/DeterministicInterviewerEngine.kt:83-96`):
  `distillScene(rawUtterances, voicePreservationBias)` returns
  `DistilledSceneDraft(suggestedTitle = first line, truncated to 64 chars,
  polishedMarkdown = raw, flaggedCrutchWords = …, extractedOpenLoops =
  emptyList())`. It generates no claims at all — the polished text *is* the
  verbatim transcript. These rules therefore do not constrain the deterministic
  fallback; they constrain what may replace or extend it.
- **Grammar-constrained LLM** (`ai/LlamaCppMemoirEngine.kt:239-256`):
  `distillScene` runs a native distillation over the deterministic baseline.
  The grammar is the enforcement point for §2–§4: a future grammar/schema
  revision can require a citation field on every generated item and reject
  items without one. Grammar-constrained generation means the model cannot
  emit an uncited claim if the grammar forbids it — the rules become
  structural, not a prompt plea. (The grammar revision itself is future work,
  not this spec.)
- **Distill path** (`ai/MemoirLlmEngine.kt` — `distillScene` contract, both
  engines): the distilled scene's data model gains a citations field per
  claim when the LLM path is built. The deterministic fallback fills it with
  the source utterance ids it already has (the verbatim lines), so both paths
  produce auditable output in the same shape.
- **GapRadar contradiction detection** (`editor/GapRadar.kt:16-36`):
  `GapRadarBuilder.build` already detects year/age conflicts across
  utterances (`TimelineConflict`, surfaced to the interviewer as
  `FlagContradiction` / "Which year is right?" probes). Anchored claims feed
  it directly: a distilled claim that cites its lines lets GapRadar point at
  the exact conflicting lines instead of a bare "year mismatch"; conversely a
  claim with no citation cannot enter GapRadar's evidence set at all. The
  verbatim appendix (P6 rule 8 — `BlockQuote` + `sourceUtteranceIds`) is the
  final audit surface the citations resolve against.

## 7. What is NOT taken

- **The upstream digest prompt, verbatim or in substance.** Copyrighted text
  under FSL; this spec re-derives equivalent rules in MemoirForge's own words.
- **Any remote/cloud LLM leg.** MemoirForge is no-`INTERNET` by design; the
  upstream extraction runs on cloud providers by default. The on-device
  equivalent is the local Qwen model via llama.cpp — and the upstream workload
  (hundreds of transcript lines per batch, thousands of output tokens) far
  exceeds what a 0.8B on-device model can do reliably. **Assumed, untested:**
  the prompt and batching would need radical simplification for on-device use,
  and that simplification is not designed here.
- **Upstream batching/sessionization constants.** The 10-minute-gap
  sessionization and batch-size shapes are tuned for lifelog cadence and a
  cloud model; retune for interview cadence and the on-device model, do not
  copy them.
- **Always-on ambient capture.** MemoirForge is session-based interviewing,
  not lifelogging. Continuous capture needs Glenn's explicit product decision
  plus a consent design; nothing here assumes it.

## 8. Acceptance criteria

1. Any future LLM `distillScene` output carries a citation (transcript line
   numbers) on every generated claim; an item without a resolvable citation
   is rejected by the grammar/schema, not emitted.
2. Follow-up extraction follows the strict standard (§4.1): a test transcript
   containing a proposal, a condition, a wish, and a question yields zero
   extracted follow-ups; the same transcript with one genuine uncompleted
   commitment yields exactly that one.
3. Record extraction follows the looser standard (§4.2): an interpretive
   record item is kept when it cites its lines, dropped when it does not.
4. Claim-kind separation (§3.1): a test transcript with a guess phrased as a
   fact is recorded as a guess or dropped, never upgraded to a fact.
5. GapRadar can resolve a cited claim to its source lines: a distilled claim
   citing lines that contradict an earlier claim surfaces the same
   `TimelineConflict` the raw utterances would have produced.
6. The deterministic fallback is unchanged by this spec: verbatim passthrough,
   no generated claims, `extractedOpenLoops` empty.
7. Existing tests stay green.

## 9. Decisions owed (Glenn's call, not settled here)

- Whether and when a free-form LLM distill path exists at all (D8-adjacent).
- The citation-count cap and sessionization constants, retuned for interview
  cadence rather than copied from the upstream.
- Whether cited claims are shown to the user inline in the manuscript view or
  kept as audit metadata only.
