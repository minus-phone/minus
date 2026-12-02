#!/usr/bin/env bash
# Compila Essenziale senza Gradle: javac -> dx -> aapt -> zipalign -> apksigner.
# Richiede (Ubuntu): android-sdk-platform-23 aapt dalvik-exchange zipalign apksigner, JDK 11+.
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/classes
if ! javac -nowarn -Xlint:none --release 8 -encoding UTF-8 -cp "$JAR" -d build/classes $(find src -name '*.java') 2> build/javac.log; then
  grep -v -e '^warning' -e JAVA_TOOL_OPTIONS build/javac.log; exit 1
fi
dalvik-exchange --dex --output=build/classes.dex build/classes
# 0.29: PROVA=1 fa una build «−minus prova» con un altro pacchetto (it.essenziale.launcher.prova): si installa
# accanto a quella vera, con dati suoi, senza disinstallare niente. È quella che esce dalle pull request.
MANIFEST=AndroidManifest.xml; RENAME=()
if [ "${PROVA:-0}" = "1" ]; then
  MANIFEST=build/AndroidManifest.xml
  sed -e 's/android:label="−minus"/android:label="−minus prova"/' \
      -e 's/android:taskAffinity="it\.essenziale\.launcher\./android:taskAffinity="it.essenziale.launcher.prova./' AndroidManifest.xml > "$MANIFEST"
  RENAME=(--rename-manifest-package it.essenziale.launcher.prova)
fi
aapt package -f -M "$MANIFEST" "${RENAME[@]}" -S res -A assets -I "$JAR" -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
# Chiave: quella indicata da KEYSTORE (le release, dai segreti di GitHub), altrimenti una di prova locale.
KS=${KEYSTORE:-essenziale.keystore}
export KS_PASS=${KEYSTORE_PASSWORD:-essenziale}
KEY_ALIAS=${KEY_ALIAS:-essenziale}
export KEY_PASS=${KEY_PASSWORD:-$KS_PASS}
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass "$KS_PASS" -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Essenziale" >/dev/null 2>&1
fi
apksigner sign --ks "$KS" --ks-pass env:KS_PASS --ks-key-alias "$KEY_ALIAS" --key-pass env:KEY_PASS \
  --out build/Essenziale.apk build/aligned.apk
apksigner verify build/Essenziale.apk && echo "OK: build/Essenziale.apk"
