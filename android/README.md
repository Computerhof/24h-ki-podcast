# 24h KI Podcast – Android-App

Native Android-App für den [24h KI-Podcast](../README.de.md): Kotlin, Jetpack Compose und AndroidX Media3.
Sie wird nicht über einen Store verteilt, sondern als signierte APK über die GitHub-Releases dieses Repositorys.

- Mindestversion: Android 14 (API 34)
- Oberfläche: Deutsch, auf Wunsch Englisch (die Folgen selbst gibt es nur auf Deutsch). Die App folgt nicht
  von selbst der Sprache des Telefons: Ohne eigene Wahl gilt Deutsch. Umstellen unter Einstellungen →
  Darstellung, Sprache, Widget (Deutsch, English, „Wie das Gerät“) oder in den System-Einstellungen der App
- Version: steht in den Einstellungen unter „Über die App“; Änderungen in [`CHANGELOG.md`](CHANGELOG.md)

## Was die App kann

| Hören | Lesen & Navigation | Archiv & Offline |
|---|---|---|
| ±30 s und −10 s springen, Kapitel vor/zurück wie im Hörbuch | Kapitel mit Marken auf der Zeitleiste | Suche nach Thema, Firma oder Datum, akzent- und umlauttolerant (samt `suche.json`) |
| Tempo von 0,8× bis 2× | **Synchrones Mitlesen:** der gesprochene Satz ist hervorgehoben, ein Satz antippen springt dorthin | Filter: alle / ungehört / angefangen / gehört |
| Gemerkte Position je Folge | Suche im Skript | Monate zum Auf- und Zuklappen, Fortschritt je Folge |
| Schlaf-Timer (10/20/30 Minuten oder Kapitelende) | Shownotes mit allen Quellen | Als gehört / ungehört markieren, Hörstatistik |
| „Danach: nächste ungehörte“ | Mini-Player in Archiv und Einstellungen | **Neue Folgen automatisch im WLAN laden**, alte nach Einstellung aufräumen |
| Sperrbildschirm, Bluetooth, Headset | **Android Auto** mit Browse-Baum | Leise Benachrichtigung bei neuer Folge (ohne Ton, ohne Push-Dienst, abschaltbar) |
| **Faltbare Geräte:** kompakte Ansicht für das Außendisplay, Flex-Modus | Auf- und Zuklappen ohne Unterbrechung | Geteilter Bildschirm und Querformat |
| **„Mehr dazu“:** zu einem Thema eine Vertiefung in einer der nächsten Folgen wünschen | | |

## Einstellungen

Die Startseite zeigt sieben Gruppen mit ihrem aktuellen Stand; ein Tipper öffnet die Seite dazu:

| Gruppe | Inhalt |
|---|---|
| **Downloads** | automatisch laden, nur im WLAN, wie viele bleiben, Speicherplatz, alle löschen |
| **Neue Folgen** | Meldung an/aus, letzte Prüfung, „Jetzt prüfen“ |
| **Wiedergabe & Android Auto** | „Danach: nächste ungehörte“; Einrichtung und Tasten im Auto |
| **Themenwünsche** | „Mehr dazu“ einrichten: Schlüssel eintragen, prüfen, ersetzen, entfernen; Ablaufdatum (nicht auf dem Außendisplay) |
| **Darstellung, Sprache, Widget** | Farben des Geräts, Sprache, Widget anlegen |
| **App-Update** | Stand, suchen, laden, installieren, automatisch laden; auf Samsung der Weg zum Auto Blocker |
| **Über die App** | Version, Web-Player, Quelltext; Diagnose: letzte Befehle der Mediensteuerung, Fenster und Display |

Längere Erklärungen klappen erst nach dem Antippen auf. „Zurück“ (Taste, Geste oder Pfeil) führt zur Startseite und von
dort zum Player; ein Tipper auf „Einstellungen“ in der Leiste unten führt ebenfalls zur Startseite. Die Regeln dafür
stehen in `SettingsNavigation` (`core`), die Seiten in `ui/SettingsPages.kt`.

## Mehr dazu (Themenwünsche)

„Mehr dazu“ steht an jedem Kapitel der Kapitelliste und im Player zum laufenden Kapitel. Ein Tipp wünscht eine
Vertiefung: Eine der nächsten Folgen bekommt dann als letztes Kapitel 5 bis 10 Minuten zu diesem Thema. Für Kapitel 0,
„Intro …“ und „Ausblick …“ gibt es den Knopf nicht, ebenso wenig in Android Auto und in der kompakten Ansicht
(Außendisplay, sehr kleine Fenster).

| Anzeige | Bedeutung | Ein Tipp |
|---|---|---|
| Mehr dazu | nicht gewünscht | wünscht |
| Wird gesendet … | gemerkt; geht raus, sobald eine Verbindung besteht | nimmt zurück |
| Vertiefung gewünscht · zurücknehmen | liegt im Briefkasten | nimmt zurück |
| Vertiefung eingeplant / erschienen | vom Nachtlauf übernommen / in einer Folge enthalten | – |
| Nicht angenommen · entfernen | der Nachtlauf hält den Wunsch für ungültig | entfernt ihn |
| Nicht gesendet · wiederholen | nach fünf Versuchen oder einer unerwarteten Antwort aufgegeben | versucht es erneut |
| Nicht gesendet · Schlüssel prüfen | der Schlüssel ist abgelaufen oder hat zu wenig Rechte | führt zur Einrichtung |

### Briefkasten

Es gibt keinen Server: Die Wünsche liegen als Kommentare im **privaten** Repository `Computerhof/podcast-wuensche`, am
festen Eintrag (Issue) Nr. 1. Der Laptop, der die Folgen baut, holt sie dort täglich um 00:00 Uhr (Europe/Berlin) ab –
einen pro Nacht, den ältesten zuerst. Das Format ist ein Vertrag mit ihm und steht in `TopicWish` (`core`):

- Ein Wunsch ist ein Kommentar mit genau `{"v":1,"folge":"JJJJ-MM-TT","kapitel":n}`; `n` ist die Stelle in
  `chapters/<folge>.json`, gezählt ab 0. Keine weiteren Felder, kein freier Text, nie ein neuer Eintrag.
- Rückmeldung über Reaktionen am Kommentar: 👀 `eyes` = eingeplant, 🚀 `rocket` = erledigt, 😕 `confused` = ungültig.
- Zurücknehmen löscht den eigenen Kommentar, solange weder 👀 noch 🚀 daran ist.

Die App merkt sich, was der Nutzer will, und gleicht es mit dem Briefkasten ab (`WishSync`, ausgeführt vom
`WishWorker`). Jeder Lauf liest zuerst alle Kommentare und sendet nur, was fehlt. Deshalb entsteht auch dann nichts
doppelt, wenn die Antwort auf ein Senden verloren ging oder der Prozess dabei beendet wurde. Beim Öffnen sieht die App
höchstens alle 15 Minuten nach, was aus den Wünschen wurde. Zwischen Nachsehen und Löschen liegt ein Augenblick: Plant
der Nachtlauf genau dann ein, wird der Kommentar trotzdem gelöscht.

### Einrichten

Einstellungen → Themenwünsche führt Schritt für Schritt hin. Nötig ist ein **fein abgestufter** GitHub-Schlüssel
(„fine-grained personal access token“) des Kontos `Computerhof`: nur das Repository `podcast-wuensche`, nur
„Issues: Read and write“, Ablauf höchstens ein Jahr. „GitHub-Seite öffnen“ trägt Name, Besitzer, Ablauf und Recht schon
ein; das Repository muss man dort selbst auswählen. Für alle anderen ist die Funktion ohne Nutzen, weil nur dieses Konto
Zugriff auf das Repository hat.

„Testen und speichern“ liest den Briefkasten und prüft das Schreibrecht mit einem **leeren** Kommentar: Mit
Schreibrecht lehnt GitHub ihn als unvollständig ab (422), ohne mit 403. Angelegt wird dabei nichts.

### Umgang mit dem Schlüssel

- Angenommen wird nur, was mit `github_pat_` beginnt. Klassische Schlüssel (`ghp_…`) lehnt die App ab, ohne sie zu senden:
  Sie gelten für alle Repositorys des Kontos.
- Er geht nur an `https://api.github.com`; Weiterleitungen werden nicht verfolgt (`GitHubWishMailbox`). Eine andere
  Adresse lässt sich nicht einstellen. Nur die Debug-APK kann für Tests auf `127.0.0.1` umgelenkt werden.
- Gespeichert ist er mit AES-256-GCM, verschlüsselt mit einem Schlüssel aus dem Android Keystore
  (`KeystoreSecretBox`), der das Gerät nicht verlässt. Die Datei liegt in `no_backup` und ist von Sicherung und
  Geräteübertragung ausgenommen (`res/xml/data_extraction_rules.xml`). Auf einem neuen Telefon trägt man ihn neu ein.
- Er steht in keinem Protokoll, keiner Fehlermeldung, keiner Diagnose und wird nie in die Zwischenablage gelegt. Das
  Eingabefeld zeigt nur Punkte, auch Bedienungshilfen, lässt sich
  nicht kopieren und bietet sich keinem Passwortmanager an.
- Bei 401 oder 403 hört die App auf zu fragen, bis ein neuer Schlüssel eingetragen ist.
- „Schlüssel entfernen“ löscht ihn samt Wunschliste vom Gerät. Ungültig wird er erst, wenn man ihn auch auf GitHub
  löscht – das ist auch der Weg, wenn das Telefon verloren geht.

> **Unbestätigt:** Mit einem echten Schlüssel gegen GitHub wurde nicht geprüft, sondern gegen einen nachgebauten Server.
> Aus der [GitHub-Doku](https://docs.github.com/en/rest/issues/comments) stammen Adressen, Status und Reaktionen. Nicht
> dokumentiert und damit offen sind: das Format des Ablaufdatums in der Antwort (ist es anders, fehlt nur die Anzeige),
> dass ein fehlendes Schreibrecht vor dem leeren Text bemängelt wird (sonst fällt es erst beim ersten Wunsch auf) und
> dass `GET /user` mit diesem Schlüssel ohne weiteres Recht geht (nötig zum Zurücknehmen).

## Widget, Schnelleinstellungen, Kurzbefehle und Farben

- **Widget für den Startbildschirm:** zeigt die Folge, das laufende Kapitel und den Fortschritt und hat drei
  Tasten – Kapitel zurück, Wiedergabe/Pause, nächstes Kapitel. Ein Tipper auf den Text öffnet die App.
  Einstellungen → Darstellung, Sprache, Widget → „Widget auf den Startbildschirm legen“ (der Startbildschirm fragt nach); von Hand:
  lange auf eine freie Stelle des Startbildschirms drücken, „Widgets“, „24h KI Podcast“. Gezeigt wird die Folge,
  die ein Tipper auf „Abspielen“ starten würde (`WidgetRules` in `core`): die im Player, sonst die zuletzt
  gehörte, sonst die nächste ungehörte, sonst die neueste. Der Fortschritt ist der Stand vom letzten Wechsel
  (Wiedergabe/Pause, Kapitel, neue Folge) – er läuft nicht sekundengenau mit.
- **Kachel „KI-Podcast“** für die Schnelleinstellungen: Die Schnelleinstellungen ganz aufziehen, auf den Stift
  („Bearbeiten“) tippen und die Kachel nach oben ziehen. Ein Tipper spielt weiter oder hält an – auch wenn die
  App nicht läuft. Liegt keine Folge im Player, beginnt die zuletzt gehörte (wenn sie nicht zu Ende ist), sonst
  die nächste ungehörte, sonst die neueste.
- **Kurzbefehle:** Das App-Symbol lange drücken – „Weiterhören“ spielt dort weiter, wo man war, „Neueste Folge“
  spielt die neueste Folge.
- **Farben des Geräts (Material You):** Die App übernimmt die Farben, die Android aus dem Hintergrundbild
  ableitet; sie bleibt dabei dunkel. Unter Einstellungen → Darstellung, Sprache, Widget lässt sich das
  abschalten, dann gelten
  die Farben der Podcast-Seite (dunkel, Akzent Orange).

Widget und Kachel steuern die Wiedergabe nicht selbst: Sie schicken dem Wiedergabedienst einen Befehl
(`PlaybackRemote` → `COMMAND_TOGGLE`, Kapitelbefehle), und der entscheidet, was zu tun ist.

> **Unbestätigt:** Auf dem Emulator (Android 14) startet die Kachel die Wiedergabe auch, wenn die App nicht
> läuft. Ob One UI das auf einem Galaxy genauso zulässt (Start eines Vordergrunddienstes aus der Kachel), wurde
> nicht auf einem Gerät geprüft. Dasselbe gilt für das Widget: geprüft ist es auf dem Startbildschirm des
> Emulators (Launcher3), nicht auf One UI. Ein Widget für das Außendisplay eines Galaxy Z Flip gibt es nicht –
> Samsung hat die Schnittstelle dafür nicht öffentlich dokumentiert.

## „Weiter“ und „Zurück“

Die Tasten verhalten sich wie in einem Hörbuch – in der App und genauso in der Mediensteuerung des Systems, also
ohne die App zu öffnen: Medienkarte in den Schnelleinstellungen und in der Benachrichtigung, Sperrbildschirm,
Tasten am Bluetooth-Kopfhörer:

| Taste | Wirkung |
|---|---|
| **Weiter** | Anfang des nächsten Kapitels. Im letzten Kapitel ist die Folge zu Ende: Mit „Danach: nächste ungehörte“ läuft die nächste Folge an, sonst bleibt die Wiedergabe am Ende stehen. Die Folge gilt dann als gehört. |
| **Zurück** | Mehr als drei Sekunden im Kapitel: an dessen Anfang. Sonst ins vorige Kapitel; im ersten Kapitel an den Anfang der Folge. |

Hat eine Folge keine Kapitel, springen beide Tasten 30 Sekunden. Medienkarte, Sperrbildschirm und Auto zeigen
als Titel das laufende Kapitel und darunter die Kapitelmarke, zum Beispiel „Kapitel 3/7 · Donnerstag, 17.12.2026“.
Die Medienkarte hat neben „Weiter“ und „Zurück“ zwei eigene Tasten für 30 Sekunden vor und zurück; die Tasten
„Vorspulen“/„Zurückspulen“ eines Kopfhörers springen ebenfalls 30 Sekunden.

Jeder Tipp auf ±30 zählt, auch mehrere schnell hintereinander und auch, während die Folge noch lädt. Media3 meldet
Spulen in dieser Zeit als „nicht möglich“ und verwirft `seekTo(position)` ohne Fehler; die App springt deshalb über
den Index des Eintrags (`PodcastViewModel.seek`), und `ChapterPlayer` bietet der Mediensitzung das Spulen an, sobald
eine Folge im Player liegt.

Nur im Auto (**Android Auto**) gilt eine andere Belegung, siehe [Android Auto](#android-auto).

Die Regeln stehen an einer Stelle (`ChapterNavigation` und `RemoteSkip` in `core`, mit Unit-Tests) und werden
vom Wiedergabedienst ausgeführt; die Tasten der App schicken ihm nur den Befehl. `RemoteSkip` entscheidet nach
Absender und Verbindung: Von Android Auto und, solange es verbunden ist, auch von jedem anderen springt jeder Druck
30 Sekunden. Ohne Verbindung bekommen alle anderen – System-UI, Benachrichtigung, Kopfhörer, Uhr, unbekannte
Absender – die Kapitel-Sprünge.

### Wenn die Tasten des Systems nicht tun, was sie sollen

**Einstellungen → Über die App → „Letzte Befehle der Mediensteuerung“** zeigt die letzten acht Befehle, die von
außerhalb der App kamen (der neueste zuerst, seit dem Start der App; die Liste wird nicht gespeichert), zum
Beispiel:

```
07:46:03 +30 system 0:51 -> 30 s
07:45:52 PREVIOUS system [MEDIA_PREVIOUS com.android.bluetooth] 0:58 -> 0:49
07:45:40 NEXT system 0:12 -> 0:49
```

| Spalte | Bedeutung |
|---|---|
| Befehl | `NEXT`/`PREVIOUS` = „Weiter“/„Zurück“ (kapitelweise), mit `(Auto)` von Android Auto und mit `(Auto connected)` von einem anderen Absender, während Android Auto verbunden ist (beide 30 Sekunden statt Kapitel); `+30`/`-30` = die 30-Sekunden-Tasten und Vor-/Zurückspulen |
| Absender | `system` = Medienkarte, Sperrbildschirm, Benachrichtigung oder Medientaste (Media3 führt sie alle unter demselben Controller aus); sonst das Paket der App, die den Befehl schickte. In eckigen Klammern steht bei einer Medientaste, welche es war und von wem sie kam |
| Sprung | von → nach; `END` = Folge zu Ende, `30 s` = 30 Sekunden vor bzw. zurück |

Erscheint nach einem Tastendruck **keine** Zeile, hat das System der App nichts geschickt – dann liegt es an der
Oberfläche des Geräts und nicht an der Belegung in der App. Dieselben Zeilen stehen im Systemprotokoll:
`adb logcat -s KiPodcastPlayback`.

> **Unbestätigt:** Geprüft ist die Mediensteuerung auf Emulatoren mit der System-UI von Android 14, 16 und 17
> (siehe [Bauen und testen](#bauen-und-testen)) – dort springen die Tasten kapitelweise, auch schon mit Version
> 0.5.0. Auf dem Galaxy Z Flip 6 (One UI) taten sie das laut Rückmeldung vom 18.12.2026 nicht; nachstellen ließ
> sich das ohne Gerät nicht. Nicht geprüft sind damit: die Medienkarte von One UI, das Medien-Widget des
> Außendisplays, die Medienkarte am Sperrbildschirm (der Emulator zeigt dort keine) und echte Bluetooth-Kopfhörer
> (im Test ersetzt durch Medientasten per `adb`).

## Faltbare Geräte und kleine Fenster

Die Oberfläche richtet sich nach der tatsächlichen Fenstergröße (`WindowLayout` in `core`), nicht nach dem Gerät:

| Fenster | Ansicht |
|---|---|
| Sehr klein: niedriger als 480 dp und schmaler als 600 dp, oder schmaler als 320 dp – etwa das Außendisplay des Galaxy Z Flip 6 (748 × 720 Pixel, 374 × 360 dp) | **Kompakt:** Der Player füllt das Fenster – Titel, laufendes Kapitel, Zeitleiste, fünf große Tasten (Kapitel zurück, −30 s, Wiedergabe/Pause, +30 s, nächstes Kapitel; jede mindestens 56 × 64 dp, sie bekommen die freie Höhe) und eine Zeile mit Tempo, Schlaf-Timer, „Danach“ und −10 s. Am unteren Rand liegt eine Symbolleiste mit sechs Zielen: Player, Kapitel, Mitlesen, Shownotes, Archiv, Einstellungen. Außerhalb des Players bleibt die Steuerung als Leiste darüber erreichbar. |
| Flach und breit (Telefon quer) | Steuerung links, Inhalte rechts |
| Halb aufgeklappt, Knick waagerecht (**Flex-Modus**) | Kapitel, Mitlesen und Shownotes über dem Knick, Steuerung darunter |
| Sonst | Steuerung oben, Inhalte darunter |

Die kompakte Ansicht richtet sich nach der Höhe, die sie bekommt (Schwellen bei normaler Schriftgröße; größere
Schrift verschiebt sie):

| Höhe für den Player | Was sich ändert |
|---|---|
| ab rund 282 dp (Flip 6: 307 dp) | Kapitel zweizeilig, Zeiten unter der Zeitleiste |
| ab rund 258 dp | Kapitel einzeilig; ein zu langer Titel läuft durch |
| darunter | zusätzlich stehen die Zeiten links und rechts neben der Zeitleiste |

Reicht die Höhe auch dann nicht (sehr große Schrift), lässt sich der Player schieben – abgeschnitten wird nichts.
Statusleiste, Navigationsleiste und Kamera-Ausschnitte bleiben frei; an abgerundeten unteren Ecken rückt die
Symbolleiste ein. Beim Auf- und Zuklappen läuft die Wiedergabe weiter (sie läuft im Dienst), und Bereich, Ansicht
und Sucheingaben bleiben erhalten. „Zurück“ führt aus jeder anderen Ansicht erst zum Player. Die App ist an keine
Ausrichtung gebunden und läuft auch im geteilten Bildschirm.

Unter **Einstellungen → Über die App → „Fenster und Display“** steht, wie die App das Fenster sieht: Größe in dp und Pixeln, vom System
belegte Ränder, Rundung der Ecken und Zahl der Kamera-Ausschnitte. Ist auf einem Gerät etwas verdeckt, helfen diese
Zeilen bei der Rückfrage.

**Die App auf dem Außendisplay eines Galaxy Z Flip zulassen.** Samsung zeigt dort nur Apps, die man freigibt:

1. **Einstellungen → Erweiterte Funktionen → Labs → „Apps allowed on cover screen“** einschalten und die App in
   der Liste aktivieren. Laut [Samsung-Hilfe](https://www.samsung.com/us/support/answer/ANS10003463/) stehen dort
   nur „bestimmte Apps“ zur Wahl.
2. Fehlt die App in der Liste: Samsungs **Good Lock** aus dem Galaxy Store installieren, darin das Modul
   **MultiStar** öffnen, **„I ♡ Galaxy Foldable“** einschalten und die App dem Launcher-Widget für das Außendisplay
   hinzufügen. So beschreibt es die
   [Samsung-Hilfe (Japan)](https://www.samsung.com/jp/support/mobile-devices/coverdisplay-goodlock): bis One UI 8
   ist Good Lock dafür nötig, ab One UI 9 für alle Apps außerhalb der Labs-Liste.

> **Unbestätigt:** Die Menünamen stammen aus den englischen und japanischen Hilfeseiten von Samsung; die deutschen
> Bezeichnungen (vermutlich „Auf Frontdisplay zugelassene Apps“) wurden nicht nachgeschlagen. Ob diese App in der
> Labs-Liste erscheint oder Good Lock braucht, und wie sie auf einem echten Außendisplay aussieht (Kamera-Ausschnitt,
> Flex-Modus), wurde nicht auf einem Gerät geprüft – nur auf einem Emulator in den Größen des Außendisplays.

## Installieren

1. Auf dem Telefon diese Adresse öffnen – sie liefert immer die neueste Version:
   **https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk**
2. Die heruntergeladene Datei antippen. Android fragt beim ersten Mal, ob der Browser (oder die Dateien-App)
   Apps installieren darf: **„Einstellungen“ → „Dieser Quelle vertrauen“ / „Unbekannte Apps installieren“ einschalten**,
   zurück und „Installieren“.
3. Play Protect meldet bei Apps außerhalb des Stores gelegentlich „Unbekannte App“. Über „Weitere Details“ →
   „Trotzdem installieren“ geht es weiter.

Die Freigabe aus Schritt 2 gilt nur für die App, mit der die Datei geöffnet wurde, und lässt sich in den
Android-Einstellungen jederzeit zurücknehmen.

## Updates

Die App aktualisiert sich selbst über die GitHub-Releases – nach dem Grundsatz **„im WLAN laden, dann fragen“**:

1. Beim Öffnen und alle paar Stunden im Hintergrund (siehe unten) fragt sie die öffentliche GitHub-API (ohne Konto und ohne
   Token): zuerst nach den Tags `app-v…` (`…/git/matching-refs/tags/app-v`), dann gezielt nach dem Release des
   höchsten neueren Tags (`…/releases/tags/app-vX.Y.Z`). Es zählen nur veröffentlichte Releases mit Tag
   `app-vX.Y.Z`; die Folgen-Releases (`ep-…`), Entwürfe und Vorabversionen werden übergangen. Verglichen wird
   nach SemVer mit der installierten Version.

   Die allgemeine Release-Liste (`…/releases?per_page=20`) wird bewusst nicht benutzt: Dort stehen auch die
   täglichen Folgen-Releases, und eine App-Version rutschte nach rund drei Wochen von der ersten Seite.
2. Gibt es eine neuere Version, lädt sie die APK **nur in einem ungetakteten WLAN** in den Cache, nie über Mobilfunk.
3. Die APK wird geprüft, bevor irgendetwas angeboten wird:
   - **SHA-256** gegen die Datei `24h-ki-podcast.apk.sha256` aus demselben Release (schützt vor beschädigten Downloads),
   - **Paket und Version:** gleiche Paketkennung, die angekündigte und eine höhere Version,
   - **Signaturzertifikat:** dasselbe Zertifikat wie die installierte App. Das ist der eigentliche Schutz – und
     Android prüft es beim Installieren noch einmal.

   Stimmt etwas nicht, wird die Datei verworfen.
4. Dann erscheint die Benachrichtigung **„Update auf X.Y.Z bereit – installieren?“** mit den wichtigsten
   Änderungen (und eine Hinweis-Karte in der App). Erst das Antippen startet die Installation; ohne dieses Ja
   wird nichts installiert.
5. Die App übergibt die APK dem System (`PackageInstaller`, Sitzungs-API). **Das System fragt selbst noch einmal
   nach** („Möchtest du diese App aktualisieren?“) – derselbe Weg wie beim Installieren von Hand. Nach der
   Bestätigung ersetzt es die App und beendet sie dabei; sie öffnet sich nicht von selbst wieder.
6. Beim nächsten Öffnen steht oben **„Update auf X.Y.Z installiert“** (dazu kommt eine Benachrichtigung, die
   die App wieder öffnet).

**Wann gesucht und geladen wird** (seit 0.6.1; Regeln in `core/AutoUpdate.kt`, mit Tests):

| Anlass | Suche | Laden |
|---|---|---|
| Hintergrundlauf (stündlich, WorkManager) | drei Stunden nach der letzten Suche | im WLAN gleich in diesem Lauf |
| App geöffnet oder wieder nach vorn geholt, im WLAN | fünf Minuten nach der letzten Suche | sofort, ohne auf einen Auftrag des Systems zu warten |
| … ohne WLAN | eine Stunde nach der letzten Suche | ein Auftrag wartet auf WLAN |
| „Nach Updates suchen“ | immer | wie oben; „Jetzt laden“ nimmt jede Verbindung |

- Eine gefundene, noch nicht geladene Version bleibt gemerkt. Im WLAN lädt sie der nächste Anlass, ohne auf die
  nächste fällige Suche zu warten – auch nach einem Neustart oder wenn das System den Cache geleert hat.
- „WLAN“ heißt: Die App geht über WLAN oder Kabel ins Internet, und das System führt das Netz als ungetaktet. Ein
  Hotspot, ein WLAN mit der Einstellung „als getaktet behandeln“ und manche VPNs gelten als getaktet. Mobilfunk zählt
  nie, auch nicht mit unbegrenztem Tarif. Fällt das WLAN beim Laden weg, bricht der Download ab.
- Eine verworfene Datei (Prüfsumme, Signatur) lädt die App frühestens nach 24 Stunden von selbst wieder.
- Unter „App-Update“ steht eine Zeile: wann zuletzt gesucht wurde, das Ergebnis, und warum nicht geladen ist.
- Nach „Beenden erzwingen“ hält Android alle Aufträge an, bis die App wieder geöffnet wird. Das gilt für jede App.

**Bis 0.6.0** galten 24 Stunden für den Hintergrund, und jedes Öffnen setzte diese Frist zurück: Wer die App täglich
öffnet, bekam nie eine Suche im Hintergrund. Beim Zurückkehren in die laufende App gab es keine Suche.

**Erlaubnis „Unbekannte Apps installieren“:** Zum Installieren braucht die App selbst diese Erlaubnis. Sie prüft
sie bei **jedem** Update neu (`PackageManager.canRequestPackageInstalls()`), nicht nur beim ersten – manche
Telefone, etwa das Galaxy Z Flip 6, nehmen sie nach kurzer Zeit von selbst wieder weg. Seit 0.5.3 gilt:

- Fehlt sie, öffnet „Installieren“ **direkt** die Systemeinstellung für genau diese App
  (`Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` mit `package:`-Adresse), mit einem kurzen Hinweis.
- Wer sie einschaltet und zurückkehrt, muss nichts mehr tippen: Die Installation geht mit der schon geladenen
  Datei weiter – auch wenn das System die App beim Umschalten beendet hat (das Ja von vorhin gilt eine
  Viertelstunde).
- Wer ohne Erlaubnis zurückkommt (oder wenn sich die Einstellung nicht öffnen lässt), sieht **„Installieren noch
  nicht erlaubt“** mit dem Weg von Hand und „Einstellung öffnen“. Die App bleibt nie stumm.

Die Entscheidung steht in `core` (`InstallPermission`, mit Unit-Tests); jeder Schritt steht im Systemprotokoll
(`adb logcat -s KiPodcastUpdate`, Zeilen mit „Erlaubnis:“). Bis 0.5.2 erschien vor der Einstellung ein
Erklär-Dialog, und zurück ohne Erlaubnis erschien derselbe Dialog wieder.

### Samsung: Auto Blocker (seit 0.5.8)

Auf Samsung-Telefonen gibt es zusätzlich zur Android-Erlaubnis den **Auto Blocker** (Einstellungen → Sicherheit
und Datenschutz → Auto Blocker). Die App schaltet ihn **nie** selbst aus und umgeht ihn nicht; sie führt nur hin.

**Belegt** (Samsung-Support, Stand der Seiten Januar 2027):
- Ist er an, werden Apps aus anderen Quellen als den zugelassenen Stores nicht installiert, und solche Apps lassen
  sich nicht aktualisieren ([Samsung US](https://www.samsung.com/us/support/answer/ANS10003636),
  [Samsung UK](https://www.samsung.com/uk/support/mobile-devices/protect-your-galaxy-device-with-the-new-auto-blocker-feature/)).
- Auf dem Galaxy Z Flip 6/Fold 6 ist dann das Menü „Unbekannte Apps installieren“ gesperrt
  ([Samsung Gulf, Fold6/Flip6](https://www.samsung.com/ae/support/mobile-devices/why-am-i-unable-to-install-apps-and-keep-receiving-an-error-pop-up-on-fold6flip6/)).
  Die Führung aus 0.5.3 endete deshalb auf dem Flip 6 vor einem ausgegrauten Schalter.
- Geräte, die mit One UI 6.1.1 erschienen sind (darunter der Flip 6), haben ihn ab Werk an (Samsung US/UK); laut
  [Knox-Whitepaper](https://docs.samsungknox.com/admin/fundamentals/whitepaper/samsung-knox-mobile-security/system-security/samsung-auto-blocker/)
  gibt es ihn ab One UI 6.0 (Android 14).
- Keine dieser Quellen nennt eine Schnittstelle, die seinen Zustand verrät, oder eine Absicht (Intent), die direkt
  zu ihm führt.

**Nicht belegt:** welchen Wert `canRequestPackageInstalls()` bei eingeschaltetem Auto Blocker liefert und welchen
Status eine gesperrte Installation meldet (`STATUS_FAILURE_BLOCKED`, `…_ABORTED`, `STATUS_FAILURE` oder gar
keinen). Ein echtes One UI stand nicht zur Verfügung.

**So verhält sich die App auf Samsung** (Regeln in `core/AutoBlocker.kt` und `InstallPermission`, mit Tests;
Geräte anderer Hersteller bleiben wie in 0.5.3):
1. „Installieren“ ohne Erlaubnis → kurze Anleitung in der App, Knopf zum besten Weg, den das Gerät bietet:
   **direkt** zur Auto-Blocker-Seite, wenn die Einstellungen des Geräts eine für fremde Apps freigegebene Seite mit
   „AutoBlock“ im Namen anbieten (zur Laufzeit gesucht, es gibt keinen dokumentierten Namen); sonst
   **„Sicherheit und Datenschutz“** (`Settings.ACTION_SECURITY_SETTINGS`); sonst die **Einstellungen**; lässt sich
   nichts öffnen, nur die Anleitung in Worten.
2. Zurück mit Erlaubnis → das Update geht ohne Tippen weiter. Zurück ohne Erlaubnis → die App öffnet jetzt
   „Unbekannte Apps installieren“ für sich (der Auto Blocker ist dann hoffentlich aus). Zurück ohne Erlaubnis →
   Hinweis mit beiden Wegen.
3. Scheitert eine Installation mit `STATUS_FAILURE_BLOCKED`, `STATUS_FAILURE_ABORTED`, `STATUS_FAILURE` oder ohne
   Ergebnis, nennt die Karte den Auto Blocker und bietet den Knopf „Auto Blocker“ (nach der Rückkehr geht es
   weiter). Ausgänge mit klar anderer Ursache (Datei, Schlüssel, Speicher) zeigen ihn nicht.
4. Nach einem gelungenen Update erinnert die Karte „Update auf X.Y.Z installiert“ einmal daran, den Auto Blocker
   wieder einzuschalten – mit demselben Weg.

Welchen Weg das Gerät bietet, steht in den Einstellungen der App unter „App-Update“ („Samsung Auto Blocker – Weg
dorthin: …“) und im Systemprotokoll (`adb logcat -s KiPodcastUpdate`).

### Wenn ein Update nicht installiert wird

Seit 0.2.1 endet keine Installation mehr stumm. Scheitert sie, zeigt die Karte **„Update auf X.Y.Z nicht
installiert“** den Grund in Worten, darunter den Status des Systems im Wortlaut und drei Knöpfe: „Schließen“,
„Im Browser laden“ und – solange die geladene Datei brauchbar ist – „Erneut versuchen“. Der Status der letzten
Installation steht außerdem dauerhaft in den Einstellungen unter „App-Update“.

| Status | Bedeutung |
|---|---|
| `STATUS_FAILURE_ABORTED (3)` | Abgebrochen: die Rückfrage des Systems abgelehnt oder die Sitzung verworfen |
| `STATUS_FAILURE_BLOCKED (2)` | Vom Gerät verhindert, etwa durch Play Protect, den Auto Blocker von Samsung oder eine Geräterichtlinie (auf Samsung zeigt die Karte den Weg zum Auto Blocker) |
| `STATUS_FAILURE_CONFLICT (5)` | Verträgt sich nicht mit der installierten App (anderer Signaturschlüssel, ältere Version) |
| `STATUS_FAILURE_INVALID (4)`, `STATUS_FAILURE_INCOMPATIBLE (7)` | Datei unbrauchbar oder unpassend; sie wird verworfen und neu geladen |
| `STATUS_FAILURE_STORAGE (6)`, `STATUS_FAILURE_TIMEOUT (8)`, `STATUS_FAILURE (1)` | Zu wenig Speicher, Zeitüberschreitung, Fehler ohne Einordnung |
| `KEIN_ERGEBNIS (-100)` | Die Installationssitzung ist verschwunden, ohne dass das System etwas gemeldet hat |
| `NICHT_GESTARTET (-101)`, `VERWORFEN (-102)` | Die APK ließ sich dem System nicht übergeben; die Datei hat die Prüfung direkt vor der Installation nicht bestanden |

Die Werte ab −1 sind die von `PackageInstaller.STATUS_*`; hinter dem Status steht, was das System dazu meldet
(`EXTRA_STATUS_MESSAGE`). Dieselben Zeilen stehen im Systemprotokoll: `adb logcat -s KiPodcastUpdate`.

**Von Hand aktualisieren** (immer möglich, die Daten bleiben erhalten): auf dem Telefon
<https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk> öffnen und die geladene Datei antippen. Android
installiert sie über die vorhandene App, weil sie mit demselben Schlüssel signiert ist; Hörstand, Downloads und
Einstellungen bleiben. Denselben Link öffnet der Knopf „Im Browser laden“.

**Von 0.1.0 oder 0.2.0 aus:** Deren Updater zeigte ein gescheitertes Update nicht an (ein Fehler stand nur in den
Einstellungen, ein Abbruch nirgends) und bat das System, das Update ohne eigene Rückfrage zu installieren. Auf
dem Emulator aktualisieren beide Versionen sich damit auf 0.2.1 (siehe „Bauen und testen“). Auf einem
Galaxy Z Flip 6 ist ein Update von 0.1.0 auf 0.2.0 ohne Meldung ausgeblieben; **warum, ist unbestätigt**, weil
die alte Version den Status des Systems nicht zeigt. Wer dort kein Update bekommt, installiert 0.2.1 einmal von
Hand – ab dann gilt der neue Updater.

**Gleicher Schlüssel:** Updates funktionieren nur, wenn sie mit demselben Schlüssel signiert sind wie die
installierte App. Geht der Signierschlüssel verloren, kann keine installierte App mehr aktualisiert werden –
alle müssten die App löschen und neu installieren (der Hörstand ginge dabei verloren). **Der Keystore gehört
deshalb in eine Datensicherung.**

In den Einstellungen unter „App-Update“: aktueller Stand, letzte Suche mit Ergebnis, **„Nach Updates suchen“** und der Schalter
**„Updates automatisch im WLAN laden“** (Standard: an). Ist er aus, meldet die App eine neue Version nur und
lädt sie erst auf „Jetzt laden“.

Test-Builds (Debug) haben eine eigene Paketkennung und einen anderen Schlüssel; sie aktualisieren sich nicht selbst.

## Android Auto

Die App meldet sich bei Android Auto als Medien-App: Ordner **Neueste**, **Ungehört**, **Archiv nach Monat** und
**Kapitel** der laufenden Folge.

Die Tasten „Nächster/Vorheriger Titel“ – auf dem Bildschirm und am Lenkrad – sind im Auto anders belegt als sonst,
weil man dort meist nur ein Stück springen will: **Jeder Druck springt 30 Sekunden** vor bzw. zurück. Einen
Kapitelsprung lösen diese Tasten im Auto nicht aus – auch nicht bei mehreren Drucken kurz hintereinander: Jeder
Druck zählt für sich, dreimal „Weiter“ sind 90 Sekunden. Führt „Weiter“ über das Ende der Folge hinaus, ist sie
zu Ende (mit „Danach: nächste ungehörte“ läuft die nächste an). Ein bestimmtes Kapitel wählt man im Auto über den
Ordner **Kapitel**.

Bis Version 0.5.1 machte ein zweiter Druck innerhalb von 0,45 Sekunden aus dem Sprung einen Kapitelwechsel. Das
klappte im Auto nicht zuverlässig (Rückmeldung vom 21.12.2026); seit 0.5.2 gibt es den Doppeldruck nicht mehr.

Die eigenen ±30-s-Knöpfe bleiben; im Auto tun sie dasselbe wie „Weiter“/„Zurück“.

Setzt Android Auto nach dem Einsteigen fort, spielt die App die Folge aus ihrem Zwischenspeicher, ohne auf das Netz
zu warten. Bis 0.5.5 wartete das Abspielen, solange gerade die Folgenliste neu geladen wurde (beim Start der App,
stündlich im Hintergrund) – bei schlechtem Empfang eine Minute und länger –, und „Weiter“/„Zurück“ in dieser
Zeit gingen verloren.

Als Android Auto gilt, was über dessen App auf dem Telefon kommt (Paket `com.google.android.projection.gearhead`,
Regel in `RemoteSkip`). Manche Autos schicken die Lenkradtasten stattdessen über Bluetooth; die App sieht dann nur
eine Medientaste des Systems. Seit 0.5.7 gelten die 30 Sekunden deshalb für **jeden** Absender, solange das Telefon
mit Android Auto verbunden ist – auch für die Medienkarte am Telefon und einen Kopfhörer. Nach dem Trennen, auch
mitten in der Wiedergabe, springen sie wieder kapitelweise. Die Kapiteltasten der App und des Widgets bleiben immer
Kapiteltasten.

Ob Android Auto verbunden ist, sagt dessen App selbst: über `CarConnection` aus `androidx.car.app`, beim Start des
Wiedergabedienstes und bei jedem Verbinden und Trennen (`AndroidAutoConnection`). Ein verbundener Controller von
Android Auto genügt nicht als Zeichen: Er sagt nichts über ein Auto, und vom Trennen erfährt die Mediensitzung
nichts. Ist der Zustand unbekannt (Antwort steht noch aus, Android Auto nicht installiert), gilt das Verhalten am
Handy.

Was ankam, zeigt Einstellungen → Über die App: Ein Druck aus Android Auto steht dort als `NEXT (Auto)` bzw.
`PREVIOUS (Auto)`, einer von woanders bei verbundenem Auto als `NEXT (Auto connected)` bzw.
`PREVIOUS (Auto connected)`, siehe [Wenn die Tasten des Systems nicht tun, was sie sollen](#wenn-die-tasten-des-systems-nicht-tun-was-sie-sollen).
Den Verbindungszustand schreibt die App ins Systemprotokoll: `adb logcat -s KiPodcastAuto`.

> **Unbestätigt:** Geprüft ist das mit Unit-Tests und auf dem Emulator mit einer Prüf-App, die sich als Android Auto
> ausgibt, nicht in einem Auto. Springt eine Taste dort weiterhin kapitelweise, steht in der Liste kein `(Auto …)` –
> dann meldete Android Auto keine Verbindung.

Weil die App nicht aus dem Play Store kommt, zeigt Android Auto sie erst nach einer einmaligen Freigabe:

1. Auf dem Telefon die **Android-Auto-Einstellungen** öffnen (Einstellungen → Verbundene Geräte → Android Auto).
2. Ganz unten mehrfach auf **„Version“** tippen, bis der Entwicklermodus aktiv ist.
3. Oben rechts im Menü **„Entwicklereinstellungen“** öffnen und **„Unbekannte Quellen“** ankreuzen.
4. Telefon neu mit dem Auto verbinden; der Podcast steht dann bei den Medien-Apps.

## Aufbau

```
android/
├── core/   Reine Logik ohne Android (Kotlin/JVM) – mit Unit-Tests
└── app/    Die App: Oberfläche, Wiedergabe, Hintergrundarbeit
    ├── data/      Eingangsquelle (HTTPS), Folgen-Index, Downloads, Einstellungen, Hörstand,
    │              Themenwünsche und verschlüsselter Schlüssel
    ├── playback/  PlaybackService (Media3 MediaLibraryService), Kapitel-Player, Schlaf-Timer
    │              („Weiter“/„Zurück“: Hörbuch-Regeln, im Auto immer ±30 s;
    │              schreibt Befehle der System-Mediensteuerung mit)
    ├── work/      WorkManager: stündlicher Abgleich, Vorladen, Update-Suche und -Download
    │              und Themenwünsche
    ├── update/    Selbst-Updater (Quelle, Prüfung, Installation)
    ├── notify/    Benachrichtigungen
    └── ui/        Compose-Oberfläche (Player, Archiv, Einstellungen; Aufteilung nach Fenstergröße)
```

`core` enthält alles, was sich ohne Gerät prüfen lässt: Lesen von `index.json`, `folgen/<id>.json`, `suche.json`
und `feed.xml`, Suche und Normalisierung, Hörstand und Filter, Satzsuche nach Zeit, Browse-Baum für Android
Auto, Regeln für Abgleich und Aufräumen, Tag-Filter, SemVer-Vergleich und Prüfsumme des Updaters, die
Einordnung der Rückmeldungen des System-Installers (`InstallStatus`) sowie die Kapitel-Navigation, die Belegung
von „Weiter“/„Zurück“ je Absender und Auto-Verbindung (im Auto ±30 s) samt der Liste der letzten Befehle (`RemoteControl.kt`),
der Weg durch die Einstellungen (`SettingsNavigation`) und die Wahl der Ansicht nach Fenstergröße.

**Austauschbare Bestandteile** sitzen hinter Schnittstellen und werden an einer Stelle verdrahtet
(`AppContainer` in `PodcastApp.kt`):

| Schnittstelle | Aufgabe | Heutige Umsetzung |
|---|---|---|
| `PodcastSource` | Woher Index, Skripte und Audio kommen | `HttpPodcastSource` (GitHub Pages) |
| `WishMailbox` | Wohin Themenwünsche gehen | `GitHubWishMailbox` (Kommentare im privaten Repository) |
| `AccessKeyStore`, `SecretBox` | Wo der Schlüssel liegt und womit er verschlüsselt ist | `EncryptedAccessKeyStore`, `KeystoreSecretBox` (Android Keystore) |
| `EpisodeDownloads` | Wo Folgen für offline liegen | `FileEpisodeDownloads` (App-Speicher) |
| `ProgressStore`, `SettingsStore` | Hörstand und Einstellungen | SharedPreferences |
| `UpdateSource` | Woher neue App-Versionen kommen | `GitHubUpdateSource` (Releases dieses Repositorys) |

### Datenquellen

Nur lesend und öffentlich: `index.json` (Folgenliste; fällt sie aus, `feed.xml`), `folgen/<id>.json` (Shownotes
und Skript mit Satz-Zeiten), `suche.json` (Suchtext) und die Audiodateien aus `audio`. Ältere Folgen kommen von
den GitHub-Releases als `application/octet-stream`; die App setzt den Typ `audio/mpeg` deshalb selbst.
Wiedergegeben wird bevorzugt die heruntergeladene Datei.

Neue Folgen findet die App per Abfrage (kein Push-Dienst, kein Firebase): Der Hintergrundlauf startet stündlich,
fragt zwischen 05:00 und 09:59 Uhr (Europe/Berlin) jedes Mal und sonst alle sechs Stunden.

### Berechtigungen

| Berechtigung | Wofür |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Folgen, Skripte und Updates laden, Themenwünsche senden; WLAN erkennen |
| `POST_NOTIFICATIONS` | „Neue Folge“ und Meldungen zum App-Update (wird erst nach Rückfrage angefordert) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Wiedergabe im Hintergrund |
| `REQUEST_INSTALL_PACKAGES` | Selbst-Updater: die geprüfte APK dem System übergeben; das System fragt selbst nach |

### Datenschutz

Keine Konten, keine Statistik, keine Werbung, keine Bibliotheken von Drittanbietern außer AndroidX (darunter
Jetpack WindowManager für den Flex-Modus) und Kotlin.
Hörstand und Einstellungen bleiben auf dem Gerät. Die App spricht nur mit `computerhof.github.io` und `github.com`
(Folgen, Audio, Releases); GitHub sieht dabei wie bei jedem Abruf die IP-Adresse.

Ausnahme ist „Mehr dazu“, und nur, wenn man es selbst einrichtet: Dann sendet die App mit dem hinterlegten Schlüssel das
Datum der Folge und die Nummer des Kapitels an `api.github.com`, in ein privates Repository. GitHub ordnet das dem Konto
des Schlüssels zu. Hörstand, Einstellungen oder freier Text gehen nie mit (siehe
[Umgang mit dem Schlüssel](#umgang-mit-dem-schlüssel)).

## Bauen und testen

Gebaut wird in der CI ([`.github/workflows/android.yml`](../.github/workflows/android.yml)); sie nutzt nur
GitHub-eigene Actions, per Commit-SHA gepinnt (Dependabot hebt sie wöchentlich an), und das auf dem Runner
vorinstallierte Android SDK.

| Auslöser | Was passiert |
|---|---|
| Pull Request oder Push auf `main` mit Änderungen unter `android/` | Unit-Tests, Lint, Debug-APK (Artefakt `debug-apk`) |
| Tag `app-vX.Y.Z` | zusätzlich signierte Release-APK und Veröffentlichung als Release |
| Von Hand (`workflow_dispatch`) | zusätzlich signierte Release-APK **nur als Artefakt**, ohne Veröffentlichung |
| Von Hand mit `emulator_test=true` | zusätzlich Rauchtest und Update-Tests der signierten APK auf einem Emulator (Android 14) sowie der Test der System-Mediensteuerung |
| Von Hand mit `media_controls_test=true` | zusätzlich nur der Test der System-Mediensteuerung auf Emulatoren mit Android 14, 16 und 17 |
| Von Hand mit `wlan_update_test=true` | zusätzlich der Test des automatischen Ladens im WLAN auf Emulatoren mit Android 14 |
| Von Hand mit `settings_test=true` | zusätzlich nur der Test der Einstellungen auf einem Emulator (Android 14), mit Bildschirmfotos vorher/nachher |
| Von Hand mit `wish_test=true` (und `signed_release=false`) | nur der Test von „Mehr dazu“ auf einem Emulator (Android 14) gegen einen nachgebauten Briefkasten, mit der Debug-APK und ohne Signier-Secrets |
| Von Hand mit `skip_test=true` (und `signed_release=false`) | nur der Test der ±30-s-Wege auf Emulatoren mit Android 14, mit der Debug-APK und ohne Signier-Secrets |

Der Rauchtest ([`ci/smoke-test.sh`](ci/smoke-test.sh)) installiert die Release-APK, startet sie, blättert durch
Player, Archiv, Einstellungen, Shownotes und Mitlesen, spielt die neueste Folge und prüft über die Mediensitzung:

- „Nächster Titel“ springt zum nächsten Kapitel, „Vorheriger Titel“ erst an den Kapitelanfang und am
  Kapitelanfang ins vorige Kapitel (Medientasten und die Kapiteltasten der App), „Pause“ hält an.
- **Sprache:** Beim ersten Start muss die App auf dem englischen Emulator Deutsch sprechen; danach stellt der Test
  sie auf Englisch (so wie die Sprachwahl in den Einstellungen), weil er englische Beschriftungen sucht.
- **Zuklappen:** Das Fenster wird während der Wiedergabe auf die Größen des Außendisplays gestellt: 720 × 748 Pixel
  (330 × 343 dp und 360 × 374 dp), 748 × 720 Pixel (Flip 6, 374 × 360 dp) und 748 × 870 Pixel – dann bleiben der App
  zwischen den Leisten des Emulators dieselben 374 × 360 dp, die sie auf dem Flip 6 ganz für sich hat. Die
  Wiedergabe muss ohne Sprung weiterlaufen; die fünf Tasten müssen mindestens 56 dp breit und hoch sein; Tasten,
  Zusatztasten und die sechs Ziele der Symbolleiste (je mindestens 44 dp) müssen ganz im Bild liegen, ohne dass
  man schieben muss; alle Ansichten werden geöffnet, und „Zurück“ muss zum Player führen.
- **Aufklappen** (1080 × 2640 Pixel) und Querformat: Stelle und Bereich bleiben erhalten.

Danach folgen die Update-Tests ([`ci/update-test.sh`](ci/update-test.sh)). Sie installieren eine ältere
signierte APK und aktualisieren sie über deren eigenen Selbst-Updater auf die eben gebaute – mit Tippen auf
„Installieren“ und der Freigabe „Unbekannte Apps installieren“ in den Systemeinstellungen. Übersprungen wird nur
das Laden aus dem Netz: Die neue APK wird so in den Cache gelegt, als hätte der Updater sie geladen und geprüft.

- **Veröffentlichte Version → gebaute APK:** Der Updater einer schon verteilten Version muss die neue Version
  installieren können. Ohne Angabe ist es die höchste veröffentlichte Version unter der gebauten;
  `-f update_from=0.1.0,0.2.0` nennt die Ausgangsversionen ausdrücklich.
- **Updater dieses Stands:** Der Signier-Job baut dafür bei diesem Handstart zusätzlich denselben Stand mit der
  Versionsnummer 0.0.1 (Artefakt `update-test-ausgang`, nie Teil eines Releases). Von ihr aus prüft der Test, was
  der neue Updater verspricht: Der Prozess der App wird beendet, während die Freigabe erteilt wird – danach muss
  die Rückfrage des Systems von selbst erscheinen. Sie wird einmal abgelehnt – die Karte muss
  `STATUS_FAILURE_ABORTED (3)` nennen. „Erneut versuchen“ und Bestätigen – danach muss die neue Version
  installiert sein und „Update auf X.Y.Z installiert“ melden.
- **Erlaubnis (Updater ab 0.5.3):** Nach „Installieren“ muss sich die Systemeinstellung direkt öffnen. Zurück ohne
  Erlaubnis muss der Hinweis „Installieren noch nicht erlaubt“ erscheinen, und „Einstellung öffnen“ führt wieder
  hin. Vor „Erneut versuchen“ entzieht der Test die Erlaubnis (wie es manche Telefone von selbst tun) – die
  Einstellung muss sich wieder direkt öffnen, und nach dem Einschalten muss die Rückfrage des Systems ohne
  weiteres Tippen erscheinen. Ältere Updater zeigen vorher einen Erklär-Dialog; der Test bedient beide Abläufe
  (erkennbar am Hinweistext in der APK).

Was der Emulator nicht zeigt: wie sich Schutzdienste eines echten Geräts verhalten (Play Protect, Auto Blocker
von Samsung). Das Abbild enthält sie nicht.

Bildschirmfotos und Logcat liegen danach im Artefakt `rauchtest`. Das alles läuft nur auf Anforderung, weil es
rund eine Viertelstunde braucht:

```bash
gh workflow run android.yml --ref <branch> -f signed_release=true -f emulator_test=true
```

Der **Test des automatischen Ladens** ([`ci/wlan-update-test.sh`](ci/wlan-update-test.sh)) nimmt die signierte
Ausgangs-APK 0.0.1 und lässt sie die echte, zuletzt veröffentlichte Version selbst bei GitHub finden, laden, prüfen
und melden. Gesetzt wird nur der Zeitpunkt der letzten Suche. Vier Emulatoren prüfen nebeneinander: Öffnen und
Zurückkehren im WLAN, geschlossene App (letzte Suche vor 12 und vor 25 Stunden), nach dem Ersetzen der App, nach
einem Neustart, nach „Beenden erzwingen“, nur Mobilfunk, getaktetes WLAN und eine vom System gebremste App. Mit
`wlan_update_version` läuft er gegen eine veröffentlichte Version, ohne Signier-Secrets:

```bash
gh workflow run android.yml --ref <branch> -f signed_release=true -f wlan_update_test=true
gh workflow run android.yml --ref <branch> -f signed_release=false -f wlan_update_test=true -f wlan_update_version=0.5.7
```

Der **Test der System-Mediensteuerung** ([`ci/media-controls-test.sh`](ci/media-controls-test.sh)) startet die
Wiedergabe, verlässt die App und bedient danach nur noch, was das System anbietet – je einmal mit der System-UI
von Android 14 (Mindestversion der App), 16 und 17:

- **Medienkarte in den Schnelleinstellungen**, angehalten und während der Wiedergabe: Die Tasten der System-UI
  („Next track“, „Previous track“) werden angetippt. „Weiter“ muss am Anfang des nächsten Kapitels landen,
  „Zurück“ mitten im Kapitel an dessen Anfang und am Kapitelanfang im vorigen Kapitel; die beiden Zusatztasten
  springen 30 Sekunden.
- **Medientasten bei geschlossener App** (`adb shell input keyevent`, so kommen auch Kopfhörertasten an):
  „Nächster/Vorheriger Titel“ kapitelweise, „Vorspulen“/„Zurückspulen“ 30 Sekunden.
- **Letztes Kapitel:** „Weiter“ beendet die Folge; ohne „Danach: nächste ungehörte“ bleibt die Wiedergabe stehen.
- **Protokoll:** Jede Art von Befehl muss in den Zeilen stehen, die die App unter „Über die App“ zeigt, und
  keiner darf als Android Auto gewertet sein.

Das Skript nennt am Ende, ob die System-UI die Karte über die klassische Mediensitzung oder über einen eigenen
Media3-Controller bedient hat. Bildschirmfotos und Logcat liegen in den Artefakten `mediensteuerung-android-<n>`.
Was der Emulator nicht zeigt: die Medienkarte am Sperrbildschirm (er zeigt dort keine) und die Oberflächen der
Gerätehersteller (One UI, Außendisplay).

```bash
gh workflow run android.yml --ref <branch> -f signed_release=true -f media_controls_test=true
```

Der **Test der Einstellungen** ([`ci/settings-test.sh`](ci/settings-test.sh)) verstellt in der zuletzt veröffentlichten
Version fünf Schalter und die Zahl der Downloads, installiert die gebaute APK darüber und vergleicht die gespeicherten Werte. Danach prüft er
jede Seite, „Zurück“ (Taste, Geste, Pfeil), die Sprungziele des Updates (Karte, Seite, Benachrichtigung → Erlaubnis des
Systems → zurück auf dieselbe Seite; das Update ist nachgestellt und wird nicht installiert) und dass alles Antippbare
einen Namen für den Screenreader hat. Bildschirmfotos (hell, dunkel, große Schrift, Außendisplay, quer) liegen im
Artefakt `einstellungen-alles`. Der Teil `samsung` (Artefakt `einstellungen-samsung`) prüft die Führung zum Auto Blocker
von der Seite „App-Update“ aus; der Emulator gibt sich dafür nur als Samsung-Gerät aus
([`ci/fake-samsung.sh`](ci/fake-samsung.sh)), One UI und den Auto Blocker selbst hat er nicht:

```bash
gh workflow run android.yml --ref <branch> -f signed_release=true -f settings_test=true
```

Der **Test von „Mehr dazu“** ([`ci/wish-test.py`](ci/wish-test.py)) spielt den Briefkasten mit einem kleinen Server auf
dem Runner nach; GitHub und das echte Repository berührt er nicht, und der Schlüssel ist erfunden. Er richtet die
Funktion ein (klassischer Schlüssel, zu wenig Rechte, gültig), wünscht, nimmt zurück, geht in den Flugmodus, beendet
den Prozess und prüft, dass der gemerkte Wunsch danach genau einmal ankommt. Dann stellt er jede Rückmeldung, 401 und
422 nach und zählt die Anfragen. Zum Schluss durchsucht er App-Daten, Systemprotokoll und `dumpsys` nach dem Schlüssel.
Bildschirmfotos liegen im Artefakt `mehr-dazu`:

```bash
gh workflow run android.yml --ref <branch> -f signed_release=false -f wish_test=true
```

Der **Test der ±30-s-Wege** ([`ci/skip-test.sh`](ci/skip-test.sh), Android 14) misst für jede Taste, ob n schnelle
Tipps n × 30 Sekunden ergeben – in der Pause und während der Wiedergabe: Player, Mini-Player, Außendisplay-Größe,
Medienkarte, Medientasten und Android Auto. Das Auto spielt eine kleine Prüf-App mit dessen Paketnamen
([`ci/auto-probe`](ci/auto-probe)); sie wird nur im Lauf gebaut und nie veröffentlicht. Dazu kommen Tipps direkt
nach dem Start der App und der Mini-Player, während der Player eine andere Folge zeigt. `autostart` prüft Auto
beim Kaltstart (Tipps 0/300/1000 ms nach „Abspielen“, nach `am kill`, beim Antippen einer anderen Folge und während
die Folgenliste über ein langsames Netz lädt), `autonetz` Auto bei langsamem Netz und nach einem kurzen Ausfall
(Flugmodus). Langsames Netz heißt: WLAN aus, gedrosseltes Mobilfunknetz des Emulators; meldet sich das
Mobilfunknetz nicht, zählt der Fall als Fehler („nicht auswertbar“). Die Debug-APK ist beim Kaltstart langsamer
als die Release-APK und verliert Tipps 0 ms nach „Abspielen“; die Release-APK nicht. `autoverbunden` stellt die
Verbindung mit Android Auto nach (verbunden, nicht verbunden, mitten in der Wiedergabe getrennt, Kaltstart,
unbekannt) und prüft Tasten des Systems – so kommen auch Bluetooth-Tasten an – und der App. Die Teile laufen parallel;
`kapitel` prüft zur Gegenprobe die Kapitel-Sprünge der System-Mediensteuerung. Mit `skip_test_version` läuft
derselbe Test gegen eine veröffentlichte Version:

```bash
gh workflow run android.yml --ref <branch> -f signed_release=false -f skip_test=true
gh workflow run android.yml --ref <branch> -f signed_release=false -f skip_test=true -f skip_test_version=0.5.3
```

Lokal, mit JDK 21:

```bash
cd android
# Nur die Logik – braucht kein Android SDK:
./gradlew :core:test -Dorg.gradle.configureondemand=true
# Alles – braucht das Android SDK (ANDROID_HOME oder local.properties):
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Eingesetzte Versionen stehen in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). Compose bleibt bewusst
bei der Reihe 1.12 (BOM 2026.09.00), weil sie mit `compileSdk 37` baut; Compose 1.13 verlangt 37.1.

## Signieren

Die Release-APK wird in der CI mit einem eigenen Schlüssel signiert. Der Keystore liegt **außerhalb jedes
Repositorys** beim Betreiber und zusätzlich als Actions-Secret im Repository:

| Secret | Inhalt |
|---|---|
| `ANDROID_KEYSTORE_B64` | Keystore-Datei, Base64-kodiert |
| `ANDROID_KEYSTORE_PASSWORD` | Passwort des Keystores |
| `ANDROID_KEY_ALIAS` | Alias des Schlüssels |
| `ANDROID_KEY_PASSWORD` | Passwort des Schlüssels |

Der Build liest sie als Umgebungsvariablen (`ANDROID_KEYSTORE_FILE`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`); fehlen sie, entsteht eine unsignierte Release-APK. Nur der Job
`release-apk` bekommt die Secrets, und er darf nichts ins Repository schreiben. Der Job `publish` darf das
Release anlegen, führt aber keinen Build aus und sieht die Secrets nicht. `*.jks`, `*.keystore` und
`local.properties` stehen in `.gitignore`.

Einen Keystore neu erzeugen (nur für eine komplett neue App – bestehende Installationen nehmen danach keine
Updates mehr an):

```bash
keytool -genkeypair -keystore release.jks -storetype PKCS12 -alias ki-podcast \
  -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=24h KI Podcast"
base64 -w0 release.jks | gh secret set ANDROID_KEYSTORE_B64
gh secret set ANDROID_KEYSTORE_PASSWORD   # Wert wird abgefragt, nicht auf der Kommandozeile übergeben
gh secret set ANDROID_KEY_ALIAS
gh secret set ANDROID_KEY_PASSWORD
```

## Eine Version veröffentlichen

1. `appVersionName` in [`gradle.properties`](gradle.properties) erhöhen (SemVer; der `versionCode` ergibt sich
   daraus: 1.2.3 → 10203).
2. Abschnitt `## [X.Y.Z]` in [`CHANGELOG.md`](CHANGELOG.md) ergänzen. Er wird zum Text des Releases, und die App
   zeigt seine ersten Zeilen in der Update-Benachrichtigung.
3. Mergen, dann den Tag setzen und pushen: `git tag app-vX.Y.Z && git push origin app-vX.Y.Z`.

Der Workflow prüft, dass Tag und `appVersionName` zusammenpassen, baut und signiert die APK, prüft die Signatur
mit `apksigner` und legt das Release `app-vX.Y.Z` als **latest** an – mit `24h-ki-podcast.apk` und
`24h-ki-podcast.apk.sha256`. Die Folgen-Releases (`ep-…`) sind nicht „latest“, deshalb zeigt der feste Link
oben immer auf die neueste App.

Probelauf ohne Veröffentlichung: Actions → „Android“ → „Run workflow“ (oder
`gh workflow run android.yml -f signed_release=true`). Die signierte APK liegt danach als Artefakt
`24h-ki-podcast-apk-X.Y.Z` am Lauf.
