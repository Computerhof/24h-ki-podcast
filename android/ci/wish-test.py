#!/usr/bin/env python3
"""Test von „Mehr dazu“ auf einem laufenden Emulator, mit der Debug-APK und einem nachgebauten Briefkasten.

Der Server läuft auf diesem Rechner (127.0.0.1) und ist über `adb reverse` vom Emulator aus erreichbar; nur die
Debug-APK lässt sich dorthin umlenken. GitHub und das echte Repository werden nicht berührt, der Schlüssel ist
erfunden. Geprüft werden Einrichtung, alle Zustände des Knopfs, offline gemerkte Wünsche (auch wenn der Prozess
stirbt), 401/403 ohne Endlosschleife, das Außendisplay und dass der Schlüssel nirgends auftaucht.

Aufruf: wish-test.py <debug.apk> <ausgabe-ordner>
"""
import json
import os
import re
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

APK, OUT = sys.argv[1], sys.argv[2]
PKG = "io.github.computerhof.kipodcast.debug"
ACTIVITY = f"{PKG}/io.github.computerhof.kipodcast.ui.MainActivity"
DATA = f"/data/user/0/{PKG}"
PORT = 8899
MARK = "EMULATORTESTSCHLUESSEL"
KEY = "github_pat_" + MARK + "A1" * 20
COMMENTS = "/repos/Computerhof/podcast-wuensche/issues/1/comments"
COMMENT = "/repos/Computerhof/podcast-wuensche/issues/comments/"
WISHED, PLANNED, DONE = "Vertiefung gewünscht · zurücknehmen", "Vertiefung eingeplant", "Vertiefung erschienen"
SENDING, REJECTED = "Wird gesendet …", "Nicht angenommen · entfernen"
FAILED, FAILED_KEY = "Nicht gesendet · wiederholen", "Nicht gesendet · Schlüssel prüfen"
os.makedirs(OUT, exist_ok=True)


# ---------- Nachgebauter Briefkasten ----------

class Box:
    comments, requests, mode, next_id = [], [], "ok", 100


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass

    def reply(self, status, body=None):
        data = b"" if body is None else json.dumps(body).encode()
        self.send_response(status)
        self.send_header("github-authentication-token-expiration", "2027-12-31 10:00:00 UTC")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def handle_request(self):
        raw = self.rfile.read(int(self.headers.get("Content-Length") or 0)).decode()
        path = self.path.split("?")[0]
        Box.requests.append((self.command, path, raw))
        if Box.mode == "401" or self.headers.get("Authorization") != "Bearer " + KEY:
            return self.reply(401, {"message": "Bad credentials"})
        if self.command == "POST" and Box.mode in ("403", "422"):
            return self.reply(int(Box.mode), {"message": "Resource not accessible by personal access token"})
        if self.command == "GET" and path == COMMENTS:
            return self.reply(200, Box.comments)
        if self.command == "GET" and path == "/user":
            return self.reply(200, {"id": 7})
        if self.command == "POST" and path == COMMENTS:
            text = json.loads(raw)["body"]
            if not text:
                return self.reply(422, {"message": "Validation Failed"})
            Box.next_id += 1
            comment = {"id": Box.next_id, "body": text, "user": {"id": 7}, "reactions": {"eyes": 0, "rocket": 0, "confused": 0}}
            Box.comments.append(comment)
            return self.reply(201, comment)
        if self.command == "DELETE" and path.startswith(COMMENT):
            Box.comments[:] = [c for c in Box.comments if c["id"] != int(path[len(COMMENT):])]
            return self.reply(204)
        return self.reply(404, {"message": "Not Found"})

    do_GET = do_POST = do_DELETE = handle_request


def posts():
    """Gesendete Wünsche, ohne den leeren Probe-Kommentar vom Test des Schlüssels."""
    return [raw for method, _, raw in Box.requests if method == "POST" and json.loads(raw)["body"]]


# ---------- Gerät ----------

def adb(*args, binary=False, check=True):
    result = subprocess.run(["adb", *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=120)
    if check and result.returncode:
        raise RuntimeError(f"adb {args[0]} {args[1] if len(args) > 1 else ''}: {result.stdout[-500:]!r}")
    return result.stdout if binary else result.stdout.decode(errors="replace").replace("\r", "")


def shell(command, check=True):
    return adb("shell", command, check=check)


def shot(name):
    with open(f"{OUT}/{name}.png", "wb") as file:
        file.write(adb("exec-out", "screencap", "-p", binary=True))
    print("Bildschirmfoto:", name, flush=True)


def fail(message):
    print(f"::error::{message}", flush=True)
    try:
        print("Sichtbar:", " | ".join(name for name, _ in nodes()))
        print("Briefkasten:", [(m, p) for m, p, _ in Box.requests][-12:], Box.comments)
        shot("99-fehler")
        with open(f"{OUT}/logcat.txt", "wb") as file:
            file.write(adb("logcat", "-d", binary=True))
    finally:
        os._exit(1)


def nodes():
    """Alles Sichtbare mit Namen: (Text oder Beschreibung, Mitte)."""
    for _ in range(6):
        if "dumped" in shell("uiautomator dump /sdcard/ui.xml 2>&1", check=False):
            try:
                found = []
                for node in ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml", binary=True)).iter("node"):
                    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds")))
                    for name in {node.get("text"), node.get("content-desc")} - {"", None}:
                        found.append((" ".join(name.split()), ((x1 + x2) // 2, (y1 + y2) // 2)))
                return found
            except ET.ParseError:
                pass
        time.sleep(1)
    return []


def find(text, exact=True):
    return next((center for name, center in nodes() if (name == text if exact else text in name)), None)


def wait_for(text, seconds=20, exact=True):
    end = time.time() + seconds
    while time.time() < end:
        center = find(text, exact)
        if center:
            return center
        time.sleep(1)
    return None


def size():
    return tuple(map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1]))


def swipe(up=True):
    width, height = size()
    a, b = (80, 62) if up else (62, 80)
    shell(f"input swipe {width // 2} {height * a // 100} {width // 2} {height * b // 100} 600")
    time.sleep(1)


def scroll_to(text, exact=True):
    for up in (True, False):
        for _ in range(12):
            center = find(text, exact)
            if center:
                return center
            swipe(up)
    fail(f"„{text}“ nicht gefunden")


def tap(text, exact=True):
    x, y = scroll_to(text, exact)
    shell(f"input tap {x} {y}")
    time.sleep(2)


def expect(text, why, seconds=20, exact=True):
    if not wait_for(text, seconds, exact):
        fail(f"{why}: „{text}“ erscheint nicht")
    print(f"{why}: in Ordnung", flush=True)


def resize(window, density):
    shell(f"wm size {window}")
    shell(f"wm density {density}")
    time.sleep(5)


def launch():
    shell(f"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {ACTIVITY}")
    time.sleep(3)


def enter_key(text):
    """Trägt den Schlüssel ein (ersetzt Vorhandenes) und tippt „Testen und speichern“."""
    tap("Schlüssel (github_pat_…)")
    shell("input keycombination 113 29")  # Strg+A
    shell("input keyevent 67")
    shell(f"input text {text}")
    time.sleep(1)
    if text in " ".join(name for name, _ in nodes()):
        fail("Der Schlüssel steht lesbar im Eingabefeld")
    if "mInputShown=true" in shell("dumpsys input_method"):
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
    tap("Testen und speichern")


def button(label, chapter):
    return f"{label}: {chapter}"


def main():
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()

    adb("root")
    adb("wait-for-device")
    time.sleep(3)
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")
    adb("logcat", "-G", "16M", check=False)
    resize("1080x2640", 450)
    adb("install", APK)
    shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    shell(f"run-as {PKG} sh -c 'mkdir -p files && echo http://127.0.0.1:{PORT} > files/wish-test-endpoint'")
    launch()
    if not wait_for("Abspielen", 60):
        fail("Folgenliste nicht geladen")

    episodes = json.loads(shell(f"cat {DATA}/files/cache/index.json"))["episodes"]
    episode = max(episodes, key=lambda item: item["id"])
    titles = [" ".join(chapter["title"].split()) for chapter in episode["chapters"]]
    first, second, third, fourth = titles[1:5]

    def wish_body(index):
        return json.dumps({"v": 1, "folge": episode["id"], "kapitel": index}, separators=(",", ":"))

    print("== 1. Knopf an jedem Thema, nicht an Intro und Ausblick ==", flush=True)
    seen = set()
    for _ in range(14):
        seen |= {name for name, _ in nodes()}
        swipe()
    for index, title in enumerate(titles):
        offered = index > 0 and not title.startswith(("Ausblick", "Intro"))
        if title not in " ".join(seen):
            fail(f"Kapitel „{title}“ nicht gesehen")
        if (button("Mehr dazu", title) in seen) != offered:
            fail(f"Kapitel {index} „{title}“: Knopf erwartet: {offered}")
    scroll_to(button("Mehr dazu", first))
    shot("01-kapitel-mehr-dazu")

    print("== 2. Ohne Schlüssel zur Einrichtung ==", flush=True)
    tap(button("Mehr dazu", first))
    expect("Themenwünsche", "Ohne Schlüssel führt „Mehr dazu“ zur Einrichtung")
    if Box.requests:
        fail("Ohne Schlüssel darf nichts gesendet werden")
    shot("02-einrichtung")
    scroll_to("Testen und speichern")
    shot("03-einrichtung-eingabe")
    enter_key("ghp_" + "A" * 36)
    expect("Das ist ein klassischer Schlüssel", "Klassischer Schlüssel abgelehnt", exact=False)
    if Box.requests:
        fail("Ein klassischer Schlüssel darf das Gerät nicht verlassen")
    shot("04-klassischer-schluessel")
    Box.mode = "403"
    enter_key(KEY)
    expect("Der Schlüssel hat zu wenig Rechte", "Schlüssel nur zum Lesen abgelehnt", exact=False)
    shot("05-zu-wenig-rechte")
    Box.mode = "ok"
    enter_key(KEY)
    expect("Läuft ab am 31.12.2027.", "Schlüssel gespeichert, Ablaufdatum genannt")
    if Box.comments:
        fail("Der Test des Schlüssels hat einen Kommentar hinterlassen")
    time.sleep(4)
    shot("06-eingerichtet")

    print("== 3. Wünschen und zurücknehmen ==", flush=True)
    tap("Player")
    tap(button("Mehr dazu", first))
    expect(button(WISHED, first), "Gewünscht")
    if [c["body"] for c in Box.comments] != [wish_body(1)]:
        fail(f"Kommentar entspricht nicht dem Vertrag: {Box.comments}")
    shot("07-gewuenscht")
    tap(button(WISHED, first))
    expect(button("Mehr dazu", first), "Zurückgenommen")
    if Box.comments:
        fail("Der Kommentar wurde nicht gelöscht")

    print("== 4. Offline gemerkt, Prozess beendet, später gesendet ==", flush=True)
    shell("cmd connectivity airplane-mode enable")
    time.sleep(5)
    before = len(Box.requests)
    tap(button("Mehr dazu", first))
    expect(button(SENDING, first), "Offline gemerkt")
    shot("08-offline-wird-gesendet")
    time.sleep(5)
    if len(Box.requests) != before:
        fail("Offline wurde trotzdem gesendet")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(3)
    shell(f"kill -9 $(pidof {PKG})")
    shell("cmd connectivity airplane-mode disable")
    end = time.time() + 120
    while time.time() < end and not Box.comments:
        time.sleep(2)
    if [c["body"] for c in Box.comments] != [wish_body(1)]:
        fail(f"Der offline gemerkte Wunsch kam nicht genau einmal an: {Box.comments}")
    print("Von selbst nachgeholt, ohne die App zu öffnen: in Ordnung", flush=True)
    launch()
    scroll_to(button(WISHED, first))

    print("== 5. Rückmeldungen ==", flush=True)
    Box.comments[0]["reactions"]["eyes"] = 1
    tap(button("Mehr dazu", second))
    expect(button(PLANNED, first), "Eingeplant", exact=False)
    shot("09-eingeplant")
    count = len(Box.comments)
    tap(button(PLANNED, first), exact=False)
    time.sleep(3)
    if len(Box.comments) != count:
        fail("Ein eingeplanter Wunsch wurde gelöscht")
    Box.comments[0]["reactions"]["rocket"] = 1
    Box.comments[1]["reactions"]["confused"] = 1
    Box.mode = "422"
    tap(button("Mehr dazu", third))
    expect(button(FAILED, third), "Fehler mit Wiederholen")
    shot("10-nicht-gesendet-wiederholen")
    scroll_to(button(DONE, first), exact=False)
    scroll_to(button(REJECTED, second))
    shot("11-erschienen-und-abgelehnt")
    Box.mode = "ok"
    tap(button(FAILED, third))
    expect(button(WISHED, third), "Wiederholt")
    bodies = [c["body"] for c in Box.comments]
    if bodies != [wish_body(1), wish_body(2), wish_body(3)]:
        fail(f"Doppelt oder falsch gesendet: {bodies}")

    print("== 6. Große Schrift, quer, Außendisplay ==", flush=True)
    shell("settings put system font_scale 1.5")
    time.sleep(4)
    scroll_to(button(WISHED, third))
    shot("12-grosse-schrift")
    shell("settings put system font_scale 1.0")
    resize("2640x1080", 450)
    shot("13-quer")
    resize("748x870", 320)
    for view in ("Player", "Kapitel", "Einstellungen"):
        tap(view)
        names = [name for name, _ in nodes()]
        if any("Mehr dazu" in name or "Vertiefung" in name or name == "Themenwünsche" for name in names):
            fail(f"Außendisplay, {view}: „Mehr dazu“ wird angeboten")
        shot(f"14-aussendisplay-{view.lower()}")
    resize("1080x2640", 450)
    shot("15-einstellungen")
    tap("Player")

    print("== 7. 401: verständlich und ohne Endlosschleife ==", flush=True)
    Box.mode = "401"
    before = len(Box.requests)
    tap(button("Mehr dazu", fourth))
    expect(button(FAILED_KEY, fourth), "Abgelaufener Schlüssel")
    shot("16-schluessel-pruefen")
    time.sleep(40)
    shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    launch()
    time.sleep(5)
    if len(Box.requests) - before != 1:
        fail(f"{len(Box.requests) - before} Anfragen mit einem abgelaufenen Schlüssel statt einer")
    tap(button(FAILED_KEY, fourth))
    expect("GitHub nimmt den Schlüssel nicht an", "Erklärung auf der Seite", exact=False)
    shot("17-abgelaufen")
    tap("Zurück")
    expect("Schlüssel abgelaufen oder ungültig", "Hinweis in der Übersicht")
    shot("18-uebersicht-abgelaufen")
    Box.mode = "ok"
    tap("Themenwünsche")
    enter_key(KEY)
    expect("Läuft ab am 31.12.2027.", "Neuer Schlüssel gespeichert")
    end = time.time() + 30
    while time.time() < end and len(Box.comments) < 4:
        time.sleep(1)
    if [c["body"] for c in Box.comments][3:] != [wish_body(4)]:
        fail("Der liegengebliebene Wunsch wurde nicht nachgeholt")

    print("== 8. Der Schlüssel taucht nirgends auf ==", flush=True)
    if shell(f"grep -rl {MARK} {DATA} /data/user_de/0/{PKG} /sdcard/Android/data/{PKG} 2>/dev/null", check=False).strip():
        fail("Der Schlüssel liegt unverschlüsselt in den App-Daten")
    if f"{DATA}/no_backup/wishes/key" not in shell(f"ls {DATA}/no_backup/wishes/key", check=False):
        fail("Die verschlüsselte Datei liegt nicht in no_backup")
    for name, output in {
        "Systemprotokoll": adb("logcat", "-d", "-b", "all"),
        "Aktivitäten": shell("dumpsys activity activities; dumpsys activity processes"),
        "Aufträge": shell("dumpsys jobscheduler"),
        "Zwischenablage": shell("dumpsys clipboard", check=False),
        "Oberfläche": shell(f"dumpsys activity {PKG}", check=False),
    }.items():
        if MARK in output:
            line = next(line for line in output.splitlines() if MARK in line)
            fail(f"{name}: Der Schlüssel steht darin: {line.replace(KEY, '<SCHLUESSEL>')[:300]}")
        print(f"{name} ({len(output)} Zeichen): kein Schlüssel", flush=True)

    print("== 9. Schlüssel entfernen ==", flush=True)
    tap("Schlüssel entfernen")
    shot("19-entfernen")
    tap("Entfernen")
    expect("Testen und speichern", "Wieder in der Einrichtung") if find("Testen und speichern") else scroll_to("Testen und speichern")
    if "No such file" not in shell(f"ls {DATA}/no_backup/wishes/key 2>&1", check=False):
        fail("Die Datei mit dem Schlüssel ist noch da")
    tap("Player")
    scroll_to(button("Mehr dazu", first))

    if PKG in adb("logcat", "-d", "-b", "crash"):
        fail("Die App ist abgestürzt")
    with open(f"{OUT}/logcat.txt", "wb") as file:
        file.write(adb("logcat", "-d", binary=True))
    print(f"Test von „Mehr dazu“ bestanden ({len(posts())} Wünsche gesendet, {len(Box.comments)} im Briefkasten).", flush=True)


try:
    main()
except Exception as error:  # noqa: BLE001 – jeder Fehler soll Bild und Protokoll hinterlassen
    fail(f"{type(error).__name__}: {error}")
