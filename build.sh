#!/usr/bin/env bash
# 0.31: −minus si compila con Gradle. Questo script resta per comodità e fa la stessa cosa di prima:
#   ./build.sh          → build/Essenziale.apk (−minus, chiave indicata da KEYSTORE o chiave di prova locale)
#   PROVA=1 ./build.sh  → build/Essenziale.apk come «−minus prova» (it.essenziale.launcher.prova)
# Serve un JDK 17 o successivo e l'SDK Android (ANDROID_HOME o sdk.dir in local.properties).
set -euo pipefail
cd "$(dirname "$0")"
if [ "${PROVA:-0}" = "1" ]; then V=prova; else V=vera; fi
./gradlew -q "assemble${V^}Release"
cp "build/outputs/apk/$V/release/minus-$V-release.apk" build/Essenziale.apk
echo "OK: build/Essenziale.apk"
