/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Lokaler Datenordner {@code ~/.slipper}; bis Version 2.2 hiess er {@code ~/.qr-zahlteil} (Karte 2719). */
final class Datenordner {

    static final Path HOME = Path.of(System.getProperty("user.home"));
    static final Path ORDNER = HOME.resolve(".slipper");
    static final Path ALT = HOME.resolve(".qr-zahlteil");

    private Datenordner() {
    }

    /**
     * Übernimmt die Dateien aus dem alten Ordner, solange es den neuen noch nicht gibt. Kopiert statt
     * verschiebt, damit eine ältere Version weiterläuft. Gibt zurück, ob etwas übernommen wurde.
     */
    static boolean uebernehmen(Path alt, Path neu) throws IOException {
        if (Files.exists(neu) || !Files.isDirectory(alt)) {
            return false;
        }
        Path tmp = Files.createTempDirectory(neu.getParent(), ".slipper-uebernahme");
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
