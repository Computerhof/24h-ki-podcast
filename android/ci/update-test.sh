#!/usr/bin/env bash
# Update-Test auf einem laufenden Emulator: installiert eine ältere signierte APK und aktualisiert sie
# über den Selbst-Updater der App auf eine neuere – so, wie es auf dem Telefon geschieht: Hinweis-Karte
# „Update bereit“, Tippen auf „Installieren“, einmalige Freigabe „Unbekannte Apps installieren“ in den
# Systemeinstellungen, gegebenenfalls Rückfrage des Systems, danach muss die neue Version installiert sein.
#
# Übersprungen wird nur das Laden aus dem Netz: Die neue APK wird so in den Cache der App gelegt, als
# hätte der Updater sie selbst geladen und geprüft (geht nur auf einem Emulator mit Root-Zugang, also
# einem Abbild ohne Play Store). Der Weg ab „Installieren“ ist der echte.
#
# Aufruf: update-test.sh <alte.apk> <neue.apk> <ausgabe-ordner>
set -euo pipefail

OLD="$1"
NEW="$2"
OUT="$3"
ACTIVITY="io.github.computerhof.kipodcast.ui.MainActivity"
mkdir -p "$OUT"

BUILD_TOOLS="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)"
AAPT2="${BUILD_TOOLS}aapt2"
APKSIGNER="${BUILD_TOOLS}apksigner"

# "versionCode versionName" einer APK.
version_of() {
  "$AAPT2" dump badging "$1" | sed -n "s/^package:.* versionCode='\([0-9]*\)' versionName='\([^']*\)'.*/\1 \2/p"
}

# SHA-256 des Signaturzertifikats einer APK (leer, wenn sie unsigniert ist). Je nach Version schreibt
# apksigner „Signer #1 certificate …“ oder „V2 Signer: certificate …“.
certificate_of() {
  "$APKSIGNER" verify --print-certs "$1" 2> /dev/null |
    sed -n 's/^.*certificate SHA-256 digest: //p' | sort -u | head -n 1
}

PKG="$("$AAPT2" dump packagename "$NEW")"
read -r OLD_CODE OLD_NAME <<< "$(version_of "$OLD")"
read -r NEW_CODE NEW_NAME <<< "$(version_of "$NEW")"
OLD_CERT="$(certificate_of "$OLD")"
NEW_CERT="$(certificate_of "$NEW")"
STEP=0

collect() {
  adb logcat -d > "$OUT/update-logcat.txt" 2>/dev/null || true
  adb shell dumpsys package "$PKG" > "$OUT/update-dumpsys-package.txt" 2>/dev/null || true
  adb shell "cat /data/user/0/$PKG/shared_prefs/update.xml" > "$OUT/update-prefs.xml" 2>/dev/null || true
  echo "== Auszug aus dem Systemprotokoll (Installation) =="
  grep -E "PackageInstaller|PackageManager|InstallPackageHelper|KiPodcastUpdate|BackgroundActivity|Background activity|ActivityTaskManager: START.*(packageinstaller|ExternalSources|MANAGE_UNKNOWN)|Killing .*${PKG}|Force stopping ${PKG}|Start proc .*${PKG}" \
    "$OUT/update-logcat.txt" | cut -c1-400 | tail -n 150 || true
}

fail() {
  echo "::error::$*"
  adb exec-out screencap -p > "$OUT/u99-fehler.png" 2>/dev/null || true
  collect
  exit 1
}

shot() {
  STEP=$((STEP + 1))
  local name
  name="$(printf 'u%02d-%s' "$STEP" "$1")"
  adb exec-out screencap -p > "$OUT/$name.png" || true
  echo "Bildschirmfoto: $name.png"
}

# Schreibt die sichtbaren Elemente nach $OUT/update-ui.xml (nur möglich, solange die Oberfläche ruht).
dump_ui() {
  for _ in 1 2 3; do
    if adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb exec-out cat /sdcard/ui.xml > "$OUT/update-ui.xml"; then
      [ -s "$OUT/update-ui.xml" ] && return 0
    fi
    sleep 2
  done
  return 1
}

# Auskunft über das zuletzt ausgelesene Bild:
#   ui center <text>  Mitte des ersten Elements mit genau diesem Text oder dieser Beschreibung ("x y")
#   ui front          Paket, dem die meisten sichtbaren Elemente gehören
#   ui texts          alle sichtbaren Texte, durch " | " getrennt
ui() {
  python3 - "$OUT/update-ui.xml" "$@" <<'PY'
import collections, re, sys
import xml.etree.ElementTree as ET
nodes = list(ET.parse(sys.argv[1]).iter("node"))
command = sys.argv[2]
if command == "center":
    for node in nodes:
        if sys.argv[3] in (node.get("text"), node.get("content-desc")):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
elif command == "front":
    packages = collections.Counter(node.get("package") for node in nodes if node.get("package"))
    print(packages.most_common(1)[0][0] if packages else "")
elif command == "texts":
    print(" | ".join(t for t in (node.get("text") or node.get("content-desc") for node in nodes) if t))
PY
}

# Tippt auf das erste der genannten Elemente, das sichtbar ist. Gibt 1 zurück, wenn keines da ist.
tap_any() {
  local label point
  for label in "$@"; do
    point="$(ui center "$label")"
    if [ -n "$point" ]; then
      echo "Tippe auf „$label“"
      # shellcheck disable=SC2086
      adb shell input tap $point
      return 0
    fi
  done
  return 1
}

# Wartet bis zu $1 Sekunden, bis eines der Elemente $2… sichtbar ist.
wait_for() {
  local limit=$((SECONDS + $1)) label
  shift
  while [ "$SECONDS" -lt "$limit" ]; do
    if dump_ui; then
      for label in "$@"; do
        [ -n "$(ui center "$label")" ] && return 0
      done
    fi
    sleep 2
  done
  return 1
}

installed_version() {
  adb shell dumpsys package "$PKG" | sed -n 's/^ *versionName=//p' | head -n 1 | tr -d '\r'
}

pid() {
  adb shell pidof "$PKG" | tr -d '\r' || true
}

echo "Paket: $PKG"
echo "Alt: Version $OLD_NAME (versionCode $OLD_CODE), Zertifikat $OLD_CERT"
echo "Neu: Version $NEW_NAME (versionCode $NEW_CODE), Zertifikat $NEW_CERT"
[ "$("$AAPT2" dump packagename "$OLD")" = "$PKG" ] || fail "Die beiden APKs haben verschiedene Paketkennungen"
[ -n "$OLD_CERT" ] && [ "$OLD_CERT" = "$NEW_CERT" ] ||
  fail "Die beiden APKs sind mit verschiedenen Schlüsseln signiert – so kann kein Update gelingen"
[ "$NEW_CODE" -gt "$OLD_CODE" ] ||
  fail "versionCode der neuen APK ($NEW_CODE) ist nicht höher als der der alten ($OLD_CODE)"

echo "== Alte Version installieren =="
adb uninstall "$PKG" > /dev/null 2>&1 || true
adb install "$OLD"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS

echo "== Neue Version so bereitlegen, als hätte der Updater sie geladen und geprüft =="
adb root > /dev/null
adb wait-for-device
sleep 3
DATA="/data/user/0/$PKG"
OWNER="$(adb shell stat -c %u "$DATA" | tr -d '\r')"
CONTEXT="$(adb shell stat -c %C "$DATA/cache" | tr -d '\r')"
[ -n "$OWNER" ] && [ -n "$CONTEXT" ] || fail "Datenordner der App nicht gefunden (kein Root-Zugang?)"
NOW_MS="$(adb shell date +%s | tr -d '\r')000"
cat > "$OUT/update-seed.xml" <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="readyVersion">$NEW_NAME</string>
    <string name="readyNotes">- Update-Test</string>
    <string name="readySha256">$(sha256sum "$NEW" | cut -d' ' -f1)</string>
    <long name="lastCheckMs" value="$NOW_MS" />
</map>
EOF
adb push "$NEW" /data/local/tmp/update.apk > /dev/null
adb push "$OUT/update-seed.xml" /data/local/tmp/update.xml > /dev/null
adb shell "mkdir -p $DATA/cache/update $DATA/shared_prefs \
  && cp /data/local/tmp/update.apk $DATA/cache/update/24h-ki-podcast-$NEW_NAME.apk \
  && cp /data/local/tmp/update.xml $DATA/shared_prefs/update.xml \
  && chown -R $OWNER:$OWNER $DATA/cache/update $DATA/shared_prefs \
  && chmod 771 $DATA/shared_prefs && chmod 660 $DATA/shared_prefs/update.xml \
  && chcon -R $CONTEXT $DATA/cache/update $DATA/shared_prefs \
  && rm /data/local/tmp/update.apk /data/local/tmp/update.xml"
adb shell "ls -lZ $DATA/cache/update $DATA/shared_prefs"

echo "== App starten: Die Karte „Update bereit“ muss erscheinen =="
adb logcat -c
adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
READY="Update to $NEW_NAME ready – install?"
wait_for 60 "$READY" || { echo "Sichtbar: $(ui texts)"; fail "Die Karte „$READY“ erscheint nicht"; }
shot "update-bereit"
PID_START="$(pid)"

echo "== „Installieren“ =="
tap_any "Install" || fail "Knopf „Install“ nicht gefunden"
TAPS=1
ASKED_PERMISSION=no
CONTINUED=unbekannt
if wait_for 10 "Open setting"; then
  ASKED_PERMISSION=yes
  shot "freigabe-erklaerung"
  tap_any "Open setting"
  wait_for 20 "Allow from this source" || { echo "Sichtbar: $(ui texts)"; fail "Systemeinstellung „Unbekannte Apps installieren“ öffnet sich nicht"; }
  tap_any "Allow from this source"
  sleep 3
  shot "freigabe-erteilt"
  adb shell input keyevent KEYCODE_BACK
  sleep 4
  PID_BACK="$(pid)"
  if [ "$PID_BACK" = "$PID_START" ]; then
    echo "Nach der Freigabe läuft derselbe Prozess weiter (PID $PID_START)."
  else
    echo "Die Freigabe hat den Prozess der App beendet (PID vorher '$PID_START', nachher '$PID_BACK')."
  fi
  CONTINUED=yes
fi

echo "== Auf das Ergebnis warten =="
SYSTEM_ASKED=no
LIMIT=$((SECONDS + 150))
LAST_TAP=$SECONDS
VERSION="$(installed_version)"
while [ "$VERSION" != "$NEW_NAME" ] && [ "$SECONDS" -lt "$LIMIT" ]; do
  if dump_ui; then
    FRONT="$(ui front)"
    case "$FRONT" in
      *packageinstaller*)
        echo "Rückfrage des Systems ($FRONT): $(ui texts)"
        shot "rueckfrage-system"
        SYSTEM_ASKED=yes
        tap_any "Update" "Install" "Continue" "OK" || true
        LAST_TAP=$SECONDS
        ;;
      "$PKG")
        # Steht die Karte nach 20 Sekunden noch unverändert da, ist nichts passiert: noch einmal tippen.
        if [ $((SECONDS - LAST_TAP)) -ge 20 ] && [ "$TAPS" -lt 3 ] && [ -n "$(ui center "Install")" ]; then
          echo "::warning::Nach „Installieren“ ist nichts passiert (sichtbar: $(ui texts)). Tippe noch einmal."
          shot "nichts-passiert"
          [ "$CONTINUED" = yes ] && CONTINUED=no
          tap_any "Install"
          TAPS=$((TAPS + 1))
          LAST_TAP=$SECONDS
        fi
        ;;
    esac
  fi
  sleep 3
  VERSION="$(installed_version)"
done

if [ "$VERSION" != "$NEW_NAME" ]; then
  dump_ui && echo "Sichtbar: $(ui texts)"
  adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null 2>&1 || true
  sleep 4
  dump_ui && echo "Nach erneutem Öffnen sichtbar: $(ui texts)"
  shot "nicht-aktualisiert"
  fail "Die App ist nach 150 Sekunden nicht aktualisiert: installiert ist $VERSION statt $NEW_NAME"
fi
echo "Installiert ist jetzt Version $VERSION."
echo "Ablauf: Freigabe erfragt: $ASKED_PERMISSION, danach von selbst weiter: $CONTINUED," \
  "Rückfrage des Systems: $SYSTEM_ASKED, Tipper auf „Installieren“: $TAPS"

echo "== Neue Version starten =="
sleep 3
adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
sleep 8
dump_ui && echo "Sichtbar: $(ui texts)"
shot "nach-dem-update"
[ -n "$(pid)" ] || fail "Die neue Version startet nicht"
if adb logcat -d -b crash | grep -q "$PKG"; then
  adb logcat -d -b crash > "$OUT/update-crash.txt"
  fail "Die App ist abgestürzt (siehe update-crash.txt)"
fi
collect
echo "Update-Test bestanden: $OLD_NAME -> $NEW_NAME."
