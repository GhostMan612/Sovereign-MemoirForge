#!/usr/bin/env python3
# As Above, So Below. As Within, So Without.
# The Future Dictates the Past and the Past is Always Present.

"""Assert the bundled lexical seed carries PRAGMA user_version = 1 (BR-24).

The ETL stamps the version when it builds the seed; this script checks the
bundled asset itself. The GitHub API token on this VM cannot edit
.github/workflows/*, so the CI step is a one-line addition for Glenn (see
the P7+P10 PR body):

      - name: Verify bundled seed carries user_version = 1
        run: python3 scripts/check_seed_user_version.py

Run it after the `cmp` step that verifies the generated seed is bundled
byte-for-byte.
"""

import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSET = ROOT / "android" / "app" / "src" / "main" / "assets" / "lexical_seed.db"


def main() -> int:
    if not ASSET.is_file():
        print(f"FAIL: bundled lexical seed is missing: {ASSET}")
        return 1
    conn = sqlite3.connect(f"file:{ASSET}?mode=ro", uri=True)
    try:
        version = conn.execute("PRAGMA user_version").fetchone()[0]
    finally:
        conn.close()
    if version != 1:
        print(f"FAIL: bundled lexical seed user_version is {version}, expected 1")
        return 1
    print(f"OK: bundled lexical seed user_version is 1 ({ASSET.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
