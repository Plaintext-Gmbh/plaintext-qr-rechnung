# Plaintext QR-Bill

**English** · [Deutsch](README.de.md)

Desktop app for Windows, macOS and Linux that appends the **Swiss QR-bill payment part** (QR-Zahlteil, SIX
standard) to an invoice. Drop in a PDF – with a text layer or scanned – or a scanned image, check the
pre-filled form, and you get a new PDF with the payment part as its **last page**.

Formerly called **QR-Zahlteil** (up to 2.2) and **Slipper** (2.3). Version 2.4 takes over your saved data from
`~/.slipper` or `~/.qr-zahlteil` into `~/.plaintext-qr-rechnung` on first start (the old folder is left in place);
old download links keep working.

![Plaintext QR-Bill window](docs/screenshot.png)

- **Fully local:** no network access, no upload, no telemetry. Invoices contain third-party data; they never
  leave your computer.
- **No installation, no separate Java:** unpack and start. The folder can be copied to another computer or a
  USB stick.
- **Scans too:** built-in text recognition (Tesseract, German/French/Italian) for scanned PDFs and images
  (JPG, PNG, TIFF).
- **Every field editable:** account (IBAN or QR-IBAN), payee, amount, currency, payer, reference
  (QRR/SCOR/NON), additional information and billing information – pre-filled from the invoice, validated
  against the SIX standard (check digits, lengths) before the PDF is written.
- The original stays untouched; the result is saved next to it as `<name> mit QR.pdf`.

## Download

| Platform | File |
| --- | --- |
| Windows 10/11 (x64) | [Plaintext-QR-Rechnung-windows-x64.zip](https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases/latest/download/Plaintext-QR-Rechnung-windows-x64.zip) |
| macOS (Apple silicon) | [Plaintext-QR-Rechnung-macos-arm64.dmg](https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases/latest/download/Plaintext-QR-Rechnung-macos-arm64.dmg) |
| Linux (x64) | [Plaintext-QR-Rechnung-linux-x64.tar.gz](https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases/latest/download/Plaintext-QR-Rechnung-linux-x64.tar.gz) |

**iPhone and iPad:** native app in [`ios/`](ios/README.md), same data format; App Store listing in preparation.

All versions and checksums (`SHA256SUMS.txt`): [Releases](https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases).

### Starting it

- **Windows:** unpack the ZIP, double-click `Plaintext-QR-Rechnung.exe`. If Windows shows "Windows protected your PC":
  "More info" → "Run anyway" (the app is not code-signed).
- **macOS, without a warning (recommended):** open *Terminal*, paste this line and press Enter:

  ```sh
  curl -fsSL https://github.com/Plaintext-Gmbh/plaintext-qr-rechnung/releases/latest/download/install-mac.sh | sh
  ```

  It downloads the DMG, verifies the checksum and installs the app into `~/Applications`; after that it starts with
  a double-click and no prompt. Run the same command to update.
- **macOS, from the DMG:** open the DMG and drag *Plaintext-QR-Rechnung* into *Applications*. If macOS says "Apple
  could not verify …" on first start: "Done", then *System Settings* → *Privacy & Security* → at the bottom, next to
  *Plaintext-QR-Rechnung*, "Open Anyway" (the app is not notarised by Apple yet).
- **Linux:** `tar xzf Plaintext-QR-Rechnung-linux-x64.tar.gz`, then start `Plaintext-QR-Rechnung/bin/Plaintext-QR-Rechnung`.

## How to use it

1. **First start:** enter the payee – who receives the money: account (IBAN or QR-IBAN from your bank), name,
   street, number, postcode, town, country. It is remembered (`~/.plaintext-qr-rechnung/empfaenger.properties`).
2. **Drop the invoice** into the window (or click the drop area). Scans take a few seconds for text
   recognition.
3. **Check the form.** The app shows where it found the amount ("Total", "zu bezahlen", …); the amount
   drop-down lists every other amount it found. If no total is found with certainty, the field stays empty
   rather than guessing. The payer is taken from the address block of the invoice, the message from the
   invoice number. Every field can be corrected.
4. **"PDF mit Zahlteil erzeugen"** – the new PDF is written next to the original. Fields that do not pass
   validation are marked red with the reason.

**Reference:** with a QR-IBAN the app creates a QR reference from the invoice number (unless you enter one or
the invoice already contains a valid one); with a normal IBAN there is no reference, or choose *SCOR* for a
creditor reference (ISO 11649).

**Remembered corrections:** when you change the payer, currency, reference type, billing information or
language of the payment part compared with what was recognised, the app remembers it for that invoice (same
IBAN on the invoice and same recognised payer). Next time such an invoice is dropped in, the button
*Gemerkte Korrekturen einfüllen* appears and fills in the same corrections. Amount, reference and message are
never remembered, as they change with every invoice. Stored in `~/.plaintext-qr-rechnung/korrekturen.json`.

**Moving to another computer:** menu *Datei → Daten exportieren …* writes the payee, account and remembered
corrections to a readable JSON file; *Datei → Daten importieren …* loads them again. The import checks required
fields and the IBAN check digit and asks before it replaces anything.

**Limits:** password-protected PDFs (open password) cannot be processed. The user interface is in German; the
payment part itself can be printed in German, French, Italian or English.

## Development

- Java 25, Swing, [Apache PDFBox](https://pdfbox.apache.org/),
  [SwissQRBill](https://github.com/manuelbl/SwissQRBill), Tesseract via
  [JavaCPP Presets](https://github.com/bytedeco/javacpp-presets). Everything from Maven Central.
- Build and test: `mvn verify` (UI test additionally: `xvfb-run mvn verify`). Native libraries for another
  platform: `-Djavacpp.platform=windows-x86_64` (or `macosx-arm64`, `macosx-x86_64`).
- Packages: workflow [`build`](.github/workflows/build.yml) builds on Windows, macOS and Linux with
  `jpackage`, runs `--selbsttest` on each finished program and, for a tag `v*`, publishes the release.
- Tests cover recognition on sample invoices (text and scan), QR content against the SwissQRBill library, and a
  positive check that reads the printed QR code back with ZXing, as a banking app would.

See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md).

## Disclaimer and feedback

Plaintext QR-Bill is provided free of charge **"as is"**, without any warranty. Any liability for damage arising from
its use is excluded to the extent permitted by law. It is maintained on a best-effort basis. Feedback, feature
requests and security findings: [hello@plaintext.ch](mailto:hello@plaintext.ch) (security: see
[SECURITY.md](SECURITY.md)).

## License

[Mozilla Public License 2.0](LICENSE) – © Plaintext GmbH and contributors. Bundled third-party components
(Tesseract language data, libraries) are listed in [NOTICE](NOTICE).
