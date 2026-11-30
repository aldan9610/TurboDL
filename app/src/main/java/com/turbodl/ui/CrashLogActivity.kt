package com.turbodl.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.turbodl.util.CrashLog
import com.turbodl.util.Kit
import com.turbodl.util.Ui
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 4.19: vista propia del registro de fallos. Sustituye a la fila
 * "Compartir registro de fallos" de Ajustes, que solo ofrecía compartir
 * el fichero completo sin verlo. Aquí el registro es texto seleccionable
 * y cada acción tiene su botón:
 *
 *  - Copiar: todo el registro al portapapeles (para pegarlo en un chat
 *    o un issue directamente).
 *  - Exportar: TXT (texto plano), JSON (entradas estructuradas) o CSV
 *    (tabla) vía ACTION_CREATE_DOCUMENT — el usuario elige carpeta y
 *    nombre; y "Compartir fichero" por el camino de siempre.
 *  - Vaciar: borra el registro con confirmación (independiente de la
 *    vista, al volver a Ajustes la fila se refresca vía onResume).
 *
 * Interfaz construida en código con la paleta td*, como el resto de la
 * app (claro/oscuro/AMOLED) y apta para pantallas pequeñas.
 */
class CrashLogActivity : Activity() {

    private lateinit var stats: TextView
    private lateinit var scroll: ScrollView
    private lateinit var log: TextView
    private lateinit var empty: LinearLayout
    private var raw = ""
    private var entradas: List<CrashLog.Entry> = listOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.theme(this)
        super.onCreate(savedInstanceState)
        buildUi()
        Ui.styleAll(findViewById(android.R.id.content))
    }

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Ui.bg(this))
        setContentView(root)

        // ---- barra superior: volver + título + acciones ----
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(Ui.bar(this))
        bar.setPadding(dp(4), dp(4), dp(4), dp(4))
        root.addView(bar)

        bar.addView(btn("‹", "Volver a Ajustes") { finish() })
        val t = TextView(this)
        t.text = "Registro de fallos"
        t.textSize = 16f
        t.setTypeface(t.typeface, Typeface.BOLD)
        t.setTextColor(Ui.text(this))
        t.setPadding(dp(4), 0, 0, 0)
        bar.addView(t, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(btn("📋", "Copiar el registro al portapapeles") { copiar() })
        bar.addView(btn("💾", "Exportar el registro") { exportar() })
        bar.addView(btn("🗑", "Vaciar el registro de fallos") { limpiar() })

        // ---- línea de resumen ----
        stats = TextView(this)
        stats.textSize = 12f
        stats.setTextColor(Ui.text2(this))
        stats.setPadding(dp(12), dp(8), dp(12), dp(8))
        root.addView(stats)

        // ---- separador ----
        val div = View(this)
        div.setBackgroundColor(Ui.divider(this))
        root.addView(div, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        // ---- estado vacío ----
        empty = LinearLayout(this)
        empty.orientation = LinearLayout.VERTICAL
        empty.gravity = Gravity.CENTER
        val e1 = TextView(this)
        e1.text = "🎉"
        e1.textSize = 34f
        e1.gravity = Gravity.CENTER
        val e2 = TextView(this)
        e2.text = "Sin fallos registrados"
        e2.textSize = 15f
        e2.setTextColor(Ui.text2(this))
        e2.gravity = Gravity.CENTER
        e2.setPadding(0, dp(8), 0, 0)
        val e3 = TextView(this)
        e3.text = "Las excepciones no capturadas se guardarán aquí\n" +
                "con fecha, versión y modelo del equipo."
        e3.textSize = 12f
        e3.setTextColor(Ui.text3(this))
        e3.gravity = Gravity.CENTER
        e3.setPadding(dp(20), dp(6), dp(20), 0)
        empty.addView(e1)
        empty.addView(e2)
        empty.addView(e3)
        root.addView(empty, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---- registro (texto monoespaciado seleccionable) ----
        scroll = ScrollView(this)
        scroll.isFillViewport = true
        log = TextView(this)
        log.typeface = Typeface.MONOSPACE
        log.textSize = 12f
        log.setTextColor(Ui.text(this))
        log.highlightColor = Ui.soft(this)
        log.setTextIsSelectable(true)
        log.setPadding(dp(12), dp(12), dp(12), dp(24))
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        refrescar()
    }

    private fun refrescar() {
        raw = CrashLog.readText(this)
        entradas = CrashLog.parse(raw)
        val vacio = entradas.isEmpty()
        empty.visibility = if (vacio) View.VISIBLE else View.GONE
        scroll.visibility = if (vacio) View.GONE else View.VISIBLE
        stats.visibility = if (vacio) View.GONE else View.VISIBLE
        if (vacio) { log.text = ""; return }
        log.text = raw
        val desde = entradas.first().fecha
        val hasta = entradas.last().fecha
        stats.text = "${entradas.size} fallo(s) · ${Kit.fmtBytes(raw.length.toLong())}" +
                if (desde != hasta) " · del $desde al $hasta" else " · $desde"
    }

    // -------------------- acciones --------------------

    private fun copiar() {
        if (entradas.isEmpty()) { toast("No hay fallos registrados"); return }
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE)
                    as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(
                "TurboDL registro de fallos", raw))
            toast("Copiado: ${entradas.size} fallo(s) · ${Kit.fmtBytes(raw.length.toLong())}")
        } catch (e: Exception) {
            toast("No se pudo copiar: ${e.message}")
        }
    }

    private fun exportar() {
        if (entradas.isEmpty()) { toast("No hay fallos registrados"); return }
        val opts = arrayOf(
            "TXT — el registro completo tal cual",
            "JSON — entradas estructuradas (fecha, equipo, hilo, stack)",
            "CSV — tabla (fecha, app, Android, equipo, hilo, resumen)",
            "Compartir fichero TXT (sin elegir carpeta)"
        )
        AlertDialog.Builder(this)
            .setTitle("Exportar ${entradas.size} fallo(s)")
            .setItems(opts) { d, which ->
                d.dismiss()
                when (which) {
                    0 -> guardar("txt", "text/plain", raw)
                    1 -> guardar("json", "application/json",
                        CrashLog.toJson(entradas))
                    2 -> guardar("csv", "text/csv",
                        CrashLog.toCsv(entradas))
                    3 -> compartir()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** ACTION_CREATE_DOCUMENT: el usuario elige dónde guardar. */
    private fun guardar(ext: String, mime: String, contenido: String) {
        try {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
                .format(Date())
            lastExport = contenido
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime)
                .putExtra(Intent.EXTRA_TITLE, "turbodl-fallos-$stamp.$ext")
            startActivityForResult(i, 4101)
        } catch (e: Exception) {
            toast("No se pudo abrir el selector: ${e.message}")
        }
    }

    private var lastExport: String = ""

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 4101 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.openOutputStream(uri)?.use { os ->
                os.write(lastExport.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            toast("Exportado: ${Kit.fmtBytes(lastExport.length.toLong())}")
        } catch (e: Exception) {
            toast("No se pudo guardar: ${e.message}")
        }
    }

    /** Camino de la 4.x: comparte el fichero real vía FileProvider. */
    private fun compartir() {
        try {
            val f = CrashLog.logFile(this)
            val uri = android.net.Uri.parse(
                "content://com.turbodl.files/logs/${android.net.Uri.encode(f.name)}")
            val i = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Registro de fallos de TurboDL")
                .putExtra(Intent.EXTRA_TEXT,
                    "TurboDL — ${entradas.size} fallo(s) registrados")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, "Compartir registro"))
        } catch (e: Exception) {
            toast("No se pudo compartir: ${e.message}")
        }
    }

    private fun limpiar() {
        if (entradas.isEmpty()) { toast("No hay fallos registrados"); return }
        AlertDialog.Builder(this)
            .setTitle("Vaciar el registro")
            .setMessage("Se borrarán ${entradas.size} fallo(s). " +
                "Esta acción no se puede deshacer.")
            .setPositiveButton("Vaciar") { d, _ ->
                d.dismiss()
                CrashLog.clear(this)
                refrescar()
                toast("Registro vaciado")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // -------------------- helpers de estilo --------------------

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    /** Botón plano de la barra (glifo + descripción), estilo Notes. */
    private fun btn(glyph: String, cd: String, f: () -> Unit): Button {
        val b = Button(this)
        b.text = glyph
        b.textSize = 17f
        b.setTextColor(Ui.text(this))
        b.background = Ui.borderless(this)
        b.minWidth = dp(40)
        b.minimumWidth = dp(40)
        b.setPadding(0, 0, 0, 0)
        b.contentDescription = cd
        b.setOnClickListener { f() }
        return b
    }

    private fun toast(s: String) =
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
