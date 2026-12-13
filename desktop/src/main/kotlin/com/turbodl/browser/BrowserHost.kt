package com.turbodl.browser

import org.cef.browser.CefBrowser
import java.io.File

/**
 * 5.2 (F1+F2): el puente entre Compose Desktop y CEF. CEF en modo windowed
 * crea su propio componente nativo sobre AWT (getUIComponent); Compose
 * Desktop lo incrusta vía SwingPanel. Cada pestaña del modelo tiene su
 * CefBrowser, creado una vez (cefBrowser está "vivo" aunque la pestaña no
 * esté visible: cambiar de pestaña no pierde la página).
 *
 * BrowserPane decide QUÉ pestaña se ve; BrowserHost sabe CÓMO se crea y
 * se navega cada CefBrowser.
 */
class BrowserHost(
    private val jcef: JcefEngine,
    private val model: BrowserModel,
) {
    /** CefBrowser por uid de pestaña (creado bajo demanda). */
    private val browsers = HashMap<Long, CefBrowser>()

    /** ¿Ya se creó el navegador para esta pestaña? */
    fun hasBrowser(t: BrowserModel.Tab): Boolean =
        synchronized(browsers) { browsers.containsKey(t.uid) }

    /** Crea (una vez) el CefBrowser de la pestaña. */
    fun ensureBrowser(t: BrowserModel.Tab): CefBrowser? {
        val client = jcef.client ?: return null
        synchronized(browsers) {
            var b = browsers[t.uid]
            if (b == null) {
                b = client.createBrowser("about:blank", false, false)
                jcef.attach(b!!, t)
                browsers[t.uid] = b!!
                b!!.createImmediately()
            }
            return b
        }
    }

    /** Navega la pestaña dada (llamado por la omnibox y el historial). */
    fun loadIn(t: BrowserModel.Tab, url: String) {
        val b = ensureBrowser(t) ?: run {
            model.initFailed = "sin cliente CEF"; return
        }
        if (url.isNotEmpty()) b.loadURL(url) else b.loadURL("about:blank")
    }

    fun back(t: BrowserModel.Tab) { synchronized(browsers) { browsers[t.uid] }?.goBack() }
    fun forward(t: BrowserModel.Tab) { synchronized(browsers) { browsers[t.uid] }?.goForward() }
    fun reload(t: BrowserModel.Tab) { synchronized(browsers) { browsers[t.uid] }?.reload() }
    fun stop(t: BrowserModel.Tab) { synchronized(browsers) { browsers[t.uid] }?.stopLoad() }

    /** Cierra la pestaña y libera su CefBrowser. */
    fun closeTab(t: BrowserModel.Tab) {
        val b = synchronized(browsers) { browsers.remove(t.uid) } ?: return
        try { jcef.detach(b); b.close(true) } catch (e: Throwable) { }
    }

    /** Cierra y libera todos los CefBrowser (al salir). */
    fun closeAll() {
        synchronized(browsers) {
            browsers.values.forEach { b ->
                try { jcef.detach(b); b.close(true) } catch (e: Throwable) { }
            }
            browsers.clear()
        }
    }
}
