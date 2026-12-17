# 24h AI Podcast

**English** · [Deutsch](README.de.md)

A daily, fully automated podcast on everything new in artificial intelligence: models, research, hardware, tooling and regulation. Each episode runs about 20 minutes and is built from primary sources.

> **Language note:** The episodes themselves are **German only**. This page, the player code and the documentation are available in English and German.

<p align="center">
  <img src="cover-512.png" alt="24h AI Podcast cover" width="200">
</p>

## Listen

| | |
|---|---|
| **Web player** | https://computerhof.github.io/24h-ki-podcast/ |
| **RSS feed** | https://computerhof.github.io/24h-ki-podcast/feed.xml |

- **On your phone:** open the web player and add it to your home screen. It then runs like an app, without the browser bar.
- **In a podcast app:** add the feed URL with "Add podcast by URL" (Apple Podcasts, Pocket Casts, AntennaPod and others). New episodes download automatically and play offline.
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

## Privacy

- No accounts, cookies, analytics or third-party scripts.
- Listening progress, speed and settings are stored **only in your browser** (`localStorage`) and are never transmitted.
- The site is excluded from search engines (`noindex`), and the feed is not listed in podcast directories (`itunes:block`).

## Disclaimer

Episodes are researched, written and voiced automatically with AI assistance. Despite the sourcing rules above, they may contain errors. Please check the linked primary sources before relying on any claim. This project is not affiliated with any of the companies or institutions mentioned. All trademarks belong to their respective owners.

## License

No open-source license has been granted yet. All rights reserved for the episodes, scripts and code. You are welcome to listen and to subscribe.
