#!/bin/bash
# Bloque 32: capturas puntuales de Mirage Glass. Personalización → Temas premium hasta abajo (¿se ve la tarjeta de
# Mirage Glass?, r2: la fila 4 quedaba de 1 px), con un tema gratis y con Mirage puesto. Uso: bloque32.sh API APK CARPETA
API=$1; APK=$2; OUT=$3; mkdir -p $OUT
PKG=com.stradaos.launcher.debug
ACT=$PKG/com.stradaos.launcher.Main
adb wait-for-device
for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break; sleep 3; done
sleep 15
adb shell input keyevent 82 || true
if [ "$API" -ge 18 ]; then adb shell wm size 1024x600; adb shell wm density 160
else adb shell am display-size 1024x600; adb shell am display-density 160; fi
sleep 6
if [ "$API" -ge 23 ]; then adb install -r -g "$APK" | tail -1; else adb install -r "$APK" | tail -1; fi
shot() {
  rm -f /tmp/shot.png; rm -rf /tmp/emushot; mkdir -p /tmp/emushot
  adb shell screencap -p /data/local/tmp/s.png >/dev/null 2>&1 && adb pull /data/local/tmp/s.png /tmp/shot.png >/dev/null 2>&1
  if [ ! -s /tmp/shot.png ] || [ "$(stat -c %s /tmp/shot.png)" -lt 15000 ]; then
    adb emu screenrecord screenshot /tmp/emushot >/dev/null 2>&1; sleep 2
    f=$(ls -t /tmp/emushot/*.png 2>/dev/null | head -1)
    [ -n "$f" ] && cp "$f" /tmp/shot.png
  fi
  [ -s /tmp/shot.png ] && cp /tmp/shot.png "$OUT/$1.png" && echo "captura $1"
}
go() { adb shell am start -n $ACT --es prueba "$1" >/dev/null; sleep "${2:-5}"; }
down() { for k in 1 2 3 4 5 6; do adb shell input swipe 600 520 600 120 300; sleep 1; done; sleep 1; }
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 25
go idioma:es 6; go tema:oscuro 6; go tema-gratis:1 6
go pestana-temas:1 5; shot a01-premium-arriba
down; shot a02-premium-abajo
go vista-temas:v 5; down; shot a03-premium-vertical-abajo
go vista-temas:h 4
go tema-premium:mirage 8; shot b01-mirage-aplicado
down; shot b02-mirage-abajo
go inicio 5; shot b03-inicio
adb shell run-as $PKG cat files/fallos.txt > $OUT/fallos.txt 2>/dev/null
