# Track 4 — Test / CI Golden Fixtures
## GhostMan612/Sovereign-MemoirForge — Multimedia / MediaStore / FFmpeg / Whisper lens

- **Date:** 5 Dec 2026
- **Repo / base:** `GhostMan612/Sovereign-MemoirForge`, main `feea689610ecf6184dfb808412d814c6e8e8ea64`
  ("fix(wo-006): close deep-audit P2/P3 findings"), verified live via GitHub by the parent.
- **Worktree:** `~/workspace/sovereign-memoirforge-audit-wt-2` (HEAD `feea689`, clean). The local clone at
  `~/workspace/repos/Sovereign-MemoirForge` was not touched.
- **Lens:** Handbook notes `~/workspace/research_notes/multimedia-mediastore-ffmpeg-whisper-master-handbook-notes.md`
  (387 lines) — Pack 9 (Golden Fixtures & CI) plus Pack 10 blueprints 3 (Cancellable Whisper JNI + Mutex Guard)
  and 4 (Synthetic Golden Media CI Suite) as test shapes.
- **Method:** Read-only. No commits, pushes, branches, PRs, or merges. No file in the repo or its clone was
  modified. **The test suite was not run** — no Android SDK on this VM and running tests is out of scope for
  this track. All counts below are grep-counts of `@Test` annotations and file reads; pass/fail status is
  therefore **unverified from this track** and rests on the WO-006 remediation doc's claim of
  "26 suites / 211 tests / 0 failures".
- **Prior audit:** `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  (base `d73a788`). Its findings R-01–R-26 are **not re-filed** here. Cross-references to R-16 (no golden
  manuscript fixture), R-17 (pseudonym non-leakage partial), R-18 (no `integrity_check`/SHA-256 manifest for
  the seed DB), R-24 (determinism never golden-compared), R-25 (ETL has no test suite) appear only where the
  voice/audio paths add a genuinely new angle; §6 records that each still holds at `feea689` without a new
  track ID.

## Verdict for this track: NOT RECONCILED — no green light

The 211-test claim reconciles exactly (see §1), all six WO-006 regression tests exist and five of them
genuinely pin what they claim — but the test suite has a structural hole precisely where this lens looks:
**the real voice/audio implementations have zero tests**. The onset monitor's RMS gate, the real STT/TTS
engines, the AAC→PCM decoder, and the audio player are all unexercised; the controller tests around them
run against hand-written fakes. The Pack 9 `<500 ms` abort SLA is asserted nowhere, the WO-006 epoch
wiring is pinned by exactly one behavioral assertion (the fake's own enforcement would break zero tests
if deleted), the busy-orb hint test pins a pure function and not the wiring that delivers the hint, and
the export write path — the subject of prior-audit majors R-04/R-06 — still has no test at all, including
no fake-`ContentResolver` mid-copy fault test. Five majors, four minors.

## Finding counts (this track)

| Severity | Count |
|---|---|
| Blocker | 0 |
| Major | 5 (T-01–T-05) |
| Minor | 4 (T-06–T-09) |
| **Total** | **9** |

---

## 1. Test-tree inventory (grep-count, suite not run)

25 test files + 1 helper (`TestVault.kt`, 0 `@Test`), 26 suites, **187 `@Test` annotations**.

| Test file | `@Test` |
|---|---|
| `ai/DeterministicInterviewerEngineTest.kt` | 12 |
| `ai/InterviewGrammarTest.kt` | 3 |
| `ai/InterviewerActionParserTest.kt` | 4 |
| `ai/LlamaCppMemoirEngineTest.kt` | 9 |
| `ai/ModelStorageManagerTest.kt` | 5 |
| `ai/TokenBudgetTrimmerTest.kt` | 5 |
| `core/DeepLinkDestinationTest.kt` | 3 |
| `core/HardwareGateTest.kt` | 4 |
| `core/MemoirStudioTest.kt` | 14 |
| `core/ProjectContractTest.kt` | 8 |
| `data/LexicalRefDatabaseTest.kt` | 6 |
| `data/MemoirDatabaseTest.kt` | 20 |
| `editor/GapAndContradictionRadarTest.kt` | 6 |
| `editor/MemoirExporterTest.kt` | 6 |
| `editor/ProseCoachAnalyzerTest.kt` | 8 |
| `persona/PersonaStoreTest.kt` | 9 |
| `voice/AudioVaultRecorderTest.kt` | 12 |
| `voice/AudioVaultRecoveryTest.kt` | 5 |
| `voice/InterviewerActionJsonTest.kt` | 3 |
| `voice/OrbStateMachineTest.kt` | 4 * |
| `voice/RecognitionLanguageTest.kt` | 2 |
| `voice/SegmentedTranscriptTest.kt` | 3 |
| `voice/StudioVoiceTurnStoreTest.kt` | 4 |
| `voice/VoiceOrbControllerTest.kt` | 26 |
| `voice/VoicePauseDetectorTest.kt` | 6 |
| **Total annotations** | **187** |

\* `OrbStateMachineTest.kt` holds two classes: `OrbStateMachineTest` (3 `@Test`) and the
`@RunWith(Parameterized::class)` `OrbTransitionTest` (1 `@Test` method,
`transitionMatchesSequentialContract`, expanded over 5 `OrbState` × 5 `OrbState` = **25 cases**,
`OrbStateMachineTest.kt:12-56`). Executed-test arithmetic: 187 − 1 + 25 = **211**, and 25 files +
the extra parameterized class = **26 suites**. The WO-006 remediation doc's "26 suites / 211 tests /
0 failures" (`docs/WO-006_REMEDIATION.md`) reconciles exactly against the tree at `feea689` — the
apparent 187-vs-211 gap is the parameterized expansion, not a miscount. (Pass/fail itself is
unverified from this VM; see Method.)

No `src/test/resources` directory exists; no test fixtures, golden files, or media files anywhere in
the test tree. Test dependencies (`android/app/build.gradle.kts:74-77`) are JUnit 4.13.2,
`kotlinx-coroutines-test:1.9.0`, `sqlite-jdbc:3.46.1.3`, `org.json:json:20240303` — **no Robolectric,
no AndroidX Test, no `androidTest` source set at all**. Anything touching `android.*` APIs can only
be tested on-device or via a hand-written fake; there is no middle ground in this tree.

### Coverage map by area

| Area | Tests | Verdict |
|---|---|---|
| Voice orb controller (fakes) | `VoiceOrbControllerTest` — 26 | Covered, incl. timeouts/error paths (see §5) |
| Orb state machine | `OrbStateMachineTest` — 3 + 25 parameterized cases | Covered |
| Voice pause detector (amplitude gate) | `VoicePauseDetectorTest` — 6 | Covered, incl. boundaries |
| **Voice onset monitor (RMS gate)** | **0** | **ZERO — T-02** |
| **Real STT engine (`AndroidVoiceSttEngine`)** | **0** | **ZERO — T-03** |
| **Real TTS engine (`AndroidVoiceTtsEngine`)** | **0** | **ZERO — T-03** |
| **AAC→PCM decoder (`AacPcmDecoder`)** | **0** | **ZERO — T-03** |
| **Audio player (`AudioVaultPlayer`)** | **0** | **ZERO — T-03** |
| Audio vault recorder / recovery | 12 + 5 | Covered |
| Segmented transcript / turn store / action JSON / recognition language | 3 + 4 + 3 + 2 | Covered |
| GGUF engine / cancel epoch | `LlamaCppMemoirEngineTest` — 9 + `ProjectContractTest.nativeCancellationEpochIsAdoptedBeforeSetup` | Covered thinly — T-05 |
| Model storage (SHA-256 install gate) | `ModelStorageManagerTest` — 5 | Covered |
| Deterministic engine / grammar / parser / token budget | 12 + 3 + 4 + 5 | Covered |
| Persona store | 9 | Covered |
| Database (vault + lexical) | 20 + 6 | Covered |
| Export renderer (`MemoirExporter`) | 6 | Covered as renderer only; write path 0 — T-04 |
| **Export write path (`writeExport` / SAF stream)** | **0** | **ZERO — T-04** |
| **ViewModel / all Compose screens / `MainActivity`** | **0** (no `ui/` test dir) | **ZERO — T-04, T-06** |
| ETL (`etl/build_seed_db.py`) | 0 (R-25 filed; still holds — §6) | ZERO (already filed) |
| Hardware gate / memory pressure / deep links | 4 + contract tests | Covered |

### Main-source files with zero test references (by class-name grep over `src/test`)

`ai/ChatMlPrefix.kt`, `ai/JsonContracts.kt`, `data/BundledSqlConnection.kt`, `data/SqlStore.kt`,
`ui/ManuscriptScreen.kt`, `ui/MemoirViewModel.kt`, `ui/OrbScreen.kt`, `ui/PersonaSettingsScreen.kt`,
`ui/VaultScreen.kt`, `voice/AacPcmDecoder.kt`, `voice/AndroidVoiceEngines.kt`,
`voice/AndroidVoiceOnsetMonitor.kt`, `voice/AudioVaultPlayer.kt`. Two nuances, stated so the list
is not over-read: `data/Models.kt` (0 hits) is data classes exercised implicitly through
`MemoirDatabaseTest`/`TestVault`, and `voice/VoiceOrbContract.kt` (0 hits) is interfaces exercised
through the controller test's fakes — those two are coverage-by-proxy, not holes. `MainActivity.kt`
and `MemoirApplication.kt` appear in tests only as source text read by `ProjectContractTest`
(`ProjectContractTest.kt:125,131`), not as executed code. The genuinely unexecuted production files
are the 13 above, and the voice/audio ones among them are T-02/T-03/T-04.

---

## 2. Pack 9 applicability — what the book's fixtures would even attach to

- **Synthetic audio fixtures: none exist.** Zero `.wav`/`.pcm`/`.mp3`/`.flac` files in the repo; zero
  `ShortArray` PCM, sine-tone, or fake-`AudioRecord` references in tests. The only byte-level
  fixtures are GGUF-magic `ByteArray`s in `LlamaCppMemoirEngineTest.kt:31` and
  `ModelStorageManagerTest.kt:26` — model bytes, not audio.
- **PCM MD5 invariance test: honestly N/A, not a gap.** Pack 9's `ffmpeg -i track -f md5 -` test
  exists to prove a tagger never touches audio frames. MemoirForge has no FFmpeg surface, no tag
  writer, and no audio re-encode path — grep for `ffmpeg|FFmpeg` across `android/`, `.github/`,
  `etl/` returns zero hits. There is no code that could alter audio samples, so there is nothing
  for an invariance test to pin. Filing it would be handbook paraphrase, not a defect. The
  transferable Pack 9 shape here is not PCM invariance but **synthetic-PCM gate tests** (T-02)
  and the **abort-latency test** (T-01).
- **Pack 9 tag/EXIF/thumbnail/cover-art matrix: N/A.** Zero `MediaStore`/`ExifInterface`/
  `loadThumbnail` hits in the repo (consistent with the handbook notes' own C-M6). No fixture
  suite for those paths can or should be written until such code exists.
- **Pack 10 blueprint 3 (Cancellable Whisper JNI + Mutex Guard): migration spec, not a
  description.** There is no whisper.cpp in the repo (zero `whisper` hits in `android/`/`docs/`),
  so the JNI half does not apply. The transferable halves are the single-flight heavy-op guard
  (already present as `MemoirStudio.operation`'s mutex, `MemoirStudio.kt:280+`, and the orb
  state machine) and the `<500 ms` abort test (T-01).
- **Pack 10 blueprint 4 (Synthetic Golden Media CI Suite): applies in reduced form.** The
  applicable fixtures are: synthetic PCM for the onset gate (T-02), synthetic AAC→PCM decode
  vectors for `AacPcmDecoder` (device-side, T-03), and a cancel-latency harness (T-01). The
  FLAC/MP3 tag round-trip half is N/A per above.

---

## 3. WO-006 regression-test verification (all 6 exist, 5 pin what they claim)

Verified by name search plus full read of each test. Commit `feea689`'s diff confirms the same
six were added (VoiceOrbControllerTest +41 lines, MemoirStudioTest +36, ProseCoachAnalyzerTest +7).

| # | Named test | Exists | Pins what it claims? |
|---|---|---|---|
| 1 | `VoiceOrbControllerTest.typedTextSubmitEmitsNoAudioCues` (`VoiceOrbControllerTest.kt:121-130`) | Yes | **Yes.** Collects `audioCues` before `submitText`, drives the full typed path incl. TTS completion (`ttsDone()`), asserts `cues.isEmpty()`. The claim is meaningful because the sibling test below proves the collector would have seen a cue had one been emitted. |
| 2 | `VoiceOrbControllerTest.voiceCaptureEmitsMicAndSpokenCues` (`:132-143`) | Yes | **Yes — and it is the positive control for #1 and #3.** Asserts exactly `[MIC_LISTEN_START]` after capture, then `[MIC_LISTEN_START, SPOKEN_PROBE_START]` after the final transcript. This is what makes #1/#3 non-vacuous: cue emission is proven working in the same harness. |
| 3 | `VoiceOrbControllerTest.clipRetryEmitsNoAudioCuesAndDistillEmitsSceneSaved` (`:145-160`) | Yes | **Yes.** Retry path (`restorePendingClip` + `retryTranscription`, `spokenCue = false` at `VoiceOrbController.kt:126-136`) emits nothing through TTS completion, then `distill()` emits exactly `[SCENE_SAVED]` (`VoiceOrbController.kt:156`). The two halves are asserted in one test in sequence, so a cue leaking from either leg fails it. |
| 4 | `ProseCoachAnalyzerTest.abstractAndVagueHitsOfferNoWordReplacementChips` (`ProseCoachAnalyzerTest.kt:43-48`) | Yes | **Yes, with a scoping hole — T-07 (minor).** Input `"Back then it was crazy and i was scared."` yields only `VAGUE_ANCHOR`/`ABSTRACT_SUMMARY` hits and asserts all have empty `suggestions`. It pins the WO-006 P2-05 fix as written. It does not pin that a co-occurring `WEAK_VERB` hit would still offer chips. |
| 5 | `MemoirStudioTest.busyCommandGateExplainsInsteadOfDroppingSilently` (`MemoirStudioTest.kt:32-36`) | Yes, but weak | **No — T-06 (minor).** It tests only the pure function `CommandGate.busyHint` for `IDLE`/`SPEAKING`/`LISTENING`. It never observes a command being dropped, a hint being emitted, or a hint reaching the user. Deleting the call site in `MemoirViewModel.kt:88` would break zero tests. |
| 6 | `MemoirStudioTest.deleteRenameAndSearchOperationsReachTheVault` (`MemoirStudioTest.kt:38-64`) | Yes | **Yes, with edge gaps — T-08 (minor).** Rename, scene search, lexeme search, and all four deletes are asserted against the vault (`vault.memoir.*` reads after each op). It does not cover delete-with-live-children, rename validation, or entity search. |

### The `cancelListening` replacement (WO-006 P3-02)

`cancelListening` was **dead code with no replacement, correctly so**. In the parent commit it was
a single definition with zero callers (`feea689^:…/core/MemoirStudio.kt:106`,
`suspend fun cancelListening() = operation { machine.cancel() }`); `feea689` deletes exactly that
line. Nothing replaced it because nothing called it. The live stop path is
`VoiceOrbController.stopNow()`/`onStop()` (`VoiceOrbController.kt:163-175`), which is exercised by
`homeStopImmediatelyTearsDownEveryAudioResource`, `stopDuringCaptureAbortsWithoutWritingAPrimarySource`,
and `stoppingEvaluationPreventsLateSpeechAndCancelsTheEvaluationLease`. `beginListening` is annotated
`@VisibleForTesting` (`MemoirStudio.kt:108-109`) and is exercised by
`MemoirStudioTest.speechInputHandoffLeavesListeningBeforeEvaluation` (`MemoirStudioTest.kt:101`).
No gap here — this is a verified-clean closure.

### The epoch assertions (WO-006 P2-02)

The `feea689` diff to `LlamaCppMemoirEngineTest.kt` adds exactly **one** epoch assertion:

```kotlin
// LlamaCppMemoirEngineTest.kt:110 (inside nativeEvaluationUsesConstrainedBridgeWhenReady)
assertEquals(bridge.epochCounter, bridge.lastGenerateExpectedEpoch)
```

The fake bridge was extended to record both epochs and enforce equality
(`FakeBridge.epochCounter`, `lastEncodeExpectedEpoch`, `lastGenerateExpectedEpoch`,
`check(expectedEpoch == epochCounter) { "GGUF_CANCELLED" }`, `:181-201`; `cancel()` now bumps the
epoch, `:202`). But `lastEncodeExpectedEpoch` is **written and never asserted anywhere**, the
distillation path's `generateConstrained` epoch is never asserted, and no test drives a stale epoch
into `generateConstrained`/`encodePrefix` to prove rejection. The native-ordering half is covered
only by a source-text test, `ProjectContractTest.nativeCancellationEpochIsAdoptedBeforeSetup`
(`ProjectContractTest.kt:90-101`, asserting `operation_epoch.store(expected)` precedes
`tokenize(...)` in `jni.cpp` by string index). See T-05.

### TTS force-unwrap removal (WO-006 P3-05) — verified clean, with a residue note

Zero `tts!!` occurrences remain in `voice/` or `core/`. `AndroidVoiceEngines.kt` now uses a safe
local binding (`val engine = checkNotNull(tts)`, `:239`) and `nextChunk` guards with `val engine =
tts ?: return` (`:271`). Two unrelated `!!`s remain in nearby code and are **not** this closure:
`AudioVaultRecorder.kt:64` (`target.parentFile!!.isDirectory || target.parentFile!!.mkdirs()`) and
`MemoirStudio.kt:149` (`memoir.createOpenLoop(reply!!, …)`). Neither is a TTS path; the second sits
inside a branch where `reply` was just null-checked via `action.spokenTextOrNull()`, so it is
defensible but still a `!!` in a `createOpenLoop` call — recorded here as an observation, not a
finding, since no test covers either line and neither was in WO-006's scope.

---

## 4. CI file read (`.github/workflows/ci.yml`, 1 job, 9 steps)

Single job `verify` on `ubuntu-latest`, trigger `push` + `pull_request` (no branch filter —
unlike the LexiForge GC-M7 shape, non-main-base PRs do get CI here).

| Step (line) | What it does | Track verdict |
|---|---|---|
| Check out (`:14-15`) | `actions/checkout@v7` | Present |
| Set up JDK 17 (`:17-21`) | `actions/setup-java@v6`, Temurin 17 | Present |
| Set up Python (`:23-26`) | `actions/setup-python@v7`, 3.11 | Present |
| Build and verify deterministic seed (`:28-29`) | `python3 etl/build_seed_db.py` | Present; exit code is the only gate (R-25 filed) |
| Verify generated seed is bundled byte-for-byte (`:31-32`) | `cmp etl/out/lexical_seed.db android/app/src/main/assets/lexical_seed.db` | Present — the ETL byte gate |
| Set up Android SDK, NDK, CMake (`:34-37`) | `android-actions/setup-android@v4`, `platform-tools platforms;android-35 build-tools;35.0.0 ndk;27.0.12077973 cmake;3.22.1` | Present — **but see T-09**: `build.gradle.kts:22` pins `buildToolsVersion = "34.0.0"`, which this step does not install |
| Run JVM tests, lint, debug assembly (`:39-43`) | `./gradlew testDebugUnitTest lintDebug assembleDebug` in `android/` | Present. `testDebugUnitTest` **does** run the voice/audio tests (all JVM tests in `src/test` incl. the 26 `VoiceOrbControllerTest` methods and the parameterized orb cases). No test sharding, no coverage task. |
| Verify 16 KB ELF alignment and zipalign (`:45-80`) | Inline Python: `llvm-readelf` asserts every `lib/arm64-v8a/*.so` has all `LOAD` alignments ≥ `0x4000`, then `zipalign -c -P 16 4` | Present — confirms still present at `feea689` (prior audit verified; not re-filed). NDK path `27.0.12077973` matches `build.gradle.kts` `ndkVersion`. |
| Upload verification outputs (`:82-88`, `if: always()`) | `actions/upload-artifact@v7`: test reports, lint results, debug APK | Present |

- **Lint gate:** `lintDebug` runs and fails the build on lint *errors* by default; there is no
  `lint { abortOnError … }` block in `build.gradle.kts`, so the 13 warnings claimed by WO-006 do
  not fail CI. That matches the remediation claim (0 errors, 13 warnings) but means the lint leg
  is error-only.
- **FFmpeg in CI: absent.** No step installs, invokes, or asserts `ffmpeg`. `ubuntu-latest`
  runners happen to ship `ffmpeg`, but nothing in this file pins or verifies that, so a Pack 9
  sine-tone fixture step built on it would be relying on an undocumented runner-image detail.
  See T-09.
- **CI green-ability from a read of the file only: unverified.** Per task scope no Actions runs
  were queried. The file is internally coherent except for the build-tools skew noted in T-09;
  the WO-006 remediation doc asserts CI ran green on the branch, which would settle the skew if
  the run log were read — that read is the outstanding check, not something this track can close
  from the file alone.

---

## 5. Golden-fixture gaps specific to this lens

- **Onset-monitor RMS gate:** the `2200` threshold / 4-frame gate
  (`AndroidVoiceOnsetMonitor.kt:48-56`, 512-sample ≈ 32 ms frames, 4 voiced frames ≈ 128 ms)
  is tested **only by device smoke** (WO-004 device-smoke screenshots/logs; no JVM test exists
  and no test references the class). There is no synthetic-PCM test at any threshold boundary.
  T-02.
- **STT error paths:** at controller level, tested — `offlineSttFailureKeepsTheCompletedClipForTypedTranscription`
  (fake `onError`, `VoiceOrbControllerTest.kt:342-356`), `sttTimeoutReleasesAudioInsteadOfLeavingAStuckListeningState`
  (45 s virtual-time timeout, `:373-382`), `retryTranscribesTheSameSavedClipWithoutRecordingOrDuplicatingIt`
  (`:398-412`). At the real-engine level, untested — `AndroidVoiceSttEngine.onError` code mapping
  (`AndroidVoiceEngines.kt:124-129`), decode-failure path (`:141-152`), `prepareOffline` model-download
  callbacks (`:158-221`), and the 16 kHz-mono `AacPcmDecoder` precondition check
  (`AacPcmDecoder.kt:24-26`) have zero tests. T-03.
- **TTS:** the 15 s init timeout (`AndroidVoiceEngines.kt:234`), chunked speak/focus-loss path
  (`:236-280`), and offline-voice selection (`:240-246`) have zero tests; the controller test's
  fake TTS proves only that the controller calls `speak`/`interruptImmediately`. The WO-006 P3-05
  `tts!!` removal is itself untested by any test that could fail on a null `tts` (the fake never
  returns null; `nextChunk`'s `tts ?: return` early-exit is unexercised). T-03.
- **Export atomicity:** WO-006 landed **no** export-atomicity change (its P2 items are P2-01–P2-05:
  cues, epoch, icons, distillation labelling, prose-coach chips — none touches export), and the
  prior audit's P2 plan demanding a fake-`ContentResolver` mid-copy fault test is still unmet:
  zero `ContentResolver`/`openOutputStream`/`writeExport` references in tests, and
  `MemoirStudio.writeExport` (`MemoirStudio.kt:246-250`) is a pure-`String` render-then-write with
  no staging, no verify, no fault test. The prior audit's R-04/R-06 findings stand; this track's
  new angle is the test gap itself plus the untested busy-gate interaction (export while the orb
  is busy is now dropped-with-hint, and no test proves the hint fires for an export command).
  T-04.
- **Abort-latency SLA:** no test asserts `<500 ms` for any path (T-01). The GGUF cancel is the
  only measured abort in the repo and it is device-benchmarked, not test-pinned.

---

## 6. Verified-clean list (checked, holds, with file:line)

- **V-01 — 211-test claim reconciles.** 187 `@Test` annotations + 25 parameterized orb cases − 1
  method = 211 executed tests; 26 suites. `OrbStateMachineTest.kt:12-56`,
  `docs/WO-006_REMEDIATION.md` ("26 suites / 211 tests / 0 failures").
- **V-02 — All 6 WO-006 regression tests exist under their exact claimed names** (§3 table) and
  5 of 6 genuinely pin their claim; the 3 `VoiceOrbControllerTest` cue tests are mutually
  reinforcing (the voice-capture test is the positive control for the two no-cue tests).
- **V-03 — `cancelListening` removal is correct.** Dead in parent (single definition, zero
  callers, `feea689^:…/core/MemoirStudio.kt:106`); deleted by `feea689`; live stop path is
  `VoiceOrbController.stopNow()`/`onStop()` and is test-covered.
- **V-04 — `tts!!` force-unwraps are gone** from the voice path; `AndroidVoiceEngines.kt:239,271`
  use safe bindings/guards.
- **V-05 — CI runs the voice/audio tests.** `testDebugUnitTest` (`.github/workflows/ci.yml:39-43`)
  executes everything under `android/app/src/test`, including all voice tests.
- **V-06 — 16 KB ELF + zipalign step still present at `feea689`** (`.github/workflows/ci.yml:45-80`);
  ETL byte gate `cmp` still present (`:31-32`). Not re-filed.
- **V-07 — STT timeout/error paths are tested at controller level** (`VoiceOrbControllerTest.kt:342-382,398-412`:
  offline failure keeps clip, 45 s timeout releases audio, no-speech timeout aborts the partial).
- **V-08 — `VoicePauseDetector` thresholds are boundary-tested** (`VoicePauseDetectorTest.kt:11-40`:
  1300 ms silence finish, 10 s no-speech, 60 s cap, isolated-click rejection, pause-deadline reset).
  Note this is the *capture* amplitude gate (threshold 600, `VoicePauseDetector.kt:11`), not the
  onset monitor's RMS gate (2200) — the two gates are different code and only the former is tested.
- **V-09 — Native epoch ordering is pinned by source-text test**
  (`ProjectContractTest.kt:90-101`: `operation_epoch.store(expected)` precedes `tokenize(...)` in
  both `encodePrefix` and `generateConstrained` in `jni.cpp`).
- **V-10 — PCM MD5 invariance is N/A, not a gap.** No FFmpeg/tag path exists (zero `ffmpeg` hits in
  `android/`/`.github/`/`etl/`), so there is no audio-mutating code for such a test to guard. (§2)
- **V-11 — Prior-audit items still hold at `feea689`, not re-filed:** R-16 (no golden fixture —
  still zero `*golden*`/`*fixture*` hits, no `src/test/resources`); R-17 (pseudonym non-leakage —
  still a single `assertFalse(markdown.contains("John Doe"))`, `MemoirExporterTest.kt:83`); R-18
  (no `integrity_check`/SHA-256 manifest for the seed DB — ETL still only FTS checks); R-24
  (determinism pinned only by `exportedAt = 0L` fragment assertions); R-25 (ETL still a single
  `etl/build_seed_db.py` with zero `test_*.py` in the repo).
- **V-12 — `beginListening` is `@VisibleForTesting` and exercised**
  (`MemoirStudio.kt:108-109`; `MemoirStudioTest.kt:101`).

---

## 7. Findings

### T-01 — MAJOR — Pack 9's `<500 ms` abort SLA is asserted by no test on any path

**Evidence:** grep for `500`, `latency`, `elapsed`, `measureTime` across `src/test` returns no
abort-latency assertion (the only `500` hits are a token-count fixture,
`TokenBudgetTrimmerTest.kt:29`, and `VoicePauseDetectorTest` timestamps). The GGUF cancel path is
measured only in a device benchmark: `docs/benchmarks/wo-003-benchmark.json` records
`"cancel": {"wall_ms": 168, … "fallback_reason": "GGUF_CANCELLED"}` and
`docs/benchmarks/wo-003-moto-g-2025.md:88` tabulates "Cancel wall time | `168 ms`". The WO-006
remediation doc, re-running the benchmark on the current APK, instead reports "**cancel 174 ms**
`GGUF_CANCELLED`" — the number already drifts by 6 ms between prose and the committed artifact,
and nothing pins either value. For voice/STT there is not even a benchmark: `VoiceOrbController`
cancellation is covered only functionally (`onStop` tears down resources,
`VoiceOrbControllerTest.kt:277-290`), with no timing assertion, and `cancelListening`'s removal
(T-03's context) leaves no voice-cancel latency measurement at all.

**Why this is not a phantom JVM gap:** a JVM test *cannot* assert native abort latency — the
`FakeBridge.cancel()` in `LlamaCppMemoirEngineTest.kt:202` just bumps a counter synchronously, so
any JVM "latency" assertion would measure the fake. The honest shape is a device-side harness, not
a JVM test. The book's SLA is a device SLA.

**Handbook ref:** Pack 9 ("cancel mid-transcription — 1st aborts in **< 500 ms**", "assert
abort_elapsed_ms < 500"); Pack 10 blueprint 3 ("guard all Whisper/FFmpeg work behind a
single-flight Mutex with a < 500 ms abort test").

**Draft implementation-PR plan (plan only, do not build):**
1. Extend the existing device benchmark (`docs/benchmarks/wo-003-benchmark*` + the
   `scripts/wo003-benchmark.ps1` flow) to assert `cancel.wall_ms < 500` and fail the run otherwise;
   commit the updated `wo-003-benchmark.json` (which currently still says 168 ms) alongside the
   assertion so prose and artifact cannot drift again.
2. Add the same assertion to the device-smoke script (`scripts/wo004-device-smoke.ps1`) as a
   post-install check: start a generation, cancel, assert the `GGUF_CANCELLED` fallback lands
   within 500 ms wall time.
3. For the voice path, add a device-side (not JVM) timing probe: `VoiceOrbController.onStop()`
   during an active STT turn, measuring teardown-to-IDLE wall time on the Moto G; record it in
   the smoke JSON rather than asserting a JVM number. Do **not** add a JVM latency test — it
   would assert against the fake and prove nothing.

### T-02 — MAJOR — Onset-monitor RMS gate (2200 / 4 frames) has zero tests

**Evidence:** `AndroidVoiceOnsetMonitor.kt:48-56` — the entire gate is inline in the `AudioRecord`
read loop:

```kotlin
val rms = kotlin.math.sqrt((0 until count).sumOf { samples[it].toDouble() * samples[it] } / count)
voiced = if (rms > 2200) voiced + 1 else 0
if (voiced >= 4) { main.post { if (generation == token) onVoice() }; break }
```

Zero references to `AndroidVoiceOnsetMonitor` in `src/test`. No synthetic PCM exists anywhere in
tests (§2). The gate is the sole trigger for hands-free barge-in
(`VoiceOrbController.kt:267`: `if (_state.value.handsFree) onset.start { … bargeIn() }`), so a
threshold regression (e.g. `2200` → `0`, firing on silence, or `2200` → `20000`, never firing)
breaks zero tests — the controller test's fake monitor (`VoiceOrbControllerTest.kt:106-109`)
invokes `onVoice` directly and never exercises the RMS computation. The adjacent gate
*is* tested (`VoicePauseDetectorTest`, V-08), which makes this omission look covered until you
notice the two gates are different classes with different thresholds (600 amplitude vs 2200 RMS)
and different call sites.

**Handbook ref:** Pack 6 (16 kHz mono PCM16 capture shape — the monitor *is* that shape, at
`AndroidVoiceOnsetMonitor.kt:30-36`, `VOICE_COMMUNICATION` + AEC by design per the notes' C-M6);
Pack 9 (synthetic fixtures for capture gates).

**Draft implementation-PR plan (plan only):**
1. Extract the gate as a pure function, e.g. `OnsetRmsGate(threshold = 2200, frames = 4)` with
   `sample(rms: Double): Boolean`, in `voice/`; `AndroidVoiceOnsetMonitor` calls it per frame.
   (Pure extraction, no behavior change; the `AudioRecord` loop stays device-only.)
2. New `voice/OnsetRmsGateTest.kt` with synthetic `ShortArray` PCM: silence (all zeros) never
   fires; a 440 Hz tone at amplitude 3000 fires on the 4th voiced frame, not the 3rd; a single
   loud click (1 voiced frame then silence) resets and never fires; RMS exactly at the 2200
   boundary (assert the strict `>`); sustained sub-threshold speech (RMS 1500) never fires.
3. Add a device-smoke line: hands-free barge-in actually triggers on spoken audio on the Moto G
   (the existing smoke only checks install/crash-free, not the gate firing).

### T-03 — MAJOR — The real STT/TTS engines, AAC decoder, and audio player have zero tests

**Evidence:** zero test references to `AndroidVoiceSttEngine`, `AndroidVoiceTtsEngine`,
`AacPcmDecoder`, `AudioVaultPlayer`. The untested surface, by file:

- `voice/AndroidVoiceEngines.kt` (whole file, ~290 lines): STT `onError` code mapping and the
  "audio is kept" fallback (`:124-129`); decode-failure path posting to main (`:141-152`); the
  `ParcelFileDescriptor` pipe setup (`:77-80`); `prepareOffline` model-download callbacks incl.
  the API-34 `ModelDownloadListener` vs pre-34 fire-and-forget split (`:158-221`); TTS 15 s init
  timeout (`:234`), offline-voice selection fallback chain (`:240-246`), chunked speak +
  focus-loss `failCurrent` (`:252-280`).
- `voice/AacPcmDecoder.kt`: the 16 kHz-mono precondition
  (`check(… SAMPLE_RATE == 16_000 && CHANNEL_COUNT == 1)`, `:24-26`) — a corrupt/non-conforming
  clip throws `IllegalStateException` here, and no test proves the message or the failure mode;
  the `MediaCodec` drain loop is entirely unexercised.
- `voice/AudioVaultPlayer.kt`: `MediaPlayer` lifecycle (`play` `:21`, `stop` `:56`) — no test
  proves a second `play()` stops the first, or that an error calls `onError` instead of crashing.
- The controller test's fakes (`VoiceOrbControllerTest.kt:44-105`) prove the *controller*
  calls `speak`/`stopListening`/`cancelImmediately` in the right order; they prove nothing about
  what the real engines do when called.

**Why this is major, not "untestable, skip it":** the STT error strings are user-facing
("Offline speech stopped (code $error)…", "Cannot transcribe the saved clip…") and the TTS
focus-loss path (`failCurrent`) is a user-visible failure mode; both can regress silently today.
The honest constraint is that these need `android.*` APIs — JVM tests cannot run them as written
(no Robolectric, no `androidTest` source set; `build.gradle.kts:74-77`). The fix is a seam +
device tests, not more fakes.

**Handbook ref:** Pack 6 (capture + on-device STT shape); Pack 9 CI test matrix (heavy-op guard &
abort, error paths); Pack 10 blueprint 3 (cancellation wiring must be tested, not just written).

**Draft implementation-PR plan (plan only):**
1. Extract the pure, framework-free logic out of `AndroidVoiceEngines.kt` into JVM-testable
   units: the STT error-code → user-message mapping, the TTS voice-selection preference order
   (offline + locale → offline + `en` → error), and the `SegmentedTranscript` accumulation
   (already tested — use it as the pattern). Add JVM tests for each mapping, incl. unknown error
   codes.
2. Add an `androidTest` source set (new `android/app/src/androidTest`, `connectedDebugAndroidTest`
   CI step on an emulator or the Moto G) with: STT on a synthetic 16 kHz mono AAC clip (generated
   in CI per T-09) asserting a transcript or the "audio is kept" error — never a crash;
   `AacPcmDecoder` on a non-16 kHz clip asserting the precondition error; TTS `speak` →
   `interruptImmediately` → no completion callback; `AudioVaultPlayer` double-`play` behaviour.
   Keep these device tests out of `testDebugUnitTest` so the JVM suite stays fast.
3. Do **not** "fix" this by extending the controller fakes — the fakes are the reason the gap
   is invisible.

### T-04 — MAJOR — Export write path has zero tests; the demanded mid-copy fault test still does not exist

**Evidence:** zero `writeExport` / `ContentResolver` / `openOutputStream` references in `src/test`;
no `ui/` test directory exists at all, so `MemoirViewModel` (including its command loop,
`MemoirViewModel.kt:83-90`) is entirely untested. `MemoirStudio.writeExport`
(`MemoirStudio.kt:246-250`) renders the whole document to a `String` and hands it to a
`write: (String) -> Unit` lambda; `MemoirViewModel.export` (`MemoirViewModel.kt:104-113`) writes
it to the SAF stream with a single `stream.write(...)` + `flush()`. The prior audit's R-04
(non-atomic SAF write) and R-06 (mid-write failure leaves a partial file, user never told) are
filed majors; this track's finding is the *test* gap that lets them persist undetected, plus a new
WO-006 interaction: since WO-006, an export issued while the orb is busy is dropped-with-hint
rather than dropped-silently — but no test proves the hint fires for an export command, because
no test can drive `MemoirViewModel.export` at all. The prior audit's P2 plan explicitly demanded
"a fake-`ContentResolver` test asserting a fault injected mid-copy leaves no partial user file";
WO-006 landed no export change and no such test.

**Handbook ref:** Pack 9 (golden-fixture + failure-path CI matrix; "prove zero corruption on every
PR"); Pack 8's six-step atomic-commit shape as the test target (stage → verify → commit), adapted
to SAF (verified bytes before first SAF byte + staging survives for retry, per R-04's plan).

**Draft implementation-PR plan (plan only):**
1. Refactor for testability first: extract the SAF copy out of `MemoirViewModel.export` into a
   small injectable `ExportWriter` (takes the rendered bytes + an `OutputStream` factory), so the
   JVM suite can drive it with a fake `OutputStream` that throws after N bytes — no Robolectric
   needed for this leg. Keep `MemoirViewModel` as the thin wiring layer.
2. New `core/ExportWriterTest.kt` (or `editor/`): fault-after-N-bytes test asserting the surfaced
   error names incompleteness and no success reply is set; null-stream test asserting the
   "Cannot open the selected export file" path; happy-path test asserting exact bytes out.
   (These tests pin R-06's reporting requirement; the atomicity half, R-04, needs the staging
   change from the sibling export track first — test the reporting now, the staging when it lands.)
3. New `MemoirViewModel` busy-gate test once a JVM seam exists (e.g. extract the command-loop
   gate decision into a testable function, or add Robolectric): export while orb is `SPEAKING`
   emits the busy hint on `busyHints` and performs no write; export while `IDLE` writes. Until
   that seam exists, the WO-006 P3-03 fix is verified only by reading `MemoirViewModel.kt:84-88`.

### T-05 — MAJOR — WO-006's epoch wiring is pinned by one assertion; the fake's enforcement would break zero tests

**Evidence:** The only behavioral epoch assertion in the suite is
`LlamaCppMemoirEngineTest.kt:110` (`assertEquals(bridge.epochCounter, bridge.lastGenerateExpectedEpoch)`,
generate path of `evaluateTurn` only). The gaps, all verified by read:

- `FakeBridge.lastEncodeExpectedEpoch` (`LlamaCppMemoirEngineTest.kt:182-183`) is recorded and
  **never asserted**. The encode path's epoch is therefore unpinned.
- The distillation path's `generateConstrained(..., epochAtStart)`
  (`LlamaCppMemoirEngine.kt:269`) is never asserted — `nativeDistillationKeepsRawWordingAndConstrainedMetadata`
  (`LlamaCppMemoirEngineTest.kt:144-158`) checks title/prose/loops but not the epoch passed.
- No test drives a **stale epoch into** `generateConstrained`/`encodePrefix`. The fake enforces
  equality (`check(expectedEpoch == epochCounter) { "GGUF_CANCELLED" }`, `:185,197`), but the
  only cancel-during-flight test, `cancelDuringTokenCountingPreventsGeneration` (`:76-85`),
  cancels inside `countTokens` — *before* `nativeTurn` runs — so `generateConstrained` is never
  called with a stale epoch; the engine's own `cancelledSince` pre-checks
  (`LlamaCppMemoirEngine.kt:140,190,203`) short-circuit first. Deleting the fake's `check(...)`
  lines would break **zero** tests. The enforcement that WO-006 P2-02 claims ("no check-then-act
  gap remains") is therefore verified by construction + a source-text ordering test, not by a
  behavioral test.
- Adjacent smell (not a separate finding): `encodePrefixLocked`
  (`LlamaCppMemoirEngine.kt:311`) passes a *fresh* `bridge.currentEpoch()` rather than a
  captured `epochAtStart`, so the encode path has no stale-epoch window to test at all — if a
  cancel lands mid-encode, the native side's `operation_epoch.store(expected)` adopts the
  already-new epoch. Whether that is safe depends on the native check-then-act ordering
  (pinned only by `ProjectContractTest.kt:90-101` string indices), not on any Kotlin-level test.

**Handbook ref:** Pack 7 (abort wiring must be *tested* — the `<500 ms` abort test is the
acceptance test for the wiring); Pack 9 (CI must kill-test the guard, not just assert the happy path).

**Draft implementation-PR plan (plan only):**
1. In `LlamaCppMemoirEngineTest`, add `staleEpochGenerateIsRejected`: drive `evaluateTurn` with a
   `countHook`/`generateHook` that calls `engine.cancelInference()` *after* the epoch is captured
   but *before* `generateConstrained` executes (hook inside the fake's `generateConstrained`
   before its `check`, or a hook in `countTokens` that fires on the second call), and assert the
   turn falls back with `fallbackReason == "GGUF_CANCELLED"` and `generateCalls == 0` — i.e. the
   fake's `check` actually fires and the engine handles it.
2. Assert `lastEncodeExpectedEpoch == bridge.epochCounter` in
   `nativeEvaluationUsesConstrainedBridgeWhenReady` and in a new distill-epoch test asserting the
   epoch passed to `generateConstrained` during `distillScene` equals the epoch captured at
   distill start.
3. Add a mutation-style comment/test note: the fake's `check(expectedEpoch == epochCounter)` must
   stay — consider a test that fails if the fake stops enforcing (e.g. a direct fake-level test
   calling `generateConstrained(..., staleEpoch)` and expecting the `IllegalStateException`).
   Decide on the `encodePrefixLocked` fresh-`currentEpoch()` shape explicitly (capture
   `epochAtStart` in `updatePersonaPrefix` and pass it through, or document why fresh-read is safe)
   — do not leave it as an undocumented asymmetry.

### T-06 — MINOR — `busyCommandGateExplainsInsteadOfDroppingSilently` tests a pure function, not the explanation

**Evidence:** `MemoirStudioTest.kt:32-36`:

```kotlin
@Test fun busyCommandGateExplainsInsteadOfDroppingSilently() {
    assertNull(CommandGate.busyHint(OrbState.IDLE))
    assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.busyHint(OrbState.SPEAKING))
    assertEquals("Voice Orb is busy — tap Stop to interrupt", CommandGate.busyHint(OrbState.LISTENING))
}
```

The test name claims a behavior ("explains instead of dropping silently") but the body asserts a
string function. It never drives `MemoirViewModel`'s command loop (`MemoirViewModel.kt:83-90`),
never observes a command being dropped, never collects `_busyHints`, and never proves the hint
reaches the UI (`MainActivity.kt:93-94` collects `busyHints` into a snackbar — also untested).
Deleting the `CommandGate.busyHint(orb)?.let { _busyHints.tryEmit(it) }` call site would break
zero tests. It also covers only 2 of the 4 non-IDLE states (`EVALUATING`, `DISTILL` unasserted —
trivially non-null by the implementation, but the test's job was to pin the gate, and it pins
half of it). Secondary fragility, same file: `_busyHints` is a `MutableSharedFlow` with
`extraBufferCapacity = 1` and the loop uses `tryEmit` (`MemoirViewModel.kt:31,88`) — a second busy
command while the first hint is unconsumed silently drops the hint, re-introducing a silent drop
one layer down; nothing tests that either.

**Handbook ref:** Pack 9 (CI matrix: "trigger 2nd job while 1st active; 2nd rejected cleanly" —
the *rejection* must be observed, not just the rejection message computed).

**Draft implementation-PR plan (plan only):**
1. Extend the existing test to all five `OrbState` values (parameterize over the enum; assert
   `null` iff `IDLE`).
2. Extract the loop's gate decision into a testable unit (e.g. `CommandGate.shouldRun(orb)` /
   `CommandGate.onBusy(orb): String?`) and test the *decision*, or add a Robolectric
   `MemoirViewModel` test driving `run {}` while orb is `SPEAKING` and asserting a hint is
   emitted on `busyHints` and the action never runs. Prefer the extraction — it keeps the JVM
   suite Robolectric-free.
3. Decide the `tryEmit` buffer-1 drop explicitly: either assert in the test that a burst of busy
   commands still yields at least one hint, or switch to a replay/buffer that cannot drop hints
   and test the burst.

### T-07 — MINOR — Prose-coach no-chip test does not pin category-scoping (co-occurring `WEAK_VERB` still offers chips)

**Evidence:** `ProseCoachAnalyzerTest.kt:43-48` asserts every hit in
`"Back then it was crazy and i was scared."` has empty `suggestions` and a category in
`{VAGUE_ANCHOR, ABSTRACT_SUMMARY}`. The production rule is category-scoped
(`ProseCoachAnalyzer.kt:50`: `if (category == ABSTRACT_SUMMARY || category == VAGUE_ANCHOR)
return emptyList()`; `WEAK_VERB` still gets chips at `:57`). The test would still pass if
`suggestionsFor` returned `emptyList()` unconditionally — i.e. if the fix had been implemented as
global suppression instead of category-scoped suppression. Mitigating factor, stated honestly:
the suite *does* catch global suppression elsewhere — `sensoryVerbSuggestionsAreOfferedWithoutRewritingTheDraft`
(`:53-63`) proves a lone `WEAK_VERB` hit offers chips. The unpinned case is narrowly the
**co-occurrence**: a `WEAK_VERB` hit in the same text as `ABSTRACT_SUMMARY`/`VAGUE_ANCHOR` hits
still offering chips. (The "coaching tip only" half of the fix *is* pinned:
`detectsEverySeededCrutchCategoryWithSourceSpans` asserts `coachingTip.isNotBlank()` for every hit
including abstract/vague ones, `:28-40`.)

**Handbook ref:** Pack 9 (golden-fixture tests should pin the boundary, not just the happy path);
this is the test-suite analogue of the LexiForge TQ-M1 mutation lens — the test as written has no
killing power for the global-suppression mutant in the co-occurring case.

**Draft implementation-PR plan (plan only):**
1. Extend `abstractAndVagueHitsOfferNoWordReplacementChips` (or add a sibling test) with input
   containing all three categories in one string, e.g. `"Back then it was crazy and we went to the
   garage."` — assert the `VAGUE_ANCHOR`/`ABSTRACT_SUMMARY` hits have empty `suggestions` **and**
   the `WEAK_VERB` hit (`"went to"`) has non-empty `suggestions`. One test, no production change.

### T-08 — MINOR — `deleteRenameAndSearchOperationsReachTheVault` leaves cascade/validation edges unpinned

**Evidence:** `MemoirStudioTest.kt:38-64` proves rename, scene search, lexeme search, and the four
deletes reach the vault. Unpinned edges, all read from the test and the `MemoirStudio` delete/search
implementations (`MemoirStudio.kt:252-266`):

- Delete-with-live-children: the test deletes the scene *before* the chapter
  (`deleteScene(sceneId)` at `:59`, then `deleteChapter(chapterId)` at `:61`), so chapter-delete
  with live scenes — and whatever orphaning/cascade `MemoirDatabase.deleteChapter` does — is
  never exercised.
- Rename validation: `renameSession(sessionId, "New name")` asserts the happy path only; blank
  or duplicate titles are never attempted.
- `searchLexemes("sharp")` asserts only `any { it.word == "acrid" }` (`:56`) — a loose
  any-match, not the result set; a search returning extra junk rows would still pass.
- Entity search is absent (WO-006 P3-02 wired "scene/lexicon search bars" — the test covers
  exactly those two; entity *deletion* is covered, entity *search* was never in the P3-02 scope,
  so this is a scope note, not a broken promise).

**Handbook ref:** Pack 9 (fixture tests should cover the boundary/cascade cases, not just the
happy path).

**Draft implementation-PR plan (plan only):**
1. Add to `MemoirStudioTest`: delete-chapter-with-live-scenes test asserting the vault state
   afterwards (scenes gone / orphaned / rejected — whichever `deleteChapter`'s contract is;
   assert the contract, and if there is no contract, write one down first); blank-rename test
   asserting an error and no vault change; `searchLexemes` exact-result test asserting the full
   returned word set for a seeded query.
2. No production change implied — if the cascade test reveals an orphaning bug, that becomes a
   sibling-track (vault) finding, not a test-track one.

### T-09 — MINOR — CI gaps: no FFmpeg for Pack 9 fixtures, build-tools version skew, no coverage measurement

**Evidence:**
1. **No FFmpeg.** No step in `.github/workflows/ci.yml` installs, invokes, or asserts `ffmpeg`.
   Any Pack 9 sine-tone fixture step (`ffmpeg -f lavfi -i "sine=frequency=440:duration=0.5" …`,
   handbook Pack 9) added later would rest on `ffmpeg` happening to be present in the
   `ubuntu-latest` image — unpinned and unverified.
2. **Build-tools skew.** `android/app/build.gradle.kts:22` pins `buildToolsVersion = "34.0.0"`,
   but the CI setup step installs only `build-tools;35.0.0` (`.github/workflows/ci.yml:36`).
   From a read of the file alone this looks like a build failure waiting to happen
   (AGP 8.7.2, `android/build.gradle.kts:2`, requires the pinned revision). The WO-006
   remediation doc asserts CI ran green on the branch, which — if the run log confirms it —
   means AGP or `setup-android` resolves the skew somehow; this track did not query Actions runs
   (out of scope), so the skew is flagged as **unverified**, not as a confirmed break.
3. **No coverage measurement.** No JaCoCo/Kover task, no coverage gate, no per-module ratchet.
   The 187-vs-211 reconciliation in §1 had to be done by hand-grep; a coverage gate would have
   made the zero-test areas in §1 (onset monitor, real engines, ViewModel) visible mechanically.

**Handbook ref:** Pack 9 (CI test matrix + synthetic fixtures via FFmpeg in CI); Pack 10
blueprint 4 ("Add an offline pytest/JUnit suite that synthesizes 0.5 s FLAC/MP3/WAV fixtures via
FFmpeg" — the CI half of that prompt is the missing step).

**Draft implementation-PR plan (plan only):**
1. Add a CI step asserting the fixture toolchain before any fixture lands: `ffmpeg -version`
   (pin via `apt-get install ffmpeg` or `actions/setup-ffmpeg`-equivalent rather than relying on
   the runner image), failing the run if absent.
2. Resolve the build-tools skew in one line either way: install `build-tools;34.0.0` in the
   setup step *or* bump `buildToolsVersion` to `35.0.0` — and read one Actions log to confirm
   which resolution matches the green runs the remediation doc claims.
3. Add a coverage task (Kover or JaCoCo) reporting per-module line/branch coverage as a
   non-gating artifact first; promote to a per-module ratchet only after a baseline run, so the
   gate cannot be gamed by a global threshold (cf. the LexiForge TQ-M15 lesson — a global 80%
   line gate would be gamed; ratchet per module).

---

## 8. Cross-refs to prior-audit findings (not re-filed)

| Prior finding | Still holds at `feea689`? | This track's new angle |
|---|---|---|
| R-16 no golden-manuscript fixture | Yes (V-11) | None — the voice/audio paths need *synthetic PCM* fixtures (T-02), not a manuscript fixture; different fixture, filed as T-02 |
| R-17 pseudonym non-leakage partial | Yes (V-11) | None — no voice/audio path touches pseudonyms |
| R-18 no `integrity_check`/SHA-256 manifest for seed DB | Yes (V-11) | None — ETL is out of this lens except for the CI-step observation in T-09 |
| R-24 determinism never golden-compared | Yes (V-11) | None — voice paths add no determinism surface |
| R-25 ETL has no test suite | Yes (V-11) | None — still a single `etl/build_seed_db.py`, zero `test_*.py` |
| R-04/R-06 export atomicity + failure reporting | Yes (§5) | The *test* gap: zero tests on the write path, no mid-copy fault test, untested busy-gate interaction — filed as T-04 |
| R-05 export silently dropped when orb busy | Fixed in shape, unproven in test | WO-006 P3-03's hint replaces the silent drop in code (`MemoirViewModel.kt:84-88`, consumed at `MainActivity.kt:93-94`); no test proves the hint fires — filed as T-06 |

## 9. What this track did not do (scope limits)

- Did not run the suite (no Android SDK on this VM); pass/fail and the "0 failures" claim are
  unverified from this track and rest on `docs/WO-006_REMEDIATION.md`.
- Did not query GitHub Actions runs (out of scope); CI green-ability is assessed from the file
  alone, and T-09's build-tools item is flagged unverified for that reason.
- Did not audit the native C++ epoch implementation beyond the `ProjectContractTest` ordering
  test — the JNI half belongs to a sibling track; this track covers only the Kotlin test pinning.
- Did not re-audit WO-005 remediation closures (`docs/WO-005_REMEDIATION.md`) or the deep-audit
  report's non-test findings.
