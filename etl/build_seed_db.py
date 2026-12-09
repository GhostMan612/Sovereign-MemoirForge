# As Above, So Below. As Within, So Without.
# The Future Dictates the Past and the Past is Always Present.

"""Deterministic Phase 1 seed generator and SQLite schema verifier for Sovereign MemoirForge."""

from pathlib import Path
import argparse
import hashlib
import os
import shutil
import sqlite3
import tempfile

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_DIR = ROOT / "schema"
OUT_DIR = ROOT / "etl" / "out"
MANIFEST_PATH = ROOT / "etl" / "lexical_seed.sha256"

LEXEMES = [
    ("acrid", "adj", "Sharp, pungent, and irritating to the nose or throat.", "Latin acer (sharp)", 2, "SMELL"),
    ("muffled", "adj", "Wrapped or deadened in sound; heard through a barrier.", "Middle English muffle", 2, "SOUND"),
    ("flicker", "verb", "To burn or shine unsteadily in quick pulses.", "Old English flicorian", 2, "SIGHT"),
    ("clatter", "verb", "To make a continuous rattling sound of hard objects colliding.", "Old English clatrian", 2, "SOUND"),
    ("slump", "verb", "To drop or lean heavily with sudden loss of tension.", "Low German slumpen", 1, "TOUCH"),
    ("grit", "noun", "Fine loose sand or gravel felt underfoot or between teeth.", "Old English greot", 1, "TOUCH"),
    ("haze", "noun", "Thin smoke, dust, or heat blurring distant edges.", "18th c. nautical usage", 1, "SIGHT"),
    ("rasp", "verb", "To speak or scrape with a harsh, grating friction.", "Old French rasper", 1, "SOUND"),
    ("lurch", "verb", "To make an abrupt, uncontrolled sideways or forward movement.", "16th c. nautical roll", 1, "TOUCH"),
    ("charred", "adj", "Blackened and crisped at the edges by heat or fire.", "Middle English char", 1, "SMELL"),
    ("metallic", "adj", "Tasting or smelling sharply of iron, copper, or cold steel.", "Greek metallon", 3, "TASTE"),
    ("hunched", "adj", "Drawn inward at the shoulders against cold, fear, or focus.", "16th c. hunch", 1, "SIGHT"),
    ("sputter", "verb", "To emit explosive popping sounds or fragmented words.", "Dutch sputteren", 2, "SOUND"),
    ("drench", "verb", "To soak completely through fabric or skin.", "Old English drencan", 1, "TOUCH"),
    ("glint", "verb", "To catch a brief, sharp flash of light off a small edge.", "Middle English glenten", 1, "SIGHT"),
    ("stagnant", "adj", "Standing still until stale, heavy, or thick in the air.", "Latin stagnare", 2, "SMELL"),
    ("jolt", "verb", "To push or shake abruptly out of stillness.", "16th c. jolt", 1, "TOUCH"),
    ("murmur", "verb", "To speak in a low, continuous undertone barely carrying.", "Latin murmurare", 2, "SOUND"),
    ("brittle", "adj", "Hard and sharp yet ready to snap under pressure.", "Old English brytel", 2, "TOUCH"),
    ("looming", "adj", "Rising dark, oversized, and close in the field of view.", "16th c. nautical loom", 2, "SIGHT"),
]

SYNONYMS = [
    ("acrid", "biting", 2),
    ("acrid", "caustic", 3),
    ("muffled", "muted", 1),
    ("muffled", "smothered", 3),
    ("clatter", "rattle", 1),
    ("clatter", "crash", 3),
    ("slump", "sag", 1),
    ("slump", "collapse", 3),
    ("lurch", "stagger", 2),
    ("lurch", "careen", 3),
    ("rasp", "croak", 2),
    ("glint", "gleam", 1),
    ("glint", "flare", 3),
    ("jolt", "jar", 2),
]

CRUTCH_WORDS = [
    ("back then", "VAGUE_ANCHOR", "Pin it to an age, school grade, car, or season."),
    ("some guy", "VAGUE_ANCHOR", "Give him one visual detail, nickname, or relationship."),
    ("that guy", "VAGUE_ANCHOR", "Give him one visual detail, nickname, or relationship."),
    ("some place", "VAGUE_ANCHOR", "Name the room, street, or what the air felt like."),
    ("it was crazy", "ABSTRACT_SUMMARY", "Drop the label; describe the 5 seconds that proved it."),
    ("i was really angry", "ABSTRACT_SUMMARY", "Show where the anger sat in your body or what you did."),
    ("i was scared", "ABSTRACT_SUMMARY", "Describe your breathing, hands, or what you stared at."),
    ("kind of", "HEDGE", "Cut the hedge unless uncertainty is the point."),
    ("sort of", "HEDGE", "Commit to the sharper noun or verb."),
    ("literally", "HEDGE", "Reserve for actual literal contrasts; cut as filler."),
    ("went to", "WEAK_VERB", "Swap for how you moved: cut across, dragged into, slipped into."),
    ("walked in", "WEAK_VERB", "Show posture and pace: shouldered through, crept in, paced in."),
    ("felt bad", "ABSTRACT_SUMMARY", "Replace with the exact thought or physical gut-drop."),
]

PROUST_PROMPTS = [
    ("childhood", "SMELL", "What smell in a kitchen or garage immediately drops you back under age ten?"),
    ("childhood", "SOUND", "What sound told you an adult was coming up the stairs or down the hall?"),
    ("childhood", "PLACE", "Walk through the floor plan of the first bedroom you remember clearly."),
    ("teen", "SOUND", "What song or radio static takes you straight back to a specific night drive?"),
    ("teen", "PEOPLE", "Who was the first person outside your family who treated you like an adult?"),
    ("teen", "SIGHT", "Describe the first car or bike that felt like freedom—down to its flaws."),
    ("turning_point", "TOUCH", "Recall a moment your hands were shaking—what were you holding?"),
    ("turning_point", "PLACE", "Where were you standing when a plan you trusted fell apart?"),
    ("turning_point", "PEOPLE", "What single sentence did someone say that still echoes years later?"),
    ("family", "TASTE", "What cheap or homemade meal instantly brings a specific relative into the room?"),
    ("family", "SIGHT", "Picture one photograph from home—what happened ten minutes before it was taken?"),
    ("craft", "SOUND", "What room or late-night soundscape makes you feel most like yourself?"),
]


def build_lexical_seed(db_path: Path) -> None:
    if db_path.exists():
        db_path.unlink()
    conn = sqlite3.connect(db_path)
    try:
        conn.executescript((SCHEMA_DIR / "lexical_ref_v1.sql").read_text(encoding="utf-8"))
        conn.executemany(
            "INSERT INTO meta(key, value) VALUES (?, ?)",
            [("schema_version", "1"), ("profile", "seed_v1"), ("reference", "SovereignLexiForge")],
        )
        conn.executemany(
            "INSERT INTO lexemes(word, pos, definition, etymology_note, syllables, sensory_domain) "
            "VALUES (?, ?, ?, ?, ?, ?)",
            LEXEMES,
        )
        word_ids = dict(conn.execute("SELECT word, id FROM lexemes").fetchall())
        conn.executemany(
            "INSERT INTO synonyms(lexeme_id, synonym_word, intensity) VALUES (?, ?, ?)",
            [(word_ids[w], syn, inten) for w, syn, inten in SYNONYMS],
        )
        conn.executemany(
            "INSERT INTO crutch_words(phrase, category, coaching_tip) VALUES (?, ?, ?)",
            CRUTCH_WORDS,
        )
        conn.executemany(
            "INSERT INTO proust_prompts(era_tag, sense, prompt_text) VALUES (?, ?, ?)",
            PROUST_PROMPTS,
        )
        # The app's version signal for the seed was the meta TEXT value only;
        # the built file carried user_version 0 (BR-24). Stamp it so the
        # bundled asset and the CI assertion agree on one version scheme.
        conn.execute("PRAGMA user_version = 1")
        conn.commit()
        assert conn.execute("PRAGMA user_version").fetchone()[0] == 1, "Seed user_version must be 1"

        fts_hits = conn.execute(
            "SELECT word FROM lexemes_fts WHERE lexemes_fts MATCH 'sharp'"
        ).fetchall()
        assert len(fts_hits) >= 2, f"Expected FTS5 hits, got {fts_hits}"
        conn.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES ('integrity-check')")
        assert not conn.execute("PRAGMA foreign_key_check").fetchall()
    finally:
        conn.close()


def verify_memoir_schema(db_path: Path) -> None:
    if db_path.exists():
        db_path.unlink()
    conn = sqlite3.connect(db_path)
    try:
        conn.executescript((SCHEMA_DIR / "memoir_v1.sql").read_text(encoding="utf-8"))
        conn.execute(
            "INSERT INTO sessions(title, preset, started_at, status) VALUES (?, ?, ?, ?)",
            ("Late Night Porch Test", "SENSORY", 1764828000, "RECORDING"),
        )
        conn.execute(
            "INSERT INTO utterances(session_id, speaker, verbatim_text, confidence, created_at) "
            "VALUES (1, 'USER', 'The garage smelled like acrid oil and winter slush.', 'VERIFIED', 1764828010)"
        )
        conn.commit()
        hits = conn.execute(
            "SELECT verbatim_text FROM utterances_fts WHERE utterances_fts MATCH 'acrid'"
        ).fetchall()
        assert len(hits) == 1, f"Expected 1 utterance FTS hit, got {hits}"
        conn.execute(
            "INSERT INTO scenes(title, polished_md, updated_at) VALUES (?, ?, ?)",
            ("Garage", "Acrid oil hung in the garage.", 1764828010),
        )
        scene_hits = conn.execute(
            "SELECT title FROM scenes_fts WHERE scenes_fts MATCH 'acrid'"
        ).fetchall()
        assert scene_hits == [("Garage",)], f"Expected scene FTS5 hit, got {scene_hits}"
        conn.execute("UPDATE scenes SET polished_md = 'Winter slush.' WHERE id = 1")
        assert not conn.execute(
            "SELECT rowid FROM scenes_fts WHERE scenes_fts MATCH 'acrid'"
        ).fetchall(), "Scene FTS update trigger failed"
        conn.execute("DELETE FROM scenes WHERE id = 1")
        assert not conn.execute(
            "SELECT rowid FROM scenes_fts WHERE scenes_fts MATCH 'winter'"
        ).fetchall(), "Scene FTS delete trigger failed"
        for table in ("utterances_fts", "scenes_fts"):
            conn.execute(f"INSERT INTO {table}({table}) VALUES ('integrity-check')")
        assert not conn.execute("PRAGMA foreign_key_check").fetchall()
    finally:
        conn.close()


def sha256_file(db_path: Path) -> str:
    digest = hashlib.sha256()
    with db_path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def logical_dump(db_path: Path) -> str:
    """The canonical logical content: SQLite's own SQL dump, schema then rows.

    The binary file is toolchain-specific (the DB header carries the writing
    SQLite version and page layout can differ between builds), so the logical
    dump is the only reproducible identity across SQLite 3.x toolchains.
    """
    conn = sqlite3.connect(db_path)
    try:
        return "\n".join(conn.iterdump())
    finally:
        conn.close()


def logical_sha256(db_path: Path) -> str:
    return hashlib.sha256(logical_dump(db_path).encode("utf-8")).hexdigest()


def check_integrity(db_path: Path) -> None:
    """Page-level integrity gate (R-18): PRAGMA integrity_check on the staged seed.

    This is the full check, not the FTS5 `integrity-check` pseudo-command used
    inside the builders (which only rebuilds/checks the FTS index) and not the
    `PRAGMA quick_check` the app runs at runtime on open.
    """
    conn = sqlite3.connect(db_path)
    try:
        rows = conn.execute("PRAGMA integrity_check").fetchall()
    finally:
        conn.close()
    assert rows == [("ok",)], f"PRAGMA integrity_check failed for {db_path}: {rows}"


def read_manifest() -> dict:
    manifest = {}
    for line in MANIFEST_PATH.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, _, value = line.partition(":")
        manifest[key.strip()] = value.strip()
    return manifest


def write_manifest(db_path: Path) -> dict:
    """(Re)generate the checked-in manifest from a freshly built seed.

    Run after any intentional seed/schema change:
    `python3 etl/build_seed_db.py --write-manifest`, then commit the manifest.

    `dump_sha256` is the enforced contract: a SHA-256 over the canonical
    logical SQL dump, which is identical on every SQLite 3.x toolchain.
    `sha256`/`sqlite_version` describe the binary this toolchain happened to
    write; they are recorded for provenance only and are never enforced,
    because the same content legitimately produces different bytes (and a
    different DB header version field) under a different SQLite build.
    """
    manifest = {
        "dump_sha256": logical_sha256(db_path),
        "sha256": sha256_file(db_path),
        "sqlite_version": sqlite3.sqlite_version,
        "file": db_path.name,
        "bytes": str(db_path.stat().st_size),
    }
    MANIFEST_PATH.write_text(
        "# Sovereign MemoirForge lexical seed manifest (R-18).\n"
        "# Generated by: python3 etl/build_seed_db.py --write-manifest\n"
        "# ENFORCED: dump_sha256 (SHA-256 of the canonical logical SQL dump) is\n"
        "# toolchain-independent and checked by build_seed_db.py and by CI.\n"
        "# INFORMATIONAL ONLY: sha256 and sqlite_version describe the binary this\n"
        "# toolchain wrote; the same content yields different bytes on different\n"
        "# SQLite builds, so they are never enforced.\n"
        + "".join(f"{key}: {value}\n" for key, value in manifest.items()),
        encoding="utf-8",
    )
    return manifest


def verify_manifest(db_path: Path) -> dict:
    """Fail loudly when the regenerated seed's LOGICAL content does not match.

    The binary file is toolchain-specific (R-25: same content, different bytes
    per SQLite version), so only `dump_sha256` is enforced. A binary mismatch
    is printed as a note, never a failure.
    """
    if not MANIFEST_PATH.is_file():
        raise SystemExit(
            f"Missing {MANIFEST_PATH}: run `python3 etl/build_seed_db.py --write-manifest` "
            "and commit the manifest."
        )
    manifest = read_manifest()
    expected = manifest.get("dump_sha256", "")
    if not expected:
        raise SystemExit(
            "Manifest records no dump_sha256: run "
            "`python3 etl/build_seed_db.py --write-manifest` and commit the manifest."
        )
    actual = logical_sha256(db_path)
    if actual != expected:
        raise SystemExit(
            f"Seed content mismatch: logical dump {actual}, manifest records {expected}. "
            "If the seed or schema changed intentionally, run "
            "`python3 etl/build_seed_db.py --write-manifest` and commit the manifest; "
            "otherwise the build is not reproducible."
        )
    binary = sha256_file(db_path)
    recorded_binary = manifest.get("sha256", "")
    if recorded_binary and binary != recorded_binary:
        print(
            f"NOTE: binary seed SHA-256 {binary} differs from the manifest's recorded "
            f"{recorded_binary} (SQLite {sqlite3.sqlite_version} here, "
            f"{manifest.get('sqlite_version', 'unknown')} recorded). The logical dump "
            "matches, which is the enforced contract."
        )
    return manifest


def main(argv=None) -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write-manifest", action="store_true",
                        help="regenerate etl/lexical_seed.sha256 from the just-built seed")
    parser.add_argument("--check", action="store_true",
                        help="build into a temporary directory, verify the manifest and the "
                             "tracked asset's logical content, and write nothing")
    args = parser.parse_args(argv)
    bundled_db = ROOT / "android" / "app" / "src" / "main" / "assets" / "lexical_seed.db"
    if args.check:
        with tempfile.TemporaryDirectory(prefix="memoirforge-seed-") as temporary:
            out = Path(temporary)
            lexical_db = out / "lexical_seed.db"
            memoir_test_db = out / "memoir_schema_smoke.db"
            build_lexical_seed(lexical_db)
            check_integrity(lexical_db)
            verify_manifest(lexical_db)
            if not bundled_db.is_file():
                raise SystemExit(f"Missing bundled seed: {bundled_db}")
            generated = logical_sha256(lexical_db)
            bundled = logical_sha256(bundled_db)
            if generated != bundled:
                raise SystemExit(
                    f"The bundled seed does not match the generated seed: generated logical "
                    f"dump {generated}, bundled {bundled}. Re-run without --check to bundle it."
                )
            verify_memoir_schema(memoir_test_db)
            print(f"OK: generated seed matches the manifest and the bundled asset "
                  f"(logical dump {generated}); nothing was written")
        return
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    lexical_db = OUT_DIR / "lexical_seed.db"
    memoir_test_db = OUT_DIR / "memoir_schema_smoke.db"
    build_lexical_seed(lexical_db)
    check_integrity(lexical_db)
    if args.write_manifest:
        write_manifest(lexical_db)
    else:
        verify_manifest(lexical_db)
    bundled_db.parent.mkdir(parents=True, exist_ok=True)
    if bundled_db.is_file() and logical_sha256(bundled_db) == logical_sha256(lexical_db):
        print(f"Bundled seed already matches logically; left {bundled_db} untouched.")
    else:
        staging_db = bundled_db.with_name(bundled_db.name + ".tmp")
        shutil.copyfile(lexical_db, staging_db)
        with staging_db.open("r+b") as staged:
            os.fsync(staged.fileno())
        os.replace(staging_db, bundled_db)
    verify_memoir_schema(memoir_test_db)
    memoir_test_db.unlink()
    print(f"OK: built and bundled {lexical_db} ({lexical_db.stat().st_size} bytes); "
          f"PRAGMA integrity_check ok; logical dump SHA-256 {logical_sha256(lexical_db)}; "
          f"SQLite {sqlite3.sqlite_version}; all FTS5 tables verified")


if __name__ == "__main__":
    main()
