package com.turbodl.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.Window
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Captura de pantallas con Robolectric en modo NATIVE graphics (no el
 * rasterizador de sombras) para el rediseño de la UI 5.3: renderiza la
 * jerarquía real de cada actividad a un PNG y lo guarda en
 * build/screenshots para inspección visual durante la iteración.
 *
 * No forma parte de la suite funcional: es la herramienta de validación
 * visual del rediseño (se ejecuta con
 * ./gradlew :app:testDebugUnitTest --tests 'ScreenshotTest' y los PNG
 * quedan en build/screenshots/).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {

    private fun allButtons(act: Activity): List<android.widget.Button> {
        val out = ArrayList<android.widget.Button>()
        walk(act.findViewById<android.view.View>(android.R.id.content)) { v ->
            if (v is android.widget.Button) out.add(v)
        }
        return out
    }

    private fun walk(v: View, f: (View) -> Unit) {
        f(v)
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) walk(v.getChildAt(i), f)
        }
    }

    private fun shot(act: Activity, name: String) {
        val out = File("build/screenshots")
        if (!out.exists()) out.mkdirs()
        val root = act.findViewById<android.view.View>(android.R.id.content) ?: return
        // un layout pass real para que wrap_content/weights se resuelvan
        val w = 1080
        val h = 1920
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        // fondo de ventana del tema (igual que en pantalla: sin él, el
        // hueco de listas vacías queda negro en la captura)
        cv.drawColor(com.turbodl.util.Ui.bg(act))
        root.draw(cv)
        File(out, "$name.png").writeBytes(java.io.ByteArrayOutputStream().apply {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray())
    }

    @Test
    fun captureScreens() {
        // 1. Onboarding (paso 0 y paso 2 con botones de acción)
        val onb = Robolectric.setupActivity(OnboardingActivity::class.java)
        shot(onb, "01-onboarding")
        onb.finish()
        val onb2 = Robolectric.buildActivity(OnboardingActivity::class.java)
            .create().start().get()
        // avanzar dos pasos (bienvenida → notificaciones → carpeta con CTAs):
        // el botón Continuar es el último botón de la fila inferior
        val seguir = allButtons(onb2).lastOrNull { it.text.contains("Continuar") }
        seguir?.performClick()
        seguir?.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        shot(onb2, "01b-onboarding-carpeta")
        onb2.finish()

        // 2. MainActivity (lista vacía)
        val main = Robolectric.setupActivity(MainActivity::class.java)
        shot(main, "02-main")
        main.finish()

        // 3. ToolsActivity
        val tools = Robolectric.setupActivity(ToolsActivity::class.java)
        shot(tools, "03-tools")
        tools.finish()

        // 4. SettingsActivity
        val sett = Robolectric.setupActivity(SettingsActivity::class.java)
        shot(sett, "04-settings")
        sett.finish()

        // 5. NotesActivity
        val notes = Robolectric.setupActivity(NotesActivity::class.java)
        shot(notes, "05-notes")
        notes.finish()

        // 6. VaultActivity
        val vault = Robolectric.setupActivity(VaultActivity::class.java)
        shot(vault, "06-vault")
        vault.finish()

        // 7. CrashLogActivity
        val crash = Robolectric.setupActivity(CrashLogActivity::class.java)
        shot(crash, "07-crashlog")
        crash.finish()

        // 8. LockActivity (siempre accesible: se construye igual sin PIN)
        val lock = Robolectric.buildActivity(LockActivity::class.java)
            .create().get()
        shot(lock, "08-lock")
        lock.finish()

        // 9. BrowserActivity — la REFERENCIA visual del rediseño
        val browser = Robolectric.buildActivity(BrowserActivity::class.java)
            .create().start().resume().get()
        Thread.sleep(400)
        shot(browser, "09-browser")
        // 9b. hoja de menú del navegador abierta (celdas 5x2)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val moreBtn = allButtons(browser).firstOrNull {
            it.contentDescription?.contains("Menú del navegador") == true
        }
        moreBtn?.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(200)
        shot(browser, "09b-browser-menu")
        browser.finish()

        // 10. diálogo Añadir descarga (estilo rediseñado)
        val main2 = Robolectric.setupActivity(MainActivity::class.java)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val addBtn = allButtons(main2).firstOrNull {
            it.text.contains("Añadir") && it.parent is android.view.ViewGroup
        }
        addBtn?.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(200)
        // capturar el diálogo visible sobre la actividad
        shotDialog(main2, "10-dialog-add")
        main2.finish()
    }

    /** Captura el último AlertDialog mostrado sobre la actividad. */
    private fun shotDialog(act: Activity, name: String) {
        val dlg = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            ?: return shot(act, name)
        val deco = dlg.window?.decorView ?: return shot(act, name)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(100)
        val w = 1080
        val h = 1920
        deco.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST))
        deco.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(com.turbodl.util.Ui.bg(act))
        deco.draw(cv)
        val out = File("build/screenshots")
        if (!out.exists()) out.mkdirs()
        File(out, "$name.png").writeBytes(java.io.ByteArrayOutputStream().apply {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray())
    }
}
