/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatenordnerTest {

    @Test
    void uebernimmtAlteDatenEinmalUndLaesstSieStehen(@TempDir Path home) throws Exception {
        Path alt = Files.createDirectory(home.resolve(".qr-zahlteil"));
        Files.writeString(alt.resolve("empfaenger.properties"), "name=Muster GmbH\n");
        Files.writeString(alt.resolve("korrekturen.json"), "{}");
        Path neu = home.resolve(".slipper");

        assertTrue(Datenordner.uebernehmen(alt, neu));
        assertEquals("name=Muster GmbH\n", Files.readString(neu.resolve("empfaenger.properties")));
        assertEquals("{}", Files.readString(neu.resolve("korrekturen.json")));
        assertTrue(Files.exists(alt.resolve("empfaenger.properties")), "alter Ordner bleibt für ältere Versionen");

        // neuer Ordner existiert: nie überschreiben
        Files.writeString(alt.resolve("empfaenger.properties"), "name=Alt\n");
        assertFalse(Datenordner.uebernehmen(alt, neu));
        assertEquals("name=Muster GmbH\n", Files.readString(neu.resolve("empfaenger.properties")));
    }

    @Test
    void ohneAltenOrdnerGeschiehtNichts(@TempDir Path home) throws Exception {
        assertFalse(Datenordner.uebernehmen(home.resolve(".qr-zahlteil"), home.resolve(".slipper")));
        assertFalse(Files.exists(home.resolve(".slipper")));
    }
}
