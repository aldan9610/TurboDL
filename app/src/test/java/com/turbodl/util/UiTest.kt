package com.turbodl.util

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/**
 * Tests del paquete de helpers de interfaz (4.18).
 *
 * Tras el crash Resources$NotFoundException #0x103029a en NotesActivity
 * (BLU C5L Max, Android 11 — Ui.borderless resolvía borderlessButtonStyle
 * y getDrawable() con el ID de ESTILO privado resultante, ausente en la
 * ROM), los drawables de feedback (botones planos y filas) se construyen
 * en código con la paleta td* y tocan CERO recursos del framework.
 *
 * Estos tests fijan el contrato: siempre un drawable no nulo con estado
 * pulsado, y la paleta td* resuelta contra el tema del manifest
 * (AppTheme), no el fallback de emergencia de Ui.c.
 */
@RunWith(RobolectricTestRunner::class)
class UiTest {

    @Test
    fun `borderless devuelve StateListDrawable sin tocar recursos del framework`() {
        val act = Robolectric.setupActivity(Activity::class.java)
        val d = Ui.borderless(act)
        assertNotNull("borderless nunca debe ser nulo", d)
        assertTrue("debe ser StateListDrawable (feedback al pulsar)",
            d is android.graphics.drawable.StateListDrawable)
    }

    @Test
    fun `listSelector devuelve drawable no nulo y también es StateListDrawable`() {
        val act = Robolectric.setupActivity(Activity::class.java)
        val d = Ui.listSelector(act)
        assertNotNull("listSelector nunca debe ser nulo", d)
        assertTrue(d is android.graphics.drawable.StateListDrawable)
    }

    @Test
    fun `los helpers td resuelven el color del tema activo y no el fallback`() {
        val act = Robolectric.setupActivity(Activity::class.java)
        // El tema del manifest (AppTheme) define td*; si Ui.c no lo
        // resolviera devolvería el magenta de emergencia 0xFF00FF00.
        val emergencia = 0xFF00FF00.toInt()
        assertNotEquals("tdSoft no resuelto (cayó al fallback)", emergencia, Ui.soft(act))
        assertNotEquals("tdCard no resuelto (cayó al fallback)", emergencia, Ui.card(act))
        assertNotEquals("tdText no resuelto (cayó al fallback)", emergencia, Ui.text(act))
        // Y el valor concreto coincide con la paleta clara de themes.xml:
        assertEquals(0xFFE3F2FD.toInt(), Ui.soft(act))
    }
}
