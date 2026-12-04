// 5.0 (KMP F2): :core:storage — capa de datos compartida.
// La SQL escrita a mano se queda TAL CUAL (funciona en el SQLite del
// framework y en sqlite-jdbc); lo único por plataforma es el driver:
// androidMain envuelve SQLiteOpenHelper y jvmMain envuelve JDBC
// (org.xerial:sqlite-jdbc, el mismo SQLite de verdad para el escritorio F5).
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
}

kotlin {
    androidTarget()
    jvm() // escritorio Linux/Windows (F5): driver JDBC probado en jvmTest

    // KGP 2.4 sin esto compila a bytecode 21 (JDK por defecto) y la
    // transform Dexing de AGP 8.5 falla ("Type sort is not supported").
    // La app compila a 1.8: los módulos se alinean con ella.
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) } }
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) } }

    sourceSets {
        val jvmShared by creating { dependsOn(commonMain.get()) }
        getByName("androidMain") { dependsOn(jvmShared) }
        getByName("jvmMain") {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.org.json)       // org.json del framework en Android
                implementation(libs.sqlite.jdbc)    // SQLite real para el escritorio
            }
        }
        getByName("jvmTest").dependencies {
            implementation(libs.junit)
        }
        commonMain.dependencies {
            // modelos (Task) del núcleo de dominio
            api(project(":core:domain"))
        }
    }
}

android {
    namespace = "com.turbodl.core.storage"
    compileSdk = 34
    defaultConfig {
        minSdk = 26 // igual que :app (norma del proyecto)
    }
}
