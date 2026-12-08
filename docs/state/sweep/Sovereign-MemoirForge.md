# Sovereign-MemoirForge — full-repo sweep audit

- **Repo:** `GhostMan612/Sovereign-MemoirForge` (public; offline voice-journal app, `com.sovereign.memoirforge`; MIT)
- **Main SHA audited:** `fb61131e068e376c587fff98f3a6ffdf2afded6a` — "gguf(documents): revert root re-point; migrate root folder back to Documents (#41)"
- **Verified live:** `gh api repos/GhostMan612/Sovereign-MemoirForge/branches/main` → `fb61131e068e376c587fff98f3a6ffdf2afded6a`; local clone `~/workspace/repos/Sovereign-MemoirForge` at the same SHA, `main` 0/0. Zero open PRs, zero open issues (verified via `gh api`).
- **Date:** 7 Dec 2026
- **Method:** Read-only. Handbook-lens audit in the vault reverse-audit style (findings G-1..G-13 precedent): domains mapped to the tuned notes under `~/workspace/research_notes/` (read first) and the placed books under `docs/handbooks/` on main; code and docs checked against those sets, with every claim verified against the file at the audited SHA. No code changes, no commits, no pushes, no PRs, no merges, no builds, no fetch/pull/checkout. Read-only git shapes only (`rev-parse`, `log`). Nothing was run inside `~/workspace/sovereign-memoirforge-wt-pr3` (left mid-rebase; untouched) or on the diverged `backup/p0-quiesce` branch (ahead 5 / behind 15; Glenn's call, untouched).
- **Counts:** **BLOCKER 1 · MAJOR 3 · MINOR 11 · Total 15**

## Findings table

| ID | Sev | Finding (one line) | Fix shape |
|----|-----|--------------------|-----------|
| MF-1 | BLOCKER | `targetSdk`/`compileSdk` 35 — Play requires API 36 since 31 Aug 2026; extension ended 1 Nov 2026 | Code (bump + Android 16 behaviour testing) + device leg |
| MF-2 | MINOR | Qwen2.5 catalog `downloadUrl` is a bare repo page, not a file URL; untested | Code (one line + test pin) |
| MF-3 | MAJOR | Binary backup is DB-only and has no UI entry point; `MediaBundle` (FULL_WITH_MEDIA) never wired; cross-device restore leaves absolute old-device `audio_path` values | Code (wire P5 + UI) + Glenn decision (D6 scope) |
| MF-4 | MAJOR | No release build exists: no release block, no R8/minify, no signing, no `mapping.txt`; CI only builds debug | Code + workflow-scope (signing) |
| MF-5 | MAJOR | At-rest-encryption spec Option B prescribes `EncryptedFile` — the whole Jetpack Security Crypto library is deprecated (1.1.0-alpha07, Apr 2025) | Spec-only correction before any M-05 build |
| MF-6 | MINOR | Model downloader has no HTTPS-scheme enforcement and no response-code check; repo has no `network_security_config` / `usesCleartextTraffic="false"` anywhere | Code |
| MF-7 | MINOR | No `FLAG_SECURE` — journal content visible in Recents/screenshots | Code (one line) |
| MF-8 | MINOR | Five `memoirforge://` deep-link filters, `BROWSABLE`, exported activity, no verification; any app can fire them | Code |
| MF-9 | MINOR | No `libs.versions.toml`; pins stale (AGP 8.7.2, Kotlin 2.0.21, Compose BOM 2024.10.01, NDK r27, CMake 3.22.1) | Code |
| MF-10 | MINOR | CI gaps: tag-pinned actions (not SHA-pinned), no `paths:` filter, no `concurrency`, no release lint, Kover artifact not uploaded, no instrumented tests | Workflow-scope (Glenn's browser/laptop; token cannot touch workflows) |
| MF-11 | MINOR | JNI hardening unverified: no `-D_FORTIFY_SOURCE`, stack-protector, or RELRO/NOW flags in CMakeLists; CI checks 16 KB alignment only | Code + CI |
| MF-12 | MINOR | `docs/REPO_STATE.md` stale (head `3b7da70` vs `fb61131`); `docs/handbooks/README.md` backup section claims "no binary backup" — `BackupRestoreManager` shipped in round 1 (PR #10) | Doc refresh |
| MF-13 | MINOR | No QA D15 run record for current main; latest record is `2026-12-06_a41024b…json` | Process (record a run per merge) |
| MF-14 | MINOR | Compose Pack 1–3 half-adopted: no `installSplashScreen()`, no Canvas orb, zero `Canvas`/`drawWithCache`/`RuntimeShader` in `ui/` | Code (Glenn sequencing call) |
| MF-15 | MINOR | `HardwareTier.TIER_8GB_STANDARD.cpuThreads = 4` is dead/misleading — every load path clamps to 2 | Code (one line) |

## Full findings

### MF-1 — BLOCKER — `targetSdk`/`compileSdk` 35 cannot be submitted to Play
- **Evidence:** `android/app/build.gradle.kts:21,27-28` — `compileSdk = 35`, `targetSdk = 35`; `.github/workflows/ci.yml` installs `platforms;android-35` only. Play requirement (verified against Android Developers, "Meet Google Play's target API level requirement", and Play Console Help): since **31 Aug 2026** new apps and app updates must target Android 16 (API 36); the one-time extension ran to **1 Nov 2026**, which has passed. An app at 35 stays listed for existing users but no new version can be published.
- **Handbook:** Gradle KTS / NDK / 16 KB book, Pack 9 (release gates); the book's own placement note (`docs/handbooks/README.md`, C7) already flags that the book "never names the Play deadlines the audit supplies: API 36 required since 31 Aug 2026" — the deadline is real and now past.
- **Fix shape:** Code (VM-buildable): bump `compileSdk`/`targetSdk` to 36, update SDK packages in CI, then test the Android 16 behaviour changes (edge-to-edge, predictive back, 16 KB page-size enforcement is already covered by the existing ELF gate). Device leg on the Moto G 2025 (Android 16) to verify. Note the 16 KB rule also hardens 1 Feb 2027 (updates that do not support 16 KB pages cannot be released) — the repo's 16 KB gate is an asset here, but it only runs on the debug APK (see MF-4).
- **Caveat:** App is `0.1.0-alpha`, unpublished (`versionName = "0.1.0-alpha"`); the block bites at first Play submission, not at runtime.

### MF-2 — MINOR — Qwen2.5 catalog `downloadUrl` is a bare repo page, not a file
- **Evidence:** `android/app/src/main/kotlin/com/sovereign/memoirforge/ai/ModelStorageManager.kt:61` — `downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF"` (no `/resolve/<revision>/<file>.gguf`). The correct form is proven inside this repo by `scripts/download_benchmark_model.py:13-14`: `https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_k_m.gguf` — and the catalog's own `sourceRevision` (`9217f5db…`) matches that script's `REVISION`. The Qwen3.5 entry (line 48) has the correct `/resolve/main/…` form.
- **Why only MINOR:** the live download path never uses it — `MemoirStudio.downloadSharedModel()` (`core/MemoirStudio.kt:209-232`) downloads only `ModelCatalog.default` (Qwen3.5). The bad URL is reachable only if a future path downloads a non-default catalog entry (the suggester's `DOWNLOAD` action shape) or another consumer reads the catalog. It also fails closed if ever used: the HTML repo page would fail the size + SHA-256 check in `SharedGgufDownloader.verifyTemp`. The test gap is the real rot vector: `ModelCatalogTest.kt` pins Qwen2.5's `fileName`/`sizeBytes` but **not** its `downloadUrl` (unlike the Qwen3.5 test, which pins the URL).
- **Handbook:** Local AI book (catalog pinning: every approved entry needs a pinned file, size, SHA-256, revision, *and* URL).
- **Fix shape:** Code — one-line URL fix + extend `qwen25_0_5BStaysApprovedButNotDefault` to assert the URL.

### MF-3 — MAJOR — Binary backup exists but is DB-only, unwired, and has no UI
- **Evidence:**
  - `BackupRestoreManager.exportTo()` (`data/BackupRestoreManager.kt:141-171`) zips only `memoir.db` + `manifest.json`. `extractArchive()` (`:322-332`) rejects any entry that is not those two ("P5 extends this allowlist with `media/<sha256>.m4a`" — a future, not a present).
  - `MediaBundle` (`data/MediaBundle.kt`) implements the full media mechanism — `collectLiveMedia`, `restoreMedia`, `rewriteAudioPaths`, `pruneOrphans`, `BackupScope.FULL_WITH_MEDIA` — but has **zero callers** anywhere in `android/` (verified by search). Its own header says it is "the mechanism P1's `BackupRestoreManager` calls once this branch rebases onto it" — the rebase wiring never landed.
  - `MemoirViewModel.exportBackup()` / `restoreBackup()` (`ui/MemoirViewModel.kt:210,237`) have **zero callers** — both carry the comment "The SAF picker + button that calls this is a follow-up; this is the mechanism."
  - Consequence: a DB-only backup restored on a fresh device keeps absolute old-device `audio_path` values (`/data/data/com.sovereign.memoirforge/files/memoir_vault/audio/…`); nothing rewrites them (`rewriteAudioPaths` is unwired), so every restored utterance's clip is dangling — `MediaBundle.resolvePlaybackPath` / `AudioVaultPlayer` confinement returns null for them. The voice clips — the primary source for a voice-first memoir, and the most irreplaceable asset — are silently absent from the user's only off-device copy.
  - This is acute because the app deliberately has no other copy: `allowBackup="false"` + extraction rules excluding every domain (verified, see "Verified compliant" below).
- **Handbook:** Offline Backup/Restore book, Pack 1 (human-readable export *alongside* binary backup) + P5/BR-07 (media portability). The placement note's "Missing: no binary backup of any kind" is itself stale (see MF-12) — the backup half-shipped; the media half and the UI half did not.
- **Fix shape:** Code (VM-buildable): wire `MediaBundle` into `exportTo`/`restore` behind the `BackupScope` toggle + add the SAF picker/button call sites. **Plus Glenn decision:** D6 scope (Database Only vs Full + Media) and KDF choice for the encrypted `.sbk` (see already-covered). The UI should also state the scope in the success reply — today's reply ("Backup written. Keep the file somewhere safe…") does not say audio is excluded.

### MF-4 — MAJOR — No release build exists at all
- **Evidence:** `android/app/build.gradle.kts` has no `buildTypes { release { … } }` block, no `isMinifyEnabled`, no `proguardFiles`, no signing config; no `proguard-rules.pro` in the repo; CI (`.github/workflows/ci.yml`) runs only `testDebugUnitTest lintDebug assembleDebug` and the 16 KB ELF gate runs only on `app-debug.apk`. No `mapping.txt` is archived anywhere.
- **Handbook:** Gradle book Pack 4 (R8: `proguard-android-optimize`, `isShrinkResources`, `@Keep` on JNI callbacks, `mapping.txt` archive) + Pack 7 (signing/Bundletool, Upload Key) + Pack 9 (release gates); Security book Pack 3/9 (`lintVitalRelease`, R8 log stripping, `apksigner verify`).
- **Why it matters here specifically:** the day a minified release exists, R8 can strip the `NativeMethods` JNI bridge (`ai/NativeMemoirBridge.kt:59` `external fun load…`) — the book's `@Keep`-on-JNI-callbacks rule is the protection, and it is unadopted. The 16 KB gate has also never seen the artifact that would ship.
- **Fix shape:** Code for the build config (VM-buildable); workflow-scope for signing — the Upload Key holder decision and any keystore handling need Glenn's browser/laptop (token on this VM cannot touch `.github/workflows/*`).

### MF-5 — MAJOR — Encryption spec prescribes a deprecated API (correct the spec before M-05 is built)
- **Evidence:** `docs/specs/at-rest-encryption.md` §2 Option B (and the §9 recommendation chain, "Option A first, then Option B for the clips") prescribes Jetpack Security `EncryptedFile` (AES-256-GCM, per-file key from a Keystore master key) for the audio clips. Verified against Android Developers (`androidx.security.crypto` reference) and the Jetpack Security release notes: **every API in `androidx.security:security-crypto` — `EncryptedFile`, `EncryptedSharedPreferences`, `MasterKey` — was deprecated in 1.1.0-alpha07 (April 2025)** "in favour of existing platform APIs and direct use of Android Keystore"; 1.1.0 (30 Jul 2025) is the final release. Google's stated replacement for `EncryptedFile` is plain `java.io.File` with your own Keystore-backed encryption.
- **Handbook:** Android Security book Pack 5 (SQLCipher + Tink `StreamingAead` for temp exports); durable correction: EncryptedSharedPreferences deprecated → DataStore + Tink + Keystore. The spec's Option B predates the deprecation becoming widely known; its Option A (SQLCipher + Keystore) is unaffected.
- **Fix shape:** Spec-only — rewrite Option B around Tink `StreamingAead` (or direct Keystore AES-GCM streaming) before any M-05 build starts; no code to change today because M-05 itself is unbuilt (plaintext `memoir.db` + AAC clips, no SQLCipher/Tink/DataStore dependency in `build.gradle.kts` — that half stays decision-gated, see already-covered).

### MF-6 — MINOR — Downloader: no HTTPS enforcement, no response-code check; no network security config
- **Evidence:** `SharedGgufDownloader.downloadToTemp()` (`ai/SharedGgufDownloader.kt:97-124`) casts `URL(spec.downloadUrl).openConnection()` to `HttpURLConnection` with no scheme check, no explicit `responseCode` check (a 404 surfaces as a `FileNotFoundException` from `getInputStream()`, misleading), and relies on default redirect-following. No `network_security_config` exists: no `android:networkSecurityConfig` attribute and no `usesCleartextTraffic` attribute in `AndroidManifest.xml`; the only file under `res/xml/` is `data_extraction_rules.xml`.
- **Why only MINOR:** both catalog URLs are `https`, and the SHA-256 + exact-size verification (`verifyTemp`) means a tampered or wrong-body download fails closed and never lands in the shared folder. The gap is defence-in-depth, not a live leak.
- **Note on the handbook correction:** the durable correction says `network_security_config` governs only the platform stack, not OkHttp clients built without a hardened spec — here the *only* HTTP client **is** the platform stack (`HttpURLConnection`), so a config would actually govern it. Security book Pack 2.
- **Fix shape:** Code — assert `https` scheme in `download()`/`fetchToTemp`, check `responseCode` (200/206) explicitly, add a release `network_security_config.xml` with `cleartextTrafficPermitted="false"`.

### MF-7 — MINOR — No `FLAG_SECURE`: journal content exposed in Recents/screenshots
- **Evidence:** Zero `FLAG_SECURE` hits in `android/`; `MainActivity.kt` sets no window flag. A private voice journal's verbatim text, names, and entity data are visible in the Recents thumbnail and capturable by screenshots/screen recording.
- **Handbook:** Security book Pack 5 (`FLAG_SECURE` for sensitive screens).
- **Fix shape:** Code — one line (`window.setFlags(FLAG_SECURE, FLAG_SECURE)` in `MainActivity.onCreate`), VM-buildable. Note: user-visible behaviour change (blocks screenshots); Glenn can veto, but the default for a vault app should be on.

### MF-8 — MINOR — Unverified deep links, exported activity, `BROWSABLE`
- **Evidence:** `AndroidManifest.xml` — `MainActivity` is `exported="true"` with five `memoirforge://` intent-filters (`orb`, `vault`, `manuscript`, `settings`, `persona`), all `BROWSABLE`, no `autoVerify` (a custom scheme cannot be App-Links-verified anyway). `DeepLinkDestination.fromUri()` (`ui/DeepLinkDestination.kt`) validates scheme/host and rejects `userInfo` and non-`/` paths — that part is good — but any app or browser can fire these URIs and drive navigation.
- **Why only MINOR:** destinations are internal screens only; no parameters are parsed (no IDs, no actions, no nested intents), so the blast radius is navigation, not data access.
- **Handbook:** Security book Pack 6 (verified App Links + `assetlinks.json`, nested-Intent guard).
- **Fix shape:** Code — consider dropping `BROWSABLE` if the links are app-internal only, and document that no sensitive action will ever be reachable by deep link.

### MF-9 — MINOR — No version catalog; dependency pins stale
- **Evidence:** No `libs.versions.toml` anywhere in the repo (Gradle book Pack 1 gap, same as every other Android repo in the program). Hardcoded in `android/app/build.gradle.kts` / root `build.gradle.kts`: AGP 8.7.2, Kotlin 2.0.21, Compose BOM 2024.10.01, `androidx.sqlite:sqlite-bundled:2.5.0`, NDK `27.0.12077973` (r27), build-tools 35.0.0, CMake 3.22.1. The book's era anchors are AGP 8.7.3 / Kotlin 2.1.0 / BOM 2025.01.00 / NDK r27-or-r28.
- **Note:** NDK r27 is *not* itself wrong — the explicit `-Wl,-z,max-page-size=16384` flag (Gradle book C2: "r27 (with flag) or r28+ (default)") is present in `build.gradle.kts:36` and `cpp/CMakeLists.txt:10,39`, and the CI gate proves it. The finding is maintenance drift, not a functional defect.
- **Fix shape:** Code — adopt a version catalog and re-pin (VM-buildable; verify the full suite + 16 KB gate after the bump).

### MF-10 — MINOR — CI gaps (flagged in the placement notes, still open)
- **Evidence (`​.github/workflows/ci.yml`, read at `fb61131`):** actions are tag-pinned (`actions/checkout@v7`, `setup-java@v6`, `setup-android@v4`) — Glenn's recorded rule is full 40-char SHA pins (Gradle book C3, already noted in `docs/handbooks/README.md`); no `paths:` filter (docs-only pushes run the full Android build); no `concurrency: cancel-in-progress`; no release lint/build (see MF-4); Kover report is generated (`koverXmlReportDebug`) but never uploaded as an artifact; no `connectedDebugAndroidTest` step (device/emulator leg, specced in round-2 PR bodies only).
- **Fix shape:** Workflow-scope — needs Glenn's browser/laptop; the token on this VM cannot touch `.github/workflows/*`.

### MF-11 — MINOR — JNI hardening flags absent; CI checks alignment only
- **Evidence:** `android/app/src/main/cpp/CMakeLists.txt` sets `-Wl,-z,max-page-size=16384` but no `-D_FORTIFY_SOURCE=2`, no `-fstack-protector-strong`, no `-Wl,-z,relro,-z,now`. CI verifies only LOAD alignment `>= 0x4000` + `zipalign -P 16`. Whether the NDK toolchain defaults supply any of these for this build is **unverified** — no CI step reads them back.
- **Handbook:** Security book Pack 7 (Full RELRO, stack canary, `-D_FORTIFY_SOURCE=2`, 16 KB ELF alignment, JNI bounds cap).
- **Fix shape:** Code (add the flags, VM-buildable) + CI (add a `readelf` hardening check next to the alignment gate; workflow-scope).

### MF-12 — MINOR — `REPO_STATE.md` stale; handbooks README backup section wrong
- **Evidence:** `docs/REPO_STATE.md` still heads at `3b7da70` ("fix(multimedia-p9)… (#30)") and describes main as at the round-2 closeout — it predates the handbook wave (#31–#41) and the GGUF revert (#41, `fb61131`). Its "405 JVM tests" figure is from run 47732526968 (head `af66d5f`) and is unverified at `fb61131` (51 test files exist under `android/app/src/test/`; no test run was executed in this read-only audit). Separately, `docs/handbooks/README.md` (Offline Backup section) claims "Missing: no binary backup of any kind; no restore/import of any kind" — but `BackupRestoreManager` (binary export + staged restore + last-good copy) shipped in round 1, PR #10 (`39b7e64`). The README's backup section was written against pre-round-1 main and never refreshed; its Gradle-book C1–C7 corrections are still accurate.
- **Fix shape:** Doc refresh (spec-only) — regenerate `REPO_STATE.md` from live state at the new head and correct the README's backup section to "binary backup shipped, DB-only, unwired media, no UI" (see MF-3).

### MF-13 — MINOR — No QA D15 run record for current main
- **Evidence:** `docs/qa/runs/` holds exactly one record, `2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json` (sha `a41024b`, status `pass`). No record exists for `fb61131` or any later main. The record itself is well-formed — exactly the 8 v1.2 M15 fields in order, verified against `scripts/qa-record-run.py` `FIELDS` — and the recorder script exists, so this is a process gap, not a tooling gap: QA D15 requires one JSON per run, and the runs since 6 Dec (handbook wave, GGUF revert) were not recorded.
- **Fix shape:** Process — record a run per merge (CI step or coordinator habit); no code change.

### MF-14 — MINOR — Compose Pack 1–3 half-adopted (splash + orb)
- **Evidence:** No `installSplashScreen()` anywhere in `android/`; `MainActivity.kt:123,253` renders a `SplashLoading` composable while `state.loading`. Mitigation present: `res/values-v31/themes.xml` sets `windowSplashScreenBackground` + `windowSplashScreenAnimatedIcon`, so the platform splash does show — the gap is readiness-gating, not a missing splash. Orb: `OrbScreen.kt:118-126` maps state to colours with a `Brush.radialGradient` background — not the book's three-layer Canvas (pulse halo + radial glow + core sphere) driven by `animateColorAsState`/`animateFloatAsState` on live mic RMS. Zero `Canvas` / `drawWithCache` / `RuntimeShader` hits in `ui/`.
- **Handbook:** Jetpack Compose book, Packs 1–3. The placement note already frames this as an upgrade spec / Glenn sequencing call.
- **Fix shape:** Code (UI upgrade) — adopt the Pack 1 splash rule and Pack 1–2 Canvas orb, or keep the current behaviour deliberately.

### MF-15 — MINOR — Dead `cpuThreads = 4` on the 8 GB tier
- **Evidence:** `HardwareTier.TIER_8GB_STANDARD(cpuThreads = 4)` (`core/HardwareGate.kt`), but every load path clamps with `minOf(tier.cpuThreads, 2)` (`MemoirStudio.kt:120,124,143,195`), `LlamaCppMemoirEngine` requires `cpuThreads in 1..2` (`EngineHardwareLimits.MAX_THREADS = 2`), and `jni.cpp` caps `MAX_THREADS = 2`. The `4` is unreachable and misleading — a future caller that trusts the tier field would fail the engine's `require` on 8 GB devices.
- **Handbook:** Local AI book (Moto G correction: `n_threads=2` on the 2-performance-core Dimensity 6300; the cap is correct, the tier field is not).
- **Fix shape:** Code — set the 8 GB tier's `cpuThreads` to 2 (or remove the field and use the single `MAX_THREADS` constant).

## Verified compliant (checked, clean — no finding)

- **16 KB page size:** NDK r27 + explicit `-Wl,-z,max-page-size=16384` (`build.gradle.kts:36`, `CMakeLists.txt:10,39`) + CI `llvm-readelf` gate (every LOAD `>= 0x4000`) + `zipalign -P 16` on the debug APK. (Release APK ungated — MF-4.)
- **Thread/context ceilings consistent everywhere:** `jni.cpp` `MAX_THREADS = 2`, `MAX_CONTEXT = 2048`, `MAX_MODEL_BYTES = 1_100_000_000`; `EngineHardwareLimits` matches; `HardwareGate` 4 GB tier matches; `ModelSuggester` never suggests 3B+ on the 4 GB tier and never suggests a model over 50% of total RAM.
- **Shared GGUF store canonical:** `Documents/.Sovereign_GGUFs` (`SharedGgufStore.kt:586` `CANONICAL_PATH`); legacy root folder detected and migrated back (copy + SHA-256 verify + delete); SAF-only, no `MANAGE_EXTERNAL_STORAGE`; fd-path load (`/proc/self/fd/<n>`), descriptor held for the model lifetime; `models.json` advisory only, SHA-256 verified before first load of any unverified file.
- **Download integrity:** `SharedGgufDownloader` streams to cache `.tmp`, Range resume, whole-file re-hash after resume, exact size + SHA-256 check, temp deleted on every failure path, verified file installed via `installVerifiedFile`. (Scheme/response-code gaps — MF-6.)
- **Native cancellation:** epoch-based abort (`jni.cpp` `aborted()` / `load_progress`, `abort_callback` wired in context params), single `Mutex` serialising load/encode/generate, prefix KV-cache with `trim_suffix`, 60 s generation cap, grammar-constrained JSON output with top-k/top-p/temp sampler chain. This is ahead of llama.cpp upstream on epoch-cancel per the REA pass.
- **Backup integrity:** `VACUUM INTO` snapshot, `quick_check` before and after, manifest SHA-256, ZIP-slip guard (canonical containment), 100× zip-bomb quota, staged restore with automatic rollback, last-good copy via `.bak.tmp` + fsync + atomic move, WAL/`-shm` sidecar handling, future-version refusal. (Media + UI missing — MF-3.)
- **Export atomicity (R-04 closed):** `MemoirStudio.writeExport` renders to a cache staging file, fsyncs, SHA-256-verifies, checks the trailing newline, then delivers via `ExportWriter`; streaming twin (`writeExportStreaming`) is byte-identical without buffering the whole document. Pseudonym substitution is longest-match, case-preserving, PERSON → PLACE → EVENT precedence; single-chapter exports carry a scope line (BR-17).
- **Auto Backup posture (program model):** `allowBackup="false"` + `fullBackupContent="false"` + `data_extraction_rules.xml` excluding every domain in both `<cloud-backup>` and `<device-transfer>`.
- **FTS safety:** `FtsQuery.fromText` (`SqlStore.kt:66-73`) reduces user text to alphanumeric tokens, strips stopwords, caps at 12, and quotes each token; all `MATCH` queries use bound parameters. `MemoirDatabase` interpolates only internal constant table names into SQL.
- **Vault confinement:** `AudioVaultPolicy` canonical-parent + `.m4a` rule gates every clip read/play/decode/delete; stored absolute paths are never unlinked outside the vault.
- **STT/TTS offline posture:** platform `SpeechRecognizer` on-device only (`createOnDeviceSpeechRecognizer`, `EXTRA_PREFER_OFFLINE`), `EXTRA_SEGMENTED_SESSION` correctly set as a Boolean; TTS selects an offline voice only (`selectOfflineVoice`, `isNetworkConnectionRequired == false`); STT timeout is clip-scaled (`clip duration + 30 s`, 45 s floor) so a 60 s turn is transcribable (M-03 fixed).
- **Thermal / memory pressure:** severe thermal status blocks model load and every turn; `MemoryPressurePolicy` cancels inference and unloads the engine on `TRIM_MEMORY_RUNNING_LOW/CRITICAL/COMPLETE`.
- **llama.cpp pin:** FetchContent pinned by full commit SHA `b1b770d90d94cad9e9ea5b993bdbc383a522fb28`, tests/examples/server/CUDA/Vulkan/OpenCL/Metal/OpenMP off, `LLAMA_CURL OFF` (no network in native code).
- **QA D15 tooling:** `scripts/qa-record-run.py` emits exactly the v1.2 M15 fields, refuses to overwrite, maps `gh run` conclusions to `pass|fail|flaky|quarantined`. (Coverage gap — MF-13.)

## Already covered / in-flight (do not re-file as new)

- **REA pass 1 (7 Dec 2026, `~/workspace/sovereign-memoirforge-docs/rea-pass-1-2026-12-07.md`, 521 lines) — verified still present on `fb61131` except where noted:**
  - `whisper.cpp` JNI skeleton is a reusable MIT template, but abort/mutex/error handling must come from MemoirForge's own `jni.cpp` — still true; `jni.cpp` already has the epoch/mutex shape.
  - whisper.cpp ships built-in Silero VAD, correcting the spec's "no VAD model" claim — spec correction owed, not code.
  - MemoirForge ahead of llama.cpp upstream on epoch-cancel, JSON stats, KV caching, fd-path loading, SHA-256, `models.json` — verified in code above.
  - `GgufHeader.kt` reads only 5 keys (`general.name`, `general.architecture`, `general.file_type`, `*.block_count`, `*.embedding_length`) — still true; no `chat_template`/tokenizer keys.
  - `ChatMlPrefix.kt` hardcodes ChatML (`<|im_start|>`) instead of the model's embedded chat template — still true (24 lines, hardcoded).
  - **Correction to the REA report:** its "FileType table stops at type 18" does **not** survive verification against the upstream spec — ggml `docs/gguf.md`'s `general.file_type` enum genuinely ends at 18 (`MOSTLY_Q6_K`); `GgufHeader.fileTypeName`/`quantBitsPerParam` (`GgufHeader.kt:52-96`) match that enum exactly (types 5/6, support removed upstream, correctly return `type-N`/null). The live gap is narrower: per-tensor `ggml_type` values (IQ4_NL=20, TQ, MXFP4=39, …) are not validated in the tensor walk — it only sums element counts — but nothing in the fit path depends on tensor types, since quant bits come from `file_type`.
- **Audits NOT RECONCILED (3 lens audits, 5 Dec 2026, reports under `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/`):** remainders are decision-gated, device-only, or workflow-scope. Round 2 closed 8/10 multimedia majors and 15/19 minors; doc-publishing R-01/R-02/R-03 (no canonical AST, no PDF exporter/page model, no book identity) and backup P4/P6 builds remain open behind decisions.
- **Decisions still Glenn's (unchanged):** D1 Markdown-only vs PDF/EPUB/DOCX fan-out; D8 KDP/Ingram print scope; EX-02/R-05 fix shape (exempt export from the orb gate vs disable the button); Multimedia D8 whisper.cpp vs platform STT; D5 Oboe pin (book 1.9.3 vs current 1.11.2); D6 binary-backup scope + KDF choice (Argon2id needs a library — `PBKDF2WithHmacSHA256` 600,000 iterations is the zero-dependency choice per the durable correction; Argon2id is **not** in the Android SDK); migration-chain shape (`docs/specs/migration-chain.md`, spec only — `MemoirDatabase.CURRENT_DB_VERSION = 1`, restore refuses older/newer with no upcast path); M-02 MIC vs `VOICE_RECOGNITION` (still `MIC` in `AudioVaultRecorder.kt:185`, `VOICE_COMMUNICATION` in `AndroidVoiceOnsetMonitor.kt:48` — device A/B needed); M-05 encryption shape (see MF-5 for the spec correction owed first); m-09 disk rule (2× implemented in `ModelStorageManager.requireFreeSpace`, flagged Glenn-adjustable to 1.5×); m-12 foreground-service question (manifest declares `FOREGROUND_SERVICE_MICROPHONE` but no `<service>` exists at all); P10 font pick + Half A/Half B split; P11 DPI floor (150 recommended) and text-only vs image-tables-first; stable per-memoir vs per-build UUID (no per-memoir UUID exists in code today — the only `UUID.randomUUID()` use is the export staging filename, `MemoirStudio.kt:599`).
- **3 owed handbook sets (not placed):** Kotlin & Android, Git & CI-CD, OSS/SBOM v1.1. Consequences visible in this audit: no SBOM or third-party attribution file anywhere (llama.cpp vendored via FetchContent, Qwen Apache-2.0 noted only in the catalog entry, no `NOTICE`); CI gaps in MF-10; version-catalog gap in MF-9. Placing those sets is the fix path for all three.
- **Handbooks placed (11 PDFs in `docs/handbooks/`):** Jetpack Compose, Android Audio/Oboe/Whisper, Android Background/Sensors/Thermal v1.1, Android Gradle KTS/NDK/16 KB, Android Security Hardening, Local AI, Multimedia/MediaStore/FFmpeg/Whisper, Offline Backup/Restore, Offline Document Publishing, SQL/SQLite, Testing & QA v1.2.
- **Do-not-touch items (untouched in this audit):** `~/workspace/sovereign-memoirforge-wt-pr3` (mid-rebase after an execution-risk incident — no git commands run inside it); `backup/p0-quiesce` branch (diverged ahead 5 / behind 15 — Glenn's call).

## Notes / blockers encountered

- **Execution-risk flag (one, on a read):** a `process.poll` delivery for the background `docs/handbooks/README.md` + `.github/workflows/ci.yml` read (session `proc_152648be16f7`) arrived with a system security notice that the result had failed an execution-risk check. Per the standing rule I took no executable action from that content, did not retry or route around it, and continued the audit with plain file reads (`muse.read`); the CI file and handbook README were then read as text only. No audit work was lost; resume point is N/A — the audit is complete.
- **Not verified from this VM (read-only audit, no builds, no device):** the 405-test figure at `fb61131` (MF-12/13); the Qwen3.5/Qwen2.5 pins against live HuggingFace (catalog comments cite a 6 Dec live verification; not re-checked); any on-device behaviour (STT pack availability, fd-load on Moto G, thermal behaviour, 16 KB alignment of a release APK — no release APK exists); the exact current llama.cpp upstream tag currency (pin is a full SHA, but its age was not assessed).

## Counts summary

| Severity | Count | IDs |
|----------|-------|-----|
| BLOCKER | 1 | MF-1 |
| MAJOR | 3 | MF-3, MF-4, MF-5 |
| MINOR | 11 | MF-2, MF-6, MF-7, MF-8, MF-9, MF-10, MF-11, MF-12, MF-13, MF-14, MF-15 |
| **Total** | **15** | |

Top of the list: MF-1 blocks any Play submission at `targetSdk` 35; MF-3 means the user cannot back up from the app at all and a DB-only backup silently drops every voice clip; MF-2's broken Qwen2.5 URL is the cheapest fix in the report (one line + a test pin). The repo's strongest areas are the GGUF store/download integrity, the backup integrity machinery, and the export atomicity path — all verified clean; the weakest areas are release readiness (no release build, stale target SDK) and the backup's missing media/UI half.
