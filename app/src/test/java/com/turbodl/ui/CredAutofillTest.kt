package com.turbodl.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 4.19 (rec. 4 del análisis): tests del JS de autorrelleno de credenciales
 * extraído de BrowserActivity a CredAutofill.kt. Puros JVM: verifican la
 * ESTRUCTURA del script (no lo evalúan — eso lo cubre SmokeTest en device).
 */
class CredAutofillTest {

    @Test
    fun `el script busca formularios con campo password`() {
        val js = CredAutofill.fillJs("u", "p")
        assertTrue(js.contains("querySelectorAll('form')"))
        assertTrue(js.contains("input[type=password]"))
    }

    @Test
    fun `el script dispara eventos input y change con bubbles`() {
        val js = CredAutofill.fillJs("u", "p")
        assertTrue(js.contains("new Event('input',{bubbles:true})"))
        assertTrue(js.contains("new Event('change',{bubbles:true})"))
    }

    @Test
    fun `credenciales con comillas se escapan como JSON`() {
        val js = CredAutofill.fillJs("us\"er", "pa'ss\\x")
        // JSONObject.quote produce escapes JSON: el script no debe romperse
        // con la comilla/contrabarra del usuario
        assertTrue(js.contains("us\\\"er"))
        assertTrue(js.contains("pa'ss\\\\x"))
        assertTrue(!js.contains("pa'ss\\x;")) // el literal crudo no aparece suelto
    }

    @Test
    fun `credenciales vacias producen script valido`() {
        val js = CredAutofill.fillJs("", "")
        assertTrue(js.contains("var U=\"\", P=\"\";"))
        // el guard try/catch envuelve todo el cuerpo
        assertTrue(js.startsWith("(function(){try{"))
        assertTrue(js.endsWith("}catch(e){}})();"))
    }

    @Test
    fun `buscadores de usuario cubren name e id comunes`() {
        val js = CredAutofill.fillJs("u", "p")
        assertTrue(js.contains("input[name*=user i]"))
        assertTrue(js.contains("input[name*=mail i]"))
        assertTrue(js.contains("input[name*=login i]"))
        assertTrue(js.contains("input[id*=user i]"))
    }
}
