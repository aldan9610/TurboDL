// 5.0 (KMP F1): :core:common — utilidades compartidas (logging, buffers).
// DevLog es Kotlin puro: vive en commonMain y compila para ambos targets.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
}

kotlin {
    androidTarget()
    jvm() // escritorio Linux/Windows (F5)

    // KGP 2.4 sin esto compila a bytecode 21 y la transform Dexing de
    // AGP 8.5 falla; la app compila a 1.8 — los módulos se alinean.
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) } }
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) } }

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
