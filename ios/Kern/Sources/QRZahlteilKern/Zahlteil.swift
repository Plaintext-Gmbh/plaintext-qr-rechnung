/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import CoreGraphics
import CoreImage
import CoreText
import Foundation
import PDFKit

/// Zeichnet den Zahlteil (Empfangsschein + Zahlteil, 210 × 105 mm unten auf einer A4-Seite) nach SIX IG 2.3,
/// Kapitel 3, und hängt ihn als neue letzte Seite an. Das Original wird nicht verändert.
public enum Zahlteil {

    private static let mm: CGFloat = 72 / 25.4
    private static let a4 = CGSize(width: 210 * mm, height: 297 * mm)

    private struct Texte {
        let zahlteil, empfangsschein, konto, referenz, zusatz, zahlbarDurch, zahlbarDurchLeer, waehrung, betrag,
            annahmestelle: String
    }

    private static func texte(_ s: Sprache) -> Texte {
        switch s {
        case .DE: Texte(zahlteil: "Zahlteil", empfangsschein: "Empfangsschein", konto: "Konto / Zahlbar an",
                        referenz: "Referenz", zusatz: "Zusätzliche Informationen", zahlbarDurch: "Zahlbar durch",
                        zahlbarDurchLeer: "Zahlbar durch (Name/Adresse)", waehrung: "Währung", betrag: "Betrag",
                        annahmestelle: "Annahmestelle")
        case .FR: Texte(zahlteil: "Section paiement", empfangsschein: "Récépissé", konto: "Compte / Payable à",
                        referenz: "Référence", zusatz: "Informations supplémentaires", zahlbarDurch: "Payable par",
                        zahlbarDurchLeer: "Payable par (nom/adresse)", waehrung: "Monnaie", betrag: "Montant",
                        annahmestelle: "Point de dépôt")
        case .IT: Texte(zahlteil: "Sezione pagamento", empfangsschein: "Ricevuta", konto: "Conto / Pagabile a",
                        referenz: "Riferimento", zusatz: "Informazioni supplementari", zahlbarDurch: "Pagabile da",
                        zahlbarDurchLeer: "Pagabile da (nome/indirizzo)", waehrung: "Valuta", betrag: "Importo",
                        annahmestelle: "Punto di accettazione")
        case .EN: Texte(zahlteil: "Payment part", empfangsschein: "Receipt", konto: "Account / Payable to",
                        referenz: "Reference", zusatz: "Additional information", zahlbarDurch: "Payable by",
                        zahlbarDurchLeer: "Payable by (name/address)", waehrung: "Currency", betrag: "Amount",
                        annahmestelle: "Acceptance point")
        }
    }

    /// Hängt den Zahlteil der geprüften Rechnung als letzte Seite an das PDF an.
    public static func anhaengen(an original: Data, _ r: Rechnung) throws -> Data {
        guard let dok = PDFDocument(data: original), !dok.isLocked,
              let neu = PDFDocument(data: try seite(r)), let s = neu.page(at: 0) else { throw Leser.KeinDokument() }
        dok.insert(s, at: dok.pageCount)
        guard let ergebnis = dok.dataRepresentation() else { throw Leser.KeinDokument() }
        return ergebnis
    }

    /// Eine A4-Seite mit dem Zahlteil unten.
    public static func seite(_ r: Rechnung) throws -> Data {
        let ausgabe = NSMutableData()
        var box = CGRect(origin: .zero, size: a4)
        guard let ctx = CGContext(consumer: CGDataConsumer(data: ausgabe)!, mediaBox: &box, nil) else {
            throw Leser.KeinDokument()
        }
        ctx.beginPDFPage(nil)
        zeichnen(r, ctx)
        ctx.endPDFPage()
        ctx.closePDF()
        return ausgabe as Data
    }

    // MARK: Zeichnen (Koordinaten in mm ab oberer linker Ecke des Zahlteils)

    private static func zeichnen(_ r: Rechnung, _ ctx: CGContext) {
        let t = texte(r.sprache)
        let fett = { (pt: CGFloat) in CTFontCreateWithName("Helvetica-Bold" as CFString, pt, nil) }
        let normal = { (pt: CGFloat) in CTFontCreateWithName("Helvetica" as CFString, pt, nil) }

        // Trennlinien mit Schere
        ctx.setStrokeColor(CGColor(gray: 0, alpha: 1))
        ctx.setLineWidth(0.5)
        ctx.setLineDash(phase: 0, lengths: [3, 2])
        linie(ctx, von: (0, 0), bis: (210, 0))
        linie(ctx, von: (62, 0), bis: (62, 105))
        ctx.setLineDash(phase: 0, lengths: [])
        // Schere schwarz aus Zapf Dingbats, nicht als farbiges Emoji
        text(ctx, "✂", CTFontCreateWithName("ZapfDingbatsITC" as CFString, 10, nil), x: 5, y: -2.2, breite: 10)

        // Empfangsschein (x 5 … 57)
        text(ctx, t.empfangsschein, fett(11), x: 5, y: 5, breite: 52)
        var y: CGFloat = 12
        func block(_ titel: String, _ wert: String, x: CGFloat, breite: CGFloat, kopf: CGFloat, inhalt: CGFloat) {
            y += text(ctx, titel, fett(kopf), x: x, y: y, breite: breite)
            y += text(ctx, wert, normal(inhalt), x: x, y: y, breite: breite) + kopf * 0.35
        }
        let konto = gruppiert(r.konto, 4) + "\n" + adresse(r.empfaenger)
        block(t.konto, konto, x: 5, breite: 52, kopf: 6, inhalt: 8)
        if !r.referenz.isEmpty {
            block(t.referenz, referenzText(r), x: 5, breite: 52, kopf: 6, inhalt: 8)
        }
        if r.zahler.leer {
            y += text(ctx, t.zahlbarDurchLeer, fett(6), x: 5, y: y, breite: 52) + 0.8
            ecken(ctx, x: 5, y: y, b: 52, h: 20)
        } else {
            block(t.zahlbarDurch, adresse(r.zahler), x: 5, breite: 52, kopf: 6, inhalt: 8)
        }
        text(ctx, t.waehrung, fett(6), x: 5, y: 68, breite: 12)
        text(ctx, r.waehrung, normal(8), x: 5, y: 71, breite: 12)
        text(ctx, t.betrag, fett(6), x: 22, y: 68, breite: 35)
        if let b = r.betrag {
            text(ctx, betragAnzeige(b), normal(8), x: 22, y: 71, breite: 35)
        } else {
            ecken(ctx, x: 27, y: 71, b: 30, h: 10)
        }
        text(ctx, t.annahmestelle, fett(6), x: 5, y: 82, breite: 52, rechts: true)

        // Zahlteil (x 67 …)
        text(ctx, t.zahlteil, fett(11), x: 67, y: 5, breite: 51)
        qrCode(ctx, r.qrText, x: 67, y: 17)
        text(ctx, t.waehrung, fett(8), x: 67, y: 68, breite: 15)
        text(ctx, r.waehrung, normal(10), x: 67, y: 72, breite: 15)
        text(ctx, t.betrag, fett(8), x: 83, y: 68, breite: 35)
        if let b = r.betrag {
            text(ctx, betragAnzeige(b), normal(10), x: 83, y: 72, breite: 35)
        } else {
            ecken(ctx, x: 78, y: 72, b: 40, h: 15)
        }
        y = 5
        block(t.konto, konto, x: 118, breite: 87, kopf: 8, inhalt: 10)
        if !r.referenz.isEmpty {
            block(t.referenz, referenzText(r), x: 118, breite: 87, kopf: 8, inhalt: 10)
        }
        let zusatz = [r.mitteilung, r.rechnungsinfo].filter { !$0.isEmpty }.joined(separator: "\n")
        if !zusatz.isEmpty {
            block(t.zusatz, zusatz, x: 118, breite: 87, kopf: 8, inhalt: 10)
        }
        if r.zahler.leer {
            y += text(ctx, t.zahlbarDurchLeer, fett(8), x: 118, y: y, breite: 87) + 0.8
            ecken(ctx, x: 118, y: y, b: 65, h: 25)
        } else {
            block(t.zahlbarDurch, adresse(r.zahler), x: 118, breite: 87, kopf: 8, inhalt: 10)
        }
    }

    static func adresse(_ a: Adresse) -> String {
        let strasse = [a.strasse, a.hausnummer].filter { !$0.isEmpty }.joined(separator: " ")
        let ort = (a.land == "CH" || a.land == "LI" ? "" : a.land + " - ") + a.plz + " " + a.ort
        return [a.name, strasse, ort].filter { !$0.isEmpty }.joined(separator: "\n")
    }

    /// Gruppen zu `n` Zeichen; QR-Referenz von rechts in Fünfergruppen.
    static func gruppiert(_ s: String, _ n: Int, vonRechts: Bool = false) -> String {
        let z = Array(vonRechts ? String(s.reversed()) : s)
        let g = stride(from: 0, to: z.count, by: n).map { String(z[$0..<min($0 + n, z.count)]) }.joined(separator: " ")
        return vonRechts ? String(g.reversed()) : g
    }

    private static func referenzText(_ r: Rechnung) -> String {
        r.referenzTyp == "QRR" ? gruppiert(r.referenz, 5, vonRechts: true) : gruppiert(r.referenz, 4)
    }

    /// Betrag mit Leerzeichen als Tausendertrennzeichen: «1 234.50».
    static func betragAnzeige(_ b: Decimal) -> String {
        let s = Rechnung.betragText(b)
        let teile = s.split(separator: ".")
        return gruppiert(String(teile[0]), 3, vonRechts: true) + "." + teile[1]
    }

    private static func punkt(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
        CGPoint(x: x * mm, y: 105 * mm - y * mm)
    }

    private static func linie(_ ctx: CGContext, von a: (CGFloat, CGFloat), bis b: (CGFloat, CGFloat)) {
        ctx.move(to: punkt(a.0, a.1))
        ctx.addLine(to: punkt(b.0, b.1))
        ctx.strokePath()
    }

    /// Eckmarken eines leeren Feldes (SIX IG 2.3, 3.6.2), Linienstärke 0.75 pt, Schenkel 3 mm.
    private static func ecken(_ ctx: CGContext, x: CGFloat, y: CGFloat, b: CGFloat, h: CGFloat) {
        ctx.setLineWidth(0.75)
        for (ex, ey, dx, dy) in [(x, y, 1.0, 1.0), (x + b, y, -1.0, 1.0), (x, y + h, 1.0, -1.0), (x + b, y + h, -1.0, -1.0)] {
            ctx.move(to: punkt(ex + 3 * dx, ey))
            ctx.addLine(to: punkt(ex, ey))
            ctx.addLine(to: punkt(ex, ey + 3 * dy))
            ctx.strokePath()
        }
    }

    /// Text mit Umbruch; liefert die verbrauchte Höhe in mm.
    @discardableResult
    private static func text(_ ctx: CGContext, _ s: String, _ schrift: CTFont, x: CGFloat, y: CGFloat, breite: CGFloat,
                             rechts: Bool = false, mitte: Bool = false) -> CGFloat {
        var ausrichtung: CTTextAlignment = rechts ? .right : (mitte ? .center : .left)
        let absatz = withUnsafeBytes(of: &ausrichtung) { p in
            [CTParagraphStyleSetting(spec: .alignment, valueSize: MemoryLayout<CTTextAlignment>.size, value: p.baseAddress!)]
                .withUnsafeBufferPointer { CTParagraphStyleCreate($0.baseAddress, 1) }
        }
        let attr = NSAttributedString(string: s, attributes: [
            NSAttributedString.Key(kCTFontAttributeName as String): schrift,
            NSAttributedString.Key(kCTForegroundColorAttributeName as String): CGColor(gray: 0, alpha: 1),
            NSAttributedString.Key(kCTParagraphStyleAttributeName as String): absatz])
        let setter = CTFramesetterCreateWithAttributedString(attr)
        let groesse = CTFramesetterSuggestFrameSizeWithConstraints(setter, CFRange(), nil,
                                                                   CGSize(width: breite * mm, height: .greatestFiniteMagnitude), nil)
        let h = ceil(groesse.height)
        let oben = punkt(x, y)
        let pfad = CGPath(rect: CGRect(x: oben.x, y: oben.y - h, width: breite * mm, height: h), transform: nil)
        CTFrameDraw(CTFramesetterCreateFrame(setter, CFRange(), pfad, nil), ctx)
        return h / mm
    }

    /// Swiss QR Code: Fehlerkorrektur M, 46 × 46 mm ohne Ruhezone, Schweizerkreuz 7 × 7 mm in der Mitte. Als Vektor.
    private static func qrCode(_ ctx: CGContext, _ inhalt: String, x: CGFloat, y: CGFloat) {
        guard let module = QRModule.berechnen(inhalt) else { return }
        let n = module.count
        let m = 46 / CGFloat(n)
        ctx.setFillColor(CGColor(gray: 0, alpha: 1))
        for (zeile, reihe) in module.enumerated() {
            for (spalte, dunkel) in reihe.enumerated() where dunkel {
                let p = punkt(x + CGFloat(spalte) * m, y + CGFloat(zeile + 1) * m)
                ctx.fill(CGRect(x: p.x, y: p.y, width: m * mm + 0.01, height: m * mm + 0.01))
            }
        }
        // Schweizerkreuz: weisser Rand 0.5 mm, schwarzes Quadrat 6 mm, weisses Kreuz (Arme 1/5, Länge 3/5 … nach SIX-Vorlage)
        let mitteX = x + 23, mitteY = y + 23
        func quadrat(_ seite: CGFloat, _ grau: CGFloat) {
            ctx.setFillColor(CGColor(gray: grau, alpha: 1))
            let p = punkt(mitteX - seite / 2, mitteY + seite / 2)
            ctx.fill(CGRect(x: p.x, y: p.y, width: seite * mm, height: seite * mm))
        }
        quadrat(7, 1)
        quadrat(6, 0)
        ctx.setFillColor(CGColor(gray: 1, alpha: 1))
        let arm: CGFloat = 1.17, laenge: CGFloat = 3.89
        for (b, h) in [(arm, laenge), (laenge, arm)] {
            let p = punkt(mitteX - b / 2, mitteY + h / 2)
            ctx.fill(CGRect(x: p.x, y: p.y, width: b * mm, height: h * mm))
        }
    }
}

/// Module des QR-Codes über CoreImage (CIQRCodeGenerator), ohne Ruhezone.
enum QRModule {
    static func berechnen(_ inhalt: String) -> [[Bool]]? {
        guard let filter = CIFilter(name: "CIQRCodeGenerator") else { return nil }
        filter.setValue(Data(inhalt.utf8), forKey: "inputMessage")
        filter.setValue("M", forKey: "inputCorrectionLevel")
        guard let bild = filter.outputImage,
              let cg = CIContext(options: [.useSoftwareRenderer: true]).createCGImage(bild, from: bild.extent) else { return nil }
        let b = cg.width, h = cg.height
        var pixel = [UInt8](repeating: 255, count: b * h)
        guard let ctx = CGContext(data: &pixel, width: b, height: h, bitsPerComponent: 8, bytesPerRow: b,
                                  space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue) else { return nil }
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: b, height: h))
        // Zeile 0 im Speicher ist die oberste Bildzeile; Ruhezone (helle Ränder) abschneiden
        let raster = (0..<h).map { zeile in (0..<b).map { pixel[zeile * b + $0] < 128 } }
        let zeilen = raster.indices.filter { raster[$0].contains(true) }
        let spalten = (0..<b).filter { s in raster.contains { $0[s] } }
        guard let z0 = zeilen.first, let z1 = zeilen.last, let s0 = spalten.first, let s1 = spalten.last else { return nil }
        return (z0...z1).map { Array(raster[$0][s0...s1]) }
    }
}
