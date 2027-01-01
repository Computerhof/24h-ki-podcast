#!/usr/bin/env bash
# Prüft auf einem laufenden Emulator alle Wege, auf denen man 30 Sekunden vor- oder zurückspringt:
# Player, Mini-Player, Außendisplay (Fenster in dessen Größe), Medienkarte, Medientasten und Android
# Auto (über eine Prüf-App mit dessen Paketnamen, ci/auto-probe). Je Weg einzeln und mehrfach schnell
# hintereinander, in der Pause und während der Wiedergabe: n Tipps müssen n × 30 Sekunden ergeben.
# Dazu die Sonderfälle Anfang der Folge, Kapitelgrenze, Tipp gleich nach dem Start der Wiedergabe und
# Mini-Player, während im Player eine andere Folge angezeigt wird. Für Android Auto zusätzlich: Sprung
# gleich nach „Abspielen“ bei beendeter App, nach dem Antippen einer anderen Folge und bei langsamem oder
# kurz ausfallendem Netz. „autoverbunden“ prüft, dass Tasten des Systems (so kommen auch Bluetooth-Tasten an)
# 30 Sekunden springen, solange Android Auto verbunden ist, und sonst kapitelweise.
#
# Der Test bricht beim ersten Fehler nicht ab, sondern nennt am Ende alle. Braucht Internet.
#
# Aufruf: skip-test.sh <apk> <ausgabe-ordner> [teil …]
# Teile (unabhängig voneinander, ohne Angabe alle): player, aussendisplay, system, auto, start, autostart,
# autonetz, autoverbunden
set -euo pipefail

APK="$1"
OUT="$2"
shift 2
PARTS=" ${*:-player aussendisplay system auto start autostart autonetz autoverbunden} "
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

read -r NEWEST OLDER CHAPTER THIRD <<< "$(curl -fsSL https://computerhof.github.io/24h-ki-podcast/index.json | python3 -c '
import json, sys
e = json.load(sys.stdin)["episodes"]
print(e[0]["id"], e[1]["id"], round(e[0]["chapters"][1]["start"] * 1000), e[2]["id"])')"
echo "Neueste Folge $NEWEST (Kapitel 2 ab $CHAPTER ms), davor $OLDER"

part() { [[ "$PARTS" == *" $1 "* ]]; }

# Prüf-App mit dem Paketnamen von Android Auto (ci/auto-probe), einmal je Lauf gebaut.
PROBE_READY=""
probe_ready() {
  [ -n "$PROBE_READY" ] && return 0
  bash "$HERE/auto-probe/build.sh" "$OUT/auto-probe.apk"
  adb install -r "$OUT/auto-probe.apk" > /dev/null
  PROBE_READY=1
}
auto_seq() { echo "am start -W -n $PROBE/probe.ProbeActivity --es target $PKG --es cmds $1"; }

# Langsames Netz im Emulator: WLAN aus, damit die App über das simulierte Mobilfunknetz geht – nur dafür gilt die
# Drosselung des Emulators (`adb emu network …`). Im Auto ist es ohnehin Mobilfunk. Auf dem Rechner des Laufs
# wirkte tc nicht (Lauf 53164560045: gedrosselt so schnell wie ungedrosselt).
net_shape() { # aus | <Verzögerung in ms> <Rate in kbit/s>
  if [ "$1" = aus ]; then
    adb emu network speed full > /dev/null 2>&1 || true
    adb emu network delay none > /dev/null 2>&1 || true
    adb shell svc wifi enable || true
    sleep 5
    return 0
  fi
  adb emu network speed "$2:$2" | tr -d '\r' | grep -q OK || return 1
  adb emu network delay "$1:$1" | tr -d '\r' | grep -q OK || return 1
  adb shell svc data enable || true
  adb shell svc wifi disable || return 1
  # Ohne Mobilfunk gäbe es gar kein Netz: Der Abruf scheiterte sofort, statt langsam zu laufen (so im Lauf
  # 53165874247 gegen 0.5.3 – dort meldete sich das Mobilfunknetz des Emulators nicht). Das zählt nicht.
  for _ in $(seq 1 20); do
    if adb shell dumpsys connectivity | tr -d '\r' | grep -E 'NetworkAgentInfo' | grep -E 'CELLULAR|MOBILE' \
        | grep -v 'DISCONNECTED' | grep -q 'CONNECTED'; then
      sleep 3
      return 0
    fi
    sleep 1
  done
  echo "Kein Mobilfunknetz nach dem Abschalten des WLANs:"
  adb shell dumpsys connectivity | tr -d '\r' | grep -E 'NetworkAgentInfo' | cut -c1-200 || true
  return 1
}
# Wie weit die App voraus geladen hat (ms), 5 s nach einem Sprung um 30 s in der Pause.
buffer_ahead() {
  adb shell "$(auto_seq "$ACTION.FORWARD_30")" > /dev/null; sleep 5
  adb shell dumpsys media_session | python3 -c '
import re, sys
text = sys.stdin.read().replace("\r", "")
for block in re.split(r"(?=\bpackage=)", text):
    if block.startswith("package=" + sys.argv[1] + "\n"):
        m = re.search(r"position=(\d+), buffered position=(\d+)", block)
        if m: print(int(m[2]) - int(m[1])); break
' "$PKG"
}
trap 'net_shape aus; finish' EXIT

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
probe_ready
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

# ---------- Android Auto beim Laden, nach einem Kaltstart und bei schlechtem Netz ----------

# Stelle der neuesten Folge auf RESUME setzen: App neu starten, ganz zurück, dann acht Mal +30. Danach ist
# die Stelle gemerkt, auch über das Beenden der App hinaus.
reset_resume() {
  local attempt
  for attempt in 1 2 3; do
    adb shell am force-stop "$PKG"; sleep 1
    adb shell am start -W -n "$MAIN" > /dev/null; sleep $(( 2 + attempt ))
    # Ein Tipp legt die Folge in den Player; erst wenn sie geladen ist, zählen die Tipps auch in 0.5.3.
    adb shell input tap $BACK; sleep 3
    adb shell "$(taps "$BACK" 24)"; sleep 1; adb shell "$(taps "$FORWARD" 8)"; sleep 2
    [ "$(position)" = "$RESUME" ] && return 0
  done
  echo "Hinweis: Ausgangsstelle $(position) ms statt $RESUME ms"
}

pause_soft() { # anhalten, ohne den Test abzubrechen, wenn es nicht klappt
  adb shell input keyevent KEYCODE_MEDIA_PAUSE
  for _ in $(seq 1 10); do [ "$(state)" = "2" ] && break; sleep 1; done
  sleep 1
}

wait_playing() { # bis zu $1 Sekunden auf „spielt“ warten; gibt die gesehenen Zustände aus
  local seen=""
  for _ in $(seq 1 "$1"); do
    local s; s="$(state)"; seen="$seen ${s:--}"
    [ "$s" = "3" ] && break
    sleep 1
  done
  echo "$seen"
}

# Nach dem Befehl der Prüf-App: spielen lassen, anhalten, Abstand zu RESUME prüfen (wie after_start).
judge_from_resume() { # Name, erwarteter Sprung, Zustände
  local now delta note=""
  if [ "$(state)" != "3" ]; then note=", Wiedergabe startet nicht (Zustände$3; $(session))"; else pause_soft; fi
  now="$(position)"; delta=$(( ${now:-0} - RESUME ))
  if [ -z "$note" ] && [ "$delta" -ge $(( $2 - 1000 )) ] && [ "$delta" -le $(( $2 + 15000 )) ]; then
    record ok "$1: $RESUME -> $now ms (erwartet ab $(( RESUME + $2 )))"
  else
    record FEHLER "$1: $RESUME -> ${now:-?} ms (erwartet ab $(( RESUME + $2 )))$note"
  fi
}

cold_auto() { # Name, erwarteter Sprung ab RESUME, Befehlsfolge der Prüf-App
  reset_resume
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell am force-stop "$PKG"; sleep 1
  adb shell "$(auto_seq "$3")" > /dev/null
  judge_from_resume "$1" "$2" "$(wait_playing 15)"
}

if part autostart; then
probe_ready
RESUME=240000
echo "== Auto: App beendet, „Abspielen“ im Auto, gleich danach springen =="
# So ist es nach dem Einsteigen: Die App läuft nicht, Android Auto setzt die zuletzt gehörte Folge fort.
for wait in 0 300 1000; do
  cold_auto "Auto-Kaltstart, Abspielen, nach $wait ms Weiter zweimal" 60000 "play,wait:$wait,next,next"
  cold_auto "Auto-Kaltstart, Abspielen, nach $wait ms Zusatztaste +30 zweimal" 60000 \
    "play,wait:$wait,$ACTION.FORWARD_30,$ACTION.FORWARD_30"
  cold_auto "Auto-Kaltstart, Abspielen, nach $wait ms Lenkradtaste Weiter zweimal" 60000 \
    "play,wait:$wait,keynext,keynext"
done
cold_auto "Auto-Kaltstart, Abspielen, nach 300 ms Zurück" -30000 "play,wait:300,previous"

echo "== Auto: App vom System beendet (am kill), dann Abspielen und springen =="
reset_resume
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am kill "$PKG"; sleep 2
if [ -z "$(adb shell pidof "$PKG" | tr -d '\r')" ]; then
  adb shell "$(auto_seq "play,wait:300,next,next")" > /dev/null
  judge_from_resume "Auto nach am kill, Abspielen, nach 300 ms Weiter zweimal" 60000 "$(wait_playing 15)"
else
  record Info "am kill hat die App nicht beendet (Prozess läuft weiter) – Fall nicht geprüft"
fi

echo "== Auto: Abspielen, während die App die Folgenliste lädt (langsames Netz) =="
# Die Folgenliste wird neu geladen beim Start der App und stündlich im Hintergrund (SyncWorker). Hier startet
# sie die App; danach geht sie in den Hintergrund, und Android Auto setzt fort. Das Netz ist so langsam, dass
# der Abruf noch läuft, wenn die Tipps kommen; danach wird es wieder schnell.
slow_net() { # an|aus – 3 s Verzögerung je Richtung: Der Abruf der Folgenliste dauert dann deutlich länger
  if [ "$1" = an ]; then net_shape 3000 32; else net_shape aus; fi
}
for wait in 300 1000; do
  reset_resume
  adb shell am force-stop "$PKG"; sleep 1
  NAME="Auto-Abspielen, während die Folgenliste lädt, nach $wait ms Weiter zweimal"
  if ! slow_net an; then
    slow_net aus
    record FEHLER "$NAME: nicht auswertbar, langsames Netz ließ sich nicht herstellen"
    continue
  fi
  adb shell am start -W -n "$MAIN" > /dev/null; sleep 1
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell "$(auto_seq "play,wait:$wait,next,next")" > /dev/null
  sleep 2
  # Die Folge liegt im Zwischenspeicher: Sie muss im Player sein (spielt, puffert, pausiert), bevor der Abruf
  # der Liste endet. Ist sie es nicht, hat das Abspielen auf das Netz gewartet.
  LOADED="$(state)"
  slow_net aus
  SEEN="$(wait_playing 40)"
  case "$LOADED" in
    2|3|6) record ok "$NAME: Folge lag vor dem Ende des Abrufs im Player (Zustand $LOADED)" ;;
    *) record FEHLER "$NAME: Abspielen wartete auf den Abruf der Folgenliste (Zustand vor dem Netz: ${LOADED:-keine Sitzung})" ;;
  esac
  judge_from_resume "$NAME" 60000 "$SEEN"
done

echo "== Auto: andere Folge antippen, gleich danach springen =="
# Die Folgen sind auf diesem Emulator noch ungehört: Sie beginnen bei 0.
for pair in "$OLDER 300" "$THIRD 0"; do
  read -r id wait <<< "$pair"
  reset_resume
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell "$(auto_seq "media:ep:$id,wait:$wait,next,next")" > /dev/null
  seen="$(wait_playing 15)"
  [ "$(state)" = "3" ] && pause_soft
  now="$(position)"
  line="Auto: Folge $id antippen, nach $wait ms Weiter zweimal: ${now:-?} ms (erwartet ab 60000), $(title)"
  if [ -n "$now" ] && [ "$now" -ge 59000 ] && [ "$now" -le 75000 ] && [[ "$(title)" == *"$(date -d "$id" +%-d.%-m.%Y)"* ]]; then
    record ok "$line"
  else
    record FEHLER "$line (Zustände$seen)"
  fi
done
fi

# Wie check, aber während der Wiedergabe bei schlechtem Netz: Nach dem Sprung darf die Wiedergabe puffern.
# Gemessen wird nach dem Anhalten; dazwischen kann höchstens die vergangene Zeit dazugekommen sein.
auto_live() { # Name, erwarteter Sprung, Befehlsfolge der Prüf-App
  local before after from to delta seen=""
  before="$(position)"; from="$(uptime_ms)"
  adb shell "$(auto_seq "$3")" > /dev/null
  for _ in 1 2 3 4 5 6; do seen="$seen $(state)"; sleep 0.5; done
  pause_soft
  after="$(position)"; to="$(uptime_ms)"
  delta=$(( after - before ))
  local line="$1: $before -> $after ms, Sprung $delta ms (erwartet $2, vergangen $(( to - from )) ms, Zustände$seen)"
  if [ "$delta" -ge $(( $2 - 1500 )) ] && [ "$delta" -le $(( $2 + to - from + 1500 )) ]; then
    record ok "$line"
  else
    record FEHLER "$line"
  fi
  adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 3
}

if part autonetz; then
probe_ready
adb shell input keyevent KEYCODE_HOME; sleep 2

echo "== Auto bei langsamem Netz (32 kbit/s, 400 ms; das Audio braucht 48 kbit/s) =="
pause_soft
AHEAD="$(buffer_ahead)"
net_shape 400 32 || record FEHLER "Drosselung nicht möglich – die Fälle mit langsamem Netz zählen nicht"
record Info "Voraus geladen 5 s nach einem Sprung: ungedrosselt ${AHEAD:-?} ms, gedrosselt $(buffer_ahead) ms"
adb shell input keyevent KEYCODE_MEDIA_PLAY; wait_playing 30 > /dev/null
auto_live "Langsames Netz, Weiter einzeln" 30000 "next"
auto_live "Langsames Netz, Weiter dreimal" 90000 "next,next,next"
auto_live "Langsames Netz, Zusatztaste +30 zweimal" 60000 "$ACTION.FORWARD_30,$ACTION.FORWARD_30"
auto_live "Langsames Netz, Lenkradtaste Weiter zweimal" 60000 "keynext,keynext"
auto_live "Langsames Netz, Zurück zweimal" -60000 "previous,previous"
net_shape aus
sleep 5

echo "== Auto bei kurzem Netzausfall (Flugmodus 8 s) =="
[ "$(state)" = "3" ] || play_it
sleep 3
BEFORE="$(position)"; FROM="$(uptime_ms)"
adb shell cmd connectivity airplane-mode enable; sleep 2
adb shell "$(auto_seq "next,next,next,next")" > /dev/null
sleep 6
adb shell cmd connectivity airplane-mode disable
SEEN="$(wait_playing 40)"
if [ "$(state)" = "3" ]; then
  record Info "Nach dem Netzausfall spielt die Folge von selbst weiter (Zustände$SEEN)"
else
  record Info "Nach dem Netzausfall spielt die Folge nicht von selbst weiter (Zustände$SEEN); Abspielen von Hand"
  adb shell input keyevent KEYCODE_MEDIA_PLAY; wait_playing 20 > /dev/null
fi
pause_soft
AFTER="$(position)"; TO="$(uptime_ms)"; DELTA=$(( AFTER - BEFORE ))
LINE="Netzausfall, Weiter viermal: $BEFORE -> $AFTER ms, Sprung $DELTA ms (erwartet 120000, vergangen $(( TO - FROM )) ms)"
if [ "$DELTA" -ge 118500 ] && [ "$DELTA" -le $(( 120000 + TO - FROM + 1500 )) ]; then record ok "$LINE"; else record FEHLER "$LINE"; fi

echo "== Medientaste über die Mediensteuerung des Systems (so wie Bluetooth sie zustellt) =="
# Kein Auto-Absender: Das ist das Verhalten am Handy (Kapitel). Nur zur Auskunft, welcher Absender ankommt.
BEFORE="$(position)"
adb shell cmd media_session dispatch next; sleep 3
record Info "System-Taste Weiter: $BEFORE -> $(position) ms; App: $(adb logcat -d -s KiPodcastPlayback | tail -n 1 | sed 's/.*KiPodcastPlayback: //')"
fi

if part autoverbunden; then
probe_ready
curl -fsSL https://computerhof.github.io/24h-ki-podcast/index.json -o "$OUT/index.json"

car() { # verbunden|getrennt – wie Android Auto es meldet (ci/auto-probe/CarConnectionProvider.java)
  local value=0
  [ "$1" = verbunden ] && value=2
  adb shell content call --uri content://androidx.car.app.connection --method set --arg "$value" > /dev/null
  adb shell content query --uri content://androidx.car.app.connection | grep -q "CarConnectionState=$value" \
    || abort "Auto-Verbindung ließ sich nicht umschalten"
  sleep 2
}
# So stellt auch der Bluetooth-Dienst Tasten zu (AudioManager.dispatchMediaKeyEvent): über das System.
system_key() { echo "for i in \$(seq 1 $2); do cmd media_session dispatch $1; done"; }
probe() { echo "am start -W -n $PROBE/probe.ProbeActivity --es target $PKG --es cmds $1"; }

chapter_jump() { # next|previous: Abstand in ms bis zum Ziel nach den Hörbuch-Regeln, ab der jetzigen Stelle
  python3 - "$OUT/index.json" "$(position)" "$1" <<'PY'
import json, sys
starts = [round(c["start"] * 1000) for c in json.load(open(sys.argv[1]))["episodes"][0]["chapters"]]
now = int(sys.argv[2])
index = max(i for i, s in enumerate(starts) if s <= now)
if sys.argv[3] == "next":
    target = starts[index + 1]
else:
    target = starts[index] if now - starts[index] > 3000 else starts[max(index - 1, 0)]
print(target - now)
PY
}
logged() { # Name, erwarteter Befehl in der letzten Zeile des Protokolls („Über die App“)
  local line
  line="$(adb logcat -d -s KiPodcastPlayback | tail -n 1 | tr -d '\r' | sed 's/.*KiPodcastPlayback: //')"
  if [[ "$line" == *" $2 "* ]]; then record ok "$1, Protokoll: $line"; else record FEHLER "$1, Protokoll ohne „$2“: $line"; fi
}
thirty() { # Name, erwarteter Sprung, Gerätebefehl, erwarteter Befehl im Protokoll
  check "$1" "$2" "$3"
  logged "$1" "$4"
}
chapter() { # Name, next|previous, Gerätebefehl [, erwarteter Befehl im Protokoll]
  local jump; jump="$(chapter_jump "$2")"
  # Liegt das Ziel zufällig rund 30 Sekunden entfernt, wären beide Regeln nicht zu unterscheiden.
  if [ "${jump#-}" -gt 23000 ] && [ "${jump#-}" -lt 37000 ]; then
    adb shell input keyevent KEYCODE_MEDIA_FAST_FORWARD; sleep 3; jump="$(chapter_jump "$2")"
  fi
  check "$1" "$jump" "$3"
  [ -z "${4:-}" ] || logged "$1" "$4"
}
cold_play() { # App beenden, dann wie Android Auto „Abspielen“
  adb shell am force-stop "$PKG"; sleep 1
  adb shell "$(probe play)" > /dev/null
  wait_playing 20 > /dev/null; sleep 2
}

echo "== Nicht mit Android Auto verbunden: Kapitel =="
adb shell input keyevent KEYCODE_HOME; sleep 2
car getrennt
chapter "Nicht verbunden, System-Taste Weiter" next "$(system_key next 1)" "NEXT system"
adb shell input keyevent KEYCODE_MEDIA_FAST_FORWARD; sleep 3
chapter "Nicht verbunden, System-Taste Zurück" previous "$(system_key previous 1)" "PREVIOUS system"
chapter "Nicht verbunden, Kopfhörertaste Weiter" next "input keyevent KEYCODE_MEDIA_NEXT" "NEXT system"

echo "== Mit Android Auto verbunden: jeder Absender 30 Sekunden =="
car verbunden
for mode in Pause Wiedergabe; do
  [ "$mode" = "Pause" ] || play_it
  thirty "Verbunden, $mode, System-Taste Weiter" 30000 "$(system_key next 1)" "NEXT (Auto connected)"
  thirty "Verbunden, $mode, System-Taste Weiter dreimal" 90000 "$(system_key next 3)" "NEXT (Auto connected)"
  thirty "Verbunden, $mode, System-Taste Zurück zweimal" -60000 "$(system_key previous 2)" "PREVIOUS (Auto connected)"
  thirty "Verbunden, $mode, Kopfhörertaste Weiter" 30000 "input keyevent KEYCODE_MEDIA_NEXT" "NEXT (Auto connected)"
  thirty "Verbunden, $mode, Kopfhörertaste Zurück" -30000 "input keyevent KEYCODE_MEDIA_PREVIOUS" "PREVIOUS (Auto connected)"
  thirty "Verbunden, $mode, Android Auto Weiter" 30000 "$(probe next)" "NEXT (Auto)"
  thirty "Verbunden, $mode, Android Auto Zurück" -30000 "$(probe previous)" "PREVIOUS (Auto)"
done
pause_it

echo "== Kapiteltasten der App bleiben Kapiteltasten, auch verbunden =="
adb shell am start -W -n "$MAIN" > /dev/null; sleep 3
chapter "Verbunden, Kapiteltaste der App, nächstes" next "input tap $(find_or_abort "$PKG" "Next chapter")"
chapter "Verbunden, Kapiteltaste der App, voriges" previous "input tap $(find_or_abort "$PKG" "Previous chapter")"
adb shell input keyevent KEYCODE_HOME; sleep 2

echo "== Trennen und Verbinden während der Wiedergabe =="
play_it
car getrennt
chapter "Während der Wiedergabe getrennt, System-Taste Weiter" next "$(system_key next 1)" "NEXT system"
car verbunden
thirty "Während der Wiedergabe verbunden, System-Taste Weiter" 30000 "$(system_key next 1)" "NEXT (Auto connected)"
pause_it

echo "== Kaltstart =="
cold_play
thirty "Verbunden, Kaltstart, System-Taste Weiter" 30000 "$(system_key next 1)" "NEXT (Auto connected)"
thirty "Verbunden, Kaltstart, System-Taste Zurück" -30000 "$(system_key previous 1)" "PREVIOUS (Auto connected)"
pause_it
car getrennt
cold_play
chapter "Getrennt, Kaltstart, System-Taste Weiter" next "$(system_key next 1)" "NEXT system"
pause_it

echo "== Zustand unbekannt (Android Auto nicht installiert): Kapitel =="
adb uninstall "$PROBE" > /dev/null
adb shell am force-stop "$PKG"; sleep 1
adb shell am start -W -n "$MAIN" > /dev/null; sleep 4
adb shell input tap $PLAY; wait_for_state 3 || abort "Wiedergabe startet nicht"
pause_it
chapter "Zustand unbekannt, System-Taste Zurück" previous "$(system_key previous 1)" "PREVIOUS system"
fi

echo
echo "===== Ergebnis ====="
cat "$RESULTS"
echo "Befehle laut App:"; adb logcat -d -s KiPodcastPlayback | tail -n 15 || true
if adb logcat -d -b crash | grep -q "$PKG"; then abort "Die App ist abgestürzt"; fi
FAILED="$(grep -c '^FEHLER' "$RESULTS" || true)"
[ "$FAILED" = "0" ] || { echo "::error::$FAILED Sprünge falsch"; exit 1; }
echo "Alle Sprünge richtig."
