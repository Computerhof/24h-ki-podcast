# TASKS – Android-App

Checkliste für die native App (Branch `Computerhof/android-app`). Erledigtes wird abgehakt, Neues ergänzt.

## Grundgerüst
- [x] Gradle-Projekt (`android/`, Wrapper, Kotlin DSL, Version Catalog)
- [x] `.gitignore` (Keystores, `local.properties`, Build-Ausgaben)
- [x] Modul `:core` (reine Logik) mit Unit-Tests
- [ ] Modul `:app` (Compose, Media3, WorkManager)

## Pflichtfunktionen
- [ ] Offline vorladen (WorkManager, nur WLAN, Aufräumen nach Einstellung)
- [ ] Benachrichtigung bei neuer Folge (Polling, POST_NOTIFICATIONS)
- [ ] Android Auto (`MediaLibraryService`, Browse-Baum, ±30 s, Kapitel vor/zurück)
- [ ] Mitlesen, Kapitel, Shownotes
- [ ] Archiv mit Suche, Filtern, Monatsgruppen, Fortschritt, „als gehört markieren“
- [ ] Position je Folge, Tempo, Schlaf-Timer, „Danach: nächste ungehörte“
- [ ] Dunkles Design, App-Icon aus `cover-512.png`
- [ ] Versionsanzeige, `CHANGELOG.md`

## Selbst-Updater (Zusatzauftrag vom 17.12.2026)
- [ ] Logik in `:core`: Tag-Filter `app-v*`, SemVer-Vergleich, SHA-256-Prüfung, mit Tests
- [ ] Prüfung beim Start und täglich im Hintergrund (GitHub-Releases, ohne Token)
- [ ] APK nur im WLAN vorladen, Prüfsumme und Signaturzertifikat prüfen
- [ ] Benachrichtigung „Update bereit“, Installation über `PackageInstaller`
- [ ] Führung zu „Unbekannte Apps installieren“, falls nicht erlaubt
- [ ] Einstellungen: „Nach Updates suchen“, Version, Schalter „automatisch im WLAN laden“
- [ ] Release-Workflow hängt `24h-ki-podcast.apk.sha256` an
- [ ] Doku: Updater, einmalige Freigabe, gleicher Signierschlüssel

## CI und Signatur
- [ ] `pages.yml`: `android/**` nicht deployen
- [ ] `android.yml`: Debug + Tests + Lint, Release bei Tag `app-v*`, Test-Release per `workflow_dispatch`
- [ ] Release-Keystore außerhalb des Repos, Actions-Secrets gesetzt
- [ ] Signierte Test-APK als Actions-Artefakt gebaut und geprüft

## Dokumentation
- [ ] `android/README.md`
- [ ] Abschnitt „Android app“ in `README.md` und `README.de.md`

## Pull Request
- [ ] PR gegen `main` geöffnet, Checks grün
