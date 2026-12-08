# QA run records (QA D15)

One JSON file per QA run: `docs/qa/runs/<date>_<sha>.json`.

This directory implements **QA D15** (masterbook closeout, Glenn, 6 Dec 2026):
adopt the **v1.2 M15 fields verbatim**, one JSON file per run (avoids git merge
conflicts across PR branches). Status enum: `pass | fail | flaky | quarantined`.

## Schema — v1.2 M15 fields, verbatim

From the Testing & QA Masterbook v1.2, Pack 9 p.1, QA-M15 callout
("Physical-Device Result Format (24h Flake SLA)"), as recorded in the QA handbook
notes (`~/workspace/research_notes/qa-master-handbook-notes.md`, §C2):

> Store runs in `docs/qa/device_results.json`:
> `{"timestamp_utc","suite_name","device_model","android_api","git_sha",
> "cold_start_ms","peak_rss_mb","status"}`. Fix or quarantine flakes within 24 h.

D15 **overrides the storage half only**: the v1.2 callout's single accumulating file
(`docs/qa/device_results.json`) is replaced by one file per run
(`docs/qa/runs/<date>_<sha>.json`). The field list and the 24 h flake SLA are adopted
unchanged. The `status` enum, unstated in v1.2, is fixed by D15 as
`pass | fail | flaky | quarantined`.

| Field | Type | Meaning |
|---|---|---|
| `timestamp_utc` | string, ISO-8601 UTC (`YYYY-MM-DDTHH:MM:SSZ`) | When the run finished. For a CI run, the run's completion time. |
| `suite_name` | string | Which suite ran, e.g. `CI verify / testDebugUnitTest` (JVM CI) or the device-smoke suite name (physical device). |
| `device_model` | string \| null | Physical device model, e.g. `moto g - 2025`. **Null for JVM-only CI runs** — there is no device (see Gaps). |
| `android_api` | integer \| null | Android API level of the device, e.g. `35`. **Null for JVM-only CI runs.** |
| `git_sha` | string, full 40-char SHA | The commit the run tested. This is also the `<sha>` in the file name. |
| `cold_start_ms` | integer \| null | Cold-start time in milliseconds, measured on device. **Null for JVM-only CI runs.** |
| `peak_rss_mb` | number \| null | Peak resident memory in MB, measured on device. **Null for JVM-only CI runs.** |
| `status` | string, enum `pass \| fail \| flaky \| quarantined` | Run outcome. `flaky` means the run failed then passed on retry without a code change; `quarantined` means a known-flaky suite recorded with a tracked issue link (see below) — the issue link lives in the PR description, not in this schema (see Gaps). |

Exactly these eight fields, no more, no fewer. The emitter
(`scripts/qa-record-run.py`) enforces this.

## File naming

`docs/qa/runs/<date>_<sha>.json` where `<date>` is the UTC date of the run
(`YYYY-MM-DD`) and `<sha>` is the full 40-char `git_sha`. Example:

```
docs/qa/runs/2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json
```

## How to record a run

```bash
# CI run (JVM-only): fill device fields as null; cite the CI run number in the PR
python3 scripts/qa-record-run.py \
  --sha a41024b8c372e2dab06d871b587f9f3b7ae575c0 \
  --suite-name "CI verify / testDebugUnitTest" \
  --status pass \
  --timestamp-utc 2026-12-06T16:42:23Z

# ...or let the script read the run from GitHub (needs `gh`):
python3 scripts/qa-record-run.py --from-gh-run 47673793399 \
  --suite-name "CI verify / testDebugUnitTest"

# Physical-device run (fill every field):
python3 scripts/qa-record-run.py \
  --sha <full-sha> --suite-name "wo004-device-smoke" --status pass \
  --device-model "moto g - 2025" --android-api 35 \
  --cold-start-ms 2472 --peak-rss-mb 652.9
```

Finding the CI run for a record: `git_sha` + `timestamp_utc` identify it;
`gh run list --branch main` (match the head SHA) resolves the run number.
The record itself carries no CI run number — see Gaps (G1).

The 24 h flake SLA: a `flaky` or `quarantined` status must be fixed or quarantined
with a tracked issue within 24 hours. A quarantined run's issue link goes in the PR
description that lands the record, not in the JSON (the v1.2 field list has no field
for it).

## Existing records

- `2026-12-06_a41024b8c372e2dab06d871b587f9f3b7ae575c0.json` — CI run
  **47673793399**, main `a41024b`, `success` (6 Dec 2026). JVM-only CI run: device
  fields null. Gradle test report in the run artifact: **211 tests, 0 failures,
  0 ignored, 4.754 s**. (This corrects the closeout doc's "205 JVM tests" figure —
  see the consolidated multimedia audit, §2.)

Older device QA (WO-002 / WO-004 smoke runs) lives under `docs/qa/wo-002/` and
`docs/qa/wo-004/` in the pre-D15 shapes; it is history, not D15 records, and is
left as-is. New runs go in `docs/qa/runs/` under this schema.

## Gaps (flagged, not silently patched)

- **G1 — No CI run-number / test-count fields.** The v1.2 M15 field list has no
  `ci_run_id`, `workflow`, `tests`, `failures`, or `quarantine_issue` field, so a
  record cannot carry its own CI run number, test totals, or quarantine issue link.
  Resolution is by `git_sha` + `gh run list` (above). If Glenn wants those fields,
  that is a D15 amendment — do not extend the schema unilaterally in a PR.
- **G2 — Device fields are null for JVM-only CI runs.** The M15 format is a
  *physical-device* result format; a CI JVM run has no device, so `device_model`,
  `android_api`, `cold_start_ms`, and `peak_rss_mb` are null. That is honest but
  thin: a `pass` CI record says nothing about the device. Device runs must fill all
  four fields; a record with null device fields must never be cited as device
  evidence.
- **G3 — Storage override.** v1.2 says `docs/qa/device_results.json` (single
  accumulating file). D15 overrides it to one-file-per-run. No
  `docs/qa/device_results.json` file exists in this repo and none should be created.
