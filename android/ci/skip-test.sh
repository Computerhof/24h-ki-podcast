#!/usr/bin/env bash
# Prüft auf einem laufenden Emulator alle Wege, auf denen man 30 Sekunden vor- oder zurückspringt:
# Player, Mini-Player, Außendisplay (Fenster in dessen Größe), Medienkarte, Medientasten und Android
# Auto (über eine Prüf-App mit dessen Paketnamen, ci/auto-probe). Je Weg einzeln und mehrfach schnell
# hintereinander, in der Pause und während der Wiedergabe: n Tipps müssen n × 30 Sekunden ergeben.
# Dazu die Sonderfälle Anfang der Folge, Kapitelgrenze, Tipp gleich nach dem Start der Wiedergabe und
# Mini-Player, während im Player eine andere Folge angezeigt wird.
#
# Der Test bricht beim ersten Fehler nicht ab, sondern nennt am Ende alle. Braucht Internet.
#
# Aufruf: skip-test.sh <apk> <ausgabe-ordner> [teil …]
# Teile (unabhängig voneinander, ohne Angabe alle): player, aussendisplay, system, auto, start
set -euo pipefail

APK="$1"
OUT="$2"
shift 2
PARTS=" ${*:-player aussendisplay system auto start} "
HERE="$(cd "$(dirname "$0")" && pwd)"
SYSTEM_UI="com.android.systemui"
PROBE="com.google.android.projection.gearhead"
mkdir -p "$OUT"
RESULTS="$OUT/ergebnis.txt"
: > "$RESULTS"

AAPT2="$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)aapt2"
PKG="$("$AAPT2" dump packagename "$APK")"
MAIN="$PKG/io.github.computerhof.kipodcast.ui.MainActivity"
ACTION="io.github.computerhof.kipodcast"
echo "Paket: $PKG, $("$AAPT2" dump badging "$APK" | sed -n "s/^package:.* versionName='\([^']*\)'.*/Version \1/p")"

finish() {
  adb shell wm size reset > /dev/null 2>&1 || true
  adb shell wm density reset > /dev/null 2>&1 || true
  adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
}
trap finish EXIT

abort() {
  echo "::error::$*"
  adb exec-out screencap -p > "$OUT/99-fehler.png" 2>/dev/null || true
  exit 1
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

# Mitte des ersten Elements im Paket $1 mit einem der Texte $2 … ("x y"), sonst leer.
center_in() {
  python3 - "$OUT/ui.xml" "$@" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
nodes = [n for n in ET.parse(sys.argv[1]).iter("node") if n.get("package") == sys.argv[2]]
for wanted in (v.casefold() for v in sys.argv[3:]):
    for n in nodes:
        if wanted in ((n.get("text") or "").casefold(), (n.get("content-desc") or "").casefold()):
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n.get("bounds")))
            if x2 > x1 and y2 > y1:
                print((x1 + x2) // 2, (y1 + y2) // 2)
                sys.exit(0)
PY
}

find_or_abort() { # Paket, Texte …
  local point
  dump_ui || abort "Oberfläche nicht lesbar (gesucht: $2)"
  point="$(center_in "$@")"
  [ -n "$point" ] || abort "„$2“ nicht gefunden"
  echo "$point"
}

# "zustand position_ms untertitel": Position auf jetzt hochgerechnet, wenn die Wiedergabe läuft.
session() {
  adb shell 'cat /proc/uptime; dumpsys media_session' | python3 -c '
import re, sys
text = sys.stdin.read()
now = float(text.split()[0]) * 1000
# Je Sitzung ein Abschnitt ab „package=“. Nicht nach Leerzeilen trennen: Zwischen zwei Sitzungen steht keine,
# und der Bluetooth-Dienst hat auch eine (Zustand ERROR, Stelle 0).
for block in re.split(r"(?=\bpackage=)", text.replace("\r", "")):
    if not block.startswith("package=" + sys.argv[1] + "\n"):
        continue
    m = re.search(r"state=PlaybackState \{state=(?:[A-Z_]+\()?(\d+)\)?, position=(\d+), buffered position=\d+, speed=([\d.]+), updated=(\d+)", block)
    d = re.search(r"description=(.*)", block)
    if m:
        state, position, speed, updated = int(m[1]), int(m[2]), float(m[3]), int(m[4])
        if state == 3:
            position += (now - updated) * speed
        print(state, round(position), (d[1].strip() if d else "?"))
        break
' "$PKG"
}
state() { local s; s="$(session)"; echo "${s%% *}"; }
position() { local s; s="$(session)"; s="${s#* }"; echo "${s%% *}"; }
title() { local s; s="$(session)"; s="${s#* }"; echo "${s#* }"; }
uptime_ms() { adb shell cat /proc/uptime | python3 -c 'import sys; print(round(float(sys.stdin.read().split()[0]) * 1000))'; }

wait_for_state() {
  for _ in $(seq 1 20); do [ "$(state)" = "$1" ] && return 0; sleep 1; done
  return 1
}
pause_it() { adb shell input keyevent KEYCODE_MEDIA_PAUSE; wait_for_state 2 || abort "Pause klappt nicht"; sleep 1; }
play_it() { adb shell input keyevent KEYCODE_MEDIA_PLAY; wait_for_state 3 || abort "Wiedergabe klappt nicht"; sleep 2; }

record() { # ok|FEHLER, Text
  printf '%-7s %s\n' "$1" "$2" | tee -a "$RESULTS"
}

# check <Name> <erwarteter Sprung in ms> <Befehl auf dem Gerät>: misst Position davor und danach.
check() {
  local name="$1" expected="$2" command="$3" before after from to playing delta tolerance
  playing="$(state)"
  before="$(position)"; from="$(uptime_ms)"
  adb shell "$command" > /dev/null
  sleep "${SETTLE:-3}"
  after="$(position)"; to="$(uptime_ms)"
  delta=$(( after - before ))
  tolerance=150
  if [ "$playing" = "3" ]; then
    # Während der Wiedergabe vergeht Zeit; Nachladen nach dem Sprung darf ein paar Sekunden kosten.
    delta=$(( delta - (to - from) ))
    tolerance=5000
  fi
  local line="$name: $before -> $after ms, Sprung $delta ms (erwartet $expected)"
  if [ "$delta" -ge $(( expected - tolerance )) ] && [ "$delta" -le $(( expected + tolerance )) ]; then
    record ok "$line"
  else
    record FEHLER "$line"
  fi
}

taps() { # Punkt, Anzahl: Gerätebefehl für schnelle Tipps hintereinander
  echo "for i in \$(seq 1 $2); do input tap $1; done"
}

# Alle Kombinationen für ein Paar ±30-Tasten. $1 Name, $2 Punkt „+30“, $3 Punkt „−30“.
check_pair() {
  pause_it
  # Direkt nach der Pause meldet die Sitzung eine bis zu etwa 0,2 s ältere Stelle als die, an der der Player
  # wirklich steht. Nach einem Sprung ist sie genau; erst dann wird auf 150 ms genau gemessen.
  adb shell "$(taps "$2" 1)"; sleep 2
  check "$1, Pause, +30 einzeln" 30000 "$(taps "$2" 1)"
  check "$1, Pause, +30 fünfmal schnell" 150000 "$(taps "$2" 5)"
  check "$1, Pause, −30 dreimal schnell" -90000 "$(taps "$3" 3)"
  check "$1, Pause, +30 und −30 im Wechsel" 0 "$(taps "$2" 1); $(taps "$3" 1); $(taps "$2" 1); $(taps "$3" 1)"
  play_it
  check "$1, Wiedergabe, +30 einzeln" 30000 "$(taps "$2" 1)"
  check "$1, Wiedergabe, +30 viermal schnell" 120000 "$(taps "$2" 4)"
  check "$1, Wiedergabe, −30 einzeln" -30000 "$(taps "$3" 1)"
  check "$1, Wiedergabe, −30 viermal schnell" -120000 "$(taps "$3" 4)"
  pause_it
}

read -r NEWEST OLDER CHAPTER <<< "$(curl -fsSL https://computerhof.github.io/24h-ki-podcast/index.json | python3 -c '
import json, sys
e = json.load(sys.stdin)["episodes"]
print(e[0]["id"], e[1]["id"], round(e[0]["chapters"][1]["start"] * 1000))')"
echo "Neueste Folge $NEWEST (Kapitel 2 ab $CHAPTER ms), davor $OLDER"

part() { [[ "$PARTS" == *" $1 "* ]]; }

open_episode() { # Kennung, true|false (abspielen) – wie das Tippen auf die Benachrichtigung
  adb shell am start -n "$MAIN" -a "$ACTION.OPEN_EPISODE" --es episode_id "$1" --ez play "$2" > /dev/null
}

echo "== Vorbereiten =="
adb install -r "$APK" > /dev/null
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n "$MAIN" > /dev/null
sleep 4
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales en
PLAY=""
for _ in $(seq 1 20); do
  sleep 3; dump_ui || continue
  PLAY="$(center_in "$PKG" "Play")"; [ -n "$PLAY" ] && break
done
[ -n "$PLAY" ] || abort "Kein Abspielknopf"
FORWARD="$(center_in "$PKG" "Forward 30 seconds")"
BACK="$(center_in "$PKG" "Back 30 seconds")"
[ -n "$FORWARD" ] && [ -n "$BACK" ] || abort "±30-Tasten nicht gefunden"

adb shell input tap $PLAY
wait_for_state 3 || abort "Wiedergabe startet nicht"
pause_it
# Abstand vom Anfang, damit auch die Sprünge zurück ganz hineinpassen.
adb shell "$(taps "$FORWARD" 8)"; sleep 3

if part player; then
echo "== Player =="
check_pair "Player" "$FORWARD" "$BACK"
adb exec-out screencap -p > "$OUT/01-player.png"

echo "== Anfang der Folge =="
adb shell "$(taps "$BACK" 40)"; sleep 3
NOW="$(position)"
if [ "$NOW" -le 100 ]; then record ok "Anfang: viele −30 enden bei $NOW ms"; else record FEHLER "Anfang: $NOW ms statt 0"; fi
check "Anfang, +30 dreimal schnell" 90000 "$(taps "$FORWARD" 3)"

echo "== Mini-Player (Archiv) =="
adb shell input tap $(find_or_abort "$PKG" "Archive"); sleep 2
MINI_FORWARD="$(find_or_abort "$PKG" "+30")"
MINI_BACK="$(find_or_abort "$PKG" "−30")"
check_pair "Mini-Player" "$MINI_FORWARD" "$MINI_BACK"
adb shell input tap $(find_or_abort "$PKG" "Player"); sleep 2

fi

if part aussendisplay; then
echo "== Außendisplay (748 × 870 Pixel) =="
adb shell wm size 748x870; adb shell wm density 320; sleep 6
FLIP_FORWARD="$(find_or_abort "$PKG" "Forward 30 seconds")"
FLIP_BACK="$(find_or_abort "$PKG" "Back 30 seconds")"
check_pair "Außendisplay" "$FLIP_FORWARD" "$FLIP_BACK"
adb exec-out screencap -p > "$OUT/02-aussendisplay.png"
adb shell wm size reset; adb shell wm density reset; sleep 5

fi

if part system; then
echo "== Medientasten (Kopfhörer) =="
adb shell input keyevent KEYCODE_HOME; sleep 2
keys() { echo "for i in \$(seq 1 $2); do input keyevent $1; done"; }
check "Taste Vorspulen, Pause, dreimal" 90000 "$(keys KEYCODE_MEDIA_FAST_FORWARD 3)"
check "Taste Zurückspulen, Pause, dreimal" -90000 "$(keys KEYCODE_MEDIA_REWIND 3)"
play_it
check "Taste Vorspulen, Wiedergabe, dreimal" 90000 "$(keys KEYCODE_MEDIA_FAST_FORWARD 3)"
check "Taste Zurückspulen, Wiedergabe, dreimal" -90000 "$(keys KEYCODE_MEDIA_REWIND 3)"
pause_it

echo "== Medienkarte =="
adb shell cmd statusbar expand-settings; sleep 4
CARD_FORWARD="$(find_or_abort "$SYSTEM_UI" "Forward 30 seconds" "30 Sekunden vor")"
CARD_BACK="$(find_or_abort "$SYSTEM_UI" "Back 30 seconds" "30 Sekunden zurück")"
check_pair "Medienkarte" "$CARD_FORWARD" "$CARD_BACK"
adb exec-out screencap -p > "$OUT/03-medienkarte.png"
adb shell cmd statusbar collapse; sleep 2

fi

if part auto; then
echo "== Android Auto (Prüf-App) =="
bash "$HERE/auto-probe/build.sh" "$OUT/auto-probe.apk"
adb install -r "$OUT/auto-probe.apk" > /dev/null
auto() { echo "am start -W -n $PROBE/probe.ProbeActivity --es target $PKG --es cmd $1 --ei n $2"; }
for mode in Pause Wiedergabe; do
  [ "$mode" = "Pause" ] || play_it
  check "Auto, $mode, Weiter einzeln" 30000 "$(auto next 1)"
  check "Auto, $mode, Weiter fünfmal" 150000 "$(auto next 5)"
  check "Auto, $mode, Zurück dreimal" -90000 "$(auto previous 3)"
  check "Auto, $mode, Lenkradtaste Weiter dreimal" 90000 "$(auto keynext 3)"
  check "Auto, $mode, Lenkradtaste Zurück dreimal" -90000 "$(auto keyprevious 3)"
  check "Auto, $mode, Zusatztaste +30 dreimal" 90000 "$(auto "$ACTION.FORWARD_30" 3)"
  check "Auto, $mode, Zusatztaste −30 zweimal" -60000 "$(auto "$ACTION.BACK_30" 2)"
done
pause_it

fi

if part start; then
echo "== Tipp gleich nach dem Start der Wiedergabe =="
# Die App ist beendet, die Folge liegt nicht im Player. „Abspielen“ setzt an der gemerkten Stelle fort;
# ein Tipp auf ±30 direkt danach – der Anfang der Datei lädt noch – muss von dieser Stelle aus zählen.
RESUME=240000
after_start() { # Name, erwarteter Sprung, Gerätebefehl für den Sprung, Wartezeit nach dem App-Start [, früh]
  local now delta note=""
  # Jedes Mal dieselbe Ausgangsstelle: ganz zurück, dann acht Mal +30.
  adb shell "$(taps "$BACK" 24)"; sleep 1; adb shell "$(taps "$FORWARD" 8)"; sleep 2
  [ "$(position)" = "$RESUME" ] || echo "Hinweis: Ausgangsstelle $(position) ms statt $RESUME ms"
  adb shell am force-stop "$PKG"; sleep 1
  adb shell "am start -W -n $MAIN; sleep $4; input tap $PLAY; $3" > /dev/null
  for _ in $(seq 1 12); do sleep 1; [ "$(state)" = "3" ] && break; done
  if [ "$(state)" != "3" ]; then
    # Ganz früh kann der Tipp auf „Abspielen“ noch vor der Oberfläche ankommen; dann zählt der Lauf nicht.
    if [ "${5:-}" = "früh" ]; then echo "ohne Wertung: $1 – „Abspielen“ kam vor der Oberfläche an ($(session))"; return; fi
    note=", Wiedergabe startet nicht ($(session))"
  else
    pause_it
  fi
  now="$(position)"; delta=$(( ${now:-0} - RESUME ))
  # Bis zur Pause vergehen einige Sekunden Wiedergabe.
  if [ -z "$note" ] && [ "$delta" -ge $(( $2 - 1000 )) ] && [ "$delta" -le $(( $2 + 15000 )) ]; then
    record ok "$1: $RESUME -> $now ms (erwartet ab $(( RESUME + $2 )))"
  else
    record FEHLER "$1: $RESUME -> ${now:-?} ms (erwartet ab $(( RESUME + $2 )))$note"
  fi
}
# So früh ist die App noch nicht mit dem Wiedergabedienst verbunden; die Tipps warten und laufen dann nacheinander.
# Mehrfach, weil ein Fehler hier an einer Millisekunde hängen kann (Lauf 53153098231: einer von vier).
for wait in 0.3 0.4 0.5 0.6 0.3 0.4 0.5 0.6 0.3 0.4 0.5 0.6; do
  after_start "Start (nach ${wait} s), Abspielen, sofort +30 zweimal" 60000 "$(taps "$FORWARD" 2)" "$wait" früh
done
grep -q "Start (nach 0\." "$RESULTS" || record FEHLER "Kein früher Tipp kam an – Vorsprung im Test anpassen"
for wait in 1 3; do
  after_start "Start (nach ${wait} s), Abspielen, sofort −30" -30000 "$(taps "$BACK" 1)" "$wait"
  after_start "Start (nach ${wait} s), Abspielen, sofort +30 zweimal" 60000 "$(taps "$FORWARD" 2)" "$wait"
done
after_start "Start, Abspielen, sofort Taste Vorspulen" 30000 "input keyevent KEYCODE_MEDIA_FAST_FORWARD" 3

echo "== Mini-Player, während der Player eine andere Folge zeigt =="
# So ist es nach einem Tipp auf „Neue Folge“: Die alte Folge liegt im Player, angezeigt wird die neue.
open_episode "$OLDER" true
wait_for_state 3 || abort "Ältere Folge startet nicht"
sleep 3; pause_it
adb shell input tap "$FORWARD"; sleep 2
BEFORE="$(title)"
open_episode "$NEWEST" false; sleep 2
adb shell input tap $(find_or_abort "$PKG" "Archive"); sleep 2
MINI_FORWARD="$(find_or_abort "$PKG" "+30")"
check "Mini-Player bei anderer angezeigter Folge, +30 zweimal" 60000 "$(taps "$MINI_FORWARD" 2)"
AFTER="$(title)"
echo "vorher: $BEFORE"; echo "nachher: $AFTER"
if [ "${BEFORE##*· }" = "${AFTER##*· }" ]; then
  record ok "Mini-Player lässt die geladene Folge im Player"
else
  record FEHLER "Mini-Player hat die Folge gewechselt: „$BEFORE“ -> „$AFTER“"
fi
adb exec-out screencap -p > "$OUT/04-mini-player.png"
fi

echo
echo "===== Ergebnis ====="
cat "$RESULTS"
echo "Befehle laut App:"; adb logcat -d -s KiPodcastPlayback | tail -n 15 || true
if adb logcat -d -b crash | grep -q "$PKG"; then abort "Die App ist abgestürzt"; fi
FAILED="$(grep -c '^FEHLER' "$RESULTS" || true)"
[ "$FAILED" = "0" ] || { echo "::error::$FAILED Sprünge falsch"; exit 1; }
echo "Alle Sprünge richtig."
