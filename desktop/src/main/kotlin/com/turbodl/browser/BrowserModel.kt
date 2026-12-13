package com.turbodl.browser

/**
 * 5.2 (F0): estado y decisiones del navegador de escritorio, como lógica
 * PURA (sin CEF, sin Swing) para poder testearla en JVM. La contrapartida
 * de los datos que en Android viven en el Tab de BrowserActivity y de las
 * decisiones que allí se toman en shouldOverrideUrlLoading/onDownloadStart.
 *
 * La UI (Compose) observa [BrowserModel]; la capa CEF (JcefEngine)
 * notifica cambios por [BrowserModel.hostEvent] y ejecuta órdenes por
 * callbacks que la UI/enginyer inyecta.
 */
class BrowserModel {

    // ---------------- pestañas ----------------

    /** Una pestaña del navegador de escritorio (como el Tab de Android). */
    class Tab(
        val uid: Long,
        @Volatile var url: String = "",
        @Volatile var title: String = "",
        /** 0-100 al cargar; -1 = sin carga activa. */
        @Volatile var progress: Int = -1,
        /** descargas capturadas en esta pestaña (contador del FAB Android). */
        @Volatile var downloadEvents: Int = 0,
    ) {
        /** Historial de navegación de la pestaña (índice puntero incluido). */
        val history = ArrayList<String>()
        var histIdx: Int = -1
    }

    @Volatile var ready: Boolean = false          // CEF inicializado
    @Volatile var initFailed: String = ""         // error de inicialización
    val tabs = ArrayList<Tab>()
    @Volatile var current: Int = -1

    /** Contador global de descargas capturadas (badge del botón Descargas). */
    @Volatile var captured: Int = 0

    /**
     * Evento de descarga capturado (CefDownloadHandler onDownloadStart
     * o navegación a fichero): la UI muestra el diálogo igual que
     * askDownload de Android.
     */
    class DownloadOffer(
        val url: String,
        val suggestedName: String,
        val mimeType: String,
        val contentLength: Long,   // -1 si desconocido
    )

    /** Oferta de descarga pendiente de decisión del usuario (null = ninguna). */
    @Volatile var pending: DownloadOffer? = null

    // ---------------- creación / cierre ----------------

    fun newTab(url: String = ""): Tab {
        val t = Tab(uid = ++tabSeq)
        if (url.isNotEmpty()) { t.url = url }
        tabs.add(t)
        current = tabs.size - 1
        return t
    }

    fun closeTab(idx: Int) {
        if (idx in tabs.indices) {
            tabs.removeAt(idx)
            current = when {
                tabs.isEmpty() -> -1
                idx <= current -> (current - 1).coerceAtLeast(0)
                else -> current
            }.coerceAtMost(tabs.size - 1)
        }
    }

    fun tab(): Tab? = tabs.getOrNull(current)

    // ---------------- historial por pestaña ----------------

    /** Registra una navegación completada en el historial de la pestaña. */
    fun pushHistory(t: Tab, url: String) {
        // duplicada consecutiva: solo reposiciona el puntero
        if (t.history.lastOrNull() == url && t.histIdx == t.history.size - 1) {
            t.histIdx = t.history.size - 1
            return
        }
        // recorte de rama: si navegamos desde una posición antigua, la rama
        // nueva sustituye a lo que había por delante
        while (t.history.size > t.histIdx + 1) t.history.removeAt(t.history.size - 1)
        if (t.history.lastOrNull() != url) t.history.add(url)
        t.histIdx = t.history.size - 1
    }

    fun canBack(t: Tab): Boolean = t.histIdx > 0
    fun canForward(t: Tab): Boolean = t.histIdx < t.history.size - 1

    /** Objetivo de un "atrás" (sin ejecutarlo aún). */
    fun backTarget(t: Tab): String? = if (canBack(t)) t.history[t.histIdx - 1] else null
    fun forwardTarget(t: Tab): String? =
        if (canForward(t)) t.history[t.histIdx + 1] else null

    // ---------------- decisiones de navegación ----------------

    /**
     * ¿Debe TurboDL quedarse con esta URL en vez de navegarla?
     * Paridad con shouldOverrideUrlLoading de Android:
     *  - magnet: → a la cola de torrent (en escritorio: aviso de no soportado)
     *  - thunder/qqdl/flashget: → a la cola normal
     */
    fun interceptNav(url: String): Decision {
        return when {
            url.startsWith("magnet:") -> Decision.TORRENT
            url.startsWith("thunder://") ||
            url.startsWith("qqdl://") ||
            url.startsWith("flashget://") -> Decision.QUEUE
            else -> Decision.NAVIGATE
        }
    }

    enum class Decision { NAVIGATE, TORRENT, QUEUE }

    /**
     * Texto del omnibox → URL a cargar. Paridad con Android: si parece URL
     * (esquema conocido, host con punto o localhost/puerto) se navega tal
     * cual (con https:// añadido si falta); en caso contrario se pasa al
     * buscador por defecto (duckduckgo html, como el default de Android).
     */
    fun omniboxToUrl(text: String): String {
        val s = text.trim()
        if (s.isEmpty()) return s
        if (s.contains("://") || s.startsWith("magnet:")) return s
        if (s.startsWith("about:") || s.startsWith("chrome://")) return s
        // ¿parece dominio o IP? host[.host]…[:puerto]/ruta sin espacios
        val dom = s.substringBefore('/').substringBefore('?')
        val host = dom.substringBefore(':')
        val isIp = host.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))
        val looksDomain = dom.contains('.') && !dom.contains(' ') &&
            host.isNotEmpty() && host.all { it.isLetterOrDigit() || it == '.' || it == '-' }
        if (looksDomain && !isIp) return "https://$s"
        // localhost o IP (con o sin puerto) cuenta como URL local
        if (host.equals("localhost", true) || isIp) return "http://$s"
        // búsqueda web por defecto (duckduckgo html — el motor 0 de Android)
        return SEARCH_DEFAULT + java.net.URLEncoder.encode(s, "UTF-8")
            .replace("+", "%20")
    }

    /** URL de búsqueda por defecto (motor 0 de Android, duckduckgo html). */
    val SEARCH_DEFAULT = "https://duckduckgo.com/html/?q="

    // ---------------- descargas ----------------

    /**
     * ¿Es una descarga capturable por el navegador? Paridad con el
     * DownloadListener de Android + sniffing básico de medio: m3u8/mpd son
     * streams (irán al analizador de variantes como "captura").
     */
    fun offerFor(url: String, mime: String, name: String, len: Long): DownloadOffer {
        var n = name
        if (n.isEmpty()) n = nameFromUrl(url)
        return DownloadOffer(url, n, mime, len)
    }

    /** Nombre de fichero propuesto desde la URL (como Kit.nameFromUrl). */
    fun nameFromUrl(url: String): String {
        val seg = url.substringBefore('?').substringBefore('#')
        return seg.substringAfterLast('/').ifEmpty { "descarga" }
    }

    /**
     * ¿Es un stream (m3u8/mpd)? Igual que askDownload de Android: streams
     * ofrecen "elegir calidad" en el diálogo.
     */
    fun isStream(url: String): Boolean {
        val low = url.substringBefore('?').substringBefore('#').lowercase()
        return low.endsWith(".m3u8") || low.endsWith(".mpd") ||
            low.contains("/api/manifest/dash")
    }

    // ---------------- seguridad de la página ----------------

    /** Esquema seguro para el candado del omnibox. */
    fun isSecure(url: String): Boolean = url.startsWith("https://")

    // ---------------- persistencia ligera ----------------

    /**
     * Estado serializable de las pestañas (para restaurar sesión tras
     * reinicio, como snapshotTabs de Android). JSON plano construido a
     * mano para no añadir dependencias al escritorio.
     */
    fun snapshot(): String {
        val sb = StringBuilder("[")
        for (i in tabs.indices) {
            val t = tabs[i]
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"uid\":").append(t.uid).append(',')
                .append("\"url\":\"").append(jsonEsc(t.url)).append("\",")
                .append("\"title\":\"").append(jsonEsc(t.title)).append("\"")
                .append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    private fun jsonEsc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r")

    private var tabSeq = 0L
}
