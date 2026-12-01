package com.turbodl.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 4.19 (rec. 4 del análisis): tests de las utilidades de URL extraídas de
 * BrowserActivity a BrowserUrl.kt. Puros JVM.
 */
class BrowserUrlTest {

    @Test
    fun `hostOf extrae host y pone en minusculas`() {
        // hostOf NO quita www (eso es baseOf): devuelve el host completo
        assertEquals("www.ejemplo.com", BrowserUrl.hostOf("https://WWW.Ejemplo.COM/p?x=1"))
    }

    @Test
    fun `hostOf sin host devuelve vacio`() {
        assertEquals("", BrowserUrl.hostOf("mailto:alguien@ejemplo.com"))
        assertEquals("", BrowserUrl.hostOf("file:///sdcard/p.html"))
    }

    @Test
    fun `hostOf tolera basura sin lanzar`() {
        assertEquals("", BrowserUrl.hostOf("no es una url :::"))
    }

    @Test
    fun `baseOf quita UNA etiqueta si hay subdominio`() {
        assertEquals("ejemplo.com", BrowserUrl.baseOf("www.ejemplo.com"))
        // solo la primera: cdn.img → img.ejemplo.com (igual que la original)
        assertEquals("img.ejemplo.com", BrowserUrl.baseOf("cdn.img.ejemplo.com"))
    }

    @Test
    fun `baseOf con host de dos etiquetas ya es base`() {
        assertEquals("ejemplo.com", BrowserUrl.baseOf("ejemplo.com"))
    }

    @Test
    fun `baseOf de una sola etiqueta devuelve vacio`() {
        assertEquals("", BrowserUrl.baseOf("localhost"))
    }

    @Test
    fun `pathOf conserva el fichero y quita query y fragmento`() {
        assertEquals("/video.mp4",
            BrowserUrl.pathOf("https://a.com/dir/video.mp4?token=1#top"))
    }

    @Test
    fun `pathOf en raiz devuelve barra`() {
        assertEquals("/", BrowserUrl.pathOf("https://a.com/"))
    }

    @Test
    fun `tipoIcono mapea los tipos y tiene icono por defecto`() {
        assertEquals("📜", BrowserUrl.tipoIcono("script"))
        assertEquals("🖼", BrowserUrl.tipoIcono("image"))
        assertEquals("🎨", BrowserUrl.tipoIcono("stylesheet"))
        assertEquals("🎬", BrowserUrl.tipoIcono("media"))
        assertEquals("🌐", BrowserUrl.tipoIcono("document"))
        assertEquals("🔤", BrowserUrl.tipoIcono("font"))
        assertEquals("⚙", BrowserUrl.tipoIcono("xmlhttprequest"))
        assertEquals("⚙", BrowserUrl.tipoIcono(""))
    }
}
