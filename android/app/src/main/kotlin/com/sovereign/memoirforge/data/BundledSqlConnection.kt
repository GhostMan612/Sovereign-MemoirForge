// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File

class BundledSqlConnection(file: File, readOnly: Boolean = false) : SqlConnection {
    private val connection: SQLiteConnection = BundledSQLiteDriver().open(
        file.absolutePath,
        if (readOnly) 0x00000001 else 0x00000002 or 0x00000004
    )

    @Synchronized
    override fun execute(sql: String, args: List<Any?>) {
        connection.prepare(sql).use { statement ->
            statement.bind(args)
            while (statement.step()) { }
        }
    }

    @Synchronized
    override fun query(sql: String, args: List<Any?>): List<SqlRow> =
        connection.prepare(sql).use { statement ->
            statement.bind(args)
            buildList {
                while (statement.step()) {
                    add(SqlRow((0 until statement.getColumnCount()).associate { index ->
                        statement.getColumnName(index) to when (statement.getColumnType(index)) {
                            1 -> statement.getLong(index)
                            2 -> statement.getDouble(index)
                            5 -> null
                            else -> statement.getText(index)
                        }
                    }))
                }
            }
        }

    @Synchronized
    override fun close() = connection.close()

    private fun SQLiteStatement.bind(args: List<Any?>) {
        args.forEachIndexed { index, value ->
            when (value) {
                null -> bindNull(index + 1)
                is Int -> bindLong(index + 1, value.toLong())
                is Long -> bindLong(index + 1, value)
                is String -> bindText(index + 1, value)
                else -> error("Unsupported SQL parameter: ${value.javaClass.simpleName}")
            }
        }
    }
}
