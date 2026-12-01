package com.turbodl.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 4.19 (rec. 9 del análisis): tests INSTRUMENTADOS de humo — corren en un
 * dispositivo/emulador real con el AndroidKeyStore, la UI y los recursos
 * reales de la app. No sustituyen a los 192+ tests JVM: cubren las cosas
 * que Robolectric NO puede (AndroidKeyStore real, arranque real de
 * Activities, WebView). Ejecutar: ./gradlew connectedDebugAndroidTest
 *
 * Son humo, no exhaustivos: si uno falla, algo esencial se rompió.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    /** La bóveda funciona con el AndroidKeyStore REAL del dispositivo:
     *  cifrar → guardar en Db → leer → descifrar devuelve el original. */
    @Test
    fun smokeVaultEncryptDecrypt() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val uid = com.turbodl.util.Users.active(ctx)
        val db = com.turbodl.App.app.engine.db
        val secret = "smoke-π-contraseña-#1"
        val enc = com.turbodl.util.Secrets.encrypt(secret)
        assertTrue("el cifrado debe producir algo distinto al texto plano", enc != secret)
        db.saveCred(uid, "smoke.example.test", "usuario1", enc)
        val row = db.findCred(uid, "smoke.example.test")
        assertTrue("la credencial debe guardarse y encontrarse", row != null)
        assertEquals(secret, com.turbodl.util.Secrets.decrypt(row!!.secret))
        row.id?.let { db.deleteCred(it) }
    }

    /** MainActivity arranca sin crash (flujos críticos del onCreate). */
    @Test
    fun smokeMainActivityLaunches() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(activity.isFinishing)
            }
        }
    }

    /** El motor Kotlin (FilterEngine) bloquea con reglas reales de EasyList
     *  sintax (||dominio^) y deja pasar lo que no coincide. */
    @Test
    fun smokeFilterEngineBlocks() {
        val fe = com.turbodl.adblock.FilterEngine()
        val added = fe.parse(
            "||ads.smoke-example.test^\n||track.smoke-example.test^\$script")
        assertTrue("debe añadir al menos 2 reglas", added >= 2)
        assertTrue(fe.shouldBlock("https://ads.smoke-example.test/ad.js",
            "https://pagina-smoke.test/", "script"))
        assertFalse(fe.shouldBlock("https://pagina-smoke.test/style.css",
            "https://pagina-smoke.test/", "stylesheet"))
    }
}
