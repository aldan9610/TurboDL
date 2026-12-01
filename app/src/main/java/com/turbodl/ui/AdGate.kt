package com.turbodl.ui

/**
 * 4.19 (rec. 4 del análisis): la POLÍTICA de bloqueo del navegador (motor →
 * lista compacta de hosts → fusible anti-sobre-bloqueo) vive en objeto
 * propio, testeable sin Robolectric. Antes todo el bloque shouldIntercept de
 * BrowserActivity mezclaba decisión, contadores y UI.
 *
 * Reglas (inalteradas respecto a la 4.13, solo reubicadas):
 *  · El FRAME PRINCIPAL nunca se bloquea (lo comprueba el llamador: una
 *    regla que pifie la página entera deja la pestaña en blanco).
 *  · Si el motor está listo se consulta y cada consulta cuenta para el
 *    fusible; si no lo está, cae a la lista compacta de hosts de abajo.
 *  · Fusible: si el motor bloquea una proporción anómala (≥ 12 consultas y
 *    más del 60 % bloqueadas, p. ej. todas las imágenes), se pausa y queda
 *    la lista básica de hosts; la web vuelve a renderizar.
 */
object AdGate {

    /** Lista compacta de hosts usada cuando el motor aún no está listo
     *  (arranque en frío, RAM insuficiente, fusible disparado). */
    val AD_HOSTS = arrayOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "googletagservices.com", "adservice.google",
        "pagead2", "admob", "graph.facebook.com/act", "an.facebook.com",
        "adnxs.com", "adsystem.com", "amazon-adsystem.com", "adcolony.com",
        "applovin.com", "chartboost.com", "vungle.com", "unityads.unity3d.com",
        "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "pubmatic.com",
        "rubiconproject.com", "openx.net", "smartadserver.com", "casalemedia.com",
        "scorecardresearch.com", "quantserve.com", "quantcast.com", "moatads.com",
        "adform.net", "adroll.com", "bidswitch.net", "sharethrough.com",
        "teads.tv", "yieldmo.com", "indexww.com", "spotxchange.com",
        "semanticscholar.org/ads", "zedo.com", "adblade.com", "revcontent.com",
        "mgid.com", "propellerads.com", "popads.net", "popcash.net",
        "exoclick.com", "exosrv.com", "trafficjunky", "adsrvr.org",
        "crashlytics.com/ads", "app-measurement.com", "firebaseio.com/~",
        "analytics.tiktok.com", "ads.linkedin.com", "ads-twitter.com",
        "ads.yahoo.com", "adtechus.com", "advertising.com", "advertising.r7.com"
    )

    /** Umbrales del fusible (visibles para los tests). */
    const val FUSE_MIN_REQ = 12
    const val FUSE_MAX_PCT = 60

    /**
     * Fusible anti-sobre-bloqueo: cuenta consultas al motor POR CARGA DE
     * PÁGINA. Se reinicia en cada onPageStarted (AdGate.Fuse.reset()).
     * El estado NO es global del objeto (cada BrowserActivity crea el suyo)
     * para que dos navegadores no se contaminen mutuamente sus contadores.
     */
    class Fuse {
        var req = 0
            private set
        var blk = 0
            private set

        fun reset() { req = 0; blk = 0 }

        /** Registra una consulta al motor. Devuelve true SOLO la primera
         *  vez que se alcanza el umbral de disparo (el llamador pausa el
         *  motor una única vez y llama a reset()). */
        fun record(blocked: Boolean): Boolean {
            req++
            if (blocked) blk++
            return tripped()
        }

        fun tripped(): Boolean =
            req >= FUSE_MIN_REQ && blk * 100 > req * FUSE_MAX_PCT
    }

    /**
     * Bloqueo por lista compacta de hosts (fallback sin motor). Los hosts
     * exentos (exempted) nunca bloquean aunque la lista contenga su dominio.
     */
    fun hostListBlock(pageUrl: String, host: String): Boolean {
        return host.isNotEmpty() &&
            !com.turbodl.engine.AdBlockEngine.exempted(pageUrl) &&
            AD_HOSTS.any { host.contains(it) }
    }
}
