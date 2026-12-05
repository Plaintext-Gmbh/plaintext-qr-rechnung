/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Gemerkte Korrekturen (Entscheid Daniel 05.12.2026, Karte 2717): was der Benutzer gegenüber der Erkennung
 * geändert hat, je «gleicher Rechnung», damit es bei der nächsten Rechnung wieder vorgeschlagen werden kann.
 * Lokal in {@code ~/.qr-zahlteil/korrekturen.json}.
 */
final class Korrekturen {

    static Path datei = Path.of(System.getProperty("user.home"), ".qr-zahlteil", "korrekturen.json");

    /** Nur Felder, die bei derselben Gegenpartei gleich bleiben; Betrag, Referenz und Mitteilung ändern je Rechnung. */
    static final List<String> FELDER = List.of("zahler.name", "zahler.strasse", "zahler.hausnummer", "zahler.plz",
            "zahler.ort", "zahler.land", "waehrung", "referenzart", "rechnungsinfo", "sprache");
    private static final Set<String> ERLAUBT = Set.copyOf(FELDER);

    private final Map<String, Map<String, String>> je = new LinkedHashMap<>();

    /**
     * Schlüssel «gleiche Rechnung»: auf der Rechnung erkannte IBAN und erkannter Zahlungspflichtiger.
     * {@code null}, wenn beides fehlt; dann wird nichts gemerkt.
     */
    static String schluessel(String iban, String zahlerName) {
        String i = iban == null ? "" : iban.replace(" ", "").toUpperCase(Locale.ROOT);
        String z = zahlerName == null ? "" : zahlerName.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return i.isEmpty() && z.isEmpty() ? null : i + "|" + z;
    }

    /** Gemerkte Werte für diese Rechnung, leer wenn nichts gespeichert. */
    Map<String, String> fuer(String schluessel) {
        return schluessel == null ? Map.of() : je.getOrDefault(schluessel, Map.of());
    }

    /**
     * Merkt die Felder, deren Endwert vom Erkannten abweicht. Ein Feld, das jetzt wieder dem Erkannten
     * entspricht, wird vergessen (der Benutzer korrigiert es nicht mehr).
     */
    void merken(String schluessel, Map<String, String> erkannt, Map<String, String> endwert) {
        if (schluessel == null) {
            return;
        }
        Map<String, String> m = new LinkedHashMap<>(fuer(schluessel));
        for (String f : FELDER) {
            String e = erkannt.getOrDefault(f, "");
            String w = endwert.getOrDefault(f, "");
            if (w.equals(e)) {
                m.remove(f);
            } else {
                m.put(f, w);
            }
        }
        if (m.isEmpty()) {
            je.remove(schluessel);
        } else {
            je.put(schluessel, m);
        }
    }

    int anzahl() {
        return je.size();
    }

    Map<String, Map<String, String>> alsMap() {
        return je;
    }

    /** @throws IllegalArgumentException bei unbekannten Feldern oder falschem Aufbau */
    static Korrekturen ausMap(Object o) {
        Korrekturen k = new Korrekturen();
        if (o == null) {
            return k;
        }
        if (!(o instanceof Map<?, ?> alle)) {
            throw new IllegalArgumentException("«korrekturen» ist kein Objekt.");
        }
        for (Map.Entry<?, ?> e : alle.entrySet()) {
            if (!(e.getValue() instanceof Map<?, ?> felder)) {
                throw new IllegalArgumentException("Korrektur «" + e.getKey() + "» ist kein Objekt.");
            }
            Map<String, String> m = new LinkedHashMap<>();
            for (Map.Entry<?, ?> f : felder.entrySet()) {
                if (!ERLAUBT.contains(String.valueOf(f.getKey())) || !(f.getValue() instanceof String w)) {
                    throw new IllegalArgumentException("Korrektur «" + e.getKey() + "»: unbekanntes Feld «" + f.getKey() + "».");
                }
                m.put((String) f.getKey(), w);
            }
            if (!m.isEmpty()) {
                k.je.put(String.valueOf(e.getKey()), m);
            }
        }
        return k;
    }

    static Korrekturen laden() throws IOException {
        if (!Files.exists(datei)) {
            return new Korrekturen();
        }
        return ausMap(JsonText.lesen(Files.readString(datei)));
    }

    void speichern() throws IOException {
        Files.createDirectories(datei.getParent());
        Files.writeString(datei, JsonText.schreiben(je));
    }
}
