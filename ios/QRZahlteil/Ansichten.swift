/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

import PDFKit
import QRZahlteilKern
import SwiftUI
import UniformTypeIdentifiers
import VisionKit

@main
struct QRZahlteilApp: App {
    @State private var modell = Modell()

    var body: some Scene {
        WindowGroup {
            Hauptansicht()
                .environment(modell)
                .tint(Brand.blau)
                .onOpenURL { url in
                    // PDF oder Bild über «Teilen → QR-Rechnung» oder «Öffnen in …»
                    let zugriff = url.startAccessingSecurityScopedResource()
                    defer { if zugriff { url.stopAccessingSecurityScopedResource() } }
                    guard let inhalt = try? Data(contentsOf: url) else { return }
                    Task { await modell.laden(inhalt, name: url.deletingPathExtension().lastPathComponent) }
                }
                #if DEBUG
                .task { await demo() }
                #endif
        }
    }

    #if DEBUG
    /// Nur für Screenshots im Simulator: `-demo <PDF-Pfad>` setzt einen Musterempfänger (nicht gespeichert), liest das PDF,
    /// `-erzeugen` hängt danach gleich den Zahlteil an.
    private func demo() async {
        let a = ProcessInfo.processInfo.arguments
        guard let i = a.firstIndex(of: "-demo"), i + 1 < a.count, let pdf = FileManager.default.contents(atPath: a[i + 1]) else { return }
        modell.daten.empfaenger = Empfaenger(adresse: Adresse(name: "Muster Beratung GmbH", strasse: "Seeweg", hausnummer: "7",
                                                               plz: "6003", ort: "Luzern"), iban: "CH93 0076 2011 6238 5295 7")
        await modell.laden(pdf, name: "Rechnung 4711")
        if a.contains("-erzeugen") {
            modell.erzeugen()
        }
    }
    #endif
}

/// Plaintext-Brand wie die Desktop-Version (Karte 2717): Blau #2D2BFE, Ink-Skala, Signet.
enum Brand {
    static let blau = Color(red: 0x2D / 255, green: 0x2B / 255, blue: 0xFE / 255)
    static let ink500 = Color(red: 0x6B / 255, green: 0x6C / 255, blue: 0x80 / 255)
    static let fehler = Color(red: 0xC0 / 255, green: 0x1C / 255, blue: 0x28 / 255)
    static let erfolg = Color(red: 0x0B / 255, green: 0x7A / 255, blue: 0x3E / 255)
}

/// Das Plaintext-Signet (blauer Kreis, weisser Pfeil), wie Signet.java.
struct Signet: View {
    var groesse: CGFloat = 36

    var body: some View {
        Canvas { ctx, size in
            let k = size.width / 100
            func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: x * k, y: y * k) }
            ctx.fill(Path(ellipseIn: CGRect(origin: .zero, size: size)), with: .color(Brand.blau))
            var pfeil = Path()
            pfeil.move(to: p(50, 18))
            pfeil.addLine(to: p(78, 46))
            pfeil.addQuadCurve(to: p(73.8, 56.2), control: p(82, 52))
            pfeil.addLine(to: p(62, 56.2))
            pfeil.addLine(to: p(62, 76))
            pfeil.addQuadCurve(to: p(58, 80), control: p(62, 80))
            pfeil.addLine(to: p(42, 80))
            pfeil.addQuadCurve(to: p(38, 76), control: p(38, 80))
            pfeil.addLine(to: p(38, 56.2))
            pfeil.addLine(to: p(26.2, 56.2))
            pfeil.addQuadCurve(to: p(22, 46), control: p(18, 52))
            pfeil.closeSubpath()
            ctx.fill(pfeil, with: .color(.white))
        }
        .frame(width: groesse, height: groesse)
        .accessibilityHidden(true)
    }
}

struct Hauptansicht: View {
    @Environment(Modell.self) private var modell
    @State private var empfaengerZeigen = false

    var body: some View {
        NavigationStack {
            Group {
                if modell.ergebnis != nil {
                    ErgebnisAnsicht()
                } else if modell.original != nil {
                    FormularAnsicht()
                } else {
                    StartAnsicht()
                }
            }
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 8) {
                        Signet(groesse: 24)
                        Text("Plaintext QR-Rechnung").font(.headline)
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { empfaengerZeigen = true } label: { Label("Zahlungsempfänger", systemImage: "person.crop.circle") }
                }
                if modell.original != nil {
                    ToolbarItem(placement: .topBarLeading) {
                        Button("Neu") { modell.neu() }
                    }
                }
            }
            .navigationBarTitleDisplayMode(.inline)
        }
        .sheet(isPresented: $empfaengerZeigen) { EmpfaengerAnsicht() }
        .onAppear { empfaengerZeigen = modell.empfaengerFehlt && !ProcessInfo.processInfo.arguments.contains("-demo") }
    }
}

// MARK: Start

struct StartAnsicht: View {
    @Environment(Modell.self) private var modell
    @State private var dateiWaehlen = false
    @State private var scannen = false

    var body: some View {
        VStack(spacing: 24) {
            Spacer()
            Signet(groesse: 72)
            VStack(spacing: 8) {
                Text("Zahlteil an eine Rechnung anhängen").font(.title2.bold()).multilineTextAlignment(.center)
                Text("PDF oder Scan wählen, Angaben prüfen – das neue PDF hat den Schweizer QR-Zahlteil als letzte Seite.")
                    .font(.callout).foregroundStyle(Brand.ink500).multilineTextAlignment(.center)
            }
            VStack(spacing: 12) {
                Button { dateiWaehlen = true } label: {
                    Label("PDF oder Bild wählen", systemImage: "doc").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                if VNDocumentCameraViewController.isSupported {
                    Button { scannen = true } label: {
                        Label("Rechnung scannen", systemImage: "doc.viewfinder").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                }
            }
            .controlSize(.large)
            if modell.arbeitet {
                ProgressView("Rechnung wird gelesen …")
            }
            if !modell.meldung.isEmpty {
                Text(modell.meldung).foregroundStyle(Brand.fehler).font(.callout)
            }
            Spacer()
            Label("Alles bleibt auf diesem Gerät: kein Netz, kein Upload, keine Telemetrie.", systemImage: "lock")
                .font(.footnote).foregroundStyle(Brand.ink500)
        }
        .padding(24)
        .frame(maxWidth: 560)
        .fileImporter(isPresented: $dateiWaehlen, allowedContentTypes: [.pdf, .image]) { ergebnis in
            guard case .success(let url) = ergebnis else { return }
            let zugriff = url.startAccessingSecurityScopedResource()
            defer { if zugriff { url.stopAccessingSecurityScopedResource() } }
            guard let inhalt = try? Data(contentsOf: url) else {
                modell.meldung = "Die Datei liess sich nicht lesen."
                return
            }
            Task { await modell.laden(inhalt, name: url.deletingPathExtension().lastPathComponent) }
        }
        .fullScreenCover(isPresented: $scannen) {
            Scanner { bilder in
                scannen = false
                guard !bilder.isEmpty else { return }
                let pdf = Leser.pdf(aus: bilder)
                Task { await modell.laden(pdf, name: "Scan") }
            }
            .ignoresSafeArea()
        }
    }
}

/// VisionKit-Dokumentenscanner; liefert die Seiten als Bilder (leer bei Abbruch).
struct Scanner: UIViewControllerRepresentable {
    let fertig: ([CGImage]) -> Void

    func makeUIViewController(context: Context) -> VNDocumentCameraViewController {
        let vc = VNDocumentCameraViewController()
        vc.delegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: VNDocumentCameraViewController, context: Context) {}

    func makeCoordinator() -> Koordinator { Koordinator(fertig: fertig) }

    final class Koordinator: NSObject, VNDocumentCameraViewControllerDelegate {
        let fertig: ([CGImage]) -> Void
        init(fertig: @escaping ([CGImage]) -> Void) { self.fertig = fertig }

        func documentCameraViewController(_ c: VNDocumentCameraViewController, didFinishWith scan: VNDocumentCameraScan) {
            fertig((0..<scan.pageCount).compactMap { scan.imageOfPage(at: $0).cgImage })
        }

        func documentCameraViewControllerDidCancel(_ c: VNDocumentCameraViewController) { fertig([]) }

        func documentCameraViewController(_ c: VNDocumentCameraViewController, didFailWithError error: Error) { fertig([]) }
    }
}

// MARK: Formular

struct FormularAnsicht: View {
    @Environment(Modell.self) private var modell

    var body: some View {
        @Bindable var m = modell
        Form {
            if modell.empfaengerFehlt {
                Section {
                    Text("Zuerst oben rechts den Zahlungsempfänger mit Konto eintragen.").foregroundStyle(Brand.fehler)
                }
            }
            if !modell.gemerkteKorrekturen.isEmpty {
                Section {
                    Button("Gemerkte Korrekturen einfüllen", systemImage: "wand.and.stars") { modell.korrekturenEinfuellen() }
                }
            }
            Section("Betrag") {
                HStack {
                    TextField("Betrag (leer = ohne)", text: $m.betragText).keyboardType(.decimalPad)
                    if !modell.kandidaten.isEmpty {
                        Menu {
                            ForEach(modell.kandidaten, id: \.self) { b in
                                Button(Rechnung.betragText(b)) { modell.betragText = Rechnung.betragText(b) }
                            }
                        } label: { Image(systemName: "list.bullet") }
                        .accessibilityLabel("Gefundene Beträge")
                    }
                    Picker("Währung", selection: $m.rechnung.waehrung) {
                        Text("CHF").tag("CHF")
                        Text("EUR").tag("EUR")
                    }
                    .labelsHidden()
                    .fixedSize()
                }
                Fehler(feld: "betrag")
                Fehler(feld: "waehrung")
                Text(modell.betragHerkunft).font(.footnote)
                    .foregroundStyle(modell.betragText.isEmpty ? Brand.fehler : Brand.ink500)
            }
            Section("Zahlungspflichtiger") {
                AdressFelder(adresse: $m.rechnung.zahler, praefix: "zahler")
            }
            Section("Referenz und Mitteilung") {
                Picker("Referenzart", selection: $m.rechnung.referenzart) {
                    ForEach(Referenzart.allCases, id: \.self) { Text($0.rawValue).tag($0) }
                }
                TextField("Referenz (leer = automatisch)", text: $m.rechnung.referenz)
                    .textInputAutocapitalization(.characters).autocorrectionDisabled()
                Fehler(feld: "referenz")
                TextField("Mitteilung", text: $m.rechnung.mitteilung)
                Fehler(feld: "mitteilung")
                TextField("Rechnungsinformationen (//S1/…)", text: $m.rechnung.rechnungsinfo)
                    .textInputAutocapitalization(.never).autocorrectionDisabled()
                Fehler(feld: "rechnungsinfo")
                Picker("Sprache Zahlteil", selection: $m.rechnung.sprache) {
                    ForEach(Sprache.allCases, id: \.self) { Text($0.rawValue).tag($0) }
                }
            }
            Section {
                Button { modell.erzeugen() } label: {
                    Text("PDF mit Zahlteil erzeugen").bold().frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .disabled(modell.empfaengerFehlt)
                if !modell.meldung.isEmpty {
                    Text(modell.meldung).font(.callout)
                        .foregroundStyle(modell.fehler.isEmpty ? Brand.erfolg : Brand.fehler)
                }
            }
        }
    }
}

struct AdressFelder: View {
    @Binding var adresse: Adresse
    let praefix: String

    var body: some View {
        TextField("Name", text: $adresse.name).textContentType(.name)
        Fehler(feld: "\(praefix).name")
        HStack {
            TextField("Strasse", text: $adresse.strasse).textContentType(.streetAddressLine1)
            TextField("Nr.", text: $adresse.hausnummer).frame(maxWidth: 70)
        }
        Fehler(feld: "\(praefix).strasse")
        HStack {
            TextField("PLZ", text: $adresse.plz).textContentType(.postalCode).keyboardType(.numbersAndPunctuation)
                .frame(maxWidth: 90)
            TextField("Ort", text: $adresse.ort).textContentType(.addressCity)
            TextField("Land", text: $adresse.land).textInputAutocapitalization(.characters).frame(maxWidth: 50)
        }
        Fehler(feld: "\(praefix).plz")
        Fehler(feld: "\(praefix).ort")
        Fehler(feld: "\(praefix).land")
    }
}

/// Meldung der Prüfung zu einem Feld, rot unter dem Feld.
struct Fehler: View {
    @Environment(Modell.self) private var modell
    let feld: String

    var body: some View {
        if let grund = modell.fehler[feld] {
            Text("\(Modell.feldName(feld)): \(grund)").font(.footnote).foregroundStyle(Brand.fehler)
        }
    }
}

// MARK: Ergebnis

struct ErgebnisAnsicht: View {
    @Environment(Modell.self) private var modell

    var body: some View {
        VStack(spacing: 0) {
            if let url = modell.ergebnis {
                PDFVorschau(url: url)
                VStack(spacing: 12) {
                    Label("Zahlteil angehängt: \(url.lastPathComponent)", systemImage: "checkmark.circle.fill")
                        .foregroundStyle(Brand.erfolg).font(.callout)
                    ShareLink(item: url) {
                        Label("Teilen oder sichern", systemImage: "square.and.arrow.up").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)
                    Button("Angaben ändern") { modell.ergebnis = nil }
                }
                .padding()
                .background(.bar)
            }
        }
    }
}

struct PDFVorschau: UIViewRepresentable {
    let url: URL

    func makeUIView(context: Context) -> SeitenAnsicht {
        let v = SeitenAnsicht()
        v.document = PDFDocument(url: url)
        return v
    }

    func updateUIView(_ v: SeitenAnsicht, context: Context) {}
}

/// Zeigt die letzte Seite (Zahlteil) ganz; eingepasst wird erst, wenn die Grösse bekannt ist, und neu bei Grössenänderung.
final class SeitenAnsicht: PDFView {
    private var eingepasstFuer = CGSize.zero

    override func layoutSubviews() {
        super.layoutSubviews()
        guard bounds.size != eingepasstFuer, bounds.width > 0, let d = document, let letzte = d.page(at: d.pageCount - 1) else { return }
        eingepasstFuer = bounds.size
        autoScales = false
        // selbst gerechnet: scaleFactorForSizeToFit passt im Fortlaufend-Modus nur die Breite ein
        let seite = letzte.bounds(for: displayBox)
        let massstab = min(bounds.width / seite.width, bounds.height / seite.height) * 0.98
        minScaleFactor = massstab
        scaleFactor = massstab
        go(to: letzte)
    }
}

// MARK: Empfänger, Export/Import

struct EmpfaengerAnsicht: View {
    @Environment(Modell.self) private var modell
    @Environment(\.dismiss) private var schliessen
    @State private var e = Empfaenger()
    @State private var meldung = ""
    @State private var importieren = false
    @State private var importiert: Daten?
    @State private var exportDatei: URL?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("IBAN oder QR-IBAN", text: $e.iban)
                        .textInputAutocapitalization(.characters).autocorrectionDisabled()
                } header: { Text("Konto") } footer: { Text("Wer das Geld bekommt: Sie selbst. Die Angaben bleiben auf dem Gerät.") }
                Section("Zahlungsempfänger") {
                    AdressFelder(adresse: $e.adresse, praefix: "empfaenger")
                }
                if !meldung.isEmpty {
                    Section { Text(meldung).foregroundStyle(Brand.fehler) }
                }
                Section {
                    Button("Daten importieren …", systemImage: "square.and.arrow.down") { importieren = true }
                    if let exportDatei {
                        ShareLink(item: exportDatei) { Label("Daten exportieren …", systemImage: "square.and.arrow.up") }
                    }
                } header: { Text("Auf ein anderes Gerät mitnehmen") } footer: {
                    Text("Zahlungsempfänger, Konto und \(modell.daten.korrekturen.anzahl) gemerkte Korrektur(en) als JSON-Datei, gleiches Format wie die Desktop-Version für Windows, macOS und Linux.")
                }
            }
            .navigationTitle("Zahlungsempfänger")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Sichern") {
                        do {
                            try modell.empfaengerSetzen(e)
                            schliessen()
                        } catch {
                            meldung = error.localizedDescription
                        }
                    }
                }
                ToolbarItem(placement: .cancellationAction) {
                    Button("Abbrechen") { schliessen() }.disabled(modell.empfaengerFehlt)
                }
            }
            .onAppear {
                e = modell.daten.empfaenger
                exportDatei = modell.empfaengerFehlt ? nil : try? modell.exportDatei()
            }
            .fileImporter(isPresented: $importieren, allowedContentTypes: [.json]) { ergebnis in
                guard case .success(let url) = ergebnis else { return }
                let zugriff = url.startAccessingSecurityScopedResource()
                defer { if zugriff { url.stopAccessingSecurityScopedResource() } }
                do {
                    importiert = try Daten.ausJson(Data(contentsOf: url))
                } catch {
                    meldung = error.localizedDescription
                }
            }
            .confirmationDialog("Gespeicherte Daten ersetzen?", isPresented: Binding(get: { importiert != nil },
                                                                                set: { if !$0 { importiert = nil } }),
                                titleVisibility: .visible) {
                Button("Ersetzen", role: .destructive) {
                    guard let neu = importiert else { return }
                    modell.daten = neu
                    do {
                        try modell.speichern()
                        e = neu.empfaenger
                        exportDatei = try? modell.exportDatei()
                        meldung = ""
                    } catch {
                        meldung = error.localizedDescription
                    }
                }
            } message: {
                Text("Zahlungsempfänger, Konto und gemerkte Korrekturen werden durch die importierte Datei ersetzt.")
            }
        }
        .interactiveDismissDisabled(modell.empfaengerFehlt)
    }
}
