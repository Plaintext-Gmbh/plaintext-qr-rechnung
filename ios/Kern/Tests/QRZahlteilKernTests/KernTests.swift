/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import CoreGraphics
import CoreText
import Foundation
import PDFKit
import Testing
import Vision
@testable import QRZahlteilKern

private func d(_ s: String) -> Decimal { Decimal(string: s)! }

/// Gleiche Fälle wie AmountExtractorTest.java der Desktop-Version.
@Suite struct BetragTests {
    func bester(_ zeilen: String...) -> Betrag.Ergebnis { Betrag.ausText(zeilen.joined(separator: "\n")) }

    @Test func schweizerRechnungMitMwstNimmtTotal() {
        let r = bester("Muster Handwerk GmbH, Bahnhofstrasse 1, 3000 Bern", "Rechnung Nr. 2026-117   Datum 12.10.2026",
                       "Pos  Beschreibung         Menge  Preis     Betrag", "1    Montage              4      120.00    480.00",
                       "2    Material             1      520.00    520.00", "Zwischensumme                              CHF 1'000.00",
                       "MWST 8.1 %                                 CHF 81.00", "Total inkl. MWST                           CHF 1'081.00",
                       "Zahlbar innert 30 Tagen. Tel. 031 123 45 67")
        #expect(r.bester?.betrag == d("1081.00"))
        #expect(r.bester?.waehrung == "CHF")
        #expect(r.kandidaten.count > 3)
    }

    @Test func euroRechnungMitDeutschemFormat() {
        let r = bester("Lieferant GmbH, Hauptstr. 5, 79539 Lörrach", "Artikel A                 1.300,00 €",
                       "Rabatt                       65,44 €", "Rechnungsbetrag       EUR 1.234,56")
        #expect(r.bester?.betrag == d("1234.56"))
        #expect(r.bester?.waehrung == "EUR")
    }

    @Test func frankenMitStrich() {
        #expect(bester("Verein Musterhausen", "Jahresbeitrag 2027", "Zu bezahlen: Fr. 120.–").bester?.betrag == d("120"))
    }

    @Test func ganzzahlNurNebenWaehrung() {
        let r = bester("Gutschein", "Betrag CHF 250", "Kundennummer 4711")
        #expect(r.bester?.betrag == d("250"))
        #expect(r.kandidaten.count == 1)
    }

    @Test func totalAufZweiterSeite() {
        #expect(bester("Position 1   99.90", "Position 2   45.10", "Übertrag   145.00", "\u{0C}", "Position 3   55.00",
                       "Endbetrag CHF 200.00").bester?.betrag == d("200"))
    }

    @Test func ohneSchluesselwortGewinntDerSpaetereGroessere() {
        #expect(bester("Leistung A  40.00", "Leistung B  60.00", "CHF 100.00").bester?.betrag == d("100"))
    }

    @Test func datumTelefonIbanProzentSindKeineBetraege() {
        let r = bester("Brief vom 29.10.2026, 10.45 Uhr", "Telefon 031 123 45 67, IBAN CH93 0076 2011 6238 5295 7",
                       "Zinssatz 1.25 %", "Kunden-Nr. 100234")
        #expect(r.bester == nil)
        #expect(r.hatText)
        #expect(!Betrag.ausText(" ").hatText)
    }

    @Test func benutzereingabe() throws {
        #expect(try Betrag.ausEingabe("1'234.50") == d("1234.50"))
        #expect(try Betrag.ausEingabe("CHF 1’234.50") == d("1234.50"))
        #expect(try Betrag.ausEingabe("12,5") == d("12.50"))
        #expect(try Betrag.ausEingabe("120.–") == d("120"))
        #expect(try Betrag.ausEingabe("80") == d("80"))
        #expect(try Betrag.ausEingabe(" ") == nil)
        #expect(throws: (any Error).self) { try Betrag.ausEingabe("zwölf") }
    }
}

/// Gleiche Fälle wie RechnungsLeserTest.java.
@Suite struct LeserTests {
    static let rechnung = ["Muster Beratung GmbH", "Seeweg 7, 6003 Luzern", "", "Anna Beispiel", "Bahnhofstrasse 12",
                           "3000 Bern", "", "Luzern, 17.09.2026", "Rechnung 4711", "Honorarrechnung September 2026",
                           "Honorar CHF 4'663.00", "Kleinauslagen CHF 47.00", "MWST 8.1% CHF 381.50",
                           "Total Rechnung CHF 5'091.50", "Zahlungsverbindung: IBAN CH93 0076 2011 6238 5295 7"]

    @Test func findetTotalNummerIbanUndZahler() {
        let a = Leser.ausText(Self.rechnung.joined(separator: "\n"), eigenePlz: "6003", texterkennung: false)
        #expect(a.betrag == d("5091.50"))
        #expect(a.betragZeile == "Total Rechnung CHF 5'091.50")
        #expect(a.waehrung == "CHF")
        #expect(a.rechnungsNummer == "4711")
        #expect(a.iban == "CH9300762011623852957")
        #expect(a.zahler == Adresse(name: "Anna Beispiel", strasse: "Bahnhofstrasse", hausnummer: "12", plz: "3000", ort: "Bern"))
        #expect(a.kandidaten.count >= 4)
    }

    @Test func ohneTotalKeinBetragStattRaten() {
        let a = Leser.ausText("Honorar CHF 4'663.00\nMWST CHF 381.50\nDanke", eigenePlz: "", texterkennung: false)
        #expect(a.betrag == nil)
        #expect(!a.kandidaten.isEmpty)
    }

    @Test func ohneStrasseKeinZahler() {
        #expect(Leser.zahler("Anna Beispiel\nPostfach\n3000 Bern", eigenePlz: "") == nil)
        #expect(Leser.zahler("Muster Beratung GmbH\nSeeweg 7\n6003 Luzern", eigenePlz: "6003") == nil)
    }

    @Test func referenzNurMitGueltigerPruefziffer() {
        #expect(Leser.referenz("Referenz 21 00000 00003 13947 14300 09017") == "210000000003139471430009017")
        #expect(Leser.referenz("Referenz 21 00000 00003 13947 14300 09018") == nil)
        #expect(Leser.referenz("Referenz RF18 5390 0754 7034") == "RF18539007547034")
        #expect(Leser.referenz("RF19 5390 0754 7034") == nil)
    }

    @Test func ibanPruefziffer() {
        #expect(Leser.ersteGueltigeIban("IBAN CH93 0076 2011 6238 5295 7") == "CH9300762011623852957")
        #expect(Leser.ersteGueltigeIban("IBAN CH93 0076 2011 6238 5295 8") == nil)
    }

    @Test func pdfMitTextebene() throws {
        let a = try Leser.lies(pdf: textPdf(Self.rechnung), eigenePlz: "6003")
        #expect(a.betrag == d("5091.50"))
        #expect(!a.texterkennung)
    }

    /// Scan ohne Textebene: die Texterkennung (Vision) muss Total, IBAN und Zahler finden.
    @Test func scanAlsBildMitTexterkennung() throws {
        let png = textPng(Self.rechnung)
        let pdf = try Leser.alsPdf(png)
        #expect(PDFDocument(data: pdf)?.string?.filter { !$0.isWhitespace }.isEmpty ?? true)
        let a = try Leser.lies(pdf: pdf, eigenePlz: "6003")
        #expect(a.texterkennung)
        #expect(a.betrag == d("5091.50"))
        #expect(a.iban == "CH9300762011623852957")
        #expect(a.rechnungsNummer == "4711")
        #expect(a.zahler?.name == "Anna Beispiel")
    }

    @Test func leereSeiteKeinText() throws {
        #expect(throws: Leser.KeinText.self) { try Leser.lies(pdf: textPdf([]), eigenePlz: "") }
        #expect(throws: Leser.KeinDokument.self) { try Leser.alsPdf(Data("kein Bild".utf8)) }
    }
}

@Suite struct RechnungTests {
    static func muster() -> Rechnung {
        var r = Rechnung()
        r.konto = "CH44 3199 9123 0008 8901 2"
        r.empfaenger = Adresse(name: "Robert Schneider AG", strasse: "Rue du Lac", hausnummer: "1268", plz: "2501", ort: "Biel")
        r.betrag = d("1949.75")
        r.zahler = Adresse(name: "Pia-Maria Rutschmann-Schnyder", strasse: "Grosse Marktgasse", hausnummer: "28",
                           plz: "9400", ort: "Rorschach")
        r.referenz = "21 00000 00003 13947 14300 09017"
        r.mitteilung = "Auftrag vom 15.06.2020"
        r.rechnungsinfo = "//S1/10/10201409/11/200701/20/140.000-53/30/102673831/31/200615/32/7.7/33/7.7:100/40/0:30"
        return r
    }

    /// Erwarteter Text erzeugt mit SwissQRBill 3.4.0 (Bibliothek der Desktop-Version), `QRBill.encodeQrCodeText`.
    @Test func qrTextWieSwissQRBill() throws {
        #expect(try Self.muster().geprueft().qrText == "SPC\n0200\n1\nCH4431999123000889012\nS\nRobert Schneider AG\nRue du Lac\n1268\n2501\nBiel\nCH\n\n\n\n\n\n\n\n1949.75\nCHF\nS\nPia-Maria Rutschmann-Schnyder\nGrosse Marktgasse\n28\n9400\nRorschach\nCH\nQRR\n210000000003139471430009017\nAuftrag vom 15.06.2020\nEPD\n//S1/10/10201409/11/200701/20/140.000-53/30/102673831/31/200615/32/7.7/33/7.7:100/40/0:30")
        var e = Rechnung()
        e.konto = "CH9300762011623852957"
        e.waehrung = "EUR"
        e.empfaenger = Self.muster().empfaenger
        e.referenz = "RF18539007547034"
        #expect(try e.geprueft().qrText == "SPC\n0200\n1\nCH9300762011623852957\nS\nRobert Schneider AG\nRue du Lac\n1268\n2501\nBiel\nCH\n\n\n\n\n\n\n\n\nEUR\n\n\n\n\n\n\n\nSCOR\nRF18539007547034\n\nEPD")
    }

    @Test func fehlerJeFeld() {
        var r = Rechnung()
        r.konto = "CH9300762011623852958"
        r.betrag = d("0")
        r.waehrung = "USD"
        r.empfaenger = Adresse(name: "", plz: "3000", ort: "Bern", land: "Schweiz")
        r.referenz = "210000000003139471430009017"
        r.rechnungsinfo = "S1/10"
        #expect(throws: Rechnung.Ungueltig(felder: [
            "konto": "IBAN ungültig (Prüfziffer oder Länge)", "waehrung": "nur CHF oder EUR",
            "betrag": "Betrag muss zwischen 0.01 und 999'999'999.99 liegen", "empfaenger.name": "fehlt",
            "empfaenger.land": "Ländercode mit zwei Buchstaben, z.B. CH",
            "referenz": "eine QR-Referenz verlangt eine QR-IBAN",
            "rechnungsinfo": "Rechnungsinformationen müssen mit // beginnen"])) { try r.geprueft() }
        var q = Self.muster()
        q.referenz = ""
        #expect(throws: Rechnung.Ungueltig(felder: ["referenz": "eine QR-IBAN verlangt eine QR-Referenz"])) { try q.geprueft() }
        q.konto = "DE89370400440532013000"
        q.referenz = "RF18539007547034"
        #expect(throws: Rechnung.Ungueltig(felder: ["konto": "nur IBAN aus der Schweiz oder Liechtenstein"])) { try q.geprueft() }
    }

    @Test func referenzWieDesktop() {
        var r = Self.muster()
        r.referenz = ""
        r.referenzSetzen(rechnungsNummer: "2026-0815")
        #expect(r.referenz == "000000000000000000202608156")
        #expect(Pruefziffern.istGueltigeQRReferenz(r.referenz))
        r.konto = "CH9300762011623852957"
        r.referenz = ""
        r.referenzart = .SCOR
        r.referenzSetzen(rechnungsNummer: "4711")
        #expect(r.referenz == "RF714711")
        #expect(Pruefziffern.istGueltigeCreditorReferenz(r.referenz))
        r.referenz = ""
        r.referenzart = .automatisch
        r.referenzSetzen(rechnungsNummer: "4711")
        #expect(r.referenz.isEmpty)
    }

    @Test func bereinigtZeichen() {
        #expect(Rechnung.bereinigt("  Zürich\n Ünterstr.  ✓ 3 ") == "Zürich Ünterstr. . 3")
        #expect(Zahlteil.betragAnzeige(d("1234567.5")) == "1 234 567.50")
        #expect(Zahlteil.gruppiert("210000000003139471430009017", 5, vonRechts: true) == "21 00000 00003 13947 14300 09017")
    }

    /// Ende zu Ende: Zahlteil als letzte Seite, QR-Code lesbar und gleich dem Inhalt.
    @Test func zahlteilAlsLetzteSeiteUndQrLesbar() throws {
        let r = try Self.muster().geprueft()
        let original = textPdf(LeserTests.rechnung)
        let neu = try Zahlteil.anhaengen(an: original, r)
        let dok = try #require(PDFDocument(data: neu))
        #expect(dok.pageCount == 2)
        #expect(dok.page(at: 0)?.string?.contains("Total Rechnung") == true)
        let letzte = try #require(dok.page(at: 1))
        #expect(letzte.string?.contains("Zahlteil") == true)
        #expect(letzte.string?.contains("Empfangsschein") == true)
        let bild = try #require(Leser.bild(von: letzte, dpi: 300))
        let anfrage = VNDetectBarcodesRequest()
        anfrage.symbologies = [.qr]
        try VNImageRequestHandler(cgImage: bild).perform([anfrage])
        #expect(anfrage.results?.first?.payloadStringValue == r.qrText)
        if let ziel = ProcessInfo.processInfo.environment["ZAHLTEIL_PDF"] {
            try neu.write(to: URL(fileURLWithPath: ziel))
        }
    }
}

@Suite struct DatenTests {
    static let muster = Empfaenger(adresse: Adresse(name: "Muster \"Beratung\" GmbH\\Büro", strasse: "Seeweg", hausnummer: "7a",
                                                    plz: "6003", ort: "Luzern"), iban: "CH9300762011623852957")
    static let key = Korrekturen.schluessel(iban: "CH93 0076 2011 6238 5295 7", zahlerName: "Anna  Beispiel")

    static func eineKorrektur() -> Korrekturen {
        var k = Korrekturen()
        k.merken(key, erkannt: ["zahler.name": "Anna Beispiel", "zahler.plz": "3000", "sprache": "DE"],
                 endwert: ["zahler.name": "Anna Beispiel AG", "zahler.plz": "3000", "sprache": "FR"])
        return k
    }

    @Test func rundlauf() throws {
        let d = try Daten.ausJson(Daten(empfaenger: Self.muster, korrekturen: Self.eineKorrektur()).alsJson())
        #expect(d.empfaenger == Self.muster)
        #expect(d.korrekturen.fuer(Self.key) == ["zahler.name": "Anna Beispiel AG", "sprache": "FR"])
    }

    /// Export der Desktop-Version 2.2 (Daten.alsJson, JsonText), wörtlich.
    @Test func exportDerDesktopVersion() throws {
        let desktop = """
            {
              "format": "qr-zahlteil-daten",
              "version": 2,
              "empfaenger": {
                "name": "Muster GmbH",
                "strasse": "Seeweg",
                "hausnummer": "7",
                "plz": "6003",
                "ort": "Luzern",
                "land": "CH",
                "iban": "CH9300762011623852957"
              },
              "korrekturen": {
                "CH9300762011623852957|anna beispiel": {
                  "zahler.name": "Anna Beispiel AG",
                  "referenzart": "SCOR",
                  "sprache": "FR"
                }
              }
            }

            """
        let d = try Daten.ausJson(Data(desktop.utf8))
        #expect(d.empfaenger.adresse.name == "Muster GmbH")
        #expect(d.korrekturen.fuer(Self.key) == ["zahler.name": "Anna Beispiel AG", "referenzart": "SCOR", "sprache": "FR"])
    }

    @Test func version1OhneKorrekturen() throws {
        let v1 = #"{"format": "qr-zahlteil-daten", "version": 1, "empfaenger": {"name": "Muster GmbH", "plz": "6003", "ort": "Luzern", "land": "ch", "iban": "ch93 0076 2011 6238 5295 7"}}"#
        let d = try Daten.ausJson(Data(v1.utf8))
        #expect(d.empfaenger.iban == "CH9300762011623852957")
        #expect(d.empfaenger.adresse.land == "CH")
        #expect(d.korrekturen.anzahl == 0)
    }

    @Test func falschesWirdAbgewiesen() {
        let json = String(decoding: Daten(empfaenger: Self.muster).alsJson(), as: UTF8.self)
            .replacingOccurrences(of: "CH9300762011623852957", with: "CH9300762011623852958")
        #expect(throws: DatenFehler.self) { try Daten.ausJson(Data(json.utf8)) }
        #expect(throws: DatenFehler.self) { try Daten.ausJson(Data(#"{"name": "x"}"#.utf8)) }
        #expect(throws: DatenFehler.self) { try Daten.ausJson(Data("kein json".utf8)) }
        let boese = String(decoding: Daten(empfaenger: Self.muster, korrekturen: Self.eineKorrektur()).alsJson(), as: UTF8.self)
            .replacingOccurrences(of: "\"sprache\"", with: "\"betrag\"")
        #expect(throws: DatenFehler.self) { try Daten.ausJson(Data(boese.utf8)) }
    }

    @Test func zuruecknehmenVergisst() {
        var k = Self.eineKorrektur()
        k.merken(Self.key, erkannt: ["zahler.name": "Anna Beispiel", "sprache": "DE"], endwert: ["zahler.name": "Anna Beispiel", "sprache": "FR"])
        #expect(k.fuer(Self.key) == ["sprache": "FR"])
        k.merken(Self.key, erkannt: ["sprache": "DE"], endwert: ["sprache": "DE"])
        #expect(k.anzahl == 0)
        #expect(Self.key == "CH9300762011623852957|anna beispiel")
        #expect(Korrekturen.schluessel(iban: nil, zahlerName: " ") == nil)
    }
}

// MARK: Hilfen

/// PDF mit je einer Textzeile (Helvetica 10 pt); ohne Zeilen eine leere Seite wie ein Scan ohne Textebene.
func textPdf(_ zeilen: [String]) -> Data {
    let daten = NSMutableData()
    var box = CGRect(x: 0, y: 0, width: 595, height: 842)
    let ctx = CGContext(consumer: CGDataConsumer(data: daten)!, mediaBox: &box, nil)!
    ctx.beginPDFPage(nil)
    zeichneZeilen(zeilen, ctx, hoehe: 842, schrift: 10)
    ctx.endPDFPage()
    ctx.closePDF()
    return daten as Data
}

/// Dieselbe Rechnung als Bild (PNG, 200 dpi), wie ein Scan.
func textPng(_ zeilen: [String]) -> Data {
    let f: CGFloat = 200 / 72
    let ctx = CGContext(data: nil, width: Int(595 * f), height: Int(842 * f), bitsPerComponent: 8, bytesPerRow: 0,
                        space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
    ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
    ctx.fill(CGRect(x: 0, y: 0, width: ctx.width, height: ctx.height))
    ctx.scaleBy(x: f, y: f)
    zeichneZeilen(zeilen, ctx, hoehe: 842, schrift: 11)
    let daten = NSMutableData()
    let ziel = CGImageDestinationCreateWithData(daten, "public.png" as CFString, 1, nil)!
    CGImageDestinationAddImage(ziel, ctx.makeImage()!, nil)
    CGImageDestinationFinalize(ziel)
    return daten as Data
}

private func zeichneZeilen(_ zeilen: [String], _ ctx: CGContext, hoehe: CGFloat, schrift: CGFloat) {
    let font = CTFontCreateWithName("Helvetica" as CFString, schrift, nil)
    var y = hoehe - 92
    for z in zeilen {
        let line = CTLineCreateWithAttributedString(NSAttributedString(string: z, attributes: [
            NSAttributedString.Key(kCTFontAttributeName as String): font,
            NSAttributedString.Key(kCTForegroundColorAttributeName as String): CGColor(gray: 0, alpha: 1)]))
        ctx.textPosition = CGPoint(x: 50, y: y)
        CTLineDraw(line, ctx)
        y -= schrift * 1.6
    }
}
