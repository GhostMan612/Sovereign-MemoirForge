# Track 2 — Media Storage & Privacy
## GhostMan612/Sovereign-MemoirForge — Multimedia / MediaStore / FFmpeg / Whisper lens

- **Date:** 5 Dec 2026
- **Repo / base:** `GhostMan612/Sovereign-MemoirForge`, main `feea689610ecf6184dfb808412d814c6e8e8ea64`
  ("fix(wo-006): close deep-audit P2/P3 findings")
- **Lens:** Multimedia / MediaStore / FFmpeg / Whisper 10-pack (set #47) — notes at
  `~/workspace/research_notes/multimedia-mediastore-ffmpeg-whisper-master-handbook-notes.md`
  (387 lines). In scope: Pack 2 (EXIF/XMP & Privacy), Pack 3 (Scoped Storage & MediaStore),
  Pack 4 (Thumbnail Resilience), Pack 8's six-step atomic-commit shape, Pack 3's permission
  matrix, and Packs 6–7 only as they touch the dictation/audio-capture surface.
- **Method:** read-only. Worked only from the detached worktree at
  `~/workspace/sovereign-memoirforge-audit-wt-2` (HEAD `feea689`, clean). No commits, pushes,
  branches, PRs, or merges. No file in the repo or its clone was modified. The local clone at
  `~/workspace/repos/Sovereign-MemoirForge` was not touched. All paths below are relative to
  the repo root unless prefixed `android/`; Kotlin paths are under
  `android/app/src/main/kotlin/com/sovereign/memoirforge/`.
- **Prior work respected:** findings R-01–R-26 from
  `~/workspace/sovereign-memoirforge-docs/audit-2026-12-05/offline-doc-publishing-audit-2026-12-05.md`
  are NOT re-filed here. In particular R-04/R-06 (SAF atomicity / failure surfacing), R-08 (no
  Figure/images), R-14 (no cover art), R-22 (UI-only asset manifest) and R-20 (unbounded-RAM
  export) are cited only where this track's verification adds a new angle or corrects a
  premise. WO-005 remediation closures P1-01–P1-03 / P2-01–P2-17 and WO-006 DEEP P2/P3
  closures were not re-filed.

## Verdict for this track

The absence of MediaStore / ExifInterface / `loadThumbnail` is **by design, not a gap**: this
app touches no shared media at all. Every byte of user media (voice clips, GGUF model,
persona files, seed DB, vault DB) lives in app-private internal storage, the manifest
declares no media permissions, nothing is ever published to the Gallery, and there is no
share path. That is the correct posture for a private vault, and it is verified in code
below — not assumed.

What is actually wrong is narrower and entirely inside the private vault: **there is no way
for the user to delete a recorded voice clip** (S-01), and the vault that holds voice
recordings plus real names is **plaintext at rest** despite the "private vault" positioning
(S-02). A third point is a premise correction, not a new finding: the atomic-SAF-write fix
this track was asked to verify as a WO-006 closure **does not exist** — WO-006 closed no SAF
item, and the direct `openOutputStream` write is still live at `feea689`. That is R-04, still
open, and is therefore recorded in §2 rather than re-filed as an S-finding.

## Finding counts (this track only)

| Severity | Count |
|---|---|
| Blocker | 0 |
| Major | 2 |
| Minor | 4 |
| **Total** | **6** |

---

## 1. Carried-fact verification: the zero-hit claim

The handbook notes (C-M6) carried the fact "zero MediaStore / ExifInterface / `loadThumbnail`
hits in MemoirForge". Re-verified by grep over `android/app/src/main` + `android/app/src/test`
at `feea689`:

| Term | Hits |
|---|---|
| `MediaStore` | **0** |
| `ExifInterface` (either import) | **0** |
| `loadThumbnail` | **0** |
| `createWriteRequest` / `IS_PENDING` / `setRequireOriginal` | **0** |
| `MediaScanner` / `scanFile` | **0** |
| `MediaMetadataRetriever` | **1** — see VC-3 below (duration probe only, not a thumbnail) |
| `BitmapFactory` / `ImageDecoder` / `Bitmap` | **0** in main code |
| `WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE` / `READ_MEDIA_*` / `ACCESS_MEDIA_LOCATION` / `MANAGE_EXTERNAL_STORAGE` / `requestLegacyExternalStorage` | **0** |
| `getExternalFilesDir` / `Environment.getExternalStorage` | **0** |

The carried fact **holds**, with one qualification the handbook notes did not name:
`MediaMetadataRetriever` exists in exactly one place,
`voice/AudioVaultRecovery.kt:6,28-31`, where it reads only `METADATA_KEY_DURATION` from a
private vault clip to decide whether a crashed recording is recoverable. It never extracts
embedded art, never touches a thumbnail, and never receives a user-supplied URI — its input
is a file the recovery scanner itself found inside `filesDir/memoir_vault/audio` (see §3).

### Is the absence a GAP or BY DESIGN?

**By design.** The app has no photo library, no media browser, no gallery integration, and no
feature that reads or writes shared media. Every media-adjacent surface is either a bundled
app-chrome asset (splash/tab webp backgrounds, launcher icon, micro-SFX ogg — all in
`res/`, loaded via `painterResource`) or a private voice clip. Adding MediaStore,
`ExifInterface`, or a thumbnail loader would *create* a shared-storage surface the app does
not need; the correct Pack 3 posture for this app is "no shared-media access at all", which
is what the code does. Pack 2 and Pack 4 are therefore N/A today for the reason stated in
§5/§6, not because the work was skipped. The only forward-looking obligation is S-05: if
R-08/R-14 ever add user photos or a cover image, the EXIF/GPS work must be built with it,
because none of the prerequisites exist today.

## 2. WO-006 P2 verification — the atomic SAF write does NOT hold (premise correction, not a new finding)

**Task premise as assigned:** "the prior audit's P2 was the atomic SAF write (stage to cache
`.tmp`, fsync, verify, stream-copy into the SAF OutputStream); check whether it holds."

**What the documents actually say:** `docs/WO-006_REMEDIATION.md` closes DEEP-P2-01–P2-05
(typed `OrbAudioCue` events; shared native epoch; round icon; honest distillation labeling;
prose-coach suggestion scoping) and DEEP-P3-01–P3-06. **None of the five P2 closures touches
the SAF export path.** The atomic SAF write is R-04 from the prior offline-doc-publishing
audit — it was never a WO-006 item, and no WO-006 commit claims it.

**What the code at `feea689` actually does** — `ui/MemoirViewModel.kt:103-113`:

```kotlin
fun export(request: MemoirExportRequest, uri: Uri) {
    val resolver = getApplication<Application>().contentResolver
    run {
        writeExport(request) { markdown ->
            resolver.openOutputStream(uri)?.use { stream ->
                stream.write(markdown.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Cannot open the selected export file")
        }
    }
}
```

and `core/MemoirStudio.kt:243-248` (`writeExport` renders the whole document to a `String`
and hands it to the lambda, then sets the "Exported …" reply). There is **no staging file,
no `.tmp`, no `fsync`, no byte-count/SHA-256 verify, no chunked copy, no `DocumentsContract`
cleanup** — the write is still the single direct `openOutputStream` write, in one
`stream.write()` call, exactly as R-04 filed it. A repo-wide grep for `fsync`/`fd.sync` in
`ui/` returns zero hits; the only `fd.sync()` sites in the app are the three already-known
private-storage writers (§7).

**Disposition:** NOT re-filed. This is R-04, still open at `feea689`, with no regression and
no partial fix — the fix simply never landed. The coordinator should treat "WO-006 P2
verified" as **refuted as a premise**: there is no WO-006 SAF closure to verify, and R-04
remains the live finding. (One adjacent WO-006 closure *is* visible on this path and is
recorded as verified-clean in VC-9: DEEP-P3-03's busy-orb hint — the command loop no longer
drops silently, it emits `CommandGate.busyHint`. That mitigates the UX of R-05 but does not
execute the export, so R-05 also stands as filed.)

## 3. Inventory: every place the app touches user media or files

| # | Surface | Storage location | Permissions / API | Scoped-storage respected? |
|---|---|---|---|---|
| 1 | Utterance audio clips (voice recordings) | `filesDir/memoir_vault/audio/session_<sessionId>_<wallClockMs>.m4a` — app-private internal storage. Absolute canonical path stored in `utterances.audio_path` (`schema/memoir_v1.sql:17`, `data/Models.kt:18`, `data/MemoirDatabase.kt:74`). Created by `voice/AudioVaultRecorder.kt:28-35` (`AudioVaultPolicy.clipFile`); written by `MediaRecorder` (MPEG-4/AAC, 16 kHz mono, 32 kbps — `AudioVaultRecorder.kt:121-129`). Played by `voice/AudioVaultPlayer.kt` (`MediaPlayer`, confined — see VC-2); decoded for STT by `voice/AacPcmDecoder.kt` (`MediaExtractor` + `MediaCodec`). | `RECORD_AUDIO` only. No media permissions. | Yes — never leaves private storage; no MediaStore, no `scanFile`, no share. |
| 2 | Exported Markdown via SAF | User-chosen URI via `ActivityResultContracts.CreateDocument("text/markdown")` (`MainActivity.kt:66-68`, `launch("memoirforge-export.md")` at `:195`). Written by the direct `openOutputStream` call (§2). | No storage permission needed — SAF user grant. | Yes — SAF is the compliant path; the defect is atomicity (R-04), not permission. |
| 3 | GGUF model import via SAF | User picks via `ActivityResultContracts.OpenDocument()` (`MainActivity.kt:63-64`, MIME `application/octet-stream` + `*/*` fallback); streamed into `filesDir/models/<fileName>` by `ai/ModelStorageManager.kt:67-116`. | No storage permission — SAF user grant. | Yes. Import shape is exemplary (§7). |
| 4 | Persona files (`soul.md`, `intent.md`, `memory.md`) | `filesDir/persona/` (`persona/PersonaStore.kt:22`); 64 KiB cap each (`:94`, `MAX_FILE_BYTES = 65_536`). | None. | Yes — private files. |
| 5 | Seed DB (`lexical_seed.db` → `lexical_ref.db`) | Bundled asset `android/app/src/main/assets/lexical_seed.db`, copied to `getDatabasePath("memoir.db")` parent dir (`MemoirApplication.kt:44-53`); opened read-only with `PRAGMA quick_check` (`data/LexicalRefDatabase.kt:11-12`). | None. | Yes — private database dir. |
| 6 | Vault DB (`memoir.db`) | `getDatabasePath("memoir.db")` (`MemoirApplication.kt:56`); WAL + `foreign_keys = ON` + `busy_timeout = 5000` (`data/MemoirDatabase.kt:17-19`). Plaintext SQLite (see S-02). | None. | Yes — private database dir. |
| 7 | Asset bundle (UI art + store graphics) | `manifests/assets_manifest.json` (schema_version 2, hash-free — R-22); 7 `.webp` tab/splash backgrounds + launcher foreground in `res/drawable-nodpi/` (768×1376 px each, 9–39 KB), 3 `.ogg` micro-SFX in `res/raw/`, `store/play_store_icon_512.png` + `store/feature_graphic_1024x500.png` (not packaged in the APK). Loaded only via `painterResource` / raw resources. | None. | N/A — bundled resources, not user media. |
| 8 | Onset monitor / STT audio (transient) | Onset: `AudioRecord` 16 kHz mono PCM16, never written to disk (`voice/AndroidVoiceOnsetMonitor.kt:31-39`). STT: platform on-device `SpeechRecognizer` fed decoded PCM through a `ParcelFileDescriptor` pipe (`voice/AndroidVoiceEngines.kt:111-125`); decoded bytes exist only in the pipe, never in a file. | `RECORD_AUDIO`; `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` declared (see §4). | Yes. |
| 9 | Speech / TTS | `SpeechRecognizer.createOnDeviceSpeechRecognizer` (API 33+, `EXTRA_PREFER_OFFLINE` — `AndroidVoiceEngines.kt:74,116`); TTS engine. No audio files produced. | `RECORD_AUDIO`; `<queries>` entries for `RecognitionService` / `TTS_SERVICE` (`AndroidManifest.xml`). | Yes. |

**Manifest permission matrix (Pack 3)** — `android/app/src/main/AndroidManifest.xml`,
complete list:

| Declared | Present? | Pack 3 verdict |
|---|---|---|
| `RECORD_AUDIO` | Yes | Correct and minimal — the app records voice. Runtime-gated (`MainActivity.kt:84-86`, `MemoirViewModel.kt:61`, `AudioVaultRecorder.kt:118`). |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | Yes | Declared; the `microphone` FGS type is the right type for a recording service. Note: no `mediaProcessing` FGS type (Pack 6's first mention) — N/A, there is no Whisper batch job. |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` (API 33+) | No | Correct — nothing to read. |
| `READ_MEDIA_VISUAL_USER_SELECTED` (API 34+) | No | Correct — no photo picker. |
| `ACCESS_MEDIA_LOCATION` | No | Correct today (no photos); becomes required the day a photo path lands (S-05). |
| `WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` / `requestLegacyExternalStorage` | No / absent | Correct — no legacy storage, no all-files-access Play risk. `targetSdk 35`, `minSdk 26` (`android/app/build.gradle.kts:16,22-23`). |
| `android.hardware.microphone` | Yes, `required="false"` | Correct — text input remains available without a mic (cf. `MainActivity.kt:62` error path). |

**`audioPath`: absolute or relative?** Absolute. `AudioVaultRecorder.finish()` returns
`target.canonicalPath` (`AudioVaultRecorder.kt:86`); `AudioVaultRecovery` likewise stores
`file.canonicalPath` (`:23`). The DB column is an opaque `TEXT` string with no confinement
validation on read — the confinement lives in the *consumers* (player confines, decoder does
not — S-03). No code ever interprets `audioPath` as relative, and no path-joins against it
exist, so the R-16-era open question from the prior audit ("whether `Utterance.audioPath`
values are absolute or relative") is now settled: **absolute, canonical, under
`filesDir/memoir_vault/audio/`**.

## 4. Verified-clean list (checked, holds, with file:line)

- **VC-1 — Zero shared-media surface (Pack 3).** Zero `MediaStore` / `ExifInterface` /
  `loadThumbnail` / `createWriteRequest` / `IS_PENDING` hits (§1); zero
  `READ_MEDIA_*` / `ACCESS_MEDIA_LOCATION` / `MANAGE_EXTERNAL_STORAGE` /
  `WRITE_EXTERNAL_STORAGE` / `requestLegacyExternalStorage` hits. The app cannot read or
  write another app's media, by construction.
- **VC-2 — Audio playback is confined to the vault (privacy).**
  `voice/AudioVaultPlayer.kt:25-31`: `File(path).canonicalFile`, `require(file.parentFile ==
  directory && file.extension == "m4a" && file.isFile)` where `directory` is the canonical
  `filesDir/memoir_vault/audio`. A stored path pointing anywhere else (including a
  `..` traversal) is refused with "This original audio clip is unavailable in the private
  vault." This is the confinement pattern S-03 asks the decoder to copy.
- **VC-3 — The single `MediaMetadataRetriever` use is safe (Pack 4-adjacent).**
  `voice/AudioVaultRecovery.kt:28-36`: `setDataSource(file.absolutePath)` on a file the
  scanner itself found under the canonical vault directory (`:17-19`, canonical-parent
  check, `session_<id>_<ms>.m4a` regex, zero-length rejection), reads only
  `METADATA_KEY_DURATION`, `release()` in `finally`. No thumbnail, no embedded picture, no
  user-controlled input.
- **VC-4 — Audio files are private, unshared, unscanned (privacy).** Clips live under
  `filesDir` (app-private, mode-private by default; zero `MODE_WORLD_*` / `setReadable` /
  `chmod` hits repo-wide). Zero `MediaScannerConnection.scanFile`, zero `FileProvider` /
  `getUriForFile`, zero `ACTION_SEND` / `createChooser` hits — the only `Intent`s in main
  code are `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (`AndroidVoiceEngines.kt:111,150`)
  and the deep-link `VIEW` intents in `MainActivity.kt`. Private audio can never surface in
  the Gallery or in another app's share sheet.
- **VC-5 — No backup / device-transfer exfiltration (privacy).**
  `AndroidManifest.xml`: `android:allowBackup="false"`,
  `android:fullBackupContent="false"`,
  `android:dataExtractionRules="@xml/data_extraction_rules"`;
  `res/xml/data_extraction_rules.xml` excludes every domain (`root`, `file`, `database`,
  `sharedpref`, `external`, and all `device_*` variants) under both `<cloud-backup
  disableIfNoEncryptionCapabilities="true">` and `<device-transfer>`. Contract-tested:
  `ProjectContractTest.kt:23` asserts `allowBackup == "false"`. The vault (DB + audio +
  models + persona) cannot leave the device via backup or device transfer.
- **VC-6 — Pseudonym substitution covers everything the export emits; audio has nothing to
  leak (privacy).** Export is text-only Markdown; `audioPath` never appears in
  `editor/MemoirExporter.kt` (prior audit §4, re-confirmed by grep). The appendix speaker
  field is the `Speaker` enum (`USER`/`ORB`, `data/Models.kt:8`), never a name. Clip
  filenames are `session_<id>_<timestamp>.m4a` — no names, no titles, no pseudonyms in the
  filename. The SAF export filename is the fixed `"memoirforge-export.md"`
  (`MainActivity.kt:195`); the user may rename it in the picker, which is their choice.
- **VC-7 — Aborted / partial clips are removed, not left behind (Pack 7-adjacent).**
  `voice/AudioVaultRecorder.kt:60-66` (`createNewFile()` guard against overwriting an
  existing timestamped clip; `mkdirs()` for the vault dir), `:97-107` (`abort()` stops,
  releases, and deletes the partial file, failing loudly if deletion fails), `:83-88`
  (`finish()` rejects zero-length clips and deletes via `abort()` on failure).
  `AudioVaultPolicy.requireStorage` (`:37-39`) refuses to record with < 64 MiB free.
- **VC-8 — STT never writes decoded audio to disk (Pack 6).**
  `voice/AndroidVoiceEngines.kt:111-125`: the saved clip is decoded by
  `voice/AacPcmDecoder.kt` straight into the `ParcelFileDescriptor` pipe feeding the
  on-device recognizer; `EXTRA_PREFER_OFFLINE` is set (`:116`). The decoder itself
  validates the format (`AacPcmDecoder.kt:26-30,53-56`: 16 kHz mono PCM16, first audio
  track only). No temp WAV, no cache file.
- **VC-9 — Busy-orb commands now explain instead of silently dropping (WO-006 DEEP-P3-03
  holds).** `ui/MemoirViewModel.kt:80-82`: the command loop emits
  `CommandGate.busyHint(orb)` ("Voice Orb is busy — tap Stop to interrupt",
  `:145-148`) via `_busyHints`, surfaced as a snackbar (`MainActivity.kt:92-94`).
  Verified present at `feea689`. Caveat (not a new finding): the command is still *not
  executed* — R-05 stands as filed; the hint mitigates the silence, not the drop.
- **VC-10 — No thumbnail surface at all (Pack 4 — N/A with reason).** See §6.
- **VC-11 — No FFmpeg surface (Pack 5 — N/A).** Zero `ffmpeg` / `FFmpegKit` hits in
  `android/` or `build.gradle.kts`; no native audio processing beyond llama.cpp (GGUF
  inference) and `MediaCodec` decode. Pack 5's LGPL `buildconf` rule has nothing to bite,
  and the standing decision it implies ("if this repo ever bundles FFmpegKit, use the LGPL
  build — the app is not GPL-licensed") should be recorded when that day comes, not now.
- **VC-12 — No Whisper surface (Packs 6–7 — migration spec only).** Zero `whisper` hits in
  `android/` or `docs/` (re-confirmed at `feea689`, matching handbook notes C-M6). The
  onset monitor is Pack 6's capture shape (16 kHz mono PCM16,
  `AndroidVoiceOnsetMonitor.kt:31-39`) with two deliberate deltas already recorded in the
  notes: source is `VOICE_COMMUNICATION` (not `VOICE_RECOGNITION`) and an
  `AcousticEchoCanceler` is attached — intentional, because the orb listens while speaking.
  The STT leg is platform on-device `SpeechRecognizer`, not whisper.cpp; there is no VAD
  model, no `abort_callback`, no JNI transcription to cancel. Packs 6–7 remain a migration
  spec for dictation, not a description of shipped code.

## 5. EXIF / GPS

**Live state: there is nothing to read or write.** No photos exist in the app (R-08, not
re-filed): no image column in `schema/memoir_v1.sql` or `data/Models.kt`, no image picker
(zero `GetContent` / `OpenDocument` image contracts — the only `OpenDocument` is the GGUF
model picker, `MainActivity.kt:63`), no cover-art path (R-14), no `Bitmap` decode of user
content (§6). The only images anywhere are the bundled webp backgrounds / launcher art
(§6), which carry no user EXIF and are never shared.

**What is missing if a photo path is added later** (concrete, checkable, not speculative
majors): (a) no `androidx.exifinterface:exifinterface` dependency — `build.gradle.kts`
dependencies list no exif library at all, so the Pack 2 prescription (AndroidX 1.4.2, *not*
platform `android.media.ExifInterface`) has no foothold; (b) no GPS-strip-before-share step
anywhere, because there is no share step; (c) no `ACCESS_MEDIA_LOCATION` /
`MediaStore.setRequireOriginal` path, because there is no third-party-photo read; (d) no
orientation handling (the 1–8 matrix), because there is no pixel rotation path. Filed
honestly as a minor / noted gap (S-05): this bites only when R-08/R-14 land, and the fix
belongs in that PR, not this one.

## 6. Thumbnails (Pack 4) — verified-clean, N/A with reason

There is **genuinely no thumbnail surface**:

- Zero `loadThumbnail` / `MediaMetadataRetriever`-for-art / `BitmapFactory` hits (§1).
- The only image decoding in the app is Compose `painterResource(...)` on **bundled**
  resources: splash/tab backgrounds (`MainActivity.kt:228-236`,
  `ui/ManuscriptScreen.kt:104`, `ui/OrbScreen.kt:96,182`,
  `ui/PersonaSettingsScreen.kt:31`, `ui/VaultScreen.kt:46`) and preset icons. All seven
  backgrounds are 768×1376 px webp, 9–39 KB on disk (`file` output verified: e.g.
  `bg_tab_orb.webp` 768×1376 VP8) — a full-screen decode is ~4 MB ARGB_8888, one at a time,
  resource-cached by Compose. No user-supplied dimensions, no grid of cells, no scrolling
  decode, no OOM vector from untrusted input.
- No `CancellationSignal` is needed because no cancellable decode exists; no cache keys are
  needed because nothing is cached per-user-content; the Pack 9 CI lint rule ("grep-fail any
  direct `loadThumbnail(` call") is vacuously satisfied — there are zero calls to lint.
- **Pack 4 verdict: N/A.** The three-tier guarded loader (`loadThumbnail` → MMR fallback →
  rotation, 512 px bound, `(uri, dateModified, size)` cache keys) is the correct work order
  for the Tagger's B2, not for this repo. If R-08 ever adds scene images, the loader must be
  built then — with a bounded decode and a cache key — and this section is the pointer to
  that obligation. No finding filed for its absence.

## 7. Pack 8 six-step atomic commit, mapped against the actual write paths

Pack 8's protocol: (1) stage source → app-cache `.tmp`; (2) normalize/prepare; (3) write
into the `.tmp`; (4) re-parse/verify the `.tmp`; (5) commit to the destination; (6) delete
temp in `finally` (and `scanFile` — N/A here, nothing is ever published to shared media).

| Write path | Stage | Verify | Install | Verdict |
|---|---|---|---|---|
| **GGUF model import** (`ai/ModelStorageManager.kt:67-116`) | `.import` staging file in `filesDir/models` (`:72`), deleted first if stale | Streaming SHA-256 over every byte (`:77,100`), exact `sizeBytes` equality (`:96`), GGUF magic bytes (`:98`) | `fd.sync()` (`:94`), `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)` (`:102-103`); sidecar `.verified.json` written by the same atomic helper (`:141-150`); staging deleted in `finally` (`:112-114`) | **Full Pack 8 shape — exemplary.** Also 1 MiB chunked streaming, oversize rejected mid-stream (`:84-88`). Tested: `ModelStorageManagerTest` verified-import + wrong-SHA rejection (prior audit §4). |
| **Persona store** (`persona/PersonaStore.kt:55-93`) | Journal file `.apply-journal.json` written first (`:56-61`); each file via `.tmp` (`:84`) | No read-back verify of the written bytes (in-memory content + `fd.sync()` is the only assurance) | `fd.sync()` (`:88`), `ATOMIC_MOVE` (`:90-91`); journal deleted after all files land (`:63`); crash recovery replays the journal in `init` (`:28-33`) | **Substantially follows.** The missing read-back verify is a polish gap inside an already-atomic shape, not a finding on its own. |
| **Seed DB copy** (`MemoirApplication.kt:44-53`) | `lexical_ref.db.tmp` (`:50`) | SHA-256 of resident vs bundled bytes decides whether a copy is needed at all (`:48`); no post-write integrity probe on the staged file (runtime `PRAGMA quick_check` on open, `LexicalRefDatabase.kt:12`, is the backstop) | `fd.sync()` (`:51`), `ATOMIC_MOVE` (`:52`) | **Follows.** ETL-side `integrity_check`/manifest gap is R-18, not re-filed. |
| **Vault DB writes** (`data/MemoirDatabase.kt:17-19`) | — (SQLite transaction) | `PRAGMA foreign_keys = ON`, WAL, `busy_timeout = 5000` | SQLite atomic commit per statement/transaction | **Follows by engine.** No app-level staging needed or expected. |
| **Audio clip recording** (`voice/AudioVaultRecorder.kt`) | None — `MediaRecorder` writes straight to the final path (`:129`) | `finish()` rejects zero-length clips (`:83-88`) | No rename; the file *is* the destination | **Deliberate exception, by design.** A crash mid-record must leave a recoverable partial clip — `AudioVaultRecovery` exists precisely to reclaim it (`AudioVaultRecovery.kt:11-26`). Staging would defeat crash recovery. Not a defect. |
| **Markdown export (SAF)** (`ui/MemoirViewModel.kt:103-113`) | None | None | Direct `openOutputStream`, single `write()` | **Does not follow — R-04, still open** (§2). The only write path in the app that violates the pattern every other writer follows. |

The pattern is the story: the repo already *knows* stage-verify-install — three of its four
private writers implement it, with tests — and the export path is the lone holdout. That is
why R-04 reads as a consistency failure, and why the fix is a small, well-precedented PR
(stage to `cacheDir`, `fsync`, verify, chunked copy — the prior audit's P2 plan), not a new
pattern to invent.

## 8. Findings

### S-01 — MAJOR — No way to delete a recorded voice clip: utterances and their audio files are unerasureable

**Evidence:**

- `core/MemoirStudio.kt:253-256` exposes exactly four deletes — `deleteChapter`,
  `deleteScene`, `deleteEntity`, `deleteOpenLoop`. There is **no `deleteUtterance`, no
  `deleteSession`, no "clear vault", no audio-file deletion** anywhere in `MemoirStudio` or
  the UI (`VaultScreen` / `ManuscriptScreen` offer delete only for chapters, scenes,
  entities, open loops).
- `data/MemoirDatabase.kt:56-59` has `deleteEmptySession(id)`, but it *refuses* any session
  that contains utterances (`require(utterances(id).isEmpty()) { "Sessions with
  primary-source utterances cannot be deleted" }`) — by design, a session holding voice
  recordings can never be deleted through it. Worse, it has **zero production callers**
  (grep: only `MemoirDatabaseTest.kt:34,56` call it) — it is dead API from the user's point
  of view.
- There is no `DELETE FROM utterances` statement anywhere in main code, and no
  `File.delete()` call against an audio path anywhere except the recorder's own abort path
  (`AudioVaultRecorder.kt:106`, partial-clip cleanup only).
- Consequence: every voice recording the user ever makes — raw voice, the most
  biometrically sensitive data in the vault, attached to verbatim text and real names —
  accumulates in `filesDir/memoir_vault/audio/` forever. The user cannot remove a
  mis-recorded turn, a clip recorded by mistake, or their own voice on request. The app
  positions itself as a *private* vault ("The private vault", `VaultScreen.kt:50`; "The
  real name stays in the private vault", `ManuscriptScreen.kt:218`) but gives the user less
  control over their voice data than over a chapter title.

**Handbook:** Pack 3 (scoped storage is about user control of their media, not just
permissions); Pack 2 privacy corollary (data the user cannot remove is data the user does
not control). This is the privacy finding of this track.

**Plan (draft only — do not build):**

1. `data/MemoirDatabase.kt`: add `deleteUtterance(id)` — delete the row, return the stored
   `audioPath` so the caller can unlink the file; add `deleteSession(id)` — delete the
   session's utterances (collecting their audio paths), then the session row. Both
   `@Synchronized`, in the style of the existing deletes.
2. `core/MemoirStudio.kt`: add `deleteUtterance(id)` / `deleteSession(id)` operations that
   call the DB delete, then delete each returned audio file **only if** its canonical path
   is confined to `filesDir/memoir_vault/audio/` and ends `.m4a` (reuse the
   `AudioVaultPlayer` confinement check as a shared helper — see S-03), best-effort with a
   surfaced error if unlinking fails after the row is gone.
3. `ui/VaultScreen.kt`: confirmation-gated delete affordance per utterance (voice clips)
   and per session, wired through the existing `MemoirViewModel.run {}` channel (note:
   WO-006 DEEP-P3-02 already wired confirmation-gated deletes for chapters/scenes/entities/
   open loops — follow that exact UI pattern).
4. **Tests:** `MemoirDatabaseTest` — deleting an utterance removes the row and returns the
   path; deleting a session removes all its utterances; `AudioVaultRecorder`/player-style
   test — file outside the vault dir is never unlinked (traversal guard); ViewModel test —
   delete while orb is busy surfaces the busy hint, not a silent drop (R-05 interaction).
   Also add a repo test asserting `deleteEmptySession` is either wired to a Studio operation
   or removed as dead API.

### S-02 — MAJOR — Vault DB and voice clips are plaintext at rest; the "private vault" relies solely on the OS sandbox

**Evidence:**

- Zero `encrypt` / `SQLCipher` / `sqlcipher` hits in `android/app/src/main`,
  `docs/MASTER_BLUEPRINT.md`, or `README.md` at `feea689`. `build.gradle.kts` has no
  SQLCipher / `EncryptedFile` / Tink dependency; the only SQLite is
  `androidx.sqlite:sqlite-bundled:2.5.0` (`build.gradle.kts`).
- `memoir.db` is a plaintext SQLite database in the private database dir
  (`MemoirApplication.kt:56`, `MemoirDatabase.kt:15-22` — WAL, foreign keys, busy timeout,
  no encryption pragma). It holds verbatim speech, real names, entity tables, and absolute
  audio paths (`schema/memoir_v1.sql:17,25-52`).
- Voice clips are plaintext AAC/MPEG-4 files in `filesDir/memoir_vault/audio/`
  (`AudioVaultRecorder.kt:121-129`). Persona files and the GGUF model are likewise
  plaintext (the model is public by design; the persona files are user-authored text).
- The app *does* invest in privacy at the boundary — `allowBackup="false"`,
  `fullBackupContent="false"`, extraction rules excluding every domain (VC-5) — which shows
  the privacy intent is real. But all of that protects against backup/transfer extraction,
  not against the data at rest: on a rooted device, a forensic image, an unlocked bootloader
  dump, or any other app that gains root, the entire vault (voice + verbatim text + real
  names) reads out in the clear. The sibling repo HuntingDog encrypts its field vault with
  Room/SQLCipher for exactly this threat; LexiForge's audit filed the same shape as a major
  (SE-M3, plaintext Studio DB). The "private vault" label (`VaultScreen.kt:50`,
  `ManuscriptScreen.kt:218`) promises more than the sandbox delivers.

**Honest calibration:** the OS sandbox *is* a real control — on a non-rooted device with a
locked bootloader, private internal storage is not readable by other apps, and this is the
Android default posture. This is rated major, not blocker, because there is no live leak
(no export, share, backup, or network path exposes the plaintext — VC-4/VC-5/VC-6) and no
broken promise in a doc (no doc claims encryption). It is a defense-in-depth gap against
the product's own positioning, and it becomes a blocker the day the vault is synced,
backed up, or moved off-device in any form.

**Handbook:** Pack 2 privacy (a vault that holds voice + identity needs at-rest protection,
not just access control); Pack 8 (verify-before-install assumes the stored bytes are the
bytes you verified — true here, but only while the device is intact).

**Plan (draft only — do not build):**

1. Decision for Glenn first: SQLCipher for `memoir.db` (matching HuntingDog's precedent)
   vs. `EncryptedFile` (Jetpack Security) per audio clip vs. both. Recommend SQLCipher for
   the DB first (single choke point, all names/text/paths), audio second.
2. Key management: Android Keystore-backed key, never in `SharedPreferences` or the DB;
   migration path that encrypts the existing plaintext DB in place (stage-verify-install —
   copy to `.tmp`, encrypt, verify `quick_check` on the ciphertext, atomic rename; the
   repo already has this shape three times over, §7).
3. `MemoirApplication.kt` — open path changes; `MemoirDatabase` constructor takes an
   encrypted connection; `LexicalRefDatabase` (public seed data) stays plaintext.
4. **Tests:** migration test (plaintext fixture DB → encrypted, all rows present,
   `quick_check` ok, old plaintext bytes gone); wrong-key open fails; startup test that a
   tampered ciphertext is rejected before any vault read. Note the 16 KB page-size
   interplay: SQLCipher + bundled SQLite 2.5.0 must still pass the existing ELF/zipalign CI
   gate, and the K1-style 16 KB alignment question (LexiForge) should be checked for the
   SQLCipher `.so` before merging.

### S-03 — MINOR — `AacPcmDecoder.decode` takes an unconfined path; the player confines, the decoder does not

**Evidence:**

- `voice/AacPcmDecoder.kt:15-18`: `decode(path: String, output: OutputStream)` calls
  `extractor.setDataSource(path)` with **no validation at all** — no canonical-directory
  check, no extension check, no existence check before the extractor opens it.
- Contrast `voice/AudioVaultPlayer.kt:25-31` (VC-2): canonical parent == vault audio dir,
  `.m4a` only, `isFile` required. And `voice/AudioVaultRecovery.kt:17-19`: canonical-parent
  check + filename regex. Two of the three consumers of `audioPath` confine; the decoder is
  the odd one out.
- **Why it is minor, not major:** every live caller passes `audioPath` straight from the
  DB (`AndroidVoiceEngines.kt:125`, via `retryTranscription` on the pending clip,
  `VoiceOrbController.kt:126-128`), and the only writers of that column are the recorder
  (canonical vault path, `AudioVaultRecorder.kt:86`) and recovery (same). There is no
  user-controlled path into the decoder today, and the DB is private. The hole opens only
  if a future writer (import, restore, sync, or a bug in a new `appendUtterance` caller)
  ever sets `audioPath` to an arbitrary string — at which point `setDataSource` would hand
  an arbitrary file to `MediaExtractor` and feed its audio into the on-device recognizer
  (and its failure modes into user-visible error text). That is a latent trust-boundary
  inconsistency, not a live exploit.

**Handbook:** Pack 3 (validate the path at the trust boundary, not just at the writer);
Pack 4-adjacent (the decoder is the app's only `MediaExtractor` consumer).

**Plan (draft only — do not build):**

1. Extract the confinement check from `AudioVaultPlayer.play` into a shared
   `AudioVaultPolicy.requireVaultClip(filesDirectory, path)` (canonical parent ==
   `memoir_vault/audio`, `.m4a`, `isFile`) and call it at the top of
   `AacPcmDecoder.decode` — or, better, change `decode` to take the `File` the caller
   already confined rather than a raw `String`.
2. **Tests:** decoder rejects a path outside the vault dir, a `..` traversal, and a
   non-`.m4a` file, all before `setDataSource` is reached (fake `MediaExtractor` not
   needed — assert the thrown message); existing STT retry tests stay green with a
   legitimately confined clip.

### S-04 — MINOR — Model import has no pre-import free-space check; the only disk gate runs at load time, after the copy

**Evidence:**

- `ai/ModelStorageManager.kt:67-116` (`import`): streams up to `spec.sizeBytes`
  (**491,400,032 bytes** for the only approved model, `ModelCatalog.kt:25-35`) in 1 MiB
  chunks with an oversize abort (`:84-88`) — but **no `StatFs` / `usableSpace` check
  before or during the stream**. On a nearly-full disk the import fails mid-copy with a
  raw `IOException` (disk full), after minutes of writing; the staging file is cleaned up
  (`:112-114`) and the installed model untouched, so it is safe but user-hostile and
  wasteful.
- The disk gate exists — `core/HardwareGate.kt:46`: `canLoadModel` requires
  `freeStorageBytes >= modelSizeBytes + 512_000_000L` — but it is enforced only at engine
  load time (`ai/LlamaCppMemoirEngine.kt:77`), i.e. **after** `import()` has already
  streamed the file (`core/MemoirStudio.kt:74-77` calls `import` then `loadModel`). A user
  can successfully import a model the gate would then refuse to load.
- **Book-rule arithmetic (honest note):** for the current 491 MB model, `size + 512 MB`
  (≈ 1,003 MB) coincidentally *exceeds* Pack 7's 2× rule (≈ 983 MB) and the Local AI
  book's 1.5× rule (≈ 737 MB). But the rule is absolute (`+512 MB`), not proportional:
  for a future model at the `TIER_8GB_STANDARD` cap of 2.4 GB (`HardwareGate.kt:16-19`),
  `+512 MB` is only ≈ 1.21× — below both books. The gate's *shape* (absolute add-on,
  enforced at load) is the defect, not its current numeric value.

**Handbook:** Pack 7 (StatFs disk check before starting a model delivery — 2×; the Local
AI book says 1.5×; the two books disagree and Glenn's call is still open — see the
handbook notes §E3 / decision D5). Note Pack 7's HTTP Range resume is N/A here: the
import is a user-picked SAF stream, not a download, so there is nothing to resume — the
applicable Pack 7 rule is the disk check + `.tmp` + SHA-256 + atomic rename, of which only
the disk check is missing.

**Plan (draft only — do not build):**

1. `ai/ModelStorageManager.import`: before opening the stream, check
   `directory.usableSpace >= spec.sizeBytes * 2` (Pack 7's stricter rule; or
   `max(1.5×, +512 MB)` if Glenn picks the Local AI rule — record the choice, don't
   re-litigate it) and throw a clear "not enough free space" error naming the required
   bytes. Reuse `AndroidDeviceConditions`' `StatFs` shape (`core/DeviceConditions.kt:22`)
   or the recorder's `usableSpace` lambda pattern (`AudioVaultRecorder.kt:45`).
2. `core/MemoirStudio.kt:71-83` (`importModel`): surface the pre-flight failure before
   the SAF stream is opened, so the user is told *before* the copy starts.
3. **Tests:** `ModelStorageManagerTest` — fake directory with low `usableSpace` rejects
   the import before any byte is written (assert staging file never created); boundary
   test at exactly 2×; existing verified-import / wrong-SHA tests stay green.

### S-05 — MINOR (noted gap, not live) — No EXIF/GPS infrastructure exists for the day photos arrive (R-08/R-14 trigger)

**Evidence:** no `androidx.exifinterface` dependency in `android/app/build.gradle.kts`
(dependencies list, full read — Compose, lifecycle, sqlite-bundled, coroutines,
serialization only); zero `ACCESS_MEDIA_LOCATION` / `setRequireOriginal` / orientation
handling anywhere; no GPS-strip step anywhere (there is no share step to strip *for*).
This is **not** a live defect — there are no photos to leak GPS from — and it must not be
rated higher. It is filed so the obligation is on record at the point where it will be
cheapest to meet it: the PR that implements R-08 (`Figure`) or R-14 (cover art).

**Handbook:** Pack 2 (ExifInterface 1.4.2 via AndroidX, in-place `"rw"` FD edits, GPS
strip `TAG_GPS_LATITUDE/LONGITUDE` + `_REF` before sharing, `ACCESS_MEDIA_LOCATION` +
`setRequireOriginal` for unredacted GPS reads).

**Plan (draft only — do not build):**

1. When R-08/R-14 lands: add `androidx.exifinterface:exifinterface:1.4.2` (verified real,
   stable 3 Dec 2025 — handbook notes §Pack 2) to `build.gradle.kts`; never import
   platform `android.media.ExifInterface` (the Tagger's C-M1 mistake — don't repeat it).
2. Cover/figure import path: read orientation via
   `getAttributeInt(TAG_ORIENTATION, ORIENTATION_NORMAL)` and rotate per the 1–8 matrix;
   strip GPS tags before any share/export of the image; if the picker ever reads
   third-party photos, gate the GPS read behind `ACCESS_MEDIA_LOCATION` +
   `setRequireOriginal` and document that GPS is read only to strip it.
3. **Tests:** golden 64×64 EXIF JPEG fixture (Pack 9's shape) — write comment + strip GPS
   on a rotated JPEG, assert GPS tags null and orientation/pixel dimensions unchanged;
   export test asserting no GPS tags survive into any exported file.

### S-06 — MINOR (decision, not defect) — Vault clips are recorded with `MIC`, not `VOICE_RECOGNITION`, so the STT feed gets OEM-processed audio

**Evidence:**

- `voice/AudioVaultRecorder.kt:123`: `current.setAudioSource(MediaRecorder.AudioSource.MIC)`.
  The clip this records is the *same* clip later decoded and fed to the on-device
  recognizer (`AndroidVoiceEngines.kt:125`, `AacPcmDecoder.decode(source.audioPath, ...)`).
- Pack 6 prescribes `VOICE_RECOGNITION` for the ASR feed precisely because it disables OEM
  AGC / noise suppression, which distorts speech features. `MIC` leaves that processing
  on. The onset monitor already made the opposite, deliberate choice
  (`VOICE_COMMUNICATION` + AEC, `AndroidVoiceOnsetMonitor.kt:34`) for its own reason (the
  orb listens while speaking) — but nobody has recorded *why* the archival recorder uses
  `MIC`, and the two choices pull in different directions for the same audio.
- **Why minor:** this is plausibly the right call for an *archival* clip (a memoir wants
  the room as it sounded, not a feature-stripped feed), and there is no evidence in this
  audit that recognition accuracy suffers on Glenn's device — no accuracy measurement
  exists either way. Filing as a decision to record, not a bug to fix.

**Handbook:** Pack 6 (capture shape: `VOICE_RECOGNITION`, 16 kHz mono PCM16 — the rate and
channel already match; only the source differs).

**Plan (draft only — do not build):**

1. Decision for Glenn: keep `MIC` for archival fidelity (document the reason in a code
   comment at `AudioVaultRecorder.kt:123` and in `docs/MASTER_BLUEPRINT.md`), or switch
   the recorder to `VOICE_RECOGNITION` and accept processed audio in the archive, or
   record the clip once and note the trade-off. Do not dual-record — two simultaneous
   `MediaRecorder`s on a mid-range phone is a new failure mode for a marginal gain.
2. **Tests (if switched):** device-side A/B on Glenn's Moto G — same passage, both
   sources, assert on-device recognition word-error-rate does not regress (or accept the
   archival reason and close with documentation only). No JVM test can settle this; it is
   a device measurement.

## 9. What this track did not verify

- **On-device SAF behaviour** (what a real `ContentResolver` does on interruption) — no
  device, no Android SDK on this VM; R-04/S-04 rest on the documented `ContentResolver`
  contract and the code as written.
- **Actual recognition accuracy under `MIC` vs `VOICE_RECOGNITION`** (S-06) — needs Glenn's
  Moto G; no measurement was possible here.
- **Whether the vault plaintext (S-02) is exploitable on Glenn's device** — depends on
  root/lock state, not on code; the finding is the absence of the control, not a
  demonstrated extraction.
- **Pixel dimensions of the store graphics** (`store/feature_graphic_1024x500.png`,
  `store/play_store_icon_512.png`) — cited from filenames only, as in the prior audit; the
  bundled webp dimensions were verified by header read (§6).
- **Whether CI is green on `feea689`** — workflow file not re-read on this track; the prior
  audit's CI notes stand.

## 10. Ranked implementation-PR plans (draft plans only — nothing built)

| Plan | Findings | Scope (draft) | Gating |
|---|---|---|---|
| **S-P1 — Utterance/session deletion** | S-01 | `MemoirDatabase.deleteUtterance/deleteSession` + `MemoirStudio` ops + VaultScreen confirmation-gated UI + confinement-shared helper (with S-03) + tests incl. traversal guard | None — land first; the privacy gap |
| **S-P2 — At-rest encryption** | S-02 | SQLCipher (or EncryptedFile) decision → key management → in-place migration with stage-verify-install → startup + tamper tests → CI ELF/16 KB re-check | Glenn's decision (SQLCipher vs EncryptedFile; DB-first vs audio-first) |
| **S-P3 — Decoder confinement + import disk gate** | S-03, S-04 | Shared `requireVaultClip` helper + `AacPcmDecoder` call-site change + `ModelStorageManager.import` pre-flight 2× (or 1.5×) check + Studio surfacing + tests | Disk-rule choice (2× vs 1.5× — handbook D5, still open) |
| **S-P4 — Photo-readiness checklist** | S-05, S-06 | ExifInterface 1.4.2 dep + GPS-strip + orientation handling (gated on R-08/R-14 landing); `MIC` vs `VOICE_RECOGNITION` decision recorded + device A/B if switched | R-08/R-14 (S-05); Glenn's call (S-06) |

## 11. Track provenance

| Item | Evidence |
|---|---|
| Zero-hit greps (§1) | `grep -rn` over `android/app/src/main` + `android/app/src/test` at `feea689` |
| Manifest permission matrix (§3) | `android/app/src/main/AndroidManifest.xml` (full read) + `android/app/build.gradle.kts` (full read) |
| Audio inventory (§3) | `voice/AudioVaultRecorder.kt`, `voice/AudioVaultPlayer.kt`, `voice/AacPcmDecoder.kt`, `voice/AudioVaultRecovery.kt`, `voice/AndroidVoiceEngines.kt`, `voice/AndroidVoiceOnsetMonitor.kt`, `data/Models.kt:18`, `data/MemoirDatabase.kt:56-90`, `schema/memoir_v1.sql:17` |
| SAF / model / persona / seed (§2, §7) | `ui/MemoirViewModel.kt:103-113`, `core/MemoirStudio.kt:71-83,243-248`, `MainActivity.kt:63-68,195`, `ai/ModelStorageManager.kt:25-150`, `persona/PersonaStore.kt:22-93`, `MemoirApplication.kt:44-53`, `core/HardwareGate.kt:40-47`, `ai/LlamaCppMemoirEngine.kt:77` |
| Privacy (§3–§4) | `res/xml/data_extraction_rules.xml`, `ProjectContractTest.kt:23`, `editor/MemoirExporter.kt` (grep: no `audioPath`), `manifests/assets_manifest.json` |
| Images / thumbnails (§6) | `file` on `res/drawable-nodpi/*.webp` (768×1376, 9–39 KB); `painterResource` call sites in `MainActivity.kt`, `ManuscriptScreen.kt`, `OrbScreen.kt`, `PersonaSettingsScreen.kt`, `VaultScreen.kt` |
| WO-006 premise check (§2) | `docs/WO-006_REMEDIATION.md` (DEEP-P2-01–05, DEEP-P3-01–06 — no SAF item) + `ui/MemoirViewModel.kt:103-113` at `feea689` |

*Track written read-only against worktree `~/workspace/sovereign-memoirforge-audit-wt-2`
(HEAD `feea689`, clean). Nothing was built, committed, pushed, or PR'd.*
