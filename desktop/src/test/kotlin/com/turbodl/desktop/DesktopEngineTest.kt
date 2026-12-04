package com.turbodl.desktop

import com.sun.net.httpserver.HttpServer
import com.turbodl.model.St
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files

/**
 * F5 (KMP): prueba end-to-end del motor de escritorio — el MISMO
 * descargador compartido (HttpDownloader de :core:transfer) contra un
 * servidor HTTP local en el puerto que sea. Valida: sondeo, descarga a
 * disco, persistencia en SQLite (JDBC) y estado final.
 */
class DesktopEngineTest {

    @Test
    fun descargaHttpCompletaLaTareaYPersiste() {
        val payload = ByteArray(64 * 1024) { (it % 251).toByte() }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/f.dat") { ex ->
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val dataDir = Files.createTempDirectory("tdl-desktop-test").toFile()
            val engine = DesktopEngine(dataDir)
            engine.start()
            val t = engine.add("http://127.0.0.1:${server.address.port}/f.dat")

            val fin = System.currentTimeMillis() + 20_000
            while (t.state != St.DONE && t.state != St.ERROR && System.currentTimeMillis() < fin) {
                Thread.sleep(100)
            }
            engine.shutdown()

            assertEquals(St.DONE, t.state)
            assertEquals(payload.size.toLong(), t.total)
            val f = File(t.dir, t.fileName)
            assertTrue("el archivo de salida existe", f.isFile)
            assertArrayEquals(payload, f.readBytes())

            // persistencia: releer de SQLite vía JDBC
            val re = DesktopEngine(dataDir)
            re.start()
            val guardada = re.db.get(t.id)
            assertTrue(guardada != null && guardada.state == St.DONE)
            re.shutdown()
        } finally {
            server.stop(0)
        }
    }
}
