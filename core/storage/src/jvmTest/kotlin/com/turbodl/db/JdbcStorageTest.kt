package com.turbodl.db

import com.turbodl.model.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 5.0 (KMP F2): prueba de que Db y NotesDb —el MISMO código compartido que
 * usa Android con el framework SQLite— funcionan sobre SQLite real
 * (sqlite-jdbc, en memoria). Es la validación temprana del escritorio F5.
 */
class JdbcStorageTest {

    @Test
    fun taskCrudRoundtripSobreJdbc() {
        val db = Db(JdbcDatabase(":memory:", DbSchema))
        val t = Task()
        t.url = "https://ejemplo.com/f.zip"
        t.name = "f.zip"
        t.dir = "/tmp"
        t.fileName = "f.zip"
        t.total = 100
        t.done = 30
        t.state = com.turbodl.model.St.RUNNING
        t.putExtra("q", "720p")
        val id = db.insert(t)
        assertTrue(id > 0)

        val r = db.get(id)!!
        assertEquals("https://ejemplo.com/f.zip", r.url)
        assertEquals("/tmp", r.dir)
        assertEquals(com.turbodl.model.St.RUNNING, r.state)
        assertEquals(100, r.total)
        assertEquals(30, r.done)
        assertEquals("720p", r.quality())

        r.done = 80
        db.update(r)
        assertEquals(80, db.get(id)!!.done)

        assertEquals(1, db.all().size)
        db.delete(id)
        assertNull(db.get(id))
        assertTrue(db.all().isEmpty())
    }

    @Test
    fun vaultYCarpetasSobreJdbc() {
        val db = Db(JdbcDatabase(":memory:", DbSchema))
        val id = db.saveVault(0, "main", "GitHub", "usuario",
            "cifrado", "https://github.com", "totp|SHA1|6|30|0|0",
            "cifrado2", "notas", grp = 0)
        assertTrue(id > 0)
        val e = db.vaultAll("main").single()
        assertEquals("GitHub", e.title)
        assertEquals("totp|SHA1|6|30|0|0", e.otpCfgEnc)
        assertTrue(e.hasOtp())

        val g = db.saveVaultGroup(0, "main", "Trabajo", 0)
        db.vaultMove(id, g)
        assertTrue(db.vaultAll("main", g).any { it.id == id })
        assertTrue(db.vaultAll("main", 0).isEmpty())

        // política KeePassXC: borrar carpeta re-parenta entradas y subcarpetas
        val g2 = db.saveVaultGroup(0, "main", "Sub", g)
        db.deleteVaultGroup(g)
        assertEquals(0L, db.vaultGroupGet(g2)!!.parent)
        assertEquals(0L, db.vaultGet(id)!!.grp)
    }

    @Test
    fun notasChecklistYSavedSobreJdbc() {
        val ndb = NotesDb(JdbcDatabase(":memory:", NotesSchema))
        val id = ndb.addNoteFull("Lista", "", url = "", color = 2,
            kind = NotesDb.KIND_CHECK,
            items = NotesDb.itemsToJson(listOf(NotesDb.CheckItem("a", true), NotesDb.CheckItem("b", false))))
        val n = ndb.getNote(id)!!
        assertEquals(NotesDb.KIND_CHECK, n.kind)
        assertEquals(2, n.color)
        assertEquals(listOf(NotesDb.CheckItem("a", true), NotesDb.CheckItem("b", false)), n.checkItems())
        assertEquals(1 to 2, n.checkProgress())

        ndb.softDelete(id)
        assertEquals(1, ndb.trashed().size)
        ndb.restore(id)
        assertEquals(1, ndb.visible().size)

        val sid = ndb.addSaved("https://x.com", "X", "/ruta", 1234)
        assertEquals(1, ndb.saved().size)
        assertEquals(1234L, ndb.saved().first().size)
        ndb.deleteSaved(sid)
        assertTrue(ndb.saved().isEmpty())
    }

    @Test
    fun migracionesYHistorialSobreJdbc() {
        val db = Db(JdbcDatabase(":memory:", DbSchema))
        // historial con cap de 500 (el DELETE con subquery funciona igual en JDBC)
        for (i in 1..520) db.addHistory("https://x.com/$i", "t$i")
        assertEquals(500, db.historyCount("main"))
        assertEquals(500, db.history().size)
        db.clearHistory()
        assertEquals(0, db.historyCount("main"))

        // credenciales de sesión y neverFor
        db.saveCred("main", "s.com", "usu", "cifrado")
        assertTrue(db.findCred("main", "s.com")!!.never.not())
        db.setNeverCred("main", "s.com")
        assertTrue(db.neverFor("main", "s.com"))
        assertEquals(0, db.credsCount("main")) // never=1 no cuenta
        assertEquals(1, db.neverCount("main"))
    }
}
