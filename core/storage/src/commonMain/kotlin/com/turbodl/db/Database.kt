package com.turbodl.db

/**
 * 5.0 (KMP F2): abstracción mínima del motor de base de datos.
 *
 * La SQL de TurboDL está escrita a mano y es SQLite estándar; funciona
 * sin cambios en el SQLite del framework (Android) y en sqlite-jdbc
 * (escritorio). Esta interfaz expone EXACTAMENTE la superficie que usan
 * [Db] y [NotesDb]:
 *  - exec     DDL y sentencias sin resultado (CREATE/ALTER/DELETE sin filas)
 *  - insert   fila nueva -> id autogenerado
 *  - update   filas afectadas
 *  - delete   filas afectadas
 *  - query    filas como [Rows] (acceso por índice 0-based, como Cursor)
 *
 * Los valores de fila admitidos: null, String, Int, Long, Boolean (se
 * guarda 0/1), Double y ByteArray. Cualquier driver nuevo debe respetar
 * esa tabla de tipos.
 */
interface DatabaseDriver {
    /** Ejecuta SQL sin resultado (CREATE TABLE, ALTER TABLE, DELETE...). */
    fun exec(sql: String)

    /** Inserta una fila; devuelve el id autogenerado (rowid). */
    fun insert(table: String, row: Map<String, Any?>): Long

    /** Actualiza filas que cumplen [where]; devuelve cuántas. */
    fun update(table: String, row: Map<String, Any?>, where: String, args: List<String>): Int

    /** Borra filas que cumplen [where]; devuelve cuántas. */
    fun delete(table: String, where: String, args: List<String>): Int

    /** Ejecuta una consulta SELECT y devuelve las filas (cerrar con use()). */
    fun query(sql: String, args: List<String>): Rows

    /** Cierra la base (el driver no se reutiliza tras close). */
    fun close()
}

/**
 * Filas de una consulta, índices 0-based como android.database.Cursor.
 * Contrato: la primera llamada a [next] posiciona en la primera fila
 * (false si no hay filas); cada siguiente llamada avanza (false al final).
 * getLong/getString/getInt sobre un índice fuera de rango lanzan, igual
 * que Cursor (Db.lo aprovecha con try/catch para columnas antiguas).
 */
interface Rows {
    fun next(): Boolean
    fun long(i: Int): Long
    fun str(i: Int): String?
    fun int(i: Int): Int
    fun close()
}

/** Patrón use() para no olvidar cerrar las filas (como Cursor.use). */
inline fun <R> Rows.use(block: (Rows) -> R): R = try { block(this) } finally { close() }

/**
 * Esquema versionado de una base. La versión y las migraciones son las
 * mismas en ambas plataformas; el driver las aplica con PRAGMA user_version
 * (JDBC) o con el gestor de versiones del framework (Android, que usa
 * user_version internamente).
 */
interface Schema {
    val version: Int
    fun onCreate(d: DatabaseDriver)
    fun onUpgrade(d: DatabaseDriver, oldV: Int, newV: Int)
}
