package com.turbodl.util

import java.util.Base64
import java.util.Locale

/**
 * Esquemas especiales tipo FileCentipede:
 *  thunder://  -> Base64(URL)
 *  flashget:// -> Base64(URL)&nombre
 *  qqdl://     -> Base64(URL)
 *  ed2k://     -> se pasa tal cual (no soportado, mensaje claro)
 *
 * 5.0 (KMP F1): android.util.Base64 -> java.util.Base64 (el fichero vive
 * ahora en jvmShared, compartido por Android y escritorio). Base64.DEFAULT
 * de Android es lenient con basura (devuelve bytes arbitrarios sin lanzar);
 * se valida el alfabeto ANTES de decodificar para que el catch de abajo
 * (aviso claro al usuario) sea alcanzable. Para entrada válida el resultado
 * es idéntico (lock de comportamiento en SchemesTest).
 */
object Schemes {
    // mismo alfabeto que Base64.DEFAULT: estándar + espacios/newlines
    private val B64 = Regex("^[A-Za-z0-9+/=\\s]+$")

    private fun b64decode(raw: String): String {
        if (!B64.matches(raw)) throw IllegalArgumentException("base64 invalido")
        return String(Base64.getMimeDecoder().decode(raw), Charsets.UTF_8)
    }

    fun decode(url: String): Pair<String, String> { // (url real, aviso o vacio)
        val u = url.trim()
        val low = u.lowercase(Locale.US)
        return try {
            when {
                low.startsWith("thunder://") -> {
                    val raw = u.substring(10)
                    b64decode(raw).trim() to ""
                }
                low.startsWith("qqdl://") -> {
                    val raw = u.substring(7)
                    b64decode(raw).trim() to ""
                }
                low.startsWith("flashget://") -> {
                    val raw = u.substring(11).substringBefore('&')
                    b64decode(raw).trim() to ""
                }
                low.startsWith("ed2k://") -> u to "ed2k no soportado todavia en esta version"
                else -> u to ""
            }
        } catch (e: Exception) {
            u to "No se pudo decodificar el enlace"
        }
    }

    /** Detecta tipo de descarga por el enlace */
    fun detectKind(url: String): Int {
        val low = url.lowercase(Locale.US).substringBefore('?').substringBefore('#')
        return when {
            low.startsWith("magnet:") -> com.turbodl.model.Kind.TORRENT
            low.startsWith("ftp://") -> com.turbodl.model.Kind.FTP
            low.startsWith("ftps://") -> com.turbodl.model.Kind.FTP
            low.endsWith(".m3u8") -> com.turbodl.model.Kind.HLS
            low.endsWith(".mpd") -> com.turbodl.model.Kind.DASH
            low.endsWith(".torrent") -> com.turbodl.model.Kind.TORRENT
            else -> com.turbodl.model.Kind.HTTP
        }
    }
}
