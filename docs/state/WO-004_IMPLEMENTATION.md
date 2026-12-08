# WO-004 — Manuscript Workbench, Living Timeline & Cast Dossier, Pseudonym Export, Lexical Polish & UX Restraint

Phase 4 turns the private vault into a writing desk. The original words and audio stay immutable;
everything new — chapters, polished scenes, cast notes, radar findings, and exports — is a separate,
reversible layer on top of them. The WO-003 native engine, 16 KB ELF alignment, compact hardware
limits, and read-only lexical reference are untouched.

## What shipped

### Manuscript workbench (`ui/ManuscriptScreen.kt`)

New top-level destination between Vault and Settings, with four sub-tabs:

- **Chapters** — create a chapter (title, era label, summary), reorder chapters with Move up/down
  (transactional renumbering in `MemoirDatabase.moveChapter`), and edit chapter fields inline via
  dialog. Scenes are grouped under their chapter (plus an Unbound section). Each scene shows its
  polished Markdown, era years, and its linked immutable utterances with tap-to-play original
  `.m4a` audio. Editing a scene opens the polish dialog (below) where title, chapter assignment,
  era year range (`era_year_start`..`era_year_end`), polished prose, and linked sources can change;
  the source utterances themselves are never editable. A Create-scene dialog builds a new polished
  scene from selected user utterances.
- **Cast** — every `PERSON` / `PLACE` / `EVENT` entity with mention counts derived from
  `entity_mentions`, recent mentions with year/age, and an edit dialog for `pseudonym`,
  `relationship`, and `notes_md` (`MemoirDatabase.updateEntity`). Real names remain in the private
  vault; pseudonyms only take effect where the user chooses them (notably export).
- **Radar** — contradictory mentions surfaced by `GapRadarBuilder` and unresolved `open_loops`
  ordered by priority, then creation, then id. Each conflict card shows both source utterances
  with **Jump to utterance** (highlights and scrolls to the source in Chapters) and audio playback.
  Each open loop has **Grill Me On This**, which switches to the Orb with that exact question
  seeded as the draft.
- **Export** — scope (full memoir or one chapter), pseudonym toggle, verbatim appendix toggle, and
  metadata footer toggle, written through Android's Storage Access Framework
  (`ActivityResultContracts.CreateDocument("text/markdown")`).

Clean empty states cover first-run use on every tab: no chapters/cast/conflicts/loops prompts guide
the user to the Orb or Vault instead of showing broken controls.

### Lexical prose coach (`editor/ProseCoachAnalyzer.kt`)

Deterministic and offline. `LexicalRefDatabase.proseLexicon()` loads crutch words, sensory-verb
lexemes, and the synonym map from the read-only `lexical_seed.db` (`PRAGMA query_only = ON`) into
`StudioState.proseLexicon`. The analyzer finds `VAGUE_ANCHOR`, `ABSTRACT_SUMMARY`, `HEDGE`, and
`WEAK_VERB` phrases with whole-word, case-insensitive matching, longest match wins on overlap, and
returns source spans plus suggestions:

- synonym replacements from the lexicon's `synonyms` table where the phrase contains a lexeme;
- sensory-verb alternatives ordered sight → sound → touch → taste → smell;
- a single “Cut hedge” suggestion for hedges.

Suggestions are applied only on explicit tap in the scene editor, and `applySuggestion` revalidates
that the hit still matches the draft before replacing anything. Nothing is auto-rewritten; the
author's wording stands until they tap.

### Proust prompt deck (`ui/OrbScreen.kt`)

While the orb is `IDLE`, a prompt card shows one era/sense-filtered prompt from `proust_prompts`
with era and sense filter chips, an “Another prompt” cycler, and “Use as starter”, which seeds the
memory draft. Prompts load into `StudioState.proustPrompts` at startup from the same read-only
lexical database.

### Pseudonym vault exporter (`editor/MemoirExporter.kt`)

`MemoirExporter.export` renders ordered chapters (`order_index`, then id), their scenes sorted by
era year then title, an optional verbatim appendix grouped by scene, and an optional metadata
footer with export timestamp (UTC), confidence tags present across included sources
(`VERIFIED` / `FUZZY` / `LORE`), era range, and pseudonym state.

`PseudonymSubstitutor` performs deterministic substitution across titles, summaries, scenes, and
the appendix:

- longest real names first, so `"John Doe"` is replaced before `"John"`;
- whole-name boundaries (lookbehind/lookahead reject adjacent letters/digits), so `JohnDoe` is safe;
- case preserved: `JOHN DOE` → upper-case pseudonym, `john doe` → lower-case, `John` → title-case;
- entities with a blank pseudonym never replace anything.

Export is a pure read of a `VaultSnapshot`; `memoir.db` is not mutated and utterances keep their
original wording and confidence tags.

### UX restraint and navigation

- The Orb keeps only the engine badge, orb, voice status, interview controls, memory draft, reply,
  read-aloud action, craft notes, and live transcript. The last-turn route line, FTS recall list,
  sensory-verb shelf, hands-free switch, echo-mode chips, and offline-speech setup moved out;
  the orphaned `StudioState.recall` field was removed with them.
- Settings gained an **Interview & readback** card holding the hands-free switch, echo-mode
  selector, and offline speech setup, above the existing resident-engine diagnostics card.
- Subtle haptics (`LocalHapticFeedback`, `TextHandleMove`) fire on transitions into `LISTENING`,
  `SPEAKING`, and `DISTILL`.
- Deep links are verified for every top-level destination: `memoirforge://orb`, `://vault`,
  `://manuscript`, `://settings` (with `://persona` kept as a legacy alias). Each host has its own
  intent filter in the manifest.
- Empty states were checked on device for Orb (prompt deck + starter text), Vault, all four
  Manuscript tabs, and Settings.

## Data-layer additions

- `MemoirDatabase.moveChapter` — transactional one-step reorder with renumbering.
- `MemoirDatabase.updateEntity` — pseudonym/relationship/notes update by id.
- `MemoirDatabase.mentionViews` — entity mentions joined to utterance text/audio for the dossier
  and radar; included in `VaultSnapshot.mentions`.
- `LexicalRefDatabase.proseLexicon` — crutches + sensory verbs + synonym map in one read-only load.
- `MemoirStudio` — `createChapter`, `updateChapter`, `moveChapter`, `createScene`, `saveScene`,
  `updateEntity`, and `writeExport` operations; startup now loads `proseLexicon` and
  `proustPrompts` instead of the old single prompt/sensory shelf state.

## Tests

`testDebugUnitTest`: **26 suites / 194 tests / 0 failures / 0 errors / 0 skipped** (177 WO-003 tests
retained, 17 new):

- `ProseCoachAnalyzerTest` (7) — all four crutch categories with spans, word boundaries,
  sensory-verb and synonym suggestions, hedge cut only on tap, stale-hit rejection, and
  read-only isolation (seed SHA-256 and memoir snapshot unchanged after analysis).
- `MemoirExporterTest` (5) — ordered Markdown structure with metadata footer, longest-match
  case-preserving pseudonym substitution, pseudonym coverage of title/scene/appendix with zero
  vault mutation, selected-chapter scoping, blank-pseudonym safety.
- `GapAndContradictionRadarTest` (5) — event year-pair conflicts, person implied-birth-year
  conflicts, places exempt, year/age-only mentions ignored, open-loop ordering with resolved
  loops excluded.
- `DeepLinkDestinationTest` updated for `manuscript` and `settings`/`persona` → `Settings`.

## Build and device gates — 2026-12-04

Run from the repository root (all caches pinned to D: by the script):

```powershell
.\scripts\wo003-build.ps1 -Tasks @('testDebugUnitTest','assembleDebug','lintDebug') -Root 'D:\MemoirForge-WO004'
.\scripts\wo003-verify-elf.ps1 -Root 'D:\MemoirForge-WO004' -Apk 'D:\MemoirForge-WO004\build\app\outputs\apk\debug\app-debug.apk'
.\scripts\wo004-device-smoke.ps1
```

- `assembleDebug`: **passed**. APK `19,542,119` bytes, SHA-256
  `1f4cb3e1c7b27a038e6228025e338ead85a21c0f82f42fbd1c69cd8ceb168f75`.
- `lintDebug`: **0 errors**, 11 warnings (`GradleDependency` 7, `UsableSpace` 2, `OldTargetApi` 1,
  `ChromeOsAbiSupport` 1). The WO-004 manifest split removed the five
  `IntentFilterUniqueDataAttributes` warnings WO-003 carried.
- 16 KB ELF: all 8 packaged arm64 libraries report `0x4000`; `zipalign -P 16` passes.
- Installed on **moto g - 2025** (`ZT4222BMWN`, Android 16 / API 36) with
  `adb -s ZT4222BMWN install -r`; installed `base.apk` SHA-256 matches the build. (A second device
  was attached during QA; every command stayed pinned to the Moto G serial.)

### Screenshots (`docs/qa/wo-004/`)

- `orb.png` — idle orb, engine badge, Proust prompt deck, interview style.
- `vault.png` — private vault with sessions/original turns (pre-existing synthetic smoke
  utterances from earlier device QA; no personal memoir content).
- `manuscript.png` — workbench Chapters tab with the new-chapter form and clean empty state.
- `manuscript-cast.png`, `manuscript-radar.png`, `manuscript-export.png` — the remaining tabs.
- `settings.png` — Interview & readback card above resident-engine diagnostics.
- Companion `*.xml` hierarchies, `device-smoke.json`, `logcat.txt`, and `crash-logcat.txt`.

Visual audit: no overlapping elements on any captured screen; horizontal chip rows scroll by design;
empty states render as guidance text rather than dead controls.

### Log checks

- Crash buffer: **empty**.
- App-process logcat (filtered to the MemoirForge pid since launch): **0** fatal crashes, **0**
  linker errors, **0** SQLite exceptions. The only `E` lines are OEM graphics-hook notices
  (`QT`) present since WO-002 and unrelated to the app.

## Boundaries respected

- WO-003 native JNI, CMake llama pin, 16 KB linker flags, `HardwareGate` compact limits, model
  import, KV-prefix cache, and benchmark harness are unchanged.
- `lexical_seed.db` remains read-only; `utterances.verbatim_text` is never mutated by polishing,
  radar, or export.
- No cloud sync, network calls, bundled GGUF, or placeholder media. The only file writes are the
  user-chosen SAF export destination.
