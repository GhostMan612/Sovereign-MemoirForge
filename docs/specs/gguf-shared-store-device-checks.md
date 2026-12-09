# Shared GGUF store — device-only checks (laptop / Moto G)

Status: SPEC for the legs CI cannot run. The JVM legs are covered by unit
tests (`GgufHeaderTest`, `ModelsIndexTest`, `ModelSuggesterTest`,
`GgufMigrationTest`, `LlamaCppSharedModelTest`,
`SharedGgufStoreDocumentsTest`, `SharedGgufStoreHardenedTest`,
`ModelsIndexLeaseTest`)
and the on-device mechanics by instrumentation tests
(`SharedGgufStoreDeviceTest`, `LlamaCppSharedModelDeviceTest` — run them with
`./gradlew connectedDebugAndroidTest` from `android/` on a connected device
or emulator; never against a device holding a real vault without a backup).
What follows needs a human, a real SAF grant, and a real model.

**Superseded by WO-008 (zero-INTERNET acquisition):** the app no longer
downloads models. The D4 download legs and the download half of D14 are
obsolete: a missing model opens in the browser at its exact GGUF file URL and
is imported through the SAF picker. The 2× free-space gate still applies to
the private-storage import.

Spec: `~/workspace/shared-gguf-store/SPEC.md` (§12 MemoirForge, §13
acceptance). Implementation: `ai/SharedGgufStore.kt`,
`ai/LlamaCppMemoirEngine.kt` (`loadSharedModel`), `core/MemoirStudio.kt`
(shared-store operations), `ui/PersonaSettingsScreen.kt` (Shared Model
Folder card), `ui/MemoirViewModel.kt`, `MainActivity.kt` (SAF tree picker).

## D1. First-run setup + persistent grant (Moto G 2025)

1. Fresh install (or Clear storage). Open Settings → Shared Model Folder.
2. Tap "Set up shared model folder". The picker opens at **Documents**
   (D9 convergence hint — `EXTRA_INITIAL_URI` points at
   `Documents/.Sovereign_GGUFs` when it exists, at Documents otherwise).
   Pick **Documents** in the system folder picker.
3. Accept: a hidden `.Sovereign_GGUFs` folder appears under Documents
   (check with a file manager that shows hidden files, or `adb shell ls
   /sdcard/Documents/.Sovereign_GGUFs`).
4. Kill the app (swipe away) and reopen. Settings still shows
   `Documents/.Sovereign_GGUFs` — the grant persisted across restart.
5. Repeat with an app that already created the folder (HuntingDog /
   LexiForge, once they land their integrations): the second app must
   **adopt** the same folder, never create a second `.Sovereign_GGUFs`.

Accept: one folder, grant survives restart, second app adopts.

## D2. Real fd-path load + short generation (Moto G 2025)

Precondition: the catalog model `qwen2.5-0.5b-instruct-q4_k_m.gguf` is in
the shared folder — placed there by another Sovereign app, or imported after
a browser download.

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
4. Re-pick Documents: the same `.Sovereign_GGUFs` is adopted with its
   models intact.

Accept: grant loss is visible and re-prompts; no silent private download.

## D9. Convergence hint — picker opens at the shared folder (Moto G 2025)

Device leg T1 (global shared-path design §6): the `EXTRA_INITIAL_URI`
construction (`primary:Documents/.Sovereign_GGUFs`) is assumed/untested
— the JVM tests pin the string, the device proves the picker.

1. With the folder already set up, tap "Change folder". Accept: the
   picker opens at `Documents/.Sovereign_GGUFs` itself.
2. Fresh install (no folder yet). Tap "Set up shared model folder".
   Accept: the picker opens at Documents (the safe fallback — never an
   error, never a dead end).
3. Record the exact document-ID string the picker honoured (confirm or
   correct `primary:Documents/.Sovereign_GGUFs`).

Accept: picker opens at the folder when it exists, at Documents when it
does not; the exact URI is recorded.

## D10. Rename resilience — folder resolved by document ID (Moto G 2025)

Device leg T7 (global shared-path design §6): the pre-hardening failure
mode was a rename silently orphaning the models into a second empty
folder.

1. With the folder set up and a model inside, rename `.Sovereign_GGUFs`
   via the Files app (e.g. to `.Sovereign_GGUFs-old`).
2. Reopen MemoirForge → Settings. Accept: the model still lists (the
   folder is resolved by stored document ID, not by name) and no second
   `.Sovereign_GGUFs` folder is created.
3. Rename it back. Accept: the model still lists; still one folder.

Accept: rename does not orphan models and never creates a second folder.

## D11. Grant recovery after data-clear (Moto G 2025)

Device leg T2 (global shared-path design §6): whether the system-side
persisted grant survives Clear data decides whether recovery works at all.

1. With the folder set up, Settings → Apps → MemoirForge → Storage →
   Clear data (NOT uninstall).
2. Reopen MemoirForge → Settings. Accept EITHER: (a) the grant is
   recovered silently — Settings shows `Documents/.Sovereign_GGUFs`
   with its models, no re-pick asked; or (b) the grant is genuinely gone
   and the card re-prompts with the same setup flow. Record which one
   happened — it settles whether the system grant survives data-clear.
3. If (a): confirm the recovered grant loads a model (D2 flow).

Accept: recovery happens when the system grant survives; otherwise a
clean re-prompt, never a silent private download.

## D12. Index hardening — rescan rebuilds (Moto G 2025)

1. With two models in the folder, delete one model's `models.json` entry
   by hand (laptop: pull the file, remove the entry, push it back) — the
   file itself stays.
2. Settings → Rescan. Accept: the model lists again with its entry
   rebuilt (a lost entry is metadata, never a lost model).
3. Delete a model file from the folder (Files app), then Rescan. Accept:
   its index entry is gone after the rescan (no stale entry for a
   deleted file).

Accept: rescan rebuilds the index from the folder; lost entries return,
stale entries go.

## D13. Deletion guard — leases in models.json (Moto G 2025)

DECIDED 7 Dec 2026 (Glenn, decision 3): lease/refcount in `models.json`.
One lease per (package, file), written/refreshed on model open only.
A lease is stale after 30 days with no open (spec value — Glenn can
change it). A live lease blocks silent deletion (prompt names the file
and the leasing app); deleting the only copy of a catalog entry needs
explicit confirmation naming the file. A missing or corrupt "leases"
array means no guard (only-copy confirmation), never a load failure.
The JVM tests pin the rules; the device tests cover the single-app
flow; these legs prove it on a real grant.

1. Load a model, then tap Delete on it in Settings. Accept: the delete
   is blocked with a prompt naming the file and this app's package
   (`com.sovereign.memoirforge`) — the file stays.
2. Only-copy leg: a folder holding exactly one copy of one model, no
   lease (fresh file, never loaded). Tap Delete. Accept: a confirmation
   prompt naming the file appears; Cancel keeps the file, Delete
   removes it and its index entry.
3. Stale-lease leg (laptop): write a lease with `last_open` 40 days ago
   into `models.json`, then tap Delete. Accept: the delete proceeds
   (with the only-copy confirmation if it is the only copy) and the
   stale lease entry is gone afterwards.
4. Cross-app leg (optional, needs a second Sovereign app installed with
   a live lease on the same model): tap Delete in MemoirForge. Accept:
   blocked, naming the other app's package.

Accept: live lease blocks with the leasing package named; only-copy
confirms naming the file; stale leases never block and are removed on
delete.

## D14. Missing-model scan + download free-space gate (Moto G 2025)

Added 7 Dec 2026 (Glenn's call): the scanner diffs the catalog against
the shared-folder inventory and the Models screen lists the missing
models — absent, or present with a wrong size/hash (counts as missing:
re-download/verify) — with fit info per model (expected RAM, size,
whether it fits this device) and a Download button per model. The
suggester's recommendation is highlighted when it is missing. Downloads
use the existing D6 flow and never auto-download without a tap. The D6
free-space gate blocks a download when free space is below 2× the model
size (spec value — Glenn can change it), with a message naming the space
needed and the space available. The JVM tests pin the diff, the fit
math, the highlight, and the gate boundary (exactly 2× passes, one byte
below blocks); these legs prove it on a real grant.

1. Empty shared folder. Accept: Settings lists both catalog models as
   missing (Qwen3.5-0.8B first — the default — then Qwen2.5-0.5B
   Instruct), each with size, expected RAM, "fits this device", and a
   Download button. The recommended model (Qwen3.5-0.8B) is marked
   Recommended.
2. Tap Download on Qwen3.5-0.8B. Accept: the download lands in
   `Documents/.Sovereign_GGUFs` with a verified hash and an index entry;
   the missing list no longer shows it, and the suggestion now names it
   as present-and-fitting. Nothing downloaded before the tap.
3. Wrong-hash leg (laptop): replace the 0.8B file with a same-name file
   of different bytes. Accept: the file is listed as missing ("failed
   verification — re-download"), never as a healthy model; tapping
   Download replaces it with the verified catalog file.
4. Wrong-size leg (laptop): truncate the 0.8B file. Accept: listed as
   missing ("wrong size — re-download").
5. Free-space gate leg (laptop, or a nearly-full device): fill the disk
   so free space is below 2× the model size, then tap Download. Accept:
   the download is blocked before any byte is written (no temp file)
   with a message naming the space needed and the space available.
6. Non-fitting leg: the missing list on the Moto G never shows a 3B+
   model as fitting — a 3B+ catalog entry, if one were added, would read
   "does not fit this device" while keeping its Download button (the
   shared folder serves every Sovereign app).

Accept: missing means absent or wrong size/hash; fit info is shown per
model; the recommendation is highlighted only when it is missing; no
download starts without a tap; the gate blocks below 2× naming needed
and available space.

## D6. Suggester on the Moto G (4 GB)

With the shared folder holding a Qwen3.5-0.8B file (placed by another
Sovereign app) and no 0.5B file, the suggestion must name the 0.8B model
as present-and-fitting. With only a 3B+ file present, the suggestion must
be "No known model fits" — never a 3B+ recommendation on this device.
(LFM3-1.7B, when present, is suggested: ~1.07 GB fits the 1.1 GB tier
ceiling. The JVM `ModelSuggesterTest` pins all three cases.)

## D7. Legacy root folder migration (Moto G 2025)

Precondition: a build from the PR #40 window, with models in
`/storage/emulated/0/.Sovereign_GGUFs` (the short-lived root location).

1. Update to this build. Settings shows the legacy card: "Your models are
   still in the old shared folder (/storage/emulated/0/.Sovereign_GGUFs)".
   No Move button yet.
2. Tap "Set up shared model folder" and pick **Documents**. Settings now
   shows `Documents/.Sovereign_GGUFs`, and the legacy card gains a "Move
   models to the shared folder" button.
3. Tap Move. Accept: every `*.gguf` appears in `Documents/.Sovereign_GGUFs`
   with a `models.json` entry, the old copies are deleted, and the legacy
   folder itself is removed (it was empty afterwards). The card never
   reappears — not on relaunch, not after a rescan.
4. Collision leg (laptop): place a different file under the same name in
   both folders before tapping Move. Accept: the Documents copy is kept,
   the root copy is left in place, the move reports the failure by name,
   and the card stays until the user resolves it manually.

Accept: copy + verify + delete, once, never re-prompted; collisions never
overwrite and never lose a model.

## Decided (Glenn's call, 6 Dec 2026)

- **Canonical shared folder**: **`Documents/.Sovereign_GGUFs`** — inside a
  user-picked parent via SAF, one folder shared by all Sovereign AI apps.
  Glenn briefly called the storage root canonical (21:42 CST, 6 Dec 2026)
  and PR #40 re-pointed the store there; he reversed it the same evening
  (22:13 CST — keep Documents, root work stopped) and the root re-point
  was reverted. Installs that adopted the root folder in the PR #40 window
  are detected and migrated back by the app (copy + SHA-256 verify +
  delete, D7) — no model is lost and no second folder is ever created.
- **Hardened status quo (7 Dec 2026, Glenn's decision 1)**: the global
  shared path is the Documents folder with per-app SAF grants, hardened —
  D9 convergence hint (`EXTRA_INITIAL_URI`), D10 rename-resilient
  resolution by stored document ID, D11 grant-recovery on startup, D12
  `models.json` single-writer convention + rescan-rebuild. Device legs
  T1 (D9), T2 (D11), T7 (D10) are Moto G work, specced above.
- **Deletion guard (7 Dec 2026, Glenn's decision 3)**: lease/refcount in
  `models.json` (D13) — one lease per (package, file) written/refreshed
  on model open only; a lease is stale after 30 days with no open (spec
  value, Glenn can change it); a live lease blocks silent deletion with
  a prompt naming the file and the leasing app; deleting the only copy
  of a catalog entry needs explicit confirmation naming the file; a
  missing or corrupt "leases" array means no guard (only-copy
  confirmation), never a load failure.
- **Missing-model scan (7 Dec 2026, Glenn's call)**: the scanner diffs
  the catalog against the shared-folder inventory (D14) — a catalog
  model is missing when absent or present with a wrong size/hash
  (re-download/verify) — and the Models screen lists the missing models
  with fit info (expected RAM, size, fits-this-device) and a Download
  button per model; the suggester's recommendation is highlighted when
  it is missing. Downloads use the existing D6 flow, never auto-download
  without a tap. The D6 free-space gate blocks a download below 2× the
  model size with a message naming the space needed and available (spec
  value, Glenn can change it). Device leg specced above (D14).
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
  `.Sovereign_GGUFs` folders result. The onboarding copy names Documents
  as the canonical parent to keep all five apps on the same one (known
  limitation, spec v1 §10).
