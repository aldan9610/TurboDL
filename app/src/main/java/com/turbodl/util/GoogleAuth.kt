package com.turbodl.util

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * 5.1: login con Google dentro del navegador interno.
 *
 * Google rechaza el OAuth emitido desde WebViews embebidos ("Esta app o
 * navegador no puede utilizarse de forma segura", error disallowed_useragent):
 * el WebView del sistema envia la cabecera X-Requested-With con el package
 * name de la app y expone huellas tipicas de webview (navigator.webdriver,
 * window.chrome ausente), y con eso invalida el flujo de login.
 *
 * Medidas aplicadas al WebView de cada pestaña (misma tecnica que usa el
 * navegador Nora, nonbili/Nora, en su NoraView; reimplementacion propia):
 *  1) cookies de terceros (el login necesita las de accounts.google.com),
 *  2) suprimir X-Requested-With via androidx.webkit
 *     (REQUESTED_WITH_HEADER_ALLOW_LIST con allow-list vacia; desde webkit 1.9),
 *  3) inyectar antes del primer script de la pagina, SOLO en los hosts de
 *     login de Google, un shim que oculta esas huellas.
 * Fuera de esos hosts no se toca nada: ni cookies ni cabeceras ni scripts.
 */
object GoogleAuth {

    /** Hosts donde Google ejecuta la deteccion de WebView para el login. */
    val AUTH_HOSTS: Set<String> =
        setOf("accounts.google.com", "accounts.youtube.com")

    /** Reglas de origen para addDocumentStartJavaScript (https://host). */
    val AUTH_ORIGINS: Set<String> =
        AUTH_HOSTS.map { "https://$it" }.toSet()

    /** ¿Es una URL de login de Google (host exacto de cuentas)? */
    fun isAuthHost(url: String): Boolean {
        val host = hostOf(url) ?: return false
        return host in AUTH_HOSTS
    }

    /**
     * Host en minusculas de una URL (sin depender de android.net.Uri, para
     * poder testearlo como funcion pura). Acepta user:pass@host:puerto y
     * URLs protocol-relative; devuelve null si no hay host.
     */
    private fun hostOf(url: String): String? {
        // protocol-relative: //host/... (los botones OAuth las usan)
        val trasEsquema = if (url.startsWith("//")) url.substring(2)
                          else url.substringAfter("://", missingDelimiterValue = "")
        if (trasEsquema.isEmpty()) return null
        val autoridad = trasEsquema.substringBefore('/')
        val conPuerto = autoridad.substringAfter('@', missingDelimiterValue = autoridad)
        val host = conPuerto.substringBefore(':')
        return if (host.isEmpty()) null else host.lowercase()
    }

    /**
     * Oculta las huellas que comprueba el login de Google:
     *  - navigator.webdriver debe ser undefined (no true ni false),
     *  - window.chrome debe existir con app/csi/loadTimes/runtime.
     * El script no menciona hosts: el alcance lo fija
     * addDocumentStartJavaScript con AUTH_ORIGINS.
     */
    const val SHIM_SCRIPT: String = """(function() {
  try {
    Object.defineProperty(navigator, 'webdriver', {
      get: function() { return undefined; },
      configurable: true
    });
  } catch (e) {}
  try {
    if (!window.chrome) { window.chrome = {}; }
    if (!window.chrome.app) { window.chrome.app = { isInstalled: false }; }
    if (!window.chrome.csi) { window.chrome.csi = function() { return {}; }; }
    if (!window.chrome.loadTimes) {
      window.chrome.loadTimes = function() { return {}; };
    }
    if (!window.chrome.runtime) { window.chrome.runtime = {}; }
  } catch (e) {}
})();"""

    /** Aplica al WebView las tres medidas del login de Google. */
    fun install(web: WebView) {
        try {
            // 1) cookies de terceros para el flujo de cuentas de Google
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        } catch (e: Exception) { }
        try {
            // 2) sin X-Requested-With: la deteccion de Google lo usa como
            //    marcador de webview embebido (disallowed_useragent)
            if (WebViewFeature.isFeatureSupported(
                    WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(
                    web.settings, emptySet())
            }
        } catch (e: Exception) { }
        try {
            // 3) shim de huellas al inicio del documento en los hosts de login
            if (WebViewFeature.isFeatureSupported(
                    WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(
                    web, SHIM_SCRIPT, AUTH_ORIGINS)
            }
        } catch (e: Exception) { }
    }
}
