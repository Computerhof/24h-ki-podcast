# 24h KI-Podcast

[English](README.md) · **Deutsch**

Ein täglicher, vollautomatisch erstellter Podcast über alles Neue rund um künstliche Intelligenz: Modelle, Forschung, Hardware, Werkzeuge und Regulierung. Jede Folge dauert je nach Nachrichtenlage 20 bis 30 Minuten, ist als Gespräch zweier Sprecher aufgebaut und stützt sich auf Primärquellen.

> **Hinweis zur Sprache:** Die Folgen selbst gibt es **nur auf Deutsch**. Diese Seite, der Player-Code und die Dokumentation sind auf Englisch und Deutsch verfügbar.

<p align="center">
  <img src="cover-512.png" alt="Cover des 24h KI-Podcasts" width="200">
</p>

## Anhören

| | |
|---|---|
| **Web-Player** | https://computerhof.github.io/24h-ki-podcast/ |
| **RSS-Feed** | https://computerhof.github.io/24h-ki-podcast/feed.xml |
| **Android-App (APK)** | https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk |

- **Auf dem Smartphone:** Web-Player öffnen und „Zum Home-Bildschirm“ wählen. Er startet dann wie eine App, ohne Browserleiste.
- **In der Podcast-App:** Feed-Adresse über „Podcast per URL hinzufügen“ eintragen (Apple Podcasts, Pocket Casts, AntennaPod u. a.). Neue Folgen laden dann automatisch und sind offline verfügbar.
- **Android-App:** die APK oben herunterladen und installieren, siehe [Android-App](#android-app).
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

## Android-App

Eine native App für Android 14 und neuer (Kotlin, Jetpack Compose, Media3). Sie steht in keinem Store, sondern wird als signierte APK über die Releases dieses Repositorys verteilt. Die Oberfläche gibt es auf Deutsch und Englisch.

- **Alles, was der Web-Player kann:** Kapitel, synchrones Mitlesen mit Sprung per Antippen, Suche im Skript, Shownotes, Archiv mit Suche und Filtern, Tempo, Schlaf-Timer, „Danach: nächste ungehörte“.
- **Offline:** Neue Folgen laden automatisch im WLAN; alte Downloads werden aufgeräumt (Standard: 7 bleiben).
- **Leise Benachrichtigung**, sobald eine neue Folge da ist (ohne Ton, abschaltbar). Die App fragt morgens selbst nach; es gibt keinen Push-Dienst.
- **Kapitel wie im Hörbuch:** „Weiter“ springt zum nächsten Kapitel; „Zurück“ an den Anfang des laufenden Kapitels und in dessen ersten drei Sekunden ins vorige. Das gilt in der App und in der Mediensteuerung des Systems (Medienkarte in den Schnelleinstellungen und in der Benachrichtigung, Sperrbildschirm, Bluetooth-Kopfhörer); Einstellungen → Über die App zeigt die letzten Befehle, die von dort kamen. Im letzten Kapitel beendet „Weiter“ die Folge (mit „Danach: nächste ungehörte“ läuft die nächste an).
- **„Mehr dazu“:** zu einem Kapitel 5 bis 10 Minuten Vertiefung in einer der nächsten Folgen wünschen. Das braucht Zugriff auf ein privates Repository und funktioniert deshalb nur für den Betreiber des Podcasts.
- **Android Auto:** Neueste, Ungehört, Archiv nach Monat und Kapitel durchblättern. Im Auto springt jeder Druck auf „Weiter“/„Zurück“ (Bildschirm oder Lenkrad) 30 Sekunden, ohne das Kapitel zu wechseln; ein Kapitel wählt man dort über den Ordner „Kapitel“.
- **Widget für den Startbildschirm:** Folge, laufendes Kapitel und Fortschritt, mit Tasten für Wiedergabe/Pause und Kapitel, in den Farben des Geräts.
- **Kachel und Kurzbefehle:** Eine Kachel in den Schnelleinstellungen spielt weiter oder hält an, auch wenn die App nicht läuft; langes Drücken auf das App-Symbol bietet „Weiterhören“ und „Neueste Folge“. Die App übernimmt die Material-You-Farben des Geräts (dunkel); die Farben der Podcast-Seite bleiben in den Einstellungen wählbar.
- **Sprache:** Deutsch als Standard, Englisch auf Wunsch (Einstellungen → Darstellung, Sprache, Widget).
- **Faltbare Geräte und kleine Fenster:** kompakter Player, der sehr kleine Fenster wie das Außendisplay eines Galaxy Z Flip füllt – fünf große Tasten, Zeitleiste mit Kapitelmarken und eine Symbolleiste am unteren Rand für Kapitel, Mitlesen, Shownotes, Archiv und Einstellungen; Flex-Modus, wenn das Telefon halb aufgeklappt ist; Auf- und Zuklappen unterbricht die Wiedergabe nicht.
- Steuerung über **Sperrbildschirm, Bluetooth und Headset**, mit Kapitelmarke („Kapitel 3/7“).

**Installieren:** den [APK-Link](https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk) auf dem Telefon öffnen und die heruntergeladene Datei antippen. Beim ersten Mal fragt Android, ob der Browser Apps installieren darf: für ihn „Unbekannte Apps installieren“ erlauben, zurück und installieren.

**Updates:** Die App aktualisiert sich selbst. Sie sieht beim Öffnen und alle paar Stunden im Hintergrund in den Releases dieses Repositorys nach, lädt eine neue Version von selbst nur im WLAN (nie über Mobilfunk), prüft deren SHA-256-Prüfsumme und das Signaturzertifikat und fragt dann: „Update auf X.Y.Z bereit – installieren?“. Ohne dieses Ja wird nichts installiert. Danach fragt Android selbst noch einmal nach („Möchtest du diese App aktualisieren?“), ersetzt die App und schließt sie dabei; beim nächsten Öffnen steht dort „Update auf X.Y.Z installiert“. Scheitert eine Installation, nennt die App den Grund und den Statuscode des Systems (seit 0.2.1; ältere Versionen blieben stumm). Zum Installieren braucht die App selbst die Erlaubnis „Unbekannte Apps installieren“. Sie prüft sie vor jedem Update, weil manche Telefone (etwa das Galaxy Z Flip 6) sie nach einiger Zeit wieder wegnehmen; fehlt sie, öffnet „Installieren“ direkt die passende Einstellung für diese App (seit 0.5.3). Einschalten und zurückkehren – das Update geht ohne erneutes Tippen weiter. Wer ohne Erlaubnis zurückkommt, bekommt einen Hinweis statt Stille. Auf Samsung-Telefonen sperrt zusätzlich der „Auto Blocker“ (Einstellungen → Sicherheit und Datenschutz → Auto Blocker) Updates von Apps außerhalb der Stores und graut diese Erlaubnis aus; seit 0.5.8 zeigt die App eine kurze Anleitung und öffnet den besten Weg dorthin, den das Telefon bietet (die Auto-Blocker-Seite selbst, sonst „Sicherheit und Datenschutz“, sonst die Einstellungen), setzt das Update danach fort und erinnert einmal daran, den Auto Blocker wieder einzuschalten. Sie schaltet ihn nie selbst aus (auf einem echten Samsung-Telefon noch ungeprüft). Updates funktionieren nur, wenn sie mit demselben Schlüssel signiert sind wie die installierte App. Der Signier-Keystore gehört deshalb in eine Datensicherung – ohne ihn müssten alle die App neu installieren.

**Von Hand aktualisieren** geht immer, und die Daten bleiben erhalten: den [APK-Link](https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk) auf dem Telefon öffnen und die geladene Datei antippen. Android installiert sie über die vorhandene App, weil sie mit demselben Schlüssel signiert ist; Hörstand, Downloads und Einstellungen bleiben. Einmal nötig, wenn sich Version 0.1.0 oder 0.2.0 nicht selbst aktualisiert: Auf einem Galaxy Z Flip 6 ist das Update von 0.1.0 auf 0.2.0 ausgeblieben, und die alte Version nannte keinen Grund (Ursache unbestätigt). Ab 0.2.1 gilt der neue Updater.

**Android Auto** zeigt Apps von außerhalb des Stores erst, wenn einmalig „Unbekannte Quellen“ eingeschaltet ist: auf dem Telefon die Android-Auto-Einstellungen öffnen, ganz unten mehrfach auf „Version“ tippen, bis der Entwicklermodus aktiv ist, dann oben rechts im Menü „Entwicklereinstellungen“ öffnen und „Unbekannte Quellen“ ankreuzen.

**Außendisplay eines Galaxy Z Flip:** Samsung zeigt dort nur Apps, die man freigibt. Laut [Samsung-Hilfe](https://www.samsung.com/us/support/answer/ANS10003463/): Einstellungen → Erweiterte Funktionen → Labs → „Apps allowed on cover screen“ einschalten und die App aktivieren. Diese Liste bietet nur „bestimmte Apps“; für alle anderen Samsungs „Good Lock“ aus dem Galaxy Store installieren, das Modul „MultiStar“ öffnen, „I ♡ Galaxy Foldable“ einschalten und die App dem Launcher-Widget für das Außendisplay hinzufügen ([Samsung-Hilfe, Japan](https://www.samsung.com/jp/support/mobile-devices/coverdisplay-goodlock)). **Unbestätigt:** die deutschen Menünamen (vermutlich „Auf Frontdisplay zugelassene Apps“), ob diese App in der Labs-Liste erscheint, und wie sie auf einem echten Außendisplay aussieht – geprüft wurde auf einem Emulator in der Größe des Außendisplays, nicht auf einem Gerät. Je nach One-UI-Version können Namen und Weg abweichen.

Bauen, Signieren und Veröffentlichen: [`android/README.md`](android/README.md).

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
| `android/` | Native Android-App (nicht Teil der veröffentlichten Seite) |
| `.github/workflows/android.yml` | Baut und testet die App; veröffentlicht bei Tags `app-vX.Y.Z` die signierte APK |
| `.github/dependabot.yml` | Wöchentliche Dependabot-Update-PRs für die GitHub Actions und die Gradle-Abhängigkeiten der Android-App (7 Tage Wartezeit) |

## Datenschutz

- Keine Konten, keine Cookies, keine Statistik-Tools, keine Skripte von Drittanbietern.
- Hörfortschritt, Tempo und Einstellungen liegen **nur im eigenen Browser** (`localStorage`) und werden nie übertragen.
- Auch die Android-App behält Hörstand und Einstellungen auf dem Gerät. Sie spricht nur mit dieser Seite und mit GitHub (Folgen, Audio, App-Updates), ohne Konto und ohne Token. Einzige Ausnahme ist der freiwillige Knopf „Mehr dazu“, den der Betreiber mit einem eigenen GitHub-Schlüssel einrichtet: Er sendet Datum der Folge und Nummer des Kapitels an ein privates Repository. Der Schlüssel liegt verschlüsselt auf dem Gerät und ist von Sicherungen ausgenommen.
- Die Seite ist für Suchmaschinen gesperrt (`noindex`), und der Feed steht in keinem Podcast-Verzeichnis (`itunes:block`).

## Haftungsausschluss

Die Folgen werden automatisch und mit KI-Unterstützung recherchiert, geschrieben und vertont. Trotz der Quellenregeln können sie Fehler enthalten. Bitte prüfe die verlinkten Primärquellen, bevor du dich auf eine Aussage verlässt. Das Projekt steht in keiner Verbindung zu den genannten Firmen oder Einrichtungen. Alle Marken gehören ihren jeweiligen Inhabern.

## Lizenz

Bisher gibt es keine Open-Source-Lizenz. Alle Rechte an Folgen, Skripten und Code sind vorbehalten. Anhören und abonnieren ist natürlich ausdrücklich erwünscht.
