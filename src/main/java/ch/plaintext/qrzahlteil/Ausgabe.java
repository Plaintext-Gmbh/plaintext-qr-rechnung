/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import java.nio.file.Files;
import java.nio.file.Path;

/** Zieldatei neben dem Original (PDF oder Bild); das Original wird nie überschrieben. */
final class Ausgabe {

    private Ausgabe() {
    }

    static Path neben(Path original) {
        String n = original.getFileName().toString();
        String stamm = n.replaceFirst("\\.[A-Za-z]{3,4}$", "");
        Path ziel = original.resolveSibling(stamm + " mit QR.pdf");
        for (int i = 2; Files.exists(ziel); i++) {
            ziel = original.resolveSibling(stamm + " mit QR (" + i + ").pdf");
        }
        return ziel;
    }
}
