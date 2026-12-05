/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import Foundation

/// Sucht im Text einer Rechnung den wahrscheinlichsten Rechnungsbetrag; Portierung von `AmountExtractor.java`
/// der Desktop-Version (gleiche Muster, Stichwörter und Punkte).
public enum Betrag {

    /// Ein Kandidat, sortiert nach Wahrscheinlichkeit (bester zuerst).
    public struct Kandidat: Equatable, Sendable {
        public let betrag: Decimal, waehrung: String, punkte: Int, zeile: String
    }

    public struct Ergebnis: Sendable {
        public let kandidaten: [Kandidat], dokumentWaehrung: String, hatText: Bool
        public var bester: Kandidat? { kandidaten.first }
    }

    private static func muster(_ s: String, _ o: NSRegularExpression.Options = []) -> NSRegularExpression {
        try! NSRegularExpression(pattern: s, options: o)
    }

    // Tausender: ' ’ Leerzeichen, geschütztes Leerzeichen, Punkt oder Komma; Dezimalteil 2 Stellen oder .– / .-
    nonisolated(unsafe) private static let betrag = muster(
        "(?<![\\d.,'’])(\\d{1,3}(?:['’\\u00a0\\u202f.,]\\d{3})+|\\d+)([.,])(\\d{2}|[-–—]{1,2})(?![\\d.,]*\\d)(?!\\s*(?:%|[Uu]hr\\b|h\\b))")
    // Ganzzahl nur direkt bei einer Währung: "CHF 120" / "120 CHF"
    nonisolated(unsafe) private static let ganzzahlMitWaehrung = muster(
        "(?:(?:CHF|SFr\\.?|Fr\\.|EUR|€)\\s?(\\d{1,3}(?:['’]\\d{3})+|\\d+)(?![\\d.,]))|(?:(?<![\\d.,'’])(\\d{1,3}(?:['’]\\d{3})+|\\d+)\\s?(?:CHF|Fr\\.|EUR|€)(?![A-Za-z]))")
    nonisolated(unsafe) private static let chf = muster("\\bCHF\\b|\\bSFr\\.?|\\bFr\\.(?=\\s?\\d)", .caseInsensitive)
    nonisolated(unsafe) private static let eur = muster("\\bEUR\\b|€")

    private static let stark = [
        "rechnungsbetrag", "zu bezahlen", "zu zahlen", "zahlbetrag", "zahlbar", "gesamtbetrag", "endbetrag",
        "totalbetrag", "rechnungstotal", "gesamttotal", "total", "amount due", "total due", "à payer", "montant dû",
        "fälliger betrag", "offener betrag", "gesamtsumme", "endsumme"]
    private static let schwach = ["betrag", "summe", "amount", "montant"]
    private static let negativ = [
        "zwischensumme", "zwischentotal", "subtotal", "sub-total", "mwst", "mehrwertsteuer", "ust.", "ust ",
        "tva", "vat", "rabatt", "skonto", "anzahlung", "bereits bezahlt", "akonto", "exkl", "netto", "steuer",
        "porto", "versand", "einzelpreis", "stückpreis", "à-conto"]

    public static func ausText(_ text: String) -> Ergebnis {
        let dokWaehrung = dokumentWaehrung(text)
        let zeilen = text.replacingOccurrences(of: "\r\n", with: "\n").components(separatedBy: .newlines)
        var beste: [Decimal: Kandidat] = [:]
        var reihenfolge: [Decimal] = []
        var gesehen: [Decimal: Int] = [:]
        for (i, zeile) in zeilen.enumerated() {
            let klein = zeile.lowercased()
            let vorher = i > 0 ? zeilen[i - 1].lowercased() : ""
            for b in betraegeIn(zeile) where b > 0 {
                var punkte = stichwortPunkte(klein) * 2 + stichwortPunkte(vorher) / 2
                let zw = zeilenWaehrung(zeile)
                if zw != nil {
                    punkte += 2
                }
                punkte += Int((3.0 * Double(i) / Double(max(1, zeilen.count))).rounded()) // Totale stehen meist unten
                gesehen[b, default: 0] += 1
                let k = Kandidat(betrag: b, waehrung: zw ?? dokWaehrung, punkte: punkte,
                                 zeile: zeile.trimmingCharacters(in: .whitespaces))
                if let alt = beste[b] {
                    if k.punkte >= alt.punkte { beste[b] = k }
                } else {
                    beste[b] = k
                    reihenfolge.append(b)
                }
            }
        }
        var liste = reihenfolge.map { b -> Kandidat in
            let c = beste[b]!
            let wiederholt = min(3, gesehen[b]! - 1) // derselbe Betrag mehrfach = eher das Total
            return Kandidat(betrag: c.betrag, waehrung: c.waehrung, punkte: c.punkte + wiederholt, zeile: c.zeile)
        }
        liste.sort { $0.punkte != $1.punkte ? $0.punkte > $1.punkte : $0.betrag > $1.betrag }
        return Ergebnis(kandidaten: liste, dokumentWaehrung: dokWaehrung,
                        hatText: !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
    }

    private static func stichwortPunkte(_ klein: String) -> Int {
        if negativ.contains(where: klein.contains) && !klein.contains("inkl") { return -8 }
        if stark.contains(where: klein.contains) { return 10 }
        if schwach.contains(where: klein.contains) { return 4 }
        return 0
    }

    static func betraegeIn(_ zeile: String) -> [Decimal] {
        let ns = zeile as NSString
        let alles = NSRange(location: 0, length: ns.length)
        var ergebnis: [Decimal] = []
        for m in betrag.matches(in: zeile, range: alles) {
            let ganz = ns.substring(with: m.range(at: 1)).filter(\.isASCIIDigit)
            let dez = ns.substring(with: m.range(at: 3))
            ergebnis.append(Decimal(string: ganz + "." + (dez.allSatisfy(\.isASCIIDigit) ? dez : "00"))!)
        }
        if ergebnis.isEmpty {
            for m in ganzzahlMitWaehrung.matches(in: zeile, range: alles) {
                let r = m.range(at: 1).location != NSNotFound ? m.range(at: 1) : m.range(at: 2)
                ergebnis.append(Decimal(string: ns.substring(with: r).filter(\.isASCIIDigit))!)
            }
        }
        return ergebnis
    }

    /// Liest einen eingegebenen Betrag ("1'234.50", "1234,5", "120.–"); leer = ohne Betrag (`nil`).
    public static func ausEingabe(_ s: String) throws -> Decimal? {
        let t0 = s.trimmingCharacters(in: .whitespaces)
        if t0.isEmpty { return nil }
        let t = t0.replacingOccurrences(of: "(?i)CHF|EUR|Fr\\.|€", with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespaces)
            .replacingOccurrences(of: "[-–—]+$", with: "00", options: .regularExpression)
        let gefunden = betraegeIn(t)
        if gefunden.count == 1 { return gefunden[0] }
        if t.range(of: "^\\d+$", options: .regularExpression) != nil { return Decimal(string: t) }
        if t.range(of: "^\\d+[.,]\\d$", options: .regularExpression) != nil {
            return Decimal(string: t.replacingOccurrences(of: ",", with: "."))
        }
        throw NSError(domain: "QRZahlteil", code: 1, userInfo: [NSLocalizedDescriptionKey: "Betrag nicht lesbar: \(s)"])
    }

    private static func zeilenWaehrung(_ zeile: String) -> String? {
        let r = NSRange(location: 0, length: (zeile as NSString).length)
        if eur.firstMatch(in: zeile, range: r) != nil { return "EUR" }
        return chf.firstMatch(in: zeile, range: r) != nil ? "CHF" : nil
    }

    private static func dokumentWaehrung(_ text: String) -> String {
        let r = NSRange(location: 0, length: (text as NSString).length)
        return eur.numberOfMatches(in: text, range: r) > chf.numberOfMatches(in: text, range: r) ? "EUR" : "CHF"
    }
}
