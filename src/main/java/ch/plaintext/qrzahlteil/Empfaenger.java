/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Zahlungsempfänger: der Rechnungssteller selbst. Wird einmal eingetragen und lokal gemerkt
 * ({@code ~/.qr-zahlteil/empfaenger.properties}, dieselbe Datei wie Version 1).
 */
public record Empfaenger(String name, String strasse, String hausnummer, String plz, String ort, String land,
                         String iban) {

    static Path datei = Path.of(System.getProperty("user.home"), ".qr-zahlteil", "empfaenger.properties");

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
            p.store(out, "QR-Zahlteil: Zahlungsempfaenger");
        }
    }
}
