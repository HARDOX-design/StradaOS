#!/bin/bash
# TEMPORAL (rama wip-2.47.2): diagnóstico del reinicio de system_server en Android 14. Tres fases con muchos am start
# (pausa/reanuda): sin pasivo ni satélites, solo satélites, solo pasivo. Cuenta reinicios de system_server en cada una.
API=$1; APK=$2; OUT=$3; mkdir -p $OUT
PKG=com.stradaos.launcher.debug; ACT=$PKG/com.stradaos.launcher.Main
adb wait-for-device
for i in $(seq 1 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break; sleep 3; done
sleep 15; adb shell input keyevent 82 || true
if [ "$API" -ge 18 ]; then adb shell wm size 1024x600; adb shell wm density 160; else adb shell am display-size 1024x600; adb shell am display-density 160; fi
sleep 6
if [ "$API" -ge 23 ]; then adb install -r -g "$APK"; else adb install -r "$APK"; fi
( while true; do adb emu geo fix -74.0836 4.6533 >/dev/null 2>&1; sleep 2; done ) &
adb logcat -v time > $OUT/logcat-todo.txt 2>&1 &
ss() { adb shell pidof system_server 2>/dev/null | tr -d '\r'; }
adb shell am start -n $ACT --es prueba saltar >/dev/null; sleep 30
fase() {
  local name=$1 passive=$2 sats=$3 rest=0 p0=$(ss) p
  adb shell am start -n $ACT --es prueba "pref:gps_passive=$passive" >/dev/null 2>&1; sleep 4
  adb shell am start -n $ACT --es prueba "pref:gps_sats=$sats" >/dev/null 2>&1; sleep 4
  echo "== fase $name (pasivo=$passive satélites=$sats) system_server=$p0 $(date +%T)" | tee -a $OUT/resumen.txt
  for i in $(seq 1 50); do
    for hk in tema:claro tema:oscuro obd-ajustes:obd_conn inicio; do adb shell am start -n $ACT --es prueba $hk >/dev/null 2>&1; sleep 1; done
    p=$(ss); if [ -n "$p" ] && [ "$p" != "$p0" ]; then rest=$((rest+1)); echo "  reinicio de system_server ($p0→$p) en la vuelta $i $(date +%T)" | tee -a $OUT/resumen.txt; p0=$p; sleep 40; adb shell am start -n $ACT >/dev/null; sleep 10; fi
  done
  echo "  fin fase $name: $rest reinicios $(date +%T)" | tee -a $OUT/resumen.txt
  adb shell dumpsys location > $OUT/dumpsys-location-$name.txt 2>&1
}
fase ninguno false false
fase satelites false true
fase pasivo true false
fase ambos true true
grep -n "Watchdog\|WATCHDOG\|Blocked in\|GnssNative\|Gnss\|PassiveLocation" $OUT/logcat-todo.txt | head -300 > $OUT/logcat-claves.txt
