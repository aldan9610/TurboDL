package com.turbodl.browser

import com.turbodl.desktop.DesktopEngine
import me.friwi.jcefmaven.CefAppBuilder
import org.cef.CefApp
import org.cef.CefClient
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.callback.CefBeforeDownloadCallback
import org.cef.callback.CefDownloadItem
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefDownloadHandlerAdapter
import org.cef.handler.CefLifeSpanHandlerAdapter
import org.cef.handler.CefLoadHandlerAdapter
import org.cef.handler.CefRequestHandlerAdapter
import org.cef.network.CefRequest
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 5.2 (F1): el motor del navegador de escritorio — JCEF (Chromium embebido)
 * vía jcefmaven 152.0.6. Contrapartida del WebView+WebViewClient de Android:
 *  - inicialización con natives ya instalados junto a la app (nunca descarga
 *    en runtime: un gestor de descargas debe funcionar el primer día offline),
 *  - cada pestaña es un CefBrowser windowed dentro de un componente AWT
 *    (SwingPanel de Compose Desktop),
 *  - onBeforeDownload → el MISMO diálogo que Android (askDownload):
 *    Ahora/Cola; el propio TurboDL descarga (la descarga interna de CEF se
 *    cancela: callback.Continue(null, false)),
 *  - onBeforePopup → pestaña nueva (los popups OAuth de login heredan el
 *    client y sus cookies),
 *  - onBeforeBrowse intercepta magnet:/thunder:// como en Android.
 *
 * Cookies persistentes: root_cache_path → ~/.turbodl/cef/cache — el login de
 * Google/otros SOBREVIVE entre sesiones (sin esto el OAuth vuelve a pedir
 * 2FA a cada arranque). user_agent producto real de Chromium 152 (escritorio:
 * Google NO aplica la detección de webview embebido que bloqueaba a Android).
 */
class JcefEngine(
    private val engine: DesktopEngine,
    val model: BrowserModel,
) {
    @Volatile var app: CefApp? = null
    @Volatile var client: CefClient? = null

    /** (oferta de descarga) cuando CEF pide una descarga. */
    @Volatile var onOffer: ((BrowserModel.DownloadOffer) -> Unit)? = null

    /** Refresco de UI (título, progreso, url) — lo engancha la UI. */
    @Volatile var onUiTick: (() -> Unit)? = null

    /** Navegación interceptada (magnet/thunder → cola con aviso). */
    @Volatile var onIntercept: ((String, BrowserModel.Decision) -> Unit)? = null

    /** Navega la pestaña dada (delegado en el host). */
    @Volatile internal var hostRef: BrowserHost? = null

    private val initLatch = CountDownLatch(1)

    /** ¿El navegador quedó listo? (CEF inicializado sin error). */
    val available: Boolean get() = app != null && model.ready

    /**
     * Inicializa CEF en background. El instalador de jcefmaven extrae el
     * tarball del jar de natives que ya va en el classpath (offline, sin
     * descargas de red) a installDir la PRIMERA vez; los arranques
     * siguientes lo encuentran instalado y saltan la extracción.
     */
    fun init(installDir: File?) {
        Thread {
            try {
                val builder = CefAppBuilder()
                // bundle extraído del classpath (jar de natives incluido
                // en el paquete) — nunca descarga de red
                builder.setInstallDir(installDir ?: File(engine.homeDataDir(), "cef"))
                // TURBODL_CEF_SW=1 (CI/Xvfb/sin GPU): render por software.
                // JCEF lanza la inicialización nativa en el hilo de la UI
                // (CefApp lo delega al EDT) y sin GL real el proceso GPU
                // puede colgar ese arranque para siempre; sin GPU de
                // Chromium la inicialización completa y la UI responde.
                if (System.getenv("TURBODL_CEF_SW") == "1") {
                    builder.addJcefArgs("--disable-gpu", "--disable-gpu-compositing",
                        "--no-sandbox")
                }
                val st = builder.cefSettings
                st.windowless_rendering_enabled = false
                // cookies/caché persistentes por perfil de usuario
                st.root_cache_path = File(installDir ?: File(engine.homeDataDir(), "cef"), "cache").absolutePath
                st.persist_session_cookies = true
                st.locale = "es"
                app = builder.build()
                client = app!!.createClient()
                addHandlers(client!!)
                model.ready = true
            } catch (e: Throwable) {
                model.initFailed = "CEF: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                initLatch.countDown()
                onUiTick?.invoke()
            }
        }.apply { isDaemon = true; name = "cef-init" }.start()
    }

    fun awaitInit(secs: Long = 90): Boolean = initLatch.await(secs, TimeUnit.SECONDS)

    private fun addHandlers(c: CefClient) {
        c.addDisplayHandler(object : CefDisplayHandlerAdapter() {
            override fun onTitleChange(browser: CefBrowser?, title: String?) {
                tabOf(browser)?.let { it.title = title ?: ""; onUiTick?.invoke() }
            }

            override fun onAddressChange(browser: CefBrowser?, frame: CefFrame?, url: String?) {
                if (frame == null || frame.isMain) {
                    val t = tabOf(browser) ?: return
                    if (url != null) {
                        t.url = url
                        model.pushHistory(t, url)
                    }
                    onUiTick?.invoke()
                }
            }
        })

        c.addLoadHandler(object : CefLoadHandlerAdapter() {
            override fun onLoadEnd(browser: CefBrowser?, frame: CefFrame?, httpStatusCode: Int) {
                if (frame == null || frame.isMain) {
                    tabOf(browser)?.let { it.progress = -1; onUiTick?.invoke() }
                }
            }

            override fun onLoadError(browser: CefBrowser?, frame: CefFrame?,
                errorCode: org.cef.handler.CefLoadHandler.ErrorCode?, failedUrl: String?,
                errorText: String?) {
                if (frame == null || frame.isMain) {
                    tabOf(browser)?.let { it.progress = -1; onUiTick?.invoke() }
                }
            }
        })

        // descargas: el corazón de TurboDL — igual que el DownloadListener de
        // Android, pero con nombre sugerido y tamaño real. La descarga interna
        // de CEF se cancela (Continue(null, false)): la gestiona TurboDL.
        c.addDownloadHandler(object : CefDownloadHandlerAdapter() {
            override fun onBeforeDownload(browser: CefBrowser?, downloadItem: CefDownloadItem?,
                suggestedName: String?, callback: CefBeforeDownloadCallback?): Boolean {
                val url = downloadItem?.getURL() ?: return false
                callback?.Continue(null, false)
                tabOf(browser)?.let { it.downloadEvents++ }
                model.captured++
                onOffer?.invoke(model.offerFor(
                    url, "", suggestedName ?: "", downloadItem.getTotalBytes()))
                onUiTick?.invoke()
                // true: la app gestiona la descarga; CEF no crea su barra
                return true
            }
        })

        // popups → pestaña nueva (OAuth de Google: window.open del flujo)
        c.addLifeSpanHandler(object : CefLifeSpanHandlerAdapter() {
            override fun onBeforePopup(browser: CefBrowser?, frame: CefFrame?,
                targetUrl: String?, targetFrameName: String?): Boolean {
                if (targetUrl != null && onIntercept != null) {
                    onIntercept!!.invoke(targetUrl, BrowserModel.Decision.NAVIGATE)
                }
                return true   // suprimir la ventana nativa de CEF
            }
        })

        // intercepción de navegación: magnet/thunder/qqdl/flashget como Android
        c.addRequestHandler(object : CefRequestHandlerAdapter() {
            override fun onBeforeBrowse(browser: CefBrowser?, frame: CefFrame?,
                request: CefRequest?, isRedirect: Boolean, userGesture: Boolean): Boolean {
                val url = request?.url ?: return false
                val d = model.interceptNav(url)
                if (d != BrowserModel.Decision.NAVIGATE) {
                    onIntercept?.invoke(url, d)
                    return true
                }
                return false
            }
        })
    }

    // ---------------- pestañas ----------------

    /** Mapa CefBrowser.hashCode() → Tab del modelo (ciclo de vida simple). */
    private val browserTabs = HashMap<Int, BrowserModel.Tab>()

    fun attach(browser: CefBrowser, tab: BrowserModel.Tab) {
        synchronized(browserTabs) { browserTabs[browser.hashCode()] = tab }
    }

    fun detach(browser: CefBrowser) {
        synchronized(browserTabs) { browserTabs.remove(browser.hashCode()) }
    }

    internal fun tabOf(b: CefBrowser?): BrowserModel.Tab? =
        if (b == null) null else synchronized(browserTabs) { browserTabs[b.hashCode()] }

    /** Cierra el navegador (al salir de la app). */
    fun shutdown() {
        try { app?.dispose() } catch (e: Throwable) { }
    }
}
