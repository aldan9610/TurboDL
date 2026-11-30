package com.turbodl.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests del registro de fallos (4.19): la nueva CrashLogActivity exporta
 * TXT/JSON/CSV y muestra entradas estructuradas, así que parseo,
 * serialización JSON y CSV se blindan aquí. Son funciones puras sobre
 * String: no necesitan Robolectric ni contexto Android.
 *
 * El formato real lo escribe CrashLog.append():
 * "== 2026-11-29 11:16:54 · TurboDL 4.17 · Android 11 · BLU C5L Max\n"
 * "hilo: main\n<stacktrace>\n"
 */
class CrashLogTest {

    private val registro = """
        == 2026-11-28 09:12:00 · TurboDL 4.17 · Android 11 · BLU C5L Max
        hilo: main
        java.lang.RuntimeException: fallo uno
        	at com.turbodl.ui.NotesActivity.barBtn(Unknown Source:61)
        	at android.app.ActivityThread.performLaunchActivity(ActivityThread.java:3502)

        == 2026-11-29 11:16:54 · TurboDL 4.18 · Android 13 · Xiaomi 2231111FG
        hilo: main
        java.lang.NullPointerException: intento con null
        	at com.turbodl.engine.Engine.descarga(Engine.kt:123)
    """.trimIndent()

    // -------------------- parseo --------------------

    @Test
    fun `parse separa las dos entradas con sus cabeceras`() {
        val e = CrashLog.parse(registro)
        assertEquals(2, e.size)
        assertEquals("2026-11-28 09:12:00", e[0].fecha)
        assertEquals("TurboDL 4.17", e[0].app)
        assertEquals("11", e[0].androidV)
        assertEquals("BLU C5L Max", e[0].dispositivo)
        assertEquals("main", e[0].hilo)
        assertEquals("2026-11-29 11:16:54", e[1].fecha)
        assertEquals("TurboDL 4.18", e[1].app)
        assertEquals("13", e[1].androidV)
        assertEquals("Xiaomi 2231111FG", e[1].dispositivo)
    }

    @Test
    fun `parse conserva el stacktrace completo`() {
        val e = CrashLog.parse(registro)
        assertTrue(e[0].stack.contains("RuntimeException: fallo uno"))
        assertTrue(e[0].stack.contains("performLaunchActivity"))
        assertTrue(e[1].stack.contains("NullPointerException"))
    }

    @Test
    fun `resumen saca la linea de la excepcion`() {
        val e = CrashLog.parse(registro)
        assertEquals("java.lang.RuntimeException: fallo uno", e[0].resumen)
        assertEquals("java.lang.NullPointerException: intento con null", e[1].resumen)
    }

    @Test
    fun `parse ignora basura antes del primer bloque (corte del cap de 300KB)`() {
        val truncado = "ActivityThread.java:3472)\n" + registro
        val e = CrashLog.parse(truncado)
        assertEquals("el bloque incompleto no cuenta como entrada", 2, e.size)
        assertEquals("2026-11-28 09:12:00", e[0].fecha)
    }

    @Test
    fun `parse de texto vacio o sin marcas devuelve lista vacia`() {
        assertTrue(CrashLog.parse("").isEmpty())
        assertTrue(CrashLog.parse("no hay ningun fallo aqui").isEmpty())
    }

    @Test
    fun `parse tolera cabecera incompleta`() {
        val e = CrashLog.parse("== fecha rota\nhilo: x\nstack\n")
        assertEquals(1, e.size)
        assertEquals("fecha rota", e[0].fecha)
        assertEquals("", e[0].app)
        assertEquals("x", e[0].hilo)
    }

    // -------------------- JSON --------------------

    @Test
    fun `json serializa las entradas con todas las claves`() {
        val j = CrashLog.toJson(CrashLog.parse(registro))
        assertTrue(j.startsWith("[") && j.endsWith("]"))
        assertTrue(j.contains("\"fecha\":\"2026-11-28 09:12:00\""))
        assertTrue(j.contains("\"app\":\"TurboDL 4.18\""))
        assertTrue(j.contains("\"android\":\"13\""))
        assertTrue(j.contains("\"dispositivo\":\"Xiaomi 2231111FG\""))
        assertTrue(j.contains("\"hilo\":\"main\""))
        // el stack va escapado dentro del string JSON
        assertTrue(j.contains("\"java.lang.RuntimeException: fallo uno\\n"))
    }

    @Test
    fun `json escapa comillas barras y saltos de linea`() {
        val e = CrashLog.Entry("f", "a", "1", "d", "h",
            "linea \"con comillas\" y \\ barra\nsalto")
        val j = CrashLog.toJson(listOf(e))
        assertTrue(j.contains("linea \\\"con comillas\\\" y \\\\ barra\\nsalto"))
    }

    @Test
    fun `json de lista vacia es un array vacio`() {
        assertEquals("[]", CrashLog.toJson(emptyList()))
    }

    // -------------------- CSV --------------------

    @Test
    fun `csv con cabecera y campos entrecomillados`() {
        val c = CrashLog.toCsv(CrashLog.parse(registro))
        val lineas = c.split("\r\n")
        assertEquals("fecha,app,android,dispositivo,hilo,resumen", lineas[0])
        assertTrue(lineas[1].startsWith("\"2026-11-28 09:12:00\",\"TurboDL 4.17\""))
        assertTrue(lineas[1].contains("\"java.lang.RuntimeException: fallo uno\""))
    }

    @Test
    fun `csv duplica las comillas internas segun RFC 4180`() {
        val e = CrashLog.Entry("f", "a", "1",
            "Equipo \"pro\" de Ana", "h", "r")
        val c = CrashLog.toCsv(listOf(e))
        assertTrue(c.contains("\"Equipo \"\"pro\"\" de Ana\""))
    }

    @Test
    fun `csv de lista vacia conserva solo la cabecera`() {
        assertEquals("fecha,app,android,dispositivo,hilo,resumen\r\n",
            CrashLog.toCsv(emptyList()))
    }
}
