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
- [ ] Signierte Test-APK als Actions-Artefakt gebaut und geprüft

## Dokumentation
- [x] `android/README.md`
- [x] Abschnitt „Android app“ in `README.md` und `README.de.md`

## Pull Request
- [x] PR gegen `main` geöffnet (#1)
- [ ] Checks grün auf dem letzten Stand, PR bereit zum Review

## Unterwegs gefunden
- [x] Compose 1.13 verlangt `compileSdk 37.1`, der CI-Runner hat 37.0 → Compose-BOM 2026.09.00 (Compose 1.12.1)
- [x] Lint verlangt für Medien-Apps den Intent-Filter `MEDIA_PLAY_FROM_SEARCH` → Sprachsuche ergänzt
- [x] Erster CI-Lauf scheiterte einmalig beim Laden des Kotlin-Plugins (Netz des Runners); Wiederholung lief durch
- [ ] Später: auf `compileSdk 37.1` und Compose 1.13 gehen, sobald der Runner die Plattform mitbringt
- [ ] Später: Geräte-Test (Emulator) in der CI, falls gewünscht – bisher gibt es nur Logik-Tests

## Noch auf dem Gerät zu prüfen (in der CI nicht prüfbar)
- [ ] App startet, lädt die Folgenliste, spielt eine Folge (online und aus dem Download)
- [ ] Mitlesen läuft synchron, Antippen springt, Suche im Skript
- [ ] Hintergrundlauf: neue Folge wird gemeldet und im WLAN vorgeladen
- [ ] Android Auto: Browse-Baum, ±30 s, Kapitel vor/zurück (nach „Unbekannte Quellen“)
- [ ] Sperrbildschirm, Bluetooth, Headset
- [ ] Selbst-Updater von 0.1.0 auf eine höhere Version (erst möglich, wenn es zwei Releases gibt)
