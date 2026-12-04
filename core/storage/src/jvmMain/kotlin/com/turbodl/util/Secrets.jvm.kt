package com.turbodl.util

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Actual escritorio: clave AES-256 aleatoria generada en el primer uso y
 * guardada en ~/.turbodl/secret.key con permisos 600 (solo el usuario).
 * No hay KeyStore de hardware en un escritorio: el fichero con permisos
 * estrictos es la práctica estándar (mismo modelo que ~/.ssh/id_rsa).
 */
internal actual fun secretsKey(): SecretKey? {
    return try {
        val dir = File(System.getProperty("user.home"), ".turbodl")
        val f = File(dir, "secret.key")
        if (f.isFile) {
            val raw = Base64.getDecoder().decode(f.readText().trim())
            if (raw.size == 32) return SecretKeySpec(raw, "AES")
        }
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256)
        val key = kg.generateKey()
        if (!dir.isDirectory) {
            dir.mkdirs()
            try {
                Files.setPosixFilePermissions(dir.toPath(),
                    PosixFilePermissions.fromString("rwx------"))
            } catch (e: Exception) { /* FS sin POSIX: sigue, con permisos por defecto */ }
        }
        f.writeText(Base64.getEncoder().encodeToString(key.encoded))
        try {
            Files.setPosixFilePermissions(f.toPath(),
                PosixFilePermissions.fromString("rw-------"))
        } catch (e: Exception) { }
        key
    } catch (e: Exception) {
        null
    }
}
