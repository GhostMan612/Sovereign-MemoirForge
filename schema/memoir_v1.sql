PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS sessions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    preset TEXT NOT NULL CHECK (preset IN ('PORCH', 'INVESTIGATIVE', 'SENSORY', 'CHRONOLOGICAL')),
    started_at INTEGER NOT NULL,
    ended_at INTEGER,
    status TEXT NOT NULL CHECK (status IN ('RECORDING', 'TRANSCRIBED', 'DISTILLED'))
);

CREATE TABLE IF NOT EXISTS utterances (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id INTEGER NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
    speaker TEXT NOT NULL CHECK (speaker IN ('USER', 'ORB')),
    audio_path TEXT,
    start_ms INTEGER NOT NULL DEFAULT 0,
    end_ms INTEGER NOT NULL DEFAULT 0,
    verbatim_text TEXT NOT NULL,
    confidence TEXT NOT NULL DEFAULT 'VERIFIED' CHECK (confidence IN ('VERIFIED', 'FUZZY', 'LORE')),
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chapters (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    order_index INTEGER NOT NULL,
    title TEXT NOT NULL,
    era_label TEXT NOT NULL DEFAULT '',
    summary_md TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS scenes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    chapter_id INTEGER REFERENCES chapters(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    era_year_start INTEGER,
    era_year_end INTEGER,
    polished_md TEXT NOT NULL,
    source_utterance_ids_json TEXT NOT NULL DEFAULT '[]',
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS entities (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type TEXT NOT NULL CHECK (type IN ('PERSON', 'PLACE', 'EVENT')),
    real_name TEXT NOT NULL,
    pseudonym TEXT NOT NULL DEFAULT '',
    relationship TEXT NOT NULL DEFAULT '',
    notes_md TEXT NOT NULL DEFAULT '',
    UNIQUE(type, real_name)
);

CREATE TABLE IF NOT EXISTS entity_mentions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    entity_id INTEGER NOT NULL REFERENCES entities(id) ON DELETE CASCADE,
    utterance_id INTEGER NOT NULL REFERENCES utterances(id) ON DELETE CASCADE,
    scene_id INTEGER REFERENCES scenes(id) ON DELETE SET NULL,
    mentioned_age INTEGER,
    mentioned_year INTEGER
);

CREATE TABLE IF NOT EXISTS open_loops (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    question TEXT NOT NULL,
    topic_tag TEXT NOT NULL DEFAULT 'general',
    priority INTEGER NOT NULL DEFAULT 2 CHECK (priority BETWEEN 1 AND 3),
    resolved_by_utterance_id INTEGER REFERENCES utterances(id) ON DELETE SET NULL,
    created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_utterances_session ON utterances(session_id, created_at);
CREATE INDEX IF NOT EXISTS idx_scenes_chapter ON scenes(chapter_id, era_year_start);
CREATE INDEX IF NOT EXISTS idx_mentions_entity ON entity_mentions(entity_id, mentioned_year);
CREATE INDEX IF NOT EXISTS idx_open_loops_unresolved ON open_loops(resolved_by_utterance_id, priority);

CREATE VIRTUAL TABLE IF NOT EXISTS utterances_fts USING fts5(
    verbatim_text,
    content='utterances',
    content_rowid='id'
);

CREATE VIRTUAL TABLE IF NOT EXISTS scenes_fts USING fts5(
    title,
    polished_md,
    content='scenes',
    content_rowid='id'
);

CREATE TRIGGER IF NOT EXISTS utterances_ai AFTER INSERT ON utterances BEGIN
    INSERT INTO utterances_fts(rowid, verbatim_text) VALUES (new.id, new.verbatim_text);
END;

CREATE TRIGGER IF NOT EXISTS utterances_ad AFTER DELETE ON utterances BEGIN
    INSERT INTO utterances_fts(utterances_fts, rowid, verbatim_text) VALUES ('delete', old.id, old.verbatim_text);
END;

CREATE TRIGGER IF NOT EXISTS utterances_au AFTER UPDATE ON utterances BEGIN
    INSERT INTO utterances_fts(utterances_fts, rowid, verbatim_text) VALUES ('delete', old.id, old.verbatim_text);
    INSERT INTO utterances_fts(rowid, verbatim_text) VALUES (new.id, new.verbatim_text);
END;

CREATE TRIGGER IF NOT EXISTS scenes_ai AFTER INSERT ON scenes BEGIN
    INSERT INTO scenes_fts(rowid, title, polished_md) VALUES (new.id, new.title, new.polished_md);
END;

CREATE TRIGGER IF NOT EXISTS scenes_ad AFTER DELETE ON scenes BEGIN
    INSERT INTO scenes_fts(scenes_fts, rowid, title, polished_md) VALUES ('delete', old.id, old.title, old.polished_md);
END;

CREATE TRIGGER IF NOT EXISTS scenes_au AFTER UPDATE ON scenes BEGIN
    INSERT INTO scenes_fts(scenes_fts, rowid, title, polished_md) VALUES ('delete', old.id, old.title, old.polished_md);
    INSERT INTO scenes_fts(rowid, title, polished_md) VALUES (new.id, new.title, new.polished_md);
END;
