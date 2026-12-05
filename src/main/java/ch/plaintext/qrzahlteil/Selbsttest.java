/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import net.codecrete.qrbill.generator.Address;
import net.codecrete.qrbill.generator.Bill;
import net.codecrete.qrbill.generator.QRBill;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * {@code --selbsttest}: prüft im fertigen Paket, dass Texterkennung (native Bibliothek), Erkennung und
 * Zahlteil auf dieser Plattform laufen. Exit 0 = in Ordnung. Fasst keine Benutzerdaten an.
 */
final class Selbsttest {

    /** Muster-Rechnung mit erfundenen Daten; die IBAN ist das SIX-Beispielkonto. */
    static final String[] MUSTER = {
            "Muster Treuhand AG", "Seeweg 7", "6003 Luzern", "",
            "Anna Beispiel", "Bahnhofstrasse 12", "3000 Bern", "",
            "Rechnung Nr. 2026-0815", "Beratung Oktober 2026      CHF 1'200.00",
            "MWST 8.1 %                 CHF 97.20", "Total Rechnung             CHF 1'297.20", "",
            "IBAN CH93 0076 2011 6238 5295 7"};

    private Selbsttest() {
    }

    static int ausfuehren() {
        try {
            Path tmp = Files.createTempDirectory("qr-zahlteil-selbsttest");
            Empfaenger.datei = tmp.resolve("empfaenger.properties");
            RechnungsLeser.Angaben a = RechnungsLeser.lies(RechnungsLeser.alsPdf(scanPng(MUSTER)), "6003");
            if (!a.texterkennung() || !new BigDecimal("1297.20").equals(a.betrag())
                    || !"CH9300762011623852957".equals(a.iban())) {
                System.err.println("Selbsttest: falsch erkannt: " + a);
                return 1;
            }
            Bill b = new Bill();
            b.setAccount(a.iban());
            b.setAmount(a.betrag());
            b.setCurrency(a.waehrung());
            Address c = new Address();
            c.setName("Muster Treuhand AG");
            c.setStreet("Seeweg");
            c.setHouseNo("7");
            c.setPostalCode("6003");
            c.setTown("Luzern");
            c.setCountryCode("CH");
            b.setCreditor(c);
            Zahlteil.referenz(b, Bill.REFERENCE_TYPE_NO_REF, "", a.rechnungsNummer());
            byte[] pdf = Zahlteil.anhaengen(RechnungsLeser.alsPdf(scanPng(MUSTER)), Zahlteil.pruefen(b));
            System.out.println("Selbsttest OK: " + a.betrag() + " " + a.waehrung() + ", " + pdf.length + " Bytes, "
                    + QRBill.encodeQrCodeText(b).lines().count() + " QR-Zeilen");
            return 0;
        } catch (Throwable t) {
            t.printStackTrace();
            return 2;
        }
    }

    /** Zeilen als Graustufen-Bild wie ein Scan mit 300 dpi (A4), ohne Textebene. */
    static byte[] scanPng(String... zeilen) throws IOException {
        BufferedImage bild = new BufferedImage(2480, 3508, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = bild.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, bild.getWidth(), bild.getHeight());
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 46));
        int y = 300;
        for (String z : zeilen) {
            g.drawString(z, 250, y);
            y += 70;
        }
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(bild, "png", out);
        return out.toByteArray();
    }
}
