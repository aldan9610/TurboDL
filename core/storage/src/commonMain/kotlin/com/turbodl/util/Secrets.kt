package com.turbodl.util

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifrado de credenciales guardadas (requisito 4.0): AES-256-GCM con la
 * clave dentro del almacén seguro de la plataforma — en Android el
 * AndroidKeyStore (no sale del dispositivo); en escritorio una clave
 * aleatoria en ~/.turbodl/secret.key con permisos 600 (ver actual).
 * Formato en disco idéntico al de la 4.19.1 ("base64(iv):base64(blob)" y
 * el prefijo "P" de fallback), de modo que las bases existentes abren
 * igual en las dos plataformas.
 */
object Secrets {

    /** cifrar texto -> "base64(iv):base64(blob)" */
    fun encrypt(plain: String): String {
        try {
            val k = secretsKey() ?: throw IllegalStateException("sin clave")
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, k)
            val blob = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            return Base64.getEncoder().encodeToString(c.iv) + ":" +
                Base64.getEncoder().encodeToString(blob)
        } catch (e: Exception) {
            // almacén roto: base64 plano por instalación (menos seguro,
            // pero el guardado sigue funcionando y se distingue por "P")
            return "P" + Base64.getEncoder().encodeToString(
                plain.toByteArray(Charsets.UTF_8))
        }
    }

    /** descifrar el formato de encrypt; null si no se pudo */
    fun decrypt(stored: String): String? {
        try {
            if (stored.startsWith("P")) {
                return String(Base64.getDecoder().decode(stored.substring(1)))
            }
            val i = stored.indexOf(':')
            if (i <= 0) return null
            val iv = Base64.getDecoder().decode(stored.substring(0, i))
            val blob = Base64.getDecoder().decode(stored.substring(i + 1))
            val k = secretsKey() ?: return null
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv))
            return String(c.doFinal(blob), Charsets.UTF_8)
        } catch (e: Exception) {
            return null
        }
    }
}

/** Clave AES-256 de la plataforma; null si no está disponible. */
internal expect fun secretsKey(): SecretKey?
