package com.turbodl.db

import com.turbodl.model.Task

/**
 * BD de TurboDL (tareas, historial, credenciales de sesión y bóveda).
 * 5.0 (KMP F2): portada de :app a :core:storage tal cual — misma SQL,
 * mismas firmas y misma semántica de sincronización (@Synchronized); solo
 * cambia la capa de acceso: ContentValues -> Map<String,Any?> y
 * android.database.Cursor -> [Rows], de modo que el mismo código corre
 * sobre el SQLite del framework (Android) y sobre sqlite-jdbc (escritorio).
 * Los esquemas (creación y migraciones v1..v5) viven en [DbSchema].
 */
class Db(val db: DatabaseDriver) {

    private fun cv(t: Task): Map<String, Any?> = mapOf(
        "url" to t.url,
        "kind" to t.kind,
        "name" to t.name,
        "dir" to t.dir,
        "file" to t.fileName,
        "total" to t.total,
        "done" to t.done,
        "state" to t.state,
        "error" to t.error,
        "headers" to t.headersJson,
        "segs" to t.segsJson,
        "extra" to t.extraJson,
        "time" to t.time
    )

    private fun row(c: Rows): Task {
        val t = Task()
        t.id = c.long(0)
        t.url = c.str(1) ?: ""
        t.kind = c.int(2)
        t.name = c.str(3) ?: ""
        t.dir = c.str(4) ?: ""
        t.fileName = c.str(5) ?: ""
        t.total = c.long(6)
        t.done = c.long(7)
        t.state = c.int(8)
        t.error = c.str(9) ?: ""
        t.headersJson = c.str(10) ?: ""
        t.segsJson = c.str(11) ?: ""
        t.extraJson = c.str(12) ?: ""
        t.time = c.long(13)
        return t
    }

    @Synchronized
    fun insert(t: Task): Long {
        t.id = db.insert("tasks", cv(t))
        return t.id
    }

    @Synchronized
    fun update(t: Task) {
        db.update("tasks", cv(t), "id=?", listOf(t.id.toString()))
    }

    @Synchronized
    fun delete(id: Long) {
        db.delete("tasks", "id=?", listOf(id.toString()))
    }

    @Synchronized
    fun all(): ArrayList<Task> {
        val out = ArrayList<Task>()
        db.query("SELECT * FROM tasks ORDER BY id DESC", emptyList()).use {
            while (it.next()) out.add(row(it))
        }
        return out
    }

    @Synchronized
    fun get(id: Long): Task? {
        db.query("SELECT * FROM tasks WHERE id=?", listOf(id.toString())).use {
            return if (it.next()) row(it) else null
        }
    }

    // ---------------- historial de paginas ----------------

    class HistRow(val id: Long, val url: String, val title: String, val time: Long)

    @Synchronized
    fun addHistory(url: String, title: String, user: String = "main") {
        if (url.isEmpty() || url.startsWith("data:")) return
        db.insert(
            "history",
            mapOf(
                "url" to url,
                "title" to title,
                "user" to user,
                "time" to System.currentTimeMillis()
            )
        )
        // capamos a 500 entradas
        db.exec(
            "DELETE FROM history WHERE id NOT IN " +
            "(SELECT id FROM history ORDER BY id DESC LIMIT 500)"
        )
    }

    @Synchronized
    fun history(limit: Int = 200, user: String = "main"): ArrayList<HistRow> {
        val out = ArrayList<HistRow>()
        db.query(
            "SELECT id, url, title, time FROM history WHERE user=? ORDER BY id DESC LIMIT ?",
            listOf(user, limit.toString())
        ).use {
            while (it.next()) {
                out.add(HistRow(it.long(0), it.str(1) ?: "", it.str(2) ?: "", it.long(3)))
            }
        }
        return out
    }

    @Synchronized
    fun deleteHistory(id: Long) {
        db.delete("history", "id=?", listOf(id.toString()))
    }

    @Synchronized
    fun clearHistory(user: String = "main") {
        db.delete("history", "user=?", listOf(user))
    }

    // ---------------- credenciales de inicio de sesion ----------------

    class CredRow(val id: Long, val user: String, val host: String,
                  val username: String, val secret: String, val never: Boolean)

    @Synchronized
    fun saveCred(user: String, host: String, username: String, secretEnc: String) {
        // un par por host: reemplaza si ya existe para el mismo usuario+host
        db.delete("creds", "user=? AND host=?", listOf(user, host))
        db.insert(
            "creds",
            mapOf(
                "user" to user,
                "host" to host,
                "username" to username,
                "secret" to secretEnc,
                "never" to 0,
                "time" to System.currentTimeMillis()
            )
        )
    }

    @Synchronized
    fun creds(user: String): ArrayList<CredRow> {
        val out = ArrayList<CredRow>()
        db.query(
            "SELECT id,user,host,username,secret,never FROM creds WHERE user=? ORDER BY host",
            listOf(user)
        ).use {
            while (it.next()) out.add(CredRow(
                it.long(0), it.str(1) ?: "", it.str(2) ?: "",
                it.str(3) ?: "", it.str(4) ?: "", it.int(5) != 0))
        }
        return out
    }

    @Synchronized
    fun findCred(user: String, host: String): CredRow? {
        db.query(
            "SELECT id,user,host,username,secret,never FROM creds WHERE user=? AND host=? LIMIT 1",
            listOf(user, host)
        ).use {
            if (it.next()) return CredRow(
                it.long(0), it.str(1) ?: "", it.str(2) ?: "",
                it.str(3) ?: "", it.str(4) ?: "", it.int(5) != 0)
        }
        return null
    }

    @Synchronized
    fun deleteCred(id: Long) {
        db.delete("creds", "id=?", listOf(id.toString()))
    }

    /** Borra TODAS las credenciales de un usuario (4.2: usado por
     *  Users.remove para limpiar el sandbox al eliminar usuario). */
    @Synchronized
    fun clearCreds(user: String) {
        db.delete("creds", "user=?", listOf(user))
    }

    /** Número de entradas de historial de un usuario (4.2: visor de
     *  sandbox; no devuelve las filas, solo el conteo para el resumen). */
    @Synchronized
    fun historyCount(user: String): Int {
        db.query("SELECT COUNT(*) FROM history WHERE user=?", listOf(user)).use {
            return if (it.next()) it.int(0) else 0
        }
    }

    /** Número de credenciales guardadas de un usuario (4.2: visor). */
    @Synchronized
    fun credsCount(user: String): Int {
        db.query("SELECT COUNT(*) FROM creds WHERE user=? AND never=0", listOf(user)).use {
            return if (it.next()) it.int(0) else 0
        }
    }

    /** Número de hosts en los que el usuario marcó "nunca preguntar"
     *  (4.2: visor). */
    @Synchronized
    fun neverCount(user: String): Int {
        db.query("SELECT COUNT(*) FROM creds WHERE user=? AND never=1", listOf(user)).use {
            return if (it.next()) it.int(0) else 0
        }
    }

    @Synchronized
    fun setNeverCred(user: String, host: String) {
        val n = db.update(
            "creds",
            mapOf(
                "never" to 1,
                "username" to "",
                "secret" to "",
                "time" to System.currentTimeMillis()
            ),
            "user=? AND host=?", listOf(user, host)
        )
        if (n == 0) {
            db.insert(
                "creds",
                mapOf(
                    "user" to user,
                    "host" to host,
                    "never" to 1,
                    "username" to "",
                    "secret" to "",
                    "time" to System.currentTimeMillis()
                )
            )
        }
    }

    @Synchronized
    fun neverFor(user: String, host: String): Boolean {
        db.query(
            "SELECT never FROM creds WHERE user=? AND host=? LIMIT 1",
            listOf(user, host)
        ).use { if (it.next()) return it.int(0) != 0 }
        return false
    }

    // ---------------- bóveda (4.6) ----------------

    /** Entrada de la bóveda. password/otpkey vienen CIFRADOS con Secrets
     *  desde la BD; la UI los descifra bajo demanda (nunca en la lista).
     *  4.12: grp = id de la carpeta contenedora (0 = raíz). */
    class VaultRow(
        val id: Long, val user: String, val title: String, val username: String,
        val passwordEnc: String, val url: String,
        val otpCfgEnc: String,  // serialización Otp.Cfg.encode(), SIN cifrar (no es secreto)
        val otpKeyEnc: String,  // secret OTP CIFRADO con Secrets
        val notes: String, val time: Long, val grp: Long = 0
    ) {
        /** ¿Tiene OTP configurado (otpcfg y otpkey no vacíos)? */
        fun hasOtp(): Boolean = otpCfgEnc.isNotBlank() && otpKeyEnc.isNotBlank()
    }

    /** Carpeta de la bóveda (4.12): grupos anidados estilo KeePassXC.
     *  parent = id de la carpeta contenedora (0 = raíz). */
    class VaultGroup(
        val id: Long, val user: String, val name: String,
        val parent: Long, val time: Long
    )

    /** Inserta o reemplaza una entrada de la bóveda. Si id==0 inserta;
     *  si id>0 actualiza. Los campos password y otpKey ya deben venir
     *  CIFrados con [com.turbodl.util.Secrets.encrypt].
     *  4.12: grp = carpeta destino (0 = raíz). */
    @Synchronized
    fun saveVault(id: Long, user: String, title: String, username: String,
                  passwordEnc: String, url: String,
                  otpCfgEnc: String, otpKeyEnc: String, notes: String,
                  grp: Long = 0): Long {
        val v: Map<String, Any?> =
            if (id > 0) mapOf(
                "id" to id,
                "user" to user, "title" to title, "username" to username,
                "password" to passwordEnc, "url" to url,
                "otpcfg" to otpCfgEnc, "otpkey" to otpKeyEnc,
                "notes" to notes, "time" to System.currentTimeMillis(),
                "grp" to grp
            ) else mapOf(
                "user" to user, "title" to title, "username" to username,
                "password" to passwordEnc, "url" to url,
                "otpcfg" to otpCfgEnc, "otpkey" to otpKeyEnc,
                "notes" to notes, "time" to System.currentTimeMillis(),
                "grp" to grp
            )
        return if (id > 0) {
            db.update("vault", v, "id=?", listOf(id.toString()))
            id
        } else {
            db.insert("vault", v)
        }
    }

    private fun vaultRowOf(c: Rows): VaultRow = VaultRow(
        c.long(0), c.str(1) ?: "", c.str(2) ?: "",
        c.str(3) ?: "", c.str(4) ?: "", c.str(5) ?: "",
        c.str(6) ?: "", c.str(7) ?: "", c.str(8) ?: "",
        c.long(9), try { c.long(10) } catch (e: Exception) { 0L }
    )

    private val VAULT_COLS =
        "id,user,title,username,password,url,otpcfg,otpkey,notes,time,grp"

    /** Entradas de una carpeta del usuario, ordenadas por título.
     *  grp = 0 para la raíz. */
    @Synchronized
    fun vaultAll(user: String, grp: Long = 0): ArrayList<VaultRow> {
        val out = ArrayList<VaultRow>()
        db.query(
            "SELECT $VAULT_COLS FROM vault WHERE user=? AND grp=? " +
            "ORDER BY title COLLATE NOCASE",
            listOf(user, grp.toString())
        ).use { while (it.next()) out.add(vaultRowOf(it)) }
        return out
    }

    /** Búsqueda en TODAS las carpetas (título, usuario, url o notas). */
    @Synchronized
    fun vaultSearch(user: String, q: String): ArrayList<VaultRow> {
        val out = ArrayList<VaultRow>()
        val like = "%${q.replace("%", "").replace("_", "")}%"
        db.query(
            "SELECT $VAULT_COLS FROM vault WHERE user=? AND (" +
            "title LIKE ? OR username LIKE ? OR url LIKE ? OR notes LIKE ?) " +
            "ORDER BY title COLLATE NOCASE",
            listOf(user, like, like, like, like)
        ).use { while (it.next()) out.add(vaultRowOf(it)) }
        return out
    }

    /** Una entrada por id. */
    @Synchronized
    fun vaultGet(id: Long): VaultRow? {
        db.query(
            "SELECT $VAULT_COLS FROM vault WHERE id=? LIMIT 1",
            listOf(id.toString())
        ).use { if (it.next()) return vaultRowOf(it) }
        return null
    }

    /** Mueve una entrada a otra carpeta (0 = raíz). */
    @Synchronized
    fun vaultMove(id: Long, grp: Long) {
        db.update(
            "vault",
            mapOf("grp" to grp, "time" to System.currentTimeMillis()),
            "id=?", listOf(id.toString())
        )
    }

    @Synchronized
    fun deleteVault(id: Long) {
        db.delete("vault", "id=?", listOf(id.toString()))
    }

    @Synchronized
    fun vaultCount(user: String): Int {
        db.query("SELECT COUNT(*) FROM vault WHERE user=?", listOf(user)).use {
            if (it.next()) return it.int(0)
        }
        return 0
    }

    // ---------------- carpetas de la bóveda (4.12) ----------------

    /** Todas las carpetas del usuario (el árbol lo construye la UI). */
    @Synchronized
    fun vaultGroups(user: String): ArrayList<VaultGroup> {
        val out = ArrayList<VaultGroup>()
        db.query(
            "SELECT id,user,name,parent,time FROM vault_grp WHERE user=? " +
            "ORDER BY name COLLATE NOCASE", listOf(user)
        ).use {
            while (it.next()) out.add(VaultGroup(
                it.long(0), it.str(1) ?: "", it.str(2) ?: "",
                it.long(3), it.long(4)))
        }
        return out
    }

    /** Una carpeta por id. */
    @Synchronized
    fun vaultGroupGet(id: Long): VaultGroup? {
        db.query(
            "SELECT id,user,name,parent,time FROM vault_grp WHERE id=? LIMIT 1",
            listOf(id.toString())
        ).use {
            if (it.next()) return VaultGroup(
                it.long(0), it.str(1) ?: "", it.str(2) ?: "",
                it.long(3), it.long(4))
        }
        return null
    }

    /** Inserta o renombra una carpeta. Si id==0 inserta con el padre dado;
     *  si id>0 actualiza nombre (y padre, para "mover carpeta"). */
    @Synchronized
    fun saveVaultGroup(id: Long, user: String, name: String, parent: Long): Long {
        val v: Map<String, Any?> =
            if (id > 0) mapOf(
                "id" to id,
                "user" to user, "name" to name,
                "parent" to parent, "time" to System.currentTimeMillis()
            ) else mapOf(
                "user" to user, "name" to name,
                "parent" to parent, "time" to System.currentTimeMillis()
            )
        return if (id > 0) {
            db.update("vault_grp", v, "id=?", listOf(id.toString()))
            id
        } else db.insert("vault_grp", v)
    }

    /**
     * Elimina una carpeta: las subcarpetas pasan al padre de la eliminada
     * y las entradas también (nada se pierde — el usuario confirmó antes).
     * Es la política segura estilo KeePassXC al borrar un grupo.
     */
    @Synchronized
    fun deleteVaultGroup(id: Long) {
        val g = vaultGroupGet(id) ?: return
        val parent = g.parent
        // subcarpetas → al padre
        db.update("vault_grp", mapOf("parent" to parent), "parent=?", listOf(id.toString()))
        // entradas → al padre
        db.update("vault", mapOf("grp" to parent), "grp=?", listOf(id.toString()))
        db.delete("vault_grp", "id=?", listOf(id.toString()))
    }

    /** Cuenta de entradas por carpeta (una consulta para pintar la lista). */
    @Synchronized
    fun vaultCountByGroup(user: String): HashMap<Long, Int> {
        val out = HashMap<Long, Int>()
        db.query(
            "SELECT grp, COUNT(*) FROM vault WHERE user=? GROUP BY grp",
            listOf(user)
        ).use {
            while (it.next()) out[it.long(0)] = it.int(1)
        }
        return out
    }

    /** Cuenta de subcarpetas por carpeta (para pintar la lista). */
    @Synchronized
    fun vaultSubCount(user: String): HashMap<Long, Int> {
        val out = HashMap<Long, Int>()
        db.query(
            "SELECT parent, COUNT(*) FROM vault_grp WHERE user=? GROUP BY parent",
            listOf(user)
        ).use {
            while (it.next()) out[it.long(0)] = it.int(1)
        }
        return out
    }

    /** Borra TODAS las entradas y carpetas de la bóveda de un usuario
     *  (4.12: usado por Users.remove para limpiar el sandbox). */
    @Synchronized
    fun clearVault(user: String) {
        db.delete("vault", "user=?", listOf(user))
        db.delete("vault_grp", "user=?", listOf(user))
    }

    /** Incrementa el contador HOTP de una entrada y devuelve el nuevo
     *  valor. Solo aplica a HOTP; el guardado del nuevo contador lo hace
     *  la UI reescribiendo otpcfg con [com.turbodl.util.Otp.Cfg.encode]. */
    @Synchronized
    fun vaultNextCounter(id: Long): Long {
        val row = vaultGet(id) ?: return 0L
        val cfg = com.turbodl.util.Otp.Cfg.parse(row.otpCfgEnc) ?: return 0L
        val nc = cfg.counter + 1
        val ncfg = cfg.copy(counter = nc)
        db.update(
            "vault", mapOf("otpcfg" to ncfg.encode()), "id=?", listOf(id.toString())
        )
        return nc
    }
}
