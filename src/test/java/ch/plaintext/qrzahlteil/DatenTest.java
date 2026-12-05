/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Export → Import (Menü «Daten exportieren/importieren») und gemerkte Korrekturen. */
class DatenTest {

    private static final Empfaenger MUSTER = new Empfaenger("Muster \"Beratung\" GmbH\\Büro", "Seeweg", "7a",
            "6003", "Luzern", "CH", "CH9300762011623852957");
    private static final String KEY = Korrekturen.schluessel("CH93 0076 2011 6238 5295 7", "Anna  Beispiel");

    private static Korrekturen eineKorrektur() {
        Korrekturen k = new Korrekturen();
        k.merken(KEY, Map.of("zahler.name", "Anna Beispiel", "zahler.plz", "3000", "sprache", "DE"),
                Map.of("zahler.name", "Anna Beispiel AG", "zahler.plz", "3000", "sprache", "FR"));
        return k;
    }

    @Test
    void rundlaufMitKorrekturen() {
        Daten d = Daten.ausJson(new Daten(MUSTER, eineKorrektur()).alsJson());
        assertEquals(MUSTER, d.empfaenger());
        assertEquals(Map.of("zahler.name", "Anna Beispiel AG", "sprache", "FR"), d.korrekturen().fuer(KEY));
    }

    @Test
    void exportVersion1OhneKorrekturenBleibtLesbar() {
        String v1 = """
                {"format": "qr-zahlteil-daten", "version": 1, "empfaenger": {"name": "Muster GmbH", "plz": "6003",
                 "ort": "Luzern", "land": "ch", "iban": "ch93 0076 2011 6238 5295 7"}}""";
        Daten d = Daten.ausJson(v1);
        assertEquals("CH9300762011623852957", d.empfaenger().iban());
        assertEquals("CH", d.empfaenger().land());
        assertEquals(0, d.korrekturen().anzahl());
    }

    @Test
    void falschePruefzifferUndFehlenderNameWerdenAbgewiesen() {
        String json = new Daten(MUSTER, new Korrekturen()).alsJson()
                .replace("CH9300762011623852957", "CH9300762011623852958")
                .replace("Muster \\\"Beratung\\\" GmbH\\\\Büro", "");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> Daten.ausJson(json));
        assertTrue(ex.getMessage().contains("«name» fehlt"), ex.getMessage());
        assertTrue(ex.getMessage().contains("IBAN"), ex.getMessage());
    }

    @Test
    void fremdeDateiUndUnbekanntesKorrekturfeldWerdenAbgewiesen() {
        assertThrows(IllegalArgumentException.class, () -> Daten.ausJson("{\"name\": \"x\"}"));
        assertThrows(IllegalArgumentException.class, () -> Daten.ausJson("kein json"));
        String boese = new Daten(MUSTER, eineKorrektur()).alsJson().replace("\"sprache\"", "\"betrag\"");
        assertThrows(IllegalArgumentException.class, () -> Daten.ausJson(boese));
    }

    @Test
    void zuruecknehmenVergisstDieKorrektur() {
        Korrekturen k = eineKorrektur();
        k.merken(KEY, Map.of("zahler.name", "Anna Beispiel", "sprache", "DE"),
                Map.of("zahler.name", "Anna Beispiel", "sprache", "FR"));
        assertEquals(Map.of("sprache", "FR"), k.fuer(KEY));
        k.merken(KEY, Map.of("sprache", "DE"), Map.of("sprache", "DE"));
        assertEquals(0, k.anzahl());
    }

    @Test
    void schluesselNormalisiertUndOhneAngabenKeiner() {
        assertEquals("CH9300762011623852957|anna beispiel", KEY);
        assertNull(Korrekturen.schluessel(null, " "));
        assertEquals("|anna beispiel", Korrekturen.schluessel(null, "Anna Beispiel"));
    }
}
