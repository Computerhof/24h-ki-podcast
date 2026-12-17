#!/usr/bin/env bash
# Lädt die APK einer veröffentlichten App-Version (Release „app-v…“) und prüft sie gegen die
# Prüfsumme aus demselben Release. Braucht weder Konto noch Token: Das Repository ist öffentlich.
#
# Aufruf: fetch-release.sh <zieldatei> --version <X.Y.Z>   genau diese Version
#         fetch-release.sh <zieldatei> --before <X.Y.Z>    die höchste veröffentlichte Version darunter
set -euo pipefail

TARGET="$1"
MODE="$2"
VERSION="$3"
BASE="https://github.com/${GITHUB_REPOSITORY:-Computerhof/24h-ki-podcast}"

[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "::error::Keine Version der Form X.Y.Z: '$VERSION'"; exit 1; }

# Lädt Version $1 nach $TARGET. Gibt 1 zurück, wenn es zu dem Tag (noch) keine APK gibt.
download() {
  local url="${BASE}/releases/download/app-v$1/24h-ki-podcast.apk" expected
  curl -fsSL -o "$TARGET" "$url" || return 1
  expected="$(curl -fsSL "${url}.sha256" | awk '{ print $1; exit }')"
  if [ "$(sha256sum "$TARGET" | cut -d' ' -f1)" != "$expected" ]; then
    echo "::error::Prüfsumme der veröffentlichten APK $1 stimmt nicht"
    exit 1
  fi
  echo "Veröffentlichte Version $1 geladen: $TARGET"
}

case "$MODE" in
  --version)
    download "$VERSION" || { echo "::error::Zur Version $VERSION gibt es keine veröffentlichte APK"; exit 1; }
    ;;
  --before)
    # Alle Versions-Tags, höchste zuerst; ein Tag ohne fertiges Release wird übersprungen.
    for candidate in $(git ls-remote --tags "$BASE" 'refs/tags/app-v*' |
      sed -n 's#.*refs/tags/app-v\([0-9]*\.[0-9]*\.[0-9]*\)$#\1#p' | sort -V -r); do
      [ "$candidate" != "$VERSION" ] || continue
      [ "$(printf '%s\n%s\n' "$candidate" "$VERSION" | sort -V | head -n 1)" = "$candidate" ] || continue
      if download "$candidate"; then exit 0; fi
    done
    echo "::error::Keine veröffentlichte Version unter $VERSION gefunden"
    exit 1
    ;;
  *)
    echo "::error::Unbekannter Aufruf: $MODE"
    exit 1
    ;;
esac
