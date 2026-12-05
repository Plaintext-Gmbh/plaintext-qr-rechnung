/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Lokaler Datenordner {@code ~/.plaintext-qr-rechnung}. Frühere Namen (Karte 2719): {@code ~/.qr-zahlteil} bis 2.2,
 * {@code ~/.slipper} in 2.3.
 */
final class Datenordner {

    static final Path HOME = Path.of(System.getProperty("user.home"));
    static final Path ORDNER = HOME.resolve(".plaintext-qr-rechnung");
    /** Neuester zuerst: wer 2.3 schon benutzt hat, hat dort den aktuellen Stand. */
    static final Path[] ALT = {HOME.resolve(".slipper"), HOME.resolve(".qr-zahlteil")};

    private Datenordner() {
    }

    /**
     * Übernimmt die Dateien aus dem ersten vorhandenen alten Ordner, solange es den neuen noch nicht gibt. Kopiert statt
     * verschiebt, damit eine ältere Version weiterläuft. Gibt zurück, ob etwas übernommen wurde.
     */
    static boolean uebernehmen(Path neu, Path... alte) throws IOException {
        Path alt = Arrays.stream(alte).filter(Files::isDirectory).findFirst().orElse(null);
        if (Files.exists(neu) || alt == null) {
            return false;
        }
        Path tmp = Files.createTempDirectory(neu.getParent(), ".qr-rechnung-uebernahme");
        try (Stream<Path> dateien = Files.list(alt)) {
            for (Path d : (Iterable<Path>) dateien::iterator) {
                if (Files.isRegularFile(d)) {
                    Files.copy(d, tmp.resolve(d.getFileName()));
                }
            }
        }
        Files.move(tmp, neu); // erst am Schluss sichtbar: ein Abbruch hinterlässt keinen halben Ordner
        return true;
    }
}
