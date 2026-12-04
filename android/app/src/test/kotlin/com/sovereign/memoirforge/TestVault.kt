// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge

import com.sovereign.memoirforge.data.*
import com.sovereign.memoirforge.persona.PersonaStore
import java.io.Closeable
import java.io.File
import java.sql.DriverManager
import org.sqlite.SQLiteConfig

val repositoryRoot: File get() = File(requireNotNull(System.getProperty("memoir.repo")))

class JdbcSqlConnection(file: File, readOnly: Boolean = false) : SqlConnection {
    private val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}",
        SQLiteConfig().apply { setReadOnly(readOnly) }.toProperties())

    override fun execute(sql: String, args: List<Any?>) {
        connection.prepareStatement(sql).use { statement ->
            args.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.execute()
        }
    }

    override fun query(sql: String, args: List<Any?>): List<SqlRow> =
        connection.prepareStatement(sql).use { statement ->
            args.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeQuery().use { results ->
                buildList {
                    while (results.next()) {
                        add(SqlRow((1..results.metaData.columnCount).associate {
                            results.metaData.getColumnLabel(it) to results.getObject(it)
                        }))
                    }
                }
            }
        }

    override fun close() = connection.close()
}

class TestVault(directory: File) : Closeable {
    val file = File(directory, "memoir.db")
    val sql = JdbcSqlConnection(file)
    val memoir = MemoirDatabase(sql, File(repositoryRoot, "schema/memoir_v1.sql").readText()) { 123456789L }
    val referenceFile = File(directory, "lexical_seed.db").also {
        File(repositoryRoot, "android/app/src/main/assets/lexical_seed.db").copyTo(it)
    }
    val lexicalSql = JdbcSqlConnection(referenceFile, readOnly = true)
    val lexical = LexicalRefDatabase(lexicalSql)
    val persona = PersonaStore(File(directory, "persona")) {
        File(repositoryRoot, "persona_templates/${it.fileName}").readText()
    }

    override fun close() {
        memoir.close()
        lexical.close()
    }
}
