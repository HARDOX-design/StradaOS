#!/bin/bash
# Prueba de regresión: recorre TODAS las pantallas, subpáginas y diálogos que tienen gancho de prueba, en orden,
# y anota en qué paso se cierra la app (el proceso cambia de número) además del registro de cierres de Android.
# Se lanza a mano antes de entregar una Prueba y antes de publicar (regresion.yml), partida en 3 trabajos por Android
# que corren en paralelo, más la parte «casos» (2.59). Uso: regresion.sh API APK CARPETA [PARTE: 1, 2, 3, casos o all]
API=$1; APK=$2; OUT=$3; PART=${4:-all}; mkdir -p $OUT
part() { [ "$PART" = all ] || [ "$PART" = "$1" ]; }
PKG=com.stradaos.launcher.debug
ACT=$PKG/com.stradaos.launcher.Main
adb wait-for-device
for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break; sleep 3; done
sleep 15
adb shell input keyevent 82 || true
if [ "$API" -ge 18 ]; then adb shell wm size 1024x600; adb shell wm density 160
else adb shell am display-size 1024x600; adb shell am display-density 160; fi
sleep 6
# a veces el emulador de Android 4.1 se queda trabado instalando: se reintenta con límite de tiempo
for t in 1 2 3; do
  if [ "$API" -ge 23 ]; then r=$(timeout 180 adb install -r -g "$APK" 2>&1 | tail -1); else r=$(timeout 180 adb install -r "$APK" 2>&1 | tail -1); fi
  echo "instalación $t: $r"; echo "$r" | grep -q Success && break
  adb kill-server; sleep 5; adb wait-for-device; sleep 20
done
# «casos» cambia la fecha de la pantalla: necesita root, y «adb root» corta el registro si se pide después
[ "$PART" = casos ] && { adb root >/dev/null 2>&1; sleep 5; adb wait-for-device; sleep 2; }
adb logcat -v brief '*:E' 'dalvikvm:I' 'DEBUG:I' 'AndroidRuntime:I' 'StradaI18n:W' > $OUT/cierres-raw.txt 2>&1 &
CR=$!
( while true; do adb emu geo fix -74.0836 4.6533 >/dev/null 2>&1; sleep 2; done ) &
GEO=$!
# número del proceso de StradaOS Prueba: «ps» lista todo en Android 4–7; desde Android 8 hace falta «ps -A»
pid() {
  local p=$(adb shell ps 2>/dev/null | tr -d '\r' | awk -v p=$PKG '$NF==p {print $2}' | head -1)
  [ -z "$p" ] && p=$(adb shell ps -A 2>/dev/null | tr -d '\r' | awk -v p=$PKG '$NF==p {print $2}' | head -1)
  echo "$p"
}
shot() {
  rm -f /tmp/shot.png; rm -rf /tmp/emushot; mkdir -p /tmp/emushot
  adb shell screencap -p /data/local/tmp/s.png >/dev/null 2>&1 && adb pull /data/local/tmp/s.png /tmp/shot.png >/dev/null 2>&1
  # en Android 4.2 «screencap» da una imagen en blanco: se usa la captura del emulador
  if [ ! -s /tmp/shot.png ] || [ "$(stat -c %s /tmp/shot.png)" -lt 15000 ]; then
    adb emu screenrecord screenshot /tmp/emushot >/dev/null 2>&1; sleep 1
    f=$(ls -t /tmp/emushot/*.png 2>/dev/null | head -1)
    [ -n "$f" ] && cp "$f" /tmp/shot.png
  fi
  [ -s /tmp/shot.png ] && cp /tmp/shot.png "$OUT/$1.png"
}
N=0
# paso: abre el gancho, espera, toma captura, cierra con «atrás» si se pide, y revisa que el proceso siga vivo
step() {
  local name=$1 hook=$2 wait=${3:-4} back=${4:-0}
  local before=$(pid)
  adb shell am start -n $ACT --es prueba "$hook" >/dev/null 2>&1; sleep $wait
  N=$((N+1)); local tag=$(printf %03d $N)-$(echo "$name" | tr ':' '_')
  shot $tag
  [ "$back" = "1" ] && { adb shell input keyevent 4; sleep 2; }
  local after=$(pid)
  echo "$tag $hook pid:$before→$after" >> $OUT/pasos.txt
  if [ -n "$before" ] && [ "$before" != "$after" ]; then echo "CIERRE en el paso $tag ($hook)" | tee -a $OUT/CIERRES.txt; fi
  if [ -z "$after" ]; then echo "APP CERRADA tras el paso $tag ($hook)" | tee -a $OUT/CIERRES.txt; adb shell am start -n $ACT >/dev/null; sleep 8; fi
}
scroll() { adb shell input swipe 600 520 600 120 400; sleep 1; }
# toca el primer elemento de la pantalla cuyo texto (o descripción) coincide, sin importar mayúsculas (selectores de Android)
ui_tap() {
  adb shell uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1
  adb pull /data/local/tmp/ui.xml /tmp/ui.xml >/dev/null 2>&1
  local xy=$(python3 - "$1" <<'PY'
import re, sys
try: x = open('/tmp/ui.xml', encoding='utf-8').read()
except Exception: sys.exit()
pat = re.compile(sys.argv[1], re.I)
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    t = re.search(r' text="([^"]*)"', n); d = re.search(r' content-desc="([^"]*)"', n)
    if (t and pat.fullmatch(t.group(1).strip())) or (d and pat.fullmatch(d.group(1).strip())):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups()); print((x1 + x2) // 2, (y1 + y2) // 2); break
PY
)
  if [ -n "$xy" ]; then adb shell input tap $xy; echo "toque «$1» en $xy" >> $OUT/pasos.txt
  else echo "NO SE ENCONTRÓ «$1» en la pantalla" | tee -a $OUT/pasos.txt; fi
}
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 30
step inicio idioma:es 6
# ════ Parte 1: temas, ajustes y navegación ════
if part 1; then
  # ── temas y apariencias ──
  for t in tema:oscuro tema:claro tema:sistema tema:oscuro; do step tema "$t" 5; done
  for t in faro aurora cobalto; do step "premium-$t" "tema-premium:$t" 6; step "premium-$t-pista" pista-demo:Night_Drive 3; done
  # 2.50 (#130): Cobalto con el color de acento (el de fábrica, rojo StradaOS) y de vuelta al azul
  step cobalto-acento cobalto-acento:1 6
  step cobalto-acento-claro tema:claro 5
  step cobalto-acento-oscuro tema:oscuro 5
  step cobalto-azul cobalto-acento:0 6
  # ── 2.39: Premium Cards (reproductor escondido y la barra de apps en sus tres lugares) ──
  step premium-cards tema-premium:cards 6
  step premium-cards-pista pista-demo:Night_Drive 3
  step premium-cards-acceso pref:cards_app_0=com.android.settings/com.android.settings.Settings 4
  step premium-cards-escondido pref:cards_player_open=false 4
  step premium-cards-izquierda pref:cards_dock=left 4
  step premium-cards-derecha pref:cards_dock=right 4
  step premium-cards-claro tema:claro 5
  step premium-cards-abajo pref:cards_dock= 4
  step premium-cards-visible pref:cards_player_open=true 4
  step premium-cards-oscuro tema:oscuro 5
  # ── 2.40: Sport Cockpit (Cabina ↔ Mapa, la barra de apps en sus tres lugares, el reproductor de lado y el video) ──
  step premium-cockpit tema-premium:cockpit 6
  step premium-cockpit-pista pista-demo:Night_Drive 3
  step premium-cockpit-mapa cabina:1a 4
  step premium-cockpit-cabina cabina:0a 4
  step premium-cockpit-derecha pref:ck_dock=right 4
  step premium-cockpit-abajo pref:ck_dock=bottom 4
  step premium-cockpit-reproductor pref:ck_player=right 4
  step premium-cockpit-claro tema:claro 5
  step premium-cockpit-mapa-claro cabina:1 4
  step premium-cockpit-video pref:center_card=both 4
  step premium-cockpit-pag-video pagina:1 4
  step premium-cockpit-pag-cabina pagina:1 4
  step premium-cockpit-solo-mapa pref:center_card= 4
  step premium-cockpit-izquierda pref:ck_dock= 4
  step premium-cockpit-rep-izq pref:ck_player= 4
  step premium-cockpit-oscuro tema:oscuro 5
  step premium-cockpit-vuelve-cabina cabina:0 3
  for i in 0 1 2 3 4 5; do step "gratis-$i" "tema-gratis:$i" 5; done
  step gratis-1 tema-gratis:1 5
  # ── 2.41 (#86): modo del mapa aparte (interfaz oscura + mapa claro y al revés), en el clásico, Faro, Cockpit y Cards ──
  step mapa-claro-ui-oscura pref:map_theme=light 6
  step mapa-claro-faro tema-premium:faro 6
  step mapa-claro-cockpit tema-premium:cockpit 6
  step mapa-claro-cockpit-mapa cabina:1 4
  step mapa-claro-cockpit-cabina cabina:0 3
  step mapa-oscuro-ui-clara tema:claro 5
  step mapa-oscuro-ui-clara-2 pref:map_theme=dark 5
  step mapa-oscuro-cards tema-premium:cards 6
  step mapa-auto pref:map_theme=auto 4
  step mapa-sistema pref:map_theme=system 4
  step mapa-igual pref:map_theme= 4
  step mapa-ui-oscura tema:oscuro 5
  step mapa-gratis tema-gratis:1 5
  # ── 2.36 (#74): íconos «Muy grande» y «Enorme» en la barra lateral (agrupada al centro), abajo y compacta ──
  step barra-lateral diseno:lateral 4
  step barra-lateral-4 diseno:botones-4 4
  step barra-lateral-enorme diseno:iconos-4 4
  step barra-lateral-muygrande diseno:iconos-3 4
  step barra-lateral-10 diseno:botones-10 4
  step barra-abajo-muygrande diseno:normal 4
  step barra-abajo-enorme diseno:iconos-4 4
  step barra-compacta-enorme diseno:compacta 4
  step barra-base diseno:base 4
  # ── 2.42 (Bloque 28, #91): Carbono con la barra a la derecha; Premium Cards con el reproductor a la derecha ──
  step premium-carbono tema-premium:carbono 6
  step premium-carbono-derecha pref:carb_dock=right 4
  step premium-carbono-claro tema:claro 5
  step premium-carbono-izquierda pref:carb_dock= 4
  step premium-carbono-oscuro tema:oscuro 5
  step premium-cards-rep tema-premium:cards 6
  step premium-cards-rep-derecha pref:cards_player=right 4
  step premium-cards-rep-escondido pref:cards_player_open=false 4
  step premium-cards-rep-barra-der pref:cards_dock=right 4
  step premium-cards-rep-visible pref:cards_player_open=true 4
  step premium-cards-rep-claro tema:claro 5
  step premium-cards-rep-video pref:center_card=both 4
  step premium-cards-rep-pag-video pagina:1 4
  step premium-cards-rep-pag-mapa pagina:1 4
  step premium-cards-rep-sin-video pref:center_card= 4
  step premium-cards-rep-oscuro tema:oscuro 5
  step premium-cards-rep-vertical sim:6 6
  step premium-cards-rep-horizontal sim:0 6
  step premium-cards-rep-barra-abajo pref:cards_dock= 4
  step premium-cards-rep-izquierda pref:cards_player= 4
  # ── 2.55: Arco (#88): velocímetro ⇄ mapa (deslizando de verdad), el chico movido y de otro tamaño, la barra a la
  # derecha, claro, el video, sin reproductor y vertical ──
  step premium-arco tema-premium:arco 6
  step premium-arco-pista pista-demo:Night_Drive 3
  step premium-arco-vel arco-vel:72 4
  step premium-arco-limite limite-demo:60:72 4
  step premium-arco-limite-fin limite-demo:0:0 3
  # mantenimientos: cinco (con el aceite), los próximos primero; la flecha de la derecha pasa al siguiente
  step premium-arco-mant demo-mant 5
  step premium-arco-aceite pref:oil_on=true 4
  adb shell input tap 653 395; sleep 2; shot "$(printf %03d $N)-arco-mant-siguiente"
  adb shell input tap 653 395; sleep 2; shot "$(printf %03d $N)-arco-mant-siguiente-2"
  step premium-arco-mant-fin pref:maint= 3
  step premium-arco-aceite-fin pref:oil_on= 3
  # deslizar de verdad sobre el velocímetro (abre el mapa) y arrastrar el chico desde su esquina hasta arriba a la derecha
  adb shell input swipe 600 200 250 200 350; sleep 3
  shot "$(printf %03d $N)-arco-deslizar-mapa"
  adb shell input swipe 188 264 600 110 600; sleep 3
  shot "$(printf %03d $N)-arco-chico-arrastrado"
  step premium-arco-mapa arco:1a 4
  step premium-arco-chico-mini arco-chico:1,0,0.30 3
  step premium-arco-chico-grande arco-chico:0.5,1,0.56 3
  step premium-arco-chico-esquina arco-chico:0,1,0.40 3
  step premium-arco-vuelve arco:0a 4
  step premium-arco-derecha pref:ar_dock=right 4
  step premium-arco-claro tema:claro 5
  step premium-arco-mapa-claro arco:1 4
  step premium-arco-vel-claro arco-vel:35 3
  step premium-arco-video pref:center_card=both 4
  step premium-arco-pag-video pagina:1 4
  step premium-arco-pag-mapa pagina:1 4
  step premium-arco-solo-mapa pref:center_card= 4
  step premium-arco-sin-reproductor pref:show_player=false 4
  step premium-arco-con-reproductor pref:show_player=true 4
  step premium-arco-sin-barra pref:dock_mode=none 4
  step premium-arco-con-barra pref:dock_mode= 4
  step premium-arco-vertical sim:6 6
  step premium-arco-vertical-mapa arco:1a 4
  step premium-arco-vertical-vuelve arco:0a 4
  step premium-arco-horizontal sim:0 6
  step premium-arco-izquierda pref:ar_dock= 4
  step premium-arco-oscuro tema:oscuro 5
  step premium-arco-ajustes ajustes:3 4
  scroll; scroll; scroll; shot "$(printf %03d $N)-premium-arco-ajustes-propios"
  step premium-arco-vel0 arco-vel:0 3
  step premium-arco-cabina arco:0 3
  # ── 2.42: Ajustes según el tema (opciones atenuadas) y Personalización con pestañas ──
  for t in aurora cobalto arco faro carbono cards cockpit mirage cristal halo; do
    step "tema-$t" "tema-premium:$t" 6
    step "ajustes-inicio-$t" ajustes:3 4
    scroll; scroll; shot "$(printf %03d $N)-ajustes-inicio-$t-medio"
    step "ajustes-barra-$t" ajustes:4 4
    step "ajustes-mapa-$t" ajustes:7 4
  done
  step ajustes-propios-mirage ajustes:11 4
  step personalizacion-premium pestana-temas:1 4
  scroll; scroll; shot "$(printf %03d $N)-personalizacion-premium-medio"
  scroll; scroll; scroll; shot "$(printf %03d $N)-personalizacion-premium-abajo"   # 2.46: la última fila (Mirage Glass sola) completa
  step personalizacion-otro-modo pestana-temas:1:faro 4
  step personalizacion-vertical vista-temas:v 4
  step personalizacion-gratis pestana-temas:0 4
  step quitar-premium tema-premium: 6
  step gratis-vuelve tema-gratis:1 5
  # ── ajustes: las 12 secciones, arriba, en medio y abajo ──
  for c in 0 1 2 3 4 5 6 7 8 9 10 11; do
    step "ajustes-$c" "ajustes:$c" 4
    scroll; scroll; shot "$(printf %03d $N)-ajustes-$c-medio"
    scroll; scroll; scroll; shot "$(printf %03d $N)-ajustes-$c-fin"
  done
  step inicio inicio 3
  # ── navegación ──
  step nav-buscar nav-buscar 6 1
  # en Android 4.x el primer «atrás» solo cierra el teclado: otro más cierra el buscador
  adb shell input keyevent 4; sleep 1
  step solo-mapa solo-mapa:1 6
  step solo-mapa-off solo-mapa:0 4
  step nav-salir nav-salir 4
  # ── 2.35: tarjeta del centro con mapa y video (carrusel), mapa explorable y video detenido / en movimiento ──
  adb shell mkdir -p /sdcard/Movies >/dev/null 2>&1
  adb push "$(dirname "$0")/prueba-video.mp4" /sdcard/Movies/prueba-stradaos.mp4 >/dev/null 2>&1
  # una subcarpeta con otro video, para el selector tipo gestor de archivos
  adb shell mkdir -p /sdcard/Movies/Viajes >/dev/null 2>&1
  adb push "$(dirname "$0")/prueba-video.mp4" /sdcard/Movies/Viajes/otro-stradaos.mp4 >/dev/null 2>&1
  # 2.35 r5: un «video» dañado en Viajes (no abre): reintentos con superficie nueva, aviso en el centro y salto al siguiente
  head -c 300000 /dev/urandom > /tmp/roto-stradaos.mp4
  adb push /tmp/roto-stradaos.mp4 /sdcard/Movies/Viajes/roto-stradaos.mp4 >/dev/null 2>&1
  [ "$API" -ge 23 ] && adb shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE >/dev/null 2>&1
  step centro-mapa centro:mapa 6
  step explorar explorar:1 4
  step explorar-lejos explorar-zoom:-8 6
  step explorar-cerca explorar-zoom:4 5
  adb shell input keyevent 4; sleep 2; shot "$(printf %03d $N)-explorar-atras"
  step seguir explorar:0 3
  # toques reales sobre la tarjeta: tocar (entra a Explorar), arrastrar el mapa y doble toque
  adb shell input tap 520 190; sleep 2; adb shell input swipe 520 190 420 240 300; sleep 1
  adb shell input tap 520 190; adb shell input tap 520 190; sleep 2
  shot "$(printf %03d $N)-explorar-toques"
  step seguir-2 explorar:0 2
  # explorar con una ruta activa (la ruta sale del carro, no del centro de la vista)
  step nav-demo-ruta nav-demo 8
  step nav-explorar explorar:1 3
  step nav-explorar-lejos explorar-zoom:-2 5
  adb shell input swipe 520 190 400 260 300; sleep 2; shot "$(printf %03d $N)-nav-explorar-arrastre"
  step nav-seguir explorar:0 2
  step nav-salir-2 nav-salir 3
  # ── 2.37 (PR #69): carro «Abajo» con ruta, toque largo real sobre el mapa y la ventana «Navegar hasta aquí» ──
  step carro-abajo carro:abajo 2
  step nav-demo-abajo nav-demo 8
  step nav-zoom-suave explorar-zoom:-2 1
  shot "$(printf %03d $N)-nav-zoom-suave-fin"
  step nav-volver-carro explorar:0 3
  adb shell input swipe 520 230 521 231 1500; sleep 3; shot "$(printf %03d $N)-toque-largo"
  adb shell input keyevent 4; sleep 2
  step nav-salir-3 nav-salir 3
  step navegar-aqui navegar-aqui 6 1
  step carro-centro carro:centro 2
  # ── 2.43 (#62, #85): vista 3D (inclinada) y nombre de la calle, con y sin ruta, explorando y en todos los temas ──
  step mapa-3d mapa-3d:1 4
  step mapa-3d-rumbo rumbo:1 5
  step mapa-3d-calle calle-demo:Avenida_Carrera_68 3
  step mapa-3d-nav nav-demo 8
  step mapa-3d-explorar explorar:1 3
  step mapa-3d-seguir explorar:0 4
  step mapa-3d-abajo carro:abajo 4
  step mapa-3d-nav-salir nav-salir 3
  # ── 2.47.2 (#124, #104): «Abajo» también sin ruta (3D, flecha acostada) ──
  step mapa-3d-abajo-sin-ruta calle-demo:Avenida_Carrera_68 4
  step mapa-3d-centro carro:centro 2
  for t in faro carbono cards cockpit arco mirage cristal halo aurora cobalto; do step "mapa-3d-$t" "tema-premium:$t" 6; done
  step mapa-3d-arco-mapa tema-premium:arco 6; step mapa-3d-arco-abierto arco:1 4; step mapa-3d-arco-cierra arco:0 3
  step mapa-3d-cockpit-mapa cabina:1 4
  step mapa-3d-cockpit-cabina cabina:0 3
  step mapa-3d-claro tema:claro 5
  step mapa-3d-oscuro tema:oscuro 5
  step mapa-3d-sin-premium tema-premium: 6
  step mapa-3d-gratis tema-gratis:1 5
  step mapa-3d-norte rumbo:0 4
  step mapa-2d mapa-3d:0 3
  # ── 2.47.2 (#124): en 2D, con el mapa según tu dirección y sin ruta, «Abajo» baja el carro ──
  step abajo-2d-rumbo rumbo:1 5
  step abajo-2d-sin-ruta carro:abajo 4
  step abajo-2d-centro carro:centro 3
  step abajo-2d-norte rumbo:0 4
  step calle-normal calle-demo: 2
  step calle-off calle:0 2
  step calle-on calle:1 2
  # ── 2.49: calles que cruzan (globitos como en Google Maps) en 2D, 3D y «Abajo»; interruptor del .map; Inicio (#125) ──
  step cruces-demo cruces-demo:1 3
  step cruces-calle calle-demo:Calle_16 3
  step cruces-3d mapa-3d:1 4
  step cruces-3d-rumbo rumbo:1 5
  step cruces-3d-abajo carro:abajo 4
  # 2.50 (Andrés, Picanto): con Cobalto (difuminado abajo) y «Abajo», la píldora del nombre va DEBAJO del carro y no tapa los globitos
  step cruces-3d-abajo-cobalto tema-premium:cobalto 6
  step cruces-2d-abajo-cobalto mapa-3d:0 3
  step cruces-3d-abajo-cobalto-otra-vez mapa-3d:1 3
  step cruces-3d-abajo-clasico tema-premium: 6
  step cruces-centro carro:centro 2
  step cruces-2d mapa-3d:0 3
  step cruces-norte rumbo:0 3
  for t in faro carbono cards cockpit arco mirage cristal halo; do step "cruces-$t" "tema-premium:$t" 6; step "cruces-$t-inicio" inicio 3; done
  step cruces-sin-premium tema-premium: 6
  step cruces-demo-fin cruces-demo:0 2
  step cruces-calle-fin calle-demo: 2
  step cruces-off cruces:0 2
  step cruces-on cruces:1 2
  # ── 2.50 (#100): estilos de mapa propios (día: Clásico/Limpio/Contraste; noche: Clásico/Medianoche/Contraste) ──
  step estilo-claro tema:claro 5
  step estilo-limpio estilo-mapa:1:2 6
  step estilo-limpio-nav nav-demo 8
  step estilo-contraste-dia estilo-mapa:3:3 6
  step estilo-contraste-nav-salir nav-salir 3
  step estilo-oscuro-contraste tema:oscuro 6
  step estilo-medianoche estilo-mapa:1:2 6
  step estilo-medianoche-calle calle-demo:Calle_16 3
  step estilo-medianoche-cruces cruces-demo:1 3
  step estilo-medianoche-3d mapa-3d:1 4
  step estilo-medianoche-2d mapa-3d:0 3
  step estilo-cruces-fin cruces-demo:0 2
  step estilo-calle-fin calle-demo: 2
  for t in faro cobalto cards; do step "estilo-medianoche-$t" "tema-premium:$t" 6; done
  step estilo-sin-premium tema-premium: 6
  step estilo-ajustes ajustes:7 4
  scroll; shot "$(printf %03d $N)-estilo-ajustes-abajo"
  scroll; shot "$(printf %03d $N)-estilo-ajustes-abajo-2"
  scroll; shot "$(printf %03d $N)-estilo-ajustes-abajo-3"
  step estilo-clasico estilo-mapa:0:0 5
  # PR #107 a prueba: sin .map no cambia nada, pero no debe cerrarse
  step nombres-derecho-on nombres-derecho:1 3
  step nombres-derecho-off nombres-derecho:0 3
  # 2.49 r2: alejar con la velocidad (0 automático, 1 siempre, 2 nunca)
  step zoom-vel-nunca zoom-velocidad:2 3
  step zoom-vel-siempre zoom-velocidad:1 3
  step zoom-vel-auto zoom-velocidad:0 3
  # 2.49 r3 (#129): pitidos como la navegación (con el audio pedido) y como antes
  step pitido-nav pitido:0 3
  step pitido-antes pitido:1 3
  step pitido-nav-2 pitido:0 3
  step mapa-respaldo-on mapa-respaldo:1 3
  step mapa-respaldo-ajustes ajustes:7 4
  scroll; scroll; shot "$(printf %03d $N)-mapa-respaldo-ajustes-abajo"
  step mapa-respaldo-off mapa-respaldo:0 2
  # #126: un .map que todavía no está (memoria o USB sin montar al encender): se reintenta solo sin cerrarse
  step mapa-archivo-falta mapa-archivo:/sdcard/Download/no-esta-todavia.map 12
  step mapa-archivo-falta-diag ajustes:7 4
  step mapa-archivo-quitar mapa-archivo: 3
  # #125: con Ajustes abiertos, el Inicio de la pantalla (intent HOME, como el botón de la casita) vuelve al tablero
  step inicio-ajustes ajustes:7 4
  b0=$(pid); adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n $ACT >/dev/null 2>&1; sleep 4
  N=$((N+1)); shot "$(printf %03d $N)-inicio-tablero"; echo "$(printf %03d $N)-inicio-tablero HOME pid:$b0→$(pid)" >> $OUT/pasos.txt
  step video-vel-0 video-vel:0 1
  step centro-video centro:video 9
  step video-solo video-modo:1 5
  step video-completo video-modo:2 5
  step video-tarjeta video-modo:0 4
  step video-andando video-vel:40 4
  step video-cuidado video-cuidado 3 1
  step video-tapar-siempre video-aviso:cover 3
  step video-sin-vel video-vel:nan 3
  step video-preguntar video-aviso:ask 3
  step video-detenido video-vel:0 8
  # selector tipo gestor de archivos: abre en la carpeta del video (Viajes + el video, con miniatura y duración)
  step video-elegir video-elegir 6
  step video-elegir-viajes video-fila:0 5
  # Atrás sube de carpeta (Viajes → Movies → memoria → almacenamientos) y en los almacenamientos cierra
  adb shell input keyevent 4; sleep 2; shot "$(printf %03d $N)-video-elegir-atras"
  adb shell input keyevent 4; sleep 2; shot "$(printf %03d $N)-video-elegir-memoria"
  adb shell input keyevent 4; sleep 2; shot "$(printf %03d $N)-video-elegir-almacenamientos"
  adb shell input keyevent 4; sleep 2; shot "$(printf %03d $N)-video-elegir-cerrado"
  step video-elegir-arriba video-elegir:arriba 5
  step video-elegir-memoria video-fila:0 4
  adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 2
  # elegir el video de Viajes: la lista pasa a ser esa carpeta
  step video-elegir-2 video-elegir 4
  step video-elegir-entrar video-fila:0 4
  step video-elegir-video video-fila:0 6
  # línea de tiempo: a la vista con los controles y saltar al segundo 6
  step video-controles video-controles 2
  step video-ir video-ir:6 3
  # 2.35 r5: el video termina (12 s) y pasa al dañado: 3 intentos, aviso y vuelta al primero; y el diagnóstico del video
  sleep 8; shot "$(printf %03d $N)-video-danado"
  sleep 6; shot "$(printf %03d $N)-video-danado-aviso"
  step video-diag video-diag 3 1
  step pagina-mapa pagina:1 3
  # deslizar de verdad sobre la tarjeta (de mapa a video y de vuelta)
  adb shell input swipe 700 200 330 200 250; sleep 3
  shot "$(printf %03d $N)-deslizar-video"
  adb shell input swipe 330 200 700 200 250; sleep 3
  shot "$(printf %03d $N)-deslizar-mapa"
  # el carrusel en cada tema (página del video y del mapa)
  for t in tema-premium:aurora tema-premium:cobalto tema-premium:faro tema-premium:carbono tema-premium:cards tema-premium:cockpit tema-premium:arco tema-premium:mirage tema-premium:cristal tema-premium:halo tema-premium: ; do
    n=${t#tema-premium:}; [ -z "$n" ] && n=clasico
    step "centro-$n" "$t" 6
    step "centro-$n-video" centro:video 6
    step "centro-$n-solo-video" video-modo:1 4
    step "centro-$n-tarjeta" video-modo:0 3
    step "centro-$n-mapa" centro:mapa 5
    step "centro-$n-explorar" explorar:1 3
    step "centro-$n-seguir" explorar:0 2
    # 2.48: la señal del límite de la vía (pasado = roja) y el aviso de una alerta de vía en cada tema
    step "centro-$n-limite" limite-demo:60:72 3
    step "centro-$n-alerta" alerta-demo:1 3
  done
  step limite-tema-quitar limite-demo:0:0 2
  step alerta-tema-quitar alerta-demo:0 2
  step ajustes-mapa-video ajustes:7 4
  scroll; scroll; shot "$(printf %03d $N)-ajustes-mapa-video-medio"
  step centro-solo centro:solo 5
  step video-aviso-preguntar video-aviso:ask 1
  step video-vel-real video-vel:x 2
fi
# ════ Parte 2: diálogos, música, idiomas y asistente ════
if part 2; then
  # ── diálogos y pantallas sueltas ──
  for d in diag-reproductor diag-mapa clima cajon ocultas musica demo-aceite reposo; do step "$d" "$d" 5 1; done
  # ── 2.54: tamaño de la caja de apps, ventana que se pide con StradaOS ya cerrada ──
  step cajon-tamano cajon-tamano 4 1
  step cajon-8 pref:drawer_cols=8 3; step cajon-8-grande pref:drawer_icon=2 3; step cajon-8-abierto cajon 4 1
  step cajon-4 pref:drawer_cols=4 3; step cajon-4-abierto cajon 4 1
  step cajon-auto pref:drawer_cols= 3; step cajon-auto-normal pref:drawer_icon= 3
  step ventana-tarde obd-ventana-tarde 7
  step inicio inicio 6
  # ── 2.47.2 (#121): alerta de velocidad (aviso rojo arriba), su ajuste y quitarla ──
  step vel-alerta vel-alerta:100:112 3
  step vel-alerta-ajuste ajustes:1 4
  scroll; scroll; scroll; shot "$(printf %03d $N)-vel-alerta-ajuste-medio"
  adb shell input keyevent 4; sleep 2
  step vel-alerta-mph unidad:mph 5
  step vel-alerta-mph-aviso vel-alerta:100:110 3
  step vel-alerta-km unidad:auto 5
  # 2.50 (#121): la alerta se quita sola a los 30 s (la captura, a los 34 s, ya no debe tenerla)
  step vel-alerta-sola vel-alerta:120:150:30 3
  step vel-alerta-sola-quitada inicio 31
  step vel-alerta-quitar vel-alerta:0:0 3
  # ── 2.48 (#93, #96, #101): límite de la vía y alertas de vía. «vias-real» baja de verdad la tesela de OpenStreetMap
  # (Overpass) del punto del emulador y la anota en vias.txt; los demás pasos usan datos de prueba ──
  step vias-real vias-real 30
  adb logcat -d -s StradaVias > $OUT/vias.txt 2>/dev/null
  step limite-demo limite-demo:60:55 3
  step limite-demo-pasado limite-demo:60:80:2 4
  step limite-alerta-radar alerta-demo:1 3
  step limite-dos-avisos vel-alerta:70:80 3
  step limite-alerta-tren alerta-demo:2 3
  step limite-alerta-reductor alerta-demo:3 3
  step limite-mph unidad:mph 5
  step limite-mph-pasado limite-demo:60:80:0 3
  step limite-km unidad:auto 5
  step limite-quitar-avisos vel-alerta:0:0 2
  step limite-alerta-quitar alerta-demo:0 2
  step limite-quitar limite-demo:0:0:0 3
  step vias-ajustes-on pref:road_alerts=true 2
  step vias-ajustes ajustes:7 4
  scroll; scroll; shot "$(printf %03d $N)-vias-ajustes-medio"
  scroll; shot "$(printf %03d $N)-vias-ajustes-medio2"
  scroll; shot "$(printf %03d $N)-vias-ajustes-abajo"
  adb shell input keyevent 4; sleep 2
  step vias-ajustes-off pref:road_alerts= 2
  # ── 2.41 (PR #82): ícono propio de cada app (editor, y los íconos de prueba en el cajón y la barra, claro y oscuro) ──
  step icono-editor icono-editor 4 1
  step icono-demo icono-demo:1 5
  step icono-cajon-oscuro cajon 4 1
  step icono-claro tema:claro 5
  step icono-cajon-claro cajon 4 1
  step icono-oscuro tema:oscuro 5
  step icono-quitar icono-demo:0 4
  # ── 2.41 (#87): mantenimientos en millas con la velocidad en km/h (Unidades, aceite, mantenimientos e inicio) ──
  step mant-millas pref:maint_unit=s:mi 4
  step mant-millas-unidades ajustes:1 4
  scroll; shot "$(printf %03d $N)-mant-millas-unidades-medio"
  step mant-millas-lista ajustes:2 4
  step mant-millas-aceite demo-aceite 5 1
  step mant-km pref:maint_unit=s:km 3
  step mant-igual pref:maint_unit= 3
  # ── 2.41 (#60): «Reproducir al abrir» junto a «Abrir una app al encender»; se simula el encendido (abre la app,
  # manda ▶ y vuelve al inicio) ──
  step encender-app pref:boot_app=s:com.android.settings/com.android.settings.Settings 3
  step encender-play pref:boot_play=true 3
  step ajustes-sistema-encender ajustes:9 4
  step al-encender al-encender 3
  sleep 6; shot "$(printf %03d $N)-al-encender-vuelve"
  adb logcat -d -s StradaBt 2>/dev/null | grep "Al encender" > $OUT/al-encender.txt
  step encender-limpiar pref:boot_app= 3
  step encender-play-off pref:boot_play= 3
  # ── 2.47: «Abrir StradaOS al encender» (Android 10+ pide «Mostrar sobre otras apps») y «Volver a StradaOS al tocar
  # Inicio» (Accesibilidad): interruptores encendidos en Ajustes → Sistema y sus dos avisos ──
  step encender-abrir pref:boot_open=true 3
  step encender-volver pref:home_guard=true 3
  step ajustes-sistema-volver ajustes:9 4
  step aviso-superponer aviso-superponer 3 1
  step aviso-inicio aviso-inicio 3 1
  step encender-abrir-off pref:boot_open= 3
  step encender-volver-off pref:home_guard= 3
  # ── 2.38 (#80, #48): bienvenida. Ajustes → Sistema con los interruptores, la animación quieta en varios instantes
  # (la luz de atrás en sus dos pasadas, el final abriéndose y todo iluminado) y la animación completa (al final se quita)
  step bienvenida-nombre pref:user_name=Andres 2
  step bienvenida-on pref:welcome_on=true 3
  step ajustes-sistema-bienvenida ajustes:9 4
  scroll; shot "$(printf %03d $N)-ajustes-sistema-bienvenida-medio"
  for ms in 600 1300 1900 2600 3800 4700 5400 6400; do step "bienvenida-$ms" "bienvenida:$ms" 3; done
  step bienvenida-completa bienvenida 2
  sleep 3; shot "$(printf %03d $N)-bienvenida-completa-5s"
  sleep 6; shot "$(printf %03d $N)-bienvenida-completa-fin"
  step bienvenida-tocar bienvenida 1
  adb shell input tap 512 300; sleep 2; shot "$(printf %03d $N)-bienvenida-saltada"
  # 2.50 (#118): saludo como la navegación (Android 5+), y el estado de la última voz en Ajustes → Sistema
  step bienvenida-voz-nav voz-saludo:1 2
  step bienvenida-voz-nav-ver bienvenida 12
  step ajustes-sistema-voz ajustes:9 4
  scroll; shot "$(printf %03d $N)-ajustes-sistema-voz-medio"
  adb shell input keyevent 4; sleep 2
  step bienvenida-voz-musica voz-saludo:0 2
  # ── 2.38 (#79): exportar la app Bluetooth de fábrica (lista y exportar todas a la memoria de la pantalla) ──
  step exportar-bt exportar-bt 4 1
  step exportar-bt-todas exportar-bt-todas 30
  z=$(adb shell ls /sdcard/StradaDiag/ 2>/dev/null | tr -d '\r' | grep apps-bluetooth | tail -1)
  { echo "archivo: $z"; [ -n "$z" ] && adb pull "/sdcard/StradaDiag/$z" /tmp/exp.zip >/dev/null 2>&1 && unzip -l /tmp/exp.zip && unzip -p /tmp/exp.zip info.txt | head -60; } > $OUT/exportar-bt.txt 2>&1
  adb shell input keyevent 4; sleep 2
  # ── música: fuentes simuladas y diagnóstico con cada una ──
  MUS="aa-simular:1 aa-notif:Cancion_de_prueba,30,200 aa-rcc:Cancion_de_prueba,200 hcn-sim:/sdcard/Music/prueba.mp3,start,10,200"
  # el aviso del Bluetooth del sistema solo se puede simular hasta Android 7 (después Android lo protege)
  [ "$API" -ge 21 ] && [ "$API" -lt 26 ] && MUS="$MUS avrcp-sim:Cancion_de_prueba,StradaOS,3,10,200"
  for m in $MUS; do step "musica-${m%%:*}" "$m" 4; step "diag-${m%%:*}" diag-reproductor 5 1; done
  # 2.50 (#103): pantalla HCN con una canción y el Bluetooth mandando la misma: la fuente sigue siendo la de la pantalla
  if [ "$API" -ge 21 ] && [ "$API" -lt 26 ]; then
    step hcn-bt-misma "hcn-sim:/sdcard/Music/prueba.mp3,start,10,200" 4
    for k in 1 2 3; do step "hcn-bt-avrcp-$k" "avrcp-sim:prueba,Otro,3,$((20+k)),200" 2; done
    step hcn-bt-diag diag-reproductor 5 1
  fi
  step musica-hcn-off "hcn-sim:,stop,0,0" 3
  step musica-aa-off aa-simular:0 3
  step diag-final diag-reproductor 5 1
  # ── 2.47: pantallas TW / Topway (com.tw.bt): la canción llega por com.unisound…SEND_ID3_INFO (si avanza el tiempo, suena) ──
  for s in 10000 11000 12000; do adb shell am broadcast -a com.unisound.intent.action.SEND_ID3_INFO --es musicTitle Cancion_TW --es musicArtist StradaOS_TW --ei musicProgress $s --ei musicDuration 200000 >/dev/null 2>&1; sleep 1; done
  step musica-tw diag-reproductor 5 1
  adb shell am broadcast -a com.unisound.intent.action.SEND_ID3_INFO --ei musicProgress 0 >/dev/null 2>&1; sleep 1
  step musica-tw-fin diag-reproductor 5 1
  # ── 2.54: Bluetooth de fábrica NWD (com.bt) y avisos de Z-Link para el diagnóstico ──
  adb shell am broadcast -a com.bt.ACTION_AVRCP_MUSIC_ID3 --es extra_avrcp_id3_title Cancion_NWD --es extra_avrcp_id3_artist Artista_NWD >/dev/null 2>&1
  adb shell am broadcast -a com.zjinnova.zlink --es status CONNECTED >/dev/null 2>&1; sleep 1
  step musica-nwd diag-reproductor 5 1
  adb shell am broadcast -a com.bt.ACTION_AVRCP_RELEASE >/dev/null 2>&1; sleep 1
  step musica-nwd-fin inicio 3
  # ── 2.55.1 (#157): botones del Bluetooth NWD por su servicio (com.bt.bc03 + «Musica BT» com.nwd.bt.music). SOPORTE A UNA
  # PANTALLA: (1) con solo com.bt.bc03 (como otra pantalla NWD) NO debe usarse el camino nuevo; (2) con las dos apps,
  # siguiente/anterior/play deben llegarle al servicio como playControl 2/3/0; (3) «ANTES» (nwd-botones:0) no le llega nada ──
  if [ "$API" -ge 21 ]; then
    NT=$OUT/nwd.txt
    { bash .github/scripts/nwd-falso/build.sh /tmp/nwd-bc03.apk && adb install -r /tmp/nwd-bc03.apk \
      && bash .github/scripts/nwd-falso/build.sh /tmp/nwd-musica.apk com.nwd.bt.music; } > $NT 2>&1
    nwd_llego() {   # playControl que le llegaron al servicio falso desde la marca $1
      adb logcat -d -s NWDFALSO:I | tr -d '\r' | awk -v m="$1" 'index($0,m){f=1;next} f' | grep -oE "playControl [0-9]+" | sed 's/playControl //' | tr '\n' ' ' | sed 's/ $//'
    }
    nwd_id3() { adb shell am broadcast -a com.bt.ACTION_AVRCP_MUSIC_ID3 --es extra_avrcp_id3_title Cancion_NWD --es extra_avrcp_id3_artist Artista_NWD >/dev/null 2>&1; sleep 2; }
    # (1) solo com.bt.bc03: los botones siguen como antes (tecla multimedia)
    adb shell log -p i -t NWDFALSO "== nwd solo-bc03 =="
    nwd_id3; step nwd-solo-inicio inicio 3
    step nwd-solo-siguiente boton-musica:1 3
    L=$(nwd_llego "== nwd solo-bc03 =="); v=FALLA; [ -z "$L" ] && v=BIEN
    echo "$v | solo com.bt.bc03 (otra pantalla): al servicio le llegó: ${L:-nada} (debe ser nada)" >> $NT
    # (2) con «Musica BT» también (la pantalla del #157); NwdBt revisa las apps cada 30 s
    adb install -r /tmp/nwd-musica.apk >> $NT 2>&1; sleep 31
    adb shell log -p i -t NWDFALSO "== nwd arreglo =="
    nwd_id3; step nwd-inicio inicio 3
    step nwd-siguiente boton-musica:1 3
    step nwd-anterior boton-musica:-1 3
    step nwd-play boton-musica:0 3
    step nwd-diag diag-reproductor 5 1
    L=$(nwd_llego "== nwd arreglo =="); v=FALLA; [ "$L" = "2 3 0" ] && v=BIEN
    echo "$v | ARREGLO (2.55.1, pantalla del #157): playControl ${L:-nada} (debe ser 2 3 0)" >> $NT
    # (3) como antes de la 2.55.1
    adb shell log -p i -t NWDFALSO "== nwd antes =="
    step nwd-antes nwd-botones:0 3
    step nwd-antes-siguiente boton-musica:1 3
    L=$(nwd_llego "== nwd antes =="); echo "ANTES (2.55.0): playControl ${L:-nada} (sin el arreglo no le llega nada)" >> $NT
    step nwd-antes-fin nwd-botones:1 3
    adb shell am broadcast -a com.bt.ACTION_AVRCP_RELEASE >/dev/null 2>&1; sleep 1
    adb uninstall com.nwd.bt.music >/dev/null 2>&1; adb uninstall com.bt.bc03 >/dev/null 2>&1; sleep 2
    adb logcat -d -s NWDFALSO:I >> $NT 2>&1
    step nwd-fin inicio 3
    # ── 2.56.1 (Jeffer, NWD K2401): música USB de la app de fábrica com.nwd.android.music.ui (app falsa, mismos avisos).
    # SOPORTE A UNA PANTALLA: (0) la misma clase de avisos en una pantalla SIN esa app: igual que siempre (Android 6 los
    # pierde; Android 13+ sí los abre); (1) «ANTES» (nwd-musica:0): se pierden; (2) ARREGLO: canción, botones 0 1 2, el
    # Bluetooth no la tapa mientras suena, al pausar pasa al Bluetooth que acaba de avisar, y en pausa no se lo quita ──
    MN=$OUT/nwd-musica.txt
    { bash .github/scripts/nwd-musica-falsa/build.sh /tmp/nwdm-otra.apk com.falso.nwdotra && adb install -r /tmp/nwdm-otra.apk \
      && bash .github/scripts/nwd-musica-falsa/build.sh /tmp/nwdm.apk; adb push .github/scripts/nwd-musica-falsa/prueba.mp3 /sdcard/Download/nwd-prueba.mp3; } > $MN 2>&1
    nm_avisa() { local q=$1; shift; adb shell am broadcast -f 32 -n $q/com.visualframe.nwdmusic.Mando "$@" >/dev/null 2>&1; sleep 2; }
    nm_tiempo() { adb shell am broadcast -a com.nwd.ACTION_REFRESH_WIDGETPLAYTIME --el extra_widgetcurtime $1 --el extra_widgettotaltime 200000 >/dev/null 2>&1; }
    nm_suena() { rm -f /tmp/nm-para; ( s=30000; while [ ! -f /tmp/nm-para ]; do nm_tiempo $s; s=$((s+1000)); sleep 0.7; done ) & NML=$!; sleep 2; }
    nm_calla() { touch /tmp/nm-para; wait $NML 2>/dev/null; }
    # ¿la tarjeta muestra $1? $2 = si | no (lo que debe pasar; «dato» = solo anotar), $3 = descripción. Se le pregunta a la
    # propia StradaOS (gancho pista-visible): «uiautomator» no puede leer la pantalla mientras el tiempo avanza cada segundo
    nm_ve() {
      local r=no v=BIEN l
      NMK=$((${NMK:-0}+1)); adb shell log -p i -t StradaPista "== mira $NMK =="
      adb shell am start -n $ACT --es prueba pista-visible >/dev/null 2>&1; sleep 2
      l=$(adb logcat -d -s StradaPista:I | tr -d '\r' | awk -v m="== mira $NMK ==" 'index($0,m){f=1;next} f' | head -1 | sed 's/^.*StradaPista[^:]*: //')
      [ -z "$l" ] && r=sin-lectura
      echo "$l" | grep -q "$1" && r=si
      if [ "$2" = dato ]; then v=DATO; elif [ "$r" != "$2" ]; then v=FALLA; fi
      echo "$v | $3: «$1»: $r (debe ser: $2) | tarjeta: $l" >> $MN
    }
    LAZY=no; [ "$API" -ge 33 ] && LAZY=si
    step nwdm-otra-inicio musica-reiniciar 4
    nm_avisa com.falso.nwdotra --es titulo Cancion_OTRA --es artista Artista_OTRA --ei suena 1
    step nwdm-otra inicio 3; nm_ve Cancion_OTRA $LAZY "(0) pantalla sin la app, igual que en la 2.56.0"
    adb uninstall com.falso.nwdotra >/dev/null 2>&1
    adb install -r /tmp/nwdm.apk >> $MN 2>&1
    step nwdm-antes nwd-musica:0 4
    nm_avisa com.nwd.android.music.ui --es titulo Cancion_ANTES --es artista Artista_ANTES --ei suena 1
    step nwdm-antes-inicio inicio 3; nm_ve Cancion_ANTES dato "(1) ANTES (2.56.0)"
    step nwdm-arreglo nwd-musica:1 4
    # el primer aviso de la app al arrancar (sin nada sonando) y luego la canción de verdad
    nm_avisa com.nwd.android.music.ui --es titulo "1.Vieja.mp3" --ei suena 0 --ei vacio 1
    nm_avisa com.nwd.android.music.ui --es titulo Cancion_USB.mp3 --es artista Artista_USB --ei suena 1
    nm_suena
    step nwdm-suena inicio 3; nm_ve Cancion_USB si "(2) ARREGLO, canción"; nm_ve Artista_USB si "(2) ARREGLO, artista"
    nm_ve "Cancion_USB.mp3" no "(2) sin la extensión del archivo"
    adb shell log -p i -t NWDMFALSO "== nwdm botones =="
    step nwdm-siguiente boton-musica:1 3
    step nwdm-anterior boton-musica:-1 3
    step nwdm-play boton-musica:0 3
    L=$(adb logcat -d -s NWDMFALSO:I | tr -d '\r' | awk -v m="== nwdm botones ==" 'index($0,m){f=1;next} f' | grep -oE "boton -?[0-9]+" | sed 's/boton //' | tr '\n' ' ' | sed 's/ $//')
    v=FALLA; [ "$L" = "0 1 2" ] && v=BIEN
    echo "$v | (2) ARREGLO, botones: ${L:-nada} (debe ser 0 1 2)" >> $MN
    nwd_id3; step nwdm-bt-no-tapa inicio 3; nm_ve Cancion_USB si "(2) suena la USB: el Bluetooth no la tapa"
    step nwdm-diag diag-reproductor 5 1
    # etiquetas y carátula del archivo
    nm_avisa com.nwd.android.music.ui --es titulo "01_archivo.mp3" --es ruta /sdcard/Download/nwd-prueba.mp3 --ei suena 1
    step nwdm-etiquetas inicio 3; nm_ve "Titulo Etiqueta" si "(2) título de las etiquetas del archivo"
    nm_ve "Artista Etiqueta" si "(2) artista de las etiquetas del archivo"
    step nwdm-etiquetas-diag diag-reproductor 5 1
    # el Bluetooth avisa y la USB se pausa: el usuario se está pasando al Bluetooth
    nwd_id3; nm_calla
    nm_avisa com.nwd.android.music.ui --es titulo Cancion_USB.mp3 --es artista Artista_USB --ei suena 0
    step nwdm-pasa-bt inicio 3; nm_ve Cancion_NWD si "(2) al pausar la USB pasa al Bluetooth que acaba de avisar"
    nm_avisa com.nwd.android.music.ui --es titulo Cancion_USB.mp3 --es artista Artista_USB --ei suena 0
    step nwdm-pausa-no-quita inicio 3; nm_ve Cancion_NWD si "(2) la USB en pausa no le quita la tarjeta al Bluetooth"
    adb shell am broadcast -a com.bt.ACTION_AVRCP_RELEASE >/dev/null 2>&1; sleep 1
    # sin avisos de tiempo durante 4 s: se marca en pausa; y al cerrarse la app se borra
    nm_avisa com.nwd.android.music.ui --es titulo Cancion_FIN --es artista Artista_FIN --ei suena 1
    nm_tiempo 5000; sleep 6
    step nwdm-sin-tiempo inicio 3; nm_ve Cancion_FIN si "(2) sin avisos de tiempo queda la canción, en pausa"
    adb shell am broadcast -a com.nwd.action.MEDIA_SERVICE_DIED >/dev/null 2>&1; sleep 1
    step nwdm-cerrada inicio 3; nm_ve Cancion_FIN no "(2) la app de fábrica se cerró"
    adb uninstall com.nwd.android.music.ui >/dev/null 2>&1; adb shell rm -f /sdcard/Download/nwd-prueba.mp3; sleep 1
    step nwdm-fin musica-reiniciar 4
    adb logcat -d -s NWDMFALSO:I >> $MN 2>&1
  fi
  # ── 2.54 r2: Z-Link con la sesión multimedia VACÍA (app falsa com.falso.zlink, como la de Javier): el reproductor dice
  # «CarPlay · Z-Link» / «Música del celular» mientras suene; los botones siguen yendo por la tecla multimedia ──
  if [ "$API" -ge 21 ]; then
    ZT=$OUT/zlink.txt
    { bash .github/scripts/zlink-falso/build.sh /tmp/zlink-falso.apk && adb install -r /tmp/zlink-falso.apk; } > $ZT 2>&1
    LC=$PKG/com.stradaos.launcher.MediaListener
    ZOLD=$(adb shell settings get secure enabled_notification_listeners | tr -d '\r')
    if [ "$API" -ge 27 ]; then adb shell cmd notification allow_listener $LC; else adb shell settings put secure enabled_notification_listeners $LC; fi
    sleep 4
    # la app Music del emulador (Android 6) se queda con una sesión con datos de pasos anteriores, y una sesión con datos
    # le gana a la vacía de Z-Link (así debe ser): se cierra para que la de Z-Link sea la que se muestra, como en la NWD
    adb shell am force-stop com.android.music >/dev/null 2>&1; sleep 2
    adb shell am start -n com.falso.zlink/.Z --es sonido 1 >/dev/null 2>&1; sleep 5
    zl_visto() {   # ¿se ve «Música del celular» en el inicio?
      adb shell uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1; adb pull /data/local/tmp/ui.xml /tmp/ui.xml >/dev/null 2>&1
      if grep -qE "M(ú|&#250;)sica del celular" /tmp/ui.xml 2>/dev/null; then echo "$1: VISTO «Música del celular»" >> $ZT; else echo "$1: NO se ve «Música del celular»" >> $ZT; fi
    }
    step zlink-real inicio 4; zl_visto "sonido real del emulador"
    step zlink-real-diag diag-reproductor 5 1
    # el emulador va con -noaudio: si el silencio no cuenta como música, se fuerza para probar lo demás
    step zlink-forzado zlink-sonido:1 4
    step zlink-inicio inicio 3; zl_visto "sonido forzado"
    step zlink-diag diag-reproductor 5 1
    step zlink-siguiente boton-musica:1 3
    step zlink-anterior boton-musica:-1 3
    step zlink-play boton-musica:0 3
    # en pausa sigue diciendo «CarPlay · Z-Link» (hasta 10 min sin sonido)
    step zlink-pausa zlink-sonido:0 4
    step zlink-pausa-inicio inicio 3; zl_visto "en pausa"
    # Z-Link se cierra: vuelve «Nada sonando»
    adb shell am start -n com.falso.zlink/.Z --es fin 1 >/dev/null 2>&1; sleep 4
    step zlink-fin zlink-sonido:real 4
    step zlink-fin-inicio inicio 3; zl_visto "Z-Link cerrada (debe decir NO)"
    step zlink-fin-diag diag-reproductor 5 1
    # ── 2.54.1 (Phil Gable): la app que SUENA tiene la sesión vacía (com.falso.musica) y otra app tiene una canción vieja
    # en pausa (com.falso.vieja). En la 2.54.0 el reproductor se pasaba a la vieja y «siguiente» le llegaba a ella.
    # Primero con el arreglo (debe llegarle a la que suena) y luego como la 2.54.0 («ANTES», le llega a la vieja).
    MT=$OUT/musica254.txt
    { bash .github/scripts/zlink-falso/build.sh /tmp/vieja.apk com.falso.vieja && adb install -r /tmp/vieja.apk \
      && bash .github/scripts/zlink-falso/build.sh /tmp/musica.apk com.falso.musica && adb install -r /tmp/musica.apk; } > $MT 2>&1
    # primero suena la de la sesión vacía (queda como la que se muestra) y después aparece la vieja en pausa
    adb shell am start -n com.falso.musica/com.falso.zlink.Z --es sonido 1 >/dev/null 2>&1; sleep 5
    adb shell am start -n com.falso.vieja/com.falso.zlink.Z --es estado pausa >/dev/null 2>&1; sleep 5
    for MODO in 0 1; do
      adb shell log -p i -t ZLINKFALSO "== modo $MODO =="   # marca: solo cuenta lo que llega después (no se borra el registro)
      adb shell log -p i -t StradaMusica "== modo $MODO =="
      step musica254-modo$MODO musica-254:$MODO 4
      step musica254-inicio$MODO inicio 3
      step musica254-siguiente$MODO boton-musica:1 3
      step musica254-diag$MODO diag-reproductor 5 1
      L=$(adb logcat -d -s ZLINKFALSO:I | tr -d '\r' | awk -v m="== modo $MODO ==" 'index($0,m){f=1;next} f' | grep -E "(tecla|control)" | sed 's/.*ZLINKFALSO[^:]*: //' | tr '\n' ';')
      quien=$(echo "$L" | grep -oE "com\.falso\.[a-z]+" | sort -u | tr '\n' ' ')
      # qué sesión muestra StradaOS: la última «se muestra» desde la marca (si no cambió, la de antes de la marca)
      SM=$(adb logcat -d -s StradaMusica:I | tr -d '\r' | grep -E "se muestra|== modo $MODO ==" | awk -v m="== modo $MODO ==" 'index($0,m){f=1;next} {last=$0} END{print last}' | sed 's/.*se muestra //')
      SM2=$(adb logcat -d -s StradaMusica:I | tr -d '\r' | awk -v m="== modo $MODO ==" 'index($0,m){f=1;next} f && /se muestra/' | tail -1 | sed 's/.*se muestra //')
      SM=${SM2:-$SM}
      if [ "$MODO" = 1 ]; then echo "ANTES (2.54.0): se muestra $SM | siguiente le llegó a: ${quien:-nadie} | $L" >> $MT
      else v=FALLA; [ "$SM" = com.falso.musica ] && v=BIEN
        echo "$v | ARREGLO (2.54.1): se muestra $SM | siguiente le llegó a: ${quien:-nadie} | $L" >> $MT; fi
    done
    step musica254-fin musica-254:0 3
    for P in vieja musica; do adb shell am start -n com.falso.$P/com.falso.zlink.Z --es fin 1 >/dev/null 2>&1; done; sleep 3
    adb uninstall com.falso.vieja >/dev/null 2>&1; adb uninstall com.falso.musica >/dev/null 2>&1
    # ── 2.55.2 (Phil Gable): pantalla TW (com.tw.bt + servicio de comandos com.tw.service.xt, apps falsas) con una app de
    # música instalada EN LA PANTALLA que suena (com.falso.pantalla, como su Apple Music). SOPORTE A UNA PANTALLA:
    # (1) ARREGLO: con la canción del Bluetooth TW quieta (no suena) y la tarjeta en «Bluetooth» (como en sus fotos),
    #     siguiente/anterior/pausa/play deben llegarle a la app de la pantalla y NADA al servicio TW;
    # (2) con el Bluetooth TW sonando (su tiempo avanza), siguiente sigue yendo al servicio TW (25), como antes;
    # (3) «ANTES» (tw-app:0, como la 2.55.1): siguiente se va al servicio TW (25), que es el fallo de Phil.
    # Las pantallas sin com.tw.bt no pasan por aquí: las pruebas de arriba (musica254, zlink, nwd) siguen igual.
    TT=$OUT/tw-app.txt
    { bash .github/scripts/tw-falso/build.sh /tmp/tw-xt.apk && adb install -r /tmp/tw-xt.apk \
      && bash .github/scripts/tw-falso/build.sh /tmp/tw-bt.apk com.tw.bt && adb install -r /tmp/tw-bt.apk \
      && bash .github/scripts/zlink-falso/build.sh /tmp/pantalla.apk com.falso.pantalla && adb install -r /tmp/pantalla.apk; } > $TT 2>&1
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es estado sonando >/dev/null 2>&1; sleep 5
    step tw-app-reiniciar musica-reiniciar 6
    tw_id3() { adb shell am broadcast -a com.unisound.intent.action.SEND_ID3_INFO --es musicTitle Cancion_TW --es musicArtist Celular_TW --ei musicProgress $1 --ei musicDuration 200000 >/dev/null 2>&1; }
    tw_llego() {   # botones que les llegaron desde la marca $1: «tw:25» (servicio TW) o «app:siguiente» (app de la pantalla)
      adb logcat -d -s TWFALSO:I ZLINKFALSO:I | tr -d '\r' | awk -v m="$1" 'index($0,m){f=1;next} f' \
        | sed -nE 's/.*com\.tw\.service\.xt: boton ([0-9]+).*/tw:\1/p; s/.*com\.falso\.pantalla: control ([a-z]+).*/app:\1/p; s/.*com\.falso\.pantalla: ignora ([a-z]+).*/ignora:\1/p; s/.*com\.falso\.pantalla: tecla ([0-9]+).*/tecla:\1/p' | tr '\n' ' ' | sed 's/ $//'
    }
    # ── 2.56.1 (#162, jaheaga): com.tw.bt repite cada 90 s la última canción del celular y tapaba la de la app que suena.
    # ANTES (tw-tapa:0): se ve la vieja; ARREGLO: sigue la de la app; con el Bluetooth TW sonando de verdad, entra como siempre
    # (volver al frente refresca la tarjeta con la app que suena: por eso se mira sin «inicio», como si el usuario no tocara nada)
    step tw-tapa-antes tw-tapa:0 4
    tw_id3 5000; sleep 1; tw_id3 5000; sleep 1; shot "$(printf %03d $N)-tw-tapa-antes-quieto"
    nm_ve Cancion_TW dato "#162 ANTES (2.56.0)"
    step tw-tapa-arreglo tw-tapa:1 4
    tw_id3 5000; sleep 1; tw_id3 5000; sleep 1; shot "$(printf %03d $N)-tw-tapa-arreglo-quieto"
    nm_ve "Cancion de la pantalla" si "#162 ARREGLO: sigue la canción de la app que suena"
    step tw-tapa-diag diag-reproductor 5 1
    ( for s in 40000 41000 42000 43000 44000 45000 46000 47000 48000 49000 50000 51000 52000 53000 54000; do tw_id3 $s; sleep 1; done ) &
    TWL=$!; sleep 4; shot "$(printf %03d $N)-tw-tapa-suena-bt"; nm_ve Cancion_TW si "#162 el Bluetooth TW suena de verdad: entra como siempre"
    wait $TWL 2>/dev/null; sleep 4
    step tw-tapa-vuelve musica-reiniciar 6
    # (1) arreglo: el Bluetooth TW manda su canción sin avanzar (como los avisos de la TW de Phil) → tarjeta «Bluetooth»
    tw_id3 5000; sleep 4
    step tw-app-inicio inicio 3
    adb shell log -p i -t TWFALSO "== tw arreglo =="
    step tw-app-siguiente boton-musica:1 3
    step tw-app-anterior boton-musica:-1 3
    step tw-app-pausa boton-musica:0 3
    step tw-app-play boton-musica:0 3
    step tw-app-diag diag-reproductor 5 1
    L=$(tw_llego "== tw arreglo =="); v=FALLA; [ "$L" = "app:siguiente app:anterior app:pausa app:play" ] && v=BIEN
    echo "$v | ARREGLO (2.55.2, pantalla TW con app de la pantalla): ${L:-nada} (debe ser app:siguiente app:anterior app:pausa app:play)" >> $TT
    # (2) el Bluetooth TW suena (su tiempo avanza cada segundo): siguiente va al servicio TW, como antes
    ( for s in 20000 21000 22000 23000 24000 25000 26000 27000 28000 29000; do tw_id3 $s; sleep 1; done ) &
    TWL=$!; sleep 4
    adb shell log -p i -t TWFALSO "== tw bluetooth =="
    step tw-bt-siguiente boton-musica:1 2
    wait $TWL 2>/dev/null; sleep 4
    L=$(tw_llego "== tw bluetooth =="); v=FALLA; [ "$L" = "tw:25" ] && v=BIEN
    echo "$v | BLUETOOTH TW SONANDO: ${L:-nada} (debe ser tw:25, como antes)" >> $TT
    # (2b) r2: la app de la pantalla IGNORA los controles de otras apps (lo que podría hacer Apple Music en la TW de Phil):
    # tras 2 s sin cambios se prueba la tecla multimedia a su sesión, que sí atiende → «ignora:siguiente tecla:87»
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es estado sonando --es ignora 1 >/dev/null 2>&1; sleep 3
    adb shell log -p i -t TWFALSO "== tw ignora =="
    step tw-ignora-siguiente boton-musica:1 6
    step tw-ignora-diag diag-reproductor 5 1
    L=$(tw_llego "== tw ignora =="); v=FALLA; [ "$L" = "ignora:siguiente tecla:87" ] && v=BIEN
    echo "$v | r2, APP QUE IGNORA LOS CONTROLES: ${L:-nada} (debe ser ignora:siguiente tecla:87)" >> $TT
    # r3: ya aprendió que a esta app le sirve la tecla: el siguiente va directo (sin «ignora»); y la pausa manda la tecla
    # exacta PAUSE (127), no la que alterna, y deja la app en pausa
    adb shell log -p i -t TWFALSO "== tw recuerda =="
    step tw-recuerda-siguiente boton-musica:1 3
    step tw-recuerda-pausa boton-musica:0 6
    L=$(tw_llego "== tw recuerda =="); v=FALLA; [ "$L" = "tecla:87 ignora:pausa tecla:127" ] && v=BIEN
    echo "$v | r3, RECUERDA EL CAMINO Y PAUSA EXACTA: ${L:-nada} (debe ser tecla:87 ignora:pausa tecla:127)" >> $TT
    # Android 6: «state=2»; Android 14: «{state=PAUSED(2)»
    S=$(adb shell dumpsys media_session 2>/dev/null | tr -d '\r' | grep -A40 "com.falso.pantalla" | grep -oE "state=([A-Z_]+\()?[0-9]+" | head -1)
    v=FALLA; case "$S" in state=2|state=PAUSED\(2) v=BIEN;; esac
    echo "$v | r3, LA APP QUEDÓ EN PAUSA: ${S:-?} (debe ser state=2)" >> $TT
    # r4: sin nada aprendido, «siguiente» aprende el camino 2 y la pausa (que no ha aprendido nada) lo usa directo
    step tw-olvidar tw-olvidar 2
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es estado sonando >/dev/null 2>&1; sleep 3
    adb shell log -p i -t TWFALSO "== tw comparte =="
    step tw-comparte-siguiente boton-musica:1 6
    step tw-comparte-pausa boton-musica:0 3
    L=$(tw_llego "== tw comparte =="); v=FALLA; [ "$L" = "ignora:siguiente tecla:87 tecla:127" ] && v=BIEN
    echo "$v | r4, PAUSA USA EL CAMINO QUE APRENDIÓ SIGUIENTE: ${L:-nada} (debe ser ignora:siguiente tecla:87 tecla:127)" >> $TT
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es ignora 0 >/dev/null 2>&1; sleep 2
    step tw-recuerda-play boton-musica:0 3
    # (3) como la 2.55.1: el fallo de Phil
    step tw-antes-tapa tw-tapa:0 2
    step tw-antes tw-app:0 3
    tw_id3 5000; sleep 2
    adb shell log -p i -t TWFALSO "== tw antes =="
    step tw-antes-siguiente boton-musica:1 3
    L=$(tw_llego "== tw antes =="); echo "ANTES (2.55.1): ${L:-nada} (sin el arreglo se va al servicio TW: tw:25)" >> $TT
    step tw-antes-fin tw-app:1 3
    step tw-antes-tapa-fin tw-tapa:1 2
    adb shell am broadcast -a com.unisound.intent.action.SEND_ID3_INFO --ei musicProgress 0 >/dev/null 2>&1
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es fin 1 >/dev/null 2>&1; sleep 3
    # ── 2.62 (#187, #170): TW de antes (com.tw.bt de 2021): no contesta GET_ID3_INFO; avisa con com.tw.btmusic.info y, al abrir,
    # la canción se le pregunta al servicio del equipo. (#172): si el volumen de Android no se mueve, − y + van al servicio.
    adb uninstall com.falso.pantalla >/dev/null 2>&1
    tw_abre() { adb shell am force-stop $PKG; sleep 1; adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 18; }
    tw_viejo() { adb shell am broadcast -a com.tw.btmusic.info --es musicTitle $1 --es musicaArtist Artista_TW >/dev/null 2>&1; sleep 2; }
    tw_suena() { adb shell am broadcast -a com.unisound.intent.action.BT_MUSIC_PLAYING_STATE --ei mPlayState $1 >/dev/null 2>&1; sleep 2; }
    tw_debe() { local v=FALLA; [ "$2" = "$3" ] && v=BIEN; echo "$v | 2.62 $1: ${2:-nada} (debe ser: ${3:-nada})" >> $TT; }
    tw_abre; nm_ve Cancion_que_ya_sonaba si "2.62 #187 la canción que ya sonaba al abrir"
    step tw-viejo-antes tw-viejo:0 6; tw_viejo Cancion_vieja_0; nm_ve Cancion_vieja_0 no "2.62 #187 ANTES (2.61)"
    step tw-viejo-arreglo tw-viejo:1 8; tw_suena 10; tw_viejo Cancion_vieja_1; nm_ve Cancion_vieja_1 si "2.62 #187 ARREGLO, canción nueva"
    adb shell log -p i -t TWFALSO "== tw de antes =="
    step tw-viejo-inicio inicio 2; step tw-viejo-pausa boton-musica:0 3; tw_suena 11; step tw-viejo-en-pausa inicio 2; step tw-viejo-siguiente boton-musica:1 3; step tw-viejo-anterior boton-musica:-1 3
    tw_debe "#187 botones" "$(tw_llego "== tw de antes ==")" "tw:23 tw:25 tw:24"
    step tw-viejo-diag diag-reproductor 5 1
    # r2 (SirLentas, 31 dic.): la sesión del Bluetooth de Android se queda con un «en pausa» viejo mientras suena. La pausa debe ir a
    # esa sesión (no al servicio, que en su pantalla no hace nada) y solo si la pantalla no avisa el cambio se prueba el servicio
    # el toque tarda 1-2 s en llegar: se espera a verlo en la app falsa antes de seguir (si no, el aviso de la pantalla se le adelanta)
    tw_van() { adb logcat -d -s ZLINKFALSO:I | grep -c 'com.falso.pantalla: control'; }
    tw_toca() { local n=$(tw_van) k; adb shell am start -n $ACT --es prueba boton-musica:$1 >/dev/null 2>&1; for k in $(seq 1 20); do [ "$(tw_van)" -gt "$n" ] && break; sleep 0.4; done; }
    adb install -r /tmp/pantalla.apk >/dev/null 2>&1; step tw-sesion tw-sesion:com.falso.pantalla 2
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es estado pausa >/dev/null 2>&1; sleep 4
    step tw-sesion-inicio inicio 2; tw_suena 10; tw_viejo Cancion_vieja_1
    adb shell log -p i -t TWFALSO "== tw r2 =="
    tw_toca 0; tw_suena 11; sleep 2; tw_toca 0; tw_suena 10; sleep 2; tw_toca 1; tw_toca -1; sleep 3
    tw_debe "#187 r2, sesión con un «en pausa» viejo" "$(tw_llego "== tw r2 ==")" "app:pausa app:play app:siguiente app:anterior"
    adb shell log -p i -t TWFALSO "== tw r2 callada =="; tw_toca 0; sleep 4
    tw_debe "#187 r2, la pantalla no avisa el cambio" "$(tw_llego "== tw r2 callada ==")" "app:pausa tw:23"
    step tw-sesion-diag diag-reproductor 5 1
    adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es fin 1 >/dev/null 2>&1; sleep 2
    step tw-sesion-fin tw-sesion: 2; adb uninstall com.falso.pantalla >/dev/null 2>&1; sleep 2; tw_viejo Cancion_vieja_1
    adb shell am broadcast -a com.android.bt.disconnected >/dev/null 2>&1; sleep 2; nm_ve Cancion_vieja_1 no "2.62 #187 el celular se desconecta"
    # volumen: normal, el de Android se mueve y al servicio no le llega nada; quieto (como en el #172), le llega
    step tw-vol-tema tema-premium:arco 7; adb shell log -p i -t TWFALSO "== tw volumen normal =="
    step tw-vol-normal volumen:-1 3; step tw-vol-normal-2 volumen:1 3; tw_debe "#172 normal, el volumen de Android sí se mueve" "$(tw_llego "== tw volumen normal ==")" ""
    step tw-vol-quieto volumen-quieto:1 2; adb shell log -p i -t TWFALSO "== tw volumen quieto =="
    step tw-vol-baja volumen:-1 3; step tw-vol-sube volumen:1 3; step tw-vol-sube-2 volumen:1 3; tw_debe "#172 ARREGLO, el de Android está quieto" "$(tw_llego "== tw volumen quieto ==")" "tw:41 tw:40 tw:40"
    step tw-vol-diag diag-reproductor 5 1; step tw-vol-fin volumen-quieto:0 2; step tw-vol-tema-fin tema-premium: 6
    # la TW de siempre (contesta SEND_ID3_INFO) no usa nada de lo anterior
    tw_abre; tw_id3 5000; sleep 2; tw_viejo Cancion_que_no_va; nm_ve Cancion_que_no_va no "2.62 la TW de siempre no usa los avisos de las de antes"
    adb uninstall com.tw.bt >/dev/null 2>&1; adb uninstall com.tw.service.xt >/dev/null 2>&1; tw_abre
    for P in com.falso.pantalla com.tw.bt com.tw.service.xt; do adb uninstall $P >/dev/null 2>&1; done; sleep 2
    step tw-app-fin musica-reiniciar 5
    adb logcat -d -s TWFALSO:I >> $TT 2>&1
    adb logcat -d -s ZLINKFALSO:I >> $ZT 2>&1
    if [ "$API" -ge 27 ]; then adb shell cmd notification disallow_listener $LC
    elif [ -z "$ZOLD" ] || [ "$ZOLD" = "null" ]; then adb shell settings delete secure enabled_notification_listeners
    else adb shell settings put secure enabled_notification_listeners "$ZOLD"; fi
    adb uninstall com.falso.zlink >/dev/null 2>&1; sleep 2
  fi
  # ── 2.36 (#76): carátula por internet: ajuste, prueba paso a paso (con red real del emulador) y búsqueda con una pista ──
  step caratulas-on pref:cover_online=true 3
  step ajustes-musica-caratulas ajustes:8 4
  scroll; scroll; shot "$(printf %03d $N)-ajustes-musica-caratulas-medio"
  step caratula-prueba caratula-prueba 40 0
  adb shell cat /sdcard/StradaDiag/caratulas.txt > $OUT/caratulas.txt 2>/dev/null
  adb shell input swipe 600 450 600 150 400; sleep 1; shot "$(printf %03d $N)-caratula-prueba-fin"
  adb shell input keyevent 4; sleep 2
  # la búsqueda real va sin captura (no se guardan portadas de discos en el repositorio); el diagnóstico dice el resultado
  adb shell am start -n $ACT --es prueba "pista-sin-caratula:La_Camisa_Negra,Juanes" >/dev/null 2>&1; sleep 14
  adb shell am start -n $ACT --es prueba pista-demo >/dev/null 2>&1; sleep 2
  step caratula-diag diag-reproductor 5 1
  step caratulas-off pref:cover_online=false 3
  # ── idiomas: inicio y ajustes en cada uno ──
  # los diagnósticos también, para que StradaOS Prueba anote las frases sin traducir (sin-traducir.txt)
  for l in en pt it de ms ar tr fr zh hu pl ru es; do
    step "idioma-$l" "idioma:$l" 6; step "ajustes-$l" "ajustes:9" 4
    step "bienvenida-$l" "bienvenida:6400" 3
    [ "$l" != es ] && { step "diagr-$l" diag-reproductor 4 1; step "diagm-$l" diag-mapa 4 1; }
    # 2.35 r7: la ventana de actualización con las notas en el idioma elegido (inglés si no hay sección del idioma)
    # 2.41: en todos los idiomas, porque ahora trae el aviso contra estafas traducido antes de las notas
    step "actualizacion-$l" actualizacion-demo 4 1
  done
  # 2.41: con «[](#sin-aviso)» en las notas el aviso desaparece; y la fila «Descarga oficial» en Acerca de
  step actualizacion-sin-aviso actualizacion-sin-aviso 4 1
  step acerca-de-oficial ajustes:10 4
  step bienvenida-off pref:welcome_on=false 2
  step final inicio 4
fi
# ════ Parte 3: escáner OBD y temas de pago ════
if part 3; then
  # ── 2.50 r3 (Andrés, Picanto): «Abajo» con el panel de Android Auto PLEGADO en los temas gratis y Aurora (antes el carro
  # se quedaba en el centro), globitos apretados (el texto siempre dentro de su globito) y Sport Cockpit en Mapa (la píldora
  # encima de la pestaña de la hora) y en Cabina (la flecha y la píldora encima de la atribución). «inicio» cierra Ajustes.
  step abajo-r3-3d mapa-3d:1 3
  step abajo-r3-abajo carro:abajo 3
  step abajo-r3-rumbo rumbo:1 5
  step abajo-r3-calle calle-demo:Calle_16 3
  for n in 1 4; do
    step "abajo-r3-gratis$n" "tema-gratis:$n" 6
    step "abajo-r3-gratis$n-plegado" pref:aa_panel_open=false 6
    step "abajo-r3-gratis$n-pos" pos:4.6533,-74.0836,45,30 4
    step "abajo-r3-gratis$n-apretados" cruces-demo:2 3
    step "abajo-r3-gratis$n-fin" cruces-demo:0 2
  done
  step abajo-r3-aurora tema-premium:aurora 6
  step abajo-r3-aurora-inicio inicio 3
  step abajo-r3-aurora-pos pos:4.6533,-74.0836,45,30 4
  step abajo-r3-aurora-apretados cruces-demo:2 3
  step abajo-r3-cockpit tema-premium:cockpit 6
  step abajo-r3-cockpit-cabina cabina:0 3
  step abajo-r3-cockpit-pos pos:4.6533,-74.0836,45,30 4
  step abajo-r3-cockpit-mapa cabina:1 4
  step abajo-r3-cockpit-vuelve cabina:0 3
  step abajo-r3-sin-premium tema-premium: 6
  step abajo-r3-abierto pref:aa_panel_open=true 6
  step abajo-r3-fin cruces-demo:0 2
  step abajo-r3-calle-fin calle-demo: 2
  step abajo-r3-centro carro:centro 2
  step abajo-r3-2d mapa-3d:0 3
  step abajo-r3-norte rumbo:0 3
  step abajo-r3-clasico tema-gratis:1 6
  # ── escáner OBD-II: panel, subpáginas y guía ──
  step obd-demo obd-demo 20
  step obd-panel obd-panel 4 1
  for p in obd obd_conn obd_alerts obd_codes obd_live obd_ai obd_adv obd_guide; do step "obd-$p" "obd-ajustes:$p" 4; scroll; scroll; done
  for s in comprar conector panel alertas codigos datos ia limites; do step "guia-$s" "obd-ajustes:obd_guide:$s" 4; done
  # 2.31: escáner por cable USB (en el emulador no hay cable: se prueban la lista, el aviso y el error sin cable)
  step obd-elegir obd-elegir 4 1
  step obd-usb obd-usb 4 1
  step obd-usb-sin-cable obd-addr:usb:1A86:7523 12
  step obd-usb-estado obd-ajustes:obd_conn 4
  step obd-demo-otra-vez obd-addr:demo 15
  # 2.54: la radio cierra el servicio y al volver se enciende solo; conexión colgada y reinicio
  step obd-matar obd-matar 3
  step obd-vuelve inicio 4
  step obd-colgar obd-colgar 3
  step obd-colgada-reinicia obd-viejo 6
  step obd-panel-tras-reinicio obd-panel 4 1
  step obd-vel obd-vel-demo:1 4
  step obd-vel-off obd-vel-demo:0 3
  # ── 2.52 (#105, #115): datos del motor en la barra de arriba de cada tema, su página, el botón y las unidades ──
  step obd-barra obd-barra:1 4
  for t in aurora cobalto arco faro carbono cards cockpit mirage cristal halo; do step "obd-barra-$t" "tema-premium:$t" 7; done
  step obd-barra-sin-premium tema-premium: 6
  step obd-barra-clasico tema-gratis:1 6
  step obd-barra-ajustes obd-ajustes:obd_bar 5; scroll; scroll
  step obd-barra-ajustes-fin obd-ajustes:obd_bar 3
  step obd-barra-boton obd-barra-boton 3
  step obd-barra-boton-2 obd-barra-boton 3
  step obd-barra-viaje obd-viaje-cero 3
  step obd-unidades-us pref:obd_units=us 5
  step obd-unidades-panel obd-panel 4 1
  step obd-unidades-alertas obd-ajustes:obd_alerts 4
  step obd-unidades-datos obd-ajustes:obd_live 4
  step obd-unidades-uk pref:obd_units=uk 5
  step obd-unidades-auto pref:obd_units= 5
  step obd-barra-items pref:obd_bar_items=rpm,speed,fuel,load 5
  step obd-barra-items-fin pref:obd_bar_items= 4
  step obd-barra-off obd-barra:0 3
  step obd-off obd-off 4
  # ── 2.44: pantalla del celular (StradaOS Link) con un Link simulado que manda video H.264 de verdad ──
  step celular-sin-ajuste celular-panel 4 1
  step celular-encender pref:link_on=true 5
  step celular-ajustes celular-ajustes 4 1
  step celular-esperando celular-panel 5
  step celular-esperando-vertical sim:6 6
  step celular-esperando-horizontal sim:0 6
  adb forward tcp:47322 tcp:47322
  echo v > /tmp/link-ctl
  echo 1 > /tmp/link-toque
  echo 1 > /tmp/link-giro
  python3 -u "$(dirname "$0")/link-falso.py" 127.0.0.1 47322 /tmp/link-ctl /tmp/link-toque /tmp/link-giro > $OUT/link-falso.txt 2>&1 &
  LF=$!
  sleep 10
  # 2.44 r10: aviso de manejo la primera vez que se ve el celular conectado (atrás lo cierra)
  step celular-aviso celular-panel 4 1
  step celular-vertical celular-panel 6
  step celular-vertical-ampliado celular-ampliar:1 5
  step celular-vertical-normal celular-ampliar:0 5
  step celular-lento celular-lento 5
  # 2.45: control táctil (el Link simulado anota en link-falso.txt cada toque y botón que le llega)
  step celular-tocar celular-tocar:0.5,0.4 3
  step celular-arrastrar celular-arrastrar:0.5,0.75,0.5,0.25 3
  step celular-tecla-atras celular-tecla:0 2
  step celular-tecla-inicio celular-tecla:1 2
  step celular-tecla-recientes celular-tecla:2 2
  # r2: girar el celular a horizontal y volverlo (el Link simulado anota «girar»); sin permiso solo sale el aviso
  step celular-girar celular-tecla:3 3
  step celular-girado-boton celular-panel 3
  step celular-girar-normal celular-tecla:3 3
  echo 0 > /tmp/link-giro; sleep 3
  step celular-girar-sin-permiso celular-tecla:3 2
  echo 1 > /tmp/link-giro; sleep 3
  step celular-botones-ampliado celular-ampliar:1 5
  step celular-tocar-ampliado celular-tocar:0.8,0.2 3
  step celular-botones-normal celular-ampliar:0 5
  echo 0 > /tmp/link-toque; sleep 3
  step celular-toque-sin-activar celular-tocar:0.5,0.5 2
  step celular-toque-sin-activar-boton celular-tecla:1 2
  echo 2 > /tmp/link-toque; sleep 3
  step celular-toque-no-puede celular-tocar:0.5,0.5 2
  echo 1 > /tmp/link-toque; sleep 3
  echo h > /tmp/link-ctl; sleep 4
  step celular-horizontal celular-panel 6
  step celular-horizontal-tocar celular-tocar:0.25,0.5 3
  step celular-horizontal-ampliado celular-ampliar:1 5
  step celular-horizontal-normal celular-ampliar:0 5
  # 2.44 r2: tarjetas (clima, velocidad, accesos), un acceso puesto, su menú, el selector y sin tarjetas
  step celular-acceso-puesto pref:link_app_0=s:com.android.settings/com.android.settings.Settings 3
  step celular-acceso-panel celular-panel 5
  step celular-acceso-menu celular-acceso-menu:0 4 1
  step celular-acceso-elegir celular-acceso:1 5 1
  step celular-sin-tarjetas pref:link_cards=false 3
  step celular-sin-tarjetas-panel celular-panel 5
  step celular-con-tarjetas pref:link_cards=true 3
  step celular-cerrado celular-cerrar 3
  echo v > /tmp/link-ctl; sleep 2
  step celular-reabierto celular-panel 6
  step celular-vertical-tarjetas celular-panel 4
  step celular-claro tema:claro 6
  step celular-claro-panel celular-panel 6
  step celular-oscuro tema:oscuro 5
  step celular-cockpit tema-premium:cockpit 7
  step celular-cockpit-panel celular-panel 6
  # r4: con el tema Cards los bordes de las tarjetas se colaban encima del panel en el Picanto
  step celular-cards tema-premium:cards 7
  step celular-cards-panel celular-panel 8
  step celular-cards-inicio celular-cerrar 3
  step celular-cards-panel-inicio celular-panel 8
  # 2.46: Mirage Glass con el celular en su ventana (vertical, un toque, ampliado y de vuelta, horizontal, pantalla vertical)
  step celular-mirage-cerrar celular-cerrar 3
  step celular-mirage tema-premium:mirage 9
  step celular-mirage-inicio celular-cerrar 5
  step celular-mirage-tocar mirage-tocar:0.5,0.5 3
  step celular-mirage-ampliar mirage-ampliar 6
  step celular-mirage-vuelve celular-cerrar 5
  step celular-mirage-derecha pref:mg_win=right 8
  echo h > /tmp/link-ctl; sleep 6
  step celular-mirage-horizontal celular-cerrar 6
  step celular-mirage-horizontal-izq pref:mg_win= 8
  step celular-mirage-pantalla-vertical sim:6 8
  step celular-mirage-pantalla-horizontal sim:0 8
  echo v > /tmp/link-ctl; sleep 6
  step celular-mirage-vertical-otra-vez celular-cerrar 6
  step celular-mirage-claro tema:claro 7
  step celular-mirage-oscuro tema:oscuro 6
  step celular-cards-otra-vez tema-premium:cards 7
  step celular-pantalla-vertical sim:6 7
  step celular-pantalla-vertical-panel celular-panel 6
  step celular-pantalla-horizontal sim:0 7
  step celular-gratis tema-gratis:1 6
  echo bye > /tmp/link-ctl; sleep 5
  step celular-desconectado celular-panel 5
  step celular-fin celular-cerrar 2
  step celular-apagar pref:link_on=false 4
  kill $LF 2>/dev/null; adb forward --remove tcp:47322 2>/dev/null
  # 2.45: el control táctil tiene que haber llegado al Link simulado (toques con el control listo, ninguno sin él)
  TA=$(grep -c "toque abajo" $OUT/link-falso.txt); TU=$(grep -c "toque arriba" $OUT/link-falso.txt); TK=$(grep -c "tecla" $OUT/link-falso.txt)
  TH=$(grep -c "girar horizontal" $OUT/link-falso.txt); TN=$(grep -c "girar normal" $OUT/link-falso.txt)
  echo "control táctil: $TA abajo, $TU arriba, $TK teclas, giro $TH horizontal / $TN normal" | tee $OUT/toques.txt
  if [ "$TA" -ne 5 ] || [ "$TU" -ne 5 ] || [ "$TK" -ne 3 ] || [ "$TH" -ne 1 ] || [ "$TN" -ne 1 ]; then
    echo "FALLO control táctil: se esperaban 5 toques abajo, 5 arriba, 3 teclas y 1 giro de ida y vuelta (ver link-falso.txt)" | tee -a $OUT/CIERRES.txt
  fi
  # ── 2.46 (en la parte 3: la 1 ya llega al límite de tiempo): Mirage Glass (fondos, vidrio, los 3 velocímetros, ventana a la derecha, claro, sin barra ni reproductor,
  # pantalla vertical y la ventana del fondo) ──
  step premium-mirage tema-premium:mirage 7
  step premium-mirage-pista pista-demo:Night_Drive 3
  step premium-mirage-fondo mirage-fondo 4 1
  step premium-mirage-neon pref:mg_wall=neon 6
  step premium-mirage-analogico pref:speedo=1 5
  step premium-mirage-digital pref:speedo=0 5
  step premium-mirage-derecha pref:mg_win=right 5
  step premium-mirage-fuerte pref:mg_glass=2 5
  step premium-mirage-mas-oscuro pref:mg_dim=2 5
  step premium-mirage-bosque pref:mg_wall=bosque 6
  step premium-mirage-claro tema:claro 6
  step premium-mirage-fondo-claro mirage-fondo 4 1
  step premium-mirage-oscuro tema:oscuro 6
  step premium-mirage-sin-barra pref:dock_mode=s:none 5
  step premium-mirage-con-barra pref:dock_mode= 5
  step premium-mirage-sin-rep pref:show_player=false 5
  step premium-mirage-con-rep pref:show_player=true 5
  step premium-mirage-sin-clima pref:weather_on=false 5
  step premium-mirage-con-clima pref:weather_on=true 5
  step premium-mirage-vertical sim:6 7
  step premium-mirage-vertical-izq pref:mg_win= 6
  step premium-mirage-horizontal sim:0 7
  step premium-mirage-mixto pref:speedo= 5
  step premium-mirage-suave pref:mg_glass=0 5
  for w in atardecer liquido ciudad boreal oceano dunas grafito; do step "premium-mirage-$w" "pref:mg_wall=$w" 5; done
  step premium-mirage-normal pref:mg_glass= 4
  step premium-mirage-dim-normal pref:mg_dim= 4
  step premium-mirage-wall-normal pref:mg_wall= 5
  # ── 2.53: Cristal (las cinco pestañas, el panel de lado y escondido con su animación, claro, modos de mapa cruzados, guía,
  # datos del motor, sin barra / reproductor / clima / velocidad, muchos botones, letra grande, vertical y pantallas anchas) ──
  step premium-cristal tema-premium:cristal 8
  step premium-cristal-pista pista-demo:Night_Drive 3
  for p in maint wx apps car music; do step "premium-cristal-$p" "cristal:$p+" 3; done
  step premium-cristal-derecha cristal:der+ 3
  step premium-cristal-ocultar cristal:ocultar+ 3
  step premium-cristal-mostrar cristal:mostrar+ 3
  step premium-cristal-izquierda cristal:izq+ 3
  step premium-cristal-claro tema:claro 6
  step premium-cristal-mapa-oscuro pref:map_theme=dark 5
  step premium-cristal-mapa-igual pref:map_theme= 5
  step premium-cristal-oscuro tema:oscuro 6
  step premium-cristal-sin-barra pref:dock_mode=s:none 5
  step premium-cristal-con-barra pref:dock_mode= 5
  step premium-cristal-diez pref:dock_count=10 5
  step premium-cristal-siete pref:dock_count= 5
  step premium-cristal-sin-rep pref:show_player=false 5
  step premium-cristal-con-rep pref:show_player=true 5
  step premium-cristal-sin-clima pref:weather_on=false 5
  step premium-cristal-con-clima pref:weather_on=true 5
  step premium-cristal-sin-vel pref:car_speed=false 5
  step premium-cristal-con-vel pref:car_speed=true 5
  step premium-cristal-letra pref:font_size=3 5
  step premium-cristal-letra-normal pref:font_size= 5
  step premium-cristal-sin-mapa pref:map_live=false 5
  step premium-cristal-con-mapa pref:map_live=true 6
  step premium-cristal-foto pref:cr_live=false 5
  step premium-cristal-vivo pref:cr_live= 5
  step premium-cristal-ancha sim:5 6
  step premium-cristal-vertical sim:6 7
  step premium-cristal-vertical-oculto cristal:ocultar+ 3
  step premium-cristal-vertical-mostrar cristal:wx+ 3
  step premium-cristal-horizontal sim:0 7
  step premium-cristal-ajustes ajustes:11 4
  # ── 2.53: Waze o Maps en el lugar del mapa. En este emulador no hay ventanas libres: se revisa que nada cambie, el
  # selector, la ayuda y los ajustes, que solo salen con Cristal (la ventana de verdad se prueba en ventana.yml) ──
  step ventana-cristal tema-premium:cristal 8
  step ventana-ajustes ajustes:7 4
  step ventana-elegir ventana:elegir 4 1
  step ventana-ayuda ventana:ayuda 4 1
  step ventana-ajustes-clasico tema-premium: 6
  step ventana-ajustes-mapa ajustes:7 4
  step ventana-inicio inicio 3
  # ── 2.57: Halo (sin tarjetas, con el mapa en una, la lista de apps, los fondos por hora en oscuro y claro, vertical y el
  # engranaje, que abre los ajustes de StradaOS). Las dos ventanas de verdad se prueban en halo.yml ──
  step premium-halo tema-premium:halo 8
  step premium-halo-pista pista-demo:Night_Drive 3
  step premium-halo-rueda halo:rueda 3
  step premium-halo-rueda-tarjeta halo:rueda-menu 3 1
  step premium-halo-mapa halo:a=map 6
  # el video de prueba también en esta parte (los de arriba solo se copian en la parte 1)
  adb shell mkdir -p /sdcard/Movies >/dev/null 2>&1; adb push "$(dirname "$0")/prueba-video.mp4" /sdcard/Movies/prueba-stradaos.mp4 >/dev/null 2>&1
  step premium-halo-video-quieto video-vel:0 2
  step premium-halo-video halo:b=video 10
  step premium-halo-video-controles video-controles 2
  step premium-halo-video-solo video-modo:1 5
  step premium-halo-video-completo video-modo:2 5
  step premium-halo-video-vuelve video-modo:0 4
  step premium-halo-video-andando video-vel:40 4
  step premium-halo-video-esconder halo:ver=1 5
  step premium-halo-esconder halo:ver=0 5
  step premium-halo-dos halo:dos 5
  step premium-halo-lado halo:lado 5
  step premium-halo-lado-vuelve halo:lado 5
  step premium-halo-elegir halo:elegir=1 5
  step premium-halo-cerrar halo:cerrar 3
  step premium-halo-limpio halo:dos 5
  for b in dia tarde noche auto; do step "premium-halo-fondo-$b" "pref:hl_bg=$b" 5; done
  step premium-halo-claro tema:claro 6
  for b in dia tarde noche auto; do step "premium-halo-claro-$b" "pref:hl_bg=$b" 5; done
  step premium-halo-oscuro tema:oscuro 6
  step premium-halo-sin-barra pref:dock_mode=s:none 5
  step premium-halo-con-barra pref:dock_mode= 5
  step premium-halo-diez pref:dock_count=10 5
  step premium-halo-siete pref:dock_count= 5
  step premium-halo-sin-rep pref:show_player=false 5
  step premium-halo-con-rep pref:show_player=true 5
  step premium-halo-sin-vel pref:car_speed=false 5
  step premium-halo-con-vel pref:car_speed=true 5
  step premium-halo-motor pref:hl_data=motor 5
  step premium-halo-viaje pref:hl_data= 5
  step premium-halo-letra pref:font_size=3 5
  step premium-halo-letra-normal pref:font_size= 5
  step premium-halo-ancha sim:5 6
  step premium-halo-vertical sim:6 7
  step premium-halo-vertical-mapa halo:ver=0 5
  step premium-halo-vertical-limpio halo:ver=0 5
  step premium-halo-horizontal sim:0 7
  step premium-halo-ajustes ajustes:11 4
  step premium-halo-galeria pestana-temas:1:halo 4
  scroll; scroll; scroll; scroll; scroll; shot "$(printf %03d $N)-premium-halo-galeria-abajo"
  step premium-halo-fin tema-premium: 6
  step premium-halo-inicio inicio 3
  # ── temas de pago: desbloqueo, código y paquete ──
  step lic-prueba lic-prueba:1 3
  step desbloquear desbloquear:faro 5 1
  step paquete paquete:1 2
  step desbloquear-paquete desbloquear:faro 5 1
  step paquete-off paquete:0 2
  # ── 2.51: probar un tema de pago 30 min con un anuncio en el celular (la app solo muestra el QR) ──
  step probar-on probar-on 2
  step probar-galeria pestana-temas:1 4
  scroll; shot "$(printf %03d $N)-probar-galeria-abajo"
  adb shell input keyevent 4; sleep 2
  step probar-previa probar-previa:faro 4 1
  step probar-qr probar-qr:mirage 6 1
  step probar-qr-cristal probar-qr:cristal 6 1
  step probar-codigo probar-codigo:faro 4 1
  step probar-activar probar-activar:faro 7
  step probar-galeria-activa pestana-temas:1 4
  adb shell input keyevent 4; sleep 2
  step probar-aviso probar-aviso 4
  step probar-fin probar-fin 6 1
  step probar-hoy probar-hoy:faro 4 1
  step probar-off probar-off 3
  # ── 2.61: prueba gratis sin anuncio (una vez por tema), oferta al cancelar una compra y aviso en celulares ──
  step gratis-quieto video-vel:0 2
  step gratis-lista gratis-lista:1 2
  step gratis-galeria pestana-temas:1 4
  scroll; scroll; shot "$(printf %03d $N)-gratis-galeria-abajo"
  adb shell input keyevent 4; sleep 2
  for t in faro cristal halo; do step "gratis-pregunta-$t" "probar:$t" 4 1; done
  step gratis-cancela gratis-cancela:mirage 4 1
  step gratis-empezar gratis-empezar:carbono 7
  step gratis-pregunta-otra probar:faro 4 1
  step gratis-galeria-activa pestana-temas:1 4
  adb shell input keyevent 4; sleep 2
  step gratis-fin probar-fin 6 1
  step gratis-ya-usada probar:carbono 4 1
  step celular celular 4 1
  step celular-como celular-como 4 1
  for l in ar de ja; do step "gratis-$l" "idioma:$l" 6; step "gratis-$l-pregunta" probar:halo 4 1; step "celular-$l" celular 4 1; step "celular-$l-como" celular-como 4 1; done
  step gratis-es idioma:es 6
  step gratis-vel-real video-vel:x 2
  step lic-prueba-off lic-prueba:0 3
  # ── P4 (solo la versión de Google Play): cobro de Google para los temas de pago. El emulador no tiene Play Store:
  #    la compra debe avisar «Google Play no está disponible», sin cerrarse; lo comprado se simula con play_owned ──
  if adb shell dumpsys package $PKG | tr -d '\r' | grep -q "targetSdk=36"; then
    step play-lic lic-prueba:1 3
    step play-desbloquear desbloquear:mirage 9 1
    step play-restaurar play-restaurar 8 1
    step play-galeria pestana-temas:1 4
    scroll; scroll; scroll; shot "$(printf %03d $N)-play-galeria-abajo"
    adb shell input keyevent 4; sleep 2
    step play-comprado-pref pref:play_owned=mirage 2
    step play-comprado play-comprado:mirage 4
    ui_tap "aplicar ahora|apply now"; sleep 5; shot "$(printf %03d $N)-play-aplicado"
    step play-pendiente-pref "pref:play_owned=" 2
    step play-pendiente-pref2 pref:play_pending=faro 2
    step play-pendiente desbloquear:faro 4 1
    for e in 3 4 5 6; do step "play-error-$e" "play-error:$e" 3 1; done
    step play-limpio "pref:play_pending=" 2
    # 2.61: lo compra durante la prueba gratis → la prueba se olvida y el tema se queda puesto
    step play-gratis-quieto video-vel:0 2
    step play-gratis gratis-lista:1 2
    step play-gratis-empezar gratis-empezar:faro 7
    step play-gratis-compra pref:play_owned=faro 2
    step play-gratis-aviso probar-aviso 4
    step play-gratis-info gratis-info:faro 3
    adb logcat -d -s StradaCaso:I | tr -d '\r' | grep "gratis faro" | tail -1 | tee $OUT/play-gratis.txt
    grep -q "enprueba=null .*tema=faro activo=true" $OUT/play-gratis.txt || echo "FALLA | comprar durante la prueba gratis: $(cat $OUT/play-gratis.txt)" | tee -a $OUT/CIERRES.txt
    step play-gratis-inicio inicio 4
    step play-gratis-limpio "pref:play_owned=" 2
    step play-gratis-vel video-vel:x 2
    step play-quitar tema-premium: 5
    step play-lic-off lic-prueba:0 3
  fi
  # ── P3 (solo la versión de Google Play en Android 11+): selectores de Android para videos, el .map y las fotos ──
  if [ "$API" -ge 30 ] && adb shell dumpsys package $PKG | tr -d '\r' | grep -q "targetSdk=36"; then
    adb shell mkdir -p /sdcard/Movies/Viajes >/dev/null 2>&1
    adb push "$(dirname "$0")/prueba-video.mp4" /sdcard/Movies/prueba-stradaos.mp4 >/dev/null 2>&1
    adb push "$(dirname "$0")/prueba-video.mp4" /sdcard/Movies/Viajes/otro-stradaos.mp4 >/dev/null 2>&1
    head -c 4096 /dev/urandom > /tmp/prueba-falso.map
    adb push /tmp/prueba-falso.map /sdcard/Download/prueba-falso.map >/dev/null 2>&1
    adb push "$(dirname "$0")/../../app/src/main/assets/logo.png" /sdcard/Download/foto-stradaos.png >/dev/null 2>&1
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/foto-stradaos.png >/dev/null 2>&1
    sleep 3
    # el inicio clásico con la tarjeta del centro de mapa y video (la parte 3 termina en un tema de pago sin carrusel)
    step saf-clasico tema-premium: 6
    step saf-carrusel pref:center_card=both 4
    step saf-sin-carpeta "pref:video_dir=" 2
    step saf-centro-vacio centro:video 5
    # elegir la carpeta Movies con el selector de Android (abre en Movies) y darle permiso
    step saf-videos saf-videos 6
    ui_tap "use this folder|usar esta carpeta"; sleep 3; shot "$(printf %03d $N)-saf-permiso"
    ui_tap "allow|permitir"; sleep 6; shot "$(printf %03d $N)-saf-videos-elegida"
    step saf-centro-video centro:video 9
    step saf-elegir video-elegir 6
    step saf-elegir-viajes video-fila:0 5
    step saf-elegir-video video-fila:0 6
    step saf-ajustes ajustes:7 4
    scroll; shot "$(printf %03d $N)-saf-ajustes-medio"
    adb shell input keyevent 4; sleep 2
    # el .map con el selector (es falso: debe decir «no es un mapa de mapsforge», no «sin permiso»)
    step saf-mapa saf-mapa 6
    ui_tap "prueba-falso.map"; sleep 4; shot "$(printf %03d $N)-saf-mapa-error"
    adb shell input keyevent 4; sleep 2
    step saf-mapa-buscar mapa-buscar 6
    shot "$(printf %03d $N)-saf-mapa-buscar"
    adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2
    # foto del vehículo con el selector de archivos
    step saf-foto saf-foto 6
    ui_tap ".*foto-stradaos.*"; sleep 6; shot "$(printf %03d $N)-saf-foto"
    adb shell input keyevent 4; sleep 2
    # copia de seguridad en Download/StradaOS (ida y vuelta) y diagnóstico en Download/StradaDiag
    step saf-copia copia-prueba 4
    adb shell ls -l /sdcard/Download/StradaOS/ /sdcard/Download/StradaDiag/ >> $OUT/saf-archivos.txt 2>&1
    adb shell run-as $PKG cat files/fallos.txt 2>/dev/null | grep -E "PRUEBA copia|SAF" >> $OUT/saf-archivos.txt
    step saf-copia-restaurar copia-restaurar 5 1
    step saf-centro-mapa centro:mapa 4
    # P6: quitar la carpeta elegida (Ajustes → Carpeta de videos → «Quitar una carpeta…»): sin carpetas, abre el selector
    step saf-carpeta carpeta-videos 9
    ui_tap "quitar una carpeta…"; sleep 3; shot "$(printf %03d $N)-saf-quitar-lista"
    ui_tap "movies"; sleep 3; shot "$(printf %03d $N)-saf-quitar-confirmar"
    ui_tap "quitar"; sleep 5; shot "$(printf %03d $N)-saf-quitada"
    step saf-carpeta-sin carpeta-videos 6
    adb shell input keyevent 4; sleep 3
    # P6: Android Auto sin app (Play 11+: no busca el APK; manda a la página de Open Headunit) y diagnóstico sin APK
    step saf-aa "pref:conn_app=" 2
    step saf-aa-dialogo abrir-aa 4
    ui_tap "ver la página"; sleep 3; shot "$(printf %03d $N)-saf-aa-pagina"
    adb shell input keyevent 4; sleep 2
    step saf-diag diag-exportar 25
    adb shell ls -l /sdcard/Download/StradaDiag/ > $OUT/saf-diag.txt 2>&1
    adb shell input keyevent 4; sleep 2
  fi
fi
# ════ 2.56: accesos propios (#141, #155), errores del escáner USB (#158) y la hora que se cortaba ════
if part 3; then
  AT=$OUT/accesos.txt; FB=com.falso.fabrica
  { bash .github/scripts/fabrica-falsa/build.sh /tmp/fabrica.apk && adb install -r /tmp/fabrica.apk; } > $AT 2>&1
  fab_marca() { adb shell log -p i -t FABRICA "== $1 =="; }
  # lo que anotó la app falsa desde la marca $1 (en una línea)
  fab_desde() { adb logcat -d -s FABRICA:I StradaAccesos:I | tr -d '\r' | awk -v m="== $1 ==" 'index($0,m){f=1;next} f' | sed -E 's/^.*(FABRICA|StradaAccesos)[^:]*: //' | tr '\n' ';'; }
  fab_debe() {   # nombre, lo que se vio, expresión que debe estar, expresión que no debe estar
    local v=BIEN; echo "$2" | grep -qE "$3" || v=FALLA; [ -n "$4" ] && echo "$2" | grep -qE "$4" && v=FALLA
    echo "$v | $1: $2" >> $AT; [ $v = FALLA ] && echo "FALLO accesos ($1): $2" | tee -a $OUT/CIERRES.txt
  }
  step acceso-apps acceso-apps 9 1
  step acceso-nuevo acceso-nuevo 9 1
  step acceso-pantallas acceso-pantallas:$FB 5 1
  step acceso-pantallas-ajustes acceso-pantallas:com.android.settings 7 1
  adb shell am start -n $FB/$FB.F >/dev/null 2>&1; sleep 3     # la app de fábrica ya abierta, como en el carro
  step acceso-crear-radio acceso-crear:Radio:$FB/$FB.RadioActivity 4
  step acceso-crear-bt acceso-crear:Bluetooth:$FB/$FB.BluetoothMusicActivity 4
  step acceso-crear-eq acceso-crear:Ecualizador:$FB/$FB.EqSettingsActivity 4
  step acceso-crear-interna acceso-crear:Interna:$FB/$FB.InternaActivity 4
  step acceso-crear-permiso acceso-crear:Permiso:$FB/$FB.ConPermisoActivity 4
  # la trampa: todas viven en la misma tarea; el acceso debe mostrar SU pantalla y no la que quedó abierta, sin crear otra igual
  fab_marca bt1; step acceso-abrir-bt acceso-abrir:Bluetooth 5; fab_debe "abre Bluetooth" "$(fab_desde bt1)" "frente BluetoothMusicActivity;"
  fab_marca radio; step acceso-abrir-radio acceso-abrir:Radio 5; fab_debe "abre Radio con Bluetooth abierto" "$(fab_desde radio)" "frente RadioActivity;"
  fab_marca bt2; step acceso-abrir-bt-2 acceso-abrir:Bluetooth 5; fab_debe "vuelve a Bluetooth sin crearlo otra vez" "$(fab_desde bt2)" "frente BluetoothMusicActivity;" "crea Bluetooth"
  fab_marca interna; step acceso-abrir-interna acceso-abrir:Interna 4; fab_debe "pantalla no exportada: avisa" "$(fab_desde interna)" "Interna \(pantalla\): El fabricante" "frente Interna"
  fab_marca permiso; step acceso-abrir-permiso acceso-abrir:Permiso 4; fab_debe "pantalla con permiso: avisa" "$(fab_desde permiso)" "Permiso \(pantalla\): El fabricante" "frente ConPermiso"
  # como MacroDroid: la otra app crea el acceso y su dato llega completo
  step acceso-otra acceso-otra:$FB/$FB.CrearActivity 6
  adb shell input keyevent 4; sleep 2
  fab_marca luces; step acceso-abrir-luces acceso-abrir:Luces 5; fab_debe "acceso creado por otra app" "$(fab_desde luces)" "frente MacroActivity macro=Luces;"
  step acceso-ajustes acceso-ajustes 4 1
  step acceso-menu acceso-menu:Radio 4 1
  step acceso-editar acceso-editar:Radio 4 1
  step acceso-barra-0 acceso-barra:0:Radio 5
  step acceso-barra-1 acceso-barra:1:Bluetooth 5
  step acceso-barra-2 acceso-barra:2:Ecualizador 5
  step acceso-barra-3 acceso-barra:3:Luces 5
  step acceso-elegir-boton elegir:4 5 1
  step acceso-cajon cajon 5 1
  step acceso-cajon-claro-tema tema:claro 5
  step acceso-cajon-claro cajon 5 1
  step acceso-editar-claro acceso-editar:Radio 4 1
  step acceso-oscuro tema:oscuro 5
  for t in cards cristal faro mirage arco; do step "acceso-tema-$t" "tema-premium:$t" 7; step "acceso-barra-$t" inicio 4; done
  step acceso-cristal-apps tema-premium:cristal 7; step acceso-cristal-apps-ver cristal:apps+ 4
  step acceso-sin-premium tema-premium: 6; step acceso-sin-premium-inicio inicio 3
  step acceso-ajustes-barra ajustes:4 4
  scroll; scroll; scroll; scroll; scroll; scroll; shot "$(printf %03d $N)-acceso-ajustes-barra-abajo"
  step acceso-vertical sim:6 7
  step acceso-cajon-vertical cajon 5 1
  step acceso-editar-vertical acceso-editar:Radio 4 1
  step acceso-horizontal sim:0 7
  if [ "$API" -ge 26 ]; then
    # Android 8+: «Agregar a la pantalla de inicio» con StradaOS como pantalla de inicio (y después sin serlo)
    HOLD=$(adb shell cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN | tr -d '\r' | tail -1)
    adb shell cmd package set-home-activity $ACT >> $AT 2>&1; sleep 3
    fab_marca fijar; adb shell am start -n $FB/$FB.FijarActivity >/dev/null 2>&1; sleep 6
    N=$((N+1)); shot "$(printf %03d $N)-acceso-fijar-pregunta"
    ui_tap "Agregar"; sleep 5; shot "$(printf %03d $N)-acceso-fijar-listo"
    adb shell input keyevent 4; sleep 2
    fab_debe "pedido de fijar" "$(fab_desde fijar)" "se puede fijar: true;pedido: true"
    fab_marca garaje; step acceso-abrir-garaje acceso-abrir:Garaje 5; fab_debe "acceso fijado" "$(fab_desde garaje)" "frente MacroActivity macro=Garaje;"
    case "$HOLD" in */*) adb shell cmd package set-home-activity $HOLD >> $AT 2>&1;; esac; sleep 3
    fab_marca nohome; step acceso-abrir-garaje-no acceso-abrir:Garaje 5; fab_debe "fijado sin ser el inicio: avisa" "$(fab_desde nohome)" "Garaje \(fijo\): Android solo deja" "frente Macro"
  fi
  # la app se desinstala: el acceso avisa y no cierra StradaOS; y quitarlos deja la barra como siempre
  adb uninstall $FB >/dev/null 2>&1; sleep 4
  fab_marca sinapp; step acceso-abrir-sin-app acceso-abrir:Radio 4; fab_debe "app desinstalada: avisa" "$(fab_desde sinapp)" "Radio \(pantalla\): Ese acceso ya no existe"
  step acceso-borrar acceso-borrar 6
  step acceso-borrar-cajon cajon 4 1
  # escáner por cable: los errores en palabras
  step obd-errores obd-errores 4 1
  step obd-errores-en idioma:en 6; step obd-errores-en-ver obd-errores 4 1; step obd-errores-es idioma:es 6
  # la hora que se cortaba: 12 horas con dos dígitos, en los temas que la dibujan grande
  step hora-12 pref:clock=s:12 4
  for t in cards mirage arco cockpit; do
    step "hora-$t" "tema-premium:$t" 7; step "hora-$t-10" hora-demo:22:00 3
    step "hora-$t-vertical" sim:6 7; step "hora-$t-vertical-10" hora-demo:22:00 3
    [ $t = cards ] && { step hora-cards-en idioma:en 6; step hora-cards-en-10 hora-demo:22:00 3; step hora-cards-en-9 hora-demo:9:41 3; step hora-cards-es idioma:es 6; }
    step "hora-$t-horizontal" sim:0 7
  done
  step hora-fin hora-demo: 2; step hora-normal pref:clock= 4; step hora-sin-premium tema-premium: 6
  cat $AT
fi
# ════ 2.58: Bluetooth de fábrica Microntek (#167), nFore (#169) y Goodocom (#132), y FYT TS18 (#127, #129) ════
# SOPORTE A UNA PANTALLA, con apps falsas que usan los mismos avisos y números que las de verdad (bt-falso). En cada una:
# «ANTES» (bt-fabrica:0) no sale la canción; ARREGLO: canción, siguiente/anterior/pausa/play, canción nueva y desconexión.
# Otra versión de nFore (con otros números) no debe recibir NADA. En las pantallas sin esas apps no se conecta nada.
if part 2 || [ "$PART" = bt ]; then   # «bt» = solo este bloque (regresion.yml con solo=bt, para corregir rápido)
  BF=$OUT/bt-fabrica.txt; : > $BF
  bf_mando() { local p=$1; shift; adb shell am broadcast -f 32 -n $p/com.falso.bt.Mando "$@" >/dev/null 2>&1; sleep 2; }
  bf_marca() { adb shell log -p i -t BTFALSO "== $1 =="; }
  bf_desde() { adb logcat -d -s BTFALSO:I | tr -d '\r' | awk -v m="== $1 ==" 'index($0,m){f=1;next} f' | sed -E 's/^.*BTFALSO[^:]*: //' | grep -E "$2" | tr '\n' ' ' | sed 's/ $//'; }
  bf_debe() { local v=FALLA; [ "$2" = "$3" ] && v=BIEN; echo "$v | $1: ${2:-nada} (debe ser: ${3:-nada})" | tee -a $BF; }
  bf_ve() {   # ¿la tarjeta muestra $1? $2 = si | no, $3 = descripción
    local r=no v=BIEN l; BFK=$((${BFK:-0}+1)); adb shell log -p i -t StradaPista "== bf $BFK =="
    adb shell am start -n $ACT --es prueba pista-visible >/dev/null 2>&1; sleep 2
    l=$(adb logcat -d -s StradaPista:I | tr -d '\r' | awk -v m="== bf $BFK ==" 'index($0,m){f=1;next} f' | head -1 | sed 's/^.*StradaPista[^:]*: //')
    [ -z "$l" ] && r=sin-lectura; echo "$l" | grep -q "$1" && r=si
    [ "$r" != "$2" ] && v=FALLA
    echo "$v | $3: «$1»: $r (debe ser: $2) | tarjeta: $l" | tee -a $BF
  }
  step bf-limpio musica-reiniciar 4
  step bf-sin-apps diag-reproductor 5 1
  for m in nfore:com.nforetek.bt goc:com.goodocom.gocsdkfinal mtc:android.microntek.mtcser cars:com.car.service; do
    k=${m%%:*}; p=${m#*:}; T="Cancion_$(echo $p | tr . _)"
    # la Microntek de verdad es Android 6; en Android 14 el sistema congela la app falsa y sus avisos no salen
    [ $k = mtc ] && [ "$API" -ge 26 ] && continue
    { bash .github/scripts/bt-falso/build.sh /tmp/bf-$k.apk $p && adb install -r /tmp/bf-$k.apk; } >> $BF 2>&1
    [ $k = mtc ] && { bash .github/scripts/bt-falso/build.sh /tmp/bf-mtc2.apk com.microntek.btmusic && adb install -r /tmp/bf-mtc2.apk; } >> $BF 2>&1
    [ $k = cars ] && { bash .github/scripts/bt-falso/build.sh /tmp/bf-cars2.apk com.car.bt && adb install -r /tmp/bf-cars2.apk; } >> $BF 2>&1   # 2.62 (#179)
    adb shell am start -n $p/com.falso.bt.Z >/dev/null 2>&1; sleep 3
    step bf-$k-antes bt-fabrica:0 5
    step bf-$k-antes-inicio inicio 3; bf_ve "$T" no "$k ANTES (2.57.0)"
    step bf-$k-arreglo bt-fabrica:1 12
    step bf-$k-inicio inicio 3; bf_ve "$T" si "$k ARREGLO, canción que ya sonaba"
    bf_marca $k
    step bf-$k-siguiente boton-musica:1 3
    step bf-$k-anterior boton-musica:-1 3
    step bf-$k-pausa boton-musica:0 4
    step bf-$k-play boton-musica:0 4
    case $k in nfore) Q="boton 14 boton 15 boton 13 boton 11";; goc) Q="boton 12 boton 11 boton 9 boton 10";; mtc) Q="boton next boton btprev boton btplaypause boton btplaypause";; cars) Q="boton bt.btavNext boton bt.btavPrev boton bt.btavPlayPause boton bt.btavPlayPause";; esac
    bf_debe "$k, botones" "$(bf_desde $k 'boton|ORDEN')" "$Q"
    bf_mando $p --es titulo Otra_$k; bf_ve Otra_$k si "$k, canción nueva"
    step bf-$k-diag diag-reproductor 5 1
    bf_mando $p --ei conecta 0; bf_ve Otra_$k no "$k, el celular se desconecta"
    bf_mando $p --ei conecta 1; bf_mando $p --es titulo Vuelve_$k; bf_ve Vuelve_$k si "$k, se vuelve a conectar"
    adb uninstall $p >/dev/null 2>&1; [ $k = mtc ] && adb uninstall com.microntek.btmusic >/dev/null 2>&1; [ $k = cars ] && adb uninstall com.car.bt >/dev/null 2>&1; sleep 3
    step bf-$k-fin musica-reiniciar 4
  done
  # otra versión de fábrica de nFore: ni oyente ni botones
  { bash .github/scripts/bt-falso/build.sh /tmp/bf-otra.apk com.nforetek.bt otra && adb install -r /tmp/bf-otra.apk; } >> $BF 2>&1
  adb shell am start -n com.nforetek.bt/com.falso.bt.Z >/dev/null 2>&1; sleep 2
  # Android 4 recuerda la app de antes mientras StradaOS siga abierta (en una pantalla real no se reinstala sola)
  adb shell am force-stop $PKG; sleep 1; adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 12
  bf_marca otra; step bf-otra musica-reiniciar 8; step bf-otra-siguiente boton-musica:1 3
  bf_ve Cancion_com_nforetek_bt no "nFore de otra versión: no se usa"; bf_debe "nFore de otra versión, botones" "$(bf_desde otra 'boton')" ""
  step bf-otra-diag diag-reproductor 5 1
  adb uninstall com.nforetek.bt >/dev/null 2>&1; sleep 2
  # ── FYT TS18 ── (la detección FYT se hace una vez: hay que abrir StradaOS de nuevo)
  { bash .github/scripts/bt-falso/build.sh /tmp/bf-ms.apk com.syu.ms && adb install -r /tmp/bf-ms.apk \
    && bash .github/scripts/bt-falso/build.sh /tmp/bf-sbt.apk com.syu.bt && adb install -r /tmp/bf-sbt.apk; } >> $BF 2>&1
  adb shell am start -n com.syu.ms/com.falso.bt.Z >/dev/null 2>&1; sleep 2
  adb shell am force-stop $PKG; sleep 1; adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 15
  bf_mando com.syu.ms --ei fuente 1
  # #129: con la radio (1) suena un pitido y la pantalla cambia de fuente. Se espera a que StradaOS anote el pitido (el gancho
  # tarda un par de segundos) y se mira qué fuente queda al final, que es lo que oye el usuario
  bf_pita() {   # $1 = fuente que sonaba, $2 = fuente a la que cambia la pantalla durante el pitido, $3 = la que debe quedar, $4 = qué es
    bf_mando com.syu.ms --ei fuente $1
    local n=$(adb logcat -d -s StradaFyt:I | grep -c "aviso con la fuente") k
    adb shell am start -n $ACT --es prueba pitido:0 >/dev/null 2>&1
    for k in $(seq 1 25); do [ "$(adb logcat -d -s StradaFyt:I | grep -c 'aviso con la fuente')" -gt "$n" ] && break; sleep 0.2; done
    bf_mando com.syu.ms --ei fuente $2; sleep 5
    bf_debe "#129 $4, fuente al final" "$(adb logcat -d -s StradaFyt:I | tr -d '\r' | grep -oE ': fuente [0-9]+' | tail -1 | grep -oE '[0-9]+')" "$3"
  }
  bf_pita 1 10 1 "pitido con la radio: vuelve la radio"
  bf_pita 3 10 3 "pitido con el Bluetooth: vuelve el Bluetooth"
  bf_pita 1 2 2 "entra una llamada durante el pitido: no se toca"
  bf_pita 10 10 10 "suena una app de Android: no se toca"
  # #127: la canción llega por el launcher y los botones van a los servicios de com.syu.bt
  adb shell am startservice -n $PKG/com.stradaos.launcher.FytMusicService -a com.syu.widget.BtavService --es btav Cancion_FYT --es btav_art Artista_FYT --es btav_playpause 1 >/dev/null 2>&1; sleep 2
  step bf-fyt-inicio inicio 3; bf_ve Cancion_FYT si "#127 canción por el launcher"
  bf_marca fytantes; step bf-fyt-antes fyt-botones:0 2; step bf-fyt-antes-siguiente boton-musica:1 3
  echo "DATO | #127 ANTES (2.57.0): $(bf_desde fytantes 'boton|orden 2') (la orden va al módulo 2, que en esa pantalla no contesta)" | tee -a $BF
  step bf-fyt-arreglo fyt-botones:1 2; bf_marca fyt
  step bf-fyt-siguiente boton-musica:1 3
  step bf-fyt-anterior boton-musica:-1 3
  step bf-fyt-play boton-musica:0 3
  # nFore y Goodocom son pantallas con Android 4.4: la versión de Google Play (Android 6+) no los trae a propósito
  adb shell dumpsys package $PKG | grep -q 'targetSdk=36' && sed -i -E 's/^FALLA \| (nfore|goc)/NO VA EN PLAY | \1/' $BF
  bf_debe "#127 ARREGLO, botones" "$(bf_desde fyt 'boton|orden 2')" "boton Next boton Prev boton PlayPause"
  step bf-fyt-diag diag-reproductor 5 1
  adb logcat -d -s BTFALSO:I StradaBt:I StradaFyt:I >> $BF 2>&1
  adb uninstall com.syu.bt >/dev/null 2>&1; adb uninstall com.syu.ms >/dev/null 2>&1
  adb shell am force-stop $PKG; sleep 1; adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 12
  # ── #164: Cristal sin el botón de navegación, y #160 el clima sin red no se repite a cada rato ──
  step cristal-sin-nav-tema tema-premium:cristal 7
  step cristal-sin-nav pref:cr_nav=false 5
  step cristal-sin-nav-sin-barra pref:dock_mode=s:none 5
  step cristal-sin-nav-vertical sim:6 7
  step cristal-sin-nav-horizontal sim:0 7
  step cristal-sin-nav-con-barra pref:dock_mode= 5
  step cristal-con-nav pref:cr_nav= 5
  step cristal-sin-nav-fin tema-premium: 6
  # ── japonés (PR #168) ──
  step japones idioma:ja 7
  step japones-ajustes ajustes:1 5 1
  step japones-fin idioma:es 6
  grep -c '^FALLA' $BF | sed 's/^/fallas de bt-fabrica: /'; grep '^FALLA' $BF
  adb logcat -d -s StradaFyt:I | tail -40
fi
# ════ Casos reales de la 2.59 ════ (parte propia «casos»; con solo=casos corre sola). Cada caso va con el «normal» que no
# debe cambiar. Lo que no salga como debe queda en CIERRES.txt y la regresión falla.
if part casos; then
  CA=$OUT/casos.txt; : > $CA
  # El registro se va guardando en un archivo y se cuentan los renglones: con el cambio de fecha Android los desordena y
  # «logcat -c» a veces no borra, así que no se puede confiar en «el último».
  CL=$OUT/casos-registro.txt; : > $CL
  oye() { adb logcat -v brief -s StradaCaso:I StradaVentana:I StradaPista:I >> $CL 2>/dev/null & LC=$!; sleep 1; }
  oye
  van() { tr -d '\r' < $CL | grep -cE "$1"; }
  bien() { echo "BIEN  | $1 | $2" | tee -a $CA; }
  mal() { echo "FALLA | $1 | $2" | tee -a $CA $OUT/CIERRES.txt; }
  # caso «qué es» «renglón que debe salir» paso gancho [espera] [segundos de más que se aguantan]
  caso() {
    local q=$1 pat=$2 n0=$(van "$2") k; step "caso-$3" "$4" ${5:-3}
    for k in $(seq 1 ${6:-40}); do [ "$(van "$pat")" -gt "$n0" ] && { bien "$q" "$(tr -d '\r' < $CL | grep -E "$pat" | tail -1)"; return; }; sleep 1; done
    mal "$q" "no salió «$pat»; lo último: $(tail -1 $CL | tr -d '\r')"
  }
  hay() { adb shell run-as $PKG cat shared_prefs/launcher.xml 2>/dev/null | grep -q "name=\"$1\"" && echo sí || echo no; }
  # pref «qué es» clave sí|no: espera hasta 30 s a que quede así
  pref() { local k; for k in $(seq 1 15); do [ "$(hay $2)" = "$3" ] && { bien "$1" "$2: $3"; return; }; sleep 2; done; mal "$1" "$2 debía quedar en «$3»"; }
  datos() { caso "Halo: $2" "halo datos=$3 " "halo-$1" halo:datos; }
  atras() { adb shell input keyevent 4; sleep 2; }
  # ════ 2.60 ════ (agregado con el permiso de Andrés, 28 dic. 2026). Toda falla queda en el informe: aquí no se borra ninguna.
  # ── copia de seguridad y temas de Ko-fi. Licencia de prueba del repo: ID P0ZQ-SX0M, tema Faro ──
  LICF=/tmp/lic-prueba.txt; curl -sS -f --retry 3 -o $LICF https://raw.githubusercontent.com/lordnordic-debug/StradaOS/licencias/l/d6712d203ce2cee861b532b10263bfc6.txt || mal "bajar la licencia de prueba" "sin ella no se puede probar la copia"
  idve() { tr -d '\r' < $CL | grep -oE "ID [0-9A-Z]{4}-[0-9A-Z]{4} faro" | tail -1 | cut -d' ' -f2; }
  instala() { if [ "$API" -ge 23 ]; then adb install -r -g "$APK" 2>&1 | tail -1; else adb install -r "$APK" 2>&1 | tail -1; fi; }
  # desinstalar e instalar de nuevo, como lo haría un usuario (se borran los ajustes y las licencias)
  reinstala() { adb uninstall $PKG >/dev/null 2>&1; echo "reinstalación $1: $(instala)" | tee -a $OUT/pasos.txt; adb shell am start -n $ACT --es prueba saltar >/dev/null 2>&1; sleep 25; step "c260-$1-idioma" idioma:es 6; step "c260-$1-lic" lic-prueba:1 3; }
  MEM=/sdcard; [ "$API" -le 18 ] && MEM=/mnt/sdcard
  python3 - $LICF <<'PY'
import json, sys, time
lic = open(sys.argv[1], encoding='utf-8').read().replace('\r', '').strip()
def copia(ruta, con, idioma='es'):
    prefs = {'user_name': {'t': 's', 'v': 'Prueba'}, 'lang': {'t': 's', 'v': idioma}}
    if con: prefs['lic_records'] = {'t': 's', 'v': lic}
    json.dump({'app': 'StradaOS', 'format': 1, 'version': '2.59.0', 'created': int(time.time() * 1000), 'device': 'Otra pantalla', 'prefs': prefs}, open(ruta, 'w'))
copia('/tmp/copia-otra.json', True); copia('/tmp/copia-sin.json', False)
for l in ('de', 'ar', 'ja'): copia('/tmp/copia-%s.json' % l, True, l)
PY
  adb shell mkdir -p $MEM/Download >/dev/null 2>&1
  for f in otra sin de ar ja; do adb push /tmp/copia-$f.json $MEM/Download/copia-$f.json >/dev/null 2>&1; done
  step c260-id lic-id 4; ID1=$(idve)
  caso "copia con un tema de otro ID: se avisa cuál falta" "temas de otro ID: Faro" copia-otro-id copia-abrir:$MEM/Download/copia-otra.json 8
  scroll; shot "$(printf %03d $N)-c260-copia-otro-id-abajo"; atras
  step c260-acerca ajustes:10 5; scroll; shot "$(printf %03d $N)-c260-acerca-abajo"
  for l in de ar ja; do step "c260-$l" idioma:$l 6; caso "aviso de temas en «$l»: trae los dos ID" "aviso de temas en $l: los dos ID=true" "copia-$l" copia-abrir:$MEM/Download/copia-$l.json 7; atras; caso "prueba de temas en «$l»: nombre y minutos" "textos en $l: marcas=true" "marcas-$l" textos-marcas; done; step c260-es idioma:es 6
  # ¿dónde queda la copia? Android 10 o más nuevo la deja en la carpeta que se borra al desinstalar: hay que decirlo
  FB=false; [ "$API" -ge 29 ] && FB=true
  caso "copia a mano: carpeta que se borra al desinstalar=$FB" "copia hecha en .* frágil=$FB" copia-hecha copia-hacer:StradaOS-backup-caso.json 6; atras
  step c260-copia-auto-on pref:backup_auto=true 4
  caso "copia automática: carpeta que se borra al desinstalar=$FB" "copia automática frágil=$FB" copia-auto copia-auto 8
  step c260-sistema ajustes:9 5; for k in 1 2 3; do scroll; shot "$(printf %03d $N)-c260-sistema-$k"; done; step c260-copia-auto-fin pref:backup_auto= 4
  # el ID no cambia al desinstalar y volver a instalar en la misma pantalla (por eso los temas pueden volver con la copia)
  reinstala reinstalada; step c260-id2 lic-id 4; ID2=$(idve)
  [ -n "$ID1" ] && [ "$ID1" = "$ID2" ] && bien "el ID es el mismo después de reinstalar" "sí" || mal "el ID es el mismo después de reinstalar" "antes «$ID1», después «$ID2»"
  if [ "$API" = 23 ]; then
    # de punta a punta: código → copia → desinstalar → instalar → restaurar
    AID=$(adb shell settings get secure android_id | tr -d '\r'); adb shell settings put secure android_id a1b2c3d4e5f60718; reinstala punta
    step c260-punta-codigo lic-codigo:STRD-X3KM-H3GD 15 1
    caso "el código desbloquea Faro" "ID P0ZQ-SX0M faro=true" punta-id lic-id
    step c260-punta-copia copia-hacer:StradaOS-backup-punta.json 6 1
    caso "restaurar una copia sin temas no quita el que ya tenía" "copia abierta: bien faro=true" punta-sin copia-abrir:$MEM/Download/copia-sin.json 6
    reinstala punta-otra-vez
    caso "recién reinstalada, todavía sin el tema" "ID P0ZQ-SX0M faro=false" punta-limpia lic-id
    caso "al restaurar la copia vuelve Faro" "copia abierta: bien faro=true" punta-vuelve copia-abrir:$MEM/StradaOS/StradaOS-backup-punta.json 6
    adb shell settings put secure android_id $AID; reinstala punta-fin
  fi
  step c260-lic-fin lic-prueba:0 3
  # ── íconos que llenan el círculo: primero como siempre y después con la opción (se revisan en las capturas) ──
  step c260-iconos-1 pref:dock_style=apps 3; step c260-iconos-2 pref:dock_0=app:com.android.settings/com.android.settings.Settings 3
  step c260-iconos-antes-tema tema-premium: 6; step c260-iconos-antes inicio 5
  step c260-iconos-3 pref:dock_fill=true 3; step c260-iconos-lleno-tema tema-premium: 6; step c260-iconos-lleno inicio 5
  step c260-iconos-ajuste ajustes:4 5
  step c260-iconos-4 pref:dock_fill= 3; step c260-iconos-5 pref:dock_0= 3; step c260-iconos-6 pref:dock_style= 3; step c260-iconos-fin tema-premium: 7
  # ── la nota de Halo antes de comprarlo ──
  step c260-halo-nota desbloquear:halo 5; scroll; shot "$(printf %03d $N)-c260-halo-nota-abajo"; atras
  # ── fuente del reproductor: suena una app de la pantalla y el celular manda otra canción por Bluetooth ──
  if [ "$API" -ge 21 ]; then
    { bash .github/scripts/zlink-falso/build.sh /tmp/pantalla.apk com.falso.pantalla && adb install -r /tmp/pantalla.apk; } > $OUT/c260-fuente.txt 2>&1
    LSN=$PKG/com.stradaos.launcher.MediaListener
    if [ "$API" -ge 27 ]; then adb shell cmd notification allow_listener $LSN; else adb shell settings put secure enabled_notification_listeners $LSN; fi
    falsa() { adb shell am start -n com.falso.pantalla/com.falso.zlink.Z --es $1 $2 >/dev/null 2>&1; sleep 5; }
    celu() { step "c260-$1-celular" avrcp-sim:Video_del_celular,Celular,3,5,200 3; }
    sleep 4; falsa estado sonando; step c260-fuente-reinicio musica-reiniciar 6
    celu auto; caso "fuente automática, como siempre: entra lo del celular" "StradaPista.*«Video del celular»" fuente-auto pista-visible 2
    step c260-fuente-elegir fuente-elegir 5 1
    caso "app elegida: la tarjeta pasa a su canción" "fuente elegida=com.falso.pantalla tarjeta=ms .*«Cancion de la pantalla" fuente-si fuente:com.falso.pantalla 4
    celu si; caso "app elegida: lo del celular no la quita" "StradaPista.*«Cancion de la pantalla.* ms /" fuente-si-queda pista-visible 2
    adb shell log -p i -t ZLINKFALSO "== c260 =="; step c260-fuente-siguiente boton-musica:1 5
    adb logcat -d -s ZLINKFALSO:I | tr -d '\r' | awk 'index($0,"== c260 =="){f=1;next} f' | grep -q "com.falso.pantalla: control siguiente" && bien "app elegida: «siguiente» le llega a ella" "sí" || mal "app elegida: «siguiente» le llega a ella" "no le llegó"
    step c260-fuente-pausa boton-musica:0 5
    celu pausa; caso "app elegida en pausa: sigue en la tarjeta" "StradaPista.*«Cancion de la pantalla.* ms /.*pausa" fuente-pausa pista-visible 2
    step c260-fuente-diag diag-reproductor 5 1; step c260-fuente-ajuste ajustes:8 5
    falsa fin 1; celu cerrada; caso "app elegida cerrada: sigue en automática y entra lo del celular" "StradaPista.*«Video del celular»" fuente-cerrada pista-visible 2
    falsa estado sonando; step c260-fuente-vuelve-inicio inicio 5
    caso "app elegida: al abrirla otra vez recupera la tarjeta" "StradaPista.*«Cancion de la pantalla.* ms /" fuente-vuelve pista-visible 2
    step c260-fuente-fin fuente: 4; celu fin; caso "otra vez automática: entra lo del celular" "StradaPista.*«Video del celular»" fuente-auto-fin pista-visible 2
    falsa fin 1; adb uninstall com.falso.pantalla >/dev/null 2>&1
    if [ "$API" -ge 27 ]; then adb shell cmd notification disallow_listener $LSN; else adb shell settings delete secure enabled_notification_listeners; fi
    sleep 2; step c260-fuente-limpia musica-reiniciar 5
  fi
  # ── GPS: apagarlo y encenderlo seguido. En Android 14, con el orden de antes, el sistema se trababa y se reiniciaba a los 65 s ──
  gpsv() { caso "GPS: vuelve la señal $1" "gps encendido=true .*señal hace 1?[0-9] s" "gps-$2" gps-estado 3 12; }
  ss() { adb shell ps -A 2>/dev/null | tr -d '\r' | awk '$NF=="system_server" {print $2}' | head -1; }
  step c260-gps-inicio inicio 8; gpsv "al abrir" abrir
  step c260-gps-ciclo gps-ciclo:3 18; gpsv "después de apagarlo y encenderlo 3 veces" ciclo
  # 2.62: el sistema tarda 6 s en contestar (como en los bloqueos de Play Console): la pantalla sigue viva y la señal vuelve
  step c262-gps-lento gps-lento:6000 2; adb shell am start -n $ACT --es prueba gps-ciclo:2 >/dev/null 2>&1; sleep 1
  caso "2.62 GPS lento: la pantalla responde mientras tanto" "recorridos [0-9]+ tramos" gps-lento-vivo recorrido:estado 1 4
  sleep 22; step c262-gps-normal gps-lento:0 2; gpsv "con el sistema lento, encendido y apagado seguido" lento
  # ── 2.62: StradaOS Prueba ya no abre los temas de pago. Quien tenía uno puesto y actualiza vuelve a su inicio normal, sin cierres ──
  step c262-pago-puesto tema-premium:halo 7
  caso "Prueba: tema de pago puesto (emulador, abierto)" "tema=halo activo=true" pago-puesto gratis-info:halo
  step c262-pago-bloquea lic-prueba:1 2; adb shell am force-stop $PKG; sleep 1; step c262-pago-bloqueado inicio 12
  caso "Prueba: bloqueado como en la versión normal" "tema=halo activo=false" pago-bloqueado gratis-info:halo
  step c262-pago-aurora tema-premium:aurora 6; caso "Prueba: Aurora sigue gratis" "tema=aurora activo=true" pago-aurora gratis-info:aurora
  step c262-pago-fin lic-prueba:0 2; step c262-pago-fin-tema tema-premium: 6
  # ── 2.62 (#102): recorridos y puntos de un archivo ──
  python3 - <<'PY'
import math, zipfile
P = [(4.6533 + 0.02 * math.sin(i / 400.0), -74.0836 + (i - 6000) * 5e-6) for i in range(12000)]
g = '<?xml version="1.0"?><gpx xmlns="http://www.topografix.com/GPX/1/1" version="1.1"><metadata><name>Vuelta de prueba</name></metadata><wpt lat="4.6560" lon="-74.0800"><name>Taller &amp; café</name></wpt><wpt lat="4.6500" lon="-74.0870"><name>Mirador</name></wpt><trk><trkseg>'
g += ''.join('<trkpt lat="%.6f" lon="%.6f"/>' % p for p in P) + '</trkseg></trk></gpx>'
open('/tmp/r.gpx', 'w', encoding='utf-8').write(g)
open('/tmp/r-cortado.gpx', 'w', encoding='utf-8').write(g[:len(g) // 2])
k = '<kml xmlns="http://www.opengis.net/kml/2.2"><Document><name>Mapa KMZ</name><Placemark><name>Linea</name><LineString><coordinates>-74.09,4.65,0 -74.07,4.66,0 -73.5,5.5,0</coordinates></LineString></Placemark><Placemark><Point><coordinates>-74.08,4.65</coordinates></Point><name>Punto KMZ</name></Placemark></Document></kml>'
with zipfile.ZipFile('/tmp/r.kmz', 'w', zipfile.ZIP_DEFLATED) as z: z.writestr('doc.kml', k)
open('/tmp/r.geojson', 'w').write('{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"name":"GJ"},"geometry":{"type":"LineString","coordinates":[[-74.1,4.6],[-74.0,4.7]]}},{"type":"Feature","properties":{"name":"PGJ"},"geometry":{"type":"Point","coordinates":[-74.08,4.65]}}]}')
open('/tmp/r-malo.gpx', 'w').write('<html><body>no es</body></html>')
PY
  rec_baja() { local k; for k in 1 2 3 4 5 6 7 8; do adb shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; adb shell cat /data/local/tmp/u.xml 2>/dev/null | grep -q "Mapa KMZ" && break; adb shell input swipe 600 450 600 200 500; sleep 1; done; N=$((N+1)); shot "$(printf %03d $N)-c262-rec-seccion"; }
  RD=$MEM/Download; [ "$API" -ge 29 ] && RD=/data/local/tmp
  adb shell mkdir -p $RD >/dev/null 2>&1; for f in r.gpx r-cortado.gpx r.kmz r.geojson r-malo.gpx; do adb push /tmp/$f $RD/$f >/dev/null 2>&1; adb shell chmod 644 $RD/$f >/dev/null 2>&1; done
  step c262-rec-mapa inicio 6
  caso "#102 sin archivos no se dibuja nada" "recorridos 0 tramos 0 puntos 0" rec-nada recorrido:estado
  caso "#102 GPX de 12.000 puntos" "recorrido ok: Vuelta de prueba . .*2 . vertices [0-9]+" rec-gpx "recorrido:$RD/r.gpx" 4 60
  step c262-rec-inicio inicio 6; caso "#102 se dibuja alrededor del carro" "recorridos 1 tramos [1-9][0-9]*" rec-dibuja recorrido:estado
  step c262-rec-ver recorrido:ver 7; caso "#102 «Ver en el mapa»: todo a la vista, con sus puntos" "recorridos 1 tramos [1-9][0-9]* puntos 2" rec-todo recorrido:estado
  step c262-rec-inicio-2 inicio 5; step c262-rec-3d mapa-3d:1 6; step c262-rec-rumbo pref:map_heading=true 6; step c262-rec-3d-fin mapa-3d:0 4; step c262-rec-rumbo-fin pref:map_heading= 4
  caso "#102 GPX cortado a la mitad: sirve lo que alcanzó" "recorrido ok: Vuelta de prueba" rec-cortado "recorrido:$RD/r-cortado.gpx" 3 60
  caso "#102 KMZ" "recorrido ok: Mapa KMZ .* vertices 3" rec-kmz "recorrido:$RD/r.kmz" 3
  caso "#102 GeoJSON" "recorrido ok: r . .*1 . vertices 2" rec-geojson "recorrido:$RD/r.geojson" 3
  caso "#102 un archivo que no es: lo explica" "recorrido error: El archivo no tiene recorridos ni puntos" rec-malo "recorrido:$RD/r-malo.gpx" 3; atras
  caso "#102 cuatro guardados" "recorridos 4 tramos" rec-cuatro recorrido:estado
  step c262-rec-ajustes ajustes:7 5; rec_baja; ui_tap "Mapa KMZ"; sleep 2; N=$((N+1)); shot "$(printf %03d $N)-c262-rec-opciones"; atras
  for l in ar de; do step "c262-rec-$l" "idioma:$l" 6; step "c262-rec-$l-ajustes" ajustes:7 5; rec_baja; ui_tap "Mapa KMZ"; sleep 2; N=$((N+1)); shot "$(printf %03d $N)-c262-rec-$l-opciones"; atras; done; step c262-rec-es idioma:es 6
  adb shell am force-stop $PKG; sleep 1; step c262-rec-reabre inicio 16
  caso "#102 al volver a abrir siguen ahí" "recorridos 4 tramos [1-9]" rec-siguen recorrido:estado
  step c262-rec-quitar recorrido:quitar 3; step c262-rec-quitados inicio 4
  caso "#102 quitados: no queda ninguno" "recorridos 0 tramos 0" rec-sin recorrido:estado
  adb shell input keyevent 3; sleep 9; step c260-gps-salir inicio 8; gpsv "al salir de StradaOS y volver" salir
  if [ "$API" = 34 ]; then
    S1=$(ss); step c260-gps-14 gps-ciclo:14 72; sleep 75; S2=$(ss)
    [ -n "$S1" ] && [ "$S1" = "$S2" ] && bien "Android 14: 14 veces seguidas y el sistema no se reinicia" "sí" || mal "Android 14: 14 veces seguidas y el sistema no se reinicia" "system_server «$S1» → «$S2»"
    gpsv "después de 14 veces" catorce
  fi
  # ── (1) Halo sin el escáner conectado ──
  step caso-halo tema-premium:halo 8
  datos sin-escaner "escáner apagado: el viaje, como siempre" viaje
  step caso-autostart pref:obd_autostart=false 4
  step caso-escaner obd-demo 22; step caso-escaner-inicio inicio 4
  datos conectado "normal, con el escáner conectado: el motor" motor
  step caso-escaner-se-corta obd-matar 3
  datos corte-corto "corte de pocos segundos: sigue el motor, sin parpadeo" motor
  sleep 14; datos desconectado "12 s sin conexión: el viaje" viaje
  step caso-motor-a-mano pref:hl_data=motor 5
  datos a-mano "«Motor» elegido a mano no cambia" motor
  step caso-datos-auto pref:hl_data= 5
  step caso-escaner-malo obd-addr:tcp:10.0.2.2:1 18; step caso-escaner-malo-inicio inicio 4
  datos no-responde "el escáner elegido no responde: el viaje" viaje
  step caso-escaner-vuelve obd-addr:demo 16; step caso-escaner-vuelve-inicio inicio 6
  datos vuelve "al conectar vuelve el motor" motor
  step caso-datos-menu halo:datos-menu 3 1
  step caso-ocultar pref:hl_data=nada 5
  datos ocultos "«Ocultar»" ocultos
  step caso-ocultar-vertical sim:6 7; step caso-ocultar-horizontal sim:0 7
  step caso-halo-ajustes ajustes:11 4; scroll; scroll; shot "$(printf %03d $N)-caso-halo-ajustes-abajo"
  step caso-mostrar pref:hl_data= 5
  step caso-escaner-fin obd-off 4; step caso-autostart-fin pref:obd_autostart= 4
  datos fin "escáner apagado otra vez" viaje
  # ── (2) licencias: conexión segura, sin internet y código que no existe ──
  step caso-lic-ssl lic-aviso:4 4 1
  step caso-lic-sin-red lic-aviso:2 4 1
  caso "licencia, fecha buena y código que no existe: «no encontramos ese código»" "licencia r=1$" lic-normal lic-codigo:STRD-AAAA-AAAA 10; atras
  adb shell svc wifi disable >/dev/null 2>&1; adb shell svc data disable >/dev/null 2>&1; sleep 6
  caso "licencia sin internet de verdad: «no hay internet»" "licencia r=2$" lic-sin-internet lic-codigo:STRD-AAAA-AAAA 10; atras
  adb shell svc wifi enable >/dev/null 2>&1; adb shell svc data enable >/dev/null 2>&1; sleep 6
  # ── (3) «Restaurar compras» sin resultados (la ventana es la misma en las dos versiones) ──
  step caso-play-sin-compras play-sin-compras 4; scroll; shot "$(printf %03d $N)-caso-play-sin-compras-abajo"; adb shell input keyevent 4; sleep 2
  # ── (5) volumen: solo el diagnóstico (el arreglo espera los datos del #172) ──
  step caso-arco tema-premium:arco 7
  caso "volumen: el toque queda en el diagnóstico" "último toque: − [0-9]+ → [0-9]+" volumen-menos volumen:-1
  step caso-volumen-mas volumen:1 3
  step caso-volumen-diag diag-reproductor 5 1
  # los avisos nuevos en otros idiomas (textos largos y de derecha a izquierda)
  for l in de ar ja; do
    step "caso-$l" "idioma:$l" 6
    step "caso-$l-lic" lic-aviso:4 4 1; step "caso-$l-play" play-sin-compras 4 1
  done
  step caso-es idioma:es 6
  # ── #174: la barra de datos del OBD en árabe (de derecha a izquierda), en todos los temas. En español no debe cambiar ──
  step caso-obd-sin-panel pref:obd_panel_auto=false 4      # si no, el panel se abre solo y tapa la barra en las capturas
  adb shell am force-stop $PKG; sleep 1; step caso-obd-inicio inicio 14
  step caso-obd-demo obd-demo 20; step caso-obd-demo-inicio inicio 4; step caso-obd-barra obd-barra:1 4
  # Mirage sin la barra en árabe no debe cambiar (la hora sigue a la derecha)
  temas="aurora cobalto arco faro carbono cards cockpit mirage cristal"
  for t in $temas; do step "caso-barra-es-$t" "tema-premium:$t" 7; caso "barra del OBD en español, $t" "barra obd se ve" "barra-es-$t-info" obd-barra-info 2 25; done
  step caso-barra-ar idioma:ar 6; step caso-barra-ar-inicio inicio 4
  step caso-barra-ar-mirage-sin tema-premium:mirage 7; step caso-barra-ar-mirage-sin-2 obd-barra:0 7; step caso-barra-ar-mirage-con obd-barra:1 7
  step caso-barra-ar-antes obd-barra-medida:0 2; step caso-barra-ar-antes-faro tema-premium:faro 7
  echo "DATO  | #174 como la 2.58 (faro): $(adb shell am start -n $ACT --es prueba obd-barra-info >/dev/null 2>&1; sleep 4; tail -1 $CL | tr -d '\r')" | tee -a $CA
  step caso-barra-ar-arreglo obd-barra-medida:1 2
  for t in $temas; do step "caso-barra-ar-$t" "tema-premium:$t" 7; caso "#174 barra del OBD en árabe, $t" "barra obd se ve" "barra-ar-$t-info" obd-barra-info 2 25; done
  step caso-barra-ar-sin-tema tema-premium: 6; caso "#174 barra del OBD en árabe, sin tema de pago" "barra obd se ve" barra-ar-clasico-info obd-barra-info 2 8
  step caso-barra-ar-vertical sim:6 7; step caso-barra-ar-horizontal sim:0 7
  step caso-barra-es idioma:es 6; step caso-barra-off obd-barra:0 3; step caso-obd-off obd-off 4; step caso-obd-panel-fin pref:obd_panel_auto= 4
  # ════ 2.61 ════ datos propios del OBD (#152), aviso de voltaje y consumo (#180) y Topway (#181)
  adb shell am force-stop $PKG; sleep 1; step c261-inicio inicio 14
  step c261-sin-panel pref:obd_panel_auto=false 4; step c261-limpio propio-borrar 2
  step c261-demo obd-demo 20
  # normal: sin datos propios la barra y los ajustes no cambian
  caso "#152 sin datos propios no hay ninguno y el motor se lee" "propio info · guardados=0 pausa=false rpm=[0-9].*estado=vivo" sin-propios propio-info
  step c261-pagina-vacia obd-ajustes:obd_own 4; scroll; shot "$(printf %03d $N)-c261-pagina-vacia-abajo"
  caso "#152 los cuatro ejemplos entran" "propio importar ok=4 escriben=0 malos=0 repetidos=0 encendidos=true" ejemplos propio-ejemplos; atras
  sleep 12
  caso "#152 los cuatro contestan" "propio info · ATF=[0-9]+ [^ ]*C[!0-9]* · TC=[0-9]+ [^ ]*C[!0-9]* · Fuel=[0-9.,]+ L[!0-9]* · AdjAmb=1[34] [^ ]*C.*rpm=[0-9].*estado=vivo" cuatro propio-info 3 25
  step c261-pagina obd-ajustes:obd_own 4; scroll; shot "$(printf %03d $N)-c261-pagina-abajo"
  caso "#152 importarlos otra vez no los repite" "propio importar ok=0 escriben=0 malos=0 repetidos=4" repetidos propio-ejemplos; atras
  step c261-editar propio-editar:0 4 1; step c261-nuevo propio-nuevo 4 1; step c261-ayuda propio-ayuda 4; scroll; shot "$(printf %03d $N)-c261-ayuda-abajo"; atras
  caso "#152 probar uno: responde con su valor" "propio probar 7E1 21D9 = Prueba: [0-9]+" probar "propio-probar:7E1:21D9:E-40"; shot "$(printf %03d $N)-c261-probar"; atras; atras
  caso "#152 probar uno que no existe: lo explica" "propio probar 7E1 21FF = " probar-no "propio-probar:7E1:21FF:A"; atras; atras
  n0=$(van "propio probar 7C0 3BAC40"); step c261-escribe "propio-probar:7C0:3BAC40:A" 6; [ "$(van "propio probar 7C0 3BAC40")" = "$n0" ] && bien "#152 un código que cambia algo en el auto no se envía" "no se pidió" || mal "#152 un código que cambia algo en el auto no se envía" "se pidió"; atras; atras
  # archivo de Torque Pro con de todo: 2 buenos, 1 que escribe, 1 con una función que no se entiende, 1 repetido
  printf 'Name,ShortName,ModeAndPID,Equation,Min Value,Max Value,Units,Header\n"Caja, prueba",C,21d9,E-41,-40,215,C,0x7E1\nTanque,T,0x2129,A/2+1,0,130,L,7C0\nPitido,P,3BAC40,A,0,1,,7C0\nRaro,R,2101,VAL{X},0,1,,7E0\nATF otra vez,A,21D9,e - 40,-40,215,C,7E1\n' > /tmp/torque.csv
  if [ "$API" -lt 34 ]; then
    adb push /tmp/torque.csv $MEM/Download/torque-prueba.csv >/dev/null 2>&1 || { adb shell mkdir -p $MEM/Download; adb push /tmp/torque.csv $MEM/Download/torque-prueba.csv >/dev/null 2>&1; }
    caso "#152 archivo de Torque Pro: entran los de lectura y se descartan los demás" "propio importar ok=2 escriben=1 malos=1 repetidos=1 encendidos=true" csv "propio-csv:$MEM/Download/torque-prueba.csv"; shot "$(printf %03d $N)-c261-csv"; atras
    step c261-buscar propio-buscar 9 1
  fi
  # en el panel, los datos en vivo, los avisos y la barra de cada tema
  step c261-panel obd-panel 5 1; step c261-vivo obd-ajustes:obd_live 4; scroll; scroll; step c261-avisos obd-ajustes:obd_alerts 4; scroll; scroll; scroll
  OWN=$(adb shell run-as $PKG cat shared_prefs/launcher.xml 2>/dev/null | tr -d '\r' | grep -oE 'id&quot;:&quot;[0-9a-z]+' | sed 's/.*&quot;//' | head -4)
  O1=$(echo "$OWN" | sed -n 1p); O3=$(echo "$OWN" | sed -n 3p); O4=$(echo "$OWN" | sed -n 4p)
  step c261-barra-items "pref:obd_bar_items=volt,own_$O1,own_$O3,own_$O4" 4; step c261-barra obd-barra:1 4
  caso "#152 en la barra de arriba" "barra=\[volt, own_$O1, own_$O3, own_$O4\]" en-barra propio-info
  for t in aurora faro cards cockpit mirage cristal halo; do step "c261-barra-$t" "tema-premium:$t" 6; step "c261-barra-$t-inicio" inicio 4; done; step c261-barra-sin tema-premium: 6
  step c261-barra-ajustes obd-ajustes:obd_bar 4; scroll; scroll
  # un aviso puesto por el usuario
  step c261-aviso "propio-aviso:$O1:20" 14
  caso "#152 avisa cuando pasa el límite que puso el usuario" "propio viaje .*alertas=\[.*own_$O1" aviso propio-viaje 6 20
  step c261-panel-aviso obd-panel 4 1
  # la copia de seguridad los guarda (y no deja entrar uno que escriba)
  step c261-pausa propio-pausa 3; step c261-pausa-ver obd-ajustes:obd_own 14
  caso "#152 en pausa: no queda un valor viejo y el monitor sigue" "propio info · ATF=— · TC=—.*pausa=true rpm=[0-9].*estado=vivo" pausa propio-info
  for l in ar de ja; do step "c261-$l" "idioma:$l" 6; step "c261-$l-pagina" obd-ajustes:obd_own 4; step "c261-$l-nuevo" propio-nuevo 4 1; step "c261-$l-panel" obd-panel 4 1; done; step c261-es idioma:es 6
  step c261-vertical sim:6 7; step c261-vertical-pagina obd-ajustes:obd_own 4; step c261-vertical-panel obd-panel 4 1; step c261-horizontal sim:0 7
  # ── contra el ELM327 simulado, que respeta la cabecera y el filtro ──
  echo multi > /tmp/elm-mode; python3 .github/scripts/elm327sim.py > $OUT/elm-sim.txt 2>&1 & SIMP=$!; sleep 2
  step c261-despausa propio-reintentar 2
  step c261-elm obd-addr:tcp:10.0.2.2:35000 26
  caso "#152 con un ELM327 (simulado): los cuatro contestan y la lectura normal sigue" "propio info · ATF=[0-9]+ [^ ]*C[!0-9]* · TC=[0-9]+ [^ ]*C[!0-9]* · Fuel=[0-9.,]+ L[!0-9]* · AdjAmb=1[34] [^ ]*C.*rpm=[0-9].*estado=vivo" elm propio-info 3 30
  [ "$(grep -cE '"c": "(3B|2E|2F|04|14|31|10|11|27)' /tmp/elm-log.jsonl)" = 0 ] && bien "#152 al escáner solo le llegaron pedidos de lectura" "0 de escritura" || mal "#152 al escáner solo le llegaron pedidos de lectura" "$(grep -E '"c": "(3B|2E|2F|04|14|31)' /tmp/elm-log.jsonl | head -1)"
  echo "DATO  | consultas en 20 s: $(python3 - <<'PY'
import json
r=[json.loads(l) for l in open('/tmp/elm-log.jsonl')]; t=r[-1]['t']; w=[x['c'] for x in r if x['t']>t-20]
print('modo 01:',sum(c.startswith('01') for c in w),'· propias:',sum(c[:2] in('21','22') for c in w))
PY
)" | tee -a $CA
  echo dropown > /tmp/elm-mode; sleep 40
  caso "#152 un escáner que se corta con los datos propios: quedan en pausa y el monitor vuelve" "pausa=true rpm=[0-9].*estado=vivo" se-corta propio-info 3 60
  echo nofilter > /tmp/elm-mode; step c261-reintenta propio-reintentar 14
  caso "#152 un clon muy básico: los de 7E1 salen y los demás lo explican" "propio info · ATF=[0-9]+ [^ ]*C.*Fuel=—.*estado=vivo" basico propio-info 3 40; step c261-basico-pagina obd-ajustes:obd_own 4
  cp /tmp/elm-log.jsonl $OUT/elm-log.jsonl; kill $SIMP 2>/dev/null
  # ── #180: con 0 V no avisa y con el motor apagado no suma gasolina ──
  step c261-borra propio-borrar 2; step c261-volt-0 propio-volt:0 2; step c261-demo-2 obd-demo 45
  caso "#180 0,0 V no es batería baja" "propio viaje .*volt=0[.,]0 alertas=\[[^v]*\]" volt propio-viaje
  step c261-volt-bajo propio-volt:11.2 40
  caso "#180 normal: 11,2 V con el motor andando sí avisa" "propio viaje .*volt=11[.,]2 alertas=\[.*volt" volt-bajo propio-viaje 3 30
  step c261-volt-fin propio-volt: 2; step c261-apaga propio-motor:0 6
  litros() { local n=$(van "propio viaje"); adb shell am start -n $ACT --es prueba propio-viaje >/dev/null 2>&1; for _ in 1 2 3 4 5 6 7 8 9 10; do sleep 2; [ "$(van "propio viaje")" != "$n" ] && break; done; tr -d '\r' < $CL | grep -oE "litros=[0-9.]+" | tail -1 | cut -d= -f2; }
  L1=$(litros); sleep 12; L2=$(litros); [ -n "$L1" ] && [ "$L1" = "$L2" ] && bien "#180 motor apagado: no suma gasolina" "$L1 → $L2" || mal "#180 motor apagado: no suma gasolina" "$L1 → $L2"
  step c261-prende propio-motor:1 8; L3=$(litros); python3 -c "import sys; sys.exit(0 if float('${L3:-0}')>float('${L2:-0}') else 1)" && bien "#180 normal: con el motor andando sí suma" "$L2 → $L3" || mal "#180 normal: con el motor andando sí suma" "$L2 → $L3"
  # ── 2.62 (#152, ELYES): unidad «C°», nombres cortos en vez del mismo termómetro, y hasta 8 datos ──
  if [ "$API" -lt 34 ]; then
    printf 'Name,ShortName,ModeAndPID,Equation,Min Value,Max Value,Units,Header\nATF tem,A,21D9,E-40,-40,215,C°,7E1\nAT Conv,B,21D9,((G*256)+H)/256-40,-40,215,°C,7E1\nCombustible del tanque,T,2129,A*500/3785*3.785,0,127.5,L,7C0\n' > /tmp/c262.csv
    adb push /tmp/c262.csv $MEM/Download/c262.csv >/dev/null 2>&1
    caso "#152 lista con «C°»" "propio importar ok=3" elyes "propio-csv:$MEM/Download/c262.csv"; atras
    caso "#152 «C°» es °C (sin decimal, como las demás)" "propio info · ATF tem=[0-9]+ [^ ]*C[!0-9]* · AT Conv=[0-9]+ [^ ]*C[!0-9]* · " elyes-unidad propio-info 3 25
    OWN=$(adb shell run-as $PKG cat shared_prefs/launcher.xml 2>/dev/null | tr -d '\r' | grep -oE 'id&quot;:&quot;[0-9a-z]+' | sed 's/.*&quot;//' | head -3)
    E1=$(echo "$OWN" | sed -n 1p); E2=$(echo "$OWN" | sed -n 2p); E3=$(echo "$OWN" | sed -n 3p)
    step c262-barra-4 "pref:obd_bar_items=coolant,volt,own_$E1,own_$E2" 4; step c262-barra-on obd-barra:1 5; step c262-barra-4-antes obd-nombres:0 4; step c262-barra-4-arreglo obd-nombres:1 4
    step c262-barra-8 "pref:obd_bar_items=coolant,volt,own_$E1,own_$E2,own_$E3,rpm,speed,load" 5
    caso "#152 ocho datos en la barra" "barra=\[coolant, volt, own_$E1, own_$E2, own_$E3, rpm, speed, load\]" elyes-ocho propio-info
    for t in cobalto aurora arco faro carbono cards cockpit mirage cristal halo; do step "c262-barra-8-$t" "tema-premium:$t" 6; step "c262-barra-8-$t-inicio" inicio 5; done; step c262-barra-8-sin tema-premium: 6; step c262-barra-8-sin-inicio inicio 4
    step c262-barra-8-vertical sim:6 7; step c262-barra-8-horizontal sim:0 7; step c262-barra-8-ajustes obd-ajustes:obd_bar 4; scroll; scroll; shot "$(printf %03d $N)-c262-barra-8-ajustes-abajo"
    step c262-borra propio-borrar 2
  fi
  step c261-obd-off obd-off 4; step c261-barra-off obd-barra:0 3; step c261-items-fin pref:obd_bar_items= 3; step c261-panel-fin pref:obd_panel_auto= 3
  # ── #181: Topway. «Desconocido»/«Unavailable» de com.tw.bt no es una canción; de otra app, sí (no cambia) ──
  if [ "$API" -ge 23 ]; then
    { bash .github/scripts/zlink-falso/build.sh /tmp/twses.apk com.tw.bt && bash .github/scripts/zlink-falso/build.sh /tmp/otra.apk com.falso.otra; } > $OUT/tw-181.txt 2>&1
    if [ "$API" -ge 27 ]; then adb shell cmd notification allow_listener $PKG/com.stradaos.launcher.MediaListener; else adb shell settings put secure enabled_notification_listeners $PKG/com.stradaos.launcher.MediaListener; fi; sleep 2
    prueba181() {   # paquete, patrón que debe salir, qué es
      adb install -r $4 >> $OUT/tw-181.txt 2>&1; adb shell am start -n $1/com.falso.zlink.Z --es estado pausa --es titulo Desconocido --es artista Unavailable >/dev/null 2>&1; sleep 4
      step "c261-$1" musica-reiniciar 6; step "c261-$1-inicio" inicio 4; caso "$3" "$2" "pista-$1" pista-visible 3 15
      adb shell am start -n $1/com.falso.zlink.Z --es fin 1 >/dev/null 2>&1; sleep 2; adb uninstall $1 >/dev/null 2>&1; sleep 2
    }
    prueba181 com.falso.otra "«Desconocido» — «Unavailable»" "#181 normal: en otra app se muestra como siempre" /tmp/otra.apk
    prueba181 com.tw.bt "«null» — «null»" "#181 en com.tw.bt no es una canción" /tmp/twses.apk
    step c261-musica-fin musica-reiniciar 5
  fi
  # ── 2.61: prueba gratis de los temas de pago, sin anuncio: 20 minutos, una vez por tema ──
  gi() { caso "$1" "gratis $2 $3" "gratis-info-$2" "gratis-info:$2" 2 25; }
  step c261-gratis-quieto video-vel:0 2; step c261-gratis gratis-lista:1 3; step c261-gratis-sin tema-premium: 6
  gi "prueba gratis: se ofrece" carbono "oferta=1 usada=false enprueba=null"
  step c261-gratis-empieza gratis-empezar:carbono 8
  gi "prueba gratis: 20 minutos y el tema puesto" carbono "oferta=0 usada=true enprueba=carbono min=20 tema=carbono activo=true"
  adb shell am force-stop $PKG; sleep 1; step c261-gratis-reabre inicio 14
  gi "prueba gratis: sigue al cerrar y abrir" carbono "oferta=0 usada=true enprueba=carbono min=(19|20) tema=carbono activo=true"
  gi "prueba gratis: otro tema se sigue ofreciendo" faro "oferta=1 usada=false"
  step c261-gratis-andando video-vel:40 2; step c261-gratis-fin probar-fin 9
  gi "prueba gratis: se acabó con el carro andando y el tema sigue" carbono "oferta=0 usada=true enprueba=carbono min=0 tema=carbono activo=true"
  step c261-gratis-andando-otro gratis-empezar:mirage 4
  gi "prueba gratis: andando no se empieza otra" mirage "oferta=1 usada=false enprueba=carbono"
  step c261-gratis-para video-vel:0 9 1
  gi "prueba gratis: al terminar vuelve el tema de antes" carbono "oferta=0 usada=true enprueba=null min=0 tema= activo=false"
  step c261-gratis-otra-vez gratis-empezar:carbono 5
  gi "prueba gratis: no se repite" carbono "oferta=0 usada=true enprueba=null"
  step c261-gratis-apagada gratis-remoto:0 2
  gi "prueba gratis: apagada a distancia no se ofrece" faro "oferta=0 usada=false"
  step c261-gratis-prendida gratis-remoto:1 2
  for t in cristal halo; do step "c261-gratis-$t" "gratis-empezar:$t" 9; gi "prueba gratis de $t" $t "oferta=0 usada=true enprueba=$t min=20 tema=$t activo=true"; step "c261-gratis-$t-inicio" inicio 4; step "c261-gratis-$t-fin" probar-fin 7 1; gi "al terminar la de $t" $t "oferta=0 usada=true enprueba=null min=0 tema= activo=false"; done
  step c261-gratis-lista-fin gratis-lista:0 3; step c261-gratis-vel video-vel:x 2
  # ── 2.61: bloqueos de Play Console. Cada nombre tarda 300 ms y el Wi-Fi contesta a los 4 s: la pantalla no espera ──
  caso "nombres de las apps: normal, como siempre" "nombres apps=[0-9]+ ms=[0-9]+ aparte=false" nombres-normal nombres:0:1 3 20
  caso "nombres lentos la primera vez: la pantalla espera menos de 3 s" "nombres apps=[0-9]+ ms=[12][0-9][0-9][0-9] aparte=true" nombres-lentos nombres:300:1 10 40
  sleep 15; step c261-nombres-inicio inicio 5
  caso "nombres lentos: al final salen todos" "nombres listos=([0-9]+)/\1 aparte=false" nombres-todos nombres-info 3 30
  caso "nombres guardados: al encender otra vez no espera" "nombres apps=[0-9]+ ms=[0-9]{1,3} aparte=false" nombres-guardados nombres:300:0 4 20
  step c261-caja cajon 6; step c261-caja-fin inicio 3; step c261-nombres-fin nombres:0:0 3
  caso "Wi-Fi lento: la pantalla no espera" "wifi estado=-?[0-9]+ ms=[0-9]{1,3}$" wifi-lento wifi-lento:4000 6 20
  step c261-wifi-fin wifi-lento:0 6
  # ── (4) Cristal y Halo: «Probar de todas formas» en una pantalla sin ventanas libres (Android 9+) ──
  if [ "$API" -ge 28 ]; then
    AJ=com.android.settings
    vuelve() { adb shell am force-stop $AJ; adb shell am start -n $ACT >/dev/null 2>&1; sleep 6; }
    adb shell am force-stop $PKG; sleep 1; step caso-ventana-limpio inicio 14     # sin ningún aviso abierto de antes
    adb shell settings put global enable_freeform_support 0
    step caso-cristal tema-premium:cristal 8
    step caso-ventana-ayuda "ventana:app=$AJ" 4 1        # normal: sin marca, sale la ayuda de siempre
    step caso-ventana-forzar pref:map_win_force=true 4
    caso "Cristal forzado: se abrió a pantalla completa y se da por fallido" "forzada: no funcionó" ventana-falla "ventana:app=$AJ" 12
    vuelve; pref "la marca se quitó (la ayuda vuelve a salir)" map_win_force no; pref "la explicación ya salió" map_win_failed no
    sleep 2; N=$((N+1)); shot "$(printf %03d $N)-caso-ventana-explica"
    ui_tap "ver cómo encenderlas"; sleep 2; shot "$(printf %03d $N)-caso-ventana-ayuda-otra-vez"; adb shell input keyevent 4; sleep 2
    step caso-ventana-ajustes ajustes:7 4; step caso-ventana-ajustes-fin inicio 3
    # normal: donde la ventana ya funcionó una vez, un fallo suelto no quita nada
    step caso-ventana-probada pref:map_win_proved=true 4; step caso-ventana-probada-2 pref:map_win_force=true 4
    n0=$(van "forzada: no funcionó"); step caso-ventana-fallo-suelto "ventana:app=$AJ" 20
    pref "pantalla donde ya funcionaba: no se quita la marca" map_win_force sí
    [ "$(van "forzada: no funcionó")" = "$n0" ] && bien "y no se da por fallida" "sin aviso" || mal "y no se da por fallida" "salió el aviso"
    vuelve; step caso-ventana-sin-app ventana:app= 5
    step caso-ventana-limpia pref:map_win_proved= 4
    # Halo usa la misma marca
    adb shell am force-stop $PKG; sleep 1; step caso-halo-limpio inicio 14
    step caso-halo-ventana tema-premium:halo 8; step caso-halo-forzar pref:map_win_force=true 4
    caso "Halo forzado: se da por fallido" "forzada: no funcionó" halo-falla "halo:b=$AJ" 10
    vuelve; pref "Halo: la marca se quitó" map_win_force no; pref "Halo: la explicación ya salió" map_win_failed no
    sleep 2; N=$((N+1)); shot "$(printf %03d $N)-caso-halo-explica"; atras
    # y donde sí funciona: ventanas libres encendidas, pero la pantalla no las declara («soporta=0»)
    adb shell settings put global enable_freeform_support 1; adb shell settings put global force_resizable_activities 1
    # 2.60: ventanas libres recién encendidas, sin reiniciar la pantalla: se explica (antes solo salía un aviso corto)
    adb shell am force-stop $PKG; sleep 1; step c260-ventana-limpio inicio 14
    step c260-ventana-cristal tema-premium:cristal 8
    if [ "$API" = 28 ]; then
      # Android 9 no las enciende hasta reiniciar: la app sale a pantalla completa y se explica al primer intento
      caso "ventanas encendidas sin reiniciar: se explica al primer intento" "encendida y nunca ha funcionado" ventana-nunca "ventana:app=$AJ" 14
      vuelve; pref "la explicación ya salió" map_win_tip no
    else
      # Android 14 las enciende de una vez: la ventana sale y no hay nada que explicar
      step c260-ventana-directa "ventana:app=$AJ" 20
      pref "ventanas encendidas sin reiniciar: en este Android la ventana sale" map_win_ok sí
      [ "$(van "encendida y nunca ha funcionado")" = 0 ] && bien "y no sale la explicación" "sin aviso" || mal "y no sale la explicación" "salió"
    fi
    sleep 2; N=$((N+1)); shot "$(printf %03d $N)-c260-ventana-explica"; atras
    # normal: donde ya se vio una ventana, un fallo suelto sigue con el aviso corto de siempre
    step c260-ventana-ya pref:map_win_ok=true 4; n0=$(van "encendida y nunca ha funcionado"); step c260-ventana-ya-falla "ventana:app=$AJ" 20
    [ "$(van "encendida y nunca ha funcionado")" = "$n0" ] && bien "donde ya funcionó no sale la explicación" "sin aviso" || mal "donde ya funcionó no sale la explicación" "salió"
    vuelve; step c260-ventana-ya-fin pref:map_win_ok= 4
    step c260-ventana-ajustes ajustes:7 5; ui_tap "¿se ven las barras de android\\?"; sleep 2; shot "$(printf %03d $N)-c260-barras"; adb shell input keyevent 4; sleep 2; step c260-ventana-sin ventana:app= 5
    # una app que no se haya abierto: si ya estaba a pantalla completa, Android no la pasa a ventana
    for a in com.android.deskclock com.android.calendar com.android.contacts com.android.calculator2; do
      adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $a 2>/dev/null | grep -q "$a/" && { AJ=$a; break; }
    done
    echo "app de la ventana: $AJ" | tee -a $CA
    sleep 8; kill $CR $LC 2>/dev/null; adb reboot; sleep 10; adb wait-for-device
    for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break; sleep 3; done; sleep 15
    adb shell input keyevent 82
    adb logcat -v brief '*:E' 'AndroidRuntime:I' 'StradaI18n:W' >> $OUT/cierres-raw.txt 2>&1 &
    CR=$!
    oye
    adb shell am start -n $ACT --es prueba inicio >/dev/null; sleep 20
    step caso-ventana-si-tema tema-premium:cristal 8; step caso-ventana-si-soporta ventana:soporta=0 3
    step caso-ventana-si-forzar pref:map_win_force=true 5
    caso "Cristal forzado en una pantalla que sí puede: queda probado" "forzada: funciona" ventana-si "ventana:app=$AJ" 20
    pref "y la marca sigue" map_win_force sí; pref "y queda anotado que funciona" map_win_proved sí
    pref "2.60: en esta pantalla sí se ha visto una ventana" map_win_ok sí
    caso "Cristal con otra app en el mapa: el cajón sigue abierto" "a los 8 s el cajón está abierto" cajon-sigue cajon-vigila 10
    step c260-cajon-fin inicio 5
    step caso-ventana-si-fin ventana:app= 5
  fi
  step caso-fin tema-premium: 6
  # ── (2) otra vez: licencia con la fecha de la pantalla mal. Va al final porque el cambio de fecha desordena el registro.
  # StradaOS se abre ya con la fecha mala, como al encender el carro: Android 4 recuerda las conexiones buenas de antes ──
  [ "$API" -ge 28 ] && { adb root >/dev/null 2>&1; sleep 5; adb wait-for-device; oye; }     # después de reiniciar se pierde
  adb shell settings put global auto_time 0 >/dev/null 2>&1
  adb shell am force-stop $PKG; sleep 1
  adb shell date 011512002015 >/dev/null 2>&1; [ "$(adb shell date +%Y | tr -d '\r')" = 2015 ] || adb shell date -s 20150115.120000 >/dev/null 2>&1
  echo "fecha de la pantalla: $(adb shell date | tr -d '\r')" | tee -a $CA
  adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 14
  caso "licencia con la pantalla en 2015: pide revisar la fecha" "licencia r=4$" lic-fecha-mala lic-codigo:STRD-AAAA-AAAA 10; atras
  adb shell date $(date -u +%m%d%H%M%Y) >/dev/null 2>&1; [ "$(adb shell date +%Y | tr -d '\r')" = "$(date -u +%Y)" ] || adb shell date -s $(date -u +%Y%m%d.%H%M%S) >/dev/null 2>&1
  caso "licencia después de corregir la fecha" "licencia r=1$" lic-fecha-buena lic-codigo:STRD-AAAA-AAAA 10; atras
  kill $LC 2>/dev/null
  grep -c '^FALLA' $CA | sed 's/^/fallas de casos: /'
fi
# ════ 2.63 ════ parte propia «c263» (con solo=c263 corre sola): GPS, música y radio de fábrica, sonido TW, tamaños y ayuda.
# Cada arreglo va con su ANTES (como la 2.62) y con el «normal» que no debe cambiar.
if part c263; then
  CA=$OUT/casos263.txt; : > $CA; CL=$OUT/casos263-registro.txt; : > $CL
  adb logcat -v brief -s StradaCaso:I StradaPista:I EQFALSO:I TWFALSO:I >> $CL 2>/dev/null & LC=$!; sleep 1
  van() { tr -d '\r' < $CL | grep -cE "$1"; }
  bien() { echo "BIEN  | $1 | $2" | tee -a $CA; }
  mal() { echo "FALLA | $1 | $2" | tee -a $CA $OUT/CIERRES.txt; }
  caso() {
    local q=$1 pat=$2 n0=$(van "$2") k; step "c263-$3" "$4" ${5:-3}
    for k in $(seq 1 ${6:-40}); do [ "$(van "$pat")" -gt "$n0" ] && { bien "$q" "$(tr -d '\r' < $CL | grep -E "$pat" | tail -1)"; return; }; sleep 1; done
    mal "$q" "no salió «$pat»; lo último: $(tail -1 $CL | tr -d '\r')"
  }
  av() { adb shell am broadcast "$@" >/dev/null 2>&1; }
  # ve «qué es» TEXTO si|no: lo que dice la tarjeta (se mira sin volver al inicio, que la refresca)
  ve() {
    local l r=no; echo "== mira ==" >> $CL; adb shell am start -n $ACT --es prueba pista-visible >/dev/null 2>&1; sleep 3
    l=$(tr -d '\r' < $CL | awk '/== mira ==/{x="";next} /StradaPista/{x=$0} END{print x}' | sed 's/^.*StradaPista[^:]*: //')
    echo "$l" | grep -qE "$2" && r=si; [ "$r" = "$3" ] && bien "$1" "$l" || mal "$1" "«$2» debía ser $3; tarjeta: $l"
  }
  # boton «qué es» número «renglón que debe salir en la app falsa»
  boton() { local n0=$(van "$3") k; adb shell am start -n $ACT --es prueba boton-musica:$2 >/dev/null 2>&1; for k in $(seq 1 15); do [ "$(van "$3")" -gt "$n0" ] && { bien "$1" "$3"; return; }; sleep 1; done; mal "$1" "no llegó «$3»"; }
  # ── GPS ──
  step c263-262 gps-262:1 3
  caso "GPS que no da la velocidad: ANTES salía 0" "gps-ruta 0 velocidad=0 " ruta-antes gps-ruta:0 12
  step c263-262-fin gps-262:0 3
  caso "GPS que no da la velocidad: se calcula" "gps-ruta 0 velocidad=50 .*calculada" ruta-sin gps-ruta:0 12
  caso "GPS que siempre dice 0: se calcula" "gps-ruta 1 velocidad=[45]0 .*calculada" ruta-cero gps-ruta:1 12
  caso "GPS normal: se respeta la suya (36, no 50)" "gps-ruta 2 velocidad=40 \(36\) la del GPS" ruta-bien gps-ruta:2 12
  caso "quieto y sin velocidad: 0" "gps-ruta 3 velocidad=0 " ruta-quieto gps-ruta:3 12
  step c263-sin-antes gps-262:1 3; step c263-sin-antes-2 gps-sin-antena:1 4
  caso "#195 sin receptor GPS, ANTES: no se pedía la ubicación por internet" "internet: pedida=false" sin-antes-3 gps-internet
  step c263-sin-fin gps-262:0 4
  caso "#195 sin receptor GPS: se pide la ubicación por internet" "internet: pedida=true" sin-arreglo gps-internet
  if [ "$API" -ge 31 ]; then
    adb shell appops set com.android.shell android:mock_location allow >/dev/null 2>&1
    adb shell cmd location providers add-test-provider network >> $CA 2>&1; adb shell cmd location providers set-test-provider-enabled network true >> $CA 2>&1
    step c263-red gps-sin-antena:1 3
    for k in 1 2 3; do adb shell cmd location providers set-test-provider-location network --location 10.4631,-73.2532 --accuracy 40 >> $CA 2>&1; sleep 4; done
    caso "#195 la ubicación por internet mueve el mapa" "internet: pedida=true hace [0-9]+ s de network .*mapa=true" red-llega gps-internet
    step c263-red-inicio inicio 3; step c263-red-diag diag-mapa 4 1
    adb shell cmd location providers remove-test-provider network >/dev/null 2>&1
  fi
  step c263-gps-normal gps-sin-antena:0 8
  # ── el reporte no lleva la ubicación ──
  step c263-reporte-texto reporte-texto 4
  [ "$(van 'reporte\| Posición: ')" -gt 0 ] && bien "el reporte trae el diagnóstico del mapa" sí || mal "el reporte trae el diagnóstico del mapa" "no salió"
  [ "$(van 'reporte\| .*(4\.6[0-9]{2}|74\.0[0-9]{2}|10\.463)')" = 0 ] && bien "el reporte NO lleva la posición" sí || mal "el reporte NO lleva la posición" "$(tr -d '\r' < $CL | grep -E 'reporte\| .*(4\.6[0-9]{2}|74\.0[0-9]{2}|10\.463)' | head -2)"
  # ── música y radio de fábrica (API 17+: la tarjeta se lee igual en todos) ──
  falsa() { bash .github/scripts/equipo-falso/build.sh /tmp/eq-$1.apk $1 >> $OUT/equipo.txt 2>&1 && adb install -r /tmp/eq-$1.apk >> $OUT/equipo.txt 2>&1; av -a com.falso.equipo.PON -n $1/com.falso.equipo.Oye --es t Cancion_T3_1 --ei cel 1 -f 32; }
  song() { av -a com.tw.launcher.musicinfo --es msg_Song $1 --es msg_Artist Artista_USB --es msg_path /storage/usb/$1.mp3; }
  tick() { av -a com.tw.launcher.music_progress_duration --ei msg_music_progress $1 --ei msg_music_duration 200000; }
  song Cancion_USB_0; tick 1000; ve "sin esa app instalada no se escucha nada" "Cancion_USB_0" no
  falsa com.tw.music; step c263-eq-antes equipo-musica:0 4; song Cancion_USB_A; tick 1000; ve "Anselmo, ANTES (2.62)" "Cancion_USB_A" no
  step c263-eq-arreglo equipo-musica:1 4; song Cancion_USB_1; tick 1000; tick 2000; ve "Anselmo: música USB de com.tw.music" "Cancion_USB_1» — «Artista_USB» · eqm .*suena" si
  boton "Anselmo: siguiente" 1 "com.tw.music: next"; boton "Anselmo: anterior" -1 "com.tw.music: prev"; boton "Anselmo: pausa" 0 "com.tw.music: pp"
  sleep 5; ve "Anselmo: sin avisos de tiempo queda en pausa" "Cancion_USB_1.*pausa" si
  step c263-eq-diag diag-reproductor 5 1
  # Bluetooth de las T3: com.tw.bt que solo contesta a las órdenes del asistente de voz
  falsa com.tw.bt; adb shell am force-stop $PKG; sleep 1; adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 24
  ve "T3: la canción del Bluetooth" "Cancion_T3_1» — «Artista_T3» · bt" si
  av -a com.falso.equipo.PON -n com.tw.bt/com.falso.equipo.Oye --es t Cancion_T3_2 --ei cel 1; sleep 7; ve "T3: la canción cambia y suena" "Cancion_T3_2.*suena" si
  boton "T3: siguiente" 1 "com.tw.bt: txz 6"; boton "T3: anterior" -1 "com.tw.bt: txz 7"; boton "T3: pausa" 0 "com.tw.bt: txz 4"
  song Cancion_USB_2; ( for k in 1 2 3 4 5 6 7 8 9 10 11 12; do tick ${k}000; done ) & TK=$!; sleep 3; ve "T3: la música USB suena: la tarjeta es de ella" "Cancion_USB_2.*eqm" si; wait $TK 2>/dev/null
  step c263-t3-diag diag-reproductor 5 1
  av -a com.falso.equipo.PON -n com.tw.bt/com.falso.equipo.Oye --es t Cancion_T3_2 --ei cel 2; sleep 7; ve "T3: el celular se desconecta" "Cancion_T3" no
  # radio de la T3: solo si la tarjeta está vacía
  adb uninstall com.tw.bt >/dev/null 2>&1; falsa com.tw.radio; adb shell am force-stop $PKG; sleep 1; adb shell am start -n $ACT --es prueba inicio >/dev/null 2>&1; sleep 22
  ve "T3: la radio abierta" "98.1 MHz.*eqr" si
  adb uninstall com.tw.radio >/dev/null 2>&1; sleep 15; ve "T3: la radio se cerró" "98.1" no; adb uninstall com.tw.music >/dev/null 2>&1
  # #145: com.tw.media avisa solo al empezar la canción
  falsa com.tw.media; step c263-145 musica-reiniciar 4; av -a com.tw.music.info --es musicTitle Cancion_145 --es musicaArtist Artista_145 --es musicAlbum Album; ve "#145 música USB de com.tw.media" "Cancion_145» — «Artista_145» · eqm" si
  av -a com.tw.music.info --es musicPath /storage/usb/Archivo_sin_etiquetas.mp3; ve "#145 archivo sin etiquetas: su nombre" "Archivo_sin_etiquetas» — «null»" si; adb uninstall com.tw.media >/dev/null 2>&1
  # #110: música y radio de la AC8227L
  falsa com.acloud.stub.localmusic; falsa com.android.fmradio; step c263-110 musica-reiniciar 4
  av -a update.widget.songname --es curplaysong Cancion_110 --ez PlayState true --es curplaysongpath /storage/x/Cancion_110.mp3; ve "#110 música local" "Cancion_110.*eqm .*suena" si
  boton "#110 siguiente" 1 "localmusic: nextmedia"; boton "#110 pausa" 0 "localmusic: playpause"
  av -a update.widget.playbtnstate --ez PlayState false; ve "#110 en pausa" "Cancion_110.*pausa" si
  av -a com.android.radio.widget.freq_volue --ei freq 9810 --es fmoram FM --es freqstr 98.1; ve "#110 radio FM" "98.1 MHz.*eqr .*suena" si
  boton "#110 radio, siguiente emisora" 1 "fmradio: nextmedia"; step c263-110-diag diag-reproductor 5 1
  av -a xy.android.radio.isplay --ei isplay 0; ve "#110 radio apagada" "98.1.*pausa" si
  adb uninstall com.acloud.stub.localmusic >/dev/null 2>&1; adb uninstall com.android.fmradio >/dev/null 2>&1; step c263-eq-fin musica-reiniciar 4
  # ── #183: el sonido del Bluetooth en las Topway que contestan la canción ──
  falsa com.tw.bt; step c263-183 musica-reiniciar 5
  avanza() { for k in $(seq 1 14); do av -a com.unisound.intent.action.SEND_ID3_INFO --es musicTitle Cancion_183 --es musicArtist A --ei musicProgress $((k * 1000)) --ei musicDuration 200000; sleep 0.6; done; }
  step c263-183-radio tw-sonido:1 2; n0=$(van 'tw-sonido: se pide'); avanza
  [ "$(van 'tw-sonido: se pide')" = "$n0" ] && bien "#183 con la radio puesta no se pide nada" sí || mal "#183 con la radio puesta no se pide nada" "se pidió"
  sleep 5; step c263-183-nada tw-sonido:0 2; avanza
  [ "$(van 'tw-sonido: se pide')" -gt "$n0" ] && bien "#183 sin ninguna fuente se pide el Bluetooth" sí || mal "#183 sin ninguna fuente se pide el Bluetooth" "no se pidió"
  step c263-183-fin tw-sonido:-2 2; adb uninstall com.tw.bt >/dev/null 2>&1; step c263-183-fin2 musica-reiniciar 4
  # ── ayuda, pregunta de la ruta ──
  step c263-ayuda ayuda:menu 4 1; step c263-ayuda-musica ayuda:musica 4 1; step c263-ayuda-gps ayuda:gps 4 1
  step c263-reporte-web reporte:musica 5 1; step c263-api pref:report_api=https://stradaos-reportes.stradaoslauncher.workers.dev 3
  step c263-reporte reporte:musica 5 1; step c263-reporte-gps reporte:gps 5 1
  for k in 1 2 3; do adb shell input keyevent 4; sleep 1; done   # el primer «atrás» solo cierra el teclado: la ventana quedaba abierta y tapaba lo demás
  step c263-api-fin pref:report_api= 2
  step c263-ruta ruta-pregunta 4 1
  for l in de ar ru; do step c263-idioma-$l idioma:$l 6; step c263-$l-ayuda ayuda:gps 4 1; step c263-$l-ruta ruta-pregunta 4 1; done; step c263-idioma-es idioma:es 6
  # ── tamaños nuevos en todos los temas: 3XL con «Gigante»; y «XL» con «Enorme», que no deben cambiar ──
  step c263-t-clasico-xl diseno:letra-3 4; step c263-t-clasico-enorme diseno:iconos-4 4; step c263-t-clasico-3xl diseno:letra-5 4; step c263-t-clasico-gigante diseno:iconos-5 5
  step c263-t-ajustes ajustes:5 5; step c263-t-clasico inicio 3
  for t in aurora cobalto faro carbono cards cockpit arco mirage cristal halo; do step c263-p-$t tema-premium:$t 6; step c263-t-$t inicio 5; done
  # «XXL» y «3XL» tienen que notarse: se mide cada texto del inicio con «XL» y con «3XL», tema por tema (Andrés, 1 ene.)
  mide() { adb shell am start -n $ACT --es prueba letra-medir:$1 >/dev/null 2>&1; sleep 2; }
  if [ $API = 17 ] || [ $API = 34 ]; then
    for t in aurora cobalto faro carbono cards cockpit arco mirage cristal halo clasico; do
      [ $t = clasico ] && x= || x=$t
      step c263-m-$t tema-premium:$x 6; adb shell am start -n $ACT --es prueba diseno:letra-5 >/dev/null 2>&1; sleep 3; step c263-m3-$t inicio 4; mide $t-3xl
      adb shell am start -n $ACT --es prueba diseno:letra-3 >/dev/null 2>&1; sleep 3; step c263-mx-$t inicio 4; mide $t-xl
      adb shell am start -n $ACT --es prueba diseno:letra-5 >/dev/null 2>&1; sleep 3
    done
    python3 .github/scripts/letra.py $CL | tee -a $CA | tee /dev/stderr | grep "^FALLA" >> $OUT/CIERRES.txt; [ -s $OUT/CIERRES.txt ] || rm -f $OUT/CIERRES.txt
    for c in 11 5 3 4 1 2 7 8 6 9 10; do step c263-a3-$c ajustes:$c 4; done
    step c263-a3-inicio inicio 3; step c263-a3-cajon cajon 5 1; step c263-a3-ayuda ayuda:menu 4 1; step c263-a3-musica ayuda:musica 4 1; step c263-a3-rep reporte:musica 5 1; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
    step c263-a3-de idioma:de 6; for c in 5 4 8 7; do step c263-a3-de-$c ajustes:$c 4; done; step c263-a3-es idioma:es 6
    adb shell am start -n $ACT --es prueba diseno:letra-4 >/dev/null 2>&1; sleep 3; step c263-a2-5 ajustes:5 4; step c263-a2-11 ajustes:11 4
    adb shell wm size 1400x920 >/dev/null 2>&1; sleep 8; adb shell am start -n $ACT --es prueba diseno:letra-5 >/dev/null 2>&1; sleep 3
    for t in aurora cristal halo; do step c263-pt-$t tema-premium:$t 6; step c263-tb-$t inicio 4; done; step c263-tb-ajustes ajustes:5 4
    adb shell wm size 600x1024 >/dev/null 2>&1; sleep 8; step c263-vt-ajustes ajustes:5 4; step c263-vt-4 ajustes:4 4; step c263-pvt-aurora tema-premium:aurora 6; step c263-vt-aurora inicio 4
    adb shell wm size 1024x600 >/dev/null 2>&1; sleep 8
  fi
  step c263-p-cristal-5 tema-premium:cristal 6; step c263-t-cristal-izq inicio 4; step c263-t-cristal-xxl diseno:letra-4 6
  adb shell wm size 600x1024 >/dev/null 2>&1; sleep 8; for t in cristal cards halo; do step c263-pv-$t tema-premium:$t 6; step c263-v-$t inicio 5; done; adb shell wm size 1024x600 >/dev/null 2>&1; sleep 8
  step c263-d-base diseno:base 5; for t in cristal cards faro; do step c263-pn-$t tema-premium:$t 6; step c263-n-$t inicio 5; done
  step c263-t-fin tema-premium: 6; step c263-t-base diseno:base 5
  kill $LC 2>/dev/null; grep -c '^FALLA' $CA | sed 's/^/fallas de 2.63: /'
fi
# el asistente va al final: su primer paso (idioma) no se cierra con «atrás» y taparía los pasos siguientes
if part 2; then step asistente asistente 5; fi
sleep 3; kill $GEO $CR 2>/dev/null
# frases que se quedaron en español (solo informa, no hace fallar la prueba)
grep "StradaI18n" $OUT/cierres-raw.txt | sed -E 's/^[^:]*StradaI18n[^:]*: //' | sort -u > $OUT/sin-traducir.txt
grep -E -A30 "FATAL EXCEPTION|VM aborting|Fatal signal|overflow of stack" $OUT/cierres-raw.txt | head -300 > $OUT/logcat.txt
grep -qE "VM aborting|overflow of stack" $OUT/cierres-raw.txt && echo "CIERRE de la máquina virtual (ver logcat.txt)" >> $OUT/CIERRES.txt
if grep -q "com.stradaos" $OUT/logcat.txt; then echo "CIERRE en el registro de Android (ver logcat.txt)" >> $OUT/CIERRES.txt; fi
# el registro de fallos de la propia app (Guard) también cuenta
adb shell run-as $PKG cat files/fallos.txt > $OUT/fallos.txt 2>/dev/null
if grep -q "CIERRE INESPERADO" $OUT/fallos.txt 2>/dev/null; then echo "CIERRE en el registro de fallos de StradaOS (ver fallos.txt)" >> $OUT/CIERRES.txt; fi
# los ganchos de prueba atrapan el error para seguir (en la pantalla real la app se cerraría): también es un fallo
grep "Prueba «.*» falló" $OUT/fallos.txt 2>/dev/null | sed 's/^/FALLO (en la pantalla real se cerraría): /' >> $OUT/CIERRES.txt
[ -s $OUT/CIERRES.txt ] || rm -f $OUT/CIERRES.txt
echo "pasos: $N"; [ -f $OUT/CIERRES.txt ] && cat $OUT/CIERRES.txt || echo "sin cierres"
