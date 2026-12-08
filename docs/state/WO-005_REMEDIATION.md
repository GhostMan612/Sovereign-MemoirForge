# WO-005B — Green-Light Remediation & CI Gate

Closes every finding from `docs/AUDIT_REPORT_WO005.md` (WO-005A) on branch
`feat/wo-005-phase5-remediation-and-ci`. The audit report is committed alongside this remediation.

## P1 closures

| ID | Fix | Evidence |
| --- | --- | --- |
| AUD-P1-01 | Strengthened the pre-existing `.github/workflows/ci.yml` (audit errata: the workflow already existed hidden under `.github/`; it lacked ELF verification and pinned native toolchain). Now triggers on push/pull_request with JDK 17, Python ETL + byte-for-byte seed check, Android SDK 35 + build-tools 35 + NDK 27.0.12077973 + CMake 3.22.1, `testDebugUnitTest lintDebug assembleDebug`, readelf/zipalign 16 KB ELF check, and artifact upload | Local ETL + Gradle + ELF gates below; GitHub Actions run on this branch |
| AUD-P1-02 | Native operations capture `op_epoch` at entry before tokenization/grammar setup and re-check after setup and inside loops; Kotlin engine captures an inference epoch before locking and re-checks after token budgeting, so a stop during setup aborts with `GGUF_CANCELLED` | `jni.cpp` entry-epoch stores; `LlamaCppMemoirEngine` epoch checks; tests `cancelDuringTokenCountingPreventsGeneration`, `nativeCancellationEpochIsAdoptedBeforeSetup` |
| AUD-P1-03 | `ModelStorageManager.installed()` now recomputes SHA-256 over the resident file and rejects size/sidecar/magic/hash mismatches before returning a verified model | Test `tamperedSameSizeModelIsRejectedByInstalledHashVerification`; device cold start loads the verified resident model |

## P2 closures

| ID | Fix |
| --- | --- |
| AUD-P2-01 | README refreshed to post-WO-004 status: native GGUF shipped, Manuscript/export/prose coach documented, deep links and WO-003/WO-004/WO-005 docs listed, Android 16 device clarified |
| AUD-P2-02 | Blueprint corrected to Markdown-only export and persona + recall + current-turn budgeting; roadmap phases marked complete with WO-005 |
| AUD-P2-03 | WO-003 doc annotated: Orb last-route line was a WO-003 behavior removed by WO-004; Settings holds diagnostics |
| AUD-P2-04 | Benchmark doc narrowed to committed artifacts: preceding-run numbers removed; crash/full-log claims now describe only the committed filtered log and JSON |
| AUD-P2-05 | `manifests/assets_manifest.json` rewritten to shipped reality only: procedural orb fallbacks + `drawable/ic_orb.xml` launcher icon; zero `.webp`/`.ogg`/preset-icon references; contract test added. **Correction (2026-12-06, offline-doc-publishing audit R-26):** the "zero `.webp`/`.ogg` references" claim describes the pre-bundle manifest only. The v0.1.0 visual/micro-SFX bundle (`d73a788`) re-added `.webp`/`.ogg` entries by design (splash/tab backgrounds, launcher foreground, micro-SFX), and `manifests/assets_manifest.json` still lists 11 of them on main; the contract test still passes because every referenced file ships. || AUD-P2-06 | Explicit `Locale.ROOT` for deep-link host, preset labels, entity sorting; SHA hex built with locale-free `toString(16)` in persona/model stores |
| AUD-P2-07 | `Application.onTrimMemory` wired through `MemoryPressurePolicy`: RUNNING_LOW/RUNNING_CRITICAL/COMPLETE cancel + unload the resident engine; UI_HIDDEN/BACKGROUND cancel only. `MemoirStudio.unloadEngine()` added |
| AUD-P2-08 | Thread count is part of both Kotlin and native cache keys; changed context/threads cleanly release and reload; status always reflects the resident configuration |
| AUD-P2-09 | Thermal re-checked after token budgeting before generation/distillation; pre-API-29 explicitly reports `THERMAL_STATUS_NONE` (0, no severe signal available) instead of claiming monitoring |
| AUD-P2-10 | Native logging/stderr capture gated by `MEMOIRFORGE_NATIVE_LOGS` (`$<CONFIG:Debug>`): debug = 1, release = 0. Release build verified locally (`assembleRelease` + ELF pass) |
| AUD-P2-11 | Exporter resolves duplicate `real_name` collisions by deterministic precedence PERSON > PLACE > EVENT, and preserves multi-word Title Case word-wise; `C.J.`/`O'Brien`/possessive cases tested |
| AUD-P2-12 | Gap Radar clusters implied birth years within ±1 year, matching `MemoirDatabase` tolerance; boundary test added |
| AUD-P2-13 | Pending SAF export parameters persist via `rememberSaveable` fields; a URI returned without a request now surfaces an error instead of silently dropping |
| AUD-P2-14 | Removed dead production API: `clearSuffixKeepPrefix` (Kotlin + JNI), `allowConcurrentSttAndLlm`, `DeviceConditions.compactDefaults()` |
| AUD-P2-15 | llama.cpp pinned by full commit SHA `b1b770d90d94cad9e9ea5b993bdbc383a522fb28` in `FetchContent_Declare` |
| AUD-P2-16 | `onNewIntent` validates the deep-link destination before stopping audio; unrecognized intents no longer interrupt the current turn |
| AUD-P2-17 | ETL bundled-seed copy is atomic (same-directory staging file + fsync + `os.replace`); app-storage seed copy was already atomic and remains so |

## Regression tests added (11)

- `ModelStorageManagerTest.tamperedSameSizeModelIsRejectedByInstalledHashVerification`
- `LlamaCppMemoirEngineTest.cancelDuringTokenCountingPreventsGeneration`
- `LlamaCppMemoirEngineTest.thermalEscalationDuringBudgetingBlocksGeneration`
- `LlamaCppMemoirEngineTest.changedThreadOrContextConfigurationReloadsWeights`
- `HardwareGateTest.memoryPressurePolicyCancelsAndUnloadsOnlyAtActionableLevels`
- `MemoirStudioTest.unloadEngineReleasesTheResidentEngineForMemoryPressure`
- `MemoirExporterTest.multiwordTitleCaseDuplicatePrecedenceAndPunctuationNamesAreHandled`
- `GapAndContradictionRadarTest.impliedBirthYearsWithinOneYearDoNotConflict`
- `ProjectContractTest.nativeCancellationEpochIsAdoptedBeforeSetup`
- `ProjectContractTest.assetManifestReferencesOnlyShippedAssets`
- `ProjectContractTest.deepLinkValidationPrecedesAudioStopAndTrimMemoryUnloads`

## Final gates — 2026-12-05

```powershell
$env:PYTHONDONTWRITEBYTECODE = '1'
python etl/build_seed_db.py
.\scripts\wo003-build.ps1 -Tasks @('testDebugUnitTest','assembleDebug','lintDebug') -Root 'D:\MemoirForge-WO005'
.\scripts\wo003-verify-elf.ps1 -Root 'D:\MemoirForge-WO005' -Apk 'D:\MemoirForge-WO005\build\app\outputs\apk\debug\app-debug.apk'
.\scripts\wo004-device-smoke.ps1 -Apk 'D:\MemoirForge-WO005\build\app\outputs\apk\debug\app-debug.apk'
```

- **ETL:** exit 0; bundled seed regenerated atomically at 65,536 bytes, byte-identical to the tracked asset; all FTS5 tables verified.
- **JVM tests:** **26 suites / 205 tests / 0 failures / 0 errors / 0 skipped** (194 prior + 11 WO-005B).
- **Lint:** **0 errors**, 11 warnings (`GradleDependency` 7, `UsableSpace` 2, `OldTargetApi` 1, `ChromeOsAbiSupport` 1) — same count as WO-004.
- **Debug APK:** `19,433,252` bytes, SHA-256 `202d35c5441f09104e093dd5834436c9917d872cb690f43401bf0b3ee22b1209`.
- **16 KB ELF:** all 8 packaged arm64 libraries `0x4000`; `zipalign -P 16` passes (debug and release).
- **Release check (extra):** `assembleRelease` succeeds; release native build compiles with `MEMOIRFORGE_NATIVE_LOGS=0` and passes ELF verification.
- **Device:** installed on moto g - 2025 (`ZT4222BMWN`, Android 16/API 36) via `adb -s ZT4222BMWN install -r`; installed `base.apk` SHA-256 matches the debug build. Cold launch verified the resident model through the new startup hash check (load_ms≈1.9 s native after hashing). `docs/qa/wo-004/` evidence was refreshed by this run with the WO-005 APK: 0 fatal crashes, 0 linker errors, 0 SQLite exceptions, empty crash buffer. Debug-build native logs remain enabled by design; release logs are gated off.
- **CI:** `.github/workflows/ci.yml` runs the ETL verification, JVM tests, lint, debug assembly, and 16 KB ELF/zipalign checks on every push and pull request.
