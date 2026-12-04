#!/bin/bash
# 5.0 (KMP F5): empaqueta el app-image de Compose Desktop como .deb
# para Ubuntu/Debian SIN fakeroot (jpackage lo exige y no siempre está;
# dpkg-deb --root-owner-group da propietario root correcto directamente).
# Uso: bash desktop/packaging/build-deb.sh
set -e
cd "$(dirname "$0")/../.."   # raíz del repo

IMG=desktop/build/compose/binaries/main/app/TurboDL
if [ ! -d "$IMG" ]; then
  echo "== falta el app-image: genera con :desktop:packageDistributionForCurrentOS =="
  exit 1
fi

ROOT=desktop/build/debroot
VERSION=$(grep packageVersion desktop/build.gradle.kts | sed 's/.*"\(.*\)"/\1/')
rm -rf "$ROOT"
mkdir -p "$ROOT/opt/turbodl" "$ROOT/usr/bin" "$ROOT/usr/share/applications" \
         "$ROOT/usr/share/icons/hicolor/128x128/apps" "$ROOT/DEBIAN"

cp -a "$IMG/." "$ROOT/opt/turbodl/"
ln -s /opt/turbodl/bin/TurboDL "$ROOT/usr/bin/turbodl"

cat > "$ROOT/DEBIAN/control" <<EOF
Package: turbodl
Version: $VERSION
Section: net
Priority: optional
Architecture: amd64
Depends: libgtk-3-0, libgl1
Maintainer: TurboDL <aldan9610@users.noreply.github.com>
Description: TurboDL — gestor de descargas para escritorio
 HTTP/FTP/HLS/DASH con reanudación, subtítulos, notas, bóveda con OTP
 e historial. Núcleo compartido con la app Android (Kotlin
 Multiplatform). Runtime Java incluido; no requiere dependencias
 de datos además de GTK3 y OpenGL.
EOF

cat > "$ROOT/usr/share/applications/turbodl.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=TurboDL
GenericName=Gestor de descargas
Comment=Descargas HTTP/FTP/HLS/DASH, notas y bóveda
Exec=/opt/turbodl/bin/TurboDL
Icon=turbodl
Terminal=false
Categories=Network;FileTransfer;
StartupWMClass=TurboDL
EOF

# icono 128x128 (flecha de descarga naranja sobre azul oscuro, estilo de la app)
python3 - <<'PYEOF'
from PIL import Image, ImageDraw
img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rounded_rectangle([8, 8, 120, 120], radius=24, fill=(17, 45, 78, 255))       # azul
d.rounded_rectangle([34, 22, 94, 62], radius=8, fill=(255, 152, 0, 255))        # naranja
d.polygon([(44, 70), (84, 70), (64, 98)], fill=(255, 255, 255, 255))           # flecha
d.rectangle([44, 100, 84, 108], fill=(255, 255, 255, 255))
img.save("desktop/build/debroot/usr/share/icons/hicolor/128x128/apps/turbodl.png")
PYEOF

OUT=desktop/build/distributions
mkdir -p "$OUT"
dpkg-deb --root-owner-group --build "$ROOT" "$OUT/turbodl_${VERSION}_amd64.deb"
echo "== .deb generado =="
dpkg-deb -I "$OUT/turbodl_${VERSION}_amd64.deb" | head -12
ls -la "$OUT"
