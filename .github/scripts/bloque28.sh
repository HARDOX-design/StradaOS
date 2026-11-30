#!/bin/bash
# Bloque 28 (2.42): Ajustes según el tema (opciones atenuadas), Ajustes en grupos, Personalización con pestañas,
# Carbono con la barra a la derecha y Premium Cards con el reproductor a la derecha (#91).
# Uso: bloque28.sh API APK CARPETA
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
sw() { adb shell input swipe 600 520 600 120 400; sleep 1; }
# ── Ajustes en grupos (barra lateral) y lo que se movió, con un tema gratis ──
go tema-gratis:1 5
go ajustes:11 4; shot a01-personalizacion-gratis
go ajustes:3 4; shot a02-inicio-clasico; sw; sw; shot a03-inicio-clasico-fin
go ajustes:4 4; shot a04-barra-clasico; sw; sw; shot a05-barra-clasico-iconos
go ajustes:5 4; shot a06-apariencia
go ajustes:7 4; shot a07-mapa-botones
go ajustes:9 4; sw; sw; sw; shot a08-sistema-reposo
# ── cada tema premium: Pantalla de inicio (arriba y en medio), Barra de apps y Mapa y clima ──
for t in aurora cobalto faro carbono cards cockpit; do
  go tema-premium:$t 7
  go ajustes:3 4; shot b-$t-inicio; sw; sw; shot b-$t-inicio-medio
  go ajustes:4 4; shot b-$t-barra
  go ajustes:7 4; shot b-$t-mapa
  go ajustes:2 4; sw; sw; sw; sw; shot b-$t-mantenimientos
done
go ajustes:11 4; shot b-cockpit-personalizacion-propio
# ── Personalización con pestañas ──
go tema-premium:carbono 7
go ajustes:11 4; shot c01-personalizacion-premium; sw; sw; shot c02-personalizacion-premium-medio
go pestana-temas:1:faro 4; sw; shot c03-faro-otro-modo
go vista-temas:v 4; shot c04-premium-vertical; sw; sw; shot c05-premium-vertical-medio
go pestana-temas:0 4; shot c06-gratis
go tema:claro 6; go pestana-temas:1 4; shot c07-premium-claro
go tema:oscuro 6
# ── #91: Carbono con la barra a la derecha ──
go tema-premium:carbono 7
go pref:carb_dock=right 5; demo; shot d01-carbono-derecha
go tema:claro 6; demo; shot d02-carbono-derecha-claro
go tema:oscuro 6
go pref:center_card=both 4; go pagina:1 5; shot d03-carbono-derecha-video; go pagina:1 4; go pref:center_card= 4
go sim:6 7; demo; shot d04-carbono-vertical
go sim:0 7
go ajustes:4 4; shot d05-ajustes-barra-carbono-derecha
go pref:carb_dock= 5
# ── #91: Premium Cards con el reproductor a la derecha ──
go tema-premium:cards 7
go pref:cards_player=right 5; demo; shot e01-cards-rep-derecha
go pref:cards_player_open=false 5; shot e02-cards-rep-escondido
go pref:cards_player_open=true 5
go pref:cards_dock=right 5; demo; shot e03-cards-rep-y-barra-derecha
go pref:cards_dock=left 5; demo; shot e04-cards-rep-derecha-barra-izq
go pref:cards_dock= 5
go tema:claro 6; demo; shot e05-cards-rep-derecha-claro
go tema:oscuro 6
go pref:center_card=both 4; go pagina:1 5; shot e06-cards-rep-derecha-video; go pagina:1 4; shot e07-cards-vuelve-mapa; go pref:center_card= 4
go sim:6 7; demo; shot e08-cards-rep-derecha-vertical
go sim:0 7
go nav-ir:6.2100,-75.5700,Parque 12; shot e09-cards-rep-derecha-elegir-ruta
adb shell input tap 512 330; sleep 6; shot e10-cards-rep-derecha-navegando
adb shell input keyevent 4; sleep 2; go nav-salir 4; adb shell input keyevent 4; sleep 2
go ajustes:3 4; shot e11-ajustes-inicio-cards
go pref:cards_player= 5
# ── en otros idiomas ──
go tema-premium:carbono 7
for l in en ar; do go idioma:$l 6; go ajustes:3 4; shot f-$l-inicio-carbono; go ajustes:11 4; shot f-$l-personalizacion; done
go idioma:es 6
kill $GEO 2>/dev/null
adb logcat -d 2>/dev/null | grep -E "FATAL EXCEPTION|AndroidRuntime|CIERRE" -A12 > $OUT/logcat-fallos.txt
adb logcat -d -s StradaI18n 2>/dev/null | sort -u > $OUT/sin-traducir.txt
adb shell cat /sdcard/StradaDiag/fallos.txt > $OUT/fallos-app.txt 2>/dev/null
echo "listo"
