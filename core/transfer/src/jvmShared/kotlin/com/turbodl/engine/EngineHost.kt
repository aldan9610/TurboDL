package com.turbodl.engine

import com.turbodl.db.Db
import com.turbodl.model.Task
import com.turbodl.util.SpeedLimiter
import java.io.File
import java.io.InputStream
import java.net.Proxy

/**
 * 5.0 (KMP F3): lo único de plataforma que los descargadores necesitan del
 * motor. :app lo implementa en Engine (Android: notificaciones, SAF, prefs,
 * KeyStore...) y :desktop tendrá el suyo propio (carpetas locales directas).
 * Mantener esta frontera ANGOSTA es lo que hace al motor portable: cada
 * miembro nuevo hay que justificarlo.
 */
interface EngineHost {
    /** BD compartida (tareas, historial, bóveda). */
    val db: Db

    /** Registro en memoria de tareas vivas (id -> Task). */
    val tasks: LinkedHashMap<Long, Task>

    /** Limitador global de velocidad (token bucket). */
    val limiter: SpeedLimiter

    /** Carpeta base de descargas. */
    val baseDir: File

    /** User-Agent con el que abrir conexiones. */
    fun userAgent(): String

    /** Avisa a la UI de que el estado cambió (hilo libre). */
    fun notifyChanged()

    /** Directorio de caché para temporales (hls_/dash_/merge_/norm_). */
    fun cacheDir(): File

    /** Proxy configurado por el usuario (HTTP/SOCKS) o null. */
    fun javaProxy(): Proxy?

    /** Socket nuevo (FTP: solo SOCKS vale); ya enrutado por el proxy si aplica. */
    fun javaSocket(): java.net.Socket

    /** Lee un "content://" SAF (Android) o una ruta/URL local (escritorio). */
    fun openInput(uri: String): InputStream?

    /** Crea (o reutiliza) el Sink de salida del archivo de la tarea. */
    fun openSink(t: Task, fileName: String): Sink

    /**
     * Escribe un fichero auxiliar (subtítulos, audio extraído...) en la
     * carpeta de salida de la tarea. Devuelve su docUri SAF o "" si la
     * escritura fue a carpeta local (mismo contrato que tenía Merge/Subs).
     */
    fun writeAux(t: Task, folder: String, fileName: String, mime: String, write: (Sink) -> Unit): String

    /** Borra el documento SAF con ese docUri (ruta local en escritorio). */
    fun deleteDoc(t: Task, docUri: String)

    /** Sesión BitTorrent compartida (solo la usa TorrentDownloader). */
    fun session(): com.frostwire.jlibtorrent.SessionManager

    /** Pide refrescar un enlace caducado desde su página de origen. */
    fun requestLinkRefresh(t: Task, manual: Boolean = false)

    /** Nombre de categoría a partir de la etiqueta de carpeta. */
    fun catNameOf(dirLabel: String): String

    /** Carpeta de una categoría. */
    fun catDir(cat: Int): File
}
