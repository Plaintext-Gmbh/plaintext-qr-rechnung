#!/bin/sh
# Installiert Plaintext QR-Rechnung nach ~/Applications, ohne Gatekeeper-Dialog (Karte 2733):
# curl setzt kein Quarantäne-Attribut, darum startet die App danach per Doppelklick ohne Warnung.
# Aufruf: curl -fsSL https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases/latest/download/install-mac.sh | sh
set -eu
basis=https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases/latest/download
dmg=Plaintext-QR-Rechnung-macos-arm64.dmg
app=Plaintext-QR-Rechnung.app

[ "$(uname -s)" = Darwin ] || { echo "Nur für macOS." >&2; exit 1; }
[ "$(uname -m)" = arm64 ] || { echo "Nur für Macs mit Apple-Chip (M1 und neuer)." >&2; exit 1; }

tmp=$(mktemp -d)
trap 'hdiutil detach -quiet "$tmp/mnt" 2>/dev/null || true; rm -rf "$tmp"' EXIT
cd "$tmp"
echo "Lade $dmg …"
curl -fL --progress-bar -o "$dmg" "$basis/$dmg"
curl -fsSL -o SHA256SUMS.txt "$basis/SHA256SUMS.txt"
grep " $dmg\$" SHA256SUMS.txt | shasum -a 256 -c - >/dev/null || { echo "Prüfsumme stimmt nicht, Abbruch." >&2; exit 1; }

hdiutil attach -quiet -nobrowse -readonly -mountpoint "$tmp/mnt" "$dmg"
ziel="$HOME/Applications"
mkdir -p "$ziel"
rm -rf "${ziel:?}/$app"   # nur das Programm; die Daten liegen in ~/.plaintext-qr-rechnung
ditto "$tmp/mnt/$app" "$ziel/$app"
echo "Installiert: $ziel/$app"
open "$ziel/$app"
