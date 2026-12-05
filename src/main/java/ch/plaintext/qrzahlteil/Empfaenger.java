/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import com.formdev.flatlaf.json.Json;
import net.codecrete.qrbill.generator.Payments;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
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

    /** Kennung im Export, damit beim Import keine fremde JSON-Datei durchrutscht. */
    static final String FORMAT = "qr-zahlteil-daten";

    private Map<String, String> felder() {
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

    /** Export aller gespeicherten Eingaben als lesbares JSON (Menü «Daten exportieren…»). */
    public String alsJson() {
        StringBuilder b = new StringBuilder("{\n  \"format\": \"" + FORMAT + "\",\n  \"version\": 1,\n  \"empfaenger\": {");
        String trenner = "\n";
        for (Map.Entry<String, String> e : felder().entrySet()) {
            b.append(trenner).append("    \"").append(e.getKey()).append("\": \"").append(jsonText(e.getValue())).append('"');
            trenner = ",\n";
        }
        return b.append("\n  }\n}\n").toString();
    }

    private static String jsonText(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : (s == null ? "" : s).toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.toString();
    }

    /**
     * Liest einen Export und prüft ihn wie das Formular: Pflichtfelder, Ländercode, IBAN-Prüfziffer.
     *
     * @throws IllegalArgumentException mit allen Gründen, lesbar für die Meldung
     */
    public static Empfaenger ausJson(String json) {
        Object o;
        try {
            o = Json.parse(new StringReader(json));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Die Datei ist kein gültiges JSON (" + ex.getMessage() + ").");
        }
        if (!(o instanceof Map<?, ?> m) || !FORMAT.equals(m.get("format")) || !(m.get("empfaenger") instanceof Map<?, ?> e)) {
            throw new IllegalArgumentException("Die Datei ist kein Export von QR-Zahlteil.");
        }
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
