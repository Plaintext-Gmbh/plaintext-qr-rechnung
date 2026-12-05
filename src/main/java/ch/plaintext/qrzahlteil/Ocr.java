/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.tesseract.TessBaseAPI;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Texterkennung für Scans, vollständig lokal: Tesseract (native Bibliothek im Paket) mit den
 * mitgelieferten Sprachdaten Deutsch, Französisch, Italienisch.
 */
final class Ocr {

    static final String SPRACHEN = "deu+fra+ita";
    private static final int DPI = 300;

    private Ocr() {
    }

    /** Erkennt den Text aller Seiten; Seiten getrennt durch einen Seitenvorschub. */
    static String text(PDDocument dok) throws IOException {
        PDFRenderer renderer = new PDFRenderer(dok);
        TessBaseAPI api = new TessBaseAPI();
        try {
            if (api.Init(sprachdaten().toString(), SPRACHEN) != 0) {
                throw new IOException("Die Texterkennung liess sich nicht starten.");
            }
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < dok.getNumberOfPages(); i++) {
                BufferedImage bild = renderer.renderImageWithDPI(i, DPI, ImageType.GRAY);
                byte[] pixel = ((DataBufferByte) bild.getRaster().getDataBuffer()).getData();
                api.SetImage(pixel, bild.getWidth(), bild.getHeight(), 1, bild.getWidth());
                api.SetSourceResolution(DPI);
                BytePointer erkannt = api.GetUTF8Text();
                if (erkannt != null) {
                    text.append(erkannt.getString(StandardCharsets.UTF_8)).append('\f');
                    erkannt.deallocate();
                }
            }
            return text.toString();
        } finally {
            api.End();
            api.close();
        }
    }

    /** Tesseract liest Sprachdaten nur aus einem Ordner: einmal aus dem Programm ins Benutzerverzeichnis kopieren. */
    private static synchronized Path sprachdaten() throws IOException {
        Path ordner = Empfaenger.datei.resolveSibling("tessdata-" + Ocr.class.getPackage().getImplementationVersion());
        for (String sprache : SPRACHEN.split("\\+")) {
            Path ziel = ordner.resolve(sprache + ".traineddata");
            if (!Files.exists(ziel)) {
                Files.createDirectories(ordner);
                try (InputStream in = Ocr.class.getResourceAsStream("/tessdata/" + sprache + ".traineddata")) {
                    if (in == null) {
                        throw new IOException("Sprachdaten fehlen im Programm: " + sprache);
                    }
                    Path tmp = Files.createTempFile(ordner, sprache, ".tmp");
                    Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(tmp, ziel, StandardCopyOption.ATOMIC_MOVE);
                }
            }
        }
        return ordner;
    }
}
