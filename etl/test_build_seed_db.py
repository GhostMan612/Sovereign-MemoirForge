# As Above, So Below. As Within, So Without.
# The Future Dictates the Past and the Past is Always Present.

"""Self-check tests for etl/build_seed_db.py (R-18, R-25).

Run: `python3 -m unittest discover -s etl -p "test_*.py" -v`
(CI wiring is a one-line workflow addition — see the P4 PR body; the
integrity_check + manifest hash gate itself runs inside build_seed_db.py,
so the existing CI ETL step already enforces it.)

Every test builds into a temporary directory; the tracked seed asset and
etl/out are never touched.
"""

from pathlib import Path
import hashlib
import sqlite3
import sys
import tempfile
import unittest
import unittest.mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import build_seed_db


def _sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


class BuildSeedDbTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self._tmp.name)

    def tearDown(self):
        self._tmp.cleanup()

    def test_lexical_seed_row_counts_match_source_lists(self):
        db_path = self.dir / "lexical_seed.db"
        build_seed_db.build_lexical_seed(db_path)
        conn = sqlite3.connect(db_path)
        try:
            counts = {
                table: conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
                for table in ("lexemes", "synonyms", "crutch_words", "proust_prompts")
            }
            meta = dict(conn.execute("SELECT key, value FROM meta").fetchall())
        finally:
            conn.close()
        # Exact counts, pinned — not just len() of the source lists, so a
        # dropped INSERT fails here instead of shipping a short seed.
        self.assertEqual(
            {"lexemes": 20, "synonyms": 14, "crutch_words": 13, "proust_prompts": 12},
            counts,
        )
        self.assertEqual(
            {"lexemes": len(build_seed_db.LEXEMES),
             "synonyms": len(build_seed_db.SYNONYMS),
             "crutch_words": len(build_seed_db.CRUTCH_WORDS),
             "proust_prompts": len(build_seed_db.PROUST_PROMPTS)},
            counts,
        )
        self.assertEqual(
            {"schema_version": "1", "profile": "seed_v1",
             "reference": "SovereignLexiForge"},
            meta,
        )

    def test_lexical_seed_passes_full_integrity_check(self):
        db_path = self.dir / "lexical_seed.db"
        build_seed_db.build_lexical_seed(db_path)
        # check_integrity asserts PRAGMA integrity_check == ok; it raises on failure.
        build_seed_db.check_integrity(db_path)
        conn = sqlite3.connect(db_path)
        try:
            self.assertEqual([], conn.execute("PRAGMA foreign_key_check").fetchall())
            hits = conn.execute(
                "SELECT word FROM lexemes_fts WHERE lexemes_fts MATCH 'sharp'"
            ).fetchall()
        finally:
            conn.close()
        self.assertGreaterEqual(len(hits), 2)

    def test_lexical_seed_build_is_byte_deterministic(self):
        first = self.dir / "first.db"
        second = self.dir / "second.db"
        build_seed_db.build_lexical_seed(first)
        build_seed_db.build_lexical_seed(second)
        self.assertEqual(first.stat().st_size, second.stat().st_size)
        self.assertEqual(_sha256(first), _sha256(second))

    def test_memoir_schema_smoke_verifies(self):
        db_path = self.dir / "memoir_schema_smoke.db"
        # verify_memoir_schema asserts its FTS5 trigger checks internally.
        build_seed_db.verify_memoir_schema(db_path)
        build_seed_db.check_integrity(db_path)

    def test_checked_in_manifest_is_well_formed_and_records_sqlite(self):
        manifest_path = Path(build_seed_db.__file__).resolve().parent / "lexical_seed.sha256"
        self.assertTrue(manifest_path.is_file(), "etl/lexical_seed.sha256 is not checked in")
        manifest = build_seed_db.read_manifest()
        self.assertRegex(manifest.get("sha256", ""), r"^[0-9a-f]{64}$")
        self.assertEqual("lexical_seed.db", manifest.get("file"))
        self.assertTrue(manifest.get("sqlite_version", ""), "manifest must record sqlite_version")
        self.assertTrue(int(manifest.get("bytes", "0")) > 0)

    def test_manifest_hash_matches_tracked_seed_asset(self):
        asset = Path(build_seed_db.ROOT) / "android" / "app" / "src" / "main" / "assets" / "lexical_seed.db"
        manifest = build_seed_db.read_manifest()
        self.assertEqual(manifest.get("sha256"), _sha256(asset))
        self.assertEqual(int(manifest.get("bytes", "0")), asset.stat().st_size)

    def test_verify_manifest_is_version_conditioned(self):
        # R-25: the hash is only enforceable for the toolchain that produced it.
        db_path = self.dir / "lexical_seed.db"
        build_seed_db.build_lexical_seed(db_path)
        manifest_path = self.dir / "lexical_seed.sha256"
        wrong_hash = "0" * 64

        # A different SQLite version: hash mismatch warns but does not fail.
        manifest_path.write_text(
            f"sha256: {wrong_hash}\nsqlite_version: 0.0.0\nfile: lexical_seed.db\nbytes: 1\n",
            encoding="utf-8",
        )
        with unittest.mock.patch.object(build_seed_db, "MANIFEST_PATH", manifest_path):
            self.assertEqual("0.0.0", build_seed_db.verify_manifest(db_path)["sqlite_version"])

        # The recorded SQLite version: the same wrong hash is a hard failure.
        manifest_path.write_text(
            f"sha256: {wrong_hash}\nsqlite_version: {sqlite3.sqlite_version}\n"
            "file: lexical_seed.db\nbytes: 1\n",
            encoding="utf-8",
        )
        with unittest.mock.patch.object(build_seed_db, "MANIFEST_PATH", manifest_path):
            with self.assertRaises(SystemExit):
                build_seed_db.verify_manifest(db_path)

        # The recorded version with the right hash passes.
        manifest_path.write_text(
            f"sha256: {_sha256(db_path)}\nsqlite_version: {sqlite3.sqlite_version}\n"
            f"file: lexical_seed.db\nbytes: {db_path.stat().st_size}\n",
            encoding="utf-8",
        )
        with unittest.mock.patch.object(build_seed_db, "MANIFEST_PATH", manifest_path):
            self.assertEqual(_sha256(db_path), build_seed_db.verify_manifest(db_path)["sha256"])


if __name__ == "__main__":
    unittest.main()
