#!/usr/bin/env bash
# Rauchtest auf einem laufenden Emulator: installiert die APK, startet die App, blättert durch die
# Bereiche, spielt die neueste Folge und prüft die Mediensitzung (Wiedergabe, Kapitel-Sprung, Pause).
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

echo "== Installieren und starten =="
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n "$PKG/$ACTIVITY"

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

adb logcat -d > "$OUT/logcat.txt"
echo "Rauchtest bestanden."
