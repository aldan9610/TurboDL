package com.turbodl.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests del login de Google en el navegador interno (5.1): GoogleAuth
 * decide en qué hosts aplica el shim y con qué reglas de origen se
 * inyecta, y el shim debe ocultar las huellas que comprueba Google.
 * Son funciones puras sobre String: no necesitan Robolectric ni
 * contexto Android.
 */
class GoogleAuthTest {

    @Test
    fun hostsDeLoginDeGoogle() {
        assertTrue(GoogleAuth.isAuthHost(
            "https://accounts.google.com/o/oauth2/auth?client_id=x"))
        assertTrue(GoogleAuth.isAuthHost("https://accounts.youtube.com/"))
        // mayúsculas en el host
        assertTrue(GoogleAuth.isAuthHost("HTTPS://ACCOUNTS.GOOGLE.COM/SignIn"))
        // puerto explícito y credenciales en la URL
        assertTrue(GoogleAuth.isAuthHost(
            "https://user:pass@accounts.google.com:443/o/oauth2/auth"))
    }

    @Test
    fun otrosDominiosDeGoogleNoSonDeLogin() {
        assertFalse(GoogleAuth.isAuthHost("https://www.google.com/search?q=x"))
        assertFalse(GoogleAuth.isAuthHost("https://mail.google.com/"))
        assertFalse(GoogleAuth.isAuthHost("https://myaccount.google.com/security"))
        assertFalse(GoogleAuth.isAuthHost("https://youtube.com/"))
    }

    @Test
    fun elHostSeExtraeNoSeBuscaComoSubcadena() {
        // accounts.google.com en el PATH de otro dominio NO es login
        assertFalse(GoogleAuth.isAuthHost("https://evil.example/accounts.google.com"))
        // host que CONTIENE el de Google como sufijo tampoco
        assertFalse(GoogleAuth.isAuthHost("https://accounts.google.com.evil.example/"))
    }

    @Test
    fun urlsSinHostValido() {
        assertFalse(GoogleAuth.isAuthHost(""))
        assertFalse(GoogleAuth.isAuthHost("no-es-una-url"))
        assertFalse(GoogleAuth.isAuthHost("about:blank"))
        assertFalse(GoogleAuth.isAuthHost("file:///sdcard/pagina.mht"))
        assertFalse(GoogleAuth.isAuthHost("https://"))
    }

    @Test
    fun urlsProtocolRelative() {
        assertTrue(GoogleAuth.isAuthHost("//accounts.google.com/SignIn"))
        assertFalse(GoogleAuth.isAuthHost("//www.google.com/"))
    }

    @Test
    fun reglasDeOrigenDerivadasDeLosHosts() {
        assertEquals(
            setOf("https://accounts.google.com", "https://accounts.youtube.com"),
            GoogleAuth.AUTH_ORIGINS)
    }

    @Test
    fun elShimOcultaLasHuellasQueCompruebaGoogle() {
        val s = GoogleAuth.SHIM_SCRIPT
        assertTrue(s.contains("navigator, 'webdriver'"))
        assertTrue(s.contains("return undefined"))
        assertTrue(s.contains("window.chrome"))
        assertTrue(s.contains("chrome.csi"))
        assertTrue(s.contains("chrome.loadTimes"))
        // el script no menciona hosts: el alcance lo dan las reglas de origen
        assertFalse(s.contains("accounts.google.com"))
        // IIFE bien formada
        assertTrue(s.startsWith("(function"))
        assertTrue(s.trimEnd().endsWith("})();"))
    }
}
