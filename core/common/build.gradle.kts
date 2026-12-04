// 5.0 (KMP F1): :core:common — utilidades compartidas (logging, buffers).
// DevLog es Kotlin puro: vive en commonMain y compila para ambos targets.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
}

kotlin {
    androidTarget()
    jvm() // escritorio Linux/Windows (F5)

    sourceSets {
        // commonMain: DevLog (Kotlin puro). jvmShared llegará en F3 con
        // CrashLog y Updater (API de GitHub Releases).
    }
}

android {
    namespace = "com.turbodl.core.common"
    compileSdk = 34
    defaultConfig {
        minSdk = 26 // igual que :app (norma del proyecto)
    }
}
