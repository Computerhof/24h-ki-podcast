#!/usr/bin/env bash
# Prüft auf einem laufenden Emulator, ob die App ein Update im WLAN von selbst lädt: mit der signierten APK einer
# älteren Version, dem echten GitHub und der dort veröffentlichten neueren Version. Nichts wird in den Cache
# gelegt; suchen, laden, prüfen und melden muss die App selbst.
#
# Nachgestellt wird nur, wann sie zuletzt gesucht hat (Zeitpunkt in ihren Einstellungen): So liegt zwischen der
# letzten Suche und jetzt eine „gerade erschienene“ Version, ohne dass etwas veröffentlicht werden muss.
#
# Der Test bricht beim ersten Fehler nicht ab, sondern nennt am Ende alle. Braucht Internet und ein Abbild mit
# Root-Zugang (ohne Play Store).
#
# Aufruf: wlan-update-test.sh <alte.apk> <ausgabe-ordner> [teil …]
# Teile (unabhängig voneinander, ohne Angabe alle):
#   oeffnen      App beendet, letzte Suche vor 10 Minuten, im WLAN öffnen → geladen und gemeldet
#   zurueck      App läuft schon, im WLAN nur wieder nach vorn holen → geladen
#   hintergrund  App geschlossen, letzte Suche vor 12 Stunden (wie bei täglichem Hören), WLAN kommt → geladen
#   tag          dasselbe, letzte Suche vor 25 Stunden
#   ersetzt      Termine des Hintergrundlaufs überstehen, dass das System die App ersetzt (25 Stunden)
#   neustart     … und einen Neustart des Telefons, ohne die App zu öffnen (25 Stunden)
#   stopp        nach „Beenden erzwingen“ geschieht nichts (Regel von Android); Öffnen im WLAN lädt
#   mobil        nur Mobilfunk: gefunden, aber nicht geladen; sobald WLAN da ist, lädt sie von selbst
#   getaktet     WLAN gilt als getaktet: nicht geladen; danach ungetaktet → geladen
#   gebremst     Standby-Gruppe „restricted“ und Akkubetrieb: Öffnen im WLAN lädt trotzdem
set -euo pipefail

APK="$1"
OUT="$2"
shift 2
PARTS="${*:-oeffnen zurueck hintergrund tag ersetzt neustart stopp mobil getaktet gebremst}"
mkdir -p "$OUT"
RESULTS="$OUT/ergebnis.txt"
: > "$RESULTS"

AAPT2="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)aapt2"
PKG="$("$AAPT2" dump packagename "$APK")"
VERSION="$("$AAPT2" dump badging "$APK" | sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p")"
ACTIVITY="$PKG/io.github.computerhof.kipodcast.ui.MainActivity"
DATA="/data/user/0/$PKG"
# Zeigt diese Version unter „App-Update“, wann sie zuletzt gesucht hat und warum nichts geladen ist (ab 0.6.1)?
EXPLAINS=no
if "$AAPT2" dump strings "$APK" 2> /dev/null | grep -F "Update last checked" > /dev/null; then EXPLAINS=yes; fi
echo "Paket: $PKG, Version $VERSION, erklärt den Stand: $EXPLAINS"

record() { # ok|FEHLER|info, Text
  printf '%-7s %s\n' "$1" "$2" | tee -a "$RESULTS"
}

pid() { adb shell pidof "$PKG" | tr -d '\r' || true; }

root() {
  adb root > /dev/null
  sleep 2
  adb wait-for-device
}

# ---------- Netz ----------

# Standardnetz des Geräts: WIFI, CELLULAR oder „-“; nur, wenn das System es als funktionierend geprüft hat.
default_network() {
  adb shell dumpsys connectivity | tr -d '\r' | python3 -c '
import re, sys
text = sys.stdin.read()
active = re.search(r"Active default network: (\d+)", text)
if active:
    for line in text.splitlines():
        if re.search(r"NetworkAgentInfo\{\s*network\{" + active[1] + r"\}", line) and "VALIDATED" in line:
            print((re.findall(r"Transports: (\w+)", line) or ["?"])[0], "ungetaktet" if "NOT_METERED" in line else "getaktet")
            sys.exit(0)
print("-")
'
}

wait_for_network() { # Anfang der Auskunft, z. B. „WIFI ungetaktet“; Sekunden, danach nur 1 statt Fehler
  local limit=$((SECONDS + ${2:-60})) now=""
  while [ "$SECONDS" -lt "$limit" ]; do
    now="$(default_network)"
    case "$now" in "$1"*) echo "Netz: $now"; return 0 ;; esac
    sleep 1
  done
  [ -n "${2:-}" ] || record FEHLER "$PART: Netz „$1“ kommt nicht zustande (jetzt: $now)"
  return 1
}

net() { # keins | wlan | mobil
  case "$1" in
    keins) adb shell svc data disable; adb shell svc wifi disable; wait_for_network "-" ;;
    wlan) adb shell svc wifi enable; wait_for_network "WIFI" ;;
    mobil)
      adb shell svc data enable; adb shell svc wifi disable
      wait_for_network "CELLULAR" 30 && return 0
      # Das Mobilfunknetz des Emulators meldet sich manchmal nicht (Lauf 53228666362): Flugmodus an und aus.
      adb shell cmd connectivity airplane-mode enable; sleep 3
      adb shell cmd connectivity airplane-mode disable
      adb shell svc wifi disable
      wait_for_network "CELLULAR"
      ;;
  esac
}

# Nimmt api.github.com eine Verbindung vom Gerät an? Scheitert die Suche trotzdem, ist oft die Abfragegrenze
# erreicht (Zeile „GitHub-API“ am Anfang: 0 übrig; so im Lauf 53229850981). Dann den Job auf einem anderen Runner wiederholen.
github_from_device() {
  adb shell 'ping -c 1 -W 2 api.github.com 2>&1 | head -n 1; nc -w 5 api.github.com 443 < /dev/null > /dev/null 2>&1; echo "Verbindung auf Port 443: Ergebnis $? (0 = angenommen)"' |
    tr -d '\r' | tr '\n' ' '
}

# ---------- App ----------

# Frisch installiert, nie gestartet; die letzte Suche nach Updates liegt $1 Minuten zurück.
fresh() {
  adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
  adb uninstall "$PKG" > /dev/null 2>&1 || true
  adb install "$APK" > /dev/null
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
  adb shell cmd locale set-app-locales "$PKG" --user 0 --locales en
  adb shell am force-stop "$PKG"
  local owner context now
  owner="$(adb shell stat -c %u "$DATA" | tr -d '\r')"
  context="$(adb shell stat -c %C "$DATA/cache" | tr -d '\r')"
  now="$(adb shell date +%s | tr -d '\r')"
  printf "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <long name=\"lastCheckMs\" value=\"%s000\" />\n</map>\n" \
    "$((now - $1 * 60))" > "$OUT/seed.xml"
  adb push "$OUT/seed.xml" /data/local/tmp/update.xml > /dev/null
  adb shell "mkdir -p $DATA/shared_prefs && cp /data/local/tmp/update.xml $DATA/shared_prefs/update.xml \
    && chown -R $owner:$owner $DATA/shared_prefs && chmod 771 $DATA/shared_prefs \
    && chmod 660 $DATA/shared_prefs/update.xml && chcon -R $context $DATA/shared_prefs"
  adb shell am force-stop "$PKG"
  adb logcat -c
}

open_app() { adb shell am start -W -n "$ACTIVITY" | tr -d '\r' | sed -n 's/^LaunchState: /Start der App: /p'; }

# App verlassen und ihren Prozess beenden, wie das System es mit einer App im Hintergrund tut (Termine bleiben).
close_app() {
  adb shell input keyevent KEYCODE_HOME
  sleep 3
  for _ in 1 2 3 4 5; do
    adb shell am kill "$PKG"
    sleep 1
    [ -z "$(pid)" ] && return 0
  done
  echo "Der Prozess läuft weiter (PID $(pid))"
}

prefs() { adb shell "cat $DATA/shared_prefs/update.xml" 2> /dev/null | tr -d '\r'; }
ready_version() { prefs | sed -n 's/.*name="readyVersion">\([^<]*\)<.*/\1/p'; }
notified() {
  adb shell dumpsys notification --noredact | tr -d '\r' | grep -F "Update to $1 ready" > /dev/null
}

# Liegt binnen $1 Sekunden eine neue Version bereit – Datei vollständig im Cache und gemeldet?
expect_ready() { # Sekunden, Beschreibung
  local start=$SECONDS version=""
  while [ $((SECONDS - start)) -lt "$1" ]; do
    version="$(ready_version)"
    [ -n "$version" ] && break
    sleep 2
  done
  if [ -z "$version" ]; then
    record FEHLER "$PART: $2: nach $1 s nichts geladen"
    evidence
    return 0
  fi
  local took=$((SECONDS - start))
  adb shell "ls -l $DATA/cache/update/24h-ki-podcast-$version.apk" || record FEHLER "$PART: $2: Datei zu $version fehlt"
  for _ in 1 2 3 4 5; do notified "$version" && break; sleep 1; done
  if notified "$version"; then
    record ok "$PART: $2: $version nach rund $took s geladen, geprüft und gemeldet"
  else
    record FEHLER "$PART: $2: $version nach rund $took s geladen, aber keine Benachrichtigung"
  fi
}

# In $1 Sekunden darf nichts geladen werden.
expect_nothing() { # Sekunden, Beschreibung
  sleep "$1"
  local files
  files="$(adb shell "ls $DATA/cache/update 2>/dev/null" | tr -d '\r' || true)"
  if [ -z "$(ready_version)" ] && [ -z "$files" ]; then
    record ok "$PART: $2: nichts geladen"
  else
    record FEHLER "$PART: $2: trotzdem geladen ($(ready_version) $files)"
  fi
}

# Woran es lag: Prozess, Termine, Läufe des WorkManagers.
evidence() {
  echo "-- Prozess: $(pid), Netz: $(default_network), Uhr: $(adb shell date | tr -d '\r')"
  echo "-- api.github.com vom Gerät aus: $(github_from_device)"
  echo "-- Stand des Updaters:"; prefs | grep -v '^<?xml' || true
  echo "-- Letzte Folgen-Abfrage:"; adb shell "grep lastCheckMs $DATA/shared_prefs/settings.xml" 2> /dev/null || true
  echo "-- Läufe:"
  adb logcat -d | grep -E "WM-|KiPodcastUpdate" | grep -v -i "WM-Shell" | cut -c1-260 | tail -n 25 || true
  echo "-- Termine:"
  adb shell dumpsys jobscheduler "$PKG" | tr -d '\r' |
    grep -E "JOB .*$PKG|Required constraints|Satisfied constraints|Unsatisfied constraints|Standby bucket|Minimum latency" | head -n 20 || true
}

dump_ui() {
  for _ in 1 2 3; do
    if adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml"; then
      [ -s "$OUT/ui.xml" ] && return 0
    fi
    sleep 1
  done
  return 1
}

# ui center <text> | ui line <anfang>: Mitte des Elements bzw. sein ganzer Text.
ui() {
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    texts = [node.get("text") or "", node.get("content-desc") or ""]
    if sys.argv[2] == "center" and sys.argv[3] in texts:
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
    if sys.argv[2] == "line" and texts[0].startswith(sys.argv[3]):
        print(" ".join(texts[0].split()))
        break
PY
}

# Steht unter „App-Update“ der Grund $1? (Nur Versionen, die ihn nennen.)
expect_reason() {
  [ "$EXPLAINS" = yes ] || return 0
  local line="" point label
  open_app
  sleep 3
  dump_ui || true
  # Einstellungen → App-Update
  for label in "Settings" "App update"; do
    point="$(ui center "$label")"
    # shellcheck disable=SC2086
    [ -z "$point" ] || adb shell input tap $point
    sleep 2
    dump_ui || true
  done
  for _ in 1 2 3 4; do
    line="$(ui line "Update last checked")"
    [ -z "$line" ] || break
    adb shell input swipe 540 1700 540 900 300
    sleep 1
    dump_ui || true
  done
  adb exec-out screencap -p > "$OUT/$PART-grund.png" || true
  case "$line" in
    *"$1"*) record ok "$PART: Zeile unter „App-Update“: $line" ;;
    *) record FEHLER "$PART: unter „App-Update“ fehlt „$1“ (gelesen: ${line:-nichts})" ;;
  esac
}

# ---------- Teile ----------

run_part() {
  case "$PART" in
    oeffnen)
      net wlan; fresh 10; open_app
      expect_ready 60 "App im WLAN geöffnet, letzte Suche vor 10 min"
      ;;
    zurueck)
      net keins; fresh 20; open_app; sleep 5
      adb shell input keyevent KEYCODE_HOME; sleep 2
      net wlan; sleep 25
      [ -z "$(ready_version)" ] || record info "$PART: schon vor dem Zurückkehren geladen"
      [ -n "$(pid)" ] || record info "$PART: Prozess lief nicht mehr"
      open_app
      expect_ready 60 "Laufende App im WLAN wieder nach vorn geholt"
      ;;
    hintergrund|tag)
      local hours=12
      [ "$PART" = hintergrund ] || hours=25
      net keins; fresh $((hours * 60)); open_app; sleep 5; close_app
      net wlan
      expect_ready 100 "App geschlossen, letzte Suche vor $hours h, WLAN kommt"
      ;;
    ersetzt)
      net keins; fresh $((25 * 60)); open_app; sleep 5; close_app
      adb install -r "$APK" > /dev/null
      net wlan
      expect_ready 100 "App vom System ersetzt und nicht geöffnet, WLAN kommt"
      ;;
    neustart)
      net keins; fresh $((25 * 60)); open_app; sleep 5; close_app
      adb reboot
      sleep 10
      adb wait-for-device
      for _ in $(seq 1 60); do
        [ "$(timeout 10 adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ] && break
        sleep 2
      done
      sleep 15
      root
      net wlan
      expect_ready 180 "Telefon neu gestartet, App nicht geöffnet, WLAN kommt"
      ;;
    stopp)
      net keins; fresh $((25 * 60)); open_app; sleep 5
      adb shell am force-stop "$PKG"
      net wlan
      expect_nothing 30 "Nach „Beenden erzwingen“ (Android hält alle Termine an)"
      open_app
      expect_ready 60 "Danach im WLAN geöffnet"
      ;;
    mobil)
      net mobil || return 0
      fresh $((25 * 60)); open_app
      expect_nothing 45 "Nur Mobilfunk, App geöffnet"
      expect_reason "no Wi-Fi"
      close_app
      net wlan
      expect_ready 100 "App geschlossen, WLAN kommt"
      ;;
    getaktet)
      net wlan
      local ssid
      ssid="$(adb shell cmd netpolicy list wifi-networks | tr -d '\r' | head -n 1 | sed 's/;[^;]*$//')"
      echo "WLAN: $ssid"
      adb shell "cmd netpolicy set metered-network '$ssid' true"
      wait_for_network "WIFI getaktet" || true
      fresh $((25 * 60)); open_app
      expect_nothing 45 "WLAN gilt als getaktet, App geöffnet"
      expect_reason "metered"
      close_app
      adb shell "cmd netpolicy set metered-network '$ssid' false"
      wait_for_network "WIFI ungetaktet" || true
      expect_ready 100 "App geschlossen, WLAN nicht mehr getaktet"
      ;;
    gebremst)
      net keins; fresh $((25 * 60)); open_app; sleep 5; close_app
      adb shell dumpsys battery unplug
      adb shell am set-standby-bucket "$PKG" restricted
      net wlan
      sleep 45
      record info "$PART: Standby-Gruppe $(adb shell am get-standby-bucket "$PKG" | tr -d '\r'), Akkubetrieb, App geschlossen: $([ -n "$(ready_version)" ] && echo geladen || echo nichts geladen)"
      open_app
      expect_ready 60 "Gebremste App im WLAN geöffnet"
      adb shell dumpsys battery reset
      ;;
    *) record FEHLER "Unbekannter Teil: $PART"; return 1 ;;
  esac
}

root
# Ohne Konto erlaubt GitHub 60 Abfragen je Stunde und Adresse; die teilt sich der Runner womöglich mit anderen.
echo "GitHub-API: $(curl -fsS https://api.github.com/rate_limit | python3 -c 'import json,sys; r=json.load(sys.stdin)["resources"]["core"]; print(r["remaining"], "von", r["limit"], "Abfragen übrig")' || echo unbekannt)"
PART=vorab
net wlan || true
echo "api.github.com vom Gerät aus: $(github_from_device)"
for PART in $PARTS; do
  echo "::group::$PART"
  run_part || true
  adb logcat -d > "$OUT/$PART-logcat.txt" 2> /dev/null || true
  prefs > "$OUT/$PART-prefs.xml" || true
  adb logcat -d -b crash 2> /dev/null | grep -F "$PKG" > /dev/null && record FEHLER "$PART: Die App ist abgestürzt"
  echo "::endgroup::"
done

echo "== Ergebnis (Version $VERSION) =="
cat "$RESULTS"
if grep -q '^FEHLER' "$RESULTS"; then
  echo "::error::Automatisches Laden im WLAN: $(grep -c '^FEHLER' "$RESULTS") Prüfung(en) gescheitert"
  exit 1
fi
