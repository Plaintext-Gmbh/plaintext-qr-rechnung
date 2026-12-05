/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import net.codecrete.qrbill.generator.Payments;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;

/**
 * Zahlungsempfänger: der Rechnungssteller selbst. Wird einmal eingetragen und lokal gemerkt
 * ({@code ~/.plaintext-qr-rechnung/empfaenger.properties}; frühere Ordner siehe {@link Datenordner}).
 */
public record Empfaenger(String name, String strasse, String hausnummer, String plz, String ort, String land,
                         String iban) {

    static Path datei = Datenordner.ORDNER.resolve("empfaenger.properties");

    public static Empfaenger laden() throws IOException {
        Properties p = new Properties();
        if (Files.exists(datei)) {
            try (InputStream in = Files.newInputStream(datei)) {
                p.load(in);
            }
        }
        return new Empfaenger(p.getProperty("name", ""), p.getProperty("strasse", ""),
                p.getProperty("hausnummer", ""), p.getProperty("plz", ""), p.getProperty("ort", ""),
                p.getProperty("land", "CH"), p.getProperty("iban", ""));
    }

    public void speichern() throws IOException {
        Properties p = new Properties();
        p.setProperty("name", name);
        p.setProperty("strasse", strasse);
        p.setProperty("hausnummer", hausnummer);
        p.setProperty("plz", plz);
        p.setProperty("ort", ort);
        p.setProperty("land", land);
        p.setProperty("iban", iban);
        Files.createDirectories(datei.getParent());
        try (OutputStream out = Files.newOutputStream(datei)) {
            p.store(out, "Plaintext QR-Rechnung: Zahlungsempfaenger");
        }
    }

    Map<String, String> felder() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("strasse", strasse);
        m.put("hausnummer", hausnummer);
        m.put("plz", plz);
        m.put("ort", ort);
        m.put("land", land);
        m.put("iban", iban);
        return m;
    }

    /**
     * Prüft importierte Empfängerdaten wie das Formular: Pflichtfelder, Ländercode, IBAN-Prüfziffer.
     *
     * @throws IllegalArgumentException mit allen Gründen, lesbar für die Meldung
     */
    static Empfaenger ausMap(Map<?, ?> e) {
        Function<String, String> f = k -> e.get(k) instanceof String v ? v.strip() : "";
        String iban = f.apply("iban").replace(" ", "").toUpperCase();
        String land = f.apply("land").isEmpty() ? "CH" : f.apply("land").toUpperCase();
        Empfaenger neu = new Empfaenger(f.apply("name"), f.apply("strasse"), f.apply("hausnummer"), f.apply("plz"),
                f.apply("ort"), land, iban);
        List<String> fehler = new ArrayList<>();
        for (String k : List.of("name", "plz", "ort")) {
            if (neu.felder().get(k).isEmpty()) {
                fehler.add("«" + k + "» fehlt");
            }
        }
        if (!land.matches("[A-Z]{2}")) {
            fehler.add("Land «" + land + "» ist kein zweistelliger Ländercode");
        }
        if (!Payments.isValidIBAN(iban)) {
            fehler.add("IBAN «" + iban + "» ist ungültig (Prüfziffer oder Länge)");
        }
        if (!fehler.isEmpty()) {
            throw new IllegalArgumentException("Import abgebrochen: " + String.join(", ", fehler) + ".");
        }
        return neu;
    }
}
