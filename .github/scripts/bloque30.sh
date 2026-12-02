#!/bin/bash
# Bloque 30 r4 (diagnóstico): con el tema Cards y el panel del celular abierto sale una línea blanca vertical en x≈11
# (y una horizontal en el Picanto). Capturas variando cosas y la lista de vistas en esos puntos. Uso: bloque30.sh API APK CARPETA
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
vistas() {  # $1 nombre, $2.. puntos x,y
  n=$1; shift
  for p in "$@"; do adb logcat -c; go "vistas-en:$p" 2; echo "== $p" >> "$OUT/$n-vistas.txt"; adb logcat -d -s StradaVistas:I | grep StradaVistas >> "$OUT/$n-vistas.txt"; done
}
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 25
go idioma:es 6; go tema:oscuro 6; go tema-premium:cards 8; go inicio 4
shot a01-cards-inicio
vistas a01 11,300 11,100 300,40
go pref:link_on=true 6
adb forward tcp:47322 tcp:47322
echo v > /tmp/link-ctl
python3 .github/scripts/link-falso.py 127.0.0.1 47322 /tmp/link-ctl > $OUT/link-falso.txt 2>&1 &
LF=$!
sleep 12
go celular-panel 8; shot b01-panel
vistas b01 40,52 200,52 11,300 11,100
go celular-fondo:0 3; shot b02-sin-difuminado
go celular-fondo:1 2; go fondo-raiz:0 3; shot b03-sin-fondo-tema
go fondo-raiz:1 2; go tablero:1 3; shot b04-tablero-visible
go tablero:0 2; go celular-cerrar 3; go pref:link_handle=false 6; go inicio 4; go celular-panel 8; shot b05-sin-pestana
go celular-cerrar 3; go pref:link_handle=true 6; go tema-premium:cockpit 8; go inicio 4; go celular-panel 8; shot b06-cockpit
go celular-cerrar 3; go tema-premium:cards 8; go inicio 4; go celular-panel 8; shot b07-cards-otra-vez
go celular-cerrar 3
echo bye > /tmp/link-ctl; sleep 4; kill $LF 2>/dev/null
adb logcat -d > $OUT/logcat.txt 2>/dev/null
echo fin
