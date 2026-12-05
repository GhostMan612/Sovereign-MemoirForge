# WO-006 — Deep-Audit Remediation Close-Out

Closes every finding from `docs/AUDIT_REPORT_DEEP.md` on branch
`feat/wo-006-deep-audit-remediation`. The deep-audit report is committed alongside this remediation.

## P2 closures

| ID | Fix |
| --- | --- |
| DEEP-P2-01 | Explicit `OrbAudioCue` events (`MIC_LISTEN_START`, `SPOKEN_PROBE_START`, `SCENE_SAVED`) emitted by `VoiceOrbController` only on real mic capture start, spoken-probe TTS start (voice-captured turns only), and completed scene save. Typed-text submit, clip retry, and readback emit zero cues; OrbScreen collects the flow instead of keying off raw `OrbState` |
| DEEP-P2-02 | Shared native epoch across JNI: `currentEpoch()` exposed; Kotlin captures `expectedEpoch` before budgeting and passes it into `generateConstrained`/`encodePrefix`; native rejects mismatches at entry (`GGUF_CANCELLED`), re-checks after tokenize/grammar setup, and inside decode/sampling loops. No check-then-act gap remains |
| DEEP-P2-03 | `android:roundIcon="@mipmap/ic_launcher_round"` added; round adaptive + density icons are live |
| DEEP-P2-04 | Honest labeling kept by design: native distillation extracts title/open loops only; prose stays deterministic/voice-preserving. `DistilledSceneDraft.proseOrigin`, Studio route text, WO-003 doc, and blueprint now say so explicitly |
| DEEP-P2-05 | `ProseCoachAnalyzer` returns replacement chips only for `WEAK_VERB` and direct synonym matches; `ABSTRACT_SUMMARY`/`VAGUE_ANCHOR` hits return empty suggestions (coaching tip only) |

## P3 closures

| ID | Fix |
| --- | --- |
| DEEP-P3-01 | Manuscript/Vault dialogs await save results: fields clear and dialogs dismiss only when the vault snapshot reflects the save; failures keep input intact with an inline error |
| DEEP-P3-02 | Wired confirmation-gated delete for chapters/scenes/entities/open loops, session rename in Vault, and scene/lexicon search bars (Manuscript + Vault) to the existing repository APIs; removed dead `cancelListening`; `beginListening` annotated `@VisibleForTesting` |
| DEEP-P3-03 | Busy-orb commands emit a snackbar hint (“Voice Orb is busy — tap Stop to interrupt”) via `CommandGate` instead of silently dropping |
| DEEP-P3-04 | `mipmap-anydpi-v26` merged into `mipmap-anydpi` (obsolete-qualifier warning gone); orphaned legacy `ic_orb`/`launcher_background` removed |
| DEEP-P3-05 | `tts!!` force-unwraps replaced with safe local bindings in `AndroidVoiceEngines` |
| DEEP-P3-06 | CI actions bumped to current Node-24 majors (checkout/setup-java/setup-python/setup-android/upload-artifact) |

## Regression tests added (6)

- `VoiceOrbControllerTest.typedTextSubmitEmitsNoAudioCues`
- `VoiceOrbControllerTest.voiceCaptureEmitsMicAndSpokenCues`
- `VoiceOrbControllerTest.clipRetryEmitsNoAudioCuesAndDistillEmitsSceneSaved`
- `ProseCoachAnalyzerTest.abstractAndVagueHitsOfferNoWordReplacementChips`
- `MemoirStudioTest.busyCommandGateExplainsInsteadOfDroppingSilently`
- `MemoirStudioTest.deleteRenameAndSearchOperationsReachTheVault`

Plus updated epoch assertions in `LlamaCppMemoirEngineTest` (fake bridge now enforces expected-epoch equality) and the native epoch-ordering contract test.

## Final gates — 2026-12-05

```powershell
.\scripts\wo003-build.ps1 -Tasks @('testDebugUnitTest','assembleDebug','lintDebug') -Root 'D:\MemoirForge-WO006'
.\scripts\wo003-verify-elf.ps1 -Root 'D:\MemoirForge-WO006' -Apk 'D:\MemoirForge-WO006\build\app\outputs\apk\debug\app-debug.apk'
.\scripts\wo003-benchmark.ps1 -Apk 'D:\MemoirForge-WO006\build\app\outputs\apk\debug\app-debug.apk' -Root 'D:\MemoirForge-WO006'
.\scripts\wo004-device-smoke.ps1 -SkipInstall -Apk 'D:\MemoirForge-WO006\build\app\outputs\apk\debug\app-debug.apk'
```

- **Tests:** **26 suites / 211 tests / 0 failures** (205 prior + 6 new).
- **Lint:** **0 errors**, 13 warnings (`GradleDependency` 7, `UsableSpace` 2, `IconXmlAndPng` 2, `OldTargetApi` 1, `ChromeOsAbiSupport` 1). `UnusedResources` and `ObsoleteSdkInt` are gone; `IconXmlAndPng` remains by design (legacy density WebPs + adaptive XML at minSdk 26).
- **Debug APK:** `20,020,666` bytes, SHA-256 `1e5dc42c42d4f937adb5f98c574e019d22804ff677c8f1b80e3bc8de20301cd9`.
- **ELF:** all 8 packaged arm64 libraries `0x4000`; `zipalign -P 16` passes.
- **Benchmark (current APK):** verified-existing model, load count 1 throughout, prefix cache hit 0 ms, cold/warm turns `LLAMA_CPP` (~10 tok/s), **cancel 174 ms `GGUF_CANCELLED`**, recovery turn `LLAMA_CPP`, peak RSS 724,340 KiB, thermal 1.
- **Device smoke:** installed/verified on `ZT4222BMWN` (installed `base.apk` SHA matches), 0 crashes/linker/SQLite errors, empty crash buffer; screenshots refreshed in `docs/qa/wo-004/`.
- **CI:** `.github/workflows/ci.yml` on current action majors; GitHub Actions run for this branch/main recorded in the delivery report.
