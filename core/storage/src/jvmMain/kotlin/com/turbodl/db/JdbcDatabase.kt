package com.turbodl.db

import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Statement
import java.sql.Types

/**
 * 5.0 (KMP F2): actual de escritorio de [DatabaseDriver] — SQLite REAL
 * vía sqlite-jdbc (el mismo motor y el mismo dialecto SQL que el
 * framework de Android). Versionado con PRAGMA user_version y los mismos
 * callbacks de [Schema] que usa Android: crear y migrar una base
 * produce idéntico resultado en las dos plataformas.
 */
class JdbcDatabase(path: String, private val schema: Schema) : DatabaseDriver {

    private val conn = DriverManager.getConnection("jdbc:sqlite:$path")

    init {
        val v = userVersion()
        if (v == 0) {
            schema.onCreate(this)
            setUserVersion(schema.version)
        } else if (v < schema.version) {
            schema.onUpgrade(this, v, schema.version)
            setUserVersion(schema.version)
        }
    }

    private fun userVersion(): Int =
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA user_version").use { rs ->
                if (rs.next()) rs.getInt(1) else 0
            }
        }

    private fun setUserVersion(v: Int) {
        exec("PRAGMA user_version = $v")
    }

    override fun exec(sql: String) {
        conn.createStatement().use { st -> st.execute(sql) }
    }

    override fun insert(table: String, row: Map<String, Any?>): Long {
        val cols = row.keys.joinToString(",")
        val ph = row.keys.joinToString(",") { "?" }
        conn.prepareStatement(
            "INSERT INTO $table ($cols) VALUES ($ph)",
            Statement.RETURN_GENERATED_KEYS
        ).use { ps ->
            bind(ps, row.values.toList())
            ps.executeUpdate()
            ps.generatedKeys.use { keys ->
                if (keys.next()) return keys.getLong(1)
            }
        }
        return -1L
    }

    override fun update(table: String, row: Map<String, Any?>, where: String, args: List<String>): Int {
        val sets = row.keys.joinToString(",") { col -> "$col=?" }
        conn.prepareStatement("UPDATE $table SET $sets WHERE $where").use { ps ->
            bind(ps, row.values.toList())
            bind(ps, args, row.size)
            return ps.executeUpdate()
        }
    }

    override fun delete(table: String, where: String, args: List<String>): Int {
        conn.prepareStatement("DELETE FROM $table WHERE $where").use { ps ->
            bind(ps, args)
            return ps.executeUpdate()
        }
    }

    override fun query(sql: String, args: List<String>): Rows {
        val ps = conn.prepareStatement(sql)
        bind(ps, args)
        return JdbcRows(ps.executeQuery(), ps)
    }

    override fun close() {
        conn.close()
    }

    /** Fila de valores al PreparedStatement: null, String, Int, Long,
     *  Boolean (0/1), Double, ByteArray — la misma tabla de tipos que el
     *  actual Android usa con ContentValues. [start] desplaza el primer
     *  índice (update: 1..N sets, N+1.. args del WHERE). */
    private fun bind(ps: PreparedStatement, values: List<Any?>, start: Int = 0) {
        values.forEachIndexed { idx, v ->
            val i = idx + 1 + start
            when (v) {
                null -> ps.setNull(i, Types.VARCHAR)
                is String -> ps.setString(i, v)
                is Int -> ps.setInt(i, v)
                is Long -> ps.setLong(i, v)
                is Boolean -> ps.setInt(i, if (v) 1 else 0)
                is Double -> ps.setDouble(i, v)
                is ByteArray -> ps.setBytes(i, v)
                else -> ps.setString(i, v.toString())
            }
        }
    }

    /** Filas sobre ResultSet (adaptadas al contrato 0-based de [Rows]). */
    private class JdbcRows(private val rs: ResultSet, private val ps: PreparedStatement) : Rows {
        override fun next(): Boolean = rs.next()
        override fun long(i: Int): Long = rs.getLong(i + 1)
        override fun str(i: Int): String? = rs.getString(i + 1)
        override fun int(i: Int): Int = rs.getInt(i + 1)
        override fun close() {
            rs.close()
            ps.close()
        }
    }
}

/** Factoría de escritorio para turbodl.db (la usará :desktop en F5). */
fun openDesktopDb(path: String): Db = Db(JdbcDatabase(path, DbSchema))

/** Factoría de escritorio para browser4.db (notas, la usará :desktop en F5). */
fun openDesktopNotes(path: String): NotesDb = NotesDb(JdbcDatabase(path, NotesSchema))
