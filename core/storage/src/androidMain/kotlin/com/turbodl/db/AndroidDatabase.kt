package com.turbodl.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 5.0 (KMP F2): actual Android de [DatabaseDriver] — envuelve el
 * SQLiteOpenHelper del framework. La creación y las migraciones delegan
 * en el [Schema] común (mismo SQL que siempre); la gestión de versiones
 * la hace el framework (PRAGMA user_version por dentro), igual que
 * siempre en :app.
 */
class AndroidDatabase(ctx: Context, name: String, private val schema: Schema) {

    private val helper = object : SQLiteOpenHelper(ctx.applicationContext, name, null, schema.version) {
        override fun onCreate(h: SQLiteDatabase) { schema.onCreate(driverOf(h)) }
        override fun onUpgrade(h: SQLiteDatabase, oldV: Int, newV: Int) {
            schema.onUpgrade(driverOf(h), oldV, newV)
        }
    }

    private fun driverOf(h: SQLiteDatabase): DatabaseDriver = object : DatabaseDriver {
        override fun exec(sql: String) { h.execSQL(sql) }
        override fun insert(table: String, row: Map<String, Any?>): Long =
            h.insert(table, null, cvOf(row))
        override fun update(table: String, row: Map<String, Any?>, where: String, args: List<String>): Int =
            h.update(table, cvOf(row), where, args.toTypedArray())
        override fun delete(table: String, where: String, args: List<String>): Int =
            h.delete(table, where, args.toTypedArray())
        override fun query(sql: String, args: List<String>): Rows = CursorRows(h.rawQuery(sql, args.toTypedArray()))
        override fun close() { h.close() }
    }

    /** Driver listo para usar (lazy: abre la BD al primer acceso). */
    val driver: DatabaseDriver = object : DatabaseDriver {
        private val writable: SQLiteDatabase get() = helper.writableDatabase
        private val readable: SQLiteDatabase get() = helper.readableDatabase
        override fun exec(sql: String) { writable.execSQL(sql) }
        override fun insert(table: String, row: Map<String, Any?>): Long =
            writable.insert(table, null, cvOf(row))
        override fun update(table: String, row: Map<String, Any?>, where: String, args: List<String>): Int =
            writable.update(table, cvOf(row), where, args.toTypedArray())
        override fun delete(table: String, where: String, args: List<String>): Int =
            writable.delete(table, where, args.toTypedArray())
        override fun query(sql: String, args: List<String>): Rows = CursorRows(readable.rawQuery(sql, args.toTypedArray()))
        override fun close() = helper.close()
    }

    private fun cvOf(row: Map<String, Any?>): ContentValues {
        val cv = ContentValues()
        for ((k, v) in row) when (v) {
            null -> cv.putNull(k)
            is String -> cv.put(k, v)
            is Int -> cv.put(k, v)
            is Long -> cv.put(k, v)
            is Boolean -> cv.put(k, v) // framework: 0/1
            is Double -> cv.put(k, v)
            is ByteArray -> cv.put(k, v)
            else -> cv.put(k, v.toString())
        }
        return cv
    }

    /** Filas sobre android.database.Cursor (contrato 0-based de [Rows]). */
    private class CursorRows(private val c: Cursor) : Rows {
        private var first = true
        override fun next(): Boolean = if (first) { first = false; c.moveToFirst() } else c.moveToNext()
        override fun long(i: Int): Long = c.getLong(i)
        override fun str(i: Int): String? = c.getString(i)
        override fun int(i: Int): Int = c.getInt(i)
        override fun close() = c.close()
    }
}

/**
 * Factoría de Android para turbodl.db (mismo nombre de BD y versión que
 * siempre). :app llama a openDb(ctx) — sustituye al constructor Db(ctx)
 * que existía en :app, sin tocar nada más.
 */
fun openDb(ctx: Context, dbName: String = "turbodl.db"): Db =
    Db(AndroidDatabase(ctx, dbName, DbSchema).driver)

/**
 * Singleton de NotesDb (browser4.db) — la MISMA firma que existía en
 * :app (NotesDb.get(ctx)): llamada y almacenamiento idénticos; solo
 * cambia que la clase vive ahora en :core:storage.
 */
@Volatile private var notesInst: NotesDb? = null
fun NotesDb.Companion.get(ctx: Context): NotesDb =
    notesInst ?: synchronized(this) {
        notesInst ?: NotesDb(AndroidDatabase(ctx.applicationContext, "browser4.db", NotesSchema).driver)
            .also { notesInst = it }
    }
