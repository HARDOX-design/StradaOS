#!/bin/bash
# Bloque 27 (2.41): #81 clima alineado, PR #82 íconos propios, #87 unidad de mantenimientos, #60 reproducir al encender,
# #86 modo del mapa aparte y la atribución del mapa sin conexión en Sport Cockpit.
# Uso: bloque27.sh API APK CARPETA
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
# Medellín, a unos 48 km/h (26 nudos): mapa, clima y velocidad
( while true; do adb emu geo fix -75.5680 6.2442 >/dev/null 2>&1; adb emu geo fix -75.5680 6.2442 1495 8 26 >/dev/null 2>&1; sleep 2; done ) &
GEO=$!
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 25
go idioma:es 6; go tema:oscuro 6; go inicio 4
go demo-aceite 4; go demo-mant 4
demo() { go inicio 3; go pista-demo:Night_Drive 3; }
adb logcat -c
go idioma:es 6; go tema:oscuro 6; go inicio 4
go demo-aceite 4; adb shell input keyevent 4; sleep 1; go demo-mant 4; adb shell input keyevent 4; sleep 1
demo() { go inicio 3; go pista-demo:Night_Drive 3; }
sleep 15   # que llegue el clima
# ── #81: el clima de arriba a la derecha a la altura de la fecha y la velocidad (sin tarjeta del vehículo la
# velocidad va arriba), en varios tamaños de letra y en inglés y árabe ──
go tema-gratis:1 5; demo; shot a01-clasico-arriba
go pref:show_car=false 5; demo; shot a02-sin-tarjeta-velocidad-arriba
go diseno:letra-3 5; demo; shot a03-letra-enorme
go diseno:letra-0 5; demo; shot a04-letra-chica
go diseno:letra-1 5
go idioma:en 6; demo; shot a05-ingles
go idioma:ar 6; demo; shot a06-arabe
go idioma:es 6
go pref:show_car= 5; demo; shot a07-con-tarjeta
go tema:claro 6; demo; shot a08-claro
go tema:oscuro 6
# ── #86: modo del mapa aparte ──
go pref:map_theme=light 6; demo; shot b01-ui-oscura-mapa-claro
go ajustes:7 4; adb shell input swipe 600 520 600 120 400; sleep 1; adb shell input swipe 600 520 600 120 400; sleep 1; shot b02-ajustes-mapa
go inicio 3
go tema-premium:faro 7; demo; shot b03-faro-mapa-claro
go tema-premium:cards 7; demo; shot b04-cards-mapa-claro
go tema:claro 6; go pref:map_theme=dark 6; demo; shot b05-cards-ui-clara-mapa-oscuro
go tema-premium:aurora 7; demo; shot b06-aurora-ui-clara-mapa-oscuro
go tema-gratis:1 6; demo; shot b07-clasico-ui-clara-mapa-oscuro
go pref:map_theme=auto 5; go ajustes:7 4; adb shell input swipe 600 520 600 120 400; sleep 1; adb shell input swipe 600 520 600 120 400; sleep 1; shot b08-ajustes-mapa-auto
go pref:map_theme= 5; go tema:oscuro 6
# ── Sport Cockpit con el mapa sin conexión: la atribución ya no se corta (Cabina y Mapa, en es, de y ru) ──
if [ -s colombia.map ]; then
  adb push colombia.map /sdcard/Download/colombia.map | tail -1
  go mapa-archivo:/sdcard/Download/colombia.map 10
fi
go tema-premium:cockpit 8; sleep 8; demo; shot c01-cockpit-sin-conexion
go cabina:1 5; shot c02-cockpit-mapa-sin-conexion
go cabina:0 4
for l in de ru; do go idioma:$l 6; demo; shot c03-cockpit-$l; go cabina:1 5; shot c04-cockpit-mapa-$l; go cabina:0 4; done
go idioma:es 6
go tema:claro 6; demo; shot c05-cockpit-claro
go tema:oscuro 6
# ── PR #82: editor de íconos, íconos propios en el cajón y en la barra (claro y oscuro) ──
go tema-gratis:1 6
go icono-editor 4; shot d01-editor
adb shell input keyevent 4; sleep 2
go icono-demo:1 6; shot d02-inicio-iconos-oscuro
go cajon 4; shot d03-cajon-oscuro
adb shell input keyevent 4; sleep 2
go tema:claro 6; shot d04-inicio-iconos-claro
go cajon 4; shot d05-cajon-claro
adb shell input keyevent 4; sleep 2
go tema-premium:cockpit 7; shot d06-cockpit-iconos-claro
go tema:oscuro 6; go tema-gratis:1 6
go icono-demo:0 5; shot d07-sin-iconos
# ── #87: mantenimientos en millas con la velocidad en km/h ──
go pref:speed_unit=s:kmh 4
go pref:maint_unit=s:mi 5; demo; shot e01-inicio-millas
go ajustes:1 4; adb shell input swipe 600 520 600 120 400; sleep 1; shot e02-unidades
go ajustes:2 4; shot e03-mantenimientos-millas
go demo-aceite 4; shot e04-aceite-millas
adb shell input keyevent 4; sleep 2
go pref:maint_unit=s:km 5; go ajustes:2 4; shot e05-mantenimientos-km
go pref:maint_unit= 4; go pref:speed_unit= 4
# ── #60: «Reproducir al abrir» y el encendido simulado ──
go pref:boot_app=s:com.android.settings/com.android.settings.Settings 3
go pref:boot_play=true 3
go ajustes:9 4; shot f01-sistema-al-encender
go al-encender 3; shot f02-abre-la-app
sleep 7; shot f03-vuelve-al-inicio
go pref:boot_app= 3; go pref:boot_play= 3
kill $GEO 2>/dev/null
adb logcat -d -s StradaBt 2>/dev/null | grep "Al encender" > $OUT/al-encender.txt
adb logcat -d 2>/dev/null | grep -E "FATAL EXCEPTION|AndroidRuntime|CIERRE" -A12 > $OUT/logcat-fallos.txt
adb shell cat /sdcard/StradaDiag/fallos.txt > $OUT/fallos-app.txt 2>/dev/null
echo "listo"
