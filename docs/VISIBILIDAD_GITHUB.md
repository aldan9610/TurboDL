# Visibilidad del repositorio en GitHub — comandos exactos

La visibilidad pública de un repo no se juega solo en el README: GitHub
muestra la **descripción**, los **topics** y la ficha social en la búsqueda
y en las recomendaciones. En la 4.19 el repo estaba sin descripción y con
cabecera de README antigua ("TurboDL 4.7"). Este documento fija la
configuración recomendada y los comandos EXACTOS para aplicarla con `gh`
(GitHub CLI, una sola vez).

## 1. Descripción del repo (una línea, sale en la búsqueda)

```bash
gh repo edit --description "Gestor de descargas para Android: HTTP/HLS/DASH/BitTorrent/FTP + navegador con bloqueador de anuncios (motor Brave), bóveda 2FA y notas — gratis, sin anuncios"
```

## 2. Topics (máx. 20, la búsqueda por topic es la más rentable)

```bash
gh repo edit --add-topic android --add-topic download-manager \
  --add-topic kotlin --add-topic bittorrent --add-topic magnet \
  --add-topic hls --add-topic dash --add-topic ftp \
  --add-topic webview --add-topic adblock --add-topic adblocker \
  --add-topic browser --add-topic password-manager \
  --add-topic totp --add-topic dark-theme --add-topic foss
```

## 3. Descripción social / ficha

- **Website**: el README enlaza el espejo de Codeberg; ponerlo como website
  del repo ayuda al clic desde la ficha:
  ```bash
  gh repo edit --homepage "https://codeberg.org/seguridad-social/TurboDL"
  ```
- **Releases visibles**: mantener el patrón "una tag = un release con APK
  adjunto y notas completas" (RELEASE_NOTES.md por sección). Los badges
  del README apuntan a `../../releases`.
- **README badges**: release, API, licencia, tests y lenguaje — ya
  presentes en la cabecera; verificar que "tests" refleje la cifra real
  de la última suite (en la 4.19: 224).

## 4. Checklist de revisión después de cada release

- [ ] La cabecera del README dice la versión nueva (badge + texto).
- [ ] La sección "Novedades X.Y" del README resume lo nuevo; el detalle
      completo está en RELEASE_NOTES.md.
- [ ] TERCEROS.md refleja las dependencias reales (si se vendió/actualizó
      alguna lib, actualizar fila y licencia).
- [ ] Los topics siguen siendo relevantes (no acumular osos de temporada).
- [ ] `gh repo view --json description,repositoryTopics` y comparar.
- [ ] El APK del release está firmado con el certificado de siempre
      (ver `docs/FIRMA_Y_ACTUALIZACION.md`) y el tamaño es el esperado.

## 5. Lo que NO toca la visibilidad (y no debe hacerse por SEO)

- No inflar topics con tecnologías que no usa (Rust, Flutter...).
- No mencionar en la descripción sitios de los que descarga el usuario ni
  garantías absolutas de elusión de restricciones: describe funciones.
- La descripción en español está bien: la audiencia natural de la app lo
  es; GitHub indexa ambos idiomas igual.
