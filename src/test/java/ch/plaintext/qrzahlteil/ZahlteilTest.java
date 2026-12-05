/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import net.codecrete.qrbill.generator.Address;
import net.codecrete.qrbill.generator.Bill;
import net.codecrete.qrbill.generator.Language;
import net.codecrete.qrbill.generator.QRBill;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZahlteilTest {

    static final String IBAN = "CH9300762011623852957";
    static final String QR_IBAN = "CH4431999123000889012";

    static Bill rechnung(String konto, String betrag) {
        Bill b = new Bill();
        b.setAccount(konto);
        b.setAmount(betrag == null ? null : new BigDecimal(betrag));
        b.setCurrency("CHF");
        b.setCreditor(adresse("Muster Beratung GmbH", "Seeweg", "7", "6003", "Luzern"));
        b.setDebtor(adresse("Anna Beispiel", "Bahnhofstrasse", "12", "3000", "Bern"));
        b.setUnstructuredMessage("Rechnung 4711");
        b.getFormat().setLanguage(Language.DE);
        return b;
    }

    static Address adresse(String name, String strasse, String nr, String plz, String ort) {
        Address a = new Address();
        a.setName(name);
        a.setStreet(strasse);
        a.setHouseNo(nr);
        a.setPostalCode(plz);
        a.setTown(ort);
        a.setCountryCode("CH");
        return a;
    }

    @Test
    void qrInhaltNachStandard() throws Exception {
        Bill b = rechnung(IBAN, "5091.50");
        Zahlteil.referenz(b, null, "", "4711");
        String qr = QRBill.encodeQrCodeText(Zahlteil.pruefen(b));
        String[] f = qr.split("\n");
        assertEquals("SPC", f[0]);
        assertEquals(IBAN, f[3]);
        assertEquals("S", f[4], "strukturierte Adresse");
        assertTrue(qr.contains("\n5091.50\nCHF\n"), qr);
        assertTrue(qr.contains("Anna Beispiel"), "Zahlungspflichtiger: " + qr);
        assertTrue(qr.contains("\nNON\n"), "ohne QR-IBAN keine QR-Referenz: " + qr);
        assertTrue(qr.contains("Rechnung 4711"));
    }

    @Test
    void qrIbanBekommtQrReferenzAusRechnungsnummer() throws Exception {
        Bill b = rechnung(QR_IBAN, "10.00");
        Zahlteil.referenz(b, null, "", "4711");
        Bill geprueft = Zahlteil.pruefen(b);
        assertEquals(Bill.REFERENCE_TYPE_QR_REF, geprueft.getReferenceType());
        assertTrue(geprueft.getReference().matches("0+4711\\d"), geprueft.getReference());
    }

    @Test
    void scorAufWunschUndEingegebeneReferenzUnveraendert() throws Exception {
        Bill b = rechnung(IBAN, "10.00");
        Zahlteil.referenz(b, Bill.REFERENCE_TYPE_CRED_REF, "", "4711");
        assertTrue(Zahlteil.pruefen(b).getReference().startsWith("RF"));
        Bill c = rechnung(IBAN, "10.00");
        Zahlteil.referenz(c, null, "RF18 5390 0754 7034", "4711");
        assertEquals("RF18539007547034", Zahlteil.pruefen(c).getReference());
    }

    @Test
    void zahlteilAlsLetzteA4Seite() throws Exception {
        byte[] original = RechnungsLeserTest.pdf(RechnungsLeserTest.RECHNUNG);
        byte[] neu = Zahlteil.anhaengen(original, Zahlteil.pruefen(rechnung(IBAN, "5091.50")));
        try (PDDocument d = Loader.loadPDF(neu)) {
            assertEquals(2, d.getNumberOfPages());
            PDRectangle a4 = d.getPage(1).getMediaBox();
            assertEquals(PDRectangle.A4.getWidth(), a4.getWidth(), 1);
            assertEquals(PDRectangle.A4.getHeight(), a4.getHeight(), 1);
            PDFTextStripper t = new PDFTextStripper();
            t.setStartPage(2);
            String letzte = t.getText(d);
            assertTrue(letzte.contains("Zahlteil"), letzte);
            assertTrue(letzte.contains("Empfangsschein"), letzte);
            assertTrue(letzte.contains("5 091.50"), letzte);
            t.setStartPage(1);
            t.setEndPage(1);
            assertTrue(t.getText(d).contains("Total Rechnung"), "Rechnungsseite unverändert vorne");
        }
    }

    @Test
    void fehlerJeFeld() {
        Bill b = rechnung("CH9300762011623852958", "5.00");
        b.getCreditor().setName(null);
        Zahlteil.referenz(b, null, "", null);
        Zahlteil.Ungueltig e = assertThrows(Zahlteil.Ungueltig.class, () -> Zahlteil.pruefen(b));
        assertEquals(Map.of("account", "IBAN ungültig (Prüfziffer oder Länge)", "creditor.name", "fehlt"), e.felder());
    }

    @Test
    void qrReferenzOhneQrIbanWirdAbgewiesen() {
        Bill b = rechnung(IBAN, "5.00");
        Zahlteil.referenz(b, null, "210000000003139471430009017", null);
        Zahlteil.Ungueltig e = assertThrows(Zahlteil.Ungueltig.class, () -> Zahlteil.pruefen(b));
        assertTrue(e.felder().containsKey("reference"), e.felder().toString());
    }

    @Test
    void zieldateiNebenOriginal(@TempDir Path dir) throws Exception {
        Path rg = dir.resolve("Rg 4711.pdf");
        Files.writeString(rg, "x");
        assertEquals("Rg 4711 mit QR.pdf", Ausgabe.neben(rg).getFileName().toString());
        Files.writeString(dir.resolve("Rg 4711 mit QR.pdf"), "y");
        assertEquals("Rg 4711 mit QR (2).pdf", Ausgabe.neben(rg).getFileName().toString());
        assertEquals("scan mit QR.pdf", Ausgabe.neben(dir.resolve("scan.jpeg")).getFileName().toString());
    }

    /** Positivkontrolle wie eine Banking-App: der gedruckte Code liest sich genau als erzeugter Inhalt. */
    @Test
    void gedruckterQrCodeLiestSichWiederEin() throws Exception {
        Bill b = rechnung(QR_IBAN, "5091.50");
        Zahlteil.referenz(b, null, "", "4711");
        b = Zahlteil.pruefen(b);
        byte[] neu = Zahlteil.anhaengen(RechnungsLeserTest.pdf(RechnungsLeserTest.RECHNUNG), b);
        try (PDDocument d = Loader.loadPDF(neu)) {
            var bild = new PDFRenderer(d).renderImageWithDPI(d.getNumberOfPages() - 1, 200);
            String gelesen = new QRCodeReader().decode(
                    new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(bild))),
                    Map.of(DecodeHintType.TRY_HARDER, true)).getText();
            assertEquals(QRBill.encodeQrCodeText(b).strip(), gelesen.strip());
            // und zurück: die Bibliothek liest den gescannten Text als gültige QR-Rechnung
            Bill zurueck = QRBill.decodeQrCodeText(gelesen);
            assertEquals(new BigDecimal("5091.50"), zurueck.getAmount());
            assertEquals(QR_IBAN, zurueck.getAccount());
        }
    }
}
