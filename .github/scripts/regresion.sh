#!/bin/bash
# Prueba de regresión: recorre TODAS las pantallas, subpáginas y diálogos que tienen gancho de prueba, en orden,
# y anota en qué paso se cierra la app (el proceso cambia de número) además del registro de cierres de Android.
# Se lanza a mano antes de entregar una Prueba y antes de publicar (regresion.yml), partida en 3 trabajos por Android
# que corren en paralelo. Uso: regresion.sh API APK CARPETA [PARTE: 1, 2, 3 o all]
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
  # ── 2.42: Ajustes según el tema (opciones atenuadas) y Personalización con pestañas ──
  for t in aurora cobalto faro carbono cards cockpit mirage; do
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
  for t in faro carbono cards cockpit mirage aurora cobalto; do step "mapa-3d-$t" "tema-premium:$t" 6; done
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
  for t in tema-premium:aurora tema-premium:cobalto tema-premium:faro tema-premium:carbono tema-premium:cards tema-premium:cockpit tema-premium:mirage tema-premium: ; do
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
  step inicio inicio 3
  # ── 2.47.2 (#121): alerta de velocidad (aviso rojo arriba), su ajuste y quitarla ──
  step vel-alerta vel-alerta:100:112 3
  step vel-alerta-ajuste ajustes:1 4
  scroll; scroll; scroll; shot "$(printf %03d $N)-vel-alerta-ajuste-medio"
  adb shell input keyevent 4; sleep 2
  step vel-alerta-mph unidad:mph 5
  step vel-alerta-mph-aviso vel-alerta:100:110 3
  step vel-alerta-km unidad:auto 5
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
  step musica-hcn-off "hcn-sim:,stop,0,0" 3
  step musica-aa-off aa-simular:0 3
  step diag-final diag-reproductor 5 1
  # ── 2.47: pantallas TW / Topway (com.tw.bt): la canción llega por com.unisound…SEND_ID3_INFO (si avanza el tiempo, suena) ──
  for s in 10000 11000 12000; do adb shell am broadcast -a com.unisound.intent.action.SEND_ID3_INFO --es musicTitle Cancion_TW --es musicArtist StradaOS_TW --ei musicProgress $s --ei musicDuration 200000 >/dev/null 2>&1; sleep 1; done
  step musica-tw diag-reproductor 5 1
  adb shell am broadcast -a com.unisound.intent.action.SEND_ID3_INFO --ei musicProgress 0 >/dev/null 2>&1; sleep 1
  step musica-tw-fin diag-reproductor 5 1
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
  step obd-vel obd-vel-demo:1 4
  step obd-vel-off obd-vel-demo:0 3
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
  # ── temas de pago: desbloqueo, código y paquete ──
  step lic-prueba lic-prueba:1 3
  step desbloquear desbloquear:faro 5 1
  step paquete paquete:1 2
  step desbloquear-paquete desbloquear:faro 5 1
  step paquete-off paquete:0 2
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
