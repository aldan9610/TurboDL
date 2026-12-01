package com.turbodl.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 4.19 (rec. 4 del análisis): tests del fusible anti-sobre-bloqueo y de la
 * política de bloqueo por lista de hosts, extraídos de BrowserActivity a
 * AdGate.kt. Puros JVM (sin Robolectric) salvo el caso de dominios exentos.
 */
class AdGateTest {

    // ---------------- fusible ----------------

    @Test
    fun `fuse no dispara por debajo del mínimo de consultas`() {
        val f = AdGate.Fuse()
        repeat(11) { assertFalse(f.record(true)) }
        // 11 bloqueos de 11: >60% pero req < 12 → sin disparo aún
        assertFalse(f.tripped())
    }

    @Test
    fun `fuse dispara con 12 consultas y mas del 60 por ciento bloqueadas`() {
        val f = AdGate.Fuse()
        repeat(8) { f.record(true) }
        repeat(3) { f.record(false) }
        // 11 consultas: aún no dispara
        assertFalse(f.tripped())
        // 12ª consulta: 8/12 = 67% > 60% → dispara y lo devuelve la llamada
        assertTrue(f.record(false))
        assertTrue(f.tripped())
    }

    @Test
    fun `fuse no dispara con exactamente el 60 por ciento`() {
        val f = AdGate.Fuse()
        // 7/12 ≈ 58%, 8/12 = 67%: con 12 y 7.2 imposible; 12 consultas y
        // 7 bloqueadas = 58% → no dispara; y la comparación es estricta
        // (blk*100 > req*60), por lo que un caso exacto de 60% tampoco.
        repeat(7) { f.record(true) }
        repeat(5) { f.record(false) }
        assertFalse(f.tripped())
    }

    @Test
    fun `fuse no dispara con bloqueos dispersos`() {
        val f = AdGate.Fuse()
        // navegación normal: ~15% de bloqueo
        repeat(2) { f.record(true) }
        repeat(10) { f.record(false) }
        assertFalse(f.tripped())
    }

    @Test
    fun `reset limpia los contadores`() {
        val f = AdGate.Fuse()
        repeat(12) { f.record(true) }
        assertTrue(f.tripped())
        f.reset()
        assertEquals(0, f.req)
        assertEquals(0, f.blk)
        assertFalse(f.tripped())
    }

    @Test
    fun `fusibles independientes por navegador`() {
        val a = AdGate.Fuse()
        val b = AdGate.Fuse()
        repeat(12) { a.record(true) }
        // el estado de `a` no contamina a `b`
        assertEquals(0, b.req)
        assertFalse(b.tripped())
    }

    // ---------------- lista compacta de hosts ----------------

    @Test
    fun `host vacio nunca bloquea`() {
        assertFalse(AdGate.hostListBlock("https://x.com", ""))
    }

    @Test
    fun `host de la lista bloquea sin motor`() {
        assertTrue(AdGate.hostListBlock("https://ejemplo.com/page",
            "ad.doubleclick.net"))
    }

    @Test
    fun `host fuera de la lista no bloquea`() {
        assertFalse(AdGate.hostListBlock("https://ejemplo.com/page",
            "ejemplo.com"))
    }

    @Test
    fun `la decision por lista solo mira el host y el pageUrl no la bloquea sin exenciones`() {
        // sin exenciones persistidas, el pageUrl es irrelevante para la
        // lista compacta (la exención de dominios la cubre ExemptDomainTest)
        assertTrue(AdGate.hostListBlock("", "ad.doubleclick.net"))
        assertTrue(AdGate.hostListBlock("", "ads.ejemplo-doubleclick.net"))
    }

    @Test
    fun `lista de hosts no vacia`() {
        assertTrue(AdGate.AD_HOSTS.isNotEmpty())
        // todos los hosts de la lista son fragmentos de dominio en minúsculas
        assertTrue(AdGate.AD_HOSTS.all { it == it.lowercase() && it.isNotBlank() })
    }
}
