#!/usr/bin/env bash
# Update-Test auf einem laufenden Emulator: installiert eine ältere signierte APK und aktualisiert sie
# über den Selbst-Updater der App auf eine neuere – so, wie es auf dem Telefon geschieht: Hinweis-Karte
# „Update bereit“, Tippen auf „Installieren“, einmalige Freigabe „Unbekannte Apps installieren“ in den
# Systemeinstellungen, danach muss die neue Version installiert sein.
#
# Übersprungen wird nur das Laden aus dem Netz: Die neue APK wird so in den Cache der App gelegt, als
# hätte der Updater sie selbst geladen und geprüft (geht nur auf einem Emulator mit Root-Zugang, also
# einem Abbild ohne Play Store). Der Weg ab „Installieren“ ist der echte.
#
# Welcher Updater geprüft wird, bestimmt die alte APK. Woran man ihn erkennt: Bis 0.2.0 bat die App um
# das Recht UPDATE_PACKAGES_WITHOUT_USER_ACTION (Update ohne Rückfrage des Systems), seit 0.2.1 nicht mehr.
#  - Updater bis 0.2.0: Es zählt nur, dass am Ende die neue Version installiert ist – mehr konnte er
#    nicht zeigen. Protokolliert wird, ob das System nachgefragt hat und wie oft getippt werden musste.
#  - Updater ab 0.2.1: zusätzlich muss jeder Ausgang zu sehen sein. Der Test beendet dazu den Prozess
#    der App, während die Freigabe erteilt wird (danach muss es von selbst weitergehen), lehnt die
#    Rückfrage des Systems einmal ab (die Karte muss STATUS_FAILURE_ABORTED nennen) und versucht es erneut.
# Ist die neue APK 0.2.1 oder neuer, muss sie nach dem Update „Update auf … installiert“ melden.
#
# Ab 0.5.3 öffnet der Updater die Systemeinstellung „Unbekannte Apps installieren“ direkt, ohne Erklär-Dialog
# davor (Erkennung: der Hinweis „Installing not allowed yet“ steckt in der APK). Für ihn prüft der Test
# zusätzlich: Zurück ohne Erlaubnis → Hinweis statt Stille; „Open setting“ führt wieder hin; und vor
# „Erneut versuchen“ wird die Erlaubnis entzogen (wie es manche Telefone von selbst tun) – dann muss sich die
# Einstellung wieder direkt öffnen und das Update danach ohne weiteres Tippen fortsetzen.
#
# Aufruf: update-test.sh <alte.apk> <neue.apk> <ausgabe-ordner> [kürzel für Bildschirmfotos und Logs]
set -euo pipefail

OLD="$1"
NEW="$2"
OUT="$3"
TAG="${4:-update}"
ACTIVITY="io.github.computerhof.kipodcast.ui.MainActivity"
mkdir -p "$OUT"

BUILD_TOOLS="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)"
AAPT2="${BUILD_TOOLS}aapt2"
APKSIGNER="${BUILD_TOOLS}apksigner"

# "versionCode versionName" einer APK.
version_of() {
  "$AAPT2" dump badging "$1" | sed -n "s/^package:.* versionCode='\([0-9]*\)' versionName='\([^']*\)'.*/\1 \2/p"
}

# Öffnet der Updater dieser APK die Systemeinstellung direkt und erklärt eine weiter fehlende Erlaubnis (ab 0.5.3)?
opens_settings_directly() {
  "$AAPT2" dump strings "$1" 2> /dev/null | grep -qF "Installing not allowed yet"
}

# SHA-256 des Signaturzertifikats einer APK (leer, wenn sie unsigniert ist). Je nach Version schreibt
# apksigner „Signer #1 certificate …“ oder „V2 Signer: certificate …“.
certificate_of() {
  "$APKSIGNER" verify --print-certs "$1" 2> /dev/null |
    sed -n 's/^.*certificate SHA-256 digest: //p' | sort -u | head -n 1
}

# Meldet der Updater dieser APK jeden Ausgang (ab 0.2.1)? Siehe oben, woran man das erkennt.
reports_outcome() {
  local permissions
  permissions="$("$AAPT2" dump permissions "$1")"
  case "$permissions" in
    *UPDATE_PACKAGES_WITHOUT_USER_ACTION*) return 1 ;;
  esac
  return 0
}

PKG="$("$AAPT2" dump packagename "$NEW")"
read -r OLD_CODE OLD_NAME <<< "$(version_of "$OLD")"
read -r NEW_CODE NEW_NAME <<< "$(version_of "$NEW")"
OLD_CERT="$(certificate_of "$OLD")"
NEW_CERT="$(certificate_of "$NEW")"
STEP=0

collect() {
  adb logcat -d > "$OUT/$TAG-logcat.txt" 2> /dev/null || true
  adb shell dumpsys package "$PKG" > "$OUT/$TAG-dumpsys-package.txt" 2> /dev/null || true
  adb shell "cat /data/user/0/$PKG/shared_prefs/update.xml" > "$OUT/$TAG-prefs.xml" 2> /dev/null || true
  echo "== Auszug aus dem Systemprotokoll (Installation) =="
  grep -E "KiPodcastUpdate|PackageInstallerSession|PackageManager: (Update package|Integrity|No required verifiers)|Background activity|ActivityTaskManager: START.*(packageinstaller|ManageAppExternalSources)|Killing .*${PKG}|Force stopping ${PKG}|Start proc .*${PKG}" \
    "$OUT/$TAG-logcat.txt" | cut -c1-400 | tail -n 120 || true
}

fail() {
  echo "::error::$TAG: $*"
  adb exec-out screencap -p > "$OUT/$TAG-99-fehler.png" 2> /dev/null || true
  collect
  exit 1
}

shot() {
  STEP=$((STEP + 1))
  local name
  name="$(printf '%s-%02d-%s' "$TAG" "$STEP" "$1")"
  adb exec-out screencap -p > "$OUT/$name.png" || true
  echo "Bildschirmfoto: $name.png"
}

# Schreibt die sichtbaren Elemente nach $OUT/$TAG-ui.xml (nur möglich, solange die Oberfläche ruht).
dump_ui() {
  for _ in 1 2 3; do
    if adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb exec-out cat /sdcard/ui.xml > "$OUT/$TAG-ui.xml"; then
      [ -s "$OUT/$TAG-ui.xml" ] && return 0
    fi
    sleep 2
  done
  return 1
}

# Auskunft über das zuletzt ausgelesene Bild:
#   ui center <text>  Mitte des ersten Elements mit genau diesem Text oder dieser Beschreibung ("x y")
#   ui system <text>  dasselbe nur für Elemente des Paket-Installers und ohne Rücksicht auf Groß- und
#                     Kleinschreibung (dessen Knöpfe heißen je nach Android-Stand „Cancel“ oder „CANCEL“)
#   ui front          Paket, dem die meisten sichtbaren Elemente gehören
#   ui texts          alle sichtbaren Texte, durch " | " getrennt
ui() {
  python3 - "$OUT/$TAG-ui.xml" "$@" <<'PY'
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
elif command == "system":
    wanted = sys.argv[3].casefold()
    for node in nodes:
        if "packageinstaller" not in (node.get("package") or ""):
            continue
        if wanted in ((node.get("text") or "").casefold(), (node.get("content-desc") or "").casefold()):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
elif command == "front":
    packages = collections.Counter(node.get("package") for node in nodes if node.get("package"))
    print(packages.most_common(1)[0][0] if packages else "")
elif command == "texts":
    texts = (node.get("text") or node.get("content-desc") for node in nodes)
    print(" | ".join(" ".join(t.split()) for t in texts if t))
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

# Tippt in der Rückfrage des Systems auf den ersten der genannten Knöpfe. Gibt 1 zurück, wenn keiner da ist.
tap_system() {
  local label point
  for label in "$@"; do
    point="$(ui system "$label")"
    if [ -n "$point" ]; then
      echo "Tippe in der Rückfrage des Systems auf „$label“"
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

# Wartet bis zu $1 Sekunden auf die Rückfrage des Systems („Möchtest du diese App aktualisieren?“).
wait_for_system_prompt() {
  local limit=$((SECONDS + $1))
  while [ "$SECONDS" -lt "$limit" ]; do
    if dump_ui; then
      case "$(ui front)" in
        *packageinstaller*) return 0 ;;
      esac
    fi
    sleep 2
  done
  return 1
}

installed_version() {
  adb shell dumpsys package "$PKG" | sed -n 's/^ *versionName=//p' | head -n 1 | tr -d '\r'
}

# Wartet bis zu $1 Sekunden, bis die neue Version installiert ist.
wait_for_new_version() {
  local limit=$((SECONDS + $1))
  while [ "$SECONDS" -lt "$limit" ]; do
    [ "$(installed_version)" = "$NEW_NAME" ] && return 0
    sleep 2
  done
  return 1
}

pid() {
  adb shell pidof "$PKG" | tr -d '\r' || true
}

# Was gerade zu sehen ist, für Fehlermeldungen.
visible() {
  if dump_ui; then ui texts | cut -c1-600; else echo "(Oberfläche lässt sich nicht auslesen)"; fi
}

echo "Paket: $PKG"
echo "Alt: Version $OLD_NAME (versionCode $OLD_CODE), Zertifikat $OLD_CERT"
echo "Neu: Version $NEW_NAME (versionCode $NEW_CODE), Zertifikat $NEW_CERT"
[ "$("$AAPT2" dump packagename "$OLD")" = "$PKG" ] || fail "Die beiden APKs haben verschiedene Paketkennungen"
[ -n "$OLD_CERT" ] && [ "$OLD_CERT" = "$NEW_CERT" ] ||
  fail "Die beiden APKs sind mit verschiedenen Schlüsseln signiert – so kann kein Update gelingen"
[ "$NEW_CODE" -gt "$OLD_CODE" ] ||
  fail "versionCode der neuen APK ($NEW_CODE) ist nicht höher als der der alten ($OLD_CODE)"
if reports_outcome "$OLD"; then OLD_REPORTS=yes; else OLD_REPORTS=no; fi
if reports_outcome "$NEW"; then NEW_REPORTS=yes; else NEW_REPORTS=no; fi
echo "Updater der alten Version meldet jeden Ausgang: $OLD_REPORTS; die neue Version meldet das gelungene Update: $NEW_REPORTS"
if opens_settings_directly "$OLD"; then OLD_DIRECT=yes; else OLD_DIRECT=no; fi
echo "Updater der alten Version öffnet die Systemeinstellung direkt: $OLD_DIRECT"

echo "== Alte Version installieren =="
adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
adb uninstall "$PKG" > /dev/null 2>&1 || true
adb install "$OLD"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
# Der Test sucht englische Beschriftungen. Ab 0.3.0 spricht die App ohne eigene Wahl Deutsch; die Wahl
# „Englisch“ steht deshalb vorab im System und bleibt über das Update erhalten.
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales en
# Die Freigabe „Unbekannte Apps installieren“ beginnt jedes Mal beim Auslieferungszustand (nicht erteilt).
adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES default

echo "== Neue Version so bereitlegen, als hätte der Updater sie geladen und geprüft =="
adb root > /dev/null
adb wait-for-device
sleep 3
DATA="/data/user/0/$PKG"
OWNER="$(adb shell stat -c %u "$DATA" | tr -d '\r')"
CONTEXT="$(adb shell stat -c %C "$DATA/cache" | tr -d '\r')"
[ -n "$OWNER" ] && [ -n "$CONTEXT" ] || fail "Datenordner der App nicht gefunden (kein Root-Zugang?)"
NOW_MS="$(adb shell date +%s | tr -d '\r')000"
cat > "$OUT/$TAG-seed.xml" <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="readyVersion">$NEW_NAME</string>
    <string name="readyNotes">- Update-Test</string>
    <string name="readySha256">$(sha256sum "$NEW" | cut -d' ' -f1)</string>
    <long name="lastCheckMs" value="$NOW_MS" />
</map>
XML
adb push "$NEW" /data/local/tmp/update.apk > /dev/null
adb push "$OUT/$TAG-seed.xml" /data/local/tmp/update.xml > /dev/null
# Das System kann die frisch installierte App schon von sich aus gestartet haben – etwa, weil ihre Kachel
# in den Schnelleinstellungen liegt. Ein solcher Prozess sucht selbst nach Updates und würde den hier
# hingelegten Stand nie lesen. Deshalb: beenden, Stand hinlegen, und vor dem Start noch einmal beenden.
adb shell am force-stop "$PKG"
adb shell "mkdir -p $DATA/cache/update $DATA/shared_prefs \
  && cp /data/local/tmp/update.apk $DATA/cache/update/24h-ki-podcast-$NEW_NAME.apk \
  && cp /data/local/tmp/update.xml $DATA/shared_prefs/update.xml \
  && chown -R $OWNER:$OWNER $DATA/cache/update $DATA/shared_prefs \
  && chmod 771 $DATA/shared_prefs && chmod 660 $DATA/shared_prefs/update.xml \
  && chcon -R $CONTEXT $DATA/cache/update $DATA/shared_prefs \
  && rm /data/local/tmp/update.apk /data/local/tmp/update.xml"

echo "== App starten: Die Karte „Update bereit“ muss erscheinen =="
adb shell am force-stop "$PKG"
adb logcat -c
adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
READY="Update to $NEW_NAME ready – install?"
wait_for 60 "$READY" || fail "Die Karte „$READY“ erscheint nicht (sichtbar: $(visible))"
shot "update-bereit"
PID_START="$(pid)"

echo "== „Installieren“ und Erlaubnis „Unbekannte Apps installieren“ =="
tap_any "Install" || fail "Knopf „Install“ nicht gefunden"
if [ "$OLD_DIRECT" = yes ]; then
  wait_for 20 "Allow from this source" ||
    fail "Nach „Install“ öffnet sich die Systemeinstellung nicht direkt (sichtbar: $(visible))"
  shot "einstellung-direkt"
  echo "== Zurück ohne Erlaubnis: Die App muss das sagen =="
  adb shell input keyevent KEYCODE_BACK
  wait_for 20 "Installing not allowed yet" ||
    fail "Zurück ohne Erlaubnis erscheint kein Hinweis (sichtbar: $(visible))"
  shot "erlaubnis-fehlt"
  [ "$(installed_version)" = "$OLD_NAME" ] || fail "Ohne Erlaubnis ist nicht mehr Version $OLD_NAME installiert"
  tap_any "Open setting" || fail "Knopf „Open setting“ im Hinweis nicht gefunden"
else
  wait_for 15 "Open setting" || fail "Die Erklärung zur Freigabe erscheint nicht (sichtbar: $(visible))"
  shot "freigabe-erklaerung"
  tap_any "Open setting"
fi
wait_for 20 "Allow from this source" ||
  fail "Die Systemeinstellung „Unbekannte Apps installieren“ öffnet sich nicht (sichtbar: $(visible))"
tap_any "Allow from this source"
sleep 3
shot "freigabe-erteilt"
if [ "$OLD_REPORTS" = yes ]; then
  # Manche Geräte beenden die App, sobald die Freigabe umgeschaltet wird. Das stellt der Test nach.
  adb shell "kill -9 $PID_START" || true
  sleep 1
  [ "$(pid)" != "$PID_START" ] || fail "Der Prozess der App ließ sich nicht beenden"
  echo "Prozess der App beendet (PID $PID_START), während die Systemeinstellung offen ist."
fi
adb shell input keyevent KEYCODE_BACK

if [ "$OLD_REPORTS" = yes ]; then
  echo "== Nach der Freigabe geht es von selbst weiter: Rückfrage des Systems =="
  wait_for_system_prompt 40 ||
    fail "Nach der Freigabe erscheint die Rückfrage des Systems nicht von selbst (sichtbar: $(visible))"
  echo "Rückfrage des Systems: $(ui texts)"
  shot "rueckfrage-system"

  echo "== Rückfrage ablehnen: Der Ausgang muss mit Status zu sehen sein =="
  tap_system "Cancel" || fail "Knopf „Cancel“ in der Rückfrage nicht gefunden (sichtbar: $(ui texts))"
  FAILED="Update to $NEW_NAME not installed"
  wait_for 30 "$FAILED" || fail "Nach dem Ablehnen erscheint keine Karte „$FAILED“ (sichtbar: $(visible))"
  TEXTS="$(ui texts)"
  echo "Sichtbar: $TEXTS" | cut -c1-900
  shot "abgelehnt"
  case "$TEXTS" in
    *"STATUS_FAILURE_ABORTED (3)"*) ;;
    *) fail "Die Karte nennt den Status des Systems nicht (erwartet: STATUS_FAILURE_ABORTED (3))" ;;
  esac
  [ "$(installed_version)" = "$OLD_NAME" ] || fail "Nach dem Ablehnen ist nicht mehr Version $OLD_NAME installiert"

  if [ "$OLD_DIRECT" = yes ]; then
    echo "== Erlaubnis vor dem zweiten Versuch entzogen: Die Einstellung muss sich wieder direkt öffnen =="
    adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES default
    sleep 2
    # Das System kann die App beim Entziehen beenden; dann zeigt sie die Karte nach dem Start wieder.
    adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
    wait_for 30 "Try again" || fail "Knopf „Try again“ nach dem Entziehen nicht gefunden (sichtbar: $(visible))"
    tap_any "Try again"
    wait_for 20 "Allow from this source" ||
      fail "Beim zweiten Versuch ohne Erlaubnis öffnet sich die Systemeinstellung nicht direkt (sichtbar: $(visible))"
    shot "einstellung-erneut"
    tap_any "Allow from this source"
    sleep 3
    adb shell input keyevent KEYCODE_BACK
  else
    echo "== Erneut versuchen und bestätigen =="
    tap_any "Try again" || fail "Knopf „Try again“ nicht gefunden"
  fi
  wait_for_system_prompt 40 ||
    fail "Beim zweiten Versuch erscheint die Rückfrage des Systems nicht (sichtbar: $(visible))"
  echo "Rückfrage des Systems: $(ui texts)"
  tap_system "Update" "Install" || fail "Knopf „Update“ in der Rückfrage nicht gefunden (sichtbar: $(ui texts))"
  wait_for_new_version 120 ||
    fail "Nach der Bestätigung ist die App nicht aktualisiert: installiert ist $(installed_version) (sichtbar: $(visible))"
else
  echo "== Auf das Ergebnis warten (Updater bis 0.2.0: ohne Rückfrage oder mit) =="
  SYSTEM_ASKED=no
  TAPS=1
  LIMIT=$((SECONDS + 150))
  LAST_TAP=$SECONDS
  while [ "$(installed_version)" != "$NEW_NAME" ] && [ "$SECONDS" -lt "$LIMIT" ]; do
    if dump_ui; then
      case "$(ui front)" in
        *packageinstaller*)
          echo "Rückfrage des Systems: $(ui texts)"
          shot "rueckfrage-system"
          SYSTEM_ASKED=yes
          tap_system "Update" "Install" "Continue" "OK" || true
          LAST_TAP=$SECONDS
          ;;
        "$PKG")
          # Steht die Karte nach 20 Sekunden noch unverändert da, ist nichts passiert: noch einmal tippen.
          if [ $((SECONDS - LAST_TAP)) -ge 20 ] && [ "$TAPS" -lt 3 ] && [ -n "$(ui center "Install")" ]; then
            echo "::warning::$TAG: Nach „Installieren“ ist nichts passiert (sichtbar: $(ui texts | cut -c1-300)). Tippe noch einmal."
            shot "nichts-passiert"
            tap_any "Install"
            TAPS=$((TAPS + 1))
            LAST_TAP=$SECONDS
          fi
          ;;
      esac
    fi
    sleep 3
  done
  [ "$(installed_version)" = "$NEW_NAME" ] ||
    fail "Die App ist nach 150 Sekunden nicht aktualisiert: installiert ist $(installed_version) (sichtbar: $(visible))"
  echo "Ablauf mit dem Updater von $OLD_NAME: Rückfrage des Systems: $SYSTEM_ASKED, Tipper auf „Installieren“: $TAPS"
fi
echo "Installiert ist jetzt Version $(installed_version)."

echo "== Neue Version starten =="
sleep 4
adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
if [ "$NEW_REPORTS" = yes ]; then
  INSTALLED="Update to $NEW_NAME installed"
  wait_for 30 "$INSTALLED" || fail "Die neue Version meldet das gelungene Update nicht (sichtbar: $(visible))"
  shot "update-installiert"
  tap_any "OK" || fail "Knopf „OK“ auf der Karte nicht gefunden"
  sleep 2
  dump_ui || fail "Die Oberfläche lässt sich nach „OK“ nicht auslesen"
  [ -z "$(ui center "$INSTALLED")" ] || fail "Die Karte „$INSTALLED“ lässt sich nicht schließen"
else
  sleep 8
fi
echo "Sichtbar: $(visible)" | cut -c1-400
shot "nach-dem-update"
[ -n "$(pid)" ] || fail "Die neue Version startet nicht"
adb logcat -d -b crash > "$OUT/$TAG-crash.txt" 2> /dev/null || true
if grep -q "$PKG" "$OUT/$TAG-crash.txt"; then
  fail "Die App ist abgestürzt (siehe $TAG-crash.txt)"
fi
collect
if [ "$OLD_REPORTS" = yes ]; then
  grep -q "KiPodcastUpdate.*STATUS_FAILURE_ABORTED (3)" "$OUT/$TAG-logcat.txt" ||
    fail "Im Systemprotokoll fehlt die Meldung des Updaters zum abgelehnten Versuch"
fi
if [ "$OLD_DIRECT" = yes ]; then
  grep -q "KiPodcastUpdate.*Erlaubnis: Zurück aus der Systemeinstellung" "$OUT/$TAG-logcat.txt" ||
    fail "Im Systemprotokoll fehlt die Meldung des Updaters zur weiter fehlenden Erlaubnis"
fi
echo "Update-Test bestanden: $OLD_NAME -> $NEW_NAME."
