#!/usr/bin/env bash
# Baut die Prüf-App (siehe AndroidManifest.xml) ohne Gradle. Aufruf: build.sh <ziel.apk>
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
TARGET="$1"
TOOLS="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)"
JAR="$(ls -d "${ANDROID_HOME}"/platforms/android-*/ | sort -V | tail -n 1)android.jar"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir "$WORK/classes"
javac -nowarn --release 11 -classpath "$JAR" -d "$WORK/classes" "$HERE/ProbeActivity.java"
"${TOOLS}d8" --min-api 34 --lib "$JAR" --output "$WORK" $(find "$WORK/classes" -name '*.class')
"${TOOLS}aapt2" link -o "$WORK/probe.apk" -I "$JAR" --manifest "$HERE/AndroidManifest.xml"
(cd "$WORK" && zip -q probe.apk classes.dex)
"${TOOLS}zipalign" -f 4 "$WORK/probe.apk" "$TARGET"
# Wegwerf-Schlüssel: Die APK läuft nur auf dem Emulator dieses Laufs.
keytool -genkeypair -keystore "$WORK/probe.jks" -storepass probeprobe -alias probe -keyalg RSA \
  -validity 2 -dname CN=probe > /dev/null 2>&1
"${TOOLS}apksigner" sign --ks "$WORK/probe.jks" --ks-pass pass:probeprobe "$TARGET"
