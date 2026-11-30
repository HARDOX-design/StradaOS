#!/bin/bash
# Bloque 29 (2.43): #62 vista 3D (inclinada) y #85 nombre de la calle debajo de la flecha, con el mapa sin conexión
# (colombia.map) y por internet (Photon), en todos los temas. Uso: bloque29.sh API APK CARPETA
API=$1; APK=$2; OUT=$3; mkdir -p $OUT
PKG=com.stradaos.launcher.debug
ACT=$PKG/com.stradaos.launcher.Main
adb wait-for-device
for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break; sleep 3; done
sleep 15
adb shell input keyevent 82 || true
size() {  # tamaño de la pantalla, densidad 160
  if [ "$API" -ge 18 ]; then adb shell wm size $1; adb shell wm density 160
  else adb shell am display-size $1; adb shell am display-density 160; fi
  sleep 6
}
size 1024x600
if [ "$API" -ge 21 ]; then
  adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
  adb shell sysctl -w net.ipv6.conf.all.disable_ipv6=1 >/dev/null 2>&1
  adb shell sysctl -w net.ipv6.conf.default.disable_ipv6=1 >/dev/null 2>&1
  sleep 3
fi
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

# Bogotá: posición fija hasta que arranque; luego las posiciones las da la app («rumbo», «mapa-mover», «nav-demo»)
( for i in $(seq 1 20); do adb emu geo fix -74.0836 4.6533 >/dev/null 2>&1; sleep 2; done ) &
GEO=$!
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 25
adb logcat -c
go idioma:es 6; go tema:oscuro 6; go tema-gratis:1 5; go inicio 4
wait $GEO 2>/dev/null
if [ -s colombia.map ]; then
  adb push colombia.map /sdcard/Download/colombia.map | tail -1
  go mapa-archivo:/sdcard/Download/colombia.map 10
fi
mover() { go mapa-mover 21; }   # 20 posiciones, una por segundo: se espera a que termine
# ── A. mapa sin conexión, tema clásico ──
go rumbo:1 6; go mapa-zoom:17 8
mover 9; shot a01-2d-calle-archivo
go mapa-3d:1 1; shot a02-3d-inclinandose
sleep 3; shot a03-3d-calle-archivo
mover 10; shot a04-3d-andando
go mapa-zoom:16 10; shot a05-3d-z16
go mapa-zoom:15 10; shot a06-3d-z15
go mapa-zoom:18 10; shot a07-3d-z18
go mapa-zoom:17 6
go rumbo:0 6; mover 6; shot a08-3d-norte-arriba
go rumbo:1 6
go tema:claro 6; mover 6; shot a09-3d-claro
go tema:oscuro 6
go calle-demo:Avenida_Carrera_68_Avenida_del_Congreso_Eucaristico_Norte 3; shot a10-nombre-largo
go calle-demo: 2
# con ruta: carro abajo, explorar (plano) y volver (se inclina otra vez)
go carro:abajo 2; go nav-demo 8; shot b01-3d-ruta
go explorar:1 3; shot b02-explorar-plano
go explorar:0 1; shot b03-volviendo
sleep 3; shot b04-ruta-otra-vez
go nav-salir 3; go carro:centro 2
# ── C. temas (3D + nombre de la calle) ──
go calle-demo:Calle_53 2
for t in faro carbono cards cockpit aurora cobalto; do go tema-premium:$t 8; go rumbo:1 6; shot c-$t; done
go tema-premium:cockpit 8; go cabina:1 5; shot c-cockpit-mapa; go cabina:0 4
go tema:claro 6
for t in faro cards; do go tema-premium:$t 8; go rumbo:1 6; shot c-$t-claro; done
go tema:oscuro 6; go tema-premium: 6; go tema-gratis:1 5
go sim:6 8; go rumbo:1 6; shot c-vertical
go sim:0 8
go calle-demo: 2
# ── D. 2D otra vez y sin nombre ──
go mapa-3d:0 3; go rumbo:1 6; shot d01-2d
go calle:0 3; shot d02-sin-nombre
go calle:1 3
go ajustes:7 4; adb shell input swipe 600 520 600 120 400; sleep 1; shot d03-ajustes-mapa
adb shell input swipe 600 520 600 120 400; sleep 1; shot d04-ajustes-mapa-2
go inicio 3
# ── E. por internet (Photon): sin archivo del mapa ──
go mapa-archivo: 8
go mapa-3d:1 2; go rumbo:1 6; mover 10; sleep 6; shot e01-calle-photon
mover 10; sleep 8; shot e02-calle-photon-2
go mapa-diag 4; shot e03-diag
adb shell input keyevent 4; sleep 2
adb logcat -d -s StradaMapa 2>/dev/null > $OUT/calles.txt
adb logcat -d 2>/dev/null | grep -E "FATAL EXCEPTION|AndroidRuntime|CIERRE" -A12 > $OUT/logcat-fallos.txt
adb shell cat /sdcard/StradaDiag/fallos.txt > $OUT/fallos-app.txt 2>/dev/null
echo "listo"
