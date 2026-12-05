/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import Foundation

/// Strukturierte Adresse (Adresstyp «S», seit SIX IG 2.3 die einzige zulässige Form).
public struct Adresse: Equatable, Sendable {
    public var name = "", strasse = "", hausnummer = "", plz = "", ort = "", land = "CH"

    public init(name: String = "", strasse: String = "", hausnummer: String = "", plz: String = "", ort: String = "",
                land: String = "CH") {
        (self.name, self.strasse, self.hausnummer, self.plz, self.ort, self.land) = (name, strasse, hausnummer, plz, ort, land)
    }

    var leer: Bool { name.isEmpty && strasse.isEmpty && hausnummer.isEmpty && plz.isEmpty && ort.isEmpty }
}

public enum Sprache: String, CaseIterable, Sendable {
    case DE, FR, IT, EN
}

/// Referenzart wie im Formular der Desktop-Version («automatisch» = je nach Konto).
public enum Referenzart: String, CaseIterable, Sendable {
    case automatisch, QRR, SCOR, NON
}

/// Die Angaben des Zahlteils. Feldschlüssel der Fehlermeldungen: `konto`, `betrag`, `waehrung`, `referenz`,
/// `mitteilung`, `rechnungsinfo`, `empfaenger.<feld>`, `zahler.<feld>`.
public struct Rechnung: Equatable, Sendable {
    public var konto = ""
    public var empfaenger = Adresse()
    public var betrag: Decimal?
    public var waehrung = "CHF"
    public var zahler = Adresse()
    public var referenzart = Referenzart.automatisch
    public var referenz = ""
    public var mitteilung = ""
    public var rechnungsinfo = ""
    public var sprache = Sprache.DE

    public init() {}

    /// Die Angaben ergeben keine gültige QR-Rechnung; je Feld eine Meldung.
    public struct Ungueltig: Error, Equatable {
        public let felder: [String: String]
        public init(felder: [String: String]) { self.felder = felder }
    }

    /// Typ der Referenz, wie er in den QR-Code geht.
    public var referenzTyp: String {
        if Pruefziffern.istQRIBAN(konto) { return "QRR" }
        return referenz.isEmpty ? "NON" : "SCOR"
    }

    /// Setzt die Referenz wie die Desktop-Version: eine eingegebene unverändert; leer bei QR-IBAN (oder QRR) eine
    /// neue QR-Referenz aus der Rechnungsnummer, sonst aus einem Zeitstempel; bei SCOR eine Creditor Reference.
    public mutating func referenzSetzen(rechnungsNummer: String?, jetzt: Date = Date()) {
        let eingabe = referenz.replacingOccurrences(of: " ", with: "")
        var basis = (rechnungsNummer ?? "").filter(\.isASCIIDigit)
        if basis.isEmpty || basis.count > 20 {
            let f = DateFormatter()
            f.locale = Locale(identifier: "en_US_POSIX")
            f.dateFormat = "yyMMddHHmmssSSS"
            basis = f.string(from: jetzt)
        }
        if !eingabe.isEmpty {
            referenz = eingabe
        } else if referenzart == .QRR || Pruefziffern.istQRIBAN(konto) {
            referenz = Pruefziffern.qrReferenz(aus: basis)
        } else if referenzart == .SCOR {
            referenz = Pruefziffern.creditorReferenz(aus: basis)
        } else {
            referenz = ""
        }
    }

    /// Bereinigt (Leerzeichen, unzulässige Zeichen) und prüft nach SIX; liefert die bereinigte Rechnung.
    public func geprueft() throws -> Rechnung {
        var r = self
        r.konto = Pruefziffern.normal(konto)
        r.empfaenger = Self.bereinigt(empfaenger)
        r.zahler = Self.bereinigt(zahler)
        r.waehrung = waehrung.uppercased()
        r.referenz = Pruefziffern.normal(referenz)
        r.mitteilung = Self.bereinigt(mitteilung)
        r.rechnungsinfo = Self.bereinigt(rechnungsinfo)
        var f: [String: String] = [:]
        func fehler(_ feld: String, _ grund: String) {
            f[feld] = f[feld].map { $0 + ", " + grund } ?? grund
        }
        if r.konto.isEmpty {
            fehler("konto", "fehlt")
        } else if !Pruefziffern.istGueltigeIBAN(r.konto) {
            fehler("konto", "IBAN ungültig (Prüfziffer oder Länge)")
        } else if !(r.konto.hasPrefix("CH") || r.konto.hasPrefix("LI")) {
            fehler("konto", "nur IBAN aus der Schweiz oder Liechtenstein")
        }
        if r.waehrung != "CHF" && r.waehrung != "EUR" {
            fehler("waehrung", "nur CHF oder EUR")
        }
        if let b = r.betrag, b < Decimal(string: "0.01")! || b > Decimal(string: "999999999.99")! {
            fehler("betrag", "Betrag muss zwischen 0.01 und 999'999'999.99 liegen")
        }
        Self.pruefen(r.empfaenger, "empfaenger", fehler)
        if !r.zahler.leer {
            Self.pruefen(r.zahler, "zahler", fehler)
        }
        let qrIban = Pruefziffern.istQRIBAN(r.konto)
        if qrIban {
            if r.referenz.isEmpty {
                fehler("referenz", "eine QR-IBAN verlangt eine QR-Referenz")
            } else if r.referenz.hasPrefix("RF") {
                fehler("referenz", "mit QR-IBAN ist nur eine QR-Referenz zulässig")
            } else if !Pruefziffern.istGueltigeQRReferenz(r.referenz) {
                fehler("referenz", "Referenz ungültig (Prüfziffer)")
            }
        } else if !r.referenz.isEmpty {
            if r.referenz.hasPrefix("RF") {
                if !Pruefziffern.istGueltigeCreditorReferenz(r.referenz) {
                    fehler("referenz", "Referenz ungültig (Prüfziffer)")
                }
            } else if r.referenz.allSatisfy(\.isASCIIDigit) {
                fehler("referenz", "eine QR-Referenz verlangt eine QR-IBAN")
            } else {
                fehler("referenz", "Referenz ungültig (Prüfziffer)")
            }
        }
        if !r.rechnungsinfo.isEmpty && !r.rechnungsinfo.hasPrefix("//") {
            fehler("rechnungsinfo", "Rechnungsinformationen müssen mit // beginnen")
        }
        if r.mitteilung.count + r.rechnungsinfo.count > 140 {
            fehler("mitteilung", "Mitteilung und Rechnungsinformationen zusammen höchstens 140 Zeichen")
        }
        if f.isEmpty && r.qrText.count > 997 {
            fehler("mitteilung", "zu viele Zeichen für den QR-Code")
        }
        if !f.isEmpty {
            throw Ungueltig(felder: f)
        }
        return r
    }

    private static func pruefen(_ a: Adresse, _ wer: String, _ fehler: (String, String) -> Void) {
        for (feld, wert) in [("name", a.name), ("plz", a.plz), ("ort", a.ort), ("land", a.land)] where wert.isEmpty {
            fehler("\(wer).\(feld)", "fehlt")
        }
        if !a.land.isEmpty && a.land.range(of: "^[A-Z]{2}$", options: .regularExpression) == nil {
            fehler("\(wer).land", "Ländercode mit zwei Buchstaben, z.B. CH")
        }
        for (feld, wert, max) in [("name", a.name, 70), ("strasse", a.strasse, 70), ("hausnummer", a.hausnummer, 16),
                                  ("plz", a.plz, 16), ("ort", a.ort, 35)] where wert.count > max {
            fehler("\(wer).\(feld)", "zu lang")
        }
    }

    private static func bereinigt(_ a: Adresse) -> Adresse {
        Adresse(name: bereinigt(a.name), strasse: bereinigt(a.strasse), hausnummer: bereinigt(a.hausnummer),
                plz: bereinigt(a.plz), ort: bereinigt(a.ort), land: bereinigt(a.land).uppercased())
    }

    /// Zeichensatz der SIX IG 2.3 (Basic Latin, Latin-1, Latin Extended-A, Ș ș Ț ț, €); anderes wird «.»,
    /// Zeilenumbrüche und mehrfache Leerzeichen werden ein Leerzeichen.
    static func bereinigt(_ s: String) -> String {
        let erlaubt = s.unicodeScalars.map { u -> String in
            switch u.value {
            case 0x20...0x7E, 0xA0...0x17F, 0x218...0x21B, 0x20AC: return String(u)
            case 0x09, 0x0A, 0x0D: return " "
            default: return "."
            }
        }.joined()
        return erlaubt.split(separator: " ", omittingEmptySubsequences: true).joined(separator: " ")
    }

    /// Betrag im QR-Code: «1234.50», ohne Tausendertrennzeichen.
    public static func betragText(_ b: Decimal) -> String {
        let f = NumberFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.minimumFractionDigits = 2
        f.maximumFractionDigits = 2
        f.usesGroupingSeparator = false
        return f.string(from: b as NSDecimalNumber)!
    }

    /// Inhalt des Swiss QR Code (SIX IG 2.3, Kapitel 4), Zeilen getrennt mit LF. Erst nach `geprueft()` verwenden.
    public var qrText: String {
        func adresse(_ a: Adresse) -> [String] {
            a.leer ? ["", "", "", "", "", "", ""] : ["S", a.name, a.strasse, a.hausnummer, a.plz, a.ort, a.land]
        }
        var z = ["SPC", "0200", "1", konto] + adresse(empfaenger) + Array(repeating: "", count: 7)
        z += [betrag.map(Self.betragText) ?? "", waehrung] + adresse(zahler)
        z += [referenzTyp, referenz, mitteilung, "EPD"]
        if !rechnungsinfo.isEmpty {
            z.append(rechnungsinfo)
        }
        return z.joined(separator: "\n")
    }
}
