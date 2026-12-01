package com.turbodl.ui

import java.util.Locale

/**
 * 4.19 (rec. 4 del análisis): utilidades de URL del navegador extraídas
 * de BrowserActivity a un objeto puro y testeable sin Robolectric (las
 * funciones originales vivían private dentro de la Activity de >5.000
 * líneas y solo se ejercitaban de rebote en tests de integración).
 */
object BrowserUrl {

    fun hostOf(u: String): String = try {
        (java.net.URI(u).host ?: "").lowercase(Locale.US)
    } catch (e: Exception) { "" }

    /** dominio base aproximado: quita la primera etiqueta si hay subdominio
     *  (www.ejemplo.com -> ejemplo.com); el host de 2 etiquetas ya es base */
    fun baseOf(h: String): String {
        val f = h.indexOf('.')
        if (f < 0) return ""
        val g = h.indexOf('.', f + 1)
        return if (g < 0) h else h.substring(f + 1)
    }

    fun pathOf(u: String): String {
        val noQ = u.substringBefore('?').substringBefore('#')
        return "/" + noQ.substringAfterLast('/')
    }

    fun tipoIcono(tipo: String): String = when (tipo) {
        "script" -> "📜"
        "image" -> "🖼"
        "stylesheet" -> "🎨"
        "media" -> "🎬"
        "document" -> "🌐"
        "font" -> "🔤"
        else -> "⚙"
    }
}
