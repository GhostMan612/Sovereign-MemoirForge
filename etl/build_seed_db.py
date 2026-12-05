# As Above, So Below. As Within, So Without.
# The Future Dictates the Past and the Past is Always Present.

"""Deterministic Phase 1 seed generator and SQLite schema verifier for Sovereign MemoirForge."""

from pathlib import Path
import os
import shutil
import sqlite3

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_DIR = ROOT / "schema"
OUT_DIR = ROOT / "etl" / "out"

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
        conn.commit()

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


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    lexical_db = OUT_DIR / "lexical_seed.db"
    memoir_test_db = OUT_DIR / "memoir_schema_smoke.db"
    build_lexical_seed(lexical_db)
    bundled_db = ROOT / "android" / "app" / "src" / "main" / "assets" / "lexical_seed.db"
    bundled_db.parent.mkdir(parents=True, exist_ok=True)
    staging_db = bundled_db.with_name(bundled_db.name + ".tmp")
    shutil.copyfile(lexical_db, staging_db)
    with staging_db.open("r+b") as staged:
        os.fsync(staged.fileno())
    os.replace(staging_db, bundled_db)
    verify_memoir_schema(memoir_test_db)
    memoir_test_db.unlink()
    print(f"OK: built and bundled {lexical_db} ({lexical_db.stat().st_size} bytes); all FTS5 tables verified")


if __name__ == "__main__":
    main()
