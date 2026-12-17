# TASKS – Android-App

Checkliste für die native App (Branch `Computerhof/android-app`). Erledigtes wird abgehakt, Neues ergänzt.

## Grundgerüst
- [ ] Gradle-Projekt (`android/`, Wrapper, Kotlin DSL, Version Catalog)
- [ ] `.gitignore` (Keystores, `local.properties`, Build-Ausgaben)
- [ ] Modul `:core` (reine Logik) mit Unit-Tests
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
