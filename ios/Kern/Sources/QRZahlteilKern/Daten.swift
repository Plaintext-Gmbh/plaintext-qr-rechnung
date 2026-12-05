/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import Foundation

/// Zahlungsempfänger: der Rechnungssteller selbst, einmal eingetragen und lokal gemerkt.
public struct Empfaenger: Equatable, Sendable {
    public var adresse: Adresse
    public var iban: String

    public init(adresse: Adresse = Adresse(), iban: String = "") {
        self.adresse = adresse
        self.iban = iban
    }

    var felder: [String: String] {
        ["name": adresse.name, "strasse": adresse.strasse, "hausnummer": adresse.hausnummer, "plz": adresse.plz,
         "ort": adresse.ort, "land": adresse.land, "iban": iban]
    }

    /// Prüft wie die Desktop-Version (`Empfaenger.ausMap`): Pflichtfelder, Ländercode, IBAN-Prüfziffer.
    public static func ausMap(_ e: [String: Any]) throws -> Empfaenger {
        func f(_ k: String) -> String { (e[k] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "" }
        let land = f("land").isEmpty ? "CH" : f("land").uppercased()
        let neu = Empfaenger(adresse: Adresse(name: f("name"), strasse: f("strasse"), hausnummer: f("hausnummer"),
                                              plz: f("plz"), ort: f("ort"), land: land),
                             iban: Pruefziffern.normal(f("iban")))
        var fehler: [String] = []
        for k in ["name", "plz", "ort"] where neu.felder[k]!.isEmpty {
            fehler.append("«\(k)» fehlt")
        }
        if land.range(of: "^[A-Z]{2}$", options: .regularExpression) == nil {
            fehler.append("Land «\(land)» ist kein zweistelliger Ländercode")
        }
        if !Pruefziffern.istGueltigeIBAN(neu.iban) {
            fehler.append("IBAN «\(neu.iban)» ist ungültig (Prüfziffer oder Länge)")
        }
        if !fehler.isEmpty {
            throw DatenFehler("Import abgebrochen: " + fehler.joined(separator: ", ") + ".")
        }
        return neu
    }
}

public struct DatenFehler: LocalizedError, Equatable {
    public let errorDescription: String?
    init(_ s: String) { errorDescription = s }
}

/// Gemerkte Korrekturen je «gleicher Rechnung» (Karte 2717), Format wie `korrekturen.json` der Desktop-Version.
public struct Korrekturen: Equatable, Sendable {

    /// Nur Felder, die bei derselben Gegenpartei gleich bleiben; Betrag, Referenz und Mitteilung ändern je Rechnung.
    public static let felder = ["zahler.name", "zahler.strasse", "zahler.hausnummer", "zahler.plz", "zahler.ort",
                                "zahler.land", "waehrung", "referenzart", "rechnungsinfo", "sprache"]

    public private(set) var je: [String: [String: String]] = [:]

    public init() {}

    /// Schlüssel: auf der Rechnung erkannte IBAN und erkannter Zahlungspflichtiger; `nil`, wenn beides fehlt.
    public static func schluessel(iban: String?, zahlerName: String?) -> String? {
        let i = Pruefziffern.normal(iban ?? "")
        let z = (zahlerName ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression).lowercased()
        return i.isEmpty && z.isEmpty ? nil : i + "|" + z
    }

    public func fuer(_ schluessel: String?) -> [String: String] {
        schluessel.flatMap { je[$0] } ?? [:]
    }

    /// Merkt Felder, deren Endwert vom Erkannten abweicht; ein wieder gleiches Feld wird vergessen.
    public mutating func merken(_ schluessel: String?, erkannt: [String: String], endwert: [String: String]) {
        guard let schluessel else { return }
        var m = fuer(schluessel)
        for f in Self.felder {
            let w = endwert[f] ?? ""
            if w == (erkannt[f] ?? "") {
                m[f] = nil
            } else {
                m[f] = w
            }
        }
        je[schluessel] = m.isEmpty ? nil : m
    }

    public var anzahl: Int { je.count }

    static func ausMap(_ o: Any?) throws -> Korrekturen {
        var k = Korrekturen()
        guard let o, !(o is NSNull) else { return k }
        guard let alle = o as? [String: Any] else { throw DatenFehler("«korrekturen» ist kein Objekt.") }
        for (schluessel, wert) in alle {
            guard let felder = wert as? [String: Any] else { throw DatenFehler("Korrektur «\(schluessel)» ist kein Objekt.") }
            var m: [String: String] = [:]
            for (f, w) in felder {
                guard Self.felder.contains(f), let w = w as? String else {
                    throw DatenFehler("Korrektur «\(schluessel)»: unbekanntes Feld «\(f)».")
                }
                m[f] = w
            }
            if !m.isEmpty { k.je[schluessel] = m }
        }
        return k
    }
}

/// Export/Import: Zahlungsempfänger und gemerkte Korrekturen in einer lesbaren JSON-Datei, gleiches Format wie
/// «Datei → Daten exportieren» der Desktop-Version (`format` = `qr-zahlteil-daten`, `version` 2). Die App legt
/// ihre eigenen Daten im selben Format ab.
public struct Daten: Equatable, Sendable {
    public static let format = "qr-zahlteil-daten"

    public var empfaenger: Empfaenger
    public var korrekturen: Korrekturen

    public init(empfaenger: Empfaenger = Empfaenger(), korrekturen: Korrekturen = Korrekturen()) {
        self.empfaenger = empfaenger
        self.korrekturen = korrekturen
    }

    public func alsJson() -> Data {
        let m: [String: Any] = ["format": Self.format, "version": 2, "empfaenger": empfaenger.felder,
                                "korrekturen": korrekturen.je]
        return try! JSONSerialization.data(withJSONObject: m, options: [.prettyPrinted, .sortedKeys, .withoutEscapingSlashes])
    }

    /// Liest einen Export (Version 1 ohne Korrekturen oder 2) und prüft ihn wie das Formular.
    public static func ausJson(_ daten: Data) throws -> Daten {
        guard let m = (try? JSONSerialization.jsonObject(with: daten)) as? [String: Any],
              m["format"] as? String == format, let e = m["empfaenger"] as? [String: Any] else {
            throw DatenFehler("Die Datei ist kein Export von QR-Zahlteil.")
        }
        return Daten(empfaenger: try Empfaenger.ausMap(e), korrekturen: try Korrekturen.ausMap(m["korrekturen"]))
    }
}
