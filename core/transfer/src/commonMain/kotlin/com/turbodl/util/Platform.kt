package com.turbodl.util

/**
 * 5.0 (KMP F3): superficie de plataforma mínima del motor compartido.
 * - extMimeOf: mime por extensión (Android: MimeTypeMap del framework;
 *   escritorio: tabla propia con los mismos valores para lo común).
 * - logW: aviso de operador (Android: logcat; escritorio: stderr).
 */
internal expect fun extMimeOf(ext: String): String?

internal expect fun logW(msg: String)
