#!/bin/bash
# Compila la app falsa de los Bluetooth de fábrica (solo regresión, 2.58: #167, #169, #132, #127, #129).
# Uso: build.sh SALIDA.apk PAQUETE [otra]  («otra» = una versión de fábrica con otros números de orden)
set -e
OUTAPK=$1; PKGN=$2; OTRA=$3; D=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_HOME:-$ANDROID_SDK_ROOT}; BT=$(ls -d $SDK/build-tools/* | sort -V | tail -1)
JAR=$(ls -d $SDK/platforms/android-* | sort -V | tail -1)/android.jar
W=$(mktemp -d); mkdir -p $W/c $W/dex; cp -r $D/src $W/src
[ -n "$OTRA" ] && sed -i 's/TRANSACTION_reqAvrcpForward = 14/TRANSACTION_reqAvrcpForward = 16/' $W/src/com/nforetek/bt/aidl/INfCommandAvrcp.java
javac -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath $JAR -d $W/c $(find $W/src -name '*.java') 2>&1 | grep -v "^warning\|^Note\|^[0-9]* warn" || true
$BT/d8 --min-api 16 --lib $JAR --output $W/dex $(find $W/c -name '*.class')
$BT/aapt2 link -o $W/a.apk -I $JAR --manifest $D/AndroidManifest.xml --rename-manifest-package $PKGN
(cd $W/dex && zip -q $W/a.apk classes.dex)
keytool -genkeypair -keystore $W/k.jks -storepass btfalso -keypass btfalso -alias a -keyalg RSA -keysize 2048 -validity 3650 -dname CN=bt 2>/dev/null
$BT/zipalign -f 4 $W/a.apk $W/b.apk
$BT/apksigner sign --ks $W/k.jks --ks-pass pass:btfalso --min-sdk-version 16 --out "$OUTAPK" $W/b.apk
echo "app falsa $PKGN: $OUTAPK"
