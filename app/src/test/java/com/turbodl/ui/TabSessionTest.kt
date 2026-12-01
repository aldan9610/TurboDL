package com.turbodl.ui

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 4.19 (rec. 4 del análisis): tests de la serialización de pestañas
 * extraída de BrowserActivity a TabSession.kt. Usa SharedPreferences reales
 * (Robolectric) para fijar el contrato exacto con lo que persiste la app.
 */
@RunWith(RobolectricTestRunner::class)
class TabSessionTest {

    private fun prefs() = ApplicationProvider.getApplicationContext<android.content.Context>()
        .getSharedPreferences("tabsession-test", android.content.Context.MODE_PRIVATE)

    @Test
    fun `roundtrip guarda y recupera pestañas e índice`() {
        val sp = prefs()
        val tabs = listOf(
            TabSession.Snap("https://a.com", "A", true),
            TabSession.Snap("https://b.com/principal", "B", false))
        assertTrue(TabSession.save(sp, tabs, 1))
        val (loaded, cur) = TabSession.load(sp)
        assertEquals(2, loaded.size)
        assertEquals("https://a.com", loaded[0].url)
        assertEquals("A", loaded[0].title)
        assertEquals(true, loaded[0].showHome)
        assertEquals("https://b.com/principal", loaded[1].url)
        assertEquals(false, loaded[1].showHome)
        assertEquals(1, cur)
    }

    @Test
    fun `índice fuera de rango se recorta al guardar`() {
        val sp = prefs()
        TabSession.save(sp, listOf(TabSession.Snap("https://a.com", "A", true)), 7)
        assertEquals(0, TabSession.load(sp).second)
    }

    @Test
    fun `índice negativo se recorta al guardar`() {
        val sp = prefs()
        TabSession.save(sp, listOf(
            TabSession.Snap("https://a.com", "A", true),
            TabSession.Snap("https://b.com", "B", true)), -3)
        assertEquals(0, TabSession.load(sp).second)
    }

    @Test
    fun `JSON corrupto se tolera devolviendo lista vacía`() {
        val sp = prefs()
        sp.edit().putString(TabSession.KEY_TABS, "{esto no es json").apply()
        val (loaded, cur) = TabSession.load(sp)
        assertTrue(loaded.isEmpty())
        assertEquals(0, cur)
    }

    @Test
    fun `claves ausentes devuelven lista vacía e índice 0`() {
        val (loaded, cur) = TabSession.load(prefs())
        assertTrue(loaded.isEmpty())
        assertEquals(0, cur)
    }

    @Test
    fun `showHome por defecto es true si falta la clave h`() {
        val sp = prefs()
        sp.edit().putString(TabSession.KEY_TABS,
            """[{"u":"https://a.com","t":"A"}]""").apply()
        val (loaded, _) = TabSession.load(sp)
        assertEquals(1, loaded.size)
        assertTrue(loaded[0].showHome)
    }

    @Test
    fun `entradas que no son objeto se saltan sin romper la lista`() {
        val sp = prefs()
        sp.edit().putString(TabSession.KEY_TABS,
            """["basura",{"u":"https://a.com","t":"A","h":false}]""").apply()
        val (loaded, cur) = TabSession.load(sp)
        assertEquals(1, loaded.size)
        assertEquals("https://a.com", loaded[0].url)
        assertFalse(loaded[0].showHome)
        assertEquals(0, cur)
    }
}
