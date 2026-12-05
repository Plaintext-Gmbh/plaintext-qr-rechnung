/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Export → Import der gespeicherten Eingaben (Menü «Daten exportieren/importieren»). */
class EmpfaengerTest {

    private static final Empfaenger MUSTER = new Empfaenger("Muster \"Beratung\" GmbH\\Büro", "Seeweg", "7a",
            "6003", "Luzern", "CH", "CH9300762011623852957");

    @Test
    void rundlauf() {
        assertEquals(MUSTER, Empfaenger.ausJson(MUSTER.alsJson()));
    }

    @Test
    void importBereinigtLeerzeichenUndGrossschreibung() {
        String json = MUSTER.alsJson().replace("CH9300762011623852957", "ch93 0076 2011 6238 5295 7")
                .replace("\"CH\"", "\"ch\"");
        Empfaenger e = Empfaenger.ausJson(json);
        assertEquals("CH9300762011623852957", e.iban());
        assertEquals("CH", e.land());
    }

    @Test
    void falschePruefzifferUndFehlenderNameWerdenAbgewiesen() {
        String json = MUSTER.alsJson().replace("CH9300762011623852957", "CH9300762011623852958")
                .replace("Muster \\\"Beratung\\\" GmbH\\\\Büro", "");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> Empfaenger.ausJson(json));
        assertTrue(ex.getMessage().contains("«name» fehlt"), ex.getMessage());
        assertTrue(ex.getMessage().contains("IBAN"), ex.getMessage());
    }

    @Test
    void fremdeDateiWirdAbgewiesen() {
        assertThrows(IllegalArgumentException.class, () -> Empfaenger.ausJson("{\"name\": \"x\"}"));
        assertThrows(IllegalArgumentException.class, () -> Empfaenger.ausJson("kein json"));
    }
}
