package com.turbodl.ui

/**
 * 4.19 (rec. 4 del análisis): la serialización de pestañas vive aquí
 * (antes mezclada en persistTabs/restoreTabs de BrowserActivity).
 *
 * Formato (tabsV21, clave heredada de la 2.1 para conservar la
 * compatibilidad con lo persistido por versiones anteriores):
 *   "tabsV21": [ {"u": url, "t": título, "h": showHome}, ... ]
 *   "tabsCur": índice de la pestaña activa (entre pestañas NO privadas)
 *
 * Las pestañas PRIVADAS no se persisten (regla de la 4.0): el llamador
 * las excluye de la lista y ajusta el índice con el shift correspondiente.
 */
object TabSession {

    const val KEY_TABS = "tabsV21"
    const val KEY_CUR = "tabsCur"

    /** Instantánea persistible de una pestaña (sin WebView ni thumbnails). */
    data class Snap(val url: String, val title: String, val showHome: Boolean)

    /** Guarda la lista y el índice activo. Devuelve true si escribió. */
    fun save(sp: android.content.SharedPreferences, tabs: List<Snap>, cur: Int): Boolean {
        return try {
            val arr = org.json.JSONArray()
            for (t in tabs) {
                val o = org.json.JSONObject()
                o.put("u", t.url)
                o.put("t", t.title)
                o.put("h", t.showHome)
                arr.put(o)
            }
            val safeCur = if (tabs.isEmpty()) 0 else cur.coerceIn(0, tabs.size - 1)
            sp.edit().putString(KEY_TABS, arr.toString())
                .putInt(KEY_CUR, safeCur)
                .apply()
            true
        } catch (e: Exception) { false }
    }

    /** Lee la lista y el índice. Tolerante a JSON corrupto / claves ausentes:
     *  devuelve lista vacía (el navegador crea una pestaña en blanco). */
    fun load(sp: android.content.SharedPreferences): Pair<List<Snap>, Int> {
        val out = ArrayList<Snap>()
        try {
            val arr = org.json.JSONArray(sp.getString(KEY_TABS, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(Snap(o.optString("u", ""), o.optString("t", ""),
                    o.optBoolean("h", true)))
            }
        } catch (e: Exception) { }
        val cur = try { sp.getInt(KEY_CUR, 0) } catch (e: Exception) { 0 }
        return out to cur
    }
}
