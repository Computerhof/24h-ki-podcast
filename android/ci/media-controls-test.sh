#!/usr/bin/env bash
# Prüft auf einem laufenden Emulator die Mediensteuerung des Systems – also das, was man bedient, ohne
# die App zu öffnen: die Medienkarte in den Schnelleinstellungen und am Sperrbildschirm sowie die
# Medientasten (so kommen auch Bluetooth-Kopfhörer an).
#
# „Weiter“/„Zurück“ müssen dort kapitelweise springen wie in der App: „Weiter“ an den Anfang des
# nächsten Kapitels; „Zurück“ in den ersten drei Sekunden eines Kapitels ins vorige, sonst an den
# Anfang des laufenden. Die Zusatztasten der Karte springen 30 Sekunden. Im letzten Kapitel beendet
# „Weiter“ die Folge (ohne „Danach: nächste ungehörte“ bleibt die Wiedergabe am Ende stehen).
#
# Braucht Internet, weil die App die echte Folgenliste lädt. Bildschirmfotos und Logs landen in $2.
#
# Aufruf: media-controls-test.sh <apk> <ausgabe-ordner>
set -euo pipefail

APK="$1"
OUT="$2"
ACTIVITY="io.github.computerhof.kipodcast.ui.MainActivity"
SYSTEM_UI="com.android.systemui"
LOG_TAG="KiPodcastPlayback"
mkdir -p "$OUT"

AAPT2="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)aapt2"
PKG="$("$AAPT2" dump packagename "$APK")"
echo "Paket: $PKG"
echo "Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"

save_logs() {
  adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
  adb shell dumpsys media_session > "$OUT/media_session.txt" 2>/dev/null || true
}

fail() {
  echo "::error::$*"
  echo "Sprünge laut Protokoll der App:"
  adb logcat -d -s "$LOG_TAG" 2>/dev/null | tail -n 40 || true
  save_logs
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

# Mitte des ersten Elements im Paket $1, dessen Text oder Beschreibung einem der Namen $2 … gleicht
# (ohne Rücksicht auf Groß- und Kleinschreibung): "x y", sonst leer. Paket "" heißt: jedes.
center_in() {
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
package = sys.argv[2]
nodes = [node for node in ET.parse(sys.argv[1]).iter("node") if not package or node.get("package") == package]
for wanted in (value.casefold() for value in sys.argv[3:]):
    for node in nodes:
        if wanted in ((node.get("text") or "").casefold(), (node.get("content-desc") or "").casefold()):
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
            if x2 > x1 and y2 > y1:
                print((x1 + x2) // 2, (y1 + y2) // 2)
                sys.exit(0)
PY
}

# Texte und Beschreibungen der Elemente im Paket $1, durch " | " getrennt (für das Protokoll).
texts_in() {
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import sys
import xml.etree.ElementTree as ET
found = []
for node in ET.parse(sys.argv[1]).iter("node"):
    if node.get("package") != sys.argv[2]:
        continue
    for value in (node.get("text"), node.get("content-desc")):
        if value and value not in found:
            found.append(" ".join(value.split()))
print(" | ".join(found)[:900])
PY
}

tap_at() {
  # shellcheck disable=SC2086
  adb shell input tap $1
}

# Angaben zur Mediensitzung der App: "zustand position_ms aktionen". Zustand 2 = Pause, 3 = Wiedergabe;
# die Aktionen sind die Bitmaske, mit der die Sitzung dem System sagt, was sie kann.
session_state() {
  adb shell dumpsys media_session | python3 -c '
import re, sys
text = sys.stdin.read()
package = sys.argv[1]
for block in re.split(r"\n\s*\n", text):
    if "package=" + package not in block:
        continue
    match = re.search(r"state=PlaybackState \{state=(?:[A-Z_]+\()?(\d+)\)?, position=(\d+)", block)
    actions = re.search(r"actions=(\d+)", block)
    if match:
        print(match.group(1), match.group(2), actions.group(1) if actions else 0)
        break
' "$PKG"
}

# Was die Sitzung gerade anzeigt („Titel, Untertitel, Beschreibung“) und welche Zusatztasten sie meldet.
session_details() {
  adb shell dumpsys media_session | python3 -c '
import re, sys
text = sys.stdin.read()
package = sys.argv[1]
for block in re.split(r"\n\s*\n", text):
    if "package=" + package not in block:
        continue
    description = re.search(r"description=(.*)", block)
    custom = re.findall(r"mName=.?([^,\x27]+)", block)
    print("Anzeige: " + (description.group(1).strip() if description else "?"))
    print("Zusatztasten: " + (", ".join(custom) if custom else "keine"))
    break
' "$PKG"
}

state() { local s; s="$(session_state || true)"; echo "${s%% *}"; }
position() { local s; s="$(session_state)"; s="${s#* }"; echo "${s%% *}"; }
actions() { local s; s="$(session_state)"; echo "${s##* }"; }

# Wartet bis zu 30 Sekunden, bis die Mediensitzung im Zustand $1 ist (2 = Pause, 3 = Wiedergabe).
wait_for_state() {
  for _ in $(seq 1 15); do
    [ "$(state)" = "$1" ] && return 0
    sleep 2
  done
  return 1
}

# Liegt die Position höchstens 1,5 Sekunden neben $1 (Millisekunden)? $2 beschreibt den Schritt.
expect_position() {
  local now
  now="$(position)"
  echo "$2: Position $now ms (erwartet $1 ms)"
  [ "$now" -ge "$(( $1 - 1500 ))" ] && [ "$now" -le "$(( $1 + 1500 ))" ] || fail "$2: Position $now ms statt $1 ms"
}

# Während der Wiedergabe: Die Position liegt zwischen $1 und $1 + 20 Sekunden. $2 beschreibt den Schritt.
expect_playing_from() {
  local now
  now="$(position)"
  echo "$2: Position $now ms (erwartet ab $1 ms)"
  [ "$now" -ge "$(( $1 - 1500 ))" ] && [ "$now" -le "$(( $1 + 20000 ))" ] || fail "$2: Position $now ms statt ab $1 ms"
}

no_crash() {
  if adb logcat -d -b crash | grep -q "$PKG"; then
    adb logcat -d -b crash > "$OUT/crash.txt"
    fail "Die App ist abgestürzt (siehe crash.txt)"
  fi
  [ -n "$(adb shell pidof "$PKG" | tr -d '\r')" ] || fail "Der App-Prozess läuft nicht mehr"
}

# Öffnet die Schnelleinstellungen mit der Medienkarte und liest sie aus. Die Tasten der Karte stehen
# danach in NEXT, PREVIOUS und TOGGLE (Mitte in Pixeln) – gesucht nur in der System-UI.
open_card() {
  adb shell cmd statusbar expand-settings
  sleep 4
  dump_ui || fail "Die Schnelleinstellungen lassen sich nicht auslesen"
  NEXT="$(center_in "$SYSTEM_UI" "Next track" "Next" "Skip to next")"
  PREVIOUS="$(center_in "$SYSTEM_UI" "Previous track" "Previous" "Skip to previous")"
  TOGGLE="$(center_in "$SYSTEM_UI" "Play" "Pause")"
}

close_card() {
  adb shell cmd statusbar collapse
  sleep 2
}

# Kapitelanfänge und Länge der neuesten Folge in Millisekunden; daran werden die Sprünge gemessen.
read -r DURATION CHAPTER_LIST <<< "$(curl -fsSL https://computerhof.github.io/24h-ki-podcast/index.json | python3 -c '
import json, sys
episode = json.load(sys.stdin)["episodes"][0]
print(round(episode["duration"] * 1000), ",".join(str(round(chapter["start"] * 1000)) for chapter in episode["chapters"]))
')"
IFS=',' read -r -a CHAPTERS <<< "$CHAPTER_LIST"
[ "${#CHAPTERS[@]}" -ge 4 ] || fail "Die neueste Folge hat zu wenige Kapitel für den Test (${#CHAPTERS[@]})"
LAST=$(( ${#CHAPTERS[@]} - 1 ))
echo "Kapitelanfänge (ms): ${CHAPTERS[*]} – Länge $DURATION ms"

echo "== Installieren, starten, Wiedergabe beginnen =="
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n "$PKG/$ACTIVITY"
sleep 5
# Englisch, weil der Test englische Beschriftungen sucht (die System-UI des Emulators ist englisch).
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales en
loaded=""
for _ in $(seq 1 25); do
  sleep 3
  dump_ui || continue
  loaded="$(center_in "$PKG" "Play")"
  [ -n "$loaded" ] && break
done
[ -n "$loaded" ] || fail "Folgenliste nicht geladen (kein Abspielknopf)"
tap_at "$loaded"
wait_for_state 3 || fail "Wiedergabe startet nicht (Mediensitzung: '$(session_state || true)')"
sleep 8
no_crash

echo "== Die App verlassen: Ab hier wird nur noch das System bedient =="
adb shell input keyevent KEYCODE_HOME
sleep 3
# In der Pause ruht die Oberfläche und lässt sich auslesen; die Positionen sind dann auch eindeutig.
adb shell input keyevent KEYCODE_MEDIA_PAUSE
wait_for_state 2 || fail "Pause hat nicht funktioniert (Zustand $(state))"
session_details
ACTIONS="$(actions)"
echo "Aktionen der Mediensitzung: $ACTIONS"
# 16 = „Vorheriger Titel“, 32 = „Nächster Titel“: Ohne sie zeigt die Medienkarte die Tasten gar nicht.
[ $(( ACTIONS & 32 )) -ne 0 ] || fail "Die Mediensitzung bietet „Nächster Titel“ nicht an (Aktionen $ACTIONS)"
[ $(( ACTIONS & 16 )) -ne 0 ] || fail "Die Mediensitzung bietet „Vorheriger Titel“ nicht an (Aktionen $ACTIONS)"
START="$(position)"
[ "$START" -lt "${CHAPTERS[1]}" ] || fail "Die Wiedergabe steht nicht im ersten Kapitel (Position $START ms)"

echo "== Medienkarte in den Schnelleinstellungen (Pause) =="
open_card
shot "01-medienkarte"
echo "System-UI zeigt: $(texts_in "$SYSTEM_UI")"
[ -n "$NEXT" ] || fail "Die Medienkarte hat keine Taste „Nächster Titel“"
[ -n "$PREVIOUS" ] || fail "Die Medienkarte hat keine Taste „Vorheriger Titel“"
[ -n "$TOGGLE" ] || fail "Die Medienkarte hat keine Taste für Wiedergabe/Pause"
tap_at "$NEXT"; sleep 3
expect_position "${CHAPTERS[1]}" "Karte, „Weiter“: nächstes Kapitel"
tap_at "$NEXT"; sleep 3
expect_position "${CHAPTERS[2]}" "Karte, „Weiter“: übernächstes Kapitel"
# Genau am Kapitelanfang führt „Zurück“ ins vorige Kapitel …
tap_at "$PREVIOUS"; sleep 3
expect_position "${CHAPTERS[1]}" "Karte, „Zurück“ am Kapitelanfang: voriges Kapitel"
# … und nach mehr als drei Sekunden an den Anfang des laufenden. Dazu die Zusatztaste „+30 s“ der Karte.
dump_ui || fail "Die Medienkarte lässt sich nicht auslesen"
# Die Zusatztasten tragen die Sprache, in der der Wiedergabedienst gestartet ist (hier: Deutsch, weil die
# App erst danach auf Englisch gestellt wurde).
FORWARD_30="$(center_in "$SYSTEM_UI" "Forward 30 seconds" "30 Sekunden vor")"
BACK_30="$(center_in "$SYSTEM_UI" "Back 30 seconds" "30 Sekunden zurück")"
[ -n "$FORWARD_30" ] || fail "Die Medienkarte hat keine Taste „+30 s“ (System-UI zeigt: $(texts_in "$SYSTEM_UI"))"
[ -n "$BACK_30" ] || fail "Die Medienkarte hat keine Taste „−30 s“ (System-UI zeigt: $(texts_in "$SYSTEM_UI"))"
tap_at "$FORWARD_30"; sleep 3
expect_position "$(( CHAPTERS[1] + 30000 ))" "Karte, Zusatztaste „+30 s“"
tap_at "$FORWARD_30"; sleep 3
expect_position "$(( CHAPTERS[1] + 60000 ))" "Karte, Zusatztaste „+30 s“ noch einmal"
tap_at "$BACK_30"; sleep 3
expect_position "$(( CHAPTERS[1] + 30000 ))" "Karte, Zusatztaste „−30 s“"
tap_at "$PREVIOUS"; sleep 3
expect_position "${CHAPTERS[1]}" "Karte, „Zurück“ mitten im Kapitel: Kapitelanfang"
session_details
no_crash

echo "== Medienkarte während der Wiedergabe =="
tap_at "$TOGGLE"
wait_for_state 3 || fail "Die Karte startet die Wiedergabe nicht (Zustand $(state))"
sleep 6
tap_at "$NEXT"; sleep 4
expect_playing_from "${CHAPTERS[2]}" "Karte, „Weiter“ während der Wiedergabe"
[ "$(state)" = "3" ] || fail "Nach „Weiter“ läuft die Wiedergabe nicht mehr (Zustand $(state))"
# Mehr als drei Sekunden im Kapitel: „Zurück“ beginnt es neu …
sleep 3
tap_at "$PREVIOUS"; sleep 1
# … und gleich noch einmal (weniger als drei Sekunden im Kapitel): voriges Kapitel.
tap_at "$PREVIOUS"; sleep 4
expect_playing_from "${CHAPTERS[1]}" "Karte, zweimal „Zurück“ während der Wiedergabe"
[ "$(state)" = "3" ] || fail "Nach „Zurück“ läuft die Wiedergabe nicht mehr (Zustand $(state))"
shot "02-medienkarte-wiedergabe"
tap_at "$TOGGLE"
wait_for_state 2 || fail "Die Karte hält die Wiedergabe nicht an (Zustand $(state))"
close_card
no_crash

echo "== Medientasten, ohne dass die App offen ist (so kommen Bluetooth-Kopfhörer an) =="
adb shell input keyevent KEYCODE_MEDIA_NEXT; sleep 3
expect_position "${CHAPTERS[2]}" "Taste „Nächster Titel“"
adb shell input keyevent KEYCODE_MEDIA_NEXT; sleep 3
expect_position "${CHAPTERS[3]}" "Taste „Nächster Titel“ noch einmal"
adb shell input keyevent KEYCODE_MEDIA_PREVIOUS; sleep 3
expect_position "${CHAPTERS[2]}" "Taste „Vorheriger Titel“ am Kapitelanfang"
adb shell input keyevent KEYCODE_MEDIA_FAST_FORWARD; sleep 3
expect_position "$(( CHAPTERS[2] + 30000 ))" "Taste „Vorspulen“ (+30 s)"
adb shell input keyevent KEYCODE_MEDIA_REWIND; sleep 3
expect_position "${CHAPTERS[2]}" "Taste „Zurückspulen“ (−30 s)"
adb shell input keyevent KEYCODE_MEDIA_FAST_FORWARD; sleep 3
adb shell input keyevent KEYCODE_MEDIA_PREVIOUS; sleep 3
expect_position "${CHAPTERS[2]}" "Taste „Vorheriger Titel“ mitten im Kapitel"
no_crash

echo "== Sperrbildschirm =="
adb shell input keyevent KEYCODE_SLEEP
sleep 3
adb shell input keyevent KEYCODE_WAKEUP
sleep 4
if dump_ui; then
  shot "03-sperrbildschirm"
  LOCK_NEXT="$(center_in "$SYSTEM_UI" "Next track" "Next" "Skip to next")"
  if [ -n "$LOCK_NEXT" ]; then
    tap_at "$LOCK_NEXT"; sleep 3
    expect_position "${CHAPTERS[3]}" "Sperrbildschirm, „Weiter“"
  else
    echo "Hinweis: Der Sperrbildschirm des Emulators zeigt keine Medienkarte ($(texts_in "$SYSTEM_UI")) – nicht geprüft."
  fi
else
  echo "Hinweis: Der Sperrbildschirm lässt sich nicht auslesen – nicht geprüft."
fi
adb shell wm dismiss-keyguard
adb shell input keyevent KEYCODE_MENU
sleep 3

echo "== Letztes Kapitel: „Weiter“ beendet die Folge =="
# Bis ins letzte Kapitel weiterschalten …
for _ in $(seq 1 "${#CHAPTERS[@]}"); do
  [ "$(position)" -ge "$(( CHAPTERS[LAST] - 1500 ))" ] && break
  adb shell input keyevent KEYCODE_MEDIA_NEXT; sleep 2
done
expect_position "${CHAPTERS[LAST]}" "Letztes Kapitel erreicht"
BEFORE_END="$(session_details | head -n 1)"
# … und dort auf der Karte „Weiter“ drücken. „Danach: nächste ungehörte“ ist ab Werk aus: Die Folge
# bleibt am Ende stehen, eine andere Folge beginnt nicht.
open_card
[ -n "$NEXT" ] || fail "Im letzten Kapitel fehlt der Karte die Taste „Nächster Titel“"
tap_at "$NEXT"; sleep 4
close_card
END_STATE="$(state)"
END_POSITION="$(position)"
echo "Nach „Weiter“ im letzten Kapitel: Zustand $END_STATE, Position $END_POSITION ms (Länge $DURATION ms)"
[ "$END_STATE" != "3" ] || fail "Nach dem Ende der Folge läuft die Wiedergabe weiter, obwohl „Danach“ aus ist"
[ "$END_POSITION" -ge "$(( DURATION - 5000 ))" ] || fail "„Weiter“ im letzten Kapitel stellt nicht ans Ende der Folge (Position $END_POSITION ms)"
AFTER_END="$(session_details | head -n 1)"
echo "Vorher  – $BEFORE_END"
echo "Nachher – $AFTER_END"
no_crash

echo "== Sprünge laut Protokoll der App =="
adb logcat -d -s "$LOG_TAG" | tail -n 60 || true
# Kein Sprung dieses Tests darf als Android Auto gewertet worden sein (dort zählt ein Druck 30 Sekunden).
JOURNAL="$(adb logcat -d -s "$LOG_TAG")"
if printf '%s\n' "$JOURNAL" | grep -q "(Auto)"; then
  fail "Ein Sprung wurde als Android Auto gewertet, obwohl kein Auto verbunden ist"
fi
# Dieselben Zeilen zeigt die App unter „Einstellungen → Über die App“: Jede Art von Befehl muss dort ankommen.
for kind in " NEXT " " PREVIOUS " " +30 " " -30 "; do
  printf '%s\n' "$JOURNAL" | grep -qF -- "$kind" || fail "Im Protokoll der App fehlt ein Befehl der Art${kind}"
done

# Baut die System-UI ihre Medienkarte über einen eigenen Media3-Controller (neuerer Weg ab Android 16),
# steht dessen Start im Protokoll – unter der Prozessnummer der System-UI, nicht der App. Nur zur Auskunft:
# Welchen Weg die System-UI nimmt, entscheidet das Gerät.
APP_PID="$(adb shell pidof "$PKG" | tr -d '\r')"
SYSTEM_UI_PID="$(adb shell pidof "$SYSTEM_UI" | tr -d '\r')"
MEDIA3_IN_SYSTEM_UI="$(adb logcat -d | grep "AndroidXMedia3" | grep -c " ${SYSTEM_UI_PID:-keine} " || true)"
echo "App-Prozess $APP_PID, System-UI $SYSTEM_UI_PID; Media3-Controller der System-UI im Protokoll: $MEDIA3_IN_SYSTEM_UI"

save_logs
echo "Test der System-Mediensteuerung bestanden."
