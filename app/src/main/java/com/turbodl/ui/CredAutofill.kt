package com.turbodl.ui

/**
 * 4.19 (rec. 4 del análisis): el JS de autorrelleno de credenciales vive
 * aquí como función PURA (antes fillCredsJs dentro de BrowserActivity).
 * Inyecta usuario+contraseña en el PRIMER formulario que contenga un
 * input[type=password], disparando los eventos input/change para que los
 * frameworks JS (React, Vue...) vean el valor programático.
 */
object CredAutofill {

    /**
     * Escape JSON de cadena (equivalente a JSONObject.quote). Propio para
     * que la función sea pura y testeable en JVM: org.json en tests
     * unitarios es un stub que devuelve null (returnDefaultValues) y
     * rompería el script silenciosamente.
     */
    private fun jsQuote(s: String): String {
        val sb = StringBuilder(s.length + 8)
        sb.append('"')
        for (ch in s) when (ch) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (ch < ' ') sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
        }
        sb.append('"')
        return sb.toString()
    }

    fun fillJs(username: String, pass: String): String {
        val u = jsQuote(username)
        val p = jsQuote(pass)
        return "(function(){try{" +
            "var U=$u, P=$p;" +
            "var f=null;var fs=document.querySelectorAll('form');" +
            "for (var i=0;i<fs.length;i++){if(fs[i].querySelector('input[type=password]')){f=fs[i];break;}}" +
            "if(!f)return;" +
            "var pw=f.querySelector('input[type=password]');" +
            "var us=f.querySelector('input[type=text],input[type=email],input[name*=user i],input[name*=mail i],input[name*=login i],input[id*=user i],input[id*=mail i]');" +
            "function sv(el,v){if(!el)return;el.value=v;" +
            "el.dispatchEvent(new Event('input',{bubbles:true}));" +
            "el.dispatchEvent(new Event('change',{bubbles:true}));}" +
            "sv(us,U);sv(pw,P);" +
            "}catch(e){}})();"
    }
}
