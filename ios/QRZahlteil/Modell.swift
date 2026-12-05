/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import Foundation
import Observation
import QRZahlteilKern

/// Zustand der App: gemerkte Daten (Empfänger, Korrekturen) und die Rechnung in Arbeit. Alles bleibt auf dem Gerät.
@MainActor @Observable
final class Modell {

    /// Gemerkte Daten im Exportformat der Desktop-Version, im Ordner «Application Support» der App.
    private static let ablage = URL.applicationSupportDirectory.appending(path: "qr-zahlteil-daten.json")

    var daten = Daten()
    var empfaengerFehlt: Bool { daten.empfaenger.iban.isEmpty }

    // Rechnung in Arbeit
    var original: Data?
    var dateiname = "Rechnung"
    var rechnung = Rechnung()
    var betragText = ""
    var betragHerkunft = ""
    var kandidaten: [Decimal] = []
    var texterkennung = false
    var rechnungsNummer: String?
    var fehler: [String: String] = [:]
    var meldung = ""
    var arbeitet = false
    var ergebnis: URL?
    private var erkannt: [String: String] = [:]
    private var schluessel: String?

    var gemerkteKorrekturen: [String: String] { daten.korrekturen.fuer(schluessel) }

    init() {
        if let d = try? Data(contentsOf: Self.ablage), let gelesen = try? Daten.ausJson(d) {
            daten = gelesen
        }
    }

    func speichern() throws {
        try FileManager.default.createDirectory(at: Self.ablage.deletingLastPathComponent(), withIntermediateDirectories: true)
        try daten.alsJson().write(to: Self.ablage, options: [.atomic, .completeFileProtection])
    }

    // MARK: Rechnung lesen

    /// Liest eine Datei (PDF oder Bild) im Hintergrund und füllt das Formular vor.
    func laden(_ inhalt: Data, name: String) async {
        arbeitet = true
        meldung = ""
        defer { arbeitet = false }
        let plz = daten.empfaenger.adresse.plz
        let ergebnis = await Task.detached(priority: .userInitiated) { () -> Result<(Data, Leser.Angaben?), Error> in
            do {
                let pdf = try Leser.alsPdf(inhalt)
                do {
                    return .success((pdf, try Leser.lies(pdf: pdf, eigenePlz: plz)))
                } catch is Leser.KeinText {
                    return .success((pdf, nil))
                }
            } catch {
                return .failure(error)
            }
        }.value
        switch ergebnis {
        case .success(let (pdf, angaben)):
            original = pdf
            dateiname = name
            uebernehmen(angaben)
        case .failure(let e):
            meldung = e.localizedDescription
        }
    }

    private func uebernehmen(_ a: Leser.Angaben?) {
        var r = Rechnung()
        r.empfaenger = daten.empfaenger.adresse
        r.konto = daten.empfaenger.iban.isEmpty ? (a?.iban ?? "") : daten.empfaenger.iban
        ergebnis = nil
        fehler = [:]
        kandidaten = a?.kandidaten.map(\.betrag) ?? []
        texterkennung = a?.texterkennung ?? false
        let quelle = texterkennung ? " (per Texterkennung, bitte genau prüfen)" : ""
        if let a, let b = a.betrag {
            betragText = Rechnung.betragText(b)
            betragHerkunft = "gefunden in: «\(a.betragZeile ?? "")»" + quelle
        } else {
            betragText = ""
            betragHerkunft = a == nil
                ? "In der Datei wurde kein Text gefunden. Bitte die Felder von Hand ausfüllen."
                : "Kein Rechnungstotal sicher erkannt – bitte Betrag eintragen oder auswählen." + quelle
        }
        r.waehrung = a?.waehrung ?? "CHF"
        if let z = a?.zahler {
            r.zahler = z
        }
        rechnungsNummer = a?.rechnungsNummer
        if let n = rechnungsNummer {
            r.mitteilung = "Rechnung " + n
        }
        r.referenz = a?.referenz ?? ""
        rechnung = r
        schluessel = Korrekturen.schluessel(iban: a?.iban, zahlerName: a?.zahler?.name)
        erkannt = festeFelder()
    }

    /// Werte der Felder, die als Korrektur gemerkt werden (Schlüssel wie `Korrekturen.felder`).
    private func festeFelder() -> [String: String] {
        let z = rechnung.zahler
        let t = { (s: String) in s.trimmingCharacters(in: .whitespaces) }
        return ["zahler.name": t(z.name), "zahler.strasse": t(z.strasse), "zahler.hausnummer": t(z.hausnummer),
                "zahler.plz": t(z.plz), "zahler.ort": t(z.ort), "zahler.land": t(z.land), "waehrung": rechnung.waehrung,
                "referenzart": rechnung.referenzart.rawValue, "rechnungsinfo": t(rechnung.rechnungsinfo),
                "sprache": rechnung.sprache.rawValue]
    }

    func korrekturenEinfuellen() {
        let k = gemerkteKorrekturen
        for (feld, wert) in k {
            switch feld {
            case "zahler.name": rechnung.zahler.name = wert
            case "zahler.strasse": rechnung.zahler.strasse = wert
            case "zahler.hausnummer": rechnung.zahler.hausnummer = wert
            case "zahler.plz": rechnung.zahler.plz = wert
            case "zahler.ort": rechnung.zahler.ort = wert
            case "zahler.land": rechnung.zahler.land = wert
            case "waehrung": rechnung.waehrung = wert
            case "referenzart": rechnung.referenzart = Referenzart(rawValue: wert) ?? rechnung.referenzart
            case "rechnungsinfo": rechnung.rechnungsinfo = wert
            case "sprache": rechnung.sprache = Sprache(rawValue: wert) ?? rechnung.sprache
            default: break
            }
        }
        meldung = "\(k.count) gemerkte Korrektur(en) eingefüllt – bitte prüfen."
    }

    // MARK: Erzeugen

    func erzeugen() {
        guard let original else { return }
        fehler = [:]
        meldung = ""
        var r = rechnung
        r.empfaenger = daten.empfaenger.adresse
        r.konto = daten.empfaenger.iban
        do {
            r.betrag = try Betrag.ausEingabe(betragText)
        } catch {
            fehler["betrag"] = "Betrag nicht lesbar"
        }
        r.referenzSetzen(rechnungsNummer: rechnungsNummer)
        do {
            let geprueft = try r.geprueft()
            guard fehler.isEmpty else { throw Rechnung.Ungueltig(felder: fehler) }
            let pdf = try Zahlteil.anhaengen(an: original, geprueft)
            let ordner = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            try FileManager.default.createDirectory(at: ordner, withIntermediateDirectories: true)
            let ziel = ordner.appending(path: "\(dateiname) mit QR.pdf")
            try pdf.write(to: ziel, options: [.atomic, .completeFileProtection])
            daten.korrekturen.merken(schluessel, erkannt: erkannt, endwert: festeFelder())
            try speichern()
            ergebnis = ziel
        } catch let u as Rechnung.Ungueltig {
            fehler.merge(u.felder) { a, _ in a }
            meldung = "Bitte korrigieren: " + fehler.sorted { $0.key < $1.key }
                .map { "\(Self.feldName($0.key)): \($0.value)" }.joined(separator: ". ") + "."
        } catch {
            meldung = error.localizedDescription
        }
    }

    func neu() {
        original = nil
        ergebnis = nil
        meldung = ""
        fehler = [:]
    }

    static func feldName(_ k: String) -> String {
        let namen = ["konto": "Konto", "betrag": "Betrag", "waehrung": "Währung", "referenz": "Referenz",
                     "mitteilung": "Mitteilung", "rechnungsinfo": "Rechnungsinformationen", "name": "Name",
                     "strasse": "Strasse", "hausnummer": "Nr.", "plz": "PLZ", "ort": "Ort", "land": "Land"]
        let teile = k.split(separator: ".").map(String.init)
        guard teile.count == 2 else { return namen[k] ?? k }
        return (teile[0] == "zahler" ? "Zahlungspflichtiger " : "Empfänger ") + (namen[teile[1]] ?? teile[1])
    }

    // MARK: Empfänger, Export/Import

    func empfaengerSetzen(_ e: Empfaenger) throws {
        daten.empfaenger = try Empfaenger.ausMap(e.adresse.alsMap(iban: e.iban))
        try speichern()
    }

    /// Exportdatei zum Teilen oder Sichern in «Dateien».
    func exportDatei() throws -> URL {
        let ziel = FileManager.default.temporaryDirectory.appending(path: "qr-zahlteil-daten.json")
        try daten.alsJson().write(to: ziel, options: .atomic)
        return ziel
    }
}

extension Adresse {
    func alsMap(iban: String) -> [String: Any] {
        ["name": name, "strasse": strasse, "hausnummer": hausnummer, "plz": plz, "ort": ort, "land": land, "iban": iban]
    }
}
