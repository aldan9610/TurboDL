# TERCEROS.md — Licencias de código de terceros incluido

TurboDL redistribuye código de terceros en el APK (vendido en `app/libs/`
o resuelto por Gradle). Este fichero inventaria TODO ese código con su
licencia y fuente verificadas, y fija las obligaciones que el titular del
proyecto asume al redistribuirlo. Actualizado en la **4.19**
(versionCode 38).

## 1. Librerías vendidas en `app/libs/` (entran en el APK)

| Librería | Versión | Licencia | Fuente | Uso |
|---|---|---|---|---|
| `jlibtorrent.jar` | 1.2.0.18 | MIT | github.com/frostwire/frostwire-jlibtorrent | Motor BitTorrent (magnets, seeds; nativos libtorrent por ABI en `jniLibs`) |
| `ad-filter-release.aar` | v2.0.0 (fork) | LGPL-2.1 | github.com/reaver961025/AdblockAndroid (fork de Edsuns/AdblockAndroid) | Reglas/filtros del motor de bloqueo nativo Brave |
| `adblock-client-release.aar` | v2.0.0 (fork) | LGPL-2.1 | idem | Cliente del motor C++ (libadblock-client.so, 4 ABIs) |
| `isoparser.jar` | 1.9.56 | Apache-2.0 | github.com/sannies/mp4parser (org.mp4parser) | Lectura MP4 (fusión audio+vídeo, sondeos) |
| `muxer.jar` | 1.9.56 | Apache-2.0 | idem | Multiplexado MP4 |
| `jsoup.jar` | 1.17.2 | MIT | jsoup.org | Exportación de páginas a Markdown |
| `slf4j-api.jar` | 1.7.36 | MIT | slf4j.org | API de logging (requerida por jlibtorrent/isoparser) |
| `aspectjrt.jar` | 1.9.7 | EPL-1.0 | eclipse.org/aspectj | Runtime AspectJ (requerido por isoparser/muxer) |

> Versiones verificadas leyendo el `pom.properties`/`MANIFEST.MF` de cada
> jar vendido (no de documentación externa). La versión de jlibtorrent
> (1.2.0.18) consta en el comentario de `app/build.gradle`.

## 2. Dependencias resueltas por Gradle (entran en el APK)

Todas Apache-2.0 salvo indicación. El `gradlew` las descarga de Maven
Central / JitPack en la primera compilación.

| Librería | Versión | Licencia | Uso |
|---|---|---|---|
| `org.jetbrains.kotlin:kotlin-stdlib` | 1.9.24 | Apache-2.0 | Lenguaje |
| `androidx.media3:media3-*` (exoplayer, exoplayer-hls, exoplayer-dash, ui) | 1.3.1 | Apache-2.0 | Reproductor de vídeo |
| `androidx.webkit:webkit` | 1.11.0 | Apache-2.0 | ProxyController (proxy del navegador) |
| `androidx.work:work-runtime-ktx` | 2.9.1 | Apache-2.0 | Descarga/instalación de listas del motor Brave |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | 1.8.0 | Apache-2.0 | Dependencia del motor Brave |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.6.3 | Apache-2.0 | Estado de suscripciones del motor Brave |
| `com.jakewharton.timber:timber` | 5.0.1 | Apache-2.0 | Logging del motor Brave |
| `com.github.Edsuns:HttpRequest` | 0.2 | MIT | Descarga HTTP de las listas de filtros |

Solo TESTS (no entran en el APK): `junit:junit` 4.13.2 (EPL-1.0),
`org.robolectric:robolectric` 4.13 (MIT), `androidx.test:core` 1.6.1 y
`androidx.test.ext:junit` 1.2.1 (Apache-2.0), espresso/runner (Apache-2.0,
solo androidTest, rec. 9).

## 2b. Paquete de escritorio (entran en el .deb/tar.gz, 5.2)

El navegador de escritorio embebe **Chromium completo** vía JCEF. Cadena
de procedencia y licencias (verificadas en los artefactos instalados en
`~/.turbodl/cef` tras el primer arranque):

| Componente | Versión | Licencia | Fuente | Uso |
|---|---|---|---|---|
| `me.friwi:jcefmaven` | 152.0.6 | Apache-2.0 | github.com/jcefmaven/jcefmaven | Empaquetador/instalador offline de JCEF (extrae del classpath) |
| `me.friwi:jcef-api` | jcef 17e805a / cef 152.0.6 | BSD-3 | bitbucket.org/chromiumembedded/java-cef (commit 17e805a) | Bindings Java de CEF |
| `me.friwi:jcef-natives-linux-amd64` | jcef-17e805a+cef-152.0.6+chromium-152.0.7977.83 | BSD-3 | github.com/jcefmaven/jcefbuild (release 1.0.71) | Binarios nativos: Chromium 152.0.7977.83, jcef_helper, libcef.so |
| `org.jogamp.gluegen:gluegen-rt` + `org.jogamp.jogl:jogl-all` | v2.4.0 | BSD-2 (JOGL) / BSD-3 (GlueGen) | jogamp.org | Requeridos por jcefmaven (JOGL) |
| `com.google.code.gson:gson` | 2.11.0 | Apache-2.0 | Maven Central | build_meta.json del instalador |
| `org.apache.commons:commons-compress` | 1.28.0 | Apache-2.0 | Maven Central | Extracción del tarball natives |
| `commons-io:commons-io` | 2.20.0 | Apache-2.0 | Maven Central | Dependencia de compresión |
| `org.apache.commons:commons-lang3` | 3.18.0 | Apache-2.0 | Maven Central | Dependencia de compresión |

**Chromium embebido**: los binarios incluyen los avisos de licencia de
Chromium/CEF (`LICENSE.txt`, `gluegen.LICENSE.txt`, `jogl.LICENSE.txt`
dentro del bundle instalado). Chromium y sus dependencias internas
(Blink, Skia, v8, FFmpeg, etc.) se distribuyen bajo BSD-3-Clause y las
licencias de terceros de Chromium; los créditos completos están en el
visor interno `chrome://credits` del navegador embebido. El aviso "Chromium
powered" no es requerido pero se conserva el atributo en la UI de "Acerca
de" del navegador de la app.

**Nota de tamaño**: el bundle de natives pesa ~152 MB comprimido; se
extrae al directorio de datos del usuario (`~/.turbodl/cef`) en el primer
arranque y NO se redistribuye descomprimido dentro del paquete (el jar
va embebido y se extrae offline, sin descargas de red).

## 3. Motor de bloqueo nativo Brave — obligaciones LGPL-2.1

`ad-filter-release.aar` y `adblock-client-release.aar` son un **fork
LGPL-2.1** de [AdblockAndroid](https://github.com/Edsuns/AdblockAndroid)
mantenido en [reaver961025/AdblockAndroid](https://github.com/reaver961025/AdblockAndroid)
(v2.0.0), empaquetado como motor por defecto desde la 4.11
(`BraveEngine.kt` es el wrapper propio; el motor es código de terceros).

Al redistribuir TurboDL (Releases de GitHub, espejos, APKs) la LGPL-2.1
exige —requisitos que este proyecto asume—:

1. **Aviso de uso**: mencionar que el producto usa AdblockAndroid (fork
   LGPL-2.1) — cubierto por esta tabla y por la cabecera del README.
2. **Disponibilidad del fuente de la versión redistribuida**: enlazar al
   fork y a su etiqueta exacta; si el fork desaparece, publicar el fuente
   correspondiente en el mismo repositorio de distribución.
3. **Copia de la licencia**: dejar accesible el texto LGPL-2.1 junto a la
   distribución (esta sección enlaza el repo original, donde vive).
4. **No encubrir el origen**: conservar avisos de copyright internos de
   las AARs (no re-empaquetar borrando META-INF de atribución).
5. **Comunicar cambios**: si se modifica el fork, documentar que la
   versión vendida difiere del upstream (hoy: no se ha modificado su
   código fuente; solo se empaquetó la build publicada v2.0.0).

## 4. Procedimiento al actualizar una librería

1. Reemplazar el jar/aar en `app/libs/` (o la versión en `build.gradle`).
2. Verificar la versión REAL leyendo `pom.properties`/`MANIFEST.MF` del
   artefacto (no confiar en el nombre del fichero).
3. Confirmar la licencia en el repo upstream (badge/LICENSE) y actualizar
   la fila de este fichero.
4. Si es del motor Brave: re-evaluar la obligación de publicar fuentes
   (§ 3.2) y el diagnostico de bloqueo (regresión del escudo).
5. `./gradlew assembleRelease`, anotar el nuevo hash del certificado si
   cambia (no debe: ver `docs/FIRMA_Y_ACTUALIZACION.md`) y hacer release.
