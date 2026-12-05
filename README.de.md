# Slipper

[English](README.md) · **Deutsch**

Desktop-Programm für Windows, macOS und Linux, das einer Rechnung den **Zahlteil der Schweizer QR-Rechnung**
(SIX-Standard) anhängt. PDF hineinziehen – mit Textebene oder gescannt – oder ein gescanntes Bild, das
vorausgefüllte Formular prüfen, und es entsteht ein neues PDF mit dem Zahlteil als **letzter Seite**.

Bis Version 2.2 hiess das Programm **QR-Zahlteil**. Version 2.3 übernimmt die gespeicherten Daten beim ersten
Start aus `~/.qr-zahlteil` nach `~/.slipper` (der alte Ordner bleibt stehen); alte Download-Links laden weiter.

![Fenster von Slipper](docs/screenshot.png)

- **Vollständig lokal:** kein Netzzugriff, kein Upload, keine Telemetrie. Rechnungen enthalten Daten Dritter;
  sie verlassen den Computer nie.
- **Ohne Installation, ohne separates Java:** entpacken und starten. Den Ordner kann man auf einen anderen
  Computer oder USB-Stick kopieren.
- **Auch Scans:** eingebaute Texterkennung (Tesseract, Deutsch/Französisch/Italienisch) für gescannte PDFs und
  Bilder (JPG, PNG, TIFF).
- **Jedes Feld korrigierbar:** Konto (IBAN oder QR-IBAN), Zahlungsempfänger, Betrag, Währung,
  Zahlungspflichtiger, Referenz (QRR/SCOR/NON), Mitteilung und Rechnungsinformationen – aus der Rechnung
  vorausgefüllt und vor dem Schreiben nach SIX-Standard geprüft (Prüfziffern, Längen).
- Das Original bleibt unverändert; das Ergebnis liegt daneben als `<Name> mit QR.pdf`.

## Herunterladen

| Plattform | Datei |
| --- | --- |
| Windows 10/11 (x64) | [Slipper-windows-x64.zip](https://github.com/Plaintext-Gmbh/plaintext-slipper/releases/latest/download/Slipper-windows-x64.zip) |
| macOS (Apple Silicon) | [Slipper-macos-arm64.dmg](https://github.com/Plaintext-Gmbh/plaintext-slipper/releases/latest/download/Slipper-macos-arm64.dmg) |
| Linux (x64) | [Slipper-linux-x64.tar.gz](https://github.com/Plaintext-Gmbh/plaintext-slipper/releases/latest/download/Slipper-linux-x64.tar.gz) |

**iPhone und iPad:** native App in [`ios/`](ios/README.md), gleiches Datenformat; App-Store-Eintrag in Vorbereitung.

Alle Versionen und Prüfsummen (`SHA256SUMS.txt`): [Releases](https://github.com/Plaintext-Gmbh/plaintext-slipper/releases).

### Starten

- **Windows:** ZIP entpacken, `Slipper.exe` doppelklicken. Meldet Windows «Der Computer wurde durch
  Windows geschützt»: «Weitere Informationen» → «Trotzdem ausführen» (das Programm ist nicht signiert).
- **macOS:** DMG öffnen und *Slipper* in *Programme* ziehen. Beim ersten Mal mit Rechtsklick auf das
  Programm → «Öffnen» → «Öffnen» (das Programm ist nicht von Apple beglaubigt).
- **Linux:** `tar xzf Slipper-linux-x64.tar.gz`, dann `Slipper/bin/Slipper` starten.

## So geht's

1. **Beim ersten Start** den Zahlungsempfänger eintragen, also wer das Geld bekommt: Konto (IBAN oder QR-IBAN
   von der Bank), Name, Strasse, Nummer, PLZ, Ort, Land. Die Angaben werden gemerkt
   (`~/.slipper/empfaenger.properties`).
2. **Rechnung ins Fenster ziehen** (oder auf die Ablage klicken). Bei Scans dauert die Texterkennung einige
   Sekunden.
3. **Formular prüfen.** Das Programm zeigt, wo es den Betrag gefunden hat («Total», «zu bezahlen» …); die
   Auswahlliste beim Betrag enthält alle anderen gefundenen Beträge. Ist kein Total sicher erkennbar, bleibt
   das Feld leer, statt zu raten. Der Zahlungspflichtige kommt aus dem Adressblock der Rechnung, die Mitteilung
   aus der Rechnungsnummer. Jedes Feld lässt sich korrigieren.
4. **«PDF mit Zahlteil erzeugen»** – das neue PDF liegt neben dem Original. Felder, die die Prüfung nicht
   bestehen, werden rot markiert, mit Begründung.

**Referenz:** Mit einer QR-IBAN erzeugt das Programm eine QR-Referenz aus der Rechnungsnummer (ausser man trägt
eine ein oder die Rechnung enthält schon eine gültige); mit einer normalen IBAN gibt es keine Referenz, oder
*SCOR* wählen für eine Creditor Reference (ISO 11649).

**Gemerkte Korrekturen:** Ändert man gegenüber der Erkennung den Zahlungspflichtigen, die Währung, die
Referenzart, die Rechnungsinformationen oder die Sprache des Zahlteils, merkt sich das Programm das für diese
Rechnung (gleiche IBAN auf der Rechnung und gleicher erkannter Zahlungspflichtiger). Kommt wieder eine solche
Rechnung, erscheint der Knopf *Gemerkte Korrekturen einfüllen* und setzt dieselben Korrekturen ein. Betrag,
Referenz und Mitteilung werden nie gemerkt, sie ändern sich mit jeder Rechnung. Ablage:
`~/.slipper/korrekturen.json`.

**Auf einen anderen Computer mitnehmen:** Menü *Datei → Daten exportieren …* schreibt Zahlungsempfänger, Konto
und gemerkte Korrekturen in eine lesbare JSON-Datei; *Datei → Daten importieren …* lädt sie wieder. Der Import
prüft Pflichtfelder und die IBAN-Prüfziffer und fragt nach, bevor er etwas ersetzt.

**Grenzen:** PDFs mit Öffnungspasswort lassen sich nicht verarbeiten. Die Oberfläche ist deutsch; den Zahlteil
selbst druckt das Programm auf Deutsch, Französisch, Italienisch oder Englisch.

## Entwicklung

Siehe den Abschnitt *Development* im [englischen README](README.md#development).

## Haftungsausschluss und Rückmeldungen

Slipper wird kostenlos und **«as is»** bereitgestellt, ohne jede Gewähr. Jegliche Haftung für Schäden aus der
Benutzung ist ausgeschlossen, soweit gesetzlich zulässig. Gepflegt wird es nach best effort. Rückmeldungen,
Feature-Wünsche und Sicherheitsbefunde: [hello@plaintext.ch](mailto:hello@plaintext.ch) (Sicherheit: siehe
[SECURITY.md](SECURITY.md)).

## Lizenz

[Mozilla Public License 2.0](LICENSE) – © Plaintext GmbH und Mitwirkende. Mitgelieferte Fremdkomponenten
(Tesseract-Sprachdaten, Bibliotheken) stehen in [NOTICE](NOTICE).
