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

## Unterwegs gefunden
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
- [ ] Später: Wischen zwischen den Reitern der kompakten Ansicht (heute nur Antippen)

- [x] Kompakte Ansicht: Beschriftung der Wiedergabetaste hing nur am Symbol (38 dp) statt an der Taste
      (vom Rauchtest gefunden, Lauf 50066309980) → Beschriftung an die Taste gelegt
- [ ] Querformat auf dem Telefon (939 × 384 dp): Die Steuerung links ist höher als das Fenster und muss
      geschoben werden, um die Tempo-/Timer-Leiste zu erreichen – war schon in 0.1.0 so; später: flachere Anordnung

## Noch auf dem Gerät zu prüfen (in der CI nicht prüfbar)
Der Emulator-Rauchtest deckt Start, Folgenliste, Wiedergabe, Mitlesen-Hervorhebung und Kapitel-Sprung ab
(Android 14, englische Oberfläche). Offen bleibt, was ein echtes Gerät, Zeit oder ein Auto braucht:
- [ ] Wiedergabe aus dem Download ohne Netz
- [ ] Mitlesen: Antippen springt, Suche im Skript
- [ ] Hintergrundlauf: neue Folge wird gemeldet und im WLAN vorgeladen
- [ ] Android Auto: Browse-Baum, ±30 s, Kapitel vor/zurück (nach „Unbekannte Quellen“)
- [ ] Sperrbildschirm, Bluetooth, Headset
- [ ] Selbst-Updater von 0.1.0 auf eine höhere Version (erst möglich, wenn es zwei Releases gibt)
- [ ] 0.2.0, Galaxy Flip 6: App auf dem Außendisplay zulassen (Labs oder Good Lock MultiStar) und dort bedienen –
      nichts abgeschnitten, Kamera-Ausschnitt frei, Tasten gut zu treffen
- [ ] 0.2.0, Galaxy Flip 6: während der Wiedergabe zu- und aufklappen – läuft weiter, Bereich bleibt
- [ ] 0.2.0, Galaxy Flip 6: Flex-Modus (halb aufgeklappt) – Inhalte oben, Steuerung unten
- [ ] 0.2.0, Kopfhörer/Sperrbildschirm: „Weiter“/„Zurück“ kapitelweise, letztes Kapitel beendet die Folge
- [ ] 0.2.0, Auto: Einzeldruck ±30 s, Doppeldruck Kapitel – Bildschirmtasten und Lenkrad
