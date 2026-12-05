/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import net.codecrete.qrbill.generator.Payments;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest aus einer Rechnung, was der Zahlteil braucht: aus der Textebene, sonst per Texterkennung (Scan).
 * Rät nie: Was nicht eindeutig gefunden wird, bleibt leer, und der Benutzer sieht es im Formular.
 */
public final class RechnungsLeser {

    /** Adresse des Zahlungspflichtigen, so weit erkannt; leere Felder statt Vermutungen. */
    public record Adresse(String name, String strasse, String hausnummer, String plz, String ort) {
    }

    /**
     * Was gefunden wurde. {@code betragZeile} zeigt dem Benutzer, woher der Betrag stammt;
     * {@code kandidaten} sind alle Beträge zur Auswahl, wahrscheinlichster zuerst.
     */
    public record Angaben(BigDecimal betrag, String betragZeile, List<AmountExtractor.Candidate> kandidaten,
                          String waehrung, String rechnungsNummer, String iban, String referenz,
                          Adresse zahler, boolean texterkennung) {
    }

    /** Auch die Texterkennung fand keinen Text (leere Seite, Foto ohne Schrift). */
    public static final class KeinText extends Exception {
        KeinText() {
            super("In der Datei wurde kein Text gefunden, auch nicht mit Texterkennung. "
                    + "Bitte die Felder von Hand ausfüllen.");
        }
    }

    /** Ab dieser Punktzahl stand ein Stichwort wie «Total» oder «zu bezahlen» auf der Zeile. */
    private static final int SICHER = 10;

    private static final Pattern NUMMER = Pattern.compile(
            "(?i)(?:rechnung|facture|fattura)(?:s-?nummer|s-?nr\\.?|\\s+nr\\.?|\\s+nummer|\\s+n[°o]\\.?)?\\s*:?\\s*(\\d[\\d-]{2,})");

    private static final Pattern IBAN = Pattern.compile("\\b(CH|LI)\\s?(\\d{2})((?:\\s?[0-9A-Z]){17})\\b");

    /** QR-Referenz: 27 Ziffern, oft in Fünfergruppen. */
    private static final Pattern QR_REFERENZ = Pattern.compile("(?<!\\d)(\\d{2}(?: ?\\d{5}){5})(?!\\d)");

    /** Creditor Reference nach ISO 11649. */
    private static final Pattern RF_REFERENZ = Pattern.compile("\\bRF\\s?\\d{2}(?:\\s?[0-9A-Z]{1,4}){1,6}\\b");

    /** «3000 Bern», «CH-8001 Zürich». */
    private static final Pattern PLZ_ORT = Pattern.compile("^(?:CH-?\\s?)?(\\d{4})\\s+(\\p{L}[\\p{L} .'-]+)$");

    /** «Bahnhofstrasse 12a», «Rue du Lac 3». */
    private static final Pattern STRASSE_NR = Pattern.compile("^(\\p{L}[\\p{L} .'-]+?)\\s+(\\d+\\s?[a-zA-Z]?)$");

    private RechnungsLeser() {
    }

    /**
     * PDF unverändert; ein Bild (Scan als JPG/PNG/TIFF) wird zu einer A4-Seite, damit am Ende auch
     * dort ein PDF mit Zahlteil entsteht.
     */
    public static byte[] alsPdf(byte[] datei) throws IOException {
        if (datei.length > 4 && new String(datei, 0, 5, java.nio.charset.StandardCharsets.ISO_8859_1).equals("%PDF-")) {
            return datei;
        }
        BufferedImage bild = ImageIO.read(new ByteArrayInputStream(datei));
        if (bild == null) {
            throw new IOException("Weder PDF noch Bild (JPG, PNG, TIFF).");
        }
        try (PDDocument dok = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage seite = new PDPage(PDRectangle.A4);
            dok.addPage(seite);
            PDImageXObject img = LosslessFactory.createFromImage(dok, bild);
            PDRectangle a4 = seite.getMediaBox();
            float massstab = Math.min(a4.getWidth() / bild.getWidth(), a4.getHeight() / bild.getHeight());
            try (PDPageContentStream c = new PDPageContentStream(dok, seite)) {
                float b = bild.getWidth() * massstab;
                float h = bild.getHeight() * massstab;
                c.drawImage(img, (a4.getWidth() - b) / 2, a4.getHeight() - h, b, h);
            }
            dok.save(out);
            return out.toByteArray();
        }
    }

    /**
     * @param eigenePlz PLZ des Empfängers: dessen eigene Adresse auf der Rechnung ist nicht der Zahler
     */
    public static Angaben lies(byte[] pdf, String eigenePlz) throws IOException, KeinText {
        try (PDDocument dok = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(dok);
            boolean ocr = false;
            if (text.replaceAll("\\s", "").length() < 20) {
                text = Ocr.text(dok);
                ocr = true;
            }
            if (text.replaceAll("\\s", "").length() < 20) {
                throw new KeinText();
            }
            return ausText(text, eigenePlz, ocr);
        }
    }

    static Angaben ausText(String text, String eigenePlz, boolean ocr) {
        AmountExtractor.Result r = AmountExtractor.fromText(text);
        AmountExtractor.Candidate best = r.best();
        boolean sicher = best != null && best.score() >= SICHER;
        String nummer = null;
        Matcher n = NUMMER.matcher(text);
        if (n.find()) {
            nummer = n.group(1);
        }
        return new Angaben(sicher ? best.amount() : null, sicher ? best.line() : null, r.candidates(),
                sicher ? best.currency() : r.documentCurrency(), nummer, ersteGueltigeIban(text), referenz(text),
                zahler(text, eigenePlz), ocr);
    }

    static String ersteGueltigeIban(String text) {
        Matcher m = IBAN.matcher(text);
        while (m.find()) {
            String iban = (m.group(1) + m.group(2) + m.group(3)).replace(" ", "");
            if (Payments.isValidIBAN(iban)) {
                return iban;
            }
        }
        return null;
    }

    /** Eine schon gedruckte Referenz übernehmen, aber nur mit gültiger Prüfziffer. */
    static String referenz(String text) {
        Matcher q = QR_REFERENZ.matcher(text);
        while (q.find()) {
            String ref = q.group(1).replace(" ", "");
            if (Payments.isValidQRReference(ref)) {
                return ref;
            }
        }
        Matcher rf = RF_REFERENZ.matcher(text);
        while (rf.find()) {
            String ref = rf.group().replace(" ", "");
            if (Payments.isValidISO11649Reference(ref)) {
                return ref;
            }
        }
        return null;
    }

    /**
     * Erster Adressblock (Name, Strasse Nr., PLZ Ort), der nicht die eigene Adresse ist; auf Rechnungen
     * steht der Empfänger oben. Ohne erkennbare Strasse bleibt alles leer.
     */
    static Adresse zahler(String text, String eigenePlz) {
        // Leerzeilen weg: die Texterkennung setzt zwischen Adresszeilen oft welche
        String[] zeilen = text.lines().filter(z -> !z.isBlank()).toArray(String[]::new);
        for (int i = 2; i < zeilen.length; i++) {
            Matcher po = PLZ_ORT.matcher(zeilen[i].strip());
            if (!po.matches() || po.group(1).equals(eigenePlz)) {
                continue;
            }
            Matcher sn = STRASSE_NR.matcher(zeilen[i - 1].strip());
            String name = zeilen[i - 2].strip();
            if (sn.matches() && !name.isEmpty() && !name.toLowerCase(Locale.ROOT).matches(".*\\d{4}.*")) {
                return new Adresse(name, sn.group(1).strip(), sn.group(2).replace(" ", ""), po.group(1),
                        po.group(2).strip());
            }
        }
        return null;
    }
}
