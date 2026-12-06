# Masterbook buildout — closeout decisions (Glenn, 6 Dec 2026)

60 sets across all 13 repos. Zero book-sized Matrix gaps left. Buildout closed.

Source: `~/workspace/your_files/masterbook-closeout-decisions-2026-12-06.md`
(Glenn's six closeout calls, 6 Dec 2026).

## Repo-relevant decisions for Sovereign-MemoirForge

**QA D15 — MOST RELEVANT.** Adopt the v1.2 M15 fields verbatim. One JSON
file per run: `docs/qa/runs/<date>_<sha>.json` (avoids git merge conflicts
across PR branches). Status enum: `pass | fail | flaky | quarantined`.

- Overrides the audit's "single accumulating file is fine" recommendation —
  Glenn chose one-file-per-run.
- Direct fit here: MemoirForge runs 205 JVM tests (main `feea689`) and the
  doc-publishing audit's R-16/R-17 and the backup audit's BR-16 both call for
  golden fixtures / a Pack 9 CI suite. When a QA run record lands, it goes
  in `docs/qa/runs/` under this shape, not in a single accumulating file.

**Federal D11 — reference only.** The v1.1 table row IS the spec — 5%
compounded annually to Mar 24, 1986, then DOI general rate. Implement the
two-phase function fresh in code, with tests pinned to both Federal Register
notices (76 FR 43699; 78 FR 11160). No live surface in this repo; recorded
here so the call is on record in the knowledge base.

**Backup book relevance — MemoirForge is the model.** This repo has the most
complete `allowBackup` setup in the program, and it is the reference the
other repos are measured against:

- `android/app/src/main/AndroidManifest.xml:17` — `android:allowBackup="false"`.
- `android/app/src/main/res/xml/data_extraction_rules.xml` — excludes
  everything in BOTH `<cloud-backup>` and `<device-transfer>` (root, file,
  database, sharedpref, external, device_root, device_file, device_database,
  device_sharedpref).
- This matters because `allowBackup="false"` alone does NOT stop
  device-to-device transfer on API 31+ (verified against Google's docs in
  the Offline Backup / Restore 10-pack, set #59). LexiForge, IndiOSINT, and
  HuntingDog set `allowBackup="false"` with no rules file; MemoirForge is
  the only repo that closes the D2D hole. The backup audit (5 Dec 2026)
  verified the D2D transfer is genuinely blocked here.

## All six closeout calls (verbatim)

```
- QA D15: Adopt the v1.2 M15 fields verbatim. One JSON file per run:
  docs/qa/runs/<date>_<sha>.json (avoids git merge conflicts across PR
  branches). Status enum: pass | fail | flaky | quarantined.
- Geo D14: Pin the glyph builder to an exact version in package.json
  (never bare npx). Build Latin + extended ranges 0-255 through 768-1023
  for one compact fontstack (Noto Sans Regular/Bold). Extend the Pack 9
  §4 CI check to fail if assets/glyphs/ contains only .keep stubs.
- TS MCP D12: Pin floor = @modelcontextprotocol/server@^2.4.0 AND
  @modelcontextprotocol/node. Flag the v1.1 toNodeHandler import line
  as do-not-paste.
- Godot D11: Adopt the v1.1 in-frustum warmup wording. Require an active
  3D camera frustum; skip on pure-2D gl_compatibility loading screens.
- Federal D11: The v1.1 table row IS the spec — 5% compounded annually
  to Mar 24, 1986, then DOI general rate. Implement the two-phase
  function fresh in code, with tests pinned to both Federal Register
  notices (76 FR 43699; 78 FR 11160).
- Flutter D1/C9: C9 stays parked until the D1 product call — which
  Flutter apps, if any, to monetize.
```

Notes (from the closeout record):

- QA D15 overrides the audit's "single accumulating file is fine"
  recommendation — Glenn chose one-file-per-run.
- Pivot queued after closeout (not yet authorized as builds): merging
  PRs and fixing the live code catches — Pathfinder/Vault DNS-rebinding
  403, API 31+ data_extraction_rules.xml, IndiOSINT's inbound drop.
  (The API 31+ `data_extraction_rules.xml` catch does NOT apply to this
  repo — see the backup-book note above; MemoirForge already has the
  complete rules file.)

## Status

- Buildout closed 6 Dec 2026. Glenn is sole merge authority; code builds
  from here are Glenn-led from the side chats, not from this operation.
- No repo-specific audit reports landed for MemoirForge in Wave 5.
