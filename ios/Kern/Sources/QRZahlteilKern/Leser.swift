/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import CoreGraphics
import Foundation
import ImageIO
import PDFKit
import Vision

/// Liest aus einer Rechnung, was der Zahlteil braucht: aus der Textebene, sonst per Texterkennung (Vision, auf dem
/// Gerät). Rät nie: Was nicht eindeutig gefunden wird, bleibt leer. Portierung von `RechnungsLeser.java`.
public enum Leser {

    public struct Angaben: Sendable {
        public let betrag: Decimal?
        public let betragZeile: String?
        public let kandidaten: [Betrag.Kandidat]
        public let waehrung: String
        public let rechnungsNummer: String?
        public let iban: String?
        public let referenz: String?
        public let zahler: Adresse?
        public let texterkennung: Bool
    }

    public struct KeinText: LocalizedError {
        public var errorDescription: String? {
            "In der Datei wurde kein Text gefunden, auch nicht mit Texterkennung. Bitte die Felder von Hand ausfüllen."
        }
    }

    public struct KeinDokument: LocalizedError {
        public var errorDescription: String? { "Weder PDF noch Bild – oder das PDF ist mit einem Passwort geschützt." }
    }

    /// Ab dieser Punktzahl stand ein Stichwort wie «Total» oder «zu bezahlen» auf der Zeile.
    private static let sicher = 10

    private static func muster(_ s: String) -> NSRegularExpression { try! NSRegularExpression(pattern: s) }
    nonisolated(unsafe) private static let nummer = muster(
        "(?i)(?:rechnung|facture|fattura)(?:s-?nummer|s-?nr\\.?|\\s+nr\\.?|\\s+nummer|\\s+n[°o]\\.?)?\\s*:?\\s*(\\d[\\d-]{2,})")
    nonisolated(unsafe) private static let iban = muster("\\b(CH|LI)\\s?(\\d{2})((?:\\s?[0-9A-Z]){17})\\b")
    nonisolated(unsafe) private static let qrReferenz = muster("(?<!\\d)(\\d{2}(?: ?\\d{5}){5})(?!\\d)")
    nonisolated(unsafe) private static let rfReferenz = muster("\\bRF\\s?\\d{2}(?:\\s?[0-9A-Z]{1,4}){1,6}\\b")
    nonisolated(unsafe) private static let plzOrt = muster("^(?:CH-?\\s?)?(\\d{4})\\s+(\\p{L}[\\p{L} .'-]+)$")
    nonisolated(unsafe) private static let strasseNr = muster("^(\\p{L}[\\p{L} .'-]+?)\\s+(\\d+\\s?[a-zA-Z]?)$")

    // MARK: Dateien

    /// PDF unverändert; Bilder (Fotos, Scans) werden je eine A4-Seite, damit am Ende ein PDF mit Zahlteil entsteht.
    public static func alsPdf(_ daten: Data) throws -> Data {
        if daten.starts(with: Array("%PDF-".utf8)) {
            guard let d = PDFDocument(data: daten), !d.isLocked else { throw KeinDokument() }
            return daten
        }
        guard let quelle = CGImageSourceCreateWithData(daten as CFData, nil), CGImageSourceGetCount(quelle) > 0 else {
            throw KeinDokument()
        }
        let bilder = (0..<CGImageSourceGetCount(quelle)).compactMap { i in
            CGImageSourceCreateImageAtIndex(quelle, i, [kCGImageSourceCreateThumbnailWithTransform: true] as CFDictionary)
        }
        guard !bilder.isEmpty else { throw KeinDokument() }
        return pdf(aus: bilder)
    }

    /// A4-Seiten aus Bildern (Dokumentenscanner), oben ausgerichtet und eingepasst.
    public static func pdf(aus bilder: [CGImage]) -> Data {
        let a4 = CGRect(x: 0, y: 0, width: 595.276, height: 841.89)
        let ausgabe = NSMutableData()
        var box = a4
        let ctx = CGContext(consumer: CGDataConsumer(data: ausgabe)!, mediaBox: &box, nil)!
        for bild in bilder {
            ctx.beginPDFPage(nil)
            let massstab = min(a4.width / CGFloat(bild.width), a4.height / CGFloat(bild.height))
            let b = CGFloat(bild.width) * massstab, h = CGFloat(bild.height) * massstab
            ctx.draw(bild, in: CGRect(x: (a4.width - b) / 2, y: a4.height - h, width: b, height: h))
            ctx.endPDFPage()
        }
        ctx.closePDF()
        return ausgabe as Data
    }

    /// Liest Text aus der Textebene, sonst per Texterkennung, und sucht die Angaben.
    /// - Parameter eigenePlz: PLZ des Empfängers; dessen eigene Adresse auf der Rechnung ist nicht der Zahler.
    public static func lies(pdf: Data, eigenePlz: String) throws -> Angaben {
        guard let dok = PDFDocument(data: pdf), !dok.isLocked else { throw KeinDokument() }
        var text = dok.string ?? ""
        var ocr = false
        if zeichen(text) < 20 {
            text = try texterkennung(dok)
            ocr = true
        }
        if zeichen(text) < 20 {
            throw KeinText()
        }
        return ausText(text, eigenePlz: eigenePlz, texterkennung: ocr)
    }

    private static func zeichen(_ s: String) -> Int { s.filter { !$0.isWhitespace }.count }

    /// Texterkennung je Seite (300 dpi), Zeilen von oben nach unten; Wörter derselben Höhe werden eine Zeile,
    /// damit «Total … CHF 123.45» wie in der Textebene zusammen bleibt.
    static func texterkennung(_ dok: PDFDocument) throws -> String {
        var seiten: [String] = []
        for i in 0..<dok.pageCount {
            guard let seite = dok.page(at: i), let bild = bild(von: seite, dpi: 300) else { continue }
            let anfrage = VNRecognizeTextRequest()
            anfrage.recognitionLevel = .accurate
            anfrage.recognitionLanguages = ["de-DE", "fr-FR", "it-IT", "en-US"]
            anfrage.usesLanguageCorrection = false
            try VNImageRequestHandler(cgImage: bild).perform([anfrage])
            let stuecke = (anfrage.results ?? []).compactMap { o in
                o.topCandidates(1).first.map { (box: o.boundingBox, text: $0.string) }
            }
            var zeilen: [(mitte: CGFloat, hoehe: CGFloat, teile: [(x: CGFloat, text: String)])] = []
            for s in stuecke.sorted(by: { $0.box.midY > $1.box.midY }) {
                if let i = zeilen.lastIndex(where: { abs($0.mitte - s.box.midY) < min($0.hoehe, s.box.height) / 2 }) {
                    zeilen[i].teile.append((s.box.minX, s.text))
                } else {
                    zeilen.append((s.box.midY, s.box.height, [(s.box.minX, s.text)]))
                }
            }
            seiten.append(zeilen.map { $0.teile.sorted { $0.x < $1.x }.map(\.text).joined(separator: " ") }
                .joined(separator: "\n"))
        }
        return seiten.joined(separator: "\n\u{0C}\n")
    }

    static func bild(von seite: PDFPage, dpi: CGFloat) -> CGImage? {
        let box = seite.bounds(for: .mediaBox)
        let f = dpi / 72
        let b = Int(box.width * f), h = Int(box.height * f)
        guard b > 0, h > 0, let ctx = CGContext(data: nil, width: b, height: h, bitsPerComponent: 8, bytesPerRow: 0,
                                                 space: CGColorSpaceCreateDeviceRGB(),
                                                 bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return nil }
        ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
        ctx.fill(CGRect(x: 0, y: 0, width: b, height: h))
        ctx.scaleBy(x: f, y: f)
        seite.draw(with: .mediaBox, to: ctx)
        return ctx.makeImage()
    }

    // MARK: Text

    public static func ausText(_ text: String, eigenePlz: String, texterkennung: Bool) -> Angaben {
        let r = Betrag.ausText(text)
        let best = r.bester
        let istSicher = (best?.punkte ?? 0) >= sicher && best != nil
        return Angaben(betrag: istSicher ? best!.betrag : nil, betragZeile: istSicher ? best!.zeile : nil,
                       kandidaten: r.kandidaten, waehrung: istSicher ? best!.waehrung : r.dokumentWaehrung,
                       rechnungsNummer: erste(nummer, text, gruppe: 1), iban: ersteGueltigeIban(text),
                       referenz: referenz(text), zahler: zahler(text, eigenePlz: eigenePlz), texterkennung: texterkennung)
    }

    private static func treffer(_ m: NSRegularExpression, _ s: String) -> [NSTextCheckingResult] {
        m.matches(in: s, range: NSRange(location: 0, length: (s as NSString).length))
    }

    private static func erste(_ m: NSRegularExpression, _ s: String, gruppe: Int) -> String? {
        treffer(m, s).first.map { (s as NSString).substring(with: $0.range(at: gruppe)) }
    }

    static func ersteGueltigeIban(_ text: String) -> String? {
        let ns = text as NSString
        for m in treffer(iban, text) {
            let i = (1...3).map { ns.substring(with: m.range(at: $0)) }.joined().replacingOccurrences(of: " ", with: "")
            if Pruefziffern.istGueltigeIBAN(i) { return i }
        }
        return nil
    }

    /// Eine schon gedruckte Referenz übernehmen, aber nur mit gültiger Prüfziffer.
    static func referenz(_ text: String) -> String? {
        let ns = text as NSString
        for m in treffer(qrReferenz, text) {
            let r = ns.substring(with: m.range(at: 1)).replacingOccurrences(of: " ", with: "")
            if Pruefziffern.istGueltigeQRReferenz(r) { return r }
        }
        for m in treffer(rfReferenz, text) {
            let r = ns.substring(with: m.range).replacingOccurrences(of: " ", with: "")
            if Pruefziffern.istGueltigeCreditorReferenz(r) { return r }
        }
        return nil
    }

    /// Erster Adressblock (Name, Strasse Nr., PLZ Ort), der nicht die eigene Adresse ist. Ohne Strasse: nichts.
    static func zahler(_ text: String, eigenePlz: String) -> Adresse? {
        let zeilen = text.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        guard zeilen.count > 2 else { return nil }
        for i in 2..<zeilen.count {
            let z = zeilen[i] as NSString
            guard let po = plzOrt.firstMatch(in: zeilen[i], range: NSRange(location: 0, length: z.length)),
                  z.substring(with: po.range(at: 1)) != eigenePlz else { continue }
            let s = zeilen[i - 1] as NSString
            let name = zeilen[i - 2]
            if let sn = strasseNr.firstMatch(in: zeilen[i - 1], range: NSRange(location: 0, length: s.length)),
               name.range(of: "\\d{4}", options: .regularExpression) == nil {
                return Adresse(name: name, strasse: s.substring(with: sn.range(at: 1)).trimmingCharacters(in: .whitespaces),
                               hausnummer: s.substring(with: sn.range(at: 2)).replacingOccurrences(of: " ", with: ""),
                               plz: z.substring(with: po.range(at: 1)),
                               ort: z.substring(with: po.range(at: 2)).trimmingCharacters(in: .whitespaces))
            }
        }
        return nil
    }
}
