package com.turbodl.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 5.2 (F0): tests del modelo puro del navegador de escritorio — decisiones
 * de navegación, omnibox, historial, descargas y sesión. Todo en JVM puro.
 */
class BrowserModelTest {

    private val m = BrowserModel()

    // ---------------- pestañas ----------------

    @Test
    fun nuevaPestanaQuedaComoActualYPersisteUid() {
        val t1 = m.newTab("https://ejemplo.com/")
        val t2 = m.newTab()
        assertEquals(0, m.tabs.indexOf(t1))
        assertEquals(1, m.tabs.indexOf(t2))
        assertEquals(t2, m.tab())
        assertTrue(t2.uid > t1.uid)   // uid monotónico para el futuro
    }

    @Test
    fun cerrarUltimaPestanaDejaVacioSinCurrent() {
        m.newTab("https://a.example/")
        m.closeTab(0)
        assertNull(m.tab())
        assertEquals(-1, m.current)
    }

    @Test
    fun cerrarPestanaIntermediaAjustaIndice() {
        m.newTab("a"); m.newTab("b"); m.newTab("c")
        m.current = 2
        m.closeTab(1)                       // queda [a, c], current apuntaba a 2
        assertEquals(1, m.current)          // ahora "c"
        assertEquals("c", m.tab()?.url)
    }

    @Test
    fun cerrarActualNoUltimaRetrocedeUna() {
        m.newTab("a"); m.newTab("b"); m.newTab("c")
        m.closeTab(2)
        assertEquals(1, m.current)
    }

    // ---------------- historial ----------------

    @Test
    fun historialAtrasYAdelante() {
        val t = m.newTab()
        m.pushHistory(t, "https://uno.example/")
        m.pushHistory(t, "https://dos.example/")
        m.pushHistory(t, "https://tres.example/")
        assertEquals(3, t.history.size)
        assertEquals(2, t.histIdx)
        assertTrue(m.canBack(t)); assertFalse(m.canForward(t))
        assertEquals("https://dos.example/", m.backTarget(t))
        // simular "atrás" hasta el principio
        t.histIdx = 0
        assertFalse(m.canBack(t)); assertTrue(m.canForward(t))
        // desde el principio, "adelante" apunta a la segunda página
        assertEquals("https://dos.example/", m.forwardTarget(t))
    }

    @Test
    fun historialSeRecortaAlNavegarDesdePosicionAntigua() {
        val t = m.newTab()
        m.pushHistory(t, "a"); m.pushHistory(t, "b"); m.pushHistory(t, "c")
        t.histIdx = 0                              // volvimos atrás hasta el principio
        m.pushHistory(t, "d")                      // nueva rama sustituye b y c
        assertEquals(listOf("a", "d"), t.history)
        assertEquals(1, t.histIdx)                 // puntero sobre la nueva rama
        assertFalse(m.canBack(t) == false && t.histIdx != 1)
        // el "adelante" ya no existe: la rama antigua se fue
        assertFalse(m.canForward(t))
    }

    @Test
    fun duplicadaConsecutivaNoSeDuplicaEnHistorial() {
        val t = m.newTab()
        m.pushHistory(t, "x"); m.pushHistory(t, "x")
        assertEquals(1, t.history.size)
    }

    // ---------------- decisiones de navegación ----------------

    @Test
    fun magnetVaATorrentYSeDisparaAlCerrar() {
        assertEquals(BrowserModel.Decision.TORRENT,
            m.interceptNav("magnet:?xt=urn:btih:abc"))
        assertEquals(BrowserModel.Decision.QUEUE, m.interceptNav("thunder://QUFB"))
        assertEquals(BrowserModel.Decision.QUEUE, m.interceptNav("qqdl://xxx"))
        assertEquals(BrowserModel.Decision.QUEUE, m.interceptNav("flashget://xxx"))
        assertEquals(BrowserModel.Decision.NAVIGATE, m.interceptNav("https://ejemplo.com/fichero.zip"))
        assertEquals(BrowserModel.Decision.NAVIGATE, m.interceptNav("ftp://servidor/datos.bin"))
    }

    // ---------------- omnibox ----------------

    @Test
    fun omniboxDominioNavegaConHttps() {
        assertEquals("https://ejemplo.com", m.omniboxToUrl("ejemplo.com"))
        assertEquals("https://mi.sitio.org/pagina?q=1", m.omniboxToUrl("mi.sitio.org/pagina?q=1"))
    }

    @Test
    fun omniboxConEsquemaPasaTalCual() {
        assertEquals("https://ya.tiene.esquema/", m.omniboxToUrl("https://ya.tiene.esquema/"))
        assertEquals("magnet:?xt=urn:btih:x", m.omniboxToUrl("magnet:?xt=urn:btih:x"))
        assertEquals("about:blank", m.omniboxToUrl("about:blank"))
    }

    @Test
    fun omniboxLocalhostEIpSonUrl() {
        assertEquals("http://localhost:8080/app", m.omniboxToUrl("localhost:8080/app"))
        assertEquals("http://192.168.1.10:9000", m.omniboxToUrl("192.168.1.10:9000"))
    }

    @Test
    fun omniboxTextoVaAlBuscador() {
        val r = m.omniboxToUrl("hola mundo")
        assertTrue(r.startsWith("https://duckduckgo.com/html/?q="))
        assertTrue(r.endsWith("hola%20mundo"))
        assertEquals("https://duckduckgo.com/html/?q=git%20hub",
            m.omniboxToUrl("git hub"))
    }

    @Test
    fun omniboxVacioQuedaVacio() {
        assertEquals("", m.omniboxToUrl("   "))
    }

    // ---------------- descargas ----------------

    @Test
    fun ofertaDeDescargaProponeNombreDesdeUrl() {
        val o = m.offerFor(
            "https://cdn.ejemplo.com/ficheros/video.mkv?token=123", "", "", -1)
        assertEquals("video.mkv", o.suggestedName)
        assertEquals(-1L, o.contentLength)
        // nombre explícito de CEF manda
        val o2 = m.offerFor("https://x/e/a.mp4", "", "informe-final.mp4", 42)
        assertEquals("informe-final.mp4", o2.suggestedName)
        assertEquals(42L, o2.contentLength)
    }

    @Test
    fun streamsIdentificadosParaElSelectorDeCalidad() {
        assertTrue(m.isStream("https://v.ejemplo/hls/master.m3u8?tok=1"))
        assertTrue(m.isStream("https://v.ejemplo/mpd/manifest.mpd"))
        assertTrue(m.isStream("https://v.ejemplo/api/manifest/dash/99"))
        assertFalse(m.isStream("https://v.ejemplo/video.mp4"))
        assertFalse(m.isStream("https://v.ejemplo/pagina.html"))
    }

    // ---------------- seguridad ----------------

    @Test
    fun candadoSoloEnHttps() {
        assertTrue(m.isSecure("https://seguro.example/"))
        assertFalse(m.isSecure("http://inseguro.example/"))
        assertFalse(m.isSecure("about:blank"))
    }

    // ---------------- snapshot de sesión ----------------

    @Test
    fun snapshotSerializaPestanasYEscapa() {
        m.newTab("https://uno.example/")
        m.newTab("")                        // pestaña vacía (nueva pestaña)
        val snap = m.snapshot()
        assertTrue(snap.startsWith("[") && snap.endsWith("]"))
        assertTrue(snap.contains("\"url\":\"https://uno.example/\""))
        // escapado de comillas y backslash
        val t = m.newTab("https://raro.example/\"x\"\\y")
        m.pushHistory(t, t.url)
        val snap2 = m.snapshot()
        assertFalse(snap2.contains("\"url\":\"https://raro.example/\"x\""))
        assertTrue(snap2.contains("\\\"x\\\""))
    }
}
