# As Above, So Below. As Within, So Without.
# The Future Dictates the Past and the Past is Always Present.
"""Record a QA run under QA D15 (one JSON file per run).

Writes docs/qa/runs/<date>_<sha>.json with exactly the v1.2 M15 fields,
verbatim: timestamp_utc, suite_name, device_model, android_api, git_sha,
cold_start_ms, peak_rss_mb, status (pass | fail | flaky | quarantined).

Usage:
    python3 scripts/qa-record-run.py --sha <full-sha> --suite-name "<suite>" \\
        --status pass [--timestamp-utc 2026-12-06T16:42:23Z]
        [--device-model "moto g - 2025" --android-api 35
         --cold-start-ms 2472 --peak-rss-mb 652.9]

    python3 scripts/qa-record-run.py --from-gh-run 47673793399 \\
        --suite-name "CI verify / testDebugUnitTest"
        # fills --sha, --timestamp-utc and --status from the GitHub run
        # (needs `gh`); device fields stay null for a JVM-only CI run.

Exit codes: 0 ok, 2 bad arguments, validation failure, or target file exists
(use --force to overwrite deliberately).
Only the Python standard library is used. No network access except the
optional `gh run view` call for --from-gh-run.
"""

import argparse
import json
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
RUNS_DIR = REPO_ROOT / "docs" / "qa" / "runs"

FIELDS = (
    "timestamp_utc",
    "suite_name",
    "device_model",
    "android_api",
    "git_sha",
    "cold_start_ms",
    "peak_rss_mb",
    "status",
)

STATUSES = ("pass", "fail", "flaky", "quarantined")
SHA_RE = re.compile(r"^[0-9a-f]{7,40}$")
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
TS_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$")


def fail(message):
    print(f"qa-record-run: error: {message}", file=sys.stderr)
    sys.exit(2)


def gh_run_json(run_id):
    try:
        out = subprocess.run(
            ["gh", "run", "view", str(run_id), "--json",
             "headSha,status,conclusion,createdAt,updatedAt"],
            capture_output=True, text=True, check=True, cwd=REPO_ROOT,
        )
    except FileNotFoundError:
        fail("`gh` not found; pass --sha/--timestamp-utc/--status explicitly")
    except subprocess.CalledProcessError as exc:
        fail(f"`gh run view {run_id}` failed: {exc.stderr.strip()}")
    return json.loads(out.stdout)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sha", help="full 40-char git SHA the run tested")
    parser.add_argument("--date",
                        help="UTC date for the file name (YYYY-MM-DD); "
                             "defaults to the date of --timestamp-utc")
    parser.add_argument("--timestamp-utc",
                        help="run finish time, ISO-8601 UTC "
                             "(YYYY-MM-DDTHH:MM:SSZ); defaults to now")
    parser.add_argument("--suite-name", help="suite that ran, e.g. "
                        "'CI verify / testDebugUnitTest'")
    parser.add_argument("--status", choices=STATUSES,
                        help="pass | fail | flaky | quarantined")
    parser.add_argument("--device-model",
                        help="physical device model, e.g. 'moto g - 2025'")
    parser.add_argument("--android-api", type=int,
                        help="Android API level of the device, e.g. 35")
    parser.add_argument("--cold-start-ms", type=int,
                        help="cold-start time in milliseconds (device runs)")
    parser.add_argument("--peak-rss-mb", type=float,
                        help="peak RSS in MB (device runs)")
    parser.add_argument("--from-gh-run",
                        help="GitHub Actions run id; fills --sha, "
                             "--timestamp-utc and --status from the run")
    parser.add_argument("--force", action="store_true",
                        help="overwrite an existing run record")
    args = parser.parse_args(argv)

    if args.from_gh_run:
        run = gh_run_json(args.from_gh_run)
        if run["status"] != "completed":
            fail(f"run {args.from_gh_run} is {run['status']}, not completed; "
                 "record it only once it finishes")
        conclusion = run["conclusion"]
        if conclusion == "success":
            mapped = "pass"
        elif conclusion == "failure":
            mapped = "fail"
        else:
            fail(f"run {args.from_gh_run} concluded {conclusion}; pass "
                 "--status explicitly (cancelled/skipped runs are not "
                 "pass/fail)")
        if args.sha and args.sha != run["headSha"]:
            fail(f"--sha {args.sha} does not match run headSha "
                 f"{run['headSha']}")
        if args.status and args.status != mapped:
            fail(f"--status {args.status} does not match run conclusion "
                 f"{conclusion} (-> {mapped})")
        args.sha = run["headSha"]
        args.timestamp_utc = run["updatedAt"].replace("+00:00", "Z") \
            if run["updatedAt"].endswith("+00:00") else run["updatedAt"]
        # `gh` returns RFC3339; normalise a trailing +00:00 to Z.
        if not TS_RE.match(args.timestamp_utc):
            # Fall back to parsing whatever RFC3339 form was returned.
            args.timestamp_utc = datetime.fromisoformat(
                run["updatedAt"].replace("Z", "+00:00")
            ).astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        args.status = mapped

    if not args.sha or not SHA_RE.match(args.sha):
        fail("--sha is required and must be 7-40 lowercase hex characters")
    if not args.suite_name:
        fail("--suite-name is required")
    if not args.status:
        fail("--status is required (pass | fail | flaky | quarantined)")
    if not args.timestamp_utc:
        args.timestamp_utc = datetime.now(timezone.utc).strftime(
            "%Y-%m-%dT%H:%M:%SZ")
    if not TS_RE.match(args.timestamp_utc):
        fail("--timestamp-utc must be YYYY-MM-DDTHH:MM:SSZ, got "
             f"{args.timestamp_utc}")
    date = args.date or args.timestamp_utc[:10]
    if not DATE_RE.match(date):
        fail(f"--date must be YYYY-MM-DD, got {date}")
    if args.date and args.date != args.timestamp_utc[:10]:
        print(f"qa-record-run: warning: --date {args.date} differs from the "
              f"date in --timestamp-utc ({args.timestamp_utc[:10]}); using "
              f"--date for the file name", file=sys.stderr)
    for name in ("android_api", "cold_start_ms"):
        value = getattr(args, name)
        if value is not None and value < 0:
            fail(f"--{name.replace('_', '-')} must be >= 0, got {value}")
    if args.peak_rss_mb is not None and args.peak_rss_mb < 0:
        fail(f"--peak-rss-mb must be >= 0, got {args.peak_rss_mb}")

    record = {
        "timestamp_utc": args.timestamp_utc,
        "suite_name": args.suite_name,
        "device_model": args.device_model,
        "android_api": args.android_api,
        "git_sha": args.sha,
        "cold_start_ms": args.cold_start_ms,
        "peak_rss_mb": args.peak_rss_mb,
        "status": args.status,
    }
    assert tuple(record) == FIELDS  # exactly the v1.2 M15 fields, in order

    target = RUNS_DIR / f"{date}_{args.sha}.json"
    if target.exists() and not args.force:
        fail(f"{target} already exists (refusing to overwrite; use --force "
             "to replace a record deliberately)")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(record, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {target.relative_to(REPO_ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
