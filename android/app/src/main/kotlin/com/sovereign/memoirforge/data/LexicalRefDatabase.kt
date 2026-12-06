// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.Closeable
import java.util.Locale

class LexicalRefDatabase(private val sql: SqlConnection) : Closeable {
    init {
        sql.execute("PRAGMA query_only = ON")
        check(sql.query("PRAGMA quick_check").single().values.values.single() == "ok") {
            "Lexical reference failed its integrity check"
        }
        val version = sql.query("SELECT value FROM meta WHERE key = 'schema_version'").singleOrNull()
            ?.text("value") ?: error("Lexical reference has no schema version")
        check(version == "1") { "Lexical reference schema is version $version, this app supports 1" }
        check(sql.query("SELECT rowid FROM lexemes_fts WHERE lexemes_fts MATCH 'sharp' LIMIT 1").isNotEmpty()) {
            "Lexical reference search index returned no results"
        }
    }

    @Synchronized
    fun crutchWords(category: String? = null): List<CrutchWord> =
        (if (category == null) sql.query("SELECT * FROM crutch_words ORDER BY id")
        else sql.query("SELECT * FROM crutch_words WHERE category = ? ORDER BY id", listOf(category))).map {
            CrutchWord(it.text("phrase"), it.text("category"), it.text("coaching_tip"))
        }

    fun scanCrutches(text: String): List<CrutchWord> = crutchWords().filter {
        Regex("""(?<![\p{L}\p{N}])${Regex.escape(it.phrase)}(?![\p{L}\p{N}])""",
            RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    @Synchronized
    fun sensoryVerbs(domain: String? = null): List<Lexeme> =
        (if (domain == null) sql.query("SELECT * FROM lexemes WHERE pos = 'verb' ORDER BY word")
        else sql.query("SELECT * FROM lexemes WHERE pos = 'verb' AND sensory_domain = ? ORDER BY word",
            listOf(domain.uppercase(Locale.ROOT)))).map(::lexeme)

    @Synchronized
    fun searchLexemes(text: String): List<Lexeme> {
        val query = FtsQuery.fromText(text)
        if (query.isBlank()) return emptyList()
        return sql.query("SELECT l.* FROM lexemes_fts JOIN lexemes l ON l.id = lexemes_fts.rowid " +
            "WHERE lexemes_fts MATCH ? ORDER BY bm25(lexemes_fts) LIMIT 12", listOf(query)).map(::lexeme)
    }

    @Synchronized
    fun proustPrompts(era: String? = null, sense: String? = null): List<ProustPrompt> =
        sql.query("SELECT * FROM proust_prompts WHERE (? IS NULL OR era_tag = ?) " +
            "AND (? IS NULL OR sense = ?) ORDER BY id",
            listOf(era, era, sense?.uppercase(Locale.ROOT), sense?.uppercase(Locale.ROOT))).map {
            ProustPrompt(it.text("era_tag"), it.text("sense"), it.text("prompt_text"))
        }

    @Synchronized
    fun proseLexicon(): ProseLexicon {
        val synonymRows = sql.query("SELECT l.word AS lexeme_word, s.synonym_word AS synonym_word " +
            "FROM synonyms s JOIN lexemes l ON l.id = s.lexeme_id " +
            "ORDER BY l.word COLLATE NOCASE, s.intensity, s.id")
        val synonyms = synonymRows.groupBy { it.text("lexeme_word").lowercase(Locale.ROOT) }
            .mapValues { (_, rows) -> rows.map { it.text("synonym_word") }.distinct() }
        return ProseLexicon(crutchWords(), sensoryVerbs(), synonyms)
    }

    @Synchronized
    override fun close() = sql.close()

    private fun lexeme(row: SqlRow) = Lexeme(row.text("word"), row.text("pos"), row.text("definition"),
        row.text("etymology_note"), row.long("syllables").toInt(), row.text("sensory_domain"))
}
