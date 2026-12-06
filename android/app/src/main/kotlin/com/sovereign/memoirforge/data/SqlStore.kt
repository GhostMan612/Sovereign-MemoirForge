// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import java.io.Closeable
import java.util.Locale

interface SqlConnection : Closeable {
    fun execute(sql: String, args: List<Any?> = emptyList())
    fun query(sql: String, args: List<Any?> = emptyList()): List<SqlRow>
}

/**
 * `PRAGMA quick_check` returns one "ok" row when the database is clean, else
 * one row per problem. An unreadable database, an empty result, or any
 * non-"ok" row fails closed (BR-03).
 */
internal fun SqlConnection.quickCheckOk(): Boolean {
    val rows = runCatching { query("PRAGMA quick_check") }.getOrNull() ?: return false
    return rows.isNotEmpty() && rows.all { row -> row.values.values.singleOrNull() == "ok" }
}

data class SqlRow(val values: Map<String, Any?>) {
    fun text(name: String): String = values[name]?.toString().orEmpty()
    fun long(name: String): Long = (values.getValue(name) as Number).toLong()
    fun optionalLong(name: String): Long? = (values[name] as? Number)?.toLong()
    fun optionalInt(name: String): Int? = optionalLong(name)?.toInt()
}

internal fun SqlConnection.insert(sql: String, vararg args: Any?): Long {
    execute(sql, args.toList())
    return query("SELECT last_insert_rowid() AS id").single().long("id")
}

internal fun <T> SqlConnection.transaction(block: () -> T): T {
    execute("BEGIN IMMEDIATE")
    try {
        val result = block()
        execute("COMMIT")
        return result
    } catch (failure: Throwable) {
        runCatching { execute("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
        throw failure
    }
}

object SqlScript {
    fun statements(script: String): List<String> {
        val statements = mutableListOf<String>()
        val current = StringBuilder()
        script.lineSequence().forEach { line ->
            if (!line.trimStart().startsWith("--")) current.appendLine(line)
            val text = current.toString().trim()
            val trigger = text.startsWith("CREATE TRIGGER", ignoreCase = true)
            if (text.endsWith(";") && (!trigger || text.endsWith("END;", ignoreCase = true))) {
                statements += text
                current.clear()
            }
        }
        require(current.isBlank()) { "Incomplete SQL schema statement" }
        return statements
    }
}

object FtsQuery {
    private val stopwords = setOf("a", "an", "and", "the", "i", "it", "my", "was", "in", "to", "of", "is", "that")

    fun fromText(text: String): String = Regex("""[\p{L}\p{N}]+""")
        .findAll(text.lowercase(Locale.ROOT)).map { it.value }
        .filter { it !in stopwords && it.length > 1 }.distinct().take(12)
        .joinToString(" OR ") { "\"$it\"" }
}
