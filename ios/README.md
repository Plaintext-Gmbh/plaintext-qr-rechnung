# Slipper (früher QR-Zahlteil) für iPhone und iPad

Native iOS-App (SwiftUI, ab iOS 17), die einer Rechnung den **Zahlteil der Schweizer QR-Rechnung** (SIX-Standard)
als letzte Seite anhängt – dieselbe Aufgabe wie das Desktop-Programm in diesem Repo, komplett auf dem Gerät.

- **PDF oder Bild** aus «Dateien», über *Teilen → Slipper* (oder *Öffnen in …*) aus Mail, Safari usw., oder
  **Rechnung scannen** mit dem Dokumentenscanner (VisionKit). Gescannte Rechnungen liest die Texterkennung von
  Apple (Vision) auf dem Gerät.
- Felder vorausgefüllt wie am Desktop (gleiche Erkennungsregeln: Total, Rechnungsnummer, IBAN, Referenz,
  Zahlungspflichtiger) und korrigierbar; Prüfung nach SIX (Prüfziffern, Längen, Zeichensatz) vor dem Erzeugen.
- Ergebnis: neues PDF mit Zahlteil als letzter Seite, Vorschau, *Teilen oder sichern*.
- **Gemerkte Korrekturen** und **Daten exportieren/importieren** im selben JSON-Format wie das Desktop-Programm
  (`format` `qr-zahlteil-daten`, `version` 2): ein Export vom Computer lässt sich auf dem iPhone importieren und
  umgekehrt.
- Kein Netz, keine Konten, keine Telemetrie ([Datenschutz](PRIVACY.md)).

## Aufbau

| Ordner | Inhalt |
| --- | --- |
| `Kern/` | Swift-Paket `QRZahlteilKern` ohne UIKit: Prüfziffern, Rechnung und QR-Inhalt, Betragserkennung, Leser (Textebene, Texterkennung), Zahlteil-PDF, Datenformat. Auf macOS testbar. |
| `QRZahlteil/` | App (SwiftUI): Modell, Ansichten, Icon, Datenschutz-Manifest. |
| `QRZahlteil.xcodeproj` | Xcode-Projekt (Ordner synchronisiert, Kern als lokales Paket). |
| `AppStore/` | Texte für App Store Connect (de/en) und Screenshots. |

Die Erkennung ist eine Portierung der Java-Klassen (`AmountExtractor`, `RechnungsLeser`, `Korrekturen`, `Daten`)
mit denselben Mustern und Testfällen. Den QR-Inhalt prüft ein Test gegen die Ausgabe von SwissQRBill 3.4.0 (die
Bibliothek des Desktop-Programms); ein zweiter Test zeichnet den Zahlteil, liest den QR-Code mit Vision zurück und
vergleicht ihn.

## Bauen und testen (macOS mit Xcode 26)

```sh
cd ios/Kern && swift test                     # Kern
cd ios && xcodebuild build -project QRZahlteil.xcodeproj -scheme QRZahlteil \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro' CODE_SIGNING_ALLOWED=NO
```

In Xcode: `ios/QRZahlteil.xcodeproj` öffnen, unter *Signing & Capabilities* das Team wählen, starten.

Screenshots im Simulator (nur Debug-Build): Start mit `-demo <Pfad zu einem PDF>` füllt einen Musterempfänger
ein und liest das PDF; mit zusätzlich `-erzeugen` erscheint gleich das Ergebnis.

## Warum im selben Repo

Unterordner `ios/` statt eigenem Repo: dieselbe Aufgabe, dieselbe Lizenz (MPL-2.0), dasselbe Datenformat und
dieselben Testfälle; eine Änderung am Format oder an der Erkennung lässt sich in einem PR für beide Seiten machen
und prüfen. Die iOS-CI (`.github/workflows/ios.yml`) läuft nur bei Änderungen unter `ios/`, das Desktop-Release
bleibt unberührt.
