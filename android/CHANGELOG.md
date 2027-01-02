# Änderungen der Android-App

Versionen nach [SemVer](https://semver.org/lang/de/): Major = Bruch, Minor = neue Funktion, Patch = Fehlerbehebung.
Der Abschnitt einer Version wird zum Text des GitHub-Releases `app-vX.Y.Z`; die App zeigt seine ersten Zeilen
in der Update-Benachrichtigung.

## [0.7.0] – 2027-01-02

- Neuer Knopf „Mehr dazu“ an jedem Thema, in der Kapitelliste und im Player zum laufenden Kapitel: Eine der nächsten
  Folgen bekommt dazu als letztes Kapitel 5 bis 10 Minuten Vertiefung. Der Knopf zeigt, was daraus wird – gewünscht,
  eingeplant, erschienen –, und bis zum Einplanen lässt sich der Wunsch zurücknehmen
- Ohne Netz merkt sich die App den Wunsch und sendet ihn später von selbst, nie doppelt
- Einmalig einzurichten unter Einstellungen → Themenwünsche, mit einem fein abgestuften GitHub-Schlüssel, der nur an
  das private Repository der Wünsche darf. Er liegt verschlüsselt auf dem Gerät und kommt in keine Sicherung

Nicht bestätigt: Geprüft auf dem Emulator (Android 14) gegen einen nachgebauten Server, nicht mit einem echten
Schlüssel gegen GitHub und nicht auf dem Galaxy Z Flip 6.

## [0.6.1] – 2027-01-02

- Updates laden jetzt wirklich von selbst, sobald das Telefon im WLAN ist, auch bei geschlossener App. Bisher
  suchte die App im Hintergrund erst 24 Stunden nach der letzten Suche – und jedes Öffnen der App zählte als Suche.
  Wer täglich hört, bekam deshalb nie eine Suche im Hintergrund. Jetzt sieht sie alle drei Stunden nach
- Beim Öffnen im WLAN sucht und lädt die App sofort, auch wenn sie nur wieder nach vorn geholt wird und wenn das
  System ihre Hintergrundarbeit bremst. Bisher gab es beim Zurückkehren gar keine Suche und sonst höchstens eine je
  Stunde
- Über Mobilfunk lädt sie nie von selbst, auch nicht mit unbegrenztem Datentarif. Fällt das WLAN beim Laden weg,
  bricht der Download ab und beginnt im nächsten WLAN neu
- Einstellungen → App-Update zeigt, wann zuletzt gesucht wurde, mit welchem Ergebnis und warum eine gefundene Version
  nicht geladen ist (kein WLAN, WLAN gilt als getaktet, GitHub nicht erreichbar …)
- Installiert wird weiterhin nur nach deinem Tippen

Nicht bestätigt: Nachgestellt und behoben auf dem Emulator (Android 14), nicht auf dem Galaxy Z Flip 6. Wie stark
One UI die Hintergrundarbeit der App bremst, ist dort ungeprüft; das Laden beim Öffnen hängt davon nicht ab.

## [0.6.0] – 2027-01-02

- Einstellungen neu gegliedert: eine kurze Startseite mit sechs Gruppen, die den aktuellen Stand zeigen, und dahinter
  je eine Seite – Downloads, Neue Folgen, Wiedergabe & Android Auto, Darstellung/Sprache/Widget, App-Update, Über die
  App. Keine Einstellung ist entfallen, und alle gespeicherten Werte bleiben erhalten
- Lange Erklärungen (Android Auto einrichten, Widget von Hand anlegen, Hilfe zum Update) klappen erst auf, wenn man
  sie antippt. Die Diagnose – letzte Befehle der Mediensteuerung, Fenstermaße – steht unter „Über die App“
- „Zurück“ führt aus einer Seite erst zur Startseite der Einstellungen, dann zum Player
- Screenreader: Schalter nennen jetzt, ob sie an oder aus sind, und Auswahlknöpfe, welcher gewählt ist

Nicht bestätigt: Geprüft auf dem Emulator (Android 14) in den Fenstergrößen des Galaxy Z Flip 6, nicht auf dem Gerät.

## [0.5.8] – 2027-01-02

- Samsung: „Installieren“ führt jetzt auch zum **Auto Blocker** (Einstellungen → Sicherheit und Datenschutz →
  Auto Blocker). Ist er an, sperrt er Updates von Apps außerhalb der Stores und graut „Unbekannte Apps
  installieren“ aus – die Führung aus 0.5.3 endete deshalb vor einem gesperrten Schalter. Die App zeigt eine kurze
  Anleitung und öffnet den besten Weg, den das Telefon bietet: direkt die Auto-Blocker-Seite, sonst „Sicherheit
  und Datenschutz“, sonst die Einstellungen. Nach der Rückkehr geht das Update weiter
- Scheitert eine Installation auf Samsung so, dass eine Sperre dahinterstecken kann, nennt die Karte den Auto
  Blocker und zeigt denselben Weg
- Nach einem gelungenen Update erinnert die App einmal daran, den Auto Blocker wieder einzuschalten
- Die App schaltet den Auto Blocker nie selbst aus und umgeht ihn nicht. Geräte anderer Hersteller bleiben
  unverändert

Nicht bestätigt: Auf einem echten Samsung-Telefon (One UI) ist nichts davon geprüft. Samsung dokumentiert keinen
direkten Weg zum Auto Blocker und nicht, was eine gesperrte Installation meldet. Welchen Weg das Telefon bietet,
steht unter Einstellungen → App-Update.

## [0.5.7] – 2027-01-02

- Android Auto: Solange das Telefon mit dem Auto verbunden ist, springen „Weiter“ und „Zurück“ immer 30 Sekunden,
  egal woher der Druck kommt – auch Lenkradtasten, die das Auto über Bluetooth schickt, und die Medienkarte am
  Telefon. Bisher machten diese Wege auch im Auto einen Kapitelsprung. Nach dem Trennen gelten wieder die Kapitel
- Die Kapiteltasten in der App und im Widget bleiben auch im Auto Kapiteltasten
- „Über die App“ zeigt den Grund: `NEXT (Auto)` kam von Android Auto, `NEXT (Auto connected)` von woanders,
  während Android Auto verbunden war

Nicht bestätigt: Geprüft auf dem Emulator (Android 14) mit nachgestellter Auto-Verbindung, nicht in einem Auto.

## [0.5.6] – 2027-01-01

- Android Auto: Beim Einsteigen spielt die Folge gleich, auch wenn die App gerade die Folgenliste neu lädt und
  der Empfang schlecht ist. Bisher wartete das Abspielen auf das Ende dieses Abrufs – bei schlechtem Empfang eine
  Minute und länger –, und „Weiter“/„Zurück“ in dieser Zeit gingen verloren. Dasselbe Warten betraf Widget und
  Downloads

Nicht bestätigt: Nachgestellt und behoben auf dem Emulator (Android 14, gedrosseltes Mobilfunknetz), nicht in
einem Auto. Ob das der gemeldete Spulfehler im Auto ist, ist offen.

## [0.5.5] – 2027-01-01

- ±30 Sekunden (und −10 s, Zeitleiste, angetippte Kapitel und Sätze) gehen nicht mehr verloren, wenn man sie
  gleich nach „Abspielen“ oder „Weiterhören“ antippt. Solange der Anfang der Folge noch lud, tat der Tipp bisher
  nichts – bei langsamem Netz mehrere Sekunden lang. Dasselbe gilt für „Vorspulen“/„Zurückspulen“ am Kopfhörer
- Auch mehrere schnelle Tipps auf ±30 in den ersten Augenblicken nach dem Öffnen der App zählen jetzt alle
- Mini-Player: ±30 und Wiedergabe/Pause gelten immer der Folge, die er zeigt. Hatte man über „Neue Folge“ eine
  andere Folge geöffnet, wechselte der Player bisher auf diese, statt zu springen

Nicht bestätigt: Nachgestellt und behoben auf dem Emulator (Android 14), nicht auf dem Galaxy Z Flip 6.

## [0.5.3] – 2026-12-21

- Selbst-Update: Fehlt der App die Erlaubnis „Unbekannte Apps installieren“, öffnet „Installieren“ jetzt direkt
  die passende Systemeinstellung für diese App, mit einem kurzen Hinweis – ohne Erklär-Dialog davor. Nach dem
  Einschalten und der Rückkehr geht das Update ohne erneutes Tippen weiter, mit der schon geladenen Datei
- Die Erlaubnis wird bei jedem Update neu geprüft, nicht nur beim ersten. Manche Telefone (etwa das Galaxy
  Z Flip 6) nehmen sie nach kurzer Zeit von selbst wieder weg; die App führt dann jedes Mal wieder hin
- Kommt man ohne Erlaubnis zurück oder lässt sich die Einstellung nicht öffnen, sagt die App das und nennt den
  Weg von Hand, statt still nichts zu tun. „Einstellung öffnen“ führt erneut hin

Nicht bestätigt: Der Ablauf ist auf dem Emulator geprüft (Android 14), nicht auf dem Galaxy Z Flip 6. Die
Schritte stehen im Systemprotokoll unter `adb logcat -s KiPodcastUpdate` (Zeilen mit „Erlaubnis:“).

## [0.5.2] – 2026-12-21

- Android Auto: „Weiter“ und „Zurück“ springen jetzt immer 30 Sekunden vor bzw. zurück und wechseln nie das
  Kapitel – auf dem Bildschirm und am Lenkrad, auch bei mehreren Drucken hintereinander. Der Doppeldruck für den
  Kapitelsprung entfällt; er hat im Auto nicht zuverlässig geklappt. Ein bestimmtes Kapitel wählt man im Auto
  über den Ordner „Kapitel“. Medienkarte, Sperrbildschirm, Außendisplay und Kopfhörer springen unverändert
  kapitelweise
- Sicherheits-Update: Die mitgelieferte Bibliothek Guava (kommt über Media3) ist jetzt Version 33.7.2 statt
  33.3.1. Die alte Version hat eine Lücke beim Einlesen serialisierter Java-Objekte (GHSA-xxph-c9ww-hj94,
  CVE-2026-102554); die App nutzt diesen Weg nicht, die Lücke war hier also kaum erreichbar

Nicht bestätigt: Die neue Regel für Android Auto ist mit Unit-Tests geprüft, aber nicht in einem Auto. Ein Druck
aus Android Auto steht unter Einstellungen → Über die App als `NEXT (Auto)` bzw. `PREVIOUS (Auto)`.

## [0.5.1] – 2026-12-18

- Mediensteuerung des Systems – Medienkarte in den Schnelleinstellungen und in der Benachrichtigung,
  Sperrbildschirm, Tasten von Bluetooth-Kopfhörern: „Weiter“ und „Zurück“ springen kapitelweise wie in der App.
  Die Regel steht jetzt an einer Stelle und ist geprüft: Jeder Absender bekommt die Kapitel-Sprünge, nur Android
  Auto behält „ein Druck ±30 Sekunden, Doppeldruck Kapitel“
- Einstellungen → Über die App zeigt die letzten Befehle der Mediensteuerung des Systems: Uhrzeit, Befehl,
  Absender und wohin gesprungen wurde. Bleibt die Liste nach einem Tastendruck leer, hat das System der App
  nichts geschickt. Dieselben Zeilen stehen im Systemprotokoll (`adb logcat -s KiPodcastPlayback`)
- Medienkarte: Kapiteltitel und Kapitelmarke („Kapitel 3/7 · Datum“) stehen zusätzlich in den Anzeigefeldern
  der Mediensitzung, damit auch Oberflächen sie zeigen, die nur diese Felder lesen
- Neuer Emulator-Test bedient die echte Medienkarte der System-UI und Medientasten bei geschlossener App
  (Android 14, 16 und 17)

Nicht bestätigt: Auf dem Emulator sprangen die Tasten der Medienkarte schon mit 0.5.0 kapitelweise. Warum sie es
auf dem Galaxy Z Flip 6 (One UI) nicht taten, ist offen – die neue Liste unter „Über die App“ zeigt dort, was
das Gerät tatsächlich schickt.

## [0.5.0] – 2026-12-17

- Widget für den Startbildschirm: Folge, laufendes Kapitel und Fortschritt, mit Tasten für Wiedergabe/Pause,
  Kapitel zurück und nächstes Kapitel – in den Farben des Geräts. Einstellungen → Widget legt es auf den
  Startbildschirm; von Hand geht es über „Widgets“ des Startbildschirms. Ist das Widget hoch genug, steht das
  Kapitel zweizeilig

## [0.4.0] – 2026-12-17

- Farben des Geräts (Material You): Die App übernimmt die Farben des Hintergrundbilds, weiterhin dunkel.
  Einstellungen → Darstellung schaltet zurück auf die Farben der Podcast-Seite
- Kachel für die Schnelleinstellungen („KI-Podcast“): ein Tipper spielt weiter oder hält an – auch wenn die App
  nicht läuft. Ohne Folge im Player beginnt die zuletzt gehörte, sonst die nächste ungehörte oder die neueste
- Kurzbefehle am App-Symbol (lange drücken): „Weiterhören“ und „Neueste Folge“

## [0.3.0] – 2026-12-17

- Außendisplay (Galaxy Z Flip): Der Player füllt das Fenster. Die fünf Tasten nehmen die freie Höhe ein, das
  laufende Kapitel steht zweizeilig (wo nur eine Zeile Platz hat, läuft ein langer Titel durch), und Tempo,
  Schlaf-Timer, „Danach“ und −10 s teilen sich eine Zeile – nichts ragt mehr über den Rand
- Außendisplay: Symbolleiste am unteren Rand statt der Reiterleiste oben. Player, Kapitel, Mitlesen, Shownotes,
  Archiv und Einstellungen sind auf einmal im Bild und mit dem Daumen zu treffen
- Neue Zeitleiste in allen Ansichten: ein durchgehender Balken mit den Kapitelgrenzen im Balken, größerem Griff
  und größeren Zeiten
- Normales Layout: Tempo, Schlaf-Timer, „Danach“, −10 s und „Von vorn“ brechen in eine zweite Zeile um, statt
  rechts abgeschnitten zu sein
- Sprache: Die App spricht Deutsch, auch wenn das Telefon auf Englisch steht. Einstellungen → Sprache: Deutsch,
  English oder „Wie das Gerät“
- „Zurück“ führt aus Archiv, Einstellungen und den Ansichten des Außendisplays erst zum Player und verlässt die
  App erst dort
- Die Meldung „Neue Folge“ kommt leise: Sie steht in der Liste, klingelt und vibriert aber nicht (neuer
  Benachrichtigungs-Kanal; ein Ton lässt sich in den Systemeinstellungen des Kanals wieder einschalten)
- Fühlbarer Tastendruck auf den Tasten des Players (folgt der Einstellung „Haptisches Feedback“ des Geräts)
- Einstellungen → Über die App: Maße des Fensters, belegte Ränder und Rundung der Ecken – für Rückfragen, wenn
  auf einem Gerät etwas verdeckt ist

## [0.2.1] – 2026-12-17

- Selbst-Update: Jede Installation endet jetzt sichtbar – mit „Update auf X.Y.Z installiert“ oder mit dem Grund,
  dem Status des Systems im Wortlaut (zum Beispiel `STATUS_FAILURE_BLOCKED (2)`) und dem Ausweg über den Browser.
  Bis 0.2.0 blieb ein gescheitertes Update ohne jede Meldung
- Das System fragt bei jedem Update selbst nach („Möchtest du diese App aktualisieren?“) – derselbe Weg wie beim
  Installieren von Hand. Das Update ohne Rückfrage des Systems entfällt
- Die Installation geht nach der einmaligen Freigabe „Unbekannte Apps installieren“ auch dann von selbst weiter,
  wenn das System die App beim Umschalten beendet hat
- Benachrichtigung, wenn das System auf die Bestätigung wartet oder das Update installiert hat
- Einstellungen → App-Update: Status der letzten Installation und „Im Browser laden“
- Wer mit 0.1.0 oder 0.2.0 kein Update bekommt: die APK einmal von Hand über die vorhandene App installieren
  (README, Abschnitt „Updates“) – die Daten bleiben erhalten, danach gilt der neue Updater

## [0.2.0] – 2026-12-17

- Faltbare Geräte: kompakte Ansicht für sehr kleine Fenster wie das Außendisplay des Galaxy Flip – fünf große
  Tasten, Zeitleiste und laufendes Kapitel; Kapitel, Mitlesen, Shownotes, Archiv und Einstellungen als Reiter
- Kapitel wie im Hörbuch: „Weiter“ springt zum nächsten Kapitel, „Zurück“ erst an den Kapitelanfang und kurz
  danach ins vorige – in der App, in der Benachrichtigung, am Sperrbildschirm und am Bluetooth-Kopfhörer
- Android Auto: ein Druck auf „Weiter“/„Zurück“ springt 30 Sekunden, ein Doppeldruck ein Kapitel
- Im letzten Kapitel beendet „Weiter“ die Folge: mit „Danach: nächste ungehörte“ läuft die nächste an, sonst
  bleibt die Wiedergabe am Ende stehen (bisher tat die Taste dort nichts)
- Flex-Modus (halb aufgeklappt): Kapitel, Mitlesen und Shownotes über dem Knick, Steuerung darunter
- Auf- und Zuklappen unterbricht die Wiedergabe nicht; Bereich und Reiter bleiben erhalten
- Benachrichtigung, Sperrbildschirm und Auto zeigen die Kapitelmarke („Kapitel 3/7 · …“)
- Kamera-Ausschnitte bleiben frei; Folgen ohne Kapitel springen mit „Weiter“/„Zurück“ 30 Sekunden

## [0.1.0] – 2026-12-17

Erste Version.

- Player mit Kapiteln, synchronem Mitlesen (Satz antippen springt dorthin), Suche im Skript und Shownotes
- Archiv mit Suche, Filtern nach Hörstand, Monatsgruppen und Fortschritt je Folge
- Neue Folgen automatisch im WLAN laden, alte Downloads nach Einstellung aufräumen
- Benachrichtigung, sobald eine neue Folge da ist (ohne Push-Dienst)
- Android Auto: Neueste, Ungehört, Archiv nach Monat, Kapitel; ±30 s und Kapitel vor/zurück
- Tempo 0,8× bis 2×, Schlaf-Timer, „Danach: nächste ungehörte“, gemerkte Position je Folge
- Selbst-Updater: lädt neue Versionen im WLAN, prüft Prüfsumme und Signatur und fragt vor dem Installieren
