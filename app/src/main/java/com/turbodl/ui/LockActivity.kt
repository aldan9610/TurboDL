package com.turbodl.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.turbodl.App
import com.turbodl.R
import com.turbodl.util.Kit
import com.turbodl.util.Ui

/**
 * Puerta de bloqueo: si el usuario activo el PIN, MainActivity arranca esta
 * actividad antes de mostrar nada. El PIN se guarda solo como SHA-256.
 */
class LockActivity : Activity() {

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.theme(this)
        super.onCreate(savedInstanceState)

        val eng = App.app.engine
        val saved = eng.sp.getString("pinHash", "") ?: ""
        val lay = LinearLayout(this)
        lay.orientation = LinearLayout.VERTICAL
        lay.setGravity(android.view.Gravity.CENTER_HORIZONTAL)
        lay.setBackgroundColor(Ui.bg(this))
        lay.setPadding(80, 120, 80, 40)

        val candado = TextView(this)
        candado.text = "🔒"
        candado.textSize = 44f
        candado.gravity = android.view.Gravity.CENTER
        lay.addView(candado)

        val txt = TextView(this)
        txt.text = "TurboDL bloqueado"
        txt.textSize = 20f
        txt.setTypeface(txt.typeface, android.graphics.Typeface.BOLD)
        txt.setTextColor(Ui.text(this))
        txt.gravity = android.view.Gravity.CENTER
        txt.setPadding(0, dp(8), 0, dp(4))
        lay.addView(txt)
        val sub = TextView(this)
        sub.text = "Introduce tu PIN"
        sub.textSize = 13f
        sub.setTextColor(Ui.text2(this))
        sub.gravity = android.view.Gravity.CENTER
        sub.setPadding(0, 0, 0, dp(36))
        lay.addView(sub)

        val pin = EditText(this)
        pin.hint = "PIN"
        pin.textSize = 16f
        pin.gravity = android.view.Gravity.CENTER
        pin.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        lay.addView(pin)

        // botón de desbloqueo con el naranja del navegador (estilo 5.3)
        val btn = Button(this)
        btn.text = "Desbloquear"
        btn.setTextColor(0xFFFFFFFF.toInt())
        btn.textSize = 15f
        btn.setAllCaps(false)
        btn.stateListAnimator = null
        btn.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(Ui.orange(this@LockActivity))
        }
        val pad = dp(14)
        btn.setPadding(pad, pad, pad, pad)
        lay.addView(btn)

        setContentView(lay)
        Ui.styleAll(findViewById(android.R.id.content))

        fun tryUnlock() {
            val h = Kit.sha256(pin.text.toString())
            if (h == saved) {
                App.unlocked = true
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            } else {
                Toast.makeText(this, "PIN incorrecto", Toast.LENGTH_SHORT).show()
                pin.setText("")
            }
        }
        btn.setOnClickListener { tryUnlock() }
        pin.setOnEditorActionListener { _, _, _ -> tryUnlock(); true }
    }
}
