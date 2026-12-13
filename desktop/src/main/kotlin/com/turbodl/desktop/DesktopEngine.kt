package com.turbodl.desktop

import com.turbodl.db.Db
import com.turbodl.db.NotesDb
import com.turbodl.db.openDesktopDb
import com.turbodl.db.openDesktopNotes
import com.turbodl.engine.DashDownloader
import com.turbodl.engine.Downloader
import com.turbodl.engine.EngineHost
import com.turbodl.engine.FileSink
import com.turbodl.engine.FtpDownloader
import com.turbodl.engine.HlsDownloader
import com.turbodl.engine.HttpDownloader
import com.turbodl.engine.Sink
import com.turbodl.model.Kind
import com.turbodl.model.St
import com.turbodl.model.Task
import com.turbodl.util.Kit
import com.turbodl.util.Schemes
import com.turbodl.util.SpeedLimiter
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.Proxy
import java.net.Socket
import java.util.LinkedHashMap
import java.util.concurrent.Executors

/**
 * 5.0 (KMP F5): motor de escritorio — la contrapartida del Engine de
 * Android. Mismo flujo (sondeo, cola, reintentos, ticker de progreso) y
 * MISMOS descargadores de :core:transfer; lo que cambia es la superficie
 * EngineHost: aquí no hay SAF ni notificaciones — carpetas locales.
 */
class DesktopEngine(private val dataDir: File) : EngineHost {

    /** 5.2: directorio de datos (~/.turbodl) para el navegador (cookies CEF). */
    fun homeDataDir(): File = dataDir

    override val db: Db = openDesktopDb(File(dataDir, "turbodl.db").absolutePath)
    val notes: NotesDb = openDesktopNotes(File(dataDir, "browser4.db").absolutePath)

    override val tasks = LinkedHashMap<Long, Task>()
    override val limiter = SpeedLimiter(0)
    override val baseDir: File = File(System.getProperty("user.home"), "Downloads/TurboDL")

    private val cache = File(dataDir, "cache").apply { mkdirs() }
    private val taskPool = Executors.newFixedThreadPool(3)
    private val active = HashMap<Long, Downloader>()
    private val lastDone = HashMap<Long, Long>()
    private val lastTime = HashMap<Long, Long>()
    @Volatile private var shuttingDown = false
    @Volatile private var tickerOn = true

    @Volatile var listener: (() -> Unit)? = null

    val cats = arrayOf("General", "Video", "Audio", "Imagenes", "Documentos", "Comprimidos", "Torrents")

    companion object {
        const val UA = "TurboDL/5.0 (Linux x64)"
    }

    fun start() {
        baseDir.mkdirs()
        cats.forEach { File(baseDir, it).mkdirs() }
        for (t in db.all()) tasks[t.id] = t
        // tareas a medias del último arranque: pausadas, reanudables
        synchronized(tasks) {
            for (t in tasks.values) if (t.state == St.RUNNING || t.state == St.MERGING) {
                t.state = St.PAUSED; t.live = false; db.update(t)
            }
        }
        Thread { tickerLoop() }.apply { isDaemon = true }.start()
    }

    fun shutdown() {
        shuttingDown = true
        synchronized(this) { active.values.forEach { it.stop() } }
    }

    // ---------------- superficie EngineHost ----------------

    override fun userAgent(): String = UA

    override fun notifyChanged() { listener?.invoke() }

    override fun cacheDir(): File = cache

    override fun javaProxy(): Proxy? = null

    override fun javaSocket(): Socket = Socket()

    override fun openInput(uri: String): InputStream? =
        try { FileInputStream(File(uri)) } catch (e: Exception) { null }

    override fun openSink(t: Task, fileName: String): Sink {
        File(t.dir).mkdirs()
        return FileSink(File(t.dir, fileName))
    }

    override fun writeAux(t: Task, folder: String, fileName: String, mime: String, write: (Sink) -> Unit): String {
        // escritorio: los auxiliares van a la misma carpeta que la tarea
        File(t.dir).mkdirs()
        val f = File(t.dir, fileName)
        if (f.exists()) f.delete()
        FileSink(f).use(write)
        return ""
    }

    override fun deleteDoc(t: Task, docUri: String) {
        try { File(docUri).delete() } catch (e: Exception) { }
    }

    override fun session(): com.frostwire.jlibtorrent.SessionManager {
        // BitTorrent: la API está, pero no hay nativos linux/x64 publicados
        // de jlibtorrent (jcenter muerto; el repo de FrostWire caído). La UI
        // bloquea torrent con aviso claro antes de llegar aquí.
        throw UnsupportedOperationException(
            "BitTorrent aún no está disponible en el escritorio " +
            "(sin nativos linux de jlibtorrent publicados)")
    }

    override fun requestLinkRefresh(t: Task, manual: Boolean) {
        // el refresco de enlaces caducados es específico del navegador
        // (página de origen guardada): en escritorio solo se avisa.
        if (manual) t.putExtra("note", "refresco de enlace no disponible en escritorio")
    }

    override fun catNameOf(dirLabel: String): String {
        val seg = dirLabel.substringAfterLast('/')
        return cats.firstOrNull { it.equals(seg, true) } ?: cats[0]
    }

    override fun catDir(cat: Int): File = File(baseDir, cats[cat.coerceIn(0, cats.size - 1)])

    // ---------------- tareas ----------------

    /**
     * Añade una descarga. Devuelve la tarea creada (en error si la URL no
     * se pudo procesar o si es torrent — bloqueado en escritorio).
     */
    fun add(url: String, cat: Int = 0, name: String = "", headersJson: String = ""): Task {
        val (real, warn) = Schemes.decode(url)
        val kind = Schemes.detectKind(real)
        val t = Task()
        t.url = real
        t.kind = kind
        t.time = System.currentTimeMillis()
        t.headersJson = headersJson
        t.putExtra("conns", 4)
        t.name = if (name.isNotEmpty()) name else Kit.nameFromUrl(real)
        t.dir = catDir(cat).absolutePath
        t.fileName = if (name.isNotEmpty()) name else Kit.uniqueName(t.dir, t.name)
        if (warn.isNotEmpty()) t.putExtra("note", warn)

        if (kind == Kind.TORRENT) {
            t.error = "BitTorrent aún no está disponible en el escritorio " +
                "(sin nativos linux de jlibtorrent publicados)"
            t.state = St.ERROR
            db.insert(t)
            synchronized(tasks) { tasks[t.id] = t }
            notifyChanged()
            return t
        }

        if (kind == Kind.HTTP || kind == Kind.WEBDAV_DIR) {
            try {
                val p = HttpDownloader.probe(t, this)
                t.url = p.finalUrl
                t.total = p.total
                if (name.isEmpty()) {
                    t.fileName = Kit.uniqueName(t.dir, p.fileName)
                    t.name = t.fileName
                }
                t.putExtra("ranges", p.ranges)
            } catch (e: Exception) {
                t.error = "sondeo: ${e.message}"
            }
        } else if (kind == Kind.HLS) {
            val fn = t.fileName
            if (fn.endsWith(".m3u8", true)) t.fileName = fn.substring(0, fn.length - 5) + ".ts"
        } else if (kind == Kind.DASH) {
            val fn = t.fileName
            if (fn.endsWith(".mpd", true)) t.fileName = fn.substring(0, fn.length - 4) + ".mp4"
        }

        t.state = St.QUEUED
        db.insert(t)
        synchronized(tasks) { tasks[t.id] = t }
        notifyChanged()
        startNow(t)
        return t
    }

    fun startNow(t: Task) {
        synchronized(this) {
            if (active.containsKey(t.id) || t.state == St.RUNNING) return
            t.state = St.RUNNING
            t.error = ""
            t.live = true
            db.update(t)
            taskPool.execute {
                runWithRetries(t)
                synchronized(this) { active.remove(t.id) }
                t.live = false
                notifyChanged()
            }
            notifyChanged()
        }
    }

    private fun newDownloader(t: Task): Downloader = when (t.kind) {
        Kind.FTP -> FtpDownloader(t, this)
        Kind.HLS -> HlsDownloader(t, this)
        Kind.DASH -> DashDownloader(t, this)
        else -> HttpDownloader(t, this)
    }

    private fun runWithRetries(t: Task) {
        val maxRetries = 1
        var attempt = 0
        while (true) {
            val dl = newDownloader(t)
            t.tag = dl
            synchronized(this) { active[t.id] = dl }
            try {
                dl.run()
            } catch (e: Exception) {
                t.state = St.ERROR
                t.error = e.message ?: "error"
                db.update(t)
            }
            if (t.state != St.ERROR || attempt >= maxRetries || shuttingDown) return
            attempt++
            val delay = 5L
            t.state = St.QUEUED
            t.error = ""
            t.putExtra("wait", "reintento $attempt/$maxRetries en ${delay}s…")
            db.update(t)
            notifyChanged()
            var waited = 0L
            while (waited < delay * 1000) {
                Thread.sleep(500)
                waited += 500
                if (shuttingDown || t.state != St.QUEUED) return
            }
            t.putExtra("wait", "")
            t.state = St.RUNNING
            t.live = true
            db.update(t)
            notifyChanged()
        }
    }

    fun pause(t: Task) {
        synchronized(this) {
            (t.tag as? Downloader)?.stop()
            t.state = St.PAUSED
            t.live = false
            db.update(t)
            notifyChanged()
        }
    }

    fun resume(t: Task) = startNow(t)

    fun pauseAll() {
        for (t in tasks.values.toList()) if (t.state == St.RUNNING || t.state == St.QUEUED) pause(t)
    }

    fun resumeAll() {
        for (t in tasks.values.toList()) if (t.state == St.PAUSED || t.state == St.QUEUED) startNow(t)
    }

    fun remove(t: Task) {
        synchronized(this) {
            (t.tag as? Downloader)?.stop()
            active.remove(t.id)
            tasks.remove(t.id)
            db.delete(t.id)
            notifyChanged()
        }
    }

    // ---------------- ticker: velocidad + persistencia periódica ----------------

    private fun tickerLoop() {
        var lastSave = 0L
        while (tickerOn && !shuttingDown) {
            try {
                Thread.sleep(1000)
                val now = System.currentTimeMillis()
                var changed = false
                synchronized(tasks) {
                    for (t in tasks.values) {
                        if (!t.live) continue
                        val prev = lastDone[t.id] ?: 0L
                        val pt = lastTime[t.id] ?: now
                        if (t.done >= prev && now > pt) {
                            t.speed = ((t.done - prev) * 1000 / (now - pt)).coerceAtLeast(0)
                            lastDone[t.id] = t.done
                            lastTime[t.id] = now
                            changed = true
                        }
                    }
                }
                if (changed) notifyChanged()
                if (now - lastSave > 3000) {
                    lastSave = now
                    synchronized(tasks) {
                        for (t in tasks.values) if (t.live) db.update(t)
                    }
                }
            } catch (e: Exception) {
                if (shuttingDown) return
            }
        }
    }
}
