#!/usr/bin/env bash
# Test der Einstellungen auf einem laufenden Emulator, in der Fenstergröße des Galaxy Z Flip 6 (innen
# 1080 × 2640 Pixel, außen 374 × 360 dp) und mit deutscher Oberfläche:
#  1. Alte Version installieren, Einstellungen fotografieren, fünf Schalter und die Zahl der Downloads verstellen („Automatisch laden“ und Sprache bleiben).
#  2. Neue Version darüber installieren: Jeder gespeicherte Wert muss gleich bleiben und auf seiner Seite stehen.
#  3. Navigation: jede Seite öffnen; „Zurück“ (Taste, Geste, Pfeil) führt zur Übersicht, von dort zum Player;
#     erneutes Antippen von „Einstellungen“ zur Übersicht; die offene Seite übersteht Bereichswechsel,
#     Zuklappen und das Beenden des Prozesses.
#  4. Sprungziele: Hinweis „Update bereit“, „Installieren“ von der Karte, von der Seite „App-Update“ und aus der
#     Benachrichtigung führen zur Systemeinstellung und danach zurück auf dieselbe Seite. Das bereitliegende
#     Update ist nachgestellt (Root-Zugang nötig, also ein Abbild ohne Play Store) und wird nie installiert.
#  5. Bildschirmfotos: hell, dunkel, große Schrift, Außendisplay, Flex-Modus, quer.
# Auf jeder Seite muss alles Antippbare einen Namen für den Screenreader haben.
#
# Der Teil „samsung“ prüft stattdessen nur die Führung zum Auto Blocker von der Seite „App-Update“ aus; der Emulator
# gibt sich dafür als Samsung-Gerät aus (ci/fake-samsung.sh).
#
# Aufruf: settings-test.sh <alte.apk> <neue.apk> <ausgabe-ordner> [alles|samsung]
set -euo pipefail

OLD="$1"
NEW="$2"
OUT="$3"
PART="${4:-alles}"
ACTIVITY="io.github.computerhof.kipodcast.ui.MainActivity"
mkdir -p "$OUT"

AAPT2="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)aapt2"
PKG="$("$AAPT2" dump packagename "$NEW")"
NEW_NAME="$("$AAPT2" dump badging "$NEW" | sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p")"
DATA="/data/user/0/$PKG"
PAGES=("Downloads" "Neue Folgen" "Wiedergabe & Android Auto" "Themenwünsche" "Darstellung, Sprache, Widget" "App-Update" "Über die App")
NAMES=(downloads neue-folgen wiedergabe-auto themenwuensche darstellung app-update ueber-die-app)

fail() {
  echo "::error::$*"
  dump_ui && echo "Sichtbar: $(ui texts)"
  adb exec-out screencap -p > "$OUT/99-fehler.png" 2> /dev/null || true
  adb logcat -d > "$OUT/logcat.txt" 2> /dev/null || true
  exit 1
}

shot() {
  adb exec-out screencap -p > "$OUT/$1.png"
  echo "Bildschirmfoto: $1.png"
}

dump_ui() {
  for _ in 1 2 3 4 5; do
    if adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml"; then
      [ -s "$OUT/ui.xml" ] && return 0
    fi
    sleep 1
  done
  return 1
}

# Auskunft über das zuletzt ausgelesene Bild:
#   ui center <text>   Mitte des ersten Elements mit genau diesem Text oder dieser Beschreibung ("x y")
#   ui last <text>     dasselbe für das letzte solche Element
#   ui state <text>    "true"/"false": Ist der Schalter, zu dem dieser Text gehört, an bzw. die Auswahl gewählt?
#   ui contains <text> erster Text, der das enthält
#   ui texts           alle sichtbaren Texte
#   ui audit <paket>   Antippbares der App ohne Text und Beschreibung (leer = in Ordnung)
ui() {
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
nodes = list(root.iter("node"))
parents = {child: parent for parent in root.iter() for child in parent}
command, arg = sys.argv[2], (sys.argv[3] if len(sys.argv) > 3 else "")
named = lambda node: node.get("text") or node.get("content-desc") or ""
matches = [node for node in nodes if arg and arg in (node.get("text"), node.get("content-desc"))]
if command in ("center", "last") and matches:
    node = matches[0 if command == "center" else -1]
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
    print((x1 + x2) // 2, (y1 + y2) // 2)
elif command == "state":
    for node in matches:
        while node is not None and node.tag == "node":
            if node.get("checkable") == "true":
                print(node.get("checked")); sys.exit()
            if node.get("clickable") == "true":
                print(node.get("selected")); sys.exit()
            node = parents.get(node)
elif command == "contains":
    print(next((named(node) for node in nodes if arg in named(node)), ""))
elif command == "texts":
    print(" | ".join(" ".join(named(node).split()) for node in nodes if named(node))[:1500])
elif command == "audit":
    for node in nodes:
        if node.get("package") == arg and node.get("clickable") == "true" and not any(named(n) for n in node.iter("node")):
            print(node.get("class"), node.get("bounds"))
PY
}

# Paket, dem die meisten sichtbaren Elemente gehören.
front() { grep -o 'package="[^"]*"' "$OUT/ui.xml" | sort | uniq -c | sort -rn | sed -n '1s/.*"\(.*\)"/\1/p'; }

no_crash() {
  if adb logcat -d -b crash | grep -q "$PKG"; then
    adb logcat -d -b crash > "$OUT/crash.txt"
    fail "Die App ist abgestürzt (siehe crash.txt)"
  fi
}

has() { dump_ui && [ -n "$(ui center "$1")" ]; }

wait_for() {
  for _ in $(seq 1 "$2"); do
    if has "$1"; then return 0; fi
    sleep 1
  done
  return 1
}

swipe_up() {
  local size width height
  size="$(adb shell wm size | tail -n 1 | grep -o '[0-9]*x[0-9]*')"
  width="${size%x*}"; height="${size#*x}"
  # Langsam und mit Halt am Ende: So schiebt die Liste genau so weit wie der Finger.
  adb shell input swipe $((width / 2)) $((height * 55 / 100)) $((width / 2)) $((height * 25 / 100)) 800
  sleep 1
}

# Schiebt die Seite, bis $1 sichtbar ist.
scroll_to() {
  for _ in $(seq 1 14); do
    if has "$1"; then return 0; fi
    swipe_up
  done
  return 1
}

tap() {
  scroll_to "$1" || fail "Element „$1“ nicht gefunden"
  # shellcheck disable=SC2046
  adb shell input tap $(ui "${2:-center}" "$1")
  sleep 2
}

key() { adb shell input keyevent "$1"; sleep 2; }

launch() {
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/$ACTIVITY" > /dev/null
  sleep 3
}

resize() {
  adb shell wm size "$1"
  adb shell wm density "$2"
  sleep 5
}

font() { adb shell settings put system font_scale "$1"; sleep 4; }
night() { adb shell cmd uimode night "$1" > /dev/null; sleep 4; }

# Ein gespeicherter Wert aus settings.xml, wie ihn die App auf dem Gerät abgelegt hat.
pref() {
  adb exec-out cat "$DATA/shared_prefs/settings.xml" | python3 -c '
import sys
import xml.etree.ElementTree as ET
for node in ET.fromstring(sys.stdin.buffer.read()):
    if node.get("name") == sys.argv[1]:
        print(node.get("value"))' "$1"
}
KEYS=(autoDownload wifiOnly keepCount notifyNewEpisodes autoNext dynamicColors autoUpdate speed)
prefs() { for name in "${KEYS[@]}"; do echo "$name=$(pref "$name")"; done; }

# Übersicht: mindestens zwei der Gruppen im Bild (auf dem Außendisplay nicht alle), kein Pfeil „Zurück“.
expect_home() {
  dump_ui || fail "Oberfläche lässt sich nicht auslesen"
  local page found=0
  for page in "${PAGES[@]}"; do [ -z "$(ui center "$page")" ] || found=$((found + 1)); done
  [ "$found" -ge 2 ] && [ -z "$(ui center "Zurück")" ] || fail "$1: Das ist nicht die Übersicht der Einstellungen"
}
# Unterseite $1: Pfeil „Zurück“ und Titel.
expect_page() {
  has "Zurück" && [ -n "$(ui center "$1")" ] || fail "$2: Die Seite „$1“ ist nicht offen"
}
expect_state() {
  scroll_to "$1" || fail "„$1“ nicht gefunden"
  local state
  state="$(ui state "$1")"
  echo "$1: $state"
  [ "$state" = "$2" ] || fail "„$1“ steht auf „$state“ statt „$2“"
}
audit() {
  dump_ui || fail "Oberfläche lässt sich nicht auslesen"
  local unnamed
  unnamed="$(ui audit "$PKG")"
  [ -z "$unnamed" ] || fail "$1: Antippbares ohne Namen für den Screenreader: $unnamed"
}

# Legt ein bereitliegendes Update auf 99.0.0 hin und startet die App: Der Hinweis „Update bereit“ muss erscheinen.
seed_update() {
  adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES default
  adb shell am force-stop "$PKG"
  OWNER="$(adb shell stat -c %u "$DATA" | tr -d '\r')"
  CONTEXT="$(adb shell stat -c %C "$DATA/cache" | tr -d '\r')"
  cat > "$OUT/seed.xml" <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="readyVersion">99.0.0</string>
    <string name="readyNotes">- Nachgestelltes Update</string>
    <string name="readySha256">0</string>
    <long name="lastCheckMs" value="$(adb shell date +%s | tr -d '\r')000" />
</map>
XML
  adb push "$OUT/seed.xml" /data/local/tmp/update.xml > /dev/null
  adb shell "mkdir -p $DATA/cache/update && echo test > $DATA/cache/update/24h-ki-podcast-99.0.0.apk \
    && cp /data/local/tmp/update.xml $DATA/shared_prefs/update.xml \
    && chown -R $OWNER:$OWNER $DATA/cache/update $DATA/shared_prefs/update.xml \
    && chmod 660 $DATA/shared_prefs/update.xml && chcon -R $CONTEXT $DATA/cache/update $DATA/shared_prefs"
  launch
  wait_for "Update auf 99.0.0 bereit – installieren?" 20 || fail "Der Hinweis „Update bereit“ erscheint nicht"
}

cleanup() {
  adb shell wm size reset > /dev/null 2>&1 || true
  adb shell wm density reset > /dev/null 2>&1 || true
  adb shell settings put system font_scale 1.0 > /dev/null 2>&1 || true
  adb shell settings delete global display_features > /dev/null 2>&1 || true
}
trap cleanup EXIT

adb root > /dev/null; adb wait-for-device; sleep 3
resize 1080x2640 450

if [ "$PART" = samsung ]; then
  echo "== Samsung: Führung zum Auto Blocker von der Seite „App-Update“ aus =="
  adb install "$NEW"
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
  night yes
  launch
  wait_for "Einstellungen" 30 || fail "Die App startet nicht"
  seed_update
  tap "Einstellungen"; tap "App-Update"; expect_page "App-Update" "Antippen"
  scroll_to "Im Browser laden" || fail "Das Ende der Seite „App-Update“ ist nicht erreichbar"
  [ -n "$(ui contains "Samsung Auto Blocker – Weg dorthin: Sicherheit und Datenschutz")" ] ||
    fail "Auf der Seite „App-Update“ fehlt die Zeile zum Auto Blocker"
  audit "App-Update (Samsung)"
  shot "nachher-samsung-app-update"
  tap "Installieren" last
  wait_for "Samsung Auto Blocker ausschalten" 15 || fail "Die Anleitung zum Auto Blocker erscheint nicht"
  shot "nachher-samsung-anleitung"
  tap "Zu Sicherheit und Datenschutz"
  dump_ui; [ "$(front)" != "$PKG" ] || fail "Der Knopf öffnet die Systemeinstellungen nicht"
  shot "nachher-samsung-sicherheit"
  key KEYCODE_BACK
  wait_for "Allow from this source" 15 || fail "Nach der Rückkehr öffnet sich „Unbekannte Apps installieren“ nicht"
  key KEYCODE_BACK
  wait_for "Installieren noch nicht erlaubt" 15 || fail "Der Hinweis auf die fehlende Erlaubnis erscheint nicht"
  shot "nachher-samsung-erlaubnis-fehlt"
  tap "Auto Blocker"
  wait_for "Samsung Auto Blocker ausschalten" 15 || fail "„Auto Blocker“ im Hinweis führt nicht zur Anleitung"
  tap "Abbrechen"
  expect_page "App-Update" "Nach der Führung zum Auto Blocker"
  resize 748x870 320
  tap "Installieren" last
  wait_for "Samsung Auto Blocker ausschalten" 15 || fail "Die Anleitung erscheint auf dem Außendisplay nicht"
  shot "nachher-samsung-aussendisplay-anleitung"
  tap "Abbrechen"
  expect_page "App-Update" "Außendisplay, nach der Anleitung"
  no_crash
  adb logcat -d > "$OUT/logcat.txt"
  echo "Test der Einstellungen (Samsung) bestanden."
  exit 0
fi

echo "== 1. Alte Version =="
adb install "$OLD"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
night yes
launch
wait_for "Einstellungen" 30 || fail "Die alte Version startet nicht"
wait_for "Abspielen" 60 || fail "Folgenliste nicht geladen"
# Einstellungen der alten Version von oben bis unten fotografieren: schieben, bis sich nichts mehr bewegt.
photograph_all() {
  adb shell am force-stop "$PKG"; launch; tap "Einstellungen"
  local number=0 previous="" current
  while [ "$number" -lt 20 ]; do
    dump_ui || fail "Oberfläche lässt sich nicht auslesen"
    current="$(ui texts)"
    [ "$current" != "$previous" ] || break
    previous="$current"
    number=$((number + 1))
    shot "$(printf '%s-%02d' "$1" "$number")"
    swipe_up; swipe_up
  done
  echo "$1: $number Bilder bis zum Ende der Seite"
}
photograph_all vorher-dunkel
night no; photograph_all vorher-hell
night yes; font 1.5; photograph_all vorher-grosse-schrift
font 1.0

echo "== Einstellungen verstellen =="
adb shell am force-stop "$PKG"; launch
tap "Einstellungen"
# Bis 0.5.x stehen alle Einstellungen auf einer Seite, ab 0.6.0 je Gruppe auf einer Unterseite. Die Ausgangsversion
# ist die neueste veröffentlichte unter der neuen, also kommt je nach Stand die eine oder die andere Gliederung.
if has "Nur im WLAN laden"; then
  tap "Nur im WLAN laden"
  tap "14"
  tap "Neue Folge melden"
  tap "Danach: nächste ungehörte"
  tap "Farben des Geräts"
  tap "Updates automatisch im WLAN laden"
else
  echo "Ausgangsversion mit Unterseiten"
  tap "Downloads"; tap "Nur im WLAN laden"; tap "14"; tap "Zurück"
  tap "Neue Folgen"; tap "Neue Folge melden"; tap "Zurück"
  tap "Wiedergabe & Android Auto"; tap "Danach: nächste ungehörte"; tap "Zurück"
  tap "Darstellung, Sprache, Widget"; tap "Farben des Geräts"; tap "Zurück"
  tap "App-Update"; tap "Updates automatisch im WLAN laden"; tap "Zurück"
fi
sleep 2
prefs | tee "$OUT/werte-vorher.txt"
for expected in autoDownload=true wifiOnly=false keepCount=14 notifyNewEpisodes=false autoNext=true dynamicColors=false autoUpdate=false; do
  grep -qx "$expected" "$OUT/werte-vorher.txt" || fail "Vorbereitung: $expected erwartet"
done

echo "== 2. Update auf $NEW_NAME: gespeicherte Werte bleiben =="
adb install -r "$NEW"
launch
wait_for "Einstellungen" 30 || fail "Die neue Version startet nicht"
prefs | tee "$OUT/werte-nachher.txt"
diff "$OUT/werte-vorher.txt" "$OUT/werte-nachher.txt" || fail "Gespeicherte Werte haben sich durch das Update geändert"
tap "Einstellungen"
expect_home "Nach dem Update"
echo "Übersicht: $(ui texts)"
for value in "Automatisch, auch mobil" "Meldung aus" "Danach: nächste ungehörte" "Farben der Podcast-Seite · Deutsch" "Version $NEW_NAME"; do
  [ -n "$(ui contains "$value")" ] || fail "Die Übersicht nennt „$value“ nicht"
done
shot "nachher-werte-uebernommen"
# Jeder Wert steht auf seiner Seite; zurückgestellt wird er gleich dort – so sind auch die Schalter geprüft.
tap "Downloads"
expect_state "Neue Folgen automatisch laden" true
expect_state "Nur im WLAN laden" false
expect_state "14" true
tap "Nur im WLAN laden"; expect_state "Nur im WLAN laden" true
tap "7";                 expect_state "7" true
tap "Zurück"
tap "Neue Folgen"
expect_state "Neue Folge melden" false
tap "Neue Folge melden"; expect_state "Neue Folge melden" true
tap "Zurück"
tap "Wiedergabe & Android Auto"
expect_state "Danach: nächste ungehörte" true
tap "Danach: nächste ungehörte"; expect_state "Danach: nächste ungehörte" false
tap "Zurück"
tap "Darstellung, Sprache, Widget"
expect_state "Farben des Geräts" false
expect_state "Deutsch" true
tap "Farben des Geräts"; expect_state "Farben des Geräts" true
tap "English"
wait_for "Appearance, language, widget" 10 || fail "Nach dem Wechsel auf Englisch ist die Seite nicht mehr offen"
tap "Deutsch"
wait_for "Darstellung, Sprache, Widget" 10 || fail "Zurück auf Deutsch klappt nicht"
tap "Zurück"
tap "App-Update"
expect_state "Updates automatisch im WLAN laden" false
tap "Updates automatisch im WLAN laden"; expect_state "Updates automatisch im WLAN laden" true
tap "Zurück"
prefs | tee "$OUT/werte-zurueckgestellt.txt"
for expected in autoDownload=true wifiOnly=true keepCount=7 notifyNewEpisodes=true autoNext=false dynamicColors=true autoUpdate=true; do
  grep -qx "$expected" "$OUT/werte-zurueckgestellt.txt" || fail "Nach dem Umstellen auf den neuen Seiten: $expected erwartet"
done

echo "== 3. Navigation und Zurück =="
expect_home "Nach dem Umstellen"
audit "Übersicht"
for page in "${PAGES[@]}"; do
  tap "$page"; expect_page "$page" "Antippen"; audit "$page"
  key KEYCODE_BACK; expect_home "Zurück-Taste auf „$page“"
done
tap "Downloads"; tap "Zurück"; expect_home "Pfeil „Zurück“"
# Zurück-Geste: Wischen vom linken Rand.
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural; sleep 4
tap "Über die App"; expect_page "Über die App" "Gestensteuerung"
adb shell input swipe 2 1300 600 1300 200; sleep 2
expect_home "Zurück-Geste"
adb shell input swipe 2 1300 600 1300 200; sleep 2
has "Nächstes Kapitel" || fail "Die Zurück-Geste führt von der Übersicht nicht zum Player"
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton; sleep 4
tap "Einstellungen"; tap "Downloads"
tap "Einstellungen"; expect_home "Erneutes Antippen von „Einstellungen“"
key KEYCODE_BACK
has "Nächstes Kapitel" || fail "Von der Übersicht führt „Zurück“ nicht zum Player"
tap "Einstellungen"; tap "Wiedergabe & Android Auto"
tap "Archiv"; tap "Einstellungen"
expect_page "Wiedergabe & Android Auto" "Nach einem Bereichswechsel"
resize 748x870 320; expect_page "Wiedergabe & Android Auto" "Zugeklappt"
resize 1080x2640 450; expect_page "Wiedergabe & Android Auto" "Aufgeklappt"
key KEYCODE_HOME; sleep 2
adb shell "kill -9 $(adb shell pidof "$PKG" | tr -d '\r')"; sleep 2
launch; expect_page "Wiedergabe & Android Auto" "Nach dem Beenden des Prozesses"
tap "Podcast fehlt im Auto? Einmalig einrichten"
[ -n "$(ui contains "Im Auto steht")" ] && dump_ui && [ -n "$(ui contains "Unbekannte Quellen")" ] ||
  fail "Die Anleitung für Android Auto klappt nicht auf"
shot "nachher-dunkel-auto-anleitung"
tap "Zurück"

echo "== Diagnose: Befehle der Mediensteuerung =="
tap "Player"; tap "Abspielen"; sleep 10
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2
adb shell input keyevent KEYCODE_MEDIA_NEXT; sleep 3
tap "Einstellungen"; tap "Über die App"
tap "Letzte Befehle der Mediensteuerung"
dump_ui; [ -n "$(ui contains "NEXT")" ] || fail "Die Liste der letzten Befehle nennt den Tastendruck nicht"
tap "Fenster und Display"
shot "nachher-dunkel-diagnose"
tap "Letzte Befehle der Mediensteuerung"; tap "Fenster und Display"
tap "Zurück"

echo "== Bildschirmfotos nachher =="
photograph_pages() {
  tap "Player"; tap "Einstellungen"; has "Zurück" && tap "Zurück"
  shot "nachher-$1-0-uebersicht"
  local number
  for number in "${!PAGES[@]}"; do
    tap "${PAGES[$number]}"; audit "${PAGES[$number]} ($1)"
    shot "nachher-$1-$((number + 1))-${NAMES[$number]}"
    tap "Zurück"
  done
}
photograph_pages dunkel
night no;  photograph_pages hell
night yes; font 1.5; photograph_pages grosse-schrift
font 2.0;  tap "Player"; tap "Einstellungen"; shot "nachher-groesste-schrift-uebersicht"
scroll_to "Über die App" || fail "Mit der größten Schrift ist „Über die App“ nicht erreichbar"
font 1.0

echo "== 4. Sprungziele: bereitliegendes Update (nachgestellt), ohne Erlaubnis zum Installieren =="
seed_update
tap "Einstellungen"
[ -n "$(ui contains "99.0.0")" ] || fail "Die Übersicht nennt das bereitliegende Update nicht"
shot "nachher-update-bereit-uebersicht"

# Nach „Installieren“ ($1 beschreibt den Weg): Systemeinstellung, zurück ohne Erlaubnis, Hinweis, Seite $2 noch offen.
expect_permission_round() {
  wait_for "Allow from this source" 15 || fail "$1: Die Systemeinstellung öffnet sich nicht"
  key KEYCODE_BACK
  wait_for "Installieren noch nicht erlaubt" 15 || fail "$1: Der Hinweis auf die fehlende Erlaubnis erscheint nicht"
  shot "nachher-erlaubnis-$3"
  tap "Einstellung öffnen"
  wait_for "Allow from this source" 15 || fail "$1: „Einstellung öffnen“ führt nicht zur Systemeinstellung"
  key KEYCODE_BACK
  wait_for "Abbrechen" 15 || fail "$1: Der Hinweis erscheint nicht wieder"
  tap "Abbrechen"
  expect_page "$2" "$1, danach"
  echo "$1: in Ordnung"
}
tap "App-Update"; expect_page "App-Update" "Antippen"
shot "nachher-update-bereit-seite"
tap "Installieren" last
expect_permission_round "„Installieren“ auf der Seite „App-Update“" "App-Update" seite
tap "Installieren"
expect_permission_round "„Installieren“ auf der Hinweis-Karte" "App-Update" karte
tap "Zurück"; tap "Über die App"
adb shell am start -n "$PKG/$ACTIVITY" -a io.github.computerhof.kipodcast.INSTALL_UPDATE > /dev/null
expect_permission_round "Benachrichtigung „Update bereit“" "Über die App" benachrichtigung
tap "Später"

echo "== 5. Außendisplay, Flex-Modus, quer =="
tap "Zurück"
resize 748x870 320
shot "nachher-aussendisplay-uebersicht"
for page in "${PAGES[@]}"; do
  # „Mehr dazu“ gibt es auf dem Außendisplay nicht, also auch seine Gruppe nicht (siehe wish-test.py).
  if [ "$page" = "Themenwünsche" ]; then continue; fi
  tap "$page"; expect_page "$page" "Außendisplay"
  if [ "$page" = "Downloads" ]; then shot "nachher-aussendisplay-downloads"; fi
  key KEYCODE_BACK; expect_home "Außendisplay, Zurück" 
done
font 1.5; shot "nachher-aussendisplay-grosse-schrift"
font 1.0
resize 1080x2640 450
# Halb aufgeklappt: Der Emulator meldet den Knick nur, wenn sein Abbild die WindowManager-Erweiterung enthält.
# Das Bild des Players zeigt, ob der Flex-Modus wirklich an war; geprüft wird er hier nicht.
adb shell "settings put global display_features 'fold-[0,1320,1080,1320]-half-opened'"; sleep 3
tap "Player"; shot "nachher-flex-player"
tap "Einstellungen"; shot "nachher-flex-uebersicht"
tap "Downloads"; shot "nachher-flex-downloads"; tap "Zurück"
adb shell settings delete global display_features
resize 2640x1080 450
shot "nachher-quer-uebersicht"
scroll_to "Über die App" || fail "Im Querformat ist „Über die App“ nicht erreichbar"

no_crash
adb logcat -d > "$OUT/logcat.txt"
echo "Test der Einstellungen bestanden."
