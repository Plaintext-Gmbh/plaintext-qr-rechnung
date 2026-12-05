/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Bedient die echte Oberfläche: Rechnung laden, Formular vorausgefüllt, Knopf erzeugt das PDF. Braucht xvfb-run. */
class StartTest {

    @TempDir
    Path dir;

    @Test
    void rechnungLadenFormularPruefenPdfErzeugen() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless(), "ohne Bildschirm übersprungen (xvfb-run mvn verify -Djava.awt.headless=false)");
        Empfaenger.datei = dir.resolve("empfaenger.properties");
        new Empfaenger("Muster Beratung GmbH", "Seeweg", "7", "6003", "Luzern", "CH", "CH9300762011623852957").speichern();
        Path rg = dir.resolve("Rechnung 4711.pdf");
        Files.write(rg, RechnungsLeserTest.pdf(RechnungsLeserTest.RECHNUNG));

        AtomicReference<Start> s = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            Start.aussehen();
            s.set(new Start());
            s.get().zeigen();
            s.get().laden(rg);
        });
        for (int i = 0; i < 100 && !s.get().erzeugen.isEnabled(); i++) {
            Thread.sleep(100);
        }
        AtomicReference<String> stand = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("5091.50", s.get().betrag.getEditor().getItem());
            assertEquals("Anna Beispiel", s.get().zName.getText());
            assertEquals("Rechnung 4711", s.get().mitteilung.getText());
            s.get().erzeugen.doClick();
            stand.set(s.get().meldung.getText());
            for (Window w : Window.getWindows()) {
                w.dispose();
            }
        });
        Path aus = dir.resolve("Rechnung 4711 mit QR.pdf");
        assertTrue(Files.exists(aus), stand.get());
        try (PDDocument d = Loader.loadPDF(aus.toFile())) {
            assertEquals(2, d.getNumberOfPages());
        }
    }
}
