#!/data/data/com.termux/files/usr/bin/bash
# Instala el detector de estafas (Haskell) en Android con Termux.
# GHC se instala dentro de un Ubuntu que corre en Termux con proot-distro.
#
# Deja dos comandos:
#   detector            el programa de consola (menú 1, 2, 3, 4)
#   detector-servidor   el motor para la app de Android (escucha en 127.0.0.1:8077)
#
# Uso:  bash instalar.sh
set -e

DIR="$(cd "$(dirname "$0")/.." && pwd)"
if [ ! -f "$DIR/detector-estafas/Main.hs" ]; then
  echo "No encuentro detector-estafas/Main.hs junto a la carpeta termux."
  echo "Descomprime todo el zip y vuelve a correr este script."
  exit 1
fi

echo "== 1/6 Actualizando Termux =="
apt update
apt -y -o Dpkg::Options::="--force-confnew" upgrade
apt -y install proot-distro

echo "== 2/6 Instalando Ubuntu dentro de Termux =="
if proot-distro login ubuntu -- true 2>/dev/null; then
  echo "Ubuntu ya estaba instalado."
else
  proot-distro install ubuntu
fi

echo "== 3/6 Instalando GHC y socat (puede tardar 10 a 20 minutos) =="
proot-distro login ubuntu -- bash -c "apt update && DEBIAN_FRONTEND=noninteractive apt install -y ghc socat"

echo "== 4/6 Copiando el proyecto =="
if ! proot-distro login ubuntu --bind "$DIR/detector-estafas:/mnt/detector" -- bash -c \
  "rm -rf /root/detector-estafas && cp -r /mnt/detector /root/detector-estafas"; then
  ROOTFS="$PREFIX/var/lib/proot-distro/installed-rootfs/ubuntu"
  rm -rf "$ROOTFS/root/detector-estafas"
  cp -r "$DIR/detector-estafas" "$ROOTFS/root/detector-estafas"
fi

echo "== 5/6 Compilando el programa y el servidor =="
proot-distro login ubuntu -- bash -c "cd /root/detector-estafas && export LANG=C.UTF-8 \
  && ghc -O -outputdir build Main.hs -o detector \
  && ghc -O -outputdir build-api Servidor.hs -o detector-api"

echo "== 6/6 Corriendo las pruebas =="
proot-distro login ubuntu -- bash -c "cd /root/detector-estafas && export LANG=C.UTF-8 && runghc Pruebas.hs"

cat > "$PREFIX/bin/detector" <<'FIN'
#!/data/data/com.termux/files/usr/bin/bash
exec proot-distro login ubuntu -- bash -c "cd /root/detector-estafas && export LANG=C.UTF-8 && ./detector"
FIN

cat > "$PREFIX/bin/detector-servidor" <<'FIN'
#!/data/data/com.termux/files/usr/bin/bash
# Motor en Haskell para la app de Android. Deja Termux abierto mientras lo usas.
termux-wake-lock 2>/dev/null || true
echo "Motor en Haskell escuchando en http://127.0.0.1:8077"
echo "Prueba en el navegador del celular: http://127.0.0.1:8077/estado"
echo "Para detenerlo: Ctrl+C (en Termux, Ctrl es la tecla de volumen bajo)."
exec proot-distro login ubuntu -- socat TCP-LISTEN:8077,bind=127.0.0.1,reuseaddr,fork \
  EXEC:/root/detector-estafas/detector-api
FIN

chmod +x "$PREFIX/bin/detector" "$PREFIX/bin/detector-servidor"

echo ""
echo "Listo."
echo "  Programa de consola:          detector"
echo "  Motor para la app de Android: detector-servidor"
