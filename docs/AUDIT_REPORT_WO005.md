# WO-005A — Hostile Read-Only Audit Report

**Base commit:** `82cd7dd43498a9a5794df8548fc09f55162cd33d` (`feat/wo-004-phase4-manuscript-and-ux`, pushed for audit)
**Mode:** Read-only. No production, build, manifest, schema, or script files were modified. This report is the only file created by the audit.
**Method:** Every doc claim was checked against source, schema, manifests, scripts, committed QA artifacts, and git state. No Gradle/device gate was rerun during the audit; WO-004 gate results were treated as claims and reconciled by source/test-artifact inspection.

## Executive verdict

# PASS WITH REMEDIATIONS

No `P0` release-blocking runtime defect was found. The core privacy architecture is sound: backups are disabled and excluded, SQL is parameterized, FTS5 input is token-sanitized, private-path writes are guarded/atomic where it matters, the lexical reference is read-only, utterances are not mutated by polish/export, and the compact GGUF limits are enforced in Kotlin and native code.

The release gate is not yet green-light clean: the existing CI workflow lacked 16 KB ELF verification and pinned native toolchain (see AUD-P1-01 errata), native cancellation has a startup race, and normal model loading trusts the sidecar instead of rehashing the resident GGUF. Those are `P1` remediations, not evidence of a broken shipped flow.

**Counts:** `P0` = 0 · `P1` = 3 · `P2` = 17

## Ranked findings

| ID | Severity | Finding | Primary evidence |
| --- | --- | --- | --- |
| AUD-P1-01 | P1 | Existing CI workflow lacks 16 KB ELF verification and pinned NDK/CMake/build-tools (audit errata: workflow was present in hidden `.github/`; initial inventory glob missed it) | `.github/workflows/ci.yml` at base commit (no readelf/zipalign step; `sdkmanager` installs only platforms/build-tools 34) |
| AUD-P1-02 | P1 | Native stop/cancel can be lost during tokenize/grammar setup because the operation epoch is adopted only after setup | `jni.cpp:317-322`, `jni.cpp:282-288`; `LlamaCppMemoirEngine.kt:159-161` |
| AUD-P1-03 | P1 | Normal startup trusts model sidecar + size + magic and reports the catalog SHA-256 without rehashing the file | `ModelStorageManager.kt:51-62`; `LlamaCppMemoirEngine.kt:94-99` |
| AUD-P2-01 | P2 | README still describes Phase 2 and treats native GGUF as future work | `README.md:5-12`, `README.md:17`, `README.md:32-33` |
| AUD-P2-02 | P2 | Blueprint overclaims EPUB export and recent-turn budgeting | `docs/MASTER_BLUEPRINT.md:20`, `docs/MASTER_BLUEPRINT.md:49` |
| AUD-P2-03 | P2 | WO-003 implementation doc still claims the Orb shows the last route after WO-004 removed it | `docs/WO-003_IMPLEMENTATION.md:104`, `docs/WO-003_IMPLEMENTATION.md:132`; `OrbScreen.kt:67-69` |
| AUD-P2-04 | P2 | Benchmark evidence is incomplete: preceding-run numbers and crash/full-log claims are not in committed artifacts | `docs/benchmarks/wo-003-moto-g-2025.md:117-130`; `docs/benchmarks/wo-003-benchmark.json:14-98` |
| AUD-P2-05 | P2 | `assets_manifest.json` references non-existent orb/SFX/preset-icon assets and is consumed by no code | `manifests/assets_manifest.json:6-35` |
| AUD-P2-06 | P2 | Several locale-sensitive calls use the default locale for protocol, enum, sort, and hash strings | `DeepLinkDestination.kt:13`; `OrbScreen.kt:142`; `ManuscriptScreen.kt:181`; hash formats at `PersonaStore.kt:78`, `ModelStorageManager.kt:98`, `ModelStorageManager.kt:128` |
| AUD-P2-07 | P2 | No `onTrimMemory` pressure response; the ~660 MiB resident model is never voluntarily released under pressure | `MainActivity.kt:176`; `MemoirViewModel.kt:109-114`; `docs/benchmarks/wo-003-moto-g-2025.md:105-106` |
| AUD-P2-08 | P2 | Cached model load ignores a changed CPU-thread count and status can report the requested value instead of the resident one | `LlamaCppMemoirEngine.kt:65-68`; `jni.cpp:216-218` |
| AUD-P2-09 | P2 | Thermal guard is start-of-turn only, and pre-API-29 devices always report thermal status 0 | `DeviceConditions.kt:23-27`; `LlamaCppMemoirEngine.kt:74-77`, `LlamaCppMemoirEngine.kt:175-178`; `jni.cpp:79`, `jni.cpp:339` |
| AUD-P2-10 | P2 | Native logging/stderr capture is compiled into release and exposes the private model path/metadata in logcat | `jni.cpp:98-131`; `docs/qa/wo-004/logcat.txt:41` |
| AUD-P2-11 | P2 | Pseudonym substitution has duplicate-name ambiguity and multiword title-case edge cases | `MemoirExporter.kt:19-22`, `MemoirExporter.kt:36-45`; `schema/memoir_v1.sql:44-52` |
| AUD-P2-12 | P2 | Gap radar and deterministic timeline checks disagree on ±1 birth-year tolerance | `GapRadar.kt:55-66`; `MemoirDatabase.kt:262-268` |
| AUD-P2-13 | P2 | Pending SAF export request is not process-death safe; a returned URI can be silently dropped | `MainActivity.kt:49`, `MainActivity.kt:59-63` |
| AUD-P2-14 | P2 | Dead production API surface remains (native clear-suffix bridge, tier concurrency flag, compact-defaults helper) | `NativeMemoirBridge.kt:20`, `NativeMemoirBridge.kt:38`, `NativeMemoirBridge.kt:61`; `HardwareGate.kt:10-22`; `DeviceConditions.kt:31-35` |
| AUD-P2-15 | P2 | llama.cpp is fetched by mutable tag name rather than full commit SHA | `CMakeLists.txt:13-17` |
| AUD-P2-16 | P2 | Any incoming VIEW intent stops audio before deep-link validation | `MainActivity.kt:168-172` |
| AUD-P2-17 | P2 | ETL replaces the bundled seed with a non-atomic copy | `etl/build_seed_db.py:172-176` |

## Checklist matrix

| # | Area | Result | Basis |
| --- | --- | --- | --- |
| 1 | Doc-vs-code truth reconciliation | **FINDINGS** | Counts, schema, presets, ceilings, routes, and benchmark tables reconcile (see Verified evidence), but README/blueprint/WO-003 stale claims and incomplete benchmark evidence remain |
| 2 | Security & privacy hardening | **FINDINGS** | Backup exclusion, SQL parameterization, FTS sanitization, path guards, atomic persona/model writes, and non-mutating export verified; startup model rehash and native log exposure require remediation |
| 3 | Native JNI, memory & concurrency | **FINDINGS** | Compact limits, serialized native state, lock-free cancel primitive, and debug-only benchmark verified; cancel-startup race, thread-cache mismatch, start-only thermal checks, and no trim response remain |
| 4 | Asset hygiene, locale safety & CI gate | **FINDINGS** | Shipped `res/` assets are referenced and used; `assets_manifest.json` is dead, a few default-locale calls remain, and CI is absent despite a doc claim |
| 5 | Sovereign directives | **VERIFIED** | 71 `.kt` + 1 `.cpp` + 0 `.h` + 2 `.py` = 74 source files, all with the two-line DNA header; no `.gguf`/audio binaries tracked; no production TODOs |

## Detailed findings

### AUD-P1-01 — Existing CI workflow lacks ELF verification and pinned native toolchain

- **Severity:** P1
- **Errata (WO-005B):** The initial audit inventory globbed with hidden files excluded and incorrectly reported no workflow. Verification at remediation time found `.github/workflows/ci.yml` present since WO-001 at the base commit. The finding is therefore rescoped, not withdrawn: the pre-existing workflow already ran the seed ETL with a byte-for-byte bundled-seed comparison, JDK 17 JVM tests, lint, and debug assembly. Its gaps are the ones below. `docs/WO-001_IMPLEMENTATION.md:50` is accurate.
- **Evidence:** Base-commit `.github/workflows/ci.yml` installs only `platform-tools` plus `sdkmanager` packages `platforms;android-35` and `build-tools;34.0.0`; it never installs the pinned NDK `27.0.12077973` or CMake `3.22.1` (AGP auto-download is implicit), its zipalign-capable build-tools are below the `-P 16` floor, and it contains no readelf/`0x4000` LOAD-alignment or `zipalign -P 16` step. Push triggers cover only `main`/`master`/`feat/**` and pull_request only targets `main`/`master`.
- **Scenario:** A CMake/linker change drops 16 KB page alignment (the exact regression WO-003 caught by hand) while CI stays green, shipping a debug APK that would fail Android 15+ 16 KB device requirements. Unpinned NDK/CMake downloads also make the native build non-reproducible and slow/flaky.
- **Required fix:** Strengthen `.github/workflows/ci.yml` to trigger on push and pull_request, retain the ETL + byte-for-byte seed check, install pinned SDK platform 35 / build-tools 35 / NDK `27.0.12077973` / CMake `3.22.1`, run `testDebugUnitTest lintDebug assembleDebug`, and verify every packaged `.so` has `0x4000` LOAD alignment plus `zipalign -c -P 16 4`.

### AUD-P1-02 — Native cancellation can be lost during operation setup

- **Severity:** P1
- **Evidence:** Kotlin cancellation is only `bridge.cancel()` (`LlamaCppMemoirEngine.kt:159-161`), which increments the native epoch. Generation tokenizes and initializes the grammar before adopting the epoch (`jni.cpp:317-322`); prefix encoding tokenizes before adopting it (`jni.cpp:282-288`). Only after adoption do `decode` (`jni.cpp:175`) and the sampling loop (`jni.cpp:340`) observe `aborted()`.
- **Scenario:** The user taps Stop/Home in the narrow window after native entry but before `operation_epoch.store(...)`. The cancel increments `epoch`, setup finishes, the operation stores the new epoch as its own, and suffix prefill/generation proceeds despite the stop. The Kotlin mutex stays held, delaying the next turn or unload.
- **Required fix:** Capture the operation epoch at native entry, before tokenization/grammar setup; treat any mismatch as `GGUF_CANCELLED` before decode and before sampling. Do not re-adopt the epoch after setup. Add a regression test (fake bridge or device timing harness) proving a cancel issued during setup still prevents generation.

### AUD-P1-03 — Startup model integrity trusts the sidecar, not the file bytes

- **Severity:** P1
- **Evidence:** `ModelStorageManager.installed()` checks length, sidecar fields, and GGUF magic, then returns `InstalledModel(spec, target, spec.sha256)` without hashing the file (`ModelStorageManager.kt:51-62`). `LlamaCppMemoirEngine.loadModel` proceeds to `bridge.load` without `verifyHash` (`LlamaCppMemoirEngine.kt:87-99`) and reports the catalog SHA (`LlamaCppMemoirEngine.kt:94-99`). The benchmark harness does this correctly by contrast (`BenchmarkActivity.kt:92`, `BenchmarkActivity.kt:106`).
- **Scenario:** Same-size corruption or tampering that preserves the first four `GGUF` bytes and the sidecar loads as if it were the approved weights, while Settings/status displays the approved SHA-256. Import-time verification (`ModelStorageManager.kt:94-99`) does not close the later startup gap.
- **Required fix:** On the normal load path, recompute and compare SHA-256 before `bridge.load` (or refuse to label the model with the catalog SHA unless verified). Set `modelSha256` from the computed digest. Add a tampered same-size/magic-preserved model test.

### AUD-P2-01 — README is stuck at Phase 2

- **Severity:** P2
- **Evidence:** `README.md:5-12` is headed “Phase 2 Voice Orb” and says native GGUF/KV-prefix “remain WO-003,” but the native engine is shipped (`CMakeLists.txt:13-17`, `jni.cpp:205-380`). `README.md:24` and `README.md:32-33` omit the WO-003/WO-004 implementation docs and Manuscript/export features.
- **Scenario:** A new contributor or auditor following the README concludes there is no GGUF engine or manuscript workbench and may duplicate or mis-audit shipped systems.
- **Required fix:** Refresh the README to the post-WO-004 surface: native GGUF status, Manuscript/export/prose coach, current deep links, WO-003/WO-004 doc links, and the D:-pinned build/device scripts actually used for gates.

### AUD-P2-02 — Blueprint overclaims EPUB and recent-turn budgeting

- **Severity:** P2
- **Evidence:** `docs/MASTER_BLUEPRINT.md:49` promises “Markdown/EPUB export,” but WO-004 ships Markdown only (`MainActivity.kt:59` uses `CreateDocument("text/markdown")`; `MemoirExporter.kt:52-89` renders Markdown). `docs/MASTER_BLUEPRINT.md:20` claims budgeting covers persona + recall + “recent turns,” but `MemoirStudio.kt:133-135` passes only the current `text` as `recentTranscript`; `MemoirLlmEngine.kt:48-49` serializes that single field.
- **Scenario:** Release planning assumes EPUB parity and multi-turn context that the product does not have; interview quality expectations are set against history the model never receives except through FTS recall.
- **Required fix:** Amend the blueprint to Markdown-only export (or schedule EPUB explicitly as future work), and either include a bounded recent-transcript window in `InterviewTurnContext` or correct the budgeting claim to persona + recall + current turn.

### AUD-P2-03 — WO-003 doc claims an Orb last-route readout WO-004 removed

- **Severity:** P2
- **Evidence:** `docs/WO-003_IMPLEMENTATION.md:104` and `docs/WO-003_IMPLEMENTATION.md:132` say the Orb shows the last route. WO-004 intentionally removed it; current `OrbScreen.kt:67-69` shows only the engine badge, and no UI file reads `lastTurnEngine`.
- **Scenario:** Support/QA looks for a route readout on the Orb that no longer exists and misdiagnoses fallback behavior.
- **Required fix:** Annotate the WO-003 doc as superseded by WO-004 for Orb telemetry, or update those lines to say route diagnostics live in Settings.

### AUD-P2-04 — Benchmark evidence cannot fully support its caveats

- **Severity:** P2
- **Evidence:** Final benchmark numbers reconcile exactly between `docs/benchmarks/wo-003-moto-g-2025.md:60-110` and `docs/benchmarks/wo-003-benchmark.json:14-98`. However, `docs/benchmarks/wo-003-moto-g-2025.md:128-130` cites a preceding `1.4 s` load / `8.7 s` prefix run that appears in no committed JSON/log, and `docs/benchmarks/wo-003-moto-g-2025.md:117-122` makes crash/full-buffer claims while only the JSON and filtered native log are committed (`docs/benchmarks/wo-003-moto-g-2025.md:3-5`). The script writes full/crash logs only to the D: evidence directory (`scripts/wo003-benchmark.ps1:41-44`).
- **Scenario:** A future auditor cannot reproduce the variance caveat or verify the “full buffer” SQLite claim from repository artifacts alone.
- **Required fix:** Commit the preceding run’s JSON/filtered log (or delete the sentence), and commit sanitized crash/full-log excerpts or narrow the log-check wording to the artifacts actually preserved.

### AUD-P2-05 — `assets_manifest.json` points at assets that do not exist

- **Severity:** P2
- **Evidence:** `manifests/assets_manifest.json:6-35` references five `.webp` orb visuals, three `.ogg` SFX files, and four `ic_preset_*.xml` icons. The shipped resources are only `res/drawable/ic_orb.xml`, `res/values/colors.xml`, `res/mipmap-anydpi/ic_launcher.xml`, and `res/xml/data_extraction_rules.xml`; `assets/` contains only `lexical_seed.db` (plus Gradle-generated reference assets). No code references those filenames; `README.md:27` nevertheless presents the manifest as the visual/SFX contract, and `android/app/build.gradle.kts:7-12` does not even sync this manifest into the APK.
- **Scenario:** A maintainer wires the manifest into the UI/loader and ships broken asset lookups, or audits “missing media” that was never implemented. The live UI uses procedural Compose gradients instead (`OrbScreen.kt:72-88`).
- **Required fix:** Either add the real assets plus a loader and existence contract test, or rewrite the manifest to describe the actual procedural orb/no-SFX behavior and stop calling it a shipped asset contract.

### AUD-P2-06 — Default-locale casing/formatting on protocol and hash strings

- **Severity:** P2
- **Evidence:** `DeepLinkDestination.kt:13` uses `lowercase()` with no locale; `OrbScreen.kt:142` uses bare `lowercase()`/`uppercase()` for preset labels; `ManuscriptScreen.kt:181` sorts by bare `lowercase()`; SHA-256 hex is built with default-locale `"%02x".format(...)` at `PersonaStore.kt:78` and `ModelStorageManager.kt:98`, `ModelStorageManager.kt:128` (plus debug/test copies).
- **Scenario:** Under a Turkish locale, an upper-case deep-link host such as `MANUSCRIPT` lowercases with a dotless `ı` and fails routing; hash formatting depends on default-locale Formatter behavior for a security comparison string.
- **Required fix:** Use `Locale.ROOT` for host matching, enum labels, sort keys, and hash hex encoding. Keep `Locale.getDefault()` only where user speech language is intended (`AndroidVoiceEngines.kt:113`, `AndroidVoiceEngines.kt:149`, `AndroidVoiceEngines.kt:239`).

### AUD-P2-07 — No memory-pressure teardown for the resident model

- **Severity:** P2
- **Evidence:** There is no `onTrimMemory` override in the app. `MainActivity.kt:176` stops audio/inference on stop, and `MemoirViewModel.kt:109-114` cancels inference and stops voice/player, but nothing unloads the GGUF context. WO-003 measured `676468 KiB` peak RSS (`docs/benchmarks/wo-003-moto-g-2025.md:105-106`).
- **Scenario:** The app is backgrounded under memory pressure while retaining a two-thirds-GiB resident model, increasing low-memory-kill risk and cold-restart cost precisely when the system is struggling.
- **Required fix:** Handle `onTrimMemory` explicitly: cancel inference promptly on UI-hidden/background trim levels and unload the native engine at `TRIM_MEMORY_COMPLETE` (or document an intentional residency trade-off with a measured rationale). Ensure unload cannot deadlock with in-flight generation (native unload already increments the epoch before locking, `jni.cpp:376-380`).

### AUD-P2-08 — Cached load ignores thread-count changes

- **Severity:** P2
- **Evidence:** Kotlin returns early when path + context match, ignoring `cpuThreads`, then copies the requested thread count into status (`LlamaCppMemoirEngine.kt:65-68`). Native has the same blind spot: cached-load return checks path + context only (`jni.cpp:216-218`), while the resident context keeps the original `n_threads` (`jni.cpp:241-242`).
- **Scenario:** A caller requests 1 thread after a 2-thread load; status reports 1 while inference still runs on 2. The compact ceiling is not violated, but telemetry and thermal expectations are wrong.
- **Required fix:** Include threads in both cache keys (reload on change) or reject/report the resident thread count truthfully. Add a lifecycle test for load(2) → load(1).

### AUD-P2-09 — Thermal guard is start-only and absent below API 29

- **Severity:** P2
- **Evidence:** Load and turn entry check severe thermal (`LlamaCppMemoirEngine.kt:74-77`, `LlamaCppMemoirEngine.kt:175-178`, `LlamaCppMemoirEngine.kt:218-221`), but generation can run up to the 60 s deadline (`jni.cpp:26`, `jni.cpp:339`) with an abort callback that checks only the cancel epoch (`jni.cpp:79`). `DeviceConditions.kt:23-27` returns thermal status `0` below Android Q, while `android/app/build.gradle.kts:22` sets `minSdk = 26`.
- **Scenario:** A device crosses into severe thermal after turn start and keeps inferring; an API 26–28 device never trips the guard at all. The Moto G target (Android 16) is unaffected today, but the supported-range claim is broader than the guard.
- **Required fix:** Re-check thermal during generation (abort callback or periodic native check) and provide a pre-Q fallback (battery/thermal signal) or raise the documented minimum/fail closed when thermal state is unknown.

### AUD-P2-10 — Release builds log native metadata and hijack stderr

- **Severity:** P2
- **Evidence:** `native_log` forwards info-level llama/ggml logs unconditionally (`jni.cpp:98-103`), and `capture_stderr` permanently `dup2`s process stderr into a logcat thread on first load (`jni.cpp:105-131`). Release flags add no log gate (`CMakeLists.txt:8-9`). Committed evidence shows the disclosure: `docs/qa/wo-004/logcat.txt:41` logs the private model path `/data/user/0/com.sovereign.memoirforge/files/models/qwen2.5-0.5b-instruct-q4_k_m.gguf`. No memoir text was found in Kotlin/native logs — timings and load metadata only.
- **Scenario:** Release logcat/bug reports collected by the user or tooling leak private storage layout and any future native stderr content. Permanent stderr redirection can also surprise other libraries.
- **Required fix:** Gate native logging and stderr capture by build type (debug-only), raise the release llama log level to WARN/ERROR, and sanitize file paths even in debug.

### AUD-P2-11 — Pseudonym substitution edge cases: duplicate names and multiword case

- **Severity:** P2
- **Evidence:** The schema permits the same `real_name` under different types (`schema/memoir_v1.sql:44-52`, `UNIQUE(type, real_name)`), but `PseudonymSubstitutor` collapses by lowercase real name and keeps the lowest-id entity (`MemoirExporter.kt:19-22`). Its title-case branch requires no later uppercase letters (`MemoirExporter.kt:42-44`), so a multiword proper name such as “John Doe” falls through to the stored pseudonym as-is.
- **Scenario:** PERSON “John” → “Jack” (id 1) and PLACE “John” → “Johntown” (id 2): every exported “John” becomes “Jack,” including place references. Separately, “John Doe” with a lower-case stored pseudonym “jd” exports as “jd” mid-sentence-start instead of a title-cased form. Possessives and regex metacharacters are handled correctly by escaping/boundaries (`MemoirExporter.kt:23-33`; test `MemoirExporterTest.kt:50-59` covers `John Doe's`), but those edges lack explicit `C.J.`/`O'Brien` tests.
- **Required fix:** Define and test an ambiguity policy for same-name/different-type entities (type-aware context, explicit UI warning, or fail-closed choice), implement word-wise case preservation, and add `C.J.`, `O'Brien`, possessive, and duplicate-name tests.

### AUD-P2-12 — Radar and deterministic checks disagree on birth-year tolerance

- **Severity:** P2
- **Evidence:** `GapRadar.kt:55-66` groups mentions by exact implied birth year (`year - age`) and flags any adjacent difference. `MemoirDatabase.kt:262-268` allows a ±1-year tolerance for the same age/year math.
- **Scenario:** “age 20 in 1990” (1970) and “age 30 in 2001” (1971) are consistent within birthday ambiguity and not flagged by the interviewer, yet the Manuscript radar presents a contradiction — training the user to distrust the radar.
- **Required fix:** Align the two implementations: cluster implied birth years within the same ±1 tolerance in `GapRadarBuilder`, or document/test why the radar is intentionally stricter and label its cards approximate.

### AUD-P2-13 — SAF export request does not survive process death

- **Severity:** P2
- **Evidence:** `MainActivity.kt:49` stores `pendingExport` in plain `remember`, and the picker callback silently does nothing when it is null (`MainActivity.kt:59-63`).
- **Scenario:** The user taps export, Android kills the process while the system picker is frontmost, and the user returns with a chosen destination — no file is written and no error is shown.
- **Required fix:** Persist the pending request across recreation/process death (saveable state or ViewModel `SavedStateHandle`) and surface an error if a URI returns without a matching request.

### AUD-P2-14 — Dead production API surface

- **Severity:** P2
- **Evidence:** `clearSuffixKeepPrefix` is declared and implemented (`NativeMemoirBridge.kt:20`, `NativeMemoirBridge.kt:38`, `NativeMemoirBridge.kt:61`; native `jni.cpp:303-308`) but has no production caller — generation trims inside native code (`jni.cpp:321`, `jni.cpp:365-367`). `HardwareTier.allowConcurrentSttAndLlm` (`HardwareGate.kt:10-22`) is read only by `HardwareGateTest.kt:18`. `DeviceConditions.compactDefaults()` (`DeviceConditions.kt:31-35`) has no caller.
- **Scenario:** Dead surface implies concurrency/trim capabilities that are not wired, inviting future misuse (e.g., concurrent STT+LLM on a “standard” tier).
- **Required fix:** Remove the unused bridge method/flag/helper, or wire them with production callers and tests. Keep repository CRUD methods that are exercised by tests out of this cleanup unless intentionally pruned.

### AUD-P2-15 — llama.cpp fetched by tag name, not commit SHA

- **Severity:** P2
- **Evidence:** `CMakeLists.txt:13-17` uses `GIT_TAG v1.0.0-b12359-b1b770d` with shallow clone. The full commit is known and documented (`docs/WO-003_IMPLEMENTATION.md:34`).
- **Scenario:** A retargeted/moved tag or compromised remote silently changes the native supply chain between builds; shallow tag fetches also weaken reproducibility evidence.
- **Required fix:** Pin `GIT_TAG` to the full commit SHA `b1b770d90d94cad9e9ea5b993bdbc383a522fb28` (and consider vendoring or a hash-verified tarball for offline CI).

### AUD-P2-16 — Unvalidated deep links stop audio

- **Severity:** P2
- **Evidence:** `MainActivity.kt:168-172` calls `model.stopAudio()` before checking whether `DeepLinkDestination.fromUri(...)` recognizes the intent.
- **Scenario:** Any app sending `memoirforge://unknown` (the activity is exported for deep links, `AndroidManifest.xml:24-61`) interrupts recording/playback/inference while changing nothing — a trivial cross-app denial of the current voice turn.
- **Required fix:** Validate the destination first; stop audio only for recognized destinations (or when the destination actually changes).

### AUD-P2-17 — ETL bundled-seed copy is not atomic

- **Severity:** P2
- **Evidence:** The ETL builds `etl/out/lexical_seed.db`, then `shutil.copyfile` truncates/replaces the tracked bundled asset in place (`etl/build_seed_db.py:172-176`).
- **Scenario:** Interruption or disk failure mid-copy leaves a corrupt tracked `lexical_seed.db`; the app’s startup `quick_check` (`LexicalRefDatabase.kt:12`) then fails closed and the working tree carries a broken binary.
- **Required fix:** Copy to a same-directory temporary file, fsync, `os.replace` into place, and verify size/SHA-256 before reporting success.

## Verified evidence (nochalance-free zone)

### Doc-vs-code reconciliation — verified core numbers

- **Tests:** 170 `@Test` annotations in 25 test files expand to the claimed **194 executions / 26 suites**: `OrbTransitionTest` is a parameterized class (`OrbStateMachineTest.kt:11-13`) with 25 cases (`OrbStateMachineTest.kt:50-54`), and its sibling `OrbStateMachineTest` (`OrbStateMachineTest.kt:57`) is the 26th suite. Matches `docs/WO-004_IMPLEMENTATION.md:108-120`.
- **Schema:** Memoir DB has 7 tables + 2 FTS5 virtual tables + 6 triggers (`schema/memoir_v1.sql:4-114`); ProjectContractTest pins 6 memoir triggers / 2 virtual tables (`ProjectContractTest.kt:33-40`). Lexical DB has 5 tables + 1 FTS5 virtual table + 1 trigger (`schema/lexical_ref_v1.sql:4-51`). Bundled seed measured at 65,536 bytes with 20 lexemes / 14 synonyms / 13 crutches / 12 prompts.
- **Presets:** `PORCH`, `INVESTIGATIVE`, `SENSORY`, `CHRONOLOGICAL` agree across `schema/memoir_v1.sql:7`, `Models.kt:6`, and `docs/MASTER_BLUEPRINT.md:31-34`.
- **Deep links:** five manifest hosts (`AndroidManifest.xml:32-61`) map in `DeepLinkDestination.kt:13-18`; path/user-info/external schemes are rejected (`DeepLinkDestination.kt:11-12`, `DeepLinkDestinationTest.kt:16-25`).
- **Ceilings:** 1.1 GB / 2048 ctx / 2 threads agree at `HardwareGate.kt:12-17`, `LlamaCppMemoirEngine.kt:293-298`, `ModelStorageManager.kt:168`, and `jni.cpp:22-25`. Approved model size/SHA agree at `ModelStorageManager.kt:30-34`, `scripts/download_benchmark_model.py:11-13`, and benchmark JSON `docs/benchmarks/wo-003-benchmark.json:6-8`.
- **Benchmark tables:** every number in `docs/benchmarks/wo-003-moto-g-2025.md:60-110` matches the JSON run record (`docs/benchmarks/wo-003-benchmark.json:14-98`), including `model_load_count = 1` throughout and thermal status 1. The Hugging Face model URL was live at audit time; no production TODOs were found (the only `TODO` hit is a negative assertion in `InterviewGrammarTest.kt:38`).

### Security & privacy — verified controls

- **Backup:** `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `dataExtractionRules` excluding all nine domains for both cloud backup and device transfer (`AndroidManifest.xml:17-19`, `data_extraction_rules.xml:3-24`); enforced by `ProjectContractTest.kt:14-31` and `ProjectContractTest.kt:42-57`.
- **Permissions/no network:** only `RECORD_AUDIO` and microphone foreground-service permissions; no `INTERNET` (`AndroidManifest.xml:3-5`). The sole network-adjacent path is the user-initiated Android speech-pack download (`AndroidVoiceEngines.kt:166-191`), which sends only a language intent to the system provider.
- **SQL:** all Memoir/Lexical values are bound with `?` placeholders (e.g., `MemoirDatabase.kt:88-92`, `MemoirDatabase.kt:200-207`, `LexicalRefDatabase.kt:39-40`); the only string interpolation is FTS term quoting after token extraction to letters/digits (`SqlStore.kt:59-62`), so inputs like `"foo OR ("` become inert quoted terms and cannot inject or throw a MATCH syntax error. The one concatenated SQL fragment is a static boolean branch (`MemoirDatabase.kt:301-304`).
- **Path traversal:** player requires canonical parent + `.m4a` (`AudioVaultPlayer.kt:24-27`); recovery requires canonical parent + strict filename (`AudioVaultRecovery.kt:18-21`); model `isManaged` compares canonical parents (`ModelStorageManager.kt:131-135`); recorder names are numeric (`AudioVaultRecorder.kt:33-36`) with `createNewFile` collision refusal (`AudioVaultRecorder.kt:63-65`).
- **Atomic writes:** persona files + recovery journal (`PersonaStore.kt:83-95`), model import staging/fsync/atomic move (`ModelStorageManager.kt:68-114`), metadata sidecar (`ModelStorageManager.kt:137-149`), and startup seed copy (`MemoirApplication.kt:34-38`).
- **Logcat:** no `android.util.Log` in main Kotlin sources; native logs carry timings/metadata only (`jni.cpp:102`, `jni.cpp:256-257`, `jni.cpp:293-295`, `jni.cpp:359-361`). Debug benchmark logs canned report text only (`BenchmarkActivity.kt:201`). See AUD-P2-10 for the residual private-path exposure.
- **Exporter:** longest-match ordering, `Regex.escape`, and letter/digit boundaries (`MemoirExporter.kt:19-33`); possessive behavior is tested (`MemoirExporterTest.kt:54-58`); export operates on a snapshot with snapshot-equality proof (`MemoirExporterTest.kt:68-87`).
- **Lexical isolation:** bundled driver opens read-only (`BundledSqlConnection.kt:12-15`, `MemoirApplication.kt:39`) plus `PRAGMA query_only` (`LexicalRefDatabase.kt:11`); analyzer test proves seed hash and memoir snapshot unchanged (`ProseCoachAnalyzerTest.kt:86-100`).

### Native/JNI — verified controls

- **Serialization/cancel:** one native mutex serializes load/prefix/count/generate/trim/unload (`jni.cpp:27`, `jni.cpp:208`, `jni.cpp:267`, `jni.cpp:276`, `jni.cpp:313`, `jni.cpp:378`); cancel is lock-free atomic (`jni.cpp:28-29`, `jni.cpp:373`) and unload increments the epoch before locking (`jni.cpp:376-380`), so there is no lock-order deadlock. Kotlin serializes engine calls with its own mutex (`LlamaCppMemoirEngine.kt:28`, `LlamaCppMemoirEngine.kt:45`, `LlamaCppMemoirEngine.kt:136`).
- **UTF-8:** JNI crosses as length-delimited byte arrays, never modified-UTF-8 strings (`jni.cpp:48-62`; `NativeMemoirBridge.kt:29-52`); native JSON escapes quotes/backslashes/controls (`jni.cpp:64-73`).
- **Compact enforcement:** Kotlin validates context/threads/size/thermal before load (`LlamaCppMemoirEngine.kt:40-44`, `LlamaCppMemoirEngine.kt:70-78`) and thermal before each turn/distill (`LlamaCppMemoirEngine.kt:175-178`, `LlamaCppMemoirEngine.kt:218-221`); native re-validates config, file size, batch, GPU layers, and context overflow (`jni.cpp:210-215`, `jni.cpp:230-245`, `jni.cpp:316-320`).
- **Benchmark isolation:** `BenchmarkActivity` exists only under `src/debug/` with a debug-source-set manifest (`android/app/src/debug/AndroidManifest.xml:4-12`); no main-source-set reference exists. It cannot ship in release builds.

### Sovereign directives — verified

- Header sweep: **74/74** `.kt`/`.cpp`/`.h`/`.py` files carry the exact two-line Sovereign DNA header (71 Kotlin, 1 C++, 0 headers, 2 Python); enforced by `ProjectContractTest.kt:59-69`.
- Git hygiene: no tracked `.gguf`, `.m4a`, `.mp3`, `.ogg`, or `.wav` files; `*.gguf/*.m4a/*.ogg/*.wav` and `/memoir_vault/` are gitignored (`.gitignore:14-22`). The only tracked database binary is the intended `android/app/src/main/assets/lexical_seed.db`.

## Required remediation order for WO-005B

1. **AUD-P1-01** — Strengthen the existing CI workflow with pinned native toolchain and 16 KB ELF verification (see errata in the finding).
2. **AUD-P1-02** — Fix native cancel adoption timing; add a regression test.
3. **AUD-P1-03** — Rehash-verify the model on the normal load path; stop reporting unverified catalog SHA.
4. **AUD-P2-01…04** — Refresh README/blueprint/WO-003 stale claims; complete benchmark evidence.
5. **AUD-P2-05…17** — Asset manifest, locale, trim/thermal/thread/logging hardening, pseudonym/radar edges, export state, dead API, supply-chain pin, deep-link validation, and atomic ETL copy — each with its named test where one is specified above.

*End of WO-005A audit. No code was edited; remediation awaits authorization.*
