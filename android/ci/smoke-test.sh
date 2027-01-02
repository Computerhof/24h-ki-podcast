#!/usr/bin/env bash
# Rauchtest auf einem laufenden Emulator: installiert die APK, startet die App, blättert durch die
# Bereiche, spielt die neueste Folge und prüft die Mediensitzung (Wiedergabe, Kapitel-Sprünge, Pause).
# Danach stellt er das Fenster auf die Größen des Außendisplays eines Galaxy Flip und zurück: Die
# Wiedergabe muss weiterlaufen, die fünf Tasten müssen groß genug sein, und Tasten, Zusatztasten und
# Symbolleiste müssen ganz im Bild liegen.
# Vorab prüft er, dass die App ohne eigene Wahl Deutsch spricht, und stellt sie dann für den Rest des
# Tests auf Englisch (die gesuchten Beschriftungen sind englisch).
# Er tippt außerdem die Kachel der Schnelleinstellungen an (Pause und wieder Wiedergabe), löst den
# Kurzbefehl „Neueste Folge“ aus und legt das Widget über die Einstellungen der App auf den
# Startbildschirm, wo er es abliest und bedient.
# Braucht Internet, weil die App die echte Folgenliste lädt. Bildschirmfotos und Logs landen in $2.
#
# Aufruf: smoke-test.sh <apk> <ausgabe-ordner>
set -euo pipefail

APK="$1"
OUT="$2"
ACTIVITY="io.github.computerhof.kipodcast.ui.MainActivity"
mkdir -p "$OUT"

AAPT2="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)aapt2"
PKG="$("$AAPT2" dump packagename "$APK")"
echo "Paket: $PKG"

# Die Fenstergröße wird im Test verstellt; am Ende (auch nach einem Fehler) gilt wieder die des Geräts.
restore_display() {
  adb shell wm size reset > /dev/null 2>&1 || true
  adb shell wm density reset > /dev/null 2>&1 || true
}
trap restore_display EXIT

fail() {
  echo "::error::$*"
  adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
  adb exec-out screencap -p > "$OUT/99-fehler.png" 2>/dev/null || true
  exit 1
}

shot() {
  adb exec-out screencap -p > "$OUT/$1.png"
  echo "Bildschirmfoto: $1.png"
}

# Schreibt die sichtbaren Elemente nach $OUT/ui.xml (nur möglich, solange die Oberfläche ruht).
dump_ui() {
  for _ in 1 2 3 4 5; do
    if adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml"; then
      [ -s "$OUT/ui.xml" ] && return 0
    fi
    sleep 2
  done
  return 1
}

# Mitte des ersten Elements, dessen Text oder Beschreibung genau $1 ist ("x y"), sonst leer.
center_of() {
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
wanted = sys.argv[2]
for node in ET.parse(sys.argv[1]).iter("node"):
    if wanted in (node.get("text"), node.get("content-desc")):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
}

# Wie center_of, aber ohne Rücksicht auf Groß- und Kleinschreibung und für das erste der Elemente $1 …
center_of_any() {
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
nodes = list(ET.parse(sys.argv[1]).iter("node"))
for wanted in (value.casefold() for value in sys.argv[2:]):
    for node in nodes:
        if wanted in ((node.get("text") or "").casefold(), (node.get("content-desc") or "").casefold()):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
PY
}

# Alle sichtbaren Texte, durch " | " getrennt (für das Protokoll).
texts() {
  python3 - "$OUT/ui.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET
found = (node.get("text") or node.get("content-desc") for node in ET.parse(sys.argv[1]).iter("node"))
print(" | ".join(" ".join(text.split()) for text in found if text)[:700])
PY
}

# Erstes Element, dessen Text $1 enthält: gibt den ganzen Text aus, sonst nichts.
text_containing() {
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import sys
import xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    if sys.argv[2] in (node.get("text") or ""):
        print(node.get("text"))
        break
PY
}

tap() {
  dump_ui || fail "Oberfläche lässt sich nicht auslesen (gesucht: $1)"
  local point
  point="$(center_of "$1")"
  [ -n "$point" ] || fail "Element „$1“ nicht gefunden"
  # shellcheck disable=SC2086
  adb shell input tap $point
  sleep 2
}

has_text() {
  dump_ui && [ -n "$(center_of "$1")" ]
}

# Prüft im zuletzt ausgelesenen Bild: Das Element $1 liegt ganz im Fenster ($3 × $4 Pixel) und ist
# mindestens $2 Pixel breit und hoch. Gibt seine Maße aus.
check_target() {
  python3 - "$OUT/ui.xml" "$1" "$2" "$3" "$4" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
path, wanted = sys.argv[1], sys.argv[2]
minimum, width, height = (int(value) for value in sys.argv[3:6])
for node in ET.parse(path).iter("node"):
    if wanted in (node.get("text"), node.get("content-desc")):
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
        print(f"{wanted}: {x2 - x1} x {y2 - y1} px bei ({x1},{y1})")
        inside = 0 <= x1 and 0 <= y1 and x2 <= width and y2 <= height
        sys.exit(0 if inside and x2 - x1 >= minimum and y2 - y1 >= minimum else 1)
print(f"{wanted}: nicht gefunden")
sys.exit(1)
PY
}

# Prüft die Taste, zu der das erste Element gehört, dessen Text oder Beschreibung $1 enthält (das
# Element selbst oder sein nächstes antippbares Elternelement): Sie liegt ganz im Fenster ($3 × $4 Pixel)
# und ist mindestens $2 Pixel hoch – eine unten abgeschnittene Taste wäre niedriger als vorgesehen.
check_inside() {
  python3 - "$OUT/ui.xml" "$1" "$2" "$3" "$4" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
path, wanted = sys.argv[1], sys.argv[2]
minimum, width, height = (int(value) for value in sys.argv[3:6])
root = ET.parse(path).getroot()
parents = {child: parent for parent in root.iter() for child in parent}
for node in root.iter("node"):
    if wanted in (node.get("text") or "") or wanted in (node.get("content-desc") or ""):
        target = node
        while target.get("clickable") != "true" and parents.get(target) is not None and parents[target].tag == "node":
            target = parents[target]
        if target.get("clickable") != "true":
            target = node
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", target.get("bounds")))
        print(f"{wanted}: {x2 - x1} x {y2 - y1} px bei ({x1},{y1})")
        inside = 0 <= x1 < x2 <= width and 0 <= y1 < y2 <= height
        sys.exit(0 if inside and y2 - y1 >= minimum else 1)
print(f"{wanted}: nicht gefunden")
sys.exit(1)
PY
}

# Stellt das Fenster auf $1 (Pixel) bei Dichte $2 und wartet, bis die Oberfläche neu aufgebaut ist.
resize() {
  adb shell wm size "$1"
  adb shell wm density "$2"
  sleep 6
}

# Die fünf Tasten des Players: ganz im Fenster $1 × $2 und mindestens $3 Pixel breit und hoch.
check_transport() {
  dump_ui || fail "Oberfläche lässt sich nicht auslesen"
  local label
  for label in "Previous chapter" "Back 30 seconds" "Play" "Forward 30 seconds" "Next chapter"; do
    check_target "$label" "$3" "$1" "$2" || fail "Taste „$label“ ist zu klein, abgeschnitten oder fehlt"
  done
}

# Kompakte Oberfläche im Fenster $1 × $2: Die Zusatztasten (Tempo … −10 s) und die sechs Ziele der
# Symbolleiste liegen ganz im Bild, ohne dass man schieben muss; jedes Ziel ist mindestens $3 Pixel groß.
check_compact() {
  local label
  for label in "Speed" "Sleep timer" "Then" "−10 s"; do
    check_inside "$label" "$3" "$1" "$2" || fail "Zusatztaste „$label“ ist abgeschnitten oder fehlt"
  done
  for label in "Player" "Chapters" "Transcript" "Show notes" "Archive" "Settings"; do
    check_target "$label" "$3" "$1" "$2" || fail "Ziel „$label“ der Symbolleiste ist zu klein, abgeschnitten oder fehlt"
  done
}

# Position der Mediensitzung in Millisekunden.
position() {
  local state
  state="$(session_state)"
  echo "${state##* }"
}

# Liegt die Position höchstens 1,5 Sekunden neben $1 (Millisekunden)? $2 beschreibt den Schritt.
expect_position() {
  local now
  now="$(position)"
  echo "$2: Position $now ms (erwartet $1 ms)"
  [ "$now" -ge "$(( $1 - 1500 ))" ] && [ "$now" -le "$(( $1 + 1500 ))" ] || fail "$2: Position $now ms statt $1 ms"
}

# Zustand (2 = Pause, 3 = Wiedergabe) und Position der Mediensitzung der App: "zustand position_ms".
session_state() {
  adb shell dumpsys media_session | python3 -c '
import re, sys
text = sys.stdin.read()
package = sys.argv[1]
for block in re.split(r"\n\s*\n", text):
    if "package=" + package not in block:
        continue
    match = re.search(r"state=PlaybackState \{state=(?:[A-Z_]+\()?(\d+)\)?, position=(\d+)", block)
    if match:
        print(match.group(1), match.group(2))
        break
' "$PKG"
}

# Wartet bis zu 20 Sekunden, bis die Mediensitzung im Zustand $1 ist (2 = Pause, 3 = Wiedergabe).
wait_for_state() {
  local state
  for _ in $(seq 1 10); do
    state="$(session_state || true)"
    [ "${state%% *}" = "$1" ] && return 0
    sleep 2
  done
  return 1
}

alive() {
  [ -n "$(adb shell pidof "$PKG" | tr -d '\r')" ]
}

no_crash() {
  if adb logcat -d -b crash | grep -q "$PKG"; then
    adb logcat -d -b crash > "$OUT/crash.txt"
    fail "Die App ist abgestürzt (siehe crash.txt)"
  fi
  alive || fail "Der App-Prozess läuft nicht mehr"
}

# Kapitelanfänge der neuesten Folge in Millisekunden; daran werden die Sprünge gemessen.
read -r -a CHAPTERS <<< "$(curl -fsSL https://computerhof.github.io/24h-ki-podcast/index.json | python3 -c '
import json, sys
episode = json.load(sys.stdin)["episodes"][0]
print(" ".join(str(round(chapter["start"] * 1000)) for chapter in episode["chapters"]))
')"
[ "${#CHAPTERS[@]}" -ge 4 ] || fail "Die neueste Folge hat zu wenige Kapitel für den Test (${#CHAPTERS[@]})"
echo "Kapitelanfänge (ms): ${CHAPTERS[*]}"

echo "== Installieren und starten =="
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n "$PKG/$ACTIVITY"

echo "== Sprache: ohne eigene Wahl Deutsch, auch bei englischem Gerät =="
german=false
for _ in $(seq 1 10); do
  sleep 3
  if has_text "Einstellungen"; then german=true; break; fi
done
shot "00-deutsch"
no_crash
[ "$german" = true ] || fail "Die App startet nicht auf Deutsch (Gerätesprache: $(adb shell getprop persist.sys.locale | tr -d '\r'))"
echo "Sprache der App laut System: $(adb shell cmd locale get-app-locales "$PKG" --user 0 | tr -d '\r')"
# Für den Rest des Tests Englisch – so, wie es auch die Sprachwahl in den Einstellungen stellt.
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales en
sleep 4
has_text "Settings" || fail "Die Sprache der App lässt sich nicht auf Englisch stellen"

# Auf die Folgenliste warten: Der Abspielknopf erscheint erst, wenn der Index geladen ist.
loaded=false
for _ in $(seq 1 20); do
  sleep 3
  if has_text "Play"; then loaded=true; break; fi
done
shot "01-player"
no_crash
[ "$loaded" = true ] || fail "Folgenliste nicht geladen (kein Abspielknopf)"

echo "== Bereiche durchblättern =="
tap "Archive";  shot "02-archiv";        no_crash
tap "Settings"; shot "03-einstellungen"; no_crash
adb shell input swipe 500 1600 500 400 300
sleep 2;        shot "04-einstellungen-unten"; no_crash
# „Zurück“ führt aus den Einstellungen zum Player und beendet die App nicht.
adb shell input keyevent KEYCODE_BACK
sleep 2
has_text "Next chapter" || fail "„Zurück“ führt aus den Einstellungen nicht zum Player"
tap "Archive"
tap "Player"
tap "Show notes"; sleep 4; shot "05-shownotes"; no_crash
tap "Transcript"; sleep 4; shot "06-mitlesen";  no_crash

echo "== Wiedergabe =="
tap "Play"
playing=false
for _ in $(seq 1 20); do
  sleep 3
  state="$(session_state || true)"
  if [ "${state%% *}" = "3" ]; then playing=true; break; fi
done
no_crash
[ "$playing" = true ] || fail "Wiedergabe startet nicht (Mediensitzung: '${state:-keine}')"
sleep 12
shot "07-wiedergabe-mitlesen"
before="$(session_state)"
echo "Mediensitzung: Zustand ${before%% *}, Position ${before##* } ms"

echo "== Taste „Nächster Titel“ springt zum nächsten Kapitel =="
adb shell input keyevent KEYCODE_MEDIA_NEXT
sleep 5
after="$(session_state)"
echo "Mediensitzung: Zustand ${after%% *}, Position ${after##* } ms"
# Das zweite Kapitel beginnt weit hinter der bisherigen Stelle; ohne Sprung wären es nur wenige Sekunden.
[ "${after##* }" -gt "$(( ${before##* } + 30000 ))" ] || fail "Kapitel-Sprung hat nicht funktioniert"
shot "08-naechstes-kapitel"

echo "== Taste „Pause“ =="
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 3
paused="$(session_state)"
[ "${paused%% *}" = "2" ] || fail "Pause hat nicht funktioniert (Zustand ${paused%% *})"
no_crash

# Kapitelliste nach der Pause (die Oberfläche ruht wieder und lässt sich auslesen).
tap "Chapters"; shot "09-kapitel"

echo "== Kapitel wie im Hörbuch (Medientasten, in der Pause) =="
adb shell input keyevent KEYCODE_MEDIA_NEXT;     sleep 3
expect_position "${CHAPTERS[2]}" "„Weiter“ springt zum nächsten Kapitel"
# Genau am Kapitelanfang führt „Zurück“ ins vorige Kapitel …
adb shell input keyevent KEYCODE_MEDIA_PREVIOUS; sleep 3
expect_position "${CHAPTERS[1]}" "„Zurück“ am Kapitelanfang springt ins vorige Kapitel"
# … und nach mehr als drei Sekunden an den Anfang des laufenden.
tap "Forward 30 seconds"
expect_position "$(( CHAPTERS[1] + 30000 ))" "Taste +30 s"
adb shell input keyevent KEYCODE_MEDIA_PREVIOUS; sleep 3
expect_position "${CHAPTERS[1]}" "„Zurück“ mitten im Kapitel springt an dessen Anfang"

echo "== Kapiteltasten der App =="
tap "Next chapter"
expect_position "${CHAPTERS[2]}" "App-Taste „Nächstes Kapitel“"
tap "Previous chapter"
expect_position "${CHAPTERS[1]}" "App-Taste „Kapitel zurück“"
no_crash

echo "== Kachel in den Schnelleinstellungen: Wiedergabe und Pause =="
TILE="$PKG/io.github.computerhof.kipodcast.playback.PlaybackTileService"
adb shell cmd statusbar add-tile "$TILE"
sleep 2
adb shell cmd statusbar click-tile "$TILE"
wait_for_state 3 || fail "Die Kachel startet die Wiedergabe nicht (Mediensitzung: '$(session_state || true)')"
echo "Kachel: Wiedergabe läuft"
adb shell cmd statusbar click-tile "$TILE"
wait_for_state 2 || fail "Die Kachel hält die Wiedergabe nicht an (Mediensitzung: '$(session_state || true)')"
echo "Kachel: Pause"
no_crash

echo "== Zuklappen: Außendisplay 720 × 748 Pixel (330 × 343 dp), Wiedergabe läuft weiter =="
tap "Play"
playing=false
for _ in $(seq 1 20); do
  sleep 2
  state="$(session_state || true)"
  if [ "${state%% *}" = "3" ]; then playing=true; break; fi
done
[ "$playing" = true ] || fail "Wiedergabe startet nicht wieder (Mediensitzung: '${state:-keine}')"
before_fold="$(position)"
resize 720x748 349
no_crash
shot "10-aussendisplay-wiedergabe"
folded="$(session_state)"
echo "Nach dem Displaywechsel: Zustand ${folded%% *}, Position ${folded##* } ms (vorher $before_fold ms)"
[ "${folded%% *}" = "3" ] || fail "Die Wiedergabe hat den Displaywechsel nicht überstanden (Zustand ${folded%% *})"
[ "${folded##* }" -gt "$(( before_fold + 3000 ))" ] && [ "${folded##* }" -lt "$(( before_fold + 60000 ))" ] \
  || fail "Die Wiedergabe ist beim Displaywechsel gesprungen oder neu gestartet"

adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 3
# 56 dp sind bei Dichte 349 rund 122 Pixel, 44 dp rund 96.
check_transport 720 748 122
check_compact 720 748 96
shot "11-aussendisplay-330x343"
tap "Next chapter"
expect_position "${CHAPTERS[2]}" "Außendisplay: Taste „Nächstes Kapitel“"

echo "== Außendisplay: Symbolleiste =="
tap "Chapters";   shot "12-aussendisplay-kapitel";       no_crash
tap "Transcript"; sleep 3; shot "13-aussendisplay-mitlesen";  no_crash
tap "Show notes"; sleep 3; shot "14-aussendisplay-shownotes"; no_crash
tap "Archive";    shot "15-aussendisplay-archiv";        no_crash
tap "Settings";   shot "16-aussendisplay-einstellungen"; no_crash
# Zurück zum Player über die Leiste der laufenden Folge (ihren Titel antippen).
dump_ui || fail "Oberfläche lässt sich nicht auslesen"
pause_button="$(center_of "Play")"
[ -n "$pause_button" ] || fail "Mini-Player fehlt auf dem Außendisplay"
adb shell input tap 150 "${pause_button##* }"
sleep 2
has_text "Next chapter" || fail "Der Mini-Player führt nicht zurück zum Player"
# … und über die Taste „Zurück“.
tap "Chapters"
adb shell input keyevent KEYCODE_BACK
sleep 2
has_text "Next chapter" || fail "„Zurück“ führt auf dem Außendisplay nicht zum Player"

echo "== Außendisplay bei kleinerer Anzeigegröße (360 × 374 dp) =="
resize 720x748 320
no_crash
check_transport 720 748 112
check_compact 720 748 88
shot "17-aussendisplay-360x374"
expect_position "${CHAPTERS[2]}" "Stelle nach dem Wechsel der Anzeigegröße"

echo "== Außendisplay des Galaxy Z Flip 6: 748 × 720 Pixel (374 × 360 dp) =="
resize 748x720 320
no_crash
check_transport 748 720 112
check_compact 748 720 88
shot "21-flip6-748x720"

# Auf dem Flip 6 gehört das ganze Außendisplay der App; der Emulator zieht davon Status- und
# Navigationsleiste ab. Mit 748 × 870 Pixeln bleibt der App zwischen den Leisten dieselbe Höhe wie dort.
echo "== Fenster wie auf dem Flip 6 (374 × 360 dp zwischen den Leisten des Emulators) =="
resize 748x870 320
no_crash
check_transport 748 870 112
check_compact 748 870 88
shot "22-flip6-fenster"
tap "Chapters";   shot "23-flip6-fenster-kapitel";  no_crash
tap "Transcript"; sleep 3; shot "24-flip6-fenster-mitlesen"; no_crash
tap "Settings";   shot "25-flip6-fenster-einstellungen"; no_crash
tap "Player"
expect_position "${CHAPTERS[2]}" "Stelle nach den Wechseln der Fenstergröße"

echo "== Aufklappen: Innendisplay 1080 × 2640 Pixel (384 × 939 dp) =="
resize 1080x2640 450
no_crash
has_text "Archive" || fail "Aufgeklappt fehlt die Navigationsleiste"
has_text "Next chapter" || fail "Aufgeklappt fehlen die Kapiteltasten"
shot "18-aufgeklappt"
expect_position "${CHAPTERS[2]}" "Stelle nach dem Aufklappen"

echo "== Quer: 2640 × 1080 Pixel =="
resize 2640x1080 450
no_crash
has_text "Next chapter" || fail "Im Querformat fehlen die Kapiteltasten"
shot "19-quer"

restore_display
sleep 4
no_crash
shot "20-wieder-normal"

echo "== Widget: über die Einstellungen auf den Startbildschirm legen =="
tap "Settings"
tap "Appearance, language, widget"
found=false
for _ in $(seq 1 10); do
  if has_text "Add widget to home screen"; then found=true; break; fi
  adb shell input swipe 500 1600 500 800 300
  sleep 1
done
[ "$found" = true ] || fail "In den Einstellungen fehlt „Add widget to home screen“ (nimmt der Startbildschirm keine Widgets auf Wunsch an?)"
tap "Add widget to home screen"
sleep 3
dump_ui || fail "Die Rückfrage des Startbildschirms lässt sich nicht auslesen"
echo "Rückfrage des Startbildschirms: $(texts)"
shot "27-widget-rueckfrage"
confirm="$(center_of_any "Add to home screen" "Add automatically" "Add")"
[ -n "$confirm" ] || fail "Knopf zum Hinzufügen des Widgets nicht gefunden"
# shellcheck disable=SC2086
adb shell input tap $confirm
sleep 4
adb shell input keyevent KEYCODE_HOME
sleep 5
dump_ui || fail "Der Startbildschirm lässt sich nicht auslesen"
shot "28-widget-startbildschirm"
echo "Startbildschirm: $(texts)"
line="$(text_containing "Chapter ")"
[ -n "$line" ] || fail "Das Widget zeigt auf dem Startbildschirm kein Kapitel"
echo "Widget zeigt: $line"

echo "== Widget: Wiedergabe, nächstes Kapitel, Pause =="
tap "Play"
wait_for_state 3 || fail "Die Taste des Widgets startet die Wiedergabe nicht (Mediensitzung: '$(session_state || true)')"
sleep 4
before_widget="$(position)"
tap "Next chapter"
sleep 3
after_widget="$(position)"
echo "Widget, nächstes Kapitel: $before_widget ms -> $after_widget ms"
[ "$after_widget" -gt "$(( before_widget + 20000 ))" ] || fail "Die Kapiteltaste des Widgets springt nicht"
dump_ui || true
shot "29-widget-wiedergabe"
tap "Pause"
wait_for_state 2 || fail "Die Taste des Widgets hält die Wiedergabe nicht an"
no_crash
adb shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
sleep 3

echo "== Kurzbefehl „Neueste Folge“: Kaltstart und Wiedergabe =="
adb shell am force-stop "$PKG"
sleep 2
adb shell am start -W -n "$PKG/$ACTIVITY" -a io.github.computerhof.kipodcast.PLAY_LATEST > /dev/null
wait_for_state 3 || fail "Der Kurzbefehl „Neueste Folge“ startet die Wiedergabe nicht (Mediensitzung: '$(session_state || true)')"
shot "26-kurzbefehl-neueste-folge"
adb shell input keyevent KEYCODE_MEDIA_PAUSE
sleep 2
no_crash
echo "Angemeldete Kurzbefehle: $(adb shell dumpsys shortcut | grep -c "ShortcutInfo {id=\(continue\|latest\)" || true)"

echo "== Kachel ohne laufende App: startet die Wiedergabe aus dem Stand =="
adb shell am force-stop "$PKG"
sleep 2
adb shell cmd statusbar click-tile "$TILE"
wait_for_state 3 || fail "Die Kachel startet die Wiedergabe nicht, wenn die App nicht läuft (Mediensitzung: '$(session_state || true)')"
sleep 6
wait_for_state 3 || fail "Die von der Kachel gestartete Wiedergabe bleibt nicht bestehen"
echo "Kachel aus dem Stand: Wiedergabe läuft"
adb shell cmd statusbar click-tile "$TILE"
wait_for_state 2 || fail "Die Kachel hält die aus dem Stand gestartete Wiedergabe nicht an"
no_crash
# Aufräumen: Solange die Kachel liegt, startet das System die App nach jeder Neuinstallation von sich aus –
# das stört die Update-Tests, die danach auf demselben Emulator laufen.
adb shell cmd statusbar remove-tile "$TILE" || true

adb logcat -d > "$OUT/logcat.txt"
echo "Rauchtest bestanden."
