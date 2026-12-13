import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// 5.0 (KMP F5): :desktop — TurboDL para escritorio Linux/Windows en Compose
// Multiplatform. Consume el MISMO núcleo que Android (:core:transfer para
// descargar, :core:storage con SQLite vía JDBC, :core:domain con modelos y
// OTP, :core:common). El navegador queda en Android: es WebView.
//
// Empaquetado: jpackage (JDK 21) produce el .deb/.rpm con runtime propio.
// Para Ubuntu 22.04 (glibc 2.35): el binario se enlaza contra el glibc del
// sistema que compila (2.28 aquí, más viejo que 2.35): compatible hacia delante.
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    // Escritorio puro: bytecode 21 OK (no pasa por D8/AGP)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":core:transfer"))
    implementation(project(":core:storage"))
    implementation(project(":core:domain"))
    implementation(project(":core:common"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    // 5.2 (F1): navegador de escritorio — JCEF (Chromium embebido) vía
    // jcefmaven; el jar de natives linux-amd64 entra en el classpath para
    // extraerlo OFFLINE (nunca descarga en runtime).
    implementation(libs.jcefmaven)
    implementation("me.friwi:jcef-natives-linux-amd64:jcef-17e805a+cef-152.0.6+g708dc14+chromium-152.0.7977.83")
    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "com.turbodl.desktop.MainKt"
        nativeDistributions {
            // .deb (Ubuntu/Debian) + app-image (carpeta autocontenida con
            // runtime: funciona en cualquier distro). Rpm se puede añadir
            // donde haya rpmbuild.
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "TurboDL"
            packageVersion = "5.2.0"
            description = "TurboDL — gestor de descargas y navegador para escritorio (HTTP/FTP/HLS/DASH, notas, bóveda)"
            vendor = "TurboDL"
            // los datos van a ~/.turbodl (bd, caché) y ~/Downloads/TurboDL
            linux {
                menuGroup = "Network"
                shortcut = true
            }
            windows {
                menuGroup = "Network"
                dirChooser = true
            }

            // 5.2: módulos del runtime empaquetado — java.sql (JDBC SQLite,
            // el motor de bd), jdk.unsupported (sun.misc: JOGL/CEF nativo),
            // java.management; jpackage por defecto recorta demasiado y la
            // app moría con NoClassDefFoundError: java/sql/DriverManager.
            modules("java.sql", "jdk.unsupported", "java.management")

            // 5.2: CEF en modo windowed accede a internals de sun.awt (JDK16+)
            jvmArgs("--add-opens", "java.desktop/sun.awt=ALL-UNNAMED")
        }
    }
}
