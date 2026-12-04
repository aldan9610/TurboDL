import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 5.0 (KMP F3): :core:transfer — el motor de descargas compartido.
// Los descargadores (HTTP/FTP/HLS/DASH, subtítulos, fusión) son JVM puro:
// viven en jvmShared y compilan para Android y escritorio con el MISMO
// código. Lo único que depende de la plataforma entra por [EngineHost]
// (notificaciones, carpetas, SAF, proxies, sesión torrent) y se declara en
// :app (Android) y en :desktop (escritorio).
//
// BitTorrent: jlibtorrent (API) por dos vías — en Android el jar vendido de
// app/libs (nativos en jniLibs de :app); en escritorio el artefacto de Maven
// (com.frostwire:jlibtorrent, solo API: SIN nativos linux publicados, la UI
// de escritorio bloquea torrent con mensaje claro hasta que FrostWire
// publique nativos glibc).
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
}

kotlin {
    androidTarget()
    jvm()

    // KGP 2.4 sin esto compila a bytecode 21 y la transform Dexing de
    // AGP 8.5 falla; la app compila a 1.8 — los módulos se alinean.
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) } }
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) } }

    sourceSets {
        val jvmShared by creating { dependsOn(commonMain.get()) }
        // jars vendidos que el motor usa en los DOS targets: parsers
        // m3u8/DASH/MP4 (compilados aquí a bytecode 8 — KGP no compila
        // .java en source sets intermedios; fuentes en parsers/) y la
        // fusión mp4 (isoparser/muxer/slf4j/aspectjrt, los mismos jars
        // vendidos de :app/libs)
        val vendado = fileTree("${rootProject.projectDir}/core/transfer/libs") {
            include("turbodl-parsers.jar")
        }
        val fusion = fileTree("${rootProject.projectDir}/app/libs") {
            include("isoparser.jar", "muxer.jar", "slf4j-api.jar", "aspectjrt.jar")
        }
        getByName("androidMain") {
            dependsOn(jvmShared)
            dependencies {
                // jlibtorrent API vendida (la del AAR de :app); los nativos
                // Android siguen en jniLibs de :app, como siempre.
                implementation(fileTree("${rootProject.projectDir}/app/libs") {
                    include("jlibtorrent.jar")
                })
                api(vendado)
                implementation(fusion)
            }
        }
        getByName("jvmMain") {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.org.json)      // org.json del framework en Android
                api(libs.jlibtorrent)    // API jlibtorrent (sin nativos linux): EngineHost expone SessionManager
                api(vendado)
                implementation(fusion)
            }
        }
        getByName("jvmTest").dependencies {
            implementation(libs.junit)
        }
        commonMain.dependencies {
            // Task/St/Kind y Db (los firma EngineHost)
            api(project(":core:domain"))
            api(project(":core:storage"))
        }
    }
}

android {
    namespace = "com.turbodl.core.transfer"
    compileSdk = 34
    defaultConfig {
        minSdk = 26 // igual que :app (norma del proyecto)
    }
}
