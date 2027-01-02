# 24h AI Podcast

**English** · [Deutsch](README.de.md)

A daily, fully automated podcast on everything new in artificial intelligence: models, research, hardware, tooling and regulation. Each episode runs 20 to 30 minutes, depending on the news of the day, as a conversation between two hosts, and is built from primary sources.

> **Language note:** The episodes themselves are **German only**. This page, the player code and the documentation are available in English and German.

<p align="center">
  <img src="cover-512.png" alt="24h AI Podcast cover" width="200">
</p>

## Listen

| | |
|---|---|
| **Web player** | https://computerhof.github.io/24h-ki-podcast/ |
| **RSS feed** | https://computerhof.github.io/24h-ki-podcast/feed.xml |
| **Android app (APK)** | https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk |

- **On your phone:** open the web player and add it to your home screen. It then runs like an app, without the browser bar.
- **In a podcast app:** add the feed URL with "Add podcast by URL" (Apple Podcasts, Pocket Casts, AntennaPod and others). New episodes download automatically and play offline.
- **Android app:** download the APK above and install it, see [Android app](#android-app).
- A new episode is published **every morning at about 05:30 CET/CEST**.

## What each episode covers

Each episode follows a fixed structure, so you always know where to find things:

1. Overview of the day
2. Models (releases, benchmarks, pricing)
3. Hardware & geopolitics (chips, export controls, data centres)
4. Software & tools
5. Research (papers, universities, journals)
6. Regulation & policy (EU AI Act, national rules)
7. Outlook and key takeaways

Technical terms are explained briefly, so each episode also teaches you something.

### Sourcing rules

- **Primary sources first:** lab and company blogs and newsrooms, university press offices, journals such as *Nature* or *PNAS*, the EU Commission and other authorities.
- **Then reputable trade press:** for example Reuters, AP, Bloomberg, heise or Phoronix.
- **Aggregators and social media are only used as tips.** A claim found only there is either left out or explicitly flagged as *unconfirmed* in the episode.
- **Show notes list every source, plus the items deliberately left out and why.**

## Web player features

| Playback | Reading & navigation | Archive |
|---|---|---|
| ±30 s and −10 s skip | Chapters with markers on the timeline | Search by topic, company or date, accent- and umlaut-tolerant |
| Speed from 0.8× to 2× | **Synced transcript:** the current sentence is highlighted, tap a sentence to jump there | Filters: all / unplayed / in progress / played |
| Resume position saved per episode | Search inside the transcript | Grouped by month, loads 10 at a time |
| Lock-screen controls with cover art | Show notes with all sources | Progress bar per episode |
| Sleep timer (minutes or end of chapter) | Shareable link to the current second (`?folge=<date>&t=<seconds>`) | Mark as played / unplayed |
| Auto-continue with the next unplayed episode | Mini player while scrolling | Listening statistics |

Keyboard shortcuts on desktop: <kbd>Space</kbd> play/pause, <kbd>←</kbd>/<kbd>→</kbd> ±30 s, <kbd>N</kbd>/<kbd>P</kbd> next/previous chapter.

## Android app

A native app for Android 14 and later (Kotlin, Jetpack Compose, Media3). It is not in a store; it is distributed as a signed APK through the releases of this repository. The interface is available in German and English.

- **Everything the web player does:** chapters, synced transcript with tap-to-jump, search inside the transcript, show notes, archive with search and filters, speed, sleep timer, auto-continue.
- **Offline:** new episodes download automatically on Wi-Fi; old downloads are cleaned up (7 are kept by default).
- **Quiet notification** when a new episode is out (no sound, can be switched off). The app polls in the morning; no push service is involved.
- **Chapters like an audiobook:** *Next* jumps to the next chapter; *Previous* goes to the start of the current chapter and, within its first three seconds, to the previous one. This applies to the app and to the system media controls (media card in quick settings and in the notification, lock screen, Bluetooth headsets); Settings → About lists the latest commands received from them. In the last chapter, *Next* ends the episode (and starts the next unplayed one if auto-continue is on).
- **“More on this”:** ask for a 5 to 10 minute deep dive on a chapter's topic in one of the next episodes. This needs access to a private repository, so it only works for the operator of the podcast.
- **Android Auto:** browse Latest, Unplayed, Archive by month and Chapters. In the car, every press of *Next*/*Previous* (on screen or on the steering wheel) skips 30 seconds and never changes the chapter; pick a chapter from the Chapters folder.
- **Home screen widget:** episode, current chapter and progress, with play/pause and chapter buttons, in the device's colours.
- **Quick Settings tile and shortcuts:** a tile toggles play/pause even when the app is not running; long-press the app icon for *Continue* and *Latest episode*. The app uses the device's Material You colours (dark); the podcast site's colours remain available in the settings.
- **Language:** German by default, English on request (Settings → Language).
- **Foldables and small windows:** a compact player that fills very small windows such as the cover screen of a Galaxy Z Flip – five large buttons, a seek bar with chapter marks, and an icon row at the bottom for chapters, transcript, show notes, archive and settings; a tabletop layout when the phone is half open; folding and unfolding never interrupts playback.
- **Lock screen, Bluetooth and headset** controls, showing the chapter position (*Chapter 3/7*).

**Install:** open the [APK link](https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk) on your phone and tap the downloaded file. The first time, Android asks whether your browser may install apps: allow *Install unknown apps* for it, go back and install.

**Updates:** the app updates itself. It checks the releases of this repository when you open it and every few hours in the background, downloads a new version by itself on Wi-Fi only (never over mobile data), verifies its SHA-256 checksum and its signing certificate, and then asks *"Update to X.Y.Z ready – install?"*. Nothing is installed without that confirmation. Android then asks once more itself (*"Do you want to update this app?"*), replaces the app and closes it; when you open it again it says *"Update to X.Y.Z installed"*. If an installation fails, the app says why and shows the system's status code (since 0.2.1; earlier versions stayed silent). To install, the app itself needs the *Install unknown apps* permission. It checks it before every update, because some phones (e.g. the Galaxy Z Flip 6) take it away again after a while; if it is missing, *Install* opens that setting for this app directly (since 0.5.3). Switch it on and come back – the update continues without another tap. If you come back without it, the app says so instead of doing nothing. On Samsung phones, *Auto Blocker* (Settings → Security and privacy → Auto Blocker) also blocks updates of apps from outside the stores and greys out that permission; since 0.5.8 the app shows short instructions and opens the best way there the phone offers (the Auto Blocker page itself, otherwise *Security and privacy*, otherwise Settings), continues the update afterwards and reminds you once to turn Auto Blocker back on. It never turns Auto Blocker off itself (not yet checked on a real Samsung phone). Updates only work when they are signed with the same key as the installed app, so the signing keystore must be backed up – without it, every user would have to reinstall.

**Updating by hand** always works and keeps your data: open the [APK link](https://github.com/Computerhof/24h-ki-podcast/releases/latest/download/24h-ki-podcast.apk) on your phone and tap the downloaded file. Android installs it over the existing app because it is signed with the same key; progress, downloads and settings stay. Do this once if version 0.1.0 or 0.2.0 does not update itself: on a Galaxy Z Flip 6 the update from 0.1.0 to 0.2.0 did not arrive and the old version showed no reason (cause unconfirmed). From 0.2.1 on, the new updater applies.

**Android Auto** shows sideloaded apps only after you enable *Unknown sources* once: open the Android Auto settings on your phone, tap *Version* at the bottom several times to activate developer mode, then open *Developer settings* from the menu at the top right and tick *Unknown sources*.

**Cover screen of a Galaxy Z Flip:** Samsung only shows apps there that you allow. According to [Samsung's help page](https://www.samsung.com/us/support/answer/ANS10003463/): *Settings → Advanced features → Labs → Apps allowed on cover screen*, then switch the app on. That list only offers "certain apps"; for any other app, install Samsung's *Good Lock* from the Galaxy Store, open the *MultiStar* module, enable *I ♡ Galaxy Foldable* and add the app to the cover screen launcher widget ([Samsung help, Japan](https://www.samsung.com/jp/support/mobile-devices/coverdisplay-goodlock)). *Unconfirmed:* whether this app appears in the Labs list, and how it looks on a real cover screen – this was tested on an emulator at the cover screen's size, not on a device. Menu names may differ between One UI versions.

Build, signing and release instructions: [`android/README.md`](android/README.md) (German).

## How it works

```
research ─► script ─► neural TTS ─► loudness normalisation ─► publish ─► GitHub Pages
 (sources)   (German)   (per chapter,    (ffmpeg, −16 LUFS,       (release asset +   (player, feed,
                         sentence times)  MP3 48 kbit/s mono)      site files)        last 30 MP3s)
```

- **Voice:** Microsoft neural TTS (`de-DE-FlorianMultilingualNeural`), with an offline fallback (Piper "Thorsten") if the TTS service is unreachable. Fallback episodes have no synced transcript.
- **Audio files** are attached to GitHub releases (`ep-YYYY-MM-DD`), so the git history stays small. The Pages workflow copies the MP3s of the last 30 episodes into the site, so they are served as `audio/mpeg` and play reliably in mobile browsers.
- The production tools (rendering, publishing) run locally and are **not** part of this repository.

## Repository layout

| Path | Content |
|---|---|
| `index.html` | Web player with a compact index of all episodes |
| `folgen/<date>.json` | Show notes and transcript with sentence timings, loaded on demand |
| `suche.json` | Archive search text (sources and script keywords), loaded on the first search |
| `chapters/<date>.json` | Chapters in [Podcasting 2.0](https://github.com/Podcastindex-org/podcast-namespace/blob/main/docs/1.0.md#chapters) JSON format |
| `feed.xml` | RSS feed with iTunes and Podcasting 2.0 tags |
| `episodes.json` | Full episode database, the source for all of the above |
| `manifest.webmanifest` | Web app manifest for home-screen installation |
| `.github/workflows/pages.yml` | Builds and deploys the site, including the audio files |
| `android/` | Native Android app (not part of the deployed site) |
| `.github/workflows/android.yml` | Builds and tests the app; publishes the signed APK for tags `app-vX.Y.Z` |
| `.github/dependabot.yml` | Weekly Dependabot update PRs for GitHub Actions and the Android app's Gradle dependencies (7-day cooldown) |

## Privacy

- No accounts, cookies, analytics or third-party scripts.
- Listening progress, speed and settings are stored **only in your browser** (`localStorage`) and are never transmitted.
- The Android app keeps progress and settings on the device as well. It talks only to this site and to GitHub (episodes, audio, app updates), without an account or token. The one exception is the optional “More on this” button, which the operator sets up with their own GitHub key: it sends the episode date and chapter number to a private repository. The key is stored encrypted on the device and is excluded from backups.
- The site is excluded from search engines (`noindex`), and the feed is not listed in podcast directories (`itunes:block`).

## Disclaimer

Episodes are researched, written and voiced automatically with AI assistance. Despite the sourcing rules above, they may contain errors. Please check the linked primary sources before relying on any claim. This project is not affiliated with any of the companies or institutions mentioned. All trademarks belong to their respective owners.

## License

No open-source license has been granted yet. All rights reserved for the episodes, scripts and code. You are welcome to listen and to subscribe.
