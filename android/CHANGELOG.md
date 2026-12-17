# Änderungen der Android-App

Versionen nach [SemVer](https://semver.org/lang/de/): Major = Bruch, Minor = neue Funktion, Patch = Fehlerbehebung.
Der Abschnitt einer Version wird zum Text des GitHub-Releases `app-vX.Y.Z`; die App zeigt seine ersten Zeilen
in der Update-Benachrichtigung.

## [0.1.0] – 2026-12-17

Erste Version.

- Player mit Kapiteln, synchronem Mitlesen (Satz antippen springt dorthin), Suche im Skript und Shownotes
- Archiv mit Suche, Filtern nach Hörstand, Monatsgruppen und Fortschritt je Folge
- Neue Folgen automatisch im WLAN laden, alte Downloads nach Einstellung aufräumen
- Benachrichtigung, sobald eine neue Folge da ist (ohne Push-Dienst)
- Android Auto: Neueste, Ungehört, Archiv nach Monat, Kapitel; ±30 s und Kapitel vor/zurück
- Tempo 0,8× bis 2×, Schlaf-Timer, „Danach: nächste ungehörte“, gemerkte Position je Folge
- Selbst-Updater: lädt neue Versionen im WLAN, prüft Prüfsumme und Signatur und fragt vor dem Installieren
