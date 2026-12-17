# 24h KI Podcast – Android-App

Native Android-App für den [24h KI-Podcast](../README.de.md): Kotlin, Jetpack Compose und AndroidX Media3.
Sie wird nicht über einen Store verteilt, sondern als signierte APK über die GitHub-Releases dieses Repositorys.

- Mindestversion: Android 14 (API 34)
- Oberfläche: Deutsch und Englisch (die Folgen selbst gibt es nur auf Deutsch)
- Version: steht in den Einstellungen unter „Über die App“; Änderungen in [`CHANGELOG.md`](CHANGELOG.md)

## Was die App kann

| Hören | Lesen & Navigation | Archiv & Offline |
|---|---|---|
| ±30 s und −10 s springen, Kapitel vor/zurück | Kapitel mit Marken auf der Zeitleiste | Suche nach Thema, Firma oder Datum, akzent- und umlauttolerant (samt `suche.json`) |
| Tempo von 0,8× bis 2× | **Synchrones Mitlesen:** der gesprochene Satz ist hervorgehoben, ein Satz antippen springt dorthin | Filter: alle / ungehört / angefangen / gehört |
| Gemerkte Position je Folge | Suche im Skript | Monate zum Auf- und Zuklappen, Fortschritt je Folge |
| Schlaf-Timer (10/20/30 Minuten oder Kapitelende) | Shownotes mit allen Quellen | Als gehört / ungehört markieren, Hörstatistik |
| „Danach: nächste ungehörte“ | Mini-Player in Archiv und Einstellungen | **Neue Folgen automatisch im WLAN laden**, alte nach Einstellung aufräumen |
| Sperrbildschirm, Bluetooth, Headset | **Android Auto** mit Browse-Baum | Benachrichtigung bei neuer Folge (ohne Push-Dienst) |

## Installieren

1. Auf dem Telefon diese Adresse öffnen – sie liefert immer die neueste Version:
   **https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk**
2. Die heruntergeladene Datei antippen. Android fragt beim ersten Mal, ob der Browser (oder die Dateien-App)
   Apps installieren darf: **„Einstellungen“ → „Dieser Quelle vertrauen“ / „Unbekannte Apps installieren“ einschalten**,
   zurück und „Installieren“.
3. Play Protect meldet bei Apps außerhalb des Stores gelegentlich „Unbekannte App“. Über „Weitere Details“ →
   „Trotzdem installieren“ geht es weiter.

Die Freigabe aus Schritt 2 gilt nur für die App, mit der die Datei geöffnet wurde, und lässt sich in den
Android-Einstellungen jederzeit zurücknehmen.

## Updates

Die App aktualisiert sich selbst über die GitHub-Releases – nach dem Grundsatz **„im WLAN laden, dann fragen“**:

1. Beim Öffnen und einmal täglich im Hintergrund fragt sie die öffentliche GitHub-API (ohne Konto und ohne
   Token): zuerst nach den Tags `app-v…` (`…/git/matching-refs/tags/app-v`), dann gezielt nach dem Release des
   höchsten neueren Tags (`…/releases/tags/app-vX.Y.Z`). Es zählen nur veröffentlichte Releases mit Tag
   `app-vX.Y.Z`; die Folgen-Releases (`ep-…`), Entwürfe und Vorabversionen werden übergangen. Verglichen wird
   nach SemVer mit der installierten Version.

   Die allgemeine Release-Liste (`…/releases?per_page=20`) wird bewusst nicht benutzt: Dort stehen auch die
   täglichen Folgen-Releases, und eine App-Version rutschte nach rund drei Wochen von der ersten Seite.
2. Gibt es eine neuere Version, lädt sie die APK **nur in einem ungetakteten Netz (WLAN)** in den Cache.
3. Die APK wird geprüft, bevor irgendetwas angeboten wird:
   - **SHA-256** gegen die Datei `24h-ki-podcast.apk.sha256` aus demselben Release (schützt vor beschädigten Downloads),
   - **Paket und Version:** gleiche Paketkennung, die angekündigte und eine höhere Version,
   - **Signaturzertifikat:** dasselbe Zertifikat wie die installierte App. Das ist der eigentliche Schutz – und
     Android prüft es beim Installieren noch einmal.

   Stimmt etwas nicht, wird die Datei verworfen.
4. Dann erscheint die Benachrichtigung **„Update auf X.Y.Z bereit – installieren?“** mit den wichtigsten
   Änderungen (und eine Hinweis-Karte in der App). Erst das Antippen startet die Installation; ohne dieses Ja
   wird nichts installiert.

**Einmalige Freigabe:** Beim ersten Update braucht die App selbst die Erlaubnis „Unbekannte Apps installieren“.
Sie erklärt das und öffnet die passende Einstellung; nach dem Einschalten und der Rückkehr geht die Installation
von allein weiter.

**Gleicher Schlüssel:** Updates funktionieren nur, wenn sie mit demselben Schlüssel signiert sind wie die
installierte App. Geht der Signierschlüssel verloren, kann keine installierte App mehr aktualisiert werden –
alle müssten die App löschen und neu installieren (der Hörstand ginge dabei verloren). **Der Keystore gehört
deshalb in eine Datensicherung.**

In den Einstellungen unter „App-Update“: aktueller Stand, **„Nach Updates suchen“** und der Schalter
**„Updates automatisch im WLAN laden“** (Standard: an). Ist er aus, meldet die App eine neue Version nur und
lädt sie erst auf „Jetzt laden“.

Test-Builds (Debug) haben eine eigene Paketkennung und einen anderen Schlüssel; sie aktualisieren sich nicht selbst.

## Android Auto

Die App meldet sich bei Android Auto als Medien-App: Ordner **Neueste**, **Ungehört**, **Archiv nach Monat** und
**Kapitel** der laufenden Folge; dazu ±30 s als Zusatzknöpfe und Kapitel vor/zurück über die Tasten
„Nächster/Vorheriger Titel“ (auch am Lenkrad).

Weil die App nicht aus dem Play Store kommt, zeigt Android Auto sie erst nach einer einmaligen Freigabe:

1. Auf dem Telefon die **Android-Auto-Einstellungen** öffnen (Einstellungen → Verbundene Geräte → Android Auto).
2. Ganz unten mehrfach auf **„Version“** tippen, bis der Entwicklermodus aktiv ist.
3. Oben rechts im Menü **„Entwicklereinstellungen“** öffnen und **„Unbekannte Quellen“** ankreuzen.
4. Telefon neu mit dem Auto verbinden; der Podcast steht dann bei den Medien-Apps.

## Aufbau

```
android/
├── core/   Reine Logik ohne Android (Kotlin/JVM) – mit Unit-Tests
└── app/    Die App: Oberfläche, Wiedergabe, Hintergrundarbeit
    ├── data/      Eingangsquelle (HTTPS), Folgen-Index, Downloads, Einstellungen, Hörstand
    ├── playback/  PlaybackService (Media3 MediaLibraryService), Kapitel-Player, Schlaf-Timer
    ├── work/      WorkManager: stündlicher Abgleich, Vorladen, Update-Suche und -Download
    ├── update/    Selbst-Updater (Quelle, Prüfung, Installation)
    ├── notify/    Benachrichtigungen
    └── ui/        Compose-Oberfläche (Player, Archiv, Einstellungen)
```

`core` enthält alles, was sich ohne Gerät prüfen lässt: Lesen von `index.json`, `folgen/<id>.json`, `suche.json`
und `feed.xml`, Suche und Normalisierung, Hörstand und Filter, Satzsuche nach Zeit, Browse-Baum für Android
Auto, Regeln für Abgleich und Aufräumen sowie Tag-Filter, SemVer-Vergleich und Prüfsumme des Updaters.

**Austauschbare Bestandteile** sitzen hinter Schnittstellen und werden an einer Stelle verdrahtet
(`AppContainer` in `PodcastApp.kt`):

| Schnittstelle | Aufgabe | Heutige Umsetzung |
|---|---|---|
| `PodcastSource` | Woher Index, Skripte und Audio kommen | `HttpPodcastSource` (GitHub Pages) |
| `EpisodeDownloads` | Wo Folgen für offline liegen | `FileEpisodeDownloads` (App-Speicher) |
| `ProgressStore`, `SettingsStore` | Hörstand und Einstellungen | SharedPreferences |
| `UpdateSource` | Woher neue App-Versionen kommen | `GitHubUpdateSource` (Releases dieses Repositorys) |

### Datenquellen

Nur lesend und öffentlich: `index.json` (Folgenliste; fällt sie aus, `feed.xml`), `folgen/<id>.json` (Shownotes
und Skript mit Satz-Zeiten), `suche.json` (Suchtext) und die Audiodateien aus `audio`. Ältere Folgen kommen von
den GitHub-Releases als `application/octet-stream`; die App setzt den Typ `audio/mpeg` deshalb selbst.
Wiedergegeben wird bevorzugt die heruntergeladene Datei.

Neue Folgen findet die App per Abfrage (kein Push-Dienst, kein Firebase): Der Hintergrundlauf startet stündlich,
fragt zwischen 05:00 und 09:59 Uhr (Europe/Berlin) jedes Mal und sonst alle sechs Stunden.

### Berechtigungen

| Berechtigung | Wofür |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Folgen, Skripte und Updates laden; WLAN erkennen |
| `POST_NOTIFICATIONS` | „Neue Folge“ und „Update bereit“ (wird erst nach Rückfrage angefordert) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Wiedergabe im Hintergrund |
| `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | Selbst-Updater |

### Datenschutz

Keine Konten, keine Statistik, keine Werbung, keine Bibliotheken von Drittanbietern außer AndroidX und Kotlin.
Hörstand und Einstellungen bleiben auf dem Gerät. Die App spricht nur mit `computerhof.github.io` und `github.com`
(Folgen, Audio, Releases); GitHub sieht dabei wie bei jedem Abruf die IP-Adresse.

## Bauen und testen

Gebaut wird in der CI ([`.github/workflows/android.yml`](../.github/workflows/android.yml)); sie nutzt nur
GitHub-eigene Actions und das auf dem Runner vorinstallierte Android SDK.

| Auslöser | Was passiert |
|---|---|
| Pull Request oder Push auf `main` mit Änderungen unter `android/` | Unit-Tests, Lint, Debug-APK (Artefakt `debug-apk`) |
| Tag `app-vX.Y.Z` | zusätzlich signierte Release-APK und Veröffentlichung als Release |
| Von Hand (`workflow_dispatch`) | zusätzlich signierte Release-APK **nur als Artefakt**, ohne Veröffentlichung |
| Von Hand mit `emulator_test=true` | zusätzlich Rauchtest der signierten APK auf einem Emulator (Android 14) |

Der Rauchtest ([`ci/smoke-test.sh`](ci/smoke-test.sh)) installiert die Release-APK, startet sie, blättert durch
Player, Archiv, Einstellungen, Shownotes und Mitlesen, spielt die neueste Folge und prüft über die Mediensitzung,
dass die Taste „Nächster Titel“ zum nächsten Kapitel springt und „Pause“ anhält. Bildschirmfotos und Logcat
liegen danach im Artefakt `rauchtest`. Er läuft nur auf Anforderung, weil er rund zehn Minuten braucht:

```bash
gh workflow run android.yml --ref <branch> -f signed_release=true -f emulator_test=true
```

Lokal, mit JDK 21:

```bash
cd android
# Nur die Logik – braucht kein Android SDK:
./gradlew :core:test -Dorg.gradle.configureondemand=true
# Alles – braucht das Android SDK (ANDROID_HOME oder local.properties):
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Eingesetzte Versionen stehen in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). Compose bleibt bewusst
bei der Reihe 1.12 (BOM 2026.09.00), weil sie mit `compileSdk 37` baut; Compose 1.13 verlangt 37.1.

## Signieren

Die Release-APK wird in der CI mit einem eigenen Schlüssel signiert. Der Keystore liegt **außerhalb jedes
Repositorys** beim Betreiber und zusätzlich als Actions-Secret im Repository:

| Secret | Inhalt |
|---|---|
| `ANDROID_KEYSTORE_B64` | Keystore-Datei, Base64-kodiert |
| `ANDROID_KEYSTORE_PASSWORD` | Passwort des Keystores |
| `ANDROID_KEY_ALIAS` | Alias des Schlüssels |
| `ANDROID_KEY_PASSWORD` | Passwort des Schlüssels |

Der Build liest sie als Umgebungsvariablen (`ANDROID_KEYSTORE_FILE`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`); fehlen sie, entsteht eine unsignierte Release-APK. Nur der Job
`release-apk` bekommt die Secrets, und er darf nichts ins Repository schreiben. Der Job `publish` darf das
Release anlegen, führt aber keinen Build aus und sieht die Secrets nicht. `*.jks`, `*.keystore` und
`local.properties` stehen in `.gitignore`.

Einen Keystore neu erzeugen (nur für eine komplett neue App – bestehende Installationen nehmen danach keine
Updates mehr an):

```bash
keytool -genkeypair -keystore release.jks -storetype PKCS12 -alias ki-podcast \
  -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=24h KI Podcast"
base64 -w0 release.jks | gh secret set ANDROID_KEYSTORE_B64
gh secret set ANDROID_KEYSTORE_PASSWORD   # Wert wird abgefragt, nicht auf der Kommandozeile übergeben
gh secret set ANDROID_KEY_ALIAS
gh secret set ANDROID_KEY_PASSWORD
```

## Eine Version veröffentlichen

1. `appVersionName` in [`gradle.properties`](gradle.properties) erhöhen (SemVer; der `versionCode` ergibt sich
   daraus: 1.2.3 → 10203).
2. Abschnitt `## [X.Y.Z]` in [`CHANGELOG.md`](CHANGELOG.md) ergänzen. Er wird zum Text des Releases, und die App
   zeigt seine ersten Zeilen in der Update-Benachrichtigung.
3. Mergen, dann den Tag setzen und pushen: `git tag app-vX.Y.Z && git push origin app-vX.Y.Z`.

Der Workflow prüft, dass Tag und `appVersionName` zusammenpassen, baut und signiert die APK, prüft die Signatur
mit `apksigner` und legt das Release `app-vX.Y.Z` als **latest** an – mit `24h-ki-podcast.apk` und
`24h-ki-podcast.apk.sha256`. Die Folgen-Releases (`ep-…`) sind nicht „latest“, deshalb zeigt der feste Link
oben immer auf die neueste App.

Probelauf ohne Veröffentlichung: Actions → „Android“ → „Run workflow“ (oder
`gh workflow run android.yml -f signed_release=true`). Die signierte APK liegt danach als Artefakt
`24h-ki-podcast-apk-X.Y.Z` am Lauf.
