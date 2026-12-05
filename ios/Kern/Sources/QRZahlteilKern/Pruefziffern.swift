/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import Foundation

/// Prüfziffern nach SIX Implementation Guidelines QR-Rechnung: IBAN (ISO 13616), QR-Referenz (Modulo 10 rekursiv),
/// Creditor Reference (ISO 11649). Entspricht `net.codecrete.qrbill.generator.Payments` der Desktop-Version.
public enum Pruefziffern {

    /// IBAN ohne Leerzeichen, gross geschrieben.
    public static func normal(_ s: String) -> String {
        s.replacingOccurrences(of: " ", with: "").uppercased()
    }

    public static func istGueltigeIBAN(_ eingabe: String) -> Bool {
        let iban = normal(eingabe)
        guard iban.range(of: "^[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}$", options: .regularExpression) != nil else {
            return false
        }
        if iban.hasPrefix("CH") || iban.hasPrefix("LI"), iban.count != 21 {
            return false
        }
        return modulo97(String(iban.dropFirst(4)) + iban.prefix(4)) == 1
    }

    /// QR-IBAN: Institutsidentifikation (Stellen 5–9) 30000–31999.
    public static func istQRIBAN(_ eingabe: String) -> Bool {
        let iban = normal(eingabe)
        guard iban.count >= 9, let iid = Int(iban.dropFirst(4).prefix(5)) else { return false }
        return (30000...31999).contains(iid)
    }

    public static func istGueltigeQRReferenz(_ eingabe: String) -> Bool {
        let ref = eingabe.replacingOccurrences(of: " ", with: "")
        guard ref.count == 27, ref.allSatisfy(\.isASCIIDigit) else { return false }
        return modulo10(ref.prefix(26)) == ref.last!.wholeNumberValue!
    }

    public static func istGueltigeCreditorReferenz(_ eingabe: String) -> Bool {
        let ref = normal(eingabe)
        guard ref.range(of: "^RF[0-9]{2}[A-Z0-9]{1,21}$", options: .regularExpression) != nil else { return false }
        return modulo97(String(ref.dropFirst(4)) + ref.prefix(4)) == 1
    }

    /// QR-Referenz aus bis zu 26 Ziffern (vorne mit Nullen aufgefüllt) plus Prüfziffer.
    public static func qrReferenz(aus basis: String) -> String {
        let ziffern = String(repeating: "0", count: max(0, 26 - basis.count)) + basis
        return ziffern + String(modulo10(ziffern.suffix(26)))
    }

    /// Creditor Reference «RF» + Prüfziffern + Basis (alphanumerisch, höchstens 21 Zeichen).
    public static func creditorReferenz(aus basis: String) -> String {
        let b = normal(basis)
        let pruef = 98 - modulo97(b + "RF00")
        return "RF" + (pruef < 10 ? "0" : "") + String(pruef) + b
    }

    static func modulo10<S: StringProtocol>(_ ziffern: S) -> Int {
        let tabelle = [0, 9, 4, 6, 8, 2, 7, 1, 3, 5]
        var uebertrag = 0
        for z in ziffern {
            uebertrag = tabelle[(uebertrag + (z.wholeNumberValue ?? 0)) % 10]
        }
        return (10 - uebertrag) % 10
    }

    /// Rest modulo 97, Buchstaben als Zahlen (A = 10 … Z = 35).
    static func modulo97(_ s: String) -> Int {
        var rest = 0
        for c in s {
            guard let wert = c.isASCIIDigit ? c.wholeNumberValue : (c.asciiValue.map { Int($0) - 55 }) else { return -1 }
            rest = (wert >= 10 ? rest * 100 : rest * 10) + wert
            rest %= 97
        }
        return rest
    }
}

extension Character {
    var isASCIIDigit: Bool { isASCII && isNumber }
}
