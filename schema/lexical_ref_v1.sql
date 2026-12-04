PRAGMA journal_mode = DELETE;
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS lexemes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    word TEXT NOT NULL UNIQUE,
    pos TEXT NOT NULL,
    definition TEXT NOT NULL,
    etymology_note TEXT NOT NULL DEFAULT '',
    syllables INTEGER NOT NULL DEFAULT 1,
    sensory_domain TEXT NOT NULL DEFAULT 'NONE'
);

CREATE TABLE IF NOT EXISTS synonyms (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    lexeme_id INTEGER NOT NULL REFERENCES lexemes(id) ON DELETE CASCADE,
    synonym_word TEXT NOT NULL,
    intensity INTEGER NOT NULL DEFAULT 2 CHECK (intensity BETWEEN 1 AND 3)
);

CREATE TABLE IF NOT EXISTS crutch_words (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    phrase TEXT NOT NULL UNIQUE,
    category TEXT NOT NULL CHECK (category IN ('HEDGE', 'WEAK_VERB', 'ABSTRACT_SUMMARY', 'VAGUE_ANCHOR')),
    coaching_tip TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS proust_prompts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    era_tag TEXT NOT NULL,
    sense TEXT NOT NULL CHECK (sense IN ('SOUND', 'SMELL', 'SIGHT', 'TOUCH', 'TASTE', 'PEOPLE', 'PLACE')),
    prompt_text TEXT NOT NULL
);

CREATE VIRTUAL TABLE IF NOT EXISTS lexemes_fts USING fts5(
    word,
    definition,
    etymology_note,
    content='lexemes',
    content_rowid='id'
);

CREATE TRIGGER IF NOT EXISTS lexemes_ai AFTER INSERT ON lexemes BEGIN
    INSERT INTO lexemes_fts(rowid, word, definition, etymology_note)
    VALUES (new.id, new.word, new.definition, new.etymology_note);
END;
