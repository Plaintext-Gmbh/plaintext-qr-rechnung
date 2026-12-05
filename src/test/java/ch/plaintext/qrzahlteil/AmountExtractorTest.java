/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package ch.plaintext.qrzahlteil;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AmountExtractorTest {

    private static AmountExtractor.Result extract(String... lines) {
        return AmountExtractor.fromText(String.join("\n", lines));
    }

    private static void assertBest(AmountExtractor.Result r, String amount, String currency) {
        assertNotNull(r.best(), "kein Kandidat");
        assertEquals(0, new BigDecimal(amount).compareTo(r.best().amount()), "Betrag: " + r.candidates());
        assertEquals(currency, r.best().currency());
    }

    @Test
    void schweizerRechnungMitMwstNimmtTotal() throws Exception {
        var r = extract(
                "Muster Handwerk GmbH, Bahnhofstrasse 1, 3000 Bern",
                "Rechnung Nr. 2026-117   Datum 12.10.2026",
                "Pos  Beschreibung         Menge  Preis     Betrag",
                "1    Montage              4      120.00    480.00",
                "2    Material             1      520.00    520.00",
                "Zwischensumme                              CHF 1'000.00",
                "MWST 8.1 %                                 CHF 81.00",
                "Total inkl. MWST                           CHF 1'081.00",
                "Zahlbar innert 30 Tagen. Tel. 031 123 45 67");
        assertBest(r, "1081.00", "CHF");
        assertTrue(r.candidates().size() > 3, "mehrere Kandidaten zur Auswahl");
    }

    @Test
    void euroRechnungMitDeutschemFormat() throws Exception {
        var r = extract(
                "Lieferant GmbH, Hauptstr. 5, 79539 Lörrach",
                "Artikel A                 1.300,00 €",
                "Rabatt                       65,44 €",
                "Rechnungsbetrag       EUR 1.234,56");
        assertBest(r, "1234.56", "EUR");
    }

    @Test
    void frankenMitStrich() throws Exception {
        var r = extract("Verein Musterhausen", "Jahresbeitrag 2027", "Zu bezahlen: Fr. 120.–");
        assertBest(r, "120.00", "CHF");
    }

    @Test
    void ganzzahlNurNebenWaehrung() throws Exception {
        var r = extract("Gutschein", "Betrag CHF 250", "Kundennummer 4711");
        assertBest(r, "250.00", "CHF");
        assertEquals(1, r.candidates().size(), r.candidates().toString());
    }

    @Test
    void totalAufZweiterSeite() throws Exception {
        assertBest(extract("Position 1   99.90", "Position 2   45.10", "Übertrag   145.00", "\f",
                "Position 3   55.00", "Endbetrag CHF 200.00"), "200.00", "CHF");
    }

    @Test
    void ohneSchluesselwortGewinntDerSpaetereGroessere() throws Exception {
        var r = extract("Leistung A  40.00", "Leistung B  60.00", "CHF 100.00");
        assertBest(r, "100.00", "CHF");
    }

    @Test
    void negativDatumTelefonIbanProzentSindKeineBetraege() throws Exception {
        var r = extract(
                "Brief vom 29.10.2026, 10.45 Uhr",
                "Telefon 031 123 45 67, IBAN CH93 0076 2011 6238 5295 7",
                "Zinssatz 1.25 %",
                "Kunden-Nr. 100234");
        assertNull(r.best(), r.candidates().toString());
        assertTrue(r.hasText());
    }

    @Test
    void negativScanOhneTextlayer() throws Exception {
        var r = AmountExtractor.fromText(" ");
        assertNull(r.best());
        assertFalse(r.hasText());
    }

    @Test
    void benutzereingabe() {
        assertEquals(new BigDecimal("1234.50"), AmountExtractor.parseUserAmount("1'234.50"));
        assertEquals(new BigDecimal("1234.50"), AmountExtractor.parseUserAmount("CHF 1’234.50"));
        assertEquals(new BigDecimal("12.50"), AmountExtractor.parseUserAmount("12,5"));
        assertEquals(new BigDecimal("120.00"), AmountExtractor.parseUserAmount("120.–"));
        assertEquals(new BigDecimal("80.00"), AmountExtractor.parseUserAmount("80"));
        assertNull(AmountExtractor.parseUserAmount(" "));
        assertThrows(IllegalArgumentException.class, () -> AmountExtractor.parseUserAmount("zwölf"));
    }
}
