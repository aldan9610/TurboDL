package com.turbodl.db

import org.json.JSONArray
import org.json.JSONObject

/**
 * Base propia del navegador 4.0: notas (para prompts y textos que se
 * copian a los chatbots) y páginas guardadas para acceso offline.
 *
 * 4.17: las notas se convierten en el módulo completo estilo ColorNote
 * (Herramientas › Notas): color, tipo (texto o lista de comprobación),
 * fijadas arriba, papelera con restauración y elementos de checklist.
 * Esquema v2 — onUpgrade añade columnas; los campos nuevos tienen
 * defaults para que las notas antiguas sigan funcionando sin cambios.
 *
 * 5.0 (KMP F2): portada de :app a :core:storage tal cual — misma SQL y
 * mismas firmas; el singleton get(ctx) pasa a androidMain (extensión del
 * companion) porque el Context es de Android; el escritorio (F5) creará
 * la suya sobre [JdbcDatabase] y [NotesSchema].
 */
class NotesDb internal constructor(val db: DatabaseDriver) {

    // ---------------- notas ----------------

    /** Elemento de una lista de comprobación (4.17). */
    class CheckItem(val t: String, val d: Boolean)

    class Note(val id: Long, val title: String, val body: String,
               val url: String, val time: Long,
               val color: Int = 0, val kind: Int = KIND_TEXT,
               val pinned: Boolean = false, val deleted: Boolean = false,
               val created: Long = 0, val items: String = "") {
        fun preview(): String {
            val t = title.ifEmpty { "(sin título)" }
            return "$t\n" + body.replace('\n', ' ').take(80)
        }
        /** Elementos del checklist (vacío si es nota de texto). */
        fun checkItems(): List<CheckItem> = itemsFromJson(items)
        /** Progreso del checklist "hechas/total" (0/0 en texto). */
        fun checkProgress(): Pair<Int, Int> {
            val its = checkItems()
            return its.count { it.d } to its.size
        }
    }

    @Synchronized fun addNote(title: String, body: String, url: String): Long =
        addNoteFull(title, body, url, 0, KIND_TEXT, false, "")

    /** 4.17: alta completa (color, tipo, fijada, checklist). */
    @Synchronized fun addNoteFull(
        title: String, body: String, url: String = "",
        color: Int = 0, kind: Int = KIND_TEXT,
        pinned: Boolean = false, items: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        return db.insert(
            "notes",
            mapOf(
                "title" to title,
                "body" to body,
                "url" to url,
                "time" to now,
                "color" to color,
                "kind" to kind,
                "pinned" to if (pinned) 1 else 0,
                "deleted" to 0,
                "created" to now,
                "items" to items
            )
        )
    }

    @Synchronized fun updateNote(id: Long, title: String, body: String) {
        db.update(
            "notes",
            mapOf("title" to title, "body" to body, "time" to System.currentTimeMillis()),
            "id=?", listOf(id.toString())
        )
    }

    /** 4.17: edición completa desde el editor (título, cuerpo, color,
     *  checklist). Conserva url y created; actualiza time. */
    @Synchronized fun updateNoteFull(
        id: Long, title: String, body: String,
        color: Int, items: String
    ) {
        db.update(
            "notes",
            mapOf(
                "title" to title,
                "body" to body,
                "color" to color,
                "items" to items,
                "time" to System.currentTimeMillis()
            ),
            "id=?", listOf(id.toString())
        )
    }

    /** 4.17: fijar/desfijar (las fijadas salen primero en la lista). */
    @Synchronized fun setPinned(id: Long, b: Boolean) {
        db.update(
            "notes",
            mapOf("pinned" to if (b) 1 else 0, "time" to System.currentTimeMillis()),
            "id=?", listOf(id.toString())
        )
    }

    /** 4.17: color de la nota (índice de la paleta, 0..7). */
    @Synchronized fun setColor(id: Long, color: Int) {
        db.update(
            "notes",
            mapOf("color" to color, "time" to System.currentTimeMillis()),
            "id=?", listOf(id.toString())
        )
    }

    /** 4.17: papelera — borrado suave (recuperable). */
    @Synchronized fun softDelete(id: Long) {
        db.update(
            "notes",
            mapOf("deleted" to 1, "pinned" to 0),
            "id=?", listOf(id.toString())
        )
    }

    /** 4.17: restaurar desde la papelera. */
    @Synchronized fun restore(id: Long) {
        db.update(
            "notes",
            mapOf("deleted" to 0, "time" to System.currentTimeMillis()),
            "id=?", listOf(id.toString())
        )
    }

    /** 4.17: borrado definitivo de UNA nota de la papelera. */
    @Synchronized fun deleteNote(id: Long) {
        db.delete("notes", "id=?", listOf(id.toString()))
    }

    /** 4.17: vaciar la papelera por completo. */
    @Synchronized fun emptyTrash() {
        db.delete("notes", "deleted=1", emptyList())
    }

    /** 4.3: borra todas las notas. Se usa en los tests JVM de CRUD para
     *  garantizar aislamiento entre tests (NotesDb es singleton, así no
     *  se puede recrear la instancia). No se llama desde la app. */
    @Synchronized fun clearAllNotes() {
        db.exec("DELETE FROM notes")
    }

    /** Lee una sola nota por id (4.2: antes editNote releía toda la
     *  lista con notes().firstOrNull; ahora va directo a la fila). */
    @Synchronized fun getNote(id: Long): Note? {
        return db.query(
            "SELECT id,title,body,url,time,color,kind,pinned,deleted,created,items " +
            "FROM notes WHERE id=?", listOf(id.toString())
        ).use {
            if (it.next()) readNote(it) else null
        }
    }

    /** Notas visibles (no borradas): fijadas primero, luego por fecha.
     *  Con query filtra por título/cuerpo/elementos del checklist. */
    @Synchronized fun visible(query: String = ""): ArrayList<Note> =
        queryNotes(query, includeDeleted = false)

    /** 4.17: papelera (borradas suaves, la más reciente primero). */
    @Synchronized fun trashed(): ArrayList<Note> =
        queryNotes("", includeDeleted = true)

    /** 4.17: conteo rápido para la fila de Herramientas. */
    @Synchronized fun counts(): Pair<Int, Int> {
        return db.query(
            "SELECT (SELECT COUNT(*) FROM notes WHERE deleted=0), " +
            "(SELECT COUNT(*) FROM notes WHERE deleted=1)", emptyList()
        ).use {
            if (it.next()) Pair(it.int(0), it.int(1)) else Pair(0, 0)
        }
    }

    @Synchronized fun notes(query: String = ""): ArrayList<Note> =
        queryNotes(query, includeDeleted = false)

    private fun queryNotes(query: String, includeDeleted: Boolean): ArrayList<Note> {
        val out = ArrayList<Note>()
        val where = if (includeDeleted) "deleted=1" else "deleted=0"
        val order = if (includeDeleted) "time DESC"
            else "pinned DESC, time DESC"
        if (query.isBlank())
            db.query(
                "SELECT id,title,body,url,time,color,kind,pinned,deleted,created,items " +
                "FROM notes WHERE $where ORDER BY $order", emptyList()
            ).use {
                while (it.next()) out.add(readNote(it))
            }
        else db.query(
                "SELECT id,title,body,url,time,color,kind,pinned,deleted,created,items " +
                "FROM notes WHERE $where AND " +
                "(title LIKE ? OR body LIKE ? OR items LIKE ?) ORDER BY $order",
                listOf("%$query%", "%$query%", "%$query%")
            ).use {
                while (it.next()) out.add(readNote(it))
            }
        return out
    }

    private fun readNote(c: Rows): Note = Note(
        c.long(0), c.str(1) ?: "", c.str(2) ?: "",
        c.str(3) ?: "", c.long(4),
        c.int(5), c.int(6), c.int(7) == 1, c.int(8) == 1,
        c.long(9), c.str(10) ?: "")

    // ---------------- páginas guardadas offline ----------------

    class SavedPage(val id: Long, val url: String, val title: String,
                    val path: String, val size: Long, val time: Long)

    @Synchronized fun addSaved(url: String, title: String, path: String, size: Long): Long {
        return db.insert(
            "saved",
            mapOf(
                "url" to url,
                "title" to title,
                "path" to path,
                "size" to size,
                "time" to System.currentTimeMillis()
            )
        )
    }

    @Synchronized fun saved(): ArrayList<SavedPage> {
        val out = ArrayList<SavedPage>()
        db.query(
            "SELECT id,url,title,path,size,time FROM saved ORDER BY time DESC", emptyList()
        ).use {
            while (it.next()) out.add(SavedPage(
                it.long(0), it.str(1) ?: "", it.str(2) ?: "",
                it.str(3) ?: "", it.long(4), it.long(5)))
        }
        return out
    }

    @Synchronized fun deleteSaved(id: Long) {
        db.delete("saved", "id=?", listOf(id.toString()))
    }

    // ---------------- checklist: JSON de elementos (4.17) ----------------
    // Pure functions: los tests JVM las ejercitan sin tocar la BD.

    companion object {
        const val KIND_TEXT = 0
        const val KIND_CHECK = 1

        /** Serializa los elementos a JSON ([{"t":..,"d":true},..]). */
        fun itemsToJson(items: List<CheckItem>): String {
            val arr = JSONArray()
            for (it in items) {
                if (it.t.isBlank()) continue // filas vacías fuera
                arr.put(JSONObject().put("t", it.t).put("d", it.d))
            }
            return arr.toString()
        }

        /** Parsea el JSON de elementos; tolera corrupción (devuelve lo
         *  que se pueda, nunca lanza). */
        fun itemsFromJson(s: String): List<CheckItem> {
            if (s.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(s)
                val out = ArrayList<CheckItem>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    out.add(CheckItem(o.optString("t"), o.optBoolean("d")))
                }
                out
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}
