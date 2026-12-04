package com.turbodl.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * F1 (migración KMP): lock de comportamiento de Schemes, ahora en :core:domain
 * (jvmShared). Escrito contra la implementación android.util.Base64 original
 * (verificado en verde con Robolectric en :app antes del movimiento) y válido
 * también para la nueva java.util.Base64 con validación estricta.
 * El encode del test es neutral (java.util.Base64) y solo mide el decode.
 */
class SchemesTest {

    private fun b64(s: String): String = Base64.getEncoder().encodeToString(s.toByteArray(Charsets.UTF_8))

    @Test
    fun thunderDecodificaALaUrlReal() {
        val real = "http://ejemplo.com/pelicula.zip"
        val (url, aviso) = Schemes.decode("thunder://" + b64(real))
        assertEquals(real, url)
        assertEquals("", aviso)
    }

    @Test
    fun qqdlDecodificaALaUrlReal() {
        val real = "ftp://servidor.org/carpeta/fichero.iso"
        val (url, aviso) = Schemes.decode("qqdl://" + b64(real))
        assertEquals(real, url)
        assertEquals("", aviso)
    }

    @Test
    fun flashgetDecodificaUrlYDescartaElNombre() {
        val real = "http://ejemplo.com/a.rar"
        val (url, aviso) = Schemes.decode("flashget://" + b64(real) + "&nombre=a.rar")
        assertEquals(real, url)
        assertEquals("", aviso)
    }

    @Test
    fun ed2kPasaTalCualConAviso() {
        val (url, aviso) = Schemes.decode("ed2k://|file|x.iso|123|ABC|/")
        assertEquals("ed2k://|file|x.iso|123|ABC|/", url)
        assertTrue(aviso.isNotEmpty())
    }

    @Test
    fun urlNormalPasaSinAviso() {
        val (url, aviso) = Schemes.decode("https://ejemplo.com/f.mp4")
        assertEquals("https://ejemplo.com/f.mp4", url)
        assertEquals("", aviso)
    }

    @Test
    fun base64RotoNoLanzaYDevuelveAlgo() {
        // Invariante compatible con ambas implementaciones: la actual
        // (android Base64.DEFAULT es lenient: basura silenciosa) y la de
        // :core:domain (validación estricta: original + aviso).
        val (url, _) = Schemes.decode("thunder://###nada-valido###")
        assertTrue(url.isNotEmpty())
    }
}
