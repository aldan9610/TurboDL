package com.turbodl.db

/**
 * Esquema de turbodl.db (versión 5, sin cambios respecto a la 4.19.1).
 * La SQL es idéntica a la que tenía Db.kt en :app — solo se extrae aquí
 * para que Android y escritorio compartan creación y migraciones.
 */
object DbSchema : Schema {
    override val version = 5

    override fun onCreate(d: DatabaseDriver) {
        d.exec(
            "CREATE TABLE tasks(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "url TEXT, kind INTEGER, name TEXT, dir TEXT, file TEXT," +
                "total INTEGER, done INTEGER, state INTEGER, error TEXT," +
                "headers TEXT, segs TEXT, extra TEXT, time INTEGER)"
        )
        d.exec(SQL_HISTORY)
        d.exec(SQL_CREDS)
        d.exec(SQL_VAULT)
        d.exec(SQL_VAULT_GRP)
    }

    override fun onUpgrade(d: DatabaseDriver, oldV: Int, newV: Int) {
        // v2: historial de paginas del navegador
        if (oldV < 2) d.exec(SQL_HISTORY)
        // v3: historial por usuario + credenciales cifradas
        if (oldV < 3) {
            try { d.exec("ALTER TABLE history ADD COLUMN user TEXT DEFAULT 'main'") } catch (e: Exception) { }
            try { d.exec(SQL_CREDS) } catch (e: Exception) { }
        }
        // v4 (4.6): bóveda de credenciales estilo KeePassXC + OTP (TOTP/HOTP).
        // Las contraseñas y los secrets OTP se guardan cifrados con Secrets
        // (AES-256-GCM, clave en AndroidKeyStore), igual que la tabla creds.
        if (oldV < 4) {
            try { d.exec(SQL_VAULT) } catch (e: Exception) { }
        }
        // v5 (4.12): carpetas anidadas en la bóveda (estilo grupos de
        // KeePassXC). Cada entrada apunta a su carpeta (grp, 0 = raíz) y
        // cada carpeta apunta a su padre (parent, 0 = raíz): árbol de
        // profundidad libre. Las entradas y carpetas preexistentes quedan
        // en la raíz sin tocar nada.
        if (oldV < 5) {
            try { d.exec("ALTER TABLE vault ADD COLUMN grp INTEGER DEFAULT 0") } catch (e: Exception) { }
            try { d.exec(SQL_VAULT_GRP) } catch (e: Exception) { }
        }
    }

    private const val SQL_HISTORY =
        "CREATE TABLE history(" +
        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
        "url TEXT, title TEXT, time INTEGER, user TEXT DEFAULT 'main')"

    // credenciales de inicio de sesion (la contraseña via cifrada con
    // Secrets: AES-256-GCM, clave en el AndroidKeyStore)
    private const val SQL_CREDS =
        "CREATE TABLE creds(" +
        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
        "user TEXT, host TEXT, username TEXT, secret TEXT," +
        "never INTEGER DEFAULT 0, time INTEGER)"

    // 4.6: bóveda de credenciales estilo KeePassXC con OTP.
    //   user     — sandbox de usuario (igual que creds/history).
    //   title    — nombre de la entrada ("Gmail", "GitHub"...).
    //   username — usuario/email para autenticarse.
    //   password — contraseña cifrada con Secrets (vacía si no aplica).
    //   url      — sitio web asociado (opcional).
    //   otpcfg   — config OTP serializada por Otp.Cfg.encode() (vacío si
    //              la entrada no tiene 2FA). Ej: "totp|SHA1|6|30|0|0".
    //   otpkey   — secret OTP cifrado con Secrets (Base32/hex/plain antes
    //              de cifrar). Vacío si no hay OTP.
    //   notes    — notas libres (texto plano; para secret sensible
    //              conviene usar el campo password).
    //   time     — timestamp de creación/edición.
    private const val SQL_VAULT =
        "CREATE TABLE vault(" +
        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
        "user TEXT, title TEXT, username TEXT, password TEXT," +
        "url TEXT, otpcfg TEXT, otpkey TEXT, notes TEXT, time INTEGER," +
        "grp INTEGER DEFAULT 0)"

    // 4.12: carpetas de la bóveda (grupos anidados estilo KeePassXC).
    //   user   — sandbox de usuario (igual que vault).
    //   name   — nombre de la carpeta ("Bancos", "Trabajo"...).
    //   parent — id de la carpeta contenedora (0 = raíz). Carpetas
    //            dentro de carpetas a profundidad libre; la UI evita
    //            ciclos al mover (no puede una carpeta moverse a un
    //            descendiente propio).
    private const val SQL_VAULT_GRP =
        "CREATE TABLE vault_grp(" +
        "id INTEGER PRIMARY KEY AUTOINCREMENT," +
        "user TEXT, name TEXT, parent INTEGER DEFAULT 0, time INTEGER)"
}

/**
 * Esquema de browser4.db (notas y páginas guardadas, versión 2 — igual
 * que NotesDb.kt en :app desde la 4.17).
 */
object NotesSchema : Schema {
    override val version = 2

    override fun onCreate(d: DatabaseDriver) {
        d.exec("CREATE TABLE notes(" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "title TEXT, body TEXT, url TEXT, time INTEGER," +
            "color INTEGER DEFAULT 0, kind INTEGER DEFAULT 0," +
            "pinned INTEGER DEFAULT 0, deleted INTEGER DEFAULT 0," +
            "created INTEGER DEFAULT 0, items TEXT DEFAULT '')")
        d.exec("CREATE TABLE saved(" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "url TEXT, title TEXT, path TEXT, size INTEGER, time INTEGER)")
    }

    override fun onUpgrade(d: DatabaseDriver, oldV: Int, newV: Int) {
        // v1 → v2: columnas del módulo de notas avanzado (4.17). ALTER
        // TABLE con defaults: las filas existentes quedan color=0
        // (naranja), kind=0 (texto), no fijadas, no borradas.
        if (oldV < 2) {
            d.exec("ALTER TABLE notes ADD COLUMN color INTEGER DEFAULT 0")
            d.exec("ALTER TABLE notes ADD COLUMN kind INTEGER DEFAULT 0")
            d.exec("ALTER TABLE notes ADD COLUMN pinned INTEGER DEFAULT 0")
            d.exec("ALTER TABLE notes ADD COLUMN deleted INTEGER DEFAULT 0")
            d.exec("ALTER TABLE notes ADD COLUMN created INTEGER DEFAULT 0")
            d.exec("ALTER TABLE notes ADD COLUMN items TEXT DEFAULT ''")
        }
    }
}
