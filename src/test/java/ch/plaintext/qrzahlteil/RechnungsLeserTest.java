/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RechnungsLeserTest {

    /** Erfundene Rechnung, Aufbau wie in Karte 1470: mehrere CHF-Beträge untereinander, gesucht ist das Total. */
    static final String[] RECHNUNG = {
            "Muster Beratung GmbH", "Seeweg 7, 6003 Luzern", "",
            "Anna Beispiel", "Bahnhofstrasse 12", "3000 Bern", "",
            "Luzern, 17.09.2026", "Rechnung 4711", "Honorarrechnung September 2026",
            "Honorar CHF 4'663.00", "Kleinauslagen CHF 47.00", "MWST 8.1% CHF 381.50",
            "Total Rechnung CHF 5'091.50",
            "Zahlungsverbindung: IBAN CH93 0076 2011 6238 5295 7"};

    @TempDir
    static Path benutzer;

    @BeforeAll
    static void eigenesVerzeichnis() {
        Empfaenger.datei = benutzer.resolve("empfaenger.properties");
    }

    @Test
    void findetTotalNummerIbanUndZahler() {
        RechnungsLeser.Angaben a = RechnungsLeser.ausText(String.join("\n", RECHNUNG), "6003", false);
        assertEquals(new BigDecimal("5091.50"), a.betrag());
        assertEquals("Total Rechnung CHF 5'091.50", a.betragZeile());
        assertEquals("CHF", a.waehrung());
        assertEquals("4711", a.rechnungsNummer());
        assertEquals("CH9300762011623852957", a.iban());
        assertEquals(new RechnungsLeser.Adresse("Anna Beispiel", "Bahnhofstrasse", "12", "3000", "Bern"), a.zahler());
        assertTrue(a.kandidaten().size() >= 4, "Auswahl für den Benutzer: " + a.kandidaten());
    }

    @Test
    void ohneTotalKeinBetragStattRaten() {
        RechnungsLeser.Angaben a = RechnungsLeser.ausText("Honorar CHF 4'663.00\nMWST CHF 381.50\nDanke", "", false);
        assertNull(a.betrag());
        assertFalse(a.kandidaten().isEmpty(), "aber zur Auswahl angeboten");
    }

    @Test
    void ohneStrasseKeinZahler() {
        assertNull(RechnungsLeser.zahler("Anna Beispiel\nPostfach\n3000 Bern", ""));
        assertNull(RechnungsLeser.zahler("Muster Beratung GmbH\nSeeweg 7\n6003 Luzern", "6003"), "eigene Adresse");
    }

    @Test
    void referenzNurMitGueltigerPruefziffer() {
        assertEquals("210000000003139471430009017", RechnungsLeser.referenz("Referenz 21 00000 00003 13947 14300 09017"));
        assertNull(RechnungsLeser.referenz("Referenz 21 00000 00003 13947 14300 09018"));
        assertEquals("RF18539007547034", RechnungsLeser.referenz("Referenz RF18 5390 0754 7034"));
        assertNull(RechnungsLeser.referenz("RF19 5390 0754 7034"));
    }

    @Test
    void ibanPruefziffer() {
        assertEquals("CH9300762011623852957", RechnungsLeser.ersteGueltigeIban("IBAN CH93 0076 2011 6238 5295 7"));
        assertNull(RechnungsLeser.ersteGueltigeIban("IBAN CH93 0076 2011 6238 5295 8"));
    }

    @Test
    void pdfMitTextebene() throws Exception {
        RechnungsLeser.Angaben a = RechnungsLeser.lies(pdf(RECHNUNG), "6003");
        assertEquals(new BigDecimal("5091.50"), a.betrag());
        assertFalse(a.texterkennung());
    }

    /** Scan ohne Textebene: die eingebettete Texterkennung muss Total, IBAN und Zahler finden. */
    @Test
    void scanAlsBildMitTexterkennung() throws Exception {
        byte[] scan = RechnungsLeser.alsPdf(Selbsttest.scanPng(Selbsttest.MUSTER));
        RechnungsLeser.Angaben a = RechnungsLeser.lies(scan, "6003");
        assertTrue(a.texterkennung());
        assertEquals(new BigDecimal("1297.20"), a.betrag(), a.toString());
        assertEquals("CH9300762011623852957", a.iban());
        assertEquals("2026-0815", a.rechnungsNummer());
        assertEquals("Anna Beispiel", a.zahler().name(), a.toString());
    }

    @Test
    void leereSeiteAuchMitTexterkennungKeinText() {
        assertThrows(RechnungsLeser.KeinText.class, () -> RechnungsLeser.lies(pdf(), ""));
    }

    @Test
    void pdfBleibtPdf() throws Exception {
        byte[] p = pdf("x");
        assertSame(p, RechnungsLeser.alsPdf(p));
        assertThrows(java.io.IOException.class, () -> RechnungsLeser.alsPdf("kein Bild".getBytes()));
    }

    @Test
    void selbsttestDesPakets() {
        assertEquals(0, Selbsttest.ausfuehren());
    }

    /** PDF mit je einer Textzeile; ohne Zeilen eine leere Seite wie ein Scan ohne Textebene. */
    static byte[] pdf(String... zeilen) throws Exception {
        try (PDDocument d = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage seite = new PDPage();
            d.addPage(seite);
            try (PDPageContentStream c = new PDPageContentStream(d, seite)) {
                c.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                float y = 750;
                for (String z : zeilen) {
                    c.beginText();
                    c.newLineAtOffset(50, y);
                    c.showText(z);
                    c.endText();
                    y -= 16;
                }
            }
            d.save(out);
            return out.toByteArray();
        }
    }
}
