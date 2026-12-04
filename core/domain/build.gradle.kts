// 5.0 (KMP F1): :core:domain — modelos y lógica de dominio compartida.
// Norma KMP del plan: commonMain solo Kotlin puro; jvmShared concentra lo
// que depende de JVM (org.json en Task, javax.crypto en Otp, java.util.Base64
// en Schemes) y compila para los DOS targets JVM (Android y escritorio).
// Si algún día se añade iOS, la frontera a reescribir es exactamente jvmShared.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
}

kotlin {
    androidTarget()
    jvm() // escritorio Linux/Windows (F5); valida ya la portableidad JVM

    sourceSets {
        val jvmShared by creating { dependsOn(commonMain.get()) }
        getByName("androidMain") { dependsOn(jvmShared) }
        getByName("jvmMain") {
            dependsOn(jvmShared)
            dependencies {
                // org.json solo para el target JVM de escritorio: en Android
                // la clase la aporta el framework (android.jar), sin duplicar.
                implementation(libs.org.json)
            }
        }
        getByName("jvmTest").dependencies {
            implementation(libs.junit)
        }
    }
}

android {
    namespace = "com.turbodl.core.domain"
    compileSdk = 34
    defaultConfig {
        minSdk = 26 // igual que :app (norma del proyecto)
    }
}
