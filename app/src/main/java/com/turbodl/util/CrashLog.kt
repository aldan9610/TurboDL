package com.turbodl.util

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro local de fallos: las excepciones no capturadas se anexan a
 * filesDir/logs/crash.log (capado a ~300 KB) con versión y modelo del
 * dispositivo. Sin telemetría remota: el usuario decide qué hacer desde
 * Ajustes > "Registro de fallos", que abre CrashLogActivity (copiar,
 * exportar TXT/JSON/CSV, compartir, vaciar).
 */
object CrashLog {

    /** Instala el manejador global (llamar una vez, en App.onCreate). */
    fun install(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { append(ctx, t, e) } catch (ignored: Throwable) { }
            try { prev?.uncaughtException(t, e) } catch (ignored: Throwable) { }
        }
    }

    fun logFile(ctx: Context): File {
        val d = File(ctx.filesDir, "logs")
        d.mkdirs()
        return File(d, "crash.log")
    }

    /** Texto del último fallo registrado ("" si no hay). */
    fun lastCrash(ctx: Context): String {
        try {
            val f = logFile(ctx)
            if (!f.exists()) return ""
            val lines = f.readLines(Charsets.UTF_8)
            // cada bloque empieza con la marca de fecha "== "
            val idx = lines.indexOfLast { it.startsWith("== ") }
            if (idx < 0) return ""
            return lines.subList(idx, lines.size).joinToString("\n").take(1200)
        } catch (e: Exception) { return "" }
    }

    fun clear(ctx: Context) {
        try { logFile(ctx).delete() } catch (e: Exception) { }
    }

    /** Anexa un fallo; también usable para registrar eventos propios. */
    fun append(ctx: Context, thread: Thread?, e: Throwable) {
        val f = logFile(ctx)
        // cap: si se pasa de 300 KB, se conserva solo la mitad final
        if (f.exists() && f.length() > 300L * 1024) {
            try {
                val all = f.readText(Charsets.UTF_8)
                f.writeText(all.substring(all.length / 2))
            } catch (ignored: Exception) { }
        }
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val v = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
        } catch (ignored: Exception) { "?" }
        f.appendText(
            "== $stamp · TurboDL $v · Android ${android.os.Build.VERSION.RELEASE} · " +
                "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                "hilo: ${thread?.name ?: "?"}\n$sw\n", Charsets.UTF_8
        )
    }

    // -------------------- estructura y exportación (4.19) --------------------

    /** Texto completo del registro ("" si no hay fichero). */
    fun readText(ctx: Context): String = try {
        val f = logFile(ctx)
        if (f.exists()) f.readText(Charsets.UTF_8) else ""
    } catch (e: Exception) { "" }

    /** Un fallo registrado: cabecera "== fecha · app · Android · equipo",
     *  línea "hilo: X" y el stacktrace completo. */
    class Entry(
        val fecha: String,       // "2026-11-29 11:16:54"
        val app: String,         // "TurboDL 4.17"
        val androidV: String,    // "11"
        val dispositivo: String, // "BLU C5L Max"
        val hilo: String,        // "main"
        val stack: String        // stacktrace completo
    ) {
        /** Primera línea útil del stack (la del tipo de excepción). */
        val resumen: String
            get() = stack.lineSequence().firstOrNull {
                it.contains("Exception") || it.contains("Error")
            } ?: stack.lineSequence().firstOrNull { it.isNotBlank() } ?: ""
    }

    /** Parsea el registro en entradas estructuradas. Tolera el registro
     *  capado (el corte de los 300 KB puede dejar un bloque inicial a
     *  medias): todo lo anterior a la primera marca "== " se ignora. */
    fun parse(text: String): List<Entry> {
        val out = mutableListOf<Entry>()
        var fecha = ""; var app = ""; var and = ""; var disp = ""; var hilo = ""
        val stack = StringBuilder()
        var enBloque = false
        fun cerrar() {
            if (enBloque && fecha.isNotEmpty())
                out.add(Entry(fecha, app, and, disp, hilo, stack.toString().trimEnd()))
        }
        for (raw in text.lines()) {
            if (raw.startsWith("== ")) {
                cerrar()
                fecha = ""; app = ""; and = ""; disp = ""; hilo = ""
                stack.setLength(0)
                enBloque = true
                // "== 2026-11-29 11:16:54 · TurboDL 4.17 · Android 11 · BLU C5L Max"
                val p = raw.removePrefix("== ").split(" · ")
                if (p.isNotEmpty()) fecha = p[0].trim()
                if (p.size > 1) app = p[1].trim()
                if (p.size > 2) and = p[2].trim().removePrefix("Android ")
                if (p.size > 3) disp = p[3].trim()
            } else if (!enBloque) {
                // basura antes del primer bloque completo: ignorar
            } else if (raw.startsWith("hilo: ")) {
                hilo = raw.removePrefix("hilo: ").trim()
            } else {
                stack.append(raw).append('\n')
            }
        }
        cerrar()
        return out
    }

    /** JSON (array de objetos) sin dependencias: escape manual de
     *  comillas, barra invertida y caracteres de control. */
    fun toJson(entries: List<Entry>): String {
        val sb = StringBuilder("[")
        entries.forEachIndexed { i, e ->
            if (i > 0) sb.append(',')
            sb.append("{\"fecha\":").append(jsonStr(e.fecha))
                .append(",\"app\":").append(jsonStr(e.app))
                .append(",\"android\":").append(jsonStr(e.androidV))
                .append(",\"dispositivo\":").append(jsonStr(e.dispositivo))
                .append(",\"hilo\":").append(jsonStr(e.hilo))
                .append(",\"resumen\":").append(jsonStr(e.resumen))
                .append(",\"stack\":").append(jsonStr(e.stack))
                .append('}')
        }
        return sb.append(']').toString()
    }

    private fun jsonStr(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) when (c) {
            '\\' -> sb.append("\\\\")
            '"' -> sb.append("\\\"")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
        }
        return sb.append('"').toString()
    }

    /** CSV (RFC 4180): cabecera, campos entrecomillados, comillas
     *  internas duplicadas y líneas CRLF para que Excel lo abra bien. */
    fun toCsv(entries: List<Entry>): String {
        val sb = StringBuilder("fecha,app,android,dispositivo,hilo,resumen\r\n")
        for (e in entries) {
            sb.append(csv(e.fecha)).append(',')
                .append(csv(e.app)).append(',')
                .append(csv(e.androidV)).append(',')
                .append(csv(e.dispositivo)).append(',')
                .append(csv(e.hilo)).append(',')
                .append(csv(e.resumen)).append("\r\n")
        }
        return sb.toString()
    }

    private fun csv(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""
}
