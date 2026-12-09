# EPUB read-aloud (TTS) — clean-room behavioral spec

**Status:** SPEC ONLY. No code in this PR implements any of it.
**Source pattern:** Librera TTS read-aloud pattern (REA pass 3 §5, Worker F
§4; foobnix/LibreraReader, GPL-3.0-or-later — **ideas-only**). Head read in
pass 3: `e4431a7f7457005404709f64463a0035e47dc3b6`, 2026-12-04. Evidence is
**file-name only**: a full `com/foobnix/tts/` package exists upstream
(`TTSEngine`, `TTSService`, `TTSActivity`, `TTSControlsView`, `TTSRecorder`,
`TTSNotification`, `ReadingHighlight`, `StreamPlaylist`, plus
`app/src/main/assets/dict/TTS_Librera_Rules.txt`). No Librera TTS code was
read, copied, or ported; the exact upstream behaviour is untested.
**TTS quality and voices were NOT evaluated in pass 3 — say so plainly:**
nothing here claims anything about how good the voices sound, which voices
are available, or how natural the speech is. That evaluation is owed before
any build decision.
**Base verified:** main `658bd21` (9 Dec 2026).
**Decision:** none settled here — whether read-aloud exists at all, and which
voices/quality bar it must meet, is Glenn's call; see §5.

## 1. What it is

On-device read-aloud over the book's text, with word-level highlight that
follows the spoken word. Feasible in-app via Android `TextToSpeech` over the
AST text — **no engine dependency needed**. The phone already has a speech
synthesizer; the feature is wiring, not a new engine.

Librera is the only one of the three pass-3 reader projects that answers TTS
at all (KOReader's tree has zero `tts|speech` paths). That single data point
is the whole upstream claim: read-aloud over EPUB text with word-level
highlight is feasible in-app via platform TTS. Everything below is
MemoirForge's own design on top of that feasibility point.

## 2. Text source: the Manuscript AST (P6)

The text read aloud comes from the canonical AST, never from the emitted
files:

- `Paragraph` blocks contribute their `TextRun.text` runs in order
  (`doc-publishing-p6-canonical-ast.md`: `DocBlock` / `Paragraph` /
  `TextRun(text, bold, italic, code)`).
- `ChapterHeading` titles are spoken as headings; `BlockQuote.text` is spoken
  as quoted speech (the verbatim appendix quotes, with their original
  newlines, are readable text — the reader decides whether the appendix is
  included; see §5).
- `SceneBreak` is a pause, not spoken text.

Reading from the AST — rather than from the emitted `chNN.xhtml` — follows
the P6/R-12 contract in the other direction: exporters consume the AST, and
the reader consumes the AST too. The EPUB files are an export artefact, not a
data source; parsing them back to speak them would reintroduce the string
the AST exists to replace.

## 3. Behaviour contract

1. **On-device only.** Android `TextToSpeech` with the device's installed
   voices. No network, no cloud TTS, no `INTERNET` permission — the
   no-`INTERNET` invariant is untouched.
2. **Word-level highlight.** The spoken word is highlighted in the rendered
   text as it is spoken (utterance progress callbacks map spoken word ranges
   back to the rendered text spans). The highlight follows the voice; it is
   not a static selection.
3. **Controls:** play/pause from the current position, stop, and rate
   selection. Pitch and voice selection are platform defaults unless Glenn
   asks for more (§5).
4. **Position survives interruption.** Pausing, a phone call, or leaving the
   screen resumes from the last spoken word, not from the chapter start.
5. **The orb's own TTS is never transcribed.** Read-aloud speech is playback,
   not user speech; the existing onset-gate / barge-in discipline keeps it
   out of the transcript. (TaoSheng's fail-open "record rather than stay
   silent" default is explicitly not imported here.)
6. **Single-speaker dictation today.** MemoirForge interviews are
   single-speaker; no multi-speaker attribution is designed here. If
   multi-speaker attribution ever lands, the read-aloud voice assignment is a
   separate design, not an extension of this one.

## 4. What is NOT taken

- **No Librera TTS code.** File-name evidence only; the upstream
  implementation was not read and nothing was ported.
- **No engine dependency.** No MuPDF, no EBookDroid, no vendored TTS engine.
  Librera's native engines are AGPL/GPL and, in any case, unnecessary for
  this feature.
- **No GGUF-TTS integration.** Nothing here scopes a local-model TTS voice;
  that remains unscoped.
- **No offline/neural TTS quality claim.** Quality and voices were not
  evaluated in pass 3 (see header). Platform TTS quality is whatever the
  device ships; if Glenn wants a quality bar, that evaluation is a separate
  step before build.

## 5. Acceptance criteria

1. Read-aloud speaks the golden-fixture manuscript from the AST (chapter
   headings, paragraphs, block quotes) with no new dependency and no network
   access; a network-isolated test run passes.
2. Word-level highlight tracks the spoken word through a chapter; pausing and
   resuming continues from the last spoken word.
3. The verbatim appendix is either included or excluded per an explicit
   setting — never silently either way (the setting's default is Glenn's
   call, §6).
4. Read-aloud speech is never transcribed into the interview transcript
   (onset-gate regression test).
5. Existing tests stay green.

## 6. Decisions owed (Glenn's call, not settled here)

- Whether read-aloud exists at all.
- TTS quality/voice evaluation: which device voices are acceptable, and
  whether a quality bar gates the feature.
- Whether the verbatim appendix is read aloud by default.
- Whether rate/pitch/voice selection beyond platform defaults is in scope.
