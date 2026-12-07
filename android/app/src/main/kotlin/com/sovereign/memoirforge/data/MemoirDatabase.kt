// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.Closeable
import org.json.JSONArray

class MemoirDatabase(
    private val sql: SqlConnection,
    schema: String,
    private val now: () -> Long = System::currentTimeMillis
) : Closeable {
    companion object {
        /** The only schema version this build opens (BR-11/P6 grows the chain). */
        const val CURRENT_DB_VERSION = 1
    }

    init {
        try {
            val version = sql.query("PRAGMA user_version").single().long("user_version")
            require(version in 0..CURRENT_DB_VERSION) {
                if (version > CURRENT_DB_VERSION) "Memoir database is newer than this app; no data was changed"
                else "Memoir database version is invalid; no data was changed"
            }
            // Integrity gate (BR-03) runs before any PRAGMA write, so a refused
            // database is byte-identical afterwards: a corrupt vault fails here
            // instead of failing late on its first query.
            check(sql.quickCheckOk()) {
                "The private vault failed its integrity check; restore the last good copy"
            }
            sql.execute("PRAGMA foreign_keys = ON")
            sql.execute("PRAGMA journal_mode = WAL")
            sql.execute("PRAGMA busy_timeout = 5000")
            if (version == 0L) sql.transaction {
                SqlScript.statements(schema).filterNot { it.startsWith("PRAGMA") }.forEach { sql.execute(it) }
                sql.execute("PRAGMA user_version = 1")
            }
            rebuildFtsIfNeeded()
        } catch (failure: Exception) {
            // Refusal path (BR-22): this class owns `sql`, so a failed open
            // closes it instead of leaking the file handle and -shm.
            runCatching { sql.close() }
            throw failure
        }
    }

    /**
     * FTS5 external-content indexes drift when only the index is damaged.
     * A row-count mismatch against the content table rebuilds the index in
     * place (BR-03); a matching index is untouched. The indexed count must
     * come from the FTS5 docsize shadow table: for external-content tables
     * a plain `SELECT COUNT(*) FROM <fts>` reads the *content* table, so it
     * still reports the content rows after the index entries are deleted
     * and the desync would never be detected.
     */
    private fun rebuildFtsIfNeeded() {
        rebuildFtsIfNeeded("utterances", "utterances_fts")
        rebuildFtsIfNeeded("scenes", "scenes_fts")
    }

    private fun rebuildFtsIfNeeded(table: String, fts: String) {
        val rows = sql.query("SELECT COUNT(*) AS n FROM $table").single().long("n")
        val indexed = sql.query("SELECT COUNT(*) AS n FROM ${fts}_docsize").single().long("n")
        if (rows != indexed) sql.execute("INSERT INTO $fts($fts) VALUES ('rebuild')")
    }

    @Synchronized
    fun createSession(title: String, preset: GrillingPreset): Long {
        require(title.isNotBlank())
        return sql.insert(
            "INSERT INTO sessions(title, preset, started_at, status) VALUES (?, ?, ?, 'RECORDING')",
            title.trim(), preset.name, now()
        )
    }

    @Synchronized
    fun sessions(): List<Session> = sql.query("SELECT * FROM sessions ORDER BY started_at DESC, id DESC").map {
        Session(it.long("id"), it.text("title"), GrillingPreset.valueOf(it.text("preset")),
            it.long("started_at"), it.optionalLong("ended_at"), SessionStatus.valueOf(it.text("status")))
    }

    @Synchronized
    fun renameSession(id: Long, title: String) {
        require(title.isNotBlank()) { "Give the session a title" }
        sql.execute("UPDATE sessions SET title = ? WHERE id = ?", listOf(title.trim(), id))
    }

    @Synchronized
    fun finishSession(id: Long) {
        sql.execute(
            "UPDATE sessions SET status = 'TRANSCRIBED', ended_at = ? WHERE id = ? AND status = 'RECORDING'",
            listOf(now(), id)
        )
    }

    @Synchronized
    fun deleteEmptySession(id: Long) {
        require(utterances(id).isEmpty()) { "Sessions with primary-source utterances cannot be deleted" }
        sql.execute("DELETE FROM sessions WHERE id = ?", listOf(id))
    }

    /**
     * M-04: delete one utterance and hand its stored audio path back so the
     * caller can unlink the clip. Returns null when the turn has no audio
     * (a typed turn). The row delete fires the FTS delete trigger and
     * cascades the utterance's entity mentions; open loops that resolved to
     * this utterance keep the loop with a null source (ON DELETE SET NULL).
     */
    @Synchronized
    fun deleteUtterance(id: Long): String? {
        val path = utterances().firstOrNull { it.id == id }?.audioPath
        sql.execute("DELETE FROM utterances WHERE id = ?", listOf(id))
        return path
    }

    /**
     * M-04: delete a session and every turn in it, returning the stored audio
     * paths so the caller can unlink the clips. Utterances are deleted
     * explicitly (not left to the ON DELETE CASCADE) so the returned paths
     * are collected before any row disappears.
     */
    @Synchronized
    fun deleteSession(id: Long): List<String> {
        val paths = utterances(id).mapNotNull { it.audioPath }
        sql.execute("DELETE FROM utterances WHERE session_id = ?", listOf(id))
        sql.execute("DELETE FROM sessions WHERE id = ?", listOf(id))
        return paths
    }

    @Synchronized
    fun appendUtterance(
        sessionId: Long, text: String, speaker: Speaker = Speaker.USER, audioPath: String? = null,
        startMs: Long = 0, endMs: Long = 0, confidence: Confidence = Confidence.VERIFIED
    ): Long {
        require(text.isNotBlank()) { "An utterance cannot be blank" }
        require(startMs >= 0 && endMs >= startMs)
        require(sessions().any { it.id == sessionId && it.status == SessionStatus.RECORDING }) {
            "Only a recording session accepts new utterances"
        }
        return sql.insert(
            "INSERT INTO utterances(session_id, speaker, audio_path, start_ms, end_ms, verbatim_text, confidence, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            sessionId, speaker.name, audioPath, startMs, endMs, text, confidence.name, now()
        )
    }

    @Synchronized
    fun utterances(sessionId: Long? = null): List<Utterance> =
        (if (sessionId == null) sql.query("SELECT * FROM utterances ORDER BY created_at, id")
        else sql.query("SELECT * FROM utterances WHERE session_id = ? ORDER BY created_at, id", listOf(sessionId)))
            .map(::utterance)

    @Synchronized
    fun searchUtterances(text: String, excludeId: Long = -1): List<Utterance> {
        val query = FtsQuery.fromText(text)
        if (query.isEmpty()) return emptyList()
        return sql.query(
            "SELECT u.* FROM utterances_fts JOIN utterances u ON u.id = utterances_fts.rowid " +
                "WHERE utterances_fts MATCH ? AND u.id != ? AND u.speaker = 'USER' " +
                "ORDER BY bm25(utterances_fts), u.id DESC LIMIT 8",
            listOf(query, excludeId)
        ).map(::utterance)
    }

    @Synchronized
    fun createChapter(title: String, eraLabel: String = "", summaryMd: String = ""): Long {
        require(title.isNotBlank())
        return sql.insert(
            "INSERT INTO chapters(order_index, title, era_label, summary_md) " +
                "VALUES ((SELECT COALESCE(MAX(order_index), -1) + 1 FROM chapters), ?, ?, ?)",
            title.trim(), eraLabel, summaryMd
        )
    }

    @Synchronized
    fun chapters(): List<Chapter> = sql.query("SELECT * FROM chapters ORDER BY order_index, id").map {
        Chapter(it.long("id"), it.long("order_index").toInt(), it.text("title"), it.text("era_label"), it.text("summary_md"))
    }

    @Synchronized
    fun updateChapter(chapter: Chapter) {
        require(chapter.title.isNotBlank())
        sql.execute("UPDATE chapters SET order_index = ?, title = ?, era_label = ?, summary_md = ? WHERE id = ?",
            listOf(chapter.orderIndex, chapter.title, chapter.eraLabel, chapter.summaryMd, chapter.id))
    }

    @Synchronized
    fun deleteChapter(id: Long) = sql.execute("DELETE FROM chapters WHERE id = ?", listOf(id))

    @Synchronized
    fun moveChapter(id: Long, offset: Int) {
        require(offset == -1 || offset == 1) { "A chapter moves one position at a time" }
        val ordered = chapters().toMutableList()
        val index = ordered.indexOfFirst { it.id == id }
        require(index >= 0) { "Unknown chapter" }
        val target = index + offset
        if (target !in ordered.indices) return
        ordered.add(target, ordered.removeAt(index))
        sql.transaction {
            ordered.forEachIndexed { position, chapter ->
                if (chapter.orderIndex != position)
                    sql.execute("UPDATE chapters SET order_index = ? WHERE id = ?", listOf(position, chapter.id))
            }
        }
    }

    @Synchronized
    fun createScene(
        title: String, polishedMd: String, sources: List<Long>, chapterId: Long? = null,
        yearStart: Int? = null, yearEnd: Int? = null
    ): Long {
        require(title.isNotBlank() && polishedMd.isNotBlank())
        require(yearStart == null || yearEnd == null || yearEnd >= yearStart)
        validateSources(sources)
        return sql.insert(
            "INSERT INTO scenes(chapter_id, title, era_year_start, era_year_end, polished_md, source_utterance_ids_json, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
            chapterId, title, yearStart, yearEnd, polishedMd, JSONArray(sources).toString(), now()
        )
    }

    @Synchronized
    fun scenes(): List<Scene> = sql.query("SELECT * FROM scenes ORDER BY updated_at DESC, id DESC").map(::scene)

    @Synchronized
    fun searchScenes(text: String): List<Scene> {
        val query = FtsQuery.fromText(text)
        if (query.isEmpty()) return emptyList()
        return sql.query(
            "SELECT s.* FROM scenes_fts JOIN scenes s ON s.id = scenes_fts.rowid " +
                "WHERE scenes_fts MATCH ? ORDER BY bm25(scenes_fts) LIMIT 20", listOf(query)
        ).map(::scene)
    }

    @Synchronized
    fun updateScene(scene: Scene) {
        require(scene.title.isNotBlank() && scene.polishedMd.isNotBlank())
        require(scene.yearStart == null || scene.yearEnd == null || scene.yearEnd >= scene.yearStart)
        validateSources(scene.sourceUtteranceIds)
        sql.execute(
            "UPDATE scenes SET chapter_id = ?, title = ?, era_year_start = ?, era_year_end = ?, polished_md = ?, " +
                "source_utterance_ids_json = ?, updated_at = ? WHERE id = ?",
            listOf(scene.chapterId, scene.title, scene.yearStart, scene.yearEnd, scene.polishedMd,
                JSONArray(scene.sourceUtteranceIds).toString(), now(), scene.id)
        )
    }

    @Synchronized
    fun deleteScene(id: Long) = sql.execute("DELETE FROM scenes WHERE id = ?", listOf(id))

    @Synchronized
    fun saveDistillation(sessionId: Long, title: String, polishedMd: String): Long = sql.transaction {
        val sourceIds = utterances(sessionId).filter { it.speaker == Speaker.USER }.map { it.id }
        require(sourceIds.isNotEmpty())
        val session = sessions().single { it.id == sessionId }
        require(session.status != SessionStatus.DISTILLED) { "This session has already been distilled" }
        val chapterId = createChapter(session.title)
        val sceneId = createScene(title, polishedMd, sourceIds, chapterId)
        sql.execute("UPDATE sessions SET status = 'DISTILLED', ended_at = COALESCE(ended_at, ?) WHERE id = ?",
            listOf(now(), sessionId))
        sceneId
    }

    @Synchronized
    fun upsertEntity(
        type: EntityType, realName: String, pseudonym: String = "", relationship: String = "", notesMd: String = ""
    ): Long {
        require(realName.isNotBlank())
        sql.execute(
            "INSERT INTO entities(type, real_name, pseudonym, relationship, notes_md) VALUES (?, ?, ?, ?, ?) " +
                "ON CONFLICT(type, real_name) DO UPDATE SET pseudonym = excluded.pseudonym, " +
                "relationship = excluded.relationship, notes_md = excluded.notes_md",
            listOf(type.name, realName.trim(), pseudonym, relationship, notesMd)
        )
        return sql.query("SELECT id FROM entities WHERE type = ? AND real_name = ?",
            listOf(type.name, realName.trim())).single().long("id")
    }

    @Synchronized
    fun entities(): List<Entity> = sql.query("SELECT * FROM entities ORDER BY real_name, id").map {
        Entity(it.long("id"), EntityType.valueOf(it.text("type")), it.text("real_name"), it.text("pseudonym"),
            it.text("relationship"), it.text("notes_md"))
    }

    @Synchronized
    fun updateEntity(entity: Entity) {
        require(entity.realName.isNotBlank())
        sql.execute("UPDATE entities SET pseudonym = ?, relationship = ?, notes_md = ? WHERE id = ?",
            listOf(entity.pseudonym, entity.relationship, entity.notesMd, entity.id))
    }

    @Synchronized
    fun deleteEntity(id: Long) = sql.execute("DELETE FROM entities WHERE id = ?", listOf(id))

    @Synchronized
    fun addMention(entityId: Long, utteranceId: Long, year: Int?, age: Int? = null, sceneId: Long? = null): Long {
        require(year == null || year in 1..9999)
        require(age == null || age in 0..130)
        require(year != null || age != null)
        return sql.insert(
            "INSERT INTO entity_mentions(entity_id, utterance_id, scene_id, mentioned_age, mentioned_year) VALUES (?, ?, ?, ?, ?)",
            entityId, utteranceId, sceneId, age, year
        )
    }

    @Synchronized
    fun mentions(entityId: Long): List<EntityMention> =
        sql.query("SELECT * FROM entity_mentions WHERE entity_id = ? ORDER BY id", listOf(entityId)).map {
            EntityMention(it.long("id"), it.long("entity_id"), it.long("utterance_id"), it.optionalLong("scene_id"),
                it.optionalInt("mentioned_age"), it.optionalInt("mentioned_year"))
        }

    @Synchronized
    fun mentionViews(): List<EntityMentionView> =
        sql.query("SELECT m.entity_id, e.real_name, e.type, m.utterance_id, u.verbatim_text, u.audio_path, " +
            "m.scene_id, m.mentioned_year, m.mentioned_age FROM entity_mentions m " +
            "JOIN entities e ON e.id = m.entity_id JOIN utterances u ON u.id = m.utterance_id " +
            "ORDER BY e.real_name COLLATE NOCASE, e.id, m.mentioned_year, m.mentioned_age, m.id").map {
            EntityMentionView(it.long("entity_id"), it.text("real_name"), EntityType.valueOf(it.text("type")),
                it.long("utterance_id"), it.text("verbatim_text"), it.values["audio_path"] as? String,
                it.optionalLong("scene_id"), it.optionalInt("mentioned_year"), it.optionalInt("mentioned_age"))
        }

    @Synchronized
    fun yearConflicts(entityId: Long, newYear: Int, age: Int? = null): List<YearConflict> {
        val entity = entities().single { it.id == entityId }
        return mentions(entityId).mapNotNull { prior ->
            val priorYear = prior.mentionedYear ?: return@mapNotNull null
            val expectedYear = when {
                entity.type == EntityType.EVENT -> priorYear
                entity.type == EntityType.PERSON && age != null && prior.mentionedAge != null ->
                    priorYear + age - prior.mentionedAge
                else -> return@mapNotNull null
            }
            val tolerance = if (entity.type == EntityType.PERSON) 1 else 0
            if (kotlin.math.abs(expectedYear - newYear) > tolerance)
                YearConflict(entity.realName, expectedYear, newYear) else null
        }.distinct()
    }

    @Synchronized
    fun recordKnownMentions(utteranceId: Long, text: String): List<YearConflict> {
        val conflicts = mutableListOf<YearConflict>()
        text.split(Regex("[.!?\\n]+")).forEach { sentence ->
            val years = Regex("""\b(?:18|19|20)\d{2}\b""").findAll(sentence).map { it.value.toInt() }.toList()
            val named = entities().filter {
                Regex("""(?<![\p{L}\p{N}])${Regex.escape(it.realName)}(?![\p{L}\p{N}])""",
                    RegexOption.IGNORE_CASE).containsMatchIn(sentence)
            }
            if (years.distinct().size == 1 && named.size == 1) {
                val year = years.first()
                val age = Regex("""\b(?:age|aged|turned)\s+(\d{1,3})\b""", RegexOption.IGNORE_CASE)
                    .find(sentence)?.groupValues?.get(1)?.toInt()?.takeIf { it <= 130 }
                val entity = named.single()
                conflicts += yearConflicts(entity.id, year, age)
                addMention(entity.id, utteranceId, year, age)
            }
        }
        return conflicts.distinct()
    }

    @Synchronized
    fun createOpenLoop(question: String, topic: String = "general", priority: Int = 2): Long {
        require(question.isNotBlank() && priority in 1..3)
        return sql.insert("INSERT INTO open_loops(question, topic_tag, priority, created_at) VALUES (?, ?, ?, ?)",
            question, topic, priority, now())
    }

    @Synchronized
    fun openLoops(unresolvedOnly: Boolean = true): List<OpenLoop> =
        sql.query("SELECT * FROM open_loops " +
            (if (unresolvedOnly) "WHERE resolved_by_utterance_id IS NULL " else "") +
            "ORDER BY priority, created_at, id").map {
            OpenLoop(it.long("id"), it.text("question"), it.text("topic_tag"), it.long("priority").toInt(),
                it.optionalLong("resolved_by_utterance_id"), it.long("created_at"))
        }

    @Synchronized
    fun resolveOpenLoop(id: Long, utteranceId: Long) =
        sql.execute("UPDATE open_loops SET resolved_by_utterance_id = ? WHERE id = ?", listOf(utteranceId, id))

    @Synchronized
    fun deleteOpenLoop(id: Long) = sql.execute("DELETE FROM open_loops WHERE id = ?", listOf(id))

    @Synchronized
    fun snapshot(): VaultSnapshot = VaultSnapshot(sessions(), utterances(), chapters(), scenes(), entities(), openLoops(),
        mentionViews())

    @Synchronized
    override fun close() = sql.close()

    private fun validateSources(ids: List<Long>) {
        val knownIds = utterances().filter { it.speaker == Speaker.USER }.map { it.id }.toSet()
        require(ids.all { it in knownIds }) { "Scene sources must refer to existing user utterances" }
    }

    private fun utterance(row: SqlRow) = Utterance(
        row.long("id"), row.long("session_id"), Speaker.valueOf(row.text("speaker")), row.text("verbatim_text"),
        row.values["audio_path"] as? String, row.long("start_ms"), row.long("end_ms"),
        Confidence.valueOf(row.text("confidence")), row.long("created_at")
    )

    private fun scene(row: SqlRow): Scene {
        val ids = JSONArray(row.text("source_utterance_ids_json"))
        return Scene(row.long("id"), row.optionalLong("chapter_id"), row.text("title"),
            row.optionalInt("era_year_start"), row.optionalInt("era_year_end"), row.text("polished_md"),
            (0 until ids.length()).map { ids.getLong(it) }, row.long("updated_at"))
    }
}
