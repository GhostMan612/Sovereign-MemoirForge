# Shared GGUF store — device-only checks (laptop / Moto G)

Status: SPEC for the legs CI cannot run. The JVM legs are covered by unit
tests (`GgufHeaderTest`, `ModelsIndexTest`, `ModelSuggesterTest`,
`SharedGgufDownloaderTest`, `GgufMigrationTest`, `LlamaCppSharedModelTest`)
and the on-device mechanics by instrumentation tests
(`SharedGgufStoreDeviceTest`, `LlamaCppSharedModelDeviceTest` — run them with
`./gradlew connectedDebugAndroidTest` from `android/` on a connected device
or emulator). What follows needs a human, a real SAF grant, and a real model.

Spec: `~/workspace/shared-gguf-store/SPEC.md` (§12 MemoirForge, §13
acceptance). Implementation: `ai/SharedGgufStore.kt`,
`ai/LlamaCppMemoirEngine.kt` (`loadSharedModel`), `core/MemoirStudio.kt`
(shared-store operations), `ui/PersonaSettingsScreen.kt` (Shared Model
Folder card), `ui/MemoirViewModel.kt`, `MainActivity.kt` (SAF tree picker).

## D1. First-run setup + persistent grant (Moto G 2025)

1. Fresh install (or Clear storage). Open Settings → Shared Model Folder.
2. In the Files app, create a folder named `.Sovereign_GGUFs` at the top
   of internal storage (not inside Documents).
3. Back in MemoirForge, tap "Set up shared model folder". In the system
   folder picker, navigate to the top of internal storage and pick the
   `.Sovereign_GGUFs` folder itself. Android 11+ will not let an app pick
   the storage root itself — pick the folder, not the root. (Picking a
   bare parent such as Documents must be refused with the "pick the folder
   itself" message; no second `.Sovereign_GGUFs` is ever created.)
4. Accept: Settings shows `/storage/emulated/0/.Sovereign_GGUFs` (check
   with a file manager that shows hidden files, or
   `adb shell ls /sdcard/.Sovereign_GGUFs`).
5. Kill the app (swipe away) and reopen. Settings still shows
   `/storage/emulated/0/.Sovereign_GGUFs` — the grant persisted across restart.
6. Repeat with an app that already created the folder (HuntingDog /
   LexiForge, once they land their integrations): the second app must
   **adopt** the same folder, never create a second `.Sovereign_GGUFs`.

Accept: one folder, grant survives restart, second app adopts.

## D2. Real fd-path load + short generation (Moto G 2025)

Precondition: the catalog model `qwen2.5-0.5b-instruct-q4_k_m.gguf` is in
the shared folder — either downloaded in-app (D4) or placed there by
another Sovereign app.

1. Settings → Shared Model Folder → the model lists as verified with
   `MOSTLY_Q4_K_M · 0.5B params`.
2. Tap **Load**. The engine status (Resident Engine card) shows
   `Qwen2.5 0.5B Instruct · Q4_K_M`, model loaded.
3. Run one interview turn (voice or text) and confirm a native turn
   completes (status shows `last turn … tok/s`, not a deterministic
   fallback reason).
4. After the load, verify no copy exists in app-private storage:
   `adb shell "ls -R /data/data/com.sovereign.memoirforge/files/models"` —
   the directory must be empty or absent, and no `.gguf` may exist
   anywhere under `/data/data/com.sovereign.memoirforge/` except a legacy
   model the user declined to migrate.
5. Unload (app trim / force-stop path) and confirm the fd is released
   (no fd leak across repeated load/unload cycles — `adb shell ls -l
   /proc/<pid>/fd | grep Sovereign` while loaded shows one fd; after
   unload it is gone).

Accept: native generation runs from the shared folder via the fd path;
no app-private copy exists after load.

## D3. Migration of a legacy private model (Moto G 2025)

Precondition: a build predating the shared store with the catalog model
imported into private storage (`files/models/qwen2.5-0.5b-instruct-q4_k_m.gguf`).

1. Update to this build. Set up the shared folder (D1).
2. Settings shows the migration candidate `qwen2.5-0.5b-instruct-q4_k_m.gguf`
   with a **Move** button. Tap it.
3. Accept: the file appears in `.Sovereign_GGUFs/` with a `models.json`
   entry, the private copy is deleted, and the model loads from the
   shared folder on next launch.
4. The candidate never reappears (moved marker) — not on relaunch, not
   after a rescan.
5. Decline path: on a second device, tap nothing (leave the candidate);
   the app keeps using the legacy private file and asks again only after
   the next app update, not on every launch.

Accept: copy + verify + delete, once, never re-prompted; decline keeps
the legacy file usable.

## D4. Real catalog download (Moto G 2025, network required)

1. Empty shared folder. Settings shows the suggestion
   "Qwen2.5 0.5B … smallest approved model that fits" with a Download button.
2. Tap Download. Progress shows; on completion the model lists as verified
   with a `models.json` entry (`added_by: com.sovereign.memoirforge`,
   `verified_at` set).
3. Tamper leg (laptop): download the file, flip one byte in the temp copy
   before install — the install must refuse and leave no file in the
   shared folder. (The unit test covers the same path on the JVM with a
   synthetic stream; this leg proves it against the real host.)
4. Cancel leg: cancel mid-download — no partial file in the shared folder.

Accept: verified download lands with an index entry; tamper/cancel leave
nothing behind.

## D5. Grant loss re-prompts (Moto G 2025)

1. With the folder set up, revoke the grant: Settings → Apps → MemoirForge
   → Permissions → Files and media → revoke, or remove the app from the
   folder's access in the Files app.
2. Reopen MemoirForge → Settings. The card must show "The shared folder
   permission was lost. Pick the folder again" with a re-pick button.
3. The app must NOT silently download a model into private storage while
   the grant is lost (tap Download with no grant: it refuses with
   "Pick the shared model folder first").
4. Re-pick the `.Sovereign_GGUFs` folder itself: the same folder is
   adopted with its models intact.

Accept: grant loss is visible and re-prompts; no silent private download.

## D6. Suggester on the Moto G (4 GB)

With the shared folder holding a Qwen3.5-0.8B file (placed by another
Sovereign app) and no 0.5B file, the suggestion must name the 0.8B model
as present-and-fitting. With only a 3B+ file present, the suggestion must
be "No known model fits" — never a 3B+ recommendation on this device.
(LFM3-1.7B, when present, is suggested: ~1.07 GB fits the 1.1 GB tier
ceiling. The JVM `ModelSuggesterTest` pins all three cases.)

## D7. Legacy Documents folder migration (Moto G 2025)

Precondition: a build predating the root re-point, with models in
`Documents/.Sovereign_GGUFs` (the old canonical location).

1. Update to this build. Settings still shows the old folder working
   (`Documents/.Sovereign_GGUFs`) — existing installs are not broken by
   the re-point.
2. Settings shows the legacy card: "Your models are still in the old
   shared folder (Documents/.Sovereign_GGUFs)". No Move button yet.
3. In the Files app, create `.Sovereign_GGUFs` at the top of internal
   storage. Tap "Change folder" and pick that folder. Settings now shows
   `/storage/emulated/0/.Sovereign_GGUFs`, and the legacy card gains a
   "Move models to the new shared folder" button.
4. Tap Move. Accept: every `*.gguf` appears in the root folder with a
   `models.json` entry, the old copies are deleted, and the legacy
   folder itself is removed (it was empty afterwards). The card never
   reappears — not on relaunch, not after a rescan.
5. Collision leg (laptop): place a different file under the same name in
   both folders before tapping Move. Accept: the root copy is kept, the
   legacy copy is left in place, the move reports the failure by name,
   and the card stays until the user resolves it manually.

Accept: copy + verify + delete, once, never re-prompted; collisions never
overwrite and never lose a model.

## Decided (Glenn's call, 6 Dec 2026)

- **Canonical shared folder**: **`/storage/emulated/0/.Sovereign_GGUFs`**
  — internal-storage root, one folder, shared by all Sovereign AI apps,
  never downloaded twice (Glenn's global call, 6 Dec 2026 21:42 CST,
  Atlas chat). Documents is OUT. The SAF picker cannot grant the storage
  root itself (Android 11+), so onboarding never asks for the root: the
  user creates `.Sovereign_GGUFs` at the root in their file manager and
  picks that folder in the picker; the stored grant points at the folder
  itself. A bare parent pick is refused before anything is persisted.
  Legacy `Documents/.Sovereign_GGUFs` installs are detected and migrated
  by the app (copy + SHA-256 verify + delete, D7) — no model is lost and
  no second folder is ever created.
- **Catalog model**: the default catalog model is **Qwen3.5-0.8B**, pinned
  to the bartowski build (`bartowski/Qwen_Qwen3.5-0.8B-GGUF`,
  `Qwen_Qwen3.5-0.8B-Q4_K_M.gguf`, 579,615,840 bytes, SHA-256
  `fb044e93939a70469c905781334f5de1e6c8b608ced6cbc8c9249bd4127d9526`,
  verified live from the HuggingFace tree API + file resolve endpoint).
  Qwen ships SafeTensors only — there is no publisher GGUF to pin, so
  the bartowski community build is the pin. Qwen2.5-0.5B Instruct
  (`qwen2.5-0.5b-instruct-q4_k_m.gguf`, 491,400,032 bytes) stays approved,
  not default. The shared spec's §6 names Qwen3.5-0.8B / LFM3-1.7B as the
  cross-repo recommendations; those models remain visible, verifiable,
  and loadable through the scanner when another Sovereign app places them
  in the shared folder.

## Open decisions (Glenn's — not decided here)

- **Download resume**: HTTP Range resume is implemented
  (`SharedGgufDownloader`); the resume-against-a-real-host leg is part of
  D4 rather than CI (no network in unit tests).
- **Two folders**: if the user picks a different parent in each app, two
  `.Sovereign_GGUFs` folders result. The onboarding copy names the root
  folder (`/storage/emulated/0/.Sovereign_GGUFs`) as the canonical one to
  keep all five apps on the same one, and a bare-parent pick is refused
  by the app (classify gate) instead of creating a folder there. The old
  Documents folder is the legacy-migration case (D7), not a second live
  folder (known limitation, spec v1 §10).
