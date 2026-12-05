# WO-003 — Native GGUF Engine & Static KV Prefix

## Architecture

### Runtime composition

`MemoirApplication` constructs the real AI stack instead of the Phase 1 deterministic-only engine:

- `JniMemoirBridge` loads `libmemoirforge_llama.so` through `System.loadLibrary` and exposes only UTF-8 `ByteArray` JNI boundaries.
- `LlamaCppMemoirEngine` owns the resident model, the static persona prefix, the token budget, constrained generation, strict parsing, and fallback routing.
- `ModelStorageManager` owns private GGUF import and verification under `filesDir/models`.
- `DeterministicInterviewerEngine` remains the fallback for every rejected or unavailable native path.

`MemoirStudio.initialize()` resolves the compact tier, asks `ModelStorageManager` for an installed model, loads it at the capped context/thread count, and only then updates the persona prefix. A missing, unverified, oversized, thermally blocked, or native-incompatible model does not prevent the app from starting; the status becomes deterministic fallback and the rest of the journal remains usable.

The same wiring is used for the normal app and for the debug benchmark. `BenchmarkActivity` is present only in the debug source set and is launched explicitly; it is not a launcher entry in release builds.

### Compact hardware contract

`EngineHardwareLimits` and `ModelStorageManager` enforce the compact tier at both layers:

| Limit | Value |
| --- | --- |
| Context tokens | `256..2048` |
| CPU threads | `1..2` |
| Maximum model bytes | `1_100_000_000` |
| Severe thermal status | `>= 3` blocks load and each turn |
| Model location | canonical file directly inside private `filesDir/models` |

`HardwareGate` also rejects loads when free storage or the resolved tier cannot support the model. The 1.5B device model (`1_117_320_736` bytes) is rejected by both the tier ceiling and the hard compact ceiling; no fallback path silently raises the limit. The approved 0.5B benchmark model is `491_400_032` bytes.

### Native engine and JNI safety

The native library is built from llama.cpp pin `v1.0.0-b12359-b1b770d` (`b1b770d90d94cad9e9ea5b993bdbc383a522fb28`) with FetchContent. CMake builds CPU-only ggml/llama targets and sets:

- `-O3` for debug and release native code
- `-Wl,-z,max-page-size=16384` and `-Wl,-z,common-page-size=16384`
- `ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON`, `abiFilters = "arm64-v8a"`, and non-legacy JNI packaging

`jni.cpp` keeps one resident `Engine` (model, vocab, context, path, prefix string, prefix token count, context length) under a mutex. Load, prefix encode, token counting, generation, trim, and unload are serialized. Cancellation is lock-free: an atomic epoch is compared with the operation epoch by the batch loop and by llama.cpp's CPU abort callback. `cancel()` increments the epoch; the next operation adopts the new epoch and remains usable.

Other native invariants:

- Model loading uses `LLAMA_LOAD_MODE_MMAP`, `n_gpu_layers = 0`, `offload_kqv = false`, and `op_offload = false`.
- `n_ctx` is capped at 2048; `n_batch` and `n_ubatch` are 128; only the caller's `1..2` threads are used.
- Sampling and context operations are bounded by a 60-second generation deadline and a 512-token output ceiling.
- Tokenization and generation cross JNI as UTF-8 bytes, never as modified UTF-8 strings.
- Native JSON replies escape control characters and quotes before returning to Kotlin.
- `peak_rss_kib()` reads `VmHWM` from `/proc/self/status` and falls back to `getrusage(RUSAGE_SELF).ru_maxrss`.
- The model load count is process-wide native state and is returned from every load, prefix, and generation call, making an accidental reload visible to the UI and benchmark.
- llama.cpp and ggml logs are routed to logcat. Stderr is captured into logcat so GBNF parser diagnostics are visible instead of disappearing.

### Tokenization and static KV prefix

`ChatMlPrefix` builds a ChatML system prefix from the Soul, Intent, and Memory persona files. The prefix is tokenized with `add_special = true` and `parse_special = true`, so the model receives exactly one BOS and the ChatML control tokens are preserved. The user suffix is tokenized with `add_special = false` and `parse_special = true`; it contains the user turn and the assistant generation prompt without a second BOS.

The native prefix cache is the KV state itself, not a serialized copy:

1. `encodePrefix` tokenizes the full prefix and decodes it at positions `0..n-1`.
2. It records the exact prefix string and token count.
3. A later request with the same string is a cache hit only when the sequence still starts at position `0` and covers at least the prefix token count.
4. Before each turn, `trim_suffix` removes everything from `prefix_tokens` to the end of the sequence.
5. The suffix is decoded starting at `prefix_tokens`; generation continues from the resulting position.

The engine never unloads or reloads model weights for a persona edit. `LlamaCppMemoirEngine.updatePersonaPrefix` computes whether the persona hash or rendered ChatML changed. An unchanged Apply returns immediately with `prefixCacheHit = true` and `prefixMs = 0`. A changed Apply re-encodes only the static prefix; `modelLoadCount` stays unchanged. Keystrokes remain buffered in `PersonaStore` and never reach the engine until Apply.

### Exact token budgeting

`TokenBudgetTrimmer` reserves `192` output tokens and `16` safety tokens inside the `2048`-token compact context. `countTokens` is supplied by the native tokenizer and uses the same special-token flags as the real paths.

The static prefix and the current turn are mandatory. Recall snippets are ordered oldest-first and removed one at a time until the request fits. If the mandatory prompt still does not fit, the turn fails closed and falls back rather than silently truncating the persona or the narrator's current words. The resulting `BudgetedTurn` records the input token count, reserved output, dropped recall count, and retained snippets. Native generation independently rejects any request where prefix, suffix, and maximum output exceed the context.

Distillation uses the same trimmer with a 160-token output reserve and the distillation grammar. By design, native distillation extracts only the suggested title and open loops; the scene prose itself is assembled deterministically from the narrator's verbatim turns (voice-preserving), never rewritten by the 0.5B model.

### Constrained generation and strict parsing

Interview generation uses a GBNF grammar with one root and five actions: `LISTEN_MORE`, `PROBE`, `ECHO_BACK`, `LOG_METADATA`, and `FLAG_CONTRADICTION`. The grammar enforces the exact field names, object/array shapes, enum values, nullability, and JSON string escaping. Distillation has its own grammar for `suggested_title` and `open_loops`.

The llama.cpp GBNF parser in this pin accepts only letters, digits, and `-` in rule names; underscores terminate a rule name. The grammar therefore uses camelCase rule names (`listenMore`, `echoBack`, `entityArray`, `stringArray`) rather than snake_case. A JVM contract test enforces compatible rule names, uniqueness, and that every referenced rule is defined.

The sampler chain is grammar, top-k `40`, top-p `0.9`, temperature `0.2`, and a fixed distribution seed. Sampling stops on the grammar's closing token or EOG. The generated text is then parsed independently:

- `StrictJson` rejects duplicate keys, trailing content, non-finite numbers, invalid Unicode surrogates, unknown properties, type mismatches, enum mismatches, and over-length strings.
- `InterviewerActionParser` validates each action's required fields and rejects unexpected fields.
- `PROBE` speech is limited to one question mark and 30 words.
- `FLAG_CONTRADICTION` requires the `subject: earlier / later` year-gap shape.
- A failed parse is never persisted as a model action; the turn falls back to the deterministic interviewer.

Only entities whose names actually appear in the current utterance are persisted from `LOG_METADATA`, preventing a language model from introducing names the narrator did not say. Open loops from metadata are deduplicated before insertion. The lexical reference database remains read-only and schema-isolated.

### Fallback and cancellation

`LlamaCppMemoirEngine` returns the deterministic result when any of the following occurs:

- no model is imported, or the model is outside private storage
- the native library is unavailable
- the compact size/context/thread limit is violated
- thermal status is severe, or the hardware gate rejects storage/thermal state
- the tokenizer or exact budget fails
- the native layer reports a load, prefix, decode, or grammar error
- the constrained output fails strict JSON/schema validation
- inference is cancelled (`GGUF_CANCELLED`)

`EngineStatus` exposes the active route, load count, prefix telemetry, per-turn timings, peak RSS, and the last fallback reason. Settings shows the resident model, context, threads, thermal status, prefix cache state, and import control. (WO-004 later removed the Orb last-route line for calm; at WO-003 time the Orb showed the badge and last route.)

Cancellation is wired to Home/stop, `stopAudio`, and the benchmark. The next turn after cancellation can use the same resident model and prefix without a reload; the benchmark verifies this explicitly.

### Model import and private storage

`ModelCatalog` pins the approved model's display name, file name, exact byte count, SHA-256, license, source revision, and informational download URL. The app itself performs no HTTP model download.

`ModelStorageManager.import` accepts an `InputStream` from the system document picker and:

1. Rejects a catalog entry above the compact size ceiling.
2. Streams into a private `.import` staging file.
3. Rejects data beyond the pinned size and checks the first four bytes are `GGUF`.
4. Computes SHA-256 while streaming.
5. Flushes and `fsync`s the staging file.
6. Requires the exact size and SHA-256.
7. Atomically moves the file into place.
8. Writes and fsyncs a `.verified.json` sidecar with model id, size, hash, license, and revision.

`installed()` requires the exact size, sidecar agreement, and GGUF magic before returning a model. `verifyHash()` re-reads the private file before benchmarking. `isManaged()` compares canonical parent directories, so an arbitrary path cannot be loaded as a "managed" model.

The host-side `scripts/download_benchmark_model.py` is only a reproducible way to fetch the pinned model to `D:\MemoirForge-WO003\models`. It verifies size and SHA-256 and refuses to overwrite a mismatching file. Import into the app is an explicit user action; the benchmark uses the same private-storage import and verification path.

### UI integration

- **Settings → Resident Engine** shows the engine badge, model name/bytes, compact tier, context, threads, thermal status, prefix token count, prefix time, cache state, load count, last-turn tokens/second, first-token time, prefill time, peak RSS, and fallback reason.
- **Import approved GGUF** opens the system document picker while the orb is idle, verifies the file, loads it, re-encodes the persona, and reports success without restarting the app.
- **Apply** re-encodes only when the rendered persona changed. Edits remain buffered until Apply.
- **Orb** shows the resident/fallback badge. (The last-route line was removed by the WO-004 restraint pass.)
- **Stop/Home** cancels native inference as well as voice/playback work.

### Debug benchmark harness

`BenchmarkActivity` is debug-only and uses canned persona/turn strings. It does not read memoir sessions, persona drafts, voice clips, or the lexical vault. It writes `wo003-benchmark.json` to the app's external files directory for host-side collection. The benchmark script pushes the model to a temporary external staging file, deletes stale results, launches the activity explicitly, waits for a fresh result, pulls the JSON and logs, and removes the pushed model. No GGUF binary is committed.

## Local environment

Run from the repository root:

```powershell
.\scripts\wo003-build.ps1
```

The script pins `GRADLE_USER_HOME`, `ANDROID_USER_HOME`, `TEMP`, and `TMP` to `D:`, redirects the project build root to `D:\MemoirForge-WO003\build`, uses JBR 21 from the existing C: installation, and copies the final APK back to `android/app/build/outputs/apk/debug/app-debug.apk`. Caches and intermediates stay on D:.

The default gate is:

```powershell
.\scripts\wo003-build.ps1 -Tasks @('testDebugUnitTest','assembleDebug','lintDebug')
```

ELF verification and the physical benchmark are:

```powershell
.\scripts\wo003-verify-elf.ps1
.\scripts\wo003-benchmark.ps1
```

Every ADB command in the benchmark script is explicitly targeted with `-s ZT4222BMWN`; no bare `adb` command is used.

## Final verification — 2026-12-04

### Build and tests

- `testDebugUnitTest`: **23 suites / 177 tests / 0 failures / 0 errors / 0 skipped**. This retains the 154 WO-002 tests and adds 23 WO-003 tests: 22 across five new suites (grammar contract, action parser, model storage, token budget, engine lifecycle) plus one native-build contract test.
- `assembleDebug`: **passed**.
- `lintDebug`: **0 errors**, 14 non-blocking warnings: 7 `GradleDependency`, 3 `IntentFilterUniqueDataAttributes`, 2 `UsableSpace`, 1 `OldTargetApi`, and 1 `ChromeOsAbiSupport`.
- Final APK: `19258674` bytes, SHA-256 `dd2a5baf7e1403e9139799645709bd4b41940e6832449607d9ad71c83d12d032`.

### 16 KB ELF and packaging

All packaged arm64 libraries report `LOAD` alignment `0x4000`:

- `libmemoirforge_llama.so`
- `libllama.so`
- `libggml.so`
- `libggml-base.so`
- `libggml-cpu.so`
- `libc++_shared.so`
- `libsqliteJni.so`
- `libandroidx.graphics.path.so`

`zipalign -c -P 16 4` also passes.

### Physical installation and benchmark

The APK was installed on **moto g - 2025** (`ZT4222BMWN`), Android **16** / API **36**, `arm64-v8a`. The installed `base.apk` SHA-256 matches the final APK hash. The benchmark ran with thermal status `1` and CPU-only, two-thread, 2048-context inference.

| Measurement | Result |
| --- | ---: |
| Cold model load | `2472 ms` |
| RSS after load | `668560 KiB` |
| Cold prefix encode | `6615 ms` native for `164` tokens |
| Native prefix cache hit | `0 ms` |
| Apply, unchanged | `0 ms` |
| Apply, changed prefix | `6427 ms` native for `168` tokens |
| Cold turn wall / prefill / first token / generation | `4423 / 3507 / 54 / 895 ms` |
| Cold turn generation rate | `7.82 tok/s` for `7` tokens |
| Warm turn wall / prefill / first token / generation | `4080 / 3255 / 46 / 818 ms` |
| Warm turn generation rate | `8.56 tok/s` for `7` tokens |
| Cancellation wall time | `168 ms` (`GGUF_CANCELLED`) |
| Recovery turn | `3775 ms`, `8.82 tok/s`, `LLAMA_CPP` |
| Native peak RSS | `676468 KiB` |
| Final model load count | `1` |

Every normal turn and the recovery turn used `LLAMA_CPP`; only the deliberately cancelled turn
used the deterministic fallback. The full measured report is in
[benchmarks/wo-003-moto-g-2025.md](benchmarks/wo-003-moto-g-2025.md).

### Log checks

- Crash buffer: **empty**.
- No app-associated `FATAL EXCEPTION`, `AndroidRuntime`, `UnsatisfiedLinkError`, `dlopen failed`, `SIGSEGV`, or `SQLiteException`.
- No MemoirForge `SQLiteLog` or `SQLiteConnection` entries; SQLite lines in the full buffer belong to other packages.
- The only native error entries are the three expected lines from the intentional cancellation abort. The immediately following recovery turn succeeded on the resident model without a reload.

## Boundaries

This work adds one approved 0.5B CPU model and the compact native path. It does not add a model downloader inside the app, bundle a GGUF, alter the lexical database schema, make lexical references writable, or change the WO-002 voice contracts. Larger models are rejected rather than silently accepted, and every native failure has a deterministic, source-preserving fallback. Benchmark conclusions are limited to the measured device, thermal state, two-thread compact tier, and the reported APK hash.
