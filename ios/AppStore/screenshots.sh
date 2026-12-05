#!/bin/bash
# App-Store-Screenshots aus dem Simulator (Karte 2718): Formular, Ergebnis, Start; iPhone 6,9" und iPad 13".
# Voraussetzung: Debug-Build für den Simulator in ios/build (siehe .github/workflows/ios.yml).
set -euo pipefail
cd "$(dirname "$0")/.."
APP=build/Build/Products/Debug-iphonesimulator/QRZahlteil.app
ID=ch.plaintext.qrrechnung
mkdir -p AppStore/screenshots
for praefix in "iPhone 17 Pro Max" "iPad Pro 13-inch"; do
  udid=$(xcrun simctl list devices available -j | python3 -c "import json,sys; p=sys.argv[1]; print(next(d['udid'] for r in json.load(sys.stdin)['devices'].values() for d in r if d['name'].startswith(p)))" "$praefix")
  name=$(echo "$praefix" | tr ' ' '-' | tr -cd 'A-Za-z0-9-')
  xcrun simctl boot "$udid" 2>/dev/null || true
  xcrun simctl bootstatus "$udid" -b >/dev/null
  xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 --wifiBars 3 || true
  xcrun simctl install "$udid" "$APP"
  daten=$(xcrun simctl get_app_container "$udid" "$ID" data)
  cp AppStore/muster-rechnung.pdf "$daten/tmp/muster-rechnung.pdf"
  pdf="$daten/tmp/muster-rechnung.pdf"
  xcrun simctl launch "$udid" "$ID" -demo "$pdf"; sleep 10
  xcrun simctl io "$udid" screenshot "AppStore/screenshots/$name-2-formular.png"
  xcrun simctl terminate "$udid" "$ID"
  xcrun simctl launch "$udid" "$ID" -demo "$pdf" -erzeugen; sleep 10
  xcrun simctl io "$udid" screenshot "AppStore/screenshots/$name-3-ergebnis.png"
  xcrun simctl terminate "$udid" "$ID"
  # -erzeugen hat den Musterempfänger gespeichert: der Start zeigt nun die Startseite
  xcrun simctl launch "$udid" "$ID"; sleep 6
  xcrun simctl io "$udid" screenshot "AppStore/screenshots/$name-1-start.png"
  xcrun simctl shutdown "$udid"
done
ls -la AppStore/screenshots
