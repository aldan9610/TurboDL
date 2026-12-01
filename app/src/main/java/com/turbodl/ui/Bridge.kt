package com.turbodl.ui

import android.webkit.JavascriptInterface

/**
 * 4.19 (rec. 4 del análisis): el puente JS del navegador vive en clase
 * propia (antes era una inner class de BrowserActivity, engordando la
 * Activity a >5.000 líneas).
 *
 * Diseño: la clase NO toca vistas ni estado interno de la Activity; expone
 * una interfaz [Host] explícita con las tres capacidades que necesita
 * (hilo UI, detección de medios, guardado de credenciales). La Activity
 * implementa [Host] y pasa `this` al constructor: queda así claro qué
 * consume el puente sin acoplarlo al resto de la clase.
 *
 * Corre en el hilo de WebKit: todo método @JavascriptInterface debe
 * despachar a [Host.onUi] lo que toque vistas (los métodos que solo loguean
 * o consultan el motor pueden responder directo, como en la 4.10).
 */
class Bridge(private val host: Host, private val tabUid: Long) {

    /** Capacidades que el navegador publica al puente JS. */
    interface Host {
        /** Contexto de la Activity (para consultas al motor de bloqueo). */
        fun androidContext(): android.content.Context

        /** Ejecuta un bloque en el hilo principal (runOnUiThread). */
        fun onUi(block: () -> Unit)

        /** Un medio fue detectado en la pestaña [tabUid]. */
        fun onMediaDetected(url: String, type: String, title: String, tabUid: Long)

        /** El usuario envió un formulario con credenciales: ofrecer guardado. */
        fun offerCredSave(host: String, user: String, pass: String)
    }

    @JavascriptInterface
    fun sniff(url: String, type: String, title: String) {
        host.onUi { host.onMediaDetected(url, type, title, tabUid) }
    }

    @JavascriptInterface
    fun saveCreds(host: String, user: String, pass: String) {
        this.host.onUi { this.host.offerCredSave(host, user, pass) }
    }

    @JavascriptInterface
    fun logConsole(level: String, msg: String) {
        com.turbodl.util.DevLog.logCon(level.ifEmpty { "log" }, msg)
    }

    /** 4.10: consulta al motor de bloqueo si una URL destino de
     *  window.open debe bloquearse como popup. Devuelve "1"/"0"
     *  (String porque @JavascriptInterface no acepta Boolean de
     *  vuelta de forma fiable en todas las versiones de WebView).
     *  Corre en el hilo de WebKit: el motor es thread-safe. */
    @JavascriptInterface
    fun shouldBlockPopup(pageUrl: String, reqUrl: String): String {
        return try {
            if (com.turbodl.engine.AdBlockEngine.activado(this.host.androidContext()) &&
                com.turbodl.engine.AdBlockEngine.shouldBlock(pageUrl, reqUrl, "popup")) "1" else "0"
        } catch (e: Exception) { "0" }
    }
}
