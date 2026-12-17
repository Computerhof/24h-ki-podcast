# 24h KI-Podcast

[English](README.md) · **Deutsch**

Ein täglicher, vollautomatisch erstellter Podcast über alles Neue rund um künstliche Intelligenz: Modelle, Forschung, Hardware, Werkzeuge und Regulierung. Jede Folge dauert rund 20 Minuten und stützt sich auf Primärquellen.

> **Hinweis zur Sprache:** Die Folgen selbst gibt es **nur auf Deutsch**. Diese Seite, der Player-Code und die Dokumentation sind auf Englisch und Deutsch verfügbar.

<p align="center">
  <img src="cover-512.png" alt="Cover des 24h KI-Podcasts" width="200">
</p>

## Anhören

| | |
|---|---|
| **Web-Player** | https://computerhof.github.io/24h-ki-podcast/ |
| **RSS-Feed** | https://computerhof.github.io/24h-ki-podcast/feed.xml |

- **Auf dem Smartphone:** Web-Player öffnen und „Zum Home-Bildschirm“ wählen. Er startet dann wie eine App, ohne Browserleiste.
- **In der Podcast-App:** Feed-Adresse über „Podcast per URL hinzufügen“ eintragen (Apple Podcasts, Pocket Casts, AntennaPod u. a.). Neue Folgen laden dann automatisch und sind offline verfügbar.
- Neue Folgen erscheinen **jeden Morgen gegen 05:30 Uhr** (MEZ/MESZ).

## Inhalt jeder Folge

Jede Folge hat denselben Aufbau, damit man sich schnell zurechtfindet:

1. Überblick des Tages
2. Modelle (Veröffentlichungen, Benchmarks, Preise)
3. Hardware & Geopolitik (Chips, Exportkontrollen, Rechenzentren)
4. Software & Werkzeuge
5. Forschung (Paper, Universitäten, Fachjournale)
6. Regulierung & Politik (EU AI Act, nationale Regeln)
7. Ausblick und Merksätze

Fachbegriffe werden kurz erklärt, damit jede Folge auch etwas beibringt.

### Quellenregeln

- **Zuerst Primärquellen:** Blogs und Newsrooms der KI-Labore und Tech-Firmen, Pressestellen von Universitäten, Fachjournale wie *Nature* oder *PNAS*, die EU-Kommission und andere Behörden.
- **Danach seriöse Fachpresse:** zum Beispiel Reuters, AP, Bloomberg, heise oder Phoronix.
- **Aggregatoren und soziale Medien liefern nur Hinweise.** Was nur dort steht, kommt nicht in die Folge oder wird ausdrücklich als *unbestätigt* gekennzeichnet.
- **Die Shownotes nennen alle Quellen**, außerdem die bewusst weggelassenen Meldungen samt Grund.

## Funktionen des Web-Players

| Wiedergabe | Lesen & Navigation | Archiv |
|---|---|---|
| ±30 s und −10 s springen | Kapitel mit Marken auf der Zeitleiste | Suche nach Thema, Firma oder Datum, akzent- und umlauttolerant |
| Tempo von 0,8× bis 2× | **Synchrones Mitlesen:** der aktuelle Satz ist hervorgehoben, ein Satz antippen springt dorthin | Filter: alle / ungehört / angefangen / gehört |
| Gemerkte Position je Folge | Suche im Skript | Nach Monaten gruppiert, lädt je 10 Folgen |
| Steuerung am Sperrbildschirm mit Cover | Shownotes mit allen Quellen | Fortschrittsbalken je Folge |
| Schlaf-Timer (Minuten oder Kapitelende) | Link zur aktuellen Sekunde (`?folge=<datum>&t=<sekunden>`) | Als gehört / ungehört markieren |
| Danach automatisch die nächste ungehörte Folge | Mini-Player beim Scrollen | Hörstatistik |

Tastenkürzel am PC: <kbd>Leertaste</kbd> Wiedergabe/Pause, <kbd>←</kbd>/<kbd>→</kbd> ±30 s, <kbd>N</kbd>/<kbd>P</kbd> nächstes/voriges Kapitel.

## So entsteht eine Folge

```
Recherche ─► Skript ─► Neural-TTS ─► Lautheit ─► Veröffentlichen ─► GitHub Pages
 (Quellen)   (Deutsch)  (je Kapitel,   (ffmpeg, −16 LUFS,   (Release-Anhang +   (Player, Feed,
                         Satz-Zeiten)   MP3 48 kbit/s mono)   Seitendateien)      letzte 30 MP3s)
```

- **Stimme:** Microsoft-Neural-TTS (`de-DE-FlorianMultilingualNeural`). Ist der Dienst nicht erreichbar, springt offline Piper („Thorsten“) ein. Folgen mit der Ersatzstimme haben kein synchrones Mitlesen.
- **Audiodateien** hängen an GitHub-Releases (`ep-JJJJ-MM-TT`), damit die Git-Historie klein bleibt. Der Pages-Workflow kopiert die MP3s der letzten 30 Folgen in die Seite. So kommen sie als `audio/mpeg` und spielen auch in mobilen Browsern zuverlässig.
- Die Produktionswerkzeuge (Aufnahme, Veröffentlichung) laufen lokal und sind **nicht** Teil dieses Repositorys.

## Aufbau des Repositorys

| Pfad | Inhalt |
|---|---|
| `index.html` | Web-Player mit schlankem Index aller Folgen |
| `folgen/<datum>.json` | Shownotes und Skript mit Satz-Zeiten, lädt erst bei Bedarf |
| `suche.json` | Suchtext fürs Archiv (Quellen und Stichworte aus dem Skript), lädt bei der ersten Suche |
| `chapters/<datum>.json` | Kapitel im JSON-Format von [Podcasting 2.0](https://github.com/Podcastindex-org/podcast-namespace/blob/main/docs/1.0.md#chapters) |
| `feed.xml` | RSS-Feed mit iTunes- und Podcasting-2.0-Tags |
| `episodes.json` | Vollständige Folgen-Datenbank, Grundlage für alles oben |
| `manifest.webmanifest` | Web-App-Manifest für den Home-Bildschirm |
| `.github/workflows/pages.yml` | Baut und veröffentlicht die Seite samt Audiodateien |

## Datenschutz

- Keine Konten, keine Cookies, keine Statistik-Tools, keine Skripte von Drittanbietern.
- Hörfortschritt, Tempo und Einstellungen liegen **nur im eigenen Browser** (`localStorage`) und werden nie übertragen.
- Die Seite ist für Suchmaschinen gesperrt (`noindex`), und der Feed steht in keinem Podcast-Verzeichnis (`itunes:block`).

## Haftungsausschluss

Die Folgen werden automatisch und mit KI-Unterstützung recherchiert, geschrieben und vertont. Trotz der Quellenregeln können sie Fehler enthalten. Bitte prüfe die verlinkten Primärquellen, bevor du dich auf eine Aussage verlässt. Das Projekt steht in keiner Verbindung zu den genannten Firmen oder Einrichtungen. Alle Marken gehören ihren jeweiligen Inhabern.

## Lizenz

Bisher gibt es keine Open-Source-Lizenz. Alle Rechte an Folgen, Skripten und Code sind vorbehalten. Anhören und abonnieren ist natürlich ausdrücklich erwünscht.
