# Firma digital, actualizaciones y compromiso de clave — TurboDL

Documento operativo para el titular del proyecto (rec. 10 del análisis de
la 4.19). Resume las reglas de firma que ya cumple la app, inventaria los
certificados, y deja por escrito el **runbook** para el día en que la
clave se vea comprometida (mejor escribirlo antes de necesitarlo).

## 1. Reglas vigentes (verificadas en build.gradle / manifest)

- **Una sola firma para todas las distribuciones** (release y debug comparten
  keystore desde la 4.2.4): el auto-actualizador y la instalación manual
  actualizan sin desinstalar, porque Android exige firma idéntica.
- Keystore `app/turbo.keystore` (alias `turbo`) **committeado en el repo**
  con contraseña de keystore y de clave visibles en `build.gradle`
  (`turbodl2026`). Es una decisión de transparencia deliberada: la app se
  distribuye sin Play Store y cualquiera puede reproducir el APK. El
  "secreto" no es la clave; es la continuidad de la cadena de confianza
  (ver § 5).
- `minSdk 26` / `targetSdk 34` / `versionCode monótono` (38 en la 4.19);
  el auto-actualizador compara versionCode, nunca versionName.
- v1+v2 signing schemes activos por defecto de AGP (apksigner verifica
  ambos; no desactivar v2 por compatibilidad).

## 2. Inventario

| Campo | Valor |
|---|---|
| Keystore | `app/turbo.keystore` (vendido en el repo) |
| Alias / contraseñas | `turbo` / `turbodl2026` (build.gradle) |
| Algoritmo | RSA (por defecto AGP, validado por apksigner) |
| versionCode actual | 38 (versionName 4.19) |
| Certificado SHA-256 | `10bb4b2b6fead0edbb7368905e0986c46ff3d1a728b0f082f901607d1631238b` (anotado al compilar la 4.19 en este análisis) |
| APK de referencia | `TurboDL-4.19.apk`, SHA-256 `72ec784a48bc0f380b3c987fd35697a114f1630344f1f0f101df93a2895540b7` |

## 3. Registro de certificados por versión (continuidad de firma)

| Versión | versionCode | Certificado SHA-256 | Nota |
|---|---|---|---|
| 4.2.4 – 4.13 | 27–32 | `10bb4b2b…1238b` | idéntico (continuidad declarada en README; verificar contra un APK de Release si se necesita prueba) |
| 4.14 | 33 | `10bb4b2b…1238b` | misma clave |
| 4.15 | 34 | `10bb4b2b…1238b` | misma clave |
| 4.16 | 35 | `10bb4b2b…1238b` | misma clave |
| 4.17 | 36 | `10bb4b2b…1238b` | misma clave |
| 4.18 | 37 | `10bb4b2b…1238b` | misma clave |
| 4.19 | 38 | `10bb4b2b…1238b` (anotado al compilar la 4.19 en este análisis) | misma clave |

> Regla: CADA release nuevo debe añadir una fila y anotar el hash del
> certificado con el que se compiló (`apksigner verify --print-certs`).
> Si algún día difiere, es una rotación (§ 5.4) y requiere aviso a
> usuarios (§ 6).

## 4. Compromiso SOSPECHADO de la clave (runbook)

La clave es pública (viaja en el repo) — un "compromiso" de la clave en sí
no añade poder al atacante: **el riesgo real es el REEMPLAZO del APK en
canales externos** (mirror malicioso, re-packaging). Qué hacer:

1. **No rotar por pánico**: rotar el certificado rompe la actualización
   sin desinstalar para TODOS los usuarios existentes (Android rechaza el
   APK con firma distinta). Solo se rota si el repo/keystore deja de ser
   de confianza (p. ej. control del repo perdido).
2. **Canal oficial**: comprobar que el último release en GitHub corresponde
   al commit firmado del repo (comparar SHA-256 del APK con el § 3).
3. Si circula un APK firmado con ESTE certificado pero publicado fuera del
   canal oficial: avisar (§ 6) que el APK oficial es solo GitHub Releases
   (+ espejo Codeberg) y dar el hash SHA-256 de referencia.
4. **Rotación real** (solo si se pierde la confianza en la clave):
   - bump de versionCode, nueva keystore, nuevo alias;
   - subir versionName mayor para que sea visible;
   - publicar release "especial" explicando que hay que DESINSTALAR la
     versión anterior e instalar la nueva (única vía sin Play Store);
   - añadir fila al § 3 con el nuevo hash y marcar la brecha.

## 5. Plantilla de aviso a usuarios (actualización / cambio de firma)

```text
TurboDL <versión> — aviso importante sobre la instalación

- Descarga el APK SOLO desde: https://github.com/aldan9610/TurboDL/releases
  (espejo: https://codeberg.org/seguridad-social/TurboDL)
- El APK oficial se firma con el certificado de siempre; puedes
  comprobarlo con: apksigner verify --print-certs TurboDL-<versión>.apk
- Certificado SHA-256 (todas las versiones desde 4.2.4):
  10bb4b2b6fead0edbb7368905e0986c46ff3d1a728b0f082f901607d1631238b
- Si una actualización falla con "app no instalada" / firma distinta,
  NO es el APK oficial o cambió el canal: compara el hash antes de
  desinstalar nada.
```

## 6. Checklist de publicación de una versión

- [ ] `versionCode +1` y `versionName` en `app/build.gradle`.
- [ ] `./gradlew testDebugUnitTest` en verde (cifra actualizada en README).
- [ ] `./gradlew assembleRelease` sin warnings nuevos de R8.
- [ ] `apksigner verify --print-certs app/build/outputs/apk/release/TurboDL-*.apk`
      → el hash coincide con § 3; añadir la fila de la versión.
- [ ] RELEASE_NOTES.md: sección de la versión (patrón actual).
- [ ] README: badge + sección "Novedades" + cifra de tests.
- [ ] TERCEROS.md: revisar si cambió alguna dependencia (procedimiento § 4).
- [ ] Release de GitHub con el APK adjunto + tag `vX.Y`.
- [ ] (Trimestral) revisar PRs de Dependabot pendientes y targetSdk:
      ver `.github/dependabot.yml` y su nota de revisión manual.

## 7. Mantenimiento trimestral (fuera de Dependabot)

- `app/libs/` (AARs/jars vendidos): verificar versiones nuevas upstream,
  licencias y obligaciones LGPL del motor Brave (`TERCEROS.md`).
- `targetSdk`: subir solo tras probar el flujo completo en un dispositivo
  real (descarga HLS+DASH, torrent, bóveda, navegador).
- Listas de filtros: las actualiza el motor en el dispositivo; revisar el
  catálogo (`AdblockCatalog`) si alguna fuente cambia de URL.
- Fork Brave (reaver961025/AdblockAndroid): mirar releases upstream;
  actualizar = re-vender AAR + cumplir § 3 de TERCEROS.md.
