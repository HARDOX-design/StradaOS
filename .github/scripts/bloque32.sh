#!/bin/bash
# Bloque 32 r2 (diagnóstico): un toque se vuelve «toque sostenido» en el celular con Mirage Glass. Toques REALES
# (adb input tap: pasan por la cola de entrada y el hilo de la interfaz, como un dedo) sobre el video, con distintos
# temas, y la hora a la que el Link simulado recibe «abajo» y «arriba» (t= en ms). Si con Mirage el «arriba» llega
# mucho después que el «abajo», el hilo de la interfaz está atrasado. Uso: bloque32.sh API APK CARPETA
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
mark() { echo "== $1 t=$(date +%s%3N)" >> $OUT/link-falso.txt; }
taps() {  # $1 nombre, $2 x, $3 y: 6 toques reales separados
  mark "$1"; shot "$1"
  for k in 1 2 3 4 5 6; do adb shell input tap $2 $3; sleep 2; done
  sleep 2; mark "$1-fin"
}
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 25
go idioma:es 6; go tema:oscuro 6; go tema-gratis:1 6
go pref:link_on=true 6
adb forward tcp:47322 tcp:47322
echo v > /tmp/link-ctl; echo 1 > /tmp/link-toque; echo 1 > /tmp/link-giro
python3 -u .github/scripts/link-falso.py 127.0.0.1 47322 /tmp/link-ctl /tmp/link-toque /tmp/link-giro >> $OUT/link-falso.txt 2>&1 &
LF=$!
sleep 12
go celular-panel 4; adb shell input keyevent 4; sleep 2      # el aviso de manejo
go celular-panel 6;  taps a-clasico-panel 130 300
# r3: toque con temblor del dedo (se mueve 3 px en 120 ms, como una pantalla táctil fina): debe llegar solo abajo+arriba
mark t-temblor-panel; for k in 1 2 3 4; do adb shell input swipe 130 300 133 302 120; sleep 2; done; mark t-temblor-panel-fin
# y un deslizar de verdad (200 px): deben llegar los movimientos
mark t-deslizar-panel; adb shell input swipe 130 420 130 200 300; sleep 3; mark t-deslizar-panel-fin
go celular-cerrar 3; go tema-premium:cards 8; go celular-panel 6; taps b-cards-panel 130 300
go celular-cerrar 3; go tema-premium:mirage 9; go celular-cerrar 4; taps c-mirage-ventana 150 300
mark t-temblor-ventana; for k in 1 2 3 4; do adb shell input swipe 150 300 153 302 120; sleep 2; done; mark t-temblor-ventana-fin
go celular-panel 6;  taps d-mirage-panel 130 300
go celular-cerrar 3; go mirage-ampliar 6; taps e-mirage-ampliado 512 300
go celular-cerrar 4; go tema-premium:faro 8; go celular-panel 6; taps f-faro-panel 130 300
kill $LF 2>/dev/null
# resumen: por escenario, cuánto tardó cada «arriba» después de su «abajo»
python3 - "$OUT/link-falso.txt" > $OUT/resumen.txt <<'PY'
import re, sys
cur, down, res = None, None, {}
for l in open(sys.argv[1], encoding="utf-8", errors="replace"):
    m = re.match(r"== (\S+) t=(\d+)", l)
    if m: cur = m.group(1); down = None; res.setdefault(cur, []); continue
    m = re.search(r"toque (\S+) .* t=(\d+)", l)
    if not m or cur is None: continue
    a, t = m.group(1), int(m.group(2))
    if a == "abajo": down = t; res[cur].append(["abajo", 0])
    elif down is not None: res[cur].append([a, t - down])
for k, v in res.items():
    if not k.endswith("-fin"): print(k, " ".join("%s+%d" % (a, d) for a, d in v))
PY
cat $OUT/resumen.txt
