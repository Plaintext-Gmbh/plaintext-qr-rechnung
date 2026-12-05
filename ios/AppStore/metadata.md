# App Store Connect – Plaintext QR-Rechnung (Karte 2718)

Werte zum Übertragen in App Store Connect. Grenzen von Apple: Name und Untertitel je 30 Zeichen, Stichwörter
100 Zeichen, Werbetext 170 Zeichen.

## App-Informationen

| Feld | Wert |
| --- | --- |
| Name | de: Plaintext QR-Rechnung, en: Plaintext QR-Bill (auf dem Home-Bildschirm «QR-Rechnung») |
| Bundle-ID | ch.plaintext.qrrechnung |
| SKU | qr-rechnung-ios |
| Primäre Sprache | Deutsch |
| Kategorie | Finanzen (Primär), Wirtschaft (Sekundär) |
| Preis | Gratis, alle Länder (mindestens Schweiz und Liechtenstein) |
| Altersfreigabe | 4+ (alle Fragen «Nein») |
| Copyright | 2026 Plaintext GmbH |
| Support-URL | https://plaintext.ch/qr-zahlteil/ (en: https://plaintext.ch/en/qr-bill/; live, gemessen 05.12.2026 18:05, HTTP 200). Die Produkte-Seite https://plaintext.ch/produkte/ wartet auf Daniels Go (clau-028) |
| Marketing-URL | https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung |
| Datenschutz-URL | https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/blob/master/ios/PRIVACY.md |
| Kontakt (App-Prüfung) | hello@plaintext.ch |
| App-Datenschutz | «Daten werden nicht erhoben» (keine Datentypen ankreuzen) |
| Exportkonformität | keine Verschlüsselung (`ITSAppUsesNonExemptEncryption` = NO im Info.plist) |
| Inhaltsrechte | keine Inhalte Dritter |

## Deutsch (de-DE)

**Name:** Plaintext QR-Rechnung

**Untertitel:** QR-Zahlteil für Rechnungen

**Werbetext:** Schweizer QR-Zahlteil an jede Rechnung anhängen – aus PDF, Foto oder Scan. Alles bleibt auf dem
Gerät: kein Netz, kein Konto, keine Telemetrie.

**Stichwörter:** QR-Rechnung,Zahlteil,Einzahlungsschein,Rechnung,SIX,IBAN,QR-IBAN,Swiss QR,PDF,Scan,KMU,Verein

**Beschreibung:**

Plaintext QR-Rechnung hängt einer Rechnung den Zahlteil der Schweizer QR-Rechnung nach SIX-Standard als letzte Seite an.

So geht's:
1. Einmal den Zahlungsempfänger eintragen: Konto (IBAN oder QR-IBAN), Name, Adresse.
2. Rechnung wählen: PDF aus «Dateien», über «Teilen» aus Mail oder Safari, oder mit der Kamera scannen.
3. Angaben prüfen: Betrag, Zahlungspflichtiger, Rechnungsnummer und Referenz sind aus der Rechnung
   vorausgefüllt. Findet die App kein sicheres Total, bleibt das Feld leer, statt zu raten; alle gefundenen
   Beträge stehen zur Auswahl.
4. «PDF mit Zahlteil erzeugen» – das neue PDF teilen, drucken oder in «Dateien» sichern.

- Vollständig lokal: kein Netzzugriff, kein Upload, keine Telemetrie. Die Texterkennung für Scans läuft auf dem
  Gerät.
- Prüfung nach SIX-Standard vor dem Erzeugen (Prüfziffern von IBAN und Referenz, Längen, Zeichensatz).
- QR-Referenz aus der Rechnungsnummer bei QR-IBAN, Creditor Reference (SCOR) oder ohne Referenz.
- Zahlteil auf Deutsch, Französisch, Italienisch oder Englisch.
- Gemerkte Korrekturen: Was Sie bei einer Rechnung korrigieren, schlägt die App bei der nächsten Rechnung
  derselben Gegenpartei wieder vor.
- Daten exportieren und importieren, im selben Format wie die Desktop-Version für Windows, macOS und Linux.
- Quelloffen (MPL-2.0), von Plaintext GmbH, Schweiz.

Grenzen: PDFs mit Öffnungspasswort lassen sich nicht verarbeiten. Die Oberfläche ist deutsch.

**Neu in dieser Version (1.0.0):** Erste Version für iPhone und iPad.

## English (en-US)

**Name:** Plaintext QR-Bill

**Subtitle:** Swiss QR-bill for any invoice

**Promotional text:** Append the Swiss QR-bill payment part to any invoice – from a PDF, photo or scan.
Everything stays on your device: no network, no account, no telemetry.

**Keywords:** QR-bill,QR bill,payment part,Swiss,invoice,SIX,IBAN,QR-IBAN,PDF,scan,Switzerland,small business

**Description:**

Plaintext QR-Bill appends the payment part of the Swiss QR-bill (SIX standard) to an invoice as its last page.

How it works:
1. Enter the payee once: account (IBAN or QR-IBAN), name, address.
2. Pick an invoice: a PDF from Files, via Share from Mail or Safari, or scan it with the camera.
3. Check the form: amount, debtor, invoice number and reference are pre-filled from the invoice. If no total is
   found with confidence, the field stays empty instead of guessing; all amounts found are offered.
4. "PDF mit Zahlteil erzeugen" – share, print or save the new PDF.

- Fully local: no network access, no upload, no telemetry. Text recognition for scans runs on the device.
- Validated against the SIX standard before writing (IBAN and reference check digits, lengths, character set).
- QR reference from the invoice number for a QR-IBAN, Creditor Reference (SCOR) or no reference.
- Payment part in German, French, Italian or English.
- Remembered corrections: what you correct on one invoice is offered again for the next invoice from the same
  party.
- Export and import your data, in the same format as the desktop version for Windows, macOS and Linux.
- Open source (MPL-2.0), by Plaintext GmbH, Switzerland.

Limits: PDFs with an open password cannot be processed. The user interface is in German.

**What's new (1.0.0):** First version for iPhone and iPad.

## Hinweise für die App-Prüfung (App Review Information → Notes)

No account or login is needed. To test: tap the person icon, enter payee "Muster AG", IBAN
"CH93 0076 2011 6238 5295 7", postcode "3000", town "Bern", save; then pick any invoice PDF (or scan a printed
invoice) and tap "PDF mit Zahlteil erzeugen". The app has no network access.

## Screenshots

`screenshots/` (aus dem Simulator, Debug-Build mit `-demo`): iPhone 6,9" (1320 × 2868) und iPad 13"
(2064 × 2752), je Start, Formular, Ergebnis.
