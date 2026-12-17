# 24h KI-Podcast

Täglich automatisch erstellter, deutschsprachiger KI-Nachrichtenpodcast (ca. 20 Minuten) aus Primärquellen.

- **Player:** https://computerhof.github.io/24h-ki-podcast/
- **RSS-Feed:** https://computerhof.github.io/24h-ki-podcast/feed.xml (in jeder Podcast-App per „Feed-URL hinzufügen“)

Audio-Dateien liegen als Release-Anhänge (`ep-JJJJ-MM-TT`), damit das Repository klein bleibt.
Erzeugt von `publish.py` (Werkzeuge lokal, nicht in diesem Repository). Inhalte: Sprachausgabe mit Microsoft-Neural-TTS.

## Aufbau der Seite (ab Player 0.4.0)
- `index.html`: Player mit schlankem Index aller Folgen (eingebettet)
- `folgen/<id>.json`: Shownotes und Skript je Folge, mit Satz-Zeiten fürs synchrone Mitlesen (lädt erst beim Öffnen)
- `suche.json`: Suchtext fürs Archiv (Quellen + Stichworte aus dem Skript; lädt beim ersten Tippen ins Suchfeld)
- `chapters/<id>.json`: Kapitel (Podcasting 2.0), `feed.xml`: RSS, `manifest.webmanifest`: Home-Bildschirm-App
- Hörfortschritt, Tempo und Einstellungen liegen nur im Browser des Geräts (localStorage); nichts wird übertragen.
