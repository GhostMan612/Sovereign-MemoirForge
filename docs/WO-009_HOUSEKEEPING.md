# WO-009 — Housekeeping & Release

Post-audit reconciliation on branch `chore/wo-009-housekeeping-and-release`,
based on `main` `ea929c7` (WO-007 + WO-008 merged).

## GitHub reconciliation

- **PR #45** (`docs(state): VM state handoff snapshot 2026-12-07`) was
  **closed** as superseded: based on 7 Dec main, duplicated by
  `docs/REPO_STATE.md` + `docs/specs/`, and stale on arrival. Its branch
  `docs/state-2026-12-07` stays on the remote if the handoff is ever wanted
  deliberately. No open PRs or issues remain.
- **Three superseded remote branches deleted** after verifying their tip fixes
  survive on main: `backup/p0-quiesce`, `fix-main-exporter-appendable`,
  `gguf-shared-store`. Their content was spot-checked against main (post-close
  durability test, exporter fix, `GgufHeader.value()` block body,
  `estimateRamBytes(contextTokens)`).

## Record reconciliation

| # | File | Stale claim | Now |
|---|---|---|---|
| 1 | `memory.md` | NEW-01 (backup UI) open | Closed by PR #55 |
| 2 | `memory.md` | R-20 (streaming export) open | Closed by PR #49 |
| 3 | `memory.md` | m-03 barge-in grace open | Closed by PR #57 |
| 4 | `memory.md` | REPO_STATE row described the `3b7da70` snapshot; N-01 owed | REPO_STATE current; m-04 correction applied in #58 |
| 5 | `memory.md` | docs/state "not on main yet", PR #45 unmerged | PR #45 closed; row updated |
| 6 | `memory.md` | 13 specs / 3,479 lines | 17 specs |
| 7 | `memory.md` | tag list with fixed SHAs | Pointer to `git tag` |
| 8 | `memory.md` | Round 2 ended at `b5654cc`, 12 merges | Round 2 ended at `3b7da70`, 11 merges; #31 is the between-rounds snapshot |
| 9 | `memory.md` | R-1 tallies written as ambiguous fractions | Explicit fixed/carried/new totals |
| 10 | `brain.md` | Backup/restore has no UI | Settings entry exists |
| 11 | `brain.md` | Live export still calls `writeExport` | `writeExportStreaming` (R-20) |
| 12 | `brain.md` | 13 specs (two places) | 17 |
| 13 | `brain.md` | "No Android SDK on this VM" / CI `cmp` seed step | Run local Gradle where an SDK exists; CI uses the logical `--check` |
| 14 | `brain.md` | Test figures (405 / ~445) | 492 executed / 56 suites at `ea929c7`, honestly labelled |
| 15 | `brain.md` | Known gaps still listed NEW-01 | Removed; WO-007/WO-008 closures noted |
| 16 | `intent.md` | 13 specs | 17 |
| 17 | `intent.md` | Audit paragraph did not mention the 8 Dec audit | Added; 12 prioritized findings closed by WO-007/WO-008 |
| 18 | `AGENTS.md` | Foundation attributed to PR #49 | PR #50 (#49 was R-20) |
| 19 | `AGENTS.md` | "REPO_STATE stale at 3b7da70 / main c62a109" | Current head + refresh note |
| 20 | `README.md` | Status line quoted `3b7da70` / 405 tests / 0 PRs | Pointer-style status (no head SHA to go stale) |
| 21 | `README.md` | build-tools 34.0.0; ETL always re-bundles | build-tools 35.0.0; `--check` and conditional bundling documented |
| 22 | `docs/REPO_STATE.md` | "README stale" note; main `1bc546f`; 488 tests; 1 open PR; "twenty-six" merges; "two" VM-fixable items | Updated: main `ea929c7`, 492 tests, 0 open PRs, 28 merges, three items, #58–#60 table rows, zero-INTERNET note |
| 23 | `docs/MASTER_BLUEPRINT.md` | Audio clips `.m4a` **or `.ogg`** | `.m4a` only (the code's confinement rule); `.ogg` is not read |
| 24 | `docs/specs/gguf-shared-store-device-checks.md` | `SharedGgufDownloaderTest`; D4/D14 download legs | Superseded note: zero-INTERNET browser acquisition + SAF import |
| 25 | `docs/WO-005_REMEDIATION.md`, `docs/WO-006_REMEDIATION.md` | Historical test counts | **Left as dated records** (5 Dec close-outs). They are not current-state claims and were not rewritten. |

## Version

- `android/app/build.gradle.kts`: `versionCode` 1 → **2**,
  `versionName` "0.1.0-alpha" → **"0.3.0-alpha"**. The `v0.2.0-alpha` tag never
  bumped the app metadata, so the APK still said 0.1.0-alpha until now.
- `v0.3.0-alpha` is cut from the merge commit of this work order after CI is
  green. `v0.1.0-alpha` and `v0.2.0-alpha` are untouched.

## Final gates

- **JVM:** 56 suites / **492 tests / 0 failures / 0 skipped**.
- **assembleDebug + lintDebug:** pass; **0 lint errors**, 30 warnings
  (GradleDependency 11, UsableSpace 6, InlinedApi 5, UnusedResources 4,
  IconXmlAndPng 2, ChromeOsAbiSupport 1, OldTargetApi 1).
- **16 KB ELF:** all 8 arm64 libraries `0x4000`; `zipalign -P 16` passes.
- **Debug APK:** `19,885,744` bytes,
  SHA-256 `1e121d762e387422244386bd6418abfe23a48df5f873fe6af84cdd1fe1f4b41e`,
  `versionCode=2 versionName=0.3.0-alpha` (confirmed with `aapt dump badging`).
- **ETL:** `build_seed_db.py --check` and the 8 self-tests pass (unchanged
  since WO-007; no seed files were touched here).
