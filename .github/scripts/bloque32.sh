#!/bin/bash
# Bloque 32 r4 (píldoras medidas a mano): capturas de la ventana del fondo de vidrio (oscuro y claro) y del botón ⇄ de la ventana del celular.
# Uso: bloque32.sh API APK CARPETA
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
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 25
go idioma:es 6; go tema:oscuro 6; go tema-premium:mirage 9; go pista-demo:Night_Drive 4
shot a01-inicio
go mirage-fondo 4; shot a02-fondo-oscuro
adb shell input keyevent 4; sleep 3; shot a03-fondo-cerrado-atras
go pref:mg_win=right 7; shot a04-derecha
go tema:claro 7; go mirage-fondo 4; shot a05-fondo-claro
adb shell input keyevent 4; sleep 2
go tema:oscuro 7; go idioma:en 6; go mirage-fondo 4; shot a06-fondo-ingles
adb shell input keyevent 4; sleep 2; go idioma:es 5
adb shell run-as $PKG cat files/fallos.txt > $OUT/fallos.txt 2>/dev/null
