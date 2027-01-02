# TASKS – Android-App

Checkliste für die native App (Branch `Computerhof/android-app`, PR #1). Erledigtes wird abgehakt, Neues ergänzt.
„Erledigt“ heißt hier: umgesetzt und in der CI gebaut, getestet (Logik) und mit Lint geprüft.
Was nur auf einem echten Gerät prüfbar ist, steht unten unter „Noch auf dem Gerät zu prüfen“.

## Grundgerüst
- [x] Gradle-Projekt (`android/`, Wrapper, Kotlin DSL, Version Catalog)
- [x] `.gitignore` (Keystores, `local.properties`, Build-Ausgaben)
- [x] Modul `:core` (reine Logik) mit Unit-Tests
- [x] Modul `:app` (Compose, Media3, WorkManager)

## Pflichtfunktionen
- [x] Offline vorladen (WorkManager, nur WLAN, Aufräumen nach Einstellung)
- [x] Benachrichtigung bei neuer Folge (Polling, POST_NOTIFICATIONS)
- [x] Android Auto (`MediaLibraryService`, Browse-Baum, ±30 s, Kapitel vor/zurück)
- [x] Mitlesen, Kapitel, Shownotes
- [x] Archiv mit Suche, Filtern, Monatsgruppen, Fortschritt, „als gehört markieren“
- [x] Position je Folge, Tempo, Schlaf-Timer, „Danach: nächste ungehörte“
- [x] Dunkles Design, App-Icon aus `cover-512.png`
- [x] Versionsanzeige, `CHANGELOG.md`

## Selbst-Updater (Zusatzauftrag vom 17.12.2026)
- [x] Logik in `:core`: Tag-Filter `app-v*`, SemVer-Vergleich, SHA-256-Prüfung, mit Tests
- [x] Prüfung beim Start und täglich im Hintergrund (GitHub-Releases, ohne Token)
- [x] APK nur im WLAN vorladen, Prüfsumme und Signaturzertifikat prüfen
- [x] Benachrichtigung „Update bereit“, Installation über `PackageInstaller`
- [x] Führung zu „Unbekannte Apps installieren“, falls nicht erlaubt
- [x] Einstellungen: „Nach Updates suchen“, Version, Schalter „automatisch im WLAN laden“
- [x] Release-Workflow hängt `24h-ki-podcast.apk.sha256` an
- [x] Doku: Updater, einmalige Freigabe, gleicher Signierschlüssel

## CI und Signatur
- [x] `pages.yml`: `android/**` nicht deployen
- [x] `android.yml`: Debug + Tests + Lint, Release bei Tag `app-v*`, Test-Release per `workflow_dispatch`
- [x] Release-Keystore außerhalb des Repos, Actions-Secrets gesetzt
- [x] Signierte Test-APK als Actions-Artefakt gebaut und geprüft (Lauf 50010846744: apksigner, Zertifikat, Prüfsumme)

## Dokumentation
- [x] `android/README.md`
- [x] Abschnitt „Android app“ in `README.md` und `README.de.md`

## Pull Request
- [x] PR gegen `main` geöffnet (#1)
- [x] Checks grün auf dem letzten Stand, PR bereit zum Review

## Version 0.2.0 – Faltbare Geräte, Kapitel-Navigation, Android-Auto-Tasten (Auftrag vom 17.12.2026)
Branch `Computerhof/android-app-0-2`. „Erledigt“ heißt wie oben: umgesetzt, in der CI gebaut, Logik mit Unit-Tests.

### Faltbare Geräte / kleines Außendisplay
- [x] Aufteilung nach tatsächlicher Fenstergröße (`WindowLayout` in `core`, mit Tests)
- [x] Kompakte Ansicht: Titel und Kapitel einzeilig, Zeitleiste, fünf Tasten (mind. 56 × 64 dp)
- [x] Reiter für Kapitel, Mitlesen, Shownotes, Archiv, Einstellungen; Mini-Player außerhalb des Player-Reiters
- [x] Alles schiebbar, Texte gekürzt, Statusleiste/Navigationsleiste/Kamera-Ausschnitte frei
- [x] Zustand übersteht Auf- und Zuklappen (`rememberSaveable`, ViewModel); Wiedergabe läuft im Dienst weiter
- [x] `resizeableActivity="true"`, keine feste Ausrichtung
- [x] Flex-Modus (Jetpack WindowManager `FoldingFeature`): Inhalte über dem Knick, Steuerung darunter
- [x] Doku: App auf dem Außendisplay zulassen (Labs / Good Lock MultiStar), Unbestätigtes gekennzeichnet

### Kapitel wie im Hörbuch
- [x] Regeln in `core` (`ChapterNavigation`), mit Tests; `ChapterPlayer` reicht „Weiter“/„Zurück“ an den Dienst
- [x] Letztes Kapitel: nächste Folge nur mit „Danach: nächste ungehörte“, sonst Ende der Folge
- [x] Kapiteltasten der App schicken dem Dienst einen Befehl (eine Stelle für die Regeln)
- [x] Kapitelmarke „Kapitel 3/7 · …“ in Benachrichtigung, Sperrbildschirm, Auto
- [x] Ohne Kapitel: ±30 s

### Android Auto
- [x] Einzeldruck ±30 s, Doppeldruck (450 ms) Kapitel ab der Ausgangsstelle (`AutoSkipGesture`, mit Tests)
- [x] Erkennung über das Controller-Paket `com.google.android.projection.gearhead` (Befehle und Medientasten)
- [x] Zusätzliche ±30-s-Knöpfe (gab es schon in 0.1.0)

### Rahmen
- [x] Version 0.2.0 (`appVersionName`; der `versionCode` 200 ergibt sich daraus), `CHANGELOG.md`
- [x] `android/README.md`, `README.md`, `README.de.md`
- [x] Rauchtest erweitert: Kapitel-Sprünge, Außendisplay-Größen, Auf-/Zuklappen, Querformat
- [x] PR gegen `main` geöffnet (#2), Check „Debug-Build, Tests, Lint“ grün
- [x] Rauchtest auf dem Emulator gelaufen (Lauf 50068644997, bestanden), Bildschirmfotos 10–20 angesehen:
      Außendisplay 330 × 343 dp und 360 × 374 dp ohne Abschneiden, fünf Tasten je rund 60 × 64 dp, Reiter
      Kapitel/Mitlesen/Shownotes/Archiv/Einstellungen, aufgeklappt, Querformat

## Version 0.2.1 – Selbst-Update bleibt ohne Meldung aus (Auftrag vom 17.12.2026)
Branch `Computerhof/android-updater-0-2-1`. Gemeldet von Chris (Galaxy Z Flip 6): 0.1.0 hat 0.2.0 gefunden und
geladen, „Installieren“ getippt, bestätigt – danach nichts, kein Update, keine Meldung.

### Ursache
- [x] Veröffentlichte APKs verglichen: gleiches Zertifikat (SHA-256 `66b02f72…4340d`), `versionCode` 100 → 200 –
      weder Signaturkonflikt noch stilles Downgrade
- [x] Ablauf im Code geprüft: Auftrag an den Empfänger ist veränderlich (`FLAG_MUTABLE`) und explizit, Empfänger
      steht im Manifest (nicht exportiert), Sitzung wird abgeschickt, `REQUEST_INSTALL_PACKAGES` ist erklärt
- [x] Auf dem Emulator nachgestellt (Lauf 50101499262): 0.1.0 aktualisiert sich dort auf 0.2.0, ohne Rückfrage
      des Systems – der Fehler tritt dort nicht auf
- [x] Bestätigter Fehler im Code bis 0.2.0: Kein Ausgang einer Installation wurde auf der Karte gezeigt (Fehler
      nur in den Einstellungen, Abbruch und verschwundene Sitzung gar nicht)
- [ ] **Unbestätigt:** warum die Installation auf dem Flip 6 ausblieb. Die alte Version zeigt den Status des
      Systems nicht; ab 0.2.1 steht er auf der Karte und in den Einstellungen

### Korrektur
- [x] Jeder Ausgang sichtbar: Karte mit Grund, Status und Meldung des Systems, „Im Browser laden“, „Erneut versuchen“
- [x] Jede Rückmeldung im Systemprotokoll (`adb logcat -s KiPodcastUpdate`)
- [x] Installation wird mit Version und Sitzung notiert; nach einem Neustart steht fest, was aus ihr wurde
- [x] Das System fragt immer selbst nach (`USER_ACTION_REQUIRED`); `UPDATE_PACKAGES_WITHOUT_USER_ACTION` entfällt
- [x] Rückfrage des Systems öffnet die sichtbare Oberfläche, nicht mehr der Empfänger im Hintergrund;
      ist die App nicht zu sehen, meldet sich eine Benachrichtigung
- [x] Das Ja des Nutzers übersteht das Beenden der App beim Umschalten der Freigabe (15 Minuten gültig)
- [x] „Update auf X.Y.Z installiert“ nach dem Neustart, auch beim Update von 0.1.0/0.2.0 aus
- [x] Karte zur Installation auch auf dem kleinen Außendisplay (dort entfallen nur die Hinweise auf neue Versionen)

### Tests
- [x] `InstallStatus` in `core` mit Unit-Tests (Namen, Einordnung, Urteil nach Neustart, Gültigkeit des Ja)
- [x] Vertragstest in `app`: Zahlen in `core` = `PackageInstaller.STATUS_*`
- [x] Emulator-Test `ci/update-test.sh`: veröffentlichte Version → gebaute APK
- [x] Emulator-Test für den Updater dieses Stands (Ausgangs-APK 0.0.1): Prozess beendet, Rückfrage abgelehnt,
      zweiter Versuch, Erfolgsmeldung
- [x] Emulator-Läufe auf dem letzten Stand grün (Lauf 50127105900, Commit `c93783e`): Rauchtest bestanden;
      0.1.0 → 0.2.1 und 0.2.0 → 0.2.1 über den Updater der alten Version (dort ohne Rückfrage des Systems, ein
      Tipper); 0.0.1 → 0.2.1 über den Updater dieses Stands: Prozess beendet → Rückfrage erscheint von selbst →
      abgelehnt → Karte nennt `STATUS_FAILURE_ABORTED (3)` → „Erneut versuchen“ → installiert und gemeldet
- [x] Vom Lauf 50123441690 gefunden: Der Paket-Installer des Emulators schreibt seine Knöpfe groß („CANCEL“,
      „UPDATE“) → der Test sucht sie ohne Rücksicht auf die Schreibweise und nur im Paket-Installer

### Rahmen
- [x] Version 0.2.1, `CHANGELOG.md`
- [x] `android/README.md`, `README.md`, `README.de.md` – mit dem Weg von Hand
- [x] PR gegen `main` geöffnet (#3), Check „Debug-Build, Tests, Lint“ grün

## Version 0.3.0 – Außendisplay-Layout und Android-Funktionen (Auftrag vom 17.12.2026)

Eigener Branch `Computerhof/android-app-0-3`, eigener PR (#7); baut auf 0.2.1 auf (seit dem Merge von #3 in `main`).

### Außendisplay (Foto vom Galaxy Z Flip 6: 748 × 720 Pixel, 374 × 360 dp, keine Systemleisten)
- [x] Player füllt das Fenster: Tasten bekommen die freie Höhe (`FlexColumn`), drei Stufen nach Höhe
- [x] Kapitel zweizeilig; wo nur eine Zeile Platz hat, läuft ein langer Titel durch
- [x] Zeitleiste: ein Balken, Kapitelgrenzen im Balken, größerer Griff, größere Zeiten (auch im normalen Layout)
- [x] Zusatztasten (Tempo, Schlaf-Timer, Danach, −10 s) teilen sich die Breite – nichts ragt über den Rand
- [x] Symbolleiste unten statt Reiterleiste oben; sechs Ziele auf einmal im Bild
- [x] „Zurück“ führt erst zum Player (`BackHandler`, `enableOnBackInvokedCallback`)
- [x] Abgerundete untere Ecken: Symbolleiste rückt ein (`RoundedCorner`) – **unbestätigt** auf dem Flip 6
- [x] Einstellungen → Über die App: Fenstermaße, Ränder, Ecken, Ausschnitte (für die Rückfrage vom Gerät)
- [x] Rauchtest: Größen 720 × 748 (zwei Dichten), 748 × 720 und 748 × 870; Zusatztasten und Symbolleiste im Bild
      (Lauf 50136661574 grün: alle Tasten ≥ 56 dp breit, nichts außerhalb des Fensters)
- [x] Bildschirmfotos vorher/nachher im PR (`docs/screenshots/0.3.0/`; „vorher“ in 748 × 720 gibt es nur als
      Foto vom Gerät, nicht aus dem Emulator)
- [ ] Später: Wischen zwischen den Ansichten (kollidiert mit Zeitleiste und seitlichem Schieben)

### Sprache
- [x] Befund: Die deutschen Texte sind vollständig (gleiche Namen in `values` und `values-en`). Die App folgte
      bisher der Sprache des Telefons – auf einem englisch eingestellten Telefon war sie deshalb englisch
- [x] Deutsch als Standard: einmalig beim ersten Start gesetzt (`AppLanguage.applyDefault`), solange nichts gewählt ist
- [x] Einstellungen → Sprache: Deutsch, English, „Wie das Gerät“
- [x] Benachrichtigungs-Kanäle bekommen nach einem Sprachwechsel neue Namen
- [x] Rauchtest: erster Start auf englischem Emulator ist deutsch (Lauf 50136661574: „Locales … are [de]“)

### Android-Funktionen (Reihenfolge des Auftrags)
- [x] 1 Material You: dynamische Farben (0.4.0, PR #5) · [x] Symbol mit einfarbiger Ebene war schon da ·
      [x] Rand-zu-Rand war schon da · [x] vorausschauendes „Zurück“ eingeschaltet
- [x] 2 Sprache je App (siehe oben)
- [x] 3 Widget für den Startbildschirm (Glance; 0.5.0, PR #6) · [ ] Außendisplay-Widget von Samsung: ausgelassen –
      keine öffentliche, ohne Gerät prüfbare Schnittstelle
- [x] 4 Schnelleinstellungs-Kachel und App-Kurzbefehle (0.4.0, PR #5)
- [x] 5 Wiedergabe fortsetzen (`onPlaybackResumption` war schon da) · Meldung „neue Folge“: Schalter und
      Standard „an“ waren schon da; neu ist der leise Kanal `new_episode_quiet` (der alte Kanal wird entfernt)
- [ ] 6 Sprachsuche (`MEDIA_PLAY_FROM_SEARCH`, `onSearch`) und Android Auto waren schon da – **unbestätigt**,
      auf dem Gerät und im Auto prüfen (im Emulator nicht testbar)
- [x] 7 Fühlbarer Tastendruck auf den Tasten des Players · [ ] große Schrift/TalkBack durchgehen

### Rahmen
- [x] Version 0.3.0, CHANGELOG, READMEs
- [x] PR #7 gegen `main`, Checks grün. (Zuerst PR #4 gegen den Branch von 0.2.1; GitHub hat ihn geschlossen, als
      nach dem Merge von #3 dieser Branch gelöscht wurde. `main` ist per Merge aufgenommen – Inhalt unverändert)

## Version 0.4.0 – Material You, Kachel, Kurzbefehle (Folgeauftrag vom 17.12.2026)

Eigener Branch `Computerhof/android-app-0-4`, eigener PR; baut auf dem Branch von 0.3.0 auf.

- [x] Farben des Geräts: `Brand` ist beobachtbar und übernimmt die dunkle Material-You-Palette; Schalter unter
      Einstellungen → Darstellung (Standard: an), sonst Farben der Website
- [x] Hervorhebungen im Mitlesen lesen die Farben bei jedem Gebrauch (waren feste Werte)
- [x] Wiedergabedienst: Befehle `COMMAND_TOGGLE` und `COMMAND_PLAY_LATEST`, Stand `NowPlaying` für außen
- [x] `PlaybackRemote`: kurz verbinden, Befehl schicken, Antwort abwarten
- [x] Kachel für die Schnelleinstellungen (`PlaybackTileService`, „aktiv“, umschaltbar)
- [x] Kurzbefehle „Weiterhören“ und „Neueste Folge“ (beim Start angemeldet, weil das Ziel den Paketnamen braucht)
- [x] Rauchtest: Kachel (laufende App und aus dem Stand), Kurzbefehl „Neueste Folge“ – Lauf 50140618477 grün,
      Bilder in `docs/screenshots/0.4.0/`
- [ ] **Unbestätigt:** Kachel auf einem Galaxy (One UI) – Start des Vordergrunddienstes aus der Kachel
- [x] Widget für den Startbildschirm: eigener PR (0.5.0); Außendisplay-Widget von Samsung ausgelassen (nicht
      öffentlich dokumentiert, ohne Gerät nicht prüfbar)
- [ ] Offen: helles Design zu den Farben des Geräts (die App ist dunkel gestaltet)
- [x] Version 0.4.0, CHANGELOG, READMEs
- [x] PR #5 geöffnet (baut auf PR #4 auf), Checks grün

## Version 0.5.0 – Widget für den Startbildschirm (Folgeauftrag vom 17.12.2026)

Eigener Branch `Computerhof/android-app-0-5`, eigener PR; baut auf dem Branch von 0.4.0 auf.

- [x] `WidgetRules` in `core` (welche Folge, welches Kapitel, wie weit gehört) mit Unit-Tests
- [x] Widget mit Jetpack Glance 1.1.1 (einzige neue Abhängigkeit): Folge, Kapitel, Fortschritt, drei Tasten;
      Farben des Geräts
- [x] Tasten schicken dem Wiedergabedienst Befehle (`PlaybackRemote`); neu gezeichnet wird bei jeder Änderung
      von Wiedergabe, Kapitel und Folgenliste
- [x] Einstellungen → Widget: auf den Startbildschirm legen (`requestPinAppWidget`), sonst Weg von Hand
- [x] R8: Befehlsklasse des Widgets bleibt erhalten (`proguard-rules.pro`)
- [x] Rauchtest: Widget über die Einstellungen anlegen, auf dem Startbildschirm ablesen, Wiedergabe,
      nächstes Kapitel, Pause – Lauf 50140629398 grün, Bilder in `docs/screenshots/0.5.0/`
- [x] Gefunden im Bild: In einem hohen Widget blieb die Mitte leer und das Kapitel war abgeschnitten →
      ab 150 dp Höhe zwei Kapitelzeilen (`SizeMode.Exact`), im Bild bestätigt in Lauf 50144005640
- [ ] Später: Vorschaubild für die Widget-Auswahl (dort steht bisher nur das App-Symbol)
- [ ] **Unbestätigt:** Widget auf One UI (Galaxy) – geprüft nur auf dem Startbildschirm des Emulators
- [ ] Nicht gebaut: Außendisplay-Widget von Samsung (Schnittstelle nicht öffentlich dokumentiert, ohne Gerät
      nicht prüfbar)
- [x] Version 0.5.0, CHANGELOG, READMEs
- [x] PR #6 geöffnet (baut auf PR #5 auf), Checks grün

## Version 0.5.1 – Kapitel-Sprünge in der Mediensteuerung des Systems (Auftrag vom 18.12.2026)

Eigener Branch `Computerhof/android-app-0-5-1` von `main` (0.5.0). Gemeldet von Chris (Galaxy Z Flip 6, One UI):
„Wenn man den internen Mediaplayer nutzt ohne die eigentliche App zu verwenden, kann man nicht in den Kapiteln
weiterschalten mit weiter oder zurück.“ In der App selbst funktionieren die Kapitel-Sprünge.

### Ursache
- [x] Code gelesen: „Weiter“/„Zurück“ der Mediensitzung laufen seit 0.2.0 über `ChapterPlayer` in dieselbe Regel
      wie die Tasten der App; geprüft war bisher nur der Weg über Medientasten, nur auf Android 14
- [x] Media3 1.11.1 (Quellen) und die System-UI von Android 16 (`Media3ActionFactory`, AOSP) gelesen: Alle Wege –
      klassische Mediensitzung, Medientaste, Aktion der Benachrichtigung, Media3-Controller – enden in
      `ChapterPlayer.seekToNext/Previous`; kein Fehler im Code gefunden
- [x] Auf dem Emulator nachgestellt (`ci/media-controls-test.sh`, Lauf 50249789388 und 50251695731, Stand 0.5.0
      plus Protokollzeile): Die Medienkarte der System-UI springt auf Android 14 und 16 **richtig** – der Fehler
      zeigt sich dort nicht
- [ ] **Unbestätigt:** Ursache auf dem Galaxy Z Flip 6 (One UI). Ohne Gerät nicht nachstellbar; Websuche ohne
      Treffer zu einer Abweichung von One UI. Offen ist, was dort genau geschieht (Tasten fehlen oder sind grau,
      nichts passiert, 30-Sekunden-Sprung, Neustart der Folge) und auf welcher Oberfläche (Schnelleinstellungen,
      Sperrbildschirm/Now Bar, Außendisplay) – die neue Liste unter „Über die App“ zeigt es

### Korrektur
- [x] Kapitel-Sprünge für alle Controller außer Android Auto: Regel nach Absender in `core` (`RemoteSkip`), der
      Wiedergabedienst fragt nur noch sie. Verhalten wie 0.5.0, jetzt an einer Stelle und mit Tests
- [x] Android Auto unverändert: ein Druck ±30 s, Doppeldruck Kapitel (nur Paket
      `com.google.android.projection.gearhead`)
- [x] Kapitel in den Metadaten der Medienkarte: Titel = Kapiteltitel und Zeile darunter = „Kapitel 3/7 · Datum“
      waren schon da; zusätzlich in den Anzeigefeldern (`displayTitle`, `subtitle`, `description`)
- [x] Jeder Befehl von außen im Systemprotokoll (`adb logcat -s KiPodcastPlayback`) und in der App unter
      Einstellungen → Über die App: Uhrzeit, Befehl, Absender, Medientaste, Sprung (`RemoteCommand`,
      `RemoteCommandJournal`; letzte acht, nur im Speicher)
- [x] Verworfen: eigene Tasten auf den Plätzen von „Weiter“/„Zurück“ (nähme Android Auto und Kopfhörern die
      Befehle „nächster/voriger Titel“) und eine Wiedergabeliste aus Kapiteln (großer Umbau ohne Beleg, dass er hilft)

### Tests
- [x] Unit-Tests in `core`: `RemoteSkipTest` (jeder Absender außer Auto kapitelweise, zwei schnelle Drucke = zwei
      Kapitel, letztes Kapitel = Folgenende, ohne Kapitel ±30 s, Auto Einzel-/Doppeldruck, nur das genaue Paket
      gilt als Auto) und `RemoteCommandJournalTest` – lokal 135 Tests, 0 Fehler
- [x] Emulator-Test `ci/media-controls-test.sh`: Medienkarte (Pause und Wiedergabe), Zusatztasten ±30 s,
      Medientasten ohne offene App, letztes Kapitel, Protokollzeilen der App
- [x] CI-Job `media-controls-test` (von Hand: `media_controls_test=true` oder mit `emulator_test=true`), Android
      14, 16 und 17
- [x] Der Schalter `com.android.systemui.media_controls_button_media3` (Medienkarte über Media3) lässt sich im
      Abbild von Android 16 nicht setzen („no aconfig flag“, Lauf 50251695731) → stattdessen ein Lauf mit Android 17
- [x] Emulator-Läufe auf dem Stand 0.5.1 grün (Lauf 50254320412): Mediensteuerung des Systems mit Android 14, 16
      und 17, dazu Rauchtest und Update-Tests. Die Protokollzeilen nennen jeden Druck, z. B.
      `NEXT system 0:12 -> 0:49` und `NEXT system [MEDIA_NEXT android] 3:47 -> 8:43`

### Rahmen
- [x] Version 0.5.1, `CHANGELOG.md`
- [x] `android/README.md`, `README.md`, `README.de.md`
- [x] PR #8 gegen `main`, Checks grün – Merge und Tag `app-v0.5.1` erst nach Freigabe

## Version 0.5.2 – Sicherheits-Update Guava (Sicherheits-Durchsicht vom 21.12.2026)
- [x] Transitive Abhängigkeiten (`:app:dependencies --configuration releaseRuntimeClasspath`) gegen OSV geprüft:
      einziger Treffer `com.google.guava:guava:33.3.1-android` (über `media3-common`), GHSA-xxph-c9ww-hj94
- [x] Constraint auf `guava 33.7.2-android` in `app/build.gradle.kts` (Version im Katalog), `appVersionName` 0.5.2,
      CHANGELOG
- [ ] Constraint entfernen, sobald Media3 selbst Guava >= 33.7.2 verlangt
- [ ] Release `app-v0.5.2` taggen (Entscheidung Chris)

## Version 0.5.2 – Android Auto: „Weiter“/„Zurück“ immer ±30 s (Auftrag vom 21.12.2026)

Eigener Branch `Computerhof/android-app-0-5-2` von `main`. Auftrag von Chris: Im Auto sollen „Weiter“/„Zurück“
immer 30 Sekunden springen, ohne Kapitelwechsel; „ein Druck ±30 s, Doppeldruck Kapitel“ klappt dort nicht
zuverlässig. Alle anderen Steuerungen bleiben bei den Kapitel-Sprüngen (auf dem Flip 6 mit 0.5.1 bestätigt).

- [x] Version: `main` stand durch das Guava-Update schon auf 0.5.2, `app-v0.5.2` ist aber nicht getaggt →
      die Änderung kommt in dasselbe, noch unveröffentlichte 0.5.2 (kein Sprung auf 0.5.3)
- [x] `RemoteSkip` (core): Android Auto → `ChapterNavigation.seconds` (±30 s), jeder andere Absender unverändert
      `ChapterNavigation.chapter`. Die Regel hat kein Gedächtnis mehr und ist ein `object`
- [x] `AutoSkipGesture` (Doppeldruck, 450 ms) samt Tests entfernt; `SkipTarget.Stay` entfernt (kam nur von dort)
- [x] `PlaybackService`: fragt `RemoteSkip` direkt; der Zweig für Medientasten aus Android Auto bleibt und
      springt jetzt ebenfalls immer ±30 s
- [x] Unit-Tests `RemoteSkipTest`: Auto „Weiter“ nie ins nächste Kapitel (Mitte, vor der Grenze, auf dem
      Kapitelanfang, letztes Kapitel), Auto „Zurück“ nie an einen Kapitelanfang (auch in den ersten drei
      Sekunden), mehrere Drucke hintereinander je 30 s, Ende der Folge, ohne Kapitel, andere Absender nach einem
      Druck aus dem Auto unverändert kapitelweise
- [x] Text unter Einstellungen → Android Auto (de/en), `CHANGELOG.md`, `android/README.md`, `README.md`,
      `README.de.md`. Unter „Über die App“ steht die Auto-Regel nicht, dort war nichts zu ändern
- [ ] **Unbestätigt:** Verhalten im Auto. Springt eine Taste dort weiterhin kapitelweise, kam der Druck nicht
      über die Android-Auto-App (z. B. Lenkradtasten über Bluetooth) – die Liste unter „Über die App“ zeigt es
- [ ] Offen: Im Auto tun die eigenen ±30-s-Knöpfe jetzt dasselbe wie „Weiter“/„Zurück“ – entscheiden, ob sie
      dort bleiben sollen (Entscheidung Chris)
- [x] Emulator-Test der System-Mediensteuerung auf diesem Stand grün (Lauf 50785172726, Commit `80d2d9d`,
      Android 14, 16 und 17): Medienkarte und Medientasten springen unverändert kapitelweise, z. B.
      `NEXT system 0:12 -> 1:19` und `NEXT system [MEDIA_NEXT android] 5:52 -> 10:02`; kein Sprung als `(Auto)`
- [x] `:core:test` lokal 126 Tests, 0 Fehler (vorher 135: 13 Tests des Doppeldrucks entfernt, 4 neue für Auto)
- [x] PR #12 gegen `main`, Check „Debug-Build, Tests, Lint“ grün (Lauf 50784707625) – Merge und Tag
      `app-v0.5.2` erst nach Freigabe

## Version 0.5.3 – Erlaubnis „Unbekannte Apps installieren“ bei jedem Update (Auftrag vom 21.12.2026)

Eigener Branch `Computerhof/android-app-version-update-2` von `main`. Auftrag von Chris: Das Galaxy Z Flip 6
(One UI) nimmt die Erlaubnis „Unbekannte Apps installieren“ nach kurzer Zeit wieder weg. Beim Updaten soll die
App sie prüfen, sonst direkt zur Systemeinstellung führen und danach ohne erneutes Tippen weitermachen.

- [x] Befund: Geprüft wurde schon bei jeder Installation (`canRequestPackageInstalls()`), aber vor der
      Einstellung stand ein eigener Erklär-Dialog, und zurück ohne Erlaubnis kam derselbe Dialog wieder
- [x] Regel in `core` (`InstallPermission`): beim Tippen „installieren“ oder „Einstellung öffnen“; bei der Rückkehr
      „weiter“, „Hinweis“, „vergessen“ (keine APK mehr) oder nichts (Einstellung war noch nicht offen)
- [x] `PodcastViewModel`: Einstellung direkt anfordern; Rückkehr erst nach einem Verlassen der App zählen (Start
      aus der Benachrichtigung klagt nicht zu früh); neuer Prozess mit offenem Ja zählt als Rückkehr
- [x] `UpdateUi`: Einstellung mit `package:`-Adresse und kurzem Hinweis (Toast) öffnen; Dialog „Installieren noch
      nicht erlaubt“ nur noch bei weiter fehlender Erlaubnis oder wenn die Einstellung nicht aufgeht, Text schiebbar
- [x] Protokollzeilen „Erlaubnis: …“ unter `adb logcat -s KiPodcastUpdate`
- [x] Unit-Tests `InstallPermissionTest` (9), lokal grün
- [x] `ci/update-test.sh`: alte Updater mit Dialog, neuer ohne; zurück ohne Erlaubnis → Hinweis; Erlaubnis vor dem
      zweiten Versuch entzogen → Einstellung öffnet sich wieder direkt, danach Rückfrage des Systems von selbst
- [x] Version 0.5.3, `CHANGELOG.md`, `android/README.md`, `README.md`, `README.de.md`
- [x] PR #15 gegen `main`, Check „Debug-Build, Tests, Lint“ grün (Lauf 50843942856)
- [x] Emulator-Lauf auf diesem Stand grün (Lauf 50843984224, Commit `0d0dfb2`): Rauchtest, Mediensteuerung
      (Android 14, 16, 17), Update 0.5.2 → 0.5.3 über den alten Updater (mit Erklär-Dialog) und 0.0.1 → 0.5.3 über
      den neuen: Einstellung direkt (Bild `neu-02`), zurück ohne Erlaubnis → „Installing not allowed yet“
      (`neu-03`), nach Entziehen der Erlaubnis öffnet „Try again“ die Einstellung wieder direkt (`neu-07`), danach
      kommt die Rückfrage des Systems von selbst; im Protokoll zweimal „Erlaubnis erteilt – Installation geht weiter“
- [ ] **Unbestätigt:** Der Hinweis-Toast ist auf dem Bildschirmfoto der Einstellung (`neu-02`) nicht zu sehen –
      ob er nicht erschien oder nur schon/noch nicht im Bild war, zeigt der Lauf nicht
- [ ] **Unbestätigt:** Ablauf auf dem Galaxy Z Flip 6 (Wortlaut der Einstellung bei One UI, ob One UI die App beim
      Umschalten beendet, ob der Hinweis-Toast über der Einstellung erscheint)

## Version 0.5.5 – ±30 Sekunden springen nicht immer (Auftrag vom 01.01.2027)

Branch `Computerhof/fix-android-seek-forward` von `main` (0.5.4 ist vom offenen PR #16 belegt). Meldung von Chris:
„Seit einem unsrer letzten app updates spinnt außerdem die vor/rückspul Funktion. Es klappt nicht immer mit den
30 Sekunden.“ Wo genau, ist nicht bekannt, deshalb alle Bedienwege geprüft.

- [x] Ursache: Solange der Anfang der Folge lädt, meldet ExoPlayer die Datei als nicht spulbar und nimmt
      `COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM` weg; `MediaController.seekTo(position)` in `moveTo`/`playFrom` tut dann
      nichts, im Protokoll steht nur `MCImplBase: Controller isn't allowed to call command= 5`. Ebenso die Tasten
      „Vorspulen“/„Zurückspulen“
- [x] Nachgestellt auf dem Emulator (Android 14): „Abspielen“, sofort ±30 → Tipp verloren, mit 0.5.3 (Lauf
      53148708751) und genauso mit 0.2.1 (Lauf 53149656609). Der Fehler ist also älter als die letzten Updates
- [x] Fix: Sprung über den Index des Eintrags (`PodcastViewModel.seek`), Laden mit `setMediaItems(…, 0, Stelle)`
      (sonst rechnet ±30 bis zur Antwort des Dienstes ab 0), `ChapterPlayer` bietet das Spulen schon beim Laden an
- [x] Mini-Player: ±30 und Wiedergabe/Pause meinen die geladene Folge, nicht die angezeigte (wechselte die Folge)
- [x] Tipps vor der Verbindung zum Wiedergabedienst: Warteschlange statt eines einzigen Platzes; `isLoaded` fragt
      den Player selbst (sonst rechneten alle wartenden Tipps ab derselben Stelle, Lauf 53151285066), und zwischen
      zwei Aufträgen liegen 2 ms (sonst meldet Media3 mitunter die Stelle vor dem Sprung, Lauf 53153098231)
- [x] Test `ci/skip-test.sh` mit Prüf-App für Android Auto (`ci/auto-probe`), Workflow-Eingabe `skip_test`
- [x] In 0.5.3 und jetzt richtig, ob in der Pause oder während der Wiedergabe: Player, Mini-Player,
      Außendisplay-Größe, Medienkarte, Medientasten, Android Auto; Kapitel-Sprünge am Handy unverändert
- [x] Gleicher Test, vorher/nachher: 0.5.3 im Teil `start` 11 Sprünge falsch (Lauf 53153101756), 0.5.5 alles richtig,
      zweimal hintereinander (Läufe 53154660931 und 53154666874), darunter 24 von 24 Tipps gleich nach dem App-Start
- [x] Version 0.5.5, `CHANGELOG.md`, `android/README.md`
- [x] PR #17 gegen `main`
- [ ] Merge und Tag `app-v0.5.5` erst nach Freigabe durch Chris
- [ ] **Unbestätigt:** Ob Chris genau diesen Fall meint. Es fehlt: welche Taste, und ob es gleich nach
      „Abspielen“/App-Start/Folgenwechsel passiert oder mitten in der Wiedergabe
- [ ] **Unbestätigt:** Galaxy Z Flip 6/One UI, echter Bluetooth-Kopfhörer, echtes Auto, Sperrbildschirm (der Emulator
      zeigt dort keine Medienkarte)

## Android Auto: Spulen im Auto (Auftrag vom 01.01.2027, nach 0.5.5)

Rückmeldung von Chris: Der Spulfehler tritt in Android Auto auf, gleich nach „Abspielen“ und auch mitten in der
Wiedergabe (nicht sicher). Im Test von 0.5.5 war Auto schon in 0.5.3 richtig – geprüft war aber nur das
laufende Spiel mit gutem Netz. Branch `Computerhof/android-auto-spulen` von `main`.

- [x] Code: Auto-Befehle (Weiter/Zurück, Zusatztasten ±30, Lenkrad als Medientaste von Android Auto) springen direkt
      im Dienst; Absender allein über das Paket `com.google.android.projection.gearhead` (`RemoteSkip`)
- [x] Lücke im Code: Liegt noch keine Folge im Player (Auto setzt nach dem Kaltstart fort, Folge im Auto angetippt),
      verwirft Media3 „Weiter“/„Zurück“, `skip` im Dienst tut nichts, und ±30 überschreibt die Startstelle
- [x] Prüf-App nimmt Befehlsfolgen (`play`, `media:<Kennung>`, `wait:<ms>`); neue Testteile `autostart`, `autonetz`
- [x] Lauf gegen 0.5.3 und `main` (0.5.5): Kaltstart, Folgenwechsel, Lenkradtaste, schnelle Mehrfachtipps,
      `am kill`, Netzausfall (Flugmodus) und langsames Netz bei laufender Wiedergabe – in beiden Versionen richtig.
      Nur die Debug-APK verliert Tipps 0 ms nach „Abspielen“ beim Kaltstart; die Release-APK 0.5.5 nicht (Lauf
      53160970015) – kein Fehler der App
- [x] Belegter Fehler: Läuft ein Abruf der Folgenliste (Start der App, stündlich im Hintergrund) über ein
      langsames Netz, wartet Auto mit dem Abspielen bis zu dessen Ende, und „Weiter“ in dieser Zeit geht verloren
      (Lauf 53165870141: 4:00 → 4:04 statt 5:00). Ursache: `PodcastRepository.refresh()` hielt die Sperre, die
      auch `ensureLoaded()` braucht, während des ganzen Netzabrufs (Zeitlimits 15 s Verbindung, 30 s je Lesen, zwei Dateien nacheinander). Seit 0.1.0 so; im Lauf gegen
      0.5.3 fehlte das Mobilfunknetz des Emulators, dort scheiterte der Abruf sofort
- [x] Prüfskript: langsames Netz verlangt ein verbundenes Mobilfunknetz, sonst „nicht auswertbar“; der Fall prüft,
      dass die Folge vor dem Ende des Abrufs im Player liegt, und den Sprung
- [x] JVM-Test `PodcastRepositoryTest`: Zwischenspeicher lesbar während des Abrufs; Abrufe laufen nacheinander
- [x] Rot vorher: JVM-Test ohne Korrektur (Lauf 53167822526), Emulator gegen die Release-APK 0.5.5 (Lauf
      53167807769: Folge nicht im Player, 4:00 → 4:02 statt 5:00) und gegen 0.5.3 (Lauf 53167813784, Versuch 2:
      ebenso, 4:00 → 4:02; im ersten Versuch meldete sich das Mobilfunknetz des Emulators nicht)
- [x] Korrektur: Netzabruf außerhalb der Sperre, eigene Sperre nur für Abrufe untereinander; 0.5.6
- [x] Grün nachher (Lauf 53168002198): JVM-Test, Fall „während die Folgenliste lädt“ (Folge spielt vor dem Ende
      des Abrufs, 4:00 → 5:06), alle übrigen Teile. Rot bleiben nur die drei Kaltstart-Fälle mit 0 ms in der
      Debug-APK – auf `main` vor der Korrektur ebenso (Läufe 53158771153, 53160953228, 53165870141), in der
      Release-APK grün (53160970015, 53167807769)
- [x] PR #18 gegen `main` (kein Merge, kein Tag, kein Release); Prüfung „Debug-Build, Tests, Lint“ grün
- [x] Offen für Chris: Lenkradtasten, die das Auto über Bluetooth statt über Android Auto schickt, springen nach
      den Hörbuch-Regeln (Kapitel). Die App kann sie nicht von Kopfhörertasten unterscheiden; „im Auto immer
      30 s“ auch dafür ginge nur über die Erkennung einer laufenden Android-Auto-Verbindung – Chris: ja, siehe 0.5.7

## Version 0.5.7 – im Auto immer 30 Sekunden, egal woher der Druck kommt (Auftrag vom 01.01.2027)

Regel von Chris: „im Auto immer 30 Sekunden“, auch für Bluetooth- und Systemtasten. Ohne Verbindung bleibt es bei
den Kapiteln. Branch `Computerhof/auto-verbunden-30s` von `main` (0.5.6).

- [x] Weg der Bluetooth-Tasten nachgelesen (AOSP 14, `MediaPlayerList.sendMediaKeyEvent`): Der Bluetooth-Dienst gibt
      sie mit `AudioManager.dispatchMediaKeyEvent` ans System; die App sieht „system“, nicht Android Auto
- [x] Verbindung über `CarConnection` (`androidx.car.app` 1.8.0), nicht über verbundene Controller; unbekannt = Handy
- [x] Regel in `RemoteSkip.rule`; Kapiteltasten der App und des Widgets davon ausgenommen
- [x] Protokoll: `NEXT (Auto connected)`/`PREVIOUS (Auto connected)`
- [x] Tests: `RemoteSkipTest` (verbunden, nicht verbunden, getrennt × Weiter/Zurück × Android Auto, Bluetooth, System)
      und Testteil `autoverbunden` auf dem Emulator
- [x] Rot vorher: vier JVM-Tests ohne die Regel (Lauf 53212340752); Teil `autoverbunden` gegen die Release-APK
      0.5.6 (Lauf 53212336765: System- und Kopfhörertasten springen trotz Verbindung kapitelweise)
- [x] Grün nachher: Lauf 53212486787 (Debug; rot nur die drei bekannten Kaltstart-Fälle mit 0 ms in `autostart`) und
      Lauf 53212508837 (Release-Build mit R8, Debug-Schlüssel, Wegwerf-Branch): alle neun Teile grün
- [x] Kaltstart: Die Antwort von Android Auto liegt beim ersten Befehl vor (Protokoll aus Lauf 53212486787)
- [x] PR gegen `main` (kein Merge, kein Tag, kein Release)

## Version 0.5.8 – Samsung Auto Blocker beim Update (Auftrag vom 02.01.2027)

Eigener Branch `Computerhof/samsung-auto-blocker` von `main` (0.5.7). Rückmeldung von Chris zum Update auf 0.5.5
(Galaxy Z Flip 6): „Nein es hat mich nicht zum deaktivieren des Auto blockers vom Samsung Oneui geführt“. 0.5.4
ist durch PR #16 belegt, deshalb 0.5.8.

### Untersuchung
- [x] Belegt (Samsung-Support US/UK, Knox-Whitepaper): Auto Blocker unter Einstellungen → Sicherheit und
      Datenschutz; stoppt Installationen aus fremden Quellen; solche Apps lassen sich nicht aktualisieren; ab Werk an
      bei Geräten mit One UI 6.1.1 (Flip 6)
- [x] Belegt (Samsung Gulf, Seite zu Fold6/Flip6): bei eingeschaltetem Auto Blocker ist „Unbekannte Apps
      installieren“ gesperrt → die Führung aus 0.5.3 endet dort vor einem ausgegrauten Schalter
- [x] Belegt: Keine der Quellen nennt eine Schnittstelle zum Abfragen oder einen Intent zum Auto Blocker. Ein
      fremdes Projekt (aslafy-z/lookout, PR #214) schreibt ebenfalls „No API for Auto Blocker“ und hat es nicht auf
      einem Gerät geprüft
- [ ] **Unbestätigt:** `canRequestPackageInstalls()` und der Status des `PackageInstaller` bei eingeschaltetem Auto
      Blocker (kein One UI verfügbar)
- [ ] **Unbestätigt:** deutsche Menünamen in One UI (die deutsche Samsung-Seite war nicht erreichbar; verwendet
      „Sicherheit und Datenschutz“ und „Auto Blocker“)

### Umsetzung
- [x] Tests zuerst (`AutoBlockerTest`, 18 Tests: auflösbar / nicht auflösbar / nur Einstellungen / nichts,
      Samsung / kein Samsung, Rückkehr je Stufe, Installation abgelehnt, Erinnerung), Regeln als Platzhalter → rot
- [x] `core/AutoBlocker.kt`: Samsung erkennen, Ziel wählen, Verdacht bei gescheiterter Installation, Erinnerung
- [x] `InstallPermission`: Samsung ohne Erlaubnis → Anleitung zum Auto Blocker; zurück vom Auto Blocker ohne
      Erlaubnis → „Unbekannte Apps installieren“; Stufe wird mit dem Ja gemerkt (übersteht einen Neustart)
- [x] `AutoBlockerLinks`: direkter Sprung nur, wenn die Einstellungen eine freigegebene Seite mit „AutoBlock“ im
      Namen anbieten (zur Laufzeit gesucht), sonst `ACTION_SECURITY_SETTINGS`, sonst `ACTION_SETTINGS`;
      `<queries>` im Manifest
- [x] Oberfläche: Anleitung (de/en) mit Knopf passend zum Weg; Hinweis „noch nicht erlaubt“ auf Samsung mit
      Auto-Blocker-Knopf; Fehlerkarte mit Weg; Erinnerung auf der Erfolgskarte; Zeile unter „App-Update“
- [x] Die App schaltet den Auto Blocker nie selbst um; Geräte anderer Hersteller nehmen denselben Weg wie 0.5.3
- [x] Version 0.5.8, `CHANGELOG.md`, `android/README.md` (mit Quellen), `README.md`, `README.de.md`
- [x] Rot auf dem Test-Commit `d3375c4` (Lauf 53216548658): 8 von 18 `AutoBlockerTest` scheitern – genau die
      Tests für neues Verhalten; „kein Samsung“ und die übrigen unveränderten Zweige sind schon grün
- [x] Check „Debug-Build, Tests, Lint“ grün nach der Umsetzung (Lauf 53217566303, Commit `2510e4d`): `AutoBlockerTest`
      18/18, `:core:test` 158 Tests ohne Fehler; Lint ohne neue Befunde
- [x] Emulator-Lauf grün (Lauf 53217586780, Commit `2510e4d`, Android 14, kein Samsung): Update 0.5.7 → 0.5.8 und
      0.0.1 → 0.5.8 wie in 0.5.3 (Einstellung direkt, Hinweis ohne Erlaubnis, nach Entziehen wieder hin), keine
      Auto-Blocker-Zeile im Protokoll – andere Hersteller unverändert; Rauchtest und Mediensteuerung (14/16/17) grün
- [x] PR #21 gegen `main`
- [ ] **Ungeprüft:** alles auf einem echten Samsung-Telefon (ob eine direkte Seite gefunden wird, ob „Sicherheit
      und Datenschutz“ aufgeht, was eine gesperrte Installation meldet)

## Version 0.6.0 – Einstellungen neu gegliedert (Auftrag vom 02.01.2027)

Auftrag von Chris: „Die Seite ist mittlerweile überladen, lang und unübersichtlich.“ Branch
`Computerhof/einstellungen-redesign` von `main` (0.5.7), 0.5.8 übernommen. Die Update-Logik bleibt unverändert, nur ihr Platz ist neu.

Bestandsaufnahme (0.5.7: neun Abschnitte auf einer Seite; die Häufigkeit ist geschätzt, nicht gemessen):

| Bisher | Wofür | Gebraucht | Jetzt |
|---|---|---|---|
| Neue Folgen automatisch laden · Nur im WLAN | Offline hören | selten ändern | Downloads |
| So viele Downloads behalten · Speicherplatz · Alle löschen | Platz | gelegentlich | Downloads |
| Neue Folge melden (mit Zeiten der Abfrage) | Meldung | selten ändern | Neue Folgen; Zeiten zum Aufklappen |
| Zuletzt geprüft · Jetzt prüfen | Folge fehlt noch | gelegentlich | Neue Folgen |
| Danach: nächste ungehörte | Weiterhören | gelegentlich (auch im Player) | Wiedergabe & Android Auto |
| Farben des Geräts | Aussehen | einmal | Darstellung, Sprache, Widget |
| Widget: Erklärung, Anlegen | Startbildschirm | einmal | Darstellung, Sprache, Widget; Weg von Hand zum Aufklappen |
| Sprache | Oberfläche | einmal | Darstellung, Sprache, Widget |
| Android Auto: Einrichtung, Tasten (rund 900 Zeichen) | Auto | einmal | Wiedergabe & Android Auto; gekürzt, zum Aufklappen |
| App-Update: Stand, Neuerungen, Suchen/Laden/Installieren, Schalter, Browser | Update | gelegentlich | App-Update |
| Hinweis zum Schlüssel und Ausweg | Update klappt nicht | selten | App-Update, zum Aufklappen |
| Letzte Installation (Status des Systems) | Support | selten | App-Update |
| Samsung: Weg zum Auto Blocker (seit 0.5.8) | Support | selten | App-Update, unverändert |
| Version · Web-Player · Quelltext | Auskunft | selten | Über die App |
| Fenstermaße · letzte Befehle der Mediensteuerung | Support | selten | Über die App → Diagnose, zum Aufklappen |

- [x] Startseite mit sechs Gruppen (Symbol, Titel, aktueller Stand) und Unterseiten
- [x] „Zurück“-Regel in `core` (`SettingsNavigation`) mit Unit-Tests
- [x] Schalter und Auswahlknöpfe melden ihren Stand dem Screenreader (bisher stumm)
- [x] Emulator-Test `ci/settings-test.sh`, Workflow-Eingabe `settings_test`; Rauchtest an die neue Gliederung angepasst
- [x] Emulator-Test grün (Lauf 53217480862): Werte aus 0.5.7 unverändert, Navigation, Zurück, Sprungziele; Bildschirmfotos
      angesehen. Danach behoben: Speicherstand bei großer Schrift gequetscht, Downloads-Zeile der Startseite zu lang
- [x] 0.5.8 aus `main` übernommen; die Führung zum Auto Blocker ist unverändert, ihre Zeile steht auf der Seite „App-Update“
- [x] Emulator-Lauf nach der Übernahme grün (Lauf 53221922131, Commit `0984178`): Update 0.5.8 → 0.6.0 mit unveränderten
      Werten, Navigation, Zurück, Sprungziele; Teil `samsung` (Emulator gibt sich als Samsung-Gerät aus): Anleitung,
      Sicherheitsseite, Erlaubnis und zurück auf „App-Update“; Rauchtest, Update-Tests und Mediensteuerung
- [x] PR #20 gegen `main` (kein Merge, kein Tag, kein Release)

Nicht umgesetzt, weil die App kein helles Farbschema hat: Sie ist seit 0.1.0 bewusst dunkel, auch bei hellem System.

## Version 0.6.1 – Updates laden im WLAN nicht von selbst (Auftrag vom 02.01.2027)

Gemeldet von Chris (Galaxy Z Flip 6, Firmen- und Heim-WLAN): „Das die App sich bei einem Update zumindest schon mal
automatisch lädt wenn das Handy in einem WLAN ist hat übrigens bisher auch noch nie funktioniert.“ Branch
`Computerhof/wlan-autoupdate`, PR #23, 0.6.0 aus `main` übernommen.

### Ursache
- [x] **Belegt:** Die Suche im Hintergrund war erst 24 Stunden nach der letzten Suche fällig, und jedes Öffnen der App
      zählte als Suche. Wer täglich hört, bekam nie eine. Emulator, veröffentlichte 0.5.7, App geschlossen, WLAN kommt
      (Läufe 53226094293 und 53228666362): letzte Suche vor 12 Stunden → der Hintergrundlauf lädt Folgen, sucht aber
      kein Update; vor 25 Stunden → geladen, geprüft und gemeldet nach rund 2 s
- [x] **Belegt:** Beim Öffnen höchstens eine Suche je Stunde, beim Zurückkehren in die laufende App gar keine – beide
      Fälle laden mit 0.5.7 nichts (Lauf 53226094293)
- [x] Ausgeschlossen (derselbe Test, 0.5.7): Erkennen der neuen Version, Prüfsumme, Signatur, Speicherort,
      Benachrichtigung, Ersetzen der App, R8 in der Release-APK. Schalter ab Werk an, Termin mit `KEEP` (wird beim
      Start nicht verschoben), kein ETag bei der Update-Suche, Umleitungen werden befolgt (am Code geprüft)
- [x] „Beenden erzwingen“ hält bei Android alle Termine an, bis die App wieder geöffnet wird; danach lädt sie
- [ ] **Unbestätigt:** In drei von acht Jobs mit 0.5.7 scheiterte auch die fällige Suche, jeweils bei jedem Versuch
      (Lauf 53226094293 „Netz“ und „System“, 53228666362 „System“). 0.5.7 nennt keinen Grund. Die Abfragegrenze von
      GitHub passt nicht sicher: Zu Beginn dieser Jobs waren noch 58 bis 60 Abfragen übrig
- [x] **Belegt:** Die Abfragegrenze kann die Suche verhindern (60 je Stunde und öffentlicher Adresse ohne Konto). Im
      Lauf 53229850981 „Netz“ hatte die Adresse des Runners 0 Abfragen übrig: HTTP 403, die App zeigte den Grund an und
      pausiert eine Stunde
- [ ] **Unbestätigt:** Ob das im Firmen-WLAN vorkommt; dort teilen sich alle Geräte eine öffentliche Adresse. Die Zeile
      unter „App-Update“ sagt es. Falls ja: Suche ohne API, über die Weiterleitung von `releases/latest`
- [ ] **Unbestätigt:** Ob eine TLS aufbrechende Firmen-Firewall die Suche im Firmen-WLAN zusätzlich verhindert. Die
      App vertraut nur den Zertifikaten des Systems; die neue Zeile nennt diesen Fall

### Umsetzung
- [x] Tests zuerst (`AutoUpdateTest`), Regeln mit dem bisherigen Verhalten: 6 von 172 Tests rot (Lauf 53226936086)
- [x] `core/AutoUpdate.kt`: alle drei Stunden im Hintergrund, beim Öffnen im WLAN sofort (fünf Minuten Abstand), nur
      WLAN, Gefundenes bleibt gemerkt, Pause nach verworfener Datei und bei begrenzten Abfragen
- [x] Laden im WLAN gleich im Hintergrundlauf bzw. beim Öffnen; zusätzlich ein Auftrag, der auf WLAN wartet
- [x] `UpdateNetworks`: Mobilfunk zählt nie als WLAN; fällt das WLAN weg, bricht der Download ab
- [x] Zeile auf der Seite „App-Update“: zuletzt gesucht, Ergebnis, warum nicht geladen
- [x] Emulator-Test `ci/wlan-update-test.sh`, Workflow-Eingaben `wlan_update_test` und `wlan_update_version`
- [x] Grün mit der Behebung, signierte Release-APK gegen das echte GitHub (Lauf 53227191546, Commit `bc51844`): alle
      zehn Teile, auch geschlossene App bei 12 Stunden, Neustart und Standby-Gruppe „restricted“
- [x] Grün nach der Übernahme von 0.6.0 (Lauf 53229850981, Commit `7ce7abc`): alle zehn Teile („Netz“ erst in der
      Wiederholung, siehe Abfragegrenze), Rauchtest, Update-Tests 0.6.0 → 0.6.1 und 0.0.1 → 0.6.1, Mediensteuerung
- [ ] Kein Lauf prüft den Wechsel von WLAN zu Mobilfunk mitten im Download und ungetakteten Mobilfunk; beides ist nur
      am Code bzw. mit Unit-Tests geprüft
- [x] `ci/settings-test.sh` verstellte die alte Version nach der Gliederung vor 0.6.0. Mit 0.6.1 als Ausgangsversion
      scheiterte er (Lauf 53275270823: „Nur im WLAN laden“ nicht gefunden); jetzt erkennt er beide Gliederungen

## Version 0.7.0 – „Mehr dazu“ (Auftrag vom 02.01.2027)

Auftrag von Chris: Interessiert ein Thema besonders, soll eine der nächsten Folgen 5 bis 10 Minuten Vertiefung dazu
enthalten. Weg freigegeben: privater GitHub-Briefkasten (`podcast-wuensche`, Eintrag Nr. 1), der Laptop holt nur ab.
Branch `Computerhof/mehr-dazu`, baut auf PR #20 (0.6.0) auf.

- [x] Vertrag in `core` (`TopicWish`): Format, kein Knopf für Kapitel 0, Intro und Ausblick
- [x] Briefkasten hinter `WishMailbox`; `GitHubWishMailbox` nur an `api.github.com`, ohne Weiterleitungen
- [x] Abgleich nach Wunschzustand (`WishSync`): erst lesen, dann nur Fehlendes senden; Zurücknehmen nur ohne 👀/🚀
- [x] WorkManager-Auftrag mit Netz-Bedingung, fünf Versuche; bei 401/403 Schluss bis zum neuen Schlüssel
- [x] Schlüssel: nur `github_pat_`, AES-GCM mit Android Keystore, in `no_backup`, von der Sicherung ausgenommen
- [x] Knopf in Kapitelliste und Player, nicht im Auto und nicht in der kompakten Ansicht
- [x] Einstellungen → Themenwünsche: Anleitung, GitHub-Seite, Testen und speichern, Ablaufdatum, Entfernen
- [x] Unit-Tests gegen einen nachgebauten Server; Gegenprobe mit ausgebauten Schutzmaßnahmen rot (Lauf 53223129720:
      20 Tests in `core`, 6 in `app`)
- [x] Emulator-Test `ci/wish-test.py`, Workflow-Eingabe `wish_test`. Er fand, dass Compose Bedienungshilfen den
      Klartext des verdeckten Eingabefelds reicht – behoben
- [x] README, Datenschutztexte, CHANGELOG
- [x] Der Emulator-Test fand außerdem: Auf dem Außendisplay ging eine zuvor geöffnete Seite „Themenwünsche“ wieder auf
      – dort steht jetzt die Übersicht (`SettingsNavigation.shown`)
- [x] Lauf 53225434265 (Stand fc060d4) grün: Build, Unit-Tests, Lint, „Mehr dazu“, Rauchtest mit Update 0.5.8 → 0.7.0,
      Einstellungen (beide Teile), Mediensteuerung auf Android 14, 16 und 17
- [x] Nach dem Merge von #20 mit `main` (0.6.0) abgeglichen; seit dem Lauf änderten sich nur Texte und Kommentare
- [x] PR #22 gegen `main` (kein Merge, kein Tag, kein Release)
- [x] `main` mit 0.6.1 übernommen (Konflikte in CHANGELOG, TASKS.md, gradle.properties, Importe in
      `PodcastViewModel.kt`). Lauf 53275270823: grün bis auf „Einstellungen (alles)“ (Test, siehe 0.6.1) und
      „Update im WLAN (öffnen)“: Die Adresse des Runners hatte 0 von 60 GitHub-Abfragen übrig, HTTP 403, die App
      meldete `LIMIT` – Testumgebung wie bei 0.6.1 „Netz“
- [x] Lauf 53277198179 (Commit `7bf3e76`) grün: Einstellungen (beide Teile, Ausgangsversion 0.6.1 mit Unterseiten),
      Update im WLAN (alle vier Teile, 54 bis 60 Abfragen übrig), signierte Release-APK
- [ ] Themenwünsche in der signierten Release-APK ausprobieren: Der Emulator-Test braucht die Debug-APK
- [ ] Mit echtem Schlüssel einrichten und einen Wunsch senden (nur Chris; siehe unten)

## Unterwegs gefunden
- [x] 0.4.0: Der Update-Test schlug fehl (Lauf 50136755676), weil die Kachel aus dem Rauchtest noch lag: Das
      System startete die frisch installierte Testversion von sich aus, sie suchte selbst nach Updates, und der
      Test legte seinen Stand hinter diesen laufenden Prozess. Kein Fehler der App – der Test beendet die App
      jetzt vor dem Hinlegen und vor dem Start, der Rauchtest räumt seine Kachel weg
- [x] 0.2.1: Ein Abbruch der Sitzung mitten im Schreiben hat `strings.xml` (de/en) und `ci/update-test.sh` geleert;
      aus dem letzten Commit und dem Sitzungsprotokoll wiederhergestellt, alle übrigen Dateien geprüft
- [x] 0.2.1: `apksigner` schreibt je nach Version „Signer #1 certificate …“ oder „V2 Signer: certificate …“ –
      der Update-Test liest beides
- [x] Compose 1.13 verlangt `compileSdk 37.1`, der CI-Runner hat 37.0 → Compose-BOM 2026.09.00 (Compose 1.12.1)
- [x] Lint verlangt für Medien-Apps den Intent-Filter `MEDIA_PLAY_FROM_SEARCH` → Sprachsuche ergänzt
- [x] Erster CI-Lauf scheiterte einmalig beim Laden des Kotlin-Plugins (Netz des Runners); Wiederholung lief durch
- [x] Update-Suche über die Tag-Liste `app-v*` statt `releases?per_page=20`: Bei täglichen Folgen-Releases fiele
      eine App-Version sonst nach rund 20 Tagen aus der Liste
- [x] Rauchtest der Release-APK auf einem Emulator als von Hand startbarer CI-Job (`emulator_test`);
      bestanden in Lauf 50010846744 (Start, Folgenliste, Archiv, Einstellungen, Shownotes, Mitlesen, Wiedergabe,
      Kapitel-Sprung per Medientaste, Pause)
- [x] Absturz beim Start: `init`-Block des ViewModels lief vor der Belegung von `controllerListener`
      (vom Rauchtest gefunden, Lauf 50009141886) → `init` ans Ende der Klasse
- [x] Erster Emulator-Lauf hing ohne Zeitlimit in `adb wait-for-device` → fester AVD-Ordner, Zeitlimit, Log-Sicherung
- [ ] Später: auf `compileSdk 37.1` und Compose 1.13 gehen, sobald der Runner die Plattform mitbringt
- [x] 0.2.0: Medientasten (`KEYCODE_MEDIA_NEXT`) rechnet Media3 immer der Benachrichtigung zu, nicht dem
      Absender → eigener Zweig in `onMediaButtonEvent`, falls Android Auto Tasten so durchreicht
- [x] 0.2.0: Lokal gibt es kein Android SDK, und der Firmen-Proxy bricht TLS auf: `:core:test` läuft lokal nur
      mit `-Djavax.net.ssl.trustStoreType=Windows-ROOT`; `:app` wird ausschließlich in der CI gebaut
- [ ] Später: Wischen zwischen den Ansichten der kompakten Oberfläche (heute nur Antippen)
- [x] 0.5.1: Die Beschriftungen der ±30-s-Tasten der Medienkarte folgen einem Sprachwechsel erst, wenn der
      Wiedergabedienst neu startet (vom Emulator-Test gefunden, Lauf 50249789388) → Test nimmt beide Sprachen
- [ ] Später: Beschriftungen der ±30-s-Tasten beim Sprachwechsel sofort neu setzen
- [x] 0.5.1: Die System-UI der Emulatoren (Android 14, 16 und 17) bedient die Medienkarte über die klassische
      Mediensitzung; kein Media3-Controller aus ihrem Prozess im Protokoll. Der Weg über einen Media3-Controller
      der System-UI ist damit nur am Code geprüft, nicht im Lauf (**unbestätigt**)
- [x] 0.5.1: Der Emulator zeigt am Sperrbildschirm keine Medienkarte → dort nur ein Bildschirmfoto, keine Prüfung
- [ ] Später: Der Dienst merkt sich die Folge beim Wechsel (`current`); kommt sie nur aus dem RSS-Feed (Index
      nicht erreichbar), hat sie keine Kapitel und „Weiter“/„Zurück“ springen 30 Sekunden, bis die Folge neu
      geladen wird – nach dem Nachladen des Index die laufende Folge auffrischen
- [x] 0.3.0: Auf dem Flip-6-Foto gehört das ganze Außendisplay der App (keine Status-/Navigationsleiste);
      der Emulator zieht rund 75 dp ab → eigener Testfall mit 748 × 870 Pixeln

- [x] Kompakte Ansicht: Beschriftung der Wiedergabetaste hing nur am Symbol (38 dp) statt an der Taste
      (vom Rauchtest gefunden, Lauf 50066309980) → Beschriftung an die Taste gelegt
- [ ] Querformat auf dem Telefon (939 × 384 dp): Die Steuerung links ist höher als das Fenster und muss
      geschoben werden, um die Tempo-/Timer-Leiste zu erreichen – war schon in 0.1.0 so; später: flachere Anordnung
- [ ] 0.6.0, später: Bei großer Schrift ragt „Einstellungen“ in der Leiste unten über den Rand (kompakte Ansicht) bzw.
      bricht mitten im Wort um – war schon vorher so
- [ ] 0.5.5, später: `PodcastRepository.refresh()` hält seine Sperre während des Abrufs aus dem Netz; eine Folge, die
      in dieser Zeit geladen werden soll, wartet so lange
- [ ] 0.5.5, später: Ein Tipp auf den Mini-Player öffnet den Player mit der zuletzt angezeigten, nicht mit der
      geladenen Folge

## Noch auf dem Gerät zu prüfen (in der CI nicht prüfbar)
Der Emulator-Rauchtest deckt Start, Folgenliste, Wiedergabe, Mitlesen-Hervorhebung und Kapitel-Sprung ab
(Android 14, englische Oberfläche). Offen bleibt, was ein echtes Gerät, Zeit oder ein Auto braucht:
- [ ] Wiedergabe aus dem Download ohne Netz
- [ ] Mitlesen: Antippen springt, Suche im Skript
- [ ] Hintergrundlauf: neue Folge wird gemeldet und im WLAN vorgeladen
- [ ] Android Auto: Browse-Baum, ±30 s, Kapitel vor/zurück (nach „Unbekannte Quellen“)
- [ ] Sperrbildschirm, Bluetooth, Headset
- [ ] Selbst-Updater von 0.1.0 auf eine höhere Version – auf dem Galaxy Z Flip 6 ausgeblieben (siehe 0.2.1)
- [ ] 0.2.1, Galaxy Z Flip 6: 0.2.1 einmal von Hand über die vorhandene App installieren; beim nächsten Update
      (0.2.1 → höher) „Installieren“ tippen, die Rückfrage des Systems bestätigen – danach muss die App ersetzt
      sein und „Update auf X.Y.Z installiert“ melden. Bleibt es aus: Status von der Karte abschreiben
- [ ] 0.2.0, Galaxy Flip 6: App auf dem Außendisplay zulassen (Labs oder Good Lock MultiStar) und dort bedienen –
      nichts abgeschnitten, Kamera-Ausschnitt frei, Tasten gut zu treffen
- [ ] 0.2.0, Galaxy Flip 6: während der Wiedergabe zu- und aufklappen – läuft weiter, Bereich bleibt
- [ ] 0.2.0, Galaxy Flip 6: Flex-Modus (halb aufgeklappt) – Inhalte oben, Steuerung unten
- [ ] 0.2.0, Kopfhörer/Sperrbildschirm: „Weiter“/„Zurück“ kapitelweise, letztes Kapitel beendet die Folge
- [ ] ~~0.2.0, Auto: Einzeldruck ±30 s, Doppeldruck Kapitel – Bildschirmtasten und Lenkrad~~ (überholt mit
      0.5.2: Doppeldruck entfallen)
- [ ] 0.5.1, Galaxy Z Flip 6 (One UI): Wiedergabe starten, App verlassen, „Weiter“/„Zurück“ in der Medienkarte
      (Schnelleinstellungen), am Sperrbildschirm/in der Now Bar und im Medien-Widget des Außendisplays drücken.
      Danach Einstellungen → Über die App: Steht je Druck eine Zeile `NEXT`/`PREVIOUS` mit Kapitel-Sprung? Bleibt
      die Liste leer oder steht dort `+30`/`-30`, die Zeilen abschreiben
- [ ] 0.5.1, Bluetooth-Kopfhörer: „Weiter“/„Zurück“ kapitelweise; in der Liste steht die Taste in eckigen Klammern
- [ ] ~~0.5.1, Auto: unverändert Einzeldruck ±30 s, Doppeldruck Kapitel; in der Liste steht `NEXT (Auto)`~~
      (überholt mit 0.5.2)
- [ ] 0.5.2, Auto: „Weiter“/„Zurück“ auf dem Bildschirm und am Lenkrad springen bei jedem Druck 30 Sekunden,
      auch zweimal schnell hintereinander (dann 60 Sekunden) und nie an einen Kapitelanfang; in der Liste unter
      Einstellungen → Über die App steht je Druck `NEXT (Auto)` bzw. `PREVIOUS (Auto)`. Steht dort stattdessen
      `NEXT`/`PREVIOUS` mit einem anderen Absender, die Zeilen abschreiben
- [ ] 0.5.2, Galaxy Z Flip 6: Medienkarte, Sperrbildschirm, Außendisplay und Kopfhörer springen weiter
      kapitelweise wie mit 0.5.1
- [ ] 0.5.3, Galaxy Z Flip 6: Erlaubnis „Unbekannte Apps installieren“ für die App aus, dann ein Update
      „Installieren“ – die Einstellung muss sich direkt öffnen; einschalten, zurück – die Rückfrage des Systems muss
      ohne Tippen kommen. Einmal ohne Einschalten zurück – der Hinweis „Installieren noch nicht erlaubt“ muss kommen
- [ ] 0.5.5, Galaxy Z Flip 6: Folge starten und sofort ±30 tippen, auch mehrmals schnell und über Mobilfunk – jeder
      Tipp muss zählen; dasselbe mit dem Kopfhörer („Vorspulen“/„Zurückspulen“, falls vorhanden) und im Auto
- [ ] 0.5.7, Auto: „Weiter“/„Zurück“ am Lenkrad und am Bildschirm je 30 Sekunden; in der Liste unter „Über die App“
      steht `(Auto)` oder `(Auto connected)`. Nach dem Aussteigen springt der Kopfhörer wieder kapitelweise
- [ ] 0.5.8, Galaxy Z Flip 6: Einstellungen → App-Update: Was steht bei „Samsung Auto Blocker – Weg dorthin“?
      Bei einem Update mit eingeschaltetem Auto Blocker „Installieren“: Erscheint die Anleitung, führt der Knopf zur
      richtigen Seite, geht das Update nach dem Ausschalten und der Rückkehr weiter? Kommt danach die Erinnerung
      zum Wiedereinschalten? Scheitert es, den Status von der Karte abschreiben
- [ ] 0.6.1, Galaxy Z Flip 6, zu Hause und in der Firma: Nach der nächsten veröffentlichten Version die App nicht
      öffnen – im WLAN muss nach einigen Stunden „Update auf … bereit“ erscheinen. Sonst die App öffnen: Es muss sofort
      laden. Lädt es nicht, die Zeile „Zuletzt nach Updates gesucht …“ unter Einstellungen → App-Update abschreiben
- [ ] 0.6.0, Galaxy Z Flip 6: Einstellungen innen, auf dem Außendisplay und halb aufgeklappt öffnen – alles lesbar und
      antippbar, Zurück-Geste führt zur Startseite der Einstellungen; einmal mit TalkBack durchgehen
- [ ] 0.7.0, echtes GitHub: Schlüssel nach Anleitung anlegen, „Testen und speichern“ – das Ablaufdatum muss erscheinen;
      einmal mit nur lesendem Recht – „zu wenig Rechte“ muss kommen. Ein Thema wünschen, im Repository den Kommentar
      ansehen, zurücknehmen – der Kommentar muss verschwinden
- [ ] 0.7.0, Galaxy Z Flip 6: „Mehr dazu“ innen sichtbar, auf dem Außendisplay nicht; im Flugmodus gewünscht kommt es
      später von selbst an
