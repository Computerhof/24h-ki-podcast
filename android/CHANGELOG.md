# Änderungen der Android-App

Versionen nach [SemVer](https://semver.org/lang/de/): Major = Bruch, Minor = neue Funktion, Patch = Fehlerbehebung.
Der Abschnitt einer Version wird zum Text des GitHub-Releases `app-vX.Y.Z`; die App zeigt seine ersten Zeilen
in der Update-Benachrichtigung.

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
